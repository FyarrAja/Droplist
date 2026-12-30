package com.dropfast.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dropfast.android.model.PersistedLibrary
import com.dropfast.android.model.TrackItem
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

const val QUIZ_ROUNDS = 10
const val QUIZ_SECONDS = 15

data class QuizRound(
    val answer: TrackItem,
    val choices: List<TrackItem>,
    val selected: Int? = null,
    val startedAtMs: Long = System.currentTimeMillis()
)

data class QuizUiState(
    val active: Boolean = false,
    val finished: Boolean = false,
    val roundIndex: Int = 0,
    val totalRounds: Int = 0,
    val score: Int = 0,
    val streak: Int = 0,
    val correct: Int = 0,
    val pool: List<TrackItem> = emptyList(),
    val current: QuizRound? = null,
    val error: String? = null
) {
    val hidingTrack: Boolean get() = active && current?.selected == null
}

fun buildQuizRound(pool: List<TrackItem>, index: Int): QuizRound? {
    if (index !in pool.indices) return null
    val answer = pool[index]
    val distractors = pool.filter { it.videoId != answer.videoId }.shuffled().take(3)
    val choices = (listOf(answer) + distractors).shuffled()
    return QuizRound(answer = answer, choices = choices, selected = null, startedAtMs = System.currentTimeMillis())
}

