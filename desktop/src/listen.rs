use serde::{Deserialize, Serialize};
use serde_json::json;
use std::collections::HashMap;
use std::io::{Read, Write};
use std::net::{TcpListener, TcpStream, UdpSocket};
use std::sync::{Arc, Mutex, OnceLock};
use std::time::{SystemTime, UNIX_EPOCH};

pub const DEFAULT_PORT: u16 = 8787;
pub const DEFAULT_RELAY_URL: &str = "https://dropfast-relay.rscripts-discord-analytics.workers.dev";
const MAX_CHAT: usize = 60;
const MAX_QUEUE: usize = 50;
const MAX_REACTIONS: usize = 20;
const MAX_MEMBERS: usize = 24;
const MAX_BODY: usize = 16 * 1024;
const RATE_WINDOW_MS: u64 = 5000;
const RATE_MAX_ACTIONS: u32 = 20;
const CODE_CHARS: &[u8] = b"ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RoomTrack {
    pub video_id: String,
    pub title: String,
    #[serde(default)]
    pub artist: String,
    #[serde(default)]
    pub thumb: String,
    #[serde(default)]
    pub duration_ms: u64,
    #[serde(default)]
    pub requested_by: String,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RoomMember {
    pub id: String,
    pub name: String,
    #[serde(default)]
    pub avatar: String,
    #[serde(default)]
    pub is_host: bool,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RoomChat {
    pub id: String,
    #[serde(default)]
    pub member_id: String,
    pub name: String,
    #[serde(default)]
    pub avatar: String,
    pub text: String,
    #[serde(default)]
    pub at: u64,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RoomReaction {
    pub id: String,
    #[serde(default)]
    pub member_id: String,
    pub member_name: String,
    pub kind: String,
}

#[derive(Clone, Debug, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct RoomState {
    pub code: String,
    pub name: String,
    pub host_id: String,
    pub now_playing: Option<RoomTrack>,
    #[serde(default)]
    pub position_ms: u64,
    #[serde(default)]
    pub playing: bool,
    #[serde(default)]
    pub queue: Vec<RoomTrack>,
    #[serde(default)]
    pub members: Vec<RoomMember>,
    #[serde(default)]
    pub chat: Vec<RoomChat>,
    #[serde(default)]
    pub reactions: Vec<RoomReaction>,
    #[serde(default)]
    pub skip_votes: usize,
    #[serde(default)]
    pub skip_needed: usize,
    #[serde(default)]
    pub revision: u64,
}

#[derive(Clone, Debug, Default)]
pub struct ListenSession {
    pub server_url: String,
    pub lan_url: Option<String>,
    pub show_advanced: bool,
    pub room_name_draft: String,
    pub join_code_draft: String,
    pub display_name: String,
    pub chat_draft: String,
    pub member_id: Option<String>,
    pub member_token: Option<String>,
    pub host_token: Option<String>,
    pub state: Option<RoomState>,
    pub status: String,
    pub sync_status: String,
    pub synced_video_id: String,
    pub pending_seek_ms: Option<u64>,
    pub received_at: Option<std::time::Instant>,
    pub last_host_push: Option<std::time::Instant>,
    pub last_seek_sync: Option<std::time::Instant>,
    pub last_pushed_video: String,
    pub last_pushed_playing: Option<bool>,
    pub busy: bool,
}

impl ListenSession {
    pub fn new(_server_url: String, display_name: String) -> Self {
        let initial_url = DEFAULT_RELAY_URL.to_owned();
        Self {
            server_url: initial_url,
            lan_url: None,
            show_advanced: false,
            room_name_draft: "Malam di Teras".to_owned(),
            join_code_draft: String::new(),
            display_name: if display_name.trim().is_empty() {
                "Listener".to_owned()
            } else {
                display_name
            },
            chat_draft: String::new(),
            member_id: None,
            member_token: None,
            host_token: None,
            state: None,
            status: String::new(),
            sync_status: "Ready".to_owned(),
            synced_video_id: String::new(),
            pending_seek_ms: None,
            received_at: None,
            last_host_push: None,
            last_seek_sync: None,
            last_pushed_video: String::new(),
            last_pushed_playing: None,
            busy: false,
        }
    }

    pub fn is_host(&self) -> bool {
        self.host_token.is_some()
    }
}

pub fn clean_relay_url(raw: &str) -> Result<String, String> {
    let trimmed = raw.trim().trim_end_matches('/');
    if trimmed.is_empty() {
        return Ok(DEFAULT_RELAY_URL.to_owned());
    }
    if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
        Ok(trimmed.to_owned())
    } else {
        Err("Server URL must start with http:// or https://".to_owned())
    }
}

