package com.example.calmmoment.feature.body

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.feature.grounding.GuidedVisualMoment

@Composable
fun BodyReleaseMoment(
    item: GuidedItem,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    GuidedVisualMoment(
        item = item,
        reduceMotion = reduceMotion,
        momentTag = "body-release-moment",
        mainTag = "body-main",
        instructionTag = "body-instruction",
        modifier = modifier,
    )
}
