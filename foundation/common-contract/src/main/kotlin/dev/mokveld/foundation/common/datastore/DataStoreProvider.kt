package dev.mokveld.foundation.common.datastore

import androidx.datastore.core.DataStore
import kotlinx.serialization.KSerializer

/**
 * Injectable interface for obtaining a reference to a DataStore.
 *
 * By going through this interface rather than the direct official API it is trivial to use a test-double in tests.
 */
interface DataStoreProvider {
    /**
     * Get or create an instance of a [DataStore] for the given [Spec].
     */
    fun <T : Any> get(spec: Spec<T>): DataStore<T?>

    /**
     * Defines the name and potentially other concepts.
     */
    interface Spec<T: Any> {
        val fileName: String
        val serializer: KSerializer<T>
        /** Device-specific state must not be restored onto a different installation. */
        val backupEnabled: Boolean get() = true
    }
}
