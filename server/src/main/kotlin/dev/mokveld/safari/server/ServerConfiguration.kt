package dev.mokveld.safari.server

import java.nio.file.Path

/** Loopback defaults for local runs; the container explicitly sets a public bind address. */
data class ServerConfiguration(
    val bindHost: String,
    val port: Int,
    val database: Path,
    val catalogue: Path?,
    val testerTokens: Path = Path.of("testers.json"),
) {
    companion object {
        fun from(
            args: Array<String>,
            environment: Map<String, String> = System.getenv(),
        ): ServerConfiguration {
            require(args.size <= 3) { "Usage: server [database-path] [port] [catalogue-json-path]" }
            val host = environment["BIND_HOST"] ?: "127.0.0.1"
            require(host.isNotBlank()) { "BIND_HOST must not be blank" }
            val portValue = args.getOrNull(1) ?: environment["PORT"] ?: "8787"
            val port = portValue.toIntOrNull()
            require(port != null && port in 1..65535) {
                "PORT must be an integer between 1 and 65535"
            }
            val database = args.getOrNull(0) ?: environment["DATABASE_PATH"] ?: "community.sqlite"
            require(database.isNotBlank()) { "DATABASE_PATH must not be blank" }
            val catalogue = args.getOrNull(2) ?: environment["CATALOGUE_PATH"]
            val testerTokens = environment["TESTER_TOKENS_PATH"] ?: "testers.json"
            require(testerTokens.isNotBlank()) { "TESTER_TOKENS_PATH must not be blank" }
            return ServerConfiguration(
                host,
                port,
                Path.of(database),
                catalogue?.takeIf { it.isNotBlank() }?.let(Path::of),
                Path.of(testerTokens),
            )
        }
    }
}
