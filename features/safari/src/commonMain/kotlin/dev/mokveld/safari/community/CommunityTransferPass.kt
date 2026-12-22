package dev.mokveld.safari.community

import kotlinx.coroutines.CancellationException

/**
 * A rejected sighting must not starve confirmations, or vice versa. Server backoff/auth stops both.
 */
internal suspend fun communityTransferPass(
    sightings: suspend () -> Unit,
    confirmations: suspend () -> Unit,
) {
    var failure: Exception? = null
    for (pass in listOf(sightings, confirmations)) {
        try {
            pass()
        } catch (limited: CommunityRateLimitedException) {
            throw limited
        } catch (denied: CommunityUnauthorizedException) {
            throw denied
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failure = error
        }
    }
    failure?.let { throw it }
}
