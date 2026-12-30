import assert from "node:assert/strict";
import { applyRoomAction, createRoomState, isValidCode, publicState } from "./room-core.mjs";

assert.equal(isValidCode("K7P2-QX9M"), true);
assert.equal(isValidCode("BAD!"), false);
assert.equal(isValidCode("0000-1111"), false);

const room = createRoomState("K7P2-QX9M", "Malam di Teras", "Raka", "https://example.com/raka.png");
const hostToken = room.hostToken;
assert.equal(room.members.length, 1);
assert.equal(room.members[0].isHost, true);
assert.equal(room.members[0].avatar, "https://example.com/raka.png");
assert.equal(publicState(room).hostToken, undefined);
assert.equal(publicState(room).memberTokens, undefined);

const joined = applyRoomAction(room, "join", { name: "Nayla", avatar: "javascript:bad" });
assert.equal(joined.ok, true);
const naylaId = joined.payload.memberId;
const naylaToken = joined.payload.memberToken;
assert.ok(naylaToken);
assert.equal(room.members[1].avatar, "");

const spoofChat = applyRoomAction(room, "chat", { memberId: naylaId, memberToken: "wrong", text: "Impersonated" });
assert.equal(spoofChat.ok, false);
assert.equal(spoofChat.status, 403);

const req1 = applyRoomAction(room, "request", {
  memberId: naylaId,
  memberToken: naylaToken,
  track: { videoId: "abc123", title: "Always", artist: "Daniel Caesar", thumb: "javascript:evil", durationMs: 225000 },
});
assert.equal(req1.ok, true);
assert.equal(publicState(room).nowPlaying.requestedBy, "Nayla");
assert.equal(publicState(room).nowPlaying.thumb, "");

const req2 = applyRoomAction(room, "request", {
  memberId: naylaId,
  memberToken: naylaToken,
  track: { videoId: "def456", title: "Best Friend", artist: "Rex Orange County", thumb: "https://i.ytimg.com/vi/def/hq.jpg", durationMs: 262000 },
});
assert.equal(req2.ok, true);
assert.equal(publicState(room).queue.length, 1);
assert.equal(publicState(room).queue[0].thumb, "https://i.ytimg.com/vi/def/hq.jpg");

const chat = applyRoomAction(room, "chat", { memberId: naylaId, memberToken: naylaToken, text: "Enak banget lagunya!" });
assert.equal(chat.ok, true);
assert.ok(publicState(room).chat.some((m) => m.text === "Enak banget lagunya!"));

const react = applyRoomAction(room, "react", { memberId: naylaId, memberToken: naylaToken, kind: "heart" });
assert.equal(react.ok, true);
assert.equal(applyRoomAction(room, "react", { memberId: naylaId, memberToken: naylaToken, kind: "star" }).ok, true);
assert.equal(applyRoomAction(room, "react", { memberId: naylaId, memberToken: naylaToken, kind: "sparkle" }).ok, true);
assert.equal(publicState(room).reactions.length, 3);
assert.equal(applyRoomAction(room, "react", { memberId: naylaId, memberToken: naylaToken, kind: "heart" }).ok, true);
assert.equal(publicState(room).reactions.filter((r) => r.kind === "heart").length, 0);
assert.equal(applyRoomAction(room, "react", { memberId: naylaId, memberToken: naylaToken, kind: "heart" }).ok, true);
assert.equal(publicState(room).reactions.filter((r) => r.kind === "heart").length, 1);

const badCtrl = applyRoomAction(room, "control", { hostToken: "wrong", action: "pause" });
assert.equal(badCtrl.ok, false);
assert.equal(badCtrl.status, 403);
const okCtrl = applyRoomAction(room, "control", { hostToken, action: "pause" });
assert.equal(okCtrl.ok, true);

const vote = applyRoomAction(room, "vote-skip", { memberId: naylaId, memberToken: naylaToken });
assert.equal(vote.ok, true);
assert.equal(vote.payload.skipped, true);
assert.equal(publicState(room).nowPlaying.videoId, "def456");

const spoofLeave = applyRoomAction(room, "leave", { memberId: room.hostId, memberToken: naylaToken });
assert.equal(spoofLeave.ok, false);
assert.equal(spoofLeave.status, 403);

const left = applyRoomAction(room, "leave", { memberId: room.hostId, memberToken: room.memberTokens[room.hostId] });
assert.equal(left.ok, true);
assert.equal(room.members[0].id, naylaId);
assert.equal(room.members[0].isHost, true);

console.log("dropfast-relay tests passed");
