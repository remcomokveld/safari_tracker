package dev.mokveld.utils

import java.time.Duration as JavaDuration
import java.time.Instant
import kotlin.time.toKotlinDuration

operator fun Instant.minus(other: Instant) = JavaDuration.between(other, this).toKotlinDuration()
