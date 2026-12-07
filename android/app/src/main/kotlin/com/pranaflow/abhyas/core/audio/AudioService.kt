package com.pranaflow.abhyas.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import com.pranaflow.abhyas.engine.meditation.JapaStage
import com.pranaflow.abhyas.engine.player.AudioGuidanceEngine
import com.pranaflow.abhyas.engine.player.PracticePhase

enum class BellType {
    START,
    END,
    TRANSITION,
}

enum class AudioServiceStatus {
    IDLE,
    PLAYING,
    PAUSED,
}

interface AudioPlaybackDriver {
    fun playBellAsset(assetPath: String, volume: Float, pitch: Float = 1.0f)
    fun playVoiceAsset(assetPath: String, volume: Float)
    fun playTrackAsset(assetPath: String, volume: Float, looping: Boolean = false, onComplete: (() -> Unit)? = null)
    fun pauseTrack()
    fun resumeTrack()
    fun seekTrack(positionMillis: Int)
    fun setVolume(volume: Float)
    fun playSystemTick()
    fun stopCues() {}
    fun stopAll()
    fun release()
}

class RecordingAudioPlaybackDriver : AudioPlaybackDriver {
    val playedBells = mutableListOf<String>()
    val playedBellPitches = mutableListOf<Float>()
    val playedVoices = mutableListOf<String>()
    val playedTracks = mutableListOf<String>()
    var tickCount: Int = 0
    var paused: Boolean = false
    var stoppedCuesCount: Int = 0
    var stoppedCount: Int = 0
    var lastSeekMillis: Int? = null
    var lastVolume: Float = 1.0f

    override fun playBellAsset(assetPath: String, volume: Float, pitch: Float) {
        playedBells.add(assetPath)
        playedBellPitches.add(pitch)
        lastVolume = volume
    }

    override fun playVoiceAsset(assetPath: String, volume: Float) {
        playedVoices.add(assetPath)
        lastVolume = volume
    }

    override fun playTrackAsset(assetPath: String, volume: Float, looping: Boolean, onComplete: (() -> Unit)?) {
        playedTracks.add(assetPath)
        paused = false
        lastVolume = volume
    }

    override fun pauseTrack() {
        paused = true
    }

    override fun resumeTrack() {
        paused = false
    }

    override fun seekTrack(positionMillis: Int) {
        lastSeekMillis = positionMillis
    }

    override fun setVolume(volume: Float) {
        lastVolume = volume
    }

    override fun playSystemTick() {
        tickCount++
    }

    override fun stopCues() {
        stoppedCuesCount++
    }

    override fun stopAll() {
        stoppedCount++
        paused = false
    }

    override fun release() = stopAll()
}

/**
 * Android native triple-channel audio driver using [MediaPlayer] against APK assets + [AudioManager] focus handling.
 * Audio focus interruptions (e.g., phone calls) notify [onAudioFocusInterrupted] so practice pauses safely to natural breath (NFR-02).
 */
