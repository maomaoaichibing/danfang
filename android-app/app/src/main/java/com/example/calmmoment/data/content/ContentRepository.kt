package com.example.calmmoment.data.content

import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentPack
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.time.Instant

enum class PackOrigin {
    ACTIVE,
    PREVIOUS,
    BUNDLED,
}

data class LoadedPack(
    val pack: ContentPack,
    val origin: PackOrigin,
    val diagnostics: List<String>,
)

class ContentRepositoryFatalException(
    val diagnostics: List<String>,
) : IllegalStateException("No valid local content pack: ${diagnostics.joinToString()}")

interface PackRepository {
    fun loadBestAvailable(now: Instant): LoadedPack
}

class ContentRepository(
    private val store: PackCache,
    private val bundledSource: BundledContentSource,
    private val appVersion: Int,
    private val allowedCleartextMediaHosts: Set<String> = emptySet(),
    private val allowedMediaHosts: Set<String> = emptySet(),
) : PackRepository {
    override fun loadBestAvailable(now: Instant): LoadedPack {
        val diagnostics = mutableListOf<String>()
        listOf(
            PackOrigin.ACTIVE to store::loadActive,
            PackOrigin.PREVIOUS to store::loadPrevious,
        ).forEach { (origin, load) ->
            val bytes = try {
                load()
            } catch (error: Exception) {
                diagnostics += "${origin.name.lowercase()}:${error.diagnosticCode()}"
                null
            }
            if (bytes != null) {
                decodeAndValidate(bytes, now).fold(
                    onSuccess = { return LoadedPack(it, origin, diagnostics.toList()) },
                    onFailure = { diagnostics += "${origin.name.lowercase()}:${it.diagnosticCode()}" },
                )
            }
        }

        try {
            val bundled = bundledSource.load()
            requireValid(bundled, now)
            return LoadedPack(bundled, PackOrigin.BUNDLED, diagnostics.toList())
        } catch (error: Exception) {
            diagnostics += "bundled:${error.diagnosticCode()}"
            throw ContentRepositoryFatalException(diagnostics)
        }
    }

    private fun decodeAndValidate(bytes: ByteArray, now: Instant): Result<ContentPack> = runCatching {
        ContentDecoder.decodePack(bytes).also { requireValid(it, now) }
    }

    private fun requireValid(pack: ContentPack, now: Instant) {
        when (
            val result = ContentValidator.validatePack(
                pack,
                pack.contentVersion,
                appVersion,
                now,
                allowedCleartextMediaHosts,
                allowedMediaHosts,
            )
        ) {
            ValidationResult.Valid -> Unit
            is ValidationResult.Invalid -> throw InvalidPackException(result.errors.first().code)
        }
    }
}

private class InvalidPackException(val validationCode: String) :
    IllegalArgumentException(validationCode)

private fun Throwable.diagnosticCode(): String = when (this) {
    is InvalidPackException -> validationCode
    is com.example.calmmoment.core.model.ContentDecodingException -> code
    else -> this::class.simpleName ?: "unknown_error"
}
