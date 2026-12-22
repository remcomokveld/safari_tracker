package dev.mokveld.safari.community

import dev.mokveld.safari.transfers.TransferActivity
import dev.mokveld.safari.transfers.TransferOutcome
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class CommunitySyncStatusTest {
    private val now = Instant.parse("2026-12-19T10:00:00Z")
    private val access = CommunityAccessStatus(generation = "test")

    private fun status(
        connected: Boolean = true,
        work: CommunityWorkStatus = CommunityWorkStatus(),
        pending: Long = 0,
        updated: Instant? = now - 1.minutes,
        credentials: CommunityAccessStatus = access,
        enabled: Boolean = true,
    ) = communitySyncStatus(enabled, credentials, connected, work, pending, updated, now)

    @Test
    fun `pending sightings and a never refreshed feed must not claim synced`() {
        assertEquals(CommunitySyncMode.Waiting, status(pending = 105).mode)
        assertEquals(105L, status(pending = 105).pending)
        assertEquals(CommunitySyncMode.Waiting, status(updated = null).mode)
        assertEquals(CommunitySyncMode.Synced, status().mode)
        assertEquals(now - 1.minutes, status().lastUpdated)
    }

    @Test
    fun `offline retains pending count and last known update without a manual retry action`() {
        val state =
            status(connected = false, pending = 2, work = CommunityWorkStatus(running = true))
        assertEquals(CommunitySyncMode.Offline, state.mode)
        assertEquals(2L, state.pending)
        assertNotNull(state.lastUpdated)
        assertFalse(state.canSync)
    }

    @Test
    fun `actual worker activity differs from queued retries`() {
        assertEquals(
            CommunitySyncMode.Waiting,
            status(work = CommunityWorkStatus(queued = true)).mode,
        )
        assertEquals(
            CommunitySyncMode.Syncing,
            status(work = CommunityWorkStatus(running = true), pending = 1).mode,
        )
        assertFalse(status(work = CommunityWorkStatus(running = true)).canSync)
        assertEquals(
            CommunitySyncMode.Retrying,
            status(work = CommunityWorkStatus(retrying = true)).mode,
        )
        assertTrue(status(work = CommunityWorkStatus(retrying = true)).canSync)
    }

    @Test
    fun `missing or rejected access needs attention rather than a misleading synced state`() {
        assertTrue(status(credentials = CommunityAccessStatus()).needsAccess)
        assertEquals(
            CommunitySyncMode.Paused,
            status(credentials = access.copy(paused = true), pending = 1).mode,
        )
        assertFalse(status(credentials = access.copy(paused = true)).canSync)
        assertEquals(CommunitySyncMode.Unavailable, status(enabled = false).mode)
    }

    @Test
    fun `server retry deadline takes precedence until it expires`() {
        val deferred =
            status(
                credentials = access.copy(retryNotBefore = now + 2.minutes),
                work = CommunityWorkStatus(running = true),
            )
        assertEquals(CommunitySyncMode.Deferred, deferred.mode)
        assertFalse(deferred.canSync)
        assertEquals(now + 2.minutes, deferred.retryAt)
        assertTrue(status(credentials = access.copy(retryNotBefore = now)).canSync)
    }

    @Test
    fun `successful foreground pass overrides retained scheduler retry history`() {
        val oldRetry = CommunityWorkStatus(retrying = true, queued = true)
        val completed =
            TransferActivity(
                outcome = TransferOutcome.Complete,
            )
        assertEquals(
            CommunitySyncMode.Synced,
            status(work = communityTransferWorkStatus(oldRetry, completed)).mode,
        )
        val running = completed.copy(running = true)
        assertEquals(
            CommunitySyncMode.Syncing,
            status(work = communityTransferWorkStatus(oldRetry, running)).mode,
        )
        val failed = completed.copy(outcome = TransferOutcome.Retry)
        assertEquals(
            CommunitySyncMode.Retrying,
            status(work = communityTransferWorkStatus(CommunityWorkStatus(), failed)).mode,
        )
    }
}
