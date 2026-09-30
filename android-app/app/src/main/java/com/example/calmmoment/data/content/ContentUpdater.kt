package com.example.calmmoment.data.content

import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentDecodingException
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant

sealed interface UpdateResult {
    data object NoChange : UpdateResult
    data class Activated(val version: String) : UpdateResult
    data class Incompatible(val minAppVersion: Int) : UpdateResult
    data class Rejected(val code: String) : UpdateResult
}

interface ContentUpdateGateway {
    fun refresh(activeVersion: String, now: Instant): UpdateResult
}

class ContentUpdater(
    private val manifestClient: ManifestClient,
    private val store: PackCache,
    private val appVersion: Int,
    private val allowedCleartextMediaHosts: Set<String> = emptySet(),
    private val allowedMediaHosts: Set<String> = emptySet(),
) : ContentUpdateGateway {
    override fun refresh(activeVersion: String, now: Instant): UpdateResult = try {
        refreshValidated(activeVersion, now)
    } catch (error: RemoteContentException) {
        UpdateResult.Rejected(error.code)
    } catch (error: ContentDecodingException) {
        UpdateResult.Rejected(error.code)
    } catch (_: Exception) {
        UpdateResult.Rejected("update_failed")
    }

    private fun refreshValidated(activeVersion: String, now: Instant): UpdateResult {
        val manifest = try {
            manifestClient.fetch().manifest
        } catch (error: RemoteContentException) {
            return UpdateResult.Rejected(error.code)
        } catch (error: ContentDecodingException) {
            return UpdateResult.Rejected(error.code)
        }

        if (manifest.contentVersion == activeVersion) return UpdateResult.NoChange
        if (manifest.minAppVersion > appVersion) {
            return UpdateResult.Incompatible(manifest.minAppVersion)
        }

        val packBytes = try {
            manifestClient.fetchPack(manifest.packUrl)
        } catch (error: RemoteContentException) {
            return UpdateResult.Rejected(error.code)
        }
        if (sha256(packBytes) != manifest.sha256) {
            return UpdateResult.Rejected("digest_mismatch")
        }

        val pack = try {
            ContentDecoder.decodePack(packBytes)
        } catch (error: ContentDecodingException) {
            return UpdateResult.Rejected(error.code)
        }
        when (
            val validation = ContentValidator.validatePack(
                pack,
                expectedVersion = manifest.contentVersion,
                appVersion = appVersion,
                now = now,
                allowedCleartextMediaHosts = allowedCleartextMediaHosts,
                allowedMediaHosts = allowedMediaHosts,
            )
        ) {
            ValidationResult.Valid -> Unit
            is ValidationResult.Invalid -> return UpdateResult.Rejected(validation.errors.first().code)
        }

        Files.createDirectories(store.directory)
        val candidate = try {
            Files.createTempFile(store.directory, ".candidate-", ".json").also {
                Files.write(it, packBytes)
            }
        } catch (_: Exception) {
            return UpdateResult.Rejected("candidate_write_failed")
        }
        return try {
            store.promote(candidate)
            UpdateResult.Activated(pack.contentVersion)
        } catch (_: Exception) {
            Files.deleteIfExists(candidate)
            UpdateResult.Rejected("activation_failed")
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
