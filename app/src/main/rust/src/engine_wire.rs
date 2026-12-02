//! Pure wire-format helpers used by the VPN engine.

use std::{
    cmp::Ordering as SequenceOrdering,
    io::{self, ErrorKind},
    os::fd::RawFd,
    time::Instant,
};

use crate::{
    packet::{self, Flow, TcpFlags},
    platform,
    session::{TcpSession, TcpState},
};

use super::{Callbacks, Engine};

pub(super) fn is_echo_request(version: packet::Version, kind: u8) -> bool {
    matches!(
        (version, kind),
        (packet::Version::V4, 8) | (packet::Version::V6, 128)
    )
}

pub(super) fn rewrite_dns_tcp_frames(
    buffer: &mut Vec<u8>,
    rcode: u8,
    flow: Flow,
    uid: i32,
    callbacks: &mut impl Callbacks,
) -> Vec<u8> {
    let mut output = Vec::new();
    let mut consumed = 0;
    while buffer.len().saturating_sub(consumed) >= 2 {
        let length = usize::from(u16::from_be_bytes([buffer[consumed], buffer[consumed + 1]]));
        let Some(frame_end) = consumed.checked_add(2 + length) else {
            break;
        };
        let Some(message) = buffer.get(consumed + 2..frame_end) else {
            break;
        };
        match Engine::rewrite_dns_response(rcode, flow, message, uid, callbacks) {
            Ok(rewritten) => {
                let rewritten = rewritten.unwrap_or_else(|| message.to_vec());
                let Ok(length) = u16::try_from(rewritten.len()) else {
                    break;
                };
                output.extend_from_slice(&length.to_be_bytes());
                output.extend_from_slice(&rewritten);
            }
            // Malformed DNS is consumed rather than forwarded as trusted
            // stream data. Framing remains useful for later messages.
            Err(()) => {}
        }
        consumed = frame_end;
    }
    if consumed != 0 {
        buffer.drain(..consumed);
    }
    output
}

pub(super) fn write_packet(fd: RawFd, bytes: &[u8]) -> io::Result<()> {
    loop {
        match platform::write(fd, bytes) {
            Ok(written) if written == bytes.len() => return Ok(()),
            Ok(_) => {
                return Err(io::Error::new(
                    ErrorKind::WriteZero,
                    "VPN tunnel split packet write",
                ));
            }
            Err(error) if error.kind() == ErrorKind::Interrupted => {}
            Err(error) => return Err(error),
        }
    }
}

pub(super) fn sequence_order(first: u32, second: u32) -> SequenceOrdering {
    if first == second {
        SequenceOrdering::Equal
    } else if (first < second && second.wrapping_sub(first) < 0x7fff_ffff)
        || (first > second && first.wrapping_sub(second) > 0x7fff_ffff)
    {
        SequenceOrdering::Less
    } else {
        SequenceOrdering::Greater
    }
}

pub(super) fn syn_ack(flow: Flow, session: &mut TcpSession) -> Vec<u8> {
    session.refresh_receive_window();
    let packet = packet::tcp_reply_with_window_scale(
        flow,
        session.local_sequence,
        session.remote_sequence,
        u16::try_from(session.receive_window).unwrap_or(u16::MAX),
        TcpFlags {
            syn: true,
            ack: true,
            ..TcpFlags::default()
        },
        &[],
        session.receive_scale,
    );
    session.local_sequence = session.local_sequence.wrapping_add(1);
    session.state = TcpState::SynReceived;
    session.last_activity = Instant::now();
    packet
}
