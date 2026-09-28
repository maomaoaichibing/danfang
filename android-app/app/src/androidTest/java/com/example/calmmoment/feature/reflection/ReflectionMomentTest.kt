package com.example.calmmoment.feature.reflection

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.Source
import com.example.calmmoment.ui.theme.CalmMomentTheme
import java.time.Instant
import org.junit.Rule
import org.junit.Test

class ReflectionMomentTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun reflectionRendersMainAndInstructionWithoutSourceAction() {
        composeRule.setContent {
            CalmMomentTheme { ReflectionMoment(item = item(source = source())) }
        }

        composeRule.onNodeWithText("此刻的念头正在经过，不必把它认作全部的自己。").assertExists()
        composeRule.onNodeWithText("感受一下双脚与地面的接触。").assertExists()
        composeRule.onNodeWithText("查看原文").assertDoesNotExist()
        composeRule.onNodeWithTag("moment-main")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.VerticalScrollAxisRange))
    }

    @Test
    fun talkBackTraversalKeepsConceptThenMainThenInstruction() {
        composeRule.setContent {
            CalmMomentTheme { ReflectionMoment(item = item(source = null)) }
        }

        composeRule.onNodeWithTag("concept-mark").assert(traversalIndex(0f))
        composeRule.onNodeWithTag("main-text").assert(traversalIndex(1f))
        composeRule.onNodeWithTag("grounding-text").assert(traversalIndex(2f))
    }

    @Test
    fun maximumContentRemainsVisibleOnSmallScreenWithLargeText() {
        val main = "念".repeat(48)
        val instruction = "脚".repeat(28)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                CalmMomentTheme {
                    Box(Modifier.size(width = 320.dp, height = 480.dp)) {
                        ReflectionMoment(
                            item = item(source = null).copy(
                                mainText = main,
                                groundingText = instruction,
                                instructionText = instruction,
                            ),
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText(main).assertIsDisplayed()
        composeRule.onNodeWithText(instruction).assertIsDisplayed()
    }

    private fun traversalIndex(index: Float) =
        SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, index)

    private fun item(source: Source?) = ReflectionItem(
        id = "reflection-test",
        enabled = true,
        validFrom = Instant.parse("2026-09-01T00:00:00Z"),
        validUntil = null,
        tags = emptyList(),
        paletteId = "warm-paper-sage",
        conceptMark = "空",
        mainText = "此刻的念头正在经过，不必把它认作全部的自己。",
        groundingText = "感受一下双脚与地面的接触。",
        source = source,
    )

    private fun source() = Source(
        title = "般若波罗蜜多心经",
        originalText = "照见五蕴皆空，度一切苦厄。",
        citation = "《般若波罗蜜多心经》玄奘译本",
        rights = "public_domain",
        modernNote = "这不是要否定感受，而是先松开把感受当成全部的那一刻。",
    )
}
