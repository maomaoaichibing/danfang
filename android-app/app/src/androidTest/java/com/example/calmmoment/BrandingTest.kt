package com.example.calmmoment

import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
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

        val launcherIcon = packageManager.getApplicationIcon(applicationInfo)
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
}
