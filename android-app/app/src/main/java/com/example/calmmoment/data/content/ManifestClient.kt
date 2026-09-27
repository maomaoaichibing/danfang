package com.example.calmmoment.data.content

import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.Manifest
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

data class ManifestResponse(
    val manifest: Manifest,
    val raw: ByteArray,
)

class RemoteContentException(
    val code: String,
    cause: Throwable? = null,
) : IOException(code, cause)

class ManifestClient(
    client: OkHttpClient,
    private val manifestUrl: String,
    private val allowedHosts: Set<String>,
    private val allowCleartextForTests: Boolean = false,
    private val maximumResponseBytes: Int = MAXIMUM_RESPONSE_BYTES,
) {
    private val client = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun fetch(): ManifestResponse {
        val raw = fetchBytes(manifestUrl, "manifest")
        val manifest = ContentDecoder.decodeManifest(raw)
        validateManifest(manifest)
        validateEndpoint(manifest.packUrl)
        return ManifestResponse(manifest, raw)
    }

    fun fetchPack(url: String): ByteArray = fetchBytes(url, "pack")

    private fun fetchBytes(url: String, label: String): ByteArray {
        val endpoint = validateEndpoint(url)
        val request = Request.Builder().url(endpoint).header("Accept", "application/json").build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw RemoteContentException("${label}_http_${response.code}")
                }
                val body = response.body ?: throw RemoteContentException("${label}_empty_body")
                if (body.contentLength() > maximumResponseBytes) {
                    throw RemoteContentException("response_too_large")
                }
                val output = ByteArrayOutputStream()
                body.byteStream().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > maximumResponseBytes) {
                            throw RemoteContentException("response_too_large")
                        }
                        output.write(buffer, 0, count)
                    }
                }
                return output.toByteArray()
            }
        } catch (error: RemoteContentException) {
            throw error
        } catch (error: InterruptedIOException) {
            throw RemoteContentException("timeout", error)
        } catch (error: IOException) {
            throw RemoteContentException("network_error", error)
        }
    }

    private fun validateEndpoint(rawUrl: String): HttpUrl {
        val url = rawUrl.toHttpUrlOrNull() ?: throw RemoteContentException("invalid_url")
        if (url.scheme != "https" && !(allowCleartextForTests && url.scheme == "http")) {
            throw RemoteContentException("https_required")
        }
        if (url.host !in allowedHosts) throw RemoteContentException("unapproved_host")
        return url
    }

    private fun validateManifest(manifest: Manifest) {
        if (manifest.schemaVersion != 1) throw RemoteContentException("unsupported_schema")
        if (!VERSION_PATTERN.matches(manifest.contentVersion)) {
            throw RemoteContentException("invalid_content_version")
        }
        if (manifest.minAppVersion < 1) throw RemoteContentException("invalid_min_app_version")
        if (!SHA256_PATTERN.matches(manifest.sha256)) {
            throw RemoteContentException("invalid_sha256")
        }
    }

    private companion object {
        const val MAXIMUM_RESPONSE_BYTES = 512 * 1024
        val VERSION_PATTERN = Regex("^[0-9]{4}\\.[0-9]{2}\\.[0-9]{2}\\.[0-9]+$")
        val SHA256_PATTERN = Regex("^[0-9a-f]{64}$")
    }
}
