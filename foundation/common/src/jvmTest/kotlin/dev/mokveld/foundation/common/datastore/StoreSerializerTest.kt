package dev.mokveld.foundation.common.datastore

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.serializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class StoreSerializerTest {
    @Test
    fun `cleared state round trips as null`() = runTest {
        val serializer = DefaultDataStoreProvider.StoreSerializer(Int.serializer())
        val output = ByteArrayOutputStream()
        serializer.writeTo(null, output)
        assertEquals("null", output.toString(Charsets.UTF_8.name()))
        assertNull(serializer.readFrom(ByteArrayInputStream(output.toByteArray())))
    }

    @Test
    fun `existing nonnull payloads still decode`() = runTest {
        val serializer = DefaultDataStoreProvider.StoreSerializer(Int.serializer())
        assertEquals(42, serializer.readFrom(ByteArrayInputStream("42".toByteArray())))
    }
}
