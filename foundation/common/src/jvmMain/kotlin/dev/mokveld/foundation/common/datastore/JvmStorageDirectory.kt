package dev.mokveld.foundation.common.datastore

import java.io.File

/** Supplied by the JVM application graph. */
fun interface JvmStorageDirectory {
    fun directory(): File
}
