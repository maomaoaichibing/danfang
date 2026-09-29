package com.example.calmmoment.feature.moment

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.media.MediaPlaybackController

@Composable
fun ContentReviewScreen(
    items: List<ContentItem>,
    reduceMotion: Boolean,
    mediaController: MediaPlaybackController? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        MomentScreen(
            state = MomentUiState.Error("bundled_content_unavailable"),
            reduceMotion = reduceMotion,
            modifier = modifier,
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = items::size)
    Box(modifier = modifier.fillMaxSize()) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("content-review-pager"),
        ) { page ->
            MomentPage(
                item = items[page],
                reduceMotion = reduceMotion,
                mediaController = mediaController,
                isActive = page == pagerState.settledPage && !pagerState.isScrollInProgress,
            )
        }

        Text(
            text = "${pagerState.currentPage + 1} / ${items.size}",
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 14.dp, end = 20.dp)
                .testTag("content-review-progress"),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.42f),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
