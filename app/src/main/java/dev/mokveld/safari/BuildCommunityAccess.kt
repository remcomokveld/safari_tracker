package dev.mokveld.safari

import android.content.Context
import dev.mokveld.safari.community.CommunityAccessRepository
import dev.mokveld.safari.community.CommunityJobs
import kotlinx.coroutines.CancellationException
import dev.mokveld.safari.community.BuildAccessProvisioningState
import dev.mokveld.safari.overview.SafariGraph

/** One-time personal debug build provisioning; manual settings and paused credentials win. */
internal class BuildCommunityAccess(private val token: String) : CommunityProvisioning {
    override suspend fun provision(context: Context, repository: CommunityAccessRepository) {
        if (token.isBlank()) return
        val marker = BuildAccessProvisioningState((context.applicationContext as SafariGraph.Owner).safariGraph.dataStoreProvider)
        try {
            if (marker.isProvisioned()) return
            repository.configureIfAbsent(CommunityJobs.endpoint(context), token)
            // Kept outside backup, like the encrypted credentials. Clearing access stays cleared.
            marker.markProvisioned()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Device key/storage failures must never prevent local recording. Retry next launch.
        }
    }
}
