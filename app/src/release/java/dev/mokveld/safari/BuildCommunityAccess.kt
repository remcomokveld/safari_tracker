package dev.mokveld.safari

import android.content.Context
import dev.mokveld.safari.community.CommunityAccessRepository

internal class BuildCommunityAccess(@Suppress("UNUSED_PARAMETER") token: String) : CommunityProvisioning {
    override suspend fun provision(context: Context, repository: CommunityAccessRepository) = Unit
}
