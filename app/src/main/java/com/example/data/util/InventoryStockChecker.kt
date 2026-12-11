package com.example.data.util

import com.example.data.db.GoldItemEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem

/**
 * ابزار تخصصی اعتبارسنجی وضعیت موجودی اقلام انبار طلا و جواهر
 * قاعده یکدست موجودی:
 * - تمام کالاهای غیر از سکه بانکی: دارای وزن مثبت و تعداد ۱ یا بیشتر هستند.
 * - سکه‌های بانکی: ارزش‌گذاری عددی با تعداد ۱ یا بیشتر و بدون وزن طلا دارند.
 */
object InventoryStockChecker {

    /**
     * تشخیص می‌دهد که آیا کالا «سکه بانکی» (امامی، بهار آزادی، نیم، ربع، گرمی) است یا خیر.
     * سکه‌های بانکی صرفاً بر اساس تعداد ارزش‌گذاری می‌شوند و موجودی وزنی برای آن‌ها لحاظ نمی‌شود.
     * سکه پارسیان از این قاعده مستثنی است و هم تعداد و هم وزن دارد.
     */
    fun isStandardBankCoin(item: GoldItemEntity): Boolean {
        val titleClean = item.title.trim().lowercase()
        val goldTypeClean = item.goldType.trim().lowercase()
        val isParsian = titleClean.contains("پارسیان") || goldTypeClean.contains("پارسیان")
        if (isParsian) return false
        if (goldTypeClean == "coin" || goldTypeClean.contains("سکه") || titleClean.contains("سکه")) {
            return true
        }
        val isExplicitNonCoinType = goldTypeClean.isNotBlank() && (
            goldTypeClean.contains("انگشتر") || goldTypeClean.contains("النگو") ||
                goldTypeClean.contains("دستبند") || goldTypeClean.contains("زنجیر") ||
                goldTypeClean.contains("مدال") || goldTypeClean.contains("پلاک") ||
                goldTypeClean.contains("گوشواره") || goldTypeClean.contains("پابند") ||
                goldTypeClean.contains("سرویس") || goldTypeClean.contains("آبشده") ||
                goldTypeClean.contains("ابشده") || goldTypeClean.contains("شمش") ||
                goldTypeClean.contains("جواهر") || goldTypeClean.contains("بدون اجرت") ||
                goldTypeClean.contains("متفرقه") || goldTypeClean.startsWith("gold_")
            )
        if (isExplicitNonCoinType) return false
        val bc = GoldBarcodeUtil.normalizeBarcodeToken(item.barcode)
        return bc.startsWith("GLD-K") ||
            bc.startsWith("CM") || bc.startsWith("CB") || bc.startsWith("CH") ||
            bc.startsWith("CQ") || bc.startsWith("CG") || bc.startsWith("CK")
    }

    /**
     * بررسی یکپارچه مثبت بودن وزن طلا برای اقلام غیر از سکه بانکی:
     * هم وزن ناخالص و هم وزن خالص مؤثر باید بزرگ‌تر از ۰.۰۰۱ گرم باشند.
     */
    fun hasPositiveGoldWeight(item: GoldItemEntity): Boolean {
        if (isStandardBankCoin(item)) return true
        return item.weight > 0.001 && resolveEffectiveNetWeight(item) > 0.001
    }

    /**
     * بررسی قطعی قابل فروش بودن کالا در انبار:
     * باید فعال (isActive)، در وضعیت «موجود»، دارای تعداد مثبت و (برای غیر از سکه بانکی) دارای وزن مثبت باشد.
     */
    fun isSellableAvailable(item: GoldItemEntity): Boolean {
        if (!item.isActive) return false
        if (item.status != GoldItemEntity.STATUS_AVAILABLE) return false
        if (item.quantity <= 0) return false
        return hasPositiveGoldWeight(item)
    }

