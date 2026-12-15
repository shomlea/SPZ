package com.spzgroup.spz.ui.reader

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.spzgroup.spz.data.AppRepository
import com.spzgroup.spz.data.AppSettings
import com.spzgroup.spz.data.Book
import com.spzgroup.spz.sensors.FlipDetector
import com.spzgroup.spz.timer.FocusTimer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

// Playback speed limits, in steps of 0.1x
const val MIN_SPEED = 0.1f
const val MAX_SPEED = 2.0f

data class AudioUiState(
    val title: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0, // 0 until the length is known
    val error: Boolean = false,
    val speed: Float = 1f,
    val sleepMinutes: Int = 0, // 0 = sleep timer off
    val sleepRemainingMs: Long = 0, // time left without activity before the audio pauses
    val pausedBySleepTimer: Boolean = false,
    val flipToPause: Boolean = true, // pause when the phone is placed face down
    val flipAvailable: Boolean = true, // false if the phone has no accelerometer
    val pausedByFlip: Boolean = false
)

// Owns the ExoPlayer, so the audio does not depend on the screen being drawn.
class AudioPlayerViewModel(
    private val repository: AppRepository,
    appContext: Context,
    private val focusTimer: FocusTimer,
    private val settings: AppSettings
) : ViewModel() {

    private val player = ExoPlayer.Builder(appContext)
        // "Audio focus": when our audiobook starts, Android asks Spotify, YouTube and other
        // apps to pause. A phone call pauses us the same way.
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            true
        )
        // Pause when the headphones are unplugged, instead of playing out loud
        .setHandleAudioBecomingNoisy(true)
        .build()

    private var currentBookId: Long? = null
    private var screenOpen = false
    private var tickerJob: Job? = null

    // Time spent actually playing that is not yet added to daily progress
    private var listenedMs = 0L

    // Playing time since the position was last saved
    private var unsavedPositionMs = 0L

    // Sleep timer: how long the audio has been playing without the user touching the screen
    private var idleMs = 0L

    // Flip-to-pause: the accelerometer tells us when the phone lies face down
    private val flipDetector = FlipDetector(appContext) { onPhoneFaceDown() }

    private val _uiState = MutableStateFlow(
        AudioUiState(flipAvailable = flipDetector.isAvailable, speed = settings.playbackSpeed.value)
    )
    val uiState: StateFlow<AudioUiState> = _uiState.asStateFlow()

    init {
        player.setPlaybackSpeed(settings.playbackSpeed.value)

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                publish()
                // The focus-mode timer needs to know when the audio stops
                focusTimer.setAudioPlaying(isPlaying)
                if (isPlaying) {
                    _uiState.update { it.copy(pausedBySleepTimer = false, pausedByFlip = false) }
                } else {
                    saveProgress()
                    saveListenedMinutes()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                currentBookId = null // so opening the book again tries from scratch
                _uiState.update { it.copy(isPlaying = false, error = true) }
            }
        })

        // When the focus-mode timer ends, the audiobook pauses too
        viewModelScope.launch {
            focusTimer.state.collect { timer ->
                if (timer.finished) player.pause()
            }
        }
    }

    // Prepares the book. Opening the same book again keeps the current playback.
    fun open(book: Book) {
        if (currentBookId != book.id) {
            currentBookId = book.id
            // A finished book starts again from the beginning
            val finished = book.totalUnits > 0 && book.position >= book.totalUnits - 1000
            val start = if (finished) 0L else book.position
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(book.filePath))), start)
            player.prepare()
            _uiState.update {
                it.copy(
                    title = book.title,
                    isPlaying = false,
                    positionMs = start,
                    durationMs = book.totalUnits,
                    error = false,
                    pausedBySleepTimer = false,
                    pausedByFlip = false
                )
            }
        }
        screenOpen = true
        idleMs = 0
        focusTimer.setAudioPlaying(player.isPlaying)
        if (_uiState.value.flipToPause) flipDetector.start()
        startTicker()
    }

    fun togglePlay() {
        idleMs = 0
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        idleMs = 0
        player.seekTo(positionMs.coerceAtLeast(0L))
        publish()
    }

    fun skip(deltaMs: Long) {
        idleMs = 0
        val duration = _uiState.value.durationMs
        val max = if (duration > 0) duration else Long.MAX_VALUE
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, max))
        publish()
    }

    // Rounds to one decimal (0.1x steps), applies it and remembers it for next time
    fun setSpeed(value: Float) {
        idleMs = 0
        val speed = ((value * 10).roundToInt() / 10f).coerceIn(MIN_SPEED, MAX_SPEED)
        if (speed == _uiState.value.speed) return
        player.setPlaybackSpeed(speed)
        settings.setPlaybackSpeed(speed)
        _uiState.update { it.copy(speed = speed) }
    }

    // 0 turns the sleep timer off
    fun setSleepTimer(minutes: Int) {
        idleMs = 0
        _uiState.update {
            it.copy(sleepMinutes = minutes, sleepRemainingMs = minutes * 60_000L)
        }
    }

    // Any touch on the player screen counts as activity and restarts the sleep countdown
    fun onUserActivity() {
        idleMs = 0
    }

    fun setFlipToPause(enabled: Boolean) {
        _uiState.update { it.copy(flipToPause = enabled) }
        // The sensor only runs while it is needed, to save battery
        if (enabled && screenOpen) flipDetector.start() else flipDetector.stop()
    }

    private fun onPhoneFaceDown() {
        if (player.isPlaying) {
            player.pause()
            _uiState.update { it.copy(pausedByFlip = true) }
        }
    }

    // Called when the player screen is left: pause, save the position, count listening time
    fun close() {
        player.pause()
        flipDetector.stop()
        tickerJob?.cancel()
        screenOpen = false
        idleMs = 0
        focusTimer.setAudioPlaying(false)
        saveProgress()
        saveListenedMinutes()
    }

    // Updates the screen twice a second and counts how long the audio really played.
    // Every 15 s it saves the position and every full minute the listening time,
    // so closing the app loses almost nothing.
    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            var last = SystemClock.elapsedRealtime()
            while (true) {
                delay(500)
                val now = SystemClock.elapsedRealtime()
                if (player.isPlaying) {
                    val elapsed = now - last
                    listenedMs += elapsed
                    unsavedPositionMs += elapsed
                    checkSleepTimer(elapsed)

                    if (listenedMs >= 60_000) saveListenedMinutes()
                    if (unsavedPositionMs >= 15_000) saveProgress()
                }
                last = now
                publish()
            }
        }
    }

    private fun checkSleepTimer(elapsedMs: Long) {
        val limit = _uiState.value.sleepMinutes * 60_000L
        if (limit == 0L) return

        idleMs += elapsedMs
        if (idleMs >= limit) {
            idleMs = 0
            player.pause()
            _uiState.update { it.copy(pausedBySleepTimer = true) }
        }
    }

    private fun publish() {
        // The player reports a negative length until it knows it
        val duration = if (player.duration > 0) player.duration else _uiState.value.durationMs
        val sleepLimit = _uiState.value.sleepMinutes * 60_000L
        _uiState.update {
            it.copy(
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition,
                durationMs = duration,
                sleepRemainingMs = (sleepLimit - idleMs).coerceAtLeast(0L)
            )
        }
    }

    private fun saveProgress() {
        unsavedPositionMs = 0
        val bookId = currentBookId ?: return
        val position = player.currentPosition
        val duration = _uiState.value.durationMs
        viewModelScope.launch { repository.saveProgress(bookId, position, duration) }
    }

    // Adds whole minutes to today's listening time and keeps the leftover seconds
    private fun saveListenedMinutes() {
        val minutes = (listenedMs / 60_000).toInt()
        if (minutes > 0) {
            listenedMs -= minutes * 60_000L
            viewModelScope.launch { repository.addListeningMinutes(minutes) }
        }
    }

    override fun onCleared() {
        flipDetector.stop()
        player.release()
    }
}