class AndroidAudioPlaybackDriver(
    context: Context,
    private val onAudioFocusInterrupted: (() -> Unit)? = null,
) : AudioPlaybackDriver {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private var bellPlayer: MediaPlayer? = null
    private var voicePlayer: MediaPlayer? = null
    private var trackPlayer: MediaPlayer? = null
    private var trackIsLoopingAmbient: Boolean = false
    private var focusRequest: AudioFocusRequest? = null

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pauseTrack()
                onAudioFocusInterrupted?.invoke()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Gently duck ambient/track volume for brief system notifications without interrupting practice
                val duckVol = (AudioService.AMBIENT_VOLUME_FACTOR * 0.4f).coerceIn(0.05f, 0.2f)
                runCatching { trackPlayer?.setVolume(duckVol, duckVol) }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                val restoredVol = if (trackIsLoopingAmbient) {
                    AudioService.AMBIENT_VOLUME_FACTOR
                } else {
                    1.0f
                }
                runCatching { trackPlayer?.setVolume(restoredVol, restoredVol) }
            }
        }
    }

    private fun requestFocus() {
        val mgr = audioManager ?: return
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(audioAttributes)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
            .also { focusRequest = it }
        mgr.requestAudioFocus(req)
    }

    private fun abandonFocus() {
        val mgr = audioManager ?: return
        focusRequest?.let { mgr.abandonAudioFocusRequest(it) }
    }

    private fun cleanAssetPath(assetPath: String): String =
        assetPath.removePrefix("assets/").removePrefix("/")

    private fun playIntoPlayer(
        existing: MediaPlayer?,
        assign: (MediaPlayer?) -> Unit,
        assetPath: String,
        volume: Float,
        pitch: Float = 1.0f,
        looping: Boolean = false,
        onComplete: (() -> Unit)? = null,
    ) {
        val clean = cleanAssetPath(assetPath)
        val candidates = buildList {
            add(clean)
            if (clean.endsWith(".mp3")) add(clean.removeSuffix(".mp3") + ".wav")
            else if (clean.endsWith(".wav")) add(clean.removeSuffix(".wav") + ".mp3")
        }

        runCatching {
            existing?.stop()
            existing?.release()
        }

        val clampedPitch = pitch.coerceIn(0.75f, 1.35f)
        val localFile = assetPath.removePrefix("file://").let { java.io.File(it) }
        if (localFile.isFile) {
            val loadedLocal = runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(audioAttributes)
                    setDataSource(localFile.absolutePath)
                    setVolume(volume, volume)
                    isLooping = looping
                    setOnCompletionListener { mp ->
                        if (!looping) {
                            runCatching { mp.release() }
                            assign(null)
                            onComplete?.invoke()
                        }
                    }
                    prepare()
                    if (clampedPitch != 1.0f) {
                        runCatching { playbackParams = playbackParams.setPitch(clampedPitch) }
                    }
                    start()
                }
            }.getOrNull()
            if (loadedLocal != null) {
                assign(loadedLocal)
                return
            }
        }

        for (candidate in candidates) {
            val loaded = runCatching {
                appContext.assets.openFd(candidate).use { afd ->
                    MediaPlayer().apply {
                        setAudioAttributes(audioAttributes)
                        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        setVolume(volume, volume)
                        isLooping = looping
                        setOnCompletionListener { mp ->
                            if (!looping) {
                                runCatching { mp.release() }
                                assign(null)
                                onComplete?.invoke()
                            }
                        }
                        prepare()
                        if (clampedPitch != 1.0f) {
                            runCatching { playbackParams = playbackParams.setPitch(clampedPitch) }
                        }
                        start()
                    }
                }
            }.getOrNull()

            if (loaded != null) {
                assign(loaded)
                return
            }
        }
    }

    override fun playBellAsset(assetPath: String, volume: Float, pitch: Float) {
        requestFocus()
        playIntoPlayer(bellPlayer, { bellPlayer = it }, assetPath, volume, pitch = pitch, looping = false)
    }

    override fun playVoiceAsset(assetPath: String, volume: Float) {
        requestFocus()
        playIntoPlayer(voicePlayer, { voicePlayer = it }, assetPath, volume, looping = false)
    }

    override fun playTrackAsset(assetPath: String, volume: Float, looping: Boolean, onComplete: (() -> Unit)?) {
        requestFocus()
        trackIsLoopingAmbient = looping
        val effectiveVolume = if (looping) (volume * AudioService.AMBIENT_VOLUME_FACTOR).coerceIn(0f, 1f) else volume
        playIntoPlayer(trackPlayer, { trackPlayer = it }, assetPath, effectiveVolume, looping = looping, onComplete = onComplete)
    }

    override fun pauseTrack() {
        runCatching {
            if (trackPlayer?.isPlaying == true) {
                trackPlayer?.pause()
            }
        }
    }

    override fun resumeTrack() {
        runCatching {
            trackPlayer?.start()
        }
    }

    override fun seekTrack(positionMillis: Int) {
        runCatching {
            trackPlayer?.seekTo(positionMillis.coerceAtLeast(0))
        }
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val bellVol = (clamped * AudioService.BELL_VOLUME_FACTOR).coerceIn(0f, 1f)
        val trackVol = if (trackIsLoopingAmbient) (clamped * AudioService.AMBIENT_VOLUME_FACTOR).coerceIn(0f, 1f) else clamped
        runCatching { bellPlayer?.setVolume(bellVol, bellVol) }
        runCatching { voicePlayer?.setVolume(clamped, clamped) }
        runCatching { trackPlayer?.setVolume(trackVol, trackVol) }
    }

    override fun playSystemTick() {
        // Gentle organic wooden/tabla tap instead of harsh system ToneGenerator beep
        playBellAsset(AudioGuidanceEngine.CUE_PULSE_SOFT, AudioService.PULSE_VOLUME_FACTOR, pitch = 1.0f)
    }

    override fun stopCues() {
        listOf(bellPlayer, voicePlayer).forEach { player ->
            runCatching {
                player?.stop()
                player?.release()
            }
        }
        bellPlayer = null
        voicePlayer = null
    }

    override fun stopAll() {
        listOf(bellPlayer, voicePlayer, trackPlayer).forEach { player ->
            runCatching {
                player?.stop()
                player?.release()
            }
        }
        bellPlayer = null
        voicePlayer = null
        trackPlayer = null
        trackIsLoopingAmbient = false
        abandonFocus()
    }

    override fun release() {
        stopAll()
    }
}

/**
 * Unified AudioService separating language-neutral acoustic cues (`audio/cues/`),
 * ambient beds (`audio/ambient/`), and language-extensible dry voice cues (`audio/voice/<lang>/`).
 */