    /**
     * اقلامی که در حال حاضر به‌صورت موجود واقعی و قابل اتکا در انبار حضور دارند.
     * به‌صورت پیش‌فرض فقط اقلام فعال (isActive = true) و سالم (وضعیت «موجود») لحاظ می‌شوند
     * تا اقلام غیرفعال و مرجوعی با موجودی قابل فروش مخلوط نشوند.
     */
    fun isPhysicallyPresent(
        item: GoldItemEntity,
        includeInactive: Boolean = false,
        includeReturned: Boolean = false
    ): Boolean {
        if (!includeInactive && !item.isActive) {
            return false
        }
        val statusMatches = item.status == GoldItemEntity.STATUS_AVAILABLE ||
            (includeReturned && item.status == GoldItemEntity.STATUS_RETURNED)
        if (!statusMatches) {
            return false
        }
        if (item.quantity <= 0) return false
        return hasPositiveGoldWeight(item)
    }

    /**
     * تعداد واحد واقعی (quantity) یک ردیف انبار بر اساس وضعیت آن؛
     * برای اقلام فروخته‌شده از تعداد سریال‌های فروخته‌شده یا تعداد پارت استفاده می‌شود.
     */
    fun resolveInventoryUnitCount(item: GoldItemEntity): Int {
        return if (item.status == GoldItemEntity.STATUS_SOLD) {
            val soldSerialCount = GoldBarcodeUtil.parseSerialList(item.soldSerialBarcodes).size
            maxOf(soldSerialCount, item.quantity.coerceAtLeast(0), 1)
        } else {
            if (item.quantity <= 0) return 0
            val activeSerialCount = if (
                GoldBarcodeUtil.isPackagedSerialCategory(item.goldType, item.title, item.barcode) &&
                item.status != GoldItemEntity.STATUS_MELTED
            ) {
                GoldBarcodeUtil.resolveActiveSerialBarcodes(item).size
            } else {
                0
            }
            maxOf(activeSerialCount, item.quantity)
        }
    }

    /**
     * وزن خالص واقعی طلا برای جمع‌زدن آمار انبار (سکه‌های بانکی بدون وزن طلا محاسبه می‌شوند).
     */
    fun resolveEffectiveNetWeight(item: GoldItemEntity): Double {
        if (isStandardBankCoin(item)) return 0.0
        return if (item.netWeight > 0.0) item.netWeight
        else (item.weight - item.stoneWeight).coerceAtLeast(0.0)
    }

    data class StockStatus(
        val isOutOfStock: Boolean,
        val isSold: Boolean = false,
        val isWeightZero: Boolean = false,
        val isCountZero: Boolean = false,
        val message: String? = null
    )

