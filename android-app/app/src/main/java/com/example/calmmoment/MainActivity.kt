package com.example.calmmoment

import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.feature.moment.ContentReviewScreen
import com.example.calmmoment.feature.moment.MomentScreen
import com.example.calmmoment.feature.moment.MomentViewModel
import com.example.calmmoment.ui.theme.CalmMomentTheme

class MainActivity : ComponentActivity() {
    private val graph by lazy { AppGraph.create(applicationContext) }
    private val viewModel by viewModels<MomentViewModel> { graph.momentViewModelFactory }
    private val animationScaleState by lazy { AnimationScaleState(::animationScale) }
    private val debugReviewItems by lazy {
        runCatching {
            assets.open("initial-pack.v2.json").use { stream ->
                ContentDecoder.decodePack(stream.readBytes()).items.sortedWith(
                    compareBy<ContentItem>(
                        { REVIEW_THEME_ORDER[it.id.substringBeforeLast("-")] ?: Int.MAX_VALUE },
                        { it.id },
                    ),
                )
            }
        }.onFailure { error ->
            Log.e("ContentReview", "Unable to load bundled review content", error)
        }.getOrDefault(emptyList())
    }
    private var hasEnteredForeground = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this) { finish() }
        setContent {
            CalmMomentTheme {
                if (BuildConfig.DEBUG) {
                    ContentReviewScreen(
                        items = debugReviewItems,
                        reduceMotion = animationScaleState.reduceMotion,
                    )
                } else {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    MomentScreen(
                        state = state,
                        reduceMotion = animationScaleState.reduceMotion,
                        mediaController = graph.mediaPlaybackController,
                        onPageChanged = viewModel::onPageChanged,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        animationScaleState.refresh()
    }

    override fun onStart() {
        super.onStart()
        if (BuildConfig.DEBUG) return
        if (hasEnteredForeground) {
            viewModel.open()
        } else {
            hasEnteredForeground = true
        }
    }

    override fun onStop() {
        if (!BuildConfig.DEBUG) {
            viewModel.onAppBackgrounded()
        }
        super.onStop()
    }

    private fun animationScale(): Float =
        Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
}

private val REVIEW_THEME_ORDER = mapOf(
    "impermanence" to 0,
    "conditions" to 1,
    "nonself" to 2,
    "grasping" to 3,
    "emptiness" to 4,
    "epistemic" to 5,
    "compassion" to 6,
    "breathing" to 7,
)

class AnimationScaleState(
    private val readScale: () -> Float,
) {
    var reduceMotion by mutableStateOf(readScale() == 0f)
        private set

    fun refresh() {
        reduceMotion = readScale() == 0f
    }
}
