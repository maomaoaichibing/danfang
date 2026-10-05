package com.example.calmmoment.feature.experience

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.CausalLoopExperience
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
internal fun CausalLoopExperienceView(
    item: ExperienceItem,
    experience: CausalLoopExperience,
    elapsedMillis: Long,
    static: Boolean,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    val faded = !static && elapsedMillis >= item.durationSeconds * 500L
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("experience-causal-loop"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp)
                .testTag(if (static) "causal-graph-static" else "causal-graph-active")
                .semantics(mergeDescendants = true) {
                    contentDescription = experience.nodes.joinToString(" ") { it.label }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        ) {
            experience.nodes.forEachIndexed { index, node ->
                Text(
                    text = node.label,
                    color = palette.primaryText,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                if (index < experience.nodes.lastIndex) {
                    Row(
                        modifier = Modifier.graphicsLayer {
                            alpha = if (faded && index == experience.fadeEdgeIndex) 0.18f else 0.52f
                        },
                    ) {
                        Text("↓", color = palette.accent, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}
