//! VPN event loop. It owns all packet buffers and sessions, while policy and
//! JNI remain injected interfaces rather than global mutable state.

#[path = "engine_socks5.rs"]
mod socks5;
#[path = "engine_wire.rs"]
mod wire;

use std::{
    cmp::Ordering as SequenceOrdering,
    collections::VecDeque,
    io::{self, ErrorKind, Read},
    net::{IpAddr, Shutdown, SocketAddr},
    os::fd::{AsRawFd, RawFd},
    sync::atomic::{AtomicBool, AtomicI32, Ordering},
    time::Instant,
};

use crate::{
    MTU, dhcp, dns,
    fragment::Reassembler,
    packet::{self, Flow, Packet, TcpFlags, Transport},
    pcap::PcapWriter,
    platform,
    session::{
        IcmpSession, Session, SessionTable, Statistics, TcpSession, TcpState, UdpSession, Usage,
    },
    tls,
};
use socks5::{flush_socks_write, progress_socks5, write_socks_hello};
#[cfg(test)]
use socks5::{socks_connect_reply, socks_connect_reply_length};
use wire::{is_echo_request, rewrite_dns_tcp_frames, sequence_order, syn_ack, write_packet};

const TUN_YIELD: usize = 10;
const TUN_PENDING_HIGH_WATER: usize = 1024 * 1024;
const IPV4_SOCKET_DATAGRAM_MAX: usize = 65_535 - 20 - 8;
const IPV6_SOCKET_DATAGRAM_MAX: usize = 65_535 - 40 - 8;

fn socket_datagram_limit(version: packet::Version) -> usize {
    match version {
        packet::Version::V4 => IPV4_SOCKET_DATAGRAM_MAX,
        packet::Version::V6 => IPV6_SOCKET_DATAGRAM_MAX,
    }
}

#[derive(Debug, Clone, Copy)]
pub(crate) struct Redirect {
    pub(crate) address: IpAddr,
    pub(crate) port: u16,
    pub(crate) admitted_at_millis: i64,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub(crate) struct Socks5Config {
    pub(crate) endpoint: SocketAddr,
    pub(crate) username: String,
    pub(crate) password: String,
}

#[derive(Debug, Clone)]
pub(crate) struct PacketInfo {
    pub(crate) flow: Flow,
    pub(crate) flags: String,
    pub(crate) data: String,
    pub(crate) uid: i32,
}

pub(crate) trait Callbacks {
    fn uid_for(&mut self, flow: Flow) -> i32;
    fn allow(&mut self, packet: &PacketInfo) -> Option<Redirect>;
    fn domain_blocked(&mut self, name: &str) -> bool;
    fn log_blocked(
        &mut self,
        packet: &PacketInfo,
        syn_time_millis: Option<i64>,
        hostname: Option<&str>,
    );
    fn dns_resolved(&mut self, record: &dns::ResolvedRecord, uid: i32);
    fn protect_socket(&mut self, fd: RawFd) -> io::Result<()>;
    fn usage(&mut self, flow: Flow, usage: Usage);
    fn report_exit(&mut self, message: &str);
}

#[derive(Debug)]
pub(crate) struct Engine {
    sessions: SessionTable,
    fragments: Reassembler,
    pcap: PcapWriter,
    max_sessions: usize,
    dns_rcode: u8,
    socks5: Option<Socks5Config>,
    tun_pending: VecDeque<Vec<u8>>,
    tun_pending_bytes: usize,
    tun_write_error: Option<String>,
}

impl Engine {
    pub(crate) fn new() -> Self {
        Self {
            sessions: SessionTable::new(),
            fragments: Reassembler::default(),
            pcap: PcapWriter::default(),
            max_sessions: usize::try_from(platform::fd_limit())
                .ok()
                .map(|limit| limit.saturating_mul(40) / 100)
                .filter(|limit| *limit > 0)
                .unwrap_or(409)
                .min(409),
            dns_rcode: 3,
            socks5: None,
            tun_pending: VecDeque::new(),
            tun_pending_bytes: 0,
            tun_write_error: None,
        }
    }
    pub(crate) fn statistics(&self) -> Statistics {
        self.sessions.statistics()
    }
    pub(crate) fn clear(&mut self) {
        self.sessions.clear();
        self.fragments = Default::default();
        self.tun_pending.clear();
        self.tun_pending_bytes = 0;
        self.tun_write_error = None;
    }
    pub(crate) fn configure_pcap(
        &mut self,
        path: Option<&std::path::Path>,
        record_size: usize,
        maximum_size: u64,
    ) -> io::Result<()> {
        self.pcap.configure(path, record_size, maximum_size)
    }
    pub(crate) fn configure_dns(&mut self, rcode: i32) {
        self.dns_rcode = u8::try_from(rcode.clamp(0, 15)).unwrap_or_default();
    }
    pub(crate) fn configure_socks5(&mut self, socks5: Option<Socks5Config>) {
        if self.socks5 == socks5 {
            return;
        }
        self.socks5 = socks5;
        // Existing sockets were admitted for the old routing regime. Close
        // TCP through its normal accounting path and drop datagram sockets
        // rather than letting them bypass a newly enabled proxy.
        for flow in self.sessions.flows() {
            let remove_datagram = match self.sessions.get_mut(flow) {
                Some(Session::Tcp(session)) => {
                    session.state = TcpState::Closing;
                    false
                }
                Some(Session::Udp(_)) | Some(Session::Icmp(_)) => true,
                None => false,
            };
            if remove_datagram {
                self.sessions.remove(flow);
            }
        }
    }

    fn poll_interests(&self) -> Vec<(RawFd, libc::c_short)> {
        let mut interests = Vec::new();
        for (_, session) in self.sessions.iter() {
            match session {
                Session::Icmp(session) if !session.stop => {
                    interests.push((session.socket.as_raw_fd(), libc::POLLIN));
                }
                Session::Icmp(_) => {}
                Session::Udp(session) => {
                    interests.push((session.socket.as_raw_fd(), libc::POLLIN));
                }
                Session::Tcp(session) => {
                    let events = match session.state {
                        TcpState::Connecting => libc::POLLOUT,
                        TcpState::SocksHello
                        | TcpState::SocksAuthenticate
                        | TcpState::SocksConnect => {
                            if session.socks_pending_offset < session.socks_pending.len() {
                                libc::POLLOUT
                            } else {
                                libc::POLLIN
                            }
                        }
                        TcpState::Established | TcpState::CloseWait | TcpState::FinWait1 => {
                            let mut events = 0;
                            if !session.upstream_eof && session.available_send_window() != 0 {
                                events |= libc::POLLIN;
                            }
                            if session.tls_inspected
                                && session.forward.contains_key(&session.forward_sequence)
                            {
                                events |= libc::POLLOUT;
                            }
                            events
                        }
                        _ => 0,
                    };
                    if events != 0 {
                        interests.push((session.socket.as_raw_fd(), events));
                    }
                }
            }
        }
        interests
    }

    // The event loop needs each independent lifecycle primitive in order to
    // make cancellation and the statistics hand-off explicit at this boundary.
    #[allow(clippy::too_many_arguments)]
    pub(crate) fn run(
        &mut self,
        tun: RawFd,
        wake: RawFd,
        stopping: &AtomicBool,
        clear_requested: &AtomicBool,
        stats: &[AtomicI32; 3],
        callbacks: &mut impl Callbacks,
        sync_configuration: &mut impl FnMut(&mut Self),
    ) {
        let mut buffer = vec![0_u8; MTU];
        // C invokes check_allowed before creating its event poller, so a
        // retained context is re-evaluated each time JNI starts a run.
        self.recheck_allowed(tun, callbacks);
        'events: while !stopping.load(Ordering::Acquire) {
            // JNI configuration is process-global in the C implementation.
            // Apply changes before accepting another tunnel packet so PCAP and
            // SOCKS5 updates affect a running service as well as a new one.
            sync_configuration(self);
            if clear_requested.swap(false, Ordering::AcqRel) {
                self.clear();
            }
            self.fragments.expire();
            if let Some(error) = self.tun_write_error.take() {
                callbacks.report_exit(&error);
                break;
            }
            let pending = !self.tun_pending.is_empty();
            let interests = if pending {
                Vec::new()
            } else {
                self.poll_interests()
            };
            let tun_events = if pending { libc::POLLOUT } else { libc::POLLIN };
            let timeout_ms = if self.sessions.iter().next().is_none()
                && self.fragments.is_empty()
                && self.tun_pending.is_empty()
            {
                -1
            } else {
                1000
            };
            let tun_input_ready =
                match platform::readable_or_woken(tun, wake, tun_events, &interests, timeout_ms) {
                    Ok(ready) => ready,
                    Err(error) if error.kind() == ErrorKind::Interrupted => false,
                    Err(error) => {
                        callbacks.report_exit(&format!("VPN tunnel poll failed: {error}"));
                        break;
                    }
                };
            self.flush_tun_queue(tun);
            if let Some(error) = self.tun_write_error.take() {
                callbacks.report_exit(&error);
                break;
            }
            if tun_input_ready && self.tun_pending.is_empty() {
                // Match C's bounded drain: sustained tunnel traffic must
                // not starve sockets and timeout handling.
                for index in 0..TUN_YIELD {
                    match platform::read(tun, &mut buffer) {
                        Ok(0) => {
                            callbacks.report_exit("VPN tunnel reached EOF");
                            break 'events;
                        }
                        Ok(length) => self.handle_tun_packet(tun, &buffer[..length], callbacks),
                        Err(error)
                            if matches!(
                                error.kind(),
                                ErrorKind::Interrupted | ErrorKind::WouldBlock
                            ) =>
                        {
                            break;
                        }
                        Err(error) => {
                            callbacks.report_exit(&format!("VPN tunnel read failed: {error}"));
                            break 'events;
                        }
                    }
                    if index + 1 == TUN_YIELD || stopping.load(Ordering::Acquire) {
                        break;
                    }
                    match platform::readable(tun) {
                        Ok(true) => {}
                        Ok(false) | Err(_) => break,
                    }
                }
            }
            // While committed packets are waiting for TUN buffer space, do not
            // admit more input or socket data that would only grow the backlog.
            if self.tun_pending.is_empty() {
                self.drain_sockets(tun, callbacks);
            }
            if let Some(error) = self.tun_write_error.take() {
                callbacks.report_exit(&error);
                break;
            }
            let timeouts = self.sessions.advance_timeouts();
            for (flow, sequence, acknowledgement) in timeouts.tcp_resets {
                self.write_tcp(
                    tun,
                    flow,
                    sequence,
                    acknowledgement,
                    0,
                    TcpFlags {
                        rst: true,
                        ..TcpFlags::default()
                    },
                    &[],
                );
            }
            for (flow, usage) in timeouts.usages {
                callbacks.usage(flow, usage);
            }
            for (flow, usage) in self.sessions.finish_closing() {
                callbacks.usage(flow, usage);
            }
            let current = self.statistics();
            stats[0].store(current.icmp, Ordering::Release);
            stats[1].store(current.udp, Ordering::Release);
            stats[2].store(current.tcp, Ordering::Release);
        }
        // A dead tunnel cannot safely resume an old stream. Drop every
        // protected socket deterministically before returning to JNI.
        self.clear();
        let current = self.statistics();
        stats[0].store(current.icmp, Ordering::Release);
        stats[1].store(current.udp, Ordering::Release);
        stats[2].store(current.tcp, Ordering::Release);
    }

