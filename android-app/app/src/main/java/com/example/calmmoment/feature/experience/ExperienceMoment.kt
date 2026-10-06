package com.example.calmmoment.feature.experience

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.calmmoment.core.model.CausalLoopExperience
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.HapticGroundExperience
import com.example.calmmoment.core.model.PhenomenologyProbeExperience
import com.example.calmmoment.core.model.ProgressiveTextExperience
import com.example.calmmoment.core.model.QuietFieldExperience

@Composable
fun ExperienceMoment(
    item: ExperienceItem,
    reduceMotion: Boolean,
    isActive: Boolean,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var lifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    var elapsedMillis by remember(item.id) { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            lifecycleStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val experienceActive = isActive && lifecycleStarted
    val timelineActive = experienceActive && !reduceMotion
    LaunchedEffect(item.id, timelineActive) {
        if (!timelineActive) return@LaunchedEffect
        var previousFrame = withFrameMillis { it }
        while (true) {
            val frame = withFrameMillis { it }
            elapsedMillis += (frame - previousFrame).coerceAtLeast(0L)
            previousFrame = frame
        }
    }

    when (val experience = item.experience) {
        is ProgressiveTextExperience -> ProgressiveTextExperienceView(
            item = item,
            experience = experience,
            elapsedMillis = elapsedMillis,
            revealAll = reduceMotion,
        )
        is CausalLoopExperience -> CausalLoopExperienceView(
            item = item,
            experience = experience,
            elapsedMillis = elapsedMillis,
            static = reduceMotion || !experienceActive,
        )
        is HapticGroundExperience -> HapticGroundExperienceView(
            item = item,
            experience = experience,
            experienceActive = experienceActive,
        )
        is QuietFieldExperience -> QuietFieldExperienceView(
            item = item,
            experience = experience,
            elapsedMillis = elapsedMillis,
            static = reduceMotion || !experienceActive,
        )
        is PhenomenologyProbeExperience -> PhenomenologyProbeExperienceView(
            item = item,
            experience = experience,
            elapsedMillis = elapsedMillis,
            revealAll = reduceMotion,
        )
    }
}
