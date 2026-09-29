package com.example.calmmoment

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.view.ContextThemeWrapper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentMethod
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.Source
import com.example.calmmoment.core.model.UnsupportedItem
import com.example.calmmoment.feature.moment.MomentScreen
import com.example.calmmoment.feature.moment.MomentUiState
import com.example.calmmoment.feature.moment.RendererKind
import com.example.calmmoment.feature.moment.RendererRegistry
import com.example.calmmoment.ui.theme.CalmMomentTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MomentAppTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun registryAndScreenDispatchBreathing() {
        val item = breathing()
        assertEquals(RendererKind.BREATH_ORB, RendererRegistry.rendererFor(item))
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CalmMomentTheme {
                MomentScreen(MomentUiState.Ready(item), reduceMotion = false)
            }
        }

        composeRule.onNodeWithTag("breathing-practice").assertExists()
        assertForbiddenActionsAreAbsent()
    }

    @Test
    fun registryAndScreenDispatchReflection() {
        val item = reflection()
        assertEquals(RendererKind.REFLECTION, RendererRegistry.rendererFor(item))
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Ready(item)) }
        }

        composeRule.onNodeWithTag("moment-main").assertExists()
        assertForbiddenActionsAreAbsent()
    }

    @Test
    fun unsupportedItemHasQuietFallbackWithoutReplacementAction() {
        val item = UnsupportedItem(
            id = "future",
            remoteType = "future-format",
            enabled = true,
            validFrom = now,
            validUntil = null,
            tags = emptyList(),
        )
        assertEquals(RendererKind.UNSUPPORTED, RendererRegistry.rendererFor(item))
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Ready(item)) }
        }

        composeRule.onNodeWithText("这一刻，先停一下。我们正在准备内容。").assertExists()
        assertForbiddenActionsAreAbsent()
    }

    @Test
    fun largeTextKeepsReflectionContentVisible() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 1.3f),
            ) {
                CalmMomentTheme { MomentScreen(MomentUiState.Ready(reflection())) }
            }
        }

        composeRule.onNodeWithText("念头会经过。").assertIsDisplayed()
        composeRule.onNodeWithText("感受双脚。").assertIsDisplayed()
        composeRule.onNodeWithText("需要更多帮助").assertIsDisplayed()
    }

    @Test
    fun windowAndFirstComposeFrameUseSameWarmPaperColor() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val themed = ContextThemeWrapper(context, R.style.Theme_CalmMoment)
        val attributes = themed.obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
        val windowBackground = attributes.getDrawable(0) as ColorDrawable
        attributes.recycle()

        composeRule.setContent {
            CalmMomentTheme { MomentScreen(MomentUiState.Loading) }
        }
        val firstPixel = composeRule.onRoot().captureToImage().toPixelMap()[0, 0]

        assertEquals(Color(0xFFF4EFE5).toArgb(), windowBackground.color)
        assertEquals(Color(0xFFF4EFE5).toArgb(), firstPixel.toArgb())
    }

    @Test
    fun installedManifestRequestsOnlyPlaybackNetworkPermissions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )

        assertEquals(
            setOf(
                Manifest.permission.INTERNET,
                Manifest.permission.ACCESS_NETWORK_STATE,
                Manifest.permission.WAKE_LOCK,
            ),
            info.requestedPermissions?.toSet(),
        )
    }

    @Test
    fun systemBackExitsMainMoment() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { assertFalse(it.isFinishing) }

        scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
            assertTrue(activity.isFinishing)
        }
        scenario.close()
    }

    @Test
    fun sameItemRefreshDoesNotDismissSourceOrHelpSheet() {
        val item = wisdom()
        val state = mutableStateOf<MomentUiState>(MomentUiState.Ready(item))
        composeRule.setContent {
            CalmMomentTheme { MomentScreen(state.value) }
        }

        composeRule.onNodeWithText("查看原文").performClick()
        composeRule.onNodeWithTag("source-original").assertIsDisplayed()
        composeRule.runOnIdle {
            state.value = MomentUiState.Ready(item.copy(mainText = "后台刷新没有替换这一条。"))
        }
        composeRule.onNodeWithTag("source-original").assertIsDisplayed()
        composeRule.onNodeWithTag("moment-frame-wisdom").assertExists()

        composeRule.onNodeWithContentDescription("关闭原文").performClick()
        composeRule.onNodeWithText("需要更多帮助").performClick()
        composeRule.onNodeWithText("蛋房不是医疗或紧急救援服务。").assertIsDisplayed()
        composeRule.runOnIdle {
            state.value = MomentUiState.Ready(item.copy(groundingText = "当前内容仍保持不变。"))
        }
        composeRule.onNodeWithText("蛋房不是医疗或紧急救援服务。").assertIsDisplayed()
        composeRule.onNodeWithTag("moment-frame-wisdom").assertExists()
    }

    private fun assertForbiddenActionsAreAbsent() {
        listOf("Next", "Favorite", "Share", "Settings", "换一个", "收藏", "分享", "设置")
            .forEach { label ->
                composeRule.onAllNodesWithText(label).assertCountEquals(0)
            }
    }

    private fun breathing() = BreathingItem(
        id = "breathing",
        enabled = true,
        validFrom = now,
        validUntil = null,
        tags = emptyList(),
        paletteId = "warm-paper-sage",
        inhaleSeconds = 4,
        exhaleSeconds = 6,
        inhaleText = "吸气",
        exhaleText = "呼气",
        supportText = "让这一轮呼吸自然完成。",
    )

    private fun reflection() = ReflectionItem(
        id = "reflection",
        enabled = true,
        validFrom = now,
        validUntil = null,
        tags = emptyList(),
        paletteId = "warm-paper-ink",
        conceptMark = "空",
        mainText = "念头会经过。",
        groundingText = "感受双脚。",
        source = null,
    )

    private fun wisdom() = ReflectionItem(
        id = "wisdom",
        enabled = true,
        validFrom = now,
        validUntil = null,
        tags = listOf("rumination"),
        paletteId = "warm-paper-ink",
        conceptMark = null,
        mainText = "不必让心停在一个结论里。",
        groundingText = "给眼前的念头留一点空隙。",
        source = Source(
            title = "《金刚般若波罗蜜经》",
            originalText = "應無所住，而生其心。",
            citation = "T08n0235_p0749c22–23",
            rights = "public_domain",
            modernNote = "不必把心固定在眼前的一个念头上。",
        ),
        template = MomentTemplate.WISDOM,
        method = ContentMethod.EASTERN_THOUGHT,
        visualAnchorId = "soft-ripple",
    )

    private companion object {
        val now: Instant = Instant.parse("2026-09-01T00:00:00Z")
    }
}
