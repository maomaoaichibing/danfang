package com.example.calmmoment

import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.VectorDrawable
import android.os.Build
import android.view.ContextThemeWrapper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandingTest {
    @Test
    fun launcherProvidesAdaptiveRoundAndThemedIcons() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packageManager = context.packageManager
        val applicationInfo = packageManager.getApplicationInfo(context.packageName, 0)
        val roundIconResource = context.resources.getIdentifier(
            "ic_launcher_round",
            "mipmap",
            context.packageName,
        )

        assertNotEquals("launcher icon must be declared", 0, applicationInfo.icon)
        assertNotEquals("round launcher icon resource must exist", 0, roundIconResource)

        // Some OEM package managers rasterize or wrap the launcher-facing drawable.
        // Resolve the declared resource directly so this test verifies our APK, not launcher rendering.
        val launcherIcon = context.getDrawable(applicationInfo.icon)
        val roundIcon = context.getDrawable(roundIconResource)
        assertTrue("launcher icon must be adaptive", launcherIcon is AdaptiveIconDrawable)
        assertTrue("round launcher icon must be adaptive", roundIcon is AdaptiveIconDrawable)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            assertNotNull(
                "Android 13 themed icons need a monochrome layer",
                (launcherIcon as AdaptiveIconDrawable).monochrome,
            )
        }
    }

    @Test
    fun splashUsesDedicatedTransparentMarkOnWarmBackground() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val applicationInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        val themedContext = ContextThemeWrapper(context, R.style.Theme_CalmMoment)
        val attributes = themedContext.obtainStyledAttributes(
            intArrayOf(
                android.R.attr.windowSplashScreenAnimatedIcon,
                android.R.attr.windowSplashScreenIconBackgroundColor,
            ),
        )

        val splashIconResource = attributes.getResourceId(0, 0)
        val splashIconBackground = attributes.getColor(1, Color.TRANSPARENT)
        attributes.recycle()

        assertNotEquals("splash must declare a dedicated mark", 0, splashIconResource)
        assertNotEquals(
            "splash must not reuse the adaptive launcher icon",
            applicationInfo.icon,
            splashIconResource,
        )
        assertTrue(
            "splash mark must be a transparent vector",
            context.getDrawable(splashIconResource) is VectorDrawable,
        )
        assertEquals(
            "splash icon surround must blend into the app background",
            context.getColor(R.color.warm_paper),
            splashIconBackground,
        )
    }
}
