package dev.mokveld.foundation.common.coroutines

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.currentCoroutineContext

suspend fun currentInstant(): Instant {
    return currentCoroutineContext()[InstantSourceContextElement.Key]?.clock?.now()
        ?: Clock.System.now()
}

internal class InstantSourceContextElement(val clock: Clock) :
    AbstractCoroutineContextElement(Key) {
    object Key : CoroutineContext.Key<InstantSourceContextElement>
}
