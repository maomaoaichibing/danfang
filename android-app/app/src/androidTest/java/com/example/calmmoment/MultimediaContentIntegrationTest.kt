package com.example.calmmoment

import androidx.test.platform.app.InstrumentationRegistry
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.domain.daily.DailyPoolGenerator
import com.example.calmmoment.feature.moment.RendererKind
import com.example.calmmoment.feature.moment.RendererRegistry
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MultimediaContentIntegrationTest {
    @Test
    fun bundled_v3_opens_all_published_formats_and_keeps_video_out_of_the_daily_pool() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pack = context.assets.open("initial-pack.v3.json").use { ContentDecoder.decodePack(it.readBytes()) }

        assertEquals(
            setOf(ContentFormat.BREATHING, ContentFormat.TEXT, ContentFormat.AUDIO),
            pack.items.map { it.format }.toSet(),
        )
        assertEquals(
            setOf(RendererKind.BREATH_ORB, RendererKind.REFLECTION, RendererKind.WISDOM, RendererKind.AUDIO),
            pack.items.map(RendererRegistry::rendererFor).toSet(),
        )
        assertEquals(0.0, pack.dailyPool?.formatWeights?.get(ContentFormat.VIDEO) ?: -1.0, 0.0)

        val pool = DailyPoolGenerator.generate(pack, "integration-install", LocalDate.of(2026, 9, 29))
        val selected = pool.itemIds.map { id -> pack.items.single { it.id == id } }
        assertTrue(pool.targetSize in 3..7)
        assertTrue(selected.map { it.format }.distinct().size >= 2)
        assertTrue(selected.none { it.format == ContentFormat.VIDEO })
        assertTrue(selected.count { it.format == ContentFormat.BREATHING } <= 1)
        assertEquals(pool.itemIds.size, pool.itemIds.distinct().size)
    }

    @Test
    fun one_app_build_supports_breathing_text_video_and_audio_renderers() {
        val testContext = InstrumentationRegistry.getInstrumentation().context
        val pack = testContext.assets.open("pack.v3.json").use { ContentDecoder.decodePack(it.readBytes()) }

        assertEquals(
            setOf(ContentFormat.BREATHING, ContentFormat.TEXT, ContentFormat.VIDEO, ContentFormat.AUDIO),
            pack.items.map { it.format }.toSet(),
        )
        assertEquals(
            setOf(RendererKind.BREATH_ORB, RendererKind.WISDOM, RendererKind.VIDEO, RendererKind.AUDIO),
            pack.items.map(RendererRegistry::rendererFor).toSet(),
        )
    }
}
