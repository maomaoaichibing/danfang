package com.example.calmmoment.feature.reflection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.core.model.Source
import com.example.calmmoment.ui.theme.CalmPalette
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
fun ReflectionMoment(
    item: ReflectionItem,
    modifier: Modifier = Modifier,
) {
    GuidedTextMoment(
        item = item,
        sourceForAction = null,
        modifier = modifier,
    )
}

@Composable
internal fun GuidedTextMoment(
    item: GuidedItem,
    sourceForAction: Source?,
    modifier: Modifier = Modifier,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    var showSource by remember(item.id) { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("moment-main"),
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxHeight < 540.dp || maxWidth < 360.dp
        val extraCompact = maxHeight < 380.dp
        val horizontalPadding = if (compact) 20.dp else 34.dp
        val verticalPadding = if (compact) 12.dp else 40.dp
        val markGap = if (compact) 12.dp else 28.dp
        val instructionGap = if (compact) 14.dp else 34.dp
        val sourceGap = if (compact) 8.dp else 22.dp
        val mainStyle = when {
            extraCompact -> MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp)
            compact -> MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp)
            else -> MaterialTheme.typography.displaySmall
        }
        val markStyle = if (compact) {
            MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 24.sp)
        } else {
            MaterialTheme.typography.titleLarge
        }
        val instructionStyle = if (compact) {
            MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp)
        } else {
            MaterialTheme.typography.bodyMedium
        }
        Column(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            item.conceptMark?.takeIf(String::isNotBlank)?.let { mark ->
                Text(
                    text = mark,
                    color = palette.accent.copy(alpha = 0.72f),
                    style = markStyle,
                    modifier = Modifier
                        .testTag("concept-mark")
                        .semantics { traversalIndex = 0f },
                )
                Spacer(Modifier.height(markGap))
            }
            Text(
                text = item.mainText,
                color = palette.primaryText,
                style = mainStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .testTag("main-text")
                    .semantics { traversalIndex = 1f },
            )
            Spacer(Modifier.height(instructionGap))
            Text(
                text = item.instructionText,
                color = palette.secondaryText,
                style = instructionStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .testTag("grounding-text")
                    .semantics { traversalIndex = 2f },
            )
            if (sourceForAction != null) {
                Spacer(Modifier.height(sourceGap))
                TextButton(
                    onClick = { showSource = true },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("source-action")
                        .semantics { traversalIndex = 3f },
                ) {
                    Text(
                        text = "查看原文",
                        color = sourceActionColor(palette),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }

    if (showSource && sourceForAction != null) {
        OriginalTextSheet(source = sourceForAction, onDismiss = { showSource = false })
    }
}

fun sourceActionColor(palette: CalmPalette): Color =
    palette.primaryText.copy(alpha = 0.80f)