    /**
     * بررسی دقیق وضعیت موجودی و قابلیت فروش قطعه طلا
     * اقلام غیرفعال یا دارای وضعیت غیرقابل فروش (فروخته‌شده، ذوب‌شده، در حال ذوب، در دست تعمیر، مسترد به سازنده، در حال فروش) مسدود می‌شوند.
     */
    fun checkStock(item: GoldItemEntity): StockStatus {
        // ۰. بررسی غیرفعال بودن کالا
        if (!item.isActive) {
            return StockStatus(
                isOutOfStock = true,
                message = "⛔ این قطعه («${item.title}») در انبار غیرفعال شده و قابل فروش نمی‌باشد."
            )
        }

        // ۱. بررسی وضعیت قطعه فروخته شده
        if (item.status == GoldItemEntity.STATUS_SOLD) {
            val invoiceInfo = if (item.soldInvoiceNumber.isNotBlank()) " (شماره فاکتور: ${item.soldInvoiceNumber})" else ""
            return StockStatus(
                isOutOfStock = true,
                isSold = true,
                message = "⚠️ اتمام موجودی! قطعه «${item.title}» قبلاً فروخته شده است$invoiceInfo و در انبار موجود نمی‌باشد."
            )
        }

        // ۲. مسدودسازی وضعیت‌های غیرقابل فروش (ذوب شده، در حال ذوب، در دست تعمیر، مسترد به سازنده، در حال فروش)
        when (item.status) {
            GoldItemEntity.STATUS_MELTED -> {
                return StockStatus(
                    isOutOfStock = true,
                    message = "🔥 قطعه «${item.title}» قبلاً ذوب شده است و قابل فروش نمی‌باشد."
                )
            }
            GoldItemEntity.STATUS_IN_MELTING -> {
                return StockStatus(
                    isOutOfStock = true,
                    message = "🔥 قطعه «${item.title}» در حال ذوب (کوره) است و قابل فروش نمی‌باشد."
                )
            }
            GoldItemEntity.STATUS_IN_REPAIR -> {
                return StockStatus(
                    isOutOfStock = true,
                    message = "🔧 قطعه «${item.title}» در دست تعمیر است و در حال حاضر قابل فروش نمی‌باشد."
                )
            }
            "مسترد به سازنده" -> {
                return StockStatus(
                    isOutOfStock = true,
                    message = "↩️ قطعه «${item.title}» مسترد به سازنده شده است و در انبار موجود نمی‌باشد."
                )
            }
            GoldItemEntity.STATUS_RETURNED -> {
                return StockStatus(
                    isOutOfStock = true,
                    message = "↩️ قطعه «${item.title}» با وضعیت «مرجوعی» ثبت شده است و قبل از تعیین تکلیف (تعمیر و بازگشت به وضعیت موجود) قابل فروش نمی‌باشد."
                )
            }
            GoldItemEntity.STATUS_IN_SALE -> {
                return StockStatus(
                    isOutOfStock = true,
                    message = "🔒 قطعه «${item.title}» هم‌اکنون در حال فروش در فاکتور دیگری است."
                )
            }
        }

        if (item.status != GoldItemEntity.STATUS_AVAILABLE) {
            return StockStatus(
                isOutOfStock = true,
                message = "⛔ قطعه «${item.title}» با وضعیت «${item.status}» قابل فروش نمی‌باشد."
            )
        }

        val weightZero = !hasPositiveGoldWeight(item)
        val countZero = item.quantity <= 0

        // ۳. وزن و تعداد هر دو تمام شده
        if (weightZero && countZero) {
            return StockStatus(
                isOutOfStock = true,
                isWeightZero = true,
                isCountZero = true,
                message = "⚠️ اتمام موجودی! موجودی وزن و تعداد قطعه «${item.title}» در انبار به پایان رسیده است."
            )
        }

        // ۴. فقط وزن تمام شده
        if (weightZero) {
            return StockStatus(
                isOutOfStock = true,
                isWeightZero = true,
                message = "⚠️ اتمام موجودی! موجودی وزنی قطعه «${item.title}» در انبار به اتمام رسیده است (وزن باقی‌مانده: ۰ گرم)."
            )
        }

        // ۵. تعداد تمام شده
        if (countZero) {
            return StockStatus(
                isOutOfStock = true,
                isCountZero = true,
                message = "⚠️ اتمام موجودی! موجودی تعدادی قطعه «${item.title}» در انبار به پایان رسیده است (تعداد باقی‌مانده: ۰ عدد)."
            )
        }

        return StockStatus(isOutOfStock = false)
    }

    sealed class DeleteDecision {
        data class Allowed(val warningMessage: String? = null) : DeleteDecision()
        data class Blocked(
            val reason: String,
            val canCancelMelting: Boolean = false
        ) : DeleteDecision()
    }

