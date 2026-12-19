package com.example.data.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets

/**
 * ابزار خروجی رسمی گزارش کالاهای راکد و سرمایه راکد زرنگار (INV-03C).
 *
 * - **PDF**: فارسی RTL، صفحه‌بندی A4 بدون برش یا هم‌پوشانی، دارای هدر کامل، خلاصه مالی، جدول اقلام و شماره صفحه.
 * - **CSV سازگار با Excel**: با BOM UTF-8، جداکننده کاما، نقل‌قول RFC-4180 و خنثی‌سازی Formula Injection.
 */
object InventoryDormancyExportUtil {

    private val NUMERIC_SAFE_REGEX = Regex("^-?\\d+(\\.\\d+)?$")

    /**
     * خنثی‌سازی Formula Injection برای Excel / LibreOffice / Google Sheets.
     * مقادیر متنی که با `=`, `+`, `-`, `@`, `\t`, `\r` شروع شوند با آپاستروف (`'`) محافظت می‌شوند.
     */
    fun escapeCsvCell(raw: String, isNumeric: Boolean = false): String {
        val cleaned = raw.replace("\r\n", " ").replace("\n", " ").replace("\r", " ")
        val neutralized = if (!isNumeric && cleaned.isNotEmpty()) {
            val first = cleaned[0]
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t') {
                "'$cleaned"
            } else cleaned
        } else cleaned
        val escaped = neutralized.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun buildCsvContent(
        report: InventoryDormancyReport,
        items: List<DormantPartRecord>,
        reportDateText: String
    ): String {
        val sb = StringBuilder(items.size * 180 + 512)
        sb.appendLine(
            listOf(
                "گزارش کالاهای راکد و سرمایه راکد زرنگار",
                "بازه رکود: ${report.preset.labelFa}",
                "تاریخ تنظیم: $reportDateText",
                "تعداد راکد: ${report.dormantItemCount}",
                "کل موجودی قابل فروش: ${report.totalSellableItemCount}"
            ).joinToString(",") { escapeCsvCell(it) }
        )
        sb.appendLine(
            listOf(
                "جمع بهای تمام‌شده راکد (تومان)",
                report.dormantCostBasisToman?.let { amt ->
                    if (report.hasIncompleteDormantCostData) "$amt (اطلاعات ناقص)" else amt.toString()
                } ?: "نامشخص",
                "درصد سرمایه راکد (بهای تمام‌شده)",
                report.dormantCostPercent?.toString() ?: "نامشخص (اطلاعات ناقص)",
                "جمع ارزش روز راکد (تومان)",
                report.dormantMarketValueToman?.let { amt ->
                    if (report.dormantMissingMarketCount > 0) "$amt (اطلاعات ناقص)" else amt.toString()
                } ?: "نامشخص",
                "درصد سرمایه راکد (ارزش روز)",
                report.dormantMarketPercent?.toString() ?: "نامشخص (اطلاعات ناقص)"
            ).joinToString(",") { escapeCsvCell(it) }
        )
        sb.appendLine()

        val headers = listOf(
            "ردیف",
            "عنوان کالا",
            "بارکد",
            "نوع/دسته",
            "عیار",
            "موقعیت",
            "تعداد",
            "وزن خالص (گرم)",
            "مدت رکود (روز)",
            "تاریخ مبنا",
            "دلیل مبنا",
            "بهای تمام‌شده (تومان)",
            "وضعیت بهای تمام‌شده",
            "ارزش روز بازار (تومان)"
        )
        sb.appendLine(headers.joinToString(",") { escapeCsvCell(it) })

        items.forEachIndexed { idx, rec ->
            val row = listOf(
                escapeCsvCell((idx + 1).toString(), isNumeric = true),
                escapeCsvCell(rec.item.title),
                escapeCsvCell(rec.item.barcode),
                escapeCsvCell(rec.item.goldType),
                escapeCsvCell(if (rec.item.carat > 0) rec.item.carat.toString() else "", isNumeric = rec.item.carat > 0),
                escapeCsvCell(rec.item.location),
                escapeCsvCell(rec.unitCount.toString(), isNumeric = true),
                escapeCsvCell(
                    if (rec.isStandardBankCoin) "" else String.format(java.util.Locale.US, "%.3f", rec.effectiveNetWeight),
                    isNumeric = !rec.isStandardBankCoin
                ),
                escapeCsvCell(rec.dormancyDays?.toString() ?: "نامشخص", isNumeric = rec.dormancyDays != null),
                escapeCsvCell(rec.anchorDateShamsi),
                escapeCsvCell(rec.anchorType.labelFa),
                escapeCsvCell(rec.costBasisToman?.toString() ?: "نامشخص", isNumeric = rec.costBasisToman != null),
                escapeCsvCell(rec.costBasisStatus),
                escapeCsvCell(rec.marketValueToman?.toString() ?: "نامشخص", isNumeric = rec.marketValueToman != null)
            )
            sb.appendLine(row.joinToString(","))
        }
        return sb.toString()
    }

