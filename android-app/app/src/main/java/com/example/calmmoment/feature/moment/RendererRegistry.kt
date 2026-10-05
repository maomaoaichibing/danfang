package com.example.calmmoment.feature.moment

import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.MediaItem
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.MomentTemplate
import com.example.calmmoment.core.model.UnsupportedItem

enum class RendererKind {
    BREATH_ORB,
    SENSORY_FOCUS,
    BODY_RELEASE,
    REFLECTION,
    WISDOM,
    VIDEO,
    AUDIO,
    EXPERIENCE,
    UNSUPPORTED,
}

object RendererRegistry {
    fun rendererFor(item: ContentItem): RendererKind = when (item) {
        is BreathingItem -> if (item.template == MomentTemplate.BREATH_ORB) {
            RendererKind.BREATH_ORB
        } else {
            RendererKind.UNSUPPORTED
        }
        is GuidedItem -> when (item.template) {
            MomentTemplate.SENSORY_FOCUS -> RendererKind.SENSORY_FOCUS
            MomentTemplate.BODY_RELEASE -> RendererKind.BODY_RELEASE
            MomentTemplate.REFLECTION -> RendererKind.REFLECTION
            MomentTemplate.WISDOM -> RendererKind.WISDOM
            MomentTemplate.BREATH_ORB -> RendererKind.UNSUPPORTED
            MomentTemplate.VIDEO_PLAYER,
            MomentTemplate.AUDIO_PLAYER,
            MomentTemplate.GUIDED_EXPERIENCE,
            -> RendererKind.UNSUPPORTED
        }
        is MediaItem -> when {
            item.template == MomentTemplate.VIDEO_PLAYER && item.format == ContentFormat.VIDEO -> RendererKind.VIDEO
            item.template == MomentTemplate.AUDIO_PLAYER && item.format == ContentFormat.AUDIO -> RendererKind.AUDIO
            else -> RendererKind.UNSUPPORTED
        }
        is ExperienceItem -> if (item.template == MomentTemplate.GUIDED_EXPERIENCE) {
            RendererKind.EXPERIENCE
        } else {
            RendererKind.UNSUPPORTED
        }
        is UnsupportedItem -> RendererKind.UNSUPPORTED
    }
}