    /**
     * بررسی مجوز حذف قطعه یا پارت از انبار:
     * ۱. پارت «در حال ذوب»: حذف مستقیم ممنوع است؛ فقط از طریق «لغو ذوب و بازگشت اقلام» قابل بازگردانی است.
     * ۲. وضعیت «در حال فروش» یا حضور در پیش‌نویس فاکتور باز فعلی: حذف مستقیم ممنوع است.
     * ۴. کالای «فروخته‌شده» یا متصل به فاکتور فعال (غیرباطل): حذف ممنوع است مگر اینکه فاکتور مربوطه باطل یا حذف شده باشد.
     * ۵. وضعیت «موجود» یا «مرجوعی» بدون درگیری فعال: حذف با تایید واضح مجاز است.
     */
    fun checkDeletePermission(
        item: GoldItemEntity,
        activeInvoiceCartItems: List<InvoiceGoldItem> = emptyList(),
        allSalesInvoices: List<SalesInvoiceEntity> = emptyList()
    ): DeleteDecision {
        // ۱. پارت در حال ذوب
        if (item.status == GoldItemEntity.STATUS_IN_MELTING) {
            return DeleteDecision.Blocked(
                reason = "این پارت در وضعیت «در حال ذوب» داخل کوره است و حذف مستقیم آن باعث از بین رفتن طلا و سابقه ذوب می‌شود. برای بازگرداندن قطعات به وضعیت مرجوعی، از گزینه «لغو ذوب و بازگشت اقلام» استفاده کنید.",
                canCancelMelting = true
            )
        }

        // ۲. وضعیت در حال فروش یا حضور در پیش‌نویس فاکتور فروش باز
        if (item.status == GoldItemEntity.STATUS_IN_SALE) {
            return DeleteDecision.Blocked(
                reason = "این کالا در وضعیت «در حال فروش» قرار دارد. تا زمانی که فروش جاری لغو یا نهایی نشود، امکان حذف آن وجود ندارد."
            )
        }
        if (activeInvoiceCartItems.any { it.containsAnyBatchMatch(item) }) {
            return DeleteDecision.Blocked(
                reason = "این کالا هم‌اکنون در پیش‌نویس فاکتور فروش باز قرار دارد. ابتدا آن را از سبد فاکتور حذف کرده یا فاکتور را لغو/نهایی کنید."
            )
        }

        // ۳. وضعیت‌های حفاظت‌شده کارگاهی، ذوب‌شده و مسترد به سازنده
        if (item.status == GoldItemEntity.STATUS_IN_REPAIR) {
            return DeleteDecision.Blocked(
                reason = "این پارت هم‌اکنون در وضعیت «در دست تعمیر» است و برای پیگیری طلای ارسال‌شده به کارگاه امکان حذف مستقیم آن وجود ندارد. پس از اتمام کار، از گزینه «اتمام تعمیر و بازگشت به انبار» استفاده کنید."
            )
        }
        if (item.status == GoldItemEntity.STATUS_MELTED) {
            return DeleteDecision.Blocked(
                reason = "این پارت قبلاً ذوب شده و در سند ترازنامه ذوب ثبت شده است؛ حذف مستقیم آن باعث اختلال در سوابق ذوب و کاردکس می‌شود."
            )
        }
        if (item.status == "مسترد به سازنده") {
            return DeleteDecision.Blocked(
                reason = "این پارت به سازنده مسترد شده است و برای حفظ سابقه مرجوعی به بنکدار و کاردکس مدل، امکان حذف مستقیم آن وجود ندارد."
            )
        }

        // ۴. اتصال به فاکتور فروش فعال (شامل فاکتورهای غیرباطل یا اقلام باقی‌مانده از فاکتور با مرجوعی جزئی)
        val salesInvoices = allSalesInvoices.filter { !it.invoiceType.equals("BUY", ignoreCase = true) }
        val activeInvoicesWithItems = salesInvoices.mapNotNull { inv ->
            val parsedItems = if (inv.itemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJson(inv.itemsJson)
            } else emptyList()

            val effectiveActiveItems = when {
                !inv.isVoided -> parsedItems
                inv.replacedByInvoiceNumber.isNotBlank() -> emptyList()
                inv.returnedItemsJson.isNotBlank() && parsedItems.isNotEmpty() -> {
                    val retItems = InvoiceGoldItem.listFromJson(inv.returnedItemsJson)
                    InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, retItems)
                }
                else -> emptyList()
            }

            val isInvoiceStillActive = !inv.isVoided || effectiveActiveItems.isNotEmpty()
            if (isInvoiceStillActive) inv to effectiveActiveItems else null
        }

