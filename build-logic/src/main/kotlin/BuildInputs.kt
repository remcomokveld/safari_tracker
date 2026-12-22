import java.net.URI
import java.util.Properties
import org.gradle.api.Project

fun Project.mapTilerKey(): String {
    val local =
        providers
            .fileContents(
                layout.projectDirectory.file(relativePath(rootDir.resolve("local.properties"))),
            )
            .asText
            .orElse("")
            .map { text ->
                Properties().apply { load(text.reader()) }.getProperty("MAPTILER_API_KEY", "")
            }
    return providers.environmentVariable("MAPTILER_API_KEY").orElse(local).get().trim().also {
        require(it.matches(Regex("[A-Za-z0-9_-]*"))) {
            "MAPTILER_API_KEY contains unsupported characters"
        }
    }
}

fun Project.selectedAbi(): String? =
    providers.gradleProperty("safari.abi").orNull?.also {
        require(it in setOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")) {
            "Unsupported safari.abi '$it'. Use armeabi-v7a, arm64-v8a, x86 or x86_64; omit the property for all ABIs."
        }
    }

fun Project.communityEndpoint(): String =
    providers
        .gradleProperty("SAFARI_COMMUNITY_BASE_URL")
        .orElse("https://safari-community-testing.up.railway.app")
        .get()
        .trim()
        .trimEnd('/')
        .also {
            val uri = URI(it)
            require(
                uri.scheme == "https" ||
                    uri.scheme == "http" &&
                        uri.host in listOf("localhost", "127.0.0.1", "10.0.2.2"),
            ) {
                "Community endpoint requires HTTPS outside local development"
            }
            require(
                uri.host != null &&
                    uri.userInfo == null &&
                    uri.query == null &&
                    uri.fragment == null,
            )
        }

fun Project.communityTesterToken(): String =
    providers.gradleProperty("SAFARI_COMMUNITY_TESTER_TOKEN").orElse("").get().trim().also {
        require(it.isEmpty() || it.matches(Regex("[A-Za-z0-9_-]{43,128}"))) {
            "Invalid community tester token format"
        }
    }
