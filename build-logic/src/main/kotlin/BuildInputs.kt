import java.net.URI
import java.util.Properties
import org.gradle.api.Project

fun Project.stringValue(
    name: String,
    defaultValue: String = "",
    pattern: Regex? = null,
    secureUrl: Boolean = false,
): String {
    val local =
        providers
            .fileContents(
                layout.projectDirectory.file(relativePath(rootDir.resolve("local.properties"))),
            )
            .asText
            .orElse("")
            .map { text ->
                Properties().apply { load(text.reader()) }.getProperty(name, defaultValue)
            }
    val value =
        providers
            .gradleProperty(name)
            .orElse(providers.environmentVariable(name))
            .orElse(local)
            .get()
            .trim()
    require(pattern == null || pattern.matches(value)) { "$name contains unsupported characters" }
    if (secureUrl) {
        val uri = URI(value)
        require(
            uri.scheme == "https" ||
                uri.scheme == "http" && uri.host in listOf("localhost", "127.0.0.1", "10.0.2.2"),
        ) {
            "$name requires HTTPS outside local development"
        }
        require(
            uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null,
        ) {
            "$name must be a URL without credentials, query or fragment"
        }
    }
    return value
}

fun Project.selectedAbi(): String? =
    providers.gradleProperty("safari.abi").orNull?.also {
        require(it in setOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")) {
            "Unsupported safari.abi '$it'. Use armeabi-v7a, arm64-v8a, x86 or x86_64; omit the property for all ABIs."
        }
    }
