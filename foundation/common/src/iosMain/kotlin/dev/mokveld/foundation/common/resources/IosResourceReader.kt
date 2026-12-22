@file:OptIn(ExperimentalForeignApi::class)

package dev.mokveld.foundation.common.resources

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSBundle
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.stringWithContentsOfFile

@Inject
@ContributesBinding(AppScope::class)
class IosResourceReader : ResourceReader {
    override suspend fun read(assetName: String): String {
        val path =
            NSBundle.mainBundle.pathForResource(assetName, ofType = null)
                ?: error("Missing resource $assetName")
        return NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
            ?: error("Unable to read resource $assetName")
    }
}
