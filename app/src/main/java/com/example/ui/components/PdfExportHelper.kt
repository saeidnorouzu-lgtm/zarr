package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.R
import com.example.data.db.CalculationEntity
import com.example.data.model.GoldCalculationResult
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.MarketItem
import com.example.data.model.NewsItem
import com.example.data.model.RefundReceipt
import com.example.data.model.SalesDetailedReportSummary
import com.example.data.preferences.SellerProfilePreferences
import com.example.data.util.AtomicExportFileWriter
import com.example.ui.screens.calculateItemLiveSellValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Locale

object PdfExportHelper {

    private val BOLD_TYPEFACE: Typeface by lazy { Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
    private val NORMAL_TYPEFACE: Typeface = Typeface.DEFAULT

    /**
     * نگه‌دارنده یک‌بار-دکود تصاویر تزئینی گوشه فاکتور برای یک سند کامل (PERF-18):
     * به جای دکود مجدد دو PNG در هر صفحه، یک بار در ابتدای سند دکود شده و در finally آزاد (recycle) می‌شود.
     */
    private class CornerFlowersHolder(context: Context) : Closeable {
        val leftBitmap: Bitmap?
        val rightBitmap: Bitmap?
        val mirroredRightBitmap: Bitmap?
        val paint: Paint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            isDither = true
        }

        init {
            val left = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.invoice_corner_left)
                    ?: BitmapFactory.decodeResource(context.resources, R.drawable.flower_corner_gold)
            }.getOrNull()
            val right = runCatching {
                BitmapFactory.decodeResource(context.resources, R.drawable.invoice_corner_right)
            }.getOrNull()
            leftBitmap = left
            rightBitmap = right
            mirroredRightBitmap = if (right == null && left != null) {
                runCatching {
                    val matrix = Matrix().apply { preScale(-1f, 1f) }
                    Bitmap.createBitmap(left, 0, 0, left.width, left.height, matrix, true)
                }.getOrNull()
            } else null
        }

        fun drawOn(canvas: Canvas, pageWidth: Float, pageHeight: Float) {
            try {
                val cornerW = minOf(135f, pageWidth * 0.23f)
                leftBitmap?.takeIf { !it.isRecycled && it.width > 0 }?.let { left ->
                    val leftH = cornerW * (left.height.toFloat() / left.width.toFloat())
                    val blDest = RectF(0f, pageHeight - leftH, cornerW, pageHeight)
                    canvas.drawBitmap(left, null, blDest, paint)
                }
                val rightDraw = rightBitmap ?: mirroredRightBitmap
                rightDraw?.takeIf { !it.isRecycled && it.width > 0 }?.let { right ->
                    val rightH = cornerW * (right.height.toFloat() / right.width.toFloat())
                    val brDest = RectF(pageWidth - cornerW, pageHeight - rightH, pageWidth, pageHeight)
                    canvas.drawBitmap(right, null, brDest, paint)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        override fun close() {
            mirroredRightBitmap?.let { if (!it.isRecycled) it.recycle() }
            if (rightBitmap != null && rightBitmap !== leftBitmap && !rightBitmap.isRecycled) {
                rightBitmap.recycle()
            }
            leftBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun writePdfDocumentAtomically(
        context: Context,
        pdfDocument: PdfDocument,
        fileName: String,
        subDir: String = "pdf_reports",
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val cacheDir = File(context.cacheDir, subDir)
        if (!cacheDir.exists()) cacheDir.mkdirs()
        val targetFile = File(cacheDir, fileName)
        val written = AtomicExportFileWriter.writeAtomically(targetFile, isCancelled) { tmp ->
            FileOutputStream(tmp).use { fos ->
                pdfDocument.writeTo(fos)
                fos.flush()
            }
        }
        val knownPages = runCatching { pdfDocument.pages.size }.getOrDefault(0)
        if (written != null && knownPages > 0) {
            com.example.data.util.PdfPageSubsetter.registerKnownPageCount(written, knownPages)
        }
        return written
    }

    fun sharePdfFile(
        context: Context,
        pdfFile: File,
        subject: String,
        shareText: String? = null,
        chooserTitle: String = "ارسال و اشتراک‌گذاری فایل PDF"
    ) {
        try {
            if (!pdfFile.exists() || pdfFile.length() <= 0L) {
                Toast.makeText(context, "فایل PDF معتبر برای اشتراک‌گذاری یافت نشد", Toast.LENGTH_SHORT).show()
                return
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, shareText ?: "$subject صادر شده از اپلیکیشن زرافزار")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle)
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "خطا در اشتراک‌گذاری فایل: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    fun shareSpreadsheetFile(
        context: Context,
        file: File,
        mimeType: String,
        subject: String,
        shareText: String,
        chooserTitle: String
    ) {
        try {
            if (!file.exists() || file.length() <= 0L) {
                Toast.makeText(context, "فایل اکسل معتبر برای اشتراک‌گذاری یافت نشد", Toast.LENGTH_SHORT).show()
                return
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle)
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "خطا در اشتراک‌گذاری فایل اکسل: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    private fun drawBitmapInRect(
        canvas: Canvas,
        bitmap: Bitmap,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRadius: Float = 8f
    ) {
        val destRect = RectF(left, top, right, bottom)
        val paint = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
        }

        canvas.save()
        val path = Path().apply {
            addRoundRect(destRect, cornerRadius, cornerRadius, Path.Direction.CW)
        }
        canvas.clipPath(path)

        val srcWidth = bitmap.width.toFloat()
        val srcHeight = bitmap.height.toFloat()
        val destWidth = right - left
        val destHeight = bottom - top

        val scale = Math.max(destWidth / srcWidth, destHeight / srcHeight)
        val scaledWidth = srcWidth * scale
        val scaledHeight = srcHeight * scale
        val dx = left + (destWidth - scaledWidth) / 2f
        val dy = top + (destHeight - scaledHeight) / 2f

        val matrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(bitmap, matrix, paint)
        canvas.restore()

        val borderPaint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = 1f
            color = Color.rgb(217, 119, 6)
        }
        canvas.drawRoundRect(destRect, cornerRadius, cornerRadius, borderPaint)
    }

    // Helper text drawing functions for precise alignment in PDF Canvas
    private fun drawTextRight(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint) {
        val prevAlign = paint.textAlign
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(text, x, y, paint)
        paint.textAlign = prevAlign
    }

    private fun drawTextLeft(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint) {
        val prevAlign = paint.textAlign
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(text, x, y, paint)
        paint.textAlign = prevAlign
    }

    private fun drawTextCenter(canvas: Canvas, text: String, x: Float, y: Float, paint: Paint) {
        val prevAlign = paint.textAlign
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(text, x, y, paint)
        paint.textAlign = prevAlign
    }

    private fun wrapTextToLines(text: String, paint: Paint, maxWidth: Float): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (paint.measureText(trimmed) <= maxWidth) return listOf(trimmed)

        val words = trimmed.split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var currentLine = StringBuilder()

        for (word in words) {
            val candidate = if (currentLine.isEmpty()) word else "${currentLine} $word"
            if (paint.measureText(candidate) <= maxWidth) {
                if (currentLine.isNotEmpty()) currentLine.append(" ")
                currentLine.append(word)
            } else {
                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine.toString())
                    currentLine = StringBuilder()
                }
                if (paint.measureText(word) <= maxWidth) {
                    currentLine.append(word)
                } else {
                    var sub = StringBuilder()
                    for (ch in word) {
                        val test = sub.toString() + ch
                        if (paint.measureText(test) <= maxWidth) {
                            sub.append(ch)
                        } else {
                            if (sub.isNotEmpty()) lines.add(sub.toString())
                            sub = StringBuilder().append(ch)
                        }
                    }
                    if (sub.isNotEmpty()) {
                        currentLine = sub
                    }
                }
            }
        }
        if (currentLine.isNotEmpty()) {
            lines.add(currentLine.toString())
        }
        return lines
    }

    private fun drawMultilineTextRight(
        canvas: Canvas,
        lines: List<String>,
        rightX: Float,
        startY: Float,
        lineSpacing: Float,
        paint: Paint
    ) {
        var y = startY
        for (line in lines) {
            drawTextRight(canvas, line, rightX, y, paint)
            y += lineSpacing
        }
    }

    private fun drawMultilineTextCenter(
        canvas: Canvas,
        lines: List<String>,
        cx: Float,
        startY: Float,
        lineSpacing: Float,
        paint: Paint
    ) {
        var y = startY
        for (line in lines) {
            drawTextCenter(canvas, line, cx, y, paint)
            y += lineSpacing
        }
    }

    private fun drawDiamondLogo(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            this.color = color
        }
        val w = size
        val h = size * 0.76f
        val topY = cy - h / 2f
        val bottomY = cy + h / 2f
        val midY = topY + h * 0.36f

        val leftX = cx - w / 2f
        val rightX = cx + w / 2f
        val topQuarterL = cx - w * 0.28f
        val topQuarterR = cx + w * 0.28f

        // Outer contour
        val outerPath = Path().apply {
            moveTo(topQuarterL, topY)
            lineTo(topQuarterR, topY)
            lineTo(rightX, midY)
            lineTo(cx, bottomY)
            lineTo(leftX, midY)
            close()
        }
        canvas.drawPath(outerPath, paint)

        // Inner facet lines
        canvas.drawLine(leftX, midY, rightX, midY, paint)
        canvas.drawLine(topQuarterL, topY, cx - w * 0.15f, midY, paint)
        canvas.drawLine(topQuarterR, topY, cx + w * 0.15f, midY, paint)
        canvas.drawLine(topQuarterL, topY, cx, midY, paint)
        canvas.drawLine(topQuarterR, topY, cx, midY, paint)

        canvas.drawLine(leftX, midY, cx, bottomY, paint)
        canvas.drawLine(cx - w * 0.15f, midY, cx, bottomY, paint)
        canvas.drawLine(cx, midY, cx, bottomY, paint)
        canvas.drawLine(cx + w * 0.15f, midY, cx, bottomY, paint)
        canvas.drawLine(rightX, midY, cx, bottomY, paint)
    }

    private fun drawDecorativeDivider(canvas: Canvas, startX: Float, endX: Float, y: Float, color: Int) {
        val midX = (startX + endX) / 2f
        val linePaint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = 1f
            this.color = color
        }
        val fillPaint = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            this.color = color
        }

        val diamondSize = 5f
        canvas.drawLine(startX, y, midX - 10f, y, linePaint)
        canvas.drawLine(midX + 10f, y, endX, y, linePaint)

        val dPath = Path().apply {
            moveTo(midX, y - diamondSize)
            lineTo(midX + diamondSize, y)
            lineTo(midX, y + diamondSize)
            lineTo(midX - diamondSize, y)
            close()
        }
        canvas.drawPath(dPath, fillPaint)
        canvas.drawCircle(midX - 6f, y, 1f, fillPaint)
        canvas.drawCircle(midX + 6f, y, 1f, fillPaint)
    }

    private fun drawBottomCornerFlowers(canvas: Canvas, context: Context, pageWidth: Float, pageHeight: Float) {
        try {
            val leftFlowerBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.invoice_corner_left)
                ?: BitmapFactory.decodeResource(context.resources, R.drawable.flower_corner_gold)
            val rightFlowerBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.invoice_corner_right)
                ?: leftFlowerBitmap

            // اندازه متناسب و دقیق برای چیدمان کامل در گوشه‌های چپ و راست بدون تداخل با متون مرکزی
            val cornerW = minOf(135f, pageWidth * 0.23f)

            val paint = Paint().apply {
                isAntiAlias = true
                isFilterBitmap = true
                isDither = true
            }

            // ۱. گوشه کامل پایین سمت چپ - تصویر گل چپ (left.jpg کاملاً منطبق بر حاشیه چپ و کف صفحه)
            if (leftFlowerBitmap != null) {
                val leftH = cornerW * (leftFlowerBitmap.height.toFloat() / leftFlowerBitmap.width.toFloat())
                val blDest = RectF(0f, pageHeight - leftH, cornerW, pageHeight)
                canvas.drawBitmap(leftFlowerBitmap, null, blDest, paint)
            }

            // ۲. گوشه کامل پایین سمت راست - تصویر گل راست (right.jpg کاملاً منطبق بر حاشیه راست و کف صفحه)
            if (rightFlowerBitmap != null) {
                val rightH = cornerW * (rightFlowerBitmap.height.toFloat() / rightFlowerBitmap.width.toFloat())
                val brDest = RectF(pageWidth - cornerW, pageHeight - rightH, pageWidth, pageHeight)
                if (rightFlowerBitmap == leftFlowerBitmap) {
                    val matrix = Matrix().apply { preScale(-1f, 1f) }
                    val mirrored = Bitmap.createBitmap(
                        rightFlowerBitmap, 0, 0,
                        rightFlowerBitmap.width, rightFlowerBitmap.height,
                        matrix, true
                    )
                    canvas.drawBitmap(mirrored, null, brDest, paint)
                    mirrored.recycle()
                } else {
                    canvas.drawBitmap(rightFlowerBitmap, null, brDest, paint)
                }
            }

            leftFlowerBitmap?.recycle()
            if (rightFlowerBitmap != null && rightFlowerBitmap != leftFlowerBitmap) {
                rightFlowerBitmap.recycle()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun drawDottedLine(canvas: Canvas, startX: Float, endX: Float, y: Float, paint: Paint) {
        val step = 4f
        var currX = startX
        val dotRadius = 0.75f
        while (currX <= endX) {
            canvas.drawCircle(currX, y, dotRadius, paint)
            currX += step
        }
    }

    private fun drawCheckbox(
        canvas: Canvas,
        x: Float,
        y: Float,
        isChecked: Boolean,
        label: String,
        textPaint: Paint,
        boxPaint: Paint,
        checkPaint: Paint
    ) {
        val size = 11f
        val boxLeft = x - size
        val boxTop = y - size / 2f
        val boxRight = x
        val boxBottom = y + size / 2f

        canvas.drawRoundRect(boxLeft, boxTop, boxRight, boxBottom, 2f, 2f, boxPaint)

        if (isChecked) {
            val path = Path().apply {
                moveTo(boxLeft + 2.2f, y)
                lineTo(boxLeft + 4.5f, boxBottom - 2.5f)
                lineTo(boxRight - 2.2f, boxTop + 2.5f)
            }
            canvas.drawPath(path, checkPaint)
        }

        drawTextRight(canvas, label, boxLeft - 5f, y + 3.8f, textPaint)
    }

    /**
     * رسم بارکد خطی استاندارد Code 128 با کیفیت وکتور عالی و ابعاد کوچک
     */
    private fun drawCode128Barcode(
        canvas: Canvas,
        text: String,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        color: Int = Color.rgb(20, 24, 33)
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        val code128Patterns = arrayOf(
            "212222", "222122", "222221", "121223", "121322", "131222", "122213", "122312", "132212", "221213",
            "221312", "231212", "112232", "122132", "122231", "113222", "123122", "123221", "223211", "221132",
            "221231", "213212", "223112", "312131", "311222", "321122", "321221", "312212", "322112", "322211",
            "212123", "212321", "232121", "111323", "131123", "131321", "112313", "132113", "132311", "211313",
            "231113", "231311", "112133", "112331", "132131", "113123", "113321", "133121", "313121", "211331",
            "231131", "213113", "213311", "213131", "311123", "311321", "331121", "312113", "312311", "332111",
            "314111", "221411", "431111", "111224", "111422", "121124", "121421", "141122", "141221", "112214",
            "112412", "122114", "122411", "142112", "142211", "241211", "221114", "413111", "241112", "134111",
            "111242", "121142", "121241", "114212", "124112", "124211", "411212", "421112", "421211", "212141",
            "214121", "412121", "111143", "111341", "131141", "114113", "114311", "411113", "411311", "113141",
            "114131", "311141", "411131", "211412", "211214", "211232", "2331112"
        )

        val codes = mutableListOf<Int>()
        codes.add(104) // Start B
        for (ch in clean) {
            val v = ch.code - 32
            if (v in 0..95) codes.add(v) else codes.add(0)
        }
        var checksum = codes[0]
        for (i in 1 until codes.size) {
            checksum += i * codes[i]
        }
        codes.add(checksum % 103)
        codes.add(106) // Stop

        var totalModules = 0
        for (c in codes) {
            val pat = code128Patterns[c]
            for (ch in pat) totalModules += (ch - '0')
        }

        if (totalModules <= 0) return
        val moduleWidth = width / totalModules.toFloat()

        val barPaint = Paint().apply {
            isAntiAlias = false
            style = Paint.Style.FILL
            this.color = color
        }

        var curX = left
        for (c in codes) {
            val pat = code128Patterns[c]
            var isBar = true
            for (ch in pat) {
                val barW = (ch - '0') * moduleWidth
                if (isBar) {
                    canvas.drawRect(curX, top, curX + barW, top + height, barPaint)
                }
                curX += barW
                isBar = !isBar
            }
        }
    }

    internal data class InvoicePdfFinancialSummary(
        val rawGoldTotal: Long,
        val wageTotal: Long,
        val profitTotal: Long,
        val taxTotal: Long,
        val accessoriesTotal: Long,
        val discountTotal: Long,
        val buyDeductionTotal: Long,
        val shouldShowTax: Boolean,
        val rows: List<Pair<String, String>>
    )

    internal fun buildInvoicePdfFinancialSummary(
        invoice: com.example.data.db.SalesInvoiceEntity
    ): InvoicePdfFinancialSummary {
        val isBuyInvoice = invoice.invoiceType == "BUY"
        val parsedMultiItems = InvoiceGoldItem.listFromJson(invoice.itemsJson)
        val parsedSingleGoldType = InvoiceGoldItem.parseGoldType(invoice.goldType, invoice.itemTitle)
        val isLegacyStdCoin = parsedMultiItems.isEmpty() &&
            parsedSingleGoldType == GoldType.COIN &&
            invoice.netGoldWeight <= 0.0001 &&
            !invoice.itemTitle.contains("پارسیان")

        val legacySingleItem = if (parsedMultiItems.isEmpty()) {
            InvoiceGoldItem(
                id = invoice.invoiceNumber,
                rowIndex = 0,
                title = invoice.itemTitle.ifBlank { "طلا" },
                barcode = "",
                goldType = parsedSingleGoldType,
                carat = invoice.carat,
                grossWeight = invoice.grossWeight,
                stoneDeduction = invoice.stoneDeductionWeight,
                netWeight = invoice.netGoldWeight,
                pricePerGram = invoice.pricePerGram,
                mesghalPrice = invoice.mesghalPrice,
                wagePercent = invoice.wagePercent,
                wageAmount = invoice.wageAmount,
                profitPercent = invoice.profitPercent,
                profitAmount = invoice.profitAmount,
                taxPercent = invoice.taxPercent,
                taxAmount = invoice.taxAmount,
                accessoriesPrice = invoice.accessoriesPrice,
                discountAmount = invoice.discountAmount,
                finalPrice = invoice.finalPrice,
                count = if (isLegacyStdCoin) invoice.grossWeight.toInt().coerceAtLeast(1) else 1,
                description = ""
            )
        } else null

        val rawGoldTotal = if (parsedMultiItems.isNotEmpty()) {
            parsedMultiItems.sumOf { it.computeRawGoldValue() }
        } else {
            legacySingleItem?.computeRawGoldValue() ?: 0L
        }
        val wageTotal = if (parsedMultiItems.isNotEmpty()) parsedMultiItems.sumOf { it.wageAmount } else invoice.wageAmount
        val profitTotal = if (parsedMultiItems.isNotEmpty()) parsedMultiItems.sumOf { it.profitAmount } else invoice.profitAmount
        val taxTotal = if (parsedMultiItems.isNotEmpty()) parsedMultiItems.sumOf { it.taxAmount } else invoice.taxAmount
        val accessoriesTotal = if (parsedMultiItems.isNotEmpty()) parsedMultiItems.sumOf { it.accessoriesPrice } else invoice.accessoriesPrice
        val discountTotal = if (parsedMultiItems.isNotEmpty()) parsedMultiItems.sumOf { it.discountAmount } else invoice.discountAmount
        val buyDeductionTotal = if (isBuyInvoice) {
            (rawGoldTotal + accessoriesTotal - invoice.finalPrice - discountTotal).coerceAtLeast(0L)
        } else 0L

        val taxedDistinctPercents = parsedMultiItems
            .filter { it.taxAmount > 0L && it.taxPercent > 0.0 }
            .map { it.taxPercent }
            .distinct()
        val taxLabelPercent = when {
            taxedDistinctPercents.size == 1 -> taxedDistinctPercents.first()
            taxedDistinctPercents.isEmpty() && invoice.taxPercent > 0.0 -> invoice.taxPercent
            else -> 0.0
        }
        val shouldShowTax = !isBuyInvoice && taxTotal > 0L

        val rows = buildList {
            if (isBuyInvoice) {
                add(Pair("ارزش خام طلا / سکه", PersianFormatters.formatCurrency(rawGoldTotal)))
                if (accessoriesTotal > 0L) {
                    add(Pair("متعلقات خریداری‌شده", PersianFormatters.formatCurrency(accessoriesTotal)))
                }
                if (buyDeductionTotal > 0L) {
                    add(Pair("کسر کارمزد / افت خرید", "- ${PersianFormatters.formatCurrency(buyDeductionTotal)}"))
                }
                if (discountTotal > 0L) {
                    add(Pair("کسورات / تخفیف", "- ${PersianFormatters.formatCurrency(discountTotal)}"))
                }
            } else {
                add(Pair("جمع مبلغ طلا", PersianFormatters.formatCurrency(rawGoldTotal)))
                add(Pair("جمع اجرت ساخت", PersianFormatters.formatCurrency(wageTotal)))
                add(Pair("جمع سود فروشگاه", PersianFormatters.formatCurrency(profitTotal)))
                if (shouldShowTax) {
                    val taxLabel = if (taxLabelPercent > 0.0) {
                        "مالیات ارزش افزوده (${PersianFormatters.formatPercent(taxLabelPercent)})"
                    } else {
                        "مالیات ارزش افزوده"
                    }
                    add(Pair(taxLabel, PersianFormatters.formatCurrency(taxTotal)))
                }
                if (accessoriesTotal > 0L) {
                    add(Pair("هزینه متعلقات (سنگ/چرم)", PersianFormatters.formatCurrency(accessoriesTotal)))
                }
                if (discountTotal > 0L) {
                    add(Pair("تخفیف به مشتری", "- ${PersianFormatters.formatCurrency(discountTotal)}"))
                }
                if (invoice.appliedCreditAmount > 0L) {
                    add(Pair("کسر اعتبار خرید مشتری", "- ${PersianFormatters.formatCurrency(invoice.appliedCreditAmount)}"))
                    if (invoice.creditRefundToCustomerAmount > 0L) {
                        add(Pair("عودت مابه‌التفاوت اعتبار", PersianFormatters.formatCurrency(invoice.creditRefundToCustomerAmount)))
                    }
                }
            }
        }
        return InvoicePdfFinancialSummary(
            rawGoldTotal = rawGoldTotal,
            wageTotal = wageTotal,
            profitTotal = profitTotal,
            taxTotal = taxTotal,
            accessoriesTotal = accessoriesTotal,
            discountTotal = discountTotal,
            buyDeductionTotal = buyDeductionTotal,
            shouldShowTax = shouldShowTax,
            rows = rows
        )
    }

    internal fun buildInvoicePdfNotesText(invoice: com.example.data.db.SalesInvoiceEntity): String {
        val instList = com.example.data.model.InvoiceInstallment.listFromJson(invoice.installmentsJson)
        val isInstallment = invoice.paymentMethod == "INSTALLMENT"
        return buildString {
            if (instList.isNotEmpty()) {
                val countStr = PersianFormatters.toPersianDigits(instList.size.toString())
                append("برنامه اقساط ($countStr مرحله): ")
                append(instList.joinToString(" | ") {
                    "قسط ${PersianFormatters.toPersianDigits(it.installmentNumber.toString())}: ${PersianFormatters.formatCurrency(it.amount)} ت (${PersianFormatters.toPersianDigits(it.dueDateShamsi)})"
                })
                if (invoice.bankAccountInfo.isNotBlank()) {
                    append(" | ")
                    append("اطلاعات حساب: ${invoice.bankAccountInfo.trim()}")
                }
                if (invoice.notes.isNotBlank()) {
                    append(" - ")
                    append(invoice.notes.trim())
                }
            } else {
                if (invoice.notes.isNotBlank()) {
                    append(invoice.notes.trim())
                }
                if (invoice.bankAccountInfo.isNotBlank()) {
                    if (isNotEmpty()) append(" | ")
                    append("اطلاعات حساب: ${invoice.bankAccountInfo.trim()}")
                }
                if (isEmpty() && isInstallment) {
                    append("تسویه اقساطی به شماره فاکتور ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)}")
                }
            }
        }
    }

    internal fun buildSalesInvoiceItemTitleLines(
        rawTitle: String,
        isStdCoin: Boolean,
        carat: Int,
        description: String,
        returnedSuffix: String,
        assayNumber: String,
        paint: Paint,
        maxWidth: Float,
        count: Int = 1,
        serialBarcodes: List<String> = emptyList()
    ): List<String> {
        val countSuffix = if (!isStdCoin && count > 1) {
            " (${PersianFormatters.toPersianDigits(count.toString())} عدد)"
        } else {
            ""
        }
        val baseWithCarat = if (!isStdCoin && carat > 0 && carat != 750 && !rawTitle.contains("عیار") && !rawTitle.contains("۲۴")) {
            "$rawTitle$countSuffix (عیار ${PersianFormatters.toPersianDigits(carat.toString())})"
        } else {
            "$rawTitle$countSuffix"
        }
        val withReturn = if (returnedSuffix.isNotEmpty()) "$baseWithCarat $returnedSuffix" else baseWithCarat
        val withDesc = if (description.isNotBlank()) "$withReturn - ${description.trim()}" else withReturn
        val mainLines = wrapTextToLines(withDesc, paint, maxWidth).toMutableList()
        val cleanSerials = serialBarcodes.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanSerials.size > 1) {
            val serialLabel = "سریال‌ها: ${cleanSerials.joinToString("، ")}"
            mainLines.addAll(wrapTextToLines(serialLabel, paint, maxWidth))
        } else if (cleanSerials.size == 1 && count > 1) {
            val serialLabel = "سریال: ${cleanSerials.first()}"
            mainLines.addAll(wrapTextToLines(serialLabel, paint, maxWidth))
        }
        val cleanAssay = assayNumber.trim()
        if (cleanAssay.isNotEmpty()) {
            mainLines.addAll(wrapTextToLines("شماره انگ: ${PersianFormatters.toPersianDigits(cleanAssay)}", paint, maxWidth))
        }
        return mainLines
    }

    internal data class InvoicePdfPaginationPlan(
        val itemPageRanges: List<IntRange>,
        val summaryOnSeparatePage: Boolean,
        val signatureOnSeparatePage: Boolean,
        val anchorSignatureToBottom: Boolean,
        val totalPages: Int
    )

    internal fun paginateInvoiceRowIndices(
        rowHeights: List<Float>,
        page1StartY: Float,
        contPageStartY: Float,
        maxTableBottomY: Float
    ): List<IntRange> {
        if (rowHeights.isEmpty()) return emptyList()
        val pages = mutableListOf<IntRange>()
        var startIdx = 0
        var isFirstPage = true
        while (startIdx < rowHeights.size) {
            var currentY = if (isFirstPage) page1StartY else contPageStartY
            var endIdx = startIdx
            while (endIdx < rowHeights.size) {
                val rowH = rowHeights[endIdx].coerceAtLeast(1f)
                if (endIdx > startIdx && currentY + rowH > maxTableBottomY) {
                    break
                }
                currentY += rowH
                endIdx++
            }
            pages.add(startIdx until endIdx)
            startIdx = endIdx
            isFirstPage = false
        }
        return pages
    }

    internal fun planInvoicePdfPagination(
        rowHeights: List<Float>,
        actualItemCount: Int,
        page1StartY: Float,
        contPageStartY: Float,
        maxTableBottomY: Float,
        summaryAndNotesHeight: Float,
        signatureBlockHeight: Float,
        summaryContTopY: Float,
        maxContentBottomY: Float
    ): InvoicePdfPaginationPlan {
        val itemPages = paginateInvoiceRowIndices(
            rowHeights = rowHeights,
            page1StartY = page1StartY,
            contPageStartY = contPageStartY,
            maxTableBottomY = maxTableBottomY
        )
        val lastRange = itemPages.lastOrNull()
        val lastPageRowsStartY = if (itemPages.size <= 1) page1StartY else contPageStartY
        val lastTableBottomY = if (lastRange != null) {
            lastPageRowsStartY + (lastRange.first..lastRange.last).sumOf { rowHeights[it].toDouble() }.toFloat()
        } else {
            page1StartY
        }

        val gapAfterTable = 10f
        val neededAfterTable = gapAfterTable + summaryAndNotesHeight + signatureBlockHeight
        val fitsOnLastItemPage = lastTableBottomY + neededAfterTable <= maxContentBottomY

        val summaryOnSeparatePage = !fitsOnLastItemPage
        val effectiveSummaryStartY = if (summaryOnSeparatePage) summaryContTopY else (lastTableBottomY + gapAfterTable)
        val signatureOnSeparatePage = effectiveSummaryStartY + summaryAndNotesHeight + signatureBlockHeight > maxContentBottomY

        val totalPages = itemPages.size.coerceAtLeast(1) +
            (if (summaryOnSeparatePage) 1 else 0) +
            (if (signatureOnSeparatePage) 1 else 0)

        val anchorSignatureToBottom = actualItemCount > 10 || summaryOnSeparatePage || signatureOnSeparatePage || itemPages.size > 1

        return InvoicePdfPaginationPlan(
            itemPageRanges = itemPages,
            summaryOnSeparatePage = summaryOnSeparatePage,
            signatureOnSeparatePage = signatureOnSeparatePage,
            anchorSignatureToBottom = anchorSignatureToBottom,
            totalPages = totalPages
        )
    }

    /**
     * ایجاد و اشتراک‌گذاری فاکتور رسمی فروش طلا و جواهر بر اساس طرح استاندارد و سنتی فاکتور طلا
     */
    fun buildSalesInvoicePdfFile(
        context: Context,
        invoice: com.example.data.db.SalesInvoiceEntity,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        var sellerLogoBitmap: Bitmap? = null
        var cornerFlowers: CornerFlowersHolder? = null
        return try {
            // اندازه استاندارد کاغذ ISO B6 (ابعاد ۱۲۵ در ۱۷۶ میلی‌متر مطابق با ۳۵۴ در ۴۹۹ پوینت)
            val pageWidth = 354
            val pageHeight = 499

            // ابعاد شبکه و چیدمان پایه جهت مقیاس‌گذاری برداری دقیق و استاندارد به قطع B6
            val baseWidth = 499f
            val baseHeight = 709f
            val scaleX = pageWidth.toFloat() / baseWidth
            val scaleY = pageHeight.toFloat() / baseHeight

            val leftMargin = 22f
            val rightMargin = 477f
            val centerLogoX = baseWidth / 2f

            val paint = Paint().apply { isAntiAlias = true }
            val boldPaint = Paint().apply {
                isAntiAlias = true
                typeface = BOLD_TYPEFACE
            }

            val sellerProfile = SellerProfilePreferences.getProfile(context)
            sellerLogoBitmap = SellerProfilePreferences.getLogoBitmap(context, maxSidePx = 256)
            cornerFlowers = CornerFlowersHolder(context)

            val goldThemeColor = Color.rgb(200, 155, 60)
            val darkTextColor = Color.rgb(30, 41, 59)
            val camelHeaderColor = Color.rgb(216, 180, 120)
            val borderColor = Color.rgb(180, 160, 130)

            val isBuyInvoice = invoice.invoiceType == "BUY"
            val invoiceHeaderTitle = if (isBuyInvoice) "فاکتور خرید طلا و جواهر" else "فاکتور فروش طلا و جواهر"
            val displayStoreName = if (sellerProfile.storeName.isNotBlank()) sellerProfile.storeName else "طلا فروشی ایلیا"
            val displayAddress = if (sellerProfile.address.isNotBlank()) sellerProfile.address else "تهران، بازار بزرگ طلا و جواهر"
            val displayPhone = if (sellerProfile.phone.isNotBlank()) sellerProfile.phone else "۰۲۱-۵۵۶۲۰۰۰۰"

            val footerY = baseHeight - 13f       // 696f
            val footerDividerY = footerY - 10f   // 686f
            val pageNumY = footerY - 17f         // 679f
            val maxContentBottomY = 668f
            val maxTableBottomY = 662f
            val signatureBlockHeight = 56f       // 16f gap + 40f signature divider & label
            val contHeaderDividerY = 38f
            val contTableTop = 48f
            val summaryContTopY = 54f

            val metaLabelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }
            val metaValuePaint = Paint().apply {
                isAntiAlias = true
                textSize = 9f
                color = darkTextColor
            }
            val metaValueBoldPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }
            val redNumberPaint = Paint().apply {
                isAntiAlias = true
                textSize = 10f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(220, 38, 38)
            }
            val dotPaint = Paint().apply {
                isAntiAlias = true
                color = Color.rgb(160, 174, 192)
            }
            val storeContactPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9f
                typeface = Typeface.DEFAULT
                color = Color.rgb(51, 65, 85)
            }
            val thPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(20, 24, 33)
            }
            val tdText = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = darkTextColor
            }
            val tdBold = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }
            val tableGridPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = borderColor
            }
            val footerPaint = Paint().apply {
                isAntiAlias = true
                textSize = 7.5f
                color = Color.rgb(120, 135, 155)
            }
            val pageNumberPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(71, 85, 105)
            }

            // محاسبه ارتفاع هدر صفحه اول
            val titleY = if (sellerLogoBitmap != null) 15f + 52f + 19f else 68f
            val dividerY = titleY + 10f
            val subtitleY = dividerY + 13f
            val page1TableTop = maxOf(120f, subtitleY + 12f)
            val headerH = 24f

            // Parse items
            val parsedMultiItems = InvoiceGoldItem.listFromJson(invoice.itemsJson)
            val parsedSingleGoldType = InvoiceGoldItem.parseGoldType(invoice.goldType, invoice.itemTitle)
            val isLegacyStdCoin = parsedMultiItems.isEmpty() &&
                parsedSingleGoldType == GoldType.COIN &&
                invoice.netGoldWeight <= 0.0001 &&
                !invoice.itemTitle.contains("پارسیان")
            val isAnyStdCoin = if (parsedMultiItems.isNotEmpty()) {
                parsedMultiItems.any { it.isStandardCoinItem() }
            } else {
                isLegacyStdCoin
            }
            val allStdCoins = if (parsedMultiItems.isNotEmpty()) {
                parsedMultiItems.all { it.isStandardCoinItem() }
            } else {
                isLegacyStdCoin
            }

            val hasAccessories = if (parsedMultiItems.isNotEmpty()) {
                parsedMultiItems.any { it.accessoriesPrice > 0 }
            } else {
                invoice.accessoriesPrice > 0
            }

            val actualItemCount = if (parsedMultiItems.isNotEmpty()) parsedMultiItems.size else 1
            val totalRows = if (actualItemCount > 8) actualItemCount else 8

            // Column Widths & Boundaries for B6 (RTL from rightMargin=477f down to leftMargin=22f, total 455f)
            val colBounds = when {
                isBuyInvoice && hasAccessories ->
                    // 7 columns (Buy + Accessories): ردیف, شرح طلا, وزن/تعداد, کسر کارمزد/افت, متعلقات, قیمت واحد/گرم, مبلغ پرداختی
                    floatArrayOf(477f, 451f, 325f, 270f, 208f, 154f, 88f, 22f)
                isBuyInvoice ->
                    // 6 columns (Buy): ردیف, شرح طلا, وزن/تعداد, کسر کارمزد/افت, قیمت واحد/گرم, مبلغ پرداختی
                    floatArrayOf(477f, 451f, 300f, 238f, 166f, 94f, 22f)
                hasAccessories ->
                    // 8 columns (Sell + Accessories): ردیف, شرح طلا, وزن/تعداد, اجرت ساخت, سود فروشگاه, متعلقات, قیمت واحد/گرم, مبلغ کل
                    floatArrayOf(477f, 451f, 365f, 317f, 255f, 193f, 143f, 85f, 22f)
                else ->
                    // 7 columns (Sell): ردیف, شرح طلا, وزن/تعداد, اجرت ساخت, سود فروشگاه, قیمت واحد/گرم, مبلغ کل
                    floatArrayOf(477f, 451f, 345f, 293f, 225f, 157f, 92f, 22f)
            }

            val weightColHeader = when {
                allStdCoins -> "تعداد (عدد)"
                isAnyStdCoin -> "وزن / تعداد"
                else -> "وزن (گرم)"
            }
            val rateColHeader = when {
                allStdCoins -> "قیمت واحد سکه"
                isAnyStdCoin -> "نرخ واحد/گرم"
                else -> "قیمت هر گرم"
            }

            val lineSpacing = 11f

            data class SalesRowData(
                val rowNum: String,
                val titleLines: List<String>,
                val weightStr: String,
                val wageLines: List<String>,
                val profitLines: List<String>,
                val buyDeductionLines: List<String>,
                val accStr: String,
                val pricePerGramStr: String,
                val finalPriceStr: String,
                val isEmpty: Boolean,
                val height: Float
            )

            val preparedRows = mutableListOf<SalesRowData>()
            val titleColW = (colBounds[1] - colBounds[2]) - 8f
            val col3W = (colBounds[3] - colBounds[4]) - 4f
            val col4W = (colBounds[4] - colBounds[5]) - 4f

            val returnedItemsList = if (invoice.returnedItemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJson(invoice.returnedItemsJson)
            } else {
                emptyList()
            }
            val returnedRowIndices = if (!invoice.isVoided) {
                emptySet()
            } else {
                InvoiceGoldItem.computeReturnedRowIndices(parsedMultiItems, returnedItemsList)
            }

            fun formatItemTitleForPdf(
                rawTitle: String,
                isStdCoin: Boolean,
                carat: Int,
                description: String,
                returnedSuffix: String,
                assayNumber: String = "",
                count: Int = 1,
                serialBarcodes: List<String> = emptyList()
            ): List<String> = buildSalesInvoiceItemTitleLines(
                rawTitle = rawTitle,
                isStdCoin = isStdCoin,
                carat = carat,
                description = description,
                returnedSuffix = returnedSuffix,
                assayNumber = assayNumber,
                paint = tdBold,
                maxWidth = titleColW,
                count = count,
                serialBarcodes = serialBarcodes
            )

            val legacySingleItem = if (parsedMultiItems.isEmpty()) {
                InvoiceGoldItem(
                    id = invoice.invoiceNumber,
                    rowIndex = 0,
                    title = invoice.itemTitle.ifBlank { "طلا" },
                    barcode = "",
                    goldType = parsedSingleGoldType,
                    carat = invoice.carat,
                    grossWeight = invoice.grossWeight,
                    stoneDeduction = invoice.stoneDeductionWeight,
                    netWeight = invoice.netGoldWeight,
                    pricePerGram = invoice.pricePerGram,
                    mesghalPrice = invoice.mesghalPrice,
                    wagePercent = invoice.wagePercent,
                    wageAmount = invoice.wageAmount,
                    profitPercent = invoice.profitPercent,
                    profitAmount = invoice.profitAmount,
                    taxPercent = invoice.taxPercent,
                    taxAmount = invoice.taxAmount,
                    accessoriesPrice = invoice.accessoriesPrice,
                    discountAmount = invoice.discountAmount,
                    finalPrice = invoice.finalPrice,
                    count = if (isLegacyStdCoin) invoice.grossWeight.toInt().coerceAtLeast(1) else 1,
                    description = ""
                )
            } else null

            for (r in 0 until totalRows) {
                if (parsedMultiItems.isNotEmpty() && r < parsedMultiItems.size) {
                    val item = parsedMultiItems[r]
                    val isItemReturned = r in returnedRowIndices
                    val rawTitle = item.title.ifBlank { "طلا" }
                    val isStdCoin = item.isStandardCoinItem()
                    val matchedRetForRow = if (isItemReturned) {
                        returnedItemsList.firstOrNull { it.rowIndex == r }
                            ?: returnedItemsList.firstOrNull { it.id == item.id }
                    } else null
                    val returnedSuffix = when {
                        !isItemReturned -> ""
                        matchedRetForRow != null && item.count > 1 && matchedRetForRow.count < item.count -> {
                            val retSerialStr = matchedRetForRow.resolvedSerialList().joinToString("، ")
                            if (retSerialStr.isNotBlank()) "[مرجوعی جزئی: $retSerialStr]"
                            else "[مرجوعی جزئی - ردیف ${PersianFormatters.toPersianDigits((r + 1).toString())}]"
                        }
                        else -> "[مرجوع شد - ردیف ${PersianFormatters.toPersianDigits((r + 1).toString())}]"
                    }
                    val itemSerialsForPdf = item.resolvedSerialList()
                    val titleLines = formatItemTitleForPdf(
                        rawTitle = rawTitle,
                        isStdCoin = isStdCoin,
                        carat = item.carat,
                        description = item.description,
                        returnedSuffix = returnedSuffix,
                        assayNumber = item.assayNumber,
                        count = item.count,
                        serialBarcodes = itemSerialsForPdf
                    ).ifEmpty { listOf("طلا") }

                    val weightDisplay = if (isStdCoin) {
                        "${PersianFormatters.toPersianDigits(item.count.coerceAtLeast(1).toString())} عدد"
                    } else {
                        "${PersianFormatters.formatWeight(item.netWeight)} گرم"
                    }

                    val wageAmountStr = PersianFormatters.formatCurrency(item.wageAmount)
                    val wagePercentStr = if (item.wagePercent > 0) "(${PersianFormatters.formatPercent(item.wagePercent)})" else ""
                    val wageCombined = if (wagePercentStr.isNotEmpty()) "$wageAmountStr $wagePercentStr" else wageAmountStr
                    val wageLines = if (tdText.measureText(wageCombined) <= col3W) {
                        listOf(wageCombined)
                    } else if (wagePercentStr.isNotEmpty()) {
                        listOf(wageAmountStr, wagePercentStr)
                    } else {
                        wrapTextToLines(wageAmountStr, tdText, col3W)
                    }

                    val profitAmountStr = PersianFormatters.formatCurrency(item.profitAmount)
                    val profitPercentStr = if (item.profitPercent > 0) "(${PersianFormatters.formatPercent(item.profitPercent)})" else ""
                    val profitCombined = if (profitPercentStr.isNotEmpty()) "$profitAmountStr $profitPercentStr" else profitAmountStr
                    val profitLines = if (tdText.measureText(profitCombined) <= col4W) {
                        listOf(profitCombined)
                    } else if (profitPercentStr.isNotEmpty()) {
                        listOf(profitAmountStr, profitPercentStr)
                    } else {
                        wrapTextToLines(profitAmountStr, tdText, col4W)
                    }

                    val itemRawVal = item.computeRawGoldValue()
                    val priceBeforeDiscount = item.finalPrice + item.discountAmount
                    val itemBuyDeduction = (itemRawVal + item.accessoriesPrice - priceBeforeDiscount).coerceAtLeast(0L)
                    val buyDedStr = if (itemBuyDeduction > 0L) "- ${PersianFormatters.formatCurrency(itemBuyDeduction)}" else "۰"
                    val buyDedLines = wrapTextToLines(buyDedStr, tdText, col3W)

                    val accStr = if (item.accessoriesPrice > 0) PersianFormatters.formatCurrency(item.accessoriesPrice) else "-"
                    val maxLines = if (isBuyInvoice) {
                        maxOf(1, titleLines.size, buyDedLines.size)
                    } else {
                        maxOf(1, titleLines.size, wageLines.size, profitLines.size)
                    }
                    val thisRowH = if (maxLines <= 1) 21f else maxOf(21f, 10f + (maxLines * lineSpacing))

                    preparedRows.add(
                        SalesRowData(
                            rowNum = PersianFormatters.toPersianDigits((r + 1).toString()),
                            titleLines = titleLines,
                            weightStr = weightDisplay,
                            wageLines = wageLines,
                            profitLines = profitLines,
                            buyDeductionLines = buyDedLines,
                            accStr = accStr,
                            pricePerGramStr = PersianFormatters.formatCurrency(item.pricePerGram),
                            finalPriceStr = PersianFormatters.formatCurrency(priceBeforeDiscount),
                            isEmpty = false,
                            height = thisRowH
                        )
                    )
                } else if (legacySingleItem != null && r == 0) {
                    val rawTitle = legacySingleItem.title
                    val isStdCoin = legacySingleItem.isStandardCoinItem()
                    val returnedSuffix = if (invoice.isVoided) "[مرجوع شد]" else ""
                    val titleLines = formatItemTitleForPdf(rawTitle, isStdCoin, legacySingleItem.carat, "", returnedSuffix).ifEmpty { listOf("طلا") }

                    val weightDisplay = if (isStdCoin) {
                        "${PersianFormatters.toPersianDigits(legacySingleItem.count.coerceAtLeast(1).toString())} عدد"
                    } else {
                        "${PersianFormatters.formatWeight(legacySingleItem.netWeight)} گرم"
                    }

                    val wageAmountStr = PersianFormatters.formatCurrency(invoice.wageAmount)
                    val wagePercentStr = if (invoice.wagePercent > 0) "(${PersianFormatters.formatPercent(invoice.wagePercent)})" else ""
                    val wageCombined = if (wagePercentStr.isNotEmpty()) "$wageAmountStr $wagePercentStr" else wageAmountStr
                    val wageLines = if (tdText.measureText(wageCombined) <= col3W) {
                        listOf(wageCombined)
                    } else if (wagePercentStr.isNotEmpty()) {
                        listOf(wageAmountStr, wagePercentStr)
                    } else {
                        wrapTextToLines(wageAmountStr, tdText, col3W)
                    }

                    val profitAmountStr = PersianFormatters.formatCurrency(invoice.profitAmount)
                    val profitPercentStr = if (invoice.profitPercent > 0) "(${PersianFormatters.formatPercent(invoice.profitPercent)})" else ""
                    val profitCombined = if (profitPercentStr.isNotEmpty()) "$profitAmountStr $profitPercentStr" else profitAmountStr
                    val profitLines = if (tdText.measureText(profitCombined) <= col4W) {
                        listOf(profitCombined)
                    } else if (profitPercentStr.isNotEmpty()) {
                        listOf(profitAmountStr, profitPercentStr)
                    } else {
                        wrapTextToLines(profitAmountStr, tdText, col4W)
                    }

                    val singleRawVal = legacySingleItem.computeRawGoldValue()
                    val priceBeforeDiscount = invoice.finalPrice + invoice.discountAmount
                    val singleBuyDeduction = (singleRawVal + invoice.accessoriesPrice - priceBeforeDiscount).coerceAtLeast(0L)
                    val buyDedStr = if (singleBuyDeduction > 0L) "- ${PersianFormatters.formatCurrency(singleBuyDeduction)}" else "۰"
                    val buyDedLines = wrapTextToLines(buyDedStr, tdText, col3W)

                    val accStr = if (invoice.accessoriesPrice > 0) PersianFormatters.formatCurrency(invoice.accessoriesPrice) else "-"
                    val maxLines = if (isBuyInvoice) {
                        maxOf(1, titleLines.size, buyDedLines.size)
                    } else {
                        maxOf(1, titleLines.size, wageLines.size, profitLines.size)
                    }
                    val thisRowH = if (maxLines <= 1) 21f else maxOf(21f, 10f + (maxLines * lineSpacing))

                    preparedRows.add(
                        SalesRowData(
                            rowNum = PersianFormatters.toPersianDigits("1"),
                            titleLines = titleLines,
                            weightStr = weightDisplay,
                            wageLines = wageLines,
                            profitLines = profitLines,
                            buyDeductionLines = buyDedLines,
                            accStr = accStr,
                            pricePerGramStr = PersianFormatters.formatCurrency(invoice.pricePerGram),
                            finalPriceStr = PersianFormatters.formatCurrency(priceBeforeDiscount),
                            isEmpty = false,
                            height = thisRowH
                        )
                    )
                } else {
                    preparedRows.add(
                        SalesRowData(
                            rowNum = PersianFormatters.toPersianDigits((r + 1).toString()),
                            titleLines = emptyList(),
                            weightStr = "",
                            wageLines = emptyList(),
                            profitLines = emptyList(),
                            buyDeductionLines = emptyList(),
                            accStr = "",
                            pricePerGramStr = "",
                            finalPriceStr = "",
                            isEmpty = true,
                            height = 21f
                        )
                    )
                }
            }

            // پیش‌محاسبه خلاصه و بخش توضیحات جهت برنامه‌ریزی دقیق صفحه‌بندی
            val sumLeft = leftMargin
            val sumRight = 245f
            val sumSplitX = 140f
            val sumRows = buildInvoicePdfFinancialSummary(invoice).rows
            val dynamicSumRowH = if (sumRows.size > 4) 18.5f else 20.5f
            val grandTotalH = 24f
            val summaryBlockH = (sumRows.size * dynamicSumRowH) + grandTotalH

            val notesLeft = sumRight + 12f
            val notesRight = rightMargin
            val notesWidth = notesRight - notesLeft
            val rawNotesText = buildInvoicePdfNotesText(invoice)
            val wrappedNotesLines = if (rawNotesText.isNotBlank()) {
                wrapTextToLines(rawNotesText, metaValuePaint, notesWidth - 8f)
            } else {
                emptyList()
            }
            val noteLineCount = maxOf(4, wrappedNotesLines.size)
            val noteLineStep = 15.5f
            // 12f (payMethodY offset) + 23f (notesLabelY offset) + 15f (first dotted line) + remaining lines
            val notesBlockH = 12f + 23f + 15f + ((noteLineCount - 1) * noteLineStep)
            val summaryAndNotesHeight = maxOf(summaryBlockH, notesBlockH)

            val paginationPlan = planInvoicePdfPagination(
                rowHeights = preparedRows.map { it.height },
                actualItemCount = actualItemCount,
                page1StartY = page1TableTop + headerH,
                contPageStartY = contTableTop + headerH,
                maxTableBottomY = maxTableBottomY,
                summaryAndNotesHeight = summaryAndNotesHeight,
                signatureBlockHeight = signatureBlockHeight,
                summaryContTopY = summaryContTopY,
                maxContentBottomY = maxContentBottomY
            )
            val totalPages = paginationPlan.totalPages

            fun beginPage(pageNumber: Int): Pair<PdfDocument.Page, Canvas> {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas
                canvas.save()
                canvas.scale(scaleX, scaleY)

                // Background fill
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(254, 253, 250)
                canvas.drawRect(0f, 0f, baseWidth, baseHeight, paint)

                // Bottom Corner Floral Ornaments (decoded once per document via CornerFlowersHolder)
                cornerFlowers?.drawOn(canvas, baseWidth, baseHeight)
                return page to canvas
            }

            fun finishPageWithFooter(page: PdfDocument.Page, canvas: Canvas, pageNumber: Int) {
                val pageText = "صفحه ${PersianFormatters.toPersianDigits(pageNumber.toString())} از ${PersianFormatters.toPersianDigits(totalPages.toString())}"
                drawTextCenter(canvas, pageText, centerLogoX, pageNumY, pageNumberPaint)
                drawDecorativeDivider(canvas, startX = 160f, endX = 339f, y = footerDividerY, color = Color.argb(128, 180, 120, 20))
                drawTextCenter(canvas, "زرنگر؛ سامانه هوشمند و تخصصی محاسبات و صدور فاکتور رسمی طلا و جواهر", centerLogoX, footerY, footerPaint)
                canvas.restore()
                pdfDocument.finishPage(page)
            }

            fun drawFirstPageHeader(canvas: Canvas) {
                if (sellerLogoBitmap != null) {
                    val logoSize = 52f
                    val logoLeft = centerLogoX - (logoSize / 2f)
                    val logoTop = 15f
                    val logoRight = centerLogoX + (logoSize / 2f)
                    val logoBottom = logoTop + logoSize
                    drawBitmapInRect(canvas, sellerLogoBitmap, logoLeft, logoTop, logoRight, logoBottom, 8f)
                } else {
                    drawDiamondLogo(canvas, cx = centerLogoX, cy = 38f, size = 34f, color = Color.rgb(180, 120, 20))
                }

                boldPaint.color = darkTextColor
                boldPaint.textSize = 15.5f
                drawTextCenter(canvas, invoiceHeaderTitle, centerLogoX, titleY, boldPaint)
                drawDecorativeDivider(canvas, startX = 165f, endX = 334f, y = dividerY, color = goldThemeColor)

                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(100, 116, 139)
                paint.textSize = 9.5f
                paint.typeface = Typeface.DEFAULT
                drawTextCenter(canvas, "خرید و فروش طلا و جواهر", centerLogoX, subtitleY, paint)

                // Right Header: Store Branding & Contact
                boldPaint.color = Color.rgb(146, 64, 14)
                boldPaint.textSize = 14f
                drawTextRight(canvas, displayStoreName, rightMargin, 38f, boldPaint)

                paint.color = goldThemeColor
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawLine(rightMargin, 45f, 345f, 45f, paint)
                paint.style = Paint.Style.FILL

                drawTextRight(canvas, PersianFormatters.toPersianDigits(displayAddress), rightMargin, 62f, storeContactPaint)
                drawTextRight(canvas, "تلفن: ${PersianFormatters.toPersianDigits(displayPhone)}", rightMargin, 77f, storeContactPaint)

                // Left Header: Invoice Meta & Customer / Seller
                val metaRightX = 150f
                if (invoice.invoiceNumber.isNotBlank()) {
                    val barcodeW = 96f
                    val barcodeH = 7.5f
                    val barcodeX = metaRightX - barcodeW
                    val barcodeY = 20.5f

                    val barcodeBgPaint = Paint().apply {
                        isAntiAlias = true
                        style = Paint.Style.FILL
                        color = Color.WHITE
                    }
                    canvas.drawRoundRect(barcodeX - 2.5f, barcodeY - 1f, barcodeX + barcodeW + 2.5f, barcodeY + barcodeH + 1f, 1.5f, 1.5f, barcodeBgPaint)
                    drawCode128Barcode(
                        canvas = canvas,
                        text = invoice.invoiceNumber,
                        left = barcodeX,
                        top = barcodeY,
                        width = barcodeW,
                        height = barcodeH,
                        color = Color.rgb(20, 24, 33)
                    )
                }

                val invNumLabel = "شماره فاکتور :"
                drawTextRight(canvas, invNumLabel, metaRightX, 38f, metaLabelPaint)
                val invNumRightX = metaRightX - metaLabelPaint.measureText(invNumLabel) - 5f
                drawTextRight(canvas, PersianFormatters.toPersianDigits(invoice.invoiceNumber), invNumRightX, 38f, redNumberPaint)

                val dateLabel = "تاریخ :"
                drawTextRight(canvas, dateLabel, metaRightX, 58f, metaLabelPaint)
                val dateValRightX = metaRightX - metaLabelPaint.measureText(dateLabel) - 5f
                drawTextRight(canvas, PersianFormatters.toPersianDigits(invoice.dateShamsi), dateValRightX, 58f, metaValueBoldPaint)

                val custRoleLabel = if (isBuyInvoice) "نام فروشنده :" else "نام مشتری :"
                drawTextRight(canvas, custRoleLabel, metaRightX, 78f, metaLabelPaint)
                val defaultPersonName = if (isBuyInvoice) "فروشنده محترم" else "آقای محمدی"
                val custValRightX = metaRightX - metaLabelPaint.measureText(custRoleLabel) - 5f
                drawTextRight(canvas, invoice.customerName.ifBlank { defaultPersonName }, custValRightX, 78f, metaValueBoldPaint)

                val phoneRoleLabel = if (isBuyInvoice) "شماره فروشنده :" else "شماره مشتری :"
                drawTextRight(canvas, phoneRoleLabel, metaRightX, 98f, metaLabelPaint)
                val phoneVal = if (invoice.customerPhone.isNotBlank()) PersianFormatters.toPersianDigits(invoice.customerPhone) else "---"
                val phoneValRightX = metaRightX - metaLabelPaint.measureText(phoneRoleLabel) - 5f
                drawTextRight(canvas, phoneVal, phoneValRightX, 98f, metaValueBoldPaint)
            }

            fun drawContinuationHeader(canvas: Canvas) {
                boldPaint.color = Color.rgb(146, 64, 14)
                boldPaint.textSize = 10.5f
                drawTextRight(canvas, displayStoreName, rightMargin, 28f, boldPaint)

                boldPaint.color = darkTextColor
                boldPaint.textSize = 11f
                drawTextCenter(canvas, "$invoiceHeaderTitle (ادامه)", centerLogoX, 28f, boldPaint)

                val invShort = "شماره ${PersianFormatters.toPersianDigits(invoice.invoiceNumber)} | ${PersianFormatters.toPersianDigits(invoice.dateShamsi)}"
                drawTextLeft(canvas, invShort, leftMargin, 28f, metaValuePaint)

                drawDecorativeDivider(canvas, startX = 165f, endX = 334f, y = contHeaderDividerY, color = goldThemeColor)
            }

            fun drawTableHeader(canvas: Canvas, tableTop: Float) {
                paint.style = Paint.Style.FILL
                paint.color = camelHeaderColor
                canvas.drawRect(leftMargin, tableTop, rightMargin, tableTop + headerH, paint)

                drawTextCenter(canvas, "ردیف", (colBounds[0] + colBounds[1]) / 2f, tableTop + 16f, thPaint)
                drawTextCenter(canvas, "شرح طلا", (colBounds[1] + colBounds[2]) / 2f, tableTop + 16f, thPaint)
                drawTextCenter(canvas, weightColHeader, (colBounds[2] + colBounds[3]) / 2f, tableTop + 16f, thPaint)
                if (isBuyInvoice) {
                    drawTextCenter(canvas, "کسر کارمزد/افت", (colBounds[3] + colBounds[4]) / 2f, tableTop + 16f, thPaint)
                    if (hasAccessories) {
                        drawTextCenter(canvas, "متعلقات", (colBounds[4] + colBounds[5]) / 2f, tableTop + 16f, thPaint)
                        drawTextCenter(canvas, rateColHeader, (colBounds[5] + colBounds[6]) / 2f, tableTop + 16f, thPaint)
                        drawTextCenter(canvas, "مبلغ پرداختی", (colBounds[6] + colBounds[7]) / 2f, tableTop + 16f, thPaint)
                    } else {
                        drawTextCenter(canvas, rateColHeader, (colBounds[4] + colBounds[5]) / 2f, tableTop + 16f, thPaint)
                        drawTextCenter(canvas, "مبلغ پرداختی", (colBounds[5] + colBounds[6]) / 2f, tableTop + 16f, thPaint)
                    }
                } else {
                    drawTextCenter(canvas, "اجرت ساخت", (colBounds[3] + colBounds[4]) / 2f, tableTop + 16f, thPaint)
                    drawTextCenter(canvas, "سود فروشگاه", (colBounds[4] + colBounds[5]) / 2f, tableTop + 16f, thPaint)
                    if (hasAccessories) {
                        drawTextCenter(canvas, "متعلقات", (colBounds[5] + colBounds[6]) / 2f, tableTop + 16f, thPaint)
                        drawTextCenter(canvas, rateColHeader, (colBounds[6] + colBounds[7]) / 2f, tableTop + 16f, thPaint)
                        drawTextCenter(canvas, "مبلغ کل", (colBounds[7] + colBounds[8]) / 2f, tableTop + 16f, thPaint)
                    } else {
                        drawTextCenter(canvas, rateColHeader, (colBounds[5] + colBounds[6]) / 2f, tableTop + 16f, thPaint)
                        drawTextCenter(canvas, "مبلغ کل", (colBounds[6] + colBounds[7]) / 2f, tableTop + 16f, thPaint)
                    }
                }
            }

            fun drawTableRowsSlice(canvas: Canvas, tableTop: Float, range: IntRange): Float {
                drawTableHeader(canvas, tableTop)
                var currentY = tableTop + headerH
                for ((localIdx, r) in range.withIndex()) {
                    val rowData = preparedRows[r]
                    val thisRowH = rowData.height

                    paint.style = Paint.Style.FILL
                    paint.color = if (localIdx % 2 == 0) Color.rgb(255, 255, 255) else Color.rgb(250, 248, 243)
                    canvas.drawRect(leftMargin, currentY, rightMargin, currentY + thisRowH, paint)

                    val rowCenterY = currentY + (thisRowH / 2f)
                    if (!rowData.isEmpty) {
                        drawTextCenter(canvas, rowData.rowNum, (colBounds[0] + colBounds[1]) / 2f, rowCenterY + 3.5f, tdText)

                        val titleTotalH = (rowData.titleLines.size - 1) * lineSpacing
                        val titleStartY = rowCenterY - (titleTotalH / 2f) + 3.5f
                        drawMultilineTextRight(canvas, rowData.titleLines, colBounds[1] - 5f, titleStartY, lineSpacing, tdBold)

                        drawTextCenter(canvas, rowData.weightStr, (colBounds[2] + colBounds[3]) / 2f, rowCenterY + 3.5f, tdText)

                        if (isBuyInvoice) {
                            val dedTotalH = (rowData.buyDeductionLines.size - 1) * lineSpacing
                            val dedStartY = rowCenterY - (dedTotalH / 2f) + 3.5f
                            drawMultilineTextCenter(canvas, rowData.buyDeductionLines, (colBounds[3] + colBounds[4]) / 2f, dedStartY, lineSpacing, tdText)

                            if (hasAccessories) {
                                drawTextCenter(canvas, rowData.accStr, (colBounds[4] + colBounds[5]) / 2f, rowCenterY + 3.5f, tdText)
                                drawTextCenter(canvas, rowData.pricePerGramStr, (colBounds[5] + colBounds[6]) / 2f, rowCenterY + 3.5f, tdText)
                                drawTextCenter(canvas, rowData.finalPriceStr, (colBounds[6] + colBounds[7]) / 2f, rowCenterY + 3.5f, tdBold)
                            } else {
                                drawTextCenter(canvas, rowData.pricePerGramStr, (colBounds[4] + colBounds[5]) / 2f, rowCenterY + 3.5f, tdText)
                                drawTextCenter(canvas, rowData.finalPriceStr, (colBounds[5] + colBounds[6]) / 2f, rowCenterY + 3.5f, tdBold)
                            }
                        } else {
                            val wageTotalH = (rowData.wageLines.size - 1) * lineSpacing
                            val wageStartY = rowCenterY - (wageTotalH / 2f) + 3.5f
                            drawMultilineTextCenter(canvas, rowData.wageLines, (colBounds[3] + colBounds[4]) / 2f, wageStartY, lineSpacing, tdText)

                            val profitTotalH = (rowData.profitLines.size - 1) * lineSpacing
                            val profitStartY = rowCenterY - (profitTotalH / 2f) + 3.5f
                            drawMultilineTextCenter(canvas, rowData.profitLines, (colBounds[4] + colBounds[5]) / 2f, profitStartY, lineSpacing, tdText)

                            if (hasAccessories) {
                                drawTextCenter(canvas, rowData.accStr, (colBounds[5] + colBounds[6]) / 2f, rowCenterY + 3.5f, tdText)
                                drawTextCenter(canvas, rowData.pricePerGramStr, (colBounds[6] + colBounds[7]) / 2f, rowCenterY + 3.5f, tdText)
                                drawTextCenter(canvas, rowData.finalPriceStr, (colBounds[7] + colBounds[8]) / 2f, rowCenterY + 3.5f, tdBold)
                            } else {
                                drawTextCenter(canvas, rowData.pricePerGramStr, (colBounds[5] + colBounds[6]) / 2f, rowCenterY + 3.5f, tdText)
                                drawTextCenter(canvas, rowData.finalPriceStr, (colBounds[6] + colBounds[7]) / 2f, rowCenterY + 3.5f, tdBold)
                            }
                        }
                    } else {
                        drawTextCenter(canvas, rowData.rowNum, (colBounds[0] + colBounds[1]) / 2f, rowCenterY + 3.5f, Paint(tdText).apply { color = Color.rgb(180, 190, 205) })
                    }

                    canvas.drawLine(leftMargin, currentY + thisRowH, rightMargin, currentY + thisRowH, tableGridPaint)
                    currentY += thisRowH
                }

                val tableBottom = currentY
                canvas.drawRect(leftMargin, tableTop, rightMargin, tableBottom, tableGridPaint)
                for (i in 1 until colBounds.size - 1) {
                    canvas.drawLine(colBounds[i], tableTop, colBounds[i], tableBottom, tableGridPaint)
                }
                return tableBottom
            }

            fun drawSummaryAndNotesSection(canvas: Canvas, summaryTop: Float): Float {
                var sumCurrY = summaryTop
                for ((label, value) in sumRows) {
                    paint.style = Paint.Style.FILL
                    paint.color = camelHeaderColor
                    canvas.drawRect(sumSplitX, sumCurrY, sumRight, sumCurrY + dynamicSumRowH, paint)

                    paint.color = Color.rgb(255, 255, 255)
                    canvas.drawRect(sumLeft, sumCurrY, sumSplitX, sumCurrY + dynamicSumRowH, paint)

                    canvas.drawRect(sumLeft, sumCurrY, sumRight, sumCurrY + dynamicSumRowH, tableGridPaint)
                    canvas.drawLine(sumSplitX, sumCurrY, sumSplitX, sumCurrY + dynamicSumRowH, tableGridPaint)

                    drawTextCenter(canvas, label, (sumSplitX + sumRight) / 2f, sumCurrY + (dynamicSumRowH * 0.68f), thPaint)

                    val valPaint = Paint(tdBold).apply {
                        textSize = when {
                            value.length > 15 -> 7.8f
                            value.length > 12 -> 8.5f
                            else -> 9f
                        }
                    }
                    drawTextCenter(canvas, value, (sumLeft + sumSplitX) / 2f, sumCurrY + (dynamicSumRowH * 0.68f), valPaint)
                    sumCurrY += dynamicSumRowH
                }

                // Grand Total Row
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(55, 68, 88)
                canvas.drawRect(sumLeft, sumCurrY, sumRight, sumCurrY + grandTotalH, paint)
                canvas.drawRect(sumLeft, sumCurrY, sumRight, sumCurrY + grandTotalH, tableGridPaint)
                canvas.drawLine(sumSplitX, sumCurrY, sumSplitX, sumCurrY + grandTotalH, tableGridPaint)

                val grandTotalLabelPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 9.5f
                    typeface = BOLD_TYPEFACE
                    color = Color.rgb(252, 211, 77)
                }
                val displayGrandAmount = when {
                    isBuyInvoice -> invoice.finalPrice
                    invoice.appliedCreditAmount > 0L && invoice.creditRefundToCustomerAmount > 0L -> invoice.creditRefundToCustomerAmount
                    invoice.appliedCreditAmount > 0L -> (invoice.finalPrice - invoice.appliedCreditAmount).coerceAtLeast(0L)
                    else -> invoice.finalPrice
                }
                val finalPriceVal = PersianFormatters.formatCurrency(displayGrandAmount)
                val grandTotalValuePaint = Paint().apply {
                    isAntiAlias = true
                    textSize = if (finalPriceVal.length > 14) 10f else 11.5f
                    typeface = BOLD_TYPEFACE
                    color = Color.rgb(255, 255, 255)
                }

                val grandTotalLabel = when {
                    isBuyInvoice -> "مبلغ پرداختی به فروشنده"
                    invoice.appliedCreditAmount > 0L && invoice.creditRefundToCustomerAmount > 0L -> "عودت مابه‌التفاوت به مشتری"
                    invoice.appliedCreditAmount > 0L -> "خالص قابل پرداخت مشتری"
                    else -> "مبلغ قابل پرداخت"
                }
                drawTextCenter(canvas, grandTotalLabel, (sumSplitX + sumRight) / 2f, sumCurrY + 16f, grandTotalLabelPaint)
                drawTextCenter(canvas, finalPriceVal, (sumLeft + sumSplitX) / 2f, sumCurrY + 16f, grandTotalValuePaint)

                // Right Side: Payment Methods & Notes
                val payMethodY = summaryTop + 12f
                val isStoreCredit = invoice.paymentMethod == "STORE_CREDIT"
                val isPos = invoice.paymentMethod == "POS"
                val isDeposit = invoice.paymentMethod == "DEPOSIT" || invoice.paymentMethod == "THIRD_PARTY"
                val isInstallment = invoice.paymentMethod == "INSTALLMENT"
                val isCombined = invoice.paymentMethod == "COMBINED"
                val isBankTransfer = invoice.paymentMethod == "BANK_TRANSFER"
                val isCash = !isStoreCredit && (
                    invoice.paymentMethod == "CASH" ||
                        (!isPos && !isDeposit && !isInstallment && !isCombined && !isBankTransfer)
                    )

                val boxBorderPaint = Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                    color = Color.rgb(100, 116, 139)
                }
                val checkPaint = Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 1.6f
                    color = Color.rgb(180, 120, 20)
                }

                drawTextRight(canvas, "نحوه پرداخت :", rightMargin, payMethodY, metaLabelPaint)

                if (isBuyInvoice) {
                    val isBuyCash = invoice.paymentMethod == "CASH" || isCombined ||
                        (invoice.paymentMethod.isBlank() && invoice.bankAccountInfo.isBlank())
                    val isBuyBankTransfer = isBankTransfer || isCombined ||
                        (invoice.paymentMethod != "CASH" && invoice.paymentMethod.isNotBlank() && invoice.bankAccountInfo.isNotBlank())
                    drawCheckbox(canvas, 410f, payMethodY - 3f, isBuyCash, "پرداخت نقدی", metaValuePaint, boxBorderPaint, checkPaint)
                    drawCheckbox(canvas, 330f, payMethodY - 3f, isBuyBankTransfer, "واریز به حساب/کارت", metaValuePaint, boxBorderPaint, checkPaint)
                } else if (isStoreCredit) {
                    drawCheckbox(canvas, 410f, payMethodY - 3f, true, "تسویه با اعتبار خرید", metaValuePaint, boxBorderPaint, checkPaint)
                    if (invoice.creditRefundToCustomerAmount > 0L) {
                        val refundLabel = if (invoice.creditRefundToCustomerMethod == "CASH") "عودت نقدی مازاد" else "واریز مازاد به حساب"
                        drawCheckbox(canvas, 315f, payMethodY - 3f, true, refundLabel, metaValuePaint, boxBorderPaint, checkPaint)
                    }
                } else {
                    val combinedHasCash = isCombined && (
                        invoice.bankAccountInfo.contains("نقدی") ||
                            (!invoice.bankAccountInfo.contains("کارتخوان") &&
                                !invoice.bankAccountInfo.contains("واریزی") &&
                                !invoice.bankAccountInfo.contains("واریز"))
                        )
                    val combinedHasPos = isCombined && invoice.bankAccountInfo.contains("کارتخوان")
                    val combinedHasDeposit = isCombined && (
                        invoice.bankAccountInfo.contains("واریزی") ||
                            invoice.bankAccountInfo.contains("واریز")
                        )
                    drawCheckbox(canvas, 422f, payMethodY - 3f, isCash || combinedHasCash, "نقدی", metaValuePaint, boxBorderPaint, checkPaint)
                    drawCheckbox(canvas, 374f, payMethodY - 3f, isPos || combinedHasPos, "کارتخوان", metaValuePaint, boxBorderPaint, checkPaint)
                    drawCheckbox(canvas, 326f, payMethodY - 3f, isDeposit || combinedHasDeposit, "واریزی", metaValuePaint, boxBorderPaint, checkPaint)
                    drawCheckbox(canvas, 286f, payMethodY - 3f, isInstallment, "اقساط", metaValuePaint, boxBorderPaint, checkPaint)
                }

                val notesLabelY = payMethodY + 23f
                drawTextRight(canvas, "توضیحات :", notesRight, notesLabelY, metaLabelPaint)

                var lastNoteLineY = notesLabelY + 15f
                for (i in 0 until noteLineCount) {
                    val lineY = notesLabelY + 15f + (i * noteLineStep)
                    lastNoteLineY = lineY
                    drawDottedLine(canvas, notesLeft, notesRight, lineY, dotPaint)
                    if (i < wrappedNotesLines.size) {
                        drawTextRight(canvas, wrappedNotesLines[i], notesRight - 4f, lineY - 3.5f, metaValuePaint)
                    }
                }

                val summaryBottomY = sumCurrY + grandTotalH
                return maxOf(summaryBottomY, lastNoteLineY)
            }

            fun drawSignatureSection(canvas: Canvas, contentBottomBeforeSign: Float) {
                val anchoredDividerY = (maxContentBottomY - 40f).coerceAtLeast(contentBottomBeforeSign + 16f)
                val signDividerY = if (paginationPlan.anchorSignatureToBottom) {
                    anchoredDividerY
                } else {
                    contentBottomBeforeSign + 18f
                }
                drawDecorativeDivider(canvas, startX = 180f, endX = 319f, y = signDividerY, color = goldThemeColor)

                val signY = signDividerY + 36f
                val signLineY = signY - 13f

                val signLinePaint = Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f
                    color = Color.rgb(160, 174, 192)
                }
                val signTextPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 9.5f
                    typeface = BOLD_TYPEFACE
                    color = darkTextColor
                }

                // اگر بخش امضاء نزدیک پاورقی و گل‌های گوشه پایین قرار گیرد، کادر امضاء کمی به مرکز جمع می‌شود تا تداخلی نداشته باشد
                val shiftInwardForCorners = signY > 595f
                val rightLineStart = if (shiftInwardForCorners) 294f else (rightMargin - 145f)
                val rightLineEnd = if (shiftInwardForCorners) 424f else (rightMargin - 10f)
                val leftLineStart = if (shiftInwardForCorners) 75f else (leftMargin + 10f)
                val leftLineEnd = if (shiftInwardForCorners) 205f else (leftMargin + 145f)

                canvas.drawLine(rightLineStart, signLineY, rightLineEnd, signLineY, signLinePaint)
                drawTextCenter(canvas, "امضاء و مهر فروشگاه", (rightLineStart + rightLineEnd) / 2f, signY, signTextPaint)

                val customerSignatureTitle = if (isBuyInvoice) "امضاء و اثر انگشت فروشنده" else "امضاء خریدار"
                canvas.drawLine(leftLineStart, signLineY, leftLineEnd, signLineY, signLinePaint)
                drawTextCenter(canvas, customerSignatureTitle, (leftLineStart + leftLineEnd) / 2f, signY, signTextPaint)
            }

            // ==================== RENDER MULTI-PAGE PDF ====================
            var currentPageNumber = 1
            var lastRenderedTableBottom = page1TableTop + headerH
            var lastPagePair: Pair<PdfDocument.Page, Canvas>? = null

            val pageRanges = paginationPlan.itemPageRanges.ifEmpty { listOf(0 until preparedRows.size) }
            pageRanges.forEachIndexed { pageIdx, range ->
                if (isCancelled()) return null
                val (page, canvas) = beginPage(currentPageNumber)
                if (pageIdx == 0) {
                    drawFirstPageHeader(canvas)
                    lastRenderedTableBottom = drawTableRowsSlice(canvas, page1TableTop, range)
                } else {
                    drawContinuationHeader(canvas)
                    lastRenderedTableBottom = drawTableRowsSlice(canvas, contTableTop, range)
                }

                val isLastTablePage = pageIdx == pageRanges.lastIndex
                if (!isLastTablePage || paginationPlan.summaryOnSeparatePage) {
                    finishPageWithFooter(page, canvas, currentPageNumber)
                    currentPageNumber++
                } else {
                    lastPagePair = page to canvas
                }
            }

            if (isCancelled()) return null
            val (summaryPage, summaryCanvas) = if (paginationPlan.summaryOnSeparatePage) {
                val pair = beginPage(currentPageNumber)
                drawContinuationHeader(pair.second)
                pair
            } else {
                lastPagePair ?: beginPage(currentPageNumber)
            }
            val summaryStartY = if (paginationPlan.summaryOnSeparatePage) summaryContTopY else (lastRenderedTableBottom + 10f)
            val summaryContentBottom = drawSummaryAndNotesSection(summaryCanvas, summaryStartY)

            if (paginationPlan.signatureOnSeparatePage) {
                finishPageWithFooter(summaryPage, summaryCanvas, currentPageNumber)
                currentPageNumber++
                if (isCancelled()) return null
                val (signPage, signCanvas) = beginPage(currentPageNumber)
                drawContinuationHeader(signCanvas)
                drawSignatureSection(signCanvas, summaryContTopY + 12f)
                finishPageWithFooter(signPage, signCanvas, currentPageNumber)
            } else {
                drawSignatureSection(summaryCanvas, summaryContentBottom)
                finishPageWithFooter(summaryPage, summaryCanvas, currentPageNumber)
            }

            if (isCancelled()) return null
            val safeCustomerName = invoice.customerName.replace(" ", "_").ifBlank { "مشتری" }
            val invoiceTypeTitle = if (isBuyInvoice) "خرید" else "فروش"
            val fileName = "فاکتور_${invoiceTypeTitle}_${safeCustomerName}_${invoice.invoiceNumber}_${AtomicExportFileWriter.uniqueExportToken()}.pdf"
            writePdfDocumentAtomically(context, pdfDocument, fileName, isCancelled = isCancelled)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            cornerFlowers?.close()
            sellerLogoBitmap?.let { if (!it.isRecycled) it.recycle() }
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildSalesInvoicePdfFileAsync(
        context: Context,
        invoice: com.example.data.db.SalesInvoiceEntity,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildSalesInvoicePdfFile(context, invoice, isCancelled)
    }

    fun shareSalesInvoicePdfFile(
        context: Context,
        invoice: com.example.data.db.SalesInvoiceEntity,
        pdfFile: File
    ) {
        val isBuyInvoice = invoice.invoiceType == "BUY"
        val invoiceTypeTitle = if (isBuyInvoice) "خرید" else "فروش"
        sharePdfFile(
            context = context,
            pdfFile = pdfFile,
            subject = "فاکتور $invoiceTypeTitle طلا - ${invoice.customerName}",
            shareText = "فاکتور رسمی $invoiceTypeTitle طلا به نام ${invoice.customerName} به مبلغ ${PersianFormatters.formatCurrency(invoice.finalPrice)} تومان",
            chooserTitle = "ارسال و اشتراک‌گذاری فاکتور PDF (قطع ISO B6)"
        )
    }

    fun printSalesInvoicePdfFile(
        context: Context,
        invoice: com.example.data.db.SalesInvoiceEntity,
        pdfFile: File,
        pageCount: Int = android.print.PrintDocumentInfo.PAGE_COUNT_UNKNOWN
    ) {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager
            if (printManager != null) {
                val b6MediaSize = android.print.PrintAttributes.MediaSize.ISO_B6
                val printAttributes = android.print.PrintAttributes.Builder()
                    .setMediaSize(b6MediaSize)
                    .setColorMode(android.print.PrintAttributes.COLOR_MODE_COLOR)
                    .setMinMargins(android.print.PrintAttributes.Margins.NO_MARGINS)
                    .build()

                val jobName = "فاکتور_${invoice.invoiceNumber}"
                val knownCount = if (pageCount > 0) {
                    pageCount
                } else {
                    com.example.data.util.PdfPageSubsetter.lookupKnownPageCount(pdfFile)
                        ?: android.print.PrintDocumentInfo.PAGE_COUNT_UNKNOWN
                }
                val adapter = PdfPrintDocumentAdapter(pdfFile, jobName, pageCount = knownCount)
                printManager.print(jobName, adapter, printAttributes)
            } else {
                Toast.makeText(context, "سرویس چاپ روی این دستگاه در دسترس نیست", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "خطا در ارسال به چاپگر: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * اشتراک‌گذاری فایل فاکتور با قطع استاندارد ISO B6 (نسخه سازگار با فراخوانی قبلی)
     */
    fun generateAndShareSalesInvoicePdf(
        context: Context,
        invoice: com.example.data.db.SalesInvoiceEntity
    ) {
        val pdfFile = buildSalesInvoicePdfFile(context, invoice)
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در تولید فایل فاکتور", Toast.LENGTH_LONG).show()
            return
        }
        shareSalesInvoicePdfFile(context, invoice, pdfFile)
    }

    /**
     * چاپ مستقیم فاکتور با سیستم چاپ استاندارد اندروید روی قطع استاندارد ISO B6 (ابعاد ۱۲۵ در ۱۷۶ میلی‌متر)
     */
    fun printSalesInvoiceDirectly(
        context: Context,
        invoice: com.example.data.db.SalesInvoiceEntity
    ) {
        val pdfFile = buildSalesInvoicePdfFile(context, invoice)
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در تولید فایل فاکتور", Toast.LENGTH_LONG).show()
            return
        }
        printSalesInvoicePdfFile(context, invoice, pdfFile)
    }

    /**
     * ایجاد و اشتراک‌گذاری PDF مدرن و رسمی برای نتیجه محاسبه فعلی
     */
    fun buildSingleCalculationPdfFile(
        context: Context,
        goldType: GoldType,
        pricePerGram: Long,
        weight: Double,
        carat: Int,
        wagePercent: Double,
        profitPercent: Double,
        taxPercent: Double,
        result: GoldCalculationResult,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        var sellerLogoBitmap: Bitmap? = null
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val leftMargin = 32f
            val rightMargin = 563f

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            val paint = Paint().apply { isAntiAlias = true }
            val boldPaint = Paint().apply {
                isAntiAlias = true
                typeface = BOLD_TYPEFACE
            }

            val sellerProfile = SellerProfilePreferences.getProfile(context)
            sellerLogoBitmap = SellerProfilePreferences.getLogoBitmap(context, maxSidePx = 256)
            val hasCustomSeller = sellerProfile.hasData || sellerLogoBitmap != null

            // 1. Executive Modern Header (Soft Light Modern Background with Gold Accent)
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 88f, paint)

            paint.color = Color.rgb(217, 119, 6)
            canvas.drawRect(0f, 88f, pageWidth.toFloat(), 91.5f, paint)

            if (hasCustomSeller) {
                // Right side: Seller Logo & Store Name
                if (sellerLogoBitmap != null) {
                    val logoSize = 56f
                    val logoLeft = rightMargin - logoSize
                    val logoTop = 16f
                    val logoRight = rightMargin
                    val logoBottom = logoTop + logoSize
                    drawBitmapInRect(canvas, sellerLogoBitmap, logoLeft, logoTop, logoRight, logoBottom, 8f)

                    val textRightX = logoLeft - 10f
                    boldPaint.color = Color.rgb(180, 83, 9)
                    boldPaint.textSize = if (sellerProfile.storeName.length > 20) 14f else 16f
                    val displayStoreName = sellerProfile.storeName.ifBlank { "گالری طلا و جواهر" }
                    drawTextRight(canvas, displayStoreName, textRightX, 38f, boldPaint)

                    boldPaint.color = Color.rgb(15, 23, 42)
                    boldPaint.textSize = 10.5f
                    drawTextRight(canvas, "صورتحساب رسمی محاسبه و استعلام قیمت طلا", textRightX, 58f, boldPaint)
                } else {
                    boldPaint.color = Color.rgb(180, 83, 9)
                    boldPaint.textSize = if (sellerProfile.storeName.length > 20) 15f else 17f
                    val displayStoreName = sellerProfile.storeName.ifBlank { "گالری طلا و جواهر" }
                    drawTextRight(canvas, displayStoreName, rightMargin, 38f, boldPaint)

                    boldPaint.color = Color.rgb(15, 23, 42)
                    boldPaint.textSize = 11.5f
                    drawTextRight(canvas, "صورتحساب رسمی محاسبه و استعلام قیمت طلا", rightMargin, 62f, boldPaint)
                }
            } else {
                // Default Zarnegar branding
                boldPaint.color = Color.rgb(180, 83, 9)
                boldPaint.textSize = 17f
                drawTextRight(canvas, "زرنگر", rightMargin, 38f, boldPaint)

                boldPaint.color = Color.rgb(15, 23, 42)
                boldPaint.textSize = 12f
                drawTextRight(canvas, "صورتحساب رسمی محاسبه و استعلام قیمت طلا", rightMargin, 62f, boldPaint)
            }

            // Left side: Meta badges
            val metaHeaderPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(71, 85, 105)
            }
            val dateStr = PersianFormatters.formatPersianDateTime(System.currentTimeMillis())
            drawTextLeft(canvas, "تاریخ صدور: $dateStr", leftMargin, 38f, metaHeaderPaint)
            drawTextLeft(canvas, "نوع طلا: ${goldType.title} ($carat عیار)", leftMargin, 62f, metaHeaderPaint)

            var yPos = 100f

            // Seller Contact Strip (Phone & Address) if provided
            if (hasCustomSeller && (sellerProfile.phone.isNotBlank() || sellerProfile.address.isNotBlank())) {
                val contactBarHeight = 24f
                paint.color = Color.rgb(254, 243, 199)
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + contactBarHeight, 6f, 6f, paint)

                paint.color = Color.rgb(245, 158, 11)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.8f
                canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + contactBarHeight, 6f, 6f, paint)
                paint.style = Paint.Style.FILL

                val contactPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 8.8f
                    typeface = BOLD_TYPEFACE
                    color = Color.rgb(120, 53, 15)
                }

                val hasPhone = sellerProfile.phone.isNotBlank()
                val hasAddress = sellerProfile.address.isNotBlank()

                if (hasPhone && hasAddress) {
                    val phoneText = "تلفن تماس: ${PersianFormatters.toPersianDigits(sellerProfile.phone)}"
                    val addressText = "نشانی: ${sellerProfile.address}"
                    drawTextRight(canvas, phoneText, rightMargin - 10f, yPos + 16f, contactPaint)
                    drawTextLeft(canvas, addressText, leftMargin + 10f, yPos + 16f, contactPaint)
                } else if (hasPhone) {
                    val phoneText = "تلفن تماس فروشگاه: ${PersianFormatters.toPersianDigits(sellerProfile.phone)}"
                    drawTextRight(canvas, phoneText, rightMargin - 10f, yPos + 16f, contactPaint)
                } else {
                    val addressText = "نشانی فروشگاه: ${sellerProfile.address}"
                    drawTextRight(canvas, addressText, rightMargin - 10f, yPos + 16f, contactPaint)
                }

                yPos += contactBarHeight + 10f
            } else {
                yPos += 8f
            }

            // 2. Specifications Card (مشخصات معامله و پارامترهای پایه)
            paint.color = Color.rgb(248, 250, 252)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 74f, 10f, 10f, paint)

            paint.color = Color.rgb(226, 232, 240)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 74f, 10f, 10f, paint)
            paint.style = Paint.Style.FILL

            val col1X = 548f
            val col2X = 370f
            val col3X = 195f

            val labelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(100, 116, 139)
            }
            val valPaint = Paint().apply {
                isAntiAlias = true
                textSize = 11.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(15, 23, 42)
            }

            // Row 1
            drawTextRight(canvas, "وزن دقیق طلا:", col1X, yPos + 22f, labelPaint)
            drawTextRight(canvas, "${PersianFormatters.formatWeight(weight)} گرم", col1X, yPos + 37f, valPaint)

            drawTextRight(canvas, "مظنه روز (هر گرم):", col2X, yPos + 22f, labelPaint)
            drawTextRight(canvas, "${PersianFormatters.formatCurrency(pricePerGram)} تومان", col2X, yPos + 37f, valPaint)

            drawTextRight(canvas, "عیار طلا:", col3X, yPos + 22f, labelPaint)
            drawTextRight(canvas, "${PersianFormatters.toPersianDigits(carat.toString())} (${if (carat == 18) "۷۵۰" else "$carat"})", col3X, yPos + 37f, valPaint)

            // Row 2
            drawTextRight(canvas, "اجرت ساخت:", col1X, yPos + 54f, labelPaint)
            drawTextRight(canvas, PersianFormatters.formatPercent(wagePercent), col1X, yPos + 68f, valPaint)

            drawTextRight(canvas, "سود مصوب فروشگاه:", col2X, yPos + 54f, labelPaint)
            drawTextRight(canvas, PersianFormatters.formatPercent(profitPercent), col2X, yPos + 68f, valPaint)

            drawTextRight(canvas, "مالیات ارزش افزوده:", col3X, yPos + 54f, labelPaint)
            drawTextRight(canvas, PersianFormatters.formatPercent(taxPercent), col3X, yPos + 68f, valPaint)

            yPos += 90f

            // 3. Cost Breakdown Table
            boldPaint.color = Color.rgb(15, 23, 42)
            boldPaint.textSize = 12.5f
            drawTextRight(canvas, "ریز محاسبات و تفکیک اجزای فاکتور", rightMargin, yPos + 10f, boldPaint)
            yPos += 18f

            // Table Header Bar
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 28f, 6f, 6f, paint)

            paint.color = Color.rgb(203, 213, 225)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 28f, 6f, 6f, paint)
            paint.style = Paint.Style.FILL

            val thPaint = Paint().apply {
                isAntiAlias = true
                textSize = 10.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(51, 65, 85)
            }
            drawTextCenter(canvas, "ردیف", 545f, yPos + 18f, thPaint)
            drawTextRight(canvas, "عنوان آیتم", 515f, yPos + 18f, thPaint)
            drawTextRight(canvas, "فرمول و مبنای محاسبه", 345f, yPos + 18f, thPaint)
            drawTextLeft(canvas, "مبلغ (تومان)", 46f, yPos + 18f, thPaint)

            yPos += 28f

            val rows = listOf(
                Triple("قیمت طلای خام", "وزن طلا × قیمت هر گرم", PersianFormatters.formatCurrency(result.rawGoldValue)),
                Triple("اجرت ساخت", "قیمت طلا × ${PersianFormatters.formatPercent(wagePercent)}", PersianFormatters.formatCurrency(result.wageAmount)),
                Triple("سود فروشگاه", "(قیمت طلا + اجرت) × ${PersianFormatters.formatPercent(profitPercent)}", PersianFormatters.formatCurrency(result.profitAmount)),
                Triple("مالیات بر ارزش افزوده", "(سود + اجرت) × ${PersianFormatters.formatPercent(taxPercent)}", PersianFormatters.formatCurrency(result.taxAmount))
            )

            val rowTextPaint = Paint().apply {
                isAntiAlias = true
                textSize = 10.5f
                color = Color.rgb(30, 41, 59)
            }
            val rowAmountPaint = Paint().apply {
                isAntiAlias = true
                textSize = 11f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(15, 23, 42)
            }

            rows.forEachIndexed { index, (title, formula, amount) ->
                paint.color = if (index % 2 == 0) Color.WHITE else Color.rgb(248, 250, 252)
                canvas.drawRect(leftMargin, yPos, rightMargin, yPos + 32f, paint)

                paint.color = Color.rgb(226, 232, 240)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.8f
                canvas.drawLine(leftMargin, yPos + 32f, rightMargin, yPos + 32f, paint)
                paint.style = Paint.Style.FILL

                drawTextCenter(canvas, PersianFormatters.toPersianDigits((index + 1).toString()), 545f, yPos + 20f, rowTextPaint)
                drawTextRight(canvas, title, 515f, yPos + 20f, rowTextPaint)
                drawTextRight(canvas, formula, 345f, yPos + 20f, rowTextPaint)
                drawTextLeft(canvas, amount, 46f, yPos + 20f, rowAmountPaint)

                yPos += 32f
            }

            yPos += 18f

            // 4. Primary Result Card: پرداختی بابت خرید (قیمت تمام‌شده)
            paint.color = Color.rgb(240, 253, 244)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 58f, 10f, 10f, paint)

            paint.color = Color.rgb(16, 185, 129)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 58f, 10f, 10f, paint)

            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rightMargin - 5f, yPos, rightMargin, yPos + 58f, 3f, 3f, paint)

            val buyTitlePaint = Paint().apply {
                isAntiAlias = true
                textSize = 12f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(6, 95, 70)
            }
            val buySubPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = Color.rgb(4, 120, 87)
            }
            val buyAmountPaint = Paint().apply {
                isAntiAlias = true
                textSize = 16f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(4, 120, 87)
            }

            drawTextRight(canvas, "پرداختی بابت خرید (قیمت تمام‌شده):", 548f, yPos + 24f, buyTitlePaint)
            drawTextRight(canvas, "شامل بهای طلای خام + اجرت ساخت + سود فروشگاه + مالیات قانونی", 548f, yPos + 44f, buySubPaint)
            drawTextLeft(canvas, "${PersianFormatters.formatCurrency(result.finalSellPrice)} تومان", 48f, yPos + 35f, buyAmountPaint)

            yPos += 68f

            // 5. Secondary Result Card: دریافتی بابت فروش (ارزش خام طلا)
            paint.color = Color.rgb(255, 251, 235)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 58f, 10f, 10f, paint)

            paint.color = Color.rgb(245, 158, 11)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 58f, 10f, 10f, paint)

            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(rightMargin - 5f, yPos, rightMargin, yPos + 58f, 3f, 3f, paint)

            val sellTitlePaint = Paint().apply {
                isAntiAlias = true
                textSize = 12f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(146, 64, 14)
            }
            val sellSubPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = Color.rgb(180, 83, 9)
            }
            val sellAmountPaint = Paint().apply {
                isAntiAlias = true
                textSize = 16f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(180, 83, 9)
            }

            drawTextRight(canvas, "دریافتی بابت فروش (ارزش خام):", 548f, yPos + 24f, sellTitlePaint)
            drawTextRight(canvas, "مبلغ بازخرید طلا بر مبنای نرخ خام روز بدون محاسبه اجرت و سود", 548f, yPos + 44f, sellSubPaint)
            drawTextLeft(canvas, "${PersianFormatters.formatCurrency(result.finalBuyPrice)} تومان", 48f, yPos + 35f, sellAmountPaint)

            yPos += 68f

            // 6. Summary Comparison Note Box
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 34f, 8f, 8f, paint)
            paint.color = Color.rgb(226, 232, 240)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 34f, 8f, 8f, paint)
            paint.style = Paint.Style.FILL

            val diffLabelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(71, 85, 105)
            }
            val diffValuePaint = Paint().apply {
                isAntiAlias = true
                textSize = 11f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(15, 23, 42)
            }
            val diffAmount = result.finalSellPrice - result.finalBuyPrice
            drawTextRight(canvas, "اختلاف بهای خرید و فروش (مجموع اجرت، سود و مالیات):", 548f, yPos + 21f, diffLabelPaint)
            drawTextLeft(canvas, "${PersianFormatters.formatCurrency(diffAmount)} تومان", 48f, yPos + 21f, diffValuePaint)

            // 7. Footer & Verification Divider
            paint.color = Color.rgb(226, 232, 240)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            canvas.drawLine(leftMargin, 796f, rightMargin, 796f, paint)

            val footerPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = Color.rgb(100, 116, 139)
            }
            val footerText = if (hasCustomSeller && sellerProfile.storeName.isNotBlank()) {
                "این سند رسمی محاسباتی توسط «${sellerProfile.storeName}» و بر مبنای ضوابط اتحادیه طلا و جواهر صادر گردیده است."
            } else {
                "این سند رسمی محاسباتی توسط سامانه هوشمند زرنگر و مطابق ضوابط اتحادیه طلا و جواهر صادر گردیده است."
            }
            drawTextRight(canvas, footerText, rightMargin, 814f, footerPaint)
            drawTextLeft(canvas, "شناسه سند: ZF-${System.currentTimeMillis() % 1000000}", leftMargin, 814f, footerPaint)

            pdfDocument.finishPage(page)

            writePdfDocumentAtomically(context, pdfDocument, "Invoice_${AtomicExportFileWriter.uniqueExportToken()}.pdf", isCancelled = isCancelled)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            sellerLogoBitmap?.let { if (!it.isRecycled) it.recycle() }
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildSingleCalculationPdfFileAsync(
        context: Context,
        goldType: GoldType,
        pricePerGram: Long,
        weight: Double,
        carat: Int,
        wagePercent: Double,
        profitPercent: Double,
        taxPercent: Double,
        result: GoldCalculationResult,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildSingleCalculationPdfFile(context, goldType, pricePerGram, weight, carat, wagePercent, profitPercent, taxPercent, result, isCancelled)
    }

    fun generateAndSharePdf(
        context: Context,
        goldType: GoldType,
        pricePerGram: Long,
        weight: Double,
        carat: Int,
        wagePercent: Double,
        profitPercent: Double,
        taxPercent: Double,
        result: GoldCalculationResult
    ) {
        val file = buildSingleCalculationPdfFile(context, goldType, pricePerGram, weight, carat, wagePercent, profitPercent, taxPercent, result)
        if (file == null) {
            Toast.makeText(context, "خطا در ایجاد فایل PDF", Toast.LENGTH_LONG).show()
            return
        }
        sharePdfFile(context, file, "فاکتور محاسبه طلا")
    }

    /**
     * ایجاد فایل PDF مدرن و رسمی برای یک فاکتور تکی در کیف پول (قابل اجرا خارج از Main Thread)
     */
    fun buildSingleWalletInvoicePdfFile(
        context: Context,
        item: CalculationEntity,
        liveSellValue: Long,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val leftMargin = 32f
            val rightMargin = 563f

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            val paint = Paint().apply { isAntiAlias = true }
            val boldPaint = Paint().apply {
                isAntiAlias = true
                typeface = BOLD_TYPEFACE
            }
            val regularPaint = Paint().apply {
                isAntiAlias = true
                typeface = NORMAL_TYPEFACE
            }

            val isCoin = item.goldType.contains("سکه")
            val isParsian = item.goldType.contains("پارسیان")
            val unitStr = if (isCoin && !isParsian) "عدد" else "گرم"
            val countOrWeightLabel = if (isCoin && !isParsian) "تعداد" else "وزن"
            val dateStr = PersianFormatters.formatPersianDateTime(item.timestamp)

            val profitOrLoss = liveSellValue - item.finalSellPrice
            val isProfitPositive = profitOrLoss >= 0L
            val returnPercent = if (item.finalSellPrice > 0L) (profitOrLoss.toDouble() / item.finalSellPrice.toDouble()) * 100.0 else 0.0

            // 1. Executive Modern Header (Soft Light Modern Background with Gold Accent)
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 88f, paint)

            paint.color = Color.rgb(217, 119, 6)
            canvas.drawRect(0f, 88f, pageWidth.toFloat(), 91.5f, paint)

            // Right side: Branding & Title
            boldPaint.color = Color.rgb(180, 83, 9)
            boldPaint.textSize = 17f
            drawTextRight(canvas, "زرنگر", rightMargin, 38f, boldPaint)

            boldPaint.color = Color.rgb(15, 23, 42)
            boldPaint.textSize = 12f
            drawTextRight(canvas, "صورتحساب رسمی و سند خرید دارایی", rightMargin, 62f, boldPaint)

            // Left side: Invoice # & Date
            regularPaint.textSize = 10f
            regularPaint.color = Color.rgb(71, 85, 105)
            drawTextLeft(canvas, "شماره سند: #${item.id}", leftMargin, 38f, regularPaint)
            drawTextLeft(canvas, "تاریخ ثبت: $dateStr", leftMargin, 62f, regularPaint)

            var yPos = 108f

            // 2. Specifications Card
            paint.color = Color.rgb(248, 250, 252)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 74f, 10f, 10f, paint)

            paint.color = Color.rgb(226, 232, 240)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 74f, 10f, 10f, paint)
            paint.style = Paint.Style.FILL

            val col1X = 548f
            val col2X = 370f
            val col3X = 190f

            val labelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(100, 116, 139)
            }
            val valuePaint = Paint().apply {
                isAntiAlias = true
                textSize = 11.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(30, 41, 59)
            }

            // Row 1
            drawTextRight(canvas, "نوع دارایی:", col1X, yPos + 22f, labelPaint)
            drawTextRight(canvas, item.goldType, col1X, yPos + 38f, valuePaint)

            drawTextRight(canvas, "$countOrWeightLabel:", col2X, yPos + 22f, labelPaint)
            drawTextRight(canvas, "${PersianFormatters.formatWeight(item.weight)} $unitStr", col2X, yPos + 38f, valuePaint)

            if (!isCoin || isParsian) {
                drawTextRight(canvas, "مظنه خرید (هر گرم):", col3X, yPos + 22f, labelPaint)
                drawTextRight(canvas, "${PersianFormatters.formatCurrency(item.goldPricePerGram)} تومان", col3X, yPos + 38f, valuePaint)
            } else {
                drawTextRight(canvas, "قیمت خرید واحد:", col3X, yPos + 22f, labelPaint)
                drawTextRight(canvas, "${PersianFormatters.formatCurrency(item.goldPricePerGram)} تومان", col3X, yPos + 38f, valuePaint)
            }

            // Divider inside specs card
            paint.color = Color.rgb(241, 245, 249)
            paint.strokeWidth = 1f
            canvas.drawLine(leftMargin + 12f, yPos + 46f, rightMargin - 12f, yPos + 46f, paint)

            // Row 2
            val wageText = if (item.wageFixed > 0) {
                "${PersianFormatters.formatCurrency(item.wageFixed)} ت"
            } else {
                PersianFormatters.formatPercent(item.wagePercent)
            }
            drawTextRight(canvas, "اجرت ساخت:", col1X, yPos + 58f, labelPaint)
            drawTextRight(canvas, wageText, col1X, yPos + 70f, valuePaint)

            drawTextRight(canvas, "سود فروشگاه:", col2X, yPos + 58f, labelPaint)
            drawTextRight(canvas, PersianFormatters.formatPercent(item.profitPercent), col2X, yPos + 70f, valuePaint)

            drawTextRight(canvas, "مالیات فاکتور:", col3X, yPos + 58f, labelPaint)
            drawTextRight(canvas, PersianFormatters.formatPercent(item.taxPercent), col3X, yPos + 70f, valuePaint)

            yPos += 90f

            // 3. Cost Breakdown Table
            boldPaint.textSize = 12.5f
            boldPaint.color = Color.rgb(15, 23, 42)
            drawTextRight(canvas, "ریز محاسبات و اقلام هزینه‌ای فاکتور", rightMargin, yPos + 12f, boldPaint)

            yPos += 20f

            // Table Header (Slate 900)
            paint.color = Color.rgb(15, 23, 42)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 30f, 6f, 6f, paint)

            val thPaint = Paint().apply {
                isAntiAlias = true
                textSize = 10f
                typeface = BOLD_TYPEFACE
                color = Color.WHITE
            }
            drawTextCenter(canvas, "ردیف", 535f, yPos + 19f, thPaint)
            drawTextRight(canvas, "شرح قلم هزینه", 500f, yPos + 19f, thPaint)
            drawTextCenter(canvas, "درصد / نرخ", 280f, yPos + 19f, thPaint)
            drawTextLeft(canvas, "مبلغ (تومان)", leftMargin + 16f, yPos + 19f, thPaint)

            yPos += 30f

            val rows = mutableListOf(
                Triple(
                    if (isCoin && !isParsian) "ارزش خام معامله" else "ارزش طلای خام",
                    "-",
                    PersianFormatters.formatCurrency(item.rawGoldValue)
                )
            )
            if (item.wageAmount > 0) {
                val wageDesc = if (item.wageFixed > 0) {
                    "ثابت: ${PersianFormatters.formatCurrency(item.wageFixed)}"
                } else {
                    PersianFormatters.formatPercent(item.wagePercent)
                }
                rows.add(Triple("اجرت ساخت", wageDesc, PersianFormatters.formatCurrency(item.wageAmount)))
            }
            if (item.profitAmount > 0) {
                rows.add(Triple("سود فروشگاه", PersianFormatters.formatPercent(item.profitPercent), PersianFormatters.formatCurrency(item.profitAmount)))
            }
            if (item.taxAmount > 0) {
                rows.add(Triple("مالیات بر ارزش افزوده", PersianFormatters.formatPercent(item.taxPercent), PersianFormatters.formatCurrency(item.taxAmount)))
            }

            val tableRowTextPaint = Paint().apply {
                isAntiAlias = true
                textSize = 10.5f
                color = Color.rgb(30, 41, 59)
            }
            val tableAmountPaint = Paint().apply {
                isAntiAlias = true
                textSize = 11f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(15, 23, 42)
            }

            rows.forEachIndexed { index, (title, percent, amount) ->
                paint.color = if (index % 2 == 0) Color.WHITE else Color.rgb(248, 250, 252)
                canvas.drawRect(leftMargin, yPos, rightMargin, yPos + 32f, paint)

                paint.color = Color.rgb(226, 232, 240)
                paint.strokeWidth = 0.8f
                canvas.drawLine(leftMargin, yPos + 32f, rightMargin, yPos + 32f, paint)

                drawTextCenter(canvas, "${index + 1}", 535f, yPos + 20f, tableRowTextPaint)
                drawTextRight(canvas, title, 500f, yPos + 20f, tableRowTextPaint)
                drawTextCenter(canvas, percent, 280f, yPos + 20f, tableRowTextPaint)
                drawTextLeft(canvas, "$amount تومان", leftMargin + 16f, yPos + 20f, tableAmountPaint)

                yPos += 32f
            }

            yPos += 18f

            // 4. Summary Cards (پرداختی بابت خرید & دریافتی بابت فروش & سود/زیان)
            // Card 1: پرداختی بابت خرید
            paint.color = Color.rgb(240, 253, 244)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 48f, 10f, 10f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            paint.color = Color.rgb(34, 197, 94)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 48f, 10f, 10f, paint)
            paint.style = Paint.Style.FILL

            boldPaint.color = Color.rgb(22, 101, 52)
            boldPaint.textSize = 12f
            drawTextRight(canvas, "پرداختی بابت خرید (اصل بهای تمام‌شده):", rightMargin - 16f, yPos + 29f, boldPaint)
            boldPaint.textSize = 14.5f
            drawTextLeft(canvas, "${PersianFormatters.formatCurrency(item.finalSellPrice)} تومان", leftMargin + 16f, yPos + 29f, boldPaint)

            yPos += 58f

            // Card 2: دریافتی بابت فروش (ارزش روز دارایی)
            paint.color = Color.rgb(254, 252, 232)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 48f, 10f, 10f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            paint.color = Color.rgb(234, 179, 8)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 48f, 10f, 10f, paint)
            paint.style = Paint.Style.FILL

            boldPaint.color = Color.rgb(161, 98, 7)
            boldPaint.textSize = 12f
            drawTextRight(canvas, "دریافتی بابت فروش (ارزش به نرخ روز بازار):", rightMargin - 16f, yPos + 29f, boldPaint)
            boldPaint.textSize = 14.5f
            drawTextLeft(canvas, "${PersianFormatters.formatCurrency(liveSellValue)} تومان", leftMargin + 16f, yPos + 29f, boldPaint)

            yPos += 58f

            // Card 3: سود / زیان معامله به نرخ روز
            val profitBg = if (isProfitPositive) Color.rgb(240, 253, 244) else Color.rgb(254, 242, 242)
            val profitBorder = if (isProfitPositive) Color.rgb(34, 197, 94) else Color.rgb(239, 68, 68)
            val profitColor = if (isProfitPositive) Color.rgb(22, 101, 52) else Color.rgb(185, 28, 28)

            paint.color = profitBg
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 48f, 10f, 10f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            paint.color = profitBorder
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 48f, 10f, 10f, paint)
            paint.style = Paint.Style.FILL

            boldPaint.color = profitColor
            boldPaint.textSize = 12f
            val pText = if (isProfitPositive) "سود کل معامله به نرخ روز:" else "زیان کل معامله به نرخ روز:"
            drawTextRight(canvas, pText, rightMargin - 16f, yPos + 29f, boldPaint)

            val sign = if (isProfitPositive) "+" else ""
            boldPaint.textSize = 13.5f
            drawTextLeft(canvas, "$sign${PersianFormatters.formatCurrency(profitOrLoss)} تومان (${PersianFormatters.formatPercent(returnPercent)})", leftMargin + 16f, yPos + 29f, boldPaint)

            // Footer
            paint.color = Color.rgb(226, 232, 240)
            paint.strokeWidth = 1f
            canvas.drawLine(leftMargin, 805f, rightMargin, 805f, paint)

            val footerPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(148, 163, 184)
            }
            drawTextRight(canvas, "این سند الکترونیکی رسمی از طریق سامانه مدیریت دارایی زرافزار صادر گردیده است.", rightMargin, 822f, footerPaint)
            drawTextLeft(canvas, "صفحه ۱ از ۱", leftMargin, 822f, footerPaint)

            pdfDocument.finishPage(page)

            writePdfDocumentAtomically(context, pdfDocument, "Invoice_${item.id}_${AtomicExportFileWriter.uniqueExportToken()}.pdf", isCancelled = isCancelled)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildSingleWalletInvoicePdfFileAsync(
        context: Context,
        item: CalculationEntity,
        liveSellValue: Long,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildSingleWalletInvoicePdfFile(context, item, liveSellValue, isCancelled)
    }

    fun generateAndShareSingleInvoicePdf(
        context: Context,
        item: CalculationEntity,
        liveSellValue: Long
    ) {
        val file = buildSingleWalletInvoicePdfFile(context, item, liveSellValue)
        if (file == null) {
            Toast.makeText(context, "خطا در ایجاد فایل PDF", Toast.LENGTH_LONG).show()
            return
        }
        sharePdfFile(context, file, "فاکتور ${item.goldType}")
    }

    /**
     * ایجاد فایل PDF مدرن و جامع برای همه فاکتورها و دارایی‌های کیف پول (قابل اجرا خارج از Main Thread)
     */
    fun buildAllInvoicesPdfFile(
        context: Context,
        historyList: List<CalculationEntity>,
        marketItems: List<MarketItem>,
        live18kPrice: Long,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (historyList.isEmpty() || isCancelled()) return null
        val pdfDocument = PdfDocument()
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val leftMargin = 28f
            val rightMargin = 567f

            val goldGrams = historyList.filter { !it.goldType.contains("سکه") || it.goldType.contains("پارسیان") }.sumOf { it.weight }
            val coinsCount = historyList.filter { it.goldType.contains("سکه") && !it.goldType.contains("پارسیان") }.sumOf { it.weight }
            val totalPurchaseCost = historyList.sumOf { it.finalSellPrice }
            val totalLiveSellValue = historyList.sumOf { calculateItemLiveSellValue(it, marketItems, live18kPrice) }
            val totalProfitOrLoss = totalLiveSellValue - totalPurchaseCost
            val isProfitPositive = totalProfitOrLoss >= 0L
            val totalReturnPercent = if (totalPurchaseCost > 0L) (totalProfitOrLoss.toDouble() / totalPurchaseCost.toDouble()) * 100.0 else 0.0

            val portfolioBreakdown = buildString {
                if (goldGrams > 0) append("${PersianFormatters.formatWeight(goldGrams)} گرم طلا")
                if (coinsCount > 0) {
                    if (isNotEmpty()) append(" + ")
                    append("${PersianFormatters.formatWeight(coinsCount)} عدد سکه")
                }
            }

            val itemsPerPage = 9
            val pageCount = ((historyList.size - 1) / itemsPerPage) + 1

            val paint = Paint().apply { isAntiAlias = true }
            val boldPaint = Paint().apply {
                isAntiAlias = true
                typeface = BOLD_TYPEFACE
            }
            val regularPaint = Paint().apply {
                isAntiAlias = true
                typeface = NORMAL_TYPEFACE
            }

            for (pageIndex in 0 until pageCount) {
                if (isCancelled()) return null
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                // 1. Executive Modern Header (Soft Light Modern Background with Gold Accent)
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(241, 245, 249)
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 88f, paint)

                paint.color = Color.rgb(217, 119, 6)
                canvas.drawRect(0f, 88f, pageWidth.toFloat(), 91.5f, paint)

                // Right side: Branding & Subtitle
                boldPaint.color = Color.rgb(180, 83, 9)
                boldPaint.textSize = 17f
                drawTextRight(canvas, "زرافزار", rightMargin, 38f, boldPaint)

                boldPaint.color = Color.rgb(15, 23, 42)
                boldPaint.textSize = 12f
                drawTextRight(canvas, "گزارش جامع سبد دارایی و صورتحساب فاکتورها", rightMargin, 62f, boldPaint)

                val dateStr = PersianFormatters.formatPersianDateTime(System.currentTimeMillis())
                regularPaint.textSize = 10f
                regularPaint.color = Color.rgb(71, 85, 105)
                drawTextLeft(canvas, "تاریخ گزارش: $dateStr", leftMargin, 38f, regularPaint)
                drawTextLeft(canvas, "صفحه ${pageIndex + 1} از $pageCount", leftMargin, 62f, regularPaint)

                var yPos = 106f

                // Portfolio Summary (only on first page)
                if (pageIndex == 0) {
                    paint.color = Color.rgb(248, 250, 252)
                    paint.style = Paint.Style.FILL
                    canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 92f, 10f, 10f, paint)

                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1f
                    paint.color = Color.rgb(226, 232, 240)
                    canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 92f, 10f, 10f, paint)
                    paint.style = Paint.Style.FILL

                    val labelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = 9.5f
                        color = Color.rgb(100, 116, 139)
                    }

                    // Row 1
                    drawTextRight(canvas, "تعداد کل فاکتورها:", rightMargin - 16f, yPos + 22f, labelPaint)
                    boldPaint.textSize = 11.5f
                    boldPaint.color = Color.rgb(30, 41, 59)
                    drawTextRight(canvas, "${PersianFormatters.formatCurrency(historyList.size.toDouble())} فاکتور", rightMargin - 16f, yPos + 38f, boldPaint)

                    drawTextRight(canvas, "ترکیب فیزیکی دارایی‌ها:", 340f, yPos + 22f, labelPaint)
                    drawTextRight(canvas, portfolioBreakdown.ifEmpty { "ثبت نشده" }, 340f, yPos + 38f, boldPaint)

                    // Line
                    paint.color = Color.rgb(241, 245, 249)
                    paint.strokeWidth = 1f
                    canvas.drawLine(leftMargin + 10f, yPos + 48f, rightMargin - 10f, yPos + 48f, paint)

                    // Row 2: Totals
                    boldPaint.color = Color.rgb(15, 23, 42)
                    boldPaint.textSize = 10.5f
                    drawTextRight(canvas, "مجموع پرداختی خرید: ${PersianFormatters.formatCurrency(totalPurchaseCost)} تومان", rightMargin - 16f, yPos + 66f, boldPaint)
                    drawTextLeft(canvas, "مجموع دریافتی فروش: ${PersianFormatters.formatCurrency(totalLiveSellValue)} تومان", leftMargin + 16f, yPos + 66f, boldPaint)

                    // Profit / Loss Banner inside Summary
                    val pColor = if (isProfitPositive) Color.rgb(22, 101, 52) else Color.rgb(185, 28, 28)
                    boldPaint.color = pColor
                    val sign = if (isProfitPositive) "+" else ""
                    val pText = if (isProfitPositive) "سود کل سبد سرمایه‌گذاری:" else "زیان کل سبد سرمایه‌گذاری:"
                    drawTextRight(canvas, "$pText $sign${PersianFormatters.formatCurrency(totalProfitOrLoss)} تومان (${PersianFormatters.formatPercent(totalReturnPercent)})", rightMargin - 16f, yPos + 84f, boldPaint)

                    yPos += 106f
                }

                // Invoices Table Header
                paint.color = Color.rgb(15, 23, 42)
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 30f, 6f, 6f, paint)

                val thPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 10f
                    typeface = BOLD_TYPEFACE
                    color = Color.WHITE
                }

                drawTextCenter(canvas, "ردیف", 545f, yPos + 19f, thPaint)
                drawTextRight(canvas, "نوع دارایی", 515f, yPos + 19f, thPaint)
                drawTextCenter(canvas, "وزن / تعداد", 380f, yPos + 19f, thPaint)
                drawTextCenter(canvas, "پرداختی خرید (تومان)", 265f, yPos + 19f, thPaint)
                drawTextCenter(canvas, "دریافتی فروش (تومان)", 150f, yPos + 19f, thPaint)
                drawTextLeft(canvas, "سود / زیان", leftMargin + 14f, yPos + 19f, thPaint)

                yPos += 30f

                val startIndex = pageIndex * itemsPerPage
                val endIndex = minOf(startIndex + itemsPerPage, historyList.size)
                val pageItems = historyList.subList(startIndex, endIndex)

                pageItems.forEachIndexed { i, item ->
                    val globalIndex = startIndex + i
                    val isCoin = item.goldType.contains("سکه")
                    val isParsian = item.goldType.contains("پارسیان")
                    val unit = if (isCoin && !isParsian) "عدد" else "گرم"
                    val liveVal = calculateItemLiveSellValue(item, marketItems, live18kPrice)
                    val diff = liveVal - item.finalSellPrice
                    val itemProfitPos = diff >= 0

                    paint.color = if (i % 2 == 0) Color.WHITE else Color.rgb(248, 250, 252)
                    canvas.drawRect(leftMargin, yPos, rightMargin, yPos + 36f, paint)

                    paint.color = Color.rgb(226, 232, 240)
                    paint.strokeWidth = 0.8f
                    canvas.drawLine(leftMargin, yPos + 36f, rightMargin, yPos + 36f, paint)

                    regularPaint.color = Color.rgb(30, 41, 59)
                    regularPaint.textSize = 10f

                    drawTextCenter(canvas, "${globalIndex + 1}", 545f, yPos + 22f, regularPaint)
                    drawTextRight(canvas, item.goldType.take(16), 515f, yPos + 22f, regularPaint)
                    drawTextCenter(canvas, "${PersianFormatters.formatWeight(item.weight)} $unit", 380f, yPos + 22f, regularPaint)
                    drawTextCenter(canvas, PersianFormatters.formatCurrency(item.finalSellPrice), 265f, yPos + 22f, regularPaint)
                    drawTextCenter(canvas, PersianFormatters.formatCurrency(liveVal), 150f, yPos + 22f, regularPaint)

                    regularPaint.color = if (itemProfitPos) Color.rgb(22, 101, 52) else Color.rgb(185, 28, 28)
                    val signStr = if (itemProfitPos) "+" else ""
                    drawTextLeft(canvas, "$signStr${PersianFormatters.formatCurrency(diff)}", leftMargin + 14f, yPos + 22f, regularPaint)

                    yPos += 36f
                }

                // Page Footer
                paint.color = Color.rgb(226, 232, 240)
                paint.strokeWidth = 1f
                canvas.drawLine(leftMargin, 805f, rightMargin, 805f, paint)

                val footerPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 9.5f
                    color = Color.rgb(148, 163, 184)
                }
                drawTextRight(canvas, "سامانه هوشمند مدیریت دارایی و محاسبات طلا (زرافزار)", rightMargin, 822f, footerPaint)
                drawTextLeft(canvas, "صفحه ${pageIndex + 1} از $pageCount", leftMargin, 822f, footerPaint)

                pdfDocument.finishPage(page)
            }

            writePdfDocumentAtomically(context, pdfDocument, "All_Gold_Invoices_${AtomicExportFileWriter.uniqueExportToken()}.pdf", isCancelled = isCancelled)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildAllInvoicesPdfFileAsync(
        context: Context,
        historyList: List<CalculationEntity>,
        marketItems: List<MarketItem>,
        live18kPrice: Long,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildAllInvoicesPdfFile(context, historyList, marketItems, live18kPrice, isCancelled)
    }

    fun generateAndShareAllInvoicesPdf(
        context: Context,
        historyList: List<CalculationEntity>,
        marketItems: List<MarketItem>,
        live18kPrice: Long
    ) {
        if (historyList.isEmpty()) {
            Toast.makeText(context, "هیچ فاکتوری برای ارسال وجود ندارد", Toast.LENGTH_SHORT).show()
            return
        }
        val file = buildAllInvoicesPdfFile(context, historyList, marketItems, live18kPrice)
        if (file == null) {
            Toast.makeText(context, "خطا در ایجاد گزارش PDF", Toast.LENGTH_LONG).show()
            return
        }
        sharePdfFile(context, file, "گزارش جامع فاکتورهای طلا")
    }

    /**
     * تولید و اشتراک‌گذاری PDF کامل خبر شامل:
     * - متن و ترجمه فارسی
     * - تحلیل تخصصی هوش مصنوعی
     * - متن اصلی و انگلیسی خبر
     */
    fun buildNewsPdfFile(
        context: Context,
        item: NewsItem,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 36f
            val contentWidth = (pageWidth - (margin * 2)).toInt()

            val titlePaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 15f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(15, 23, 42)
            }

            val sectionHeaderPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 12.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(30, 41, 59)
            }

            val bodyPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 11.5f
                typeface = NORMAL_TYPEFACE
                color = Color.rgb(30, 41, 59)
            }

            val aiAnalysisPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 11.5f
                typeface = NORMAL_TYPEFACE
                color = Color.rgb(120, 53, 15) // Deep Amber/Brown
            }

            val englishPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 10.5f
                typeface = NORMAL_TYPEFACE
                color = Color.rgb(51, 65, 85)
            }

            val metaPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 10f
                typeface = NORMAL_TYPEFACE
                color = Color.rgb(100, 116, 139)
            }

            val bgPaint = Paint().apply { isAntiAlias = true }

            var pageNumber = 1
            var currentPage: PdfDocument.Page? = null
            var canvas: android.graphics.Canvas? = null
            var yPos = margin

            fun startNewPage() {
                currentPage?.let { prevPage ->
                    // Draw Footer on previous page
                    val fPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = 9.5f
                        color = Color.rgb(148, 163, 184)
                    }
                    prevPage.canvas.drawText("صفحه ${PersianFormatters.toPersianDigits(pageNumber.toString())} | گزارش تحلیلی هوشمند زرافزار", margin, 815f, fPaint)
                    pdfDocument.finishPage(prevPage)
                }

                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                val newPage = pdfDocument.startPage(pageInfo)
                currentPage = newPage
                canvas = newPage.canvas

                // Draw Page Header Banner
                if (pageNumber == 1) {
                    // Main Cover Header
                    bgPaint.color = Color.rgb(241, 245, 249) // Soft light modern background
                    newPage.canvas.drawRect(0f, 0f, pageWidth.toFloat(), 85f, bgPaint)

                    // Gold accent bottom stripe
                    bgPaint.color = Color.rgb(217, 119, 6) // Gold
                    newPage.canvas.drawRect(0f, 85f, pageWidth.toFloat(), 88f, bgPaint)

                    val headerTitlePaint = Paint().apply {
                        isAntiAlias = true
                        textSize = 15f
                        typeface = BOLD_TYPEFACE
                        color = Color.rgb(180, 83, 9) // Deep Royal Gold
                    }
                    newPage.canvas.drawText("سامانه هوشمند تحلیل خبر و بازار طلا و ارز", margin, 42f, headerTitlePaint)

                    val headerSubPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = 10f
                        typeface = NORMAL_TYPEFACE
                        color = Color.rgb(71, 85, 105)
                    }
                    val dateStr = PersianFormatters.formatNewsDateShamsi(item.timestamp, item.date)
                    newPage.canvas.drawText("تاریخ: $dateStr  |  دسته‌بندی: ${item.categoryTitle}  |  منبع: ${item.sourceFormatted}", margin, 68f, headerSubPaint)

                    yPos = 105f
                } else {
                    // Compact header on following pages
                    bgPaint.color = Color.rgb(241, 245, 249)
                    newPage.canvas.drawRect(0f, 0f, pageWidth.toFloat(), 35f, bgPaint)
                    bgPaint.color = Color.rgb(217, 119, 6)
                    newPage.canvas.drawRect(0f, 35f, pageWidth.toFloat(), 37f, bgPaint)

                    val compactHeaderPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = 10.5f
                        typeface = BOLD_TYPEFACE
                        color = Color.rgb(180, 83, 9)
                    }
                    newPage.canvas.drawText("گزارش خبر و تحلیل هوش مصنوعی (ادامه)", margin, 24f, compactHeaderPaint)
                    yPos = 55f
                }
                pageNumber++
            }

            fun ensureVerticalSpace(neededHeight: Float) {
                if (currentPage == null || yPos + neededHeight > 785f) {
                    startNewPage()
                }
            }

            // Start first page
            startNewPage()

            // --- 1. News Title Card ---
            val titleLayout = createStaticLayout(item.title, titlePaint, contentWidth - 24)
            val titleCardHeight = titleLayout.height + 36f
            ensureVerticalSpace(titleCardHeight + 10f)

            // Card Background
            bgPaint.color = Color.rgb(241, 245, 249) // Slate 100
            canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + titleCardHeight, 10f, 10f, bgPaint)

            // Left Gold Accent Bar
            bgPaint.color = Color.rgb(217, 119, 6)
            canvas?.drawRoundRect(margin, yPos, margin + 5f, yPos + titleCardHeight, 4f, 4f, bgPaint)

            // Draw Title
            canvas?.save()
            canvas?.translate(margin + 16f, yPos + 12f)
            titleLayout.draw(canvas)
            canvas?.restore()

            yPos += titleCardHeight + 16f

            // --- 2. Persian Text / Translation Section ---
            val persianContent = if (item.aiTranslation.isNotBlank()) item.aiTranslation else item.content
            if (persianContent.isNotBlank()) {
                val persianLayout = createStaticLayout(persianContent, bodyPaint, contentWidth - 24)
                val persianBoxHeight = persianLayout.height + 40f

                ensureVerticalSpace(persianBoxHeight + 35f)

                // Section Header Bar
                bgPaint.color = Color.rgb(238, 242, 255) // Indigo Light / Soft Blue
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + 26f, 6f, 6f, bgPaint)
                canvas?.drawText("🇮🇷 متن و ترجمه فارسی خبر:", margin + 12f, yPos + 18f, sectionHeaderPaint)
                yPos += 32f

                // Content Card
                bgPaint.color = Color.rgb(255, 255, 255)
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + persianBoxHeight, 8f, 8f, bgPaint)

                // Border
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1f
                bgPaint.color = Color.rgb(226, 232, 240)
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + persianBoxHeight, 8f, 8f, bgPaint)
                bgPaint.style = Paint.Style.FILL

                // Draw Text
                canvas?.save()
                canvas?.translate(margin + 12f, yPos + 16f)
                persianLayout.draw(canvas)
                canvas?.restore()

                yPos += persianBoxHeight + 16f
            }

            // --- 3. AI Market Analysis Section ---
            if (item.aiAnalysis.isNotBlank()) {
                val aiLayout = createStaticLayout(item.aiAnalysis, aiAnalysisPaint, contentWidth - 24)
                val aiBoxHeight = aiLayout.height + 42f

                ensureVerticalSpace(aiBoxHeight + 35f)

                // Section Header Bar
                bgPaint.color = Color.rgb(254, 243, 199) // Amber 100
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + 26f, 6f, 6f, bgPaint)
                sectionHeaderPaint.color = Color.rgb(180, 83, 9)
                canvas?.drawText("🤖 تحلیل هوشمند و بررسی اثرات بر بازار طلا و ارز:", margin + 12f, yPos + 18f, sectionHeaderPaint)
                sectionHeaderPaint.color = Color.rgb(30, 41, 59)
                yPos += 32f

                // Amber Card Container
                bgPaint.color = Color.rgb(255, 251, 235) // Amber 50
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + aiBoxHeight, 8f, 8f, bgPaint)

                // Amber Border
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1.2f
                bgPaint.color = Color.rgb(245, 158, 11) // Amber 500
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + aiBoxHeight, 8f, 8f, bgPaint)
                bgPaint.style = Paint.Style.FILL

                // Draw AI Analysis
                canvas?.save()
                canvas?.translate(margin + 12f, yPos + 16f)
                aiLayout.draw(canvas)
                canvas?.restore()

                yPos += aiBoxHeight + 16f
            }

            // --- 4. Original English Content Section ---
            val hasEnglish = item.content.isNotBlank() && (item.aiTranslation.isNotBlank() || item.content != persianContent)
            if (hasEnglish) {
                val englishLayout = createStaticLayout(item.content, englishPaint, contentWidth - 24, Layout.Alignment.ALIGN_NORMAL)
                val englishBoxHeight = englishLayout.height + 36f

                ensureVerticalSpace(englishBoxHeight + 35f)

                // Section Header Bar
                bgPaint.color = Color.rgb(241, 245, 249)
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + 26f, 6f, 6f, bgPaint)
                canvas?.drawText("🌐 Original Source Text (English):", margin + 12f, yPos + 18f, sectionHeaderPaint)
                yPos += 32f

                // English Card Container
                bgPaint.color = Color.rgb(248, 250, 252)
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + englishBoxHeight, 8f, 8f, bgPaint)

                // Border
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 1f
                bgPaint.color = Color.rgb(226, 232, 240)
                canvas?.drawRoundRect(margin, yPos, margin + contentWidth, yPos + englishBoxHeight, 8f, 8f, bgPaint)
                bgPaint.style = Paint.Style.FILL

                // Draw English Text
                canvas?.save()
                canvas?.translate(margin + 12f, yPos + 14f)
                englishLayout.draw(canvas)
                canvas?.restore()

                yPos += englishBoxHeight + 16f
            }

            // --- 5. Source URL & App Verification Note ---
            if (item.url.isNotBlank()) {
                val urlLayout = createStaticLayout("🔗 منبع اصلی خبر: ${item.url}", metaPaint, contentWidth)
                ensureVerticalSpace(urlLayout.height + 25f)
                canvas?.save()
                canvas?.translate(margin, yPos)
                urlLayout.draw(canvas)
                canvas?.restore()
                yPos += urlLayout.height + 10f
            }

            // Finalize last page
            currentPage?.let { lastPage ->
                val fPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 9.5f
                    color = Color.rgb(148, 163, 184)
                }
                lastPage.canvas.drawText("صفحه ${PersianFormatters.toPersianDigits((pageNumber - 1).toString())} | گزارش تحلیلی هوشمند زرافزار", margin, 815f, fPaint)
                pdfDocument.finishPage(lastPage)
            }

            if (isCancelled()) return null
            val sanitizedTitle = item.title.filter { it.isLetterOrDigit() }.take(25)
            val fileName = "News_${sanitizedTitle.ifEmpty { "Report" }}_${AtomicExportFileWriter.uniqueExportToken()}.pdf"
            writePdfDocumentAtomically(context, pdfDocument, fileName, isCancelled = isCancelled)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildNewsPdfFileAsync(
        context: Context,
        item: NewsItem,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildNewsPdfFile(context, item, isCancelled)
    }

    fun shareNewsPdfFile(
        context: Context,
        item: NewsItem,
        pdfFile: File
    ) {
        val shareSubject = "تحلیل و متن خبر: ${item.title.take(45)}"
        val shareText = "📄 فایل PDF متن فارسی، انگلیسی و تحلیل هوش مصنوعی خبر:\n«${item.title}»\n\n🔗 منبع: ${if (item.url.isNotBlank()) item.url else item.sourceFormatted}"
        sharePdfFile(context, pdfFile, shareSubject, shareText)
    }

    fun generateAndShareNewsPdf(
        context: Context,
        item: NewsItem
    ) {
        val pdfFile = buildNewsPdfFile(context, item)
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در ایجاد PDF خبر", Toast.LENGTH_LONG).show()
            return
        }
        shareNewsPdfFile(context, item, pdfFile)
    }

    /**
     * ایجاد و اشتراک‌گذاری گزارش PDF رسمی و تحلیلی برای نمودار نوسانات قیمت
     */
    fun buildChartPdfFile(
        context: Context,
        itemName: String,
        currency: String,
        dateLabel: String,
        chartPoints: List<Float>,
        currentOrClosePrice: Double,
        highPrice: Double,
        lowPrice: Double,
        openPrice: Double? = null,
        changePercent: Double? = null,
        pointTimestamps: List<Long> = emptyList(),
        markedPrice: Double? = null,
        markedTime: String? = null,
        isHistorical: Boolean = true,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val leftMargin = 32f
            val rightMargin = 563f

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            val paint = Paint().apply { isAntiAlias = true }
            val boldPaint = Paint().apply {
                isAntiAlias = true
                typeface = BOLD_TYPEFACE
            }

            // 1. Executive Modern Header (Soft Light Modern Background with Gold Accent)
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 86f, paint)

            paint.color = Color.rgb(217, 119, 6)
            canvas.drawRect(0f, 86f, pageWidth.toFloat(), 89.5f, paint)

            // Right side: Branding & Subtitle
            boldPaint.color = Color.rgb(180, 83, 9)
            boldPaint.textSize = 17f
            drawTextRight(canvas, "زرافزار", rightMargin, 38f, boldPaint)

            boldPaint.color = Color.rgb(15, 23, 42)
            boldPaint.textSize = 11.5f
            drawTextRight(canvas, "گزارش رسمی نوسانات قیمت و تحلیل تکنیکال", rightMargin, 62f, boldPaint)

            // Left side: Meta badges
            val metaHeaderPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(71, 85, 105)
            }
            val nowStr = PersianFormatters.formatPersianDateTime(System.currentTimeMillis())
            drawTextLeft(canvas, "زمان صدور: $nowStr", leftMargin, 38f, metaHeaderPaint)
            drawTextLeft(canvas, "نماد: $itemName ($currency)", leftMargin, 62f, metaHeaderPaint)

            var yPos = 104f

            val safeLow = if (lowPrice > 0) lowPrice else 1.0
            val safeHigh = if (highPrice >= safeLow) highPrice else safeLow * 1.02

            // 2. Summary KPI Box
            paint.color = Color.rgb(248, 250, 252)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 64f, 10f, 10f, paint)

            paint.color = Color.rgb(226, 232, 240)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 64f, 10f, 10f, paint)
            paint.style = Paint.Style.FILL

            val labelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(100, 116, 139)
            }
            val valDarkPaint = Paint().apply {
                isAntiAlias = true
                textSize = 11.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(15, 23, 42)
            }
            val valGreenPaint = Paint().apply {
                isAntiAlias = true
                textSize = 11.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(16, 185, 129)
            }
            val valRedPaint = Paint().apply {
                isAntiAlias = true
                textSize = 11.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(239, 68, 68)
            }

            val col1X = 548f
            val col2X = 405f
            val col3X = 265f
            val col4X = 135f

            drawTextRight(canvas, "تاریخ / دوره استعلام:", col1X, yPos + 22f, labelPaint)
            drawTextRight(canvas, PersianFormatters.toPersianDigits(dateLabel), col1X, yPos + 44f, valDarkPaint)

            drawTextRight(canvas, "نرخ پایانی دوره:", col2X, yPos + 22f, labelPaint)
            drawTextRight(canvas, "${PersianFormatters.formatCurrency(currentOrClosePrice)} $currency", col2X, yPos + 44f, valDarkPaint)

            drawTextRight(canvas, "بالاترین نرخ (سقف):", col3X, yPos + 22f, labelPaint)
            drawTextRight(canvas, "${PersianFormatters.formatCurrency(safeHigh)} $currency", col3X, yPos + 44f, valGreenPaint)

            drawTextRight(canvas, "پایین‌ترین نرخ (کف):", col4X, yPos + 22f, labelPaint)
            drawTextRight(canvas, "${PersianFormatters.formatCurrency(safeLow)} $currency", col4X, yPos + 44f, valRedPaint)

            yPos += 74f

            // Optional: Marked Price Highlight Banner
            if (markedPrice != null && markedPrice > 0) {
                paint.color = Color.rgb(236, 254, 255)
                canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 28f, 8f, 8f, paint)

                paint.color = Color.rgb(6, 182, 212)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 28f, 8f, 8f, paint)
                paint.style = Paint.Style.FILL

                val cyanPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 10f
                    typeface = BOLD_TYPEFACE
                    color = Color.rgb(14, 116, 144)
                }
                drawTextRight(canvas, "نقطه مارک‌شده روی نمودار: ${PersianFormatters.formatCurrency(markedPrice)} $currency", rightMargin - 12f, yPos + 18f, cyanPaint)
                markedTime?.let {
                    drawTextLeft(canvas, "زمان مارک: ${PersianFormatters.toPersianDigits(it)}", leftMargin + 12f, yPos + 18f, cyanPaint)
                }
                yPos += 36f
            }

            // 3. Technical Chart Title & Box
            boldPaint.color = Color.rgb(15, 23, 42)
            boldPaint.textSize = 12f
            drawTextRight(canvas, "منحنی تکنیکال نوسانات قیمت ($dateLabel)", rightMargin, yPos + 12f, boldPaint)
            yPos += 20f

            val chartTop = yPos
            val chartHeight = 220f
            val chartBottom = chartTop + chartHeight
            val chartLeft = leftMargin
            val chartRight = rightMargin

            // Modern Soft Executive background
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(248, 250, 252)
            canvas.drawRoundRect(chartLeft, chartTop, chartRight, chartBottom, 12f, 12f, paint)

            paint.style = Paint.Style.STROKE
            paint.color = Color.rgb(203, 213, 225)
            paint.strokeWidth = 1f
            canvas.drawRoundRect(chartLeft, chartTop, chartRight, chartBottom, 12f, 12f, paint)

            // Inner Chart Area (leaving space for Y labels on left and padding)
            val innerTop = chartTop + 24f
            val innerBottom = chartBottom - 28f
            val innerLeft = chartLeft + 72f
            val innerRight = chartRight - 16f
            val innerWidth = (innerRight - innerLeft).coerceAtLeast(10f)
            val innerHeight = (innerBottom - innerTop).coerceAtLeast(10f)

            // Grid lines and Y-axis labels
            val gridPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 0.6f
                color = Color.rgb(226, 232, 240)
                pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
            }
            val yLabelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = Color.rgb(100, 116, 139)
            }

            for (step in 0..4) {
                val fraction = step / 4f
                val gy = innerBottom - fraction * innerHeight
                canvas.drawLine(innerLeft, gy, innerRight, gy, gridPaint)
                val priceAtGrid = safeLow + fraction * (safeHigh - safeLow)
                drawTextLeft(canvas, PersianFormatters.formatCurrency(priceAtGrid), chartLeft + 8f, gy + 3f, yLabelPaint)
            }

            // Curve Rendering
            val effectivePoints = if (chartPoints.size >= 2) chartPoints else listOf(safeLow.toFloat(), safeHigh.toFloat())
            val minVal = effectivePoints.minOrNull() ?: safeLow.toFloat()
            val maxVal = effectivePoints.maxOrNull() ?: safeHigh.toFloat()
            val valRange = if (maxVal - minVal == 0f) 1f else maxVal - minVal

            val path = Path()
            val fillPath = Path()

            val p0x = innerLeft
            val p0y = innerBottom - ((effectivePoints[0] - minVal) / valRange) * innerHeight
            path.moveTo(p0x, p0y)
            fillPath.moveTo(p0x, innerBottom)
            fillPath.lineTo(p0x, p0y)

            for (i in 1 until effectivePoints.size) {
                val px = innerLeft + (i.toFloat() / (effectivePoints.size - 1)) * innerWidth
                val py = innerBottom - ((effectivePoints[i] - minVal) / valRange) * innerHeight
                val prevX = innerLeft + ((i - 1).toFloat() / (effectivePoints.size - 1)) * innerWidth
                val prevY = innerBottom - ((effectivePoints[i - 1] - minVal) / valRange) * innerHeight
                val cX = (prevX + px) / 2f
                path.cubicTo(cX, prevY, cX, py, px, py)
                fillPath.cubicTo(cX, prevY, cX, py, px, py)
            }

            fillPath.lineTo(innerRight, innerBottom)
            fillPath.close()

            // Fill area with emerald gradient
            val fillPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.FILL
                shader = LinearGradient(
                    0f, innerTop, 0f, innerBottom,
                    Color.argb(40, 16, 185, 129),
                    Color.argb(0, 16, 185, 129),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawPath(fillPath, fillPaint)

            // Stroke line
            val strokePaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 2.4f
                color = Color.rgb(16, 185, 129)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, strokePaint)

            // Min and Max circle markers
            val maxIdx = effectivePoints.indexOf(maxVal).coerceAtLeast(0)
            val minIdx = effectivePoints.indexOf(minVal).coerceAtLeast(0)

            val maxPx = innerLeft + (maxIdx.toFloat() / (effectivePoints.size - 1)) * innerWidth
            val maxPy = innerBottom - ((effectivePoints[maxIdx] - minVal) / valRange) * innerHeight
            val minPx = innerLeft + (minIdx.toFloat() / (effectivePoints.size - 1)) * innerWidth
            val minPy = innerBottom - ((effectivePoints[minIdx] - minVal) / valRange) * innerHeight

            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(16, 185, 129)
            canvas.drawCircle(maxPx, maxPy, 4.5f, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(maxPx, maxPy, 2f, paint)

            paint.color = Color.rgb(239, 68, 68)
            canvas.drawCircle(minPx, minPy, 4.5f, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(minPx, minPy, 2f, paint)

            // Marked Price marker line and point (if provided)
            if (markedPrice != null && markedPrice > 0) {
                val fraction = ((markedPrice - safeLow) / (safeHigh - safeLow)).coerceIn(0.0, 1.0).toFloat()
                val markY = innerBottom - fraction * innerHeight
                val markX = (innerLeft + innerRight) / 2f

                val markLinePaint = Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 1.2f
                    color = Color.rgb(14, 116, 144)
                    pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
                }
                canvas.drawLine(markX, innerTop, markX, innerBottom, markLinePaint)

                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(14, 116, 144)
                canvas.drawCircle(markX, markY, 5f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(markX, markY, 2.5f, paint)
            }

            // X-axis time marks at bottom of chart
            val timePaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = Color.rgb(100, 116, 139)
            }
            val timeLabels = listOf("۰۰:۰۰", "۰۶:۰۰", "۱۲:۰۰", "۱۸:۰۰", "۲۴:۰۰")
            for (ti in timeLabels.indices) {
                val tx = innerLeft + (ti.toFloat() / (timeLabels.size - 1)) * innerWidth
                drawTextCenter(canvas, timeLabels[ti], tx, chartBottom - 10f, timePaint)
            }

            yPos = chartBottom + 16f

            // 4. Detailed Technical Table
            boldPaint.color = Color.rgb(15, 23, 42)
            boldPaint.textSize = 12f
            drawTextRight(canvas, "جدول تفکیک آماری و مشخصات معاملاتی", rightMargin, yPos + 10f, boldPaint)
            yPos += 18f

            // Table Header Bar
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 24f, 6f, 6f, paint)

            paint.color = Color.rgb(203, 213, 225)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 24f, 6f, 6f, paint)
            paint.style = Paint.Style.FILL

            val thPaint = Paint().apply {
                isAntiAlias = true
                textSize = 10f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(51, 65, 85)
            }
            drawTextCenter(canvas, "ردیف", 545f, yPos + 16f, thPaint)
            drawTextRight(canvas, "عنوان مشخصه", 515f, yPos + 16f, thPaint)
            drawTextLeft(canvas, "مقدار و واحد", leftMargin + 14f, yPos + 16f, thPaint)

            yPos += 26f

            val changePercentStr = if (changePercent != null) {
                "${if (changePercent >= 0) "+" else ""}${PersianFormatters.formatPercent(changePercent)}"
            } else "۰٫۰۰٪"

            val rows = mutableListOf(
                "عنوان دارایی و نماد معاملاتی" to itemName,
                "واحد ارزی مبنا" to currency,
                "تاریخ / دوره استعلام" to PersianFormatters.toPersianDigits(dateLabel),
                "نرخ پایانی / استعلام شده" to "${PersianFormatters.formatCurrency(currentOrClosePrice)} $currency",
                "بالاترین نرخ ثبت‌شده (سقف)" to "${PersianFormatters.formatCurrency(safeHigh)} $currency",
                "پایین‌ترین نرخ ثبت‌شده (کف)" to "${PersianFormatters.formatCurrency(safeLow)} $currency",
                "نرخ بازگشایی دوره (Open)" to "${PersianFormatters.formatCurrency(openPrice ?: safeLow)} $currency",
                "دامنه نوسان کل روز" to "${PersianFormatters.formatCurrency(safeHigh - safeLow)} $currency",
                "درصد تغییرات نسبت به مبنا" to changePercentStr
            )
            if (markedPrice != null && markedPrice > 0) {
                rows.add("نرخ نقطه مارک‌شده روی نمودار" to "${PersianFormatters.formatCurrency(markedPrice)} $currency ${markedTime?.let { "($it)" } ?: ""}")
            }

            val tdLabelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                color = Color.rgb(51, 65, 85)
            }
            val tdValPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(15, 23, 42)
            }
            val rowLinePaint = Paint().apply {
                color = Color.rgb(241, 245, 249)
                strokeWidth = 0.8f
            }

            for ((idx, row) in rows.withIndex()) {
                val rHeight = 20f
                if (idx % 2 == 1) {
                    paint.color = Color.rgb(248, 250, 252)
                    canvas.drawRect(leftMargin, yPos, rightMargin, yPos + rHeight, paint)
                }
                drawTextCenter(canvas, PersianFormatters.toPersianDigits((idx + 1).toString()), 545f, yPos + 14f, tdLabelPaint)
                drawTextRight(canvas, row.first, 515f, yPos + 14f, tdLabelPaint)
                drawTextLeft(canvas, row.second, leftMargin + 14f, yPos + 14f, tdValPaint)

                canvas.drawLine(leftMargin, yPos + rHeight, rightMargin, yPos + rHeight, rowLinePaint)
                yPos += rHeight
            }

            yPos += 12f

            // 5. Official Verification & Note Box
            paint.color = Color.rgb(248, 250, 252)
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 40f, 8f, 8f, paint)
            paint.color = Color.rgb(226, 232, 240)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.8f
            canvas.drawRoundRect(leftMargin, yPos, rightMargin, yPos + 40f, 8f, 8f, paint)
            paint.style = Paint.Style.FILL

            val notePaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = Color.rgb(100, 116, 139)
            }
            drawTextRight(canvas, "• این سند به صورت رسمی توسط سامانه تحلیل بازار زرافزار صادر شده و استناد به مظنه‌های اتحادیه طلا و صرافی‌ها دارد.", rightMargin - 10f, yPos + 16f, notePaint)
            drawTextRight(canvas, "• جهت استفاده در بایگانی حسابداری، استعلام‌های حقوقی و تصمیم‌گیری‌های معاملاتی معتبر است.", rightMargin - 10f, yPos + 30f, notePaint)

            // 6. Footer
            val footerY = 818f
            paint.color = Color.rgb(203, 213, 225)
            canvas.drawLine(leftMargin, footerY - 14f, rightMargin, footerY - 14f, paint)

            val footerPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = Color.rgb(148, 163, 184)
            }
            drawTextRight(canvas, "سامانه پایش هوشمند زرافزار • ZarAfzar Financial Intelligence Engine", rightMargin, footerY, footerPaint)
            drawTextLeft(canvas, "صفحه ۱ از ۱", leftMargin, footerY, footerPaint)

            pdfDocument.finishPage(page)

            if (isCancelled()) return null
            val sanitizedTitle = itemName.replace("[^a-zA-Z0-9آ-ی]+".toRegex(), "_").trim('_')
            val fileName = "Chart_${sanitizedTitle.ifEmpty { "Price" }}_${AtomicExportFileWriter.uniqueExportToken()}.pdf"
            writePdfDocumentAtomically(context, pdfDocument, fileName, isCancelled = isCancelled)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildChartPdfFileAsync(
        context: Context,
        itemName: String,
        currency: String,
        dateLabel: String,
        chartPoints: List<Float>,
        currentOrClosePrice: Double,
        highPrice: Double,
        lowPrice: Double,
        openPrice: Double? = null,
        changePercent: Double? = null,
        pointTimestamps: List<Long> = emptyList(),
        markedPrice: Double? = null,
        markedTime: String? = null,
        isHistorical: Boolean = true,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildChartPdfFile(
            context = context,
            itemName = itemName,
            currency = currency,
            dateLabel = dateLabel,
            chartPoints = chartPoints,
            currentOrClosePrice = currentOrClosePrice,
            highPrice = highPrice,
            lowPrice = lowPrice,
            openPrice = openPrice,
            changePercent = changePercent,
            pointTimestamps = pointTimestamps,
            markedPrice = markedPrice,
            markedTime = markedTime,
            isHistorical = isHistorical,
            isCancelled = isCancelled
        )
    }

    fun shareChartPdfFile(
        context: Context,
        itemName: String,
        currency: String,
        dateLabel: String,
        highPrice: Double,
        lowPrice: Double,
        pdfFile: File
    ) {
        val safeLow = if (lowPrice > 0) lowPrice else 1.0
        val safeHigh = if (highPrice >= safeLow) highPrice else safeLow * 1.02
        val shareSubject = "نمودار تحلیل قیمت $itemName ($dateLabel)"
        val shareText = "📊 گزارش رسمی و تحلیلی نمودار قیمت $itemName در تاریخ $dateLabel\nسقف: ${PersianFormatters.formatCurrency(safeHigh)} $currency | کف: ${PersianFormatters.formatCurrency(safeLow)} $currency\n\nصادر شده از اپلیکیشن زرافزار"
        sharePdfFile(
            context = context,
            pdfFile = pdfFile,
            subject = shareSubject,
            shareText = shareText,
            chooserTitle = "ارسال و اشتراک‌گذاری نمودار PDF"
        )
    }

    fun generateAndShareChartPdf(
        context: Context,
        itemName: String,
        currency: String,
        dateLabel: String,
        chartPoints: List<Float>,
        currentOrClosePrice: Double,
        highPrice: Double,
        lowPrice: Double,
        openPrice: Double? = null,
        changePercent: Double? = null,
        pointTimestamps: List<Long> = emptyList(),
        markedPrice: Double? = null,
        markedTime: String? = null,
        isHistorical: Boolean = true
    ) {
        val pdfFile = buildChartPdfFile(
            context = context,
            itemName = itemName,
            currency = currency,
            dateLabel = dateLabel,
            chartPoints = chartPoints,
            currentOrClosePrice = currentOrClosePrice,
            highPrice = highPrice,
            lowPrice = lowPrice,
            openPrice = openPrice,
            changePercent = changePercent,
            pointTimestamps = pointTimestamps,
            markedPrice = markedPrice,
            markedTime = markedTime,
            isHistorical = isHistorical
        )
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در ایجاد PDF نمودار", Toast.LENGTH_LONG).show()
            return
        }
        shareChartPdfFile(context, itemName, currency, dateLabel, highPrice, lowPrice, pdfFile)
    }

    private fun createStaticLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val safeWidth = width.coerceAtLeast(100)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(alignment)
            .setLineSpacing(4f, 1.25f)
            .setIncludePad(true)
            .build()
    }

    /**
     * صدور گزارش جامع فروش به فرمت PDF
     */
    fun buildSalesReportPdfFile(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        reportTitle: String = "گزارش فروش و صورتحساب طلا",
        includeWageInProfit: Boolean = true,
        directClosedCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
        isCancelled: () -> Boolean = { false }
    ): File? {
        val activeSalesInvoices = salesInvoices.filter { it.invoiceType != "BUY" && !it.isVoided }
        if (activeSalesInvoices.isEmpty() || isCancelled()) {
            return null
        }

        val pdfDocument = PdfDocument()
        return try {
            val pageWidth = 842
            val pageHeight = 595
            val leftMargin = 32f
            val rightMargin = 810f

            val summary = SalesDetailedReportSummary.calculate(
                invoices = salesInvoices,
                includeWageInProfit = includeWageInProfit,
                directClosedCredits = directClosedCredits
            )
            if (isCancelled()) return null

            val itemsPerPage = 10
            val pageCount = ((activeSalesInvoices.size - 1) / itemsPerPage) + 1
            val unbarcodedRowsPerPage = 8
            val unbarcodedPageCount = if (summary.unbarcodedItems.isEmpty()) 0 else ((summary.unbarcodedItems.size - 1) / unbarcodedRowsPerPage) + 1
            val totalPageCount = pageCount + unbarcodedPageCount

            val dateStr = PersianFormatters.formatPersianDateTime(System.currentTimeMillis())
            val paint = Paint().apply { isAntiAlias = true }
            val boldPaint = Paint().apply {
                isAntiAlias = true
                typeface = BOLD_TYPEFACE
            }
            val regularPaint = Paint().apply {
                isAntiAlias = true
                typeface = NORMAL_TYPEFACE
            }
            val descTextPaint = TextPaint(regularPaint).apply {
                textSize = 8.5f
                color = Color.rgb(30, 41, 59)
            }
            val settlePaint = Paint(regularPaint).apply { textSize = 7.8f }
            val footerPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8f
                color = Color.rgb(148, 163, 184)
            }

            for (pageIndex in 0 until pageCount) {
                if (isCancelled()) return null
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                // 1. Header
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(241, 245, 249)
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 82f, paint)

                paint.color = Color.rgb(217, 119, 6)
                canvas.drawRect(0f, 82f, pageWidth.toFloat(), 85.5f, paint)

                // Right: Branding
                boldPaint.color = Color.rgb(180, 83, 9)
                boldPaint.textSize = 17f
                drawTextRight(canvas, "زرنگر", rightMargin, 35f, boldPaint)

                boldPaint.color = Color.rgb(15, 23, 42)
                boldPaint.textSize = 12f
                drawTextRight(canvas, reportTitle, rightMargin, 58f, boldPaint)

                regularPaint.textSize = 9.5f
                regularPaint.color = Color.rgb(71, 85, 105)
                drawTextLeft(canvas, "تاریخ گزارش: $dateStr", leftMargin, 35f, regularPaint)
                drawTextLeft(canvas, "صفحه ${PersianFormatters.toPersianDigits((pageIndex + 1).toString())} از ${PersianFormatters.toPersianDigits(totalPageCount.toString())}", leftMargin, 58f, regularPaint)

                var yPos = 98f

                // 2. Summary KPIs Card (First page only)
                if (pageIndex == 0) {
                    paint.color = Color.rgb(248, 250, 252)
                    paint.style = Paint.Style.FILL
                    val cardRect = RectF(leftMargin, yPos, rightMargin, yPos + 74f)
                    canvas.drawRoundRect(cardRect, 8f, 8f, paint)

                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 1f
                    paint.color = Color.rgb(203, 213, 225)
                    canvas.drawRoundRect(cardRect, 8f, 8f, paint)
                    paint.style = Paint.Style.FILL

                    val colW = (rightMargin - leftMargin) / 3f

                    // Box 1: تعداد فاکتورها، طلای ۱۸ عیار، آبشده و مسکوکات
                    boldPaint.textSize = 9f
                    boldPaint.color = Color.rgb(30, 41, 59)
                    drawTextRight(canvas, "تعداد کل فاکتورها:", rightMargin - 12f, yPos + 18f, boldPaint)
                    regularPaint.textSize = 9.5f
                    regularPaint.color = Color.rgb(180, 83, 9)
                    drawTextLeft(canvas, "${PersianFormatters.toPersianDigits(summary.totalCount.toString())} عدد", rightMargin - colW + 12f, yPos + 18f, regularPaint)

                    drawTextRight(canvas, "طلای ۱۸ عیار:", rightMargin - 12f, yPos + 36f, boldPaint)
                    regularPaint.color = Color.rgb(5, 150, 105)
                    drawTextLeft(canvas, "${PersianFormatters.formatWeight(summary.gold18kWeight)} گرم", rightMargin - colW + 12f, yPos + 36f, regularPaint)

                    val line3Label = when {
                        summary.goldMeltedWeight > 0 -> "طلای آبشده:"
                        summary.goldNoWageWeight > 0 -> "طلای بدون اجرت:"
                        summary.totalCoinsCount > 0 -> "تعداد مسکوکات:"
                        else -> "مجموع وزن خالص:"
                    }
                    val line3Val = when {
                        summary.goldMeltedWeight > 0 -> "${PersianFormatters.formatWeight(summary.goldMeltedWeight)} گرم"
                        summary.goldNoWageWeight > 0 -> "${PersianFormatters.formatWeight(summary.goldNoWageWeight)} گرم"
                        summary.totalCoinsCount > 0 -> "${PersianFormatters.toPersianDigits(summary.totalCoinsCount.toString())} عدد"
                        else -> "${PersianFormatters.formatWeight(summary.totalNetWeightAll)} گرم"
                    }
                    drawTextRight(canvas, line3Label, rightMargin - 12f, yPos + 54f, boldPaint)
                    regularPaint.color = if (summary.totalCoinsCount > 0 && summary.goldMeltedWeight == 0.0) Color.rgb(67, 56, 202) else Color.rgb(180, 83, 9)
                    drawTextLeft(canvas, line3Val, rightMargin - colW + 12f, yPos + 54f, regularPaint)

                    // Box 2: مبلغ کل فروش، دریافتی و مانده مطالبات
                    val col2Right = rightMargin - colW
                    drawTextRight(canvas, "مبلغ کل فروش:", col2Right - 12f, yPos + 18f, boldPaint)
                    regularPaint.color = Color.rgb(180, 83, 9)
                    drawTextLeft(canvas, "${PersianFormatters.formatCurrency(summary.totalSales)} تومان", col2Right - colW + 12f, yPos + 18f, regularPaint)

                    drawTextRight(canvas, "مجموع دریافتی:", col2Right - 12f, yPos + 36f, boldPaint)
                    regularPaint.color = Color.rgb(5, 150, 105)
                    drawTextLeft(canvas, "${PersianFormatters.formatCurrency(summary.totalPaid)} تومان", col2Right - colW + 12f, yPos + 36f, regularPaint)

                    drawTextRight(canvas, "مانده مطالبات:", col2Right - 12f, yPos + 54f, boldPaint)
                    regularPaint.color = if (summary.totalDebt > 0) Color.rgb(220, 38, 38) else Color.rgb(5, 150, 105)
                    drawTextLeft(canvas, "${PersianFormatters.formatCurrency(summary.totalDebt)} تومان", col2Right - colW + 12f, yPos + 54f, regularPaint)

                    // Box 3: سود فروشگاه، اجرت ساخت و سود خالص
                    val col3Right = col2Right - colW
                    drawTextRight(canvas, "جمع سود فروشگاه:", col3Right - 12f, yPos + 18f, boldPaint)
                    regularPaint.color = Color.rgb(180, 83, 9)
                    drawTextLeft(canvas, "${PersianFormatters.formatCurrency(summary.totalProfit)} تومان", leftMargin + 12f, yPos + 18f, regularPaint)

                    drawTextRight(canvas, "جمع اجرت ساخت:", col3Right - 12f, yPos + 36f, boldPaint)
                    regularPaint.color = Color.rgb(2, 132, 199)
                    drawTextLeft(canvas, "${PersianFormatters.formatCurrency(summary.totalWage)} تومان", leftMargin + 12f, yPos + 36f, regularPaint)

                    val profitLabel = if (includeWageInProfit) "سود کل (+اجرت):" else "سود خالص (فقط سود):"
                    drawTextRight(canvas, profitLabel, col3Right - 12f, yPos + 54f, boldPaint)
                    regularPaint.color = Color.rgb(5, 150, 105)
                    drawTextLeft(canvas, "${PersianFormatters.formatCurrency(summary.netOperatingProfit)} تومان", leftMargin + 12f, yPos + 54f, regularPaint)

                    yPos += 82f

                    if (summary.totalCreditApplied > 0L || summary.totalCreditSurplusRefunded > 0L || summary.directCreditCashRefundTotal > 0L) {
                        paint.color = Color.rgb(255, 251, 235)
                        paint.style = Paint.Style.FILL
                        val creditStrip = RectF(leftMargin, yPos, rightMargin, yPos + 22f)
                        canvas.drawRoundRect(creditStrip, 6f, 6f, paint)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 0.8f
                        paint.color = Color.rgb(245, 158, 11)
                        canvas.drawRoundRect(creditStrip, 6f, 6f, paint)
                        paint.style = Paint.Style.FILL

                        val parts = mutableListOf<String>()
                        if (summary.totalCreditApplied > 0L) {
                            parts.add("کسر از اعتبار: ${PersianFormatters.formatCurrency(summary.totalCreditApplied)} ت")
                        }
                        if (summary.totalCreditSurplusRefunded > 0L) {
                            parts.add("عودت مازاد اعتبار: ${PersianFormatters.formatCurrency(summary.totalCreditSurplusRefunded)} ت")
                        }
                        if (summary.directCreditCashRefundTotal > 0L) {
                            parts.add("تسویه مستقیم نقد/بانکی اعتبار: ${PersianFormatters.formatCurrency(summary.directCreditCashRefundTotal)} ت")
                        }
                        boldPaint.textSize = 8.5f
                        boldPaint.color = Color.rgb(180, 83, 9)
                        drawTextCenter(canvas, parts.joinToString("   |   "), (leftMargin + rightMargin) / 2f, yPos + 14.5f, boldPaint)
                        yPos += 28f
                    } else {
                        yPos += 4f
                    }
                }

                // 3. Table Header
                val tableTop = yPos
                val thHeight = 24f
                val colBounds = floatArrayOf(810f, 772f, 698f, 628f, 500f, 260f, 192f, 82f, 32f)

                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(226, 232, 240)
                canvas.drawRect(leftMargin, tableTop, rightMargin, tableTop + thHeight, paint)

                boldPaint.textSize = 8.5f
                boldPaint.color = Color.rgb(30, 41, 59)
                drawTextCenter(canvas, "ردیف", (colBounds[0] + colBounds[1]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "شماره فاکتور", (colBounds[1] + colBounds[2]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "تاریخ", (colBounds[2] + colBounds[3]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "نام مشتری", (colBounds[3] + colBounds[4]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "شرح طلا و اقلام", (colBounds[4] + colBounds[5]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "وزن / تعداد", (colBounds[5] + colBounds[6]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "مبلغ کل (تومان)", (colBounds[6] + colBounds[7]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "وضعیت تسویه", (colBounds[7] + colBounds[8]) / 2f, tableTop + 16f, boldPaint)

                val startIndex = pageIndex * itemsPerPage
                val endIndex = minOf(startIndex + itemsPerPage, activeSalesInvoices.size)
                var rowY = tableTop + thHeight

                for (i in startIndex until endIndex) {
                    val inv = activeSalesInvoices[i]
                    val isEven = (i - startIndex) % 2 == 0

                    val itemsList = InvoiceGoldItem.listFromJson(inv.itemsJson)
                    val descText = if (itemsList.isNotEmpty()) {
                        itemsList.joinToString(" + ") { itm ->
                            val unbarcodedPrefix = if (itm.barcode.isBlank()) "[بدون بارکد] " else ""
                            val noteSuffix = if (itm.description.isNotBlank()) " (${itm.description.trim()})" else ""
                            "$unbarcodedPrefix${itm.title}$noteSuffix"
                        }
                    } else {
                        val noteSuffix = if (inv.notes.isNotBlank()) " (${inv.notes.trim()})" else ""
                        "[بدون بارکد] ${inv.itemTitle}$noteSuffix"
                    }
                    val weightOrCoinCell = InvoiceGoldItem.formatWeightOrCoinSummary(
                        itemsJson = inv.itemsJson,
                        goldType = inv.goldType,
                        itemTitle = inv.itemTitle,
                        grossWeight = inv.grossWeight,
                        netWeight = inv.netGoldWeight
                    )

                    val descLayout = createStaticLayout(descText, descTextPaint, 230)
                    val currentH = maxOf(24f, descLayout.height + 8f)

                    paint.color = if (isEven) Color.rgb(255, 255, 255) else Color.rgb(248, 250, 252)
                    canvas.drawRect(leftMargin, rowY, rightMargin, rowY + currentH, paint)

                    regularPaint.textSize = 8.5f
                    regularPaint.color = Color.rgb(30, 41, 59)
                    val rowNum = PersianFormatters.toPersianDigits((i + 1).toString())

                    val midY = rowY + (currentH / 2f) + 3f
                    drawTextCenter(canvas, rowNum, (colBounds[0] + colBounds[1]) / 2f, midY, regularPaint)
                    drawTextCenter(canvas, PersianFormatters.toPersianDigits(inv.invoiceNumber), (colBounds[1] + colBounds[2]) / 2f, midY, regularPaint)
                    drawTextCenter(canvas, PersianFormatters.toPersianDigits(inv.dateShamsi), (colBounds[2] + colBounds[3]) / 2f, midY, regularPaint)
                    drawTextCenter(canvas, inv.customerName, (colBounds[3] + colBounds[4]) / 2f, midY, regularPaint)

                    // Draw multiline description for gold
                    canvas.save()
                    canvas.translate(colBounds[5] + 5f, rowY + 4f)
                    descLayout.draw(canvas)
                    canvas.restore()

                    drawTextCenter(canvas, weightOrCoinCell, (colBounds[5] + colBounds[6]) / 2f, midY, regularPaint)

                    boldPaint.textSize = 8.5f
                    boldPaint.color = Color.rgb(180, 83, 9)
                    drawTextCenter(canvas, PersianFormatters.formatCurrency(inv.finalPrice), (colBounds[6] + colBounds[7]) / 2f, midY, boldPaint)

                    val settleText = if (inv.isSettled) "تسویه شده" else "مانده: ${PersianFormatters.formatCurrency(inv.remainingAmount)}"
                    settlePaint.color = if (inv.isSettled) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38)
                    drawTextCenter(canvas, settleText, (colBounds[7] + colBounds[8]) / 2f, midY, settlePaint)

                    rowY += currentH
                }

                // Table grid lines
                val tableBottom = rowY
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.7f
                paint.color = Color.rgb(203, 213, 225)
                canvas.drawRect(leftMargin, tableTop, rightMargin, tableBottom, paint)
                for (j in 1 until colBounds.size - 1) {
                    canvas.drawLine(colBounds[j], tableTop, colBounds[j], tableBottom, paint)
                }

                // Page Footer
                val footerY = pageHeight - 18f
                drawTextCenter(canvas, "زرنگر؛ سامانه هوشمند و تخصصی محاسبات و صدور فاکتور رسمی طلا و جواهر", pageWidth / 2f, footerY, footerPaint)

                pdfDocument.finishPage(page)
            }

            // صفحات تکمیلی گزارش تفکیکی اقلام ثبت آزاد (بدون بارکد) با شرح عنوان و توضیح
            val uTextPaint = TextPaint(regularPaint).apply {
                textSize = 8.2f
                color = Color.rgb(30, 41, 59)
            }
            val uTitleBoldPaint = TextPaint(boldPaint).apply {
                textSize = 8.4f
                color = Color.rgb(30, 41, 59)
            }
            for (uPageIndex in 0 until unbarcodedPageCount) {
                if (isCancelled()) return null
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageCount + uPageIndex + 1).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas = page.canvas

                // Header
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(245, 243, 255)
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 82f, paint)
                paint.color = Color.rgb(124, 58, 237)
                canvas.drawRect(0f, 82f, pageWidth.toFloat(), 85.5f, paint)

                boldPaint.color = Color.rgb(91, 33, 182)
                boldPaint.textSize = 15f
                drawTextRight(canvas, "گزارش تفکیکی اقلام ثبت آزاد (بدون بارکد) با شرح عنوان و توضیح", rightMargin, 35f, boldPaint)
                boldPaint.color = Color.rgb(15, 23, 42)
                boldPaint.textSize = 11f
                drawTextRight(canvas, reportTitle, rightMargin, 58f, boldPaint)

                regularPaint.textSize = 9.5f
                regularPaint.color = Color.rgb(71, 85, 105)
                drawTextLeft(canvas, "تاریخ گزارش: $dateStr", leftMargin, 35f, regularPaint)
                drawTextLeft(
                    canvas,
                    "صفحه ${PersianFormatters.toPersianDigits((pageCount + uPageIndex + 1).toString())} از ${PersianFormatters.toPersianDigits(totalPageCount.toString())}",
                    leftMargin,
                    58f,
                    regularPaint
                )

                var yPos = 98f
                if (uPageIndex == 0) {
                    paint.color = Color.rgb(245, 243, 255)
                    paint.style = Paint.Style.FILL
                    val cardRect = RectF(leftMargin, yPos, rightMargin, yPos + 36f)
                    canvas.drawRoundRect(cardRect, 6f, 6f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.8f
                    paint.color = Color.rgb(167, 139, 250)
                    canvas.drawRoundRect(cardRect, 6f, 6f, paint)
                    paint.style = Paint.Style.FILL

                    boldPaint.textSize = 9.5f
                    boldPaint.color = Color.rgb(91, 33, 182)
                    val unbWeightCoinText = buildString {
                        append("${PersianFormatters.formatWeight(summary.unbarcodedNetWeightTotal)} گرم")
                        if (summary.unbarcodedCoinsCountTotal > 0) {
                            append(" + ${PersianFormatters.toPersianDigits(summary.unbarcodedCoinsCountTotal.toString())} سکه")
                        }
                    }
                    drawTextRight(
                        canvas,
                        "تعداد اقلام بدون بارکد: ${PersianFormatters.toPersianDigits(summary.unbarcodedItemsCount.toString())} قلم  |  مجموع وزن/تعداد: $unbWeightCoinText",
                        rightMargin - 12f,
                        yPos + 22f,
                        boldPaint
                    )
                    drawTextLeft(
                        canvas,
                        "جمع کل فروش: ${PersianFormatters.formatCurrency(summary.unbarcodedSalesTotal)} ت  |  سود و اجرت: ${PersianFormatters.formatCurrency(summary.unbarcodedWageTotal + summary.unbarcodedProfitTotal)} ت",
                        leftMargin + 12f,
                        yPos + 22f,
                        boldPaint
                    )
                    yPos += 46f
                }

                // جدول اقلام بدون بارکد: ردیف | فاکتور و تاریخ | مشتری | شرح عنوان | توضیح | وزن/تعداد | سود و اجرت | مبلغ کل
                val tableTop = yPos
                val thHeight = 24f
                val uCols = floatArrayOf(810f, 776f, 694f, 602f, 474f, 266f, 186f, 108f, 32f)

                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(237, 233, 254)
                canvas.drawRect(leftMargin, tableTop, rightMargin, tableTop + thHeight, paint)

                boldPaint.textSize = 8.5f
                boldPaint.color = Color.rgb(76, 29, 149)
                drawTextCenter(canvas, "ردیف", (uCols[0] + uCols[1]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "فاکتور / تاریخ", (uCols[1] + uCols[2]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "مشتری", (uCols[2] + uCols[3]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "شرح عنوان", (uCols[3] + uCols[4]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "توضیح", (uCols[4] + uCols[5]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "وزن / تعداد", (uCols[5] + uCols[6]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "سود و اجرت", (uCols[6] + uCols[7]) / 2f, tableTop + 16f, boldPaint)
                drawTextCenter(canvas, "مبلغ کل", (uCols[7] + uCols[8]) / 2f, tableTop + 16f, boldPaint)

                val uStart = uPageIndex * unbarcodedRowsPerPage
                val uEnd = minOf(uStart + unbarcodedRowsPerPage, summary.unbarcodedItems.size)
                var rowY = tableTop + thHeight

                for (i in uStart until uEnd) {
                    val uItem = summary.unbarcodedItems[i]
                    val isEven = (i - uStart) % 2 == 0
                    val titleLayout = createStaticLayout(uItem.title, uTitleBoldPaint, 118)
                    val descLayout = createStaticLayout(uItem.description, uTextPaint, 198)
                    val currentH = maxOf(26f, maxOf(titleLayout.height, descLayout.height) + 8f)

                    paint.style = Paint.Style.FILL
                    paint.color = if (isEven) Color.rgb(255, 255, 255) else Color.rgb(250, 248, 255)
                    canvas.drawRect(leftMargin, rowY, rightMargin, rowY + currentH, paint)

                    val midY = rowY + (currentH / 2f) + 3f
                    regularPaint.textSize = 8.2f
                    regularPaint.color = Color.rgb(30, 41, 59)
                    drawTextCenter(canvas, PersianFormatters.toPersianDigits((i + 1).toString()), (uCols[0] + uCols[1]) / 2f, midY, regularPaint)
                    drawTextCenter(canvas, "#${PersianFormatters.toPersianDigits(uItem.invoiceNumber)} • ${PersianFormatters.toPersianDigits(uItem.dateShamsi)}", (uCols[1] + uCols[2]) / 2f, midY, regularPaint)
                    drawTextCenter(canvas, uItem.customerName, (uCols[2] + uCols[3]) / 2f, midY, regularPaint)

                    canvas.save()
                    canvas.translate(uCols[4] + 5f, rowY + 4f)
                    titleLayout.draw(canvas)
                    canvas.restore()

                    canvas.save()
                    canvas.translate(uCols[5] + 5f, rowY + 4f)
                    descLayout.draw(canvas)
                    canvas.restore()

                    val wOrC = if (uItem.isStandardCoin) {
                        "${PersianFormatters.toPersianDigits(uItem.count.toString())} عدد سکه"
                    } else {
                        "${PersianFormatters.formatWeight(uItem.netWeight)} گرم"
                    }
                    drawTextCenter(canvas, wOrC, (uCols[5] + uCols[6]) / 2f, midY, regularPaint)
                    drawTextCenter(canvas, PersianFormatters.formatCurrency(uItem.wageAmount + uItem.profitAmount), (uCols[6] + uCols[7]) / 2f, midY, regularPaint)
                    boldPaint.textSize = 8.3f
                    boldPaint.color = Color.rgb(180, 83, 9)
                    drawTextCenter(canvas, PersianFormatters.formatCurrency(uItem.finalPrice), (uCols[7] + uCols[8]) / 2f, midY, boldPaint)

                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.5f
                    paint.color = Color.rgb(221, 214, 254)
                    canvas.drawLine(leftMargin, rowY + currentH, rightMargin, rowY + currentH, paint)
                    rowY += currentH
                }

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.7f
                paint.color = Color.rgb(167, 139, 250)
                canvas.drawRect(leftMargin, tableTop, rightMargin, rowY, paint)
                for (j in 1 until uCols.size - 1) {
                    canvas.drawLine(uCols[j], tableTop, uCols[j], rowY, paint)
                }

                val footerY = pageHeight - 18f
                drawTextCenter(canvas, "زرنگر؛ سامانه هوشمند و تخصصی محاسبات و صدور فاکتور رسمی طلا و جواهر", pageWidth / 2f, footerY, footerPaint)

                pdfDocument.finishPage(page)
            }

            if (isCancelled()) return null
            writePdfDocumentAtomically(
                context = context,
                pdfDocument = pdfDocument,
                fileName = "گزارش_فروش_زرنگر_${AtomicExportFileWriter.uniqueExportToken()}.pdf",
                isCancelled = isCancelled
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildSalesReportPdfFileAsync(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        reportTitle: String = "گزارش فروش و صورتحساب طلا",
        includeWageInProfit: Boolean = true,
        directClosedCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildSalesReportPdfFile(
            context = context,
            salesInvoices = salesInvoices,
            reportTitle = reportTitle,
            includeWageInProfit = includeWageInProfit,
            directClosedCredits = directClosedCredits,
            isCancelled = isCancelled
        )
    }

    fun shareSalesReportPdfFile(
        context: Context,
        pdfFile: File,
        totalCount: Int,
        totalSales: Double
    ) {
        sharePdfFile(
            context = context,
            pdfFile = pdfFile,
            subject = "گزارش جامع فروش طلا - زرنگر",
            shareText = "گزارش جامع فروش فاکتورهای طلا (تعداد: ${PersianFormatters.toPersianDigits(totalCount.toString())} فاکتور به مبلغ کل ${PersianFormatters.formatCurrency(totalSales)} تومان) - صادر شده از زرنگر"
        )
    }

    fun generateAndShareSalesReportPdf(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        reportTitle: String = "گزارش فروش و صورتحساب طلا",
        includeWageInProfit: Boolean = true,
        directClosedCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList()
    ) {
        val activeSalesInvoices = salesInvoices.filter { it.invoiceType != "BUY" && !it.isVoided }
        if (activeSalesInvoices.isEmpty()) {
            Toast.makeText(context, "هیچ فاکتور فروش فعالی برای ایجاد گزارش وجود ندارد", Toast.LENGTH_SHORT).show()
            return
        }
        val summary = SalesDetailedReportSummary.calculate(
            invoices = salesInvoices,
            includeWageInProfit = includeWageInProfit,
            directClosedCredits = directClosedCredits
        )
        val pdfFile = buildSalesReportPdfFile(
            context = context,
            salesInvoices = salesInvoices,
            reportTitle = reportTitle,
            includeWageInProfit = includeWageInProfit,
            directClosedCredits = directClosedCredits
        )
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در تولید گزارش فروش", Toast.LENGTH_LONG).show()
            return
        }
        shareSalesReportPdfFile(context, pdfFile, summary.totalCount, summary.totalSales.toDouble())
    }

    /**
     * صدور گزارش جامع فروش به فرمت اکسل
     */
    fun buildSalesReportExcelFile(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        reportTitle: String = "گزارش فروش طلا",
        includeWageInProfit: Boolean = true,
        directClosedCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
        isCancelled: () -> Boolean = { false }
    ): File? {
        val activeSalesInvoices = salesInvoices.filter { it.invoiceType != "BUY" && !it.isVoided }
        if (activeSalesInvoices.isEmpty() || isCancelled()) {
            return null
        }

        return try {
            val cacheDir = File(context.cacheDir, "excel_reports")
            val fileName = "گزارش_فروش_زرنگر_${AtomicExportFileWriter.uniqueExportToken()}.xls"

            val summary = SalesDetailedReportSummary.calculate(
                invoices = salesInvoices,
                includeWageInProfit = includeWageInProfit,
                directClosedCredits = directClosedCredits
            )
            if (isCancelled()) return null

            AtomicExportFileWriter.writeAtomically(
                targetDir = cacheDir,
                fileName = fileName,
                isCancelled = isCancelled
            ) { tempFile ->
                BufferedWriter(OutputStreamWriter(FileOutputStream(tempFile), StandardCharsets.UTF_8), 32 * 1024).use { bw ->

            val colWidths = listOf(
                "60px", "160px", "140px", "240px", "160px", "350px", "100px", "90px",
                "130px", "130px", "130px", "160px", "150px", "150px", "140px", "140px",
                "140px", "200px", "140px", "160px", "160px", "120px", "140px", "250px"
            )

            bw.write("<html xmlns:o=\"urn:schemas-microsoft-com:office:office\" xmlns:x=\"urn:schemas-microsoft-com:office:excel\" xmlns=\"http://www.w3.org/TR/REC-html40\">\n")
            bw.write("<head>\n")
            bw.write("<meta http-equiv=\"content-type\" content=\"text/html; charset=UTF-8\">\n")
            bw.write("<style>\n")
            bw.write("  body { font-family: Tahoma, Arial, sans-serif; direction: rtl; }\n")
            bw.write("  table { border-collapse: collapse; width: 100%; direction: rtl; table-layout: fixed; margin-bottom: 20px; }\n")
            bw.write("  th { background-color: #D97706; color: #FFFFFF; font-weight: bold; border: 1px solid #B45309; padding: 10px 14px; text-align: center; font-size: 11pt; overflow: hidden; }\n")
            bw.write("  td { border: 1px solid #CBD5E1; padding: 8px 12px; text-align: center; font-size: 10.5pt; color: #0F172A; overflow: hidden; word-wrap: break-word; }\n")
            bw.write("  .sum-row { background-color: #FEF3C7; font-weight: bold; color: #92400E; }\n")
            bw.write("  .title { font-size: 16pt; font-weight: bold; color: #B45309; text-align: center; margin-bottom: 16px; }\n")
            bw.write("  .summary-table { width: 750px; margin: 30px auto; border: 2px solid #D97706; border-collapse: collapse; }\n")
            bw.write("  .summary-th { background-color: #B45309; color: #FFFFFF; font-size: 13pt; font-weight: bold; padding: 12px; text-align: center; border: 1px solid #B45309; }\n")
            bw.write("  .sec-header { font-weight: bold; font-size: 11.5pt; padding: 10px 14px; text-align: right; }\n")
            bw.write("  .sec-gold { background-color: #FEF3C7; color: #92400E; }\n")
            bw.write("  .sec-coin { background-color: #EEF2FF; color: #3730A3; }\n")
            bw.write("  .sec-profit { background-color: #ECFDF5; color: #065F46; }\n")
            bw.write("  .label-cell { text-align: right; font-size: 10.5pt; padding: 8px 14px; color: #1E293B; border: 1px solid #CBD5E1; }\n")
            bw.write("  .val-cell { text-align: left; font-size: 11pt; font-weight: bold; padding: 8px 14px; border: 1px solid #CBD5E1; }\n")
            bw.write("</style>\n")
            bw.write("</head>\n")
            bw.write("<body>\n")
            bw.write("<div class=\"title\">$reportTitle - زرنگر</div>\n")
            bw.write("<table>\n")
            bw.write("  <colgroup>\n")
            colWidths.forEach { w ->
                bw.write("    <col style=\"width: $w;\" />\n")
            }
            bw.write("  </colgroup>\n")

            val headers = listOf(
                "ردیف",
                "شماره فاکتور",
                "تاریخ شمسی",
                "نام خریدار",
                "شماره تماس",
                "شرح کالا و اقلام",
                "تعداد اقلام",
                "عیار",
                "وزن ناخالص",
                "کسر سنگ",
                "وزن خالص",
                "نرخ هر گرم",
                "اجرت ساخت",
                "سود فروشگاه",
                "مالیات",
                "متعلقات",
                "تخفیف",
                "مبلغ کل",
                "پرداخت",
                "دریافتی",
                "مانده بدهی",
                "تسویه",
                "سررسید",
                "توضیحات"
            )
            bw.write("  <thead>\n  <tr>\n")
            headers.forEachIndexed { index, h ->
                val w = colWidths.getOrElse(index) { "130px" }
                bw.write("    <th style=\"width: $w;\">${escapeHtml(h)}</th>\n")
            }
            bw.write("  </tr>\n  </thead>\n")
            bw.write("  <tbody>\n")

            activeSalesInvoices.forEachIndexed { index, inv ->
                if (index % 64 == 0 && isCancelled()) return@writeAtomically false
                val paymentMethodLabel = when (inv.paymentMethod) {
                    "STORE_CREDIT" -> "اعتبار خرید"
                    "POS" -> "کارتخوان"
                    "INSTALLMENT" -> "اقساطی"
                    "COMBINED" -> "ترکیبی"
                    "DEPOSIT" -> "واریزی به حساب"
                    "THIRD_PARTY" -> "واریز شخص ثالث"
                    else -> "نقدی"
                }
                val settleLabel = if (inv.isSettled) "تسویه شده" else "تسویه نشده"
                val itemsList = InvoiceGoldItem.listFromJson(inv.itemsJson)
                val itemsCount = if (itemsList.isNotEmpty()) itemsList.size else 1
                val itemsDesc = if (itemsList.isNotEmpty()) itemsList.joinToString(" + ") { it.title } else inv.itemTitle
                val weightOrCoinExcel = InvoiceGoldItem.formatWeightOrCoinSummary(
                    itemsJson = inv.itemsJson,
                    goldType = inv.goldType,
                    itemTitle = inv.itemTitle,
                    grossWeight = inv.grossWeight,
                    netWeight = inv.netGoldWeight
                )
                val hasUnbarcodedExcel = itemsList.isEmpty() || itemsList.any { it.barcode.isBlank() }
                val itemDescriptionsExcel = itemsList.mapNotNull { it.description.trim().takeIf { d -> d.isNotEmpty() } }.distinct()
                val fullNotesExcel = listOfNotNull(
                    if (hasUnbarcodedExcel) "ثبت آزاد (بدون بارکد)" else null,
                    itemDescriptionsExcel.joinToString(" | ").takeIf { it.isNotEmpty() },
                    inv.notes.trim().takeIf { it.isNotEmpty() }
                ).distinct().joinToString(" • ")

                val row = listOf(
                    (index + 1).toString(),
                    inv.invoiceNumber,
                    inv.dateShamsi,
                    inv.customerName,
                    inv.customerPhone,
                    itemsDesc,
                    itemsCount.toString(),
                    inv.carat.toString(),
                    inv.grossWeight.toString(),
                    inv.stoneDeductionWeight.toString(),
                    weightOrCoinExcel,
                    inv.pricePerGram.toLong().toString(),
                    inv.wageAmount.toLong().toString(),
                    inv.profitAmount.toLong().toString(),
                    inv.taxAmount.toLong().toString(),
                    inv.accessoriesPrice.toLong().toString(),
                    inv.discountAmount.toLong().toString(),
                    inv.finalPrice.toLong().toString(),
                    paymentMethodLabel,
                    inv.paidAmount.toLong().toString(),
                    inv.remainingAmount.toLong().toString(),
                    settleLabel,
                    inv.dueDateShamsi,
                    fullNotesExcel
                )
                bw.write("  <tr>\n")
                row.forEachIndexed { colIdx, cell ->
                    val w = colWidths.getOrElse(colIdx) { "130px" }
                    bw.write("    <td style=\"width: $w;\">${escapeHtml(cell)}</td>\n")
                }
                bw.write("  </tr>\n")
            }

            // ردیف جمع کل جدول فاکتورها
            val summaryRow = listOf(
                "جمع کل",
                "-",
                "-",
                "-",
                "-",
                "مجموع ${activeSalesInvoices.size} فاکتور",
                "-",
                "-",
                "-",
                "-",
                "${PersianFormatters.formatWeight(summary.totalNetWeightAll)} گرم" + if (summary.totalCoinsCount > 0) " + ${summary.totalCoinsCount} سکه" else "",
                "-",
                summary.totalWage.toLong().toString(),
                summary.totalProfit.toLong().toString(),
                summary.totalTax.toLong().toString(),
                "-",
                "-",
                summary.totalSales.toLong().toString(),
                "-",
                summary.totalPaid.toLong().toString(),
                summary.totalDebt.toLong().toString(),
                "-",
                "-",
                "-"
            )
            bw.write("  <tr class=\"sum-row\">\n")
            summaryRow.forEachIndexed { colIdx, cell ->
                val w = colWidths.getOrElse(colIdx) { "130px" }
                bw.write("    <td style=\"width: $w;\"><b>${escapeHtml(cell)}</b></td>\n")
            }
            bw.write("  </tr>\n")
            bw.write("  </tbody>\n")
            bw.write("</table>\n")

            // جدول تحلیلی و تفکیکی اقلام، اوزان طلا، مسکوکات، سود و اجرت ساخت
            bw.write("<table class=\"summary-table\">\n")
            bw.write("  <thead>\n")
            bw.write("    <tr>\n")
            bw.write("      <th colspan=\"2\" class=\"summary-th\">📊 خلاصه تفکیک اوزان طلا، مسکوکات، سود فروشگاه و اجرت ساخت</th>\n")
            bw.write("    </tr>\n")
            bw.write("  </thead>\n")
            bw.write("  <tbody>\n")

            // ۱. بخش تفکیک اوزان طلا
            bw.write("    <tr>\n")
            bw.write("      <td colspan=\"2\" class=\"sec-header sec-gold\">🔸 تفکیک اوزان طلا (گرم خالص)</td>\n")
            bw.write("    </tr>\n")
            bw.write("    <tr><td class=\"label-cell\">طلای ۱۸ عیار (۷۵۰)</td><td class=\"val-cell\" style=\"color: #B45309;\">${PersianFormatters.formatWeight(summary.gold18kWeight)} گرم</td></tr>\n")
            if (summary.goldMeltedWeight > 0) {
                bw.write("    <tr><td class=\"label-cell\">طلای آبشده</td><td class=\"val-cell\" style=\"color: #B45309;\">${PersianFormatters.formatWeight(summary.goldMeltedWeight)} گرم</td></tr>\n")
            }
            if (summary.goldNoWageWeight > 0) {
                bw.write("    <tr><td class=\"label-cell\">طلای بدون اجرت / مستعمل</td><td class=\"val-cell\" style=\"color: #B45309;\">${PersianFormatters.formatWeight(summary.goldNoWageWeight)} گرم</td></tr>\n")
            }
            if (summary.otherGoldWeight > 0) {
                bw.write("    <tr><td class=\"label-cell\">${escapeHtml(summary.otherGoldTitle)}</td><td class=\"val-cell\" style=\"color: #B45309;\">${PersianFormatters.formatWeight(summary.otherGoldWeight)} گرم</td></tr>\n")
            }
            bw.write("    <tr style=\"background-color: #FEF3C7; font-weight: bold;\"><td class=\"label-cell\">مجموع کل اوزان طلای وزنی (بدون سکه)</td><td class=\"val-cell\" style=\"color: #92400E;\">${PersianFormatters.formatWeight(summary.totalPureGoldWeight)} گرم</td></tr>\n")

            // ۲. بخش تفکیک مسکوکات
            bw.write("    <tr>\n")
            bw.write("      <td colspan=\"2\" class=\"sec-header sec-coin\">🪙 تفکیک تعداد و اوزان مسکوکات</td>\n")
            bw.write("    </tr>\n")
            if (summary.coinsList.isNotEmpty()) {
                summary.coinsList.forEach { coin ->
                    val weightStr = if (coin.weightGrams > 0) " (${PersianFormatters.formatWeight(coin.weightGrams)} گرم)" else ""
                    bw.write("    <tr><td class=\"label-cell\">${escapeHtml(coin.name)}</td><td class=\"val-cell\" style=\"color: #3730A3;\">${coin.count} عدد$weightStr</td></tr>\n")
                }
            } else {
                bw.write("    <tr><td colspan=\"2\" style=\"padding: 10px 14px; text-align: center; color: #64748B; border: 1px solid #CBD5E1;\">در این بازه زمانی، سکه‌ای در فاکتورها ثبت نشده است</td></tr>\n")
            }
            bw.write("    <tr style=\"background-color: #EEF2FF; font-weight: bold;\"><td class=\"label-cell\">مجموع کل مسکوکات</td><td class=\"val-cell\" style=\"color: #3730A3;\">${summary.totalCoinsCount} عدد</td></tr>\n")

            // ۳. بخش تفکیک سود و اجرت ساخت فروشگاه
            bw.write("    <tr>\n")
            bw.write("      <td colspan=\"2\" class=\"sec-header sec-profit\">💰 سود فروشگاه و اجرت ساخت فروشگاه</td>\n")
            bw.write("    </tr>\n")
            bw.write("    <tr><td class=\"label-cell\">جمع سود مصوب فروشگاه (۷٪)</td><td class=\"val-cell\" style=\"color: #B45309;\">${PersianFormatters.formatCurrency(summary.totalProfit)} تومان</td></tr>\n")
            bw.write("    <tr><td class=\"label-cell\">جمع درآمد اجرت ساخت طلا</td><td class=\"val-cell\" style=\"color: #0284C7;\">${PersianFormatters.formatCurrency(summary.totalWage)} تومان</td></tr>\n")
            val profitHeading = if (includeWageInProfit) "سود خالص عملیاتی فروشگاه (با احتساب سود و اجرت ساخت)" else "سود خالص عملیاتی فروشگاه (فقط سود مصوب فروشگاه)"
            bw.write("    <tr style=\"background-color: #ECFDF5; font-weight: bold;\"><td class=\"label-cell\">$profitHeading</td><td class=\"val-cell\" style=\"color: #047857; font-size: 11.5pt;\">${PersianFormatters.formatCurrency(summary.netOperatingProfit)} تومان</td></tr>\n")

            // ۴. آمار کلی مالی و گردش
            bw.write("    <tr style=\"background-color: #F8FAFC;\"><td class=\"label-cell\">مجموع کل فروش فاکتورها</td><td class=\"val-cell\" style=\"color: #0F172A;\">${PersianFormatters.formatCurrency(summary.totalSales)} تومان</td></tr>\n")
            bw.write("    <tr style=\"background-color: #F8FAFC;\"><td class=\"label-cell\">مجموع کل تسویه‌شده (نقد و اعتبار)</td><td class=\"val-cell\" style=\"color: #047857;\">${PersianFormatters.formatCurrency(summary.totalPaid)} تومان</td></tr>\n")
            if (summary.totalCreditApplied > 0L || summary.totalCreditSurplusRefunded > 0L) {
                bw.write("    <tr style=\"background-color: #F8FAFC;\"><td class=\"label-cell\">دریافتی نقد و کارتخوان واقعی</td><td class=\"val-cell\" style=\"color: #047857;\">${PersianFormatters.formatCurrency(summary.totalCashCollected)} تومان</td></tr>\n")
                bw.write("    <tr style=\"background-color: #F8FAFC;\"><td class=\"label-cell\">کسر از محل اعتبار خرید مشتریان</td><td class=\"val-cell\" style=\"color: #0284C7;\">${PersianFormatters.formatCurrency(summary.totalCreditApplied)} تومان</td></tr>\n")
                if (summary.totalCreditSurplusRefunded > 0L) {
                    bw.write("    <tr style=\"background-color: #F8FAFC;\"><td class=\"label-cell\">عودت مازاد اعتبار به مشتریان</td><td class=\"val-cell\" style=\"color: #B45309;\">${PersianFormatters.formatCurrency(summary.totalCreditSurplusRefunded)} تومان</td></tr>\n")
                }
            }
            if (summary.directCreditCashRefundTotal > 0L) {
                bw.write("    <tr style=\"background-color: #FFFBEB;\"><td class=\"label-cell\">تسویه و عودت مستقیم اعتبار/بیعانه به مشتریان</td><td class=\"val-cell\" style=\"color: #B45309;\">- ${PersianFormatters.formatCurrency(summary.directCreditCashRefundTotal)} تومان</td></tr>\n")
            }
            bw.write("    <tr style=\"background-color: #F8FAFC;\"><td class=\"label-cell\">مانده مطالبات اقساطی</td><td class=\"val-cell\" style=\"color: ${if (summary.totalDebt > 0) "#DC2626" else "#047857"};\">${PersianFormatters.formatCurrency(summary.totalDebt)} تومان</td></tr>\n")

            bw.write("  </tbody>\n")
            bw.write("</table>\n")

            if (summary.unbarcodedItems.isNotEmpty()) {
                bw.write("<table style=\"margin-top: 24px; border: 2px solid #7C3AED;\">\n")
                bw.write("  <thead>\n")
                bw.write("    <tr><th colspan=\"11\" style=\"background-color: #6D28D9; color: #FFFFFF;\">📌 ریز اقلام ثبت آزاد (بدون بارکد) لحاظ‌شده در گزارش فروش با شرح عنوان و توضیح</th></tr>\n")
                bw.write("    <tr>\n")
                listOf("ردیف", "شماره فاکتور", "تاریخ شمسی", "نام خریدار", "شرح عنوان", "توضیح", "وزن خالص / تعداد", "اجرت ساخت", "سود فروشگاه", "مالیات", "مبلغ کل").forEach { h ->
                    bw.write("      <th style=\"background-color: #7C3AED; color: #FFFFFF;\">${escapeHtml(h)}</th>\n")
                }
                bw.write("    </tr>\n")
                bw.write("  </thead>\n")
                bw.write("  <tbody>\n")
                summary.unbarcodedItems.forEachIndexed { idx, uItem ->
                    val wOrC = if (uItem.isStandardCoin) "${uItem.count} عدد سکه" else "${PersianFormatters.formatWeight(uItem.netWeight)} گرم"
                    bw.write("    <tr>\n")
                    listOf(
                        (idx + 1).toString(),
                        uItem.invoiceNumber,
                        uItem.dateShamsi,
                        uItem.customerName,
                        uItem.title,
                        uItem.description,
                        wOrC,
                        uItem.wageAmount.toLong().toString(),
                        uItem.profitAmount.toLong().toString(),
                        uItem.taxAmount.toLong().toString(),
                        uItem.finalPrice.toLong().toString()
                    ).forEach { c ->
                        bw.write("      <td>${escapeHtml(c)}</td>\n")
                    }
                    bw.write("    </tr>\n")
                }
                bw.write("    <tr class=\"sum-row\">\n")
                val sumWeightCoinText = buildString {
                    append("${PersianFormatters.formatWeight(summary.unbarcodedNetWeightTotal)} گرم")
                    if (summary.unbarcodedCoinsCountTotal > 0) append(" + ${summary.unbarcodedCoinsCountTotal} سکه")
                }
                listOf(
                    "جمع کل",
                    "-",
                    "-",
                    "-",
                    "${summary.unbarcodedItemsCount} قلم بدون بارکد",
                    "-",
                    sumWeightCoinText,
                    summary.unbarcodedWageTotal.toLong().toString(),
                    summary.unbarcodedProfitTotal.toLong().toString(),
                    "-",
                    summary.unbarcodedSalesTotal.toLong().toString()
                ).forEach { c ->
                    bw.write("      <td><b>${escapeHtml(c)}</b></td>\n")
                }
                bw.write("    </tr>\n")
                bw.write("  </tbody>\n")
                bw.write("</table>\n")
            }

            bw.write("</body>\n")
            bw.write("</html>\n")
            bw.flush()
                }
                !isCancelled()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun buildSalesReportExcelFileAsync(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        reportTitle: String = "گزارش فروش طلا",
        includeWageInProfit: Boolean = true,
        directClosedCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList(),
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.IO) {
        buildSalesReportExcelFile(
            context = context,
            salesInvoices = salesInvoices,
            reportTitle = reportTitle,
            includeWageInProfit = includeWageInProfit,
            directClosedCredits = directClosedCredits,
            isCancelled = isCancelled
        )
    }

    fun shareSalesReportExcelFile(context: Context, excelFile: File) {
        shareSpreadsheetFile(
            context = context,
            file = excelFile,
            mimeType = "application/vnd.ms-excel",
            subject = "خروجی اکسل گزارش فروش - زرنگر",
            shareText = "فایل اکسل گزارش فروش فاکتورهای طلا صادر شده از سامانه زرنگر",
            chooserTitle = "ارسال و اشتراک‌گذاری فایل اکسل"
        )
    }

    fun generateAndShareSalesReportExcel(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        reportTitle: String = "گزارش فروش طلا",
        includeWageInProfit: Boolean = true,
        directClosedCredits: List<com.example.data.db.CustomerCreditEntity> = emptyList()
    ) {
        val activeSalesInvoices = salesInvoices.filter { it.invoiceType != "BUY" && !it.isVoided }
        if (activeSalesInvoices.isEmpty()) {
            Toast.makeText(context, "هیچ فاکتور فروش فعالی برای خروجی اکسل وجود ندارد", Toast.LENGTH_SHORT).show()
            return
        }
        val file = buildSalesReportExcelFile(
            context = context,
            salesInvoices = salesInvoices,
            reportTitle = reportTitle,
            includeWageInProfit = includeWageInProfit,
            directClosedCredits = directClosedCredits
        )
        if (file == null) {
            Toast.makeText(context, "خطا در ایجاد فایل اکسل", Toast.LENGTH_LONG).show()
            return
        }
        shareSalesReportExcelFile(context, file)
    }

    private fun escapeHtml(str: String): String {
        return str.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    /**
     * صدور ترازنامه وزنی طلا و صورت سود و زیان دقیق به فرمت PDF
     */
    fun buildGoldBalancePdfFile(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        calc: GoldBalanceCalculation,
        reportTitle: String = "ترازنامه وزنی طلا و سود و زیان",
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        return try {
            val pageWidth = 595
            val pageHeight = 842
            val leftMargin = 30f
            val rightMargin = 565f

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas = page.canvas

            val paint = Paint().apply { isAntiAlias = true }
            val boldPaint = Paint().apply {
                isAntiAlias = true
                typeface = BOLD_TYPEFACE
            }
            val regularPaint = Paint().apply {
                isAntiAlias = true
                typeface = NORMAL_TYPEFACE
            }

            // 1. Header Banner
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(241, 245, 249)
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 86f, paint)

            paint.color = Color.rgb(217, 119, 6)
            canvas.drawRect(0f, 86f, pageWidth.toFloat(), 90f, paint)

            // Header Right: Title & App Brand
            boldPaint.color = Color.rgb(180, 83, 9)
            boldPaint.textSize = 17f
            drawTextRight(canvas, "زرنگر - طلاجواهر", rightMargin, 36f, boldPaint)

            boldPaint.color = Color.rgb(15, 23, 42)
            boldPaint.textSize = 13f
            drawTextRight(canvas, reportTitle, rightMargin, 60f, boldPaint)

            val dateStr = PersianFormatters.formatPersianDateTime(System.currentTimeMillis())
            regularPaint.textSize = 9.5f
            regularPaint.color = Color.rgb(71, 85, 105)
            drawTextLeft(canvas, "تاریخ صدور ترازنامه: $dateStr", leftMargin, 36f, regularPaint)
            drawTextLeft(canvas, "تعداد کل فاکتورها: ${PersianFormatters.toPersianDigits(calc.invoicesCount.toString())} عدد", leftMargin, 60f, regularPaint)

            var currentY = 110f

            fun drawPageFooter() {
                val footerY = pageHeight - 24f
                val footerPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 8.5f
                    color = Color.rgb(148, 163, 184)
                }
                drawTextCenter(
                    canvas,
                    "گزارش رسمی ترازنامه وزنی طلا و صورت سود و زیان - سامانه حسابداری زرنگر (صفحه ${PersianFormatters.toPersianDigits(pageNumber.toString())})",
                    pageWidth / 2f,
                    footerY,
                    footerPaint
                )
            }

            fun ensureSpace(neededHeight: Float) {
                if (currentY + neededHeight > pageHeight - 40f) {
                    drawPageFooter()
                    pdfDocument.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    currentY = 36f
                }
            }

            fun drawSectionHeader(title: String, iconChar: String, headerColor: Int) {
                ensureSpace(38f)
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(248, 250, 252)
                canvas.drawRoundRect(leftMargin, currentY, rightMargin, currentY + 28f, 6f, 6f, paint)

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = headerColor
                canvas.drawRoundRect(leftMargin, currentY, rightMargin, currentY + 28f, 6f, 6f, paint)

                boldPaint.color = headerColor
                boldPaint.textSize = 11.5f
                drawTextRight(canvas, "$title $iconChar", rightMargin - 12f, currentY + 18f, boldPaint)
                currentY += 34f
            }

            fun drawDataRow(label: String, value: String, isHighlight: Boolean = false, valColor: Int = Color.rgb(15, 23, 42)) {
                ensureSpace(22f)
                paint.style = Paint.Style.FILL
                paint.color = if (isHighlight) Color.rgb(241, 245, 249) else Color.rgb(255, 255, 255)
                canvas.drawRect(leftMargin, currentY, rightMargin, currentY + 20f, paint)

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 0.5f
                paint.color = Color.rgb(226, 232, 240)
                canvas.drawLine(leftMargin, currentY + 20f, rightMargin, currentY + 20f, paint)

                regularPaint.textSize = 10f
                regularPaint.color = Color.rgb(71, 85, 105)
                drawTextRight(canvas, label, rightMargin - 10f, currentY + 14f, regularPaint)

                val vPaint = if (isHighlight) boldPaint else regularPaint
                vPaint.textSize = 10.5f
                vPaint.color = valColor
                drawTextLeft(canvas, value, leftMargin + 10f, currentY + 14f, vPaint)

                currentY += 21f
            }

            val numFmt = java.text.DecimalFormat("#,###")
            val weightFmt = java.text.DecimalFormat("#,##0.000")

            // ================= بخش ۱: ترازنامه وزنی طلا =================
            drawSectionHeader("۱. ترازنامه وزنی طلا و عیارسنجی (Gold Weight Balance)", "⚖", Color.rgb(217, 119, 6))
            if (calc.voidedInvoicesCount > 0) {
                drawDataRow("وزن ناخالص کل اولیه فاکتورها (قبل از مرجوعی)", "${PersianFormatters.toPersianDigits(weightFmt.format(calc.totalInitialGrossWeight))} گرم")
                drawDataRow("مجموع کسر سنگ، نگین و ناخالصی کل", "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.totalInitialStoneDeduction))} گرم", valColor = Color.rgb(220, 38, 38))
                drawDataRow("طلای مرجوعی و ابطال‌شده (برگشتی به انبار)", "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.voidedNetGoldWeightTotal))} گرم (${PersianFormatters.toPersianDigits(calc.voidedInvoicesCount.toString())} فاکتور)", isHighlight = true, valColor = Color.rgb(220, 38, 38))
                if (calc.voidedRefundTotal > 0L) {
                    drawDataRow("وجوه نقدی/بانکی استردادشده بابت فاکتورهای باطل‌شده", "${PersianFormatters.toPersianDigits(numFmt.format(calc.voidedRefundTotal))} تومان", valColor = Color.rgb(220, 38, 38))
                }
                if (calc.voidedCreditIssuedTotal > 0L) {
                    drawDataRow("اعتبار خرید ثبت‌شده بابت فاکتورهای باطل‌شده", "${PersianFormatters.toPersianDigits(numFmt.format(calc.voidedCreditIssuedTotal))} تومان", valColor = Color.rgb(217, 119, 6))
                }
                if (calc.voidedDebtOffsetTotal > 0L) {
                    drawDataRow("تهاتر با مانده بدهی فاکتورهای باطل‌شده (بدون خروج وجه)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.voidedDebtOffsetTotal))} تومان", valColor = Color.rgb(79, 70, 229))
                }
                drawDataRow("وزن خالص طلای ۱۸ عیار فروخته‌شده (فروش قطعی نهایی)", "${PersianFormatters.toPersianDigits(weightFmt.format(calc.netGoldWeightTotal))} گرم (۷۵۰)", isHighlight = true, valColor = Color.rgb(180, 83, 9))
            } else {
                drawDataRow("مجموع وزن ناخالص کل طلا و جواهرات", "${PersianFormatters.toPersianDigits(weightFmt.format(calc.grossWeightTotal))} گرم")
                drawDataRow("مجموع کسر سنگ، نگین و ناخالصی‌ها", "- ${PersianFormatters.toPersianDigits(weightFmt.format(calc.stoneDeductionTotal))} گرم", valColor = Color.rgb(220, 38, 38))
                drawDataRow("وزن خالص طلای ۱۸ عیار فروخته‌شده (فروش قطعی نهایی)", "${PersianFormatters.toPersianDigits(weightFmt.format(calc.netGoldWeightTotal))} گرم (۷۵۰)", isHighlight = true, valColor = Color.rgb(180, 83, 9))
            }
            drawDataRow("معادل مثقال طلای ۱۸ عیار (وزنی)", "${PersianFormatters.toPersianDigits(String.format("%.3f", calc.mesghal18kEquivalent))} مثقال ۱۸")
            drawDataRow("معادل مثقال مظنه ۱۷ عیار بازار (۷۰۵)", "${PersianFormatters.toPersianDigits(String.format("%.3f", calc.mesghal17kEquivalent))} مثقال مظنه ۱۷")
            drawDataRow("میانگین وزنی نرخ فروش هر گرم طلا", "${PersianFormatters.toPersianDigits(numFmt.format(calc.weightedAvgPricePerGram))} تومان")
            if (calc.coinsCountTotal > 0) {
                drawDataRow("تعداد مسکوکات استاندارد فروخته‌شده (سکه)", "${PersianFormatters.toPersianDigits(calc.coinsCountTotal.toString())} عدد", valColor = Color.rgb(180, 83, 9))
            }
            drawDataRow("ارزش وزنی طلای خام پایه (بدون اجرت و سود)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.rawGoldValueTotal))} تومان", isHighlight = true)

            currentY += 10f

            // ================= بخش ۲: صورت سود و زیان عملیاتی =================
            val profitSectionTitle = if (calc.includeWageInProfit) {
                "۲. صورت سود و زیان عملیاتی (سود فروشگاه + اجرت ساخت)"
            } else {
                "۲. صورت سود و زیان عملیاتی (فقط سود فروشگاه)"
            }
            drawSectionHeader(profitSectionTitle, "📈", Color.rgb(16, 185, 129))
            val netProfitTitle = if (calc.includeWageInProfit) "سود خالص عملیاتی فروشگاه (با احتساب اجرت)" else "سود خالص عملیاتی فروشگاه (فقط سود فروشگاه)"
            val netProfitColor = if (calc.netOperatingProfit >= 0L) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38)
            val netProfitWeightStr = if (calc.netProfitGoldWeightEquivalent >= 0.0) {
                "+ ${PersianFormatters.toPersianDigits(String.format("%.3f", calc.netProfitGoldWeightEquivalent))} گرم طلا"
            } else {
                "- ${PersianFormatters.toPersianDigits(String.format("%.3f", kotlin.math.abs(calc.netProfitGoldWeightEquivalent)))} گرم طلا"
            }
            val netProfitPrefix = if (calc.netOperatingProfit >= 0L) "+ " else ""
            drawDataRow(netProfitTitle, "$netProfitPrefix${PersianFormatters.toPersianDigits(numFmt.format(calc.netOperatingProfit))} تومان", isHighlight = true, valColor = netProfitColor)
            drawDataRow("معادل وزنی سود/زیان خالص عملیاتی (گرم طلای ۱۸)", netProfitWeightStr, valColor = netProfitColor)
            if (calc.voidedInvoicesCount > 0) {
                drawDataRow("سود اولیه کل فاکتورها (۷٪ - قبل از مرجوعی)", "+ ${PersianFormatters.toPersianDigits(numFmt.format(calc.initialProfitTotal))} تومان")
                drawDataRow("درآمد اولیه اجرت ساخت (قبل از مرجوعی)", "+ ${PersianFormatters.toPersianDigits(numFmt.format(calc.initialWageTotal))} تومان")
                val voidedProfitAndWage = calc.voidedProfitTotal + (if (calc.includeWageInProfit) calc.voidedWageTotal else 0L)
                drawDataRow("کسر سود و اجرت طلای مرجوعی (ابطال‌شده)", "- ${PersianFormatters.toPersianDigits(numFmt.format(voidedProfitAndWage))} تومان", valColor = Color.rgb(220, 38, 38))
                drawDataRow("سود و اجرت خالص فروش قطعی (پس از کسر مرجوعی)", "= ${PersianFormatters.toPersianDigits(numFmt.format(calc.profitAmountTotal + (if (calc.includeWageInProfit) calc.wageAmountTotal else 0L)))} تومان", isHighlight = true, valColor = Color.rgb(5, 150, 105))
            } else {
                drawDataRow("سود مصوب فروشگاه (۷٪)", "+ ${PersianFormatters.toPersianDigits(numFmt.format(calc.profitAmountTotal))} تومان (معادل ${PersianFormatters.toPersianDigits(String.format("%.2f", calc.profitGoldWeightEquivalent))} گرم)")
                val wageRowLabel = if (calc.includeWageInProfit) "درآمد حاصل از اجرت ساخت طلا (لحاظ شده در سود)" else "درآمد حاصل از اجرت ساخت طلا (تفکیک شده از سود)"
                drawDataRow(wageRowLabel, "+ ${PersianFormatters.toPersianDigits(numFmt.format(calc.wageAmountTotal))} تومان (میانگین ${PersianFormatters.toPersianDigits(String.format("%.1f", calc.avgWagePercent))}٪)")
            }
            if (calc.accessoriesTotal > 0L) {
                drawDataRow("درآمد حاصل از متعلقات، سنگ و چرم", "+ ${PersianFormatters.toPersianDigits(numFmt.format(calc.accessoriesTotal))} تومان")
            }
            if (calc.discountTotal > 0L) {
                drawDataRow("مجموع تخفیف‌های داده شده به خریداران", "- ${PersianFormatters.toPersianDigits(numFmt.format(calc.discountTotal))} تومان", valColor = Color.rgb(220, 38, 38))
            }
            if (calc.manualAbshodehCount > 0) {
                if (calc.manualAbshodehBurnedExpenseTotal > 0L) {
                    drawDataRow("هزینه سوخت‌شده آبشده (ورود دستی)", "- ${PersianFormatters.toPersianDigits(numFmt.format(calc.manualAbshodehBurnedExpenseTotal))} تومان", valColor = Color.rgb(220, 38, 38))
                }
                if (calc.manualAbshodehMeltingFeeTotal > 0L) {
                    drawDataRow("هزینه ذوب و ری‌گیری آبشده (ورود دستی)", "- ${PersianFormatters.toPersianDigits(numFmt.format(calc.manualAbshodehMeltingFeeTotal))} تومان", valColor = Color.rgb(220, 38, 38))
                }
            }
            drawDataRow("مالیات بر ارزش افزوده قانونی (VAT)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.taxAmountTotal))} تومان", valColor = Color.rgb(217, 119, 6))

            currentY += 10f

            // ================= بخش ۳: تراز نقدینگی و مطالبات =================
            drawSectionHeader("۳. تراز مالی، نقدینگی و وصول مطالبات (Cashflow & Receivables)", "💰", Color.rgb(2, 132, 199))
            if (calc.voidedInvoicesCount > 0) {
                drawDataRow("کل فروش ناخالص اولیه فاکتورها (قبل از مرجوعی)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.totalInitialRevenue))} تومان")
                drawDataRow("کسر مبالغ ابطال و مرجوعی از فروش", "- ${PersianFormatters.toPersianDigits(numFmt.format(calc.voidedRevenueTotal))} تومان", valColor = Color.rgb(220, 38, 38))
                drawDataRow("کل فروش خالص قطعی (پس از کسر مرجوعی)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.totalRevenue))} تومان", isHighlight = true)
            } else {
                drawDataRow("کل فروش ناخالص فاکتورها", "${PersianFormatters.toPersianDigits(numFmt.format(calc.totalRevenue))} تومان", isHighlight = true)
            }
            if (calc.appliedCreditTotal > 0L || calc.creditSurplusRefundedTotal > 0L) {
                drawDataRow("جمع تسویه‌شده فاکتورها (نقد + اعتبار)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.totalCollected))} تومان", isHighlight = true)
                drawDataRow("دریافتی نقد و کارتخوان واقعی", "${PersianFormatters.toPersianDigits(numFmt.format(calc.cashCollectedTotal))} تومان", valColor = Color.rgb(5, 150, 105))
                drawDataRow("کسر از محل اعتبار خرید مشتریان", "${PersianFormatters.toPersianDigits(numFmt.format(calc.appliedCreditTotal))} تومان", valColor = Color.rgb(2, 132, 199))
                if (calc.creditSurplusRefundedTotal > 0L) {
                    drawDataRow("مازاد اعتبار عودت‌داده‌شده به مشتریان", "- ${PersianFormatters.toPersianDigits(numFmt.format(calc.creditSurplusRefundedTotal))} تومان", valColor = Color.rgb(217, 119, 6))
                }
            } else {
                drawDataRow("دریافتی نقد و کارتخوان (تسویه شده)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.totalCollected))} تومان", valColor = Color.rgb(5, 150, 105))
            }
            if (calc.directCreditCashRefundTotal > 0L) {
                drawDataRow("تسویه و عودت مستقیم اعتبار/بیعانه به مشتریان", "- ${PersianFormatters.toPersianDigits(numFmt.format(calc.directCreditCashRefundTotal))} تومان", valColor = Color.rgb(217, 119, 6))
            }
            drawDataRow("مانده طلب و اقساط وصول نشده (بدهی مشتریان)", "${PersianFormatters.toPersianDigits(numFmt.format(calc.totalReceivable))} تومان", valColor = if (calc.totalReceivable > 0L) Color.rgb(220, 38, 38) else Color.rgb(15, 23, 42))
            drawDataRow("نرخ وصول مطالبات و تسویه نقد", "${PersianFormatters.toPersianDigits(String.format("%.1f", calc.collectionRatePercent))} درصد")
            drawDataRow("تفکیک وضعیت فاکتورها", "${PersianFormatters.toPersianDigits(calc.settledInvoicesCount.toString())} تسویه شده | ${PersianFormatters.toPersianDigits(calc.unsettledInvoicesCount.toString())} اقساطی باز")

            // ================= بخش ۴: ترازنامه ذوب مرجوعی‌ها و آبشده حاصله =================
            if (calc.meltBatchesCount > 0) {
                currentY += 10f
                drawSectionHeader("۴. ترازنامه ذوب مرجوعی‌ها و سود/زیان آبشده (Melting Balance)", "🔥", Color.rgb(234, 88, 12))
                drawDataRow("تعداد بوته‌های ذوب و قطعات مرجوعی مبدأ", "${PersianFormatters.toPersianDigits(calc.meltBatchesCount.toString())} بوته (${PersianFormatters.toPersianDigits(calc.meltSourceItemsCount.toString())} قطعه مرجوعی)")
                if (calc.inMeltingBatchesCount > 0) {
                    drawDataRow("طلای معلق در کوره (در حال ذوب)", "${PersianFormatters.toPersianDigits(weightFmt.format(calc.inMeltingWeight750Total))} گرم ۷۵۰ (${PersianFormatters.toPersianDigits(calc.inMeltingBatchesCount.toString())} بوته)", valColor = Color.rgb(234, 88, 12))
                }
                if (calc.completedMeltingBatchesCount > 0) {
                    drawDataRow("وزن ۷۵۰ مرجوعی ارسال‌شده به کوره (تکمیل‌شده)", "${PersianFormatters.toPersianDigits(weightFmt.format(calc.meltInputWeight750Total))} گرم ۷۵۰")
                    drawDataRow("وزن ۷۵۰ شمش آبشده استحصال‌شده (ری‌گیری)", "${PersianFormatters.toPersianDigits(weightFmt.format(calc.meltOutputWeight750Total))} گرم ۷۵۰", isHighlight = true, valColor = Color.rgb(180, 83, 9))
                    val diffSign = if (calc.meltWeightDiff750Total >= 0) "+" else "-"
                    val diffCol = if (calc.meltWeightDiff750Total >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38)
                    drawDataRow("کسری / مازاد وزن و عیار کوره (تغییر خالص ۷۵۰)", "$diffSign ${PersianFormatters.toPersianDigits(weightFmt.format(kotlin.math.abs(calc.meltWeightDiff750Total)))} گرم ۷۵۰", valColor = diffCol)
                    drawDataRow("معادل تغییر مثقالی ذوب (۱۷ / ۱۸ عیار)", "$diffSign ${PersianFormatters.toPersianDigits(String.format("%.3f", kotlin.math.abs(calc.meltWeightDiffMesghal17k)))} مثقال ۱۷ | ${PersianFormatters.toPersianDigits(String.format("%.3f", kotlin.math.abs(calc.meltWeightDiffMesghal18k)))} مثقال ۱۸", valColor = diffCol)
                }
                val nonFeeDrop = calc.meltStoneLossTotal + calc.meltAccessoriesLossTotal + calc.meltPurchaseWageLossTotal
                if (nonFeeDrop > 0L) {
                    val dropDesc = if (calc.meltStoneLossTotal > 0L) "سنگ، متعلقات و اجرت خرید" else "متعلقات و اجرت خرید"
                    drawDataRow("هزینه‌های سوخت‌شده در ذوب ($dropDesc)", "- ${PersianFormatters.toPersianDigits(numFmt.format(nonFeeDrop))} تومان", valColor = Color.rgb(220, 38, 38))
                }
                if (calc.meltFeeTotal > 0L) {
                    drawDataRow("هزینه‌های ذوب و ری‌گیری کارگاه", "- ${PersianFormatters.toPersianDigits(numFmt.format(calc.meltFeeTotal))} تومان", valColor = Color.rgb(220, 38, 38))
                }
                if (calc.completedMeltingBatchesCount > 0) {
                    val wChangeSign = if (calc.meltWeightDiffValueToman >= 0) "+" else "-"
                    val wChangeCol = if (calc.meltWeightDiffValueToman >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38)
                    drawDataRow("تأثیر ریالی تغییر وزن و عیار کوره (به قیمت خرید)", "$wChangeSign ${PersianFormatters.toPersianDigits(numFmt.format(kotlin.math.abs(calc.meltWeightDiffValueToman).toLong()))} تومان", valColor = wChangeCol)
                    val meltPnLSign = if (calc.meltNetProfitOrLossTotal >= 0) "+" else "-"
                    val meltPnLColor = if (calc.meltNetProfitOrLossTotal >= 0) Color.rgb(5, 150, 105) else Color.rgb(220, 38, 38)
                    drawDataRow(
                        if (calc.includeMeltPnLInProfit) "سود/زیان برآوردی عملیات ذوب (لحاظ‌شده در سود خالص)" else "سود/زیان برآوردی عملیات ذوب (مجزا)",
                        "$meltPnLSign ${PersianFormatters.toPersianDigits(numFmt.format(kotlin.math.abs(calc.meltNetProfitOrLossTotal).toLong()))} تومان",
                        isHighlight = true,
                        valColor = meltPnLColor
                    )
                }
            }

            // ================= بخش ۵: اقلام ثبت آزاد (بدون بارکد) لحاظ‌شده در ترازنامه و سود و زیان =================
            if (calc.unbarcodedItems.isNotEmpty()) {
                currentY += 10f
                drawSectionHeader("۵. اقلام ثبت آزاد (بدون بارکد) با شرح عنوان و توضیح", "📝", Color.rgb(109, 40, 217))
                val unbSummaryWeightCoin = buildString {
                    append("${PersianFormatters.toPersianDigits(weightFmt.format(calc.unbarcodedNetWeightTotal))} گرم")
                    if (calc.unbarcodedCoinsCountTotal > 0) {
                        append(" + ${PersianFormatters.toPersianDigits(calc.unbarcodedCoinsCountTotal.toString())} عدد سکه")
                    }
                }
                drawDataRow("تعداد و وزن/سکه اقلام بدون بارکد", "${PersianFormatters.toPersianDigits(calc.unbarcodedItemsCount.toString())} قلم • $unbSummaryWeightCoin", isHighlight = true)
                drawDataRow("جمع اجرت و سود اقلام بدون بارکد", "${PersianFormatters.toPersianDigits(numFmt.format((calc.unbarcodedWageTotal + calc.unbarcodedProfitTotal).toLong()))} تومان", valColor = Color.rgb(5, 150, 105))
                drawDataRow("جمع کل مبلغ اقلام بدون بارکد", "${PersianFormatters.toPersianDigits(numFmt.format(calc.unbarcodedSalesTotal.toLong()))} تومان", isHighlight = true, valColor = Color.rgb(180, 83, 9))

                val descPaint = TextPaint(regularPaint).apply {
                    textSize = 9f
                    color = Color.rgb(71, 85, 105)
                }
                calc.unbarcodedItems.forEachIndexed { idx, uItem ->
                    if ((idx and 15) == 0 && isCancelled()) return null
                    val descLayout = createStaticLayout(uItem.description, descPaint, (rightMargin - leftMargin - 20f).toInt())
                    val itemBoxH = 38f + descLayout.height
                    ensureSpace(itemBoxH + 8f)

                    paint.style = Paint.Style.FILL
                    paint.color = if (idx % 2 == 0) Color.rgb(250, 248, 255) else Color.rgb(255, 255, 255)
                    canvas.drawRoundRect(leftMargin, currentY, rightMargin, currentY + itemBoxH, 5f, 5f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 0.6f
                    paint.color = Color.rgb(196, 181, 253)
                    canvas.drawRoundRect(leftMargin, currentY, rightMargin, currentY + itemBoxH, 5f, 5f, paint)

                    boldPaint.textSize = 9.8f
                    boldPaint.color = Color.rgb(15, 23, 42)
                    val idxLabel = PersianFormatters.toPersianDigits((idx + 1).toString())
                    drawTextRight(canvas, "$idxLabel. ${uItem.title}", rightMargin - 8f, currentY + 14f, boldPaint)

                    val qtyLabel = if (uItem.isStandardCoin) {
                        "${PersianFormatters.toPersianDigits(uItem.count.toString())} عدد سکه"
                    } else {
                        "${PersianFormatters.toPersianDigits(weightFmt.format(uItem.netWeight))} گرم"
                    }
                    boldPaint.textSize = 9.5f
                    boldPaint.color = Color.rgb(109, 40, 217)
                    drawTextLeft(
                        canvas,
                        "$qtyLabel  |  مبلغ: ${PersianFormatters.toPersianDigits(numFmt.format(uItem.finalPrice.toLong()))} ت",
                        leftMargin + 8f,
                        currentY + 14f,
                        boldPaint
                    )

                    regularPaint.textSize = 8.8f
                    regularPaint.color = Color.rgb(71, 85, 105)
                    drawTextRight(
                        canvas,
                        "فاکتور #${PersianFormatters.toPersianDigits(uItem.invoiceNumber)} • ${PersianFormatters.toPersianDigits(uItem.dateShamsi)} • ${uItem.customerName}",
                        rightMargin - 8f,
                        currentY + 28f,
                        regularPaint
                    )
                    drawTextLeft(
                        canvas,
                        "اجرت و سود: ${PersianFormatters.toPersianDigits(numFmt.format((uItem.wageAmount + uItem.profitAmount).toLong()))} ت",
                        leftMargin + 8f,
                        currentY + 28f,
                        regularPaint
                    )

                    canvas.save()
                    canvas.translate(leftMargin + 10f, currentY + 33f)
                    descLayout.draw(canvas)
                    canvas.restore()

                    currentY += itemBoxH + 5f
                }
            }

            // Footer
            drawPageFooter()

            pdfDocument.finishPage(page)

            if (isCancelled()) return null
            writePdfDocumentAtomically(
                context = context,
                pdfDocument = pdfDocument,
                fileName = "ترازنامه_طلا_${AtomicExportFileWriter.uniqueExportToken()}.pdf",
                isCancelled = isCancelled
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildGoldBalancePdfFileAsync(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        calc: GoldBalanceCalculation,
        reportTitle: String = "ترازنامه وزنی طلا و سود و زیان",
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildGoldBalancePdfFile(context, salesInvoices, calc, reportTitle, isCancelled)
    }

    fun shareGoldBalancePdfFile(
        context: Context,
        calc: GoldBalanceCalculation,
        pdfFile: File
    ) {
        sharePdfFile(
            context = context,
            pdfFile = pdfFile,
            subject = "ترازنامه وزنی طلا و صورت سود و زیان - زرنگر",
            shareText = "ترازنامه وزنی و سود و زیان طلا: وزن خالص ${PersianFormatters.toPersianDigits(String.format("%.2f", calc.netGoldWeightTotal))} گرم طلا | سود خالص ${PersianFormatters.formatCurrency(calc.netOperatingProfit)} تومان - زرنگر"
        )
    }

    fun generateAndShareGoldBalancePdf(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        calc: GoldBalanceCalculation,
        reportTitle: String = "ترازنامه وزنی طلا و سود و زیان"
    ) {
        val pdfFile = buildGoldBalancePdfFile(context, salesInvoices, calc, reportTitle)
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در صدور PDF ترازنامه", Toast.LENGTH_LONG).show()
            return
        }
        shareGoldBalancePdfFile(context, calc, pdfFile)
    }

    /**
     * صدور ترازنامه وزنی طلا و صورت سود و زیان به فرمت اکسل (CSV کاملاً استاندارد با UTF-8 BOM)
     */
    fun buildGoldBalanceExcelFile(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        calc: GoldBalanceCalculation,
        reportTitle: String = "ترازنامه وزنی طلا و سود و زیان",
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        return try {
            val cacheDir = File(context.cacheDir, "excel_reports")
            val fileName = "ترازنامه_طلا_زرنگر_${AtomicExportFileWriter.uniqueExportToken()}.csv"

            AtomicExportFileWriter.writeAtomically(
                targetDir = cacheDir,
                fileName = fileName,
                isCancelled = isCancelled
            ) { tempFile ->
                BufferedWriter(OutputStreamWriter(FileOutputStream(tempFile), StandardCharsets.UTF_8), 16 * 1024).use { bw ->

            // UTF-8 BOM
            bw.write("\uFEFF")

            bw.write(escapeCsvCell("عنوان گزارش: $reportTitle"))
            bw.newLine()
            bw.write(escapeCsvCell("تاریخ صدور: ${PersianFormatters.formatPersianDateTime(System.currentTimeMillis())}"))
            bw.newLine()
            bw.write(escapeCsvCell("تعداد فاکتورها: ${calc.invoicesCount} عدد"))
            bw.newLine()
            bw.newLine()

            // جدول ۱: ترازنامه وزنی طلا
            bw.write(escapeCsvCell("--- ۱. ترازنامه وزنی طلا و عیارسنجی (Gold Weight Balance) ---"))
            bw.newLine()
            bw.write(listOf("شاخص وزنی / عیار", "مقدار", "واحد / توضیحات").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("وزن ناخالص کل کالاها", calc.grossWeightTotal.toString(), "گرم").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("کسر سنگ و نگین و ناخالصی", calc.stoneDeductionTotal.toString(), "گرم").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            if (calc.voidedInvoicesCount > 0) {
                bw.write(listOf("طلای مرجوعی و ابطال‌شده (برگشتی به انبار)", "-${calc.voidedNetGoldWeightTotal}", "گرم (${calc.voidedInvoicesCount} فاکتور کسر شده)").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                if (calc.voidedRefundTotal > 0L) {
                    bw.write(listOf("وجوه نقدی/بانکی استردادشده بابت فاکتورهای باطل‌شده", calc.voidedRefundTotal.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                }
                if (calc.voidedCreditIssuedTotal > 0L) {
                    bw.write(listOf("اعتبار خرید ثبت‌شده بابت فاکتورهای باطل‌شده", calc.voidedCreditIssuedTotal.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                }
                if (calc.voidedDebtOffsetTotal > 0L) {
                    bw.write(listOf("تهاتر با مانده بدهی فاکتورهای باطل‌شده (بدون خروج وجه)", calc.voidedDebtOffsetTotal.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                }
            }
            bw.write(listOf("وزن خالص طلای ۱۸ عیار (فروش قطعی)", calc.netGoldWeightTotal.toString(), "گرم (۷۵۰)").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("معادل مثقال طلای ۱۸ عیار", String.format(Locale.US, "%.3f", calc.mesghal18kEquivalent), "مثقال ۱۸ عیار").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("معادل مثقال مظنه ۱۷ عیار بازار", String.format(Locale.US, "%.3f", calc.mesghal17kEquivalent), "مثقال مظنه ۷۰۵").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("میانگین وزنی نرخ فروش هر گرم طلا", calc.weightedAvgPricePerGram.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            if (calc.coinsCountTotal > 0) {
                bw.write(listOf("تعداد مسکوکات استاندارد فروخته‌شده (سکه)", calc.coinsCountTotal.toString(), "عدد").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
            }
            bw.write(listOf("ارزش وزنی طلای خام پایه", calc.rawGoldValueTotal.toString(), "تومان (بدون اجرت و سود)").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.newLine()

            // جدول ۲: صورت سود و زیان
            val csvProfitHeading = if (calc.includeWageInProfit) {
                "--- ۲. صورت سود و زیان عملیاتی طلافروشی (سود فروشگاه + اجرت ساخت) ---"
            } else {
                "--- ۲. صورت سود و زیان عملیاتی طلافروشی (فقط سود فروشگاه) ---"
            }
            bw.write(escapeCsvCell(csvProfitHeading))
            bw.newLine()
            bw.write(listOf("سرفصل مالی", "مبلغ (تومان)", "معادل وزنی یا درصد").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            val csvNetProfitLabel = if (calc.includeWageInProfit) "سود خالص عملیاتی فروشگاه (با احتساب اجرت)" else "سود خالص عملیاتی فروشگاه (فقط سود فروشگاه)"
            bw.write(listOf(csvNetProfitLabel, calc.netOperatingProfit.toString(), "${String.format(Locale.US, "%.3f", calc.netProfitGoldWeightEquivalent)} گرم طلای ۱۸").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("سود مصوب فروشگاه (۷٪)", calc.profitAmountTotal.toString(), "${String.format(Locale.US, "%.2f", calc.profitGoldWeightEquivalent)} گرم طلای ۱۸").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            val csvWageLabel = if (calc.includeWageInProfit) "درآمد حاصل از اجرت ساخت (لحاظ شده در سود)" else "درآمد حاصل از اجرت ساخت (تفکیک شده از سود)"
            bw.write(listOf(csvWageLabel, calc.wageAmountTotal.toString(), "میانگین ${String.format(Locale.US, "%.1f", calc.avgWagePercent)} درصد").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("درآمد متعلقات، سنگ و چرم", calc.accessoriesTotal.toString(), "-").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("مجموع تخفیف‌های مشتریان", calc.discountTotal.toString(), "-").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            if (calc.manualAbshodehCount > 0) {
                bw.write(listOf("هزینه سوخت‌شده آبشده (ورود دستی)", (-calc.manualAbshodehBurnedExpenseTotal).toString(), "${calc.manualAbshodehCount} مورد").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                bw.write(listOf("هزینه ذوب و ری‌گیری آبشده (ورود دستی)", (-calc.manualAbshodehMeltingFeeTotal).toString(), "${calc.manualAbshodehCount} مورد").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
            }
            bw.write(listOf("مالیات بر ارزش افزوده (VAT)", calc.taxAmountTotal.toString(), "-").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.newLine()

            // جدول ۳: تراز نقدینگی و مطالبات
            bw.write(escapeCsvCell("--- ۳. تراز نقدینگی و مطالبات (Cashflow & Receivables) ---"))
            bw.newLine()
            bw.write(listOf("شاخص نقدینگی و بدهی", "مبلغ / تعداد", "توضیحات").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("کل فروش ناخالص فاکتورها", calc.totalRevenue.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("جمع کل تسویه‌شده فاکتورها (نقد + اعتبار)", calc.totalCollected.toString(), "تومان (وصول شده)").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            if (calc.appliedCreditTotal > 0L || calc.creditSurplusRefundedTotal > 0L) {
                bw.write(listOf("دریافتی نقد و کارتخوان واقعی", calc.cashCollectedTotal.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                bw.write(listOf("کسر از محل اعتبار خرید مشتریان", calc.appliedCreditTotal.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                if (calc.creditSurplusRefundedTotal > 0L) {
                    bw.write(listOf("مازاد اعتبار عودت‌داده‌شده به مشتریان", calc.creditSurplusRefundedTotal.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                }
            }
            if (calc.directCreditCashRefundTotal > 0L) {
                bw.write(listOf("تسویه و عودت مستقیم اعتبار/بیعانه به مشتریان", calc.directCreditCashRefundTotal.toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
            }
            bw.write(listOf("مانده طلب و اقساط وصول نشده", calc.totalReceivable.toString(), "تومان (بدهی معوق مشتریان)").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("درصد وصول مطالبات", "${String.format(Locale.US, "%.1f", calc.collectionRatePercent)}%", "نرخ وصولی").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("فاکتورهای تسویه شده کامل", calc.settledInvoicesCount.toString(), "عدد فاکتور").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()
            bw.write(listOf("فاکتورهای اقساطی تسویه نشده", calc.unsettledInvoicesCount.toString(), "عدد فاکتور").joinToString(",") { escapeCsvCell(it) })
            bw.newLine()

            if (calc.meltBatchesCount > 0) {
                bw.newLine()
                bw.write(escapeCsvCell("--- ۴. ترازنامه ذوب تجمیعی مرجوعی‌ها و سود و زیان آبشده (Melting Balance) ---"))
                bw.newLine()
                bw.write(listOf("شاخص ذوب و ری‌گیری", "مقدار", "واحد / توضیحات").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                bw.write(listOf("تعداد بوته‌های ذوب", calc.meltBatchesCount.toString(), "${calc.meltSourceItemsCount} قطعه مرجوعی").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                if (calc.inMeltingBatchesCount > 0) {
                    bw.write(listOf("طلای معلق در کوره (در حال ذوب)", String.format(Locale.US, "%.3f", calc.inMeltingWeight750Total), "گرم ۷۵۰ (${calc.inMeltingBatchesCount} بوته)").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                }
                if (calc.completedMeltingBatchesCount > 0) {
                    bw.write(listOf("وزن ۷۵۰ مرجوعی ارسال‌شده به کوره", String.format(Locale.US, "%.3f", calc.meltInputWeight750Total), "گرم ۷۵۰").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                    bw.write(listOf("وزن ۷۵۰ شمش آبشده حاصله", String.format(Locale.US, "%.3f", calc.meltOutputWeight750Total), "گرم ۷۵۰").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                    bw.write(listOf("کسری / مازاد وزن و عیار کوره", String.format(Locale.US, "%.3f", calc.meltWeightDiff750Total), "گرم ۷۵۰ (${String.format(Locale.US, "%.3f", calc.meltWeightDiffMesghal17k)} مثقال ۱۷)").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                }
                bw.write(listOf("افت ارزش بابت کسر سنگ", calc.meltStoneLossTotal.toLong().toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                bw.write(listOf("افت ارزش بابت متعلقات", calc.meltAccessoriesLossTotal.toLong().toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                bw.write(listOf("اجرت خرید سوخت‌شده", calc.meltPurchaseWageLossTotal.toLong().toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                bw.write(listOf("هزینه‌های ذوب و ری‌گیری کارگاه", calc.meltFeeTotal.toLong().toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                bw.newLine()
                if (calc.completedMeltingBatchesCount > 0) {
                    bw.write(listOf("تأثیر ریالی تغییر وزن و عیار کوره (به قیمت خرید)", calc.meltWeightDiffValueToman.toLong().toString(), "تومان").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                    bw.write(listOf("سود / زیان برآوردی عملیات ذوب", calc.meltNetProfitOrLossTotal.toLong().toString(), if (calc.includeMeltPnLInProfit) "لحاظ شده در سود خالص" else "تفکیک شده").joinToString(",") { escapeCsvCell(it) })
                    bw.newLine()
                }
            }

            if (calc.unbarcodedItems.isNotEmpty()) {
                bw.newLine()
                bw.write(escapeCsvCell("--- ۵. اقلام ثبت آزاد (بدون بارکد) لحاظ‌شده در ترازنامه و سود و زیان ---"))
                bw.newLine()
                bw.write(
                    listOf(
                        "ردیف",
                        "شماره فاکتور",
                        "تاریخ",
                        "نام مشتری",
                        "شرح عنوان",
                        "توضیح",
                        "وزن خالص / تعداد",
                        "اجرت ساخت (تومان)",
                        "سود فروشگاه (تومان)",
                        "مبلغ نهایی (تومان)"
                    ).joinToString(",") { escapeCsvCell(it) }
                )
                bw.newLine()
                calc.unbarcodedItems.forEachIndexed { idx, uItem ->
                    val wOrC = if (uItem.isStandardCoin) "${uItem.count} عدد سکه" else "${String.format(Locale.US, "%.3f", uItem.netWeight)} گرم"
                    bw.write(
                        listOf(
                            (idx + 1).toString(),
                            uItem.invoiceNumber,
                            uItem.dateShamsi,
                            uItem.customerName,
                            uItem.title,
                            uItem.description,
                            wOrC,
                            uItem.wageAmount.toLong().toString(),
                            uItem.profitAmount.toLong().toString(),
                            uItem.finalPrice.toLong().toString()
                        ).joinToString(",") { escapeCsvCell(it) }
                    )
                    bw.newLine()
                }
                val sumWeightCoinCsv = buildString {
                    append("${String.format(Locale.US, "%.3f", calc.unbarcodedNetWeightTotal)} گرم")
                    if (calc.unbarcodedCoinsCountTotal > 0) append(" + ${calc.unbarcodedCoinsCountTotal} سکه")
                }
                bw.write(
                    listOf(
                        "جمع کل",
                        "-",
                        "-",
                        "-",
                        "${calc.unbarcodedItemsCount} قلم بدون بارکد",
                        "-",
                        sumWeightCoinCsv,
                        calc.unbarcodedWageTotal.toLong().toString(),
                        calc.unbarcodedProfitTotal.toLong().toString(),
                        calc.unbarcodedSalesTotal.toLong().toString()
                    ).joinToString(",") { escapeCsvCell(it) }
                )
                bw.newLine()
            }

            bw.flush()
                }
                !isCancelled()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun buildGoldBalanceExcelFileAsync(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        calc: GoldBalanceCalculation,
        reportTitle: String = "ترازنامه وزنی طلا و سود و زیان",
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.IO) {
        buildGoldBalanceExcelFile(context, salesInvoices, calc, reportTitle, isCancelled)
    }

    fun shareGoldBalanceExcelFile(context: Context, csvFile: File) {
        shareSpreadsheetFile(
            context = context,
            file = csvFile,
            mimeType = "text/csv",
            subject = "ترازنامه وزنی طلا و سود و زیان (اکسل) - زرنگر",
            shareText = "فایل اکسل ترازنامه وزنی طلا و صورت سود و زیان صادر شده از اپلیکیشن زرنگر",
            chooserTitle = "ارسال و اشتراک‌گذاری فایل اکسل ترازنامه"
        )
    }

    fun generateAndShareGoldBalanceExcel(
        context: Context,
        salesInvoices: List<com.example.data.db.SalesInvoiceEntity>,
        calc: GoldBalanceCalculation,
        reportTitle: String = "ترازنامه وزنی طلا و سود و زیان"
    ) {
        val file = buildGoldBalanceExcelFile(context, salesInvoices, calc, reportTitle)
        if (file == null) {
            Toast.makeText(context, "خطا در صدور اکسل ترازنامه", Toast.LENGTH_LONG).show()
            return
        }
        shareGoldBalanceExcelFile(context, file)
    }

    private fun escapeCsvCell(text: String): String {
        val clean = text.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\n") || clean.contains("\"")) {
            "\"$clean\""
        } else {
            "\"$clean\""
        }
    }

    /**
     * تولید فایل PDF رسید رسمی عودت وجه و مرجوعی طلا در قطع استاندارد ISO B6 (ابعاد ۱۲۵ در ۱۷۶ میلی‌متر)
     */
    fun buildRefundReceiptPdfFile(
        context: Context,
        receipt: RefundReceipt,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        var sellerLogoBitmap: Bitmap? = null
        return try {
            val baseWidth = 499f
            val baseHeight = 709f
            val leftMargin = 22f
            val rightMargin = 477f

            val pageInfo = PdfDocument.PageInfo.Builder(baseWidth.toInt(), baseHeight.toInt(), 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            val paint = Paint().apply { isAntiAlias = true }
            val borderGreen = Color.rgb(16, 185, 129)
            val darkTextColor = Color.rgb(20, 30, 45)
            val grayTextColor = Color.rgb(100, 115, 135)
            val headerBgColor = Color.rgb(240, 253, 244)

            // 1. Background & Outer Border
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(255, 255, 255)
            canvas.drawRect(0f, 0f, baseWidth, baseHeight, paint)

            val outerBorderPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = borderGreen
            }
            canvas.drawRoundRect(leftMargin, 16f, rightMargin, baseHeight - 16f, 8f, 8f, outerBorderPaint)

            val innerBorderPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 0.6f
                color = Color.rgb(167, 243, 208)
            }
            canvas.drawRoundRect(leftMargin + 3f, 19f, rightMargin - 3f, baseHeight - 19f, 6f, 6f, innerBorderPaint)

            // Header Banner
            val headerTop = 23f
            val headerBottom = 92f
            paint.style = Paint.Style.FILL
            paint.color = headerBgColor
            canvas.drawRoundRect(leftMargin + 4f, headerTop, rightMargin - 4f, headerBottom, 6f, 6f, paint)

            val sellerProfile = SellerProfilePreferences.getProfile(context)
            sellerLogoBitmap = SellerProfilePreferences.getLogoBitmap(context, maxSidePx = 256)
            val storeName = sellerProfile.storeName.ifBlank { "گالری طلا و جواهر" }

            // Store Name & Logo
            if (sellerLogoBitmap != null) {
                drawBitmapInRect(canvas, sellerLogoBitmap, rightMargin - 60f, headerTop + 8f, rightMargin - 12f, headerTop + 56f, 6f)
                val titlePaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 13f
                    typeface = BOLD_TYPEFACE
                    color = borderGreen
                }
                drawTextRight(canvas, storeName, rightMargin - 68f, headerTop + 26f, titlePaint)
                val subTitlePaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 10f
                    typeface = BOLD_TYPEFACE
                    color = darkTextColor
                }
                drawTextRight(canvas, "رسید رسمی عودت وجه و مرجوعی طلا", rightMargin - 68f, headerTop + 44f, subTitlePaint)
            } else {
                val titlePaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 14f
                    typeface = BOLD_TYPEFACE
                    color = borderGreen
                }
                drawTextRight(canvas, storeName, rightMargin - 16f, headerTop + 26f, titlePaint)
                val subTitlePaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 10.5f
                    typeface = BOLD_TYPEFACE
                    color = darkTextColor
                }
                drawTextRight(canvas, "رسید رسمی عودت وجه و مرجوعی طلا", rightMargin - 16f, headerTop + 44f, subTitlePaint)
            }

            // Left Meta Box (Receipt Number & Date & Voided Invoice)
            val metaPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = grayTextColor
            }
            val metaBold = Paint().apply {
                isAntiAlias = true
                textSize = 9f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }
            drawTextLeft(canvas, "شماره رسید: ${PersianFormatters.toPersianDigits(receipt.refundReceiptNumber)}", leftMargin + 14f, headerTop + 22f, metaBold)
            drawTextLeft(canvas, "تاریخ عودت: ${PersianFormatters.toPersianDigits(receipt.dateShamsi)}", leftMargin + 14f, headerTop + 38f, metaPaint)
            drawTextLeft(canvas, "فاکتور مبدا باطل‌شده: #${PersianFormatters.toPersianDigits(receipt.invoiceNumber)}", leftMargin + 14f, headerTop + 54f, metaPaint)

            // Contact info strip (Address & Phone)
            if (sellerProfile.phone.isNotBlank() || sellerProfile.address.isNotBlank()) {
                val contactY = headerBottom - 6f
                val contactPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 7.5f
                    color = Color.rgb(75, 85, 99)
                }
                val contactText = buildString {
                    if (sellerProfile.phone.isNotBlank()) append("تلفن: ${PersianFormatters.toPersianDigits(sellerProfile.phone)}")
                    if (sellerProfile.address.isNotBlank()) {
                        if (isNotEmpty()) append(" | ")
                        append("نشانی: ${sellerProfile.address}")
                    }
                }
                drawTextCenter(canvas, contactText, baseWidth / 2f, contactY, contactPaint)
            }

            var currY = headerBottom + 10f

            // Customer Info Box
            val custBoxH = 26f
            paint.color = Color.rgb(248, 250, 252)
            canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + custBoxH, 4f, 4f, paint)
            val custBorderPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 0.6f
                color = Color.rgb(226, 232, 240)
            }
            canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + custBoxH, 4f, 4f, custBorderPaint)

            val custLabelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = grayTextColor
            }
            val custValuePaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }

            drawTextRight(canvas, "خریدار / متقاضی عودت: ", rightMargin - 12f, currY + 16.5f, custLabelPaint)
            val custNameX = rightMargin - 12f - custLabelPaint.measureText("خریدار / متقاضی عودت: ")
            drawTextRight(canvas, receipt.customerName, custNameX, currY + 16.5f, custValuePaint)

            if (receipt.customerPhone.isNotBlank()) {
                drawTextLeft(canvas, "تلفن همراه: ${PersianFormatters.toPersianDigits(receipt.customerPhone)}", leftMargin + 14f, currY + 16.5f, custValuePaint)
            }

            currY += custBoxH + 10f

            // Table of Returned Gold Items
            val thPaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                typeface = BOLD_TYPEFACE
                color = Color.rgb(255, 255, 255)
            }
            val thBgPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.FILL
                color = borderGreen
            }

            val tableTop = currY
            val thHeight = 20f
            canvas.drawRoundRect(leftMargin + 4f, tableTop, rightMargin - 4f, tableTop + thHeight, 4f, 4f, thBgPaint)

            val c0 = leftMargin + 4f
            val c1 = 60f
            val c2 = 180f
            val c3 = 260f
            val c4 = 320f
            val c5 = 390f
            val c6 = rightMargin - 4f

            drawTextCenter(canvas, "ردیف", (c5 + c6) / 2f, tableTop + 13.5f, thPaint)
            drawTextRight(canvas, "شرح اقلام طلای مرجوعی", c5 - 8f, tableTop + 13.5f, thPaint)
            drawTextCenter(canvas, "بارکد قطعه", (c3 + c4) / 2f, tableTop + 13.5f, thPaint)
            drawTextCenter(canvas, "عیار", (c2 + c3) / 2f, tableTop + 13.5f, thPaint)
            drawTextCenter(canvas, "وزن خالص", (c1 + c2) / 2f, tableTop + 13.5f, thPaint)
            drawTextCenter(canvas, "مبلغ قلم (تومان)", (c0 + c1) / 2f, tableTop + 13.5f, thPaint)

            currY += thHeight

            val tdText = Paint().apply {
                isAntiAlias = true
                textSize = 8.2f
                color = darkTextColor
            }
            val tdBold = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }
            val rowLinePaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 0.5f
                color = Color.rgb(226, 232, 240)
            }

            receipt.returnedItems.forEachIndexed { idx, item ->
                val rowH = 19f
                paint.color = if (idx % 2 == 0) Color.rgb(255, 255, 255) else Color.rgb(249, 250, 251)
                canvas.drawRect(c0, currY, c6, currY + rowH, paint)
                canvas.drawLine(c0, currY + rowH, c6, currY + rowH, rowLinePaint)

                val rowMidY = currY + 12.5f
                drawTextCenter(canvas, PersianFormatters.toPersianDigits((idx + 1).toString()), (c5 + c6) / 2f, rowMidY, tdText)
                drawTextRight(canvas, item.title, c5 - 8f, rowMidY, tdBold)
                drawTextCenter(canvas, PersianFormatters.toPersianDigits(item.barcode.ifBlank { "-" }), (c3 + c4) / 2f, rowMidY, tdText)
                drawTextCenter(canvas, PersianFormatters.toPersianDigits(item.carat.toString()), (c2 + c3) / 2f, rowMidY, tdText)
                drawTextCenter(canvas, "${PersianFormatters.formatWeight(item.netWeight)} گ", (c1 + c2) / 2f, rowMidY, tdBold)
                drawTextCenter(canvas, PersianFormatters.formatCurrency(item.finalPrice), (c0 + c1) / 2f, rowMidY, tdBold)

                currY += rowH
            }

            val tableBorderPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = Color.rgb(203, 213, 225)
            }
            canvas.drawRect(c0, tableTop, c6, currY, tableBorderPaint)

            currY += 12f

            val returnedItemsSum = receipt.returnedItems.sumOf { it.finalPrice }
            val resolvedOffsetAmt = receipt.resolveDebtOffsetAmount(returnedItemsSum)
            val isDebtOffsetReceipt = receipt.isDebtOffsetOnly
            val isStoreCreditReceipt = receipt.isStoreCredit

            // Total Refund / Offset / Credit Banner
            val totalBannerH = 34f
            paint.style = Paint.Style.FILL
            paint.color = when {
                isDebtOffsetReceipt -> Color.rgb(238, 242, 255)
                isStoreCreditReceipt -> Color.rgb(255, 251, 235)
                else -> Color.rgb(236, 253, 245)
            }
            canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + totalBannerH, 6f, 6f, paint)

            val bannerAccentColor = when {
                isDebtOffsetReceipt -> Color.rgb(79, 70, 229)
                isStoreCreditReceipt -> Color.rgb(217, 119, 6)
                else -> borderGreen
            }
            val totalBorderPaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
                color = bannerAccentColor
            }
            canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + totalBannerH, 6f, 6f, totalBorderPaint)

            val totalLabelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 10f
                typeface = BOLD_TYPEFACE
                color = when {
                    isDebtOffsetReceipt -> Color.rgb(55, 48, 163)
                    isStoreCreditReceipt -> Color.rgb(146, 64, 14)
                    else -> Color.rgb(6, 95, 70)
                }
            }
            val totalValPaint = Paint().apply {
                isAntiAlias = true
                textSize = 13f
                typeface = BOLD_TYPEFACE
                color = bannerAccentColor
            }
            val bannerTitleText = when {
                isDebtOffsetReceipt -> "مبلغ تهاترشده با مانده بدهی (بدون خروج وجه):"
                isStoreCreditReceipt -> "مبلغ اعتبار خرید ثبت‌شده در پرونده مشتری:"
                else -> "مبلغ کل عودت داده شده به مشتری:"
            }
            val bannerAmountValue = if (isDebtOffsetReceipt) resolvedOffsetAmt else receipt.refundAmount
            drawTextRight(canvas, bannerTitleText, rightMargin - 16f, currY + 21f, totalLabelPaint)
            drawTextLeft(canvas, "${PersianFormatters.formatCurrency(bannerAmountValue)} تومان", leftMargin + 16f, currY + 22f, totalValPaint)

            currY += totalBannerH + 12f

            // Detailed Payment / Refund Breakdown Section
            val breakLabelPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9.5f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }
            val breakdownHeaderText = when {
                isDebtOffsetReceipt -> "جزئیات تهاتر با مانده بدهی فاکتور:"
                isStoreCreditReceipt -> "جزئیات ثبت اعتبار خرید در پرونده مشتری:"
                else -> "مشخصات واریز و تفکیک نحوه استرداد وجه به خریدار:"
            }
            drawTextRight(canvas, breakdownHeaderText, rightMargin - 8f, currY + 10f, breakLabelPaint)

            currY += 18f

            val breakLinePaint = Paint().apply {
                isAntiAlias = true
                textSize = 8.5f
                color = darkTextColor
            }

            val isSourcesMode = receipt.paymentSources.isNotEmpty()
            val isCombined = receipt.refundMethod == "COMBINED" || receipt.paymentSources.size > 1

            if (isSourcesMode) {
                val breakdownItems = mutableListOf<String>()
                receipt.paymentSources.forEachIndexed { idx, src ->
                    val originStr = if (src.sourceType == "STORE_ACCOUNT") {
                        "از مبدا: ${src.storeBankTitle.ifBlank { "حساب بانکی فروشگاه" }}"
                    } else {
                        "از مبدا: شخص ثالث (${src.thirdPartyPayerName.ifBlank { "شخص ثالث" }})${if (src.thirdPartyDate.isNotBlank()) " مورخ ${PersianFormatters.toPersianDigits(src.thirdPartyDate)}" else ""}"
                    }
                    val destStr = when (src.destinationType) {
                        "CARD" -> "واریز به کارت خریدار: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                        "ACCOUNT" -> "واریز به حساب خریدار: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                        "SHABA" -> "واریز به شبا: ${PersianFormatters.toPersianDigits(src.targetCustomerAccount)}"
                        else -> "پرداخت نقدی در صندوق"
                    }
                    val prefix = if (receipt.paymentSources.size > 1) "${PersianFormatters.toPersianDigits((idx + 1).toString())}. " else "• "
                    breakdownItems.add("$prefix$originStr ⟵ مبلغ: ${PersianFormatters.formatCurrency(src.amount)} تومان ($destStr)")
                }

                val boxH = maxOf(40f, (breakdownItems.size * 18f) + 16f)
                paint.color = Color.rgb(249, 250, 251)
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + boxH, 6f, 6f, paint)
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + boxH, 6f, 6f, custBorderPaint)

                breakdownItems.forEachIndexed { index, text ->
                    drawTextRight(canvas, text, rightMargin - 16f, currY + 16f + (index * 17f), breakLinePaint)
                }
                currY += boxH + 8f
            } else if (isCombined) {
                // پرداخت ترکیبی
                val breakdownItems = mutableListOf<String>()
                if (receipt.cardRefundAmount > 0) {
                    val cardStr = if (receipt.customerCardNumber.isNotBlank()) "به شماره کارت: ${PersianFormatters.toPersianDigits(receipt.customerCardNumber)}" else ""
                    val bankStr = if (receipt.customerBankName.isNotBlank()) "(بانک ${receipt.customerBankName})" else ""
                    breakdownItems.add("• واریز به کارت: ${PersianFormatters.formatCurrency(receipt.cardRefundAmount)} تومان $cardStr $bankStr".trim())
                }
                if (receipt.accountRefundAmount > 0) {
                    val accStr = if (receipt.customerAccountNumber.isNotBlank()) "به شماره حساب: ${PersianFormatters.toPersianDigits(receipt.customerAccountNumber)}" else ""
                    val bankStr = if (receipt.customerBankName.isNotBlank()) "(بانک ${receipt.customerBankName})" else ""
                    breakdownItems.add("• واریز به حساب: ${PersianFormatters.formatCurrency(receipt.accountRefundAmount)} تومان $accStr $bankStr".trim())
                }
                if (receipt.shabaRefundAmount > 0) {
                    val shabaStr = if (receipt.customerShebaNumber.isNotBlank()) "به شماره شبا: ${PersianFormatters.toPersianDigits(receipt.customerShebaNumber)}" else ""
                    breakdownItems.add("• واریز به شبا: ${PersianFormatters.formatCurrency(receipt.shabaRefundAmount)} تومان $shabaStr".trim())
                }
                if (receipt.cashRefundAmount > 0) {
                    breakdownItems.add("• پرداخت نقدی در صندوق: ${PersianFormatters.formatCurrency(receipt.cashRefundAmount)} تومان")
                }
                if (receipt.creditRefundAmount > 0) {
                    breakdownItems.add("• بستانکاری و اعتبار خرید: ${PersianFormatters.formatCurrency(receipt.creditRefundAmount)} تومان")
                }

                val boxH = maxOf(48f, (breakdownItems.size * 18f) + 16f)
                paint.color = Color.rgb(249, 250, 251)
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + boxH, 6f, 6f, paint)
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + boxH, 6f, 6f, custBorderPaint)

                breakdownItems.forEachIndexed { index, text ->
                    drawTextRight(canvas, text, rightMargin - 16f, currY + 16f + (index * 17f), breakLinePaint)
                }
                currY += boxH + 8f
            } else {
                // روش تکی
                val methodTitle = when (receipt.refundMethod) {
                    "CARD_TO_CARD" -> "کارت به کارت"
                    "PAYA_SATNA" -> "پایا / ساتنا"
                    "ACCOUNT_TRANSFER" -> "واریز به شماره حساب"
                    "CASH" -> "پرداخت نقدی در صندوق"
                    com.example.data.model.RefundReceipt.METHOD_DEBT_OFFSET -> "تهاتر با مانده بدهی فاکتور (بدون خروج وجه)"
                    com.example.data.model.RefundReceipt.METHOD_STORE_CREDIT -> "اعتبار خرید در فروشگاه"
                    else -> receipt.refundMethod.ifBlank { "نامشخص" }
                }

                val singleItems = mutableListOf<String>()
                singleItems.add("روش تسویه مرجوعی: $methodTitle")
                if (receipt.debtOffsetAmount > 0L) {
                    singleItems.add("مبلغ کسر و تهاتر از مانده بدهی فاکتور: ${PersianFormatters.formatCurrency(receipt.debtOffsetAmount)} تومان")
                }
                if (receipt.customerCardNumber.isNotBlank()) {
                    singleItems.add("شماره کارت خریدار: ${PersianFormatters.toPersianDigits(receipt.customerCardNumber)}")
                }
                if (receipt.customerAccountNumber.isNotBlank()) {
                    singleItems.add("شماره حساب خریدار: ${PersianFormatters.toPersianDigits(receipt.customerAccountNumber)}")
                }
                if (receipt.customerShebaNumber.isNotBlank()) {
                    singleItems.add("شماره شبا: ${PersianFormatters.toPersianDigits(receipt.customerShebaNumber)}")
                }
                if (receipt.customerBankName.isNotBlank()) {
                    singleItems.add("بانک مقصد: ${receipt.customerBankName}")
                }

                val boxH = (singleItems.size * 17f) + 12f
                paint.color = Color.rgb(249, 250, 251)
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + boxH, 6f, 6f, paint)
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + boxH, 6f, 6f, custBorderPaint)

                singleItems.forEachIndexed { index, text ->
                    drawTextRight(canvas, text, rightMargin - 16f, currY + 16f + (index * 17f), breakLinePaint)
                }
                currY += boxH + 8f
            }

            // Tracking code and notes
            if (receipt.trackingCode.isNotBlank() || receipt.notes.isNotBlank()) {
                val extraLines = mutableListOf<String>()
                if (receipt.trackingCode.isNotBlank()) {
                    extraLines.add("کد پیگیری تراکنش بانکی: ${PersianFormatters.toPersianDigits(receipt.trackingCode)}")
                }
                if (receipt.notes.isNotBlank()) {
                    extraLines.add("علت ابطال و مرجوعی: ${receipt.notes}")
                }
                val extraBoxH = (extraLines.size * 16f) + 10f
                paint.color = Color.rgb(255, 251, 235)
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + extraBoxH, 4f, 4f, paint)
                val noteBorder = Paint().apply {
                    isAntiAlias = true
                    style = Paint.Style.STROKE
                    strokeWidth = 0.5f
                    color = Color.rgb(252, 211, 77)
                }
                canvas.drawRoundRect(leftMargin + 4f, currY, rightMargin - 4f, currY + extraBoxH, 4f, 4f, noteBorder)

                extraLines.forEachIndexed { idx, txt ->
                    drawTextRight(canvas, txt, rightMargin - 14f, currY + 14f + (idx * 16f), breakLinePaint)
                }
                currY += extraBoxH + 12f
            }

            // Signatures Section (Near bottom)
            val signY = baseHeight - 65f
            val signLinePaint = Paint().apply {
                isAntiAlias = true
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
                color = Color.rgb(160, 174, 192)
            }
            val signTextPaint = Paint().apply {
                isAntiAlias = true
                textSize = 9f
                typeface = BOLD_TYPEFACE
                color = darkTextColor
            }

            // Right signature
            canvas.drawLine(rightMargin - 140f, signY - 12f, rightMargin - 10f, signY - 12f, signLinePaint)
            drawTextCenter(canvas, "امضاء و مهر فروشگاه", rightMargin - 75f, signY, signTextPaint)

            // Left signature
            canvas.drawLine(leftMargin + 10f, signY - 12f, leftMargin + 140f, signY - 12f, signLinePaint)
            drawTextCenter(canvas, "امضاء و رسید دریافت وجه توسط خریدار", leftMargin + 75f, signY, signTextPaint)

            // Footer
            val footerPaint = Paint().apply {
                isAntiAlias = true
                textSize = 7.5f
                color = Color.rgb(120, 135, 155)
            }
            drawTextCenter(canvas, "زرنگر؛ سامانه هوشمند و تخصصی محاسبات و صدور فاکتور رسمی طلا و جواهر", baseWidth / 2f, baseHeight - 24f, footerPaint)

            pdfDocument.finishPage(page)

            if (isCancelled()) return null
            val safeCustomerName = receipt.customerName.replace(" ", "_").ifBlank { "مشتری" }
            val fileName = "رسید_عودت_وجه_${safeCustomerName}_${receipt.refundReceiptNumber}_${AtomicExportFileWriter.uniqueExportToken()}.pdf"
            writePdfDocumentAtomically(context, pdfDocument, fileName, isCancelled = isCancelled)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            sellerLogoBitmap?.takeIf { !it.isRecycled }?.recycle()
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun buildRefundReceiptPdfFileAsync(
        context: Context,
        receipt: RefundReceipt,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        buildRefundReceiptPdfFile(context, receipt, isCancelled)
    }

    fun shareRefundReceiptPdfFile(
        context: Context,
        receipt: RefundReceipt,
        pdfFile: File
    ) {
        sharePdfFile(
            context = context,
            pdfFile = pdfFile,
            subject = "رسید رسمی عودت وجه طلا - ${receipt.customerName}",
            shareText = "رسید رسمی عودت وجه و مرجوعی طلا به نام ${receipt.customerName} به مبلغ ${PersianFormatters.formatCurrency(receipt.refundAmount)} تومان",
            chooserTitle = "ارسال رسید عودت وجه طلا (PDF)"
        )
    }

    fun printRefundReceiptPdfFile(
        context: Context,
        receipt: RefundReceipt,
        pdfFile: File
    ) {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? android.print.PrintManager
            if (printManager != null) {
                val b6MediaSize = android.print.PrintAttributes.MediaSize.ISO_B6
                val printAttributes = android.print.PrintAttributes.Builder()
                    .setMediaSize(b6MediaSize)
                    .setColorMode(android.print.PrintAttributes.COLOR_MODE_COLOR)
                    .setMinMargins(android.print.PrintAttributes.Margins.NO_MARGINS)
                    .build()

                val jobName = "رسید_عودت_${receipt.refundReceiptNumber}"
                val adapter = PdfPrintDocumentAdapter(pdfFile, jobName, pageCount = 1)
                printManager.print(jobName, adapter, printAttributes)
            } else {
                Toast.makeText(context, "سرویس چاپ روی این دستگاه در دسترس نیست", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "خطا در ارسال به چاپگر: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    /**
     * اشتراک‌گذاری فایل PDF رسید رسمی عودت وجه
     */
    fun generateAndShareRefundReceiptPdf(
        context: Context,
        receipt: RefundReceipt
    ) {
        val pdfFile = buildRefundReceiptPdfFile(context, receipt)
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در تولید فایل PDF رسید عودت", Toast.LENGTH_LONG).show()
            return
        }
        shareRefundReceiptPdfFile(context, receipt, pdfFile)
    }

    /**
     * چاپ مستقیم رسید رسمی عودت وجه با سیستم پرینت اندروید روی قطع استاندارد ISO B6
     */
    fun printRefundReceiptDirectly(
        context: Context,
        receipt: RefundReceipt
    ) {
        val pdfFile = buildRefundReceiptPdfFile(context, receipt)
        if (pdfFile == null) {
            Toast.makeText(context, "خطا در تولید فایل PDF رسید عودت", Toast.LENGTH_LONG).show()
            return
        }
        printRefundReceiptPdfFile(context, receipt, pdfFile)
    }
}