pub fn is_local_url(url: &str) -> bool {
    let lower = url.to_ascii_lowercase();
    lower.starts_with("http://127.0.0.1") || lower.starts_with("http://localhost")
}

pub fn detect_lan_ip() -> Option<String> {
    let sock = UdpSocket::bind("0.0.0.0:0").ok()?;
    let _ = sock.connect("8.8.8.8:80");
    let ip = sock.local_addr().ok()?.ip();
    (!ip.is_loopback() && !ip.is_unspecified()).then(|| ip.to_string())
}

struct StoredRoom {
    code: String,
    name: String,
    host_id: String,
    host_token: String,
    member_tokens: HashMap<String, String>,
    rate_buckets: HashMap<String, (u64, u32)>,
    now_playing: Option<RoomTrack>,
    position_ms: u64,
    playing: bool,
    updated_at: u64,
    queue: Vec<RoomTrack>,
    members: Vec<RoomMember>,
    chat: Vec<RoomChat>,
    reactions: Vec<RoomReaction>,
    skip_votes: Vec<String>,
    revision: u64,
}

impl StoredRoom {
    fn new(code: String, name: String, host_name: String, host_avatar: String) -> Self {
        let now = now_ms();
        let host_id = make_id("u");
        let host_token = make_secret("ht");
        let host_member_token = make_secret("mt");
        let mut member_tokens = HashMap::new();
        member_tokens.insert(host_id.clone(), host_member_token);
        let clean_host = clean_text(&host_name, 40, "Host");
        let clean_photo = clean_avatar(&host_avatar);
        Self {
            name: clean_text(&name, 60, "Listen Together"),
            host_id: host_id.clone(),
            host_token,
            member_tokens,
            rate_buckets: HashMap::new(),
            now_playing: None,
            position_ms: 0,
            playing: false,
            updated_at: now,
            queue: Vec::new(),
            members: vec![RoomMember {
                id: host_id,
                name: clean_host.clone(),
                avatar: clean_photo,
                is_host: true,
            }],
            chat: vec![RoomChat {
                id: make_id("m"),
                member_id: "system".to_owned(),
                name: "System".to_owned(),
                avatar: String::new(),
                text: format!("{clean_host} opened room {code}"),
                at: now,
            }],
            reactions: Vec::new(),
            skip_votes: Vec::new(),
            revision: 1,
            code,
        }
    }

    fn public(&self) -> RoomState {
        let needed = (self.members.len().div_ceil(2)).max(1);
        let elapsed = if self.playing { now_ms().saturating_sub(self.updated_at) } else { 0 };
        RoomState {
            code: self.code.clone(),
            name: self.name.clone(),
            host_id: self.host_id.clone(),
            now_playing: self.now_playing.clone(),
            position_ms: self.position_ms + elapsed,
            playing: self.playing,
            queue: self.queue.clone(),
            members: self.members.clone(),
            chat: self.chat.clone(),
            reactions: self.reactions.clone(),
            skip_votes: self.skip_votes.len(),
            skip_needed: needed,
            revision: self.revision,
        }
    }

    fn push_chat(&mut self, member_id: &str, name: &str, avatar: &str, text: String) {
        self.chat.push(RoomChat {
            id: make_id("m"),
            member_id: member_id.to_owned(),
            name: name.to_owned(),
            avatar: clean_avatar(avatar),
            text,
            at: now_ms(),
        });
        if self.chat.len() > MAX_CHAT {
            let drain = self.chat.len() - MAX_CHAT;
            self.chat.drain(0..drain);
        }
    }

    fn advance(&mut self) {
        let next = (!self.queue.is_empty()).then(|| self.queue.remove(0));
        self.playing = next.is_some();
        self.now_playing = next;
        self.position_ms = 0;
        self.skip_votes.clear();
        self.updated_at = now_ms();
    }
}

fn now_ms() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as u64).unwrap_or(0)
}

fn rand_u64() -> u64 {
    static SEQ: std::sync::atomic::AtomicU64 = std::sync::atomic::AtomicU64::new(1);
    let n = SEQ.fetch_add(1, std::sync::atomic::Ordering::Relaxed);
    let t = SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_nanos() as u64).unwrap_or(7);
    let mut x = t ^ n.wrapping_mul(0x9E37_79B9_7F4A_7C15);
    x ^= x >> 30;
    x = x.wrapping_mul(0xBF58_476D_1CE4_E5B9);
    x ^= x >> 27;
    x
}

