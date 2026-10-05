package com.example.calmmoment.feature.breathing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.feature.moment.VisualAnchor
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
fun BreathingMoment(
    item: BreathingItem,
    reduceMotion: Boolean,
    isActive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val palette = PaletteRegistry.require(item.paletteId)
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var elapsedMillis by remember(item.id) { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(item.id, isResumed, isActive) {
        if (!isResumed || !isActive) return@LaunchedEffect
        var previousFrame = withFrameMillis { it }
        while (true) {
            val frame = withFrameMillis { it }
            elapsedMillis += (frame - previousFrame).coerceAtLeast(0L)
            previousFrame = frame
        }
    }

    val phase = BreathingPhaseController.phaseAt(
        elapsedMillis = elapsedMillis,
        inhaleSeconds = item.inhaleSeconds,
        exhaleSeconds = item.exhaleSeconds,
        holdSeconds = item.holdSeconds,
    )
    val scale = BreathingPhaseController.renderScaleAt(
        elapsedMillis = elapsedMillis,
        inhaleSeconds = item.inhaleSeconds,
        exhaleSeconds = item.exhaleSeconds,
        holdSeconds = item.holdSeconds,
        isActive = isActive,
    )
    val phaseText = when (phase) {
        BreathingPhase.INHALE -> "吸气"
        BreathingPhase.HOLD -> "屏息"
        BreathingPhase.EXHALE -> "呼气"
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("breathing-practice")
            .semantics { contentDescription = "呼吸练习" },
        contentAlignment = Alignment.Center,
    ) {
        val compact = maxHeight < 500.dp
        val extraCompact = maxHeight < 360.dp
        val circleContainerSize = when {
            extraCompact -> 118.dp
            compact -> 150.dp
            else -> 210.dp
        }
        val circleSize = when {
            extraCompact -> 108.dp
            compact -> 136.dp
            else -> 190.dp
        }
        val verticalPadding = if (compact) 12.dp else 40.dp
        val circleGap = if (compact) 14.dp else 30.dp
        val supportGap = if (compact) 6.dp else 14.dp
        val phaseStyle = if (compact) {
            MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp)
        } else {
            MaterialTheme.typography.displaySmall
        }
        val supportStyle = if (compact) {
            MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp)
        } else {
            MaterialTheme.typography.bodyMedium
        }
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = verticalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = item.mainText,
                color = palette.primaryText,
                style = supportStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("breathing-main"),
            )
            Spacer(Modifier.height(if (compact) 8.dp else 18.dp))
            Box(
                modifier = Modifier
                    .size(circleContainerSize)
                    .testTag("breathing-circle"),
                contentAlignment = Alignment.Center,
            ) {
                VisualAnchor(
                    anchorId = item.visualAnchorId,
                    reduceMotion = reduceMotion,
                    modifier = Modifier
                        .size(circleSize)
                        .then(
                            if (reduceMotion) {
                                Modifier.testTag("breathing-circle-static")
                            } else {
                                Modifier
                                    .graphicsLayer(scaleX = scale, scaleY = scale)
                                    .testTag(
                                        if (isActive) {
                                            "breathing-circle-animated"
                                        } else {
                                            "breathing-circle-inactive"
                                        },
                                    )
                            },
                        ),
                )
            }
            Spacer(Modifier.height(circleGap))
            Text(
                text = phaseText,
                color = palette.primaryText,
                style = phaseStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("breathing-phase"),
            )
            Spacer(Modifier.height(supportGap))
            Text(
                text = item.instructionText,
                color = palette.secondaryText,
                style = supportStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("breathing-instruction"),
            )
            Spacer(Modifier.height(supportGap))
            Text(
                text = item.supportText,
                color = palette.secondaryText,
                style = supportStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("breathing-support"),
            )
        }
    }
}
