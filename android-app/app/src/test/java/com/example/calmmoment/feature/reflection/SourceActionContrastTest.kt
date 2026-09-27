package com.example.calmmoment.feature.reflection

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.example.calmmoment.ui.theme.PaletteRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceActionContrastTest {
    @Test
    fun `source action meets normal text contrast on every palette`() {
        listOf(
            "warm-paper-sage",
            "warm-paper-ink",
            "warm-paper-stone",
            "warm-paper-mist",
        ).forEach { paletteId ->
            val palette = PaletteRegistry.require(paletteId)
            val foreground = sourceActionColor(palette).compositeOver(palette.background)
            val lighter = maxOf(foreground.luminance(), palette.background.luminance())
            val darker = minOf(foreground.luminance(), palette.background.luminance())
            val ratio = (lighter + 0.05f) / (darker + 0.05f)

            assertTrue("$paletteId contrast was $ratio", ratio >= 4.5f)
        }
    }
}
