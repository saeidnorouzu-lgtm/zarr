package com.example.data.util

import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.ui.components.PersianFormatters
import org.json.JSONObject
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * موتور مرکزی و مرجع واحد محاسبات مالی و وزنی دقیق در سامانه زرنگر.
 *
 * قراردادها و سیاست‌های قطعی حسابداری:
 * 1. واحد پول: تمام مبالغ پولی در دیتابیس و محاسبات به صورت عدد صحیح [Long] با واحد ثابت «تومان» (مقیاس 0) نگهداری می‌شوند.
 * 2. سیاست گرد کردن یکپارچه: [RoundingMode.HALF_UP] در کل برنامه (گرد کردن استاندارد تجاری: 0.5 به بالا).
 * 3. دقت وزن طلا:
 *    - ذخیره و نمایش وزن خالص/ناخالص: 3 رقم اعشار ([WEIGHT_GRAM_SCALE] = میلی‌گرم / سوت).
 *    - هم‌ارز 750 و مثقال: 4 رقم اعشار ([WEIGHT_750_SCALE]).
 *    - محاسبات میانی وزن و نسبت عیار: 6 تا 12 رقم اعشار با [BigDecimal] و [MATH_CONTEXT].
 * 4. دقت درصدها (اجرت، سود، مالیات و کسر عرف بازار 1.3333%): تا 4 رقم اعشار ([PERCENT_SCALE]).
 * 5. عیار پایه: [CARAT_STANDARD] = 750 (عیار 18).
 */
object MoneyMath {

    /** واحد پول ثابت سیستم: تومان (عدد صحیح) */
    const val CURRENCY_UNIT_TOMAN = "TOMAN"

    /** سیاست یکپارچه گرد کردن تجاری در کل برنامه */
    val ROUNDING_MODE: RoundingMode = RoundingMode.HALF_UP

    /** دقت محاسبات میانی BigDecimal (34 رقم معنی‌دار استاندارد IEEE 754R Decimal128) */
    val MATH_CONTEXT: MathContext = MathContext.DECIMAL128

    /** مقیاس ذخیره و نمایش مبالغ پولی (تومان صحیح) */
    const val TOMAN_SCALE: Int = 0

    /** مقیاس ذخیره و نمایش وزن طلا به گرم (دقت میلی‌گرم / سوت: 0.001 گرم) */
    const val WEIGHT_GRAM_SCALE: Int = 3

    /** مقیاس نمایش هم‌ارز 750 و مثقال */
    const val WEIGHT_750_SCALE: Int = 4

    /** مقیاس محاسبات میانی وزن */
    const val WEIGHT_INTERNAL_SCALE: Int = 6

    /** مقیاس درصدهای مالی (اجرت، سود، مالیات، کسر عرف خرید) */
    const val PERCENT_SCALE: Int = 4

    /** مقیاس تقسیم‌های میانی */
    const val DIVISION_SCALE: Int = 12

    /** عیار مبنای بازار ایران (۱۸ عیار = ۷۵۰) */
    const val CARAT_STANDARD: Int = 750

    val HUNDRED: BigDecimal = BigDecimal("100")
    val CARAT_750_BD: BigDecimal = BigDecimal("750")
    val CARAT_705_BD: BigDecimal = BigDecimal("705")
    val CARAT_999_BD: BigDecimal = BigDecimal("999")

    /** ضریب تبدیل گرم به مثقال قیمت (مظنه آبشده): 4.3318 */
    val MESGHAL_PRICE_FACTOR: BigDecimal = BigDecimal("4.3318")

    /** وزن یک مثقال واقعی طلای ۱۸ عیار: 4.6083 گرم */
    val MESGHAL_WEIGHT_GRAMS: BigDecimal = BigDecimal("4.6083")

    /** درصد کسر عرف بازار هنگام خرید طلای مستعمل/ساخته از مشتری: 1.3333% */
    val BUY_MARKET_DEDUCTION_PERCENT: BigDecimal = BigDecimal("1.3333")

    /** عامل ماندگاری خرید عرف بازار: (1 - 1.3333 / 100) = 0.986667 */
    val BUY_MARKET_KEEP_FACTOR: BigDecimal =
        BigDecimal.ONE.subtract(BUY_MARKET_DEDUCTION_PERCENT.divide(HUNDRED, DIVISION_SCALE, ROUNDING_MODE))

