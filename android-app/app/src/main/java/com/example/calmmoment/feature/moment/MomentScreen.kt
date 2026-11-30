package com.example.calmmoment.feature.moment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.feature.body.BodyReleaseMoment
import com.example.calmmoment.feature.breathing.BreathingMoment
import com.example.calmmoment.feature.grounding.SensoryFocusMoment
import com.example.calmmoment.feature.reflection.ReflectionMoment
import com.example.calmmoment.feature.wisdom.WisdomMoment
import com.example.calmmoment.feature.media.VideoMoment
import com.example.calmmoment.feature.media.AudioMoment
import com.example.calmmoment.feature.experience.ExperienceMoment
import com.example.calmmoment.media.MediaPlaybackController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

@Composable
fun MomentScreen(
    state: MomentUiState,
    reduceMotion: Boolean = false,
    mediaController: MediaPlaybackController? = null,
    onPageChanged: (Int) -> Unit = {},
    onRoundExhausted: () -> Unit = {},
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
        is MomentUiState.Ready -> DailyDeckPager(
            deck = state.deck,
            reduceMotion = reduceMotion,
            mediaController = mediaController,
            onPageChanged = onPageChanged,
            onRoundExhausted = onRoundExhausted,
            modifier = modifier,
        )
    }
}

@Composable
private fun DailyDeckPager(
    deck: DailyDeck,
    reduceMotion: Boolean,
    mediaController: MediaPlaybackController?,
    onPageChanged: (Int) -> Unit,
    onRoundExhausted: () -> Unit,
    modifier: Modifier,
) {
    if (deck.items.isEmpty()) {
        QuietFallback("这一刻，先停一下。我们正在准备内容。", modifier)
        return
    }
    key(deck.snapshot.round) {
    val following = deck.followingRoundItems()
    val pagerState = rememberPagerState(
        initialPage = deck.currentIndex.coerceIn(deck.items.indices),
        pageCount = { deck.items.size + following.size },
    )
    LaunchedEffect(pagerState) {
        if (pagerState.currentPage != deck.currentIndex) pagerState.scrollToPage(deck.currentIndex)
    }
    LaunchedEffect(pagerState) {
        var previousPage = deck.currentIndex
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
            .filter { (scrolling, _) -> !scrolling }
            .map { it.second }
            .distinctUntilChanged()
            .collect { page ->
                if (page != previousPage) {
                    mediaController?.detach()
                    if (page >= deck.items.size) onRoundExhausted() else onPageChanged(page)
                    previousPage = page
                }
            }
    }

    Box(modifier.fillMaxSize()) {
        VerticalPager(
            state = pagerState,
            key = { page ->
                if (page < deck.items.size) "round-${deck.snapshot.round}-${deck.items[page].id}"
                else "round-${deck.snapshot.round + 1}-${following[page - deck.items.size].id}"
            },
            modifier = Modifier.fillMaxSize().testTag("daily-deck-pager"),
        ) { page ->
            val item = if (page < deck.items.size) deck.items[page] else following[page - deck.items.size]
            MomentPage(
                item = item,
                reduceMotion = reduceMotion,
                mediaController = mediaController,
                isActive = page == pagerState.settledPage && !pagerState.isScrollInProgress,
            )
        }
        Text(
            text = "${pagerState.settledPage.coerceAtMost(deck.items.lastIndex) + 1} / ${deck.items.size}",
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 14.dp, end = 20.dp)
                .testTag("daily-deck-progress"),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.34f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
    }
}

@Composable
internal fun MomentPage(
    item: com.example.calmmoment.core.model.ContentItem,
    reduceMotion: Boolean,
    mediaController: MediaPlaybackController?,
    isActive: Boolean,
) {
    if (RendererRegistry.rendererFor(item) == RendererKind.UNSUPPORTED) {
        QuietFallback("这一刻，先停一下。我们正在准备内容。", Modifier.testTag("moment-unsupported"))
        return
    }
    MomentFrame(itemId = item.id, paletteId = requireNotNull(item.paletteId)) {
        when (RendererRegistry.rendererFor(item)) {
            RendererKind.BREATH_ORB -> BreathingMoment(item as BreathingItem, reduceMotion, isActive)
            RendererKind.SENSORY_FOCUS -> SensoryFocusMoment(item as ReflectionItem, reduceMotion)
            RendererKind.BODY_RELEASE -> BodyReleaseMoment(item as ReflectionItem, reduceMotion)
            RendererKind.REFLECTION -> ReflectionMoment(item as ReflectionItem)
            RendererKind.WISDOM -> WisdomMoment(item as ReflectionItem)
            RendererKind.VIDEO -> if (mediaController != null) {
                VideoMoment(item as MediaItem, mediaController, isActive)
            } else QuietFallback("这一刻，先停一下。视频正在准备。")
            RendererKind.AUDIO -> if (mediaController != null) {
                AudioMoment(item as MediaItem, mediaController, isActive)
            } else QuietFallback("这一刻，先停一下。音频正在准备。")
            RendererKind.EXPERIENCE -> ExperienceMoment(
                item = item as ExperienceItem,
                reduceMotion = reduceMotion,
                isActive = isActive,
            )
            RendererKind.UNSUPPORTED -> Unit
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
