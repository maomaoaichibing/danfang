package com.example.calmmoment

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchModePolicyTest {
    @Test
    fun `debug launch defaults to the formal daily pool`() {
        assertFalse(
            LaunchModePolicy.showAllContentReview(
                isDebugBuild = true,
                reviewAllContentRequested = false,
                hasLocalContentConfig = false,
            ),
        )
    }

    @Test
    fun `all content review requires an explicit debug request`() {
        assertTrue(
            LaunchModePolicy.showAllContentReview(
                isDebugBuild = true,
                reviewAllContentRequested = true,
                hasLocalContentConfig = false,
            ),
        )
        assertFalse(
            LaunchModePolicy.showAllContentReview(
                isDebugBuild = false,
                reviewAllContentRequested = true,
                hasLocalContentConfig = false,
            ),
        )
        assertFalse(
            LaunchModePolicy.showAllContentReview(
                isDebugBuild = true,
                reviewAllContentRequested = true,
                hasLocalContentConfig = true,
            ),
        )
    }
}
