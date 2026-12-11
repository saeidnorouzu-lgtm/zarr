package com.example.data.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.db.GoldItemEntity
import com.example.ui.components.PersianFormatters
import java.util.Locale
import kotlin.random.Random

/**
 * ابزار تخصصی تولید بارکد استاندارد بین‌المللی Code 128 مخصوص برچسب‌های دم‌موشی و طلافروشی
 * با قابلیت اسکن فوق‌العاده سریع با تمامی دوربین‌ها و بارکدخوان‌های فیزیکی
 */
object GoldBarcodeUtil {

    // جدول متقارن ماژول‌های بارکد استاندارد ISO/IEC 15417 (Code 128)
    private val CODE128_PATTERNS = arrayOf(
        intArrayOf(2, 1, 2, 2, 2, 2), intArrayOf(2, 2, 2, 1, 2, 2), intArrayOf(2, 2, 2, 2, 2, 1),
        intArrayOf(1, 2, 1, 2, 2, 3), intArrayOf(1, 2, 1, 3, 2, 2), intArrayOf(1, 3, 1, 2, 2, 2),
        intArrayOf(1, 2, 2, 2, 1, 3), intArrayOf(1, 2, 2, 3, 1, 2), intArrayOf(1, 3, 2, 2, 1, 2),
        intArrayOf(2, 2, 1, 2, 1, 3), intArrayOf(2, 2, 1, 3, 1, 2), intArrayOf(2, 3, 1, 2, 1, 2),
        intArrayOf(1, 1, 2, 2, 3, 2), intArrayOf(1, 2, 2, 1, 3, 2), intArrayOf(1, 2, 2, 2, 3, 1),
        intArrayOf(1, 1, 3, 2, 2, 2), intArrayOf(1, 2, 3, 1, 2, 2), intArrayOf(1, 2, 3, 2, 2, 1),
        intArrayOf(2, 2, 3, 2, 1, 1), intArrayOf(2, 2, 1, 1, 3, 2), intArrayOf(2, 2, 1, 2, 3, 1),
        intArrayOf(2, 1, 3, 2, 1, 2), intArrayOf(2, 2, 3, 1, 1, 2), intArrayOf(3, 1, 2, 1, 3, 1),
        intArrayOf(3, 1, 1, 2, 2, 2), intArrayOf(3, 2, 1, 1, 2, 2), intArrayOf(3, 2, 1, 2, 2, 1),
        intArrayOf(3, 1, 2, 2, 1, 2), intArrayOf(3, 2, 2, 1, 1, 2), intArrayOf(3, 2, 2, 2, 1, 1),
        intArrayOf(2, 1, 2, 1, 2, 3), intArrayOf(2, 1, 2, 3, 2, 1), intArrayOf(2, 3, 2, 1, 2, 1),
        intArrayOf(1, 1, 1, 3, 2, 3), intArrayOf(1, 3, 1, 1, 2, 3), intArrayOf(1, 3, 1, 3, 2, 1),
        intArrayOf(1, 1, 2, 3, 1, 3), intArrayOf(1, 3, 2, 1, 1, 3), intArrayOf(1, 3, 2, 3, 1, 1),
        intArrayOf(2, 1, 1, 3, 1, 3), intArrayOf(2, 3, 1, 1, 1, 3), intArrayOf(2, 3, 1, 3, 1, 1),
        intArrayOf(1, 1, 2, 1, 3, 3), intArrayOf(1, 1, 2, 3, 3, 1), intArrayOf(1, 3, 2, 1, 3, 1),
        intArrayOf(1, 1, 3, 1, 2, 3), intArrayOf(1, 1, 3, 3, 2, 1), intArrayOf(1, 3, 3, 1, 2, 1),
        intArrayOf(3, 1, 3, 1, 2, 1), intArrayOf(2, 1, 1, 3, 3, 1), intArrayOf(2, 3, 1, 1, 3, 1),
        intArrayOf(2, 1, 3, 1, 1, 3), intArrayOf(2, 1, 3, 3, 1, 1), intArrayOf(2, 1, 3, 1, 3, 1),
        intArrayOf(3, 1, 1, 1, 2, 3), intArrayOf(3, 1, 1, 3, 2, 1), intArrayOf(3, 3, 1, 1, 2, 1),
        intArrayOf(3, 1, 2, 1, 1, 3), intArrayOf(3, 1, 2, 3, 1, 1), intArrayOf(3, 3, 2, 1, 1, 1),
        intArrayOf(3, 1, 4, 1, 1, 1), intArrayOf(2, 2, 1, 4, 1, 1), intArrayOf(4, 3, 1, 1, 1, 1),
        intArrayOf(1, 1, 1, 2, 2, 4), intArrayOf(1, 1, 1, 4, 2, 2), intArrayOf(1, 2, 1, 1, 2, 4),
        intArrayOf(1, 2, 1, 4, 2, 1), intArrayOf(1, 4, 1, 1, 2, 2), intArrayOf(1, 4, 1, 2, 2, 1),
        intArrayOf(1, 1, 2, 2, 1, 4), intArrayOf(1, 1, 2, 4, 1, 2), intArrayOf(1, 2, 2, 1, 1, 4),
        intArrayOf(1, 2, 2, 4, 1, 1), intArrayOf(1, 4, 2, 1, 1, 2), intArrayOf(1, 4, 2, 2, 1, 1),
        intArrayOf(2, 4, 1, 2, 1, 1), intArrayOf(2, 2, 1, 1, 1, 4), intArrayOf(4, 1, 1, 1, 1, 2),
        intArrayOf(4, 2, 1, 1, 1, 1), intArrayOf(2, 4, 2, 1, 1, 1), intArrayOf(2, 2, 1, 4, 1, 1),
        intArrayOf(2, 1, 3, 2, 1, 2), intArrayOf(2, 4, 1, 1, 1, 2), intArrayOf(1, 3, 4, 1, 1, 1),
        intArrayOf(1, 1, 1, 2, 4, 2), intArrayOf(1, 2, 1, 1, 4, 2), intArrayOf(1, 2, 1, 2, 4, 1),
        intArrayOf(1, 1, 4, 2, 1, 2), intArrayOf(1, 2, 4, 1, 1, 2), intArrayOf(1, 2, 4, 2, 1, 1),
        intArrayOf(4, 1, 1, 2, 1, 2), intArrayOf(4, 2, 1, 1, 1, 2), intArrayOf(4, 2, 1, 2, 1, 1),
        intArrayOf(2, 1, 2, 1, 4, 1), intArrayOf(2, 1, 4, 1, 2, 1), intArrayOf(4, 1, 2, 1, 2, 1),
        intArrayOf(1, 1, 1, 1, 4, 3), intArrayOf(1, 1, 1, 3, 4, 1), intArrayOf(1, 3, 1, 1, 4, 1),
        intArrayOf(1, 1, 4, 1, 1, 3), intArrayOf(1, 1, 4, 3, 1, 1), intArrayOf(4, 1, 1, 1, 1, 3),
        intArrayOf(4, 1, 1, 3, 1, 1), intArrayOf(2, 1, 1, 4, 1, 2), intArrayOf(2, 1, 1, 2, 1, 4),
        intArrayOf(2, 1, 1, 2, 3, 2), intArrayOf(2, 3, 3, 1, 1, 1, 2)
    )