    fn recheck_allowed(&mut self, tun: RawFd, callbacks: &mut impl Callbacks) {
        let mut finish_udp = Vec::new();
        let mut resets = Vec::new();
        for flow in self.sessions.flows() {
            let Some(session) = self.sessions.get_mut(flow) else {
                continue;
            };
            let (uid, active, protocol) = match session {
                Session::Icmp(icmp) => (icmp.uid, !icmp.stop, packet::ICMP),
                Session::Udp(udp) => (udp.uid, true, packet::UDP),
                Session::Tcp(tcp) => (
                    tcp.uid,
                    !matches!(tcp.state, TcpState::Closing),
                    packet::TCP,
                ),
            };
            if !active {
                continue;
            }
            let allowed = callbacks.allow(&PacketInfo {
                flow,
                flags: String::new(),
                data: String::new(),
                uid,
            });
            if allowed.is_some() {
                continue;
            }
            match session {
                Session::Icmp(icmp) => icmp.stop = true,
                Session::Udp(_) => finish_udp.push(flow),
                Session::Tcp(tcp) => {
                    let acknowledge = matches!(
                        tcp.state,
                        TcpState::Connecting
                            | TcpState::SocksHello
                            | TcpState::SocksAuthenticate
                            | TcpState::SocksConnect
                    );
                    resets.push((flow, tcp.local_sequence, tcp.remote_sequence, acknowledge));
                    tcp.state = TcpState::Closing;
                }
            }
            debug_assert_eq!(flow.protocol, protocol);
        }
        for flow in finish_udp {
            if let Some(usage) = self.sessions.finish_udp(flow)
                && (usage.sent != 0 || usage.received != 0)
            {
                callbacks.usage(flow, usage);
            }
        }
        for (flow, sequence, acknowledgement, acknowledge_flag) in resets {
            self.write_tcp(
                tun,
                flow,
                sequence,
                acknowledgement,
                0,
                TcpFlags {
                    rst: true,
                    ack: acknowledge_flag,
                    ..TcpFlags::default()
                },
                &[],
            );
        }
    }

    fn handle_tun_packet(&mut self, tun: RawFd, bytes: &[u8], callbacks: &mut impl Callbacks) {
        self.handle_tun_packet_inner(tun, bytes, callbacks, true);
    }

    fn handle_tun_packet_inner(
        &mut self,
        tun: RawFd,
        bytes: &[u8],
        callbacks: &mut impl Callbacks,
        capture: bool,
    ) {
        if capture && let Err(error) = self.pcap.write(bytes) {
            platform::log(&format!("pcap write failed: {error}"));
        }
        if bytes.first().is_some_and(|first| first >> 4 == 4)
            && !packet::ipv4_fixed_header_checksum_valid(bytes)
        {
            platform::log("discarding IPv4 packet with invalid fixed-header checksum");
            return;
        }
        let packet = match packet::parse(bytes) {
            Ok(packet) => packet,
            Err(packet::ParseError::Fragmented) => {
                if let Some(reassembled) = self.fragments.push(bytes) {
                    self.handle_tun_packet_inner(tun, &reassembled, callbacks, false);
                }
                return;
            }
            Err(error) => {
                platform::log(&format!("discarding invalid VPN packet: {error:?}"));
                return;
            }
        };
        if !packet::transport_checksum_valid(bytes, &packet) {
            platform::log("discarding VPN packet with invalid transport checksum");
            return;
        }
        self.handle_packet(tun, packet, callbacks);
    }

    // Policy is evaluated exactly once when a flow allocates state. Existing
    // sessions then use the socket and redirect chosen at admission.
    fn handle_packet(&mut self, tun: RawFd, packet: Packet<'_>, callbacks: &mut impl Callbacks) {
        let flow = packet.flow;
        if flow.version == packet::Version::V4
            && let Transport::Udp { payload } = packet.transport
            && (flow.source_port == 68 || flow.destination_port == 67)
            && dhcp::is_recognized(payload)
        {
            if let Some(reply) = dhcp::response(payload) {
                let destination = if flow.source.is_unspecified() {
                    IpAddr::V4(std::net::Ipv4Addr::BROADCAST)
                } else {
                    flow.source
                };
                let reply_flow = Flow {
                    source: IpAddr::V4(std::net::Ipv4Addr::new(10, 1, 10, 1)),
                    destination,
                    source_port: 67,
                    destination_port: 68,
                    ..flow
                };
                self.write_to_tun(tun, &packet::udp_packet(reply_flow, &reply));
            }
            return;
        }

        let existing_uid = match self.sessions.get_mut(flow) {
            Some(Session::Icmp(session)) => Some(session.uid),
            Some(Session::Udp(session)) => Some(session.uid),
            Some(Session::Tcp(session)) => Some(session.uid),
            None => None,
        };
        let (flags, new_session) = match packet.transport {
            Transport::Udp { .. } => (String::new(), self.sessions.get_mut(flow).is_none()),
            Transport::Tcp(header) => (
                header.flags.display(),
                header.flags.syn && self.sessions.get_mut(flow).is_none(),
            ),
            Transport::Icmp {
                kind,
                code,
                message: _,
            } => (
                format!("type {kind}/{code}"),
                self.sessions.active_icmp_flow(flow).is_none(),
            ),
            Transport::Other => (String::new(), false),
        };
        if new_session && self.sessions.active_len() >= self.max_sessions {
            return;
        }
        let uid = if new_session {
            callbacks.uid_for(flow)
        } else {
            existing_uid.unwrap_or(-1)
        };
        if self.socks5.is_some() && flow.protocol != packet::TCP {
            // Report the terminal decision before allow() can record a provisional success.
            if new_session {
                callbacks.log_blocked(
                    &PacketInfo {
                        flow,
                        flags,
                        data: "SOCKS5 requires TCP".into(),
                        uid,
                    },
                    None,
                    None,
                );
            }
            return;
        }
        let target = if new_session {
            let info = PacketInfo {
                flow,
                flags,
                data: String::new(),
                uid,
            };
            let Some(redirect) = callbacks.allow(&info) else {
                if let Transport::Tcp(header) = packet.transport {
                    let acknowledgement = header
                        .sequence
                        .wrapping_add(u32::try_from(header.payload.len()).unwrap_or(u32::MAX))
                        .wrapping_add(u32::from(header.flags.syn))
                        .wrapping_add(u32::from(header.flags.fin));
                    self.write_tcp(
                        tun,
                        flow,
                        header.acknowledgement,
                        acknowledgement,
                        0,
                        TcpFlags {
                            rst: true,
                            ack: true,
                            ..TcpFlags::default()
                        },
                        &[],
                    );
                }
                return;
            };
            redirect
        } else {
            Redirect {
                address: flow.destination,
                port: flow.destination_port,
                admitted_at_millis: 0,
            }
        };
        match packet.transport {
            Transport::Udp { payload } => {
                self.handle_udp(flow, target, uid, payload, callbacks);
            }
            Transport::Tcp(header) => {
                self.handle_tcp(tun, flow, target, uid, header, callbacks);
            }
            Transport::Icmp { kind, message, .. } => {
                self.handle_icmp(flow, kind, message, uid, callbacks);
            }
            Transport::Other => {}
        }
    }

    fn handle_icmp(
        &mut self,
        flow: Flow,
        kind: u8,
        message: &[u8],
        uid: i32,
        callbacks: &mut impl Callbacks,
    ) {
        let echo_request = is_echo_request(flow.version, kind);
        let Some(identifier) = message
            .get(4..6)
            .and_then(|id| id.try_into().ok())
            .map(u16::from_be_bytes)
        else {
            return;
        };
        if !echo_request {
            return;
        }
        // C's ICMP session lookup ignores icmp_id, retaining the identifier
        // from the first echo for this address pair.
        let session_flow = self.sessions.active_icmp_flow(flow).unwrap_or(flow);
        if matches!(self.sessions.get_mut(session_flow), Some(Session::Icmp(session)) if session.stop)
        {
            // The linked-list C implementation briefly retains this stopped
            // entry while adding a replacement. HashMap ownership makes the
            // replacement itself the observable equivalent.
            self.sessions.remove(session_flow);
        }
        if self.sessions.get_mut(session_flow).is_none() {
            if self.sessions.active_len() >= self.max_sessions {
                return;
            }
            let session = match IcmpSession::open(flow.destination, identifier, uid, |fd| {
                callbacks.protect_socket(fd)
            }) {
                Ok(session) => session,
                Err(error) => {
                    platform::log(&format!("ICMP socket setup failed: {error}"));
                    return;
                }
            };
            self.sessions.insert(session_flow, Session::Icmp(session));
        }
        let Some(Session::Icmp(session)) = self.sessions.get_mut(session_flow) else {
            return;
        };
        let mut forwarded = message.to_vec();
        forwarded[4..6].copy_from_slice(&(!identifier).to_be_bytes());
        forwarded[2..4].fill(0);
        if let Some(checksum) = packet::icmp_message_checksum(flow, &forwarded) {
            forwarded[2..4].copy_from_slice(&checksum.to_be_bytes());
        }
        let target = socket2::SockAddr::from(SocketAddr::new(flow.destination, 0));
        // C refreshes this timestamp immediately before `sendto`, including
        // when a nonblocking socket asks it to retry later.
        session.last_activity = Instant::now();
        match session.socket.send_to(&forwarded, &target) {
            Ok(_) => {}
            Err(error)
                if matches!(error.kind(), ErrorKind::WouldBlock | ErrorKind::Interrupted) => {}
            Err(error) => {
                platform::log(&format!("ICMP send failed: {error}"));
                session.stop = true;
            }
        }
    }

