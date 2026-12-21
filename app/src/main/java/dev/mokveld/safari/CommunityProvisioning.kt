package dev.mokveld.safari

import android.content.Context
import dev.mokveld.safari.community.CommunityAccessRepository

/** Application-owned provisioning of community access for the current variant. */
interface CommunityProvisioning {
    suspend fun provision(context: Context, repository: CommunityAccessRepository)
}
