package com.example.calmmoment.feature.moment

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.UnsupportedItem

enum class RendererKind {
    BREATHING,
    REFLECTION,
    UNSUPPORTED,
}

object RendererRegistry {
    fun rendererFor(item: ContentItem): RendererKind = when (item) {
        is BreathingItem -> RendererKind.BREATHING
        is ReflectionItem -> RendererKind.REFLECTION
        is UnsupportedItem -> RendererKind.UNSUPPORTED
    }
}
