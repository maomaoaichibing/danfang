package com.example.calmmoment.feature.moment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.feature.body.BodyReleaseMoment
import com.example.calmmoment.feature.breathing.BreathingMoment
import com.example.calmmoment.feature.grounding.SensoryFocusMoment
import com.example.calmmoment.feature.reflection.ReflectionMoment
import com.example.calmmoment.feature.wisdom.WisdomMoment
import com.example.calmmoment.feature.media.VideoMoment
import com.example.calmmoment.feature.media.AudioMoment
import com.example.calmmoment.media.MediaPlaybackController

@Composable
fun MomentScreen(
    state: MomentUiState,
    reduceMotion: Boolean = false,
    mediaController: MediaPlaybackController? = null,
    modifier: Modifier = Modifier,
) {
    when (state) {
        MomentUiState.Loading -> QuietFallback(
            text = "先停一下。",
            modifier = modifier.testTag("moment-loading"),
        )
        is MomentUiState.Error -> QuietFallback(
            text = "这一刻，先停一下。我们正在准备内容。",
            modifier = modifier.testTag("moment-error"),
        )
        is MomentUiState.Ready -> when (RendererRegistry.rendererFor(state.item)) {
            RendererKind.UNSUPPORTED -> QuietFallback(
                text = "这一刻，先停一下。我们正在准备内容。",
                modifier = modifier.testTag("moment-unsupported"),
            )
            else -> Box(modifier = modifier.fillMaxSize()) {
                MomentFrame(
                    itemId = state.item.id,
                    paletteId = requireNotNull(state.item.paletteId),
                ) {
                    when (RendererRegistry.rendererFor(state.item)) {
                        RendererKind.BREATH_ORB -> BreathingMoment(
                            item = state.item as BreathingItem,
                            reduceMotion = reduceMotion,
                        )
                        RendererKind.SENSORY_FOCUS -> SensoryFocusMoment(
                            item = state.item as ReflectionItem,
                            reduceMotion = reduceMotion,
                        )
                        RendererKind.BODY_RELEASE -> BodyReleaseMoment(
                            item = state.item as ReflectionItem,
                            reduceMotion = reduceMotion,
                        )
                        RendererKind.REFLECTION -> ReflectionMoment(
                            item = state.item as ReflectionItem,
                        )
                        RendererKind.WISDOM -> WisdomMoment(
                            item = state.item as ReflectionItem,
                        )
                        RendererKind.VIDEO -> if (mediaController != null) {
                            VideoMoment(
                                item = state.item as MediaItem,
                                controller = mediaController,
                                isActive = true,
                            )
                        } else {
                            QuietFallback("这一刻，先停一下。视频正在准备。")
                        }
                        RendererKind.AUDIO -> if (mediaController != null) {
                            AudioMoment(
                                item = state.item as MediaItem,
                                controller = mediaController,
                                isActive = true,
                            )
                        } else {
                            QuietFallback("这一刻，先停一下。音频正在准备。")
                        }
                        RendererKind.UNSUPPORTED -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun QuietFallback(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF4EFE5))
            .padding(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}