    private val THOUSAND: BigDecimal = BigDecimal("1000")

    // -------------------------------------------------------------------------
    // تبدیل‌های دقیق، اعتبارسنجی و پارس رشته‌ها (بدون خطای Double)
    // -------------------------------------------------------------------------

    fun bd(value: Long): BigDecimal = BigDecimal.valueOf(value)

    fun bd(value: Int): BigDecimal = BigDecimal.valueOf(value.toLong())

    /**
     * تبدیل نمایشی/غیرحسابداری Double به BigDecimal.
     * در محاسبات مالی و حسابداری حساس از [bdStrict] استفاده کنید تا مقادیر NaN/Infinity بدون خطا صفر نشوند.
     */
    fun bd(value: Double): BigDecimal {
        if (!value.isFinite()) return BigDecimal.ZERO
        return BigDecimal.valueOf(value)
    }

    fun bdStrict(value: Double, fieldName: String = "مقدار عددی"): BigDecimal {
        if (!value.isFinite()) {
            throw IllegalArgumentException("مقدار $fieldName نامعتبر است (غیرعددی یا بی‌نهایت).")
        }
        return BigDecimal.valueOf(value)
    }

    fun requireFiniteDouble(value: Double, fieldName: String = "مقدار عددی"): Double {
        if (!value.isFinite()) {
            throw IllegalArgumentException("مقدار $fieldName نامعتبر است (غیرعددی یا بی‌نهایت).")
        }
        return value
    }

    /**
     * گرد کردن دقیق BigDecimal به تومان صحیح [Long] با سیاست یکپارچه [ROUNDING_MODE].
     */
    fun toToman(value: BigDecimal): Long {
        return value.setScale(TOMAN_SCALE, ROUNDING_MODE).longValueExact()
    }

    /**
     * تبدیل امن و دقیق Double به تومان صحیح [Long] (با رد NaN و Infinity).
     */
    fun tomanFromDouble(value: Double, fieldName: String = "مبلغ"): Long {
        return toToman(bdStrict(value, fieldName))
    }

    /**
     * تبدیل Double به تومان صحیح [Long] صرفاً برای نرخ‌های آنلاین بازار یا فالبک نمایشی غیرحسابداری.
     */
    fun tomanFromDoubleOrZero(value: Double): Long {
        if (!value.isFinite()) return 0L
        return toToman(BigDecimal.valueOf(value))
    }

    /**
     * تبدیل و اعتبارسنجی صریح مبلغ غیرمنفی (Long).
     */
    fun requireNonNegativeToman(value: Long, fieldName: String): Long {
        if (value < 0L) {
            throw IllegalArgumentException("مقدار $fieldName نمی‌تواند منفی باشد.")
        }
        return value
    }

    /**
     * تبدیل و اعتبارسنجی صریح مبلغ مثبت (Long > 0).
     */
    fun requirePositiveToman(value: Long, fieldName: String): Long {
        if (value <= 0L) {
            throw IllegalArgumentException("مقدار $fieldName باید بیشتر از صفر باشد.")
        }
        return value
    }

    /**
     * تبدیل و اعتبارسنجی صریح Double غیرمنفی به تومان صحیح [Long].
     * از تبدیل خاموش NaN، Infinity یا مقادیر منفی به صفر جلوگیری می‌کند.
     */
    fun validateFiniteNonNegativeToman(value: Double, fieldName: String): Long {
        if (!value.isFinite()) {
            throw IllegalArgumentException("مقدار $fieldName نامعتبر است (غیرعددی یا بی‌نهایت).")
        }
        if (value < -0.01) {
            throw IllegalArgumentException("مقدار $fieldName نمی‌تواند منفی باشد.")
        }
        return toToman(BigDecimal.valueOf(value.coerceAtLeast(0.0)))
    }

    fun validateFinitePositiveToman(value: Double, fieldName: String): Long {
        val clean = validateFiniteNonNegativeToman(value, fieldName)
        if (clean <= 0L) {
            throw IllegalArgumentException("مقدار $fieldName باید بیشتر از صفر باشد.")
        }
        return clean
    }

