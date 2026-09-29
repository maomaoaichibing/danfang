package com.example.calmmoment.feature.wisdom

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.Source
import com.example.calmmoment.feature.moment.MomentScreen
import com.example.calmmoment.feature.moment.MomentUiState
import com.example.calmmoment.feature.moment.RendererKind
import com.example.calmmoment.feature.moment.RendererRegistry
import com.example.calmmoment.ui.theme.CalmMomentTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class WisdomMomentTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun completeSourceOpensSeparatedOriginalCitationAndModernNote() {
        val item = item(source())
        assertEquals(RendererKind.WISDOM, RendererRegistry.rendererFor(item))
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Ready(item)) }
        }

        composeRule.onNodeWithText("查看原文")
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNodeWithTag("source-title").assertIsDisplayed()
        composeRule.onNodeWithTag("source-original").assertIsDisplayed()
        composeRule.onNodeWithText("应无所住，而生其心。").assertIsDisplayed()
        composeRule.onNodeWithTag("source-citation").assertIsDisplayed()
        composeRule.onNodeWithTag("source-modern-label").assertIsDisplayed()
        composeRule.onNodeWithText("现代解释").assertIsDisplayed()
        composeRule.onNodeWithTag("source-modern-note").assertIsDisplayed()
        composeRule.onNodeWithText("不必被眼前的一个念头困住。").assertIsDisplayed()
        composeRule.onNodeWithTag("original-sheet-scroll").assert(hasScrollAction())

        composeRule.onNodeWithContentDescription("关闭原文").performClick()
        composeRule.onNodeWithTag("source-original").assertDoesNotExist()
    }

    @Test
    fun missingOrIncompleteSourceOmitsAction() {
        composeRule.setContent {
            CalmMomentTheme {
                WisdomMoment(item(source().copy(citation = "")))
            }
        }

        composeRule.onNodeWithText("查看原文").assertDoesNotExist()
    }

    @Test
    fun systemBackDismissesOnlySheetAndKeepsSameItem() {
        val item = item(source())
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Ready(item)) }
        }
        composeRule.onNodeWithText("查看原文").performClick()
        composeRule.onNodeWithText(source().originalText).assertIsDisplayed()
        composeRule.waitForIdle()

        pressBack()

        composeRule.onNodeWithText(source().originalText).assertDoesNotExist()
        composeRule.onNodeWithTag("moment-frame-${item.id}").assertExists()
        composeRule.onNodeWithText(item.mainText).assertIsDisplayed()
        composeRule.onNodeWithText("查看原文").assertIsDisplayed()
    }

    @Test
    fun talkBackOrderIsMainInstructionSourceThenHelp() {
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Ready(item(source()))) }
        }

        composeRule.onNodeWithTag("main-text").assert(traversalIndex(1f))
        composeRule.onNodeWithTag("grounding-text").assert(traversalIndex(2f))
        composeRule.onNodeWithTag("source-action").assert(traversalIndex(3f))
        composeRule.onNodeWithTag("help-action").assert(traversalIndex(20f))
    }

    @Test
    fun maximumCopyAndBothQuietActionsRemainReachable() {
        val main = "念".repeat(48)
        val instruction = "脚".repeat(28)
        val item = item(source()).copy(
            mainText = main,
            groundingText = instruction,
            instructionText = instruction,
        )
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                CalmMomentTheme {
                    Box(Modifier.size(width = 320.dp, height = 480.dp)) {
                        MomentScreen(MomentUiState.Ready(item))
                    }
                }
            }
        }

        composeRule.onNodeWithText(main).assertIsDisplayed()
        composeRule.onNodeWithText(instruction).assertIsDisplayed()
        composeRule.onNodeWithText("查看原文").assertIsDisplayed()
        composeRule.onNodeWithText("需要更多帮助").assertIsDisplayed()
    }

    private fun traversalIndex(index: Float) =
        SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, index)

    private fun item(source: Source?) = GuidedItem(
        id = "wisdom-test",
        enabled = true,
        validFrom = Instant.parse("2026-09-01T00:00:00Z"),
        validUntil = null,
        tags = listOf("rumination"),
        paletteId = "warm-paper-ink",
        conceptMark = null,
        mainText = "念头来了，也可以不跟着走。",
        groundingText = "把注意力放回这一口气。",
        source = source,
        template = MomentTemplate.WISDOM,
        method = ContentMethod.EASTERN_THOUGHT,
        visualAnchorId = "quiet-line",
    )

    private fun source() = Source(
        title = "金刚般若波罗蜜经",
        originalText = "应无所住，而生其心。",
        citation = "《金刚般若波罗蜜经》核对版",
        rights = "public_domain",
        modernNote = "不必被眼前的一个念头困住。",
    )
}
