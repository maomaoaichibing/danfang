package com.example.calmmoment.media

import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.MediaAsset
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.core.model.MomentTemplate
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPlaybackControllerTest {
    @Test
    fun `prepare never auto plays and click controls pause seek end and replay`() {
        val engine = FakeMediaEngine()
        val controller = ExoMediaPlaybackController(engine, verifier(byteArrayOf()), online = { true })
        controller.prepare(item(byteArrayOf()))
        assertEquals(PlaybackPhase.READY, controller.state.value.phase)
        assertFalse(engine.playing)

        controller.play()
        assertTrue(engine.playing)
        assertEquals(PlaybackPhase.PLAYING, controller.state.value.phase)
        controller.seekTo(2_000)
        assertEquals(2_000, controller.state.value.positionMs)
        controller.pause()
        assertEquals(PlaybackPhase.PAUSED, controller.state.value.phase)
        engine.end()
        assertEquals(PlaybackPhase.ENDED, controller.state.value.phase)
        controller.play()
        assertEquals(0, engine.position)
        assertEquals(PlaybackPhase.PLAYING, controller.state.value.phase)
        controller.detach()
        assertFalse(engine.playing)
        assertEquals(PlaybackPhase.PAUSED, controller.state.value.phase)
    }

    @Test
    fun `offline uncached is unavailable while complete valid cache prepares`() {
        val bytes = "calm".encodeToByteArray()
        val uncached = FakeCacheStore()
        val firstEngine = FakeMediaEngine()
        val first = ExoMediaPlaybackController(firstEngine, MediaIntegrityVerifier(uncached), online = { false })
        first.prepare(item(bytes))
        assertEquals(PlaybackPhase.UNAVAILABLE, first.state.value.phase)
        assertEquals(0, firstEngine.prepareCalls)

        val cached = FakeCacheStore(bytes)
        val secondEngine = FakeMediaEngine()
        val second = ExoMediaPlaybackController(secondEngine, MediaIntegrityVerifier(cached), online = { false })
        second.prepare(item(bytes))
        assertEquals(PlaybackPhase.READY, second.state.value.phase)
        assertEquals(1, secondEngine.prepareCalls)
    }

    @Test
    fun `partial cache is not complete and corrupt full cache evicts with one automatic retry`() {
        val bytes = "calm".encodeToByteArray()
        val partialStore = FakeCacheStore(bytes.copyOf(2))
        assertEquals(IntegrityStatus.INCOMPLETE, MediaIntegrityVerifier(partialStore).verify(item(bytes).media))

        val corruptStore = FakeCacheStore("nope".encodeToByteArray())
        val engine = FakeMediaEngine()
        val controller = ExoMediaPlaybackController(engine, MediaIntegrityVerifier(corruptStore), online = { true })
        controller.prepare(item(bytes))
        assertEquals(PlaybackPhase.READY, controller.state.value.phase)
        assertEquals(1, corruptStore.removeCalls)
        assertEquals(1, engine.prepareCalls)
        engine.corrupt()
        engine.corrupt()
        assertEquals(PlaybackPhase.CORRUPT, controller.state.value.phase)
        assertEquals(2, engine.prepareCalls)

        controller.retry()
        assertEquals(3, engine.prepareCalls)
    }

    private fun verifier(bytes: ByteArray) = MediaIntegrityVerifier(FakeCacheStore(bytes))

    private fun item(bytes: ByteArray): MediaItem {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        return MediaItem(
            "media", true, Instant.EPOCH, null, listOf("tension"), "warm-paper-ink", 1,
            MomentTemplate.VIDEO_PLAYER, ContentMethod.COGNITIVE_CALIBRATION, ContentFormat.VIDEO,
            "gentle", 4, true, "video-frame", "Title", null,
            MediaAsset("https://cdn.example.com/media.mp4", "video/mp4", 4, bytes.size.toLong(), digest, null, null, 10, 10, null, null),
            null, "original", null,
        )
    }
}

private class FakeCacheStore(private var bytes: ByteArray = byteArrayOf()) : MediaCacheStore {
    var removeCalls = 0
    override fun cachedBytes(key: String): Long = bytes.size.toLong()
    override fun read(key: String) = ByteArrayInputStream(bytes)
    override fun remove(key: String) { removeCalls += 1; bytes = byteArrayOf() }
}

private class FakeMediaEngine : MediaEngine {
    lateinit var listener: MediaEngine.Listener
    var prepareCalls = 0
    var playing = false
    var position = 0L
    override fun prepare(item: MediaItem, cacheOnly: Boolean, listener: MediaEngine.Listener) {
        this.listener = listener
        prepareCalls += 1
        listener.onReady(item.durationSeconds * 1_000L)
    }
    override fun play() { playing = true; listener.onPlaying() }
    override fun pause() { playing = false; listener.onPaused(position) }
    override fun seekTo(positionMs: Long) { position = positionMs; listener.onPosition(positionMs) }
    override fun release() { playing = false }
    fun end() { playing = false; listener.onEnded() }
    fun corrupt() { playing = false; listener.onError(MediaErrorCategory.CORRUPT) }
}
