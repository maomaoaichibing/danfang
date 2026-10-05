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
import com.example.calmmoment.config.ProductionContentConfig
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentItem
import com.example.calmmoment.feature.moment.ContentReviewScreen
import com.example.calmmoment.feature.moment.MomentScreen
import com.example.calmmoment.feature.moment.MomentViewModel
import com.example.calmmoment.ui.theme.CalmMomentTheme
import java.net.URI

class MainActivity : ComponentActivity() {
    private val localContentConfig by lazy {
        intent.getStringExtra("localContentBaseUrl")?.trim()?.trimEnd('/')?.takeIf(String::isNotEmpty)?.let { base ->
            runCatching {
                val host = requireNotNull(URI(base).host)
                RemoteContentConfig(
                    manifestUrl = "$base/v1/manifest.json",
                    contentHosts = setOf(host),
                    mediaHosts = setOf(host),
                    allowCleartextForTests = true,
                )
            }.onFailure { Log.e("LocalContent", "Invalid localContentBaseUrl", it) }.getOrNull()
        }
    }
    private val debugReviewAssetName by lazy {
        LaunchModePolicy.reviewAssetName(
            isDebugBuild = BuildConfig.DEBUG,
            reviewAllContentRequested = intent.getBooleanExtra("reviewAllContent", false),
            hasLocalContentConfig = localContentConfig != null,
            contentV2PilotRequested = intent.getBooleanExtra("reviewContentV2Pilot", false),
            defaultReviewAssetName = BuildConfig.DANFANG_DEFAULT_REVIEW_ASSET,
        )
    }
    private val showDebugReview by lazy { debugReviewAssetName != null }
    private val graph by lazy {
        AppGraph.get(
            applicationContext,
            localContentConfig ?: ProductionContentConfig.fromBuildConfig(),
        )
    }
    private val viewModel by viewModels<MomentViewModel> { graph.momentViewModelFactory }
    private val animationScaleState by lazy { AnimationScaleState(::animationScale) }
    private val debugReviewItems by lazy {
        runCatching {
            assets.open(requireNotNull(debugReviewAssetName)).use { stream ->
                ContentDecoder.decodePack(stream.readBytes()).items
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
                if (showDebugReview) {
                    ContentReviewScreen(
                        items = debugReviewItems,
                        reduceMotion = animationScaleState.reduceMotion,
                        mediaController = graph.mediaPlaybackController,
                    )
                } else {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    MomentScreen(
                        state = state,
                        reduceMotion = animationScaleState.reduceMotion,
                        mediaController = graph.mediaPlaybackController,
                        onPageChanged = viewModel::onPageChanged,
                        onRoundExhausted = viewModel::onRoundExhausted,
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
        if (showDebugReview) return
        if (hasEnteredForeground) {
            viewModel.open()
        } else {
            hasEnteredForeground = true
        }
    }

    override fun onStop() {
        if (showDebugReview) {
            graph.mediaPlaybackController.detach()
        } else {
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

class AnimationScaleState(
    private val readScale: () -> Float,
) {
    var reduceMotion by mutableStateOf(readScale() == 0f)
        private set

    fun refresh() {
        reduceMotion = readScale() == 0f
    }
}
