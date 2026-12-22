package dev.mokveld.safari.community

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, replaces = [AndroidCommunityAccessStore::class])
class TestCommunityAccessStore : CommunityAccessStore {
    private var value: StoredCommunityAccess? = null

    override suspend fun read() = value

    override suspend fun write(value: StoredCommunityAccess?) {
        this.value = value
    }
}
