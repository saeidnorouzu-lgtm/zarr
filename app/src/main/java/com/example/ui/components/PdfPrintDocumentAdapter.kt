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
import kotlinx.coroutines.CoroutineStart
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
 * - در صورت مشخص بودن تعداد صفحات (یا ثبت آن در تولید سند)، بدون بازخوانی فایل پاسخ `onLayout` را صادر می‌کند.
 * - در غیر این صورت، شمارش واقعی صفحات را در `onLayout` خارج از Main Thread (با `RandomAccessFile`) انجام می‌دهد.
 * - در `onWrite` برای چاپ `ALL_PAGES` (یا بازه کامل صفحات) مستقیماً کپی جریانی با بافر ۱۶ کیلوبایتی بدون `readBytes()` انجام می‌دهد،
 *   و برای انتخاب جزئی/غیرپیوسته (`PageRange[]`) زیرمجموعه‌سازی برداری بدون اتلاف انجام می‌دهد.
 * - با الگوی `CoroutineStart.LAZY` + `invokeOnCompletion` + محافظ تک‌اجرایی، حتی در لغو پیش از شروع Worker نیز
 *   شمارنده‌ها دقیقاً یک‌بار کاهش می‌یابند، callback یک‌بار روی Main صادر می‌شود و `onAdapterFinished` پس از پایان واقعی I/O اجرا می‌گردد.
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

    @Volatile
    private var discoveredPageCount: Int = pageCount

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
        val knownPages = discoveredPageCount.takeIf { it > 0 }
            ?: PdfPageSubsetter.lookupKnownPageCount(pdfFile)?.also { discoveredPageCount = it }
        if (knownPages != null && knownPages > 0) {
            val previousLayout = synchronized(stateLock) {
                activeLayoutJob.also { activeLayoutJob = null }
            }
            previousLayout?.cancel()
            val pdi = PrintDocumentInfo.Builder(documentName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(knownPages)
                .build()
            callback?.onLayoutFinished(pdi, changed)
            return
        }

        val callbackCompleted = AtomicBoolean(false)
        val cleanupDone = AtomicBoolean(false)
        var previousLayoutToCancel: Job? = null
        lateinit var job: Job

        synchronized(stateLock) {
            if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
                callback?.onLayoutCancelled()
                return
            }
            val previousLayout = activeLayoutJob
            previousLayoutToCancel = previousLayout
            inFlightLayouts.incrementAndGet()
            job = adapterScope.launch(ioDispatcher, start = CoroutineStart.LAZY) {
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
                            discoveredPageCount = counted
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
                    synchronized(stateLock) {
                        if (activeLayoutJob === job) {
                            activeLayoutJob = null
                        }
                    }
                    val remainingLayouts = if (cleanupDone.compareAndSet(false, true)) {
                        inFlightLayouts.decrementAndGet()
                    } else {
                        inFlightLayouts.get()
                    }
                    val shouldDeliverCallback = callbackCompleted.compareAndSet(false, true)
                    val shouldFinishAdapter = finishRequested.get() &&
                        inFlightWrites.get() == 0 &&
                        remainingLayouts == 0 &&
                        finishedDelivered.compareAndSet(false, true)
                    if (shouldDeliverCallback || shouldFinishAdapter) {
                        val finalOutcome = outcomeCode
                        val finalCount = resolvedCount
                        val finalError = failureMessage
                        CoroutineScope(NonCancellable + mainDispatcher).launch {
                            if (shouldDeliverCallback) {
                                when {
                                    finalOutcome == 1 &&
                                        cancellationSignal?.isCanceled != true &&
                                        !finishRequested.get() -> {
                                        val pdi = PrintDocumentInfo.Builder(documentName)
                                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                                            .setPageCount(finalCount)
                                            .build()
                                        callback?.onLayoutFinished(pdi, changed)
                                    }
                                    finalOutcome == 2 &&
                                        cancellationSignal?.isCanceled != true &&
                                        !finishRequested.get() -> {
                                        callback?.onLayoutFailed(finalError)
                                    }
                                    else -> callback?.onLayoutCancelled()
                                }
                            }
                            if (shouldFinishAdapter) {
                                adapterScope.cancel()
                                onAdapterFinished?.invoke()
                            }
                        }
                    }
                }
            }
            activeLayoutJob = job
        }

        previousLayoutToCancel?.cancel()

        // تضمین کاهش شمارنده، تحویل تک‌باره callback و پایان آداپتور حتی در لغو پیش از شروع Worker
        job.invokeOnCompletion { throwable ->
            if (cleanupDone.compareAndSet(false, true)) {
                synchronized(stateLock) {
                    if (activeLayoutJob === job) {
                        activeLayoutJob = null
                    }
                }
                val remainingLayouts = inFlightLayouts.decrementAndGet()
                val shouldDeliverCallback = callbackCompleted.compareAndSet(false, true)
                val shouldFinishAdapter = finishRequested.get() &&
                    inFlightWrites.get() == 0 &&
                    remainingLayouts == 0 &&
                    finishedDelivered.compareAndSet(false, true)
                if (shouldDeliverCallback || shouldFinishAdapter) {
                    CoroutineScope(NonCancellable + mainDispatcher).launch {
                        if (shouldDeliverCallback) {
                            if (throwable != null && throwable !is CancellationException &&
                                cancellationSignal?.isCanceled != true && !finishRequested.get()
                            ) {
                                callback?.onLayoutFailed(
                                    throwable.localizedMessage ?: throwable.message ?: "خطا در آماده‌سازی چیدمان چاپ PDF"
                                )
                            } else {
                                callback?.onLayoutCancelled()
                            }
                        }
                        if (shouldFinishAdapter) {
                            adapterScope.cancel()
                            onAdapterFinished?.invoke()
                        }
                    }
                }
            }
        }

        cancellationSignal?.setOnCancelListener {
            job.cancel()
        }
        if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
            job.cancel()
        }
        job.start()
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
        val cleanupDone = AtomicBoolean(false)
        var previousWriteToCancel: Job? = null
        lateinit var job: Job

        synchronized(stateLock) {
            if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
                callback?.onWriteCancelled()
                return
            }
            val previousWrite = activeWriteJob
            previousWriteToCancel = previousWrite
            inFlightWrites.incrementAndGet()
            job = adapterScope.launch(ioDispatcher, start = CoroutineStart.LAZY) {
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
                        val knownTotal = discoveredPageCount.takeIf { it > 0 }
                            ?: PdfPageSubsetter.lookupKnownPageCount(pdfFile)?.also { discoveredPageCount = it }
                            ?: -1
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
                                },
                                knownTotalPages = knownTotal
                            )
                            outStream.flush()
                        } finally {
                            try {
                                outStream.close()
                            } catch (closeErr: Throwable) {
                                writeCloseError = closeErr
                            }
                        }
                        if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                            outcomeCode = 0
                        } else if (writeCloseError != null) {
                            throw writeCloseError!!
                        } else {
                            if (subsetResult != null && subsetResult.totalPages > 0) {
                                discoveredPageCount = subsetResult.totalPages
                            }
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
                    synchronized(stateLock) {
                        if (activeWriteJob === job) {
                            activeWriteJob = null
                        }
                    }
                    val remainingWrites = if (cleanupDone.compareAndSet(false, true)) {
                        inFlightWrites.decrementAndGet()
                    } else {
                        inFlightWrites.get()
                    }
                    val shouldDeliverCallback = callbackCompleted.compareAndSet(false, true)
                    val shouldFinishAdapter = finishRequested.get() &&
                        remainingWrites == 0 &&
                        inFlightLayouts.get() == 0 &&
                        finishedDelivered.compareAndSet(false, true)
                    if (shouldDeliverCallback || shouldFinishAdapter) {
                        val finalOutcome = outcomeCode
                        val finalRanges = writtenRanges
                        val finalError = failureMessage
                        CoroutineScope(NonCancellable + mainDispatcher).launch {
                            if (shouldDeliverCallback) {
                                when {
                                    finalOutcome == 1 &&
                                        cancellationSignal?.isCanceled != true &&
                                        !finishRequested.get() -> callback?.onWriteFinished(finalRanges)
                                    finalOutcome == 2 &&
                                        cancellationSignal?.isCanceled != true &&
                                        !finishRequested.get() -> callback?.onWriteFailed(finalError)
                                    else -> callback?.onWriteCancelled()
                                }
                            }
                            if (shouldFinishAdapter) {
                                adapterScope.cancel()
                                onAdapterFinished?.invoke()
                            }
                        }
                    }
                }
            }
            activeWriteJob = job
        }

        previousWriteToCancel?.cancel()

        // تضمین کاهش شمارنده، تحویل تک‌باره callback و پایان آداپتور حتی در لغو پیش از شروع Worker
        job.invokeOnCompletion { throwable ->
            if (cleanupDone.compareAndSet(false, true)) {
                synchronized(stateLock) {
                    if (activeWriteJob === job) {
                        activeWriteJob = null
                    }
                }
                val remainingWrites = inFlightWrites.decrementAndGet()
                val shouldDeliverCallback = callbackCompleted.compareAndSet(false, true)
                val shouldFinishAdapter = finishRequested.get() &&
                    remainingWrites == 0 &&
                    inFlightLayouts.get() == 0 &&
                    finishedDelivered.compareAndSet(false, true)
                if (shouldDeliverCallback || shouldFinishAdapter) {
                    CoroutineScope(NonCancellable + mainDispatcher).launch {
                        if (shouldDeliverCallback) {
                            if (throwable != null && throwable !is CancellationException &&
                                cancellationSignal?.isCanceled != true && !finishRequested.get()
                            ) {
                                callback?.onWriteFailed(
                                    throwable.localizedMessage ?: throwable.message ?: "خطا در ارسال فایل به چاپگر"
                                )
                            } else {
                                callback?.onWriteCancelled()
                            }
                        }
                        if (shouldFinishAdapter) {
                            adapterScope.cancel()
                            onAdapterFinished?.invoke()
                        }
                    }
                }
            }
        }

        cancellationSignal?.setOnCancelListener {
            job.cancel()
        }
        if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
            job.cancel()
        }
        job.start()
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
