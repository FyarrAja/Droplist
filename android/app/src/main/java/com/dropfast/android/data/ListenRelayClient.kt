package com.dropfast.android.data

import com.dropfast.android.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

const val DEFAULT_RELAY_URL = "https://dropfast-relay.rscripts-discord-analytics.workers.dev"

@Serializable
data class RoomTrack(
    val videoId: String = "",
    val title: String = "",
    val artist: String = "",
    val thumb: String = "",
    val durationMs: Long = 0L,
    val requestedBy: String = ""
) {
    fun toTrackItem(): TrackItem {
        val secs = (durationMs / 1000L).coerceAtLeast(0L)
        val dur = if (secs > 0L) "%d:%02d".format(secs / 60L, secs % 60L) else ""
        return TrackItem(
            title = title,
            subtitle = artist,
            artist = artist,
            duration = dur,
            thumb = thumb,
            videoId = videoId
        )
    }
}

data class ListenSessionState(
    val room: RoomState? = null,
    val memberId: String? = null,
    val memberToken: String? = null,
    val hostToken: String? = null,
    val serverUrl: String = DEFAULT_RELAY_URL,
    val displayName: String = "Listener",
    val status: String = "Terhubung ke relay HTTPS online. Bisa beda Wi-Fi atau kota.",
    val syncStatus: String = "Ready",
    val isError: Boolean = false,
    val busy: Boolean = false,
    val syncedVideoId: String = "",
    val lastPushedVideoId: String = "",
    val lastSeekSyncMs: Long = 0L,
    val lastHostPushMs: Long = 0L
) {
    val isHost: Boolean get() = hostToken != null
}

@Serializable
data class RoomMember(
    val id: String = "",
    val name: String = "",
    val avatar: String = "",
    val isHost: Boolean = false
)

@Serializable
data class RoomChat(
    val id: String = "",
    val memberId: String = "",
    val name: String = "",
    val avatar: String = "",
    val text: String = "",
    val at: Long = 0L
)

@Serializable
data class RoomReaction(
    val id: String = "",
    val memberName: String = "",
    val kind: String = ""
)

@Serializable
data class RoomState(
    val code: String = "",
    val name: String = "",
    val hostId: String = "",
    val nowPlaying: RoomTrack? = null,
    val positionMs: Long = 0L,
    val playing: Boolean = false,
    val queue: List<RoomTrack> = emptyList(),
    val members: List<RoomMember> = emptyList(),
    val chat: List<RoomChat> = emptyList(),
    val reactions: List<RoomReaction> = emptyList(),
    val skipVotes: Int = 0,
    val skipNeeded: Int = 1,
    val revision: Long = 0L
)

data class RoomCreated(
    val hostId: String,
    val hostToken: String,
    val memberToken: String,
    val state: RoomState
)

data class RoomJoined(
    val memberId: String,
    val memberToken: String,
    val state: RoomState
)

object ListenRelayClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    fun cleanRelayUrl(raw: String): Result<String> {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty() || trimmed == "http://127.0.0.1:8787") {
            return Result.success(DEFAULT_RELAY_URL)
        }
        return if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            Result.success(trimmed)
        } else {
            Result.failure(IllegalArgumentException("URL relay harus diawali https:// atau http://"))
        }
    }

    private fun parseError(body: String, fallback: String): String {
        return runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    private suspend fun execute(request: Request, server: String): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(request).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw IllegalStateException(parseError(raw, "Permintaan room ditolak (${res.code})"))
                }
                json.parseToJsonElement(raw).jsonObject
            }
        }.recoverCatching { err ->
            if (err is IllegalStateException) throw err
            throw IllegalStateException("Tidak bisa terhubung ke $server. Cek koneksi internet.")
        }
    }

    suspend fun createRoom(server: String, name: String, hostName: String, hostAvatar: String): Result<RoomCreated> {
        val base = cleanRelayUrl(server).getOrElse { return Result.failure(it) }
        val payload = buildJsonObject {
            put("name", name.ifBlank { "Malam di Teras" })
            put("hostName", hostName.ifBlank { "Host" })
            put("hostAvatar", hostAvatar)
        }
        val req = Request.Builder()
            .url("$base/rooms")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return execute(req, base).mapCatching { obj ->
            val stateObj = obj["state"] ?: error("Respons server tidak lengkap")
            RoomCreated(
                hostId = obj["hostId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                hostToken = obj["hostToken"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                memberToken = obj["memberToken"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                state = json.decodeFromJsonElement(RoomState.serializer(), stateObj)
            )
        }
    }

    suspend fun joinRoom(server: String, code: String, name: String, avatar: String): Result<RoomJoined> {
        val base = cleanRelayUrl(server).getOrElse { return Result.failure(it) }
        val cleanCode = code.trim().uppercase()
        if (cleanCode.isEmpty()) return Result.failure(IllegalArgumentException("Masukkan kode room dulu."))
        val payload = buildJsonObject {
            put("name", name.ifBlank { "Guest" })
            put("avatar", avatar)
        }
        val req = Request.Builder()
            .url("$base/rooms/$cleanCode/join")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return execute(req, base).mapCatching { obj ->
            val stateObj = obj["state"] ?: error("Respons server tidak lengkap")
            RoomJoined(
                memberId = obj["memberId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                memberToken = obj["memberToken"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                state = json.decodeFromJsonElement(RoomState.serializer(), stateObj)
            )
        }
    }

    suspend fun fetchState(server: String, code: String): Result<RoomState> {
        val base = cleanRelayUrl(server).getOrElse { return Result.failure(it) }
        val req = Request.Builder()
            .url("$base/rooms/${code.trim().uppercase()}/state")
            .get()
            .build()
        return execute(req, base).mapCatching { obj ->
            val stateObj = obj["state"] ?: error("Respons server tidak lengkap")
            json.decodeFromJsonElement(RoomState.serializer(), stateObj)
        }
    }

    suspend fun postAction(server: String, code: String, action: String, payload: JsonObject): Result<RoomState> {
        val base = cleanRelayUrl(server).getOrElse { return Result.failure(it) }
        val req = Request.Builder()
            .url("$base/rooms/${code.trim().uppercase()}/$action")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        return execute(req, base).mapCatching { obj ->
            val stateObj = obj["state"] ?: error("Respons server tidak lengkap")
            json.decodeFromJsonElement(RoomState.serializer(), stateObj)
        }
    }
}