fn make_code() -> String {
    let mut out = String::with_capacity(9);
    for i in 0..8 {
        if i == 4 {
            out.push('-');
        }
        let idx = (rand_u64() as usize) % CODE_CHARS.len();
        out.push(CODE_CHARS[idx] as char);
    }
    out
}

fn make_id(prefix: &str) -> String {
    format!("{prefix}_{:016x}", rand_u64())
}

fn make_secret(prefix: &str) -> String {
    use ring::rand::SecureRandom;
    let rng = ring::rand::SystemRandom::new();
    let mut bytes = [0u8; 24];
    if rng.fill(&mut bytes).is_err() {
        return format!("{prefix}_{:016x}{:016x}", rand_u64(), rand_u64());
    }
    let mut hex = String::with_capacity(prefix.len() + 1 + 48);
    hex.push_str(prefix);
    hex.push('_');
    for b in bytes {
        use std::fmt::Write;
        let _ = write!(hex, "{b:02x}");
    }
    hex
}

fn safe_eq(a: &str, b: &str) -> bool {
    if a.is_empty() || b.is_empty() {
        return false;
    }
    let (ab, bb) = (a.as_bytes(), b.as_bytes());
    let mut diff = ab.len() ^ bb.len();
    let max = ab.len().max(bb.len());
    for i in 0..max {
        diff |= (ab.get(i).copied().unwrap_or(0) ^ bb.get(i).copied().unwrap_or(0)) as usize;
    }
    diff == 0
}

fn is_valid_code(code: &str) -> bool {
    let bytes = code.as_bytes();
    bytes.len() == 9
        && bytes[4] == b'-'
        && bytes.iter().enumerate().all(|(i, b)| i == 4 || CODE_CHARS.contains(b))
}

fn check_rate(room: &mut StoredRoom, key: &str, now: u64) -> bool {
    let entry = room.rate_buckets.entry(key.to_owned()).or_insert((now, 0));
    if now.saturating_sub(entry.0) > RATE_WINDOW_MS {
        *entry = (now, 1);
        return true;
    }
    if entry.1 >= RATE_MAX_ACTIONS {
        return false;
    }
    entry.1 += 1;
    true
}

fn require_member(room: &StoredRoom, body: &serde_json::Value) -> Option<RoomMember> {
    let mid = body.get("memberId").and_then(|v| v.as_str()).unwrap_or("");
    let tok = body.get("memberToken").and_then(|v| v.as_str()).unwrap_or("");
    let expected = room.member_tokens.get(mid)?;
    if !safe_eq(tok, expected) {
        return None;
    }
    room.members.iter().find(|m| m.id == mid).cloned()
}

fn clean_text(raw: &str, max_len: usize, fallback: &str) -> String {
    let cleaned: String = raw
        .chars()
        .map(|c| if c.is_control() { ' ' } else { c })
        .collect::<String>()
        .trim()
        .chars()
        .take(max_len)
        .collect();
    if cleaned.is_empty() { fallback.to_owned() } else { cleaned }
}

fn clean_avatar(raw: &str) -> String {
    let url = clean_text(raw, 400, "");
    if url.starts_with("https://") || url.starts_with("http://") {
        url
    } else {
        String::new()
    }
}

