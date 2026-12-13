package com.example.ui.components

import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import com.example.data.util.PdfPageSubsetter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * آداپتور اختصاصی چاپ فایل PDF برای سیستم PrintManager اندروید با پشتیبانی کامل از قرارداد چاپ اندروید (PERF-04 / PERF-18):
 * - محاسبه واقعی تعداد صفحات در `onLayout` خارج از Main Thread (در صورت نامشخص بودن `pageCount`) و پشتیبانی از لغو/تغییر تنظیمات.
 * - پشتیبانی کامل از انتخاب صفحات جزئی و غیرپیوسته (`PageRange[]`) در `onWrite` به‌صورت Lossless Vector Subsetting بدون Rasterization.
 * - بررسی مستمر `CancellationSignal` پیش از شروع و حین پردازش/نوشتن، و فراخوانی تضمینی و تک‌باره callbackها روی Main Thread
 *   تنها پس از بسته‌شدن کامل استریم‌ها و منابع.
 * - همگام‌سازی کامل چرخه حیات `onFinish` با عملیات در حال اجرا تا هیچ منبعی پیش از اتمام `onWrite` آزاد نشود.
 */
class PdfPrintDocumentAdapter(
    private val pdfFile: File,
    private val documentName: String = "فاکتور طلا",
    private val pageCount: Int = PrintDocumentInfo.PAGE_COUNT_UNKNOWN,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val onAdapterFinished: (() -> Unit)? = null
) : PrintDocumentAdapter() {

    private val adapterScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private var activeLayoutJob: Job? = null
    private var activeWriteJob: Job? = null
    private val inFlightLayouts = AtomicInteger(0)
    private val inFlightWrites = AtomicInteger(0)
    private val finishRequested = AtomicBoolean(false)
    private val finishedDelivered = AtomicBoolean(false)
    private val stateLock = Any()

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback?,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
            callback?.onLayoutCancelled()
            return
        }

        val changed = oldAttributes == null || oldAttributes != newAttributes
        if (pageCount > 0) {
            val previousLayout = synchronized(stateLock) {
                activeLayoutJob.also { activeLayoutJob = null }
            }
            previousLayout?.cancel()
            val pdi = PrintDocumentInfo.Builder(documentName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount)
                .build()
            callback?.onLayoutFinished(pdi, changed)
            return
        }

        val callbackCompleted = AtomicBoolean(false)
        inFlightLayouts.incrementAndGet()
        val previousLayout = synchronized(stateLock) { activeLayoutJob }
        val job = adapterScope.launch(ioDispatcher) {
            var outcomeCode = 0 // 0 = cancelled, 1 = finished, 2 = failed
            var resolvedCount = PrintDocumentInfo.PAGE_COUNT_UNKNOWN
            var failureMessage: String? = null
            try {
                previousLayout?.cancelAndJoin()
                if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                    outcomeCode = 0
                } else if (!pdfFile.exists() || !pdfFile.isFile || pdfFile.length() <= 0L) {
                    outcomeCode = 2
                    failureMessage = "فایل PDF آماده چاپ یافت نشد یا خالی است."
                } else {
                    val counted = PdfPageSubsetter.countPages(pdfFile) {
                        cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()
                    }
                    if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                        outcomeCode = 0
                    } else if (counted > 0) {
                        resolvedCount = counted
                        outcomeCode = 1
                    } else {
                        outcomeCode = 2
                        failureMessage = "ساختار فایل PDF برای چاپ معتبر نیست."
                    }
                }
            } catch (_: CancellationException) {
                outcomeCode = 0
            } catch (_: PdfPageSubsetter.InterruptedWriteException) {
                outcomeCode = 0
            } catch (t: Throwable) {
                if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                    outcomeCode = 0
                } else {
                    outcomeCode = 2
                    failureMessage = t.localizedMessage ?: t.message ?: "خطا در آماده‌سازی چیدمان چاپ PDF"
                }
            } finally {
                withContext(NonCancellable) {
                    if (callbackCompleted.compareAndSet(false, true)) {
                        withContext(mainDispatcher) {
                            when (outcomeCode) {
                                1 -> {
                                    val pdi = PrintDocumentInfo.Builder(documentName)
                                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                                        .setPageCount(resolvedCount)
                                        .build()
                                    callback?.onLayoutFinished(pdi, changed)
                                }
                                2 -> callback?.onLayoutFailed(failureMessage)
                                else -> callback?.onLayoutCancelled()
                            }
                        }
                    }
                    val remainingLayouts = inFlightLayouts.decrementAndGet()
                    if (finishRequested.get() && inFlightWrites.get() == 0 && remainingLayouts == 0) {
                        if (finishedDelivered.compareAndSet(false, true)) {
                            withContext(mainDispatcher) {
                                adapterScope.cancel()
                                onAdapterFinished?.invoke()
                            }
                        }
                    }
                }
            }
        }
        synchronized(stateLock) {
            activeLayoutJob = job
        }
        cancellationSignal?.setOnCancelListener {
            job.cancel()
        }
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor?,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback?
    ) {
        if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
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
        inFlightWrites.incrementAndGet()
        val previousWrite = synchronized(stateLock) { activeWriteJob }

        val job = adapterScope.launch(ioDispatcher) {
            var outcomeCode = 0 // 0 = cancelled, 1 = finished, 2 = failed
            var writtenRanges: Array<PageRange> = emptyArray()
            var failureMessage: String? = null
            try {
                previousWrite?.cancelAndJoin()
                if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                    outcomeCode = 0
                } else if (!pdfFile.exists() || !pdfFile.isFile || pdfFile.length() <= 0L) {
                    outcomeCode = 2
                    failureMessage = "فایل PDF آماده چاپ یافت نشد یا خالی است."
                } else {
                    var writeCloseError: Throwable? = null
                    var subsetResult: PdfPageSubsetter.SubsetResult? = null
                    val outStream = FileOutputStream(fd)
                    try {
                        subsetResult = PdfPageSubsetter.writeSubsetPdf(
                            pdfFile = pdfFile,
                            requestedRanges = pages,
                            output = outStream,
                            isCancelled = {
                                cancellationSignal?.isCanceled == true ||
                                    !coroutineContext.isActive ||
                                    finishRequested.get()
                            }
                        )
                        outStream.flush()
                    } finally {
                        try {
                            outStream.close()
                        } catch (closeErr: Throwable) {
                            writeCloseError = closeErr
                        }
                    }
                    if (writeCloseError != null &&
                        cancellationSignal?.isCanceled != true &&
                        coroutineContext.isActive &&
                        !finishRequested.get()
                    ) {
                        throw writeCloseError!!
                    }
                    if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                        outcomeCode = 0
                    } else {
                        writtenRanges = subsetResult?.writtenRanges ?: arrayOf(PageRange.ALL_PAGES)
                        outcomeCode = 1
                    }
                }
            } catch (_: CancellationException) {
                outcomeCode = 0
            } catch (_: PdfPageSubsetter.InterruptedWriteException) {
                outcomeCode = 0
            } catch (t: Throwable) {
                if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                    outcomeCode = 0
                } else {
                    outcomeCode = 2
                    failureMessage = t.localizedMessage ?: t.message ?: "خطا در ارسال فایل به چاپگر"
                }
            } finally {
                withContext(NonCancellable) {
                    if (callbackCompleted.compareAndSet(false, true)) {
                        withContext(mainDispatcher) {
                            when (outcomeCode) {
                                1 -> callback?.onWriteFinished(writtenRanges)
                                2 -> callback?.onWriteFailed(failureMessage)
                                else -> callback?.onWriteCancelled()
                            }
                        }
                    }
                    val remainingWrites = inFlightWrites.decrementAndGet()
                    if (finishRequested.get() && remainingWrites == 0 && inFlightLayouts.get() == 0) {
                        if (finishedDelivered.compareAndSet(false, true)) {
                            withContext(mainDispatcher) {
                                adapterScope.cancel()
                                onAdapterFinished?.invoke()
                            }
                        }
                    }
                }
            }
        }
        synchronized(stateLock) {
            activeWriteJob = job
        }

        cancellationSignal?.setOnCancelListener {
            job.cancel()
        }
    }

    override fun onFinish() {
        finishRequested.set(true)
        val layoutToCancel: Job?
        val writeToCancel: Job?
        synchronized(stateLock) {
            layoutToCancel = activeLayoutJob
            writeToCancel = activeWriteJob
            activeLayoutJob = null
            activeWriteJob = null
        }
        layoutToCancel?.cancel()
        writeToCancel?.cancel()
        tryInvokeAdapterFinished()
        super.onFinish()
    }

    private fun tryInvokeAdapterFinished() {
        if (finishRequested.get() && inFlightWrites.get() == 0 && inFlightLayouts.get() == 0) {
            if (finishedDelivered.compareAndSet(false, true)) {
                adapterScope.cancel()
                onAdapterFinished?.invoke()
            }
        }
    }
}
