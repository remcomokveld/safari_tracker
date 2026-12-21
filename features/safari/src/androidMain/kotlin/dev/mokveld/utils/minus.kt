package dev.mokveld.utils

import java.time.Instant
import kotlin.time.toKotlinDuration
import java.time.Duration as JavaDuration

operator fun Instant.minus(other: Instant) = JavaDuration.between(other, this).toKotlinDuration()