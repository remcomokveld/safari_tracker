package dev.mokveld.foundation.common.datastore

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class JvmStorageTest {
    @TempDir lateinit var directory: File

    @Test
    fun `reopening preserves committed state after an interrupted update`() = runBlocking {
        val spec =
            object : DataStoreProvider.Spec<Int> {
                override val fileName = "test"
                override val serializer = Int.serializer()
            }
        val files = JvmDataStoreFileProvider({ directory }, StorageNamespace())
        val firstJob = SupervisorJob()
        val first =
            DefaultDataStoreProvider(files, CoroutineScope(firstJob + Dispatchers.IO)).get(spec)
        first.updateData { 42 }
        val failure = runCatching {
            first.updateData { error("Interrupted update") }
        }
            .exceptionOrNull()
        assertEquals("Interrupted update", failure?.message)
        firstJob.cancelAndJoin()

        val secondJob = SupervisorJob()
        try {
            val reopened =
                DefaultDataStoreProvider(files, CoroutineScope(secondJob + Dispatchers.IO))
                    .get(spec)
            assertEquals(42, reopened.data.first())
            reopened.updateData { (it ?: 0) + 1 }
            assertEquals(43, reopened.data.first())
        } finally {
            secondJob.cancelAndJoin()
        }
    }
}
