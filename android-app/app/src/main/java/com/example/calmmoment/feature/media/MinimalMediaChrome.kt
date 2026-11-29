package com.example.calmmoment.feature.media

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal enum class MinimalMediaGlyph {
    PLAY,
    PAUSE,
    RETRY,
}

@Composable
internal fun MinimalMediaButton(
    glyph: MinimalMediaGlyph,
    contentDescription: String,
    progress: Float?,
    showTrack: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f)
    Box(
        modifier = modifier.size(78.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (showTrack) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 1.15.dp.toPx()
                val inset = stroke / 2f
                drawCircle(
                    color = track,
                    radius = size.minDimension / 2f - inset,
                    style = Stroke(stroke),
                )
                progress?.coerceIn(0f, 1f)?.takeIf { it > 0f }?.let { value ->
                    drawArc(
                        color = primary.copy(alpha = 0.66f),
                        startAngle = -90f,
                        sweepAngle = value * 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(72.dp)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics {
                    role = Role.Button
                    this.contentDescription = contentDescription
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(22.dp)) {
                when (glyph) {
                    MinimalMediaGlyph.PLAY -> {
                        val path = Path().apply {
                            moveTo(size.width * 0.36f, size.height * 0.24f)
                            lineTo(size.width * 0.76f, size.height * 0.50f)
                            lineTo(size.width * 0.36f, size.height * 0.76f)
                            close()
                        }
                        drawPath(path, primary.copy(alpha = 0.82f))
                    }

                    MinimalMediaGlyph.PAUSE -> {
                        val barWidth = size.width * 0.12f
                        val barHeight = size.height * 0.46f
                        val top = (size.height - barHeight) / 2f
                        drawRoundRect(
                            color = primary.copy(alpha = 0.82f),
                            topLeft = Offset(size.width * 0.34f, top),
                            size = Size(barWidth, barHeight),
                        )
                        drawRoundRect(
                            color = primary.copy(alpha = 0.82f),
                            topLeft = Offset(size.width * 0.56f, top),
                            size = Size(barWidth, barHeight),
                        )
                    }

                    MinimalMediaGlyph.RETRY -> {
                        val stroke = 1.35.dp.toPx()
                        val rect = Rect(
                            left = size.width * 0.22f,
                            top = size.height * 0.22f,
                            right = size.width * 0.78f,
                            bottom = size.height * 0.78f,
                        )
                        drawArc(
                            color = primary.copy(alpha = 0.82f),
                            startAngle = -52f,
                            sweepAngle = 286f,
                            useCenter = false,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                        val path = Path().apply {
                            moveTo(size.width * 0.72f, size.height * 0.16f)
                            lineTo(size.width * 0.80f, size.height * 0.34f)
                            lineTo(size.width * 0.60f, size.height * 0.31f)
                            close()
                        }
                        drawPath(path, primary.copy(alpha = 0.82f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MinimalMediaCaption(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.70f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("media-caption-title"),
        )
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = detail,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("media-caption-detail"),
            )
        }
    }
}
