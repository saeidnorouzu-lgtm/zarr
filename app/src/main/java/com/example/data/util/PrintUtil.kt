package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import com.example.data.preferences.LabelVerticalAlignment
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

object PrintUtil {

    /**
     * چرخش بیت‌مپ تصویر به میزان درجه دلخواه (مثلاً ۹۰ یا ۲۷۰ درجه)
     */
    fun rotateBitmap(source: Bitmap, angleDegrees: Float): Bitmap {
        if (angleDegrees == 0f) return source
        val matrix = Matrix().apply { postRotate(angleDegrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    /**
     * چرخش ایمن بیت‌مپ با آزادسازی فوری بیت‌مپ مبدأ در صورت ساخت نسخه جدید (مناسب برای جریان تولید لیبل).
     */
    fun rotateBitmapAndRecycleSource(source: Bitmap, angleDegrees: Float): Bitmap {
        if (angleDegrees == 0f) return source
        val rotated = rotateBitmap(source, angleDegrees)
        if (rotated !== source && !source.isRecycled) {
            source.recycle()
        }
        return rotated
    }

    /**
     * بررسی حضور شماره صفحه (صفر-مبنا) در بازه‌های درخواستی سیستم چاپ اندروید.
     */
    internal fun isPageInRanges(pageIndexZeroBased: Int, ranges: Array<out PageRange>?): Boolean {
        if (ranges == null || ranges.isEmpty()) return true
        for (range in ranges) {
            if (range == PageRange.ALL_PAGES) return true
            if (pageIndexZeroBased >= range.start && pageIndexZeroBased <= range.end) {
                return true
            }
        }
        return false
    }

    /**
     * تبدیل لیست صفحات نوشته‌شده (صفر-مبنا) به آرایه استاندارد [PageRange] جهت اعلام دقیق به Print Framework.
     */
    internal fun computeWrittenPageRanges(writtenZeroBasedIndices: List<Int>, totalPages: Int): Array<PageRange> {
        if (writtenZeroBasedIndices.isEmpty()) return emptyArray()
        if (writtenZeroBasedIndices.size == totalPages &&
            writtenZeroBasedIndices.first() == 0 &&
            writtenZeroBasedIndices.last() == totalPages - 1
        ) {
            return arrayOf(PageRange.ALL_PAGES)
        }
        val sorted = writtenZeroBasedIndices.sorted()
        val ranges = ArrayList<PageRange>()
        var start = sorted[0]
        var prev = sorted[0]
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                ranges.add(PageRange(start, prev))
                start = cur
                prev = cur
            }
        }
        ranges.add(PageRange(start, prev))
        return ranges.toTypedArray()
    }

    /**
     * چاپ مستقیم بیت‌مپ لیبل با استفاده از سیستم پرینت نیتیو اندروید و تناسب دقیق با ابعاد برگه.
     * تولید PDF و نوشتن در فایل چاپ خارج از Main Thread انجام می‌شود و از کپی ایمن بیت‌مپ استفاده می‌گردد
     * تا بسته شدن دیالوگ پیش‌نمایش هرگز باعث crash یا recycle شدن بیت‌مپ در حال چاپ نشود.
     */
    fun printLabelBitmap(
        context: Context,
        bitmap: Bitmap,
        jobName: String = "چاپ_لیبل_طلا",
        copies: Int = 1,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
    ) {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager == null) {
                Toast.makeText(context, "سرویس چاپ در این دستگاه پشتیبانی نمی‌شود.", Toast.LENGTH_LONG).show()
                return
            }

            val pageCount = copies.coerceAtLeast(1)
            // ایجاد یک نسخه مستقل برای آداپتور چاپ تا در onFinish به‌طور امن recycle شود و با UI تداخل نداشته باشد
            val ownedCopy = if (!bitmap.isRecycled) {
                bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
            } else {
                null
            } ?: return

            val adapter = createStreamingLabelPrintAdapter(
                jobName = jobName,
                pageCount = pageCount,
                alignment = alignment,
                offsetMm = offsetMm,
                horizontalOffsetMm = horizontalOffsetMm,
                ioDispatcher = ioDispatcher,
                mainDispatcher = mainDispatcher,
                bitmapProvider = { ownedCopy to false },
                onAdapterFinished = {
                    if (!ownedCopy.isRecycled) {
                        ownedCopy.recycle()
                    }
                }
            )

            val defaultMediaSize = PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()
            val attributes = PrintAttributes.Builder()
                .setMediaSize(defaultMediaSize)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            printManager.print(jobName, adapter, attributes)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "خطا در ارسال به پرینتر: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * چاپ مستقیم چندین لیبل به‌صورت جریانی (تولید یک بیت‌مپ در لحظه و آزادسازی فوری پس از رسم هر صفحه) (PERF-04 / PERF-18).
     * از نگهداری هم‌زمان ده‌ها یا صدها بیت‌مپ در حافظه و مسدود شدن Main Thread جلوگیری می‌کند.
     */
    fun printMultipleLabelsStreaming(
        context: Context,
        pageCount: Int,
        jobName: String = "چاپ_سریالی_لیبل_طلا",
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
        bitmapProvider: (pageIndexZeroBased: Int) -> Bitmap
    ) {
        if (pageCount <= 0) return
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager == null) {
                Toast.makeText(context, "سرویس چاپ در این دستگاه پشتیبانی نمی‌شود.", Toast.LENGTH_LONG).show()
                return
            }

            val adapter = createStreamingLabelPrintAdapter(
                jobName = jobName,
                pageCount = pageCount,
                alignment = alignment,
                offsetMm = offsetMm,
                horizontalOffsetMm = horizontalOffsetMm,
                ioDispatcher = ioDispatcher,
                mainDispatcher = mainDispatcher,
                bitmapProvider = { idx -> bitmapProvider(idx) to true }
            )

            val attributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape())
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, attributes)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "خطا در ارسال به پرینتر: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * سازنده داخلی آداپتور چاپ لیبل (تکی یا سریالی جریانی) با پشتیبانی کامل از اجرای پس‌زمینه،
     * CancellationSignal، محدوده صفحات درخواستی (PageRange) و آزادسازی تضمینی منابع.
     */
    internal fun createStreamingLabelPrintAdapter(
        jobName: String,
        pageCount: Int,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
        bitmapProvider: (pageIndexZeroBased: Int) -> Pair<Bitmap, Boolean>,
        onAdapterFinished: (() -> Unit)? = null
    ): PrintDocumentAdapter = object : PrintDocumentAdapter() {
        private var currentAttributes: PrintAttributes? = null
        private val adapterScope = CoroutineScope(SupervisorJob() + ioDispatcher)
        private val stateLock = Any()
        private var activeWriteJob: Job? = null
        private val inFlightWrites = AtomicInteger(0)
        private val finishRequested = AtomicBoolean(false)
        private val finishedDelivered = AtomicBoolean(false)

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
            currentAttributes = newAttributes
            val info = PrintDocumentInfo.Builder("$jobName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pageCount)
                .build()
            val changed = oldAttributes == null || oldAttributes != newAttributes
            callback?.onLayoutFinished(info, changed)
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

            val attrsSnapshot = currentAttributes
            val callbackDone = AtomicBoolean(false)
            val cleanupDone = AtomicBoolean(false)
            var previousWriteToCancel: Job? = null
            lateinit var job: Job

            synchronized(stateLock) {
                if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
                    callback?.onWriteCancelled()
                    return
                }
                val prev = activeWriteJob
                previousWriteToCancel = prev
                inFlightWrites.incrementAndGet()
                job = adapterScope.launch(ioDispatcher, start = CoroutineStart.LAZY) {
                    var outcomeCode = 0 // 0 = cancelled, 1 = finished, 2 = failed
                    var writtenRanges: Array<PageRange> = emptyArray()
                    var failureMessage: String? = null
                    var pdfDoc: PdfDocument? = null
                    try {
                        prev?.cancelAndJoin()
                        if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                            outcomeCode = 0
                        } else {
                            pdfDoc = PdfDocument()
                            val mediaSize = attrsSnapshot?.mediaSize ?: PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()
                            val pageWidth = if (mediaSize.widthMils > 0) (mediaSize.widthMils * 72 / 1000) else 432
                            val pageHeight = if (mediaSize.heightMils > 0) (mediaSize.heightMils * 72 / 1000) else 288

                            val marginH = (pageWidth * 0.03f).coerceAtLeast(8f)
                            val marginV = (pageHeight * 0.04f).coerceAtLeast(10f)
                            val usableW = (pageWidth - (marginH * 2f)).coerceAtLeast(10f)
                            val usableH = (pageHeight - (marginV * 2f)).coerceAtLeast(10f)
                            val pointsPerMm = 72f / 25.4f
                            val hOffset = horizontalOffsetMm * pointsPerMm
                            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

                            val writtenIndices = ArrayList<Int>(pageCount)
                            var outPageNum = 1
                            var cancelled = false
                            for (idx in 0 until pageCount) {
                                if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                                    cancelled = true
                                    break
                                }
                                if (!isPageInRanges(idx, pages)) continue

                                val (bmp, shouldRecycle) = bitmapProvider(idx)
                                try {
                                    if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                                        cancelled = true
                                        break
                                    }
                                    if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) continue
                                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, outPageNum).create()
                                    val scale = minOf(usableW / bmp.width.toFloat(), usableH / bmp.height.toFloat())
                                    val destW = bmp.width * scale
                                    val destH = bmp.height * scale
                                    val baseLeft = (pageWidth - destW) / 2f
                                    val left = (baseLeft + hOffset).coerceIn(
                                        marginH / 2f,
                                        (pageWidth - destW - (marginH / 2f)).coerceAtLeast(0f)
                                    )
                                    val top = calculateVerticalPosition(
                                        pageHeight = pageHeight.toFloat(),
                                        destH = destH,
                                        marginV = marginV,
                                        alignment = alignment,
                                        offsetMm = offsetMm,
                                        pointsPerMm = pointsPerMm
                                    )
                                    val destRect = RectF(left, top, left + destW, top + destH)
                                    val page = pdfDoc.startPage(pageInfo)
                                    try {
                                        val canvas = page.canvas
                                        canvas.drawColor(Color.WHITE)
                                        canvas.drawBitmap(bmp, null, destRect, drawPaint)
                                    } finally {
                                        pdfDoc.finishPage(page)
                                    }
                                    writtenIndices.add(idx)
                                    outPageNum++
                                } finally {
                                    if (shouldRecycle && !bmp.isRecycled) {
                                        bmp.recycle()
                                    }
                                }
                            }

                            if (cancelled || cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                                outcomeCode = 0
                            } else {
                                var writeCloseError: Throwable? = null
                                val outStream = FileOutputStream(fd)
                                try {
                                    pdfDoc.writeTo(outStream)
                                    outStream.flush()
                                } finally {
                                    try {
                                        outStream.close()
                                    } catch (closeErr: Throwable) {
                                        writeCloseError = closeErr
                                    }
                                }
                                // اگر حین writeTo یا close لغو رخ داده باشد، هرگز موفقیت چاپ اعلام نمی‌شود
                                if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                                    outcomeCode = 0
                                } else if (writeCloseError != null) {
                                    throw writeCloseError!!
                                } else {
                                    writtenRanges = computeWrittenPageRanges(writtenIndices, pageCount)
                                    outcomeCode = 1
                                }
                            }
                        }
                    } catch (_: CancellationException) {
                        outcomeCode = 0
                    } catch (t: Throwable) {
                        t.printStackTrace()
                        if (cancellationSignal?.isCanceled == true || !coroutineContext.isActive || finishRequested.get()) {
                            outcomeCode = 0
                        } else {
                            outcomeCode = 2
                            failureMessage = t.localizedMessage ?: t.message
                        }
                    } finally {
                        var closeErr: Throwable? = null
                        if (pdfDoc != null) {
                            try {
                                pdfDoc.close()
                            } catch (t: Throwable) {
                                closeErr = t
                            }
                        }
                        if (closeErr != null && outcomeCode == 1 &&
                            cancellationSignal?.isCanceled != true &&
                            !finishRequested.get()
                        ) {
                            outcomeCode = 2
                            failureMessage = closeErr.localizedMessage ?: closeErr.message ?: "خطا در بستن سند چاپ"
                        }

                        synchronized(stateLock) {
                            if (activeWriteJob === job) {
                                activeWriteJob = null
                            }
                        }
                        val remaining = if (cleanupDone.compareAndSet(false, true)) {
                            inFlightWrites.decrementAndGet()
                        } else {
                            inFlightWrites.get()
                        }
                        val shouldDeliverCallback = callbackDone.compareAndSet(false, true)
                        val shouldFinishAdapter = finishRequested.get() &&
                            remaining == 0 &&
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

            // تضمین کاهش شمارنده، تحویل callback لغو و اجرای onAdapterFinished حتی در لغو پیش از شروع Worker
            job.invokeOnCompletion { throwable ->
                if (cleanupDone.compareAndSet(false, true)) {
                    synchronized(stateLock) {
                        if (activeWriteJob === job) {
                            activeWriteJob = null
                        }
                    }
                    val remaining = inFlightWrites.decrementAndGet()
                    val shouldDeliverCallback = callbackDone.compareAndSet(false, true)
                    val shouldFinishAdapter = finishRequested.get() &&
                        remaining == 0 &&
                        finishedDelivered.compareAndSet(false, true)
                    if (shouldDeliverCallback || shouldFinishAdapter) {
                        CoroutineScope(NonCancellable + mainDispatcher).launch {
                            if (shouldDeliverCallback) {
                                if (throwable != null && throwable !is CancellationException &&
                                    cancellationSignal?.isCanceled != true && !finishRequested.get()
                                ) {
                                    callback?.onWriteFailed(throwable.localizedMessage ?: throwable.message)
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

            cancellationSignal?.setOnCancelListener { job.cancel() }
            if (cancellationSignal?.isCanceled == true || finishRequested.get()) {
                job.cancel()
            }
            job.start()
        }

        override fun onFinish() {
            finishRequested.set(true)
            val jobToCancel = synchronized(stateLock) {
                activeWriteJob.also { activeWriteJob = null }
            }
            jobToCancel?.cancel()
            if (inFlightWrites.get() == 0 && finishedDelivered.compareAndSet(false, true)) {
                adapterScope.cancel()
                onAdapterFinished?.invoke()
            }
            super.onFinish()
        }
    }

    /**
     * ایجاد تصویر آماده چاپ بر روی بوم استاندارد Index Card 4x6 با قرارگیری در بالا / وسط / پایین کاغذ
     */
    fun createPrintReady4x6Bitmap(
        source: Bitmap,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        targetWidth: Int = 1200,
        targetHeight: Int = 800
    ): Bitmap {
        val result = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)

        val marginH = targetWidth * 0.03f
        val marginV = targetHeight * 0.04f
        val usableW = targetWidth - (marginH * 2f)
        val usableH = targetHeight - (marginV * 2f)

        val scale = minOf(usableW / source.width.toFloat(), usableH / source.height.toFloat())
        val destW = source.width * scale
        val destH = source.height * scale

        val pixelsPerMmH = targetWidth / 152.4f
        val pixelsPerMmV = targetHeight / 101.6f

        val baseLeft = (targetWidth - destW) / 2f
        val hOffset = horizontalOffsetMm * pixelsPerMmH
        val left = (baseLeft + hOffset).coerceIn(marginH / 2f, targetWidth - destW - (marginH / 2f))

        val top = calculateVerticalPosition(
            pageHeight = targetHeight.toFloat(),
            destH = destH,
            marginV = marginV,
            alignment = alignment,
            offsetMm = offsetMm,
            pointsPerMm = pixelsPerMmV
        )

        val destRect = RectF(left, top, left + destW, top + destH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, destRect, paint)

        return result
    }

    /**
     * تولید فایل مستقیم PDF استاندارد Index Card 4x6 با تراز دقیق بالا / وسط / پایین (با نوشتن اتمی و پشتیبانی لغو).
     */
    fun createPdfFile(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String,
        copies: Int = 1,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val pdfDoc = PdfDocument()
        return try {
            val mediaSize = PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()
            val pageWidth = (mediaSize.widthMils * 72 / 1000) // 432
            val pageHeight = (mediaSize.heightMils * 72 / 1000) // 288
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()

            val marginH = (pageWidth * 0.03f).coerceAtLeast(8f)
            val marginV = (pageHeight * 0.04f).coerceAtLeast(10f)
            val usableW = pageWidth - (marginH * 2f)
            val usableH = pageHeight - (marginV * 2f)

            val scale = minOf(usableW / bitmap.width.toFloat(), usableH / bitmap.height.toFloat())
            val destW = bitmap.width * scale
            val destH = bitmap.height * scale

            val pointsPerMm = 72f / 25.4f
            val baseLeft = (pageWidth - destW) / 2f
            val hOffset = horizontalOffsetMm * pointsPerMm
            val left = (baseLeft + hOffset).coerceIn(marginH / 2f, (pageWidth - destW - (marginH / 2f)).coerceAtLeast(0f))

            val top = calculateVerticalPosition(
                pageHeight = pageHeight.toFloat(),
                destH = destH,
                marginV = marginV,
                alignment = alignment,
                offsetMm = offsetMm,
                pointsPerMm = pointsPerMm
            )

            val destRect = RectF(left, top, left + destW, top + destH)
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            val pageCount = copies.coerceAtLeast(1)
            for (i in 0 until pageCount) {
                if (isCancelled()) return null
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(bitmap, null, destRect, drawPaint)
                pdfDoc.finishPage(page)
            }

            if (isCancelled()) return null
            val cachePath = File(context.cacheDir, "pdf")
            if (!cachePath.exists()) cachePath.mkdirs()
            val targetFile = File(cachePath, "${filenamePrefix}_${AtomicExportFileWriter.uniqueExportToken()}.pdf")
            AtomicExportFileWriter.writeAtomically(targetFile, isCancelled) { tmp ->
                FileOutputStream(tmp).use { out ->
                    pdfDoc.writeTo(out)
                    out.flush()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDoc.close() }
        }
    }

    suspend fun createPdfFileAsync(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String,
        copies: Int = 1,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.IO) {
        createPdfFile(
            context = context,
            bitmap = bitmap,
            filenamePrefix = filenamePrefix,
            copies = copies,
            alignment = alignment,
            offsetMm = offsetMm,
            horizontalOffsetMm = horizontalOffsetMm,
            isCancelled = isCancelled
        )
    }

    /**
     * چاپ مستقیم چندین لیبل مجزا (سازگار با فراخوانی قبلی؛ تولید PDF خارج از Main Thread و با پشتیبانی PageRange).
     */
    fun printMultipleLabelBitmaps(
        context: Context,
        bitmaps: List<Bitmap>,
        jobName: String = "چاپ_سریالی_لیبل_طلا",
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f
    ) {
        if (bitmaps.isEmpty()) return
        if (bitmaps.size == 1) {
            printLabelBitmap(
                context = context,
                bitmap = bitmaps.first(),
                jobName = jobName,
                copies = 1,
                alignment = alignment,
                offsetMm = offsetMm,
                horizontalOffsetMm = horizontalOffsetMm
            )
            return
        }
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager == null) {
                Toast.makeText(context, "سرویس چاپ در این دستگاه پشتیبانی نمی‌شود.", Toast.LENGTH_LONG).show()
                return
            }

            val adapter = createStreamingLabelPrintAdapter(
                jobName = jobName,
                pageCount = bitmaps.size,
                alignment = alignment,
                offsetMm = offsetMm,
                horizontalOffsetMm = horizontalOffsetMm,
                bitmapProvider = { idx -> bitmaps[idx] to false }
            )

            val attributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape())
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, adapter, attributes)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "خطا در ارسال به پرینتر: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * تولید جریانی فایل PDF چندصفحه‌ای لیبل‌ها با مصرف حافظه ثابت O(1) (تولید یک بیت‌مپ، رسم و recycle فوری) (PERF-18).
     */
    fun createMultiLabelPdfFileStreaming(
        context: Context,
        pageCount: Int,
        filenamePrefix: String,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        isCancelled: () -> Boolean = { false },
        bitmapProvider: (pageIndexZeroBased: Int) -> Bitmap
    ): File? {
        if (pageCount <= 0) return null
        val pdfDoc = PdfDocument()
        return try {
            val mediaSize = PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()
            val pageWidth = (mediaSize.widthMils * 72 / 1000)
            val pageHeight = (mediaSize.heightMils * 72 / 1000)

            val marginH = (pageWidth * 0.03f).coerceAtLeast(8f)
            val marginV = (pageHeight * 0.04f).coerceAtLeast(10f)
            val usableW = pageWidth - (marginH * 2f)
            val usableH = pageHeight - (marginV * 2f)
            val pointsPerMm = 72f / 25.4f
            val hOffset = horizontalOffsetMm * pointsPerMm
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            for (idx in 0 until pageCount) {
                if (isCancelled()) return null
                val bmp = bitmapProvider(idx)
                try {
                    if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) continue
                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                    val scale = minOf(usableW / bmp.width.toFloat(), usableH / bmp.height.toFloat())
                    val destW = bmp.width * scale
                    val destH = bmp.height * scale
                    val baseLeft = (pageWidth - destW) / 2f
                    val left = (baseLeft + hOffset).coerceIn(
                        marginH / 2f,
                        (pageWidth - destW - (marginH / 2f)).coerceAtLeast(0f)
                    )
                    val top = calculateVerticalPosition(
                        pageHeight = pageHeight.toFloat(),
                        destH = destH,
                        marginV = marginV,
                        alignment = alignment,
                        offsetMm = offsetMm,
                        pointsPerMm = pointsPerMm
                    )
                    val destRect = RectF(left, top, left + destW, top + destH)
                    val page = pdfDoc.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(bmp, null, destRect, drawPaint)
                    pdfDoc.finishPage(page)
                } finally {
                    if (!bmp.isRecycled) {
                        bmp.recycle()
                    }
                }
            }

            if (isCancelled()) return null
            val cachePath = File(context.cacheDir, "pdf")
            if (!cachePath.exists()) cachePath.mkdirs()
            val targetFile = File(cachePath, "${filenamePrefix}_all_${AtomicExportFileWriter.uniqueExportToken()}.pdf")
            AtomicExportFileWriter.writeAtomically(targetFile, isCancelled) { tmp ->
                FileOutputStream(tmp).use { out ->
                    pdfDoc.writeTo(out)
                    out.flush()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDoc.close() }
        }
    }

    suspend fun createMultiLabelPdfFileStreamingAsync(
        context: Context,
        pageCount: Int,
        filenamePrefix: String,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        isCancelled: () -> Boolean = { false },
        bitmapProvider: (pageIndexZeroBased: Int) -> Bitmap
    ): File? = withContext(Dispatchers.Default) {
        createMultiLabelPdfFileStreaming(
            context = context,
            pageCount = pageCount,
            filenamePrefix = filenamePrefix,
            alignment = alignment,
            offsetMm = offsetMm,
            horizontalOffsetMm = horizontalOffsetMm,
            isCancelled = isCancelled,
            bitmapProvider = bitmapProvider
        )
    }

    /**
     * تولید یک فایل PDF چندصفحه‌ای شامل تمام بارکدهای سریالی یک پارت (سازگار با API قبلی + نوشتن اتمی و پشتیبانی لغو).
     */
    fun createMultiLabelPdfFile(
        context: Context,
        bitmaps: List<Bitmap>,
        filenamePrefix: String,
        alignment: LabelVerticalAlignment = LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (bitmaps.isEmpty()) return null
        if (bitmaps.size == 1) {
            return createPdfFile(
                context = context,
                bitmap = bitmaps.first(),
                filenamePrefix = filenamePrefix,
                copies = 1,
                alignment = alignment,
                offsetMm = offsetMm,
                horizontalOffsetMm = horizontalOffsetMm,
                isCancelled = isCancelled
            )
        }
        val pdfDoc = PdfDocument()
        return try {
            val mediaSize = PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()
            val pageWidth = (mediaSize.widthMils * 72 / 1000)
            val pageHeight = (mediaSize.heightMils * 72 / 1000)

            val marginH = (pageWidth * 0.03f).coerceAtLeast(8f)
            val marginV = (pageHeight * 0.04f).coerceAtLeast(10f)
            val usableW = pageWidth - (marginH * 2f)
            val usableH = pageHeight - (marginV * 2f)
            val pointsPerMm = 72f / 25.4f
            val hOffset = horizontalOffsetMm * pointsPerMm
            val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            bitmaps.forEachIndexed { idx, bmp ->
                if (isCancelled()) return null
                if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) return@forEachIndexed
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val scale = minOf(usableW / bmp.width.toFloat(), usableH / bmp.height.toFloat())
                val destW = bmp.width * scale
                val destH = bmp.height * scale
                val baseLeft = (pageWidth - destW) / 2f
                val left = (baseLeft + hOffset).coerceIn(
                    marginH / 2f,
                    (pageWidth - destW - (marginH / 2f)).coerceAtLeast(0f)
                )
                val top = calculateVerticalPosition(
                    pageHeight = pageHeight.toFloat(),
                    destH = destH,
                    marginV = marginV,
                    alignment = alignment,
                    offsetMm = offsetMm,
                    pointsPerMm = pointsPerMm
                )
                val destRect = RectF(left, top, left + destW, top + destH)
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(bmp, null, destRect, drawPaint)
                pdfDoc.finishPage(page)
            }

            if (isCancelled()) return null
            val cachePath = File(context.cacheDir, "pdf")
            if (!cachePath.exists()) cachePath.mkdirs()
            val targetFile = File(cachePath, "${filenamePrefix}_all_${AtomicExportFileWriter.uniqueExportToken()}.pdf")
            AtomicExportFileWriter.writeAtomically(targetFile, isCancelled) { tmp ->
                FileOutputStream(tmp).use { out ->
                    pdfDoc.writeTo(out)
                    out.flush()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDoc.close() }
        }
    }

    /**
     * محاسبه مکان عمودی (top) بر روی کاغذ بر اساس تراز انتخابی (بالا/وسط/پایین) و آفست
     */
    fun calculateVerticalPosition(
        pageHeight: Float,
        destH: Float,
        marginV: Float,
        alignment: LabelVerticalAlignment,
        offsetMm: Float,
        pointsPerMm: Float
    ): Float {
        val usableH = pageHeight - (marginV * 2f)
        val availableSpace = (usableH - destH).coerceAtLeast(0f)

        val baseTop = when (alignment) {
            LabelVerticalAlignment.TOP -> marginV
            LabelVerticalAlignment.CENTER -> marginV + (availableSpace / 2f)
            LabelVerticalAlignment.BOTTOM -> marginV + availableSpace
        }

        val offsetShift = offsetMm * pointsPerMm
        val maxTop = (pageHeight - destH - marginV).coerceAtLeast(marginV)
        return (baseTop + offsetShift).coerceIn(marginV, maxTop)
    }
}
