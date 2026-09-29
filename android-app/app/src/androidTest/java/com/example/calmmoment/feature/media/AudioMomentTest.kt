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

class AudioMomentTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun ring_is_static_and_audio_never_autoplays_before_tap() {
        val controller = FakeAudioController()
        compose.setContent { AudioMoment(item(), controller, isActive = true) }
        compose.onNodeWithTag("audio_breath_ring").assertExists()
        assertEquals(0, controller.prepareCalls)
        assertEquals(0, controller.playCalls)

        compose.onNodeWithContentDescription("播放音频").performClick()
        compose.waitForIdle()
        assertEquals(1, controller.prepareCalls)
        assertEquals(1, controller.playCalls)
        compose.onNodeWithText("波形").assertDoesNotExist()
        compose.onNodeWithText("播放列表").assertDoesNotExist()
        compose.onNodeWithText("收藏").assertDoesNotExist()
        compose.onNodeWithText("分享").assertDoesNotExist()
    }

    @Test
    fun unavailable_keeps_content_and_retry_and_text_sheet() {
        val controller = FakeAudioController(MediaPlaybackState(itemId = "audio", phase = PlaybackPhase.UNAVAILABLE))
        compose.setContent { AudioMoment(item(), controller, isActive = true) }
        compose.onNodeWithText("看见念头，而不是成为念头").assertExists()
        compose.onNodeWithText("暂时无法播放").assertExists()
        compose.onNodeWithText("重试").performClick()
        assertEquals(1, controller.retryCalls)
        compose.onNodeWithText("文字稿与出处").performClick()
        compose.onNodeWithText("念头来时，只看见它。", substring = true).assertExists()
    }

    private fun item() = MediaItem(
        "audio", true, Instant.EPOCH, null, listOf("rumination"), "warm-paper-mist", 1,
        MomentTemplate.AUDIO_PLAYER, ContentMethod.COGNITIVE_CALIBRATION, ContentFormat.AUDIO,
        "gentle", 12, true, "brand-breath-ring", "看见念头，而不是成为念头", null,
        MediaAsset(
            "https://cdn.example.com/audio.m4a", "audio/mp4", 12, 4, "b".repeat(64),
            null, null, null, null, null, "念头来时，只看见它。",
        ),
        null, "original", null,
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
