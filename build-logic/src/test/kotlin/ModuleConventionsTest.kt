import java.io.File
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModuleConventionsTest {
    @Test
    fun `each module declares one convention plugin`() {
        val root = File(System.getProperty("conventions.repo"))
        val moduleRoots =
            listOf("app", "community", "developer-tools", "features", "foundation", "server")
        val scripts = moduleRoots.flatMap { name ->
            root
                .resolve(name)
                .walkTopDown()
                .onEnter { it.name !in setOf("build", ".gradle", ".kotlin") }
                .filter {
                    it.isFile && it.name in setOf("build.gradle.kts", "server-build.gradle.kts")
                }
                .toList()
        }
        assertTrue(scripts.isNotEmpty(), "No module build scripts found")
        val pluginBlock = Regex("""plugins\s*\{([^}]*)}""")
        val convention = Regex("""\s*id\("convention-[^"]+"\)\s*""")
        scripts.forEach { script ->
            val block = pluginBlock.find(script.readText())?.groupValues?.get(1)
            assertTrue(
                block != null && convention.matches(block),
                "${script.relativeTo(root)} must declare exactly one convention plugin",
            )
        }
    }
}
