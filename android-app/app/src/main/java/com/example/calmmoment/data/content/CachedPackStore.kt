package com.example.calmmoment.data.content

import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

interface PackCache {
    val directory: Path
    fun loadActive(): ByteArray?
    fun loadPrevious(): ByteArray?
    fun promote(candidate: Path)
}

class CachedPackStore(
    override val directory: Path,
) : PackCache {
    private val activePath: Path get() = directory.resolve(ACTIVE_FILE)
    private val previousPath: Path get() = directory.resolve(PREVIOUS_FILE)

    override fun loadActive(): ByteArray? = readIfPresent(activePath)

    override fun loadPrevious(): ByteArray? = readIfPresent(previousPath)

    override fun promote(candidate: Path) {
        Files.createDirectories(directory)
        require(candidate.parent == directory) { "candidate must be on the cache filesystem" }
        FileOutputStream(candidate.toFile(), true).use { output -> output.fd.sync() }

        if (Files.exists(activePath)) {
            moveReplacing(activePath, previousPath)
        }
        moveReplacing(candidate, activePath)
        FileOutputStream(activePath.toFile(), true).use { output -> output.fd.sync() }
    }

    private fun readIfPresent(path: Path): ByteArray? =
        if (Files.isRegularFile(path)) Files.readAllBytes(path) else null

    private fun moveReplacing(source: Path, destination: Path) {
        try {
            Files.move(
                source,
                destination,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source, destination, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private companion object {
        const val ACTIVE_FILE = "active-pack.json"
        const val PREVIOUS_FILE = "previous-pack.json"
    }
}
