package com.example.data.db

import com.example.data.model.InvoiceGoldItem
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryStockChecker
import com.example.data.util.InvoicePaymentLogic
import com.example.ui.components.PersianFormatters

sealed class InventoryLookupResult {
    data class Found(val item: GoldItemEntity) : InventoryLookupResult()
    data object NotFound : InventoryLookupResult()
    data class Ambiguous(val query: String, val matches: List<GoldItemEntity>) : InventoryLookupResult()
}

/**
 * کوئری‌ها و الگوریتم‌های هدفمند دیتابیس برای حذف اسکن کامل جداول درون financialMutex (PERF-06 و PERF-12)
 * با حفظ ۱۰۰٪ معادل‌بودن رفتاری، اعداد فارسی/عربی، حروف کوچک/بزرگ، سریال‌ها، ساختار JSON فاکتورها
 * و سخت‌سازی کامل در برابر بارکدهای قدیمی متداخل (مثلاً zn-dup-99 در کنار ZN-DUP-99).
 */
object DatabaseTargetedQueries {

    private const val STREAM_PAGE_SIZE = 500

    fun escapeSqlLike(raw: String): String = InvoicePaginationRepository.escapeSqlLike(raw)

    private fun toArabicIndicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append('\u0660' + (ch - '0'))
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun normalizeBarcodeChar(ch: Char): Char = when {
        ch in '۰'..'۹' -> '0' + (ch - '۰')
        ch in '٠'..'٩' -> '0' + (ch - '٠')
        else -> ch.uppercaseChar()
    }

    /**
     * تطابق بدون از دست رفتن (Lossless) و بدون تخصیص رشته جدید روی JSON خام:
     * هر توکن نرمال‌شده (حاصل GoldBarcodeUtil.normalizeBarcodeToken که فاصله‌های یونیکد را حذف،
     * ارقام فارسی/عربی را انگلیسی و حروف را بزرگ می‌کند) را در JSON بررسی می‌کند.
     * تمام escapeهای JSON از جمله `\t`, `\n`, `\r`, `\f`, `\/`, `\\`, `\"`, `\b` را بدون خطا
     * تفسیر می‌کند و در صورت وجود escape یونیکد `\u` بلافاصله true برمی‌گرداند تا پارس کامل JSON انجام شود.
     */
    internal fun mayJsonContainAnyNormalizedToken(
        json: String,
        normalizedTokens: Collection<String>
    ): Boolean {
        if (json.isBlank() || normalizedTokens.isEmpty()) return false
        if (json.contains("\\u")) return true

        val len = json.length
        for (token in normalizedTokens) {
            val tLen = token.length
            if (tLen == 0) continue
            val firstChar = token[0]
            var i = 0
            while (i < len) {
                val ch = json[i]
                if (ch.isWhitespace()) {
                    i++
                    continue
                }
                val decodedStartChar: Char
                val startStep: Int
                if (ch == '\\' && i + 1 < len) {
                    val next = json[i + 1]
                    if (next == 't' || next == 'n' || next == 'r' || next == 'f') {
                        i += 2
                        continue
                    } else if (next == '/' || next == '\\' || next == '"') {
                        decodedStartChar = next
                        startStep = 2
                    } else if (next == 'b') {
                        decodedStartChar = '\b'
                        startStep = 2
                    } else {
                        decodedStartChar = ch
                        startStep = 1
                    }
                } else {
                    decodedStartChar = ch
                    startStep = 1
                }
                if (normalizeBarcodeChar(decodedStartChar) == firstChar) {
                    var k = 1
                    var j = i + startStep
                    while (k < tLen && j < len) {
                        val cj = json[j]
                        if (cj.isWhitespace()) {
                            j++
                            continue
                        }
                        val decodedChar: Char
                        val step: Int
                        if (cj == '\\' && j + 1 < len) {
                            val next = json[j + 1]
                            if (next == 't' || next == 'n' || next == 'r' || next == 'f') {
                                j += 2
                                continue
                            } else if (next == '/' || next == '\\' || next == '"') {
                                decodedChar = next
                                step = 2
                            } else if (next == 'b') {
                                decodedChar = '\b'
                                step = 2
                            } else {
                                decodedChar = cj
                                step = 1
                            }
                        } else {
                            decodedChar = cj
                            step = 1
                        }
                        if (normalizeBarcodeChar(decodedChar) != token[k]) {
                            break
                        }
                        k++
                        j += step
                    }
                    if (k == tLen) return true
                }
                i += startStep
            }
        }
        return false
    }

