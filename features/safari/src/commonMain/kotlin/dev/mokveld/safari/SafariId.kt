package dev.mokveld.safari

import kotlinx.serialization.Serializable
import kotlin.jvm.JvmInline

@Serializable
@JvmInline
value class SafariId(val id: String)