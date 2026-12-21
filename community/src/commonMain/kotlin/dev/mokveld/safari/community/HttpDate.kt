package dev.mokveld.safari.community

import kotlinx.datetime.format.DateTimeComponents
import kotlinx.datetime.parse
import kotlin.time.Instant

internal fun parseHttpDate(value: String): Instant? =
    runCatching { Instant.parse(value, DateTimeComponents.Formats.RFC_1123) }.getOrNull()