    /**
     * پارس دقیق رشته اعشاری (وزن، درصد، قیمت) مستقیم به [BigDecimal] بدون عبور از Double.
     */
    fun parseDecimal(input: String): BigDecimal {
        if (input.isBlank()) return BigDecimal.ZERO
        val trimmed = input.trim()
        val commaCount = trimmed.count { it == ',' || it == '،' }
        val clean = if (
            commaCount == 1 && (
                trimmed.startsWith("0,") ||
                    trimmed.startsWith("۰,") ||
                    trimmed.startsWith("0،") ||
                    trimmed.startsWith("۰،") ||
                    !trimmed.matches(Regex(".*\\d{1,3}(,\\d{3})+.*"))
                )
        ) {
            PersianFormatters.sanitizeDecimalInput(trimmed)
        } else {
            PersianFormatters.normalizeToEnglishDigits(trimmed)
        }
        if (clean.isBlank() || clean == "." || clean == "-") return BigDecimal.ZERO
        return try {
            BigDecimal(clean)
        } catch (_: NumberFormatException) {
            BigDecimal.ZERO
        }
    }

    /**
     * پارس دقیق رشته مبلغ به تومان صحیح [Long] مستقیم از طریق [BigDecimal] (بدون خطای Double روی مبالغ چند میلیاردی).
     */
    fun parseToman(input: String): Long {
        if (input.isBlank()) return 0L
        val dec = parseDecimal(input)
        return toToman(dec)
    }