    fn handle_udp(
        &mut self,
        flow: Flow,
        target: Redirect,
        uid: i32,
        payload: &[u8],
        callbacks: &mut impl Callbacks,
    ) {
        if self.sessions.get_mut(flow).is_none() {
            if self.sessions.active_len() >= self.max_sessions {
                return;
            }
            let address = SocketAddr::new(target.address, target.port);
            let session = match UdpSession::open(
                address,
                flow.destination_port,
                |fd| callbacks.protect_socket(fd),
                uid,
            ) {
                Ok(session) => session,
                Err(error) => {
                    platform::log(&format!("UDP socket setup failed: {error}"));
                    return;
                }
            };
            self.sessions.insert(flow, Session::Udp(session));
        }
        let mut finish = false;
        if let Some(Session::Udp(session)) = self.sessions.get_mut(flow) {
            // C records the activity before `sendto`, including an EAGAIN
            // retry, and keeps the socket unconnected so replies from any
            // source remain visible to the VPN flow.
            session.last_activity = Instant::now();
            match session.socket.send_to(payload, session.target) {
                Ok(sent) => {
                    session.sent += sent as u64;
                }
                Err(error)
                    if matches!(error.kind(), ErrorKind::WouldBlock | ErrorKind::Interrupted) => {}
                // `handle_udp` moves the flow to UDP_FINISHING on a hard
                // sendto error; it does not call the Java error callback.
                Err(_) => finish = true,
            }
        }
        if finish
            && let Some(usage) = self.sessions.finish_udp(flow)
            && (usage.sent != 0 || usage.received != 0)
        {
            callbacks.usage(flow, usage);
        }
    }

    /// Validate a complete DNS response, report only allowed complete
    /// records, and replace answers whose question, owner, or CNAME target is
    /// blocked. `Err(())` means malformed and must not be forwarded.
    fn rewrite_dns_response(
        rcode: u8,
        flow: Flow,
        response: &[u8],
        uid: i32,
        callbacks: &mut impl Callbacks,
    ) -> Result<Option<Vec<u8>>, ()> {
        let Some(parsed) = dns::parse_response(response) else {
            return dns::truncated_response(response).map(Some).ok_or(());
        };
        let blocked = parsed.contains_service_binding
            || parsed
                .question
                .as_ref()
                .is_some_and(|(name, _)| callbacks.domain_blocked(name))
            || parsed
                .answer_names
                .iter()
                .any(|name| callbacks.domain_blocked(name))
            || parsed
                .cname_targets
                .iter()
                .any(|name| callbacks.domain_blocked(name));
        if !blocked {
            for record in &parsed.records {
                callbacks.dns_resolved(record, uid);
            }
            return Ok(None);
        }
        let reply = dns::blocked_response(response, rcode).ok_or(())?;
        if let Some((name, question_type)) = parsed.question.as_ref() {
            callbacks.log_blocked(
                &PacketInfo {
                    flow,
                    flags: String::new(),
                    data: format!("qtype {question_type} qname {name} rcode {rcode}"),
                    uid,
                },
                None,
                Some(name),
            );
        }
        Ok(Some(reply))
    }

    // TCP state transitions must remain ordered with packet emission; splitting
    // this routine would force aliasing the session table during socket I/O.
    #[allow(clippy::too_many_lines)]
    fn handle_tcp(
        &mut self,
        tun: RawFd,
        flow: Flow,
        target: Redirect,
        uid: i32,
        header: packet::TcpHeader<'_>,
        callbacks: &mut impl Callbacks,
    ) {
        // Urgent data is still ordinary in-band TCP payload for this stream
        // proxy; preserve it instead of dropping the complete segment.
        if header.flags.syn && self.sessions.get_mut(flow).is_none() {
            if self.sessions.active_len() >= self.max_sessions {
                return;
            }
            let local_sequence = match platform::secure_random_u32() {
                Ok(sequence) => sequence,
                Err(error) => {
                    platform::log(&format!("TCP random sequence setup failed: {error}"));
                    return;
                }
            };
            let address = SocketAddr::new(target.address, target.port);
            let proxy = self.socks5.clone();
            let connect_address = proxy.as_ref().map_or(address, |config| config.endpoint);
            let default_mss = packet::default_mss(flow.version);
            let mss = header.mss.unwrap_or(default_mss).clamp(1, default_mss);
            let window_scale = header.window_scale.unwrap_or(0).min(14);
            let session = match TcpSession::open(
                connect_address,
                |fd| callbacks.protect_socket(fd),
                uid,
                target.admitted_at_millis,
                local_sequence,
                header.sequence.wrapping_add(1),
                mss,
                window_scale,
                u32::from(header.window) << window_scale,
                window_scale,
                proxy.map(|config| crate::session::Socks5Session {
                    username: config.username,
                    password: config.password,
                    target: address,
                }),
            ) {
                Ok(session) => session,
                Err(error) => {
                    // `open_tcp_socket` returns without an RST on setup or
                    // connect failure so the peer can retry its SYN.
                    platform::log(&format!("TCP socket setup failed: {error}"));
                    return;
                }
            };
            self.sessions.insert(flow, Session::Tcp(session));
            return;
        }
        let Some(Session::Tcp(session)) = self.sessions.get_mut(flow) else {
            self.write_tcp(
                tun,
                flow,
                header.acknowledgement,
                0,
                0,
                TcpFlags {
                    rst: true,
                    ..TcpFlags::default()
                },
                &[],
            );
            return;
        };
        if matches!(session.state, TcpState::Closing) {
            let sequence = session.local_sequence;
            let acknowledgement = session.remote_sequence;
            let _ = session;
            self.write_tcp(
                tun,
                flow,
                sequence,
                acknowledgement,
                0,
                TcpFlags {
                    rst: true,
                    ..TcpFlags::default()
                },
                &[],
            );
            return;
        }
        // C does not refresh its session timer for a repeated SYN.
        if !header.flags.syn {
            session.last_activity = Instant::now();
        }
        // C clears this count for every packet from the tunnel; it charges the
        // headers of outstanding downstream packets against the peer window.
        session.unconfirmed = 0;
        session.send_window = u32::from(header.window) << session.send_scale;
        let mut tls_block = None;
        let mut quarantine_ack = None;
        if !header.payload.is_empty() {
            if session.remote_fin_shutdown {
                let sequence = session.local_sequence;
                let acknowledgement = session.remote_sequence;
                session.state = TcpState::Closing;
                let _ = session;
                self.write_tcp(
                    tun,
                    flow,
                    sequence,
                    acknowledgement,
                    0,
                    TcpFlags {
                        rst: true,
                        ..TcpFlags::default()
                    },
                    &[],
                );
                return;
            }
            let payload_sequence = header.sequence.wrapping_add(u32::from(header.flags.syn));
            session.queue(payload_sequence, header.payload, header.flags.psh);
            if !session.tls_inspected {
                let contiguous = contiguous_forward_bytes(session);
                match tls::parse_client_hello(&contiguous) {
                    tls::ClientHelloParse::NeedMore
                        if contiguous.len() <= tls::MAX_CLIENT_HELLO =>
                    {
                        // A split ClientHello can exceed the peer's initial
                        // congestion window. Acknowledge only bytes already in
                        // bounded quarantine while forward_sequence retains the
                        // upstream write cursor.
                        let end = session
                            .forward_sequence
                            .wrapping_add(u32::try_from(contiguous.len()).unwrap_or(u32::MAX));
                        if contiguous.len() != 0
                            && sequence_order(session.remote_sequence, end)
                                == SequenceOrdering::Less
                        {
                            session.remote_sequence = end;
                            quarantine_ack = Some((
                                session.local_sequence,
                                session.remote_sequence,
                                session.advertised_receive_window(),
                            ));
                        }
                    }
                    tls::ClientHelloParse::NeedMore => {
                        // A structurally valid TLS prefix beyond the bounded
                        // ClientHello size is rejected rather than silently
                        // reclassified as ordinary non-TLS traffic.
                        session.state = TcpState::Closing;
                        tls_block = Some(("TLS ClientHello too large", None));
                    }
                    tls::ClientHelloParse::NotClientHello => {
                        // Invalid input is not TLS. Release the first-seen
                        // queued bytes rather than stalling inspection.
                        session.tls_inspected = true;
                    }
                    tls::ClientHelloParse::Complete { server_name } => {
                        session.tls_inspected = true;
                        if let Some(sni) = server_name {
                            callbacks.dns_resolved(
                                &dns::ResolvedRecord {
                                    question: sni.clone(),
                                    answer_name: sni.clone(),
                                    resource: flow.destination,
                                    ttl: -1,
                                },
                                session.uid,
                            );
                            if callbacks.domain_blocked(&sni) {
                                session.state = TcpState::Closing;
                                tls_block = Some(("Blocked TLS hostname", Some(sni)));
                            }
                        }
                    }
                }
            }
        }
        if let Some((reason, hostname)) = tls_block {
            let sequence = session.local_sequence;
            let acknowledgement = session.remote_sequence;
            callbacks.log_blocked(
                &PacketInfo {
                    flow,
                    flags: header.flags.display(),
                    data: reason.into(),
                    uid: session.uid,
                },
                Some(session.admitted_at_millis),
                hostname.as_deref(),
            );
            self.write_tcp(
                tun,
                flow,
                sequence,
                acknowledgement,
                0,
                TcpFlags {
                    rst: true,
                    ack: true,
                    ..TcpFlags::default()
                },
                &[],
            );
            return;
        }
        if header.flags.rst {
            session.state = TcpState::Closing;
            return;
        }
        // A SYN for an existing flow is only logged by C; it does not advance
        // handshake state even if it also carries ACK.
        if header.flags.syn {
            return;
        }
        if header.flags.ack {
            match sequence_order(header.acknowledgement, session.local_sequence) {
                SequenceOrdering::Greater => {
                    session.state = TcpState::Closing;
                    let sequence = session.local_sequence;
                    let acknowledgement = session.remote_sequence;
                    let _ = session;
                    self.write_tcp(
                        tun,
                        flow,
                        sequence,
                        acknowledgement,
                        0,
                        TcpFlags {
                            rst: true,
                            ..TcpFlags::default()
                        },
                        &[],
                    );
                    return;
                }
                SequenceOrdering::Equal | SequenceOrdering::Less => {
                    if sequence_order(session.acknowledged, header.acknowledgement)
                        != SequenceOrdering::Greater
                    {
                        session.acknowledged = header.acknowledgement;
                    }
                }
            }
            if header.acknowledgement == session.local_sequence {
                match session.state {
                    TcpState::SynReceived => {
                        session.state = TcpState::Established;
                        let _ = platform::enable_tcp_keepalive(session.socket.as_raw_fd());
                    }
                    TcpState::LastAck => session.state = TcpState::Closing,
                    _ => {}
                }
            }
        }
        if header.flags.fin {
            let payload_sequence = header.sequence.wrapping_add(u32::from(header.flags.syn));
            session.pending_fin = Some(
                payload_sequence
                    .wrapping_add(u32::try_from(header.payload.len()).unwrap_or(u32::MAX)),
            );
        }
        let fin = consume_pending_fin(session);
        let _ = session;
        if let Some((sequence, acknowledgement, window)) = quarantine_ack {
            self.write_tcp(
                tun,
                flow,
                sequence,
                acknowledgement,
                window,
                TcpFlags {
                    ack: true,
                    ..TcpFlags::default()
                },
                &[],
            );
        }
        if let Some((sequence, acknowledgement, window)) = fin {
            self.write_tcp(
                tun,
                flow,
                sequence,
                acknowledgement,
                window,
                TcpFlags {
                    ack: true,
                    ..TcpFlags::default()
                },
                &[],
            );
        }
    }

