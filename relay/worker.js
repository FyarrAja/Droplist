import { applyRoomAction, createRoomState, isValidCode, makeCode, normalizeCode, publicState } from "./room-core.mjs";

const MAX_BODY_BYTES = 16 * 1024;
const ROOM_TTL_MS = 6 * 60 * 60 * 1000;
const ALLOWED_ACTIONS = new Set(["state", "join", "leave", "request", "vote-skip", "chat", "react", "control"]);
const SECURITY_HEADERS = {
  "content-type": "application/json; charset=utf-8",
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET,POST,OPTIONS",
  "access-control-allow-headers": "content-type",
  "x-content-type-options": "nosniff",
  "cache-control": "no-store",
  "referrer-policy": "no-referrer",
};

function jsonResponse(status, body) {
  return new Response(status === 204 ? null : JSON.stringify(body), { status, headers: SECURITY_HEADERS });
}

async function readJsonLimited(request) {
  const declared = Number(request.headers.get("content-length") || "0");
  if (declared > MAX_BODY_BYTES) return { error: "Request too large", status: 413 };
  const text = await request.text();
  if (new TextEncoder().encode(text).length > MAX_BODY_BYTES) return { error: "Request too large", status: 413 };
  if (!text) return { body: {} };
  try {
    const parsed = JSON.parse(text);
    return parsed && typeof parsed === "object" ? { body: parsed } : { error: "Invalid JSON body", status: 400 };
  } catch {
    return { error: "Invalid JSON body", status: 400 };
  }
}

export class ListenRoom {
  constructor(state) {
    this.state = state;
  }

  async alarm() {
    const room = await this.state.storage.get("room");
    if (!room || Date.now() - (room.updatedAt || 0) >= ROOM_TTL_MS) {
      await this.state.storage.deleteAll();
      return;
    }
    await this.state.storage.setAlarm((room.updatedAt || Date.now()) + ROOM_TTL_MS);
  }

  async fetch(request) {
    const url = new URL(request.url);
    const action = url.pathname.split("/").pop();
    let room = await this.state.storage.get("room");

    if (request.method === "POST" && action === "create") {
      if (room) return jsonResponse(409, { error: "Room code already exists" });
      const parsed = await readJsonLimited(request);
      if (parsed.error) return jsonResponse(parsed.status, { error: parsed.error });
      const body = parsed.body;
      room = createRoomState(normalizeCode(body.code), body.name, body.hostName, body.hostAvatar);
      await this.state.storage.put("room", room);
      await this.state.storage.setAlarm(Date.now() + ROOM_TTL_MS);
      return jsonResponse(201, {
        code: room.code,
        hostId: room.hostId,
        hostToken: room.hostToken,
        memberToken: room.memberTokens[room.hostId],
        state: publicState(room),
      });
    }
    if (!room) return jsonResponse(404, { error: "Room not found" });
    if (request.method === "GET" && action === "state") {
      return jsonResponse(200, { state: publicState(room) });
    }
    if (request.method === "POST" && ALLOWED_ACTIONS.has(action)) {
      const parsed = await readJsonLimited(request);
      if (parsed.error) return jsonResponse(parsed.status, { error: parsed.error });
      const result = applyRoomAction(room, action, parsed.body);
      if (!result.ok) return jsonResponse(result.status, { error: result.error });
      await this.state.storage.put("room", room);
      await this.state.storage.setAlarm(Date.now() + ROOM_TTL_MS);
      return jsonResponse(result.status, result.payload);
    }
    return jsonResponse(405, { error: "Method not allowed" });
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return jsonResponse(204, {});
    if (request.method === "GET" && url.pathname === "/health") {
      return jsonResponse(200, { ok: true, auth: "member-token", ttlHours: 6 });
    }
    if (request.method === "POST" && url.pathname === "/rooms") {
      const parsed = await readJsonLimited(request);
      if (parsed.error) return jsonResponse(parsed.status, { error: parsed.error });
      const code = makeCode();
      const stub = env.ROOMS.get(env.ROOMS.idFromName(code));
      return stub.fetch(
        new Request("https://room/create", {
          method: "POST",
          headers: { "content-type": "application/json" },
          body: JSON.stringify({ ...parsed.body, code }),
        }),
      );
    }
    const match = url.pathname.match(/^\/rooms\/([A-Za-z0-9-]+)(?:\/([a-z-]+))?$/);
    if (!match) return jsonResponse(404, { error: "Not found" });
    const code = normalizeCode(match[1]);
    const action = match[2] || "state";
    if (!isValidCode(code)) return jsonResponse(400, { error: "Invalid room code format" });
    if (!ALLOWED_ACTIONS.has(action)) return jsonResponse(404, { error: "Unknown room action" });
    if (action === "state" && request.method !== "GET") return jsonResponse(405, { error: "Method not allowed" });
    if (action !== "state" && request.method !== "POST") return jsonResponse(405, { error: "Method not allowed" });
    let body;
    if (request.method === "POST") {
      const declared = Number(request.headers.get("content-length") || "0");
      if (declared > MAX_BODY_BYTES) return jsonResponse(413, { error: "Request too large" });
      body = request.body;
    }
    const stub = env.ROOMS.get(env.ROOMS.idFromName(code));
    return stub.fetch(
      new Request(`https://room/${action}`, {
        method: request.method,
        headers: request.method === "POST" ? { "content-type": "application/json" } : undefined,
        body,
      }),
    );
  },
};
