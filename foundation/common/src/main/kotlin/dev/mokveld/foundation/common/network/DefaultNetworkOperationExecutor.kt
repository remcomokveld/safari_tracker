@file:OptIn(ExperimentalSerializationApi::class)

package dev.mokveld.foundation.common.network

import dev.mokveld.foundation.common.config.ConfigurationRepository
import dev.mokveld.foundation.common.config.createConfigurationSpec
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import inc.dna.coroutines.currentDispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultNetworkOperationExecutor(
    private val configurationRepository: ConfigurationRepository,
    private val interceptor: FakeNetworkOperationInterceptor,
) : NetworkOperation.Executor {

    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .addInterceptor(interceptor)
        .build()

    override suspend fun <INPUT, OUTPUT> execute(
        operation: NetworkOperation<INPUT, OUTPUT>,
        input: INPUT
    ): OUTPUT {
        val config = configurationRepository.get(NetworkConfig.spec)
        val operationConfig = config.operations[operation.id]
            ?: error("No network config was defined for operation with id: ${operation.id}")
        val url = checkNotNull(config.baseUrl.toHttpUrl().newBuilder(operationConfig.href))
            .build()
        val request = Request.Builder().url(url).method(operationConfig.method, null).build()
        return withContext(currentDispatchers().io) {
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "Network request failed" }
                response.body.byteStream().buffered()
                    .use { json.decodeFromStream(operation.responseBodyDeserializer, it) }
            }
        }
    }
}

@Serializable
data class NetworkConfig(
    val baseUrl: String,
    val operations: Map<String, Operation>
) {
    @Serializable
    data class Operation(
        val href: String,
        val method: String,
        val headers: Map<String, String> = emptyMap()
    )

    companion object {
        val spec = createConfigurationSpec<NetworkConfig>("network")
    }
}
