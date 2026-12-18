package com.example.data.util

import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.ui.components.PersianFormatters
import java.util.Calendar
import kotlin.math.abs

/**
 * دسته‌بندی‌های فیلتر تاریخچه برای UI (کارت پارت و تاریخچه کل انبار).
 */
enum class InventoryHistoryFilterCategory(
    val labelFa: String,
    val eventTypes: List<String>
) {
    ALL("همه", emptyList()),
    CREATED("ثبت و شارژ", listOf(InventoryPartEventEntity.EVENT_CREATED)),
    TRANSFER("انتقال موقعیت", listOf(InventoryPartEventEntity.EVENT_LOCATION_TRANSFER)),
    SALE(
        "فروش",
        listOf(
            InventoryPartEventEntity.EVENT_SOLD,
            InventoryPartEventEntity.EVENT_PARTIAL_SOLD
        )
    ),
    RETURN(
        "مرجوعی",
        listOf(
            InventoryPartEventEntity.EVENT_RETURNED,
            InventoryPartEventEntity.EVENT_RETURNED_TO_MANUFACTURER
        )
    ),
    REPAIR(
        "تعمیرات",
        listOf(
            InventoryPartEventEntity.EVENT_REPAIR_SENT,
            InventoryPartEventEntity.EVENT_REPAIR_COMPLETED
        )
    ),
    MELT(
        "ذوب و آبشده",
        listOf(
            InventoryPartEventEntity.EVENT_MELT_SENT,
            InventoryPartEventEntity.EVENT_MELT_COMPLETED,
            InventoryPartEventEntity.EVENT_MELT_CANCELLED
        )
    ),
    EDIT(
        "ویرایش و وضعیت",
        listOf(
            InventoryPartEventEntity.EVENT_EDITED,
            InventoryPartEventEntity.EVENT_STATUS_TOGGLED
        )
    ),
    DELETE("حذف", listOf(InventoryPartEventEntity.EVENT_DELETED))
}

/**
 * ابزارهای خالص و قابل‌تست برای ثبت، قالب‌بندی، دیف‌گیری و فیلتر تاریخچه پارت‌های انبار.
 */
object InventoryHistoryUtil {

    /** شناسه منفی اختصاصی برای رویدادهای پایهٔ استخراج‌شده از پارت‌های قدیمی پیش از نسخه ۳۶ */
    const val LEGACY_CREATED_EVENT_ID = -1L
    const val LEGACY_SOLD_EVENT_ID = -2L

    val CREATION_EVENT_TYPES: Set<String> = setOf(
        InventoryPartEventEntity.EVENT_CREATED,
        InventoryPartEventEntity.EVENT_RETURNED,
        InventoryPartEventEntity.EVENT_MELT_COMPLETED,
        InventoryPartEventEntity.EVENT_MELT_SENT
    )

    fun isLegacyFallbackEvent(event: InventoryPartEventEntity): Boolean = event.id < 0L

    fun resolveFamilyId(item: GoldItemEntity): Long =
        if (item.parentId > 0L) item.parentId else item.id

    fun resolveEffectiveWeight(item: GoldItemEntity): Double {
        if (InventoryStockChecker.isStandardBankCoin(item)) return 0.0
        return InventoryStockChecker.resolveEffectiveNetWeight(item)
    }

    fun resolveEffectiveWeight(
        title: String,
        goldType: String,
        netWeight: Double,
        weight: Double,
        stoneWeight: Double = 0.0
    ): Double {
        val probe = GoldItemEntity(
            barcode = "",
            title = title,
            goldType = goldType,
            weight = weight,
            stoneWeight = stoneWeight,
            netWeight = netWeight
        )
        return resolveEffectiveWeight(probe)
    }

    fun isAbshodehOrBullionGoldType(goldType: String): Boolean {
        val clean = goldType.trim().lowercase()
        return clean == "gold_melted" ||
            clean == "gold_bullion" ||
            clean == "gold_ingot" ||
            clean.contains("آبشده") ||
            clean.contains("ابشده") ||
            clean.contains("شمش")
    }

    /**
     * Escaping safe برای LIKE با `ESCAPE '\'` در کوئری جستجوی تاریخچه.
     */
    fun escapeLikeQuery(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
    }

