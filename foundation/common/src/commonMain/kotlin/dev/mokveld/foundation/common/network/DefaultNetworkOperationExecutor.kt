package dev.mokveld.foundation.common.network

import dev.mokveld.foundation.common.config.ConfigurationRepository
import dev.mokveld.foundation.common.config.createConfigurationSpec
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultNetworkOperationExecutor(
    private val configurationRepository: ConfigurationRepository,
    private val client: HttpClient,
) : NetworkOperation.Executor {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun <INPUT, OUTPUT> execute(
        operation: NetworkOperation<INPUT, OUTPUT>,
        input: INPUT,
    ): OUTPUT {
        val config = configurationRepository.get(NetworkConfig.spec)
        val operationConfig =
            config.operations[operation.id]
                ?: error("No network config was defined for operation with id: ${operation.id}")
        val url = URLBuilder(config.baseUrl).apply { takeFrom(operationConfig.href) }.build()
        val response =
            client.request(url) {
                method = HttpMethod.parse(operationConfig.method)
                headers { operationConfig.headers.forEach { (name, value) -> append(name, value) } }
            }
        check(response.status.value in 200..299) { "Network request failed" }
        return json.decodeFromString(operation.responseBodyDeserializer, response.bodyAsText())
    }
}

@Serializable
data class NetworkConfig(
    val baseUrl: String,
    val operations: Map<String, Operation>,
) {
    @Serializable
    data class Operation(
        val href: String,
        val method: String,
        val headers: Map<String, String> = emptyMap(),
    )

    companion object {
        val spec = createConfigurationSpec<NetworkConfig>("network")
    }
}
