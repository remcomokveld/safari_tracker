package dev.mokveld.safari.server

import dev.mokveld.safari.community.PublicSighting
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.nio.file.Path
import kotlin.time.Duration.Companion.seconds

fun Application.communityModule(store: CommunityStore) {
    install(ContentNegotiation) { json() }
    routing {
        post("/v1/sightings") {
            try {
                val length = call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                require(length != null && length in 1..4096)
                val sighting = call.receive<PublicSighting>()
                val result = withContext(Dispatchers.IO) { store.publish(sighting) }
                val status = when (result) {
                    CommunityStore.Publication.Created -> HttpStatusCode.Created
                    CommunityStore.Publication.Duplicate -> HttpStatusCode.OK
                    CommunityStore.Publication.Conflict -> HttpStatusCode.Conflict
                }
                call.respondText("{}", ContentType.Application.Json, status)
            } catch (_: IllegalArgumentException) {
                call.respondText("Invalid public sighting metadata", status = HttpStatusCode.BadRequest)
            } catch (_: BadRequestException) {
                call.respondText("Invalid public sighting metadata", status = HttpStatusCode.BadRequest)
            }
        }
        get("/v1/sightings") {
            val after = call.request.queryParameters["after"]?.toLongOrNull() ?: if ("after" in call.request.queryParameters) -1 else 0
            val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: if ("limit" in call.request.queryParameters) -1 else 100
            if (after < 0 || limit !in 1..100) {
                call.respondText("Invalid cursor or limit", status = HttpStatusCode.BadRequest)
            } else {
                call.respond(withContext(Dispatchers.IO) { store.changes(after, limit) })
            }
        }
    }
}

/** Loopback only. Port zero supports isolated socket integration tests. */
class LocalCommunityServer(database: Path, port: Int = 8787) : AutoCloseable {
    private val server = embeddedServer(Netty, host = "127.0.0.1", port = port) {
        communityModule(CommunityStore(database))
    }.start(wait = false)

    val port: Int = runBlocking { server.engine.resolvedConnectors().single().port }

    override fun close() { server.stop(1.seconds.inWholeMilliseconds, 5.seconds.inWholeMilliseconds) }
}

fun main(args: Array<String>) {
    require(args.size <= 2) { "Usage: server [database-path] [port]" }
    val database = Path.of(args.getOrElse(0) { "community.sqlite" })
    val port = args.getOrNull(1)?.toInt() ?: 8787
    require(port in 1..65535)
    embeddedServer(Netty, host = "127.0.0.1", port = port) {
        communityModule(CommunityStore(database))
    }.start(wait = true)
}
