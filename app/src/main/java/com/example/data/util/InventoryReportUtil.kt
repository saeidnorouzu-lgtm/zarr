package com.example.data.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.ui.components.PersianFormatters
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Locale

object InventoryReportUtil {

    data class ComputedInventoryReport(
        val allItems: List<GoldItemEntity>,
        val filteredItems: List<GoldItemEntity>,
        val bestSellingTitles: List<Pair<String, Int>>,
        val worstSellingItems: List<GoldItemEntity>,
        val totalAvailableWeight: Double,
        val totalAvailableCount: Int,
        val totalSoldCount: Int,
        val availableYears: List<Int>,
        val includeInactive: Boolean = false,
        val inactiveCount: Int = 0,
        val inactiveWeight: Double = 0.0,
        val returnedCount: Int = 0,
        val returnedWeight: Double = 0.0,
        val inRepairOrMeltingCount: Int = 0,
        val inRepairOrMeltingWeight: Double = 0.0
    )

    fun resolveInvoiceJalaliDate(invoice: SalesInvoiceEntity): PersianFormatters.JalaliDate? {
        return PersianFormatters.parseShamsiDateTriple(invoice.dateShamsi)
            ?: PersianFormatters.timestampToJalali(invoice.timestamp)
    }

    /**
     * محاسبه جامع گزارش موجودی انبار و تحلیل فروش با اعمال دقیق فیلتر تاریخ شمسی
     * به‌صورت پیش‌فرض فقط اقلام فعال و قابل فروش محاسبه می‌شوند؛ اقلام غیرفعال، مرجوعی و در تعمیر/کوره به‌طور مجزا شمارش می‌شوند.
     */
    fun buildInventoryReport(
        allItems: List<GoldItemEntity>,
        allInvoices: List<SalesInvoiceEntity>,
        dateFilter: Triple<Int, Int, Int>?,
        applyFilter: Boolean = false,
        todayJalaliYear: Int = PersianFormatters.getShamsiDateDaysAgo(0).year,
        includeInactive: Boolean = false
    ): ComputedInventoryReport {
        val availableItems = allItems.filter {
            InventoryStockChecker.isPhysicallyPresent(
                item = it,
                includeInactive = includeInactive,
                includeReturned = false
            )
        }

        val targetJalali = if (applyFilter && dateFilter != null) {
            val (day, month, year) = dateFilter
            PersianFormatters.JalaliDate(year = year, month = month, day = day)
        } else {
            null
        }

        fun matchesDateScope(item: GoldItemEntity): Boolean {
            return if (targetJalali == null) true
            else PersianFormatters.timestampToJalali(item.createdAt) == targetJalali
        }

        // فیلتر تاریخ موجودی منحصراً روی اقلام حاضر در انبار انجام می‌شود تا اقلام فروخته‌شده یا ذوب‌شده جمع وزنی را خراب نکنند
        val filtered = availableItems.filter(::matchesDateScope)

        val inactiveScopeItems = allItems.filter { item ->
            !item.isActive &&
                item.status != GoldItemEntity.STATUS_SOLD &&
                item.status != GoldItemEntity.STATUS_MELTED &&
                item.status != "مسترد به سازنده" &&
                item.quantity > 0 &&
                InventoryStockChecker.hasPositiveGoldWeight(item) &&
                matchesDateScope(item)
        }
        val returnedScopeItems = allItems.filter { item ->
            item.status == GoldItemEntity.STATUS_RETURNED &&
                item.quantity > 0 &&
                matchesDateScope(item)
        }
        val inRepairOrMeltingScopeItems = allItems.filter { item ->
            (item.status == GoldItemEntity.STATUS_IN_REPAIR || item.status == GoldItemEntity.STATUS_IN_MELTING) &&
                item.quantity > 0 &&
                matchesDateScope(item)
        }

        // لیست شماره فاکتورهای شناخته‌شده از کل دیتابیس (برای جلوگیری از احتساب تکراری ردیف‌های قدیمی در تاریخ‌های دیگر)
        val knownInvoiceNumbers = mutableSetOf<String>()
        allInvoices.forEach { inv ->
            if (inv.invoiceNumber.isNotBlank()) {
                knownInvoiceNumbers.add(inv.invoiceNumber.trim().lowercase(Locale.US))
            }
        }

        // محدودسازی فاکتورها به تاریخ انتخاب‌شده در صورت فعال بودن فیلتر
        val scopedInvoices = if (targetJalali == null) {
            allInvoices
        } else {
            allInvoices.filter { inv ->
                resolveInvoiceJalaliDate(inv) == targetJalali
            }
        }

        val soldCountsMap = mutableMapOf<String, Int>()
        val scopedNetSoldEntries = mutableListOf<InvoiceGoldItem>()

        scopedInvoices.forEach { inv ->
            if (inv.invoiceType.equals("BUY", ignoreCase = true)) return@forEach

            val parsedItems = InvoiceGoldItem.listFromJson(inv.itemsJson)
            val netSoldItems = when {
                inv.isVoided && inv.replacedByInvoiceNumber.isNotBlank() -> emptyList()
                !inv.isVoided && inv.returnedItemsJson.isBlank() -> {
                    if (parsedItems.isNotEmpty()) {
                        parsedItems
                    } else if (inv.itemTitle.isNotBlank()) {
                        listOf(
                            InvoiceGoldItem(
                                title = inv.itemTitle.trim(),
                                count = 1
                            )
                        )
                    } else {
                        emptyList()
                    }
                }
                inv.returnedItemsJson.isNotBlank() && parsedItems.isNotEmpty() -> {
                    val returnedItems = InvoiceGoldItem.listFromJson(inv.returnedItemsJson)
                    InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, returnedItems)
                }
                !inv.isVoided -> {
                    if (inv.itemTitle.isNotBlank()) {
                        listOf(
                            InvoiceGoldItem(
                                title = inv.itemTitle.trim(),
                                count = 1
                            )
                        )
                    } else {
                        emptyList()
                    }
                }
                else -> emptyList()
            }

            netSoldItems.forEach { soldEntry ->
                scopedNetSoldEntries.add(soldEntry)
                val key = soldEntry.title.trim()
                if (key.isNotBlank()) {
                    soldCountsMap[key] = (soldCountsMap[key] ?: 0) + soldEntry.count.coerceAtLeast(1)
                }
            }
        }

