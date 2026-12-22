package dev.mokveld.foundation.common.network

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

@ContributesTo(AppScope::class)
interface NetworkClientContributor {
    @Provides
    @SingleIn(AppScope::class)
    fun networkClient(interceptor: FakeNetworkOperationInterceptor): HttpClient =
        HttpClient(OkHttp) {
            engine { addInterceptor(interceptor) }
        }
}
