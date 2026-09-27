package com.example.calmmoment.feature.breathing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.ui.theme.CalmMomentTheme
import java.time.Instant
import org.junit.Rule
import org.junit.Test

class BreathingMomentTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersOneCirclePhaseAndOnePracticeAnnouncement() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalmMomentTheme { BreathingMoment(item = item(), reduceMotion = false) }
        }

        composeRule.onAllNodesWithTag("breathing-circle", useUnmergedTree = true)
            .assertCountEquals(1)
        composeRule.onNodeWithText("吸气").assertExists()
        composeRule.onAllNodesWithContentDescription("呼吸练习").assertCountEquals(1)
        composeRule.onNodeWithTag("breathing-practice")
            .assertContentDescriptionEquals("呼吸练习")
        composeRule.onNodeWithTag("breathing-circle-animated").assertExists()
    }

    @Test
    fun reducedMotionKeepsCircleStillButReadablePhaseChanges() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalmMomentTheme { BreathingMoment(item = item(), reduceMotion = true) }
        }

        composeRule.onNodeWithTag("breathing-circle-static").assertExists()
        composeRule.onNodeWithTag("breathing-circle-animated").assertDoesNotExist()
        composeRule.onNodeWithText("吸气").assertExists()

        composeRule.mainClock.advanceTimeBy(4_100)

        composeRule.onNodeWithText("呼气").assertExists()
        composeRule.onNodeWithTag("breathing-circle-static").assertExists()
    }

    @Test
    fun phaseClockPausesWhileLifecycleIsNotResumed() {
        val owner = MutableLifecycleOwner()
        composeRule.runOnIdle { owner.moveTo(Lifecycle.State.RESUMED) }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                CalmMomentTheme { BreathingMoment(item = item(), reduceMotion = false) }
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.runOnIdle { owner.moveTo(Lifecycle.State.STARTED) }
        composeRule.mainClock.advanceTimeBy(5_000)

        composeRule.onNodeWithText("吸气").assertExists()

        composeRule.runOnIdle { owner.moveTo(Lifecycle.State.RESUMED) }
        composeRule.mainClock.advanceTimeBy(3_200)

        composeRule.onNodeWithText("呼气").assertExists()
    }

    @Test
    fun compactLandscapeKeepsCircleAndTextVisibleWithLargeText() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 1.3f),
            ) {
                CalmMomentTheme {
                    Box(Modifier.size(width = 640.dp, height = 320.dp)) {
                        BreathingMoment(item = item(), reduceMotion = true)
                    }
                }
            }
        }

        composeRule.onNodeWithTag("breathing-circle").assertIsDisplayed()
        composeRule.onNodeWithTag("breathing-phase").assertIsDisplayed()
        composeRule.onNodeWithText("让这一轮呼吸自然完成。").assertIsDisplayed()
    }

    private fun item() = BreathingItem(
        id = "breathing-test",
        enabled = true,
        validFrom = Instant.parse("2026-09-01T00:00:00Z"),
        validUntil = null,
        tags = emptyList(),
        paletteId = "warm-paper-sage",
        inhaleSeconds = 4,
        exhaleSeconds = 6,
        inhaleText = "吸气",
        exhaleText = "呼气",
        supportText = "让这一轮呼吸自然完成。",
    )
}

private class MutableLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this)

    override val lifecycle: Lifecycle = registry

    fun moveTo(state: Lifecycle.State) {
        registry.currentState = state
    }
}
