package com.example.calmmoment

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.common.util.UnstableApi
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.calmmoment.config.ProductionContentConfig
import com.example.calmmoment.data.content.BundledContentSource
import com.example.calmmoment.data.content.CachedPackStore
import com.example.calmmoment.data.content.ContentRepository
import com.example.calmmoment.data.content.ContentUpdater
import com.example.calmmoment.data.content.ManifestClient
import com.example.calmmoment.data.session.DataStoreSessionStore
import com.example.calmmoment.data.daily.DataStoreDailyPoolStore
import com.example.calmmoment.domain.daily.DailyPoolOpenPolicy
import com.example.calmmoment.domain.selection.RandomSelector
import com.example.calmmoment.feature.moment.MomentCoordinator
import com.example.calmmoment.feature.moment.MomentViewModel
import com.example.calmmoment.media.ExoMediaPlaybackController
import com.example.calmmoment.media.MediaPlaybackController
import java.util.concurrent.TimeUnit
import java.util.UUID
import okhttp3.OkHttpClient

private val Context.momentSessionDataStore by preferencesDataStore(name = "moment_session")

data class RemoteContentConfig(
    val manifestUrl: String,
    val contentHosts: Set<String>,
    val mediaHosts: Set<String>,
    val allowCleartextForTests: Boolean = false,
)

class AppGraph private constructor(
    val momentViewModelFactory: ViewModelProvider.Factory,
    val mediaPlaybackController: MediaPlaybackController,
) {
    companion object {
        @Volatile private var instance: AppGraph? = null

        @androidx.annotation.OptIn(markerClass = [UnstableApi::class])
        fun get(
            context: Context,
            remoteContent: RemoteContentConfig = ProductionContentConfig.fromBuildConfig(),
        ): AppGraph = instance ?: synchronized(this) {
            instance ?: create(context, remoteContent).also { instance = it }
        }

        @androidx.annotation.OptIn(markerClass = [UnstableApi::class])
        private fun create(context: Context, remoteContent: RemoteContentConfig): AppGraph {
            val applicationContext = context.applicationContext
            val debugCleartextHosts = if (remoteContent.allowCleartextForTests) remoteContent.mediaHosts else emptySet()
            val bundled = BundledContentSource.fromAssets(applicationContext.assets)
            val cache = CachedPackStore(applicationContext.filesDir.toPath().resolve("content"))
            val repository = ContentRepository(
                cache,
                bundled,
                BuildConfig.VERSION_CODE,
                debugCleartextHosts,
                remoteContent.mediaHosts,
            )
            val client = OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
            val manifestClient = ManifestClient(
                client = client,
                manifestUrl = remoteContent.manifestUrl,
                allowedHosts = remoteContent.contentHosts,
                allowCleartextForTests = remoteContent.allowCleartextForTests,
            )
            val updater = ContentUpdater(
                manifestClient,
                cache,
                BuildConfig.VERSION_CODE,
                debugCleartextHosts,
                remoteContent.mediaHosts,
            )
            val connectivity = applicationContext.getSystemService(ConnectivityManager::class.java)
            val mediaController = ExoMediaPlaybackController.create(applicationContext, client) {
                val network = connectivity.activeNetwork ?: return@create false
                connectivity.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
            val coordinator = MomentCoordinator(
                repository = repository,
                emergencyBundledSource = bundled,
                sessionStore = DataStoreSessionStore(applicationContext.momentSessionDataStore),
                selector = RandomSelector(),
                updater = updater,
                dailyPoolStore = DataStoreDailyPoolStore(applicationContext.momentSessionDataStore),
                dailyPoolOpenPolicy = if (
                    BuildConfig.DEBUG && remoteContent.allowCleartextForTests
                ) {
                    DailyPoolOpenPolicy.debug(UUID.randomUUID().toString())
                } else {
                    DailyPoolOpenPolicy.Release
                },
            )
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(MomentViewModel::class.java))
                    return MomentViewModel(coordinator, mediaController = mediaController) as T
                }
            }
            return AppGraph(factory, mediaController)
        }
    }
}
