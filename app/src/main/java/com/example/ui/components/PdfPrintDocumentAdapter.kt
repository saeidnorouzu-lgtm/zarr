package com.example.ui.components

import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * آداپتور اختصاصی چاپ فایل PDF برای سیستم PrintManager اندروید با پشتیبانی از قطع استاندارد ISO B6 (PERF-04 / PERF-18):
 * - خواندن و نوشتن فایل PDF را به صورت ناهمزمان روی Dispatchers.IO انجام می‌دهد تا Main Thread مسدود نشود.
 * - CancellationSignal را هم پیش از شروع و هم حین کپی بلوک‌ها بررسی کرده و در صورت لغو Job را فوراً متوقف می‌کند.
 * - تمامی callbackهای Android Print Framework را دقیقاً یک بار و ایمن روی Main Thread فراخوانی می‌کند.
 * - در onFinish تمامی منابع و Coroutineهای فعال را آزاد می‌سازد و فایل منبع در حال چاپ را پیش از اتمام نیاز حذف نمی‌کند.
 */
class PdfPrintDocumentAdapter(
    private val pdfFile: File,
    private val documentName: String = "فاکتور طلا",
    private val pageCount: Int = PrintDocumentInfo.PAGE_COUNT_UNKNOWN,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) : PrintDocumentAdapter() {

    private val adapterScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private var activeWriteJob: Job? = null

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onLayoutCancelled()
            return
        }

        val resolvedPageCount = if (pageCount > 0) pageCount else PrintDocumentInfo.PAGE_COUNT_UNKNOWN
        val pdi = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(resolvedPageCount)
            .build()

        val changed = oldAttributes == null || oldAttributes != newAttributes
        callback?.onLayoutFinished(pdi, changed)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback?.onWriteCancelled()
            return
        }
        val fd = destination?.fileDescriptor
        if (fd == null) {
            callback?.onWriteFailed("مقصد چاپ در دسترس نیست.")
            return
        }
        if (pages != null && pages.isEmpty()) {
            callback?.onWriteFinished(emptyArray())
            return
        }

        val callbackCompleted = AtomicBoolean(false)

        activeWriteJob?.cancel()
        val job = adapterScope.launch(ioDispatcher) {
            var outcomeCode = 0 // 0 = cancelled, 1 = finished, 2 = failed
            var failureMessage: String? = null
            try {
                if (cancellationSignal?.isCanceled == true) {
                    outcomeCode = 0
                } else if (!pdfFile.exists() || !pdfFile.isFile || pdfFile.length() <= 0L) {
                    outcomeCode = 2
                    failureMessage = "فایل PDF آماده چاپ یافت نشد یا خالی است."
                } else {
                    var cancelledMidCopy = false
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(fd).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                if (cancellationSignal?.isCanceled == true) {
                                    cancelledMidCopy = true
                                    break
                                }
                                val bytesRead = input.read(buffer)
                                if (bytesRead <= 0) break
                                if (cancellationSignal?.isCanceled == true) {
                                    cancelledMidCopy = true
                                    break
                                }
                                output.write(buffer, 0, bytesRead)
                            }
                            if (!cancelledMidCopy) {
                                output.flush()
                            }
                        }
                    }
                    outcomeCode = if (cancelledMidCopy || cancellationSignal?.isCanceled == true) 0 else 1
                }
            } catch (_: CancellationException) {
                outcomeCode = 0
            } catch (e: Exception) {
                e.printStackTrace()
                if (cancellationSignal?.isCanceled == true) {
                    outcomeCode = 0
                } else {
                    outcomeCode = 2
                    failureMessage = e.localizedMessage ?: e.message ?: "خطا در ارسال فایل به چاپگر"
                }
            }
            if (callbackCompleted.compareAndSet(false, true)) {
                withContext(kotlinx.coroutines.NonCancellable + mainDispatcher) {
                    when (outcomeCode) {
                        1 -> callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                        2 -> callback?.onWriteFailed(failureMessage)
                        else -> callback?.onWriteCancelled()
                    }
                }
            }
        }
        activeWriteJob = job

        cancellationSignal?.setOnCancelListener {
            job.cancel()
        }
    }

    override fun onFinish() {
        activeWriteJob?.cancel()
        activeWriteJob = null
        adapterScope.cancel()
        super.onFinish()
    }
}
