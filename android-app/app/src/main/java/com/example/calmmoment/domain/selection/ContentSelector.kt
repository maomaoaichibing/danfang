package com.example.calmmoment.domain.selection

import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ContentPack

interface ContentSelector {
    fun select(
        pack: ContentPack,
        supportedTypes: Set<String>,
        previousItemId: String?,
    ): ContentItem
}

interface RandomSource {
    fun nextDouble(): Double
    fun nextInt(bound: Int): Int
}