    private fun hasNonSpaceEdgeWhitespace(raw: String): Boolean {
        if (raw.isEmpty()) return false
        val first = raw.first()
        val last = raw.last()
        return (first.isWhitespace() && first != ' ') || (last.isWhitespace() && last != ' ')
    }

    private fun hasUnicodeCaseSensitivityRisk(raw: String): Boolean {
        return InvoicePaginationRepository.hasNonAsciiCasedChars(raw)
    }

    /**
     * یافتن مشتری بر اساس شماره تلفن نرمال‌شده با استفاده از ایندکس customers(phone)
     * و پوشش کامل داده‌های قدیمی دارای ارقام فارسی/عربی یا فاصله.
     */
    suspend fun findCustomerByNormalizedPhone(
        customerDao: CustomerDao,
        normalizedPhone: String,
        excludeCustomerId: Long = 0L
    ): CustomerEntity? {
        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(normalizedPhone).trim()
        if (cleanPhone.isBlank()) return null

        val persianPhone = PersianFormatters.toPersianDigits(cleanPhone)
        val arabicPhone = toArabicIndicDigits(cleanPhone)
        val phoneVariants = listOf(cleanPhone, persianPhone, arabicPhone).distinct()

        val directCandidates = customerDao.getCustomersByPhones(phoneVariants)
        directCandidates.firstOrNull {
            it.id != excludeCustomerId &&
                PersianFormatters.normalizeToEnglishDigits(it.phone).trim() == cleanPhone
        }?.let { return it }

        // پوشش رکوردهای قدیمی با فاصله یا کاراکتر غیرعددی (در دیتابیس تمیز ۰ ردیف برمی‌گرداند)
        val nonNormalizedCandidates = customerDao.getCustomersWithNonNormalizedPhone()
        return nonNormalizedCandidates.firstOrNull {
            it.id != excludeCustomerId &&
                PersianFormatters.normalizeToEnglishDigits(it.phone).trim() == cleanPhone
        }
    }

    /**
     * بازیابی قطعی و بدون ابهام کالا از لیست حافظه‌ای (هم‌رفتار با resolveInventoryByBarcodeOrSerialStrict):
     * - اگر دقیقاً یک کالا تطابق داشته باشد -> Found.
     * - اگر چند کالای متداخل وجود داشته باشد (مثلاً zn-dup-99 و ZN-DUP-99)، تنها در صورت تطابق دقیق
     *   یکتا (حساس به حروف کوچک/بزرگ روی barcode یا serial یا id عددی) کالا انتخاب می‌شود؛
     *   در غیر این صورت بدون انتخاب خودسرانه Ambiguous برمی‌گرداند.
     */
    fun resolveInventoryFromListStrict(
        items: List<GoldItemEntity>,
        rawBarcode: String
    ): InventoryLookupResult {
        val trimmed = rawBarcode.trim()
        if (trimmed.isBlank() || items.isEmpty()) return InventoryLookupResult.NotFound
        val norm = GoldBarcodeUtil.normalizeBarcodeToken(trimmed)
        if (norm.isBlank()) return InventoryLookupResult.NotFound

        val matched = items.filter { item ->
            GoldBarcodeUtil.matchesAnyBatchBarcode(item, norm) ||
                item.barcode.trim().equals(trimmed, ignoreCase = true) ||
                item.id.toString() == trimmed
        }.distinctBy { it.id }

        if (matched.isEmpty()) return InventoryLookupResult.NotFound
        if (matched.size == 1) return InventoryLookupResult.Found(matched.first())

        // تفکیک قطعی بر اساس تطابق دقیق (case-sensitive) بارکد اصلی
        val exactBarcodeMatches = matched.filter { it.barcode.trim() == trimmed }
        if (exactBarcodeMatches.size == 1) {
            return InventoryLookupResult.Found(exactBarcodeMatches.first())
        }

        // تفکیک قطعی بر اساس تطابق دقیق (case-sensitive) یکی از سریال‌های بسته‌بندی‌شده
        val exactSerialMatches = matched.filter { item ->
            item.serialBarcodes.split(",", "،", ";", "\n", "|").any { it.trim() == trimmed } ||
                item.soldSerialBarcodes.split(",", "،", ";", "\n", "|").any { it.trim() == trimmed }
        }
        if (exactSerialMatches.size == 1) {
            return InventoryLookupResult.Found(exactSerialMatches.first())
        }

        // تفکیک قطعی بر اساس شناسه عددی یکتا
        val numericId = trimmed.toLongOrNull()
        if (numericId != null && numericId > 0L) {
            val idMatch = matched.firstOrNull { it.id == numericId }
            if (idMatch != null) return InventoryLookupResult.Found(idMatch)
        }

        return InventoryLookupResult.Ambiguous(query = trimmed, matches = matched)
    }

