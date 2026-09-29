package com.example.calmmoment.feature.media

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.MediaAsset
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.media.MediaPlaybackController
import com.example.calmmoment.media.MediaPlaybackState
import com.example.calmmoment.media.PlaybackPhase
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VideoMomentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun poster_is_inert_until_single_play_control_is_tapped() {
        val controller = FakeVideoController()
        compose.setContent { VideoMoment(item(), controller, isActive = true) }

        compose.onNodeWithTag("video_poster").assertExists()
        compose.onNodeWithTag("video_surface").assertDoesNotExist()
        compose.onNodeWithContentDescription("播放视频").performClick()
        compose.waitForIdle()

        assertEquals(1, controller.prepareCalls)
        assertEquals(1, controller.playCalls)
        compose.onNodeWithText("推荐").assertDoesNotExist()
        compose.onNodeWithText("分享").assertDoesNotExist()
        compose.onNodeWithText("下一个").assertDoesNotExist()
    }

    @Test
    fun unavailable_keeps_title_and_offers_retry() {
        val controller = FakeVideoController(MediaPlaybackState(itemId = "video", phase = PlaybackPhase.UNAVAILABLE))
        compose.setContent { VideoMoment(item(), controller, isActive = true) }

        compose.onNodeWithText("无常不是坏消息").assertExists()
        compose.onNodeWithText("暂时无法播放").assertExists()
        compose.onNodeWithText("重试").performClick()
        assertEquals(1, controller.retryCalls)
    }

    @Test
    fun transcript_source_and_subtitle_affordances_are_conditional() {
        compose.setContent { VideoMoment(item(), FakeVideoController(), isActive = true) }
        compose.onNodeWithText("字幕").assertExists()
        compose.onNodeWithText("文字稿与出处").performClick()
        compose.onNodeWithText("完整文字稿").assertExists()
        compose.onNodeWithText("查看原文").assertExists()
    }

    private fun item() = MediaItem(
        "video", true, Instant.EPOCH, null, listOf("tension"), "warm-paper-ink", 1,
        MomentTemplate.VIDEO_PLAYER, ContentMethod.EASTERN_THOUGHT, ContentFormat.VIDEO,
        "gentle", 4, true, "video-frame", "无常不是坏消息", "看见变化，松开控制。",
        MediaAsset(
            "https://cdn.example.com/video.mp4", "video/mp4", 4, 4, "a".repeat(64),
            "https://cdn.example.com/poster.webp", null, 1920, 1080,
            "https://cdn.example.com/subtitles.vtt", "完整文字稿",
        ),
        com.example.calmmoment.core.model.Source(
            "相应部经文", "一切有为法，如梦幻泡影。", "《金刚经》", "public_domain", url = "https://example.com/source",
        ),
        "public_domain", null,
    )
}

private class FakeVideoController(
    initial: MediaPlaybackState = MediaPlaybackState(),
) : MediaPlaybackController {
    private val mutable = MutableStateFlow(initial)
    override val state: StateFlow<MediaPlaybackState> = mutable
    var prepareCalls = 0
    var playCalls = 0
    var retryCalls = 0
    override fun prepare(item: MediaItem) { prepareCalls += 1; mutable.value = MediaPlaybackState(itemId = item.id, phase = PlaybackPhase.READY, durationMs = 4_000) }
    override fun play() { playCalls += 1; mutable.value = mutable.value.copy(phase = PlaybackPhase.PLAYING) }
    override fun pause() { mutable.value = mutable.value.copy(phase = PlaybackPhase.PAUSED) }
    override fun seekTo(positionMs: Long) { mutable.value = mutable.value.copy(positionMs = positionMs) }
    override fun retry() { retryCalls += 1 }
    override fun detach() { pause() }
    override fun release() = Unit
}
