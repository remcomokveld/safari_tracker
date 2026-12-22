package dev.mokveld.foundation.common.network

import android.app.Application
import dev.zacsweers.metro.Inject
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer
import okio.source

@Inject
class FakeNetworkOperationInterceptor(
    private val application: Application,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val encodedPath = chain.request().url.encodedPath.plus(".json")
        return Response.Builder()
            .request(request = chain.request())
            .code(code = 200)
            .message("OK")
            .protocol(Protocol.HTTP_2)
            .body(
                application.assets
                    .open("fake-responses$encodedPath")
                    .source()
                    .buffer()
                    .asResponseBody("application/json".toMediaType()),
            )
            .build()
    }
}
