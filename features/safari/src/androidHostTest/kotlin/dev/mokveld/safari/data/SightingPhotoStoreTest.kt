package dev.mokveld.safari.data

import android.app.Application
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dev.mokveld.safari.data.local.DraftPhoto
import dev.mokveld.safari.data.local.SightingPhotoStore
import java.awt.image.BufferedImage
import java.io.File
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, manifest = Config.NONE)
class SightingPhotoStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun `interrupted import resumes and completed photo survives source removal`() = runBlocking {
        val source = temporary.newFile("source.jpg")
        assertTrue(ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "jpg", source))
        ExifInterface(source).apply {
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:15 12:00:00")
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+02:00")
            setLatLong(-24.99, 31.59)
            saveAttributes()
        }
        val app = RuntimeEnvironment.getApplication()
        val id = UUID.randomUUID().toString()
        val photo =
            DraftPhoto(SightingPhoto(id, "image/jpeg"), Uri.fromFile(source).toString(), true)
        val directory = File(app.filesDir, "sighting-photos").apply { mkdirs() }
        val partial = File(directory, "$id.part").apply { writeText("interrupted") }
        val first = SightingPhotoStore(app).import(photo)
        assertFalse(partial.exists())
        assertEquals(Instant.parse("2026-12-15T10:00:00Z"), first.time)
        assertFalse(first.timeZoneAssumed)
        assertEquals(-24.99, first.location!!.lat, 0.00001)
        assertEquals(31.59, first.location.long, 0.00001)
        assertTrue(source.delete())

        val reopened = SightingPhotoStore(app)
        assertEquals(first, reopened.import(photo))
        assertNull(reopened.import(photo.copy(includeLocation = false)).location)
        reopened.discard(photo)
        assertFalse(File(directory, id).exists())
    }
}
