package dev.mokveld.safari.community

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class StoredCommunityAccess(
    val endpoint: String,
    val token: String,
    val generation: String,
    val paused: Boolean = false,
    val retryNotBefore: Instant? = null,
) {
    override fun toString() =
        "StoredCommunityAccess(endpoint=$endpoint, token=<redacted>, paused=$paused, retryNotBefore=$retryNotBefore)"
}

interface CommunityAccessStore {
    suspend fun read(): StoredCommunityAccess?

    suspend fun write(value: StoredCommunityAccess?)
}

internal class DataStoreCommunityAccessStore(private val store: DataStore<StoredCommunityAccess?>) :
    CommunityAccessStore {
    override suspend fun read() = store.data.first()

    override suspend fun write(value: StoredCommunityAccess?) {
        store.updateData { value }
    }
}

/** DataStore owns file transactions; this serializer writes only authenticated ciphertext. */
internal class EncryptedCommunityAccessSerializer(private val key: () -> SecretKey) :
    Serializer<StoredCommunityAccess?> {
    override val defaultValue: StoredCommunityAccess? = null
    private val aad = "safari-community-access-v1".toByteArray(Charsets.UTF_8)

    override suspend fun readFrom(input: InputStream): StoredCommunityAccess? {
        val buffer = ByteArray(8193)
        var count = 0
        while (count < buffer.size) {
            val read = input.read(buffer, count, buffer.size - count)
            if (read < 0) break
            count += read
        }
        val bytes = buffer.copyOf(count)
        try {
            require(bytes.size in 31..8192 && bytes[0] == 1.toByte())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(1, 13)))
            cipher.updateAAD(aad)
            return Json.decodeFromString<StoredCommunityAccess?>(
                String(cipher.doFinal(bytes.copyOfRange(13, bytes.size)), Charsets.UTF_8),
            )
        } catch (failure: Exception) {
            throw CorruptionException("Unable to read community access", failure)
        }
    }

    override suspend fun writeTo(t: StoredCommunityAccess?, output: OutputStream) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(aad)
        val bytes =
            byteArrayOf(1) +
                cipher.iv +
                cipher.doFinal(Json.encodeToString(t).toByteArray(Charsets.UTF_8))
        output.write(bytes)
    }
}
