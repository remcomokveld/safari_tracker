package dev.mokveld.foundation.common.datastore

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope

@Inject
@ContributesBinding(AppScope::class, replaces = [AndroidDataStoreFileProvider::class])
class TestDataStoreFileProvider(
    private val scope: TestScope,
) : DefaultDataStoreProvider.DataStoreFileProvider {

    private val directory =
        Files.createTempDirectory(javaClass.name).toFile().also { dir ->
            scope.backgroundScope.coroutineContext.job.invokeOnCompletion {
                dir.deleteRecursively()
            }
        }

    override fun get(spec: DataStoreProvider.Spec<*>): File {
        return directory.resolve("${spec.fileName}.json")
    }
}
