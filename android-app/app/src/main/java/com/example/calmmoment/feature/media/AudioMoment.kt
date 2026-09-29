package com.example.calmmoment.feature.media

import android.animation.ValueAnimator
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.media.MediaPlaybackController
import com.example.calmmoment.media.MediaPlaybackState
import com.example.calmmoment.media.PlaybackPhase
import kotlin.math.min

@Composable
fun AudioMoment(
    item: MediaItem,
    controller: MediaPlaybackController,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()
    val displayState = if (isActive && state.itemId == item.id) state else MediaPlaybackState(itemId = item.id)
    var requestedPlay by remember(item.id) { mutableStateOf(false) }
    var showSheet by remember(item.id) { mutableStateOf(false) }
    val playing = displayState.phase == PlaybackPhase.PLAYING
    val transition = rememberInfiniteTransition(label = "audio-breath")
    val pulse by transition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(tween(2_200), RepeatMode.Reverse),
        label = "audio-breath-scale",
    )
    val visualScale = if (playing && ValueAnimator.areAnimatorsEnabled()) pulse else 1f

    DisposableEffect(isActive, item.id) {
        onDispose { if (isActive) controller.detach() }
    }
    LaunchedEffect(displayState.phase, requestedPlay, isActive) {
        if (requestedPlay && isActive && displayState.phase == PlaybackPhase.READY) {
            controller.play()
            requestedPlay = false
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(0.68f).aspectRatio(1f).scale(visualScale),
            contentAlignment = Alignment.Center,
        ) {
            val artwork = item.media.artworkUrl
            if (artwork != null) {
                AsyncImage(
                    model = artwork,
                    contentDescription = "音频封面",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(0.76f).clip(androidx.compose.foundation.shape.CircleShape),
                )
            }
            val trackColor = MaterialTheme.colorScheme.outlineVariant
            val progressColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
            val progress = if (displayState.durationMs > 0) displayState.positionMs.toFloat() / displayState.durationMs else 0f
            Canvas(Modifier.fillMaxSize().testTag("audio_breath_ring")) {
                val stroke = min(size.width, size.height) * 0.035f
                val inset = stroke / 2
                drawCircle(trackColor, radius = min(size.width, size.height) / 2 - inset, style = Stroke(stroke))
                drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
            if (displayState.phase in setOf(PlaybackPhase.IDLE, PlaybackPhase.READY, PlaybackPhase.PAUSED, PlaybackPhase.ENDED)) {
                Button(
                    onClick = {
                        if (state.itemId != item.id) {
                            requestedPlay = true
                            controller.prepare(item)
                        } else {
                            requestedPlay = false
                            controller.play()
                        }
                    },
                ) { Text(if (displayState.phase == PlaybackPhase.ENDED) "重新播放" else "播放音频") }
            }
        }

        Text(item.title, modifier = Modifier.padding(top = 28.dp), style = MaterialTheme.typography.headlineSmall)
        item.lead?.let { Text(it, modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (displayState.durationMs > 0) {
            Slider(
                value = displayState.positionMs.coerceIn(0, displayState.durationMs).toFloat(),
                onValueChange = { controller.seekTo(it.toLong()) },
                valueRange = 0f..displayState.durationMs.toFloat(),
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
            )
            Text("剩余 ${formatMillis((displayState.durationMs - displayState.positionMs).coerceAtLeast(0))}", style = MaterialTheme.typography.labelMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (playing) TextButton(onClick = controller::pause) { Text("暂停") }
            if (displayState.phase == PlaybackPhase.PAUSED) TextButton(onClick = controller::play) { Text("继续") }
        }
        if (displayState.phase == PlaybackPhase.UNAVAILABLE || displayState.phase == PlaybackPhase.CORRUPT) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("暂时无法播放", color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = controller::retry) { Text("重试") }
            }
        }
        if (!item.media.transcript.isNullOrBlank() || item.source != null) {
            TextButton(onClick = { showSheet = true }) { Text("文字稿与出处") }
        }
    }

    if (showSheet) MediaTextSheet(item.title, item.media.transcript, item.modernNote, item.source) { showSheet = false }
}

private fun formatMillis(value: Long): String {
    val seconds = value / 1_000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
