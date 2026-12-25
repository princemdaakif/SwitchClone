package com.televault.aakif.util

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

data class PhotoExifInfo(
    val width: Int = 0,
    val height: Int = 0,
    val cameraMakeModel: String = "",
    val lensModel: String = "",
    val aperture: String = "",
    val shutterSpeed: String = "",
    val iso: String = "",
    val focalLength: String = "",
    val dateCaptured: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "$width × $height" else ""

    val megapixelsLabel: String
        get() {
            if (width <= 0 || height <= 0) return ""
            val mp = (width.toLong() * height.toLong()) / 1_000_000.0
            return if (mp >= 1.0) String.format(Locale.US, "%.1f MP", mp)
            else String.format(Locale.US, "%.2f MP", mp)
        }

    val exposureSummary: String
        get() = listOf(aperture, shutterSpeed, iso, focalLength)
            .filter { it.isNotBlank() }
            .joinToString(" • ")

    val hasAnyExifDetails: Boolean
        get() = width > 0 || height > 0 || cameraMakeModel.isNotBlank() ||
            exposureSummary.isNotBlank() || (latitude != null && longitude != null)
}

object PhotoExifHelper {

    fun readPhotoExifInfo(
        context: Context,
        localUri: String,
        fallbackPath: String
    ): PhotoExifInfo? {
        return runCatching {
            val exif = openExif(context, localUri, fallbackPath)
            val bounds = readBounds(context, localUri, fallbackPath)

            val exifWidth = exif?.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0) ?: 0
            val exifHeight = exif?.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0) ?: 0
            val width = if (exifWidth > 0) exifWidth else bounds.first
            val height = if (exifHeight > 0) exifHeight else bounds.second

            val make = exif?.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
            val model = exif?.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
            val cameraMakeModel = when {
                model.isNotBlank() && make.isNotBlank() && !model.startsWith(make, ignoreCase = true) -> "$make $model"
                model.isNotBlank() -> model
                else -> make
            }
            val lensModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                exif?.getAttribute("LensModel")?.trim().orEmpty()
            } else ""

            val aperture = formatAperture(exif?.getAttribute(ExifInterface.TAG_F_NUMBER))
            val shutter = formatShutterSpeed(exif?.getAttribute(ExifInterface.TAG_EXPOSURE_TIME))
            val isoRaw = exif?.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.trim()
                ?: exif?.getAttribute("PhotographicSensitivity")?.trim()
            val iso = if (!isoRaw.isNullOrBlank()) "ISO $isoRaw" else ""
            val focal = formatFocalLength(exif?.getAttribute(ExifInterface.TAG_FOCAL_LENGTH))
            val dateCaptured = exif?.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)?.trim().orEmpty()

            val latLong = FloatArray(2)
            @Suppress("DEPRECATION")
            val hasLoc = exif?.getLatLong(latLong) == true

            PhotoExifInfo(
                width = width,
                height = height,
                cameraMakeModel = cameraMakeModel,
                lensModel = lensModel,
                aperture = aperture,
                shutterSpeed = shutter,
                iso = iso,
                focalLength = focal,
                dateCaptured = dateCaptured,
                latitude = if (hasLoc) latLong[0].toDouble() else null,
                longitude = if (hasLoc) latLong[1].toDouble() else null
            )
        }.getOrNull()
    }

    private fun openExif(context: Context, localUri: String, fallbackPath: String): ExifInterface? {
        if (localUri.isNotBlank()) {
            val uri = runCatching { Uri.parse(localUri) }.getOrNull()
            if (uri != null) {
                val streamExif = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
                }.getOrNull()
                if (streamExif != null) return streamExif
            }
        }
        if (fallbackPath.isNotBlank()) {
            val file = File(fallbackPath)
            if (file.exists()) {
                return runCatching { ExifInterface(file.absolutePath) }.getOrNull()
            }
        }
        return null
    }

    private fun readBounds(context: Context, localUri: String, fallbackPath: String): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (localUri.isNotBlank()) {
            val uri = runCatching { Uri.parse(localUri) }.getOrNull()
            if (uri != null) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, opts)
                    }
                }
                if (opts.outWidth > 0 && opts.outHeight > 0) return opts.outWidth to opts.outHeight
            }
        }
        if (fallbackPath.isNotBlank() && File(fallbackPath).exists()) {
            BitmapFactory.decodeFile(fallbackPath, opts)
        }
        return opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
    }

    fun formatAperture(raw: String?): String {
        val f = parseRationalOrDouble(raw) ?: return ""
        if (f <= 0.0) return ""
        val formatted = if ((f * 10.0).roundToInt() % 10 == 0) f.roundToInt().toString()
        else String.format(Locale.US, "%.1f", f)
        return "f/$formatted"
    }

    fun formatShutterSpeed(raw: String?): String {
        val sec = parseRationalOrDouble(raw) ?: return ""
        if (sec <= 0.0) return ""
        return if (sec >= 1.0) {
            String.format(Locale.US, "%.1fs", sec)
        } else {
            val denom = (1.0 / sec).roundToInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }

    fun formatFocalLength(raw: String?): String {
        val mm = parseRationalOrDouble(raw) ?: return ""
        if (mm <= 0.0) return ""
        val rounded = mm.roundToInt()
        return if (kotlin.math.abs(mm - rounded) < 0.15) "${rounded}mm"
        else String.format(Locale.US, "%.1fmm", mm)
    }

    fun parseRationalOrDouble(raw: String?): Double? {
        val clean = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if ('/' in clean) {
            val parts = clean.split('/', limit = 2)
            val num = parts[0].toDoubleOrNull() ?: return null
            val den = parts[1].toDoubleOrNull() ?: return null
            if (den == 0.0) return null
            return num / den
        }
        return clean.toDoubleOrNull()
    }
}
