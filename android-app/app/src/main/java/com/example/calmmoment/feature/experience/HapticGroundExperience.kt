package com.example.calmmoment.feature.experience

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.HapticGroundExperience
import com.example.calmmoment.ui.theme.PaletteRegistry
import kotlinx.coroutines.delay

private val pulseOffsetsMillis = listOf(0L, 800L, 1_600L, 3_000L)

@Composable
internal fun HapticGroundExperienceView(
    item: ExperienceItem,
    experience: HapticGroundExperience,
    experienceActive: Boolean,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    val feedback = LocalHapticFeedback.current
    var playing by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(experienceActive) {
        if (!experienceActive) playing = false
    }
    LaunchedEffect(item.id, experienceActive, playing) {
        if (!experienceActive || !playing) return@LaunchedEffect
        var previous = 0L
        pulseOffsetsMillis.forEach { offset ->
            delay(offset - previous)
            if (!playing || !experienceActive) return@LaunchedEffect
            feedback.performHapticFeedback(HapticFeedbackType.LongPress)
            previous = offset
        }
        playing = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("experience-haptic-ground")
            .semantics(mergeDescendants = true) {
                contentDescription = "身体支点 触觉会以缓慢节奏提示身体支点"
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier
                .size(84.dp)
                .background(palette.circle.copy(alpha = if (playing) 0.78f else 0.48f), CircleShape)
                .testTag("haptic-visual-fallback"),
        )
        OutlinedButton(
            onClick = { playing = !playing },
            enabled = experienceActive,
        ) {
            Text(if (playing) "停止" else "播放")
        }
        Text(
            text = "触觉会以缓慢节奏提示身体支点。",
            color = palette.secondaryText,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}
