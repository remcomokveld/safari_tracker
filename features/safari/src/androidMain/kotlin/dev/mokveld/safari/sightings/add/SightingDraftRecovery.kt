package dev.mokveld.safari.sightings.add

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.safari.demo.LocalSafariState
import dev.mokveld.safari.demo.LocalSightingScope
import dev.mokveld.safari.overview.LocalSafariGraph
import kotlinx.coroutines.CancellationException

/** A fresh launch can recover a durable draft even without an Android saved-state bundle. */
@Composable
fun SightingDraftRecovery(openDraft: () -> Unit) {
    val state = LocalSafariState.current
    val scope = LocalSightingScope.current
    val active by state.activeSafari.collectAsStateWithLifecycle()
    val graph = LocalSafariGraph.current
    val repository = graph.experienceRepository
    val photoStore = LocalSightingPhotoStore.current
    val key = active?.startedAt?.let { "$scope:$it" }
    var attemptedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val open = rememberUpdatedState(openDraft)
    LaunchedEffect(key) {
        val current = key ?: return@LaunchedEffect
        if (attemptedKey != current) {
            try {
                val draft = repository.loadDraft(current)
                attemptedKey = current
                if (draft != null) {
                    if (state.isSightingSaved(draft.operationId)) {
                        repository.clearDraft(current, draft.operationId)
                        draft.photo?.let { photoStore.release(it) }
                    } else if (draft.reopenOnLaunch) open.value()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                attemptedKey = current
            }
        }
    }
}
