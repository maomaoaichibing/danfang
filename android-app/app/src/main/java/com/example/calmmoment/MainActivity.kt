package com.example.calmmoment

import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.calmmoment.feature.moment.MomentScreen
import com.example.calmmoment.feature.moment.MomentViewModel
import com.example.calmmoment.ui.theme.CalmMomentTheme

class MainActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.create(applicationContext) }
    private val viewModel by viewModels<MomentViewModel> { graph.momentViewModelFactory }
    private var hasEnteredForeground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { finish() }
        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val reduceMotion = remember { animationsAreDisabled() }
            CalmMomentTheme {
                MomentScreen(state = state, reduceMotion = reduceMotion)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasEnteredForeground) {
            viewModel.open()
        } else {
            hasEnteredForeground = true
        }
    }

    override fun onStop() {
        viewModel.onBackgrounded()
        super.onStop()
    }

    private fun animationsAreDisabled(): Boolean =
        Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
}
