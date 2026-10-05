package com.example.calmmoment.core

import com.example.calmmoment.BuildConfig
import com.example.calmmoment.core.model.BreathingItem
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class BreathingReviewAssetTest {
    private val assetPath = "android-app/app/src/breathingReview/assets/breathing-review.v3.json"

    @Test
    fun `breathing review build defaults to ten isolated breathing practices`() {
        assumeTrue(BuildConfig.DANFANG_DEFAULT_REVIEW_ASSET == "breathing-review.v3.json")
        assertEquals("com.example.calmmoment.breathing", BuildConfig.APPLICATION_ID)

        val pack = ContentDecoder.decodePack(projectFile(assetPath).readBytes())

        assertEquals(3, pack.schemaVersion)
        assertEquals(10, pack.items.size)
        assertEquals(10, pack.items.map { it.id }.toSet().size)
        assertEquals(10, pack.items.filterIsInstance<BreathingItem>().size)
        assertTrue(pack.items.all { it.format == ContentFormat.BREATHING })
        assertEquals(
            ValidationResult.Valid,
            ContentValidator.validatePack(
                pack,
                pack.contentVersion,
                appVersion = 4,
                now = Instant.parse("2026-10-06T00:00:00Z"),
            ),
        )
    }

    private fun projectFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, relativePath) }
            .first { it.isFile }
}
