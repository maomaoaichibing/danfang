package com.example.calmmoment

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `content v2 pilot selects only the debug pilot review asset`() {
        assertEquals(
            "content-v2-pilot.v3.json",
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = true,
                hasLocalContentConfig = false,
                contentV2PilotRequested = true,
            ),
        )
        assertEquals(
            "initial-pack.v3.json",
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = true,
                hasLocalContentConfig = false,
                contentV2PilotRequested = false,
            ),
        )
    }

    @Test
    fun `content v2 pilot cannot bypass release or local content isolation`() {
        assertNull(
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = false,
                reviewAllContentRequested = true,
                hasLocalContentConfig = false,
                contentV2PilotRequested = true,
            ),
        )
        assertNull(
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = true,
                hasLocalContentConfig = true,
                contentV2PilotRequested = true,
            ),
        )
        assertNull(
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = false,
                hasLocalContentConfig = false,
                contentV2PilotRequested = true,
            ),
        )
    }

    @Test
    fun `pilot review build defaults directly to the isolated pilot asset`() {
        assertEquals(
            "content-v2-pilot.v3.json",
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = false,
                hasLocalContentConfig = false,
                contentV2PilotRequested = false,
                defaultReviewAssetName = "content-v2-pilot.v3.json",
            ),
        )
    }

    @Test
    fun `pilot review default still cannot bypass release or local content isolation`() {
        assertNull(
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = false,
                reviewAllContentRequested = false,
                hasLocalContentConfig = false,
                contentV2PilotRequested = false,
                defaultReviewAssetName = "content-v2-pilot.v3.json",
            ),
        )
        assertNull(
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = false,
                hasLocalContentConfig = true,
                contentV2PilotRequested = false,
                defaultReviewAssetName = "content-v2-pilot.v3.json",
            ),
        )
    }

    @Test
    fun `generic review default selects the declared asset and still blocks local config`() {
        assertEquals(
            "high-cognition-experience.v4.json",
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = false,
                hasLocalContentConfig = false,
                contentV2PilotRequested = false,
                defaultReviewAssetName = "high-cognition-experience.v4.json",
            ),
        )
        assertNull(
            LaunchModePolicy.reviewAssetName(
                isDebugBuild = true,
                reviewAllContentRequested = true,
                hasLocalContentConfig = true,
                contentV2PilotRequested = true,
                defaultReviewAssetName = "high-cognition-experience.v4.json",
            ),
        )
    }
}
