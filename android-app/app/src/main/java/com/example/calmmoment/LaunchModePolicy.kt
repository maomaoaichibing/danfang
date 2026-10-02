package com.example.calmmoment

object LaunchModePolicy {
    fun showAllContentReview(
        isDebugBuild: Boolean,
        reviewAllContentRequested: Boolean,
        hasLocalContentConfig: Boolean,
    ): Boolean = isDebugBuild && reviewAllContentRequested && !hasLocalContentConfig
}
