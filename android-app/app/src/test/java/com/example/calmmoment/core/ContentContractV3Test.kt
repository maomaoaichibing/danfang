package com.example.calmmoment.core

import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.MediaItem
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentContractV3Test {
    @Test
    fun `v3 decodes policy and four independent formats`() {
        val pack = ContentDecoder.decodePack(contractFile("fixtures/pack.v3.json").readBytes())

        assertEquals(3, pack.schemaVersion)
        assertEquals("danfang-cn-2026-09-29-01", pack.packId)
        assertEquals(Instant.parse("2026-09-29T01:00:00Z"), pack.generatedAt)
        assertEquals(3, pack.dailyPool?.minItems)
        assertEquals(7, pack.dailyPool?.maxItems)
        assertEquals(setOf(ContentFormat.BREATHING, ContentFormat.TEXT, ContentFormat.VIDEO, ContentFormat.AUDIO), pack.items.map { it.format }.toSet())
        assertEquals(25.0, pack.dailyPool?.formatWeights?.get(ContentFormat.BREATHING) ?: -1.0, 0.0)
        assertEquals(45.0, pack.dailyPool?.formatWeights?.get(ContentFormat.TEXT) ?: -1.0, 0.0)
        assertEquals(1, pack.dailyPool?.maxPerFormat?.get(ContentFormat.BREATHING))
        assertEquals(2, pack.dailyPool?.policyVersion)
        val video = pack.items.filterIsInstance<MediaItem>().single { it.format == ContentFormat.VIDEO }
        val audio = pack.items.filterIsInstance<MediaItem>().single { it.format == ContentFormat.AUDIO }
        assertEquals("video/mp4", video.media.mimeType)
        assertEquals(1080, video.media.width)
        assertEquals("https://example.com/source/impermanence", video.source?.url)
        assertEquals(ContentMethod.COGNITIVE_CALIBRATION, audio.method)
        assertEquals("audio/mp4", audio.media.mimeType)
    }

    @Test
    fun `bundled v3 contains every Beixiaohe chapter and excludes video from daily selection`() {
        val pack = ContentDecoder.decodePack(contractFile("bundled/initial-pack.v3.json").readBytes())
        val audio = pack.items.filterIsInstance<MediaItem>().filter { it.format == ContentFormat.AUDIO }
        val first = audio.single { it.id == "audio-yijuan-heart-01" }

        assertEquals(196, audio.size)
        assertEquals(196, audio.map { it.id }.toSet().size)
        assertEquals(13, audio.mapNotNull { it.source?.title }.toSet().size)
        assertEquals(0.0, pack.dailyPool?.formatWeights?.get(ContentFormat.VIDEO) ?: -1.0, 0.0)
        assertEquals(22_010L, first.media.clipStartMs)
        assertEquals(49_269L, first.media.clipEndMs)
        assertTrue(first.media.transcript.orEmpty().startsWith("将觉知沉到足够深"))
    }

    @Test
    fun `v1 and v2 derive formats without changing content`() {
        val v1 = ContentDecoder.decodePack(contractFile("fixtures/pack.v1.json").readBytes())
        val v2 = ContentDecoder.decodePack(contractFile("fixtures/pack.v2.json").readBytes())

        assertEquals(ContentFormat.BREATHING, v1.items.first().format)
        assertEquals(ContentFormat.TEXT, v1.items[1].format)
        val wisdom = v2.items.single { it.method == ContentMethod.EASTERN_THOUGHT }
        assertEquals(ContentFormat.TEXT, wisdom.format)
        assertEquals("wisdom-unheld-001", wisdom.id)
    }

    @Test
    fun `audio accepts mp3 without artwork`() {
        val raw = contractFile("fixtures/pack.v3.json").readText()
            .replaceFirst("\"mimeType\": \"audio/mp4\"", "\"mimeType\": \"audio/mpeg\"")
            .replaceFirst("\"artworkUrl\": \"https://cdn.example.com/artwork/observe-thought-001-v1.webp\",", "")
        val pack = ContentDecoder.decodePack(raw.encodeToByteArray())
        val audio = pack.items.filterIsInstance<MediaItem>().single { it.format == ContentFormat.AUDIO }

        assertEquals("audio/mpeg", audio.media.mimeType)
        assertNull(audio.media.artworkUrl)
    }

    @Test
    fun `audio chapter clip decodes independently from its full asset`() {
        val pack = ContentDecoder.decodePack(clippedAudioRaw().encodeToByteArray())
        val audio = pack.items.filterIsInstance<MediaItem>().single { it.format == ContentFormat.AUDIO }

        assertEquals(28, audio.durationSeconds)
        assertEquals(336, audio.media.durationSeconds)
        assertEquals(22_010L, audio.media.clipStartMs)
        assertEquals(49_269L, audio.media.clipEndMs)
    }

    private fun clippedAudioRaw(): String = contractFile("fixtures/pack.v3.json").readText()

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
