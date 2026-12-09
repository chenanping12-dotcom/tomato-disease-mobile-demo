package com.hqu.tomatovision.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlin.math.max

/**
 * 图片工具：从相册/相机 URI 读取 Bitmap，并按 EXIF 方向校正、限制最大边长。
 * 限制最大边长到 1280，既保证识别质量又避免大图 OOM（推理本身会 letterbox 到 640）。
 */
object ImageUtils {

    private const val MAX_EDGE = 1280

    fun loadBitmap(context: Context, uri: Uri): Bitmap? {
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            val bmp = BitmapFactory.decodeStream(input)
            input.close()
            if (bmp == null) return null
            val oriented = correctOrientation(context, uri, bmp)
            downscale(oriented, MAX_EDGE)
        } catch (_: Exception) {
            null
        }
    }

    private fun correctOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        return try {
            val stream = context.contentResolver.openInputStream(uri) ?: return bitmap
            val exif = ExifInterface(stream)
            stream.close()
            val rotation = when (exif.getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
            if (rotation == 0) bitmap else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            }
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun downscale(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val long = max(bitmap.width, bitmap.height)
        if (long <= maxEdge) return bitmap
        val scale = maxEdge.toFloat() / long
        val w = max(1, (bitmap.width * scale).toInt())
        val h = max(1, (bitmap.height * scale).toInt())
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format("%.1f KB", bytes / 1024f)
            else -> String.format("%.1f MB", bytes / (1024f * 1024f))
        }
    }
}
