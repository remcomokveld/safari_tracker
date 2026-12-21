package dev.mokveld.safari.community

import android.content.Context

/** Application-owned provisioning of community access for the current variant. */
interface CommunityProvisioning {
    suspend fun provision(context: Context, repository: CommunityAccessRepository)
}
