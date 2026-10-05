package com.example.calmmoment.core

import com.example.calmmoment.BuildConfig
import com.example.calmmoment.core.model.ContentDecoder
import com.example.calmmoment.core.model.ContentFormat
import com.example.calmmoment.core.model.ExperienceItem
import com.example.calmmoment.core.model.GuidedItem
import com.example.calmmoment.core.validation.ContentValidator
import com.example.calmmoment.core.validation.ValidationResult
import java.io.File
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class HighCognitionExperienceAssetTest {
    private val assetPath =
        "android-app/app/src/experienceReview/assets/high-cognition-experience.v4.json"

    @Test
    fun `experience review build defaults to its isolated twenty item asset`() {
        assumeTrue(BuildConfig.DANFANG_DEFAULT_REVIEW_ASSET == "high-cognition-experience.v4.json")
        assertEquals("com.example.calmmoment.experience", BuildConfig.APPLICATION_ID)
        assertEquals("high-cognition-experience.v4.json", BuildConfig.DANFANG_DEFAULT_REVIEW_ASSET)

        val pack = ContentDecoder.decodePack(projectFile(assetPath).readBytes())
        assertEquals(4, pack.schemaVersion)
        assertEquals(20, pack.items.size)
        assertEquals(20, pack.items.map { it.id }.toSet().size)
        assertEquals(10, pack.items.filterIsInstance<GuidedItem>().size)
        assertEquals(10, pack.items.filterIsInstance<ExperienceItem>().size)
        assertEquals(
            mapOf(ContentFormat.TEXT to 10, ContentFormat.EXPERIENCE to 10),
            pack.items.groupingBy { it.format }.eachCount(),
        )
        assertEquals(
            ValidationResult.Valid,
            ContentValidator.validatePack(
                pack,
                pack.contentVersion,
                appVersion = 4,
                now = Instant.parse("2026-10-05T09:00:00Z"),
            ),
        )
    }

    @Test
    fun `experience review asset mirrors every editorial runtime without copy drift`() {
        val assetItems = Json.parseToJsonElement(projectFile(assetPath).readText())
            .jsonObject.getValue("items").jsonArray
            .map { it.jsonObject }
            .associateBy { it.getValue("id").jsonPrimitive.content }
        val sourceRuntimes = listOf(
            "01-buddhist-observation.json",
            "02-cognitive-unhooking.json",
            "03-phenomenology.json",
            "04-systems.json",
            "05-procedural.json",
        ).flatMap { fileName ->
            Json.parseToJsonElement(
                projectFile("content-source/high-cognition-experience-pilot/$fileName").readText(),
            ).jsonObject.getValue("records").jsonArray.map { record ->
                record.jsonObject.getValue("runtime").jsonObject
            }
        }

        assertEquals(sourceRuntimes.map { it.getValue("id").jsonPrimitive.content }.toSet(), assetItems.keys)
        sourceRuntimes.forEach { runtime ->
            val id = runtime.getValue("id").jsonPrimitive.content
            val asset = assetItems.getValue(id)
            runtime.forEach { (key, value) ->
                val canonicalSource = if (key == "source" && value != JsonNull) {
                    JsonObject(value.jsonObject + ("url" to JsonNull))
                } else {
                    value
                }
                assertEquals("$id.$key", canonicalSource, asset[key])
            }
            assertTrue(asset.getValue("format").jsonPrimitive.content in setOf("text", "experience"))
            assertFalse(asset.keys.any { it in EDITORIAL_KEYS })
        }
    }

    private fun projectFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, relativePath) }
            .first { it.isFile }

    private companion object {
        val EDITORIAL_KEYS = setOf(
            "status", "author", "methodRationale", "riskNotes", "reviewEvidence", "cognitiveLoad",
        )
    }
}
