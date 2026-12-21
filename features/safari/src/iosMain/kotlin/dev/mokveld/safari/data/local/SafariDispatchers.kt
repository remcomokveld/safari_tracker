package dev.mokveld.safari.data.local

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

internal actual val safariIoDispatcher: CoroutineDispatcher = Dispatchers.Default
