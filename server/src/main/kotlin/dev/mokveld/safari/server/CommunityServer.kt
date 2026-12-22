package dev.mokveld.safari.server

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.community.ParkCatalogue
import dev.mokveld.safari.community.PublicSighting
import dev.mokveld.safari.community.SightingConfirmation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.bearer
import io.ktor.server.auth.principal
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import io.ktor.server.plugins.ratelimit.rateLimit
import io.ktor.server.request.path
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import java.nio.file.Files
import java.nio.file.Path
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val uploadLimit = RateLimitName("tester-uploads")
private val downloadLimit = RateLimitName("tester-downloads")

fun Application.communityModule(
    store: CommunityStore,
    catalogue: ParkCatalogue = BundledParkCatalogue.value,
    access: TesterAccess = TesterAccess.denyAll(),
    limits: TesterRateLimits = TesterRateLimits(),
) {
    catalogue.validate(BundledParkCatalogue.value)
    install(ContentNegotiation) { json() }
    install(Authentication) {
        bearer("tester") {
            realm = "Safari Tracker testers"
            authenticate { credential ->
                withContext(Dispatchers.IO) { access.authenticate(credential.token) }
                    ?.let(::UserIdPrincipal)
            }
        }
    }
    install(RateLimit) {
        global {
            rateLimiter(limits.admission.requests, limits.admission.refillPeriod)
            requestWeight { call, _ -> if (call.request.path() == "/health") 0 else 1 }
        }
        register(uploadLimit) {
            rateLimiter(limits.uploads.requests, limits.uploads.refillPeriod)
            requestKey { call -> checkNotNull(call.principal<UserIdPrincipal>()).name }
        }
        register(downloadLimit) {
            rateLimiter(limits.downloads.requests, limits.downloads.refillPeriod)
            requestKey { call -> checkNotNull(call.principal<UserIdPrincipal>()).name }
        }
    }
    routing {
        // Liveness only, independent of tester credentials and API rate limits.
        get("/health") { call.respondText("ok") }
        route("/v1") {
            authenticate("tester") {
                rateLimit(downloadLimit) { downloads(store, catalogue) }
                rateLimit(uploadLimit) { uploads(store) }
            }
        }
    }
}

private fun Route.downloads(store: CommunityStore, catalogue: ParkCatalogue) {
    get("/parks/ZAF-KNP/catalogue") {
        val requested = call.request.queryParameters["afterRevision"]
        val revision = requested?.toLongOrNull()
        when {
            requested != null && (revision == null || revision < 0) ->
                call.respondText("Invalid catalogue revision", status = HttpStatusCode.BadRequest)
            revision == catalogue.revision -> call.respond(HttpStatusCode.NoContent)
            else -> call.respond(catalogue)
        }
    }
    get("/confirmations") {
        val after =
            call.request.queryParameters["after"]?.toLongOrNull()
                ?: if ("after" in call.request.queryParameters) -1 else 0
        val limit =
            call.request.queryParameters["limit"]?.toIntOrNull()
                ?: if ("limit" in call.request.queryParameters) -1 else 100
        if (after < 0 || limit !in 1..100)
            call.respondText("Invalid cursor or limit", status = HttpStatusCode.BadRequest)
        else call.respond(withContext(Dispatchers.IO) { store.confirmationChanges(after, limit) })
    }
    get("/sightings") {
        val after =
            call.request.queryParameters["after"]?.toLongOrNull()
                ?: if ("after" in call.request.queryParameters) -1 else 0
        val limit =
            call.request.queryParameters["limit"]?.toIntOrNull()
                ?: if ("limit" in call.request.queryParameters) -1 else 100
        if (after < 0 || limit !in 1..100) {
            call.respondText("Invalid cursor or limit", status = HttpStatusCode.BadRequest)
        } else {
            call.respond(withContext(Dispatchers.IO) { store.changes(after, limit) })
        }
    }
}

private fun Route.uploads(store: CommunityStore) {
    post("/confirmations") {
        try {
            val length = call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            require(length != null && length in 1..4096)
            val value = call.receive<SightingConfirmation>()
            val reporter = checkNotNull(call.principal<UserIdPrincipal>()).name
            val result = withContext(Dispatchers.IO) { store.publishConfirmation(value, reporter) }
            val status =
                when (result) {
                    CommunityStore.ConfirmationPublication.Created -> HttpStatusCode.Created
                    CommunityStore.ConfirmationPublication.Duplicate -> HttpStatusCode.OK
                    CommunityStore.ConfirmationPublication.Conflict -> HttpStatusCode.Conflict
                    CommunityStore.ConfirmationPublication.UnknownSighting ->
                        HttpStatusCode.NotFound
                }
            call.respondText("{}", ContentType.Application.Json, status)
        } catch (_: IllegalArgumentException) {
            call.respondText("Invalid sighting confirmation", status = HttpStatusCode.BadRequest)
        } catch (_: BadRequestException) {
            call.respondText("Invalid sighting confirmation", status = HttpStatusCode.BadRequest)
        }
    }
    post("/sightings") {
        try {
            val length = call.request.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            require(length != null && length in 1..4096)
            val sighting = call.receive<PublicSighting>()
            val result = withContext(Dispatchers.IO) { store.publish(sighting) }
            val status =
                when (result) {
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
}

/** Loopback only. Port zero supports isolated socket integration tests. */
class LocalCommunityServer(
    database: Path,
    port: Int = 8787,
    catalogue: ParkCatalogue = BundledParkCatalogue.value,
    access: TesterAccess = TesterAccess.denyAll(),
    limits: TesterRateLimits = TesterRateLimits(),
) : AutoCloseable {
    private val server =
        embeddedServer(Netty, host = "127.0.0.1", port = port) {
                communityModule(CommunityStore(database), catalogue, access, limits)
            }
            .start(wait = false)

    val port: Int = runBlocking { server.engine.resolvedConnectors().single().port }

    override fun close() {
        server.stop(1.seconds.inWholeMilliseconds, 5.seconds.inWholeMilliseconds)
    }
}

fun main(args: Array<String>) {
    if (args.firstOrNull() in setOf("issue-token", "revoke-token")) {
        TesterTokenCommand.run(args)
        return
    }
    val config = ServerConfiguration.from(args)
    val baseline = runBlocking { BundledParkCatalogue.load() }
    val catalogue =
        config.catalogue
            ?.let { Json.decodeFromString<ParkCatalogue>(Files.readString(it)) }
            ?.validate(baseline) ?: baseline
    TesterAccessBootstrap.initialize(config.testerTokens, System.getenv("TESTER_BOOTSTRAP_JSON"))
    val access = TesterAccess.fromFile(config.testerTokens)
    val store = CommunityStore(config.database)
    embeddedServer(Netty, host = config.bindHost, port = config.port) {
            communityModule(store, catalogue, access)
        }
        .start(wait = true)
}