@Composable
private fun CountdownRing(
    fraction: Float,
    color: Color,
    revealed: Boolean,
    content: @Composable () -> Unit
) {
    Box(modifier = Modifier.size(168.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension * 0.39f
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val ticks = 48
            for (i in 0 until ticks) {
                val angle = (-PI / 2.0) + (i.toDouble() / ticks) * (2.0 * PI)
                val dx = cos(angle).toFloat()
                val dy = sin(angle).toFloat()
                val lit = (i.toFloat() / ticks) <= fraction.coerceIn(0f, 1f)
                val col = when {
                    revealed -> color.copy(alpha = 0.55f)
                    lit -> color.copy(alpha = 0.90f)
                    else -> Color(0x28FFFFFF)
                }
                val boost = if (i % 4 == 0) 3.dp.toPx() else 0f
                val rIn = radius + 8.dp.toPx()
                val rOut = radius + 14.dp.toPx() + boost
                drawLine(col, center + Offset(dx * rIn, dy * rIn), center + Offset(dx * rOut, dy * rOut), strokeWidth = if (i % 4 == 0) 2.2.dp.toPx() else 1.3.dp.toPx())
            }
            val arcTopLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)
            drawArc(Color(0x26FFFFFF), 0f, 360f, false, arcTopLeft, arcSize, style = Stroke(width = 7.dp.toPx()))
            if (fraction > 0.005f) {
                drawArc(color, -90f, fraction.coerceIn(0f, 1f) * 360f, false, arcTopLeft, arcSize, style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round))
            }
            drawCircle(Color(0x10FFFFFF), radius = radius - 10.dp.toPx(), center = center)
        }
        content()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizScreen(
    library: PersistedLibrary,
    homePool: List<TrackItem>,
    quiz: QuizUiState,
    hazeState: HazeState,
    bottomPadding: PaddingValues,
    onUpdateQuiz: (QuizUiState) -> Unit,
    onPlaySnippet: (TrackItem) -> Unit,
    onRecordPoints: (earned: Int, totalScore: Int) -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenAccount: () -> Unit,
    hasUpdateDot: Boolean = false
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(quiz.active, quiz.current?.startedAtMs, quiz.current?.selected) {
        if (quiz.active && quiz.current?.selected == null) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(80)
            }
        }
    }

    val topArtists = remember(library.liked, library.accountLiked, library.history) {
        (library.allLiked + library.history)
            .mapNotNull { it.displayArtist.split(",").firstOrNull()?.trim()?.takeIf(String::isNotBlank) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
    }

    fun startQuiz() {
        val unique = (library.allLiked + library.history + homePool)
            .filter { it.isSong }
            .distinctBy { it.videoId }
            .shuffled()
        if (unique.size < 4) {
            onUpdateQuiz(quiz.copy(active = false, finished = false, error = "Putar atau sukai minimal 4 lagu dulu untuk mulai."))
            return
        }
        val total = minOf(QUIZ_ROUNDS, unique.size)
        val first = buildQuizRound(unique, 0) ?: return
        onUpdateQuiz(
            QuizUiState(
                active = true,
                finished = false,
                roundIndex = 0,
                totalRounds = total,
                score = 0,
                streak = 0,
                correct = 0,
                pool = unique,
                current = first,
                error = null
            )
        )
        onPlaySnippet(first.answer)
    }

    fun answerChoice(idx: Int) {
        val r = quiz.current ?: return
        if (r.selected != null || idx !in r.choices.indices) return
        val right = r.choices[idx].videoId == r.answer.videoId
        val elapsedSec = ((System.currentTimeMillis() - r.startedAtMs) / 1000L).coerceIn(0L, QUIZ_SECONDS.toLong()).toInt()
        val earned = if (right) 100 + (QUIZ_SECONDS - elapsedSec) * 5 else 0
        val newScore = quiz.score + earned
        val updated = quiz.copy(
            score = newScore,
            streak = if (right) quiz.streak + 1 else 0,
            correct = if (right) quiz.correct + 1 else quiz.correct,
            current = r.copy(selected = idx)
        )
        onUpdateQuiz(updated)
        if (right) onRecordPoints(earned, newScore)
    }

    fun nextRound() {
        val nextIdx = quiz.roundIndex + 1
        if (nextIdx >= quiz.totalRounds || nextIdx >= quiz.pool.size) {
            onUpdateQuiz(quiz.copy(active = false, finished = true, current = null))
            return
        }
        val r = buildQuizRound(quiz.pool, nextIdx) ?: return
        onUpdateQuiz(quiz.copy(roundIndex = nextIdx, current = r))
        onPlaySnippet(r.answer)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        flingBehavior = rememberDropfastFling(),
        contentPadding = PaddingValues(
            top = 4.dp,
            bottom = bottomPadding.calculateBottomPadding() + 18.dp,
            start = 14.dp,
            end = 14.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TopGlassHeader(
                title = "Tebak Lagu",
                subtitle = "Statistik lokal & kuis 10 ronde anti-nyontek",
                signedIn = library.cookieHeader.isNotBlank(),
                accountPhoto = library.accountPhoto,
                hazeState = hazeState,
                onOpenWallpaper = onOpenWallpaper,
                onOpenProfile = onOpenAccount,
                hasUpdateDot = hasUpdateDot
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .softGlass(RoundedCornerShape(22.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    QuizStat(library.allLiked.size.toString(), "Disukai")
                    QuizStat(library.history.size.toString(), "Riwayat")
                    QuizStat(library.searchHistory.size.toString(), "Cari")
                    QuizStat(library.quizBestScore.toString(), "Terbaik")
                    QuizStat(library.quizTotalPoints.toString(), "Poin")
                }
                if (topArtists.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x18FFFFFF)))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Artis teratas:", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint, modifier = Modifier.padding(top = 4.dp, end = 2.dp))
                        topArtists.forEach { (name, count) ->
                            Text(
                                "$name · $count",
                                style = MaterialTheme.typography.labelSmall,
                                color = DropfastColors.Muted,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x18FFFFFF))
                                    .border(0.6.dp, Color(0x28FFFFFF), CircleShape)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .softGlass(RoundedCornerShape(24.dp), tintColor = Color(0x5E14141C), sheenAlpha = 0.14f)
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                val r = quiz.current
                when {
                    quiz.active && r != null -> {
                        val revealed = r.selected != null
                        val pickedRight = r.selected?.let { r.choices.getOrNull(it)?.videoId == r.answer.videoId } == true
                        val elapsedF = ((nowMs - r.startedAtMs) / 1000f).coerceIn(0f, QUIZ_SECONDS.toFloat())
                        val frac = if (revealed) 1f else ((QUIZ_SECONDS - elapsedF) / QUIZ_SECONDS).coerceIn(0f, 1f)
                        val leftSec = if (revealed) 0 else (QUIZ_SECONDS - elapsedF.toInt()).coerceAtLeast(0)
                        val ringColor = when {
                            revealed && pickedRight -> Color(0xFF3CD08A)
                            revealed -> Color(0xFFF06464)
                            leftSec <= 3 -> Color(0xFFF06464)
                            leftSec <= 6 -> Color(0xFFF0BA58)
                            else -> Color(0xFF6CC0FF)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Ronde ${quiz.roundIndex + 1} / ${quiz.totalRounds}", style = MaterialTheme.typography.labelMedium, color = DropfastColors.Muted)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (quiz.streak >= 2) {
                                    Row(
                                        modifier = Modifier.clip(CircleShape).background(Color(0x28F0BA58)).border(0.7.dp, Color(0x66F0BA58), CircleShape).padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFFF0BA58), modifier = Modifier.size(13.dp))
                                        Text("${quiz.streak}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF0BA58), fontWeight = FontWeight.Bold)
                                    }
                                }
                                Text(
                                    "${quiz.score} pts",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF6CC0FF),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(CircleShape).background(Color(0x226CC0FF)).border(0.7.dp, Color(0x556CC0FF), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        CountdownRing(fraction = frac, color = ringColor, revealed = revealed) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (revealed) {
                                    Icon(if (pickedRight) Icons.Rounded.Check else Icons.Rounded.Close, null, tint = ringColor, modifier = Modifier.size(48.dp))
                                    Text(if (pickedRight) "Benar!" else "Kurang tepat", style = MaterialTheme.typography.labelMedium, color = ringColor)
                                } else {
                                    Text("$leftSec", style = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp), color = Color.White)
                                    Text(if (leftSec == 0) "waktu habis" else "detik tersisa", style = MaterialTheme.typography.labelSmall, color = if (leftSec == 0) Color(0xFFF06464) else DropfastColors.Faint)
                                }
                            }
                        }

                        Text(
                            if (revealed) (if (pickedRight) "Mantap!" else "Coba lagi ronde berikutnya") else "Lagu apa yang diputar?",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )

                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            r.choices.forEachIndexed { idx, choice ->
                                val isRight = choice.videoId == r.answer.videoId
                                val isPicked = r.selected == idx
                                val fill = when {
                                    revealed && isRight -> Color(0x323CD08A)
                                    revealed && isPicked -> Color(0x32F06464)
                                    else -> Color(0x16FFFFFF)
                                }
                                val rim = when {
                                    revealed && isRight -> Color(0xBB3CD08A)
                                    revealed && isPicked -> Color(0xBBF06464)
                                    else -> Color(0x2AFFFFFF)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(fill)
                                        .border(0.8.dp, rim, RoundedCornerShape(14.dp))
                                        .clickable(enabled = !revealed) { answerChoice(idx) }
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(26.dp).clip(CircleShape).background(if (revealed && (isRight || isPicked)) rim else Color(0x24FFFFFF)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, color = if (revealed && isRight) Color(0xFF0A1410) else Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(choice.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(choice.displayArtist, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (revealed && (isRight || isPicked)) {
                                        Icon(if (isRight) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel, null, tint = if (isRight) Color(0xFF3CD08A) else Color(0xFFF06464), modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }

                        if (revealed) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0x18FFFFFF))
                                    .border(0.7.dp, Color(0x28FFFFFF), RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ArtworkImage(url = r.answer.thumb, size = 44.dp, cornerRadius = 8.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(r.answer.title, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(r.answer.displayArtist, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Icon(Icons.Rounded.Lock, null, tint = DropfastColors.Faint, modifier = Modifier.size(13.dp))
                                Text("Mini player & judul lagu disembunyikan sampai kamu menjawab.", style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .glassButtonPill(active = false, shape = CircleShape)
                                    .clickable { onPlaySnippet(r.answer) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Putar ulang", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(if (revealed) DropfastColors.Accent else Color(0x28FFFFFF))
                                    .clickable { nextRound() },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.SkipNext, null, tint = if (revealed) DropfastColors.OnAccent else Color.White, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (revealed) "Lanjut" else "Lewati", style = MaterialTheme.typography.labelMedium, color = if (revealed) DropfastColors.OnAccent else Color.White)
                            }
                        }
                    }

                    quiz.finished -> {
                        CountdownRing(fraction = 1f, color = Color(0xFF3CD08A), revealed = true) {
                            Icon(Icons.Rounded.EmojiEvents, null, tint = Color(0xFFF0BA58), modifier = Modifier.size(46.dp))
                        }
                        Text("Selesai!", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuizPill("Skor ${quiz.score}")
                            QuizPill("Benar ${quiz.correct}/${quiz.totalRounds}")
                            QuizPill("Best ${library.quizBestScore}")
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(CircleShape)
                                .background(DropfastColors.Accent)
                                .clickable { startQuiz() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Main lagi", style = MaterialTheme.typography.labelMedium, color = DropfastColors.OnAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    else -> {
                        CountdownRing(fraction = 0.72f, color = Color(0xFF6CC0FF), revealed = false) {
                            Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFF6CC0FF), modifier = Modifier.size(40.dp))
                        }
                        Text("Siap tes telingamu?", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text(
                            "10 ronde lagu dari daftar suka, riwayat, atau beranda. Mini player & layar lirik otomatis dikunci sampai kamu memilih.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DropfastColors.Muted
                        )
                        quiz.error?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = DropfastColors.WarnAmber)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(CircleShape)
                                .background(DropfastColors.Accent)
                                .clickable { startQuiz() },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.SportsEsports, null, tint = DropfastColors.OnAccent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Mulai 10 ronde", style = MaterialTheme.typography.labelMedium, color = DropfastColors.OnAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
        Text(label, style = MaterialTheme.typography.labelSmall, color = DropfastColors.Faint)
    }
}

@Composable
private fun QuizPill(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color(0x1CFFFFFF))
            .border(0.7.dp, Color(0x30FFFFFF), CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}
