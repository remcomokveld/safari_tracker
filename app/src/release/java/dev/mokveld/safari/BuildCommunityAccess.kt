package dev.mokveld.safari

import android.content.Context
import dev.mokveld.safari.community.CommunityAccessRepository

internal object BuildCommunityAccess {
    suspend fun provision(context: Context, repository: CommunityAccessRepository) = Unit
}
