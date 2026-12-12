package com.example.imaging

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.example.model.ExifInfo
import com.example.model.MediaItem
import com.example.model.SaveFormat
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaGalleryRepository {

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        saveFormat: SaveFormat,
        isoTag: Int?,
        shutterTag: String,
        namePrefix: String = "LuminaPro"
    ): Uri? = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        val isPng = saveFormat == SaveFormat.LOSSLESS_PNG
        val ext = if (isPng) "png" else "jpg"
        val mime = if (isPng) "image/png" else "image/jpeg"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${namePrefix}_$timestamp.$ext")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.WIDTH, bitmap.width)
            put(MediaStore.Images.Media.HEIGHT, bitmap.height)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LuminaPro")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null

        try {
            // Write via temp file for JPEG so we can embed rich EXIF telemetry cleanly
            if (!isPng) {
                val temp = File(context.cacheDir, "tmp_$timestamp.jpg")
                FileOutputStream(temp).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 100, fos)
                }
                runCatching {
                    val exif = ExifInterface(temp.absolutePath)
                    exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
                    exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
                    exif.setAttribute(ExifInterface.TAG_SOFTWARE, "LuminaPro Camera")
                    isoTag?.let {
                        exif.setAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, it.toString())
                    }
                    if (shutterTag != "Auto") {
                        exif.setAttribute(ExifInterface.TAG_EXPOSURE_TIME, shutterTag)
                    }
                    exif.saveAttributes()
                }
                resolver.openOutputStream(uri)?.use { out ->
                    temp.inputStream().use { input -> input.copyTo(out) }
                }
                temp.delete()
            } else {
                resolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            resolver.delete(uri, null, null)
            null
        }
    }

    suspend fun loadGalleryMedia(
        context: Context,
        sessionExtraUris: List<Uri> = emptyList()
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val seenUris = HashSet<String>()
        val resolver = context.contentResolver

        // Query LuminaPro images created by this app
        val imgProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )
        runCatching {
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
            }
            val args = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                arrayOf("%LuminaPro%")
            } else {
                arrayOf("LuminaPro_%")
            }
            resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imgProjection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

                while (cursor.moveToNext() && items.size < 60) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    seenUris.add(uri.toString())
                    items.add(
                        MediaItem(
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "LuminaPro.jpg",
                            isVideo = false,
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol)
                        )
                    )
                }
            }
        }

        // Query LuminaPro videos created by this app
        val vidProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DURATION
        )
        runCatching {
            val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?"
            }
            val args = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                arrayOf("%LuminaPro%")
            } else {
                arrayOf("LuminaPro_%")
            }
            resolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                vidProjection,
                selection,
                args,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (cursor.moveToNext() && items.size < 80) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    seenUris.add(uri.toString())
                    items.add(
                        MediaItem(
                            uri = uri,
                            displayName = cursor.getString(nameCol) ?: "LuminaPro.mp4",
                            isVideo = true,
                            dateAddedSec = cursor.getLong(dateCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            durationMs = cursor.getLong(durCol)
                        )
                    )
                }
            }
        }

        // Include any Photo Picker imported URIs
        for (extra in sessionExtraUris) {
            if (!seenUris.contains(extra.toString())) {
                items.add(
                    MediaItem(
                        uri = extra,
                        displayName = "Imported Photo",
                        isVideo = false,
                        dateAddedSec = System.currentTimeMillis() / 1000L,
                        sizeBytes = 0L,
                        width = 0,
                        height = 0
                    )
                )
            }
        }

        items.sortedByDescending { it.dateAddedSec }
    }

    suspend fun loadSampledBitmap(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                var sample = 1
                val longest = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                while (longest / sample > maxDim) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val raw = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@runCatching null

                val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL

                val rot = when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
                if (rot != 0) {
                    val rotated = ImageEnhancer.rotateAndStraighten(raw, rot / 90, 0f)
                    if (rotated !== raw) raw.recycle()
                    rotated
                } else {
                    raw
                }
            }.getOrNull()
        }

    suspend fun readExifInfo(context: Context, item: MediaItem): ExifInfo = withContext(Dispatchers.IO) {
        val sizeText = formatBytes(item.sizeBytes)
        val dateFallback = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            .format(Date(item.dateAddedSec * 1000L))

        if (item.isVideo) {
            return@withContext ExifInfo(
                resolution = if (item.width > 0) "${item.width} × ${item.height}" else "HD Video",
                iso = "Auto",
                shutterSpeed = "30 fps",
                aperture = "--",
                focalLength = "--",
                fileSize = sizeText,
                format = "MP4 (H.264)",
                dateTime = dateFallback,
                model = Build.MODEL,
                orientation = "Video"
            )
        }

        runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, item.width)
                val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, item.height)
                val iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    ?: exif.getAttribute(ExifInterface.TAG_ISO_SPEED)
                    ?: "Auto"
                val exp = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { raw ->
                    val d = raw.toDoubleOrNull()
                    if (d != null && d > 0 && d < 1.0) "1/${(1.0 / d).toInt()}s" else "${raw}s"
                } ?: "Auto"
                val aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" } ?: "--"
                val focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { "${it}mm" } ?: "--"
                val date = exif.getAttribute(ExifInterface.TAG_DATETIME) ?: dateFallback
                val model = exif.getAttribute(ExifInterface.TAG_MODEL) ?: Build.MODEL
                val fmt = if (item.displayName.endsWith(".png", ignoreCase = true)) "Lossless PNG" else "100% JPEG"

                ExifInfo(
                    resolution = if (w > 0 && h > 0) "$w × $h" else "--",
                    iso = iso,
                    shutterSpeed = exp,
                    aperture = aperture,
                    focalLength = focal,
                    fileSize = sizeText,
                    format = fmt,
                    dateTime = date,
                    model = model,
                    orientation = "Normal"
                )
            }
        }.getOrNull() ?: ExifInfo(
            resolution = if (item.width > 0) "${item.width} × ${item.height}" else "--",
            fileSize = sizeText,
            format = if (item.displayName.endsWith(".png", ignoreCase = true)) "PNG" else "JPEG",
            dateTime = dateFallback,
            model = Build.MODEL
        )
    }

    fun shareMedia(context: Context, uri: Uri, isVideo: Boolean) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (isVideo) "video/mp4" else "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share via"))
    }

    suspend fun shareBitmap(context: Context, bitmap: Bitmap) {
        val uri = withContext(Dispatchers.IO) {
            val file = File(context.cacheDir, "share_luminapro_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Edited Photo"))
    }

    suspend fun deleteMedia(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "--"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
        else String.format(Locale.US, "%.0f KB", kb)
    }
}
