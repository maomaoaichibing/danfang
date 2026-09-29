package com.example.calmmoment.data.content

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ContentUpdaterTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var store: CachedPackStore
    private val now = Instant.parse("2026-09-27T04:00:00Z")
    private val launchPack by lazy { contractFile("bundled/initial-pack.v1.json").readBytes() }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        store = CachedPackStore(temporaryFolder.newFolder().toPath())
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `no change does not fetch or promote pack`() {
        enqueueManifest(version = "2026.09.27.1", pack = launchPack)

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.NoChange, result)
        assertEquals(1, server.requestCount)
        assertNull(store.loadActive())
    }

    @Test
    fun `valid update activates complete pack`() {
        val pack = versionedPack("2026.09.27.2")
        enqueueManifest(version = "2026.09.27.2", pack = pack)
        server.enqueue(MockResponse().setResponseCode(200).setBody(pack.decodeToString()))

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Activated("2026.09.27.2"), result)
        assertNotNull(store.loadActive())
        assertEquals(pack.decodeToString(), store.loadActive()!!.decodeToString())
    }

    @Test
    fun `timeout rejects without activation`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(validManifest("2026.09.27.2", launchPack))
                .setBodyDelay(1, TimeUnit.SECONDS),
        )

        val result = updater(timeoutMillis = 100).refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("timeout"), result)
        assertNull(store.loadActive())
    }

    @Test
    fun `http error rejects without activation`() {
        server.enqueue(MockResponse().setResponseCode(503))

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("manifest_http_503"), result)
        assertNull(store.loadActive())
    }

    @Test
    fun `oversize pack rejects before activation`() {
        val oversize = ByteArray(512 * 1024 + 1) { 'x'.code.toByte() }
        enqueueManifest(version = "2026.09.27.2", pack = oversize)
        server.enqueue(MockResponse().setResponseCode(200).setBody(oversize.decodeToString()))

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("response_too_large"), result)
        assertNull(store.loadActive())
    }

    @Test
    fun `digest mismatch rejects without activation`() {
        val pack = versionedPack("2026.09.27.2")
        enqueueManifest(version = "2026.09.27.2", pack = "different".encodeToByteArray())
        server.enqueue(MockResponse().setResponseCode(200).setBody(pack.decodeToString()))

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("digest_mismatch"), result)
        assertNull(store.loadActive())
    }

    @Test
    fun `pack version mismatch rejects without activation`() {
        val pack = versionedPack("2026.09.27.3")
        enqueueManifest(version = "2026.09.27.2", pack = pack)
        server.enqueue(MockResponse().setResponseCode(200).setBody(pack.decodeToString()))

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("content_version_mismatch"), result)
        assertNull(store.loadActive())
    }

    @Test
    fun `incompatible app version does not download pack`() {
        enqueueManifest(version = "2026.09.27.2", pack = launchPack, minAppVersion = 2)

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Incompatible(2), result)
        assertEquals(1, server.requestCount)
        assertNull(store.loadActive())
    }

    @Test
    fun `invalid pack rejects without activation`() {
        val invalid = "{}".encodeToByteArray()
        enqueueManifest(version = "2026.09.27.2", pack = invalid)
        server.enqueue(MockResponse().setResponseCode(200).setBody(invalid.decodeToString()))

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("invalid_type"), result)
        assertNull(store.loadActive())
    }

    @Test
    fun `semantically invalid v2 candidate preserves active and previous bytes`() {
        val previous = versionedPack("2026.09.27.2")
        val active = versionedPack("2026.09.27.3")
        store.promote(candidate(previous))
        store.promote(candidate(active))
        val invalid = contractFile("fixtures/invalid/random-unsafe-only.v2.json").readBytes()
        enqueueManifest(version = "2026.09.28.1", pack = invalid, minAppVersion = 2)
        server.enqueue(MockResponse().setResponseCode(200).setBody(invalid.decodeToString()))

        val result = updater(appVersion = 2).refresh("2026.09.27.3", now)

        assertEquals(UpdateResult.Rejected("no_random_safe_items"), result)
        assertArrayEquals(active, store.loadActive())
        assertArrayEquals(previous, store.loadPrevious())
    }

    @Test
    fun `semantically invalid v3 candidate preserves active and previous bytes`() {
        val previous = versionedPack("2026.09.27.2")
        val active = versionedPack("2026.09.27.3")
        store.promote(candidate(previous))
        store.promote(candidate(active))
        val invalid = contractFile("fixtures/invalid/v3-invalid-media.json").readBytes()
        enqueueManifest(version = "2026.09.29.2", pack = invalid, minAppVersion = 3)
        server.enqueue(MockResponse().setResponseCode(200).setBody(invalid.decodeToString()))

        val result = updater(appVersion = 3).refresh("2026.09.27.3", now)

        assertEquals(UpdateResult.Rejected("invalid_media_url"), result)
        assertArrayEquals(active, store.loadActive())
        assertArrayEquals(previous, store.loadPrevious())
    }

    @Test
    fun `unknown type remains inert when supported content is valid`() {
        val pack = versionedPack("2026.09.27.2").decodeToString().replaceFirst(
            "\"items\": [",
            "\"items\": [{\"id\":\"future-1\",\"type\":\"future-widget\"," +
                "\"enabled\":true,\"validFrom\":\"2026-09-01T00:00:00Z\"," +
                "\"validUntil\":null,\"tags\":[],\"payload\":{\"code\":\"ignored\"}},",
        ).encodeToByteArray()
        enqueueManifest(version = "2026.09.27.2", pack = pack)
        server.enqueue(MockResponse().setResponseCode(200).setBody(pack.decodeToString()))

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Activated("2026.09.27.2"), result)
        assertNotNull(store.loadActive())
    }

    @Test
    fun `https pack on unapproved host is rejected`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                validManifest(
                    version = "2026.09.27.2",
                    pack = launchPack,
                    packUrl = "https://unapproved.example/v1/packs/2026.09.27.2.json",
                ),
            ),
        )

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("unapproved_host"), result)
        assertEquals(1, server.requestCount)
        assertNull(store.loadActive())
    }

    @Test
    fun `manifest redirect never contacts a different host`() {
        val unapproved = MockWebServer()
        unapproved.start()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", unapproved.url("/manifest.json")),
            )

            val result = updater().refresh("2026.09.27.1", now)

            assertEquals(UpdateResult.Rejected("manifest_http_302"), result)
            assertEquals(0, unapproved.requestCount)
        } finally {
            unapproved.shutdown()
        }
    }

    @Test
    fun `pack redirect never contacts a different host`() {
        val unapproved = MockWebServer()
        unapproved.start()
        try {
            val pack = versionedPack("2026.09.27.2")
            enqueueManifest(version = "2026.09.27.2", pack = pack)
            server.enqueue(
                MockResponse()
                    .setResponseCode(302)
                    .setHeader("Location", unapproved.url("/pack.json")),
            )

            val result = updater().refresh("2026.09.27.1", now)

            assertEquals(UpdateResult.Rejected("pack_http_302"), result)
            assertEquals(0, unapproved.requestCount)
        } finally {
            unapproved.shutdown()
        }
    }

    @Test
    fun `wrong manifest field type is a controlled rejection`() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"schemaVersion":{},"contentVersion":"2026.09.27.2"}""",
            ),
        )

        val result = updater().refresh("2026.09.27.1", now)

        assertEquals(UpdateResult.Rejected("invalid_type"), result)
        assertNull(store.loadActive())
    }

    private fun updater(timeoutMillis: Long = 2_000, appVersion: Int = 1): ContentUpdater {
        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMillis, TimeUnit.MILLISECONDS)
            .build()
        val manifestClient = ManifestClient(
            client = client,
            manifestUrl = server.url("/v1/manifest.json").toString(),
            allowedHosts = setOf(server.hostName),
            allowCleartextForTests = true,
        )
        return ContentUpdater(manifestClient, store, appVersion = appVersion)
    }

    private fun candidate(bytes: ByteArray) =
        Files.createTempFile(store.directory, "candidate-", ".json").also { Files.write(it, bytes) }

    private fun enqueueManifest(
        version: String,
        pack: ByteArray,
        minAppVersion: Int = 1,
    ) {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                validManifest(version, pack, minAppVersion),
            ),
        )
    }

    private fun validManifest(
        version: String,
        pack: ByteArray,
        minAppVersion: Int = 1,
        packUrl: String = server.url("/v1/packs/$version.json").toString(),
    ): String = """
        {
          "schemaVersion": 1,
          "contentVersion": "$version",
          "minAppVersion": $minAppVersion,
          "packUrl": "$packUrl",
          "sha256": "${sha256(pack)}",
          "publishedAt": "2026-09-27T04:00:00Z"
        }
    """.trimIndent()

    private fun versionedPack(version: String): ByteArray =
        launchPack.decodeToString().replaceFirst("2026.09.27.1", version).encodeToByteArray()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
