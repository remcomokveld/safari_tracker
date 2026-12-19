package dev.mokveld.safari.community

import android.content.Context
import android.content.SharedPreferences
import dev.mokveld.features.safari.BuildConfig
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlin.time.Clock

/** Private debug-only diagnostics. Never retain exception messages, tokens, bodies or coordinates. */
internal object CommunitySyncDiagnostics {
    private fun preferences(context: Context) = context.getSharedPreferences("community-sync-diagnostics", Context.MODE_PRIVATE)

    fun observe(context: Context) = if (!BuildConfig.DEBUG) flowOf<String?>(null) else callbackFlow {
        val preferences = preferences(context)
        fun report() { trySend("HTTPS diagnostics 2 · OkHttp\n" + (preferences.getString("result", null) ?: "No attempt recorded by this build.")) }
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> report() }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        report()
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun record(context: Context, stage: String, endpoint: String, attempt: Int, failure: Exception? = null) {
        if (!BuildConfig.DEBUG) return
        val host = runCatching { java.net.URI(endpoint).host }.getOrNull() ?: "unknown host"
        val detail = failure?.let(::safeSyncFailure) ?: "Completed"
        preferences(context).edit().putString("result", "${Clock.System.now()}\n$host · attempt ${attempt + 1}\n$stage: $detail").commit()
    }
}

internal fun safeSyncFailure(failure: Exception): String {
    val causes = generateSequence<Throwable>(failure) { it.cause }.take(4).joinToString(" <- ") { it.javaClass.name }
    // Only this transport-generated, fixed-format HTTP status may be extracted from a message.
    val status = failure.message?.takeIf { it.matches(Regex("Community HTTP [0-9]{3}")) }
    val frames = failure.stackTrace.take(3).joinToString("\n")
    return listOfNotNull(status, causes, frames).joinToString("\n")
}
