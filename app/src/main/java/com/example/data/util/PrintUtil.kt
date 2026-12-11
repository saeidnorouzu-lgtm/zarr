package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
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
import java.io.FileOutputStream

import android.graphics.RectF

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
     * چاپ مستقیم بیت‌مپ لیبل با استفاده از سیستم پرینت نیتیو اندروید و تناسب دقیق با ابعاد برگه
     */
    fun printLabelBitmap(
        context: Context,
        bitmap: Bitmap,
        jobName: String = "چاپ_لیبل_طلا",
        copies: Int = 1,
        alignment: com.example.data.preferences.LabelVerticalAlignment = com.example.data.preferences.LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f
    ) {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager == null) {
                Toast.makeText(context, "سرویس چاپ در این دستگاه پشتیبانی نمی‌شود.", Toast.LENGTH_LONG).show()
                return
            }

            val pageCount = copies.coerceAtLeast(1)

            val adapter = object : PrintDocumentAdapter() {
                private var currentAttributes: PrintAttributes? = null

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
                    currentAttributes = newAttributes

                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(pageCount)
                        .build()

                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    val pdfDoc = PdfDocument()
                    try {
                        val mediaSize = currentAttributes?.mediaSize ?: PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()

                        // تبدیل میلی‌اینچ به پوینت (1/72 اینچ) بر اساس ابعاد واقعی درخواستی پرینت اسپولر
                        val pageWidth = if (mediaSize.widthMils > 0) {
                            (mediaSize.widthMils * 72 / 1000)
                        } else {
                            432
                        }
                        val pageHeight = if (mediaSize.heightMils > 0) {
                            (mediaSize.heightMils * 72 / 1000)
                        } else {
                            288
                        }

                        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()

                        // حاشیه امن ۴٪ (حداقل ۱۰ پوینت) جهت اطمینان از عدم برش کادر بالا یا پایین
                        val marginH = (pageWidth * 0.03f).coerceAtLeast(8f)
                        val marginV = (pageHeight * 0.04f).coerceAtLeast(10f)
                        val usableW = (pageWidth - (marginH * 2f)).coerceAtLeast(10f)
                        val usableH = (pageHeight - (marginV * 2f)).coerceAtLeast(10f)

                        val scale = minOf(usableW / bitmap.width.toFloat(), usableH / bitmap.height.toFloat())
                        val destW = bitmap.width * scale
                        val destH = bitmap.height * scale

                        val pointsPerMm = 72f / 25.4f

                        // محاسبه موقعیت افقی همراه با کالیبراسیون آفست از کنار
                        val baseLeft = (pageWidth - destW) / 2f
                        val hOffset = horizontalOffsetMm * pointsPerMm
                        val left = (baseLeft + hOffset).coerceIn(marginH / 2f, (pageWidth - destW - (marginH / 2f)).coerceAtLeast(0f))

                        // محاسبه دقیق موقعیت عمودی بر اساس تراز بالا / وسط / پایین و آفست میلی‌متری
                        val top = calculateVerticalPosition(
                            pageHeight = pageHeight.toFloat(),
                            destH = destH,
                            marginV = marginV,
                            alignment = alignment,
                            offsetMm = offsetMm,
                            pointsPerMm = pointsPerMm
                        )

                        val destRect = RectF(left, top, left + destW, top + destH)

                        // تولید تعداد صفحات مطابق با تعداد کپی درخواستی
                        for (i in 0 until pageCount) {
                            if (cancellationSignal?.isCanceled == true) {
                                callback?.onWriteCancelled()
                                return
                            }
                            val page = pdfDoc.startPage(pageInfo)
                            val canvas = page.canvas

                            canvas.drawColor(Color.WHITE)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                            canvas.drawBitmap(bitmap, null, destRect, paint)
                            pdfDoc.finishPage(page)
                        }

                        destination?.fileDescriptor?.let { fd ->
                            FileOutputStream(fd).use { out ->
                                pdfDoc.writeTo(out)
                            }
                        }

                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        e.printStackTrace()
                        callback?.onWriteFailed(e.localizedMessage)
                    } finally {
                        pdfDoc.close()
                    }
                }
            }

            // تعیین خروجی پیش‌فرض با سایز Index Card 4x6 به صورت کاملاً افقی (Landscape)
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
     * ایجاد تصویر آماده چاپ بر روی بوم استاندارد Index Card 4x6 با قرارگیری در بالا / وسط / پایین کاغذ
     */
    fun createPrintReady4x6Bitmap(
        source: Bitmap,
        alignment: com.example.data.preferences.LabelVerticalAlignment = com.example.data.preferences.LabelVerticalAlignment.CENTER,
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
     * تولید فایل مستقیم PDF استاندارد Index Card 4x6 با تراز دقیق بالا / وسط / پایین
     */
    fun createPdfFile(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String,
        copies: Int = 1,
        alignment: com.example.data.preferences.LabelVerticalAlignment = com.example.data.preferences.LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f
    ): java.io.File? {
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
            val left = (baseLeft + hOffset).coerceIn(marginH / 2f, pageWidth - destW - (marginH / 2f))

            val top = calculateVerticalPosition(
                pageHeight = pageHeight.toFloat(),
                destH = destH,
                marginV = marginV,
                alignment = alignment,
                offsetMm = offsetMm,
                pointsPerMm = pointsPerMm
            )

            val destRect = RectF(left, top, left + destW, top + destH)

            val pageCount = copies.coerceAtLeast(1)
            for (i in 0 until pageCount) {
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bitmap, null, destRect, paint)
                pdfDoc.finishPage(page)
            }

            val cachePath = java.io.File(context.cacheDir, "pdf")
            if (!cachePath.exists()) cachePath.mkdirs()
            val file = java.io.File(cachePath, "${filenamePrefix}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out ->
                pdfDoc.writeTo(out)
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            pdfDoc.close()
        }
    }

    /**
     * چاپ مستقیم چندین لیبل مجزا (مثلاً بارکدهای سریالی یک پارت سکه پارسیان، شمش یا سکه بانکی) پشت‌سرهم
     */
    fun printMultipleLabelBitmaps(
        context: Context,
        bitmaps: List<Bitmap>,
        jobName: String = "چاپ_سریالی_لیبل_طلا",
        alignment: com.example.data.preferences.LabelVerticalAlignment = com.example.data.preferences.LabelVerticalAlignment.CENTER,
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

            val pageCount = bitmaps.size

            val adapter = object : PrintDocumentAdapter() {
                private var currentAttributes: PrintAttributes? = null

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
                    currentAttributes = newAttributes
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(pageCount)
                        .build()
                    callback?.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback?
                ) {
                    val pdfDoc = PdfDocument()
                    try {
                        val mediaSize = currentAttributes?.mediaSize ?: PrintAttributes.MediaSize.NA_INDEX_4X6.asLandscape()
                        val pageWidth = if (mediaSize.widthMils > 0) (mediaSize.widthMils * 72 / 1000) else 432
                        val pageHeight = if (mediaSize.heightMils > 0) (mediaSize.heightMils * 72 / 1000) else 288

                        val marginH = (pageWidth * 0.03f).coerceAtLeast(8f)
                        val marginV = (pageHeight * 0.04f).coerceAtLeast(10f)
                        val usableW = (pageWidth - (marginH * 2f)).coerceAtLeast(10f)
                        val usableH = (pageHeight - (marginV * 2f)).coerceAtLeast(10f)
                        val pointsPerMm = 72f / 25.4f
                        val hOffset = horizontalOffsetMm * pointsPerMm

                        bitmaps.forEachIndexed { idx, bmp ->
                            if (cancellationSignal?.isCanceled == true) {
                                callback?.onWriteCancelled()
                                return
                            }
                            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                            val scale = minOf(usableW / bmp.width.toFloat(), usableH / bmp.height.toFloat())
                            val destW = bmp.width * scale
                            val destH = bmp.height * scale
                            val baseLeft = (pageWidth - destW) / 2f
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
                            val page = pdfDoc.startPage(pageInfo)
                            val canvas = page.canvas
                            canvas.drawColor(Color.WHITE)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                            canvas.drawBitmap(bmp, null, destRect, paint)
                            pdfDoc.finishPage(page)
                        }

                        destination?.fileDescriptor?.let { fd ->
                            FileOutputStream(fd).use { out ->
                                pdfDoc.writeTo(out)
                            }
                        }
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        e.printStackTrace()
                        callback?.onWriteFailed(e.localizedMessage)
                    } finally {
                        pdfDoc.close()
                    }
                }
            }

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
     * تولید یک فایل PDF چندصفحه‌ای شامل تمام بارکدهای سریالی یک پارت
     */
    fun createMultiLabelPdfFile(
        context: Context,
        bitmaps: List<Bitmap>,
        filenamePrefix: String,
        alignment: com.example.data.preferences.LabelVerticalAlignment = com.example.data.preferences.LabelVerticalAlignment.CENTER,
        offsetMm: Float = 0f,
        horizontalOffsetMm: Float = 0f
    ): java.io.File? {
        if (bitmaps.isEmpty()) return null
        if (bitmaps.size == 1) {
            return createPdfFile(
                context = context,
                bitmap = bitmaps.first(),
                filenamePrefix = filenamePrefix,
                copies = 1,
                alignment = alignment,
                offsetMm = offsetMm,
                horizontalOffsetMm = horizontalOffsetMm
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

            bitmaps.forEachIndexed { idx, bmp ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val scale = minOf(usableW / bmp.width.toFloat(), usableH / bmp.height.toFloat())
                val destW = bmp.width * scale
                val destH = bmp.height * scale
                val baseLeft = (pageWidth - destW) / 2f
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
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bmp, null, destRect, paint)
                pdfDoc.finishPage(page)
            }

            val cachePath = java.io.File(context.cacheDir, "pdf")
            if (!cachePath.exists()) cachePath.mkdirs()
            val file = java.io.File(cachePath, "${filenamePrefix}_all_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { out ->
                pdfDoc.writeTo(out)
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            pdfDoc.close()
        }
    }

    /**
     * محاسبه مکان عمودی (top) بر روی کاغذ بر اساس تراز انتخابی (بالا/وسط/پایین) و آفست
     */
    fun calculateVerticalPosition(
        pageHeight: Float,
        destH: Float,
        marginV: Float,
        alignment: com.example.data.preferences.LabelVerticalAlignment,
        offsetMm: Float,
        pointsPerMm: Float
    ): Float {
        val usableH = pageHeight - (marginV * 2f)
        val availableSpace = (usableH - destH).coerceAtLeast(0f)

        val baseTop = when (alignment) {
            com.example.data.preferences.LabelVerticalAlignment.TOP -> marginV
            com.example.data.preferences.LabelVerticalAlignment.CENTER -> marginV + (availableSpace / 2f)
            com.example.data.preferences.LabelVerticalAlignment.BOTTOM -> marginV + availableSpace
        }

        val offsetShift = offsetMm * pointsPerMm
        val maxTop = (pageHeight - destH - marginV).coerceAtLeast(marginV)
        return (baseTop + offsetShift).coerceIn(marginV, maxTop)
    }
}
