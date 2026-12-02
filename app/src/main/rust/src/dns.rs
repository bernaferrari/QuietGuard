//! DNS wire-format parsing and response policy. Names are ASCII-normalized
//! and every declared record is structurally validated before a response is
//! trusted or rewritten.

use std::net::{IpAddr, Ipv4Addr, Ipv6Addr};

const HEADER_LEN: usize = 12;
const CLASS_IN: u16 = 1;
const TYPE_A: u16 = 1;
const TYPE_CNAME: u16 = 5;
const TYPE_AAAA: u16 = 28;
const TYPE_SVCB: u16 = 64;
const TYPE_HTTPS: u16 = 65;
const MAX_LABELS: usize = 128;
const MAX_NAME_LEN: usize = 255;

#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) struct ResolvedRecord {
    pub(crate) question: String,
    pub(crate) answer_name: String,
    pub(crate) resource: IpAddr,
    pub(crate) ttl: i32,
}

#[derive(Debug, Default, Clone, PartialEq, Eq)]
pub(crate) struct Response {
    pub(crate) question: Option<(String, u16)>,
    pub(crate) records: Vec<ResolvedRecord>,
    pub(crate) answer_names: Vec<String>,
    pub(crate) cname_targets: Vec<String>,
    pub(crate) contains_service_binding: bool,
    pub(crate) complete: bool,
}

/// Parse a complete DNS response. Unlike the original callback-oriented
/// parser, any malformed declared record invalidates the whole datagram; a
/// partially valid prefix must not suppress a known block decision or be
/// forwarded as if it were trustworthy.
pub(crate) fn parse_response(data: &[u8]) -> Option<Response> {
    if data.len() < HEADER_LEN {
        return None;
    }
    let flags = be_u16(data, 2)?;
    let question_count = usize::from(be_u16(data, 4)?);
    let answer_count = usize::from(be_u16(data, 6)?);
    let authority_count = usize::from(be_u16(data, 8)?);
    let additional_count = usize::from(be_u16(data, 10)?);
    if flags & 0x8000 == 0 || (flags >> 11) & 0x0f != 0 || question_count > 1 {
        return None;
    }

    let mut offset = HEADER_LEN;
    let mut question = None;
    for _ in 0..question_count {
        let (name, end) = read_name(data, offset)?;
        offset = end;
        let question_type = be_u16(data, offset)?;
        let _question_class = be_u16(data, offset + 2)?;
        offset = offset.checked_add(4)?;
        question = Some((name, question_type));
    }

    let mut response = Response {
        question: question.clone(),
        complete: true,
        ..Response::default()
    };
    let question_name = question.map(|(name, _)| name).unwrap_or_default();
    for section in 0..3 {
        let count = match section {
            0 => answer_count,
            1 => authority_count,
            _ => additional_count,
        };
        for _ in 0..count {
            let (next, parsed) = parse_record(data, offset)?;
            offset = next;
            if section == 0 {
                if parsed.service_binding {
                    response.contains_service_binding = true;
                }
                response.answer_names.push(parsed.owner.clone());
                if let Some(target) = parsed.cname_target {
                    response.cname_targets.push(target);
                }
                if let Some((resource, ttl)) = parsed.address {
                    response.records.push(ResolvedRecord {
                        question: question_name.clone(),
                        answer_name: parsed.owner,
                        resource,
                        ttl,
                    });
                }
            }
        }
    }
    (offset == data.len()).then_some(response)
}

struct ParsedRecord {
    owner: String,
    address: Option<(IpAddr, i32)>,
    cname_target: Option<String>,
    service_binding: bool,
}

