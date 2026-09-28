package com.example.calmmoment.feature.grounding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.feature.moment.MomentScreen
import com.example.calmmoment.feature.moment.MomentUiState
import com.example.calmmoment.feature.moment.RendererKind
import com.example.calmmoment.feature.moment.RendererRegistry
import com.example.calmmoment.ui.theme.CalmMomentTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SensoryFocusMomentTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun registryDispatchesOneSensoryRendererWithoutProductActions() {
        val item = item()
        assertEquals(RendererKind.SENSORY_FOCUS, RendererRegistry.rendererFor(item))
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Ready(item), reduceMotion = true) }
        }

        composeRule.onAllNodesWithText("找三种柔和的颜色。").assertCountEquals(1)
        composeRule.onAllNodesWithText("慢慢看向离你最近的一种。").assertCountEquals(1)
        composeRule.onNodeWithTag("sensory-focus-moment").assertExists()
        assertForbiddenActionsAreAbsent()
    }

    @Test
    fun unknownAnchorFallsBackToQuietStaticMark() {
        composeRule.setContent {
            CalmMomentTheme {
                SensoryFocusMoment(
                    item = item(visualAnchorId = "unknown-remote-anchor"),
                    reduceMotion = false,
                )
            }
        }

        composeRule.onNodeWithTag("visual-anchor-fallback").assertIsDisplayed()
    }

    @Test
    fun compactLandscapeKeepsAnchorAndCopyVisibleWithLargeText() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                CalmMomentTheme {
                    Box(Modifier.size(width = 640.dp, height = 320.dp)) {
                        SensoryFocusMoment(item(), reduceMotion = true)
                    }
                }
            }
        }

        composeRule.onNodeWithTag("visual-anchor-three-soft-dots").assertIsDisplayed()
        composeRule.onNodeWithText("找三种柔和的颜色。").assertIsDisplayed()
        composeRule.onNodeWithText("慢慢看向离你最近的一种。").assertIsDisplayed()
    }

    private fun item(visualAnchorId: String = "three-soft-dots") = GuidedItem(
        id = "sensory-test",
        enabled = true,
        validFrom = Instant.parse("2026-09-01T00:00:00Z"),
        validUntil = null,
        tags = listOf("tension"),
        paletteId = "warm-paper-mist",
        conceptMark = null,
        mainText = "找三种柔和的颜色。",
        groundingText = "慢慢看向离你最近的一种。",
        source = null,
        template = MomentTemplate.SENSORY_FOCUS,
        method = ContentMethod.SENSORY_GROUNDING,
        visualAnchorId = visualAnchorId,
    )

    private fun assertForbiddenActionsAreAbsent() {
        listOf("换一个", "收藏", "分享", "设置").forEach { label ->
            composeRule.onAllNodesWithText(label).assertCountEquals(0)
        }
    }
}
