package dev.mokveld.foundation.common.resources

import dev.mokveld.foundation.common.AndroidResourceReader
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import java.io.File
import java.util.Properties

@Inject
@ContributesBinding(AppScope::class, replaces = [AndroidResourceReader::class])
class TestResourceReader : ResourceReader {
    override suspend fun read(assetName: String): String {
        val properties =
            Properties().apply {
                checkNotNull(this@TestResourceReader.javaClass.classLoader) {
                        "classloader is null"
                    }
                    .getResourceAsStream("com/android/tools/test_config.properties")
                    .buffered()
                    .use { load(it) }
            }
        return File(properties.getProperty("android_merged_assets")).resolve(assetName).readText()
    }
}
