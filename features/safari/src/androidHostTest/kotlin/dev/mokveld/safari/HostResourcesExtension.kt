package dev.mokveld.safari

import dev.mokveld.safari.community.BundledParkCatalogue
import java.io.File
import java.util.Properties
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.ExtensionContext

/** Load the real merged catalogue assets without requiring Android instrumentation in JVM tests. */
class HostResourcesExtension : BeforeAllCallback {
    override fun beforeAll(context: ExtensionContext) {
        val loader = checkNotNull(HostResourcesExtension::class.java.classLoader)
        val config =
            Properties().apply {
                checkNotNull(
                        loader.getResourceAsStream(
                            "com/android/tools/test_config.properties",
                        ),
                    )
                    .use(::load)
            }
        val assets = File(checkNotNull(config.getProperty("android_merged_assets")))
        runBlocking {
            BundledParkCatalogue.load { path ->
                File(assets, "composeResources/dev.mokveld.safari.community.resources/$path")
                    .readBytes()
            }
        }
    }
}
