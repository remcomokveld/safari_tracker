package dev.mokveld.safari.community

import java.io.IOException
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CommunitySyncDiagnosticsTest {
    @Test
    fun `diagnostics omit arbitrary messages throughout the cause chain`() {
        val failure =
            IllegalStateException(
                "Bearer private-token https://example.test/private?location=12,34",
                IOException("private-response-body"),
            )
        val diagnostic = safeSyncFailure(failure)
        assertTrue(diagnostic.contains("java.lang.IllegalStateException <- java.io.IOException"))
        listOf("private-token", "example.test", "12,34", "private-response-body").forEach {
            assertFalse(diagnostic.contains(it), diagnostic)
        }
    }

    @Test
    fun `only exact transport HTTP status messages are retained`() {
        assertTrue(
            safeSyncFailure(IllegalStateException("Community HTTP 503"))
                .contains("Community HTTP 503"),
        )
        assertFalse(
            safeSyncFailure(IllegalStateException("Community HTTP 503 token=private-token"))
                .contains("private-token"),
        )
        assertFalse(
            safeSyncFailure(IllegalStateException("Community HTTP 503 token=private-token"))
                .contains("Community HTTP"),
        )
    }
}
