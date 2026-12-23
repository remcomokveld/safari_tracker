package dev.mokveld.foundation.common.datastore

import android.app.Application
import androidx.datastore.dataStoreFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import java.io.File

@Inject
@ContributesBinding(AppScope::class)
class AndroidDataStoreFileProvider(
    private val application: Application,
    private val namespace: StorageNamespace,
) : DefaultDataStoreProvider.DataStoreFileProvider {
    override fun get(spec: DataStoreProvider.Spec<*>): File =
        if (spec.backupEnabled)
            application.dataStoreFile("${namespace.fileName(spec.fileName)}.json")
        else
            application.noBackupFilesDir.resolve(
                "datastore/${namespace.fileName(spec.fileName)}.json",
            )
}