fn handle_request(rooms: &Arc<Mutex<HashMap<String, StoredRoom>>>, mut stream: TcpStream) {
    let _ = stream.set_read_timeout(Some(std::time::Duration::from_secs(3)));
    let mut buf = vec![0u8; MAX_BODY + 2048];
    let mut total = 0usize;
    let header_end;
    loop {
        match stream.read(&mut buf[total..]) {
            Ok(0) => return,
            Ok(n) => {
                total += n;
                if let Some(pos) = buf[..total].windows(4).position(|w| w == b"\r\n\r\n") {
                    header_end = pos + 4;
                    break;
                }
                if total >= buf.len() {
                    write_json(&mut stream, 413, json!({ "error": "Request too large" }));
                    return;
                }
            }
            Err(_) => return,
        }
    }
    let head = String::from_utf8_lossy(&buf[..header_end]).into_owned();
    let mut lines = head.lines();
    let Some(first) = lines.next() else { return };
    let mut parts = first.split_whitespace();
    let (method, path) = (parts.next().unwrap_or(""), parts.next().unwrap_or(""));
    let content_len = lines
        .find_map(|line| {
            let (k, v) = line.split_once(':')?;
            k.eq_ignore_ascii_case("content-length").then(|| v.trim().parse::<usize>().ok()).flatten()
        })
        .unwrap_or(0)
        .min(MAX_BODY);
    while total < header_end + content_len && total < buf.len() {
        match stream.read(&mut buf[total..]) {
            Ok(0) | Err(_) => break,
            Ok(n) => total += n,
        }
    }
    if method == "OPTIONS" {
        write_json(&mut stream, 204, json!({}));
        return;
    }
    let body_bytes = &buf[header_end..(header_end + content_len).min(total)];
    let body: serde_json::Value = if body_bytes.is_empty() {
        json!({})
    } else {
        serde_json::from_slice(body_bytes).unwrap_or_else(|_| json!({}))
    };
    let clean_path = path.split('?').next().unwrap_or(path);
    if method == "GET" && clean_path == "/health" {
        let count = rooms.lock().map(|g| g.len()).unwrap_or(0);
        write_json(&mut stream, 200, json!({ "ok": true, "rooms": count, "embedded": true }));
        return;
    }
    if method == "POST" && clean_path == "/rooms" {
        let mut map = rooms.lock().unwrap();
        let mut code = make_code();
        while map.contains_key(&code) {
            code = make_code();
        }
        let room = StoredRoom::new(
            code.clone(),
            body.get("name").and_then(|v| v.as_str()).unwrap_or("Malam di Teras").to_owned(),
            body.get("hostName").and_then(|v| v.as_str()).unwrap_or("Host").to_owned(),
            body.get("hostAvatar").and_then(|v| v.as_str()).unwrap_or("").to_owned(),
        );
        let host_member_token = room.member_tokens.get(&room.host_id).cloned().unwrap_or_default();
        let reply = json!({
            "code": code,
            "hostId": room.host_id,
            "hostToken": room.host_token,
            "memberToken": host_member_token,
            "state": room.public(),
        });
        map.insert(code, room);
        write_json(&mut stream, 201, reply);
        return;
    }
    let segs: Vec<&str> = clean_path.trim_matches('/').split('/').collect();
    if segs.len() < 2 || segs[0] != "rooms" {
        write_json(&mut stream, 404, json!({ "error": "Not found" }));
        return;
    }
    let code = segs[1].to_ascii_uppercase();
    if !is_valid_code(&code) {
        write_json(&mut stream, 400, json!({ "error": "Invalid room code format" }));
        return;
    }
    let action = segs.get(2).copied().unwrap_or("state");
    let mut map = rooms.lock().unwrap();
    let Some(room) = map.get_mut(&code) else {
        write_json(&mut stream, 404, json!({ "error": "Room not found" }));
        return;
    };
    if method == "GET" && action == "state" {
        write_json(&mut stream, 200, json!({ "state": room.public() }));
        return;
    }
    if method != "POST" {
        write_json(&mut stream, 405, json!({ "error": "Method not allowed" }));
        return;
    }
    match action {
        "join" => {
            if room.members.len() >= MAX_MEMBERS {
                write_json(&mut stream, 409, json!({ "error": "Room is full" }));
                return;
            }
            let name = clean_text(body.get("name").and_then(|v| v.as_str()).unwrap_or("Guest"), 40, "Guest");
            let avatar = clean_avatar(body.get("avatar").and_then(|v| v.as_str()).unwrap_or(""));
            let id = make_id("u");
            let member_token = make_secret("mt");
            room.member_tokens.insert(id.clone(), member_token.clone());
            room.members.push(RoomMember {
                id: id.clone(),
                name: name.clone(),
                avatar,
                is_host: false,
            });
            room.push_chat("system", "System", "", format!("{name} joined"));
            room.revision += 1;
            write_json(&mut stream, 200, json!({ "memberId": id, "memberToken": member_token, "state": room.public() }));
        }
        "leave" => {
            let Some(member) = require_member(room, &body) else {
                write_json(&mut stream, 403, json!({ "error": "Invalid member session" }));
                return;
            };
            if let Some(pos) = room.members.iter().position(|m| m.id == member.id) {
                let removed = room.members.remove(pos);
                room.member_tokens.remove(&removed.id);
                room.rate_buckets.remove(&removed.id);
                room.skip_votes.retain(|v| v != &removed.id);
                room.reactions.retain(|r| r.member_id != removed.id && (!r.member_id.is_empty() || r.member_name != removed.name));
                if removed.is_host && !room.members.is_empty() {
                    room.members[0].is_host = true;
                    room.host_id = room.members[0].id.clone();
                }
                room.push_chat("system", "System", "", format!("{} left", removed.name));
                room.revision += 1;
            }
            write_json(&mut stream, 200, json!({ "state": room.public() }));
        }
        "request" => {
            let Some(member) = require_member(room, &body) else {
                write_json(&mut stream, 403, json!({ "error": "Join the room first" }));
                return;
            };
            if !check_rate(room, &member.id, now_ms()) {
                write_json(&mut stream, 429, json!({ "error": "Too many requests, slow down" }));
                return;
            }
            let requester = member.name;
            let Some(t) = body.get("track") else {
                write_json(&mut stream, 400, json!({ "error": "Missing track" }));
                return;
            };
            let video_id = clean_text(t.get("videoId").and_then(|v| v.as_str()).unwrap_or(""), 32, "");
            let title = clean_text(t.get("title").and_then(|v| v.as_str()).unwrap_or(""), 120, "");
            if video_id.is_empty() || title.is_empty() {
                write_json(&mut stream, 400, json!({ "error": "Invalid track" }));
                return;
            }
            if room.queue.len() >= MAX_QUEUE {
                write_json(&mut stream, 409, json!({ "error": "Queue is full" }));
                return;
            }
            let track = RoomTrack {
                video_id,
                title: title.clone(),
                artist: clean_text(t.get("artist").and_then(|v| v.as_str()).unwrap_or(""), 120, ""),
                thumb: clean_avatar(t.get("thumb").and_then(|v| v.as_str()).unwrap_or("")),
                duration_ms: t.get("durationMs").and_then(|v| v.as_u64()).unwrap_or(0),
                requested_by: requester.clone(),
            };
            if room.now_playing.is_none() {
                room.now_playing = Some(track);
                room.position_ms = 0;
                room.playing = true;
                room.updated_at = now_ms();
            } else {
                room.queue.push(track);
            }
            room.push_chat("system", "System", "", format!("{requester} queued {title}"));
            room.revision += 1;
            write_json(&mut stream, 200, json!({ "state": room.public() }));
        }
        "vote-skip" => {
            let Some(member) = require_member(room, &body) else {
                write_json(&mut stream, 403, json!({ "error": "Join the room first" }));
                return;
            };
            if !check_rate(room, &member.id, now_ms()) {
                write_json(&mut stream, 429, json!({ "error": "Too many requests, slow down" }));
                return;
            }
            if !room.skip_votes.contains(&member.id) {
                room.skip_votes.push(member.id);
            }
            let needed = (room.members.len().div_ceil(2)).max(1);
            let mut skipped = false;
            if room.skip_votes.len() >= needed {
                room.advance();
                skipped = true;
                room.push_chat("system", "System", "", "Track skipped by vote".to_owned());
            }
            room.revision += 1;
            write_json(&mut stream, 200, json!({ "skipped": skipped, "state": room.public() }));
        }
        "chat" => {
            let Some(member) = require_member(room, &body) else {
                write_json(&mut stream, 403, json!({ "error": "Join the room first" }));
                return;
            };
            if !check_rate(room, &member.id, now_ms()) {
                write_json(&mut stream, 429, json!({ "error": "Sending messages too fast" }));
                return;
            }
            let avatar = if member.avatar.is_empty() {
                clean_avatar(body.get("avatar").and_then(|v| v.as_str()).unwrap_or(""))
            } else {
                member.avatar.clone()
            };
            let text = clean_text(body.get("text").and_then(|v| v.as_str()).unwrap_or(""), 240, "");
            if text.is_empty() {
                write_json(&mut stream, 400, json!({ "error": "Empty message" }));
                return;
            }
            room.push_chat(&member.id, &member.name, &avatar, text);
            room.revision += 1;
            write_json(&mut stream, 200, json!({ "state": room.public() }));
        }
        "react" => {
            let Some(member) = require_member(room, &body) else {
                write_json(&mut stream, 403, json!({ "error": "Join the room first" }));
                return;
            };
            if !check_rate(room, &member.id, now_ms()) {
                write_json(&mut stream, 429, json!({ "error": "Reacting too fast" }));
                return;
            }
            let kind = clean_text(body.get("kind").and_then(|v| v.as_str()).unwrap_or(""), 16, "").to_ascii_lowercase();
            if !matches!(kind.as_str(), "heart" | "fire" | "clap" | "star" | "music" | "wow" | "sparkle") {
                write_json(&mut stream, 400, json!({ "error": "Unsupported reaction" }));
                return;
            }
            let exists = room
                .reactions
                .iter()
                .any(|r| r.kind == kind && (r.member_id == member.id || (r.member_id.is_empty() && r.member_name == member.name)));
            if exists {
                room.reactions
                    .retain(|r| !(r.kind == kind && (r.member_id == member.id || (r.member_id.is_empty() && r.member_name == member.name))));
            } else {
                room.reactions.push(RoomReaction {
                    id: make_id("r"),
                    member_id: member.id,
                    member_name: member.name,
                    kind,
                });
                if room.reactions.len() > MAX_REACTIONS {
                    let drain = room.reactions.len() - MAX_REACTIONS;
                    room.reactions.drain(0..drain);
                }
            }
            room.revision += 1;
            write_json(&mut stream, 200, json!({ "state": room.public() }));
        }
        "control" => {
            let token = body.get("hostToken").and_then(|v| v.as_str()).unwrap_or("");
            if !safe_eq(token, &room.host_token) {
                write_json(&mut stream, 403, json!({ "error": "Only the host can control playback" }));
                return;
            }
            match body.get("action").and_then(|v| v.as_str()).unwrap_or("") {
                "play" => {
                    if let Some(pos) = body.get("positionMs").and_then(|v| v.as_u64()) {
                        room.position_ms = pos;
                    }
                    room.playing = true;
                    room.updated_at = now_ms();
                }
                "pause" => {
                    let elapsed = if room.playing { now_ms().saturating_sub(room.updated_at) } else { 0 };
                    room.position_ms = body.get("positionMs").and_then(|v| v.as_u64()).unwrap_or(room.position_ms + elapsed);
                    room.playing = false;
                    room.updated_at = now_ms();
                }
                "seek" => {
                    room.position_ms = body.get("positionMs").and_then(|v| v.as_u64()).unwrap_or(0);
                    room.updated_at = now_ms();
                }
                "set_track" => {
                    let Some(t) = body.get("track") else {
                        write_json(&mut stream, 400, json!({ "error": "Missing track" }));
                        return;
                    };
                    let video_id = clean_text(t.get("videoId").and_then(|v| v.as_str()).unwrap_or(""), 32, "");
                    let title = clean_text(t.get("title").and_then(|v| v.as_str()).unwrap_or(""), 120, "");
                    if video_id.is_empty() || title.is_empty() {
                        write_json(&mut stream, 400, json!({ "error": "Invalid track" }));
                        return;
                    }
                    let fallback_host = room.members.iter().find(|m| m.is_host).map_or("Host", |m| m.name.as_str()).to_owned();
                    room.now_playing = Some(RoomTrack {
                        video_id,
                        title,
                        artist: clean_text(t.get("artist").and_then(|v| v.as_str()).unwrap_or(""), 120, ""),
                        thumb: clean_avatar(t.get("thumb").and_then(|v| v.as_str()).unwrap_or("")),
                        duration_ms: t.get("durationMs").and_then(|v| v.as_u64()).unwrap_or(0),
                        requested_by: clean_text(t.get("requestedBy").and_then(|v| v.as_str()).unwrap_or(&fallback_host), 40, &fallback_host),
                    });
                    room.position_ms = 0;
                    room.playing = true;
                    room.skip_votes.clear();
                    room.updated_at = now_ms();
                }
                "next" => room.advance(),
                _ => {
                    write_json(&mut stream, 400, json!({ "error": "Unknown control action" }));
                    return;
                }
            }
            room.revision += 1;
            write_json(&mut stream, 200, json!({ "state": room.public() }));
        }
        _ => write_json(&mut stream, 404, json!({ "error": "Unknown action" })),
    }
}

