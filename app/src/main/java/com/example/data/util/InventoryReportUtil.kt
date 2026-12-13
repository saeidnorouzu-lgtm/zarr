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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
     * نسخه ناهمزمان (Off Main Thread) برای محاسبه گزارش موجودی انبار روی Dispatchers.Default
     */
    suspend fun buildInventoryReportAsync(
        allItems: List<GoldItemEntity>,
        allInvoices: List<SalesInvoiceEntity>,
        dateFilter: Triple<Int, Int, Int>?,
        applyFilter: Boolean = false,
        todayJalaliYear: Int = PersianFormatters.getShamsiDateDaysAgo(0).year,
        includeInactive: Boolean = false
    ): ComputedInventoryReport = withContext(Dispatchers.Default) {
        buildInventoryReport(
            allItems = allItems,
            allInvoices = allInvoices,
            dateFilter = dateFilter,
            applyFilter = applyFilter,
            todayJalaliYear = todayJalaliYear,
            includeInactive = includeInactive
        )
    }

    /**
     * محاسبه جامع گزارش موجودی انبار و تحلیل فروش با اعمال دقیق فیلتر تاریخ شمسی.
     * به‌صورت پیش‌فرض فقط اقلام فعال و قابل فروش محاسبه می‌شوند؛ اقلام غیرفعال، مرجوعی و در تعمیر/کوره به‌طور مجزا شمارش می‌شوند.
     *
     * پیچیدگی زمانی بهینه‌شده: O(N + M) با پیش‌محاسبه HashSet بارکدها/سریال‌ها، ردیف‌های فروخته‌شده بدون فاکتور و عناوین قدیمی.
     */
    fun buildInventoryReport(
        allItems: List<GoldItemEntity>,
        allInvoices: List<SalesInvoiceEntity>,
        dateFilter: Triple<Int, Int, Int>?,
        applyFilter: Boolean = false,
        todayJalaliYear: Int = PersianFormatters.getShamsiDateDaysAgo(0).year,
        includeInactive: Boolean = false
    ): ComputedInventoryReport {
        val targetJalali = if (applyFilter && dateFilter != null) {
            val (day, month, year) = dateFilter
            PersianFormatters.JalaliDate(year = year, month = month, day = day)
        } else {
            null
        }

        val yearSet = sortedSetOf<Int>()
        for (y in (todayJalaliYear - 4)..(todayJalaliYear + 1)) {
            yearSet.add(y)
        }

        // گذر یکپارچه روی فاکتورها: جمع‌آوری شماره‌فاکتورهای شناخته‌شده، سال‌ها، آمار فروش و اندیس بارکد/عنوان در O(M)
        val knownInvoiceNumbers = HashSet<String>((allInvoices.size * 4 / 3) + 16)
        val soldCountsMap = LinkedHashMap<String, Int>()
        val soldInvoiceTokens = HashSet<String>()
        val soldLegacyTitlesLower = HashSet<String>()

        for (inv in allInvoices) {
            if (inv.invoiceNumber.isNotBlank()) {
                knownInvoiceNumbers.add(inv.invoiceNumber.trim().lowercase(Locale.US))
            }
            val invJalali = resolveInvoiceJalaliDate(inv)
            if (invJalali != null) {
                yearSet.add(invJalali.year)
            }
            if (targetJalali != null && invJalali != targetJalali) {
                continue
            }
            if (inv.invoiceType.equals("BUY", ignoreCase = true)) {
                continue
            }

            val parsedItems = if (inv.itemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJson(inv.itemsJson)
            } else {
                emptyList()
            }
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

            for (soldEntry in netSoldItems) {
                val titleTrimmed = soldEntry.title.trim()
                if (titleTrimmed.isNotBlank()) {
                    soldCountsMap[titleTrimmed] = (soldCountsMap[titleTrimmed] ?: 0) + soldEntry.count.coerceAtLeast(1)
                }
                val serials = soldEntry.resolvedSerialList()
                for (serial in serials) {
                    val normSerial = GoldBarcodeUtil.normalizeBarcodeToken(serial)
                    if (normSerial.isNotBlank()) {
                        soldInvoiceTokens.add(normSerial)
                    }
                }
                val idPrefix = soldEntry.id.substringBefore("_").trim()
                if (idPrefix.isNotBlank()) {
                    val normPrefix = GoldBarcodeUtil.normalizeBarcodeToken(idPrefix)
                    if (normPrefix.isNotBlank()) {
                        soldInvoiceTokens.add(normPrefix)
                    }
                }
                if (soldEntry.barcode.isBlank() && soldEntry.serialBarcodes.isEmpty()) {
                    soldLegacyTitlesLower.add(titleTrimmed.lowercase(Locale.ROOT))
                }
            }
        }

        // گذر یکپارچه روی اقلام انبار: تفکیک موجودی، اقلام غیرفعال/مرجوعی/تعمیر/کوره، سال‌ها و ردیف‌های فروخته‌شده بدون فاکتور
        val availableItems = ArrayList<GoldItemEntity>(allItems.size)
        val filtered = ArrayList<GoldItemEntity>(allItems.size)
        val orphanSoldTokens = HashSet<String>()

        var totalAvailableWeight = 0.0
        var totalAvailableCount = 0
        var inactiveCount = 0
        var inactiveWeight = 0.0
        var returnedCount = 0
        var returnedWeight = 0.0
        var inRepairOrMeltingCount = 0
        var inRepairOrMeltingWeight = 0.0

        for (item in allItems) {
            val createdJalali = PersianFormatters.timestampToJalali(item.createdAt)
            if (createdJalali != null) {
                yearSet.add(createdJalali.year)
            }
            val soldJalali = if (item.soldTimestamp > 0L) {
                PersianFormatters.timestampToJalali(item.soldTimestamp)?.also { yearSet.add(it.year) }
            } else {
                null
            }
            val matchesCreatedDate = targetJalali == null || createdJalali == targetJalali

            if (InventoryStockChecker.isPhysicallyPresent(
                    item = item,
                    includeInactive = includeInactive,
                    includeReturned = false
                )
            ) {
                availableItems.add(item)
                if (matchesCreatedDate) {
                    filtered.add(item)
                    totalAvailableWeight += InventoryStockChecker.resolveEffectiveNetWeight(item)
                    totalAvailableCount += InventoryStockChecker.resolveInventoryUnitCount(item)
                }
            }

            if (matchesCreatedDate && item.quantity > 0) {
                if (!item.isActive &&
                    item.status != GoldItemEntity.STATUS_SOLD &&
                    item.status != GoldItemEntity.STATUS_MELTED &&
                    item.status != "مسترد به سازنده" &&
                    InventoryStockChecker.hasPositiveGoldWeight(item)
                ) {
                    inactiveCount += InventoryStockChecker.resolveInventoryUnitCount(item)
                    inactiveWeight += InventoryStockChecker.resolveEffectiveNetWeight(item)
                }
                if (item.status == GoldItemEntity.STATUS_RETURNED) {
                    returnedCount += InventoryStockChecker.resolveInventoryUnitCount(item)
                    returnedWeight += InventoryStockChecker.resolveEffectiveNetWeight(item)
                }
                if (item.status == GoldItemEntity.STATUS_IN_REPAIR || item.status == GoldItemEntity.STATUS_IN_MELTING) {
                    inRepairOrMeltingCount += InventoryStockChecker.resolveInventoryUnitCount(item)
                    inRepairOrMeltingWeight += InventoryStockChecker.resolveEffectiveNetWeight(item)
                }
            }

            // تکمیل آمار برای رکوردهای فروخته‌شده قدیمی یا دستی در انبار که فاکتور متناظر در دیتابیس ندارند
            if (item.status == GoldItemEntity.STATUS_SOLD) {
                val invNo = item.soldInvoiceNumber.trim().lowercase(Locale.US)
                if (invNo.isBlank() || !knownInvoiceNumbers.contains(invNo)) {
                    val matchesSoldDate = if (targetJalali == null) {
                        true
                    } else {
                        val effectiveJalali = if (item.soldTimestamp > 0L) soldJalali else createdJalali
                        effectiveJalali == targetJalali
                    }
                    if (matchesSoldDate) {
                        val key = item.title.trim()
                        if (key.isNotBlank()) {
                            val qty = InventoryStockChecker.resolveInventoryUnitCount(item)
                            soldCountsMap[key] = (soldCountsMap[key] ?: 0) + qty
                        }
                        val normOrphanBc = GoldBarcodeUtil.normalizeBarcodeToken(item.barcode)
                        if (normOrphanBc.isNotBlank()) {
                            orphanSoldTokens.add(normOrphanBc)
                        }
                    }
                }
            }
        }

        val bestSelling = soldCountsMap.entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
            .take(5)

        // تحلیل اقلام کم‌فروش / راکد در O(N) منحصراً روی کالاهای فعال و قابل فروش (بدون اقلام غیرفعال و مرجوعی)
        val worstSellingCandidates = ArrayList<GoldItemEntity>()
        for (availItem in availableItems) {
            if (!InventoryStockChecker.isSellableAvailable(availItem)) continue

            val hasHistoricalBatchSerialSales = targetJalali == null &&
                availItem.soldSerialBarcodes.isNotBlank() &&
                GoldBarcodeUtil.parseSerialList(availItem.soldSerialBarcodes).isNotEmpty()
            if (hasHistoricalBatchSerialSales) continue

            val batchBarcodes = if (soldInvoiceTokens.isNotEmpty() || orphanSoldTokens.isNotEmpty()) {
                GoldBarcodeUtil.resolveAllBatchBarcodes(availItem)
            } else {
                emptySet()
            }

            val soldViaInvoice = soldInvoiceTokens.isNotEmpty() && batchBarcodes.any { it in soldInvoiceTokens }
            if (soldViaInvoice) continue

            val soldViaOrphan = orphanSoldTokens.isNotEmpty() && batchBarcodes.any { it in orphanSoldTokens }
            if (soldViaOrphan) continue

            val soldViaLegacyTitleOnly = soldLegacyTitlesLower.isNotEmpty() &&
                (availItem.title.trim().lowercase(Locale.ROOT) in soldLegacyTitlesLower)
            if (soldViaLegacyTitleOnly) continue

            worstSellingCandidates.add(availItem)
        }
        val worstSelling = worstSellingCandidates
            .sortedBy { it.createdAt }
            .take(5)

        val totalSoldCount = soldCountsMap.values.sum()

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
            inactiveCount = inactiveCount,
            inactiveWeight = inactiveWeight,
            returnedCount = returnedCount,
            returnedWeight = returnedWeight,
            inRepairOrMeltingCount = inRepairOrMeltingCount,
            inRepairOrMeltingWeight = inRepairOrMeltingWeight
        )
    }

    /**
     * تولید فایل خروجی اکسل (CSV استاندارد با انکودینگ UTF-8 BOM برای نمایش صحیح حروف فارسی در مایکروسافت اکسل)
     */
    fun exportToExcelCsv(
        context: Context,
        items: List<GoldItemEntity>,
        reportDateText: String,
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (items.isEmpty() || isCancelled()) return null
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "inventory_report_${AtomicExportFileWriter.uniqueExportToken()}.csv")

            AtomicExportFileWriter.writeAtomically(file, isCancelled) { tmp ->
                FileOutputStream(tmp).use { fos ->
                    // درج BOM برای نمایش صحیح زبان فارسی در Excel
                    fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    OutputStreamWriter(fos, StandardCharsets.UTF_8).buffered().use { writer ->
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
                            if ((index and 63) == 0 && isCancelled()) return@writeAtomically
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
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun exportToExcelCsvAsync(
        context: Context,
        items: List<GoldItemEntity>,
        reportDateText: String,
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.IO) {
        exportToExcelCsv(context, items, reportDateText, isCancelled)
    }

    /**
     * تولید فایل گزارش استاندارد چاپی PDF سازگار با چاپگرها و استانداردهای حسابداری
     */
    fun exportToPdf(
        context: Context,
        items: List<GoldItemEntity>,
        reportDateText: String,
        storeName: String = "سامانه مدیریت طلا و جواهر زرنگر",
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (items.isEmpty() || isCancelled()) return null
        val pdfDocument = PdfDocument()
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "inventory_report_${AtomicExportFileWriter.uniqueExportToken()}.pdf")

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
                if (isCancelled()) return null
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

            if (isCancelled()) return null
            AtomicExportFileWriter.writeAtomically(file, isCancelled) { tmp ->
                FileOutputStream(tmp).use { out ->
                    pdfDocument.writeTo(out)
                    out.flush()
                    runCatching { out.fd.sync() }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun exportToPdfAsync(
        context: Context,
        items: List<GoldItemEntity>,
        reportDateText: String,
        storeName: String = "سامانه مدیریت طلا و جواهر زرنگر",
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        exportToPdf(context, items, reportDateText, storeName, isCancelled)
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
        excessDetailsByBarcode: Map<String, String> = emptyMap(),
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "stocktaking_audit_${AtomicExportFileWriter.uniqueExportToken()}.csv")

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

            AtomicExportFileWriter.writeAtomically(file, isCancelled) { tmp ->
                FileOutputStream(tmp).use { fos ->
                    fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
                    OutputStreamWriter(fos, StandardCharsets.UTF_8).buffered().use { writer ->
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
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun exportAuditReportToExcelCsvAsync(
        context: Context,
        targetLocation: String,
        expectedItems: List<GoldItemEntity>,
        scannedItems: List<GoldItemEntity>,
        missingItems: List<GoldItemEntity>,
        excessBarcodes: List<String>,
        reportDateText: String,
        scannedUnitsByItemId: Map<Long, Int> = emptyMap(),
        missingSerialsByItemId: Map<Long, List<String>> = emptyMap(),
        excessDetailsByBarcode: Map<String, String> = emptyMap(),
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.IO) {
        exportAuditReportToExcelCsv(
            context, targetLocation, expectedItems, scannedItems, missingItems,
            excessBarcodes, reportDateText, scannedUnitsByItemId, missingSerialsByItemId,
            excessDetailsByBarcode, isCancelled
        )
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
        excessDetailsByBarcode: Map<String, String> = emptyMap(),
        isCancelled: () -> Boolean = { false }
    ): File? {
        if (isCancelled()) return null
        val pdfDocument = PdfDocument()
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
            val file = File(reportsDir, "stocktaking_audit_${AtomicExportFileWriter.uniqueExportToken()}.pdf")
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

            if (isCancelled()) return null
            AtomicExportFileWriter.writeAtomically(file, isCancelled) { tmp ->
                FileOutputStream(tmp).use { out ->
                    pdfDocument.writeTo(out)
                    out.flush()
                    runCatching { out.fd.sync() }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            runCatching { pdfDocument.close() }
        }
    }

    suspend fun exportAuditReportToPdfAsync(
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
        excessDetailsByBarcode: Map<String, String> = emptyMap(),
        isCancelled: () -> Boolean = { false }
    ): File? = withContext(Dispatchers.Default) {
        exportAuditReportToPdf(
            context, targetLocation, expectedItems, scannedItems, missingItems,
            excessBarcodes, reportDateText, storeName, scannedUnitsByItemId,
            missingSerialsByItemId, excessDetailsByBarcode, isCancelled
        )
    }
}
