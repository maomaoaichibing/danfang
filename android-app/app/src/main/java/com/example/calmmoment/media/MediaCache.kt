package com.example.calmmoment.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.example.calmmoment.core.model.MediaAsset
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object MediaCacheKey {
    fun forAsset(asset: MediaAsset): String = sha256("${asset.sha256}|${asset.mediaUrl}")

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

interface MediaCacheStore {
    fun isComplete(key: String, byteSize: Long): Boolean
    fun read(key: String, byteSize: Long): InputStream
    fun remove(key: String)
}

enum class IntegrityStatus { INCOMPLETE, VALID, CORRUPT }

class MediaIntegrityVerifier(private val store: MediaCacheStore) {
    fun verify(asset: MediaAsset): IntegrityStatus {
        val key = MediaCacheKey.forAsset(asset)
        if (!store.isComplete(key, asset.byteSize)) return IntegrityStatus.INCOMPLETE
        val digest = runCatching {
            store.read(key, asset.byteSize).use { input ->
                val hasher = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    hasher.update(buffer, 0, count)
                }
                hasher.digest().joinToString("") { "%02x".format(it) }
            }
        }.getOrNull() ?: return IntegrityStatus.CORRUPT
        return if (digest == asset.sha256) IntegrityStatus.VALID else IntegrityStatus.CORRUPT
    }

    fun evict(asset: MediaAsset) = store.remove(MediaCacheKey.forAsset(asset))
}

@UnstableApi
class Media3CacheStore(
    private val cache: Cache,
) : MediaCacheStore {
    override fun isComplete(key: String, byteSize: Long): Boolean =
        byteSize >= 0 && cache.getCachedLength(key, 0, byteSize) == byteSize

    override fun read(key: String, byteSize: Long): InputStream {
        val source = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(null)
            .createDataSource()
        val spec = DataSpec.Builder()
            .setUri(Uri.parse("https://cache.danfang.invalid/$key"))
            .setKey(key)
            .setLength(byteSize)
            .build()
        return DataSourceInputStream(source, spec).also { it.open() }
    }

    override fun remove(key: String) {
        cache.removeResource(key)
    }
}

@UnstableApi
object ProcessMediaCache {
    const val MAX_BYTES: Long = 512L * 1024L * 1024L
    private var instance: SimpleCache? = null
    private var directory: File? = null

    @Synchronized
    fun get(context: Context): SimpleCache {
        val target = File(context.cacheDir, "media-v1").canonicalFile
        val current = instance
        if (current != null) {
            check(directory == target) { "process media cache already opened at another directory" }
            return current
        }
        return SimpleCache(
            target,
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext),
        ).also {
            instance = it
            directory = target
        }
    }
}
