package dev.mokveld.safari

import android.content.Context
import dev.mokveld.safari.community.CommunityAccessRepository
import dev.mokveld.safari.community.CommunityJobs
import kotlinx.coroutines.CancellationException
import java.io.File

/** One-time personal debug build provisioning; manual settings and paused credentials win. */
internal object BuildCommunityAccess {
    suspend fun provision(context: Context, repository: CommunityAccessRepository) {
        val token = BuildConfig.COMMUNITY_TESTER_TOKEN
        if (token.isBlank()) return
        val marker = File(context.noBackupFilesDir, "community-build-access-provisioned")
        try {
            if (marker.exists()) return
            repository.configureIfAbsent(CommunityJobs.endpoint(context), token)
            // Kept outside backup, like the encrypted credentials. Clearing access stays cleared.
            check(marker.createNewFile() || marker.exists())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Device key/storage failures must never prevent local recording. Retry next launch.
        }
    }
}
