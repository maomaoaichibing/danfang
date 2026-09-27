package com.example.calmmoment.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.calmmoment.R

val CalmSerif = FontFamily(
    Font(R.font.source_han_serif_sc_regular, weight = FontWeight.Normal),
)

private val CalmTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = CalmSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 46.sp,
        letterSpacing = 0.4.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = CalmSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 34.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = CalmSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 28.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = CalmSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 24.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = CalmSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
)

@Composable
fun CalmMomentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            background = Color(0xFFF4EFE5),
            surface = Color(0xFFF4EFE5),
            onBackground = Color(0xFF2F342F),
            onSurface = Color(0xFF2F342F),
            primary = Color(0xFF65766A),
            onPrimary = Color.White,
        ),
        typography = CalmTypography,
        content = content,
    )
}
