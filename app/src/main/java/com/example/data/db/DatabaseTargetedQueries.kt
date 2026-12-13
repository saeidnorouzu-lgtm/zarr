package com.example.data.db

import com.example.data.model.InvoiceGoldItem
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryStockChecker
import com.example.data.util.InvoicePaymentLogic
import com.example.ui.components.PersianFormatters

/**
 * کوئری‌ها و الگوریتم‌های هدفمند دیتابیس برای حذف اسکن کامل جداول درون financialMutex (PERF-06 و PERF-12)
 * با حفظ ۱۰۰٪ معادل‌بودن رفتاری، اعداد فارسی/عربی، حروف کوچک/بزرگ، سریال‌ها و ساختار JSON فاکتورها.
 */
object DatabaseTargetedQueries {

    private const val STREAM_PAGE_SIZE = 500
    private const val MAX_DIRECT_TOKEN_PREFILTER_GROUPS = 12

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

    /**
     * یافتن مشتری بر اساس شماره تلفن نرمال‌شده با استفاده از ایندکس customers(phone)
     * و پوشش کامل داده‌های قدیمی دارای ارقام فارسی یا فاصله.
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
     * بازیابی کالا بر اساس بارکد یا سریال (با حفظ کامل حروف کوچک/بزرگ، اعداد فارسی/عربی،
     * بارکدهای قدیمی، سریال‌های فعال/فروخته‌شده و شناسه عددی) بدون بارگذاری کل جدول inventory.
     */
    suspend fun resolveInventoryByBarcodeOrSerial(
        inventoryDao: InventoryDao,
        rawBarcode: String
    ): GoldItemEntity? {
        val trimmed = rawBarcode.trim()
        if (trimmed.isBlank()) return null

        val norm = GoldBarcodeUtil.normalizeBarcodeToken(trimmed)
        val persianNorm = PersianFormatters.toPersianDigits(norm)
        val arabicNorm = toArabicIndicDigits(norm)

        // ۱. جستجوی مستقیم ایندکس‌شده روی ستون barcode (COLLATE NOCASE)
        inventoryDao.findAvailableItemByBarcode(trimmed, norm)?.let { return it }
        if (persianNorm != trimmed && persianNorm != norm) {
            inventoryDao.findAvailableItemByBarcode(persianNorm, arabicNorm)?.let { return it }
        }

        val barcodeVariants = listOf(trimmed, norm, persianNorm, arabicNorm)
            .filter { it.isNotBlank() }
            .distinct()
        val directMatches = inventoryDao.getItemsByBarcodes(barcodeVariants)
        if (directMatches.isNotEmpty()) {
            resolveInventoryFromCandidates(directMatches, trimmed)?.let { return it }
        }

        // ۲. بررسی شناسه عددی مستقیم (PK lookup)
        val numericId = trimmed.toLongOrNull() ?: norm.toLongOrNull()
        if (numericId != null && numericId > 0L) {
            inventoryDao.getItemById(numericId)?.let { return it }
        }

        // ۳. جستجوی هدفمند در ردیف‌های دارای سریال بسته‌بندی‌شده (فعال یا فروخته‌شده)
        val escapedNorm = escapeSqlLike(norm)
        val escapedRaw = escapeSqlLike(trimmed)
        if (escapedNorm.isNotEmpty() || escapedRaw.isNotEmpty()) {
            val serialMatches = inventoryDao.getItemsWithSerialToken(
                escapedToken1 = escapedNorm.ifEmpty { escapedRaw },
                escapedToken2 = escapedRaw.ifEmpty { escapedNorm }
            )
            if (serialMatches.isNotEmpty()) {
                resolveInventoryFromCandidates(serialMatches, trimmed)?.let { return it }
            }
            if (persianNorm != norm && persianNorm.isNotBlank()) {
                val persianSerialMatches = inventoryDao.getItemsWithSerialToken(
                    escapedToken1 = escapeSqlLike(persianNorm),
                    escapedToken2 = escapeSqlLike(arabicNorm)
                )
                if (persianSerialMatches.isNotEmpty()) {
                    resolveInventoryFromCandidates(persianSerialMatches, trimmed)?.let { return it }
                }
            }
        }

        // ۴. پوشش نهایی بارکدهای قدیمی غیرمتعارف (مثلاً دارای فاصله در وسط بارکد)
        val nonStandardCandidates = inventoryDao.getItemsWithNonStandardBarcodesOrSerials()
        return resolveInventoryFromCandidates(nonStandardCandidates, trimmed)
    }

