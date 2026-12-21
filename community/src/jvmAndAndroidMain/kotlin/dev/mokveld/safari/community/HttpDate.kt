package dev.mokveld.safari.community

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.time.Instant

internal actual fun parseHttpDate(value: String): Instant? = runCatching {
    val date = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
    Instant.fromEpochSeconds(date.epochSecond, date.nano)
}.getOrNull()
