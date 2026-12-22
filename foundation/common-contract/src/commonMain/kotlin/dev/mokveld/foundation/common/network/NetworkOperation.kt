package dev.mokveld.foundation.common.network

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy

interface NetworkOperation<INPUT, OUTPUT> {

    val id: String

    val requestBodySerializer: SerializationStrategy<INPUT>

    val responseBodyDeserializer: DeserializationStrategy<OUTPUT>

    fun extractTemplates(input: INPUT): Map<String, String> = emptyMap()

    interface Executor {
        suspend fun <INPUT, OUTPUT> execute(
            operation: NetworkOperation<INPUT, OUTPUT>,
            input: INPUT,
        ): OUTPUT

        suspend fun <OUTPUT> execute(operation: NetworkOperation<Unit, OUTPUT>): OUTPUT =
            execute(operation, Unit)
    }
}
