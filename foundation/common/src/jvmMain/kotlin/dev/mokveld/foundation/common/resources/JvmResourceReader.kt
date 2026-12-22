package dev.mokveld.foundation.common.resources

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
class JvmResourceReader : ResourceReader {
    override suspend fun read(assetName: String): String =
        checkNotNull(javaClass.classLoader.getResourceAsStream(assetName)) {
                "Missing resource $assetName"
            }
            .bufferedReader()
            .use { it.readText() }
}