    /**
     * بازیابی سخت‌گیرانه کالا بر اساس بارکد یا سریال از دیتابیس بدون بارگذاری کل جدول inventory:
     * - هرگز با LIMIT 1 به صورت خودسرانه یکی از دو بارکد قدیمی متداخل (مثل zn-dup-99 و ZN-DUP-99) را انتخاب نمی‌کند.
     * - تمام نامزدهای هم‌بارکد/هم‌سریال را جمع‌آوری کرده و نتیجه قطعی (Found / NotFound / Ambiguous) برمی‌گرداند.
     */
    suspend fun resolveInventoryByBarcodeOrSerialStrict(
        inventoryDao: InventoryDao,
        rawBarcode: String
    ): InventoryLookupResult {
        val trimmed = rawBarcode.trim()
        if (trimmed.isBlank()) return InventoryLookupResult.NotFound

        val norm = GoldBarcodeUtil.normalizeBarcodeToken(trimmed)
        if (norm.isBlank()) return InventoryLookupResult.NotFound
        val persianNorm = PersianFormatters.toPersianDigits(norm)
        val arabicNorm = toArabicIndicDigits(norm)

        val candidatesById = LinkedHashMap<Long, GoldItemEntity>()

        // ۱. جستجوی مستقیم ایندکس‌شده روی ستون barcode (COLLATE NOCASE تمام حالات بزرگ/کوچک را برمی‌گرداند)
        val barcodeVariants = listOf(trimmed, norm, persianNorm, arabicNorm)
            .filter { it.isNotBlank() }
            .distinct()
        inventoryDao.getItemsByBarcodes(barcodeVariants).forEach { candidatesById[it.id] = it }

        // ۲. بررسی شناسه عددی مستقیم (PK lookup)
        val numericId = trimmed.toLongOrNull() ?: norm.toLongOrNull()
        if (numericId != null && numericId > 0L) {
            inventoryDao.getItemById(numericId)?.let { candidatesById[it.id] = it }
        }

        // ۳. جستجوی هدفمند در ردیف‌های دارای سریال بسته‌بندی‌شده (فعال یا فروخته‌شده)
        val escapedNorm = escapeSqlLike(norm)
        val escapedRaw = escapeSqlLike(trimmed)
        if (escapedNorm.isNotEmpty() || escapedRaw.isNotEmpty()) {
            inventoryDao.getItemsWithSerialToken(
                escapedToken1 = escapedNorm.ifEmpty { escapedRaw },
                escapedToken2 = escapedRaw.ifEmpty { escapedNorm }
            ).forEach { candidatesById[it.id] = it }
            if (persianNorm != norm && persianNorm.isNotBlank()) {
                inventoryDao.getItemsWithSerialToken(
                    escapedToken1 = escapeSqlLike(persianNorm),
                    escapedToken2 = escapeSqlLike(arabicNorm)
                ).forEach { candidatesById[it.id] = it }
            }
        }

        // ۴. پوشش بارکدهای قدیمی غیرمتعارف (مثلاً دارای فاصله در وسط بارکد یا کاراکترهای غیرASCII)
        // اگر نامزدی یافت نشد یا ورودی غیرمتعارف است یا جدول رکورد غیرمتعارف دارد، بررسی شود تا هیچ برخوردی پنهان نماند
        val nonStandardCandidates = inventoryDao.getItemsWithNonStandardBarcodesOrSerials()
        nonStandardCandidates.forEach { candidatesById[it.id] = it }

        return resolveInventoryFromListStrict(candidatesById.values.toList(), trimmed)
    }

    /**
     * بازیابی کالا بر اساس بارکد یا سریال (در صورت ابهام بین دو بارکد قدیمی متداخل، null برمی‌گرداند
     * و هرگز یکی را خودسرانه انتخاب نمی‌کند).
     */
    suspend fun resolveInventoryByBarcodeOrSerial(
        inventoryDao: InventoryDao,
        rawBarcode: String
    ): GoldItemEntity? {
        return when (val result = resolveInventoryByBarcodeOrSerialStrict(inventoryDao, rawBarcode)) {
            is InventoryLookupResult.Found -> result.item
            is InventoryLookupResult.NotFound,
            is InventoryLookupResult.Ambiguous -> null
        }
    }

