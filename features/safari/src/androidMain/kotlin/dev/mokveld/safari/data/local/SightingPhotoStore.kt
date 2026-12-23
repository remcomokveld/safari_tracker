package dev.mokveld.safari.data.local

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import dev.mokveld.safari.data.SightingPhoto
import dev.mokveld.safari.data.Waypoint
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class PhotoSuggestions(
    val time: Instant?,
    val timeZoneAssumed: Boolean,
    val location: Waypoint.Point?,
)

/** Owns imported image content. Drafts retain the source grant until the import is resolved. */
@Inject
@SingleIn(AppScope::class)
class SightingPhotoStore(private val application: Application) {
    private val resolver = application.contentResolver
    private val imports = Mutex()

    suspend fun acquire(uri: Uri, demo: Boolean, includeLocation: Boolean): DraftPhoto =
        withContext(Dispatchers.IO) {
            val type = requireNotNull(resolver.getType(uri)) { "Unknown photo type" }
            require(type.startsWith("image/")) { "Select an image" }
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val id = (if (demo) "demo-" else "") + UUID.randomUUID().toString()
            DraftPhoto(SightingPhoto(id, type), uri.toString(), includeLocation)
        }

    /** Reopening an interrupted draft resumes the copy or uses the completed private file. */
    suspend fun import(draft: DraftPhoto): PhotoSuggestions =
        withContext(Dispatchers.IO) {
            imports.withLock {
                val destination = file(draft.attachment.id)
                if (!destination.isFile) {
                    check(
                        destination.parentFile?.mkdirs() != false ||
                            destination.parentFile?.isDirectory == true,
                    )
                    val temporary = File(destination.parentFile, destination.name + ".part")
                    try {
                        val input = openPhoto(Uri.parse(draft.sourceUri), draft.includeLocation)
                        input.use { source ->
                            FileOutputStream(temporary).use { output ->
                                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = source.read(buffer)
                                    if (count < 0) break
                                    output.write(buffer, 0, count)
                                }
                                output.fd.sync()
                            }
                        }
                        check(temporary.length() > 0) { "The selected photo is empty" }
                        Files.move(
                            temporary.toPath(),
                            destination.toPath(),
                            StandardCopyOption.ATOMIC_MOVE,
                        )
                    } finally {
                        temporary.delete()
                    }
                }
                readSuggestions(destination, draft.includeLocation)
            }
        }

    suspend fun thumbnail(photo: SightingPhoto, size: Int = 512): Bitmap? =
        withContext(Dispatchers.IO) {
            val source = file(photo.id)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
            val bitmap =
                BitmapFactory.decodeFile(
                    source.path,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                ) ?: return@withContext null
            val exif =
                runCatching { ExifInterface(source) }.getOrNull() ?: return@withContext bitmap
            val matrix =
                Matrix().apply {
                    if (exif.isFlipped) postScale(-1f, 1f)
                    postRotate(exif.rotationDegrees.toFloat())
                }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

    suspend fun discard(draft: DraftPhoto) =
        withContext(Dispatchers.IO) {
            imports.withLock {
                val destination = file(draft.attachment.id)
                destination.delete()
                File(destination.parentFile, destination.name + ".part").delete()
                release(draft)
            }
        }

    suspend fun release(draft: DraftPhoto) =
        withContext(Dispatchers.IO) {
            runCatching {
                resolver.releasePersistableUriPermission(
                    Uri.parse(draft.sourceUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            Unit
        }

    private fun openPhoto(uri: Uri, includeLocation: Boolean): InputStream {
        if (
            Build.VERSION.SDK_INT >= 29 &&
                application.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
        ) {
            val original = runCatching {
                val media =
                    if (uri.authority == MediaStore.AUTHORITY) uri
                    else MediaStore.getMediaUri(application, uri)
                media?.let { resolver.openInputStream(MediaStore.setRequireOriginal(it)) }
            }
                .getOrNull()
            if (original != null) return original
        }
        return requireNotNull(resolver.openInputStream(uri)) { "Unable to open the selected photo" }
    }

    private fun file(id: String): File {
        val demo = id.startsWith("demo-")
        val uuid = if (demo) id.removePrefix("demo-") else id
        require(UUID.fromString(uuid).toString() == uuid)
        val root = if (demo) application.noBackupFilesDir else application.filesDir
        return File(File(root, "sighting-photos"), uuid)
    }

    private fun readSuggestions(file: File, includeLocation: Boolean): PhotoSuggestions {
        val exif =
            runCatching { ExifInterface(file) }.getOrNull()
                ?: return PhotoSuggestions(null, false, null)
        val localTime =
            exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.let {
                runCatching {
                    LocalDateTime.parse(it, DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss"))
                }
                    .getOrNull()
            }
        val offset =
            exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)?.let {
                runCatching { ZoneOffset.of(it) }.getOrNull()
            }
        val time = localTime?.let {
            val instant =
                if (offset != null) it.toInstant(offset)
                else it.atZone(ZoneId.systemDefault()).toInstant()
            Instant.parse(instant.toString())
        }
        val location =
            exif.latLong
                ?.takeIf {
                    includeLocation &&
                        it[0].isFinite() &&
                        it[1].isFinite() &&
                        it[0] in -90.0..90.0 &&
                        it[1] in -180.0..180.0
                }
                ?.let { Waypoint.Point(it[0], it[1]) }
        return PhotoSuggestions(time, time != null && offset == null, location)
    }
}