    private fun resolveInventoryFromCandidates(
        items: List<GoldItemEntity>,
        rawBarcode: String
    ): GoldItemEntity? {
        if (items.isEmpty()) return null
        val trimmed = rawBarcode.trim()
        val norm = GoldBarcodeUtil.normalizeBarcodeToken(trimmed)
        if (norm.isBlank()) return null

        val matched = items.filter { item ->
            GoldBarcodeUtil.matchesAnyBatchBarcode(item, norm) ||
                item.barcode.trim().equals(trimmed, ignoreCase = true) ||
                item.id.toString() == trimmed
        }
        if (matched.isEmpty()) return null
        return matched.sortedWith(
            compareByDescending<GoldItemEntity> { it.isActive }
                .thenBy {
                    when (it.status) {
                        GoldItemEntity.STATUS_IN_SALE -> 0
                        GoldItemEntity.STATUS_AVAILABLE -> 1
                        else -> 2
                    }
                }
                .thenByDescending { it.quantity }
                .thenByDescending { it.id }
        ).first()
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

        // ۱. بررسی سریع روی ستون ایندکس‌شده barcode (هم انگلیسی و هم ارقام فارسی/عربی)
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

        // ۲. بررسی در ردیف‌های دارای سریال بسته‌بندی‌شده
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

        // ۳. بررسی رکوردهای قدیمی با فاصله در بارکد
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
        val candidateSet = candidateCodes.toSet()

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

        return if (candidateSet.isEmpty()) null else null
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
     * بررسی مجوز حذف کالای انبار بدون بارگذاری تمام ۵۰٬۰۰۰ فاکتور در RAM.
     * نکته حیاتی: SQL LIKE صرفاً به‌عنوان پیش‌فیلتر ایمن (همراه با پوشش ارقام فارسی و escape اسلش JSON)
     * به کار می‌رود و تصمیم قطعی منحصراً پس از پارس ساختاری JSON در InventoryStockChecker گرفته می‌شود.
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

        val candidatesById = LinkedHashMap<Long, SalesInvoiceEntity>()

        // ۱. بررسی سریع و ایندکس‌شده شماره فاکتور فروش متصل
        val soldInvNo = item.soldInvoiceNumber.trim()
        if (soldInvNo.isNotBlank()) {
            salesInvoiceDao.getInvoicesByNumber(soldInvNo).forEach { inv ->
                candidatesById[inv.id] = inv
            }
            if (candidatesById.isNotEmpty()) {
                val quickDecision = InventoryStockChecker.checkDeletePermission(
                    item = item,
                    activeInvoiceCartItems = activeInvoiceCartItems,
                    allSalesInvoices = candidatesById.values.toList()
                )
                if (quickDecision is InventoryStockChecker.DeleteDecision.Blocked) {
                    return quickDecision
                }
            }
        }

        // ۲. استخراج توکن‌های حداقلی برای پیش‌فیلتر ایمن روی itemsJson
        val minimalTokens = extractMinimalSearchTokensForBatches(listOf(item))
        if (minimalTokens == null) {
            // حالت نادر: بارکد خالی یا تعداد بسیار زیاد سریال مستقل -> اسکن صفحه‌بندی‌شده کم‌حافظه با خروج زودهنگام
            var lastId = 0L
            while (true) {
                val page = salesInvoiceDao.getActiveSellInvoicesPage(lastId, STREAM_PAGE_SIZE)
                if (page.isEmpty()) break
                val pageDecision = InventoryStockChecker.checkDeletePermission(
                    item = item,
                    activeInvoiceCartItems = activeInvoiceCartItems,
                    allSalesInvoices = page
                )
                if (pageDecision is InventoryStockChecker.DeleteDecision.Blocked) {
                    return pageDecision
                }
                lastId = page.last().id
                if (page.size < STREAM_PAGE_SIZE) break
            }
            return InventoryStockChecker.checkDeletePermission(
                item = item,
                activeInvoiceCartItems = activeInvoiceCartItems,
                allSalesInvoices = emptyList()
            )
        }

        for (token in minimalTokens) {
            val variants = buildJsonLikeVariants(token)
            val matched = salesInvoiceDao.getActiveSellInvoicesMatchingTokens(
                t1 = variants[0],
                t2 = variants[1],
                t3 = variants[2]
            )
            matched.forEach { inv -> candidatesById[inv.id] = inv }
            if (matched.isNotEmpty()) {
                val interim = InventoryStockChecker.checkDeletePermission(
                    item = item,
                    activeInvoiceCartItems = activeInvoiceCartItems,
                    allSalesInvoices = candidatesById.values.toList()
                )
                if (interim is InventoryStockChecker.DeleteDecision.Blocked) {
                    return interim
                }
            }
        }

        return InventoryStockChecker.checkDeletePermission(
            item = item,
            activeInvoiceCartItems = activeInvoiceCartItems,
            allSalesInvoices = candidatesById.values.toList()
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

        // ۱. بررسی سریع و ایندکس‌شده شماره فاکتورهای فروش ثبت‌شده روی پارت‌ها
        val soldNumbers = familyBatches
            .map { it.soldInvoiceNumber.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        for (invNo in soldNumbers) {
            if (salesInvoiceDao.existsByInvoiceNumber(invNo)) {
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
                        inv.invoiceNumber.trim() == b.soldInvoiceNumber.trim()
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

    /**
     * استخراج کوچک‌ترین مجموعه توکن‌های پوشش‌دهنده برای پیش‌فیلتر ایمن SQL LIKE.
     * اگر هر پارت بارکد خالی داشت یا تعداد توکن‌های مستقل از حد مجاز بیشتر شد، null برمی‌گرداند تا اسکن صفحه‌بندی‌شده اجرا شود.
     */
    private fun extractMinimalSearchTokensForBatches(batches: List<GoldItemEntity>): List<String>? {
        val allTokens = LinkedHashSet<String>()
        for (batch in batches) {
            val resolved = GoldBarcodeUtil.resolveAllBatchBarcodes(batch)
            if (resolved.isEmpty()) return null
            // اگر بارکد اصلی پارت شامل کاراکتر غیرمعمول یا فاصله باشد، به fallback صفحه‌بندی‌شده برو
            if (batch.barcode.contains(' ')) return null
            allTokens.addAll(resolved)
        }
        // حذف توکن‌های زیرمجموعه: اگر "ZN-001" وجود دارد، "ZN-001-S1" به‌طور خودکار با LIKE '%ZN-001%' پوشش داده می‌شود
        val sortedByLen = allTokens.sortedBy { it.length }
        val minimal = mutableListOf<String>()
        for (tok in sortedByLen) {
            if (minimal.none { shorter -> tok.contains(shorter, ignoreCase = true) }) {
                minimal.add(tok)
            }
        }
        if (minimal.isEmpty() || minimal.size > MAX_DIRECT_TOKEN_PREFILTER_GROUPS) {
            return null
        }
        return minimal
    }

    private fun buildJsonLikeVariants(normToken: String): Array<String> {
        val escapedEng = escapeSqlLike(normToken)
        val persian = PersianFormatters.toPersianDigits(normToken)
        val escapedFa = if (persian != normToken) escapeSqlLike(persian) else ""
        // در org.json کاراکتر '/' می‌تواند به‌صورت '\/' ذخیره شود
        val jsonEscapedSlash = if (normToken.contains('/')) {
            escapeSqlLike(normToken.replace("/", "\\/"))
        } else {
            val arabic = toArabicIndicDigits(normToken)
            if (arabic != normToken) escapeSqlLike(arabic) else ""
        }
        return arrayOf(escapedEng, escapedFa, jsonEscapedSlash)
    }

    suspend fun findLegacyUnlinkedInvoicesForCustomer(
        salesInvoiceDao: SalesInvoiceDao,
        customer: CustomerEntity
    ): List<SalesInvoiceEntity> {
        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(customer.phone).trim()
        val persianPhone = PersianFormatters.toPersianDigits(cleanPhone)
        val candidates = salesInvoiceDao.getLegacyUnlinkedInvoicesForCustomer(
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = customer.name.trim()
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
        val candidates = customerCreditDao.getLegacyUnlinkedCreditsForCustomer(
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = customer.name.trim()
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
        val candidates = salesInvoiceDao.getUnsettledInvoicesForCustomerCandidates(
            customerId = customer.id,
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = customer.name.trim(),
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
        val candidates = customerCreditDao.getActiveCreditsForCustomerCandidates(
            customerId = customer.id,
            phone1 = cleanPhone,
            phone2 = persianPhone,
            customerName = customer.name.trim()
        )
        return candidates.count { credit ->
            CustomerCreditCalculator.isCreditCurrentlyActive(credit) &&
                CustomerCreditCalculator.creditBelongsToCustomer(credit, customer)
        }
    }
}
