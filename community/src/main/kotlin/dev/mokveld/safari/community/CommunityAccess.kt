package dev.mokveld.safari.community

import io.ktor.http.Url
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class CommunityUnauthorizedException : Exception("Community access was rejected")
class CommunityRateLimitedException(val retryAt: Instant) : Exception("Community requests are rate limited until $retryAt")

fun validateCommunityEndpoint(baseUrl: String) {
    val url = Url(baseUrl)
    require(url.protocol.name == "https" || (url.protocol.name == "http" && url.host in setOf("127.0.0.1", "localhost", "10.0.2.2")))
    require(url.user.isNullOrEmpty() && url.password.isNullOrEmpty() && url.parameters.isEmpty() && url.fragment.isEmpty())
}

/** Retry-After accepts either delta-seconds or an HTTP date. Persist the resulting Instant. */
fun retryAfterInstant(value: String?, now: Instant): Instant {
    val deadline = runCatching {
        value?.trim()?.toLongOrNull()?.takeIf { it >= 0 }?.let { now + it.seconds }
            ?: value?.let {
                val date = ZonedDateTime.parse(it, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
                Instant.fromEpochSeconds(date.epochSecond, date.nano)
            }
    }.getOrNull() ?: (now + 1.minutes)
    return maxOf(now + 1.seconds, deadline)
}
