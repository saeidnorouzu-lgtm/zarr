package com.example.data.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ShareUtil {

    fun saveBitmapAndGetUri(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String,
        recycleAfterSave: Boolean = false,
        isCancelled: () -> Boolean = { false }
    ): Uri? {
        return try {
            if (bitmap.isRecycled || isCancelled()) return null
            val cachePath = File(context.cacheDir, "images")
            if (!cachePath.exists()) cachePath.mkdirs()

            val targetFile = File(cachePath, "${filenamePrefix}_${AtomicExportFileWriter.uniqueExportToken()}.png")
            val savedFile = AtomicExportFileWriter.writeAtomically(targetFile, isCancelled) { tmp ->
                FileOutputStream(tmp).use { stream ->
                    val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    if (!ok) {
                        throw java.io.IOException("فشرده‌سازی تصویر PNG ناموفق بود.")
                    }
                    stream.flush()
                    runCatching { stream.fd.sync() }
                }
            } ?: return null

            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                savedFile
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            if (recycleAfterSave && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    suspend fun saveBitmapAndGetUriAsync(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String,
        recycleAfterSave: Boolean = false,
        isCancelled: () -> Boolean = { false }
    ): Uri? = withContext(Dispatchers.IO) {
        saveBitmapAndGetUri(
            context = context,
            bitmap = bitmap,
            filenamePrefix = filenamePrefix,
            recycleAfterSave = recycleAfterSave,
            isCancelled = isCancelled
        )
    }

    fun shareImageUri(context: Context, uri: Uri, title: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        try {
            if (!file.exists() || file.length() <= 0L) return
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