    /**
     * بررسی وجود تداخل بارکد یا سریال با سایر کالاهای انبار بدون بارگذاری کل جدول inventory.
     */
    suspend fun hasBarcodeOrSerialConflict(
        inventoryDao: InventoryDao,
        candidateTokens: Collection<String>,
        excludeItemId: Long = 0L
    ): Boolean {
        val normalizedTokens = candidateTokens
            .map { GoldBarcodeUtil.normalizeBarcodeToken(it) }
            .filter { it.isNotBlank() }
            .distinct()
        if (normalizedTokens.isEmpty()) return false
        val tokenSet = normalizedTokens.toSet()

        val lookupVariants = buildList(normalizedTokens.size * 3) {
            for (t in normalizedTokens) {
                add(t)
                val p = PersianFormatters.toPersianDigits(t)
                if (p != t) add(p)
                val a = toArabicIndicDigits(t)
                if (a != t) add(a)
            }
        }.distinct()

        for (chunk in lookupVariants.chunked(200)) {
            val matches = inventoryDao.getItemsByBarcodes(chunk)
            if (matches.any { item ->
                    item.id != excludeItemId &&
                        GoldBarcodeUtil.resolveAllBatchBarcodes(item).any { it in tokenSet }
                }
            ) {
                return true
            }
        }

        for (t in normalizedTokens) {
            val escapedEng = escapeSqlLike(t)
            val escapedFa = escapeSqlLike(PersianFormatters.toPersianDigits(t))
            val serialCandidates = inventoryDao.getItemsWithSerialToken(escapedEng, escapedFa)
            if (serialCandidates.any { item ->
                    item.id != excludeItemId &&
                        GoldBarcodeUtil.resolveAllBatchBarcodes(item).any { it in tokenSet }
                }
            ) {
                return true
            }
        }

        val nonStandard = inventoryDao.getItemsWithNonStandardBarcodesOrSerials()
        return nonStandard.any { item ->
            item.id != excludeItemId &&
                GoldBarcodeUtil.resolveAllBatchBarcodes(item).any { it in tokenSet }
        }
    }

    /**
     * همانند GoldBarcodeUtil.findBarcodeOrSerialConflict ولی بدون بارگذاری کل جدول inventory.
     * در صورت تداخل، دقیقاً کد تکراری را برمی‌گرداند تا پیام خطا کاملاً یکسان باقی بماند.
     */
    suspend fun findBarcodeOrSerialConflictToken(
        inventoryDao: InventoryDao,
        candidateBaseBarcode: String,
        quantity: Int,
        isPackaged: Boolean,
        excludeItemId: Long = 0L,
        candidateSerialsOverride: List<String>? = null
    ): String? {
        val normBase = GoldBarcodeUtil.normalizeBarcodeToken(candidateBaseBarcode)
        val candidateCodes = buildList {
            if (normBase.isNotBlank()) add(normBase)
            if (candidateSerialsOverride != null) {
                candidateSerialsOverride
                    .map { GoldBarcodeUtil.normalizeBarcodeToken(it) }
                    .filter { it.isNotBlank() }
                    .forEach { add(it) }
            } else if (isPackaged && normBase.isNotBlank()) {
                addAll(
                    GoldBarcodeUtil.generateBatchSerialList(
                        baseBarcode = normBase,
                        quantity = quantity
                    )
                )
            }
        }.distinct()
        if (candidateCodes.isEmpty()) return null

        val lookupVariants = buildList(candidateCodes.size * 3) {
            for (t in candidateCodes) {
                add(t)
                val p = PersianFormatters.toPersianDigits(t)
                if (p != t) add(p)
                val a = toArabicIndicDigits(t)
                if (a != t) add(a)
            }
        }.distinct()

        for (chunk in lookupVariants.chunked(200)) {
            val matches = inventoryDao.getItemsByBarcodes(chunk)
            for (item in matches) {
                if (item.id == excludeItemId) continue
                val existingCodes = GoldBarcodeUtil.resolveAllBatchBarcodes(item)
                val hit = candidateCodes.firstOrNull { it in existingCodes }
                if (hit != null) return hit
            }
        }

        for (t in candidateCodes) {
            val escapedEng = escapeSqlLike(t)
            val escapedFa = escapeSqlLike(PersianFormatters.toPersianDigits(t))
            val serialCandidates = inventoryDao.getItemsWithSerialToken(escapedEng, escapedFa)
            for (item in serialCandidates) {
                if (item.id == excludeItemId) continue
                val existingCodes = GoldBarcodeUtil.resolveAllBatchBarcodes(item)
                val hit = candidateCodes.firstOrNull { it in existingCodes }
                if (hit != null) return hit
            }
        }

        val nonStandard = inventoryDao.getItemsWithNonStandardBarcodesOrSerials()
        for (item in nonStandard) {
            if (item.id == excludeItemId) continue
            val existingCodes = GoldBarcodeUtil.resolveAllBatchBarcodes(item)
            val hit = candidateCodes.firstOrNull { it in existingCodes }
            if (hit != null) return hit
        }

        return null
    }

