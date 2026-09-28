package com.example.calmmoment

import android.os.ParcelFileDescriptor.AutoCloseInputStream
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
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
            .assertTextEquals("1 / 60")
        composeRule.onNodeWithText("你想固定的不是现实，而是现实给你的确定感。")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("content-review-pager").performTouchInput { swipeUp() }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("2 / 60").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("痛苦被当作永恒时，才获得第二层重量。")
            .assertIsDisplayed()

        composeRule.onNodeWithTag("content-review-pager").performTouchInput { swipeDown() }
        composeRule.onNodeWithTag("content-review-progress")
            .assertTextEquals("1 / 60")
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
