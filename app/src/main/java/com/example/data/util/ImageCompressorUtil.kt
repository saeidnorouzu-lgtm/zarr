package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * ابزار فشرده‌سازی خودکار تصاویر کالاها (WebP اصلی حداکثر ۱۰۲۴ پیکسل با کیفیت ۸۲
 * و Thumbnail حداکثر ۱۹۲ پیکسل با کیفیت ۷۵) با ذخیره‌سازی مبتنی بر محتوا (SHA-256)
 * و مسیر نسبی مستقل از دستگاه.
 */
object ImageCompressorUtil {

    private const val TAG = "ImageCompressorUtil"

    /**
     * نسخه Suspend برای اجرا خارج از Main Thread (روی Dispatchers.IO).
     */
    suspend fun compressAndSaveImageAsync(
        context: Context,
        sourceUri: Uri,
        protectToken: String? = null
    ): String? =
        withContext(Dispatchers.IO) {
            compressAndSaveImageToInternalStorage(context, sourceUri, protectToken = protectToken)
        }

    /**
     * فشرده‌سازی، اصلاح چرخش EXIF، ذخیره تصویر اصلی (۱۰۲۴px، کیفیت ۸۲، WebP، نام‌گذاری SHA-256)
     * و تولید خودکار Thumbnail (۱۹۲px، کیفیت ۷۵، WebP).
     * خروجی: مسیر نسبی پایدار `product_images/img_<sha256>.webp`.
     */
    fun compressAndSaveImageToInternalStorage(
        context: Context,
        sourceUri: Uri,
        protectToken: String? = null
    ): String? {
        return try {
            val contentResolver = context.contentResolver
            var inputStream: InputStream? = contentResolver.openInputStream(sourceUri) ?: return null

            // ۱. محاسبه ابعاد تصویر برای کاهش رم مصرفی هنگام دکود
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeStream(inputStream, null, options)
            inputStream?.close()

            if (options.outWidth <= 0 || options.outHeight <= 0) return null

            val maxDimension = ProductImageStorage.MAX_ORIGINAL_DIMENSION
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

            // ۲. اصلاح چرخشی تصویر بر اساس متادیتای EXIF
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
                        val rotated = Bitmap.createBitmap(
                            originalBitmap,
                            0,
                            0,
                            originalBitmap.width,
                            originalBitmap.height,
                            matrix,
                            true
                        )
                        if (rotated !== originalBitmap) {
                            originalBitmap.recycle()
                            originalBitmap = rotated
                        }
                    }
                }
            } catch (_: Exception) {
            }

            // ۳. تغییر ابعاد دقیق با حفظ نسبت ابعاد (حداکثر ضلع ۱۰۲۴ پیکسل)
            val (scaledW, scaledH) = ProductImageStorage.computeAspectPreservingSize(
                originalBitmap.width,
                originalBitmap.height,
                maxDimension
            )
            val scaledBitmap = if (scaledW != originalBitmap.width || scaledH != originalBitmap.height) {
                Bitmap.createScaledBitmap(originalBitmap, scaledW, scaledH, true)
            } else {
                originalBitmap
            }

            val webpBytes = try {
                ByteArrayOutputStream().use { baos ->
                    val compressed = scaledBitmap.compress(
                        ProductImageStorage.webpLossyFormat(),
                        ProductImageStorage.ORIGINAL_WEBP_QUALITY,
                        baos
                    )
                    if (!compressed) return null
                    baos.toByteArray()
                }
            } finally {
                if (scaledBitmap !== originalBitmap) {
                    scaledBitmap.recycle()
                }
                originalBitmap.recycle()
            }

            // ۴. ذخیره مبتنی بر SHA-256 + ایجاد خودکار Thumbnail (۱۹۲ پیکسل، کیفیت ۷۵)
            ProductImageStorage.saveWebpBytesContentAddressed(
                context = context,
                webpBytes = webpBytes,
                createThumbnail = true,
                protectToken = protectToken
            )
        } catch (e: Exception) {
            Log.e(TAG, "Image compression failed: ${e::class.java.simpleName}")
            null
        }
    }
}