fn parse_record(data: &[u8], offset: usize) -> Option<(usize, ParsedRecord)> {
    let (owner, name_end) = read_name(data, offset)?;
    let record_type = be_u16(data, name_end)?;
    let class = be_u16(data, name_end + 2)?;
    let ttl_wire = be_u32(data, name_end + 4)?;
    let length = usize::from(be_u16(data, name_end + 8)?);
    let rdata_start = name_end.checked_add(10)?;
    let rdata_end = rdata_start.checked_add(length)?;
    let rdata = data.get(rdata_start..rdata_end)?;
    // RFC 2181 treats TTLs with the high bit set as zero rather than a
    // signed negative lifetime.
    let ttl = if ttl_wire & 0x8000_0000 == 0 {
        i32::try_from(ttl_wire).unwrap_or(0)
    } else {
        0
    };
    let address = match record_type {
        TYPE_A if class == CLASS_IN && rdata.len() == 4 => Some((
            IpAddr::V4(Ipv4Addr::new(rdata[0], rdata[1], rdata[2], rdata[3])),
            ttl,
        )),
        TYPE_AAAA if class == CLASS_IN && rdata.len() == 16 => Some((
            IpAddr::V6(Ipv6Addr::from(<[u8; 16]>::try_from(rdata).ok()?)),
            ttl,
        )),
        _ => None,
    };
    let cname_target = if record_type == TYPE_CNAME && class == CLASS_IN {
        let (target, end) = read_name(data, rdata_start)?;
        if end != rdata_end {
            return None;
        }
        Some(target)
    } else {
        None
    };
    Some((
        rdata_end,
        ParsedRecord {
            owner,
            address,
            cname_target,
            service_binding: class == CLASS_IN && matches!(record_type, TYPE_SVCB | TYPE_HTTPS),
        },
    ))
}

/// Preserve only the validated header/question of a truncated response.
/// Removing partially received resource records gives the resolver a clean
/// TC signal to retry over TCP instead of trusting a cut wire suffix.
pub(crate) fn truncated_response(data: &[u8]) -> Option<Vec<u8>> {
    if data.len() < HEADER_LEN {
        return None;
    }
    let flags = be_u16(data, 2)?;
    if flags & 0x8000 == 0 || (flags >> 11) & 0x0f != 0 || flags & 0x0200 == 0 {
        return None;
    }
    let question_count = be_u16(data, 4)?;
    if question_count > 1 {
        return None;
    }
    let mut end = HEADER_LEN;
    if question_count == 1 {
        let (_, name_end) = read_name(data, end)?;
        end = name_end.checked_add(4)?;
        data.get(..end)?;
    }
    let mut result = data.get(..end)?.to_vec();
    result[6..12].fill(0);
    Some(result)
}

/// Produce a safe one-question error response for a blocked domain.
pub(crate) fn blocked_response(data: &[u8], rcode: u8) -> Option<Vec<u8>> {
    let response = parse_response(data)?;
    response.question.as_ref()?;
    let mut offset = HEADER_LEN;
    if be_u16(data, 4)? != 0 {
        let (_, end) = read_name(data, offset)?;
        offset = end.checked_add(4)?;
    }
    let mut result = data.get(..offset)?.to_vec();
    let flags = be_u16(data, 2)?;
    let reply_flags = 0x8000 | (flags & 0x7800) | u16::from(rcode & 0x0f);
    result[2..4].copy_from_slice(&reply_flags.to_be_bytes());
    result[4..6].copy_from_slice(&1_u16.to_be_bytes());
    result[6..12].fill(0);
    Some(result)
}

fn read_name(data: &[u8], start: usize) -> Option<(String, usize)> {
    let mut cursor = start;
    let mut next = None;
    let mut labels = Vec::new();
    for _ in 0..MAX_LABELS {
        let length = *data.get(cursor)?;
        if length == 0 {
            let end = next.unwrap_or(cursor + 1);
            let name = labels.join(".");
            return (name.len() <= MAX_NAME_LEN).then_some((name.to_ascii_lowercase(), end));
        }
        if length & 0xc0 == 0xc0 {
            let low = *data.get(cursor + 1)?;
            let target = usize::from((u16::from(length & 0x3f) << 8) | u16::from(low));
            // Compression is only valid backwards into bytes already present
            // in this message. Rejecting forward pointers also prevents a
            // truncated reply from carrying trusted data into not-yet-received
            // bytes or depending on bytes outside the retained question.
            if target >= cursor {
                return None;
            }
            next.get_or_insert(cursor + 2);
            cursor = target;
            continue;
        }
        if length & 0xc0 != 0 {
            return None;
        }
        let label_len = usize::from(length);
        if label_len > 63 {
            return None;
        }
        let bytes = data.get(cursor + 1..cursor + 1 + label_len)?;
        let label = std::str::from_utf8(bytes).ok()?;
        labels.push(label.to_ascii_lowercase());
        if labels.iter().map(String::len).sum::<usize>() + labels.len().saturating_sub(1)
            > MAX_NAME_LEN
        {
            return None;
        }
        cursor += label_len + 1;
    }
    None
}

fn be_u16(data: &[u8], offset: usize) -> Option<u16> {
    Some(u16::from_be_bytes([
        *data.get(offset)?,
        *data.get(offset + 1)?,
    ]))
}