fn write_json(stream: &mut TcpStream, status: u16, value: serde_json::Value) {
    let reason = match status {
        200 => "OK",
        201 => "Created",
        204 => "No Content",
        400 => "Bad Request",
        403 => "Forbidden",
        404 => "Not Found",
        405 => "Method Not Allowed",
        409 => "Conflict",
        413 => "Payload Too Large",
        _ => "Error",
    };
    let body = if status == 204 { String::new() } else { value.to_string() };
    let resp = format!(
        "HTTP/1.1 {status} {reason}\r\nContent-Type: application/json; charset=utf-8\r\nX-Content-Type-Options: nosniff\r\nCache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET,POST,OPTIONS\r\nAccess-Control-Allow-Headers: content-type\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{body}",
        body.len()
    );
    let _ = stream.write_all(resp.as_bytes());
    let _ = stream.flush();
}

fn spawn_server(bind_addr: &str) -> Result<u16, String> {
    let listener = TcpListener::bind(bind_addr).map_err(|e| format!("Could not start local room host: {e}"))?;
    let port = listener.local_addr().map_err(|e| e.to_string())?.port();
    let rooms: Arc<Mutex<HashMap<String, StoredRoom>>> = Arc::default();
    std::thread::spawn(move || {
        for stream in listener.incoming().flatten() {
            let rooms = rooms.clone();
            std::thread::spawn(move || handle_request(&rooms, stream));
        }
    });
    Ok(port)
}