        // تکمیل آمار برای رکوردهای فروخته‌شده قدیمی یا دستی در انبار که فاکتور متناظر در دیتابیس ندارند
        val scopedOrphanSoldRows = allItems
            .filter { it.status == GoldItemEntity.STATUS_SOLD }
            .filter { item ->
                val invNo = item.soldInvoiceNumber.trim().lowercase(Locale.US)
                invNo.isBlank() || !knownInvoiceNumbers.contains(invNo)
            }
            .filter { item ->
                if (targetJalali == null) {
                    true
                } else {
                    val targetTime = if (item.soldTimestamp > 0L) item.soldTimestamp else item.createdAt
                    PersianFormatters.timestampToJalali(targetTime) == targetJalali
                }
            }

        scopedOrphanSoldRows.forEach { item ->
            val key = item.title.trim()
            if (key.isNotBlank()) {
                val qty = InventoryStockChecker.resolveInventoryUnitCount(item)
                soldCountsMap[key] = (soldCountsMap[key] ?: 0) + qty
            }
        }

        val bestSelling = soldCountsMap.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
            .take(5)

        // تحلیل اقلام کم‌فروش / راکد منحصراً روی کالاهای فعال و قابل فروش (بدون اقلام غیرفعال و مرجوعی)
        val worstSelling = availableItems
            .filter { InventoryStockChecker.isSellableAvailable(it) }
            .filter { availItem ->
                val soldViaInvoice = scopedNetSoldEntries.any { it.containsAnyBatchMatch(availItem) }
                val soldViaOrphan = scopedOrphanSoldRows.any { orphan ->
                    GoldBarcodeUtil.matchesAnyBatchBarcode(availItem, orphan.barcode)
                }
                val soldViaLegacyTitleOnly = if (!soldViaInvoice && !soldViaOrphan) {
                    scopedNetSoldEntries.any { entry ->
                        entry.barcode.isBlank() &&
                            entry.serialBarcodes.isEmpty() &&
                            entry.title.trim().equals(availItem.title.trim(), ignoreCase = true)
                    }
                } else {
                    false
                }
                val hasHistoricalBatchSerialSales = targetJalali == null &&
                    GoldBarcodeUtil.parseSerialList(availItem.soldSerialBarcodes).isNotEmpty()

                !soldViaInvoice && !soldViaOrphan && !soldViaLegacyTitleOnly && !hasHistoricalBatchSerialSales
            }
            .sortedBy { it.createdAt }
            .take(5)

        val totalAvailableWeight = filtered.sumOf {
            InventoryStockChecker.resolveEffectiveNetWeight(it)
        }
        val totalAvailableCount = filtered.sumOf {
            InventoryStockChecker.resolveInventoryUnitCount(it)
        }
        val totalSoldCount = soldCountsMap.values.sum()

        val yearSet = sortedSetOf<Int>()
        for (y in (todayJalaliYear - 4)..(todayJalaliYear + 1)) {
            yearSet.add(y)
        }
        allItems.forEach { item ->
            PersianFormatters.timestampToJalali(item.createdAt)?.year?.let { yearSet.add(it) }
            if (item.soldTimestamp > 0L) {
                PersianFormatters.timestampToJalali(item.soldTimestamp)?.year?.let { yearSet.add(it) }
            }
        }
        allInvoices.forEach { inv ->
            resolveInvoiceJalaliDate(inv)?.year?.let { yearSet.add(it) }
        }

