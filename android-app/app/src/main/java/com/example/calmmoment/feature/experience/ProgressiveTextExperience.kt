package com.example.calmmoment.feature.experience

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.ProgressiveTextExperience
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
internal fun ProgressiveTextExperienceView(
    item: ExperienceItem,
    experience: ProgressiveTextExperience,
    elapsedMillis: Long,
    revealAll: Boolean,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    val timeline = rememberExperienceTimeline(item.id, experience.beats.map { it.atSeconds })
    val visible = experience.beats.take(timeline.visibleBeatCount(elapsedMillis, revealAll))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("experience-progressive-text"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 34.dp, vertical = 42.dp)
                .testTag("experience-reading-order")
                .semantics(mergeDescendants = true) {
                    contentDescription = visible.joinToString(" ") { it.text }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            visible.forEachIndexed { index, beat ->
                Text(
                    text = beat.text,
                    color = if (index == 0) palette.primaryText else palette.secondaryText,
                    style = if (index == 0) {
                        MaterialTheme.typography.headlineMedium.copy(fontSize = 28.sp, lineHeight = 40.sp)
                    } else {
                        MaterialTheme.typography.titleLarge.copy(lineHeight = 34.sp)
                    },
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun rememberExperienceTimeline(itemId: String, seconds: List<Int>): ExperienceTimeline =
    androidx.compose.runtime.remember(itemId, seconds) {
        ExperienceTimeline(itemId, seconds.map { it * 1_000L })
    }