    // A single drain owns the session-table iteration, preserving bounded
    // fairness across ICMP, UDP, TCP and SOCKS5 without aliasing sessions.
    #[allow(clippy::too_many_lines)]
    fn drain_sockets(&mut self, tun: RawFd, callbacks: &mut impl Callbacks) {
        let mut packets = Vec::new();
        let mut finish_udp = Vec::new();
        let dns_rcode = self.dns_rcode;
        for (flow, session) in self.sessions.icmp_sessions_mut() {
            if !matches!(platform::readable(session.socket.as_raw_fd()), Ok(true)) {
                continue;
            }
            let mut buffer = vec![0_u8; socket_datagram_limit(flow.version)];
            match platform::read(session.socket.as_raw_fd(), &mut buffer) {
                Ok(length) if length >= 6 => {
                    buffer.truncate(length);
                    buffer[4..6].copy_from_slice(&session.identifier.to_be_bytes());
                    if let Some(reply) = packet::icmp_reply(*flow, &buffer) {
                        session.last_activity = Instant::now();
                        packets.push(reply);
                    }
                }
                // Datagram sockets reporting EOF are terminal in C too.
                Ok(0) => session.stop = true,
                Ok(_) => {}
                Err(error)
                    if matches!(error.kind(), ErrorKind::WouldBlock | ErrorKind::Interrupted) => {}
                Err(error) => {
                    platform::log(&format!("ICMP receive failed: {error}"));
                    session.stop = true;
                }
            }
        }
        for (flow, session) in self.sessions.udp_sessions_mut() {
            // UDP_YIELD in C bounds one ready socket to ten datagrams before
            // returning to the rest of the event loop.
            for _ in 0..10 {
                if !matches!(platform::readable(session.socket.as_raw_fd()), Ok(true)) {
                    break;
                }
                let mut buffer = vec![0_u8; session.receive_limit];
                match session.socket.recv_from(&mut buffer) {
                    Ok((length, source)) => {
                        if !session.accepts_reply_from(source) {
                            continue;
                        }
                        session.received += length as u64;
                        session.last_activity = Instant::now();
                        let mut response = buffer[..length].to_vec();
                        if flow.destination_port == 53 {
                            match Self::rewrite_dns_response(
                                dns_rcode,
                                *flow,
                                &response,
                                session.uid,
                                callbacks,
                            ) {
                                Ok(Some(reply)) => response = reply,
                                Ok(None) => {}
                                Err(()) => continue,
                            }
                        }
                        packets.push(packet::udp_reply(*flow, &response));
                        // C changes DNS sessions to UDP_FINISHING after their
                        // first response, then retains UDP_CLOSED for one minute.
                        if flow.destination_port == 53 {
                            finish_udp.push(*flow);
                            break;
                        }
                    }
                    Err(error)
                        if matches!(
                            error.kind(),
                            ErrorKind::WouldBlock | ErrorKind::Interrupted
                        ) =>
                    {
                        break;
                    }
                    Err(error) => {
                        platform::log(&format!("UDP receive failed: {error}"));
                        finish_udp.push(*flow);
                        break;
                    }
                }
            }
        }
        for (flow, session) in self.sessions.tcp_sessions_mut() {
            if session.state == TcpState::Connecting {
                match platform::writable(session.socket.as_raw_fd()) {
                    Ok(false) => continue,
                    Err(error) => {
                        packets.push(packet::tcp_reply(
                            *flow,
                            session.local_sequence,
                            session.remote_sequence,
                            0,
                            TcpFlags {
                                rst: true,
                                ack: true,
                                ..TcpFlags::default()
                            },
                            &[],
                        ));
                        session.state = TcpState::Closing;
                        platform::log(&format!("TCP connect poll failed: {error}"));
                        continue;
                    }
                    Ok(true) => {}
                }
                match platform::socket_error(session.socket.as_raw_fd()) {
                    Ok(None) => {
                        if session.socks5.is_some() {
                            session.state = TcpState::SocksHello;
                            write_socks_hello(session);
                        } else {
                            packets.push(syn_ack(*flow, session));
                        }
                    }
                    Ok(Some(error)) => {
                        packets.push(packet::tcp_reply(
                            *flow,
                            session.local_sequence,
                            session.remote_sequence,
                            0,
                            TcpFlags {
                                rst: true,
                                ack: true,
                                ..TcpFlags::default()
                            },
                            &[],
                        ));
                        session.state = TcpState::Closing;
                        platform::log(&format!(
                            "TCP connect failed: {}",
                            io::Error::from_raw_os_error(error)
                        ));
                    }
                    Err(error) => {
                        packets.push(packet::tcp_reply(
                            *flow,
                            session.local_sequence,
                            session.remote_sequence,
                            0,
                            TcpFlags {
                                rst: true,
                                ack: true,
                                ..TcpFlags::default()
                            },
                            &[],
                        ));
                        session.state = TcpState::Closing;
                        platform::log(&format!("TCP connect status failed: {error}"));
                    }
                }
                continue;
            }
            if matches!(
                session.state,
                TcpState::SocksHello | TcpState::SocksAuthenticate | TcpState::SocksConnect
            ) {
                match flush_socks_write(session) {
                    Ok(false) => continue,
                    Ok(true) => {}
                    Err(error) => {
                        packets.push(packet::tcp_reply(
                            *flow,
                            session.local_sequence,
                            session.remote_sequence,
                            0,
                            TcpFlags {
                                rst: true,
                                ack: true,
                                ..TcpFlags::default()
                            },
                            &[],
                        ));
                        session.state = TcpState::Closing;
                        platform::log(&format!("SOCKS5 write failed: {error}"));
                        continue;
                    }
                }
                match progress_socks5(session, *flow) {
                    Ok(true) => packets.push(syn_ack(*flow, session)),
                    Ok(false) => {}
                    Err(error) => {
                        packets.push(packet::tcp_reply(
                            *flow,
                            session.local_sequence,
                            session.remote_sequence,
                            0,
                            TcpFlags {
                                rst: true,
                                ack: true,
                                ..TcpFlags::default()
                            },
                            &[],
                        ));
                        session.state = TcpState::Closing;
                        platform::log(&format!("SOCKS5 negotiation failed: {error}"));
                    }
                }
                continue;
            }
            if !matches!(
                session.state,
                TcpState::Established | TcpState::CloseWait | TcpState::FinWait1
            ) {
                continue;
            }
            let mut acknowledged = false;
            let mut reset = false;
            while session.tls_inspected {
                let expected = session.forward_sequence;
                let mut complete = None;
                let write_result = {
                    let Some(segment) = session.forward.get_mut(&expected) else {
                        break;
                    };
                    let result = platform::send_tcp(
                        session.socket.as_raw_fd(),
                        &segment.data[segment.sent..],
                        !segment.psh,
                    );
                    match result {
                        Ok(0) => Err(io::Error::new(
                            ErrorKind::WriteZero,
                            "upstream TCP send made no progress",
                        )),
                        Ok(sent) => {
                            segment.sent += sent;
                            complete =
                                (segment.sent == segment.data.len()).then_some(segment.data.len());
                            Ok(sent)
                        }
                        Err(error) => Err(error),
                    }
                };
                match write_result {
                    Ok(sent) => {
                        session.sent += sent as u64;
                        acknowledged = true;
                        if let Some(length) = complete {
                            session.forward.remove(&expected);
                            session.forward_sequence = session
                                .forward_sequence
                                .wrapping_add(u32::try_from(length).unwrap_or(u32::MAX));
                            if sequence_order(session.remote_sequence, session.forward_sequence)
                                == SequenceOrdering::Less
                            {
                                session.remote_sequence = session.forward_sequence;
                            }
                        } else {
                            break;
                        }
                    }
                    Err(error)
                        if matches!(
                            error.kind(),
                            ErrorKind::WouldBlock | ErrorKind::Interrupted
                        ) =>
                    {
                        break;
                    }
                    Err(_) => {
                        session.state = TcpState::Closing;
                        reset = true;
                        break;
                    }
                }
            }
            if reset {
                packets.push(packet::tcp_reply(
                    *flow,
                    session.local_sequence,
                    session.remote_sequence,
                    0,
                    TcpFlags {
                        rst: true,
                        ..TcpFlags::default()
                    },
                    &[],
                ));
                continue;
            }
            let previous_window = session.receive_window;
            session.refresh_receive_window();
            if acknowledged || (previous_window == 0 && session.receive_window > 0) {
                packets.push(packet::tcp_reply(
                    *flow,
                    session.local_sequence,
                    session.remote_sequence,
                    session.advertised_receive_window(),
                    TcpFlags {
                        ack: true,
                        ..TcpFlags::default()
                    },
                    &[],
                ));
            }
            if let Some((sequence, acknowledgement, window)) = consume_pending_fin(session) {
                packets.push(packet::tcp_reply(
                    *flow,
                    sequence,
                    acknowledgement,
                    window,
                    TcpFlags {
                        ack: true,
                        ..TcpFlags::default()
                    },
                    &[],
                ));
            }
            let mut available_window = session.available_send_window();
            if available_window == 0 {
                let now = Instant::now();
                if session
                    .last_keep_alive
                    .is_none_or(|last| now.duration_since(last).as_millis() >= 100)
                {
                    packets.push(packet::tcp_reply(
                        *flow,
                        session.local_sequence.wrapping_sub(1),
                        session.remote_sequence,
                        session.advertised_receive_window(),
                        TcpFlags {
                            ack: true,
                            ..TcpFlags::default()
                        },
                        &[],
                    ));
                    session.last_keep_alive = Some(now);
                }
            }
            let mut read_error = false;
            if !session.upstream_eof && available_window != 0 {
                let read_limit = usize::try_from(available_window)
                    .unwrap_or(MTU)
                    .min(usize::from(session.mss))
                    .min(usize::from(packet::default_mss(flow.version)))
                    .max(1);
                let mut buffer = vec![0_u8; read_limit];
                match session.socket.read(&mut buffer) {
                    Ok(0) => {
                        session.upstream_eof = true;
                        // A partial length-prefixed DNS message is not a
                        // response and must never be forwarded raw.
                        session.dns_response.clear();
                    }
                    Ok(length) => {
                        session.received += length as u64;
                        session.last_activity = Instant::now();
                        let response = if flow.destination_port == 53 {
                            session.dns_response.extend_from_slice(&buffer[..length]);
                            rewrite_dns_tcp_frames(
                                &mut session.dns_response,
                                dns_rcode,
                                *flow,
                                session.uid,
                                callbacks,
                            )
                        } else {
                            buffer[..length].to_vec()
                        };
                        session.pending_downstream.extend(response);
                    }
                    Err(error)
                        if matches!(
                            error.kind(),
                            ErrorKind::WouldBlock | ErrorKind::Interrupted
                        ) => {}
                    Err(_) => read_error = true,
                }
            }
            if read_error {
                session.state = TcpState::Closing;
                packets.push(packet::tcp_reply(
                    *flow,
                    session.local_sequence,
                    session.remote_sequence,
                    0,
                    TcpFlags {
                        rst: true,
                        ..TcpFlags::default()
                    },
                    &[],
                ));
                continue;
            }
            while available_window != 0 && !session.pending_downstream.is_empty() {
                let length = session
                    .pending_downstream
                    .len()
                    .min(usize::try_from(available_window).unwrap_or(usize::MAX))
                    .min(usize::from(session.mss))
                    .min(usize::from(packet::default_mss(flow.version)));
                if length == 0 {
                    break;
                }
                let payload: Vec<_> = session.pending_downstream.drain(..length).collect();
                packets.push(packet::tcp_reply(
                    *flow,
                    session.local_sequence,
                    session.remote_sequence,
                    session.advertised_receive_window(),
                    TcpFlags {
                        ack: true,
                        psh: true,
                        ..TcpFlags::default()
                    },
                    &payload,
                ));
                let length = u32::try_from(payload.len()).unwrap_or(u32::MAX);
                session.local_sequence = session.local_sequence.wrapping_add(length);
                session.unconfirmed = session.unconfirmed.saturating_add(1);
                available_window = available_window.saturating_sub(length);
            }
            if session.upstream_eof
                && session.pending_downstream.is_empty()
                && !session.downstream_fin_written
            {
                packets.push(packet::tcp_reply(
                    *flow,
                    session.local_sequence,
                    session.remote_sequence,
                    session.advertised_receive_window(),
                    TcpFlags {
                        ack: true,
                        fin: true,
                        ..TcpFlags::default()
                    },
                    &[],
                ));
                session.local_sequence = session.local_sequence.wrapping_add(1);
                session.downstream_fin_written = true;
                session.state = match session.state {
                    TcpState::Established => TcpState::FinWait1,
                    TcpState::CloseWait => TcpState::LastAck,
                    state => state,
                };
            }
        }
        for packet in packets {
            self.write_to_tun(tun, &packet);
        }
        for flow in finish_udp {
            if let Some(usage) = self.sessions.finish_udp(flow)
                && (usage.sent != 0 || usage.received != 0)
            {
                callbacks.usage(flow, usage);
            }
        }
    }

