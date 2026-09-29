package com.example.calmmoment.feature.media

import android.view.ViewGroup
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.media.MediaPlaybackController
import com.example.calmmoment.media.MediaPlaybackState
import com.example.calmmoment.media.PlaybackPhase

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
fun VideoMoment(
    item: MediaItem,
    controller: MediaPlaybackController,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()
    val displayState = if (isActive && state.itemId == item.id) state else MediaPlaybackState(itemId = item.id)
    var requestedPlay by remember(item.id) { mutableStateOf(false) }
    var showSheet by remember(item.id) { mutableStateOf(false) }
    var subtitlesEnabled by remember(item.id) { mutableStateOf(item.media.subtitleUrl != null) }
    val ratio = remember(item.media.width, item.media.height) {
        val width = item.media.width ?: 16
        val height = item.media.height ?: 9
        width.toFloat() / height.coerceAtLeast(1)
    }

    DisposableEffect(isActive, item.id) {
        onDispose { if (isActive) controller.detach() }
    }
    LaunchedEffect(displayState.phase, requestedPlay, isActive) {
        if (requestedPlay && isActive && displayState.phase == PlaybackPhase.READY) {
            controller.setSubtitlesEnabled(subtitlesEnabled)
            controller.play()
            requestedPlay = false
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(item.title, style = MaterialTheme.typography.headlineSmall)
        item.lead?.let {
            Text(it, modifier = Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            modifier = Modifier.fillMaxWidth().padding(top = 28.dp).aspectRatio(ratio),
            contentAlignment = Alignment.Center,
        ) {
            val player = controller.platformPlayer as? Player
            if (isActive && (requestedPlay && player != null || displayState.phase in setOf(PlaybackPhase.PLAYING, PlaybackPhase.PAUSED, PlaybackPhase.ENDED))) {
                if (player != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize().testTag("video_surface"),
                        factory = { context ->
                            PlayerView(context).apply {
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                this.player = player
                            }
                        },
                        update = { it.player = player },
                    )
                }
            } else {
                AsyncImage(
                    model = item.media.posterUrl,
                    contentDescription = "视频封面",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().testTag("video_poster"),
                )
            }

            if (displayState.phase in setOf(PlaybackPhase.IDLE, PlaybackPhase.READY, PlaybackPhase.PAUSED, PlaybackPhase.ENDED)) {
                val label = if (displayState.phase == PlaybackPhase.ENDED) "重新播放" else "播放视频"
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
                ) { Text(label) }
            }
        }

        if (displayState.durationMs > 0) {
            Slider(
                value = displayState.positionMs.coerceIn(0, displayState.durationMs).toFloat(),
                onValueChange = { controller.seekTo(it.toLong()) },
                valueRange = 0f..displayState.durationMs.toFloat(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (displayState.phase == PlaybackPhase.PLAYING) TextButton(onClick = controller::pause) { Text("暂停") }
            if (displayState.phase == PlaybackPhase.PAUSED) TextButton(onClick = controller::play) { Text("继续") }
            if (item.media.subtitleUrl != null) {
                TextButton(onClick = {
                    subtitlesEnabled = !subtitlesEnabled
                    controller.setSubtitlesEnabled(subtitlesEnabled)
                }) {
                    Text(if (subtitlesEnabled) "字幕" else "字幕关闭")
                }
            }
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

    if (showSheet) {
        MediaTextSheet(item.title, item.media.transcript, item.modernNote, item.source) { showSheet = false }
    }
}
