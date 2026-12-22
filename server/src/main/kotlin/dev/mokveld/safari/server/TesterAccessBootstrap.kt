package dev.mokveld.safari.server

import java.nio.channels.FileChannel
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlinx.serialization.json.Json

/** First-start seed only. Existing files, including disabled credentials, are never replaced. */
object TesterAccessBootstrap {
    fun initialize(path: Path, seed: String?) {
        if (Files.exists(path) || seed == null) return
        val entries =
            try {
                require(seed.length <= 131_072)
                TesterAccess.validate(Json.decodeFromString<List<TesterCredential>>(seed))
            } catch (_: Exception) {
                throw IllegalArgumentException("Invalid tester bootstrap configuration")
            }
        val target = path.toAbsolutePath()
        Files.createDirectories(target.parent)
        val temporary = Files.createTempFile(target.parent, ".tester-bootstrap-", ".json")
        try {
            Files.writeString(temporary, Json.encodeToString(entries))
            temporary.toFile().setReadable(true, false)
            FileChannel.open(temporary, StandardOpenOption.WRITE).use { it.force(true) }
            try {
                // A hard link commits the complete file atomically and cannot overwrite a competing
                // initializer.
                Files.createLink(target, temporary)
            } catch (_: FileAlreadyExistsException) {
                // The existing file remains authoritative; normal startup validation follows.
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
