package dev.mokveld.safari.community

import android.app.Application
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class AndroidCommunityAccessStore(
    application: Application,
    @dev.mokveld.foundation.common.coroutines.ApplicationScope
    scope: kotlinx.coroutines.CoroutineScope,
) : CommunityAccessStore {
    private val encrypted =
        DataStoreCommunityAccessStore(
            androidx.datastore.core.DataStoreFactory.create(
                serializer = EncryptedCommunityAccessSerializer(::key),
                scope =
                    kotlinx.coroutines.CoroutineScope(
                        scope.coroutineContext + kotlinx.coroutines.Dispatchers.IO,
                    ),
                produceFile = {
                    application.noBackupFilesDir.resolve("datastore/community-access.encrypted")
                },
            ),
        )

    override suspend fun read() = encrypted.read()

    override suspend fun write(value: StoredCommunityAccess?) = encrypted.write(value)

    private fun key(): SecretKey {
        val alias = "safari-community-access-v1"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let {
            return it
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply {
                init(
                    KeyGenParameterSpec.Builder(
                            alias,
                            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                        )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setRandomizedEncryptionRequired(true)
                        .build(),
                )
            }
            .generateKey()
    }
}
