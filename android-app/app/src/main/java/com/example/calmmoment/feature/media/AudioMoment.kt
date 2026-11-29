package com.example.calmmoment.feature.media

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.media.MediaPlaybackController
import com.example.calmmoment.media.MediaPlaybackState
import com.example.calmmoment.media.PlaybackPhase

@Composable
fun AudioMoment(
    item: MediaItem,
    controller: MediaPlaybackController,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()
    val displayState = if (isActive && state.itemId == item.id) {
        state
    } else {
        MediaPlaybackState(itemId = item.id)
    }
    var requestedPlay by remember(item.id) { mutableStateOf(false) }

    DisposableEffect(isActive, item.id) {
        onDispose { if (isActive) controller.detach() }
    }
    LaunchedEffect(displayState.phase, requestedPlay, isActive) {
        if (requestedPlay && isActive && displayState.phase == PlaybackPhase.READY) {
            controller.play()
            requestedPlay = false
        }
    }

    val unavailable = displayState.phase == PlaybackPhase.UNAVAILABLE ||
        displayState.phase == PlaybackPhase.CORRUPT
    val playing = displayState.phase == PlaybackPhase.PLAYING
    val buttonDescription = when {
        unavailable -> "重试音频"
        playing -> "暂停音频"
        else -> "播放音频"
    }
    val glyph = when {
        unavailable -> MinimalMediaGlyph.RETRY
        playing -> MinimalMediaGlyph.PAUSE
        else -> MinimalMediaGlyph.PLAY
    }
    val progress = displayState.durationMs.takeIf { it > 0 }?.let {
        displayState.positionMs.toFloat() / it.toFloat()
    }
    val detail = if (unavailable) "暂时无法播放，轻触重试" else null

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 38.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MinimalMediaButton(
            glyph = glyph,
            contentDescription = buttonDescription,
            progress = progress,
            onClick = {
                when {
                    unavailable -> controller.retry()
                    playing -> controller.pause()
                    state.itemId != item.id -> {
                        requestedPlay = true
                        controller.prepare(item)
                    }
                    else -> {
                        requestedPlay = false
                        controller.play()
                    }
                }
            },
        )
        MinimalMediaCaption(
            title = item.title,
            detail = detail,
            modifier = Modifier.padding(top = 24.dp),
        )
    }
}
