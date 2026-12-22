package dev.mokveld.safari.community

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Observes durable data and existing workers; collecting status never schedules network work. */
internal fun observeCommunitySyncStatus(
    context: Context,
    sync: CommunitySync,
    credentials: CommunityAccessRepository,
) = flow {
    val enabled = CommunityJobs.enabled(context)
    val data =
        combine(
            sync.pendingCount(),
            sync.lastRefresh(),
            CommunitySyncDiagnostics.observe(context),
        ) { pending, updated, diagnostics ->
            Triple(pending, updated, diagnostics)
        }
    if (!enabled) {
        emitAll(
            data.combine(syncStatusClock()) { (pending, updated, diagnostics), now ->
                CommunitySyncStatus(CommunitySyncMode.Unavailable, pending, updated, now = now)
                    .copy(debugDetails = diagnostics)
            },
        )
    } else {
        credentials.current()
        val work =
            combine(CommunityJobs.observeWork(context), CommunityTransfers.get(context).state) {
                scheduled,
                transfer ->
                communityTransferWorkStatus(scheduled, transfer)
            }
        emitAll(
            combine(data, credentials.status, work, connectedNetwork(context), syncStatusClock()) {
                (pending, updated, diagnostics),
                access,
                work,
                connected,
                now ->
                communitySyncStatus(enabled, access, connected, work, pending, updated, now)
                    .copy(debugDetails = diagnostics)
            },
        )
    }
}

private fun syncStatusClock() = flow {
    while (true) {
        emit(Clock.System.now())
        delay(30.seconds)
    }
}

private fun connectedNetwork(context: Context) = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    fun report() {
        trySend(
            manager
                .getNetworkCapabilities(manager.activeNetwork)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
        )
    }
    val callback =
        object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = report()

            override fun onLost(network: Network) = report()

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) = report()
        }
    manager.registerDefaultNetworkCallback(callback)
    report()
    awaitClose { manager.unregisterNetworkCallback(callback) }
}
    .distinctUntilChanged()
