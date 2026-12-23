package dev.mokveld.safari.storage

import android.app.Application
import dev.mokveld.foundation.common.datastore.AndroidDataStoreFileProvider
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.foundation.common.datastore.StorageNamespace
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, manifest = Config.NONE)
class DataStoreFileLocationTest {
    @Test
    fun `device-specific DataStore files are outside Android backup storage`() {
        val application = RuntimeEnvironment.getApplication()
        val files = AndroidDataStoreFileProvider(application, StorageNamespace())
        val spec =
            object : DataStoreProvider.Spec<String> {
                override val fileName = "device-only-test"
                override val serializer = String.serializer()
                override val backupEnabled = false
            }
        assertTrue(files.get(spec).toPath().startsWith(application.noBackupFilesDir.toPath()))
        assertFalse(files.get(spec).toPath().startsWith(application.filesDir.toPath()))
    }
}
