package com.example.calmmoment.ui.theme

import androidx.compose.ui.graphics.Color

data class CalmPalette(
    val background: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val circle: Color,
)

object PaletteRegistry {
    private val palettes = mapOf(
        "warm-paper-sage" to CalmPalette(
            background = Color(0xFFF4EFE5),
            primaryText = Color(0xFF2F342F),
            secondaryText = Color(0xFF6E746D),
            accent = Color(0xFF65766A),
            circle = Color(0xFFB8C6B8),
        ),
        "warm-paper-ink" to CalmPalette(
            background = Color(0xFFF2EDE3),
            primaryText = Color(0xFF2D302F),
            secondaryText = Color(0xFF696C69),
            accent = Color(0xFF525D59),
            circle = Color(0xFFAEB9B4),
        ),
        "warm-paper-stone" to CalmPalette(
            background = Color(0xFFF3EEE6),
            primaryText = Color(0xFF34312F),
            secondaryText = Color(0xFF746E68),
            accent = Color(0xFF766B61),
            circle = Color(0xFFC8BBB0),
        ),
        "warm-paper-mist" to CalmPalette(
            background = Color(0xFFF5F0E8),
            primaryText = Color(0xFF303232),
            secondaryText = Color(0xFF707373),
            accent = Color(0xFF637071),
            circle = Color(0xFFBAC7C7),
        ),
    )

    fun require(paletteId: String): CalmPalette =
        palettes[paletteId] ?: error("Unsupported palette: $paletteId")
}
