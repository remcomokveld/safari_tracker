package dev.mokveld.foundation.common.resources

fun interface ResourceReader {
    suspend fun read(assetName: String): String
}
