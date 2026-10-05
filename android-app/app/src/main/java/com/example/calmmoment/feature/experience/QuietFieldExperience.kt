package com.example.calmmoment.feature.experience

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.QuietFieldExperience
import com.example.calmmoment.ui.theme.PaletteRegistry
import kotlin.math.sin

@Composable
internal fun QuietFieldExperienceView(
    item: ExperienceItem,
    experience: QuietFieldExperience,
    elapsedMillis: Long,
    static: Boolean,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    val slowLight = experience.visualPresetId == "slow-light-field"
    val scale = if (static) 1f else if (slowLight) {
        0.94f + 0.09f * sin(elapsedMillis / 5_600f)
    } else {
        0.96f + 0.05f * sin(elapsedMillis / 2_800f)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("experience-quiet-field")
            .semantics { contentDescription = "静默观察" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.testTag(if (slowLight) "quiet-field-slow-light" else "quiet-field-single-ripple")) {
            Canvas(
                Modifier
                    .size(if (slowLight) 220.dp else 190.dp)
                    .graphicsLayer(scaleX = scale, scaleY = scale)
                    .testTag(if (static) "quiet-field-static" else "quiet-field-active"),
            ) {
                drawCircle(
                    palette.circle.copy(alpha = if (slowLight) 0.11f else 0.16f),
                    radius = size.minDimension * 0.46f,
                )
                if (!slowLight) {
                    drawCircle(
                        palette.accent.copy(alpha = 0.38f),
                        radius = size.minDimension * 0.28f,
                        style = Stroke(width = size.minDimension * 0.025f),
                    )
                } else {
                    drawCircle(
                        palette.accent.copy(alpha = 0.08f),
                        radius = size.minDimension * 0.32f,
                    )
                }
            }
        }
    }
}