    /**
     * تولید بارکد ساختاری یکتا (و در صورت بسته‌بندی‌بودن، بدون تداخل در سریال‌هایش) بدون بارگذاری کل جدول inventory.
     */
    suspend fun generateUniqueStructuredBarcode(
        inventoryDao: InventoryDao,
        category: String,
        title: String,
        parentId: Long,
        partNumber: Int,
        quantity: Int = 1,
        isPackaged: Boolean = false,
        additionalReserved: Set<String> = emptySet()
    ): String {
        val localReserved = additionalReserved
            .map { GoldBarcodeUtil.normalizeBarcodeToken(it) }
            .filter { it.isNotBlank() }
            .toMutableSet()

        var offset = 0
        while (offset < 200) {
            val candidate = GoldBarcodeUtil.generateStructuredBarcode(
                category = category,
                title = title,
                parentId = parentId,
                partNumber = partNumber + offset,
                existingBarcodes = localReserved
            )
            val norm = GoldBarcodeUtil.normalizeBarcodeToken(candidate)
            val serials = if (isPackaged && quantity > 1) {
                GoldBarcodeUtil.generateBatchSerialList(candidate, quantity)
            } else {
                emptyList()
            }
            val checkTokens = buildList {
                add(norm)
                addAll(serials)
            }
            val localConflict = checkTokens.any { it in localReserved }
            if (!localConflict && !hasBarcodeOrSerialConflict(inventoryDao, checkTokens)) {
                return candidate
            }
            localReserved.addAll(checkTokens)
            offset++
        }
        return GoldBarcodeUtil.normalizeBarcodeToken("ZN-${parentId}-${partNumber}-${System.nanoTime() % 1000000}")
    }

