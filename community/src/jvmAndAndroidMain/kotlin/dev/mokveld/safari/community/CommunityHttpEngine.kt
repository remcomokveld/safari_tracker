package dev.mokveld.safari.community

import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.engine.okhttp.OkHttp

internal actual fun communityHttpEngine(): HttpClientEngineFactory<*> = OkHttp
