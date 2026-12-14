package tiome.denismedia.com.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

internal fun nativeFaceJpeg(bitmap: Bitmap, rotation: Int = 0): ByteArray {
    val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
    val upright = if (rotation == 0) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    val ratio = minOf(1f, 1280f / maxOf(upright.width, upright.height))
    val resized = if (ratio < 1f) Bitmap.createScaledBitmap(upright, (upright.width * ratio).toInt(), (upright.height * ratio).toInt(), true) else upright
    try {
        for (quality in listOf(88, 72, 55)) {
            val output = ByteArrayOutputStream()
            check(resized.compress(Bitmap.CompressFormat.JPEG, quality, output)) { "invalid_photo" }
            val bytes = output.toByteArray()
            if (bytes.size <= 1024 * 1024) return bytes
            bytes.fill(0)
        }
        error("photo_too_large")
    } finally {
        if (resized !== upright) resized.recycle()
        if (upright !== bitmap) upright.recycle()
    }
}

internal suspend fun prepareNativeFacePhoto(context: Context, uid: String, source: Uri): Uri = withContext(Dispatchers.IO) {
    require(uid.isNotBlank()) { "sign_in" }
    val safeUid = uid.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(64)
    val output = File(context.cacheDir, "tiome-profile-draft-$safeUid-${System.nanoTime()}.jpg")
    val input = context.contentResolver.openInputStream(source) ?: error("invalid_photo")
    val bytes = input.use {
        val collected = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = it.read(buffer)
            if (count < 0) break
            require(collected.size() + count <= 25 * 1024 * 1024) { "photo_too_large" }
            collected.write(buffer, 0, count)
        }
        collected.toByteArray()
    }
    try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth >= 240 && bounds.outHeight >= 240 && bounds.outWidth.toLong() * bounds.outHeight <= 50_000_000) { "invalid_photo" }
        val options = BitmapFactory.Options().apply {
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2560) sample *= 2
            inSampleSize = sample
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: error("invalid_photo")
        val orientation = ByteArrayInputStream(bytes).use { stream ->
            runCatching { ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        }
        val matrix = Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            }
        }
        val upright = if (matrix.isIdentity) decoded else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        try {
            val jpeg = nativeFaceJpeg(upright)
            try { output.outputStream().use { it.write(jpeg) } } finally { jpeg.fill(0) }
        } finally {
            if (upright !== decoded) upright.recycle()
            decoded.recycle()
        }
        Uri.fromFile(output)
    } catch (error: Throwable) {
        output.delete()
        throw error
    } finally { bytes.fill(0) }
}
