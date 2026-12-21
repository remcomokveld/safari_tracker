package dev.mokveld.safari.community

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.time.Instant

@Serializable
data class StoredCommunityAccess(
    val endpoint: String,
    val token: String,
    val generation: String,
    val paused: Boolean = false,
    val retryNotBefore: Instant? = null,
) {
    override fun toString() = "StoredCommunityAccess(endpoint=$endpoint, token=<redacted>, paused=$paused, retryNotBefore=$retryNotBefore)"
}

interface CommunityAccessStore {
    fun read(): StoredCommunityAccess?
    fun write(value: StoredCommunityAccess?)
}

/** Writes only authenticated ciphertext to disk, including its temporary file. */
class EncryptedCommunityAccessFile(private val path: Path, private val key: () -> SecretKey) : CommunityAccessStore {
    private val aad = "safari-community-access-v1".toByteArray(Charsets.UTF_8)

    override fun read(): StoredCommunityAccess? {
        if (!Files.exists(path)) return null
        require(Files.size(path) <= 8192)
        val bytes = Files.readAllBytes(path)
        require(bytes.size > 30 && bytes[0] == 1.toByte())
        val iv = bytes.copyOfRange(1, 13)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return Json.decodeFromString(String(cipher.doFinal(bytes.copyOfRange(13, bytes.size)), Charsets.UTF_8))
    }

    override fun write(value: StoredCommunityAccess?) {
        if (value == null) { Files.deleteIfExists(path); return }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(aad)
        val bytes = byteArrayOf(1) + cipher.iv + cipher.doFinal(Json.encodeToString(value).toByteArray(Charsets.UTF_8))
        Files.createDirectories(path.parent)
        val temporary = Files.createTempFile(path.parent, ".community-access-", ".encrypted")
        try {
            Files.write(temporary, bytes)
            FileChannel.open(temporary, StandardOpenOption.WRITE).use { it.force(true) }
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally { Files.deleteIfExists(temporary) }
    }
}
