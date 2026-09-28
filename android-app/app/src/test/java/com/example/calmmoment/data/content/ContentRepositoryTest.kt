package com.example.calmmoment.data.content

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.time.Instant
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ContentRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val now = Instant.parse("2026-09-27T04:00:00Z")
    private val bundledBytes = contractFile("bundled/initial-pack.v1.json").readBytes()

    @Test
    fun `active valid pack wins`() {
        val store = store()
        store.promote(candidate(store, versionedBundled("2026.09.27.2")))
        val repository = repository(store)

        val loaded = repository.loadBestAvailable(now)

        assertEquals(PackOrigin.ACTIVE, loaded.origin)
        assertEquals("2026.09.27.2", loaded.pack.contentVersion)
    }

    @Test
    fun `v1 active pack remains compatible with app version two`() {
        val store = store()
        store.promote(candidate(store, versionedBundled("2026.09.27.2")))

        val loaded = repository(store, appVersion = 2).loadBestAvailable(now)

        assertEquals(PackOrigin.ACTIVE, loaded.origin)
        assertEquals(1, loaded.pack.schemaVersion)
    }

    @Test
    fun `corrupt active falls back to previous`() {
        val store = store()
        store.promote(candidate(store, versionedBundled("2026.09.27.2")))
        store.promote(candidate(store, "not json".encodeToByteArray()))

        val loaded = repository(store).loadBestAvailable(now)

        assertEquals(PackOrigin.PREVIOUS, loaded.origin)
        assertEquals("2026.09.27.2", loaded.pack.contentVersion)
        assertTrue(loaded.diagnostics.any { it.startsWith("active:") })
    }

    @Test
    fun `corrupt active and previous fall back to bundled`() {
        val store = store()
        store.promote(candidate(store, "bad previous".encodeToByteArray()))
        store.promote(candidate(store, "bad active".encodeToByteArray()))

        val loaded = repository(store).loadBestAvailable(now)

        assertEquals(PackOrigin.BUNDLED, loaded.origin)
        assertEquals("2026.09.27.1", loaded.pack.contentVersion)
        assertEquals(2, loaded.diagnostics.size)
    }

    @Test(expected = ContentRepositoryFatalException::class)
    fun `all corrupt sources raise diagnostic fatal condition`() {
        val store = store()
        store.promote(candidate(store, "bad previous".encodeToByteArray()))
        store.promote(candidate(store, "bad active".encodeToByteArray()))
        val repository = ContentRepository(
            store = store,
            bundledSource = BundledContentSource { "bad bundled".encodeToByteArray() },
            appVersion = 1,
        )

        repository.loadBestAvailable(now)
    }

    @Test
    fun `promotion keeps the former active bytes as previous`() {
        val store = store()
        val first = versionedBundled("2026.09.27.2")
        val second = versionedBundled("2026.09.27.3")

        store.promote(candidate(store, first))
        store.promote(candidate(store, second))

        assertArrayEquals(second, store.loadActive())
        assertArrayEquals(first, store.loadPrevious())
    }

    @Test
    fun `valid active is used without touching unreadable previous`() {
        val store = store()
        val active = store.directory.resolve("active-pack.json")
        val previous = store.directory.resolve("previous-pack.json")
        Files.write(active, versionedBundled("2026.09.27.2"))
        Files.write(previous, bundledBytes)
        Files.setPosixFilePermissions(previous, emptySet<PosixFilePermission>())
        try {
            val loaded = repository(store).loadBestAvailable(now)

            assertEquals(PackOrigin.ACTIVE, loaded.origin)
            assertEquals("2026.09.27.2", loaded.pack.contentVersion)
        } finally {
            makeReadable(previous)
        }
    }

    @Test
    fun `unreadable active falls back to valid previous`() {
        val store = store()
        val active = store.directory.resolve("active-pack.json")
        val previous = store.directory.resolve("previous-pack.json")
        Files.write(active, versionedBundled("2026.09.27.3"))
        Files.write(previous, versionedBundled("2026.09.27.2"))
        Files.setPosixFilePermissions(active, emptySet<PosixFilePermission>())
        try {
            val loaded = repository(store).loadBestAvailable(now)

            assertEquals(PackOrigin.PREVIOUS, loaded.origin)
            assertEquals("2026.09.27.2", loaded.pack.contentVersion)
            assertTrue(loaded.diagnostics.any { it.startsWith("active:") })
        } finally {
            makeReadable(active)
        }
    }

    private fun repository(store: CachedPackStore, appVersion: Int = 1) = ContentRepository(
        store = store,
        bundledSource = BundledContentSource { bundledBytes },
        appVersion = appVersion,
    )

    private fun store() = CachedPackStore(temporaryFolder.newFolder().toPath())

    private fun candidate(store: CachedPackStore, bytes: ByteArray) =
        Files.createTempFile(store.directory, "candidate-", ".json").also { Files.write(it, bytes) }

    private fun versionedBundled(version: String): ByteArray =
        bundledBytes.decodeToString()
            .replaceFirst("2026.09.27.1", version)
            .encodeToByteArray()

    private fun makeReadable(path: java.nio.file.Path) {
        Files.setPosixFilePermissions(
            path,
            setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
        )
    }

    private fun contractFile(relativePath: String): File =
        generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
            .map { File(it, "contracts/$relativePath") }
            .first { it.isFile }
}
