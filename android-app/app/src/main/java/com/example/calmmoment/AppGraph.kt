package com.example.calmmoment

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.calmmoment.data.content.BundledContentSource
import com.example.calmmoment.data.content.CachedPackStore
import com.example.calmmoment.data.content.ContentRepository
import com.example.calmmoment.data.content.ContentUpdater
import com.example.calmmoment.data.content.ManifestClient
import com.example.calmmoment.data.session.DataStoreSessionStore
import com.example.calmmoment.data.daily.DataStoreDailyPoolStore
import com.example.calmmoment.domain.selection.RandomSelector
import com.example.calmmoment.feature.moment.MomentCoordinator
import com.example.calmmoment.feature.moment.MomentViewModel
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

private val Context.momentSessionDataStore by preferencesDataStore(name = "moment_session")

data class RemoteContentConfig(
    val manifestUrl: String,
    val allowedHosts: Set<String>,
    val allowCleartextForTests: Boolean = false,
) {
    companion object {
        val ProductionPlaceholder = RemoteContentConfig(
            manifestUrl = "https://content.calmmoment.invalid/manifest.v1.json",
            allowedHosts = setOf("content.calmmoment.invalid"),
        )
    }
}

class AppGraph private constructor(
    val momentViewModelFactory: ViewModelProvider.Factory,
) {
    companion object {
        fun create(
            context: Context,
            remoteContent: RemoteContentConfig = RemoteContentConfig.ProductionPlaceholder,
        ): AppGraph {
            val applicationContext = context.applicationContext
            val bundled = BundledContentSource.fromAssets(applicationContext.assets)
            val cache = CachedPackStore(applicationContext.filesDir.toPath().resolve("content"))
            val repository = ContentRepository(cache, bundled, BuildConfig.VERSION_CODE)
            val client = OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
            val manifestClient = ManifestClient(
                client = client,
                manifestUrl = remoteContent.manifestUrl,
                allowedHosts = remoteContent.allowedHosts,
                allowCleartextForTests = remoteContent.allowCleartextForTests,
            )
            val updater = ContentUpdater(manifestClient, cache, BuildConfig.VERSION_CODE)
            val coordinator = MomentCoordinator(
                repository = repository,
                emergencyBundledSource = bundled,
                sessionStore = DataStoreSessionStore(applicationContext.momentSessionDataStore),
                selector = RandomSelector(),
                updater = updater,
                dailyPoolStore = DataStoreDailyPoolStore(applicationContext.momentSessionDataStore),
            )
            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(MomentViewModel::class.java))
                    return MomentViewModel(coordinator) as T
                }
            }
            return AppGraph(factory)
        }
    }
}