    /**
     * پیشوند دوحرفی استاندارد انگلیسی برای دسته‌بندی و نوع طلا (در ابتدای بارکد)
     * مثال: CM = سکه امامی، CP = سکه پارسیان، RG = انگشتر، BG = النگو، IN = شمش
     */
    fun getCategoryPrefix2(category: String, title: String = ""): String {
        val cat = category.trim()
        val ttl = title.trim()
        val combined = "$cat $ttl"
        return when {
            combined.contains("پارسیان") -> "CP"
            combined.contains("امامی") -> "CM"
            combined.contains("بهار") && !combined.contains("نیم") && !combined.contains("ربع") -> "CB"
            combined.contains("نیم") && (cat.contains("سکه") || ttl.contains("سکه")) -> "CH"
            combined.contains("ربع") && (cat.contains("سکه") || ttl.contains("سکه")) -> "CQ"
            combined.contains("گرمی") && (cat.contains("سکه") || ttl.contains("سکه")) -> "CG"
            cat.contains("سکه") || ttl.contains("سکه") || cat == "COIN" -> "CK"
            combined.contains("شمش") -> "IN"
            combined.contains("آبشده") || cat == "GOLD_MELTED" || cat == "MELTED" -> "AB"
            combined.contains("انگشتر") -> "RG"
            combined.contains("النگو") -> "BG"
            combined.contains("دستبند") -> "DB"
            combined.contains("زنجیر") -> "ZN"
            combined.contains("مدال") || combined.contains("پلاک") -> "MD"
            combined.contains("گوشواره") -> "GW"
            combined.contains("پابند") -> "PB"
            combined.contains("سرویس") -> "SV"
            combined.contains("جواهر") || cat == "JEWELRY" -> "JW"
            combined.contains("بدون اجرت") || cat == "GOLD_NO_WAGE" -> "NW"
            else -> "GL"
        }
    }

    fun getCategoryAbbreviation(category: String): String {
        val clean = category.trim()
        return when {
            clean.contains("انگشتر") -> "R"
            clean.contains("النگو") -> "B"
            clean.contains("دستبند") -> "D"
            clean.contains("زنجیر") -> "C"
            clean.contains("مدال") || clean.contains("پلاک") -> "P"
            clean.contains("گوشواره") -> "E"
            clean.contains("پابند") -> "A"
            clean.contains("آبشده") -> "M"
            clean.contains("سکه") -> "K"
            clean.contains("شمش") -> "I"
            else -> "G"
        }
    }

