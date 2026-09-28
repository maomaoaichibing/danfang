package com.example.calmmoment.feature.wisdom

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.Source
import com.example.calmmoment.feature.reflection.GuidedTextMoment

@Composable
fun WisdomMoment(
    item: GuidedItem,
    modifier: Modifier = Modifier,
) {
    GuidedTextMoment(
        item = item,
        sourceForAction = item.source?.takeIf(::isCompleteSource),
        modifier = modifier,
    )
}

private fun isCompleteSource(source: Source): Boolean =
    listOf(source.title, source.originalText, source.citation, source.rights).all(String::isNotBlank)
