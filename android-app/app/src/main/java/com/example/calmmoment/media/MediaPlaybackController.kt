package com.example.calmmoment.media

import com.example.calmmoment.core.model.MediaItem
import kotlinx.coroutines.flow.StateFlow

enum class PlaybackPhase {
    IDLE,
    READY,
    PLAYING,
    PAUSED,
    ENDED,
    UNAVAILABLE,
    VERIFYING,
    CORRUPT,
}

enum class MediaErrorCategory {
    OFFLINE,
    NETWORK,
    DECODING,
    CORRUPT,
    UNKNOWN,
}

data class MediaPlaybackState(
    val itemId: String? = null,
    val phase: PlaybackPhase = PlaybackPhase.IDLE,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: MediaErrorCategory? = null,
)

interface MediaPlaybackController {
    val state: StateFlow<MediaPlaybackState>
    val platformPlayer: Any? get() = null
    fun prepare(item: MediaItem)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun retry()
    fun setSubtitlesEnabled(enabled: Boolean) = Unit
    fun detach()
    fun release()
}

interface MediaEngine {
    interface Listener {
        fun onReady(durationMs: Long)
        fun onPlaying()
        fun onPaused(positionMs: Long)
        fun onPosition(positionMs: Long)
        fun onEnded()
        fun onError(category: MediaErrorCategory)
    }

    val platformPlayer: Any? get() = null
    fun prepare(item: MediaItem, cacheOnly: Boolean, listener: Listener)
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setSubtitlesEnabled(enabled: Boolean) = Unit
    fun release()
}
