package dev.mokveld.foundation.common

import android.app.Application
import dev.mokveld.foundation.common.resources.ResourceReader
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject

@Inject
@ContributesBinding(AppScope::class)
class AndroidResourceReader(private val application: Application) : ResourceReader {
    override suspend fun read(assetName: String): String =
        application.assets.open(assetName).bufferedReader().use { it.readText() }
}
