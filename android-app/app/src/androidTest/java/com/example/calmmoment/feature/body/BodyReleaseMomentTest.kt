package com.example.calmmoment.feature.body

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

class BodyReleaseMomentTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun registryDispatchesOneBodyRendererWithoutScoresOrActions() {
        val item = item()
        assertEquals(RendererKind.BODY_RELEASE, RendererRegistry.rendererFor(item))
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Ready(item), reduceMotion = true) }
        }

        composeRule.onAllNodesWithText("让下巴松开一点点。").assertCountEquals(1)
        composeRule.onAllNodesWithText("牙齿不用碰在一起。").assertCountEquals(1)
        composeRule.onNodeWithTag("body-release-moment").assertExists()
        listOf("疼痛", "诊断", "身体得分", "进度", "换一个", "收藏", "分享", "设置")
            .forEach { label -> composeRule.onAllNodesWithText(label, substring = true).assertCountEquals(0) }
    }

    @Test
    fun compactLandscapeKeepsAbstractAnchorAndCopyVisibleWithLargeText() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                CalmMomentTheme {
                    Box(Modifier.size(width = 640.dp, height = 320.dp)) {
                        BodyReleaseMoment(item(), reduceMotion = true)
                    }
                }
            }
        }

        composeRule.onNodeWithTag("visual-anchor-soft-jaw-line").assertIsDisplayed()
        composeRule.onNodeWithText("让下巴松开一点点。").assertIsDisplayed()
        composeRule.onNodeWithText("牙齿不用碰在一起。").assertIsDisplayed()
    }

    private fun item() = GuidedItem(
        id = "body-test",
        enabled = true,
        validFrom = Instant.parse("2026-09-01T00:00:00Z"),
        validUntil = null,
        tags = listOf("tension"),
        paletteId = "warm-paper-stone",
        conceptMark = null,
        mainText = "让下巴松开一点点。",
        groundingText = "牙齿不用碰在一起。",
        source = null,
        template = MomentTemplate.BODY_RELEASE,
        method = ContentMethod.BODY_RELEASE,
        visualAnchorId = "soft-jaw-line",
    )
}
