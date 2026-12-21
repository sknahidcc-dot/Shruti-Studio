package com.example.data.audio

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "AudioPlayerController"

class AudioPlayerController(
    private val scope: CoroutineScope,
) {
    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null
    private var currentPath: String? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private var loopRange: Pair<Long, Long>? = null

    fun setLoopRange(startMs: Long, endMs: Long) {
        loopRange = if (endMs > startMs) startMs to endMs else null
    }

    fun clearLoopRange() {
        loopRange = null
    }

    fun loadFile(filePath: String): Long {
        if (currentPath == filePath && mediaPlayer != null) {
            return _durationMs.value
        }
        releasePlayer()
        val file = File(filePath)
        if (!file.exists()) {
            Log.e(TAG, "Audio file does not exist: $filePath")
            return 0L
        }
        return try {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    val range = loopRange
                    if (range != null) {
                        seekTo(range.first.toInt())
                        start()
                    } else {
                        _isPlaying.value = false
                        _positionMs.value = duration.toLong().coerceAtLeast(0L)
                        stopTicker()
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    _isPlaying.value = false
                    stopTicker()
                    true
                }
            }
            mediaPlayer = player
            currentPath = filePath
            val dur = player.duration.toLong().coerceAtLeast(0L)
            _durationMs.value = dur
            _positionMs.value = 0L
            _isPlaying.value = false
            applySpeedToPlayer(_playbackSpeed.value)
            dur
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepare MediaPlayer for $filePath", e)
            releasePlayer()
            0L
        }
    }

    fun togglePlayPause() {
        val player = mediaPlayer ?: return
        if (player.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        val player = mediaPlayer ?: return
        try {
            if (_positionMs.value >= _durationMs.value - 80L && _durationMs.value > 0L) {
                player.seekTo(0)
                _positionMs.value = 0L
            }
            applySpeedToPlayer(_playbackSpeed.value)
            player.start()
            _isPlaying.value = true
            startTicker()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start playback", e)
        }
    }

    fun pause() {
        val player = mediaPlayer ?: return
        try {
            if (player.isPlaying) {
                player.pause()
            }
            _isPlaying.value = false
            _positionMs.value = player.currentPosition.toLong().coerceAtLeast(0L)
            stopTicker()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pause playback", e)
        }
    }

    fun seekTo(targetMs: Long) {
        val player = mediaPlayer ?: return
        val clamped = targetMs.coerceIn(0L, _durationMs.value.coerceAtLeast(0L))
        try {
            player.seekTo(clamped.toInt())
            _positionMs.value = clamped
        } catch (e: Exception) {
            Log.e(TAG, "Failed to seek to $clamped", e)
        }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_positionMs.value + deltaMs)
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = clamped
        applySpeedToPlayer(clamped)
    }

    private fun applySpeedToPlayer(speed: Float) {
        val player = mediaPlayer ?: return
        try {
            val params = PlaybackParams().setSpeed(speed)
            player.playbackParams = params
            if (!_isPlaying.value && player.isPlaying) {
                player.pause()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not set playback speed $speed", e)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                try {
                    if (player.isPlaying) {
                        val pos = player.currentPosition.toLong().coerceAtLeast(0L)
                        val range = loopRange
                        if (range != null && pos >= range.second) {
                            player.seekTo(range.first.toInt())
                            _positionMs.value = range.first
                        } else {
                            _positionMs.value = pos
                        }
                    } else {
                        _isPlaying.value = false
                        break
                    }
                } catch (_: IllegalStateException) {
                    break
                }
                delay(50L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun releasePlayer() {
        stopTicker()
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        currentPath = null
        _isPlaying.value = false
        _positionMs.value = 0L
        _durationMs.value = 0L
        loopRange = null
    }
}
