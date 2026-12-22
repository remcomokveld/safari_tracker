package dev.mokveld.safari.community

import android.content.Context
import android.util.Log
import dev.mokveld.safari.overview.SafariGraph
import dev.mokveld.safari.transfers.*
import java.security.cert.CertificateException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Clock
import kotlinx.coroutines.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** Transfer policy and HTTP execution have no WorkManager dependency. */
class CommunityTransfers private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val attempts = AtomicInteger()
    private val execution = TransferExecution(scope) { execute(attempts.getAndIncrement()) }
    internal val state
        get() = execution.state

    fun setForeground(value: Boolean) = execution.setForeground(value)

    fun request() = execution.request()

    internal suspend fun fromBackground() = execution.fromBackground()

    private suspend fun execute(attempt: Int): TransferOutcome {
        if (!CommunityJobs.enabled(context)) return TransferOutcome.Complete
        val graph = (context as SafariGraph.Owner).safariGraph
        val credentials = graph.communityAccessRepository
        val access = credentials.current() ?: return TransferOutcome.Complete
        if (access.paused) return TransferOutcome.Complete
        if (access.retryNotBefore?.let { Clock.System.now() < it } == true)
            return TransferOutcome.Retry
        return try {
            val sync = graph.safariDataSource.communitySync
            var catalogueFailed = false
            HttpCommunityTransport(access.endpoint, access.token).use { transport ->
                try {
                    graph.parkCatalogueRepository.refresh(transport)
                } catch (limited: CommunityRateLimitedException) {
                    throw limited
                } catch (denied: CommunityUnauthorizedException) {
                    throw denied
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    logSyncFailure(context, "Catalogue refresh", failure)
                    CommunitySyncDiagnostics.record(
                        context,
                        "Catalogue refresh",
                        access.endpoint,
                        attempt,
                        failure,
                    )
                    catalogueFailed = true
                }
                communityTransferPass(
                    sightings = { sync.sync(transport) },
                    confirmations = { graph.safariDataSource.confirmations.sync(transport) },
                )
            }
            credentials.clearDelay(access.generation)
            if (!catalogueFailed)
                CommunitySyncDiagnostics.record(context, "Community sync", access.endpoint, attempt)
            if (!catalogueFailed && sync.pendingCount().first() == 0L) TransferOutcome.Complete
            else TransferOutcome.Retry
        } catch (limited: CommunityRateLimitedException) {
            CommunitySyncDiagnostics.record(
                context,
                "Rate limited",
                access.endpoint,
                attempt,
                limited,
            )
            credentials.defer(access.generation, limited.retryAt)
            TransferOutcome.Retry
        } catch (denied: CommunityUnauthorizedException) {
            CommunitySyncDiagnostics.record(
                context,
                "Access rejected",
                access.endpoint,
                attempt,
                denied,
            )
            credentials.pause(access.generation)
            TransferOutcome.Complete
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            logSyncFailure(context, "Community sync", failure)
            CommunitySyncDiagnostics.record(
                context,
                "Community sync",
                access.endpoint,
                attempt,
                failure,
            )
            TransferOutcome.Retry
        }
    }

    companion object {
        private var instance: CommunityTransfers? = null

        @Synchronized
        fun get(context: Context): CommunityTransfers =
            instance ?: CommunityTransfers(context.applicationContext).also { instance = it }
    }
}

/** Debug diagnostics include types and frames only, never request headers, tokens or bodies. */
private fun logSyncFailure(context: Context, stage: String, failure: Exception) {
    if (!developmentMode(context)) return
    val causes =
        generateSequence<Throwable>(failure) { it.cause }
            .take(4)
            .joinToString(" <- ") { it.javaClass.name }
    val reason =
        if (
            failure is CertificateException &&
                failure.message ==
                    "Domain specific configurations require that hostname aware checkServerTrusted(X509Certificate[], String, String) is used"
        ) {
            " (Android requires hostname-aware certificate validation)"
        } else ""
    Log.w(
        "CommunitySync",
        "$stage failed: $causes$reason\n${failure.stackTrace.take(12).joinToString("\n")}",
    )
}