    /**
     * بررسی ۱۰۰٪ بدون اتلاف (Lossless) مجوز حذف کالای انبار بدون بارگذاری کل ۵۰٬۰۰۰ فاکتور در RAM:
     * - مراحل ۱ تا ۳ (وضعیت‌های قفل‌شده و سبد باز) در O(1) بدون دسترسی به جدول فاکتورها.
     * - مرحله ۴ الف: بررسی سریع شماره فاکتور متصل با `TRIM(invoiceNumber) = :soldInvNo COLLATE NOCASE`.
     * - مرحله ۴ ب: اسکن صفحه‌بندی‌شده سبک (فقط ۷ ستون ضروری در صفحات ۵۰۰ تایی با مصرف حافظه ثابت ~۱MB)
     *   همراه با پیش‌فیلتر ریاضیِ بدون اتلاف روی جریان کاراکترهای نرمال‌شده (پوشش کامل فاصله داخلی،
     *   فاصله‌های یونیکد، ارقام فارسی/عربی، حروف کوچک/بزرگ، escape اسلش/یونیکد، سریال‌ها و پیشوند id)
     *   و تصمیم نهایی دقیقاً هم‌ارز با InventoryStockChecker.checkDeletePermission.
     */
    suspend fun checkInventoryDeletePermissionTargeted(
        salesInvoiceDao: SalesInvoiceDao,
        item: GoldItemEntity,
        activeInvoiceCartItems: List<InvoiceGoldItem>
    ): InventoryStockChecker.DeleteDecision {
        // مراحل ۱ تا ۳ (وضعیت‌های قفل‌شده و سبد باز) اصلاً نیازی به جدول فاکتورها ندارند
        if (item.status == GoldItemEntity.STATUS_IN_MELTING ||
            item.status == GoldItemEntity.STATUS_IN_SALE ||
            item.status == GoldItemEntity.STATUS_IN_REPAIR ||
            item.status == GoldItemEntity.STATUS_MELTED ||
            item.status == "مسترد به سازنده" ||
            activeInvoiceCartItems.any { it.containsAnyBatchMatch(item) }
        ) {
            return InventoryStockChecker.checkDeletePermission(
                item = item,
                activeInvoiceCartItems = activeInvoiceCartItems,
                allSalesInvoices = emptyList()
            )
        }

        // ۴-الف: بررسی سریع شماره فاکتور فروش متصل (با TRIM و ignoreCase)
        val soldInvNo = item.soldInvoiceNumber.trim()
        if (soldInvNo.isNotBlank()) {
            val quickByNo = salesInvoiceDao.getInvoicesByNumberTrimmedIgnoreCase(soldInvNo)
            if (quickByNo.isNotEmpty()) {
                val quickDecision = InventoryStockChecker.checkDeletePermission(
                    item = item,
                    activeInvoiceCartItems = activeInvoiceCartItems,
                    allSalesInvoices = quickByNo
                )
                if (quickDecision is InventoryStockChecker.DeleteDecision.Blocked) {
                    return quickDecision
                }
            }
        }

        // ۴-ب: پیمایش صفحه‌بندی‌شده سبک و ۱۰۰٪ بدون اتلاف (حداکثر ۵۰۰ ردیف ۷-ستونی در لحظه)
        val batchTokens = GoldBarcodeUtil.resolveAllBatchBarcodes(item)
        val needFullSoldNoScan = soldInvNo.isNotBlank() &&
            (hasNonSpaceEdgeWhitespace(item.soldInvoiceNumber) || hasUnicodeCaseSensitivityRisk(soldInvNo))
        var firstItemMatchInvoiceNumber: String? = null

        var hasCursor = 0
        var cursorTs = Long.MAX_VALUE
        var cursorId = Long.MAX_VALUE
        while (true) {
            val page = salesInvoiceDao.getActiveSellDeleteCheckPage(
                hasCursor = hasCursor,
                cursorTimestamp = cursorTs,
                cursorId = cursorId,
                limit = STREAM_PAGE_SIZE
            )
            if (page.isEmpty()) break

            for (row in page) {
                if (row.invoiceType.equals("BUY", ignoreCase = true)) continue

                val sameSoldNo = soldInvNo.isNotBlank() &&
                    row.invoiceNumber.trim().equals(soldInvNo, ignoreCase = true)

                val mightMatchItems = batchTokens.isNotEmpty() &&
                    row.itemsJson.isNotBlank() &&
                    mayJsonContainAnyNormalizedToken(row.itemsJson, batchTokens)

                if (!sameSoldNo && !mightMatchItems) continue

                val parsedItems = if (row.itemsJson.isNotBlank()) {
                    InvoiceGoldItem.listFromJson(row.itemsJson)
                } else {
                    emptyList()
                }
                val effectiveActiveItems = when {
                    !row.isVoided -> parsedItems
                    row.replacedByInvoiceNumber.isNotBlank() -> emptyList()
                    row.returnedItemsJson.isNotBlank() && parsedItems.isNotEmpty() -> {
                        val retItems = InvoiceGoldItem.listFromJson(row.returnedItemsJson)
                        InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, retItems)
                    }
                    else -> emptyList()
                }

                val isInvoiceStillActive = !row.isVoided || effectiveActiveItems.isNotEmpty()
                if (!isInvoiceStillActive) continue

                if (sameSoldNo && (!row.isVoided || effectiveActiveItems.any { it.containsAnyBatchMatch(item) })) {
                    return InventoryStockChecker.DeleteDecision.Blocked(
                        reason = "این کالا متصل به فاکتور فعال شماره ${row.invoiceNumber} است. برای جلوگیری از اختلال در کاردکس و مرجوعی، ابتدا فاکتور مربوطه را ابطال یا حذف کنید."
                    )
                }

                if (firstItemMatchInvoiceNumber == null && effectiveActiveItems.any { it.containsAnyBatchMatch(item) }) {
                    firstItemMatchInvoiceNumber = row.invoiceNumber
                    if (!needFullSoldNoScan) {
                        val subjectLabel = if (item.status == GoldItemEntity.STATUS_SOLD) "این کالا" else "بخشی از این پارت"
                        return InventoryStockChecker.DeleteDecision.Blocked(
                            reason = "$subjectLabel متصل به فاکتور فعال شماره $firstItemMatchInvoiceNumber است. برای جلوگیری از اختلال در کاردکس و مرجوعی، ابتدا فاکتور مربوطه را ابطال یا حذف کنید."
                        )
                    }
                }
            }

            val lastRow = page.last()
            hasCursor = 1
            cursorTs = lastRow.timestamp
            cursorId = lastRow.id
            if (page.size < STREAM_PAGE_SIZE) break
        }

