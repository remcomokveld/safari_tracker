package dev.mokveld.safari.community

import dev.mokveld.foundation.common.datastore.DataStoreProvider
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.serializer

class BuildAccessProvisioningState(provider: DataStoreProvider) {
    private val store = provider.get(Spec)

    suspend fun isProvisioned() = store.data.first() == true

    suspend fun markProvisioned() {
        store.updateData { true }
    }

    private object Spec : DataStoreProvider.Spec<Boolean> {
        override val fileName = "community-build-access-provisioned"
        override val serializer = Boolean.serializer()
        override val backupEnabled = false
    }
}
