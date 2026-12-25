package com.dropfast.android.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.graphics.Color
import coil.imageLoader
import coil.request.ImageRequest
import com.dropfast.android.model.TrackItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class SongVibe(
    val primary: Color,
    val secondary: Color,
    val glow: Color,
    val label: String,
    val palette: List<Color> = listOf(primary, secondary, Color(0xFFF4F6FA), Color(0xFFD6DCED))
)

// Extracts a cohesive 4-tone editorial palette from each song's cover art plus mood fallbacks.
object SongVibeEngine {
    private val cache = ConcurrentHashMap<String, SongVibe>()

    private fun hsvColor(hue: Float, sat: Float, value: Float): Color {
        val h = ((hue % 360f) + 360f) % 360f
        // Keep greens softly desaturated (mist/sage) so lyrics never turn garish neon green.
        val s = if (h in 78f..168f) sat.coerceAtMost(0.18f) else sat.coerceIn(0.06f, 0.34f)
        return Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, value.coerceIn(0.45f, 1.0f))))
    }

    private fun buildPalette(domHue: Float): List<Color> = listOf(
        hsvColor(domHue, 0.30f, 1.0f),
        hsvColor(domHue + 28f, 0.24f, 0.98f),
        hsvColor(domHue - 24f, 0.14f, 0.99f),
        hsvColor(domHue + 180f, 0.16f, 0.98f)
    )

    private fun moodFallback(track: TrackItem): SongVibe {
        val text = "${track.title} ${track.displayArtist}".lowercase()
        return when {
            listOf("shade", "night", "dark", "rain", "blue", "sad", "moon", "midnight", "alone", "cry", "cold").any { text.contains(it) } ->
                SongVibe(
                    Color(0xFFB4C6FF), Color(0xFFE3DCFF), Color(0xFF42548E), "Twilight",
                    listOf(Color(0xFFB4C6FF), Color(0xFFE3DCFF), Color(0xFFF2F5FA), Color(0xFFC2E2F0))
                )
            listOf("love", "rose", "heart", "pink", "crush", "kiss", "sweet", "darling", "baby", "valentine").any { text.contains(it) } ->
                SongVibe(
                    Color(0xFFFFB8CC), Color(0xFFFFDFC7), Color(0xFF9E4F6A), "Rose",
                    listOf(Color(0xFFFFB8CC), Color(0xFFFFDFC7), Color(0xFFFFF2F6), Color(0xFFDDC8FF))
                )
            listOf("golden", "sun", "summer", "fire", "warm", "orange", "happy", "bright", "dance", "party").any { text.contains(it) } ->
                SongVibe(
                    Color(0xFFFFDC96), Color(0xFFFFECC7), Color(0xFF9C723A), "Sunlit",
                    listOf(Color(0xFFFFDC96), Color(0xFFFFC8B0), Color(0xFFFFF7EC), Color(0xFFD8DDF0))
                )
            listOf("chill", "lofi", "green", "forest", "mint", "ocean", "wave", "calm", "sleep", "breeze").any { text.contains(it) } ->
                SongVibe(
                    Color(0xFFC4E0DE), Color(0xFFDDE6F5), Color(0xFF3E6868), "Calm",
                    listOf(Color(0xFFC4E0DE), Color(0xFFDDE6F5), Color(0xFFF4F7F6), Color(0xFFEBDFCC))
                )
            listOf("phonk", "bass", "drift", "blood", "hell", "rage", "hard", "red").any { text.contains(it) } ->
                SongVibe(
                    Color(0xFFFFB0AC), Color(0xFFFFD8C8), Color(0xFF8C3B3E), "Energy",
                    listOf(Color(0xFFFFB0AC), Color(0xFFFFD8C8), Color(0xFFF6F2F2), Color(0xFFCBD4EC))
                )
            else ->
                SongVibe(
                    Color(0xFFC8D2F2), Color(0xFFE6DCF4), Color(0xFF4A5478), "Balanced",
                    listOf(Color(0xFFC8D2F2), Color(0xFFE6DCF4), Color(0xFFF5F4F2), Color(0xFFEBDCCB))
                )
        }
    }

    suspend fun detect(context: Context, track: TrackItem): SongVibe {
        val key = track.videoId.ifBlank { track.thumb }
        if (key.isNotBlank()) cache[key]?.let { return it }

        val mood = moodFallback(track)
        if (track.thumb.isBlank()) return mood

        val extracted = withContext(Dispatchers.IO) {
            runCatching {
                val loader = context.imageLoader
                val req = ImageRequest.Builder(context)
                    .data(track.thumb)
                    .size(40, 40)
                    .allowHardware(false)
                    .build()
                val drawable = loader.execute(req).drawable as? BitmapDrawable ?: return@runCatching null
                val bmp = Bitmap.createScaledBitmap(drawable.bitmap, 28, 28, true)
                val hueBins = FloatArray(12)
                val hueSatSum = FloatArray(12)
                val hsv = FloatArray(3)
                for (y in 0 until bmp.height) {
                    for (x in 0 until bmp.width) {
                        val px = bmp.getPixel(x, y)
                        android.graphics.Color.colorToHSV(px, hsv)
                        val sat = hsv[1]
                        val v = hsv[2]
                        if (sat > 0.16f && v > 0.14f && v < 0.96f) {
                            val bin = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                            val weight = sat * sat * (0.5f + v)
                            hueBins[bin] += weight
                            hueSatSum[bin] += hsv[0] * weight
                        }
                    }
                }
                val bestBin = hueBins.indices.maxByOrNull { hueBins[it] } ?: return@runCatching null
                if (hueBins[bestBin] < 1.2f) return@runCatching null
                val domHue = (hueSatSum[bestBin] / hueBins[bestBin]).coerceIn(0f, 360f)
                val pal = buildPalette(domHue)
                val secHue = (domHue + if (abs(domHue - 210f) < 60f) 42f else -36f + 360f) % 360f
                val glow = hsvColor(domHue, 0.34f, 0.56f)
                val vibeName = when {
                    domHue < 25f || domHue >= 340f -> "Coral"
                    domHue < 58f -> "Amber"
                    domHue < 100f -> "Warm"
                    domHue < 168f -> "Mist"
                    domHue < 210f -> "Ocean"
                    domHue < 260f -> "Indigo"
                    domHue < 305f -> "Violet"
                    else -> "Rose"
                }
                SongVibe(pal[0], hsvColor(secHue, 0.10f, 0.99f), glow, vibeName, pal)
            }.getOrNull()
        } ?: mood

        if (key.isNotBlank()) cache[key] = extracted
        return extracted
    }
}