        if (firstItemMatchInvoiceNumber != null) {
            val subjectLabel = if (item.status == GoldItemEntity.STATUS_SOLD) "این کالا" else "بخشی از این پارت"
            return InventoryStockChecker.DeleteDecision.Blocked(
                reason = "$subjectLabel متصل به فاکتور فعال شماره $firstItemMatchInvoiceNumber است. برای جلوگیری از اختلال در کاردکس و مرجوعی، ابتدا فاکتور مربوطه را ابطال یا حذف کنید."
            )
        }

        return InventoryStockChecker.checkDeletePermission(
            item = item,
            activeInvoiceCartItems = activeInvoiceCartItems,
            allSalesInvoices = emptyList()
        )
    }

    /**
     * بررسی وجود سابقه فاکتور برای یک خانواده مدل (جهت قفل تغییر عیار/وزن در updateModelFamilyDetails)
     * با حفظ ۱۰۰٪ معادل‌بودن رفتاری (شماره فاکتور، بارکد، عنوان، itemsJson و رفتار محافظه‌کارانه هنگام JSON خراب)
     * و با خواندن صفحه‌بندی‌شده projection کم‌حجم به جای بارگذاری کامل کل جدول sales_invoices.
     */
    suspend fun hasModelFamilyInvoiceHistoryTargeted(
        salesInvoiceDao: SalesInvoiceDao,
        familyBatches: List<GoldItemEntity>
    ): Boolean {
        if (familyBatches.isEmpty()) return false

        // ۱. بررسی سریع و ایندکس‌شده شماره فاکتورهای فروش ثبت‌شده روی پارت‌ها (با TRIM و ignoreCase)
        val soldNumbers = familyBatches
            .map { it.soldInvoiceNumber.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        for (invNo in soldNumbers) {
            if (salesInvoiceDao.existsByInvoiceNumberTrimmedIgnoreCase(invNo)) {
                return true
            }
        }

        val rawBarcodes = familyBatches.mapNotNull { it.barcode.trim().takeIf { b -> b.isNotBlank() } }.toSet()
        val normalizedBarcodes = familyBatches
            .flatMap { GoldBarcodeUtil.resolveAllBatchBarcodes(it) }
            .filter { it.isNotBlank() }
            .toSet()
        val titles = familyBatches.mapNotNull { it.title.trim().takeIf { t -> t.isNotBlank() } }.toSet()

        // ۲. بررسی صفحه‌بندی‌شده با projection سبک (۴ ستون) و خروج زودهنگام در نخستین تطابق یا JSON آسیب‌دیده
        var lastId = 0L
        while (true) {
            val page = salesInvoiceDao.getInvoiceHistoryCheckPage(lastId, STREAM_PAGE_SIZE)
            if (page.isEmpty()) break
            for (inv in page) {
                val matchSoldNum = familyBatches.any { b ->
                    inv.invoiceNumber.isNotBlank() && b.soldInvoiceNumber.isNotBlank() &&
                        inv.invoiceNumber.trim().equals(b.soldInvoiceNumber.trim(), ignoreCase = true)
                }
                if (matchSoldNum) return true

                val invTitle = inv.itemTitle.trim()
                if (titles.any { t -> invTitle.equals(t, ignoreCase = true) } ||
                    rawBarcodes.any { bc -> invTitle.contains(bc, ignoreCase = true) } ||
                    normalizedBarcodes.any { bc -> invTitle.contains(bc, ignoreCase = true) }
                ) {
                    return true
                }

                if (inv.itemsJson.isNotBlank()) {
                    val matchedInJson = try {
                        InvoiceGoldItem.listFromJsonStrict(inv.itemsJson).any { pItem ->
                            val pBc = pItem.barcode.trim()
                            val pBcNorm = GoldBarcodeUtil.normalizeBarcodeToken(pBc)
                            val pId = pItem.id.trim()
                            val pIdBase = if (pId.contains("_")) pId.substringBefore("_").trim() else pId
                            val pIdNorm = GoldBarcodeUtil.normalizeBarcodeToken(pId)
                            val pIdBaseNorm = GoldBarcodeUtil.normalizeBarcodeToken(pIdBase)
                            val pTitle = pItem.title.trim()
                            (pBcNorm.isNotBlank() && pBcNorm in normalizedBarcodes) ||
                                (pIdNorm.isNotBlank() && pIdNorm in normalizedBarcodes) ||
                                (pIdBaseNorm.isNotBlank() && pIdBaseNorm in normalizedBarcodes) ||
                                rawBarcodes.any { bc ->
                                    (pBc.isNotBlank() && pBc.equals(bc, ignoreCase = true)) ||
                                        pId.equals(bc, ignoreCase = true) ||
                                        pIdBase.equals(bc, ignoreCase = true) ||
                                        pTitle.contains(bc, ignoreCase = true)
                                } ||
                                titles.any { t -> pTitle.equals(t, ignoreCase = true) }
                        }
                    } catch (_: Exception) {
                        true
                    }
                    if (matchedInJson) return true
                }
            }
            lastId = page.last().id
            if (page.size < STREAM_PAGE_SIZE) break
        }
        return false
    }

    suspend fun findLegacyUnlinkedInvoicesForCustomer(
        salesInvoiceDao: SalesInvoiceDao,
        customer: CustomerEntity
    ): List<SalesInvoiceEntity> {
        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone).trim()
        val persianPhone = PersianFormatters.toPersianDigits(cleanPhone)
        val cleanName = customer.name.trim()
        val escapedName = escapeSqlLike(cleanName)
        val unicodeFallback = if (cleanName.isNotEmpty() && hasUnicodeCaseSensitivityRisk(cleanName)) 1 else 0
        val candidates = salesInvoiceDao.getLegacyUnlinkedInvoicesForCustomer(
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = cleanName,
            escapedName = escapedName,
            unicodeNameFallback = unicodeFallback
        )
        return candidates.filter { inv ->
            inv.customerId == 0L && CustomerCreditCalculator.invoiceBelongsToCustomer(inv, customer)
        }
    }

    suspend fun findLegacyUnlinkedCreditsForCustomer(
        customerCreditDao: CustomerCreditDao,
        customer: CustomerEntity
    ): List<CustomerCreditEntity> {
        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone).trim()
        val persianPhone = PersianFormatters.toPersianDigits(cleanPhone)
        val cleanName = customer.name.trim()
        val escapedName = escapeSqlLike(cleanName)
        val unicodeFallback = if (cleanName.isNotEmpty() && hasUnicodeCaseSensitivityRisk(cleanName)) 1 else 0
        val candidates = customerCreditDao.getLegacyUnlinkedCreditsForCustomer(
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = cleanName,
            escapedName = escapedName,
            unicodeNameFallback = unicodeFallback
        )
        return candidates.filter { cr ->
            cr.customerId == 0L && CustomerCreditCalculator.creditBelongsToCustomer(cr, customer)
        }
    }

    suspend fun countUnsettledInvoicesForCustomer(
        salesInvoiceDao: SalesInvoiceDao,
        customer: CustomerEntity
    ): Int {
        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone).trim()
        val persianPhone = PersianFormatters.toPersianDigits(cleanPhone)
        val cleanName = customer.name.trim()
        val escapedName = escapeSqlLike(cleanName)
        val unicodeFallback = if (cleanName.isNotEmpty() && hasUnicodeCaseSensitivityRisk(cleanName)) 1 else 0
        val candidates = salesInvoiceDao.getUnsettledInvoicesForCustomerCandidates(
            customerId = customer.id,
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = cleanName,
            escapedName = escapedName,
            unicodeNameFallback = unicodeFallback,
            tolerance = InvoicePaymentLogic.SETTLEMENT_TOLERANCE
        )
        return candidates.count { inv ->
            !inv.isVoided &&
                !inv.isSettled &&
                inv.remainingAmount > InvoicePaymentLogic.SETTLEMENT_TOLERANCE &&
                CustomerCreditCalculator.invoiceBelongsToCustomer(inv, customer)
        }
    }

    suspend fun countActiveCreditsForCustomer(
        customerCreditDao: CustomerCreditDao,
        customer: CustomerEntity
    ): Int {
        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone).trim()
        val persianPhone = PersianFormatters.toPersianDigits(cleanPhone)
        val cleanName = customer.name.trim()
        val escapedName = escapeSqlLike(cleanName)
        val unicodeFallback = if (cleanName.isNotEmpty() && hasUnicodeCaseSensitivityRisk(cleanName)) 1 else 0
        val candidates = customerCreditDao.getActiveCreditsForCustomerCandidates(
            customerId = customer.id,
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = cleanName,
            escapedName = escapedName,
            unicodeNameFallback = unicodeFallback
        )
        return candidates.count { credit ->
            CustomerCreditCalculator.isCreditCurrentlyActive(credit) &&
                CustomerCreditCalculator.creditBelongsToCustomer(credit, customer)
        }
    }
}
