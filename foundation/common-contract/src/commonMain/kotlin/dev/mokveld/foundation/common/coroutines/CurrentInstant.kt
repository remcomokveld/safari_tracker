package dev.mokveld.foundation.common.coroutines

import kotlinx.coroutines.currentCoroutineContext
import kotlin.time.Instant
import kotlin.time.Clock
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

suspend fun currentInstant(): Instant {
    return currentCoroutineContext()[InstantSourceContextElement.Key]?.clock?.now()
        ?: Clock.System.now()
}

internal class InstantSourceContextElement(val clock: Clock) :
    AbstractCoroutineContextElement(Key) {
    object Key : CoroutineContext.Key<InstantSourceContextElement>
}