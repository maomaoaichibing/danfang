package com.example.calmmoment.feature.moment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import com.example.calmmoment.R
import com.example.calmmoment.feature.help.HelpSheet
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
fun MomentFrame(
    itemId: String,
    paletteId: String,
    content: @Composable () -> Unit,
) {
    val palette = PaletteRegistry.require(paletteId)
    var showHelp by remember(itemId) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("moment-frame-$itemId"),
    ) {
        content()
        TextButton(
            onClick = { showHelp = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .testTag("help-action")
                .semantics { traversalIndex = 20f },
        ) {
            Text(
                text = stringResource(R.string.help_action),
                color = palette.secondaryText.copy(alpha = 0.82f),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    if (showHelp) {
        HelpSheet(onDismiss = { showHelp = false })
    }
}
