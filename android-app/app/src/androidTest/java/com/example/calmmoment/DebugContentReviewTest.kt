package com.example.calmmoment

import android.os.ParcelFileDescriptor.AutoCloseInputStream
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue

class DebugContentReviewTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()
    private var previousAnimatorScale = "1"

    @Before
    fun enableReducedMotion() {
        previousAnimatorScale = shell("settings get global animator_duration_scale")
        setAnimatorScale("0")
        composeRule.activityRule.scenario.recreate()
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(1_000)
    }

    @After
    fun restoreAnimatorScale() {
        setAnimatorScale(previousAnimatorScale)
    }

    @Test
    fun defaultDebugLaunchUsesTheFormalDailyPool() {
        val deadline = System.nanoTime() + 5_000_000_000L
        var progressVisible = false
        while (!progressVisible && System.nanoTime() < deadline) {
            composeRule.mainClock.advanceTimeByFrame()
            progressVisible = composeRule
                .onAllNodesWithTag("daily-deck-progress", useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
                .isNotEmpty()
            if (!progressVisible) Thread.sleep(10)
        }
        assertTrue(progressVisible)

        val progress = composeRule.onNodeWithTag("daily-deck-progress")
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString(separator = "") { it.text }

        assertTrue(progress in (3..7).map { "1 / $it" })
        composeRule.onAllNodesWithTag("content-review-pager", useUnmergedTree = true)
            .assertCountEquals(0)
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