        val soldInvNo = item.soldInvoiceNumber.trim()
        if (soldInvNo.isNotBlank()) {
            val linkedActiveByNo = activeInvoicesWithItems.firstOrNull { (inv, activeItems) ->
                val sameInv = inv.invoiceNumber.trim().equals(soldInvNo, ignoreCase = true)
                if (!sameInv) false
                else if (!inv.isVoided) true
                else activeItems.any { it.containsAnyBatchMatch(item) }
            }
            if (linkedActiveByNo != null) {
                return DeleteDecision.Blocked(
                    reason = "این کالا متصل به فاکتور فعال شماره ${linkedActiveByNo.first.invoiceNumber} است. برای جلوگیری از اختلال در کاردکس و مرجوعی، ابتدا فاکتور مربوطه را ابطال یا حذف کنید."
                )
            }
        }

        val linkedActiveByItems = activeInvoicesWithItems.firstOrNull { (_, activeItems) ->
            activeItems.any { it.containsAnyBatchMatch(item) }
        }
        if (linkedActiveByItems != null) {
            val subjectLabel = if (item.status == GoldItemEntity.STATUS_SOLD) "این کالا" else "بخشی از این پارت"
            return DeleteDecision.Blocked(
                reason = "$subjectLabel متصل به فاکتور فعال شماره ${linkedActiveByItems.first.invoiceNumber} است. برای جلوگیری از اختلال در کاردکس و مرجوعی، ابتدا فاکتور مربوطه را ابطال یا حذف کنید."
            )
        }

        if (item.status == GoldItemEntity.STATUS_SOLD) {
            return DeleteDecision.Allowed(
                warningMessage = if (soldInvNo.isNotBlank()) {
                    "فاکتور مربوط به این کالای فروخته‌شده (شماره $soldInvNo) قبلاً باطل یا حذف شده است. با حذف قطعی، سابقه این رکورد از انبار پاک می‌شود."
                } else {
                    "این رکورد با وضعیت «فروخته شده» فاقد فاکتور فعال است. با حذف قطعی، سابقه آن برای همیشه پاک می‌شود."
                }
            )
        }

