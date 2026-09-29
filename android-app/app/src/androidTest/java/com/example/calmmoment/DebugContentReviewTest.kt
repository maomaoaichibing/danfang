package com.example.calmmoment

import android.os.ParcelFileDescriptor.AutoCloseInputStream
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class DebugContentReviewTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()
    private var previousAnimatorScale = "1"

    @Before
    fun enableReducedMotion() {
        composeRule.mainClock.autoAdvance = false
        previousAnimatorScale = shell("settings get global animator_duration_scale")
        setAnimatorScale("0")
        composeRule.activityRule.scenario.recreate()
    }

    @After
    fun restoreAnimatorScale() {
        setAnimatorScale(previousAnimatorScale)
    }

    @Test
    fun debugReviewMovesSequentiallyThroughBundledContent() {
        composeRule.onNodeWithTag("content-review-progress")
            .assertTextEquals("1 / 199")
        composeRule.onAllNodesWithTag("daily-deck-pager", useUnmergedTree = true)
            .assertCountEquals(0)
        composeRule.onNodeWithText("先让这一口气走完。")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("content-review-pager").performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("2 / 199").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("不必让心停在一个结论里。")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("content-review-pager").performTouchInput { swipeDown() }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithTag("content-review-progress")
            .assertTextEquals("1 / 199")
    }

    private fun setAnimatorScale(scale: String) {
        shell("settings put global animator_duration_scale $scale")
    }

    private fun shell(command: String): String {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand(command)
        return AutoCloseInputStream(descriptor).bufferedReader().use { reader ->
            reader.readText().trim()
        }
    }
}
