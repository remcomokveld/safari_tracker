package dev.mokveld.safari.community

import dev.mokveld.safari.storage.ReopenableDataStores
import inc.dna.coroutines.test.runTest
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CommunityDataStoreStateTest {
    @TempDir lateinit var directory: File

    @Test
    fun `diagnostic update and cleared-access provisioning marker survive DataStore reopen`() =
        runTest {
            val stores = ReopenableDataStores(directory, coroutineContext)
            try {
                val diagnostics = CommunityDiagnosticStore(stores.provider)
                val provisioning = BuildAccessProvisioningState(stores.provider)
                assertNull(diagnostics.latest.first())
                assertFalse(provisioning.isProvisioned())
                diagnostics.record("2030-01-01T12:00:00Z · java.net.UnknownHostException")
                provisioning.markProvisioned()
                stores.reopen()
                assertEquals(
                    "2030-01-01T12:00:00Z · java.net.UnknownHostException",
                    CommunityDiagnosticStore(stores.provider).latest.first(),
                )
                assertTrue(BuildAccessProvisioningState(stores.provider).isProvisioned())
            } finally {
                stores.close()
            }
        }
}