    /**
     * خواندن ایمن و دقیق مبلغ تومان از [JSONObject] با پشتیبانی کامل از فایل‌های قدیمی (Double با اعشار .0)
     * و فایل‌های جدید (Long صحیح).
     * - وقتی [required] برابر `true` باشد، نبود کلید یا مقدار `null` با خطای صریح رد می‌شود.
     * - وقتی [strict] یا [required] برابر `true` باشد، رشته خالی (`""`)، مقادیر غیرعددی (`NaN`/`Infinity`)
     *   و انواع داده نامعتبر به‌جای تبدیل خاموش به صفر، استثنای [IllegalArgumentException] صادر می‌کنند.
     */
    fun jsonToToman(
        json: JSONObject,
        key: String,
        defaultValue: Long = 0L,
        strict: Boolean = false,
        required: Boolean = false
    ): Long {
        val enforceStrict = strict || required
        if (!json.has(key) || json.isNull(key)) {
            if (required) {
                throw IllegalArgumentException("فیلد الزامی $key در داده‌های مالی وجود ندارد یا خالی است.")
            }
            return defaultValue
        }
        val raw = json.opt(key)
        if (raw == null || raw === JSONObject.NULL) {
            if (required) {
                throw IllegalArgumentException("فیلد الزامی $key در داده‌های مالی خالی است.")
            }
            return defaultValue
        }
        return when (raw) {
            is Long -> raw
            is Int -> raw.toLong()
            is Number -> {
                val d = raw.toDouble()
                if (!d.isFinite()) {
                    if (enforceStrict) throw IllegalArgumentException("مقدار غیرعددی (NaN/Infinity) برای فیلد $key")
                    defaultValue
                } else {
                    toToman(BigDecimal.valueOf(d))
                }
            }
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    if (enforceStrict) throw IllegalArgumentException("مقدار فیلد $key در داده‌های مالی خالی است.")
                    return defaultValue
                }
                try {
                    toToman(BigDecimal(PersianFormatters.normalizeToEnglishDigits(trimmed)))
                } catch (e: Exception) {
                    if (enforceStrict) throw IllegalArgumentException("مقدار نامعتبر برای فیلد $key: $trimmed")
                    defaultValue
                }
            }
            else -> {
                if (enforceStrict) throw IllegalArgumentException("نوع داده نامعتبر برای فیلد $key")
                defaultValue
            }
        }
    }

    /**
     * خواندن سخت‌گیرانه مقادیر اعشاری (وزن و درصد) از JSON با تفکیک فیلدهای الزامی از اختیاری
     * و رد صریح رشته‌های خالی، مقادیر غیرعددی یا NaN/Infinity در حالت سخت‌گیرانه.
     */
    fun jsonToFiniteDouble(
        json: JSONObject,
        key: String,
        defaultValue: Double = 0.0,
        strict: Boolean = true,
        required: Boolean = false
    ): Double {
        val enforceStrict = strict || required
        if (!json.has(key) || json.isNull(key)) {
            if (required) {
                throw IllegalArgumentException("فیلد الزامی $key در داده‌های مالی وجود ندارد یا خالی است.")
            }
            return defaultValue
        }
        val raw = json.opt(key)
        if (raw == null || raw === JSONObject.NULL) {
            if (required) {
                throw IllegalArgumentException("فیلد الزامی $key در داده‌های مالی خالی است.")
            }
            return defaultValue
        }
        return when (raw) {
            is Number -> {
                val d = raw.toDouble()
                if (!d.isFinite()) {
                    if (enforceStrict) throw IllegalArgumentException("مقدار غیرعددی (NaN/Infinity) برای فیلد $key")
                    defaultValue
                } else {
                    d
                }
            }
            is String -> {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    if (enforceStrict) throw IllegalArgumentException("مقدار فیلد $key در داده‌های مالی خالی است.")
                    return defaultValue
                }
                val parsed = PersianFormatters.normalizeToEnglishDigits(trimmed).toDoubleOrNull()
                if (parsed == null || !parsed.isFinite()) {
                    if (enforceStrict) throw IllegalArgumentException("مقدار نامعتبر برای فیلد $key: $trimmed")
                    defaultValue
                } else {
                    parsed
                }
            }
            else -> {
                if (enforceStrict) throw IllegalArgumentException("نوع داده نامعتبر برای فیلد $key")
                defaultValue
            }
        }
    }

    // -------------------------------------------------------------------------
    // عملیات دقیق وزن طلا، میلی‌گرم، عیار و مثقال
    // -------------------------------------------------------------------------

    fun roundWeight(grams: Double, scale: Int = WEIGHT_GRAM_SCALE): Double {
        if (!grams.isFinite()) return 0.0
        return BigDecimal.valueOf(grams).setScale(scale, ROUNDING_MODE).toDouble()
    }

    fun roundWeight(grams: BigDecimal, scale: Int = WEIGHT_GRAM_SCALE): Double {
        return grams.setScale(scale, ROUNDING_MODE).toDouble()
    }

    fun roundWeight4(grams: Double): Double = roundWeight(grams, WEIGHT_750_SCALE)

    fun roundWeight4(grams: BigDecimal): Double = roundWeight(grams, WEIGHT_750_SCALE)

    fun roundPercent(percent: Double, scale: Int = PERCENT_SCALE): Double {
        if (!percent.isFinite()) return 0.0
        return BigDecimal.valueOf(percent).setScale(scale, ROUNDING_MODE).toDouble()
    }

    fun toMilligrams(grams: Double): Long {
        return bdStrict(grams, "وزن طلا").multiply(THOUSAND).setScale(0, ROUNDING_MODE).longValueExact()
    }

    fun fromMilligrams(milligrams: Long): Double {
        return BigDecimal.valueOf(milligrams).divide(THOUSAND, WEIGHT_GRAM_SCALE, ROUNDING_MODE).toDouble()
    }

    fun addWeights(a: Double, b: Double, scale: Int = WEIGHT_GRAM_SCALE): Double {
        return bdStrict(a, "وزن اول").add(bdStrict(b, "وزن دوم")).setScale(scale, ROUNDING_MODE).toDouble()
    }

    fun subtractWeights(a: Double, b: Double, coerceAtLeastZero: Boolean = true, scale: Int = WEIGHT_GRAM_SCALE): Double {
        val diff = bdStrict(a, "وزن کل").subtract(bdStrict(b, "کسر وزن"))
        val clamped = if (coerceAtLeastZero && diff < BigDecimal.ZERO) BigDecimal.ZERO else diff
        return clamped.setScale(scale, ROUNDING_MODE).toDouble()
    }

    fun sumWeights(values: Iterable<Double>, scale: Int = WEIGHT_GRAM_SCALE): Double {
        var total = BigDecimal.ZERO
        for (v in values) {
            total = total.add(bdStrict(v, "وزن طلا"))
        }
        return total.setScale(scale, ROUNDING_MODE).toDouble()
    }

    fun multiplyWeight(weight: Double, factor: BigDecimal, scale: Int = WEIGHT_GRAM_SCALE): Double {
        return bdStrict(weight, "وزن طلا").multiply(factor, MATH_CONTEXT).setScale(scale, ROUNDING_MODE).toDouble()
    }

    fun prorateWeight(totalWeight: Double, part: Int, whole: Int, scale: Int = WEIGHT_GRAM_SCALE): Double {
        val totalBd = bdStrict(totalWeight, "وزن کل")
        if (whole <= 0 || part <= 0) return 0.0
        return totalBd
            .multiply(bd(part), MATH_CONTEXT)
            .divide(bd(whole), DIVISION_SCALE, ROUNDING_MODE)
            .setScale(scale, ROUNDING_MODE)
            .toDouble()
    }

    /**
     * هم‌ارز وزنی عیار ۷۵۰ (۱۸ عیار): netWeight * (carat / 750)
     */
    fun weight750Equivalent(netWeight: Double, carat: Int): BigDecimal {
        val safeCarat = if (carat > 0) carat else CARAT_STANDARD
        return bdStrict(netWeight, "وزن خالص طلا")
            .multiply(bd(safeCarat), MATH_CONTEXT)
            .divide(CARAT_750_BD, WEIGHT_INTERNAL_SCALE, ROUNDING_MODE)
    }

    fun weight750EquivalentDouble(netWeight: Double, carat: Int, scale: Int = WEIGHT_750_SCALE): Double {
        return weight750Equivalent(netWeight, carat).setScale(scale, ROUNDING_MODE).toDouble()
    }

    /** معادل مثقال ۱۸ عیار: grams / 4.6083 */
    fun gramsToMesghal18k(grams: Double): Double {
        val gramsBd = bdStrict(grams, "وزن گرم")
        if (gramsBd.compareTo(BigDecimal.ZERO) == 0) return 0.0
        return gramsBd.divide(MESGHAL_WEIGHT_GRAMS, WEIGHT_750_SCALE, ROUNDING_MODE).toDouble()
    }

    /** معادل مثقال ۱۷ عیار (مظنه بازار ۷۰۵): (grams * 750 / 705) / 4.6083 */
    fun gramsToMesghal17k(grams: Double): Double {
        val gramsBd = bdStrict(grams, "وزن گرم")
        if (gramsBd.compareTo(BigDecimal.ZERO) == 0) return 0.0
        return gramsBd
            .multiply(CARAT_750_BD, MATH_CONTEXT)
            .divide(CARAT_705_BD, DIVISION_SCALE, ROUNDING_MODE)
            .divide(MESGHAL_WEIGHT_GRAMS, WEIGHT_750_SCALE, ROUNDING_MODE)
            .toDouble()
    }

    // -------------------------------------------------------------------------
    // عملیات دقیق مالی به تومان (Long + BigDecimal)
    // -------------------------------------------------------------------------

    /** قیمت هر مثقال آبشده از قیمت گرم ۱۸ عیار: round(pricePerGram * 4.3318) */
    fun gramToMesghalPrice(pricePerGram: Long): Long {
        if (pricePerGram <= 0L) return 0L
        return toToman(bd(pricePerGram).multiply(MESGHAL_PRICE_FACTOR, MATH_CONTEXT))
    }

    /** قیمت گرم ۱۸ عیار از قیمت مثقال آبشده: round(mesghalPrice / 4.3318) */
    fun mesghalToGramPrice(mesghalPrice: Long): Long {
        if (mesghalPrice <= 0L) return 0L
        return toToman(bd(mesghalPrice).divide(MESGHAL_PRICE_FACTOR, DIVISION_SCALE, ROUNDING_MODE))
    }

    /** تبدیل نرخ پایه ۱۸ عیار به نرخ هر گرم با عیار دلخواه: round(base18k * carat / 750) */
    fun rateForCarat(base18kPrice: Long, carat: Int): Long {
        if (base18kPrice <= 0L) return 0L
        val safeCarat = if (carat > 0) carat else CARAT_STANDARD
        if (safeCarat == CARAT_STANDARD) return base18kPrice
        return toToman(
            bd(base18kPrice)
                .multiply(bd(safeCarat), MATH_CONTEXT)
                .divide(CARAT_750_BD, DIVISION_SCALE, ROUNDING_MODE)
        )
    }

    /** تبدیل نرخ عیاردار به نرخ مبنای ۱۸ عیار: round(scaledPrice * 750 / carat) */
    fun base18kFromCaratRate(scaledPrice: Long, carat: Int): Long {
        if (scaledPrice <= 0L) return 0L
        val safeCarat = if (carat > 0) carat else CARAT_STANDARD
        if (safeCarat == CARAT_STANDARD) return scaledPrice
        return toToman(
            bd(scaledPrice)
                .multiply(CARAT_750_BD, MATH_CONTEXT)
                .divide(bd(safeCarat), DIVISION_SCALE, ROUNDING_MODE)
        )
    }

    /** محاسبه درصد دقیق یک مبلغ تومانی: round(base * percent / 100) */
    fun percentOf(baseToman: Long, percent: Double): Long {
        val pctBd = bdStrict(percent, "درصد")
        if (baseToman == 0L || pctBd.compareTo(BigDecimal.ZERO) == 0) return 0L
        return percentOf(baseToman, pctBd)
    }

    fun percentOf(baseToman: Long, percent: BigDecimal): Long {
        if (baseToman == 0L || percent.compareTo(BigDecimal.ZERO) == 0) return 0L
        return toToman(
            bd(baseToman)
                .multiply(percent, MATH_CONTEXT)
                .divide(HUNDRED, DIVISION_SCALE, ROUNDING_MODE)
        )
    }

    /** محاسبه درصد دقیق روی مقدار میانی BigDecimal بدون گرد کردن زودهنگام به تومان */
    fun percentOfDecimal(base: BigDecimal, percent: Double): BigDecimal {
        val pctBd = bdStrict(percent, "درصد")
        if (base.compareTo(BigDecimal.ZERO) == 0 || pctBd.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
        return base
            .multiply(pctBd, MATH_CONTEXT)
            .divide(HUNDRED, DIVISION_SCALE, ROUNDING_MODE)
    }

    /** نسبت درصدی دو مبلغ تومانی (مثلاً درصد وصول مطالبات یا میانگین اجرت): (part / total) * 100 */
    fun ratioPercent(part: Long, total: Long, scale: Int = 2): Double {
        if (total <= 0L || part == 0L) return 0.0
        return bd(part)
            .multiply(HUNDRED, MATH_CONTEXT)
            .divide(bd(total), scale, ROUNDING_MODE)
            .toDouble()
    }

    /**
     * ارزش خام طلای وزنی: round(pricePerGram18k * netWeight * carat / 750)
     */
    fun rawGoldValueToman(pricePerGram18k: Long, netWeight: Double, carat: Int): Long {
        val weightBd = bdStrict(netWeight, "وزن خالص طلا")
        if (pricePerGram18k <= 0L || weightBd <= BigDecimal.ZERO) return 0L
        return rawGoldValueToman(bd(pricePerGram18k), weightBd, carat)
    }

    fun rawGoldValueToman(pricePerGram18k: BigDecimal, netWeight: BigDecimal, carat: Int): Long {
        if (pricePerGram18k <= BigDecimal.ZERO || netWeight <= BigDecimal.ZERO) return 0L
        val safeCarat = if (carat > 0) carat else CARAT_STANDARD
        return toToman(
            pricePerGram18k
                .multiply(netWeight, MATH_CONTEXT)
                .multiply(bd(safeCarat), MATH_CONTEXT)
                .divide(CARAT_750_BD, DIVISION_SCALE, ROUNDING_MODE)
        )
    }

    /** ارزش خام مسکوکات عددی: unitPrice * count */
    fun coinRawValueToman(unitPrice: Long, count: Int): Long {
        if (unitPrice <= 0L) return 0L
        return unitPrice * count.coerceAtLeast(1).toLong()
    }

    /** حاصل‌ضرب مقدار اعشاری در قیمت واحد (ارز، نقره، طلای ۲۴، وزن × نرخ) به تومان صحیح */
    fun multiplyQtyByUnitPrice(quantity: Double, unitPrice: Double): Long {
        val qtyBd = bdStrict(quantity, "تعداد/وزن")
        val priceBd = bdStrict(unitPrice, "قیمت واحد")
        return toToman(qtyBd.multiply(priceBd, MATH_CONTEXT))
    }

    fun multiplyQtyByUnitPrice(quantity: Double, unitPriceToman: Long): Long {
        val qtyBd = bdStrict(quantity, "تعداد/وزن")
        if (unitPriceToman == 0L) return 0L
        return toToman(qtyBd.multiply(bd(unitPriceToman), MATH_CONTEXT))
    }

    /** تقسیم مبلغ کل بر وزن (مثلاً میانگین وزنی قیمت هر گرم): round(totalToman / weightGrams) */
    fun averagePricePerGram(totalToman: Long, weightGrams: Double): Long {
        val weightBd = bdStrict(weightGrams, "وزن طلا")
        if (totalToman <= 0L || weightBd <= BigDecimal.ZERO) return 0L
        return toToman(bd(totalToman).divide(weightBd, DIVISION_SCALE, ROUNDING_MODE))
    }

    /** معادل وزنی یک مبلغ تومانی بر اساس نرخ هر گرم: amountToman / pricePerGram (دقت 4 رقم اعشار) */
    fun goldWeightEquivalent(amountToman: Long, pricePerGram: Long, scale: Int = WEIGHT_750_SCALE): Double {
        if (amountToman == 0L || pricePerGram <= 0L) return 0.0
        return bd(amountToman).divide(bd(pricePerGram), scale, ROUNDING_MODE).toDouble()
    }

    /**
     * تسهیم دقیق (Proration) یک مبلغ تومانی به نسبت numerator / denominator.
     */
    fun prorateToman(total: Long, numerator: BigDecimal, denominator: BigDecimal): Long {
        if (total == 0L || denominator <= BigDecimal.ZERO) return 0L
        return toToman(
            bd(total)
                .multiply(numerator, MATH_CONTEXT)
                .divide(denominator, DIVISION_SCALE, ROUNDING_MODE)
        )
    }

    fun prorateToman(total: Long, part: Long, whole: Long): Long {
        if (total == 0L || whole <= 0L) return 0L
        return prorateToman(total, bd(part), bd(whole))
    }

    fun prorateToman(total: Long, part: Int, whole: Int): Long {
        return prorateToman(total, part.toLong(), whole.toLong())
    }

    /**
     * تقسیم دقیق مانده بدهی به [count] قسط مساوی به تومان صحیح.
     * باقی‌مانده تقسیم (تک‌تومان‌ها) روی قسط آخر اعمال می‌شود تا مجموع اقساط دقیقاً برابر با [totalRemaining] باشد.
     */
    fun splitInstallmentsExact(totalRemaining: Long, count: Int): List<Long> {
        val safeCount = count.coerceAtLeast(1)
        val safeTotal = totalRemaining.coerceAtLeast(0L)
        if (safeCount == 1) return listOf(safeTotal)
        val base = safeTotal / safeCount.toLong()
        val remainder = safeTotal - (base * safeCount.toLong())
        return List(safeCount) { idx ->
            if (idx == safeCount - 1) base + remainder else base
        }
    }

    // -------------------------------------------------------------------------
    // موتور واحد قیمت‌گذاری طلا و سکه (حفظ دقیق تمام فرمول‌های رسمی فعلی)
    // -------------------------------------------------------------------------

    data class GoldPricingResult(
        val rawGoldValue: Long,
        val wageAmount: Long,
        val profitAmount: Long,
        val taxAmount: Long,
        val finalSellPrice: Long,
        val finalBuyPrice: Long,
        val effectiveWagePercent: Double,
        val effectiveTaxPercent: Double
    )

    /**
     * محاسبه رسمی قیمت خرید و فروش طلا و سکه با [BigDecimal] و سیاست یکپارچه [ROUNDING_MODE].
     * تمامی شاخه‌های فرمولی (سکه بانکی، سکه پارسیان، طلای ۱۸ و ۲۴ عیار، بدون اجرت، آبشده، شمش)
     * دقیقاً منطبق با منطق رسمی بازار طلای ایران و فرمول‌های تاییدشده برنامه حفظ شده‌اند.
     */
    fun calculateGoldPricing(
        goldType: GoldType,
        coinType: CoinType,
        isBuyMode: Boolean,
        pricePerGramOrCoin: BigDecimal,
        effectiveWeight: BigDecimal,
        coinCount: Int,
        carat: Int,
        wagePercent: BigDecimal,
        wageFixed: BigDecimal,
        profitPercent: BigDecimal,
        taxPercent: BigDecimal,
        accessoriesPrice: Long,
        discountAmount: Long
    ): GoldPricingResult {
        val isCoin = goldType == GoldType.COIN
        val isParsian = isCoin && coinType == CoinType.PARSIAN
        val isNoWage = goldType == GoldType.GOLD_NO_WAGE
        val isMelted = goldType == GoldType.GOLD_MELTED
        val isIngot = goldType == GoldType.GOLD_INGOT
        val safeCarat = if (carat > 0) carat else CARAT_STANDARD

        val rawGold: Long
        val wage: Long
        val profit: Long
        val tax: Long
        val baseSell: Long
        val baseBuy: Long

        if (isCoin) {
            if (isParsian) {
                rawGold = rawGoldValueToman(pricePerGramOrCoin, effectiveWeight, safeCarat)
                wage = 0L
                profit = percentOf(rawGold, profitPercent)
                tax = percentOf(profit, taxPercent)
                baseSell = rawGold + wage + profit + tax
                baseBuy = rawGold
            } else {
                val safeCount = coinCount.coerceAtLeast(1)
                rawGold = toToman(pricePerGramOrCoin.multiply(bd(safeCount), MATH_CONTEXT))
                wage = 0L
                profit = percentOf(rawGold, profitPercent)
                tax = percentOf(profit, taxPercent)
                baseSell = rawGold + wage + profit + tax
                val buyDeduction = percentOf(rawGold, profitPercent)
                baseBuy = rawGold - buyDeduction
            }
        } else {
            rawGold = rawGoldValueToman(pricePerGramOrCoin, effectiveWeight, safeCarat)
            val effWagePct = if (isNoWage || isMelted || (isBuyMode && isIngot)) BigDecimal.ZERO else wagePercent
            val effTaxPct = if (isNoWage || isMelted) BigDecimal.ZERO else taxPercent

            wage = when {
                effWagePct > BigDecimal.ZERO -> percentOf(rawGold, effWagePct)
                wageFixed > BigDecimal.ZERO && !isNoWage && !isMelted && !(isBuyMode && isIngot) -> toToman(wageFixed)
                else -> 0L
            }

            profit = percentOf(rawGold + wage, profitPercent)
            tax = percentOf(profit + wage, effTaxPct)
            baseSell = rawGold + wage + profit + tax

            baseBuy = if (isMelted || isIngot) {
                rawGold - percentOf(rawGold, profitPercent)
            } else {
                toToman(bd(rawGold).multiply(BUY_MARKET_KEEP_FACTOR, MATH_CONTEXT))
            }
        }

        val finalSellAdjusted = (baseSell + accessoriesPrice - discountAmount).coerceAtLeast(0L)
        val finalBuyAdjusted = (baseBuy + accessoriesPrice).coerceAtLeast(0L)

        val reportedWagePct = if (isCoin || isNoWage || isMelted || (isBuyMode && isIngot)) 0.0 else roundPercent(wagePercent.toDouble())
        val reportedTaxPct = if (isNoWage || isMelted) 0.0 else roundPercent(taxPercent.toDouble())

        return GoldPricingResult(
            rawGoldValue = rawGold,
            wageAmount = wage,
            profitAmount = profit,
            taxAmount = tax,
            finalSellPrice = finalSellAdjusted,
            finalBuyPrice = finalBuyAdjusted,
            effectiveWagePercent = reportedWagePct,
            effectiveTaxPercent = reportedTaxPct
        )
    }

    /**
     * محاسبه دقیق کسر ۱.۳۳۳۳٪ عرف بازار برای فروش طلای ۱۸ عیار/زیورآلات (مورد استفاده کیف پول).
     */
    fun applyMarketBuyDeduction(rawGoldToman: BigDecimal): Long {
        if (rawGoldToman <= BigDecimal.ZERO) return 0L
        return toToman(rawGoldToman.multiply(BUY_MARKET_KEEP_FACTOR, MATH_CONTEXT))
    }

    fun applyMarketBuyDeduction(rawGoldToman: Long): Long {
        if (rawGoldToman <= 0L) return 0L
        return applyMarketBuyDeduction(bd(rawGoldToman))
    }

    /**
     * محاسبه دقیق کسر درصد سود از ارزش خام (مورد استفاده در فروش سکه/پارسیان/آبشده در کیف پول).
     */
    fun subtractPercent(rawAmount: BigDecimal, percent: Double): Long {
        val pct = bdStrict(percent, "درصد سود")
        if (rawAmount <= BigDecimal.ZERO) return 0L
        if (pct <= BigDecimal.ZERO) return toToman(rawAmount)
        val deduction = rawAmount.multiply(pct, MATH_CONTEXT).divide(HUNDRED, DIVISION_SCALE, ROUNDING_MODE)
        return toToman(rawAmount.subtract(deduction).max(BigDecimal.ZERO))
    }

    fun subtractPercent(rawAmountToman: Long, percent: Double): Long {
        val pct = bdStrict(percent, "درصد سود")
        if (rawAmountToman <= 0L) return 0L
        if (pct <= BigDecimal.ZERO) return rawAmountToman
        return subtractPercent(bd(rawAmountToman), pct.toDouble())
    }
}
