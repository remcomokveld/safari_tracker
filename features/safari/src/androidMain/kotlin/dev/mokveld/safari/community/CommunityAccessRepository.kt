package dev.mokveld.safari.community

import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.util.UUID
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CommunityAccessStatus(
    val endpoint: String? = null,
    val generation: String? = null,
    val paused: Boolean = false,
    val retryNotBefore: Instant? = null,
)

/**
 * No bearer token is exposed in observable status or logs. All state changes commit before
 * publication.
 */
@Inject
@SingleIn(AppScope::class)
class CommunityAccessRepository(
    private val store: CommunityAccessStore,
    @ApplicationScope scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private var loaded = false
    private var access: StoredCommunityAccess? = null
    private val state = MutableStateFlow(CommunityAccessStatus())
    val status = state.asStateFlow()

    init {
        scope.launch { current() }
    }

    suspend fun current(): StoredCommunityAccess? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                load()
                access
            }
        }

    suspend fun configure(endpoint: String, token: String) =
        withContext(Dispatchers.IO) {
            val next = validatedAccess(endpoint, token)
            mutex.withLock { save(next) }
        }

    /** Build defaults may seed access once, but never replace manual settings or reset a pause. */
    suspend fun configureIfAbsent(endpoint: String, token: String) =
        withContext(Dispatchers.IO) {
            val next = validatedAccess(endpoint, token)
            mutex.withLock {
                load()
                if (access == null) save(next)
            }
        }

    private fun validatedAccess(endpoint: String, token: String): StoredCommunityAccess {
        val base = endpoint.trim().trimEnd('/')
        val bearer = token.trim()
        require(base.length <= 2048)
        validateCommunityEndpoint(base)
        require(bearer.matches(Regex("[A-Za-z0-9_-]{43,128}"))) { "Invalid tester token" }
        return StoredCommunityAccess(base, bearer, UUID.randomUUID().toString())
    }

    suspend fun clear() = withContext(Dispatchers.IO) { mutex.withLock { save(null) } }

    suspend fun pause(generation: String) = change(generation) { it.copy(paused = true) }

    suspend fun defer(generation: String, until: Instant) =
        change(generation) {
            it.copy(retryNotBefore = maxOf(it.retryNotBefore ?: until, until))
        }

    suspend fun clearDelay(generation: String) =
        change(generation) { it.copy(retryNotBefore = null) }

    private suspend fun change(
        generation: String,
        transform: (StoredCommunityAccess) -> StoredCommunityAccess,
    ) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                load()
                val previous = access
                if (previous != null && previous.generation == generation) {
                    val next = transform(previous)
                    if (next != previous) save(next)
                }
            }
        }

    private suspend fun load() {
        if (loaded) return
        val stored =
            try {
                store.read()?.also {
                    validateCommunityEndpoint(it.endpoint)
                    require(it.token.matches(Regex("[A-Za-z0-9_-]{43,128}")))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } // Unreadable credentials fail closed; local recording is unaffected.
        access = stored
        loaded = true
        publish()
    }

    private suspend fun save(value: StoredCommunityAccess?) {
        store.write(value)
        access = value
        loaded = true
        publish()
    }

    private fun publish() {
        state.value =
            access?.let {
                CommunityAccessStatus(it.endpoint, it.generation, it.paused, it.retryNotBefore)
            } ?: CommunityAccessStatus()
    }
}
