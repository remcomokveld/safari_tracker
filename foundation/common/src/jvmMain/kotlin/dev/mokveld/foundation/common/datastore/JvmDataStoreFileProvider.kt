package dev.mokveld.foundation.common.datastore

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import java.io.File

@Inject
@ContributesBinding(AppScope::class)
class JvmDataStoreFileProvider(
    private val storage: JvmStorageDirectory,
    private val namespace: StorageNamespace,
) : DefaultDataStoreProvider.DataStoreFileProvider {
    override fun get(spec: DataStoreProvider.Spec<*>): File =
        storage.directory().resolve("datastore/${namespace.fileName(spec.fileName)}.json")
}
