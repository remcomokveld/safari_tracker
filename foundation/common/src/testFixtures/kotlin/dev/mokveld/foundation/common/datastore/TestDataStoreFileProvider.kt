package dev.mokveld.foundation.common.datastore

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import java.io.File
import java.nio.file.Files

@Inject
@ContributesBinding(AppScope::class, replaces = [DefaultDataStoreProvider.DefaultDataStoreFileProvider::class])
class TestDataStoreFileProvider(
    private val scope: TestScope,
) : DefaultDataStoreProvider.DataStoreFileProvider {

    private val directory = Files.createTempDirectory(javaClass.name).toFile().also { dir ->
        scope.backgroundScope.coroutineContext.job.invokeOnCompletion { dir.deleteRecursively() }
    }

    override fun get(spec: DataStoreProvider.Spec<*>): File {
        return directory.resolve("${spec.fileName}.json")
    }
}