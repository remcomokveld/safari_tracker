package dev.mokveld.foundation.common.coroutines

import kotlinx.coroutines.currentCoroutineContext
import java.time.Instant
import java.time.InstantSource
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

suspend fun currentInstant(): Instant {
    return currentCoroutineContext()[InstantSourceContextElement.Key]?.clock?.instant()
        ?: Instant.now()
}

internal class InstantSourceContextElement(val clock: InstantSource) :
    AbstractCoroutineContextElement(Key) {
    object Key : CoroutineContext.Key<InstantSourceContextElement>
}