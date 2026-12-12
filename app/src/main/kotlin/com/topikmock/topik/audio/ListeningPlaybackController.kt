package com.topikmock.topik.audio

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Live playback state exposed to Listening exam and Review UIs. */
data class AudioPlaybackUiState(
    val isPlaying: Boolean = false,
    val currentLabel: String = "",
    val activeOptionIndex: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val loopEnabled: Boolean = false
)

/** Abstract audio player interface enabling Robolectric and JVM unit testing without hardware decoders. */
interface ListeningAudioController {
    val state: StateFlow<AudioPlaybackUiState>
    fun playSequence(items: List<PlaybackClipItem>, onFinished: () -> Unit)
    fun playSingleForReview(filePath: String, label: String, speed: Float, loop: Boolean)
    fun playReviewSequence(filePaths: List<String>, label: String, speed: Float, loop: Boolean) {
        filePaths.firstOrNull()?.let { playSingleForReview(it, label, speed, loop) }
    }
    fun playReviewItems(items: List<PlaybackClipItem>, speed: Float, loop: Boolean) {
        playReviewSequence(items.map { it.filePath }, items.firstOrNull()?.label.orEmpty(), speed, loop)
    }
    fun togglePlayPause()
    fun setSpeed(speed: Float)
    fun setLoop(loop: Boolean)
    fun stop()
    fun release()
}

/** Single queued audio clip or silence gap with optional UI highlight tag. */
data class PlaybackClipItem(val filePath: String, val label: String = "", val optionIndex: Int? = null)

/**
 * Media3 ExoPlayer implementation handling sequential WAV clips, silent pause WAVs,
 * playback speed control, and automatic Android Audio Focus management.
 */
class Media3ListeningAudioController(context: Context, private val scope: CoroutineScope) : ListeningAudioController {
    private val player: ExoPlayer = ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true
        )
        .build()

    private val _state = MutableStateFlow(AudioPlaybackUiState())
    override val state: StateFlow<AudioPlaybackUiState> = _state.asStateFlow()

    private var currentClips: List<PlaybackClipItem> = emptyList()
    private var completionCallback: (() -> Unit)? = null
    private var tickerJob: Job? = null

    init {
        player.addListener(
            object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val clip = currentClips.getOrNull(player.currentMediaItemIndex)
                    _state.value = _state.value.copy(
                        currentLabel = clip?.label.orEmpty(),
                        activeOptionIndex = clip?.optionIndex
                    )
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _state.value = _state.value.copy(isPlaying = isPlaying)
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        _state.value = _state.value.copy(isPlaying = false, activeOptionIndex = null)
                        val cb = completionCallback
                        completionCallback = null
                        cb?.invoke()
                    }
                }
            }
        )
    }

    override fun playSequence(items: List<PlaybackClipItem>, onFinished: () -> Unit) {
        val valid = items.filter { File(it.filePath).exists() }
        if (valid.isEmpty()) {
            onFinished()
            return
        }
        startClips(valid, speed = 1.0f, loop = false, onFinished = onFinished)
    }

    override fun playSingleForReview(filePath: String, label: String, speed: Float, loop: Boolean) {
        playReviewItems(listOf(PlaybackClipItem(filePath, label)), speed, loop)
    }

    override fun playReviewSequence(filePaths: List<String>, label: String, speed: Float, loop: Boolean) {
        playReviewItems(filePaths.map { PlaybackClipItem(it, label) }, speed, loop)
    }

    override fun playReviewItems(items: List<PlaybackClipItem>, speed: Float, loop: Boolean) {
        val valid = items.filter { File(it.filePath).exists() }
        if (valid.isEmpty()) return
        startClips(valid, speed = speed, loop = loop, onFinished = null)
    }

    private fun startClips(valid: List<PlaybackClipItem>, speed: Float, loop: Boolean, onFinished: (() -> Unit)?) {
        currentClips = valid
        completionCallback = onFinished
        player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        player.playbackParameters = PlaybackParameters(speed)
        player.setMediaItems(valid.map { MediaItem.fromUri(File(it.filePath).toURI().toString()) })
        player.prepare()
        player.play()
        _state.value = _state.value.copy(
            isPlaying = true,
            currentLabel = valid.first().label,
            activeOptionIndex = valid.first().optionIndex,
            speed = speed,
            loopEnabled = loop
        )
        startTicker()
    }

    override fun togglePlayPause() {
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    override fun setSpeed(speed: Float) {
        player.playbackParameters = PlaybackParameters(speed)
        _state.value = _state.value.copy(speed = speed)
    }

    override fun setLoop(loop: Boolean) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        _state.value = _state.value.copy(loopEnabled = loop)
    }

    override fun stop() {
        completionCallback = null
        tickerJob?.cancel()
        player.stop()
        player.clearMediaItems()
        _state.value = _state.value.copy(isPlaying = false, positionMs = 0L, activeOptionIndex = null)
    }

    override fun release() {
        tickerJob?.cancel()
        player.release()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main.immediate) {
            while (true) {
                _state.value = _state.value.copy(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L)
                )
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    companion object {
        private const val TICK_INTERVAL_MS = 250L
    }
}
