package dev.mokveld.foundation.common.config

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.serializer

/**
 * Public API for accessing bundled configuration files that can be patched from remote sources or
 * companion app
 */
interface ConfigurationRepository {
    suspend fun <T : Any> get(spec: ConfigurationSpec<T>): T

    fun <T : Any> getStateFlow(spec: ConfigurationSpec<T>): StateFlow<T?>
}

data class ConfigurationSpec<T : Any>(
    val name: String,
    val deserializer: DeserializationStrategy<T>,
)

inline fun <reified T : Any> createConfigurationSpec(name: String) =
    ConfigurationSpec<T>(name, serializer())