    suspend fun exportToExcelCsvAsync(
        context: Context,
        report: InventoryDormancyReport,
        items: List<DormantPartRecord>,
        reportDateText: String,
        isCancelled: () -> Boolean = { false }
    ): File {
        if (isCancelled()) throw CancellationException("Export cancelled")
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "zarnegar_dormancy_${report.preset.days}d_${System.currentTimeMillis()}.csv")
        val csv = buildCsvContent(report, items, reportDateText)
        if (isCancelled()) throw CancellationException("Export cancelled")

        FileOutputStream(file).use { fos ->
            // UTF-8 BOM برای نمایش صحیح حروف فارسی در Microsoft Excel
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.write(csv)
                writer.flush()
            }
        }
        return file
    }

    suspend fun exportToPdfAsync(
        context: Context,
        report: InventoryDormancyReport,
        items: List<DormantPartRecord>,
        reportDateText: String,
        isCancelled: () -> Boolean = { false }
    ): File {
        if (isCancelled()) throw CancellationException("Export cancelled")
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "zarnegar_dormancy_${report.preset.days}d_${System.currentTimeMillis()}.pdf")

        // صفحه A4 افقی (842 x 595 pt) برای نمایش خوانای ستون‌های فارسی بدون برش یا هم‌پوشانی
        val pageWidth = 842
        val pageHeight = 595
        val margin = 28f
        val contentWidth = pageWidth - margin * 2

        val document = PdfDocument()
        try {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 30, 48)
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(65, 78, 98)
                textSize = 9.5f
                textAlign = Paint.Align.RIGHT
            }
            val headerBgPaint = Paint().apply { color = Color.rgb(241, 245, 249) }
            val accentPaint = Paint().apply { color = Color.rgb(212, 160, 23) }
            val borderPaint = Paint().apply {
                color = Color.rgb(203, 213, 225)
                strokeWidth = 0.8f
                style = Paint.Style.STROKE
            }
            val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(15, 23, 42)
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textSize = 8f
                textAlign = Paint.Align.RIGHT
            }

            // عرض ستون‌ها از راست به چپ (مجموع = 786pt)
            val cols = listOf(
                "ردیف" to 32f,
                "عنوان کالا" to 132f,
                "بارکد" to 82f,
                "موقعیت" to 66f,
                "تعداد" to 38f,
                "وزن خالص" to 58f,
                "رکود" to 52f,
                "مبنا" to 72f,
                "بهای تمام‌شده" to 122f,
                "ارزش روز بازار" to 132f
            )

            val rowHeight = 20f
            val firstPageTop = 122f
            val nextPageTop = 64f
            val bottomLimit = pageHeight - 36f

            val chunked = mutableListOf<List<Pair<Int, DormantPartRecord>>>()
            var cursor = 0
            while (cursor < items.size || chunked.isEmpty()) {
                val maxRows = if (chunked.isEmpty()) {
                    ((bottomLimit - firstPageTop - rowHeight) / rowHeight).toInt().coerceAtLeast(1)
                } else {
                    ((bottomLimit - nextPageTop - rowHeight) / rowHeight).toInt().coerceAtLeast(1)
                }
                val end = (cursor + maxRows).coerceAtMost(items.size)
                val slice = (cursor until end).map { i -> (i + 1) to items[i] }
                chunked.add(slice)
                cursor = end
                if (items.isEmpty()) break
            }

            val totalPages = chunked.size
            chunked.forEachIndexed { pageIndex, rows ->
                if (isCancelled()) throw CancellationException("Export cancelled")
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas

                val rightEdge = pageWidth - margin
                canvas.drawRect(margin, 20f, rightEdge, 23f, accentPaint)
                canvas.drawText("گزارش کالاهای راکد و سرمایه راکد زرنگار", rightEdge, 42f, titlePaint)
                canvas.drawText(
                    "بازه: ${report.preset.labelFa}  |  تاریخ: $reportDateText",
                    rightEdge,
                    58f,
                    metaPaint
                )

                var y = if (pageIndex == 0) {
                    canvas.drawRect(margin, 68f, rightEdge, 112f, headerBgPaint)
                    canvas.drawRect(margin, 68f, rightEdge, 112f, borderPaint)
                    val costTag = if (report.hasIncompleteDormantCostData && report.dormantCostBasisToman != null) " (اطلاعات ناقص)" else ""
                    val mktTag = if (report.dormantMissingMarketCount > 0 && report.dormantMarketValueToman != null) " (اطلاعات ناقص)" else ""
                    val costTxt = report.dormantCostBasisToman?.let { "${PersianFormatters.formatCurrency(it)} تومان$costTag" } ?: "نامشخص"
                    val mktTxt = report.dormantMarketValueToman?.let { "${PersianFormatters.formatCurrency(it)} تومان$mktTag" } ?: "نامشخص"
                    val costPctTxt = InventoryDormancyUtil.formatPercentFa(report.dormantCostPercent)
                    val mktPctTxt = InventoryDormancyUtil.formatPercentFa(report.dormantMarketPercent)
                    canvas.drawText(
                        "اقلام راکد: ${PersianFormatters.toPersianDigits(report.dormantItemCount.toString())} از ${PersianFormatters.toPersianDigits(report.totalSellableItemCount.toString())} قابل فروش   |   وزن کل راکد (بدون سکه بانکی): ${PersianFormatters.formatWeight(report.dormantTotalNetWeight)} گرم",
                        rightEdge - 10f,
                        86f,
                        metaPaint
                    )
                    canvas.drawText(
                        "بهای تمام‌شده: $costTxt ($costPctTxt)   |   ارزش روز: $mktTxt ($mktPctTxt)",
                        rightEdge - 10f,
                        103f,
                        metaPaint
                    )
                    firstPageTop
                } else {
                    nextPageTop
                }

                // رسم هدر جدول
                canvas.drawRect(margin, y, rightEdge, y + rowHeight, headerBgPaint)
                canvas.drawRect(margin, y, rightEdge, y + rowHeight, borderPaint)
                var xRight = rightEdge
                cols.forEach { (label, w) ->
                    canvas.drawText(label, xRight - 4f, y + 13.5f, thPaint)
                    xRight -= w
                    canvas.drawLine(xRight, y, xRight, y + rowHeight, borderPaint)
                }
                y += rowHeight

                if (rows.isEmpty()) {
                    canvas.drawRect(margin, y, rightEdge, y + rowHeight, borderPaint)
                    canvas.drawText("هیچ کالای راکدی در این بازه ثبت نشده است.", rightEdge - 10f, y + 13.5f, cellPaint)
                } else {
                    rows.forEachIndexed { localIdx, (rowNum, rec) ->
                        if (localIdx % 2 == 1) {
                            canvas.drawRect(margin, y, rightEdge, y + rowHeight, Paint().apply { color = Color.rgb(248, 250, 252) })
                        }
                        canvas.drawRect(margin, y, rightEdge, y + rowHeight, borderPaint)
                        val values = listOf(
                            PersianFormatters.toPersianDigits(rowNum.toString()),
                            truncateText(rec.item.title, 22),
                            truncateText(rec.item.barcode, 15),
                            truncateText(rec.item.location, 12),
                            PersianFormatters.toPersianDigits(rec.unitCount.toString()),
                            if (rec.isStandardBankCoin) "—" else "${PersianFormatters.formatWeight(rec.effectiveNetWeight)}g",
                            rec.dormancyDays?.let { "${PersianFormatters.toPersianDigits(it.toString())} روز" } ?: "نامشخص",
                            rec.anchorDateShamsi,
                            rec.costBasisToman?.let { "${PersianFormatters.formatCurrency(it)}" } ?: "نامشخص",
                            rec.marketValueToman?.let { "${PersianFormatters.formatCurrency(it)}" } ?: "نامشخص"
                        )
                        var cx = rightEdge
                        cols.forEachIndexed { ci, (_, w) ->
                            canvas.drawText(values[ci], cx - 4f, y + 13.5f, cellPaint)
                            cx -= w
                            canvas.drawLine(cx, y, cx, y + rowHeight, borderPaint)
                        }
                        y += rowHeight
                    }
                }

                // پاورقی شماره صفحه
                canvas.drawText(
                    "صفحه ${PersianFormatters.toPersianDigits((pageIndex + 1).toString())} از ${PersianFormatters.toPersianDigits(totalPages.toString())}",
                    margin + 75f,
                    pageHeight - 14f,
                    metaPaint
                )

                document.finishPage(page)
            }

            if (isCancelled()) throw CancellationException("Export cancelled")
            FileOutputStream(file).use { out ->
                document.writeTo(out)
                out.flush()
            }
        } finally {
            document.close()
        }
        return file
    }

    private fun truncateText(text: String, maxChars: Int): String {
        val t = text.trim()
        return if (t.length <= maxChars) t else t.take(maxChars - 1) + "…"
    }
}
