package com.example.calmmoment

object LaunchModePolicy {
    private const val FORMAL_REVIEW_ASSET = "initial-pack.v3.json"
    private const val CONTENT_V2_PILOT_ASSET = "content-v2-pilot.v3.json"

    fun showAllContentReview(
        isDebugBuild: Boolean,
        reviewAllContentRequested: Boolean,
        hasLocalContentConfig: Boolean,
    ): Boolean = reviewAssetName(
        isDebugBuild = isDebugBuild,
        reviewAllContentRequested = reviewAllContentRequested,
        hasLocalContentConfig = hasLocalContentConfig,
        contentV2PilotRequested = false,
    ) != null

    fun reviewAssetName(
        isDebugBuild: Boolean,
        reviewAllContentRequested: Boolean,
        hasLocalContentConfig: Boolean,
        contentV2PilotRequested: Boolean,
        defaultReviewAssetName: String = "",
    ): String? {
        if (!isDebugBuild || hasLocalContentConfig) return null
        if (defaultReviewAssetName.isNotBlank()) return defaultReviewAssetName
        if (!reviewAllContentRequested) return null
        return if (contentV2PilotRequested) CONTENT_V2_PILOT_ASSET else FORMAL_REVIEW_ASSET
    }
}
