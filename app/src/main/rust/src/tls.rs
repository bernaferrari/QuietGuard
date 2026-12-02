//! Bounded TLS `ClientHello` recognition and SNI extraction.

const HANDSHAKE_RECORD: u8 = 22;
const CLIENT_HELLO: u8 = 1;
const SERVER_NAME_EXTENSION: u16 = 0;
const MAX_SERVER_NAME: usize = 254;
pub(crate) const MAX_CLIENT_HELLO: usize = 64 * 1024;

#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) enum ClientHelloParse {
    NeedMore,
    NotClientHello,
    Complete { server_name: Option<String> },
}

pub(crate) fn parse_client_hello(data: &[u8]) -> ClientHelloParse {
    let mut offset = 0_usize;
    let mut handshake = Vec::new();
    let mut expected_handshake_end = None;
    loop {
        if let Some(kind) = data.get(offset) {
            if *kind != HANDSHAKE_RECORD {
                return ClientHelloParse::NotClientHello;
            }
        }
        if let Some(major) = data.get(offset + 1) {
            if *major != 3 {
                return ClientHelloParse::NotClientHello;
            }
        }
        if data.len() < offset + 5 {
            return ClientHelloParse::NeedMore;
        }
        let header = &data[offset..offset + 5];
        if header[0] != HANDSHAKE_RECORD || header[1] != 3 {
            return ClientHelloParse::NotClientHello;
        }
        let record_len = usize::from(u16::from_be_bytes([header[3], header[4]]));
        if record_len == 0 {
            return ClientHelloParse::NotClientHello;
        }
        if data.len() < offset + 5 + record_len {
            if handshake.is_empty() && data.len() > offset + 5 && data[offset + 5] != CLIENT_HELLO {
                return ClientHelloParse::NotClientHello;
            }
            return ClientHelloParse::NeedMore;
        }
        let record = &data[offset + 5..offset + 5 + record_len];
        if handshake.is_empty() {
            if record[0] != CLIENT_HELLO {
                return ClientHelloParse::NotClientHello;
            }
        }
        handshake.extend_from_slice(record);
        if handshake.len() > MAX_CLIENT_HELLO {
            return ClientHelloParse::NotClientHello;
        }
        if handshake.len() >= 4 && expected_handshake_end.is_none() {
            let length = (usize::from(handshake[1]) << 16)
                | (usize::from(handshake[2]) << 8)
                | usize::from(handshake[3]);
            if length == 0 || 4 + length > MAX_CLIENT_HELLO {
                return ClientHelloParse::NotClientHello;
            }
            expected_handshake_end = Some(4 + length);
        }
        offset += 5 + record_len;
        if let Some(end) = expected_handshake_end {
            if handshake.len() >= end {
                handshake.truncate(end);
                return ClientHelloParse::Complete {
                    server_name: server_name_from_handshake(&handshake),
                };
            }
        }
    }
}

#[cfg(test)]
pub(crate) fn server_name(data: &[u8]) -> Option<String> {
    match parse_client_hello(data) {
        ClientHelloParse::Complete { server_name } => server_name,
        ClientHelloParse::NeedMore | ClientHelloParse::NotClientHello => None,
    }
}

fn server_name_from_handshake(handshake: &[u8]) -> Option<String> {
    if handshake.first() != Some(&CLIENT_HELLO) {
        return None;
    }
    // Handshake type/length, client version, random.
    let mut index = 4 + 2 + 32;
    let session_length = usize::from(*handshake.get(index)?);
    index = index.checked_add(1 + session_length)?;
    let suites_length = usize::from(be_u16(handshake, index)?);
    index = index.checked_add(2 + suites_length)?;
    let compression_length = usize::from(*handshake.get(index)?);
    index = index.checked_add(1 + compression_length)?;
    let extension_list_length = usize::from(be_u16(handshake, index)?);
    index = index.checked_add(2)?;
    let extension_list_end = index.checked_add(extension_list_length)?;
    if extension_list_length == 0 || extension_list_end != handshake.len() {
        return None;
    }

    while index < extension_list_end {
        let extension_type = be_u16(handshake, index)?;
        let extension_length = usize::from(be_u16(handshake, index + 2)?);
        index = index.checked_add(4)?;
        let extension_end = index.checked_add(extension_length)?;
        if extension_end > extension_list_end {
            return None;
        }
        if extension_type == SERVER_NAME_EXTENSION {
            let list_length = usize::from(be_u16(handshake, index)?);
            let mut name_index = index.checked_add(2)?;
            let list_end = name_index.checked_add(list_length)?;
            if list_end != extension_end {
                return None;
            }
            while name_index < list_end {
                let name_type = *handshake.get(name_index)?;
                name_index += 1;
                let name_length = usize::from(be_u16(handshake, name_index)?);
                name_index += 2;
                let name_end = name_index.checked_add(name_length)?;
                if name_end > list_end {
                    return None;
                }
                if name_type == 0 {
                    let name = handshake.get(name_index..name_end)?;
                    if name_length == 0 || name_length > MAX_SERVER_NAME {
                        return None;
                    }
                    return std::str::from_utf8(name)
                        .ok()
                        .map(|name| name.to_ascii_lowercase());
                }
                name_index = name_end;
            }
            return None;
        }
        index = extension_end;
    }
    None
}

