package com.example.calmmoment.feature.moment

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val anchorIds = setOf(
    "breath-orb",
    "three-soft-dots",
    "soft-jaw-line",
    "soft-cloud",
    "split-lines",
    "warm-glow",
    "small-clear-space",
    "soft-ripple",
    "quiet-line",
)

@Composable
fun VisualAnchor(
    anchorId: String,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val known = anchorId in anchorIds
    val tag = if (known) "visual-anchor-$anchorId" else "visual-anchor-fallback"
    val color = MaterialTheme.colorScheme.primary.copy(alpha = if (reduceMotion) 0.48f else 0.58f)
    val taggedModifier = modifier
        .testTag(tag)
        .semantics { contentDescription = "视觉引导" }
    when (anchorId.takeIf { known }) {
        "breath-orb" -> Canvas(taggedModifier) {
            val path = Path().apply {
                moveTo(size.width * 0.50f, size.height * 0.05f)
                cubicTo(
                    size.width * 0.82f,
                    size.height * 0.05f,
                    size.width * 0.96f,
                    size.height * 0.36f,
                    size.width * 0.86f,
                    size.height * 0.68f,
                )
                cubicTo(
                    size.width * 0.78f,
                    size.height * 0.92f,
                    size.width * 0.62f,
                    size.height * 0.98f,
                    size.width * 0.50f,
                    size.height * 0.98f,
                )
                cubicTo(
                    size.width * 0.38f,
                    size.height * 0.98f,
                    size.width * 0.22f,
                    size.height * 0.92f,
                    size.width * 0.14f,
                    size.height * 0.68f,
                )
                cubicTo(
                    size.width * 0.04f,
                    size.height * 0.36f,
                    size.width * 0.18f,
                    size.height * 0.05f,
                    size.width * 0.50f,
                    size.height * 0.05f,
                )
                close()
            }
            drawPath(path, color)
        }
        "three-soft-dots" -> Row(
            modifier = taggedModifier,
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { index ->
                Box(
                    Modifier
                        .size(if (index == 1) 22.dp else 16.dp)
                        .background(color.copy(alpha = if (index == 1) 0.74f else 0.46f), CircleShape),
                )
            }
        }
        "warm-glow", "soft-cloud", "small-clear-space", "soft-ripple" ->
            Canvas(taggedModifier) {
                drawCircle(color.copy(alpha = 0.18f), radius = size.minDimension * 0.46f)
                drawCircle(color.copy(alpha = 0.44f), radius = size.minDimension * 0.28f)
            }
        "soft-jaw-line", "split-lines", "quiet-line" -> Canvas(taggedModifier) {
            val stroke = Stroke(width = size.minDimension * 0.035f, cap = StrokeCap.Round)
            drawArc(
                color = color,
                startAngle = 18f,
                sweepAngle = 144f,
                useCenter = false,
                topLeft = Offset(size.width * 0.08f, size.height * 0.18f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.62f),
                style = stroke,
            )
            if (anchorId == "split-lines") {
                drawLine(
                    color.copy(alpha = 0.42f),
                    Offset(size.width * 0.25f, size.height * 0.72f),
                    Offset(size.width * 0.75f, size.height * 0.72f),
                    strokeWidth = size.minDimension * 0.025f,
                    cap = StrokeCap.Round,
                )
            }
        }
        else -> Canvas(taggedModifier) {
            drawCircle(
                color = color.copy(alpha = 0.42f),
                radius = size.minDimension * 0.22f,
                style = Stroke(width = size.minDimension * 0.05f),
            )
        }
    }
}
