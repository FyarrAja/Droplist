package com.dropfast.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dropfast.android.model.TrackItem
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SleepClockOverlay(
    currentTrack: TrackItem?,
    sleepMinutesLeft: Int?,
    onDismiss: () -> Unit
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("EEEE, d MMMM", Locale("id", "ID")) }
    var now by remember { mutableStateOf(Date()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(15_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xD907080C), Color(0xCC0D0E14), Color(0xE806070B))
                )
            )
            .clickable { onDismiss() }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(42.dp)
                .softGlass(CircleShape, tintColor = Color(0x521C1D24))
                .clickable { onDismiss() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Close, "Tutup jam tidur", tint = Color.White, modifier = Modifier.size(20.dp))
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                dateFmt.format(now),
                style = MaterialTheme.typography.titleMedium,
                color = DropfastColors.Muted
            )
            Box(
                modifier = Modifier
                    .softGlass(RoundedCornerShape(32.dp), tintColor = Color(0x46151720), sheenAlpha = 0.14f)
                    .padding(horizontal = 36.dp, vertical = 22.dp)
            ) {
                Text(
                    timeFmt.format(now),
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 96.sp,
                    letterSpacing = 2.sp,
                    color = Color.White
                )
            }
            if (sleepMinutesLeft != null) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(DropfastColors.Accent.copy(alpha = 0.18f))
                        .border(0.8.dp, DropfastColors.Accent.copy(alpha = 0.5f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Bedtime, null, tint = DropfastColors.Accent, modifier = Modifier.size(14.dp))
                    Text("Berhenti otomatis dalam $sleepMinutesLeft menit", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Ketuk layar di mana saja untuk kembali", style = MaterialTheme.typography.bodySmall, color = DropfastColors.Faint)
        }

        currentTrack?.let { t ->
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .softGlass(CircleShape, tintColor = Color(0x52151720))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = DropfastColors.Accent, modifier = Modifier.size(15.dp))
                Text(
                    "${t.title} · ${t.displayArtist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
