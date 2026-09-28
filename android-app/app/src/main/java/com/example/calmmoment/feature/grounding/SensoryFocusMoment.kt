package com.example.calmmoment.feature.grounding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.feature.moment.VisualAnchor
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
fun SensoryFocusMoment(
    item: GuidedItem,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    GuidedVisualMoment(
        item = item,
        reduceMotion = reduceMotion,
        momentTag = "sensory-focus-moment",
        mainTag = "sensory-main",
        instructionTag = "sensory-instruction",
        modifier = modifier,
    )
}

@Composable
internal fun GuidedVisualMoment(
    item: GuidedItem,
    reduceMotion: Boolean,
    momentTag: String,
    mainTag: String,
    instructionTag: String,
    modifier: Modifier = Modifier,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag(momentTag),
        contentAlignment = Alignment.Center,
    ) {
        val landscapeCompact = maxHeight <= 360.dp && maxWidth > maxHeight
        val anchorSize = if (landscapeCompact) 104.dp else 156.dp
        val mainStyle = if (landscapeCompact) {
            MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 27.sp)
        } else {
            MaterialTheme.typography.displaySmall
        }
        val instructionStyle = if (landscapeCompact) {
            MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 21.sp)
        } else {
            MaterialTheme.typography.bodyLarge
        }
        val copy: @Composable () -> Unit = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (landscapeCompact) 14.dp else 24.dp),
            ) {
                Text(
                    text = item.mainText,
                    color = palette.primaryText,
                    style = mainStyle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(mainTag),
                )
                Text(
                    text = item.instructionText,
                    color = palette.secondaryText,
                    style = instructionStyle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(instructionTag),
                )
            }
        }
        if (landscapeCompact) {
            Row(
                modifier = Modifier.padding(horizontal = 40.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                VisualAnchor(
                    anchorId = item.visualAnchorId,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.size(anchorSize),
                )
                Spacer(Modifier.width(36.dp))
                Box(Modifier.weight(1f)) { copy() }
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 30.dp, vertical = 44.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(30.dp),
            ) {
                VisualAnchor(
                    anchorId = item.visualAnchorId,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.size(anchorSize),
                )
                copy()
            }
        }
    }
}