fn be_u16(data: &[u8], offset: usize) -> Option<u16> {
    Some(u16::from_be_bytes([
        *data.get(offset)?,
        *data.get(offset + 1)?,
    ]))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn client_hello(host: &[u8]) -> Vec<u8> {
        let extension_length = 2 + 1 + 2 + host.len();
        let extensions_length = 4 + extension_length;
        let handshake_length = 2 + 32 + 1 + 2 + 2 + 1 + 1 + 2 + extensions_length;
        let record_length = 1 + 3 + handshake_length;
        let mut hello = vec![HANDSHAKE_RECORD, 3, 3];
        hello.extend_from_slice(&(record_length as u16).to_be_bytes());
        hello.push(CLIENT_HELLO);
        hello.extend_from_slice(&(handshake_length as u32).to_be_bytes()[1..]);
        hello.extend_from_slice(&[3, 3]);
        hello.extend_from_slice(&[0; 32]);
        hello.push(0);
        hello.extend_from_slice(&2_u16.to_be_bytes());
        hello.extend_from_slice(&[0x13, 1]);
        hello.extend_from_slice(&[1, 0]);
        hello.extend_from_slice(&(extensions_length as u16).to_be_bytes());
        hello.extend_from_slice(&0_u16.to_be_bytes());
        hello.extend_from_slice(&(extension_length as u16).to_be_bytes());
        hello.extend_from_slice(&(1 + 2 + host.len() as u16).to_be_bytes());
        hello.push(0);
        hello.extend_from_slice(&(host.len() as u16).to_be_bytes());
        hello.extend_from_slice(host);
        hello
    }

    #[test]
    fn parses_incomplete_invalid_and_complete_client_hellos() {
        let hello = client_hello(b"ExAmPle.com");
        assert_eq!(parse_client_hello(&[]), ClientHelloParse::NeedMore);
        assert_eq!(parse_client_hello(&hello[..4]), ClientHelloParse::NeedMore);
        assert_eq!(
            parse_client_hello(&hello),
            ClientHelloParse::Complete {
                server_name: Some("example.com".into())
            }
        );
        let mut wrong_type = hello.clone();
        wrong_type[0] = 23;
        assert_eq!(
            parse_client_hello(&wrong_type),
            ClientHelloParse::NotClientHello
        );
        let mut wrong_handshake = hello.clone();
        wrong_handshake[5] = 2;
        assert_eq!(
            parse_client_hello(&wrong_handshake),
            ClientHelloParse::NotClientHello
        );
        let mut wrong_version = hello.clone();
        wrong_version[1] = 2;
        assert_eq!(
            parse_client_hello(&wrong_version),
            ClientHelloParse::NotClientHello
        );
    }

    #[test]
    fn reads_a_client_hello_split_across_tls_records() {
        let host = b"split.example";
        let extension_length = 2 + 1 + 2 + host.len();
        let extensions_length = 4 + extension_length;
        let handshake_length = 2 + 32 + 1 + 2 + 2 + 1 + 1 + 2 + extensions_length;
        let mut handshake = vec![CLIENT_HELLO];
        handshake.extend_from_slice(&(handshake_length as u32).to_be_bytes()[1..]);
        handshake.extend_from_slice(&[3, 3]);
        handshake.extend_from_slice(&[0; 32]);
        handshake.push(0);
        handshake.extend_from_slice(&2_u16.to_be_bytes());
        handshake.extend_from_slice(&[0x13, 1]);
        handshake.extend_from_slice(&[1, 0]);
        handshake.extend_from_slice(&(extensions_length as u16).to_be_bytes());
        handshake.extend_from_slice(&0_u16.to_be_bytes());
        handshake.extend_from_slice(&(extension_length as u16).to_be_bytes());
        handshake.extend_from_slice(&(1 + 2 + host.len() as u16).to_be_bytes());
        handshake.push(0);
        handshake.extend_from_slice(&(host.len() as u16).to_be_bytes());
        handshake.extend_from_slice(host);

        let split = 11;
        let mut records = Vec::new();
        for part in [&handshake[..split], &handshake[split..]] {
            records.extend_from_slice(&[HANDSHAKE_RECORD, 3, 3]);
            records.extend_from_slice(&(part.len() as u16).to_be_bytes());
            records.extend_from_slice(part);
        }
        assert_eq!(
            parse_client_hello(&records),
            ClientHelloParse::Complete {
                server_name: Some("split.example".into())
            }
        );
    }
}
