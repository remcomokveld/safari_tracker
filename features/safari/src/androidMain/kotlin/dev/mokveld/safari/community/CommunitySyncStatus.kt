package dev.mokveld.safari.community

import dev.mokveld.safari.transfers.TransferActivity
import dev.mokveld.safari.transfers.TransferOutcome
import kotlin.time.Clock
import kotlin.time.Instant

internal enum class CommunitySyncMode {
    Loading,
    Unavailable,
    NeedsAccess,
    Paused,
    Offline,
    Deferred,
    Syncing,
    Retrying,
    Waiting,
    Synced,
}

internal data class CommunityWorkStatus(
    val running: Boolean = false,
    val retrying: Boolean = false,
    val queued: Boolean = false,
)

internal data class CommunitySyncStatus(
    val mode: CommunitySyncMode = CommunitySyncMode.Loading,
    val pending: Long = 0,
    val lastUpdated: Instant? = null,
    val retryAt: Instant? = null,
    val now: Instant = Clock.System.now(),
    val debugDetails: String? = null,
) {
    val canSync
        get() =
            mode in
                setOf(
                    CommunitySyncMode.Waiting,
                    CommunitySyncMode.Retrying,
                    CommunitySyncMode.Synced,
                )

    val needsAccess
        get() = mode == CommunitySyncMode.NeedsAccess || mode == CommunitySyncMode.Paused
}

internal fun communitySyncStatus(
    enabled: Boolean,
    access: CommunityAccessStatus,
    connected: Boolean,
    work: CommunityWorkStatus,
    pending: Long,
    lastUpdated: Instant?,
    now: Instant,
): CommunitySyncStatus {
    val mode =
        when {
            !enabled -> CommunitySyncMode.Unavailable
            access.generation == null -> CommunitySyncMode.NeedsAccess
            access.paused -> CommunitySyncMode.Paused
            !connected -> CommunitySyncMode.Offline
            access.retryNotBefore?.let { now < it } == true -> CommunitySyncMode.Deferred
            work.running -> CommunitySyncMode.Syncing
            work.retrying -> CommunitySyncMode.Retrying
            work.queued || pending > 0 || lastUpdated == null -> CommunitySyncMode.Waiting
            else -> CommunitySyncMode.Synced
        }
    return CommunitySyncStatus(mode, pending, lastUpdated, access.retryNotBefore, now)
}

/** Scheduler history must not override the result of actual foreground execution. */
internal fun communityTransferWorkStatus(
    scheduled: CommunityWorkStatus,
    transfer: TransferActivity,
) =
    CommunityWorkStatus(
        running = transfer.running,
        retrying =
            transfer.outcome == TransferOutcome.Retry ||
                transfer.outcome == null && scheduled.retrying,
        queued = transfer.outcome == null && scheduled.queued,
    )