    // TCP's seven wire fields are kept adjacent at the packet boundary.
    #[allow(clippy::too_many_arguments)]
    fn write_tcp(
        &mut self,
        tun: RawFd,
        flow: Flow,
        sequence: u32,
        acknowledgement: u32,
        window: u16,
        flags: TcpFlags,
        payload: &[u8],
    ) {
        self.write_to_tun(
            tun,
            &packet::tcp_reply(flow, sequence, acknowledgement, window, flags, payload),
        );
    }

    fn write_to_tun(&mut self, tun: RawFd, packet: &[u8]) {
        if self.tun_write_error.is_some() {
            return;
        }
        if !self.tun_pending.is_empty() {
            self.queue_tun_packet(packet);
            return;
        }
        match write_packet(tun, packet) {
            Ok(()) => self.record_tun_packet(packet),
            Err(error) if error.kind() == ErrorKind::WouldBlock => {
                self.queue_tun_packet(packet);
            }
            Err(error) => {
                self.tun_write_error = Some(format!("VPN tunnel write failed: {error}"));
                platform::log(
                    self.tun_write_error
                        .as_deref()
                        .unwrap_or("VPN tunnel write failed"),
                );
            }
        }
    }

    fn queue_tun_packet(&mut self, packet: &[u8]) {
        if self.tun_pending_bytes.saturating_add(packet.len()) > TUN_PENDING_HIGH_WATER {
            self.tun_write_error = Some(format!(
                "VPN tunnel write backlog exceeded {TUN_PENDING_HIGH_WATER} bytes"
            ));
            platform::log(
                self.tun_write_error
                    .as_deref()
                    .unwrap_or("VPN tunnel overflow"),
            );
            return;
        }
        self.tun_pending_bytes += packet.len();
        self.tun_pending.push_back(packet.to_vec());
        self.record_tun_packet(packet);
    }

    fn flush_tun_queue(&mut self, tun: RawFd) {
        if self.tun_write_error.is_some() {
            return;
        }
        while let Some(packet) = self.tun_pending.front() {
            match write_packet(tun, packet) {
                Ok(()) => {
                    self.tun_pending_bytes = self.tun_pending_bytes.saturating_sub(packet.len());
                    self.tun_pending.pop_front();
                }
                Err(error) if error.kind() == ErrorKind::WouldBlock => break,
                Err(error) => {
                    self.tun_write_error = Some(format!("VPN tunnel write failed: {error}"));
                    platform::log(
                        self.tun_write_error
                            .as_deref()
                            .unwrap_or("VPN tunnel write failed"),
                    );
                    break;
                }
            }
        }
    }

    fn record_tun_packet(&mut self, packet: &[u8]) {
        if let Err(error) = self.pcap.write(packet) {
            platform::log(&format!("pcap write failed: {error}"));
        }
    }
}

fn contiguous_forward_bytes(session: &TcpSession) -> Vec<u8> {
    let mut position = session.forward_sequence;
    let mut bytes = Vec::new();
    // Inspection must never turn a large or fragmented input stream into
    // unbounded CPU/copy work. 64 KiB is the protocol bound; a small tail
    // allowance lets the parser observe that an otherwise valid prefix crossed
    // it instead of mistaking the input for non-TLS.
    while bytes.len() <= tls::MAX_CLIENT_HELLO + 512 {
        let Some(segment) = session.forward.get(&position) else {
            break;
        };
        bytes.extend_from_slice(&segment.data);
        position = position.wrapping_add(u32::try_from(segment.data.len()).unwrap_or(u32::MAX));
    }
    bytes
}

