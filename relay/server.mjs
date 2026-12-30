import http from "node:http";
import { applyRoomAction, createRoomState, isValidCode, makeCode, normalizeCode, publicState } from "./room-core.mjs";

const PORT = Number(process.env.PORT || 8787);
const HOST = process.env.HOST || "127.0.0.1";
const MAX_BODY = 16 * 1024;
const ROOM_TTL_MS = 6 * 60 * 60 * 1000;
const rooms = new Map();

setInterval(() => {
  const cutoff = Date.now() - ROOM_TTL_MS;
  for (const [code, room] of rooms) {
    if (room.updatedAt < cutoff && room.members.length === 0) rooms.delete(code);
  }
}, 10 * 60 * 1000).unref();

function send(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    "content-type": "application/json; charset=utf-8",
    "access-control-allow-origin": "*",
    "access-control-allow-methods": "GET,POST,OPTIONS",
    "access-control-allow-headers": "content-type",
  });
  res.end(body);
}

function readJson(req) {
  return new Promise((resolve, reject) => {
    let size = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY) {
        reject(new Error("payload too large"));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      if (chunks.length === 0) return resolve({});
      try {
        resolve(JSON.parse(Buffer.concat(chunks).toString("utf8")));
      } catch {
        reject(new Error("invalid json"));
      }
    });
    req.on("error", reject);
  });
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url || "/", `http://${HOST}:${PORT}`);
  if (req.method === "OPTIONS") return send(res, 204, {});
  if (req.method === "GET" && url.pathname === "/health") {
    return send(res, 200, { ok: true, rooms: rooms.size });
  }
  if (req.method === "POST" && url.pathname === "/rooms") {
    try {
      const body = await readJson(req);
      let code = makeCode();
      while (rooms.has(code)) code = makeCode();
      const room = createRoomState(code, body.name, body.hostName, body.hostAvatar);
      rooms.set(code, room);
      return send(res, 201, {
        code,
        hostId: room.hostId,
        hostToken: room.hostToken,
        memberToken: room.memberTokens[room.hostId],
        state: publicState(room),
      });
    } catch (err) {
      return send(res, 400, { error: err.message });
    }
  }
  const match = url.pathname.match(/^\/rooms\/([A-Za-z0-9-]+)(?:\/([a-z-]+))?$/);
  if (!match) return send(res, 404, { error: "Not found" });
  const code = normalizeCode(match[1]);
  const action = match[2] || "state";
  if (!isValidCode(code)) return send(res, 400, { error: "Invalid room code format" });
  const room = rooms.get(code);
  if (!room) return send(res, 404, { error: "Room not found" });

  if (req.method === "GET" && action === "state") {
    return send(res, 200, { state: publicState(room) });
  }
  if (req.method === "POST") {
    try {
      const body = await readJson(req);
      const result = applyRoomAction(room, action, body);
      if (!result.ok) return send(res, result.status, { error: result.error });
      return send(res, result.status, result.payload);
    } catch (err) {
      return send(res, 400, { error: err.message });
    }
  }
  return send(res, 405, { error: "Method not allowed" });
});

server.listen(PORT, HOST, () => {
  console.log(`Dropfast relay listening on http://${HOST}:${PORT}`);
});
