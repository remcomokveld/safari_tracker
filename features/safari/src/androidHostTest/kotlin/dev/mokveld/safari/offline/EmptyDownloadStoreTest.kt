package dev.mokveld.safari.offline

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class EmptyDownloadStoreTest {
    @Test
    fun `empty lazy native database may prepare content but never qualifies a safari`() {
        assertTrue(downloadStoreCanPrepare(null, false, true, true))
        assertFalse(baselineReady(emptyList(), false))
        assertFalse(baselineReady(emptyList(), true))
        assertFalse(downloadStoreCanPrepare(null, false, true, false))
        assertFalse(downloadStoreCanPrepare("Native storage failed", false, true, true))
        assertFalse(downloadStoreCanPrepare(null, false, false, true))
        assertTrue(downloadStoreCanPrepare(null, true, false, true))
    }
}
