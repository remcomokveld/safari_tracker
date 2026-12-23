package dev.mokveld.foundation.common.datastore

/** Names related storage files for the same development schema generation. */
class StorageNamespace(private val schemaHash: String? = null) {
    fun fileName(name: String): String = schemaHash?.let { "$name-$it" } ?: name
}