pub fn ensure_local_relay() -> Result<(String, Option<String>), String> {
    static LOCAL_PORT: OnceLock<u16> = OnceLock::new();
    let port = if let Some(&p) = LOCAL_PORT.get() {
        p
    } else {
        let bound = spawn_server(&format!("0.0.0.0:{DEFAULT_PORT}"))
            .or_else(|_| spawn_server(&format!("127.0.0.1:{DEFAULT_PORT}")))
            .or_else(|_| spawn_server("127.0.0.1:0"))?;
        let _ = LOCAL_PORT.set(bound);
        bound
    };
    let lan = detect_lan_ip().map(|ip| format!("http://{ip}:{port}"));
    Ok((format!("http://127.0.0.1:{port}"), lan))
}

#[derive(Deserialize)]
struct CreateReply {
    #[serde(rename = "hostId")]
    host_id: String,
    #[serde(rename = "hostToken")]
    host_token: String,
    #[serde(rename = "memberToken", default)]
    member_token: String,
    state: RoomState,
}

#[derive(Deserialize)]
struct JoinReply {
    #[serde(rename = "memberId")]
    member_id: String,
    #[serde(rename = "memberToken", default)]
    member_token: String,
    state: RoomState,
}

#[derive(Deserialize)]
struct StateReply {
    state: RoomState,
}

