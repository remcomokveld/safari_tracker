package dev.mokveld.safari.data.local

import app.cash.sqldelight.async.coroutines.awaitAsList

/** Older acknowledged records have no proof of authorship and must not be merged by value. */

internal suspend fun recoverPendingIdentities(database: SafariDatabase) {
    database.transaction {
        val linked = database.communityQueries.identityLinks().awaitAsList()
        val locals = database.safariQueries.identityCandidates().awaitAsList()
            .filter { row -> linked.none { it.localRowId == row.localRowId } }
        val pending = database.communityQueries.identityRecoveryPending().awaitAsList()
            .filter { row -> linked.none { it.publicId == row.id } }
        for (outgoing in pending) {
            val candidates = locals.filter { it.time == outgoing.observedAt && it.animalId == outgoing.speciesId &&
                it.location.lat == outgoing.latitude && it.location.long == outgoing.longitude }
            val duplicates = pending.count { it.observedAt == outgoing.observedAt && it.speciesId == outgoing.speciesId &&
                it.latitude == outgoing.latitude && it.longitude == outgoing.longitude }
            if (candidates.size == 1 && duplicates == 1) {
                database.communityQueries.linkIdentity(candidates.single().localRowId, outgoing.id)
            }
        }
    }
}
