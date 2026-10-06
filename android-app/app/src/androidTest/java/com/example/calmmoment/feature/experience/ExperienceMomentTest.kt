package com.example.calmmoment.feature.experience

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.calmmoment.core.model.CausalEdge
import com.example.calmmoment.core.model.CausalLoopExperience
import com.example.calmmoment.core.model.CausalNode
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.ExperienceBeat
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.ExperiencePayload
import com.example.calmmoment.core.model.HapticGroundExperience
import com.example.calmmoment.core.model.PhenomenologyProbeExperience
import com.example.calmmoment.core.model.ProgressiveTextExperience
import com.example.calmmoment.core.model.QuietFieldExperience
import com.example.calmmoment.feature.moment.RendererKind
import com.example.calmmoment.feature.moment.RendererRegistry
import com.example.calmmoment.ui.theme.CalmMomentTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ExperienceMomentTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun registryAndFivePayloadsUseDedicatedSemanticSurfaces() {
        val cases = listOf(
            progressive() to "experience-progressive-text",
            causal() to "experience-causal-loop",
            haptic() to "experience-haptic-ground",
            quiet() to "experience-quiet-field",
            phenomenology() to "experience-phenomenology-probe",
        )
        val currentPayload = mutableStateOf<ExperiencePayload>(cases.first().first)
        compose.setContent {
            val item = item(currentPayload.value)
            CalmMomentTheme { ExperienceMoment(item, reduceMotion = true, isActive = true) }
        }

        cases.forEach { (payload, tag) ->
            val item = item(payload)
            assertEquals(RendererKind.EXPERIENCE, RendererRegistry.rendererFor(item))
            compose.runOnIdle { currentPayload.value = payload }
            compose.onNodeWithTag(tag).assertIsDisplayed()
        }
    }

    @Test
    fun hapticNeverAutoplaysAndPlayStopControlsOwnFixedPulseSchedule() {
        val feedback = RecordingHaptics()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                CalmMomentTheme { ExperienceMoment(item(haptic()), reduceMotion = false, isActive = true) }
            }
        }

        assertEquals(0, feedback.count)
        compose.onNodeWithText("播放").performClick()
        compose.mainClock.advanceTimeBy(1_900)
        compose.runOnIdle { assertTrue(feedback.count >= 2) }
        compose.onNodeWithText("停止").performClick()
        val stoppedAt = feedback.count
        compose.mainClock.advanceTimeBy(4_000)
        compose.runOnIdle { assertEquals(stoppedAt, feedback.count) }
        compose.onNodeWithTag("haptic-visual-fallback", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun inactivePageAndCreatedLifecycleCancelHapticPlayback() {
        val feedback = RecordingHaptics()
        lateinit var owner: ExperienceTestLifecycleOwner
        compose.runOnUiThread { owner = ExperienceTestLifecycleOwner(Lifecycle.State.STARTED) }
        val active = mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(
                LocalLifecycleOwner provides owner,
                LocalHapticFeedback provides feedback,
            ) {
                CalmMomentTheme { ExperienceMoment(item(haptic()), reduceMotion = false, isActive = active.value) }
            }
        }

        compose.onNodeWithText("播放").performClick()
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertTrue(feedback.count >= 1)
            active.value = false
        }
        val inactiveCount = feedback.count
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle { assertEquals(inactiveCount, feedback.count) }

        compose.runOnUiThread {
            active.value = true
            owner.moveTo(Lifecycle.State.STARTED)
        }
        compose.onNodeWithText("播放").performClick()
        compose.mainClock.advanceTimeBy(100)
        compose.runOnUiThread { owner.moveTo(Lifecycle.State.CREATED) }
        val backgroundCount = feedback.count
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle { assertEquals(backgroundCount, feedback.count) }
    }

    @Test
    fun reduceMotionShowsStaticGraphAndQuietFallbackWithLargeReadableText() {
        val currentPayload = mutableStateOf<ExperiencePayload>(causal())
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.4f)) {
                CalmMomentTheme {
                    Box(Modifier.size(width = 640.dp, height = 320.dp)) {
                        ExperienceMoment(item(currentPayload.value), reduceMotion = true, isActive = true)
                    }
                }
            }
        }
        compose.onNodeWithTag("causal-graph-static").assertIsDisplayed()
        compose.onNodeWithText("信号").assertIsDisplayed()

        compose.runOnIdle { currentPayload.value = quiet() }
        compose.onNodeWithTag("quiet-field-static").assertIsDisplayed()
    }

    @Test
    fun documentedQuietFieldPresetsRenderDistinctBuiltInVisuals() {
        val currentPayload = mutableStateOf<ExperiencePayload>(quiet())
        compose.setContent {
            CalmMomentTheme {
                ExperienceMoment(item(currentPayload.value), reduceMotion = true, isActive = true)
            }
        }

        compose.onNodeWithTag("quiet-field-single-ripple").assertIsDisplayed()
        compose.runOnIdle { currentPayload.value = QuietFieldExperience(45, "slow-light-field") }
        compose.onNodeWithTag("quiet-field-slow-light").assertIsDisplayed()
    }

    @Test
    fun mergedTalkBackDescriptionPreservesVisibleReadingOrder() {
        compose.setContent {
            CalmMomentTheme { ExperienceMoment(item(phenomenology()), reduceMotion = true, isActive = true) }
        }

        compose.onNodeWithTag("experience-reading-order")
            .assertContentDescriptionEquals(
                "这一刻，经验在哪里发生？ 不回答，只辨认边界。 边界也正在变化吗？",
            )
    }

    private fun item(payload: ExperiencePayload) = ExperienceItem(
        id = "experience-${payload.kind.wireName}",
        enabled = true,
        validFrom = Instant.parse("2026-10-01T00:00:00Z"),
        validUntil = null,
        tags = listOf("rumination"),
        paletteId = "warm-paper-ink",
        revision = 1,
        method = ContentMethod.COGNITIVE_CALIBRATION,
        intensity = "gentle",
        durationSeconds = payload.durationSeconds,
        randomSafe = true,
        visualAnchorId = "quiet-line",
        experience = payload,
    )

    private fun progressive() = ProgressiveTextExperience(
        40,
        listOf(ExperienceBeat(0, "事实先出现。"), ExperienceBeat(18, "解释随后发生。")),
    )

    private fun causal() = CausalLoopExperience(
        45,
        nodes = listOf(
            CausalNode("signal", "信号"),
            CausalNode("story", "解释"),
            CausalNode("action", "反应"),
        ),
        edges = listOf(CausalEdge("signal", "story"), CausalEdge("story", "action")),
        fadeEdgeIndex = 1,
    )

    private fun haptic() = HapticGroundExperience(30, "ground-pulse-01", "soft-ground-dot")
    private fun quiet() = QuietFieldExperience(45, "single-ripple")
    private fun phenomenology() = PhenomenologyProbeExperience(
        60,
        listOf(
            ExperienceBeat(0, "这一刻，经验在哪里发生？"),
            ExperienceBeat(25, "不回答，只辨认边界。"),
            ExperienceBeat(45, "边界也正在变化吗？"),
        ),
    )
}

private class RecordingHaptics : HapticFeedback {
    var count: Int = 0
        private set

    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        count += 1
    }
}

private class ExperienceTestLifecycleOwner(initialState: Lifecycle.State) : LifecycleOwner {
    private val registry = LifecycleRegistry(this).also { it.currentState = initialState }

    override val lifecycle: Lifecycle = registry

    fun moveTo(state: Lifecycle.State) {
        registry.currentState = state
    }
}
