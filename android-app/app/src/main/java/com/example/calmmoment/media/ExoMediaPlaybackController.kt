package com.example.calmmoment.media

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.example.calmmoment.core.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient

class ExoMediaPlaybackController(
    private val engine: MediaEngine,
    private val verifier: MediaIntegrityVerifier,
    private val online: () -> Boolean,
) : MediaPlaybackController, MediaEngine.Listener {
    private val mutableState = MutableStateFlow(MediaPlaybackState())
    override val state: StateFlow<MediaPlaybackState> = mutableState.asStateFlow()
    private var current: MediaItem? = null
    private var automaticallyRetried = false
    private var resumeAfterPrepare = false

    override val platformPlayer: Any? get() = engine.platformPlayer

    override fun prepare(item: MediaItem) {
        if (current?.id != null && current?.id != item.id) engine.pause()
        current = item
        automaticallyRetried = false
        resumeAfterPrepare = false
        prepareCurrent()
    }

    private fun prepareCurrent() {
        val item = current ?: return
        val integrity = verifier.verify(item.media)
        if (integrity == IntegrityStatus.VALID) {
            mutableState.value = MediaPlaybackState(item.id, PlaybackPhase.VERIFYING, durationMs = item.durationSeconds * 1_000L)
            engine.prepare(item, cacheOnly = !online(), listener = this)
            return
        }
        if (integrity == IntegrityStatus.CORRUPT) verifier.evict(item.media)
        if (!online()) {
            mutableState.value = MediaPlaybackState(
                itemId = item.id,
                phase = PlaybackPhase.UNAVAILABLE,
                durationMs = item.durationSeconds * 1_000L,
                error = MediaErrorCategory.OFFLINE,
            )
            return
        }
        mutableState.value = MediaPlaybackState(item.id, PlaybackPhase.IDLE, durationMs = item.durationSeconds * 1_000L)
        engine.prepare(item, cacheOnly = false, listener = this)
    }

    override fun play() {
        if (mutableState.value.phase == PlaybackPhase.ENDED) engine.seekTo(0)
        if (mutableState.value.phase in setOf(PlaybackPhase.READY, PlaybackPhase.PAUSED, PlaybackPhase.ENDED)) engine.play()
    }

    override fun pause() {
        if (mutableState.value.phase == PlaybackPhase.PLAYING) engine.pause()
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0, mutableState.value.durationMs.coerceAtLeast(0))
        engine.seekTo(clamped)
    }

    override fun retry() {
        automaticallyRetried = false
        resumeAfterPrepare = false
        prepareCurrent()
    }

    override fun setSubtitlesEnabled(enabled: Boolean) = engine.setSubtitlesEnabled(enabled)

    override fun detach() {
        if (current != null && mutableState.value.phase !in setOf(PlaybackPhase.UNAVAILABLE, PlaybackPhase.CORRUPT)) {
            engine.pause()
        }
    }

    override fun release() {
        engine.release()
        current = null
        mutableState.value = MediaPlaybackState()
    }

    override fun onReady(durationMs: Long) {
        mutableState.value = MediaPlaybackState(current?.id, PlaybackPhase.READY, durationMs = durationMs)
        if (resumeAfterPrepare) {
            resumeAfterPrepare = false
            engine.play()
        }
    }

    override fun onPlaying() {
        mutableState.value = mutableState.value.copy(phase = PlaybackPhase.PLAYING, error = null)
    }

    override fun onPaused(positionMs: Long) {
        mutableState.value = mutableState.value.copy(phase = PlaybackPhase.PAUSED, positionMs = positionMs)
    }

    override fun onPosition(positionMs: Long) {
        mutableState.value = mutableState.value.copy(positionMs = positionMs)
    }

    override fun onEnded() {
        val item = current
        if (item != null && verifier.verify(item.media) == IntegrityStatus.CORRUPT) {
            retryCorrupt(item)
            return
        }
        mutableState.value = mutableState.value.copy(
            phase = PlaybackPhase.ENDED,
            positionMs = mutableState.value.durationMs,
        )
    }

    override fun onError(category: MediaErrorCategory) {
        val item = current
        if (category == MediaErrorCategory.CORRUPT && item != null && !automaticallyRetried) {
            retryCorrupt(item)
            return
        }
        mutableState.value = mutableState.value.copy(
            phase = if (category == MediaErrorCategory.CORRUPT) PlaybackPhase.CORRUPT else PlaybackPhase.UNAVAILABLE,
            error = category,
        )
    }

    private fun retryCorrupt(item: MediaItem) {
        if (!online() || automaticallyRetried) {
            mutableState.value = mutableState.value.copy(phase = PlaybackPhase.CORRUPT, error = MediaErrorCategory.CORRUPT)
            return
        }
        automaticallyRetried = true
        resumeAfterPrepare = true
        verifier.evict(item.media)
        mutableState.value = mutableState.value.copy(phase = PlaybackPhase.VERIFYING, error = null)
        engine.prepare(item, cacheOnly = false, listener = this)
    }

    companion object {
        @UnstableApi
        fun create(context: Context, client: OkHttpClient, online: () -> Boolean): ExoMediaPlaybackController {
            val cache = ProcessMediaCache.get(context)
            val upstream = OkHttpDataSource.Factory(client)
            val cacheFactory = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            val cacheOnlyFactory = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(null)
            val store = Media3CacheStore(cache)
            return ExoMediaPlaybackController(
                AndroidMediaEngine(context.applicationContext, cacheFactory, cacheOnlyFactory),
                MediaIntegrityVerifier(store),
                online,
            )
        }
    }
}

