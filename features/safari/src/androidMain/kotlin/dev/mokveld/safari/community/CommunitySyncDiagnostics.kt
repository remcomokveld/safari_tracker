package dev.mokveld.safari.community

import android.content.Context
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.safari.overview.SafariGraph
import java.net.URI
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.serialization.builtins.serializer

internal class CommunityDiagnosticStore(provider: DataStoreProvider) {
    private val store = provider.get(Spec)
    val latest
        get() = store.data

    suspend fun record(result: String) {
        store.updateData { result }
    }

    private object Spec : DataStoreProvider.Spec<String> {
        override val fileName = "community-sync-diagnostics"
        override val serializer = String.serializer()
        override val backupEnabled = false
    }
}

/** Debug-only, DataStore-backed diagnostics never retain arbitrary exception messages. */
internal object CommunitySyncDiagnostics {
    private fun store(context: Context) =
        CommunityDiagnosticStore(
            (context.applicationContext as SafariGraph.Owner).safariGraph.dataStoreProvider,
        )

    fun observe(context: Context) =
        if (!developmentMode(context)) flowOf<String?>(null)
        else
            store(context)
                .latest
                .map {
                    "HTTPS diagnostics 3 · OkHttp\n" + (it ?: "No attempt recorded by this build.")
                }
                .catch { emit("HTTPS diagnostics 3 · Storage unavailable") }

    suspend fun record(
        context: Context,
        stage: String,
        endpoint: String,
        attempt: Int,
        failure: Exception? = null,
    ) {
        if (!developmentMode(context)) return
        val host = runCatching { URI(endpoint).host }.getOrNull() ?: "unknown host"
        val detail = failure?.let(::safeSyncFailure) ?: "Completed"
        try {
            store(context)
                .record("${Clock.System.now()}\n$host · attempt ${attempt + 1}\n$stage: $detail")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            /* Diagnostic storage must not turn a successful sync into failure. */
        }
    }
}

internal fun safeSyncFailure(failure: Exception): String {
    val causes =
        generateSequence<Throwable>(failure) { it.cause }
            .take(4)
            .joinToString(" <- ") { it.javaClass.name }
    // Only this transport-generated, fixed-format HTTP status may be extracted from a message.
    val status = failure.message?.takeIf { it.matches(Regex("Community HTTP [0-9]{3}")) }
    val frames = failure.stackTrace.take(3).joinToString("\n")
    return listOfNotNull(status, causes, frames).joinToString("\n")
}

internal fun developmentMode(context: Context) =
    (context.applicationContext as SafariGraph.Owner).safariGraph.configuration.developmentMode
