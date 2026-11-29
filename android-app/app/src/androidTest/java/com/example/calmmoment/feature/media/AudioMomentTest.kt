package com.example.calmmoment.feature.media

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

class AudioMomentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun minimalAudioShowsTitleAndPlayControlOnly() {
        val controller = FakeAudioController()
        compose.setContent { AudioMoment(item(), controller, isActive = true) }
        compose.onNodeWithTag("audio_breath_ring").assertDoesNotExist()
        compose.onNodeWithContentDescription("播放音频").assertExists()
        compose.onNodeWithText("看见念头，而不是成为念头").assertExists()
        compose.onNodeWithTag("media-caption-title").assertExists()
        compose.onNodeWithTag("media-caption-detail").assertDoesNotExist()
        compose.onAllNodesWithText("北小河", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("解释推荐", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("文字稿与出处").assertCountEquals(0)
        compose.onAllNodesWithText("剩余", substring = true).assertCountEquals(0)
        assertEquals(0, controller.prepareCalls)
        assertEquals(0, controller.playCalls)

        compose.onNodeWithContentDescription("播放音频").performClick()
        compose.waitForIdle()
        assertEquals(1, controller.prepareCalls)
        assertEquals(1, controller.playCalls)
        compose.onNodeWithContentDescription("暂停音频").assertExists()
        compose.onAllNodesWithText("北小河", substring = true).assertCountEquals(0)
        compose.onNodeWithText("收藏").assertDoesNotExist()
        compose.onNodeWithText("分享").assertDoesNotExist()
        compose.onNodeWithText("换一个").assertDoesNotExist()
    }

    @Test
    fun unavailableKeepsTitleAndTurnsTheSingleControlIntoRetryWithoutInternalTerms() {
        val controller = FakeAudioController(MediaPlaybackState(itemId = "audio", phase = PlaybackPhase.UNAVAILABLE))
        compose.setContent { AudioMoment(item(), controller, isActive = true) }
        compose.onNodeWithText("看见念头，而不是成为念头").assertExists()
        compose.onNodeWithText("暂时无法播放，轻触重试").assertExists()
        compose.onAllNodesWithText("北小河", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("解释推荐", substring = true).assertCountEquals(0)
        compose.onNodeWithText("文字稿与出处").assertDoesNotExist()
        compose.onNodeWithContentDescription("重试音频").performClick()
        assertEquals(1, controller.retryCalls)
    }

    private fun item() = MediaItem(
        "audio", true, Instant.EPOCH, null, listOf("rumination"), "warm-paper-mist", 1,
        MomentTemplate.AUDIO_PLAYER, ContentMethod.COGNITIVE_CALIBRATION, ContentFormat.AUDIO,
        "gentle", 12, true, "brand-breath-ring", "看见念头，而不是成为念头", "北小河 · 佛经解释",
        MediaAsset(
            "https://cdn.example.com/audio.m4a", "audio/mp4", 12, 4, "b".repeat(64),
            null, null, null, null, null, "念头来时，只看见它。",
        ),
        null, "original", "解释音频来自北小河同版本内容目录。",
    )
}

private class FakeAudioController(
    initial: MediaPlaybackState = MediaPlaybackState(),
) : MediaPlaybackController {
    private val mutable = MutableStateFlow(initial)
    override val state: StateFlow<MediaPlaybackState> = mutable
    var prepareCalls = 0
    var playCalls = 0
    var retryCalls = 0
    override fun prepare(item: MediaItem) { prepareCalls += 1; mutable.value = MediaPlaybackState(itemId = item.id, phase = PlaybackPhase.READY, durationMs = 12_000) }
    override fun play() { playCalls += 1; mutable.value = mutable.value.copy(phase = PlaybackPhase.PLAYING) }
    override fun pause() { mutable.value = mutable.value.copy(phase = PlaybackPhase.PAUSED) }
    override fun seekTo(positionMs: Long) { mutable.value = mutable.value.copy(positionMs = positionMs) }
    override fun retry() { retryCalls += 1 }
    override fun detach() = pause()
    override fun release() = Unit
}