    /**
     * نرمال‌سازی توکن بارکد (تبدیل اعداد فارسی/عربی به انگلیسی، حذف فاصله‌های ابتدا و انتها و تبدیل به حروف بزرگ)
     */
    fun normalizeBarcodeToken(raw: String): String {
        if (raw.isBlank()) return ""
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                else -> if (!ch.isWhitespace()) sb.append(ch.uppercaseChar())
            }
        }
        return sb.toString()
    }

    /**
     * تشخیص اینکه آیا کالا جزو اقلام بسته‌بندی‌شده نیازمند بارکد سریالی هر عدد است:
     * سکه پارسیان، شمش، و سکه‌های بانکی (امامی، بهار آزادی، نیم، ربع، گرمی، ...)
     */
    fun isPackagedSerialCategory(
        categoryOrGoldType: String,
        title: String = "",
        barcode: String = ""
    ): Boolean {
        val cat = categoryOrGoldType.trim()
        val ttl = title.trim()
        val bc = normalizeBarcodeToken(barcode)

        val isMelted = cat.contains("آبشده") || cat.contains("ابشده") ||
                cat.equals("GOLD_MELTED", ignoreCase = true) ||
                cat.equals("MELTED", ignoreCase = true) ||
                bc.startsWith("AB")

        if (cat.contains("پارسیان") || cat.contains("سکه") ||
            cat.equals("COIN", ignoreCase = true) ||
            cat.equals("INGOT", ignoreCase = true) ||
            cat.equals("GOLD_INGOT", ignoreCase = true) ||
            (cat.contains("شمش") && !isMelted)
        ) {
            return true
        }

        val explicitOtherJewelry = listOf(
            "انگشتر", "النگو", "دستبند", "زنجیر", "گردنبند",
            "مدال", "پلاک", "گوشواره", "پابند", "سرویس",
            "دست دوم", "بدون اجرت", "آبشده", "ابشده", "متفرقه", "جواهر"
        )
        if (!isMelted && explicitOtherJewelry.none { cat.contains(it) }) {
            if (ttl.contains("پارسیان") || ttl.contains("سکه") || ttl.contains("شمش") ||
                bc.startsWith("CP") || bc.startsWith("CM") || bc.startsWith("CB") ||
                bc.startsWith("CH") || bc.startsWith("CQ") || bc.startsWith("CG") ||
                bc.startsWith("CK") || bc.startsWith("IN") || bc.startsWith("GLD-K")
            ) {
                return true
            }
        }
        return false
    }

    fun parseSerialList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(',')
            .map { normalizeBarcodeToken(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    fun serializeSerialList(list: List<String>): String {
        return list.map { normalizeBarcodeToken(it) }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(",")
    }

    /**
     * تولید لیست بارکدهای سریالی یک پارت با الگوی:
     * عدد اول = <BASE> ، عدد دوم = <BASE>-1 ، عدد سوم = <BASE>-2 و الی آخر
     * با حفظ بارکدهای فعال قبلی، پرش از روی بارکدهای فروخته‌شده قبلی و پرش از روی بارکدهای رزروشده در سایر پارت‌ها
     */
    fun generateBatchSerialList(
        baseBarcode: String,
        quantity: Int,
        soldSerials: List<String> = emptyList(),
        existingStoredSerials: List<String> = emptyList(),
        blockedBarcodes: Set<String> = emptySet()
    ): List<String> {
        val base = normalizeBarcodeToken(baseBarcode)
        if (base.isBlank()) return emptyList()
        val targetCount = quantity.coerceAtLeast(1)
        val soldSet = soldSerials.map { normalizeBarcodeToken(it) }.filter { it.isNotBlank() }.toSet()
        val blockedSet = blockedBarcodes.map { normalizeBarcodeToken(it) }.filter { it.isNotBlank() }.toSet()

        val validExisting = existingStoredSerials
            .map { normalizeBarcodeToken(it) }
            .filter {
                it.isNotBlank() &&
                    !soldSet.contains(it) &&
                    !blockedSet.contains(it) &&
                    (it == base || it.startsWith("$base-"))
            }
            .distinct()

        val result = mutableListOf<String>()
        for (s in validExisting) {
            if (result.size < targetCount) {
                result.add(s)
            }
        }
        val usedOrBlocked = (result + soldSet + blockedSet).toMutableSet()
        if (result.size < targetCount && !usedOrBlocked.contains(base)) {
            result.add(0, base)
            usedOrBlocked.add(base)
        }
        var suffix = 1
        while (result.size < targetCount) {
            val candidate = "$base-$suffix"
            if (!usedOrBlocked.contains(candidate)) {
                result.add(candidate)
                usedOrBlocked.add(candidate)
            }
            suffix++
        }
        return result
    }

    /**
     * استخراج لیست بارکدهای سریالی فعال داخل پارت
     */
    fun resolveActiveSerialBarcodes(item: GoldItemEntity): List<String> {
        if (item.quantity <= 0 ||
            item.status == GoldItemEntity.STATUS_SOLD ||
            item.status == GoldItemEntity.STATUS_MELTED
        ) {
            return emptyList()
        }
        val base = normalizeBarcodeToken(item.barcode)
        val sold = parseSerialList(item.soldSerialBarcodes)
        val stored = parseSerialList(item.serialBarcodes)
        val isPackaged = isPackagedSerialCategory(item.goldType, item.title, item.barcode)

        if (isPackaged) {
            return generateBatchSerialList(
                baseBarcode = base,
                quantity = item.quantity,
                soldSerials = sold,
                existingStoredSerials = stored
            )
        }
        if (stored.isNotEmpty()) {
            return stored.filterNot { sold.contains(it) }
        }
        return if (base.isNotBlank()) listOf(base) else emptyList()
    }

    /**
     * تمام بارکدهای شناخته‌شده مربوط به این پارت (پایه، سریالی فعال و سریالی فروخته‌شده)
     */
    fun resolveAllBatchBarcodes(item: GoldItemEntity): Set<String> {
        return buildSet {
            val base = normalizeBarcodeToken(item.barcode)
            if (base.isNotBlank()) add(base)
            addAll(resolveActiveSerialBarcodes(item))
            addAll(parseSerialList(item.soldSerialBarcodes))
        }
    }

    fun findBarcodeOrSerialConflict(
        candidateBaseBarcode: String,
        quantity: Int,
        isPackaged: Boolean,
        otherBarcodes: Set<String>,
        soldSerials: List<String> = emptyList(),
        existingStoredSerials: List<String> = emptyList(),
        candidateSerialsOverride: List<String>? = null
    ): String? {
        if (otherBarcodes.isEmpty()) return null
        val normOther = otherBarcodes.map { normalizeBarcodeToken(it) }.filter { it.isNotBlank() }.toSet()
        if (normOther.isEmpty()) return null

        val normBase = normalizeBarcodeToken(candidateBaseBarcode)
        val candidateCodes = buildList {
            if (normBase.isNotBlank()) add(normBase)
            if (candidateSerialsOverride != null) {
                candidateSerialsOverride.map { normalizeBarcodeToken(it) }
                    .filter { it.isNotBlank() }
                    .forEach { add(it) }
            } else if (isPackaged && normBase.isNotBlank()) {
                addAll(
                    generateBatchSerialList(
                        baseBarcode = normBase,
                        quantity = quantity,
                        soldSerials = soldSerials,
                        existingStoredSerials = existingStoredSerials
                    )
                )
            }
            soldSerials.map { normalizeBarcodeToken(it) }
                .filter { it.isNotBlank() }
                .forEach { add(it) }
        }.distinct()

        return candidateCodes.firstOrNull { normOther.contains(it) }
    }

    fun findBarcodeOrSerialConflict(
        candidateBaseBarcode: String,
        quantity: Int,
        isPackaged: Boolean,
        existingOtherItems: List<GoldItemEntity>,
        soldSerials: List<String> = emptyList(),
        existingStoredSerials: List<String> = emptyList(),
        candidateSerialsOverride: List<String>? = null
    ): String? {
        val otherCodes = existingOtherItems.flatMap { resolveAllBatchBarcodes(it) }.toSet()
        return findBarcodeOrSerialConflict(
            candidateBaseBarcode = candidateBaseBarcode,
            quantity = quantity,
            isPackaged = isPackaged,
            otherBarcodes = otherCodes,
            soldSerials = soldSerials,
            existingStoredSerials = existingStoredSerials,
            candidateSerialsOverride = candidateSerialsOverride
        )
    }

    fun matchesAnyBatchBarcode(item: GoldItemEntity, rawQuery: String): Boolean {
        val norm = normalizeBarcodeToken(rawQuery)
        if (norm.isBlank()) return false
        return resolveAllBatchBarcodes(item).contains(norm)
    }

    fun resolveMatchedActiveSerial(item: GoldItemEntity, rawQuery: String): String? {
        val norm = normalizeBarcodeToken(rawQuery)
        if (norm.isBlank()) return null
        return resolveActiveSerialBarcodes(item).firstOrNull { it == norm }
    }

    fun isSpecificSerialSold(item: GoldItemEntity, rawQuery: String): Boolean {
        val norm = normalizeBarcodeToken(rawQuery)
        if (norm.isBlank()) return false
        val sold = parseSerialList(item.soldSerialBarcodes)
        return sold.contains(norm) && resolveMatchedActiveSerial(item, norm) == null
    }

    /**
     * استخراج شماره پارت بعدی با بررسی بزرگ‌ترین شماره پارت فعلی خانواده (بدون تداخل با پارت‌های مرجوعی یا حذف‌شده)
     */
    fun computeNextPartNumber(
        familyBarcodes: List<String>,
        nonReturnBatchCount: Int,
        parentId: Long = 0L
    ): Int {
        var maxPart = nonReturnBatchCount.coerceAtLeast(0)
        for (raw in familyBarcodes) {
            val clean = raw.trim().uppercase(Locale.US)
            if (clean.contains("-RET")) continue
            if (parentId in 1000L..3599L) {
                val rolloverModelMatch = Regex("^[A-Z]{2}[A-Z]\\d{2}(\\d{2,3})$").find(clean)
                if (rolloverModelMatch != null) {
                    val p = rolloverModelMatch.groupValues[1].toIntOrNull() ?: 0
                    if (p > maxPart) maxPart = p
                    continue
                }
            }
            // الگوی استاندارد ۷ رقمی: 2 حرف + 3 رقم Parent + 2 رقم Part (مثال: CM01201)
            val stdMatch = Regex("^[A-Z]{2}\\d{3}(\\d{2})$").find(clean)
            if (stdMatch != null) {
                val p = stdMatch.groupValues[1].toIntOrNull() ?: 0
                if (p > maxPart) maxPart = p
                continue
            }
            // الگوی سرریز سری حرفی برای پارت‌های >= 100 (مثال: CMA0120 -> سری A، رقم 0 => 100)
            val rolloverPartMatch = Regex("^[A-Z]{2}([A-Z])\\d{3}(\\d)$").find(clean)
            if (rolloverPartMatch != null) {
                val letterIdx = rolloverPartMatch.groupValues[1][0] - 'A'
                val unit = rolloverPartMatch.groupValues[2].toIntOrNull() ?: 0
                val p = 100 + (letterIdx * 10) + unit
                if (p > maxPart) maxPart = p
                continue
            }
            // الگوی پارت‌های خیلی زیاد یا Parent ID های بالاتر (بیش از ۳۶۰۰)
            val extMatch = Regex("^[A-Z]{2}\\d+(\\d{2,3})$").find(clean)
            if (extMatch != null) {
                val p = extMatch.groupValues[1].toIntOrNull() ?: 0
                if (p > maxPart && p < 999) maxPart = p
            }
        }
        return maxPart + 1
    }

    /**
     * تولید بارکد ساختاریافته با حروف یکجا در ابتدا و اعداد یکجا در انتها:
     * - حالت استاندارد (۷ کاراکتر): ۲ حرف دسته‌بندی + ۳ رقم Parent ID + ۲ رقم شماره پارت (مثال: CM01201)
     * - سرریز خودکار با سری حرفی بدون بزرگ شدن طول لیبل:
     *   - اگر شماره پارت از ۹۹ عبور کند: CMA0120 .. CMZ0129 (۷ کاراکتر)
     *   - اگر Parent ID از ۹۹۹ عبور کند: CMA0001 .. CMZ9999 (۷ کاراکتر)
     *   - در صورت عبور از این ظرفیت، توسعه ایمن با حفظ الگوی «حروف اول + اعداد یکجا در انتها» جهت فشرده‌سازی Code 128 C
     */
    fun generateStructuredBarcode(
        category: String = "مصنوع طلا",
        title: String = "",
        parentId: Long = 1L,
        partNumber: Int = 1,
        existingBarcodes: Set<String> = emptySet()
    ): String {
        val prefix = getCategoryPrefix2(category, title)
        val safeParentId = parentId.coerceAtLeast(1L)
        var attemptPart = partNumber.coerceAtLeast(1)
        val upperExisting = existingBarcodes.map { it.trim().uppercase(Locale.US) }.toSet()

        fun formatCandidate(pId: Long, part: Int): String {
            return when {
                pId <= 999L && part <= 99 -> {
                    "$prefix%03d%02d".format(Locale.US, pId, part)
                }
                pId <= 999L && part in 100..359 -> {
                    val seriesChar = ('A' + ((part - 100) / 10))
                    val unitDigit = (part - 100) % 10
                    "$prefix$seriesChar%03d$unitDigit".format(Locale.US, pId)
                }
                pId <= 999L -> {
                    "$prefix%03d%03d".format(Locale.US, pId, part)
                }
                pId in 1000L..3599L && part <= 99 -> {
                    val modelSeriesIdx = ((pId - 1000L) / 100L).toInt()
                    val modelSeriesChar = ('A' + modelSeriesIdx)
                    val modelRem = ((pId - 1000L) % 100L).toInt()
                    "$prefix$modelSeriesChar%02d%02d".format(Locale.US, modelRem, part)
                }
                pId in 1000L..3599L -> {
                    val modelSeriesIdx = ((pId - 1000L) / 100L).toInt()
                    val modelSeriesChar = ('A' + modelSeriesIdx)
                    val modelRem = ((pId - 1000L) % 100L).toInt()
                    "$prefix$modelSeriesChar%02d%03d".format(Locale.US, modelRem, part)
                }
                else -> {
                    "$prefix%d%02d".format(Locale.US, pId, part)
                }
            }
        }

        var candidate = formatCandidate(safeParentId, attemptPart)
        var guard = 0
        while (upperExisting.contains(candidate) && guard < 1000) {
            attemptPart++
            candidate = formatCandidate(safeParentId, attemptPart)
            guard++
        }
        return candidate
    }

    /**
     * تولید بارکد فشرده (حروف در ابتدا + اعداد در انتها) جهت فراخوانی‌های بدون Parent ID صریح
     */
    fun generateUniqueBarcode(category: String = "مصنوع طلا", title: String = "", carat: Int = 750, weight: Double = 0.0): String {
        val prefix = getCategoryPrefix2(category, title)
        val randNum = Random.nextInt(1, 99999)
        return "$prefix%05d".format(Locale.US, randNum)
    }

    /**
     * کدگذاری استاندارد Code 128 به آرایه‌ای از الگوی پهنای خطوط و فواصل
     * با سوئیچ خودکار به Subset C برای اعداد متوالی (کاهش عرض بارکد روی لیبل‌های کوچک دم‌موشی)
     */
    private fun encodeCode128(text: String): List<Int> {
        val cleanText = text.uppercase(Locale.US).filter { it in ' '..'~' }
        if (cleanText.isEmpty()) return emptyList()

        val symbols = mutableListOf<Int>()
        val allDigitsEven = cleanText.length >= 4 && cleanText.length % 2 == 0 && cleanText.all { it.isDigit() }
        var inCodeC = allDigitsEven
        // Start Code C (105) یا Start Code B (104)
        symbols.add(if (inCodeC) 105 else 104)

        var i = 0
        while (i < cleanText.length) {
            if (inCodeC) {
                if (i + 1 < cleanText.length && cleanText[i].isDigit() && cleanText[i + 1].isDigit()) {
                    val pairVal = (cleanText[i] - '0') * 10 + (cleanText[i + 1] - '0')
                    symbols.add(pairVal)
                    i += 2
                } else {
                    // Latch back to Code B (100)
                    symbols.add(100)
                    inCodeC = false
                }
            } else {
                var digitRun = 0
                while (i + digitRun < cleanText.length && cleanText[i + digitRun].isDigit()) {
                    digitRun++
                }
                if (digitRun >= 4) {
                    if (digitRun % 2 == 1) {
                        // ارسال تک رقم اول در Code B تا باقی ارقام زوج شوند و نیازی به برگشت نباشد
                        val codeVal = cleanText[i].code - 32
                        if (codeVal in 0..95) symbols.add(codeVal)
                        i++
                    }
                    // Latch Code C (99)
                    symbols.add(99)
                    inCodeC = true
                } else {
                    val codeVal = cleanText[i].code - 32
                    if (codeVal in 0..95) {
                        symbols.add(codeVal)
                    }
                    i++
                }
            }
        }

        // محاسبه بیت چک‌سام (Checksum)
        var checksum = symbols[0]
        for (idx in 1 until symbols.size) {
            checksum += symbols[idx] * idx
        }
        val checkSymbol = checksum % 103
        symbols.add(checkSymbol)

        // Stop Symbol
        symbols.add(106)

        // تبدیل نمادها به پهنای ماژول‌ها
        val widths = mutableListOf<Int>()
        for (symIndex in symbols) {
            val pattern = CODE128_PATTERNS[symIndex]
            for (w in pattern) {
                widths.add(w)
            }
        }
        return widths
    }

    /**
     * تولید دقیق و استاندارد عکس بیت‌مپ بارکد Code 128 قابل خواندن با هر اسکنری
     */
    /**
     * تولید دقیق و استاندارد عکس بیت‌مپ بارکد Code 128 قابل خواندن با هر اسکنری
     */
    fun generateBarcodeBitmap(barcode: String, width: Int = 600, height: Int = 200, includeText: Boolean = true): Bitmap {
        val widths = encodeCode128(barcode)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        if (widths.isEmpty()) return bitmap

        val totalModules = widths.sum()
        val quietZoneModules = 8
        val grandTotalModules = totalModules + (quietZoneModules * 2)

        val moduleWidth = width.toFloat() / grandTotalModules
        var currentX = quietZoneModules * moduleWidth

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = height * 0.16f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
        }

        val barcodeHeight = if (includeText) height * 0.74f else (height - 8f)

        var isBar = true
        for (w in widths) {
            val barWidth = w * moduleWidth
            if (isBar) {
                canvas.drawRect(currentX, 6f, currentX + barWidth, barcodeHeight, barPaint)
            }
            currentX += barWidth
            isBar = !isBar
        }

        // درج متنی بارکد در صورت تمایل
        if (includeText) {
            canvas.drawText(barcode.uppercase(Locale.US), width / 2f, height - 10f, textPaint)
        }

        return bitmap
    }

    /**
     * تولید بیت‌مپ کامل لیبل دم‌موشی دوپارت (پروانه‌ای) مخصوص چاپگرهای لیبل طلا و جواهر
     * با چیدمان پر و درشت، کادرهای سرتاسری، بارکد مرتفع و خوانا، و حذف کادر مزاحم وسط
     */
    /**
     * عکس ۳ و عکس ارسالی جدید: لیبل پروانه‌ای / دم‌موشی افقی سنتی
     * با فاصله وسط ۳۲۰ پیکسلی عریض (مطابق عکس حلقه و لیبل ارسالی) و کادرهای سرتاسری پر
     */
    fun generateJewelryTailLabelBitmap(
        itemTitle: String,
        barcode: String,
        weight: Double,
        carat: Int,
        wagePercent: Double = 0.0,
        accessories: String = "",
        storeName: String = "سامانه زرنگر",
        showBrand: Boolean = true,
        showOuterBorders: Boolean = true,
        middleGapMm: Int = 35,
        width: Int = 900,
        height: Int = 320
    ): Bitmap {
        val panelWidth = 276f
        val gapPx = (middleGapMm.coerceIn(10, 65) * 9f)
        val leftPanelRect = RectF(14f, 12f, 14f + panelWidth, height - 12f)
        val neckRect = RectF(leftPanelRect.right, 120f, leftPanelRect.right + gapPx, 200f)
        val rightPanelRect = RectF(neckRect.right, 12f, neckRect.right + panelWidth, height - 12f)
        val calculatedWidth = maxOf(width, (rightPanelRect.right + 14f).toInt())

        val bitmap = Bitmap.createBitmap(calculatedWidth, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }

        val neckDashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD1D5DB.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 6f), 0f)
        }

        val displayTitle = if (itemTitle.length > 18) itemTitle.take(16) + ".." else itemTitle.ifBlank { "طلا و جواهر" }
        val displayStoreName = if (storeName.isNotBlank()) storeName else "طلا و جواهر"

        // ۱. کادر بال سمت چپ (مشخصات طلا و نام فروشگاه) - فقط در صورت تمایل کاربر رسم می‌شود
        if (showOuterBorders) {
            canvas.drawRoundRect(leftPanelRect, 14f, 14f, borderPaint)
        }

        // نام فروشگاه در بالای کادر چپ
        val storeHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val leftCenterX = (14f + 290f) / 2f
        canvas.drawText(displayStoreName, leftCenterX, 44f, storeHeaderPaint)

        // خط جداکننده زیر نام فروشگاه
        canvas.drawLine(24f, 56f, 280f, 56f, borderPaint)

        // مشخصات درشت راست‌چین و پر کردن تمام ارتفاع کادر
        val rightAlignBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        val rightAlignSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }

        val textRightMargin = 276f

        // ردیف ۱: شرح قطعه
        canvas.drawText("شرح: $displayTitle", textRightMargin, 96f, rightAlignBold)

        // ردیف ۲: وزن طلا به گرم
        canvas.drawText("وزن: ${PersianFormatters.formatWeight(weight)} گرم", textRightMargin, 144f, rightAlignBold)

        // ردیف ۳: عیار
        val caratText = "عیار: ${PersianFormatters.toPersianDigits(carat.toString())}"
        canvas.drawText(caratText, textRightMargin, 192f, rightAlignBold)

        // ردیف ۴: اجرت، متعلقات یا اطلاعات تکمیلی
        if (wagePercent > 0) {
            canvas.drawText("اجرت: ${PersianFormatters.formatPercent(wagePercent)}", textRightMargin, 240f, rightAlignSub)
        } else if (accessories.isNotBlank()) {
            val accText = if (accessories.length > 16) accessories.take(14) + ".." else accessories
            canvas.drawText("متعلقات: $accText", textRightMargin, 240f, rightAlignSub)
        } else {
            canvas.drawText("طلا استاندارد ۱۸ عیار", textRightMargin, 240f, rightAlignSub)
        }

        // برند ظریف «زرنگر» در گوشه پایینی کادر چپ
        if (showBrand) {
            val brandPaintLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B7280.toInt()
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.LEFT
            }
            canvas.drawText("زرنگر", 24f, height - 20f, brandPaintLeft)
        }

        // شبیه‌سازی کانتور باریکه اتصال جهت پیش‌نمایش دقیق کاربر با فاصله قابل تنظیم وسط
        canvas.drawRoundRect(neckRect, 8f, 8f, neckDashedPaint)

        // ۲. کادر بال سمت راست (بارکد مرتفع و کدهای متناظر) - فقط در صورت فعال بودن کادر دور
        if (showOuterBorders) {
            canvas.drawRoundRect(rightPanelRect, 14f, 14f, borderPaint)
        }

        val rightCenterX = (rightPanelRect.left + rightPanelRect.right) / 2f

        // عنوان بالا در کادر راست
        val titlePaintRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(displayTitle, rightCenterX, 42f, titlePaintRight)

        // تصویر بارکد استاندارد Code 128
        val barcodeWidth = 250
        val barcodeHeight = 135
        val rawBarcodeBmp = generateBarcodeBitmap(barcode, width = barcodeWidth, height = barcodeHeight, includeText = false)
        canvas.drawBitmap(rawBarcodeBmp, rightCenterX - (barcodeWidth / 2f), 52f, null)

        // کد بارکد متنی برجسته
        val barcodeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 22f
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("کد: ${barcode.uppercase(Locale.US)}", rightCenterX, 216f, barcodeTextPaint)

        // وزن زیر بارکد
        val centerBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("وزن: ${PersianFormatters.formatWeight(weight)} گرم", rightCenterX, 258f, centerBodyPaint)

        // برند ظریف «زرنگر» در گوشه پایینی کادر راست
        if (showBrand) {
            val brandPaintRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B7280.toInt()
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("زرنگر", rightPanelRect.right - 10f, height - 20f, brandPaintRight)
        }

        return bitmap
    }

    /**
     * عکس ۱: لیبل دم‌موشی با دم شیشه‌ای به صورت کاملاً افقی (Landscape)
     * جهت و نوشته‌ها کاملاً افقی، بدون نوشته دم‌موشی اما با حفظ فاصله دم شیشه‌ای
     */
    fun generateGlassTailLabelBitmap(
        itemTitle: String,
        barcode: String,
        weight: Double,
        carat: Int,
        wagePercent: Double = 0.0,
        accessories: String = "",
        storeName: String = "طلا و جواهر",
        showBrand: Boolean = true,
        showOuterBorders: Boolean = true,
        width: Int = 880,
        height: Int = 300
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }

        val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD1D5DB.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 6f), 0f)
        }

        // بخش ۱: حفظ فاصله دم شفاف شیشه‌ای ۳۵ میلیمتری بدون هیچ نوشته (کاملاً خالی و تمیز)
        val glassTailRect = RectF(14f, 12f, 290f, (height - 12f))
        canvas.drawRoundRect(glassTailRect, 12f, 12f, dashedPaint)

        val displayTitle = if (itemTitle.length > 18) itemTitle.take(16) + ".." else itemTitle.ifBlank { "طلا و جواهر" }
        val displayStore = if (storeName.isNotBlank()) storeName else "طلا و جواهر"

        // بخش ۲: لت اول بدنه چاپی (مشخصات طلا)
        val part1Rect = RectF(290f, 12f, 580f, (height - 12f))
        if (showOuterBorders) {
            canvas.drawRoundRect(part1Rect, 12f, 12f, borderPaint)
        }

        val part1CenterX = (290f + 580f) / 2f

        val storePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(displayStore, part1CenterX, 44f, storePaint)
        canvas.drawLine(302f, 56f, 568f, 56f, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }

        val textRightMargin = 566f
        canvas.drawText("شرح: $displayTitle", textRightMargin, 96f, textPaint)
        canvas.drawText("وزن: ${PersianFormatters.formatWeight(weight)} گرم", textRightMargin, 142f, textPaint)
        canvas.drawText("عیار: ${PersianFormatters.toPersianDigits(carat.toString())}", textRightMargin, 188f, textPaint)

        if (wagePercent > 0) {
            canvas.drawText("اجرت: ${PersianFormatters.formatPercent(wagePercent)}", textRightMargin, 230f, textPaint)
        } else if (accessories.isNotBlank()) {
            canvas.drawText("متعلقات: ${accessories.take(14)}", textRightMargin, 230f, textPaint)
        } else {
            canvas.drawText("طلا استاندارد ۱۸ عیار", textRightMargin, 230f, textPaint)
        }

        if (showBrand) {
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B7280.toInt()
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.LEFT
            }
            canvas.drawText("زرنگر", 302f, height - 20f, brandPaint)
        }

        // خط تا وسط دو لت بدنه
        canvas.drawLine(580f, 16f, 580f, height - 16f, dashedPaint)

        // بخش ۳: لت دوم بدنه چاپی (بارکد و کد کالا)
        val part2Rect = RectF(580f, 12f, (width - 14f), (height - 12f))
        if (showOuterBorders) {
            canvas.drawRoundRect(part2Rect, 12f, 12f, borderPaint)
        }

        val part2CenterX = (580f + (width - 14f)) / 2f

        val titlePaintRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(displayTitle, part2CenterX, 42f, titlePaintRight)

        // بارکد افقی
        val barcodeWidth = 250
        val barcodeHeight = 120
        val barcodeBmp = generateBarcodeBitmap(barcode, width = barcodeWidth, height = barcodeHeight, includeText = false)
        canvas.drawBitmap(barcodeBmp, part2CenterX - (barcodeWidth / 2f), 52f, null)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("کد: ${barcode.uppercase(Locale.US)}", part2CenterX, 205f, codePaint)

        val weightRepeatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("وزن: ${PersianFormatters.formatWeight(weight)} گرم", part2CenterX, 245f, weightRepeatPaint)

        if (showBrand) {
            val brandPaintBottom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B7280.toInt()
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("زرنگر", width - 24f, height - 20f, brandPaintBottom)
        }

        return bitmap
    }

    /**
     * عکس ۲: لیبل دو ستونه مستطیلی دوقلو فشرده و کم‌ارتفاع
     * ارتفاع حداقل، نوشته‌ها در کنار یکدیگر، و وزن در کنار کد بارکد در یک خط
     */
    fun generateDualRectLabelBitmap(
        itemTitle: String,
        barcode: String,
        weight: Double,
        carat: Int,
        wagePercent: Double = 0.0,
        accessories: String = "",
        storeName: String = "طلا و جواهر",
        showBrand: Boolean = true,
        showOuterBorders: Boolean = true,
        width: Int = 860,
        height: Int = 240
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6B7280.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 2f
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f, 6f), 0f)
        }

        val displayTitle = if (itemTitle.length > 18) itemTitle.take(16) + ".." else itemTitle.ifBlank { "طلا و جواهر" }
        val displayStore = if (storeName.isNotBlank()) storeName else "طلا و جواهر"

        // لت ۱: مستطیل سمت چپ (مشخصات طلا به صورت فشرده کنار هم)
        val leftRect = RectF(14f, 10f, 420f, (height - 10f))
        if (showOuterBorders) {
            canvas.drawRoundRect(leftRect, 12f, 12f, borderPaint)
        }

        val storePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val leftCenterX = (14f + 420f) / 2f
        canvas.drawText(displayStore, leftCenterX, 38f, storePaint)
        canvas.drawLine(26f, 48f, 408f, 48f, borderPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }

        val textRightMargin = 406f

        // ردیف ۱: شرح کالا
        canvas.drawText("شرح: $displayTitle", textRightMargin, 88f, textPaint)

        // ردیف ۲: وزن و عیار کنار هم در یک سطر
        val weightAndCarat = "وزن: ${PersianFormatters.formatWeight(weight)} گرم   |   عیار: ${PersianFormatters.toPersianDigits(carat.toString())}"
        canvas.drawText(weightAndCarat, textRightMargin, 136f, textPaint)

        // ردیف ۳: اجرت یا متعلقات کنار هم در یک سطر
        val wageOrAcc = if (wagePercent > 0) {
            "اجرت: ${PersianFormatters.formatPercent(wagePercent)}   |   طلا ۱۸ عیار استاندارد"
        } else if (accessories.isNotBlank()) {
            "متعلقات: ${accessories.take(14)}   |   طلا ۱۸ عیار"
        } else {
            "طلا ۱۸ عیار استاندارد"
        }
        canvas.drawText(wageOrAcc, textRightMargin, 184f, textPaint)

        if (showBrand) {
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B7280.toInt()
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.LEFT
            }
            canvas.drawText("زرنگر", 28f, height - 16f, brandPaint)
        }

        // خط برش پرفراژ بین دو لت
        canvas.drawLine(430f, 12f, 430f, height - 12f, dashedPaint)

        // لت ۲: مستطیل سمت راست (بارکد و کد به همراه وزن در یک خط)
        val rightRect = RectF(440f, 10f, (width - 14f), (height - 10f))
        if (showOuterBorders) {
            canvas.drawRoundRect(rightRect, 12f, 12f, borderPaint)
        }

        val rightCenterX = (440f + (width - 14f)) / 2f

        val titlePaintRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(displayTitle, rightCenterX, 36f, titlePaintRight)

        // بارکد مرتفع در لت راست
        val barcodeWidth = 370
        val barcodeHeight = 115
        val barcodeBmp = generateBarcodeBitmap(barcode, width = barcodeWidth, height = barcodeHeight, includeText = false)
        canvas.drawBitmap(barcodeBmp, rightCenterX - (barcodeWidth / 2f), 44f, null)

        // وزن در کنار کد در یک خط
        val codeAndWeightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 21f
            typeface = Typeface.MONOSPACE
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }
        val codeWeightLine = "کد: ${barcode.uppercase(Locale.US)}   |   وزن: ${PersianFormatters.formatWeight(weight)} گرم"
        canvas.drawText(codeWeightLine, rightCenterX, 196f, codeAndWeightPaint)

        if (showBrand) {
            val brandPaintRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF6B7280.toInt()
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText("زرنگر", width - 26f, height - 16f, brandPaintRight)
        }

        return bitmap
    }

    /**
     * متد جامع تولید بیت‌مپ بر اساس تنظیمات انتخابی و ذخیره‌شده کاربر
     */
    fun generateLabelByConfig(
        itemTitle: String,
        barcode: String,
        weight: Double,
        carat: Int,
        wagePercent: Double = 0.0,
        accessories: String = "",
        storeName: String = "طلا و جواهر",
        config: com.example.data.preferences.LabelPrintConfig
    ): Bitmap {
        val effectiveStore = if (config.showStoreName) {
            config.customStoreName.ifBlank { storeName }
        } else ""

        val effectiveWage = if (config.showWage) wagePercent else 0.0

        val baseBitmap = when (config.labelType) {
            com.example.data.preferences.LabelType.BUTTERFLY -> generateJewelryTailLabelBitmap(
                itemTitle = itemTitle,
                barcode = barcode,
                weight = weight,
                carat = carat,
                wagePercent = effectiveWage,
                accessories = accessories,
                storeName = effectiveStore,
                showBrand = config.showBrandWatermark,
                showOuterBorders = config.showOuterBorders,
                middleGapMm = config.butterflyMiddleGapMm
            )
            com.example.data.preferences.LabelType.GLASS_TAIL -> generateGlassTailLabelBitmap(
                itemTitle = itemTitle,
                barcode = barcode,
                weight = weight,
                carat = carat,
                wagePercent = effectiveWage,
                accessories = accessories,
                storeName = effectiveStore,
                showBrand = config.showBrandWatermark,
                showOuterBorders = config.showOuterBorders
            )
            com.example.data.preferences.LabelType.DUAL_RECT -> generateDualRectLabelBitmap(
                itemTitle = itemTitle,
                barcode = barcode,
                weight = weight,
                carat = carat,
                wagePercent = effectiveWage,
                accessories = accessories,
                storeName = effectiveStore,
                showBrand = config.showBrandWatermark,
                showOuterBorders = config.showOuterBorders
            )
        }

        return baseBitmap
    }

    /**
     * محاسبه جابجایی عمودی (بر حسب پیکسل) بر اساس تراز انتخابی (بالا/وسط/پایین) و آفست میلی‌متری
     */
    fun calculateVerticalShiftPx(
        alignment: com.example.data.preferences.LabelVerticalAlignment,
        offsetMm: Float
    ): Float {
        val alignmentShift = when (alignment) {
            com.example.data.preferences.LabelVerticalAlignment.TOP -> -18f
            com.example.data.preferences.LabelVerticalAlignment.CENTER -> 0f
            com.example.data.preferences.LabelVerticalAlignment.BOTTOM -> 18f
        }
        val offsetShift = offsetMm * 9f // هر میلیمتر حدود ۹ پیکسل در مقیاس بیت‌مپ
        return alignmentShift + offsetShift
    }

    /**
     * اعمال جابجایی عمودی محتوا برای بهترین جایگذاری در پرینترهای حرارتی طلافروشی
     */
    fun applyVerticalShift(source: Bitmap, shiftPx: Float): Bitmap {
        if (kotlin.math.abs(shiftPx) < 0.5f) return source
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, shiftPx, null)
        return result
    }
}

