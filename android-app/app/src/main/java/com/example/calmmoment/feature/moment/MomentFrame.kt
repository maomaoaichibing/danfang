package com.example.calmmoment.feature.moment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
fun MomentFrame(
    itemId: String,
    paletteId: String,
    content: @Composable () -> Unit,
) {
    val palette = PaletteRegistry.require(paletteId)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("moment-frame-$itemId"),
    ) {
        content()
    }
}
