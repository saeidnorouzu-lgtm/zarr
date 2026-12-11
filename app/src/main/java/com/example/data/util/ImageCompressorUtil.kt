package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * ابزار فشرده‌سازی خودکار و ذخیره تصاویر با فرمت WebP در حافظه داخلی برنامه (Internal Storage)
 */
object ImageCompressorUtil {

    fun compressAndSaveImageToInternalStorage(context: Context, sourceUri: Uri): String? {
        return try {
            val contentResolver = context.contentResolver
            var inputStream: InputStream? = contentResolver.openInputStream(sourceUri) ?: return null

            // ۱. محاسبه ابعاد تصویر برای کاهش رم مصرفی هنگام دکود
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeStream(inputStream, null, options)
            inputStream?.close()

            val maxDimension = 1024
            var inSampleSize = 1
            if (options.outHeight > maxDimension || options.outWidth > maxDimension) {
                val halfHeight = options.outHeight / 2
                val halfWidth = options.outWidth / 2
                while (halfHeight / inSampleSize >= maxDimension && halfWidth / inSampleSize >= maxDimension) {
                    inSampleSize *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
            }

            inputStream = contentResolver.openInputStream(sourceUri)
            var originalBitmap = BitmapFactory.decodeStream(inputStream, null, decodeOptions) ?: return null
            inputStream?.close()

            // اصلاح چرخشی تصویر بر اساس متادیتای EXIF
            try {
                contentResolver.openInputStream(sourceUri)?.use { exifStream ->
                    val exif = ExifInterface(exifStream)
                    val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
                    val matrix = Matrix()
                    when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    }
                    if (!matrix.isIdentity) {
                        val rotated = Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
                        if (rotated != originalBitmap) {
                            originalBitmap.recycle()
                            originalBitmap = rotated
                        }
                    }
                }
            } catch (_: Exception) {}

            // تغییر ابعاد دقیق تصویر
            val width = originalBitmap.width
            val height = originalBitmap.height
            val scale = (maxDimension.toFloat() / maxOf(width, height)).coerceAtMost(1.0f)

            val scaledBitmap = if (scale < 1.0f) {
                val scaledW = (width * scale).toInt()
                val scaledH = (height * scale).toInt()
                Bitmap.createScaledBitmap(originalBitmap, scaledW, scaledH, true)
            } else {
                originalBitmap
            }

            // ایجاد مسیر اختصاصی در حافظه داخلی (Internal Storage)
            val imagesDir = File(context.filesDir, "product_images").apply { if (!exists()) mkdirs() }
            val fileName = "img_${System.currentTimeMillis()}.webp"
            val destFile = File(imagesDir, fileName)

            val compressFormat = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            FileOutputStream(destFile).use { out ->
                scaledBitmap.compress(compressFormat, 82, out)
            }

            if (scaledBitmap != originalBitmap) {
                scaledBitmap.recycle()
            }
            originalBitmap.recycle()

            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
