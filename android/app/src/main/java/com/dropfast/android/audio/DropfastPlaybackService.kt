package com.dropfast.android.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.dropfast.android.DropfastApp
import com.dropfast.android.MainActivity
import com.dropfast.android.data.mashupCarveBands
import com.dropfast.android.model.EqPreset
import com.dropfast.android.model.MashupBlendMode

class DropfastPlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mixPlayer: ExoPlayer? = null
    private var httpFactory: DefaultHttpDataSource.Factory? = null
    private var mediaSession: MediaSession? = null
    private val dsp = DropfastDspProcessor()
    private val dspB = DropfastDspProcessor()
    private var activeMashupMode: MashupBlendMode? = null
    private var activeMashupSpeedA: Float = 1.0f
    private var audioManager: AudioManager? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = applyAudioEffects()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = applyAudioEffects()
    }

    companion object {
        private const val PLAYER_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"

        @Volatile
        var instance: DropfastPlaybackService? = null
            private set

        @Volatile
        var isSpeakerRoute: Boolean = true
            private set
    }

    private fun detectSpeakerRoute(): Boolean {
        val am = audioManager ?: return true
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val hasExternal = outputs.any { dev ->
            when (dev.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_AUX_LINE -> true
                else -> false
            }
        }
        return !hasExternal
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        instance = this
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(PLAYER_UA)
            .setDefaultRequestProperties(
                mapOf(
                    "Origin" to "https://music.youtube.com",
                    "Referer" to "https://music.youtube.com/"
                )
            )
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(16_000)
        this.httpFactory = httpFactory

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(dsp))
                    .build()
            }
        }

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        // Fast 400ms startup buffer eliminates sluggish playback start when tapping or skipping tracks.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 45_000, 400, 1200)
            .build()

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, exo)
            .setSessionActivity(openAppIntent)
            .build()
        player = exo
        applyAudioEffects()
    }

    fun applyAudioEffects() {
        val app = application as? DropfastApp ?: return
        val lib = app.store.state.value
        val speaker = detectSpeakerRoute()
        isSpeakerRoute = speaker
        val mashMode = activeMashupMode
        if (mashMode != null) {
            val (carveA, filterA) = mashupCarveBands(mashMode, isDeckA = true)
            val (carveB, filterB) = mashupCarveBands(mashMode, isDeckA = false)
            dsp.updateConfig(
                bandsDb = carveA,
                preampDb = -0.8f,
                bassBoost = false,
                bassStrength = 0,
                spatialAudio = false,
                autoAdaptive = false,
                speakerOutput = speaker,
                reverbWet = 0f,
                filterOpen = filterA,
                lofiEnabled = false,
                orbit8dEnabled = false,
                bypass = false
            )
            dspB.updateConfig(
                bandsDb = carveB,
                preampDb = -0.8f,
                bassBoost = false,
                bassStrength = 0,
                spatialAudio = false,
                autoAdaptive = false,
                speakerOutput = speaker,
                reverbWet = 0f,
                filterOpen = filterB,
                lofiEnabled = false,
                orbit8dEnabled = false,
                bypass = false
            )
            val sA = activeMashupSpeedA.coerceIn(0.80f, 1.25f)
            player?.playbackParameters = PlaybackParameters(sA, sA)
            return
        }
        dsp.updateConfig(
            bandsDb = lib.resolvedBands7(),
            preampDb = lib.eqPreset.preampDb,
            bassBoost = lib.bassBoost,
            bassStrength = lib.bassStrength,
            spatialAudio = lib.spatialAudio,
            autoAdaptive = lib.eqPreset == EqPreset.AUTO,
            speakerOutput = speaker,
            reverbWet = lib.soundReverb,
            filterOpen = lib.soundFilter,
            lofiEnabled = lib.soundLofi,
            orbit8dEnabled = lib.sound8d,
            bypass = lib.soundBypass
        )
        val spd = if (lib.soundBypass) 1.0f else lib.soundSpeed.coerceIn(0.75f, 1.25f)
        player?.playbackParameters = PlaybackParameters(spd, spd)
    }

    @OptIn(UnstableApi::class)
    fun startDeckB(url: String, initialVol: Float, startPosMs: Long = 0L, speed: Float = 1.0f, mashupMode: MashupBlendMode? = null, speedA: Float = 1.0f) {
        stopDeckB()
        val factory = httpFactory ?: return
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val renderersB = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(dspB))
                    .build()
            }
        }
        val exoB = ExoPlayer.Builder(this, renderersB)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .setAudioAttributes(audioAttrs, false)
            .build()
        exoB.setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
        if (startPosMs > 0L) {
            exoB.seekTo(startPosMs)
        }
        val sB = speed.coerceIn(0.80f, 1.25f)
        exoB.playbackParameters = PlaybackParameters(sB, sB)
        exoB.volume = initialVol.coerceIn(0f, 1f)
        exoB.prepare()
        exoB.play()
        mixPlayer = exoB
        if (mashupMode != null) {
            activeMashupMode = mashupMode
            activeMashupSpeedA = speedA.coerceIn(0.80f, 1.25f)
            applyAudioEffects()
        }
    }

    fun updateMashup(volA: Float, volB: Float, speedA: Float, speedB: Float, mode: MashupBlendMode) {
        player?.volume = volA.coerceIn(0f, 1f)
        mixPlayer?.volume = volB.coerceIn(0f, 1f)
        val sA = speedA.coerceIn(0.80f, 1.25f)
        val sB = speedB.coerceIn(0.80f, 1.25f)
        player?.playbackParameters = PlaybackParameters(sA, sA)
        mixPlayer?.playbackParameters = PlaybackParameters(sB, sB)
        activeMashupSpeedA = sA
        if (activeMashupMode != mode) {
            activeMashupMode = mode
            applyAudioEffects()
        }
    }

    fun setMashupPaused(paused: Boolean) {
        mixPlayer?.let { b ->
            if (paused) b.pause() else b.play()
        }
    }

    fun setMixVolumes(volA: Float, volB: Float, transitionFilterOpen: Float = 1f) {
        player?.volume = volA.coerceIn(0f, 1f)
        mixPlayer?.volume = volB.coerceIn(0f, 1f)
        dsp.setTransitionFilter(transitionFilterOpen)
    }

    fun getDeckBPositionMs(): Long = mixPlayer?.currentPosition?.coerceAtLeast(0L) ?: 0L

    fun stopDeckB() {
        val hadMashup = activeMashupMode != null
        activeMashupMode = null
        activeMashupSpeedA = 1.0f
        mixPlayer?.run {
            stop()
            release()
        }
        mixPlayer = null
        dsp.setTransitionFilter(1f)
        if (hadMashup) {
            applyAudioEffects()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val exo = player
        val stopWhenClosed = (application as? DropfastApp)?.store?.state?.value?.stopOnClose == true
        if (stopWhenClosed) {
            exo?.pause()
            exo?.stop()
            stopDeckB()
            stopSelf()
            return
        }
        if (exo == null || !exo.playWhenReady || exo.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        audioManager?.unregisterAudioDeviceCallback(deviceCallback)
        stopDeckB()
        instance = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }
}
