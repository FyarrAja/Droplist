package com.dropfast.android.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dropfast.android.BuildConfig
import com.dropfast.android.MainActivity
import com.dropfast.android.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ReleaseUpdate(
    val version: String,
    val apkName: String,
    val apkUrl: String,
    val checksumUrl: String?,
    val notes: String
)

object UpdateChecker {
    private const val LATEST_API = "https://api.github.com/repos/FyarrAja/Droplist/releases/latest"
    private const val MAX_APK_BYTES = 64L * 1024L * 1024L
    private const val UPDATE_CHANNEL_ID = "dropfast_updates"
    private const val UPDATE_NOTIF_ID = 4401
    private const val PREF_META = "dropfast_meta"
    private const val KEY_LAST_NOTIFIED = "last_notified_update_version"
    const val EXTRA_OPEN_UPDATE_TAB = "open_update_tab"
    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private fun isAllowedUrl(url: String): Boolean = runCatching {
        val uri = URI(url)
        uri.scheme.equals("https", true) && uri.host?.lowercase() in ALLOWED_HOSTS
    }.getOrDefault(false)

    private fun parseVersion(raw: String): List<Int>? {
        val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        val parts = clean.split('.').map { it.toIntOrNull() ?: return null }
        return if (parts.size == 3) parts else null
    }

    private fun isNewer(remote: String, current: String): Boolean {
        val r = parseVersion(remote) ?: return false
        val c = parseVersion(current) ?: return false
        for (i in 0..2) {
            if (r[i] != c[i]) return r[i] > c[i]
        }
        return false
    }

    suspend fun checkLatest(): Result<ReleaseUpdate?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "DropfastAndroid/${BuildConfig.VERSION_NAME}")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
                if (!isNewer(tag, BuildConfig.VERSION_NAME)) return@runCatching null
                val assets = obj["assets"]?.jsonArray.orEmpty()
                var apkName = ""
                var apkUrl = ""
                var checksumUrl: String? = null
                for (el in assets) {
                    val a = el.jsonObject
                    val name = a["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val dl = a["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (name.endsWith(".apk", ignoreCase = true) && isAllowedUrl(dl) && apkUrl.isBlank()) {
                        apkName = name
                        apkUrl = dl
                    } else if (name.equals("SHA256SUMS.txt", ignoreCase = true) && isAllowedUrl(dl)) {
                        checksumUrl = dl
                    }
                }
                if (apkUrl.isBlank()) return@runCatching null
                val notes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty().trim().take(1600)
                ReleaseUpdate(
                    version = tag.removePrefix("v").removePrefix("V"),
                    apkName = apkName,
                    apkUrl = apkUrl,
                    checksumUrl = checksumUrl,
                    notes = notes
                )
            }
        }
    }

    private fun expectedSha256(checksumUrl: String, assetName: String): String? = runCatching {
        val req = Request.Builder().url(checksumUrl).header("User-Agent", "DropfastAndroid/${BuildConfig.VERSION_NAME}").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            resp.body?.string().orEmpty().lineSequence().firstNotNullOfOrNull { line ->
                val parts = line.trim().split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && parts[0].length == 64 && parts[1].trimStart('*') == assetName) parts[0] else null
            }
        }
    }.getOrNull()

    fun notifyUpdateAvailable(context: Context, update: ReleaseUpdate) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val prefs = context.getSharedPreferences(PREF_META, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_LAST_NOTIFIED, "") == update.version) {
            return
        }
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                UPDATE_CHANNEL_ID,
                "Pembaruan Dropfast",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifikasi saat versi baru Dropfast tersedia"
            }
            mgr.createNotificationChannel(ch)
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_UPDATE_TAB, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            UPDATE_NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dropfast)
            .setContentTitle("Update Dropfast v${update.version} tersedia")
            .setContentText("Ketuk untuk melihat pembaruan dan pasang langsung.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIF_ID, notif)
            prefs.edit().putString(KEY_LAST_NOTIFIED, update.version).apply()
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        update: ReleaseUpdate,
        onProgress: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(isAllowedUrl(update.apkUrl)) { "URL update tidak valid" }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val dest = File(dir, "dropfast-update.apk")
            if (dest.exists()) dest.delete()

            val expected = update.checksumUrl?.let { expectedSha256(it, update.apkName) }
            val req = Request.Builder()
                .url(update.apkUrl)
                .header("User-Agent", "DropfastAndroid/${BuildConfig.VERSION_NAME}")
                .build()
            http.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "Gagal mengunduh update (${resp.code})" }
                val body = resp.body ?: error("Respons update kosong")
                val total = body.contentLength()
                val md = MessageDigest.getInstance("SHA-256")
                var received = 0L
                body.byteStream().use { input ->
                    dest.outputStream().use { output ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            received += n
                            check(received <= MAX_APK_BYTES) { "Ukuran APK melebihi batas aman" }
                            md.update(buf, 0, n)
                            output.write(buf, 0, n)
                            if (total > 0L) {
                                onProgress((received.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                if (expected != null) {
                    val actual = md.digest().joinToString("") { "%02x".format(it) }
                    if (!actual.equals(expected, ignoreCase = true)) {
                        dest.delete()
                        error("Checksum APK tidak cocok")
                    }
                }
            }

            withContext(Dispatchers.Main) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                    val permIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(permIntent)
                    return@withContext "Izinkan instalasi lalu ketuk Update lagi"
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                "Membuka installer v${update.version}..."
            }
        }
    }
}
