package com.example.calmmoment.feature.reflection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.calmmoment.core.model.ReflectionItem
import com.example.calmmoment.ui.theme.PaletteRegistry
import androidx.compose.ui.platform.testTag

@Composable
fun ReflectionMoment(
    item: ReflectionItem,
    modifier: Modifier = Modifier,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    var showSource by remember(item.id) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("moment-main"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 34.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            item.conceptMark?.takeIf(String::isNotBlank)?.let { mark ->
                Text(
                    text = mark,
                    color = palette.accent.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .testTag("concept-mark")
                        .semantics { traversalIndex = 0f },
                )
                Spacer(Modifier.height(28.dp))
            }
            Text(
                text = item.mainText,
                color = palette.primaryText,
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .testTag("main-text")
                    .semantics { traversalIndex = 1f },
            )
            Spacer(Modifier.height(34.dp))
            Text(
                text = item.groundingText,
                color = palette.secondaryText,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .testTag("grounding-text")
                    .semantics { traversalIndex = 2f },
            )
            if (item.source != null) {
                Spacer(Modifier.height(22.dp))
                TextButton(
                    onClick = { showSource = true },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("source-action")
                        .semantics { traversalIndex = 3f },
                ) {
                    Text(
                        text = "原文",
                        color = palette.accent.copy(alpha = 0.66f),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }

    if (showSource && item.source != null) {
        OriginalTextSheet(source = item.source, onDismiss = { showSource = false })
    }
}
