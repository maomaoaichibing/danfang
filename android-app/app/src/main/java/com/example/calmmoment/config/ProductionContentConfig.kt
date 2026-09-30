package com.example.calmmoment.config

import com.example.calmmoment.BuildConfig
import com.example.calmmoment.RemoteContentConfig
import java.net.URI

object ProductionContentConfig {
    fun parse(
        manifestUrl: String,
        contentHosts: Set<String>,
        mediaHosts: Set<String>,
    ): RemoteContentConfig {
        val normalizedContentHosts = normalizeHosts(contentHosts, "content hosts")
        val normalizedMediaHosts = normalizeHosts(mediaHosts, "media hosts")
        val manifest = runCatching { URI(manifestUrl.trim()) }
            .getOrElse { throw IllegalArgumentException("manifest URL is invalid", it) }
        require(manifest.scheme == "https" && !manifest.host.isNullOrBlank()) {
            "manifest URL must use HTTPS"
        }
        require(manifest.host.lowercase() in normalizedContentHosts) {
            "manifest host must be approved"
        }
        return RemoteContentConfig(
            manifestUrl = manifest.toString(),
            contentHosts = normalizedContentHosts,
            mediaHosts = normalizedMediaHosts,
        )
    }

    fun fromBuildConfig(): RemoteContentConfig = parse(
        manifestUrl = BuildConfig.DANFANG_CONTENT_MANIFEST_URL,
        contentHosts = parseHostList(BuildConfig.DANFANG_CONTENT_HOSTS),
        mediaHosts = parseHostList(BuildConfig.DANFANG_MEDIA_HOSTS),
    )

    private fun parseHostList(value: String): Set<String> =
        value.split(',').map(String::trim).filter(String::isNotEmpty).toSet()

    private fun normalizeHosts(hosts: Set<String>, label: String): Set<String> {
        require(hosts.isNotEmpty()) { "$label must not be empty" }
        return hosts.mapTo(linkedSetOf()) { rawHost ->
            val host = rawHost.trim().lowercase()
            require(host.isNotEmpty() && URI("https://$host").host == host) {
                "$label contains an invalid host"
            }
            host
        }
    }
}