    /**
     * تولید جفت کوئری امن برای جستجوی دوطرفه ارقام فارسی/عربی و انگلیسی (مثلاً ۱۰۲۵ و 1025).
     */
    fun buildSearchQueryPair(raw: String): Pair<String, String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "" to ""
        val ascii = buildString(trimmed.length) {
            for (ch in trimmed) {
                append(
                    when (ch) {
                        in '۰'..'۹' -> ('0'.code + (ch.code - '۰'.code)).toChar()
                        in '٠'..'٩' -> ('0'.code + (ch.code - '٠'.code)).toChar()
                        else -> ch
                    }
                )
            }
        }
        val persian = PersianFormatters.toPersianDigits(ascii)
        val escapedPrimary = escapeLikeQuery(ascii)
        val escapedAlt = if (persian != ascii) escapeLikeQuery(persian) else ""
        return escapedPrimary to escapedAlt
    }

    /**
     * محاسبه بازه دقیق Epoch Millis (ابتدای روز شروع تا انتهای روز پایان) از روی تاریخ‌های شمسی.
     * اگر هر کدام از دو سر بازه null باشد مقدار 0L برمی‌گردد که در کوئری DAO به معنای بدون محدودیت است.
     */
    fun jalaliRangeToEpochBounds(
        startDate: PersianFormatters.JalaliDate?,
        endDate: PersianFormatters.JalaliDate?
    ): Pair<Long, Long> {
        val fromTs = startDate?.let { d ->
            val gDate = PersianFormatters.jalaliToGregorian(d.year, d.month, d.day)
            Calendar.getInstance().apply {
                time = gDate
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } ?: 0L

        val toTs = endDate?.let { d ->
            val gDate = PersianFormatters.jalaliToGregorian(d.year, d.month, d.day)
            Calendar.getInstance().apply {
                time = gDate
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
                set(Calendar.MILLISECOND, 999)
            }.timeInMillis
        } ?: 0L

        return if (fromTs > 0L && toTs > 0L && fromTs > toTs) {
            // در صورت انتخاب معکوس شروع/پایان توسط کاربر، بازه را به‌صورت ایمن مرتب می‌کنیم
            val swappedStart = endDate!!.let { d ->
                val gDate = PersianFormatters.jalaliToGregorian(d.year, d.month, d.day)
                Calendar.getInstance().apply {
                    time = gDate
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            val swappedEnd = startDate!!.let { d ->
                val gDate = PersianFormatters.jalaliToGregorian(d.year, d.month, d.day)
                Calendar.getInstance().apply {
                    time = gDate
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }.timeInMillis
            }
            swappedStart to swappedEnd
        } else {
            fromTs to toTs
        }
    }

    /**
     * ساخت شرح دقیق تغییرات ویرایش پارت (شامل `notes` و بدون ثبت تغییرات عکس `imageUri`).
     * اگر فقط عکس تغییر کرده باشد یا هیچ فیلد مهمی تغییر نکرده باشد رشته خالی برمی‌گرداند.
     */
    fun buildEditDiffSummary(
        before: GoldItemEntity,
        after: GoldItemEntity
    ): String {
        val diffs = mutableListOf<String>()

        if (before.title.trim() != after.title.trim()) {
            diffs.add("عنوان: «${before.title.trim()}» ← «${after.title.trim()}»")
        }
        if (before.goldType.trim() != after.goldType.trim()) {
            diffs.add("دسته: «${before.goldType.trim()}» ← «${after.goldType.trim()}»")
        }
        if (!before.barcode.trim().equals(after.barcode.trim(), ignoreCase = true)) {
            diffs.add("بارکد: ${before.barcode.trim()} ← ${after.barcode.trim()}")
        }
        if (abs(before.weight - after.weight) >= 0.0005) {
            diffs.add(
                "وزن کل: ${PersianFormatters.formatWeight(before.weight, true)} ← ${PersianFormatters.formatWeight(after.weight, true)} گرم"
            )
        }
        if (abs(before.stoneWeight - after.stoneWeight) >= 0.0005) {
            diffs.add(
                "وزن سنگ: ${PersianFormatters.formatWeight(before.stoneWeight, true)} ← ${PersianFormatters.formatWeight(after.stoneWeight, true)} گرم"
            )
        }
        if (abs(before.netWeight - after.netWeight) >= 0.0005 && abs(before.weight - after.weight) < 0.0005) {
            diffs.add(
                "وزن خالص: ${PersianFormatters.formatWeight(before.netWeight, true)} ← ${PersianFormatters.formatWeight(after.netWeight, true)} گرم"
            )
        }
        if (before.carat != after.carat) {
            diffs.add(
                "عیار: ${PersianFormatters.toPersianDigits(before.carat)} ← ${PersianFormatters.toPersianDigits(after.carat)}"
            )
        }
        if (before.quantity != after.quantity) {
            diffs.add(
                "تعداد: ${PersianFormatters.toPersianDigits(before.quantity)} ← ${PersianFormatters.toPersianDigits(after.quantity)} عدد"
            )
        }
        if (before.location.trim() != after.location.trim()) {
            diffs.add("موقعیت: ${before.location.trim()} ← ${after.location.trim()}")
        }
        if (before.purchasePricePerGram != after.purchasePricePerGram) {
            diffs.add(
                "قیمت خرید: ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(before.purchasePricePerGram))} ← ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(after.purchasePricePerGram))} ت"
            )
        }
        if (abs(before.wagePercent - after.wagePercent) >= 0.005) {
            diffs.add(
                "اجرت (%): ${PersianFormatters.formatPercent(before.wagePercent, true)} ← ${PersianFormatters.formatPercent(after.wagePercent, true)}"
            )
        }
        if (before.wageAmount != after.wageAmount) {
            diffs.add(
                "اجرت ثابت: ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(before.wageAmount))} ← ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(after.wageAmount))} ت"
            )
        }
        if (abs(before.profitPercent - after.profitPercent) >= 0.005) {
            diffs.add(
                "سود (%): ${PersianFormatters.formatPercent(before.profitPercent, true)} ← ${PersianFormatters.formatPercent(after.profitPercent, true)}"
            )
        }
        if (before.meltingFee != after.meltingFee) {
            diffs.add(
                "هزینه ذوب: ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(before.meltingFee))} ← ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(after.meltingFee))} ت"
            )
        }
        if (before.burnedExpense != after.burnedExpense) {
            diffs.add(
                "هزینه سوخت‌شده: ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(before.burnedExpense))} ← ${PersianFormatters.toPersianDigits(PersianFormatters.formatCurrency(after.burnedExpense))} ت"
            )
        }
        if (before.assayNumber.trim() != after.assayNumber.trim()) {
            val prevAssay = before.assayNumber.trim().ifBlank { "—" }
            val nextAssay = after.assayNumber.trim().ifBlank { "—" }
            diffs.add("شماره انگ: $prevAssay ← $nextAssay")
        }
        if (before.accessories.trim() != after.accessories.trim()) {
            val prevAcc = before.accessories.trim().ifBlank { "—" }
            val nextAcc = after.accessories.trim().ifBlank { "—" }
            diffs.add("متعلقات: $prevAcc ← $nextAcc")
        }
        if (before.isActive != after.isActive) {
            diffs.add("وضعیت فعالیت: ${if (before.isActive) "فعال" else "غیرفعال"} ← ${if (after.isActive) "فعال" else "غیرفعال"}")
        }
        if (before.notes.trim() != after.notes.trim()) {
            val prevNote = before.notes.trim().take(80).ifBlank { "خالی" }
            val nextNote = after.notes.trim().take(80).ifBlank { "خالی" }
            diffs.add("توضیحات: «$prevNote» ← «$nextNote»")
        }
        // توجه: تغییرات تصویر (imageUri) طبق تصمیم کاربر در تاریخچه ثبت نمی‌شود.

        return diffs.joinToString(" | ")
    }

    /**
     * استخراج صادقانه سابقه پایه برای پارت‌های قدیمی (ثبت‌شده پیش از نسخه ۳۶) صرفاً از فیلدهای
     * واقعی موجود روی [GoldItemEntity] بدون ساخت هیچ رویداد حدسی یا جعلی.
     */
    fun buildLegacyBaselineEvents(item: GoldItemEntity): List<InventoryPartEventEntity> {
        val result = mutableListOf<InventoryPartEventEntity>()
        val familyId = resolveFamilyId(item)
        val effWeight = resolveEffectiveWeight(item)

        if (item.soldTimestamp > 0L && item.soldInvoiceNumber.isNotBlank()) {
            result.add(
                InventoryPartEventEntity(
                    id = LEGACY_SOLD_EVENT_ID,
                    itemId = item.id,
                    familyId = familyId,
                    barcode = item.barcode,
                    itemTitle = item.title,
                    goldType = item.goldType,
                    eventType = InventoryPartEventEntity.EVENT_SOLD,
                    timestamp = item.soldTimestamp,
                    toStatus = GoldItemEntity.STATUS_SOLD,
                    invoiceNumber = item.soldInvoiceNumber,
                    carat = item.carat,
                    assayNumber = item.assayNumber,
                    affectedSerials = item.soldSerialBarcodes,
                    changeSummary = "سابقه فروش ثبت‌شده پیش از فعال‌سازی تاریخچه تفصیلی"
                )
            )
        }
        buildLegacyCreatedBaselineEvent(item)?.let { result.add(it) }
        return result.sortedByDescending { it.timestamp }
    }

    /**
     * ساخت صرفاً ردیف «ثبت اولیه پایه» برای پارت‌های قدیمی پیش از نسخه ۳۶ تا حتی پس از
     * ثبت رویدادهای جدید (مثل انتقال یا ویرایش)، نقطه شروع عمر پارت در خط زمانی حفظ شود.
     *
     * وقتی [hasSubsequentEvents] برابر `true` باشد (یعنی پارت پس از ارتقا تغییر کرده)،
     * مقادیر فعلی موقعیت/وضعیت/تعداد/وزن/سریال عمداً در این ردیف ثبت نمی‌شوند تا
     * به‌عنوان مقدار روز اول نمایش داده نشوند.
     */
    fun buildLegacyCreatedBaselineEvent(
        item: GoldItemEntity,
        hasSubsequentEvents: Boolean = false
    ): InventoryPartEventEntity? {
        if (item.createdAt <= 0L) return null
        val familyId = resolveFamilyId(item)
        val effWeight = resolveEffectiveWeight(item)
        return InventoryPartEventEntity(
            id = LEGACY_CREATED_EVENT_ID,
            itemId = item.id,
            familyId = familyId,
            barcode = item.barcode,
            itemTitle = item.title,
            goldType = item.goldType,
            eventType = InventoryPartEventEntity.EVENT_CREATED,
            timestamp = item.createdAt,
            toLocation = if (hasSubsequentEvents) "" else item.location,
            toStatus = if (hasSubsequentEvents) "" else item.status,
            quantityAfter = if (hasSubsequentEvents) 0 else item.quantity,
            weightAfter = if (hasSubsequentEvents) 0.0 else effWeight,
            carat = item.carat,
            assayNumber = item.assayNumber,
            affectedSerials = if (hasSubsequentEvents) "" else item.serialBarcodes,
            changeSummary = if (hasSubsequentEvents) {
                "تاریخ ثبت اولیه پارت (پیش از فعال‌سازی تاریخچه تفصیلی؛ مقادیر اولیه ثبت نشده است)"
            } else {
                "ثبت پایه پارت (ثبت‌شده پیش از فعال‌سازی تاریخچه تفصیلی)"
            }
        )
    }

    fun getEventTitleFa(eventType: String): String = when (eventType) {
        InventoryPartEventEntity.EVENT_CREATED -> "ثبت در انبار"
        InventoryPartEventEntity.EVENT_LOCATION_TRANSFER -> "انتقال موقعیت"
        InventoryPartEventEntity.EVENT_EDITED -> "ویرایش مشخصات"
        InventoryPartEventEntity.EVENT_SOLD -> "فروش کامل"
        InventoryPartEventEntity.EVENT_PARTIAL_SOLD -> "فروش جزئی"
        InventoryPartEventEntity.EVENT_RETURNED -> "مرجوعی به انبار"
        InventoryPartEventEntity.EVENT_RETURNED_TO_MANUFACTURER -> "ارجاع به سازنده"
        InventoryPartEventEntity.EVENT_REPAIR_SENT -> "ارسال به کارگاه تعمیرات"
        InventoryPartEventEntity.EVENT_REPAIR_COMPLETED -> "اتمام تعمیر و بازگشت به انبار"
        InventoryPartEventEntity.EVENT_MELT_SENT -> "ارسال به بوته ذوب"
        InventoryPartEventEntity.EVENT_MELT_COMPLETED -> "اتمام ذوب و ثبت آبشده"
        InventoryPartEventEntity.EVENT_MELT_CANCELLED -> "لغو عملیات ذوب"
        InventoryPartEventEntity.EVENT_STATUS_TOGGLED -> "تغییر وضعیت فعالیت"
        InventoryPartEventEntity.EVENT_DELETED -> "حذف پارت از انبار"
        else -> "رویداد انبار"
    }

    fun formatSerialsPreview(serialsCsv: String, maxVisible: Int = 4): String {
        val list = GoldBarcodeUtil.parseSerialList(serialsCsv)
        if (list.isEmpty()) return ""
        return if (list.size <= maxVisible) {
            list.joinToString("، ")
        } else {
            val head = list.take(maxVisible).joinToString("، ")
            val rest = PersianFormatters.toPersianDigits((list.size - maxVisible).toString())
            "$head و $rest سریال دیگر"
        }
    }

    fun buildMergeKey(
        itemId: Long,
        barcode: String,
        eventType: String,
        timestamp: Long,
        invoiceNumber: String,
        fromLocation: String,
        toLocation: String,
        affectedSerials: String,
        changeSummary: String
    ): String = listOf(
        if (itemId > 0L) itemId.toString() else "DELETED",
        GoldBarcodeUtil.normalizeBarcodeToken(barcode),
        eventType.trim(),
        timestamp.toString(),
        invoiceNumber.trim(),
        fromLocation.trim(),
        toLocation.trim(),
        affectedSerials.trim(),
        changeSummary.trim()
    ).joinToString("|")
}
