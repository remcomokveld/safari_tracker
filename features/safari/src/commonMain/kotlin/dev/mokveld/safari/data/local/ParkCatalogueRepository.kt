package dev.mokveld.safari.data.local

import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.community.CatalogueTransport
import dev.mokveld.safari.community.ParkCatalogue
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A whole validated snapshot commits before it becomes visible. No sighting/draft storage is
 * modified.
 */
@Inject
@SingleIn(AppScope::class)
class ParkCatalogueRepository(
    provider: DataStoreProvider,
    @ApplicationScope scope: CoroutineScope,
) {
    private val store = provider.get(Spec)
    private val writes = Mutex()
    private val state by lazy { MutableStateFlow(BundledParkCatalogue.value) }
    val catalogue: StateFlow<ParkCatalogue>
        get() = state.asStateFlow()

    init {
        scope.launch { current() }
    }

    /**
     * Offline read barrier: consult durable cache before selecting animals or resolving saved IDs.
     */
    suspend fun current(): ParkCatalogue {
        BundledParkCatalogue.load()
        val cached =
            try {
                select(store.data.first())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                BundledParkCatalogue.value
            }
        state.update { previous -> if (cached.revision > previous.revision) cached else previous }
        return state.value
    }

    suspend fun refresh(transport: CatalogueTransport): Boolean {
        val previous = current()
        val candidate = transport.downloadCatalogue(previous.revision) ?: return false
        return writes.withLock {
            val latest = current()
            if (candidate.revision < latest.revision) return@withLock false
            candidate.validate(latest)
            if (candidate.revision == latest.revision) return@withLock false
            val persisted = store.updateData { existing ->
                val durable = select(existing)
                val effective = if (durable.revision > latest.revision) durable else latest
                candidate.validate(effective)
                candidate
            }
            state.value = checkNotNull(persisted)
            true
        }
    }

    private fun select(cached: ParkCatalogue?): ParkCatalogue {
        val bundled = BundledParkCatalogue.value
        return cached?.validate(bundled) ?: bundled
    }

    private object Spec : DataStoreProvider.Spec<ParkCatalogue> {
        override val fileName = "park-catalogue"
        override val serializer = ParkCatalogue.serializer()
    }
}
