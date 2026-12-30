package com.dropfast.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.dropfast.android.audio.PlaybackController
import com.dropfast.android.data.UpdateChecker
import com.dropfast.android.ui.DropfastRoot
import com.dropfast.android.ui.DropfastTheme

class MainActivity : ComponentActivity() {
    private lateinit var playback: PlaybackController
    private val openUpdateTrigger = mutableStateOf(false)

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        // Ask HyperOS / Android LTPO for the highest supported refresh rate at native resolution (e.g., 120Hz).
        runCatching {
            val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
            val cur = disp?.mode
            val best = disp?.supportedModes
                ?.filter { cur == null || (it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight) }
                ?.maxByOrNull { it.refreshRate }
            if (best != null && best.refreshRate > 60f) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = best.modeId
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val app = application as DropfastApp
        playback = PlaybackController(this, app.api, app.store)
        openUpdateTrigger.value = intent?.getBooleanExtra(UpdateChecker.EXTRA_OPEN_UPDATE_TAB, false) == true

        setContent {
            DropfastTheme {
                DropfastRoot(
                    api = app.api,
                    store = app.store,
                    playback = playback,
                    openUpdateRequest = openUpdateTrigger.value,
                    onConsumeOpenUpdate = { openUpdateTrigger.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(UpdateChecker.EXTRA_OPEN_UPDATE_TAB, false)) {
            openUpdateTrigger.value = true
        }
    }

    override fun onDestroy() {
        playback.release()
        super.onDestroy()
    }
}
