const ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const CODE_PATTERN = /^[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{4}-[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{4}$/;
const MAX_CHAT = 60;
const MAX_QUEUE = 50;
const MAX_REACTIONS = 20;
const MAX_MEMBERS = 24;
const RATE_WINDOW_MS = 5000;
const RATE_MAX_ACTIONS = 20;
const ALLOWED_REACTIONS = new Set(["heart", "fire", "clap", "star", "music", "wow", "sparkle"]);

export function isValidCode(raw = "") {
  return CODE_PATTERN.test(normalizeCode(raw));
}

function safeEqual(a, b) {
  const sa = String(a ?? "");
  const sb = String(b ?? "");
  if (!sa || !sb) return false;
  const ba = new TextEncoder().encode(sa);
  const bb = new TextEncoder().encode(sb);
  const len = Math.max(ba.length, bb.length);
  let diff = ba.length ^ bb.length;
  for (let i = 0; i < len; i++) {
    diff |= (ba[i] ?? 0) ^ (bb[i] ?? 0);
  }
  return diff === 0;
}

function makeSecret(prefix) {
  const bytes = new Uint8Array(24);
  crypto.getRandomValues(bytes);
  return `${prefix}_${Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("")}`;
}

function checkRate(room, key, now) {
  if (!room.rateBuckets) room.rateBuckets = {};
  const bucket = room.rateBuckets[key];
  if (!bucket || now - bucket.start > RATE_WINDOW_MS) {
    room.rateBuckets[key] = { start: now, count: 1 };
    return true;
  }
  if (bucket.count >= RATE_MAX_ACTIONS) return false;
  bucket.count += 1;
  return true;
}

function requireMember(room, body) {
  const memberId = cleanText(body.memberId, 40);
  const token = cleanText(body.memberToken, 128);
  const member = room.members.find((m) => m.id === memberId);
  const expected = room.memberTokens?.[memberId];
  if (!member || !expected || !safeEqual(token, expected)) {
    return null;
  }
  return member;
}

export function makeCode() {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < 8; i++) {
    if (i === 4) out += "-";
    out += ALPHABET[bytes[i] % ALPHABET.length];
  }
  return out;
}

export function normalizeCode(raw = "") {
  return String(raw).trim().toUpperCase().replace(/[^A-Z0-9-]/g, "");
}

function makeId(prefix) {
  const bytes = new Uint8Array(8);
  crypto.getRandomValues(bytes);
  return `${prefix}_${Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("")}`;
}

function cleanText(raw, maxLen) {
  return String(raw ?? "").replace(/[\u0000-\u001F\u007F]/g, " ").trim().slice(0, maxLen);
}

function cleanHttpUrl(raw, maxLen = 400) {
  const url = cleanText(raw, maxLen);
  if (!url.startsWith("https://") && !url.startsWith("http://")) return "";
  try {
    const parsed = new URL(url);
    return parsed.protocol === "https:" || parsed.protocol === "http:" ? url : "";
  } catch {
    return "";
  }
}

function cleanAvatar(raw) {
  return cleanHttpUrl(raw, 400);
}

function cleanTrack(raw, fallbackRequester) {
  if (!raw || typeof raw !== "object") return null;
  const videoId = cleanText(raw.videoId, 32);
  const title = cleanText(raw.title, 120);
  if (!videoId || !title) return null;
  return {
    videoId,
    title,
    artist: cleanText(raw.artist, 120),
    thumb: cleanHttpUrl(raw.thumb, 400),
    durationMs: Math.max(0, Number(raw.durationMs) || 0),
    requestedBy: cleanText(raw.requestedBy || fallbackRequester, 40) || "Guest",
  };
}

export function createRoomState(code, name, hostName, hostAvatar = "") {
  const hostId = makeId("u");
  const hostToken = makeSecret("ht");
  const hostMemberToken = makeSecret("mt");
  const cleanHost = cleanText(hostName, 40) || "Host";
  const room = {
    code,
    name: cleanText(name, 60) || "Listen Together",
    hostId,
    hostToken,
    memberTokens: { [hostId]: hostMemberToken },
    rateBuckets: {},
    nowPlaying: null,
    positionMs: 0,
    playing: false,
    updatedAt: Date.now(),
    queue: [],
    members: [{ id: hostId, name: cleanHost, avatar: cleanAvatar(hostAvatar), isHost: true, joinedAt: Date.now() }],
    chat: [
      {
        id: makeId("m"),
        memberId: "system",
        name: "System",
        avatar: "",
        text: `${cleanHost} created room ${code}`,
        at: Date.now(),
      },
    ],
    reactions: [],
    skipVotes: [],
    revision: 1,
  };
  return room;
}

export function publicState(room) {
  const skipNeeded = Math.max(1, Math.ceil(room.members.length / 2));
  const elapsed = room.playing ? Math.max(0, Date.now() - room.updatedAt) : 0;
  return {
    code: room.code,
    name: room.name,
    hostId: room.hostId,
    nowPlaying: room.nowPlaying,
    positionMs: room.positionMs + elapsed,
    playing: room.playing,
    updatedAt: room.updatedAt,
    queue: room.queue,
    members: room.members,
    chat: room.chat,
    reactions: room.reactions,
    skipVotes: room.skipVotes.length,
    skipNeeded,
    revision: room.revision,
  };
}

function advanceTrack(room) {
  const next = room.queue.shift() ?? null;
  room.nowPlaying = next;
  room.positionMs = 0;
  room.playing = Boolean(next);
  room.skipVotes = [];
  room.reactions = [];
  room.updatedAt = Date.now();
}

export function applyRoomAction(room, action, body = {}) {
  const now = Date.now();
  switch (action) {
    case "join": {
      if (room.members.length >= MAX_MEMBERS) {
        return { ok: false, status: 409, error: "Room is full" };
      }
      const name = cleanText(body.name, 40) || "Guest";
      const avatar = cleanAvatar(body.avatar);
      const memberId = makeId("u");
      const memberToken = makeSecret("mt");
      if (!room.memberTokens) room.memberTokens = {};
      room.memberTokens[memberId] = memberToken;
      room.members.push({ id: memberId, name, avatar, isHost: false, joinedAt: now });
      room.chat.push({ id: makeId("m"), memberId: "system", name: "System", avatar: "", text: `${name} joined`, at: now });
      if (room.chat.length > MAX_CHAT) room.chat.splice(0, room.chat.length - MAX_CHAT);
      room.updatedAt = now;
      room.revision += 1;
      return { ok: true, status: 200, payload: { memberId, memberToken, state: publicState(room) } };
    }
    case "leave": {
      const member = requireMember(room, body);
      if (!member) return { ok: false, status: 403, error: "Invalid member session" };
      const idx = room.members.findIndex((m) => m.id === member.id);
      const [removed] = room.members.splice(idx, 1);
      delete room.memberTokens[member.id];
      delete room.rateBuckets?.[member.id];
      room.skipVotes = room.skipVotes.filter((v) => v !== member.id);
      room.reactions = room.reactions.filter((r) => r.memberId !== member.id && (r.memberId || r.memberName !== removed.name));
      if (removed.isHost && room.members.length > 0) {
        room.members[0].isHost = true;
        room.hostId = room.members[0].id;
      }
      room.chat.push({ id: makeId("m"), memberId: "system", name: "System", avatar: "", text: `${removed.name} left`, at: now });
      if (room.chat.length > MAX_CHAT) room.chat.splice(0, room.chat.length - MAX_CHAT);
      room.updatedAt = now;
      room.revision += 1;
      return { ok: true, status: 200, payload: { state: publicState(room) } };
    }
    case "control": {
      const token = cleanText(body.hostToken, 128);
      if (!safeEqual(token, room.hostToken)) {
        return { ok: false, status: 403, error: "Only the room host can control playback" };
      }
      const cmd = cleanText(body.action, 24);
      if (cmd === "play") {
        if (typeof body.positionMs === "number") room.positionMs = Math.max(0, body.positionMs);
        room.playing = true;
        room.updatedAt = now;
      } else if (cmd === "pause") {
        room.positionMs = typeof body.positionMs === "number" ? Math.max(0, body.positionMs) : room.positionMs + (room.playing ? now - room.updatedAt : 0);
        room.playing = false;
        room.updatedAt = now;
      } else if (cmd === "seek") {
        room.positionMs = Math.max(0, Number(body.positionMs) || 0);
        room.updatedAt = now;
      } else if (cmd === "next") {
        advanceTrack(room);
      } else if (cmd === "set_track") {
        const track = cleanTrack(body.track, room.members.find((m) => m.isHost)?.name || "Host");
        if (!track) return { ok: false, status: 400, error: "Invalid track" };
        room.nowPlaying = track;
        room.positionMs = 0;
        room.playing = true;
        room.skipVotes = [];
        room.reactions = [];
        room.updatedAt = now;
      } else {
        return { ok: false, status: 400, error: "Unknown control action" };
      }
      room.revision += 1;
      return { ok: true, status: 200, payload: { state: publicState(room) } };
    }
    case "request": {
      const member = requireMember(room, body);
      if (!member) return { ok: false, status: 403, error: "Join the room first" };
      if (!checkRate(room, member.id, now)) return { ok: false, status: 429, error: "Too many requests, slow down" };
      const requester = member.name;
      const track = cleanTrack(body.track, requester);
      if (!track) return { ok: false, status: 400, error: "Invalid track payload" };
      if (room.queue.length >= MAX_QUEUE) return { ok: false, status: 409, error: "Queue is full" };
      if (!room.nowPlaying) {
        room.nowPlaying = track;
        room.positionMs = 0;
        room.playing = true;
        room.updatedAt = now;
      } else {
        room.queue.push(track);
      }
      room.chat.push({
        id: makeId("m"),
        memberId: "system",
        name: "System",
        avatar: "",
        text: `${requester} queued ${track.title}`,
        at: now,
      });
      if (room.chat.length > MAX_CHAT) room.chat.splice(0, room.chat.length - MAX_CHAT);
      room.updatedAt = now;
      room.revision += 1;
      return { ok: true, status: 200, payload: { state: publicState(room) } };
    }
    case "vote-skip": {
      const member = requireMember(room, body);
      if (!member) return { ok: false, status: 403, error: "Join the room first" };
      if (!checkRate(room, member.id, now)) return { ok: false, status: 429, error: "Too many requests, slow down" };
      if (!room.skipVotes.includes(member.id)) {
        room.skipVotes.push(member.id);
      }
      const skipNeeded = Math.max(1, Math.ceil(room.members.length / 2));
      let skipped = false;
      if (room.skipVotes.length >= skipNeeded) {
        advanceTrack(room);
        skipped = true;
        room.chat.push({ id: makeId("m"), memberId: "system", name: "System", avatar: "", text: "Track skipped by vote", at: now });
        if (room.chat.length > MAX_CHAT) room.chat.splice(0, room.chat.length - MAX_CHAT);
      }
      room.updatedAt = now;
      room.revision += 1;
      return { ok: true, status: 200, payload: { skipped, state: publicState(room) } };
    }
    case "chat": {
      const member = requireMember(room, body);
      if (!member) return { ok: false, status: 403, error: "Join the room first" };
      if (!checkRate(room, member.id, now)) return { ok: false, status: 429, error: "Sending messages too fast" };
      const text = cleanText(body.text, 240);
      if (!text) return { ok: false, status: 400, error: "Message is empty" };
      const avatar = member.avatar || cleanAvatar(body.avatar);
      room.chat.push({ id: makeId("m"), memberId: member.id, name: member.name, avatar, text, at: now });
      if (room.chat.length > MAX_CHAT) room.chat.splice(0, room.chat.length - MAX_CHAT);
      room.updatedAt = now;
      room.revision += 1;
      return { ok: true, status: 200, payload: { state: publicState(room) } };
    }
    case "react": {
      const member = requireMember(room, body);
      if (!member) return { ok: false, status: 403, error: "Join the room first" };
      if (!checkRate(room, member.id, now)) return { ok: false, status: 429, error: "Reacting too fast" };
      const kind = cleanText(body.kind, 16).toLowerCase();
      if (!ALLOWED_REACTIONS.has(kind)) return { ok: false, status: 400, error: "Unsupported reaction" };
      const existingIdx = room.reactions.findIndex(
        (r) => r.kind === kind && (r.memberId === member.id || (!r.memberId && r.memberName === member.name)),
      );
      if (existingIdx >= 0) {
        room.reactions = room.reactions.filter(
          (r) => !(r.kind === kind && (r.memberId === member.id || (!r.memberId && r.memberName === member.name))),
        );
      } else {
        room.reactions.push({ id: makeId("r"), memberId: member.id, memberName: member.name, kind, at: now });
        if (room.reactions.length > MAX_REACTIONS) room.reactions.splice(0, room.reactions.length - MAX_REACTIONS);
      }
      room.updatedAt = now;
      room.revision += 1;
      return { ok: true, status: 200, payload: { state: publicState(room) } };
    }
    default:
      return { ok: false, status: 404, error: "Unknown room action" };
  }
}