class AudioService(
    private val driver: AudioPlaybackDriver,
    var voiceLanguage: String = "en",
) {
    var status: AudioServiceStatus = AudioServiceStatus.IDLE
        private set
    var volume: Float = 1.0f
        private set
    var currentTrackPath: String? = null
        private set

    val isPlaying: Boolean
        get() = status == AudioServiceStatus.PLAYING

    private fun voicePath(fileName: String): String = "audio/voice/$voiceLanguage/$fileName"

    fun playBell(type: BellType) {
        val pitch = when (type) {
            BellType.START -> 1.0f
            BellType.END -> 1.0f
            BellType.TRANSITION -> 0.96f
        }
        driver.playBellAsset(AudioGuidanceEngine.CUE_BELL_DEEP, (volume * BELL_VOLUME_FACTOR).coerceIn(0f, 1f), pitch = pitch)
    }

    fun playVoiceCue(assetPath: String) {
        driver.playVoiceAsset(assetPath, volume)
    }

    fun playNaamJapaPhase(stage: JapaStage) {
        val bellVol = (volume * BELL_VOLUME_FACTOR).coerceIn(0f, 1f)
        when (stage) {
            JapaStage.VAIKHARI -> {
                driver.playBellAsset(AudioGuidanceEngine.CUE_BELL_DEEP, bellVol, pitch = 1.0f)
                playVoiceCue(voicePath("voice_japa_vaikhari.wav"))
            }
            JapaStage.UPAMSHU -> {
                driver.playBellAsset(AudioGuidanceEngine.CUE_CHIME_SOFT, bellVol, pitch = 1.0f)
                playVoiceCue(voicePath("voice_japa_upamshu.wav"))
            }
            JapaStage.MANASIKA -> {
                driver.playBellAsset(AudioGuidanceEngine.CUE_CHIME_SOFT, bellVol, pitch = 0.94f)
                playVoiceCue(voicePath("voice_japa_manasika.wav"))
            }
            JapaStage.LAYA -> {
                driver.playBellAsset(AudioGuidanceEngine.CUE_BELL_DEEP, bellVol, pitch = 1.0f)
                playVoiceCue(voicePath("voice_japa_laya.wav"))
            }
            JapaStage.COMPLETE -> playBell(BellType.END)
        }
    }

    fun playPhaseCue(phase: PracticePhase) {
        val bellVol = (volume * BELL_VOLUME_FACTOR).coerceIn(0f, 1f)
        when (phase) {
            PracticePhase.PURAKA -> driver.playBellAsset(AudioGuidanceEngine.CUE_CHIME_SOFT, bellVol, pitch = 1.06f)
            PracticePhase.ANTAR_KUMBHAKA -> driver.playBellAsset(AudioGuidanceEngine.CUE_CHIME_SOFT, bellVol, pitch = 1.00f)
            PracticePhase.RECHAKA -> driver.playBellAsset(AudioGuidanceEngine.CUE_CHIME_SOFT, bellVol, pitch = 0.90f)
            PracticePhase.BAHYA_KUMBHAKA -> driver.playBellAsset(AudioGuidanceEngine.CUE_CHIME_SOFT, bellVol, pitch = 0.86f)
            PracticePhase.NATURAL_BREATH -> driver.playBellAsset(AudioGuidanceEngine.CUE_BELL_DEEP, bellVol, pitch = 0.96f)
        }
    }

    fun playTick() {
        driver.playSystemTick()
    }

    fun playTrack(assetPath: String, looping: Boolean = false, onComplete: (() -> Unit)? = null) {
        currentTrackPath = assetPath
        status = AudioServiceStatus.PLAYING
        driver.playTrackAsset(assetPath, volume, looping = looping) {
            status = AudioServiceStatus.IDLE
            onComplete?.invoke()
        }
    }

    fun pauseTrack() {
        if (status != AudioServiceStatus.PLAYING) return
        driver.pauseTrack()
        status = AudioServiceStatus.PAUSED
    }

    fun resumeTrack() {
        if (status != AudioServiceStatus.PAUSED) return
        driver.resumeTrack()
        status = AudioServiceStatus.PLAYING
    }

    fun seek(positionMillis: Int) {
        driver.seekTrack(positionMillis)
    }

    fun stopCues() {
        driver.stopCues()
    }

    fun stopAll() {
        status = AudioServiceStatus.IDLE
        currentTrackPath = null
        driver.stopAll()
    }

    fun setVolume(newVolume: Float) {
        volume = newVolume.coerceIn(0f, 1f)
        driver.setVolume(volume)
    }

    companion object {
        const val BELL_VOLUME_FACTOR = 0.55f
        const val PULSE_VOLUME_FACTOR = 0.30f
        const val AMBIENT_VOLUME_FACTOR = 0.24f
    }
}
