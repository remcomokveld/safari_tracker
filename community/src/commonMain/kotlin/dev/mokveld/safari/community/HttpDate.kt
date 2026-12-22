package dev.mokveld.safari.community

import kotlin.time.Instant
import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.parse

internal fun parseHttpDate(value: String): Instant? = runCatching {
    Instant.parse(value, DateTimeComponents.Formats.RFC_1123)
}
    .getOrNull()
