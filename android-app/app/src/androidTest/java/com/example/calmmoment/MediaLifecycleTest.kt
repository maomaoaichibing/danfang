package com.example.calmmoment

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.domain.daily.DailyPoolSnapshot
import com.example.calmmoment.feature.moment.DailyDeck
import com.example.calmmoment.feature.moment.MomentScreen
import com.example.calmmoment.feature.moment.MomentUiState
import com.example.calmmoment.media.MediaPlaybackController
import com.example.calmmoment.media.MediaPlaybackState
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MediaLifecycleTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun settled_vertical_page_detaches_previous_session_and_reports_index() {
        val items = listOf("one", "two", "three").map(::reflection)
        val controller = LifecycleController()
        var reported = 0
        val snapshot = DailyPoolSnapshot(
            LocalDate.of(2026, 9, 29), "pack", 1, 3,
            items.map { it.id }, items.map { it.id }, 0, 0,
        )
        compose.setContent {
            MomentScreen(
                MomentUiState.Ready(DailyDeck(items, 0, snapshot)),
                mediaController = controller,
                onPageChanged = { reported = it },
            )
        }
        compose.onNodeWithTag("daily-deck-progress").assertTextEquals("1 / 3")
        compose.onNodeWithTag("daily-deck-pager").performTouchInput { swipeUp() }
        compose.waitUntil(5_000) { reported == 1 }
        assertEquals(1, reported)
        assertEquals(1, controller.detachCalls)
    }

    private fun reflection(id: String) = ReflectionItem(
        id, true, Instant.EPOCH, null, emptyList(), "warm-paper-ink", null,
        "内容 $id", "停在这里。", null,
    )
}

private class LifecycleController : MediaPlaybackController {
    override val state: StateFlow<MediaPlaybackState> = MutableStateFlow(MediaPlaybackState())
    var detachCalls = 0
    override fun prepare(item: com.example.calmmoment.core.model.MediaItem) = Unit
    override fun play() = Unit
    override fun pause() = Unit
    override fun seekTo(positionMs: Long) = Unit
    override fun retry() = Unit
    override fun detach() { detachCalls += 1 }
    override fun release() = Unit
}