        // ۵. اقلام موجود یا مرجوعی بدون درگیری فعال (حذف با تایید واضح)
        return DeleteDecision.Allowed(warningMessage = null)
    }

    sealed class EditDecision {
        data object Allowed : EditDecision()
        data class Blocked(val reason: String) : EditDecision()
    }

    /**
     * بررسی مجوز ورود به فرم ویرایش مشخصات پارت:
     * ویرایش مستقیم مشخصات فنی، وزن، تعداد و موقعیت پارت فقط در وضعیت «موجود» مجاز است.
     * پارت‌های «فروخته شده»، «ذوب شده»، «در حال ذوب»، «مرجوعی»، «در دست تعمیر» و «در حال فروش» قفل هستند.
     */
    fun checkBatchPartEditPermission(item: GoldItemEntity): EditDecision {
        return when (item.status) {
            GoldItemEntity.STATUS_AVAILABLE -> EditDecision.Allowed
            GoldItemEntity.STATUS_SOLD -> EditDecision.Blocked(
                "این پارت با وضعیت «فروخته شده» ثبت شده است و برای حفظ صحت آمار فروش و کاردکس قابل ویرایش نیست."
            )
            GoldItemEntity.STATUS_MELTED -> EditDecision.Blocked(
                "این پارت قبلاً ذوب شده است و سوابق آن برای حفظ ترازنامه ذوب قفل شده است."
            )
            GoldItemEntity.STATUS_IN_MELTING -> EditDecision.Blocked(
                "این پارت در وضعیت «در حال ذوب» داخل کوره است. برای تغییر وضعیت یا وزن، از گزینه‌های «اتمام ذوب» یا «لغو ذوب» استفاده کنید."
            )
            GoldItemEntity.STATUS_RETURNED -> EditDecision.Blocked(
                "این پارت در وضعیت «مرجوعی» قرار دارد. ابتدا از طریق «تعیین تکلیف مرجوعی» (تعمیرات، سازنده یا ذوب) وضعیت آن را مشخص کنید."
            )
            GoldItemEntity.STATUS_IN_REPAIR -> EditDecision.Blocked(
                "این پارت در دست تعمیر است. پس از تکمیل کار، از گزینه «اتمام تعمیر و بازگشت به انبار» استفاده کنید."
            )
            GoldItemEntity.STATUS_IN_SALE -> EditDecision.Blocked(
                "این پارت هم‌اکنون در حال فروش است و قابل ویرایش نیست."
            )
            "مسترد به سازنده" -> EditDecision.Blocked(
                "این پارت به سازنده مسترد شده و از موجودی فروشگاه خارج شده است."
            )
            else -> EditDecision.Blocked(
                "ویرایش مشخصات پارت فقط در وضعیت «موجود» مجاز است (وضعیت فعلی: ${item.status})."
            )
        }
    }

    /**
     * بررسی مجوز ویرایش برای پارت‌ها (وضعیت قفل‌شده، موقعیت معتبر و اقلام حاضر در سبد فاکتور باز فعلی):
     * از ویرایش وضعیت‌های قفل‌شده، انتقال به موقعیت نامعتبر و غیرفعال‌سازی/تغییر بارکد/کاهش موجودی در سبد باز جلوگیری می‌کند.
     */
    fun checkEditPermission(
        existingItem: GoldItemEntity,
        updatedItem: GoldItemEntity,
        activeInvoiceCartItems: List<InvoiceGoldItem>
    ): EditDecision {
        val statusDecision = checkBatchPartEditPermission(existingItem)
        if (statusDecision is EditDecision.Blocked) {
            return statusDecision
        }
        val cleanLoc = updatedItem.location.trim()
        if (cleanLoc.isBlank() ||
            cleanLoc == GoldItemEntity.LOCATION_RETURNED ||
            cleanLoc == GoldItemEntity.LOCATION_MELTING
        ) {
            return EditDecision.Blocked(
                "موقعیت انتخاب‌شده («$cleanLoc») برای پارت در وضعیت «موجود» معتبر نیست."
            )
        }

        val matchingCartEntries = activeInvoiceCartItems.filter { it.containsAnyBatchMatch(existingItem) }
        val isProtected = existingItem.status == GoldItemEntity.STATUS_IN_SALE || matchingCartEntries.isNotEmpty()
        if (!isProtected) return EditDecision.Allowed

        val oldBarcode = GoldBarcodeUtil.normalizeBarcodeToken(existingItem.barcode)
        val newBarcode = GoldBarcodeUtil.normalizeBarcodeToken(updatedItem.barcode)
        if (oldBarcode != newBarcode) {
            return EditDecision.Blocked(
                "این کالا هم‌اکنون در سبد فاکتور باز قرار دارد؛ تغییر بارکد تا قبل از نهایی یا لغو کردن فاکتور مجاز نیست."
            )
        }
        if (existingItem.isActive && !updatedItem.isActive) {
            return EditDecision.Blocked(
                "این کالا هم‌اکنون در سبد فاکتور باز قرار دارد؛ غیرفعال کردن آن تا قبل از نهایی یا لغو کردن فاکتور مجاز نیست."
            )
        }
        if (matchingCartEntries.isNotEmpty()) {
            val usedCount = matchingCartEntries.sumOf { it.count.coerceAtLeast(1) }
            if (updatedItem.quantity < usedCount) {
                return EditDecision.Blocked(
                    "تعداد کالا نمی‌تواند کمتر از تعداد قرارگرفته در سبد فاکتور باز ($usedCount عدد) باشد."
                )
            }
            if (!isStandardBankCoin(updatedItem)) {
                val usedWeight = matchingCartEntries.sumOf {
                    if (it.grossWeight > 0.0) it.grossWeight else it.netWeight
                }
                if (updatedItem.weight + 0.001 < usedWeight) {
                    return EditDecision.Blocked(
                        "وزن کالا نمی‌تواند کمتر از وزن قرارگرفته در سبد فاکتور باز باشد."
                    )
                }
            }
        }
        if (existingItem.status == GoldItemEntity.STATUS_IN_SALE &&
            updatedItem.status != GoldItemEntity.STATUS_IN_SALE &&
            updatedItem.status != GoldItemEntity.STATUS_AVAILABLE
        ) {
            return EditDecision.Blocked(
                "این کالا در وضعیت «در حال فروش» است؛ تغییر وضعیت آن مجاز نیست."
            )
        }
        return EditDecision.Allowed
    }
}