        return ComputedInventoryReport(
            allItems = allItems,
            filteredItems = filtered,
            bestSellingTitles = bestSelling,
            worstSellingItems = worstSelling,
            totalAvailableWeight = totalAvailableWeight,
            totalAvailableCount = totalAvailableCount,
            totalSoldCount = totalSoldCount,
            availableYears = yearSet.toList(),
            includeInactive = includeInactive,
            inactiveCount = inactiveScopeItems.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) },
            inactiveWeight = inactiveScopeItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) },
            returnedCount = returnedScopeItems.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) },
            returnedWeight = returnedScopeItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) },
            inRepairOrMeltingCount = inRepairOrMeltingScopeItems.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) },
            inRepairOrMeltingWeight = inRepairOrMeltingScopeItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }
        )
    }

    /**
     * تولید فایل خروجی اکسل (CSV استاندارد با انکودینگ UTF-8 BOM برای نمایش صحیح حروف فارسی در مایکروسافت اکسل)
     */
    fun exportToExcelCsv(
        context: Context,
        items: List<GoldItemEntity>,
        reportDateText: String
    ): File? {
        if (items.isEmpty()) return null
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "inventory_report_${System.currentTimeMillis()}.csv")

            FileOutputStream(file).use { fos ->
                // درج BOM برای نمایش صحیح زبان فارسی در Excel
                fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                    // سربرگ فایل
                    writer.write("گزارش موجودی انبار طلا و شمش - سامانه زرنگر\n")
                    writer.write("تاریخ گزارش: $reportDateText\n")
                    writer.write("تعداد اقلام گزارش: ${items.size}\n\n")

                    // ستون‌های جدول
                    writer.write("ردیف,کد بارکد,عنوان و مدل قطعه,موقعیت فیزیکی,دسته‌بندی,نوع طلا,عیار,وزن ناخالص (گرم),کسر سنگ (گرم),وزن خالص (گرم),تعداد,اجرت (٪),سود فروشنده (٪),متعلقات (تومان),وضعیت,وضعیت فعالیت,تاریخ ثبت\n")

                    var totalGrossWeight = 0.0
                    var totalStoneWeight = 0.0
                    var totalNetWeight = 0.0
                    var totalQuantity = 0

                    items.forEachIndexed { index, item ->
                        val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
                        val unitQty = InventoryStockChecker.resolveInventoryUnitCount(item)
                        val effectiveGross = if (isBankCoin) 0.0 else item.weight
                        val effectiveStone = if (isBankCoin) 0.0 else item.stoneWeight
                        val effectiveNet = InventoryStockChecker.resolveEffectiveNetWeight(item)
                        totalGrossWeight += effectiveGross
                        totalStoneWeight += effectiveStone
                        totalNetWeight += effectiveNet
                        totalQuantity += unitQty

                        val safeTitle = item.title.replace(",", " - ").replace("\"", "")
                        val safeLocation = item.location.replace(",", " - ")
                        val safeCategory = item.goldType.replace(",", " - ")
                        val safeAccessories = item.accessories.replace(",", " - ")
                        val dateCreated = PersianFormatters.formatPersianDate(item.createdAt)
                        val caratCell = if (isBankCoin) "عددی (بانکی)" else item.carat.toString()
                        val activeCell = if (item.isActive) "فعال" else "غیرفعال"

                        writer.write(
                            "${index + 1}," +
                            "\"${item.barcode}\"," +
                            "\"$safeTitle\"," +
                            "\"$safeLocation\"," +
                            "\"$safeCategory\"," +
                            "\"${item.goldType}\"," +
                            "\"$caratCell\"," +
                            "$effectiveGross," +
                            "$effectiveStone," +
                            "$effectiveNet," +
                            "$unitQty," +
                            "${item.wagePercent}," +
                            "${item.profitPercent}," +
                            "\"$safeAccessories\"," +
                            "\"${item.status}\"," +
                            "\"$activeCell\"," +
                            "\"$dateCreated\"\n"
                        )
                    }

                    // سطر مجموع و خلاصه
                    writer.write("\n")
                    writer.write("مجموع کل,,,,,,,${PersianFormatters.formatWeight(totalGrossWeight)},${PersianFormatters.formatWeight(totalStoneWeight)},${PersianFormatters.formatWeight(totalNetWeight)},$totalQuantity,,,,,,\n")
                    writer.flush()
                }
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * تولید فایل گزارش استاندارد چاپی PDF سازگار با چاپگرها و استانداردهای حسابداری
     */
    fun exportToPdf(
        context: Context,
        items: List<GoldItemEntity>,
        reportDateText: String,
        storeName: String = "سامانه مدیریت طلا و جواهر زرنگر"
    ): File? {
        if (items.isEmpty()) return null
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "inventory_report_${System.currentTimeMillis()}.pdf")

            val pdfDocument = PdfDocument()

            // ابعاد استاندارد برگه A4 (عرض: 595، ارتفاع: 842 پیکسل/پوینت)
            val pageWidth = 595
            val pageHeight = 842
            val itemsPerPage = 20

            val totalPages = ((items.size - 1) / itemsPerPage) + 1
            var currentIndex = 0

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9.5f
                typeface = Typeface.DEFAULT
            }

            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 10f
                typeface = Typeface.DEFAULT_BOLD
            }

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            }

            val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                style = Paint.Style.FILL
            }

            val rowAltBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F8FAFC")
                style = Paint.Style.FILL
            }

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }

            for (pageNumber in 1..totalPages) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                val page = pdfDocument.startPage(pageInfo)
                val canvas: Canvas = page.canvas

                // پس‌زمینه سفید برگه
                canvas.drawColor(Color.WHITE)

                // سربرگ صفحه
                canvas.drawText(storeName, 30f, 40f, titlePaint)
                canvas.drawText("گزارش موجودی انبار طلا و شمش", 30f, 60f, boldPaint)
                canvas.drawText("تاریخ تنظیم: $reportDateText", 380f, 40f, textPaint)
                canvas.drawText("صفحه ${PersianFormatters.toPersianDigits(pageNumber.toString())} از ${PersianFormatters.toPersianDigits(totalPages.toString())}", 480f, 60f, textPaint)

                // خط افقی زیر سربرگ
                canvas.drawLine(30f, 72f, 565f, 72f, borderPaint)

                // موقعیت Y شروع جدول
                val tableTop = 85f
                val rowHeight = 28f

                // رسم پس‌زمینه سربرگ جدول
                canvas.drawRect(30f, tableTop, 565f, tableTop + rowHeight, headerBgPaint)
                canvas.drawRect(30f, tableTop, 565f, tableTop + rowHeight, borderPaint)

                // عرض ستون‌ها (مجموع = 535)
                // ستون‌ها از راست به چپ: ردیف(30), بارکد(90), عنوان و مدل(160), عیار(45), وزن خالص(70), تعداد(40), اجرت(50), وضعیت(50)
                val colX = floatArrayOf(565f, 535f, 445f, 285f, 240f, 170f, 130f, 80f, 30f)

                // عناوین ستون‌ها
                val colTitles = arrayOf("ردیف", "بارکد", "عنوان و مدل کالا", "عیار", "وزن خالص", "تعداد", "اجرت", "وضعیت")
                for (i in colTitles.indices) {
                    val midX = (colX[i] + colX[i + 1]) / 2f
                    val titleW = boldPaint.measureText(colTitles[i])
                    canvas.drawText(colTitles[i], midX - (titleW / 2f), tableTop + 18f, boldPaint)
                    canvas.drawLine(colX[i + 1], tableTop, colX[i + 1], tableTop + rowHeight, borderPaint)
                }

                // سطر‌های جدول در صفحه جاری
                var currentY = tableTop + rowHeight
                val pageEndIndex = minOf(currentIndex + itemsPerPage, items.size)

                for (idx in currentIndex until pageEndIndex) {
                    val item = items[idx]
                    val isAlt = (idx % 2 == 1)

                    if (isAlt) {
                        canvas.drawRect(30f, currentY, 565f, currentY + rowHeight, rowAltBgPaint)
                    }
                    canvas.drawRect(30f, currentY, 565f, currentY + rowHeight, borderPaint)

                    val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
                    val rowValues = arrayOf(
                        PersianFormatters.toPersianDigits((idx + 1).toString()),
                        item.barcode,
                        if (item.title.length > 22) item.title.take(20) + ".." else item.title,
                        if (isBankCoin) "عددی" else PersianFormatters.toPersianDigits(item.carat.toString()),
                        if (isBankCoin) "سکه بانکی" else "${PersianFormatters.formatWeight(InventoryStockChecker.resolveEffectiveNetWeight(item))}g",
                        PersianFormatters.toPersianDigits(InventoryStockChecker.resolveInventoryUnitCount(item).toString()),
                        if (item.wagePercent > 0) "${PersianFormatters.formatPercent(item.wagePercent)}" else "-",
                        if (item.isActive) item.status else "غیرفعال"
                    )

                    for (c in rowValues.indices) {
                        val midX = (colX[c] + colX[c + 1]) / 2f
                        val cellText = rowValues[c]
                        val textW = textPaint.measureText(cellText)
                        canvas.drawText(cellText, midX - (textW / 2f), currentY + 18f, textPaint)
                        canvas.drawLine(colX[c + 1], currentY, colX[c + 1], currentY + rowHeight, borderPaint)
                    }

                    currentY += rowHeight
                }

                currentIndex = pageEndIndex

                // در صفحه آخر، خلاصه آماری رسم می‌شود
                if (pageNumber == totalPages) {
                    val totalNet = items.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }
                    val totalPieces = items.sumOf { InventoryStockChecker.resolveInventoryUnitCount(it) }
                    val summaryY = currentY + 25f

                    if (summaryY + 50f < pageHeight - 30f) {
                        canvas.drawRect(30f, summaryY, 565f, summaryY + 45f, headerBgPaint)
                        canvas.drawRect(30f, summaryY, 565f, summaryY + 45f, borderPaint)

                        val summaryText = "جمع کل اقلام: ${PersianFormatters.toPersianDigits(totalPieces.toString())} عدد  |  مجموع وزن خالص طلا: ${PersianFormatters.formatWeight(totalNet)} گرم  |  تعداد ردیف‌ها: ${PersianFormatters.toPersianDigits(items.size.toString())}"
                        canvas.drawText(summaryText, 45f, summaryY + 28f, boldPaint)
                    }
                }

                // پاورقی صفحه
                canvas.drawText("سامانه هوشمند مدیریت زرنگر - گزارش رسمی موجودی انبار", 30f, pageHeight - 25f, textPaint)
                canvas.drawText("چاپ خودکار", 490f, pageHeight - 25f, textPaint)

                pdfDocument.finishPage(page)
            }

            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun resolveAuditUnitCount(item: GoldItemEntity): Int =
        InventoryStockChecker.resolveInventoryUnitCount(item).coerceAtLeast(1)

    /**
     * خروجی اکسل (CSV) اختصاصی صورت‌جلسه انبارگردانی و مغایرت‌گیری بارکد
     */
    fun exportAuditReportToExcelCsv(
        context: Context,
        targetLocation: String,
        expectedItems: List<GoldItemEntity>,
        scannedItems: List<GoldItemEntity>,
        missingItems: List<GoldItemEntity>,
        excessBarcodes: List<String>,
        reportDateText: String,
        scannedUnitsByItemId: Map<Long, Int> = emptyMap(),
        missingSerialsByItemId: Map<Long, List<String>> = emptyMap(),
        excessDetailsByBarcode: Map<String, String> = emptyMap()
    ): File? {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "stocktaking_audit_${System.currentTimeMillis()}.csv")

            val expectedUnits = expectedItems.sumOf { resolveAuditUnitCount(it) }
            val expectedWeight = expectedItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }
            val scannedUnits = if (scannedUnitsByItemId.isNotEmpty()) {
                expectedItems.sumOf { (scannedUnitsByItemId[it.id] ?: 0).coerceIn(0, resolveAuditUnitCount(it)) }
            } else {
                scannedItems.sumOf { resolveAuditUnitCount(it) }
            }
            val scannedWeight = if (scannedUnitsByItemId.isNotEmpty()) {
                expectedItems.sumOf { item ->
                    val exp = resolveAuditUnitCount(item)
                    val sc = (scannedUnitsByItemId[item.id] ?: 0).coerceIn(0, exp)
                    InventoryStockChecker.resolveEffectiveNetWeight(item) * (sc.toDouble() / exp.toDouble())
                }
            } else {
                scannedItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }
            }
            val missingUnits = (expectedUnits - scannedUnits).coerceAtLeast(0)
            val missingWeight = (expectedWeight - scannedWeight).coerceAtLeast(0.0)

            FileOutputStream(file).use { fos ->
                fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                    writer.write("صورت‌جلسه و گزارش مغایرت‌گیری انبارگردانی طلا و جواهر - سامانه زرنگر\n")
                    writer.write("موقعیت مورد بررسی: $targetLocation\n")
                    writer.write("تاریخ و ساعت انبارگردانی: $reportDateText\n\n")

                    writer.write("--- خلاصه آمار انبارگردانی ---\n")
                    writer.write("کل اقلام مورد انتظار,$expectedUnits عدد,${PersianFormatters.formatWeight(expectedWeight)} گرم\n")
                    writer.write("اقلام شمارش‌شده و مطابقت‌یافته,$scannedUnits عدد,${PersianFormatters.formatWeight(scannedWeight)} گرم\n")
                    writer.write("مغایرت و کسری‌های شناسایی‌شده,$missingUnits عدد,${PersianFormatters.formatWeight(missingWeight)} گرم\n")
                    writer.write("بارکدهای مازاد یا خارج از لیست,${excessBarcodes.size} عدد\n\n")

                    // بخش ۱: اقلام کسری و مغایرت
                    writer.write("=== لیست اقلام کسری و شمرده‌نشده (مغایرت انبار) ===\n")
                    writer.write("ردیف,کد بارکد / سریال‌های کسری,عنوان قطعه,موقعیت,عیار,وزن خالص کسری (گرم),تعداد کسری,اجرت (٪),وضعیت در سیستم\n")
                    missingItems.forEachIndexed { idx, item ->
                        val exp = resolveAuditUnitCount(item)
                        val missQty = if (scannedUnitsByItemId.isNotEmpty()) {
                            (exp - (scannedUnitsByItemId[item.id] ?: 0)).coerceAtLeast(0)
                        } else exp
                        val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
                        val missWt = InventoryStockChecker.resolveEffectiveNetWeight(item) * (missQty.toDouble() / exp.toDouble())
                        val missingSerials = missingSerialsByItemId[item.id].orEmpty()
                        val barcodeCol = if (missingSerials.isNotEmpty()) missingSerials.joinToString(" | ") else item.barcode
                        val safeTitle = item.title.replace(",", " - ").replace("\"", "")
                        val caratCell = if (isBankCoin) "عددی (بانکی)" else item.carat.toString()
                        writer.write("${idx + 1},\"$barcodeCol\",\"$safeTitle\",\"${item.location}\",\"$caratCell\",$missWt,$missQty,${item.wagePercent},\"${item.status}\"\n")
                    }
                    if (missingItems.isEmpty()) {
                        writer.write("هیچ مغایرت یا کسری ثبت نشد (انبار ۱۰۰٪ تطبیق دارد)\n")
                    }

                    // بخش ۲: اقلام شمرده‌شده
                    writer.write("\n=== لیست اقلام شمرده‌شده و تاییدشده ===\n")
                    writer.write("ردیف,کد بارکد,عنوان قطعه,موقعیت,عیار,وزن خالص شمرده‌شده (گرم),تعداد شمرده‌شده\n")
                    scannedItems.forEachIndexed { idx, item ->
                        val exp = resolveAuditUnitCount(item)
                        val scQty = if (scannedUnitsByItemId.isNotEmpty()) {
                            (scannedUnitsByItemId[item.id] ?: exp).coerceIn(0, exp)
                        } else exp
                        val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
                        val scWt = InventoryStockChecker.resolveEffectiveNetWeight(item) * (scQty.toDouble() / exp.toDouble())
                        val safeTitle = item.title.replace(",", " - ").replace("\"", "")
                        val caratCell = if (isBankCoin) "عددی (بانکی)" else item.carat.toString()
                        writer.write("${idx + 1},\"${item.barcode}\",\"$safeTitle\",\"${item.location}\",\"$caratCell\",$scWt,$scQty\n")
                    }

                    // بخش ۳: اقلام مازاد
                    if (excessBarcodes.isNotEmpty()) {
                        writer.write("\n=== لیست بارکدهای مازاد، ناشناس یا مغایرت موقعیت/وضعیت ===\n")
                        writer.write("ردیف,کد بارکد اسکن‌شده,وضعیت شناسایی‌شده در سیستم\n")
                        excessBarcodes.forEachIndexed { idx, code ->
                            val detail = (excessDetailsByBarcode[code] ?: "بارکد در دیتابیس ثبت نیست (قطعه ناشناس)")
                                .replace(",", " - ")
                                .replace("\"", "")
                            writer.write("${idx + 1},\"$code\",\"$detail\"\n")
                        }
                    }

                    writer.flush()
                }
            }
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * خروجی سند رسمی PDF صورت‌جلسه انبارگردانی و مغایرت‌گیری (چندصفحه‌ای بدون بریدگی اقلام کسری و مازاد)
     */
    fun exportAuditReportToPdf(
        context: Context,
        targetLocation: String,
        expectedItems: List<GoldItemEntity>,
        scannedItems: List<GoldItemEntity>,
        missingItems: List<GoldItemEntity>,
        excessBarcodes: List<String>,
        reportDateText: String,
        storeName: String = "سامانه مدیریت طلا و جواهر زرنگر",
        scannedUnitsByItemId: Map<Long, Int> = emptyMap(),
        missingSerialsByItemId: Map<Long, List<String>> = emptyMap(),
        excessDetailsByBarcode: Map<String, String> = emptyMap()
    ): File? {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "stocktaking_audit_${System.currentTimeMillis()}.pdf")

            val pdfDocument = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9.5f
                typeface = Typeface.DEFAULT_BOLD
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 9f
                typeface = Typeface.DEFAULT
            }
            val alertHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FEE2E2")
                style = Paint.Style.FILL
            }
            val warnHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FEF3C7")
                style = Paint.Style.FILL
            }
            val matchedHeaderBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#DCFCE7")
                style = Paint.Style.FILL
            }
            val boxBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F1F5F9")
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }

            var pageNum = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            fun startNewPage(sectionTitle: String? = null): Float {
                canvas.drawText("صفحه ${PersianFormatters.toPersianDigits(pageNum.toString())} - گزارش مکانیزه سامانه طلا و جواهر زرنگر", 30f, pageHeight - 20f, textPaint)
                pdfDocument.finishPage(page)
                pageNum++
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawText("$storeName — ادامه صورت‌جلسه انبارگردانی ($targetLocation)", 30f, 38f, boldPaint)
                canvas.drawLine(30f, 48f, 565f, 48f, borderPaint)
                var nextY = 66f
                if (!sectionTitle.isNullOrBlank()) {
                    canvas.drawText(sectionTitle, 30f, nextY, boldPaint)
                    nextY += 12f
                }
                return nextY
            }

            // سربرگ صفحه اول
            canvas.drawText(storeName, 30f, 40f, titlePaint)
            canvas.drawText("صورت‌جلسه رسمی انبارگردانی و مغایرت‌گیری طلا", 30f, 60f, boldPaint)
            canvas.drawText("موقعیت مورد ارزیابی: $targetLocation", 370f, 40f, boldPaint)
            canvas.drawText("تاریخ تنظیم: $reportDateText", 370f, 58f, textPaint)
            canvas.drawLine(30f, 70f, 565f, 70f, borderPaint)

            // کارت‌های آماری بالا
            val boxTop = 80f
            val boxHeight = 55f
            val boxW = 125f

            val expectedUnits = expectedItems.sumOf { resolveAuditUnitCount(it) }
            val expectedWeight = expectedItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }
            val scannedUnits = if (scannedUnitsByItemId.isNotEmpty()) {
                expectedItems.sumOf { (scannedUnitsByItemId[it.id] ?: 0).coerceIn(0, resolveAuditUnitCount(it)) }
            } else {
                scannedItems.sumOf { resolveAuditUnitCount(it) }
            }
            val scannedWeight = if (scannedUnitsByItemId.isNotEmpty()) {
                expectedItems.sumOf { item ->
                    val exp = resolveAuditUnitCount(item)
                    val sc = (scannedUnitsByItemId[item.id] ?: 0).coerceIn(0, exp)
                    InventoryStockChecker.resolveEffectiveNetWeight(item) * (sc.toDouble() / exp.toDouble())
                }
            } else {
                scannedItems.sumOf { InventoryStockChecker.resolveEffectiveNetWeight(it) }
            }
            val missingUnits = (expectedUnits - scannedUnits).coerceAtLeast(0)
            val missingWeight = (expectedWeight - scannedWeight).coerceAtLeast(0.0)

            // باکس ۱: مورد انتظار
            canvas.drawRect(30f, boxTop, 30f + boxW, boxTop + boxHeight, boxBg)
            canvas.drawRect(30f, boxTop, 30f + boxW, boxTop + boxHeight, borderPaint)
            canvas.drawText("مورد انتظار سیستم", 40f, boxTop + 18f, textPaint)
            canvas.drawText("${PersianFormatters.toPersianDigits(expectedUnits.toString())} عدد", 40f, boxTop + 34f, boldPaint)
            canvas.drawText("${PersianFormatters.formatWeight(expectedWeight)}g", 40f, boxTop + 48f, textPaint)

            // باکس ۲: شمرده‌شده
            canvas.drawRect(165f, boxTop, 165f + boxW, boxTop + boxHeight, matchedHeaderBg)
            canvas.drawRect(165f, boxTop, 165f + boxW, boxTop + boxHeight, borderPaint)
            canvas.drawText("تطبیق و شمرده‌شده", 175f, boxTop + 18f, textPaint)
            canvas.drawText("${PersianFormatters.toPersianDigits(scannedUnits.toString())} عدد", 175f, boxTop + 34f, boldPaint)
            canvas.drawText("${PersianFormatters.formatWeight(scannedWeight)}g", 175f, boxTop + 48f, textPaint)

            // باکس ۳: کسری و مغایرت
            canvas.drawRect(300f, boxTop, 300f + boxW, boxTop + boxHeight, alertHeaderBg)
            canvas.drawRect(300f, boxTop, 300f + boxW, boxTop + boxHeight, borderPaint)
            canvas.drawText("کسری و مفقودی", 310f, boxTop + 18f, boldPaint)
            canvas.drawText("${PersianFormatters.toPersianDigits(missingUnits.toString())} عدد", 310f, boxTop + 34f, boldPaint)
            canvas.drawText("${PersianFormatters.formatWeight(missingWeight)}g", 310f, boxTop + 48f, boldPaint)

            // باکس ۴: مازاد/ناشناس
            canvas.drawRect(435f, boxTop, 435f + boxW, boxTop + boxHeight, boxBg)
            canvas.drawRect(435f, boxTop, 435f + boxW, boxTop + boxHeight, borderPaint)
            canvas.drawText("مازاد / ناشناس", 445f, boxTop + 18f, textPaint)
            canvas.drawText("${PersianFormatters.toPersianDigits(excessBarcodes.size.toString())} بارکد", 445f, boxTop + 34f, boldPaint)

            // بخش ۱: جدول اقلام کسری و مغایرت
            var curY = 155f
            canvas.drawText("جدول اقلام کسری و مغایرت‌های شناسایی‌شده (عدم انطباق فیزیکی با سیستم):", 30f, curY, boldPaint)
            curY += 12f

            val rowH = 22f
            val colX = floatArrayOf(565f, 535f, 425f, 290f, 230f, 160f, 100f, 30f)
            val titles = arrayOf("ردیف", "کد بارکد", "عنوان قطعه مفقوده", "موقعیت", "عیار", "وزن خالص", "وضعیت")

            fun drawMissingTableHeader(y: Float): Float {
                canvas.drawRect(30f, y, 565f, y + rowH, alertHeaderBg)
                canvas.drawRect(30f, y, 565f, y + rowH, borderPaint)
                for (i in titles.indices) {
                    val midX = (colX[i] + colX[i + 1]) / 2f
                    val tw = boldPaint.measureText(titles[i])
                    canvas.drawText(titles[i], midX - (tw / 2f), y + 15f, boldPaint)
                    canvas.drawLine(colX[i + 1], y, colX[i + 1], y + rowH, borderPaint)
                }
                return y + rowH
            }

            curY = drawMissingTableHeader(curY)

            if (missingItems.isEmpty()) {
                canvas.drawRect(30f, curY, 565f, curY + rowH, matchedHeaderBg)
                canvas.drawRect(30f, curY, 565f, curY + rowH, borderPaint)
                val msg = "تبریک! هیچ‌گونه مغایرت یا کسری یافت نشد و تمام موجودی تطبیق دارد."
                canvas.drawText(msg, 120f, curY + 15f, boldPaint)
                curY += rowH
            } else {
                for (m in missingItems.indices) {
                    if (curY + rowH > pageHeight - 75f) {
                        curY = startNewPage("ادامه جدول اقلام کسری و مفقودی:")
                        curY = drawMissingTableHeader(curY)
                    }
                    val item = missingItems[m]
                    val exp = resolveAuditUnitCount(item)
                    val missQty = if (scannedUnitsByItemId.isNotEmpty()) {
                        (exp - (scannedUnitsByItemId[item.id] ?: 0)).coerceAtLeast(0)
                    } else exp
                    val isBankCoin = InventoryStockChecker.isStandardBankCoin(item)
                    val missWt = InventoryStockChecker.resolveEffectiveNetWeight(item) * (missQty.toDouble() / exp.toDouble())
                    val missingSerials = missingSerialsByItemId[item.id].orEmpty()
                    val barcodeText = when {
                        missingSerials.size == 1 -> missingSerials.first()
                        missingSerials.size > 1 -> "${missingSerials.first()}..(${PersianFormatters.toPersianDigits(missQty.toString())})"
                        exp > 1 -> "${item.barcode} (${PersianFormatters.toPersianDigits(missQty.toString())}/${PersianFormatters.toPersianDigits(exp.toString())})"
                        else -> item.barcode
                    }
                    canvas.drawRect(30f, curY, 565f, curY + rowH, borderPaint)
                    val rVals = arrayOf(
                        PersianFormatters.toPersianDigits((m + 1).toString()),
                        barcodeText,
                        if (item.title.length > 20) item.title.take(18) + ".." else item.title,
                        item.location,
                        if (isBankCoin) "عددی" else PersianFormatters.toPersianDigits(item.carat.toString()),
                        if (isBankCoin) "سکه بانکی" else "${PersianFormatters.formatWeight(missWt)}g",
                        item.status
                    )
                    for (c in rVals.indices) {
                        val midX = (colX[c] + colX[c + 1]) / 2f
                        val tw = textPaint.measureText(rVals[c])
                        canvas.drawText(rVals[c], midX - (tw / 2f), curY + 15f, textPaint)
                        canvas.drawLine(colX[c + 1], curY, colX[c + 1], curY + rowH, borderPaint)
                    }
                    curY += rowH
                }
            }

            // بخش ۲: جدول بارکدهای مازاد / ناشناس / مغایرت وضعیت
            if (excessBarcodes.isNotEmpty()) {
                curY += 18f
                if (curY + (rowH * 2) > pageHeight - 75f) {
                    curY = startNewPage("لیست بارکدهای مازاد، ناشناس یا مغایرت موقعیت/وضعیت:")
                } else {
                    canvas.drawText("لیست بارکدهای مازاد، ناشناس یا مغایرت موقعیت/وضعیت:", 30f, curY, boldPaint)
                    curY += 12f
                }

                val exColX = floatArrayOf(565f, 525f, 385f, 30f)
                val exTitles = arrayOf("ردیف", "کد بارکد اسکن‌شده", "توضیح و وضعیت ثبت‌شده در سیستم")

                fun drawExcessTableHeader(y: Float): Float {
                    canvas.drawRect(30f, y, 565f, y + rowH, warnHeaderBg)
                    canvas.drawRect(30f, y, 565f, y + rowH, borderPaint)
                    for (i in exTitles.indices) {
                        val midX = (exColX[i] + exColX[i + 1]) / 2f
                        val tw = boldPaint.measureText(exTitles[i])
                        canvas.drawText(exTitles[i], midX - (tw / 2f), y + 15f, boldPaint)
                        canvas.drawLine(exColX[i + 1], y, exColX[i + 1], y + rowH, borderPaint)
                    }
                    return y + rowH
                }

                curY = drawExcessTableHeader(curY)

                excessBarcodes.forEachIndexed { idx, code ->
                    if (curY + rowH > pageHeight - 75f) {
                        curY = startNewPage("ادامه لیست بارکدهای مازاد و مغایرت:")
                        curY = drawExcessTableHeader(curY)
                    }
                    val rawDesc = excessDetailsByBarcode[code] ?: "بارکد در دیتابیس ثبت نیست (قطعه ناشناس)"
                    val safeDesc = if (rawDesc.length > 52) rawDesc.take(50) + ".." else rawDesc
                    canvas.drawRect(30f, curY, 565f, curY + rowH, borderPaint)
                    val exVals = arrayOf(
                        PersianFormatters.toPersianDigits((idx + 1).toString()),
                        code,
                        safeDesc
                    )
                    for (c in exVals.indices) {
                        val midX = (exColX[c] + exColX[c + 1]) / 2f
                        val tw = textPaint.measureText(exVals[c])
                        canvas.drawText(exVals[c], midX - (tw / 2f), curY + 15f, textPaint)
                        canvas.drawLine(exColX[c + 1], curY, exColX[c + 1], curY + rowH, borderPaint)
                    }
                    curY += rowH
                }
            }

            // فضای امضا در انتهای آخرین صفحه
            if (curY + 60f > pageHeight - 40f) {
                curY = startNewPage(null)
            }
            val sigY = maxOf(curY + 45f, pageHeight - 82f)
            canvas.drawLine(30f, sigY - 20f, 565f, sigY - 20f, borderPaint)
            canvas.drawText("محل امضا و تایید مسئول انبار / طلافروشی:", 50f, sigY, boldPaint)
            canvas.drawText("محل امضا و تایید مدیر فروشگاه / حسابرس:", 340f, sigY, boldPaint)

            canvas.drawText("صفحه ${PersianFormatters.toPersianDigits(pageNum.toString())} - گزارش مکانیزه سامانه طلا و جواهر زرنگر - استناد رسمی انبارگردانی", 30f, pageHeight - 20f, textPaint)

            pdfDocument.finishPage(page)

            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