fn friendly_error(err: ureq::Error, server: &str) -> String {
    match err {
        ureq::Error::Status(_, resp) => resp
            .into_json::<serde_json::Value>()
            .ok()
            .and_then(|v| v.get("error").and_then(|e| e.as_str()).map(str::to_owned))
            .unwrap_or_else(|| "Room request was rejected.".to_owned()),
        ureq::Error::Transport(_) => format!("Could not reach {server}. Check the room host address or Wi-Fi connection."),
    }
}

pub fn create_room(agent: &ureq::Agent, server: &str, name: &str, host_name: &str, host_avatar: &str) -> Result<(String, String, String, RoomState, String, Option<String>), String> {
    let clean = clean_relay_url(server)?;
    let (target, lan) = if is_local_url(&clean) {
        if agent.get(&format!("{clean}/health")).call().is_ok() {
            (clean, detect_lan_ip().map(|ip| format!("http://{ip}:{DEFAULT_PORT}")))
        } else {
            ensure_local_relay()?
        }
    } else {
        (clean, None)
    };
    let reply: CreateReply = agent
        .post(&format!("{target}/rooms"))
        .send_json(json!({ "name": name, "hostName": host_name, "hostAvatar": host_avatar }))
        .map_err(|e| friendly_error(e, &target))?
        .into_json()
        .map_err(|e| format!("Bad relay response: {e}"))?;
    Ok((reply.host_id, reply.host_token, reply.member_token, reply.state, target, lan))
}

pub fn join_room(agent: &ureq::Agent, server: &str, code: &str, name: &str, avatar: &str) -> Result<(String, String, RoomState), String> {
    let base = clean_relay_url(server)?;
    let clean = code.trim().to_ascii_uppercase();
    if clean.is_empty() {
        return Err("Enter a room code first.".to_owned());
    }
    let reply: JoinReply = agent
        .post(&format!("{base}/rooms/{clean}/join"))
        .send_json(json!({ "name": name, "avatar": avatar }))
        .map_err(|e| friendly_error(e, &base))?
        .into_json()
        .map_err(|e| format!("Bad relay response: {e}"))?;
    Ok((reply.member_id, reply.member_token, reply.state))
}

pub fn fetch_state(agent: &ureq::Agent, server: &str, code: &str) -> Result<RoomState, String> {
    let base = clean_relay_url(server)?;
    let reply: StateReply = agent
        .get(&format!("{base}/rooms/{}/state", code.trim().to_ascii_uppercase()))
        .call()
        .map_err(|e| friendly_error(e, &base))?
        .into_json()
        .map_err(|e| format!("Bad relay response: {e}"))?;
    Ok(reply.state)
}