@UnstableApi
private class AndroidMediaEngine(
    context: Context,
    private val onlineDataSourceFactory: CacheDataSource.Factory,
    private val cacheOnlyDataSourceFactory: CacheDataSource.Factory,
) : MediaEngine, Player.Listener {
    private var callback: MediaEngine.Listener? = null
    private val handler = Handler(Looper.getMainLooper())
    private val positionTicker = object : Runnable {
        override fun run() {
            if (!player.isPlaying) return
            callback?.onPosition(player.currentPosition)
            handler.postDelayed(this, 250)
        }
    }
    private val appContext = context.applicationContext
    private var wasPlaying = false
    private var player = buildPlayer(onlineDataSourceFactory)

    override val platformPlayer: Any get() = player

    override fun prepare(item: MediaItem, cacheOnly: Boolean, listener: MediaEngine.Listener) {
        callback = listener
        val expectedFactory = if (cacheOnly) cacheOnlyDataSourceFactory else onlineDataSourceFactory
        player.removeListener(this)
        player.release()
        player = buildPlayer(expectedFactory)
        wasPlaying = false
        val builder = ExoMediaItem.Builder()
            .setUri(item.media.mediaUrl)
            .setCustomCacheKey(MediaCacheKey.forAsset(item.media))
        item.media.toClippingConfiguration()?.let(builder::setClippingConfiguration)
        item.media.subtitleUrl?.let { subtitleUrl ->
            builder.setSubtitleConfigurations(
                listOf(
                    ExoMediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(subtitleUrl))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage("zh")
                        .build(),
                ),
            )
        }
        player.setMediaItem(
            builder.build(),
        )
        player.playWhenReady = false
        player.prepare()
    }

    override fun play() = player.play()
    override fun pause() = player.pause()
    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    override fun setSubtitlesEnabled(enabled: Boolean) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
            .build()
    }
    override fun release() {
        handler.removeCallbacks(positionTicker)
        player.release()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> callback?.onReady(player.duration.coerceAtLeast(0))
            Player.STATE_ENDED -> {
                handler.removeCallbacks(positionTicker)
                callback?.onEnded()
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) {
            wasPlaying = true
            callback?.onPlaying()
            handler.removeCallbacks(positionTicker)
            handler.post(positionTicker)
        } else if (wasPlaying && player.playbackState == Player.STATE_READY) {
            wasPlaying = false
            handler.removeCallbacks(positionTicker)
            callback?.onPaused(player.currentPosition)
        }
    }

    private fun buildPlayer(factory: CacheDataSource.Factory): ExoPlayer =
        ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(factory))
            .build()
            .also { it.addListener(this) }

    override fun onPlayerError(error: PlaybackException) {
        val category = when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            -> MediaErrorCategory.NETWORK
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            -> MediaErrorCategory.CORRUPT
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> MediaErrorCategory.DECODING
            else -> MediaErrorCategory.UNKNOWN
        }
        callback?.onError(category)
    }
}

internal fun com.example.calmmoment.core.model.MediaAsset.toClippingConfiguration(): ExoMediaItem.ClippingConfiguration? {
    val start = clipStartMs ?: return null
    val end = clipEndMs ?: return null
    return ExoMediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(start)
        .setEndPositionMs(end)
        .build()
}