fn consume_pending_fin(session: &mut TcpSession) -> Option<(u32, u32, u16)> {
    let pending = session.pending_fin?;
    if pending != session.forward_sequence {
        return None;
    }
    session.pending_fin.take();
    session.forward_sequence = session.forward_sequence.wrapping_add(1);
    session.remote_sequence = if session.remote_sequence == pending {
        session.remote_sequence.wrapping_add(1)
    } else {
        session.remote_sequence
    };
    if !session.remote_fin_shutdown {
        let _ = session.socket.shutdown(Shutdown::Write);
        session.remote_fin_shutdown = true;
    }
    session.state = match session.state {
        TcpState::Established => TcpState::CloseWait,
        TcpState::FinWait1 if session.acknowledged == session.local_sequence => TcpState::Closing,
        TcpState::FinWait1 => TcpState::LastAck,
        state => state,
    };
    Some((
        session.local_sequence,
        session.remote_sequence,
        session.advertised_receive_window(),
    ))
}

#[cfg(test)]
mod tests {
    use std::{
        io::{ErrorKind, Read, Write},
        net::{IpAddr, Ipv4Addr, SocketAddr, TcpListener, TcpStream},
        os::fd::AsRawFd,
        os::unix::net::UnixStream,
        sync::mpsc,
        thread,
    };

    use super::*;
    use crate::packet::{Packet, TcpHeader, Version};

    #[derive(Default)]
    struct TestCallbacks {
        block_domains: bool,
        deny_all: bool,
        blocked: Vec<(PacketInfo, Option<i64>, Option<String>)>,
        allowed_packets: Vec<PacketInfo>,
        resolved_records: Vec<dns::ResolvedRecord>,
        exits: Vec<String>,
    }

    impl Callbacks for TestCallbacks {
        fn uid_for(&mut self, _flow: Flow) -> i32 {
            42
        }

        fn allow(&mut self, packet: &PacketInfo) -> Option<Redirect> {
            self.allowed_packets.push(packet.clone());
            if self.deny_all {
                return None;
            }
            Some(Redirect {
                address: packet.flow.destination,
                port: packet.flow.destination_port,
                admitted_at_millis: 12345,
            })
        }

        fn domain_blocked(&mut self, _name: &str) -> bool {
            self.block_domains
        }

        fn log_blocked(
            &mut self,
            packet: &PacketInfo,
            syn_time_millis: Option<i64>,
            hostname: Option<&str>,
        ) {
            self.blocked
                .push((packet.clone(), syn_time_millis, hostname.map(str::to_owned)));
        }

        fn dns_resolved(&mut self, record: &dns::ResolvedRecord, _uid: i32) {
            self.resolved_records.push(record.clone());
        }

        fn protect_socket(&mut self, _fd: RawFd) -> io::Result<()> {
            Ok(())
        }

        fn usage(&mut self, _flow: Flow, _usage: Usage) {}

        fn report_exit(&mut self, message: &str) {
            self.exits.push(message.to_owned());
        }
    }

    fn flow(protocol: u8, destination: IpAddr, destination_port: u16) -> Flow {
        Flow {
            version: Version::V4,
            protocol,
            source: IpAddr::V4(Ipv4Addr::new(10, 0, 0, 2)),
            destination,
            source_port: 42000,
            destination_port,
        }
    }