pub fn post_action(agent: &ureq::Agent, server: &str, code: &str, action: &str, payload: serde_json::Value) -> Result<RoomState, String> {
    let base = clean_relay_url(server)?;
    let reply: StateReply = agent
        .post(&format!("{base}/rooms/{}/{action}", code.trim().to_ascii_uppercase()))
        .send_json(payload)
        .map_err(|e| friendly_error(e, &base))?
        .into_json()
        .map_err(|e| format!("Bad relay response: {e}"))?;
    Ok(reply.state)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn clean_relay_url_accepts_http_and_rejects_bad_schemes() {
        assert_eq!(clean_relay_url("https://relay.example.com/").unwrap(), "https://relay.example.com");
        assert!(clean_relay_url("ftp://bad").is_err());
    }

    #[test]
    fn embedded_local_relay_handles_full_room_lifecycle() {
        let port = spawn_server("127.0.0.1:0").unwrap();
        let url = format!("http://127.0.0.1:{port}");
        let agent = ureq::AgentBuilder::new().timeout(std::time::Duration::from_secs(3)).build();
        let (host_id, host_token, host_mt, created, used_url, _) = create_room(&agent, &url, "Malam di Teras", "Raka", "https://example.com/raka.png").unwrap();
        assert_eq!(used_url, url);
        assert_eq!(created.members[0].avatar, "https://example.com/raka.png");
        let (nid, nmt, joined_state) = join_room(&agent, &url, &created.code, "Nayla", "javascript:alert(1)").unwrap();
        assert_ne!(host_id, nid);
        assert!(!host_mt.is_empty() && !nmt.is_empty());
        assert!(joined_state.members[1].avatar.is_empty());
        assert!(post_action(&agent, &url, &created.code, "chat", json!({ "memberId": nid, "memberToken": "bad", "text": "Spoof" })).is_err());
        let s = post_action(
            &agent,
            &url,
            &created.code,
            "control",
            json!({ "hostToken": host_token, "action": "set_track", "track": { "videoId": "v0", "title": "Intro", "artist": "Host", "thumb": "https://example.com/a.jpg" } }),
        )
        .unwrap();
        assert_eq!(s.now_playing.as_ref().unwrap().video_id, "v0");
        assert!(s.playing);
        let s = post_action(&agent, &url, &created.code, "control", json!({ "hostToken": host_token, "action": "seek", "positionMs": 42_000 })).unwrap();
        assert!(s.position_ms >= 42_000);
        let s = post_action(&agent, &url, &created.code, "control", json!({ "hostToken": host_token, "action": "pause", "positionMs": 45_000 })).unwrap();
        assert!(!s.playing);
        assert_eq!(s.position_ms, 45_000);
        let s = post_action(&agent, &url, &created.code, "control", json!({ "hostToken": host_token, "action": "next" })).unwrap();
        assert!(s.now_playing.is_none());
        let s = post_action(
            &agent,
            &url,
            &created.code,
            "request",
            json!({ "memberId": nid, "memberToken": nmt, "track": { "videoId": "v1", "title": "Always", "artist": "Daniel Caesar", "thumb": "javascript:evil" } }),
        )
        .unwrap();
        let np = s.now_playing.unwrap();
        assert_eq!(np.requested_by, "Nayla");
        assert!(np.thumb.is_empty());
        let s = post_action(&agent, &url, &created.code, "chat", json!({ "memberId": host_id, "memberToken": host_mt, "text": "Mantap!" })).unwrap();
        assert_eq!(s.chat.last().unwrap().text, "Mantap!");
        assert_eq!(s.chat.last().unwrap().avatar, "https://example.com/raka.png");
        let _ = post_action(&agent, &url, &created.code, "react", json!({ "memberId": nid, "memberToken": nmt, "kind": "star" })).unwrap();
        let s = post_action(&agent, &url, &created.code, "react", json!({ "memberId": nid, "memberToken": nmt, "kind": "sparkle" })).unwrap();
        assert_eq!(s.reactions.len(), 2);
        let s = post_action(&agent, &url, &created.code, "react", json!({ "memberId": nid, "memberToken": nmt, "kind": "star" })).unwrap();
        assert_eq!(s.reactions.iter().filter(|r| r.kind == "star").count(), 0);
        let s = post_action(&agent, &url, &created.code, "react", json!({ "memberId": nid, "memberToken": nmt, "kind": "star" })).unwrap();
        assert_eq!(s.reactions.iter().filter(|r| r.kind == "star").count(), 1);
        let s = post_action(&agent, &url, &created.code, "vote-skip", json!({ "memberId": nid, "memberToken": nmt })).unwrap();
        assert!(s.now_playing.is_none());
    }
}
