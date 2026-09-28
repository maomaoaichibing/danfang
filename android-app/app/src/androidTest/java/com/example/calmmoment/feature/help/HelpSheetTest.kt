package com.example.calmmoment.feature.help

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import com.example.calmmoment.feature.moment.MomentFrame
import com.example.calmmoment.ui.theme.CalmMomentTheme
import org.junit.Rule
import org.junit.Test

class HelpSheetTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun helpActionOpensBundledGuidanceAndDismissesWithoutChangingItem() {
        composeRule.setContent {
            CalmMomentTheme {
                MomentFrame(itemId = "stable-item", paletteId = "warm-paper-ink") {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("稳定内容", modifier = Modifier.testTag("primary-content"))
                    }
                }
            }
        }

        composeRule.onAllNodesWithText("需要更多帮助").assertCountEquals(1)
        composeRule.onNodeWithText("需要更多帮助").assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithText("蛋房不是医疗或紧急救援服务。").assertIsDisplayed()
        composeRule.onNodeWithText("12356", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("持续影响生活", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("现实危险", substring = true).assertIsDisplayed()

        composeRule.onNodeWithContentDescription("关闭帮助").performClick()
        composeRule.onNodeWithText("蛋房不是医疗或紧急救援服务。").assertDoesNotExist()
        composeRule.onNodeWithTag("moment-frame-stable-item").assertExists()
        composeRule.onNodeWithTag("primary-content").assertIsDisplayed()

        composeRule.onNodeWithText("需要更多帮助").performClick()
        pressBack()
        composeRule.onNodeWithText("蛋房不是医疗或紧急救援服务。").assertDoesNotExist()
        composeRule.onNodeWithTag("moment-frame-stable-item").assertExists()
    }

    @Test
    fun primaryContentAndHelpRemainReachableAtLargeTextOnSmallViewport() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.3f)) {
                CalmMomentTheme {
                    Box(Modifier.size(width = 320.dp, height = 480.dp)) {
                        MomentFrame(itemId = "compact", paletteId = "warm-paper-stone") {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("此刻只做一件事", modifier = Modifier.testTag("compact-primary"))
                            }
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("compact-primary").assertIsDisplayed()
        composeRule.onNodeWithText("需要更多帮助").assertIsDisplayed()
    }
}
