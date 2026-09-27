package com.example.calmmoment.feature.breathing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.ui.theme.PaletteRegistry

@Composable
fun BreathingMoment(
    item: BreathingItem,
    reduceMotion: Boolean,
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

    LaunchedEffect(item.id, isResumed) {
        if (!isResumed) return@LaunchedEffect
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
    )
    val phaseProgress = BreathingPhaseController.phaseProgressAt(
        elapsedMillis = elapsedMillis,
        inhaleSeconds = item.inhaleSeconds,
        exhaleSeconds = item.exhaleSeconds,
    )
    val scale = when (phase) {
        BreathingPhase.INHALE -> 0.68f + (0.32f * phaseProgress)
        BreathingPhase.EXHALE -> 1f - (0.32f * phaseProgress)
    }
    val phaseText = when (phase) {
        BreathingPhase.INHALE -> item.inhaleText
        BreathingPhase.EXHALE -> item.exhaleText
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("breathing-practice")
            .semantics { contentDescription = "呼吸练习" },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 34.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(210.dp)
                    .testTag("breathing-circle"),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .size(190.dp)
                        .then(
                            if (reduceMotion) {
                                Modifier.testTag("breathing-circle-static")
                            } else {
                                Modifier
                                    .graphicsLayer(scaleX = scale, scaleY = scale)
                                    .testTag("breathing-circle-animated")
                            },
                        ),
                ) {
                    drawCircle(color = palette.circle.copy(alpha = 0.72f))
                }
            }
            Spacer(Modifier.height(30.dp))
            Text(
                text = phaseText,
                color = palette.primaryText,
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("breathing-phase"),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = item.supportText,
                color = palette.secondaryText,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}