fn be_u32(data: &[u8], offset: usize) -> Option<u32> {
    Some(u32::from_be_bytes([
        *data.get(offset)?,
        *data.get(offset + 1)?,
        *data.get(offset + 2)?,
        *data.get(offset + 3)?,
    ]))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn example_message() -> Vec<u8> {
        vec![
            0x12, 0x34, 0x81, 0x80, 0, 1, 0, 1, 0, 0, 0, 0, 3, b'w', b'w', b'w', 7, b'e', b'x',
            b'a', b'm', b'p', b'l', b'e', 3, b'c', b'o', b'm', 0, 0, 1, 0, 1, 0xc0, 0x0c, 0, 1, 0,
            1, 0, 0, 0, 60, 0, 4, 93, 184, 216, 34,
        ]
    }

    #[test]
    fn parses_compressed_a_answer() {
        let message = example_message();
        let response = parse_response(&message).expect("valid DNS response");
        assert_eq!(response.records.len(), 1);
        assert_eq!(response.records[0].question.as_str(), "www.example.com");
        assert_eq!(response.answer_names[0].as_str(), "www.example.com");
        assert_eq!(
            response.records[0].resource,
            "93.184.216.34".parse::<IpAddr>().unwrap()
        );
        let blocked = blocked_response(&message, 3).expect("blocked response");
        assert_eq!(blocked.len(), 33);
        assert_eq!(&blocked[4..12], &[0, 1, 0, 0, 0, 0, 0, 0]);
    }

    #[test]
    fn normalizes_case_and_collects_cname_targets_and_owners() {
        let mut message = example_message();
        message[14] = b'W';
        message[6..8].copy_from_slice(&2_u16.to_be_bytes());
        message[35..37].copy_from_slice(&5_u16.to_be_bytes()); // first answer type CNAME
        message[43..45].copy_from_slice(&2_u16.to_be_bytes()); // rdlength
        message.truncate(45);
        message.extend_from_slice(&[0xc0, 0x0c]);
        message.extend_from_slice(&[0xc0, 0x0c, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 93, 184, 216, 34]);
        let response = parse_response(&message).expect("CNAME response");
        assert_eq!(
            response.question.as_ref().unwrap().0.as_str(),
            "www.example.com"
        );
        assert_eq!(response.cname_targets[0].as_str(), "www.example.com");
        assert_eq!(response.answer_names.len(), 2);
    }

    #[test]
    fn rejects_malformed_trailing_answers() {
        let mut message = example_message();
        message[6..8].copy_from_slice(&2_u16.to_be_bytes());
        message.push(0xc0);
        assert!(parse_response(&message).is_none());
        assert!(blocked_response(&message, 3).is_none());
    }

    #[test]
    fn clamps_high_bit_ttl_rejects_bad_cname_and_rejects_forward_compression() {
        let mut high_ttl = example_message();
        high_ttl[39] = 0x80;
        let response = parse_response(&high_ttl).expect("high-bit TTL response");
        assert_eq!(response.records[0].ttl, 0);

        let mut bad_cname = example_message();
        bad_cname[35..37].copy_from_slice(&5_u16.to_be_bytes());
        assert!(parse_response(&bad_cname).is_none());

        let mut forward_pointer = example_message();
        forward_pointer[12] = 0xc0;
        forward_pointer[13] = 20;
        assert!(parse_response(&forward_pointer).is_none());
    }

    #[test]
    fn retains_only_a_valid_question_for_a_cut_truncated_response() {
        let mut message = example_message();
        message[2] |= 2; // TC
        message[6..8].copy_from_slice(&2_u16.to_be_bytes());
        message.push(0xc0);
        assert!(parse_response(&message).is_none());
        let safe = truncated_response(&message).expect("safe TC response");
        assert_eq!(safe.len(), 33);
        assert_eq!(safe[2] & 2, 2);
        assert_eq!(&safe[6..12], &[0; 6]);
    }

    #[test]
    fn preserves_zero_answer_negative_and_truncated_responses_as_valid() {
        let mut message = example_message();
        message[3] = 0x83; // NXDOMAIN
        message[6..8].copy_from_slice(&0_u16.to_be_bytes());
        message.truncate(33);
        let response = parse_response(&message).expect("negative response");
        assert!(response.records.is_empty());
        assert!(response.complete);

        message[2] |= 2; // TC
        assert!(parse_response(&message).is_some());
    }
}
