package com.example.calmmoment.domain.selection

import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.model.MomentTemplate

interface ContentSelector {
    fun select(
        pack: ContentPack,
        supportedTemplates: Set<MomentTemplate>,
        previousItemId: String?,
    ): ContentItem
}

interface RandomSource {
    fun nextDouble(): Double
    fun nextInt(bound: Int): Int
}