    fn tcp_packet(
        flow: Flow,
        sequence: u32,
        acknowledgement: u32,
        flags: TcpFlags,
        payload: &[u8],
    ) -> Packet<'_> {
        Packet {
            flow,
            transport: Transport::Tcp(TcpHeader {
                sequence,
                acknowledgement,
                window: u16::MAX,
                flags,
                payload,
                mss: if flags.syn { Some(1460) } else { None },
                window_scale: if flags.syn { Some(0) } else { None },
            }),
        }
    }

    struct TcpFixture {
        engine: Engine,
        callbacks: TestCallbacks,
        tun: UnixStream,
        peer: UnixStream,
        listener: TcpListener,
        flow: Flow,
        client_sequence: u32,
        local_sequence: u32,
    }

    fn read_tunnel(fixture: &mut TcpFixture, predicate: impl Fn(&Packet<'_>) -> bool) -> Vec<u8> {
        let mut reply = [0_u8; MTU];
        for _ in 0..2_000 {
            fixture
                .engine
                .drain_sockets(fixture.tun.as_raw_fd(), &mut fixture.callbacks);
            match fixture.peer.read(&mut reply) {
                Ok(length) => {
                    let bytes = reply[..length].to_vec();
                    if let Ok(packet) = packet::parse(&bytes)
                        && predicate(&packet)
                    {
                        return bytes;
                    }
                }
                Err(error) if error.kind() == ErrorKind::WouldBlock => thread::yield_now(),
                Err(error) => panic!("tunnel read failed: {error}"),
            }
        }
        panic!("timed out waiting for tunnel packet");
    }

    fn open_tcp_fixture() -> TcpFixture {
        let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).expect("listener");
        listener
            .set_nonblocking(true)
            .expect("nonblocking listener");
        let port = listener.local_addr().expect("listener address").port();
        let (tun, peer) = UnixStream::pair().expect("tunnel pair");
        peer.set_nonblocking(true).expect("nonblocking peer");
        let flow = flow(packet::TCP, IpAddr::V4(Ipv4Addr::LOCALHOST), port);
        let mut fixture = TcpFixture {
            engine: Engine::new(),
            callbacks: TestCallbacks::default(),
            tun,
            peer,
            listener,
            flow,
            client_sequence: 101,
            local_sequence: 0,
        };
        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                flow,
                100,
                0,
                TcpFlags {
                    syn: true,
                    ..TcpFlags::default()
                },
                &[],
            ),
            &mut fixture.callbacks,
        );
        let syn_ack = read_tunnel(&mut fixture, |packet| {
            matches!(
                packet.transport,
                Transport::Tcp(TcpHeader {
                    flags: TcpFlags {
                        syn: true,
                        ack: true,
                        ..
                    },
                    ..
                })
            )
        });
        let syn_ack = packet::parse(&syn_ack).expect("SYN/ACK packet");
        let Transport::Tcp(header) = syn_ack.transport else {
            panic!("expected TCP SYN/ACK");
        };
        fixture.local_sequence = header.sequence.wrapping_add(1);
        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                flow,
                fixture.client_sequence,
                fixture.local_sequence,
                TcpFlags {
                    ack: true,
                    ..TcpFlags::default()
                },
                &[],
            ),
            &mut fixture.callbacks,
        );
        fixture
    }

    fn accept_server(fixture: &TcpFixture) -> TcpStream {
        loop {
            match fixture.listener.accept() {
                Ok((stream, _)) => {
                    stream.set_nonblocking(true).expect("nonblocking server");
                    return stream;
                }
                Err(error) if error.kind() == ErrorKind::WouldBlock => thread::yield_now(),
                Err(error) => panic!("accept failed: {error}"),
            }
        }
    }

    fn tls_hello(host: &[u8]) -> Vec<u8> {
        let extension_length = 2 + 1 + 2 + host.len();
        let extensions_length = 4 + extension_length + 4;
        let handshake_length = 2 + 32 + 1 + 2 + 2 + 1 + 1 + 2 + extensions_length;
        let record_length = 1 + 3 + handshake_length;
        let mut hello = vec![22, 3, 3];
        hello.extend_from_slice(&(record_length as u16).to_be_bytes());
        hello.push(1);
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
        hello.extend_from_slice(&[0, 10, 0, 0]);
        hello
    }

    #[test]
    fn accepts_the_correct_echo_request_type_for_each_ip_version() {
        assert!(is_echo_request(Version::V4, 8));
        assert!(!is_echo_request(Version::V4, 128));
        assert!(is_echo_request(Version::V6, 128));
        assert!(!is_echo_request(Version::V6, 8));
    }

    #[test]
    fn udp_dns_is_policy_admitted_and_denial_allocates_nothing() {
        let (tun, _peer) = UnixStream::pair().expect("tunnel pair");
        let dns_flow = flow(packet::UDP, IpAddr::V4(Ipv4Addr::new(8, 8, 8, 8)), 53);
        let payload = [0_u8; 12];
        let mut engine = Engine::new();
        let mut callbacks = TestCallbacks {
            deny_all: true,
            ..TestCallbacks::default()
        };
        engine.handle_packet(
            tun.as_raw_fd(),
            Packet {
                flow: dns_flow,
                transport: Transport::Udp { payload: &payload },
            },
            &mut callbacks,
        );
        assert_eq!(callbacks.allowed_packets.len(), 1);
        assert!(engine.sessions.get_mut(dns_flow).is_none());

        callbacks.deny_all = false;
        engine.handle_packet(
            tun.as_raw_fd(),
            Packet {
                flow: dns_flow,
                transport: Transport::Udp { payload: &payload },
            },
            &mut callbacks,
        );
        assert_eq!(callbacks.allowed_packets.len(), 2);
        assert!(matches!(
            engine.sessions.get_mut(dns_flow),
            Some(Session::Udp(_))
        ));
    }

    #[test]
    fn socks_configuration_rejects_non_tcp_allocation() {
        let (tun, _peer) = UnixStream::pair().expect("tunnel pair");
        let dns_flow = flow(packet::UDP, IpAddr::V4(Ipv4Addr::new(8, 8, 8, 8)), 53);
        let mut engine = Engine::new();
        engine.configure_socks5(Some(Socks5Config {
            endpoint: SocketAddr::new(IpAddr::V4(Ipv4Addr::LOCALHOST), 1080),
            username: String::new(),
            password: String::new(),
        }));
        let mut callbacks = TestCallbacks::default();
        engine.handle_packet(
            tun.as_raw_fd(),
            Packet {
                flow: dns_flow,
                transport: Transport::Udp { payload: &[0; 12] },
            },
            &mut callbacks,
        );
        assert!(callbacks.allowed_packets.is_empty());
        assert_eq!(callbacks.blocked.len(), 1);
        let (block, syn_time, hostname) = &callbacks.blocked[0];
        assert_eq!(block.flow, dns_flow);
        assert_eq!(block.uid, 42);
        assert_eq!(block.data, "SOCKS5 requires TCP");
        assert!(syn_time.is_none() && hostname.is_none());
        assert!(engine.sessions.get_mut(dns_flow).is_none());
    }

    #[test]
    fn dhcp_reply_is_ipv4_local_and_allocates_no_session() {
        let (tun, mut peer) = UnixStream::pair().expect("tunnel pair");
        let dhcp_flow = Flow {
            version: Version::V4,
            protocol: packet::UDP,
            source: IpAddr::V4(Ipv4Addr::UNSPECIFIED),
            destination: IpAddr::V4(Ipv4Addr::BROADCAST),
            source_port: 68,
            destination_port: 67,
        };
        let mut request = vec![0_u8; 300];
        request[0] = 1;
        request[1] = 1;
        request[2] = 6;
        request[236..240].copy_from_slice(&[99, 130, 83, 99]);
        let mut engine = Engine::new();
        engine.handle_packet(
            tun.as_raw_fd(),
            Packet {
                flow: dhcp_flow,
                transport: Transport::Udp { payload: &request },
            },
            &mut TestCallbacks::default(),
        );
        let mut reply = [0_u8; MTU];
        let length = peer.read(&mut reply).expect("DHCP reply");
        let packet = packet::parse(&reply[..length]).expect("parsed DHCP reply");
        assert_eq!(packet.flow.source, IpAddr::V4(Ipv4Addr::new(10, 1, 10, 1)));
        assert_eq!(packet.flow.destination, IpAddr::V4(Ipv4Addr::BROADCAST));
        assert!(engine.sessions.get_mut(dhcp_flow).is_none());
    }

    #[test]
    fn rewrites_blocked_dns_and_drops_malformed_dns() {
        let dns = [
            0x12, 0x34, 0x81, 0x80, 0, 1, 0, 1, 0, 0, 0, 0, 3, b'w', b'w', b'w', 7, b'e', b'x',
            b'a', b'm', b'p', b'l', b'e', 3, b'c', b'o', b'm', 0, 0, 1, 0, 1, 0xc0, 0x0c, 0, 1, 0,
            1, 0, 0, 0, 60, 0, 4, 93, 184, 216, 34,
        ];
        let dns_flow = flow(packet::UDP, IpAddr::V4(Ipv4Addr::new(8, 8, 8, 8)), 53);
        let mut callbacks = TestCallbacks {
            block_domains: true,
            ..TestCallbacks::default()
        };
        let replacement = Engine::rewrite_dns_response(3, dns_flow, &dns, 42, &mut callbacks)
            .expect("valid DNS")
            .expect("blocked DNS response");
        assert_eq!(replacement.len(), 33);
        assert_eq!(&replacement[6..12], &[0; 6]);
        assert_eq!(callbacks.blocked.len(), 1);
        assert!(callbacks.resolved_records.is_empty());

        let malformed = &dns[..dns.len() - 1];
        assert!(Engine::rewrite_dns_response(3, dns_flow, malformed, 42, &mut callbacks).is_err());
    }

    #[test]
    fn rewrites_tcp_dns_frames_whose_length_changes_and_retains_partial_frames() {
        let dns = [
            0x12, 0x34, 0x81, 0x80, 0, 1, 0, 1, 0, 0, 0, 0, 3, b'w', b'w', b'w', 7, b'e', b'x',
            b'a', b'm', b'p', b'l', b'e', 3, b'c', b'o', b'm', 0, 0, 1, 0, 1, 0xc0, 0x0c, 0, 1, 0,
            1, 0, 0, 0, 60, 0, 4, 93, 184, 216, 34,
        ];
        let dns_flow = flow(packet::TCP, IpAddr::V4(Ipv4Addr::new(8, 8, 8, 8)), 53);
        let mut callbacks = TestCallbacks {
            block_domains: true,
            ..TestCallbacks::default()
        };
        let mut frames = Vec::new();
        frames.extend_from_slice(&(dns.len() as u16).to_be_bytes());
        frames.extend_from_slice(&dns);
        frames.extend_from_slice(&[0, 5, 1, 2]);
        let output = rewrite_dns_tcp_frames(&mut frames, 3, dns_flow, 42, &mut callbacks);
        assert_eq!(output.len(), 2 + 33);
        assert_eq!(&output[..2], &33_u16.to_be_bytes());
        assert_eq!(frames, [0, 5, 1, 2]);
    }

    #[test]
    fn zero_window_probe_uses_previous_local_sequence_and_normal_remote_ack() {
        let mut fixture = open_tcp_fixture();
        let _server = accept_server(&fixture);
        let Some(Session::Tcp(session)) = fixture.engine.sessions.get_mut(fixture.flow) else {
            panic!("missing TCP session");
        };
        session.acknowledged = session.local_sequence;
        session.send_window = 0;
        fixture
            .engine
            .drain_sockets(fixture.tun.as_raw_fd(), &mut fixture.callbacks);
        let bytes = read_tunnel(&mut fixture, |packet| {
            matches!(
                packet.transport,
                Transport::Tcp(TcpHeader {
                    flags: TcpFlags { ack: true, fin: false, .. },
                    payload,
                    ..
                }) if payload.is_empty()
            )
        });
        let packet = packet::parse(&bytes).expect("probe packet");
        let Transport::Tcp(header) = packet.transport else {
            panic!("expected TCP probe");
        };
        assert_eq!(header.sequence, fixture.local_sequence.wrapping_sub(1));
        assert_eq!(header.acknowledgement, fixture.client_sequence);
    }

    #[test]
    fn downstream_bytes_are_sent_before_fin_and_half_close_completes() {
        let mut fixture = open_tcp_fixture();
        let mut server = accept_server(&fixture);
        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                fixture.flow,
                fixture.client_sequence,
                fixture.local_sequence,
                TcpFlags {
                    ack: true,
                    psh: true,
                    ..TcpFlags::default()
                },
                b"in",
            ),
            &mut fixture.callbacks,
        );
        let mut upstream = [0_u8; 2];
        for _ in 0..2_000 {
            fixture
                .engine
                .drain_sockets(fixture.tun.as_raw_fd(), &mut fixture.callbacks);
            match server.read_exact(&mut upstream) {
                Ok(()) => break,
                Err(error) if error.kind() == ErrorKind::WouldBlock => thread::yield_now(),
                Err(error) => panic!("upstream data failed: {error}"),
            }
        }
        assert_eq!(&upstream, b"in");
        fixture.client_sequence = fixture.client_sequence.wrapping_add(2);
        let _ = read_tunnel(&mut fixture, |packet| {
            matches!(
                packet.transport,
                Transport::Tcp(TcpHeader {
                    acknowledgement: 103,
                    ..
                })
            )
        });

        server.write_all(b"ok").expect("server write");
        let downstream = read_tunnel(&mut fixture, |packet| {
            matches!(
                packet.transport,
                Transport::Tcp(TcpHeader { payload, .. }) if payload == b"ok"
            )
        });
        let downstream = packet::parse(&downstream).expect("downstream packet");
        let Transport::Tcp(downstream_header) = downstream.transport else {
            panic!("expected downstream TCP");
        };
        assert_eq!(downstream_header.payload, b"ok");
        drop(server);
        let fin = read_tunnel(&mut fixture, |packet| {
            matches!(
                packet.transport,
                Transport::Tcp(TcpHeader {
                    flags: TcpFlags {
                        fin: true,
                        ack: true,
                        ..
                    },
                    ..
                })
            )
        });
        let fin = packet::parse(&fin).expect("FIN packet");
        let Transport::Tcp(fin_header) = fin.transport else {
            panic!("expected TCP FIN");
        };
        assert_eq!(fin_header.sequence, downstream_header.sequence + 2);

        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                fixture.flow,
                fixture.client_sequence,
                fin_header.sequence.wrapping_add(1),
                TcpFlags {
                    ack: true,
                    fin: true,
                    ..TcpFlags::default()
                },
                &[],
            ),
            &mut fixture.callbacks,
        );
        let mut reply = [0_u8; MTU];
        let length = fixture.peer.read(&mut reply).expect("final ACK");
        let packet = packet::parse(&reply[..length]).expect("final ACK packet");
        let Transport::Tcp(final_ack) = packet.transport else {
            panic!("expected final ACK");
        };
        assert!(final_ack.flags.ack && !final_ack.flags.fin);
        assert_eq!(final_ack.acknowledgement, fixture.client_sequence + 1);
    }

    #[test]
    fn tls_sni_is_evaluated_on_reassembled_split_segments() {
        let mut fixture = open_tcp_fixture();
        let mut server = accept_server(&fixture);
        fixture.callbacks.block_domains = true;
        let hello = tls_hello(b"ExAmPle.com");
        let split = 17;
        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                fixture.flow,
                fixture.client_sequence + split as u32,
                fixture.local_sequence,
                TcpFlags {
                    ack: true,
                    psh: true,
                    ..TcpFlags::default()
                },
                &hello[split..],
            ),
            &mut fixture.callbacks,
        );
        assert!(fixture.callbacks.resolved_records.is_empty());
        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                fixture.flow,
                fixture.client_sequence,
                fixture.local_sequence,
                TcpFlags {
                    ack: true,
                    psh: true,
                    ..TcpFlags::default()
                },
                &hello[..split],
            ),
            &mut fixture.callbacks,
        );
        assert_eq!(fixture.callbacks.blocked.len(), 1);
        let (block, syn_time, hostname) = &fixture.callbacks.blocked[0];
        assert_eq!(*syn_time, Some(12345));
        assert_eq!(hostname.as_deref(), Some("example.com"));
        assert_eq!(block.flow, fixture.flow);
        assert_eq!(block.uid, 42);
        assert_eq!(block.data, "Blocked TLS hostname");
        assert_eq!(fixture.callbacks.resolved_records.len(), 1);
        assert_eq!(
            fixture.callbacks.resolved_records[0].question.as_str(),
            "example.com"
        );
        assert!(matches!(
            fixture.engine.sessions.get_mut(fixture.flow),
            Some(Session::Tcp(TcpSession {
                state: TcpState::Closing,
                ..
            }))
        ));
        let mut peek = [0_u8; 1];
        assert!(matches!(
            server.read(&mut peek),
            Err(error) if error.kind() == ErrorKind::WouldBlock
        ));
    }

    #[test]
    fn resets_a_tcp_packet_for_an_unknown_session() {
        let (tun, mut peer) = UnixStream::pair().expect("tunnel pair");
        let unknown = flow(packet::TCP, IpAddr::V4(Ipv4Addr::new(198, 51, 100, 1)), 443);
        let mut engine = Engine::new();
        engine.handle_packet(
            tun.as_raw_fd(),
            tcp_packet(
                unknown,
                123,
                456,
                TcpFlags {
                    ack: true,
                    ..TcpFlags::default()
                },
                &[],
            ),
            &mut TestCallbacks::default(),
        );
        let mut reply = [0_u8; MTU];
        let length = peer.read(&mut reply).expect("RST packet");
        let packet = packet::parse(&reply[..length]).expect("parsed RST");
        let Transport::Tcp(header) = packet.transport else {
            panic!("expected TCP RST");
        };
        assert!(header.flags.rst && !header.flags.ack);
        assert_eq!(header.sequence, 456);
    }

    #[test]
    fn negotiates_socks5_and_preserves_trailing_payload() {
        let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).expect("SOCKS listener");
        let endpoint = listener.local_addr().expect("SOCKS address");
        let (request_tx, request_rx) = mpsc::channel();
        let server = thread::spawn(move || {
            let (mut stream, _) = listener.accept().expect("SOCKS accept");
            let mut hello = [0_u8; 4];
            stream.read_exact(&mut hello).expect("SOCKS hello");
            assert_eq!(hello, [5, 2, 0, 2]);
            stream.write_all(&[5, 0]).expect("SOCKS method response");
            let mut connect = [0_u8; 10];
            stream.read_exact(&mut connect).expect("SOCKS connect");
            request_tx.send(connect).expect("send connect request");
            stream
                .write_all(&[5, 0, 0, 1, 0, 0, 0, 0, 0, 0, b'x', b'y'])
                .expect("SOCKS success response");
            thread::sleep(std::time::Duration::from_millis(200));
        });
        let (tun, peer) = UnixStream::pair().expect("tunnel pair");
        peer.set_nonblocking(true).expect("nonblocking peer");
        let socks_flow = flow(packet::TCP, IpAddr::V4(Ipv4Addr::new(203, 0, 113, 7)), 443);
        let mut fixture = TcpFixture {
            engine: Engine::new(),
            callbacks: TestCallbacks::default(),
            tun,
            peer,
            listener: TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).expect("unused listener"),
            flow: socks_flow,
            client_sequence: 501,
            local_sequence: 0,
        };
        fixture.engine.configure_socks5(Some(Socks5Config {
            endpoint,
            username: String::new(),
            password: String::new(),
        }));
        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                socks_flow,
                500,
                0,
                TcpFlags {
                    syn: true,
                    ..TcpFlags::default()
                },
                &[],
            ),
            &mut fixture.callbacks,
        );
        let syn_ack = read_tunnel(&mut fixture, |packet| {
            matches!(
                packet.transport,
                Transport::Tcp(TcpHeader {
                    flags: TcpFlags {
                        syn: true,
                        ack: true,
                        ..
                    },
                    ..
                })
            )
        });
        let syn_ack = packet::parse(&syn_ack).expect("SOCKS SYN/ACK");
        let Transport::Tcp(syn_ack_header) = syn_ack.transport else {
            panic!("expected SOCKS TCP SYN/ACK");
        };
        fixture.local_sequence = syn_ack_header.sequence.wrapping_add(1);
        fixture.engine.handle_packet(
            fixture.tun.as_raw_fd(),
            tcp_packet(
                socks_flow,
                fixture.client_sequence,
                fixture.local_sequence,
                TcpFlags {
                    ack: true,
                    ..TcpFlags::default()
                },
                &[],
            ),
            &mut fixture.callbacks,
        );
        let trailing = read_tunnel(&mut fixture, |packet| {
            matches!(
                packet.transport,
                Transport::Tcp(TcpHeader { payload, .. }) if payload == b"xy"
            )
        });
        assert!(packet::parse(&trailing).is_ok());
        assert_eq!(
            request_rx.recv().expect("SOCKS connect request"),
            [5, 1, 0, 1, 203, 0, 113, 7, 1, 187]
        );
        server.join().expect("SOCKS server");
    }

    #[test]
    fn validates_socks5_connect_reply_address_forms() {
        assert!(socks_connect_reply(&[5, 0, 0, 1, 127, 0, 0, 1, 0, 80]));
        assert!(socks_connect_reply(&[
            5, 0, 0, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 80
        ]));
        assert!(socks_connect_reply(&[
            5, 0, 0, 3, 3, b'f', b'o', b'o', 0, 80
        ]));
        assert!(!socks_connect_reply(&[5, 5, 0, 1, 127, 0, 0, 1, 0, 80]));
        assert_eq!(
            socks_connect_reply_length(&[5, 0, 0, 1]).expect("partial reply"),
            None
        );
    }

    #[test]
    fn uses_the_original_socket_datagram_limits() {
        assert_eq!(socket_datagram_limit(Version::V4), 65_507);
        assert_eq!(socket_datagram_limit(Version::V6), 65_487);
    }

    #[test]
    fn clears_sessions_and_statistics_after_a_run_exit() {
        let (tun, peer) = UnixStream::pair().expect("tunnel pair");
        let udp_flow = flow(packet::UDP, IpAddr::V4(Ipv4Addr::new(203, 0, 113, 1)), 123);
        let mut engine = Engine::new();
        let mut callbacks = TestCallbacks::default();
        engine.handle_packet(
            tun.as_raw_fd(),
            Packet {
                flow: udp_flow,
                transport: Transport::Udp {
                    payload: &[1, 2, 3],
                },
            },
            &mut callbacks,
        );
        assert_eq!(engine.statistics().udp, 1);
        drop(peer);
        let wake = platform::WakePipe::new().expect("wake pipe");
        let stopping = AtomicBool::new(false);
        let clear = AtomicBool::new(false);
        let stats = std::array::from_fn(|_| AtomicI32::new(0));
        engine.run(
            tun.as_raw_fd(),
            wake.reader(),
            &stopping,
            &clear,
            &stats,
            &mut callbacks,
            &mut |_| {},
        );
        assert!(engine.sessions.get_mut(udp_flow).is_none());
        assert_eq!(engine.statistics().udp, 0);
        assert_eq!(stats[1].load(Ordering::Acquire), 0);
        assert_eq!(callbacks.exits.len(), 1);
    }

    #[test]
    fn clear_resets_tunnel_and_fragment_state() {
        let mut engine = Engine::new();
        let mut fragment = vec![0_u8; 28];
        fragment[0] = 0x45;
        fragment[2..4].copy_from_slice(&28_u16.to_be_bytes());
        fragment[4..6].copy_from_slice(&7_u16.to_be_bytes());
        fragment[6..8].copy_from_slice(&0x2000_u16.to_be_bytes());
        fragment[8] = 64;
        fragment[9] = packet::UDP;
        fragment[12..16].copy_from_slice(&[192, 0, 2, 1]);
        fragment[16..20].copy_from_slice(&[192, 0, 2, 2]);
        assert!(engine.fragments.push(&fragment).is_none());
        assert!(!engine.fragments.is_empty());
        engine.tun_pending.push_back(vec![1, 2, 3]);
        engine.tun_pending_bytes = 3;
        engine.tun_write_error = Some("sustained overflow".to_owned());

        engine.clear();

        assert!(engine.fragments.is_empty());
        assert!(engine.tun_pending.is_empty());
        assert_eq!(engine.tun_pending_bytes, 0);
        assert!(engine.tun_write_error.is_none());
    }

    #[test]
    fn resets_future_tcp_acknowledgements() {
        let listener = TcpListener::bind((Ipv4Addr::LOCALHOST, 0)).expect("listener");
        let port = listener.local_addr().expect("listener address").port();
        let (tun, mut peer) = UnixStream::pair().expect("tunnel pair");
        let tcp_flow = flow(packet::TCP, IpAddr::V4(Ipv4Addr::LOCALHOST), port);
        let mut session = TcpSession::open(
            SocketAddr::new(tcp_flow.destination, port),
            |_| Ok(()),
            42,
            12345,
            200,
            101,
            1460,
            0,
            u16::MAX.into(),
            0,
            None,
        )
        .expect("TCP session");
        let _server = listener.accept().expect("TCP accept");
        session.state = TcpState::Established;
        let mut engine = Engine::new();
        engine.sessions.insert(tcp_flow, Session::Tcp(session));
        engine.handle_packet(
            tun.as_raw_fd(),
            tcp_packet(
                tcp_flow,
                101,
                201,
                TcpFlags {
                    ack: true,
                    ..TcpFlags::default()
                },
                &[],
            ),
            &mut TestCallbacks::default(),
        );
        let mut reply = [0_u8; MTU];
        let length = peer.read(&mut reply).expect("RST packet");
        let packet = packet::parse(&reply[..length]).expect("parsed RST");
        let Transport::Tcp(header) = packet.transport else {
            panic!("expected TCP RST");
        };
        assert!(header.flags.rst && !header.flags.ack);
        assert!(matches!(
            engine.sessions.get_mut(tcp_flow),
            Some(Session::Tcp(TcpSession {
                state: TcpState::Closing,
                ..
            }))
        ));
    }

    #[test]
    fn orders_wrapping_tcp_sequences_like_rfc_1982() {
        assert_eq!(sequence_order(10, 10), SequenceOrdering::Equal);
        assert_eq!(sequence_order(10, 11), SequenceOrdering::Less);
        assert_eq!(sequence_order(u32::MAX, 0), SequenceOrdering::Less);
        assert_eq!(sequence_order(0, u32::MAX), SequenceOrdering::Greater);
    }
}
