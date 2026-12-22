package dev.mokveld.safari.server

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.SecureRandom
import java.util.Base64
import kotlinx.serialization.json.Json

/** Local operator command only: never exposed as an HTTP endpoint. */
object TesterTokenCommand {
    fun run(args: Array<String>) {
        require(args.size == 3) {
            "Usage: server issue-token|revoke-token tester-id credential-file"
        }
        val id = args[1]
        require(id.matches(Regex("[A-Za-z0-9_-]{1,64}"))) { "Invalid tester ID" }
        val path = Path.of(args[2]).toAbsolutePath()
        val previous = if (Files.exists(path)) TesterAccess.read(path) else emptyList()
        when (args[0]) {
            "issue-token" -> {
                require(previous.none { it.id == id }) {
                    "Tester ID already exists; use a new ID for a replacement token"
                }
                val token =
                    Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(ByteArray(32).also(SecureRandom()::nextBytes))
                write(path, previous + TesterCredential(id, TesterAccess.tokenHash(token)))
                println(
                    token,
                ) // Intentional one-time operator output; never stored in the credential file.
            }
            "revoke-token" -> {
                require(previous.any { it.id == id }) { "Unknown tester ID" }
                write(path, previous.map { if (it.id == id) it.copy(enabled = false) else it })
            }
            else -> error("Unknown token command")
        }
    }

    private fun write(path: Path, credentials: List<TesterCredential>) {
        TesterAccess.validate(credentials)
        Files.createDirectories(path.parent)
        val temporary = Files.createTempFile(path.parent, ".tester-credentials-", ".json")
        try {
            Files.writeString(temporary, Json.encodeToString(credentials))
            // Hashes are readable by the non-root runtime; bearer tokens are never in this file.
            temporary.toFile().setReadable(true, false)
            FileChannel.open(temporary, StandardOpenOption.WRITE).use { it.force(true) }
            Files.move(
                temporary,
                path,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            Files.deleteIfExists(temporary)
        }
    }
}
