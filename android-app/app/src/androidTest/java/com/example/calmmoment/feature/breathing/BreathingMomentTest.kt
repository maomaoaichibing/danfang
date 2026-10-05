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
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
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
    fun restoresTheGuidanceHierarchyAroundOneCircleAndTheCurrentPhaseCue() {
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
        composeRule.onNodeWithTag("breathing-main").assertIsDisplayed()
        composeRule.onNodeWithText("先把这一口气放慢。").assertIsDisplayed()
        composeRule.onNodeWithTag("breathing-instruction").assertIsDisplayed()
        composeRule.onNodeWithText("跟着圆圈，舒服地呼吸。").assertIsDisplayed()
        composeRule.onNodeWithTag("breathing-support").assertIsDisplayed()
        composeRule.onNodeWithText("如果不舒服，就停下，回到自然呼吸。").assertIsDisplayed()
        listOf("完成", "得分", "进度").forEach { label ->
            composeRule.onAllNodesWithText(label, substring = true).assertCountEquals(0)
        }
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
    fun shortHoldShowsOnlyTheHoldCueWhileTheCircleStaysFull() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalmMomentTheme { BreathingMoment(item = item().copy(holdSeconds = 2), reduceMotion = false) }
        }

        composeRule.mainClock.advanceTimeBy(4_100)

        composeRule.onNodeWithText("屏息").assertExists()
        composeRule.onAllNodesWithText("2", substring = true).assertCountEquals(0)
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
        composeRule.onNodeWithText("吸气").assertIsDisplayed()
    }

    @Test
    fun breathingCueUsesSquareBounds() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalmMomentTheme { BreathingMoment(item = item(), reduceMotion = true) }
        }

        val bounds = composeRule.onNodeWithTag("breathing-circle", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals(bounds.width, bounds.height, 0.5f)
    }

    @Test
    fun inactivePageDoesNotRunItsBreathingClock() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalmMomentTheme {
                BreathingMoment(item = item(), reduceMotion = false, isActive = false)
            }
        }

        composeRule.onNodeWithTag("breathing-circle-inactive").assertExists()
        composeRule.onNodeWithTag("breathing-circle-animated").assertDoesNotExist()
        composeRule.mainClock.advanceTimeBy(6_000)
        composeRule.onNodeWithText("吸气").assertExists()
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
        supportText = "如果不舒服，就停下，回到自然呼吸。",
        mainText = "先把这一口气放慢。",
        instructionText = "跟着圆圈，舒服地呼吸。",
        cycles = 4,
    )
}

private class MutableLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this)

    override val lifecycle: Lifecycle = registry

    fun moveTo(state: Lifecycle.State) {
        registry.currentState = state
    }
}
