package com.example.data.util

import com.example.data.db.GoldItemEntity
import com.example.data.db.MarketPriceEntity
import com.example.data.model.CoinType
import com.example.data.model.MarketItem
import com.example.data.model.PriceStatus
import com.example.ui.components.PersianFormatters
import com.example.ui.viewmodel.GoldCalculatorViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.coroutineContext

/**
 * وضعیت نهایی ارزش‌گذاری تخمینی موجودی انبار طلا.
 */
enum class InventoryValuationStatus {
    /** داده‌های اولیه قیمت از دیتابیس یا آمار موجودی هنوز آماده نشده‌اند. */
    LOADING,
    /** انبار واقعاً خالی است (۰ قلم موجود فیزیکی)؛ مقدار ۰ معتبر است. */
    EMPTY_INVENTORY,
    /** تمام اقلام موجود فیزیکی با قیمت واقعی و معتبر ارزش‌گذاری شده‌اند. */
    COMPLETE,
    /** بخشی از اقلام قیمت‌گذاری شده و قیمت بخشی دیگر در دسترس نیست. */
    PARTIAL,
    /** انبار غیرخالی است اما برای هیچ قلمی قیمت واقعی/معتبر در دسترس نیست (یا سرریز عددی رخ داده). */
    UNAVAILABLE
}

/**
 * نرخ معتبر و راستی‌آزمایی‌شده یک نماد برای مصرف در ارزش‌گذاری انبار.
 */
data class ResolvedMarketRate(
    val symbolKey: String,
    val priceToman: Long,
    val status: PriceStatus,
    val effectiveTimestampMs: Long,
    val isDerivedFrom18k: Boolean = false
)

/**
 * ایندکس از پیش ساخته‌شده نرخ‌های معتبر بازار برای یک چرخه ارزش‌گذاری (ساخت O(M)، مصرف O(1) برای هر کالا).
 */
data class ResolvedInventoryMarketIndex(
    val rate18k: ResolvedMarketRate?,
    val rate24k: ResolvedMarketRate?,
    val bankCoinRates: Map<CoinType, ResolvedMarketRate>
)

/**
 * خروجی کامل، شفاف و بدون ابهام ارزش‌گذاری موجودی انبار.
 */
data class InventoryValuationResult(
    val status: InventoryValuationStatus,
    val totalValueToman: Long?,
    val pricedItemCount: Int,
    val unpricedItemCount: Int,
    val totalItemCount: Int,
    val pricedUnitCount: Int,
    val unpricedUnitCount: Int,
    val totalUnitCount: Int,
    val usesStalePrice: Boolean,
    val oldestEffectiveTimestampMs: Long?,
    val newestEffectiveTimestampMs: Long?,
    val usedRateTimestampsMs: List<Long> = emptyList(),
    val hasPrecisionOverflow: Boolean = false
) {
    val hasPricedValue: Boolean
        get() = totalValueToman != null &&
            (status == InventoryValuationStatus.COMPLETE ||
                status == InventoryValuationStatus.PARTIAL ||
                status == InventoryValuationStatus.EMPTY_INVENTORY)
}

/**
 * هماهنگ‌کننده ایمن اجرای غیرهم‌زمان ارزش‌گذاری که تضمین می‌کند نتیجه یک محاسبه قدیمی‌تر (Stale)
 * هرگز نتیجه محاسبه جدیدتر را بازنویسی نکند.
 */
class InventoryValuationGenerationGuard {
    private val latestGeneration = AtomicLong(0L)
    private val appliedGeneration = AtomicLong(0L)

    fun nextGeneration(): Long = latestGeneration.incrementAndGet()

    fun currentLatestGeneration(): Long = latestGeneration.get()

    /**
     * تنها در صورتی نتیجه را می‌پذیرد که این نسل همچنان آخرین درخواست ثبت‌شده و جدیدتر از آخرین نتیجه اعمال‌شده باشد.
     */
    fun tryCommit(generation: Long): Boolean {
        while (true) {
            val latest = latestGeneration.get()
            if (generation != latest) return false
            val applied = appliedGeneration.get()
            if (generation <= applied) return false
            if (appliedGeneration.compareAndSet(applied, generation)) {
                return true
            }
        }
    }

    /**
     * اجرای غیرهم‌زمان محاسبه روی dispatcher مشخص‌شده و فراخوانی [onCommit] صرفاً در صورت معتبر بودن نسل.
     */
    suspend fun computeIfLatest(
        dispatcher: CoroutineDispatcher = Dispatchers.Default,
        compute: suspend () -> InventoryValuationResult,
        onCommit: (InventoryValuationResult) -> Unit
    ): Boolean {
        val gen = nextGeneration()
        val result = withContext(dispatcher) {
            coroutineContext.ensureActive()
            compute()
        }
        coroutineContext.ensureActive()
        if (tryCommit(gen)) {
            onCommit(result)
            return true
        }
        return false
    }
}

/**
 * موتور تخصصی و ایمن ارزش‌گذاری تخمینی موجودی انبار زرنگار (INV-02).
 *
 * قواعد قطعی:
 * - تنها منبع حقیقت: قیمت‌های واقعی و معتبر بخش نمادها (`MarketItem` / جدول `market_prices`).
 * - هیچ Fallback غیرواقعی پذیرفته نمی‌شود (بدون `23_100_000L`، بدون قیمت دستی ماشین‌حساب،
 *   بدون `PriceStatus.SAMPLE`، بدون `defaultPrice` نماد یا سکه، بدون `purchasePricePerGram`
 *   و بدون انتساب سکه ناشناخته به سکه امامی).
 * - محاسبه مالی با دقت `BigDecimal` و منطبق با `MoneyMath` (`HALF_UP`) و ایمن در برابر Overflow.
 */
object InventoryValuationUtil {

    /** آستانه حداقل زمان معتبر (۲۰۲۰-۰۱-۰۱ UTC) هماهنگ با GoldCalculatorViewModel.isPriceFresh */
    const val MIN_VALID_TIMESTAMP_MS: Long = 1_577_836_800_000L

    /** حداکثر تلرانس ساعت آینده دستگاه (۵ دقیقه) هماهنگ با GoldCalculatorViewModel.isPriceFresh */
    const val MAX_FUTURE_SKEW_MS: Long = 300_000L

    const val LABEL_ESTIMATED_VALUE = "ارزش تخمینی:"
    const val LABEL_PARTIAL_VALUE = "ارزش اقلام قیمت‌گذاری‌شده:"
    const val MESSAGE_UNAVAILABLE = "قیمت معتبر برای محاسبه ارزش موجودی در دسترس نیست."
    const val MESSAGE_STALE_PREFIX = "محاسبه بر اساس آخرین قیمت ذخیره‌شده"
    const val MESSAGE_LOADING = "در حال محاسبه..."

    private val BIG_LONG_MAX: BigDecimal = BigDecimal.valueOf(Long.MAX_VALUE)

    private val GOLD_18K_KEYS = setOf("gold18", "gold_18k", "geram18")
    private val GOLD_24K_KEYS = setOf("geram24", "gold24", "gold_24k")
    private val EMAMI_KEYS = setOf("coin", "full_coin")
    private val BAHAR_KEYS = setOf("bahar", "bahar_coin")
    private val HALF_COIN_KEYS = setOf("nim", "half_coin")
    private val QUARTER_COIN_KEYS = setOf("rob", "quarter_coin")
    private val GRAM_COIN_KEYS = setOf("geram", "gerami", "gerami_coin", "gram_coin", "coin_gram")

    /**
     * بررسی معتبر بودن timestamp واقعی قیمت (بزرگ‌تر از سال ۲۰۲۰ و نه در آینده غیرمنطقی).
     */
    fun isValidPriceTimestamp(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (timestampMs <= MIN_VALID_TIMESTAMP_MS) return false
        return timestampMs <= nowMs + MAX_FUTURE_SKEW_MS
    }

    /**
     * تبدیل ایمن قیمت Double نماد به تومان صحیح Long بدون پذیرش NaN، Infinity، صفر، منفی یا سرریز Long.
     */
    fun parseValidTomanPrice(price: Double): Long? {
        if (!price.isFinite() || price <= 0.0) return null
        if (price >= Long.MAX_VALUE.toDouble()) return null
        val rounded = try {
            BigDecimal.valueOf(price).setScale(0, MoneyMath.ROUNDING_MODE)
        } catch (_: NumberFormatException) {
            return null
        }
        if (rounded.signum() <= 0 || rounded.compareTo(BIG_LONG_MAX) > 0) return null
        return rounded.toLong()
    }

    /**
     * دلیل پذیرش یا رد یک قیمت دریافتی از سرور (مشترک بین ViewModel، همگام‌ساز ویجت و مدیر هشدار قیمت).
     */
    enum class IncomingQuoteDecisionReason {
        ACCEPTED,
        REJECTED_FAILED_RESPONSE,
        REJECTED_SYMBOL_MISMATCH,
        REJECTED_INVALID_PRICE,
        REJECTED_FUTURE_TIMESTAMP,
        REJECTED_OLDER_THAN_EXISTING,
        REJECTED_MISSING_TIMESTAMP_VS_EXISTING
    }

    data class IncomingMarketQuoteDecision(
        val accepted: Boolean,
        val reason: IncomingQuoteDecisionReason,
        val sanitizedPrice: Double = 0.0,
        val sanitizedChangePercent: Double = 0.0,
        val sanitizedPoints: List<Float> = emptyList(),
        val normalizedSourceTimestamp: Long = 0L
    )

    data class StoredQuoteBaseline(
        val price: Double,
        val sourceTimestamp: Long,
        val fetchTimestamp: Long,
        val fromDb: Boolean
    )

    /**
     * انتخاب معتبرترین و جدیدترین رکورد ذخیره‌شده بین حافظهٔ فعلی (`MarketItem`) و دیتابیس Room (`MarketPriceEntity`).
     * رکوردهای `SAMPLE` یا `UNAVAILABLE` یا با قیمت نامعتبر هرگز به‌عنوان مبنای ذخیره‌شده محسوب نمی‌شوند.
     */
    fun pickFresherStoredBaseline(
        inMemoryItem: MarketItem?,
        dbEntity: MarketPriceEntity?,
        nowMs: Long = System.currentTimeMillis()
    ): StoredQuoteBaseline? {
        val memCandidate = inMemoryItem?.takeIf {
            (it.status == PriceStatus.VALID || it.status == PriceStatus.STALE) &&
                it.price.isFinite() && it.price > 0.0 && it.price < Long.MAX_VALUE.toDouble() &&
                (isValidPriceTimestamp(it.sourceTimestamp, nowMs) || isValidPriceTimestamp(it.fetchTimestamp, nowMs))
        }?.let {
            StoredQuoteBaseline(
                price = it.price,
                sourceTimestamp = if (isValidPriceTimestamp(it.sourceTimestamp, nowMs)) it.sourceTimestamp else 0L,
                fetchTimestamp = if (isValidPriceTimestamp(it.fetchTimestamp, nowMs)) it.fetchTimestamp else 0L,
                fromDb = false
            )
        }

        val dbCandidate = dbEntity?.takeIf {
            it.price.isFinite() && it.price > 0.0 && it.price < Long.MAX_VALUE.toDouble() &&
                (isValidPriceTimestamp(it.sourceTimestamp, nowMs) || isValidPriceTimestamp(it.fetchTimestamp, nowMs))
        }?.let {
            StoredQuoteBaseline(
                price = it.price,
                sourceTimestamp = if (isValidPriceTimestamp(it.sourceTimestamp, nowMs)) it.sourceTimestamp else 0L,
                fetchTimestamp = if (isValidPriceTimestamp(it.fetchTimestamp, nowMs)) it.fetchTimestamp else 0L,
                fromDb = true
            )
        }

        if (memCandidate == null) return dbCandidate
        if (dbCandidate == null) return memCandidate

        val memHasSrc = memCandidate.sourceTimestamp > 0L
        val dbHasSrc = dbCandidate.sourceTimestamp > 0L
        return when {
            memHasSrc && dbHasSrc -> {
                if (dbCandidate.sourceTimestamp > memCandidate.sourceTimestamp) dbCandidate else memCandidate
            }
            dbHasSrc -> dbCandidate
            memHasSrc -> memCandidate
            dbCandidate.fetchTimestamp > memCandidate.fetchTimestamp -> dbCandidate
            else -> memCandidate
        }
    }

    /**
     * اعتبارسنجی یکپارچهٔ قیمت دریافتی از سرور و محافظت در برابر بازنویسی قیمت جدیدتر با قیمت قدیمی‌تر سرور.
     *
     * قواعد سخت‌گیرانه:
     * ۱. پاسخ باید موفق (`isSuccess == true`) و نماد برگشتی (در صورت وجود) با نماد درخواستی هم‌خوان باشد.
     * ۲. قیمت باید عددی متناهی، مثبت و ایمن در برابر سرریز باشد (`isFinite() && > 0.0 && < Long.MAX_VALUE`).
     * ۳. برچسب زمانی منبع در آیندهٔ غیرمنطقی (`> nowMs + MAX_FUTURE_SKEW_MS`) قاطعانه رد می‌شود.
     * ۴. برچسب زمانی منبع نامعتبر یا پیش از ۲۰۲۰ به `0L` نرمال‌سازی می‌شود تا تاریخ جعلی ذخیره نگردد.
     * ۵. اگر قیمت معتبر ذخیره‌شده با `sourceTimestamp` جدیدتر موجود باشد، پاسخ قدیمی‌تر سرور (`incoming < existing`)
     *    و همچنین پاسخ فاقد `sourceTimestamp` معتبر، قاطعانه رد می‌شوند و قیمت جدیدتر حفظ می‌گردد.
     * ۶. سیاست زمان یکسان (`incoming == existing`): پذیرفته می‌شود تا درصد تغییر/نقاط نمودار درون‌روزی یا
     *    `fetchTimestamp` تازه برای همان تیک منبع به‌روزرسانی شوند.
     * ۷. رکورد قبلی با `sourceTimestamp` خراب یا خارج از بازه معتبر (`<= 2020` یا آینده نامعتبر) مانع دریافت
     *    دائمی قیمت صحیح جدید نمی‌شود.
     */
    fun validateIncomingMarketQuote(
        expectedSymbolKey: String,
        responseSymbol: String?,
        isSuccess: Boolean,
        incomingPrice: Double,
        incomingChangePercent: Double,
        incomingPoints: List<Float>,
        incomingSourceTimestamp: Long?,
        existingPrice: Double? = null,
        existingSourceTimestamp: Long? = null,
        existingFetchTimestamp: Long? = null,
        nowMs: Long = System.currentTimeMillis()
    ): IncomingMarketQuoteDecision {
        if (!isSuccess) {
            return IncomingMarketQuoteDecision(
                accepted = false,
                reason = IncomingQuoteDecisionReason.REJECTED_FAILED_RESPONSE
            )
        }
        val cleanExpected = expectedSymbolKey.trim()
        val cleanResponseSym = responseSymbol?.trim().orEmpty()
        if (cleanExpected.isNotEmpty() && cleanResponseSym.isNotEmpty() &&
            !cleanResponseSym.equals(cleanExpected, ignoreCase = true)
        ) {
            return IncomingMarketQuoteDecision(
                accepted = false,
                reason = IncomingQuoteDecisionReason.REJECTED_SYMBOL_MISMATCH
            )
        }
        if (!incomingPrice.isFinite() || incomingPrice <= 0.0 || incomingPrice >= Long.MAX_VALUE.toDouble()) {
            return IncomingMarketQuoteDecision(
                accepted = false,
                reason = IncomingQuoteDecisionReason.REJECTED_INVALID_PRICE
            )
        }

        val rawSourceTs = incomingSourceTimestamp ?: 0L
        if (rawSourceTs > nowMs + MAX_FUTURE_SKEW_MS) {
            return IncomingMarketQuoteDecision(
                accepted = false,
                reason = IncomingQuoteDecisionReason.REJECTED_FUTURE_TIMESTAMP
            )
        }
        val normalizedSourceTs = if (rawSourceTs > MIN_VALID_TIMESTAMP_MS) rawSourceTs else 0L
        val hasValidIncomingSourceTs = normalizedSourceTs > 0L

        val hasExistingValidPrice = existingPrice != null &&
            existingPrice.isFinite() && existingPrice > 0.0 && existingPrice < Long.MAX_VALUE.toDouble()
        val existingSrc = existingSourceTimestamp ?: 0L
        val existingFetch = existingFetchTimestamp ?: 0L
        val hasValidExistingSourceTs = isValidPriceTimestamp(existingSrc, nowMs)
        val hasValidExistingFetchTs = isValidPriceTimestamp(existingFetch, nowMs)

        if (hasExistingValidPrice && (hasValidExistingSourceTs || hasValidExistingFetchTs)) {
            if (hasValidExistingSourceTs) {
                if (!hasValidIncomingSourceTs) {
                    return IncomingMarketQuoteDecision(
                        accepted = false,
                        reason = IncomingQuoteDecisionReason.REJECTED_MISSING_TIMESTAMP_VS_EXISTING
                    )
                }
                if (normalizedSourceTs < existingSrc) {
                    return IncomingMarketQuoteDecision(
                        accepted = false,
                        reason = IncomingQuoteDecisionReason.REJECTED_OLDER_THAN_EXISTING
                    )
                }
            } else if (!hasValidIncomingSourceTs && hasValidExistingFetchTs && nowMs < existingFetch) {
                return IncomingMarketQuoteDecision(
                    accepted = false,
                    reason = IncomingQuoteDecisionReason.REJECTED_OLDER_THAN_EXISTING
                )
            }
        }

        val safeChangePercent = if (incomingChangePercent.isFinite()) incomingChangePercent else 0.0
        val safePoints = incomingPoints.filter { it.isFinite() && it > 0f }

        return IncomingMarketQuoteDecision(
            accepted = true,
            reason = IncomingQuoteDecisionReason.ACCEPTED,
            sanitizedPrice = incomingPrice,
            sanitizedChangePercent = safeChangePercent,
            sanitizedPoints = safePoints,
            normalizedSourceTimestamp = normalizedSourceTs
        )
    }

    /**
     * اعتبارسنجی یک `MarketItem` و تبدیل آن به `ResolvedMarketRate` معتبر.
     * - `SAMPLE` و `UNAVAILABLE` حتی با قیمت مثبت و timestamp، قاطعانه رد می‌شوند.
     * - قیمت `<= 0`، `NaN`، `Infinity` یا سرریز، قاطعانه رد می‌شوند.
     * - اولویت timestamp مؤثر با `sourceTimestamp` معتبر است؛ در نبود آن `fetchTimestamp` معتبر.
     * - اگر هیچ timestamp واقعی معتبری نباشد، نرخ رد می‌شود.
     * - اگر وضعیت ورودی `VALID` باشد اما طبق `GoldCalculatorViewModel.isPriceFresh` منقضی شده باشد،
     *   وضعیت مؤثر آن به `STALE` تنزل داده می‌شود.
     */
    fun resolveValidRate(
        item: MarketItem,
        nowMs: Long = System.currentTimeMillis()
    ): ResolvedMarketRate? {
        if (item.status != PriceStatus.VALID && item.status != PriceStatus.STALE) {
            return null
        }
        val toman = parseValidTomanPrice(item.price) ?: return null

        val hasValidSourceTs = isValidPriceTimestamp(item.sourceTimestamp, nowMs)
        val hasValidFetchTs = isValidPriceTimestamp(item.fetchTimestamp, nowMs)
        val effectiveTs = when {
            hasValidSourceTs -> item.sourceTimestamp
            hasValidFetchTs -> item.fetchTimestamp
            else -> return null
        }

        val effectiveStatus = when (item.status) {
            PriceStatus.VALID -> {
                if (GoldCalculatorViewModel.isPriceFresh(item.sourceTimestamp, nowMs)) {
                    PriceStatus.VALID
                } else {
                    PriceStatus.STALE
                }
            }
            PriceStatus.STALE -> PriceStatus.STALE
            PriceStatus.SAMPLE, PriceStatus.UNAVAILABLE -> return null
        }

        val canonicalKey = item.symbolKey.trim().ifEmpty { item.id.trim() }
        return ResolvedMarketRate(
            symbolKey = canonicalKey,
            priceToman = toman,
            status = effectiveStatus,
            effectiveTimestampMs = effectiveTs,
            isDerivedFrom18k = false
        )
    }

    /**
     * نگاشت مستقیم سطرهای ذخیره‌شده `MarketPriceEntity` (از جدول Room `market_prices`) به `MarketItem`
     * با حفظ timestamp واقعی منبع/دریافت (بدون جایگزینی با زمان بازگردانی از دیتابیس).
     */
    fun marketItemsFromEntities(entities: List<MarketPriceEntity>): List<MarketItem> {
        if (entities.isEmpty()) return emptyList()
        return entities.mapNotNull { entity ->
            val key = entity.symbolKey.trim()
            if (key.isEmpty()) return@mapNotNull null
            if (!entity.price.isFinite() || entity.price <= 0.0) return@mapNotNull null
            val hasRealTs = entity.sourceTimestamp > MIN_VALID_TIMESTAMP_MS ||
                entity.fetchTimestamp > MIN_VALID_TIMESTAMP_MS
            val status = if (hasRealTs) PriceStatus.STALE else PriceStatus.SAMPLE
            MarketItem(
                id = key,
                title = entity.title,
                price = entity.price,
                priceFormatted = entity.priceFormatted,
                changePercent = entity.changePercent,
                sparklinePoints = emptyList(),
                iconType = com.example.data.model.MarketIconType.GOLD_BAR,
                currency = entity.currency,
                symbolKey = key,
                status = status,
                sourceTimestamp = entity.sourceTimestamp,
                fetchTimestamp = entity.fetchTimestamp
            )
        }
    }

    /**
     * ساخت ایندکس O(M) از نرخ‌های معتبر بازار برای تمام نمادهای مورد نیاز انبار.
     * در صورت تعدد کاندیدا برای یک نماد، نرخ `VALID` بر `STALE` و سپس timestamp جدیدتر اولویت دارد.
     */
    fun buildMarketIndex(
        marketItems: List<MarketItem>,
        nowMs: Long = System.currentTimeMillis()
    ): ResolvedInventoryMarketIndex {
        var best18k: ResolvedMarketRate? = null
        var bestDirect24k: ResolvedMarketRate? = null
        val bestCoins = HashMap<CoinType, ResolvedMarketRate>(5)

        for (item in marketItems) {
            val rate = resolveValidRate(item, nowMs) ?: continue
            val idNorm = item.id.trim().lowercase(Locale.ROOT)
            val keyNorm = item.symbolKey.trim().lowercase(Locale.ROOT)

            if (idNorm in GOLD_18K_KEYS || keyNorm in GOLD_18K_KEYS) {
                best18k = pickBetterRate(best18k, rate)
            }
            if (idNorm in GOLD_24K_KEYS || keyNorm in GOLD_24K_KEYS) {
                bestDirect24k = pickBetterRate(bestDirect24k, rate)
            }
            if (idNorm in EMAMI_KEYS || keyNorm in EMAMI_KEYS) {
                bestCoins[CoinType.EMAMI] = pickBetterRate(bestCoins[CoinType.EMAMI], rate)
            }
            if (idNorm in BAHAR_KEYS || keyNorm in BAHAR_KEYS) {
                bestCoins[CoinType.BAHAR_AZADI] = pickBetterRate(bestCoins[CoinType.BAHAR_AZADI], rate)
            }
            if (idNorm in HALF_COIN_KEYS || keyNorm in HALF_COIN_KEYS) {
                bestCoins[CoinType.HALF_COIN] = pickBetterRate(bestCoins[CoinType.HALF_COIN], rate)
            }
            if (idNorm in QUARTER_COIN_KEYS || keyNorm in QUARTER_COIN_KEYS) {
                bestCoins[CoinType.QUARTER_COIN] = pickBetterRate(bestCoins[CoinType.QUARTER_COIN], rate)
            }
            if (idNorm in GRAM_COIN_KEYS || keyNorm in GRAM_COIN_KEYS || item.title.contains("گرمی")) {
                bestCoins[CoinType.GRAM_COIN] = pickBetterRate(bestCoins[CoinType.GRAM_COIN], rate)
            }
        }

        val effective24k: ResolvedMarketRate? = bestDirect24k ?: best18k?.let { r18 ->
            val derived24kBd = MoneyMath.bd(r18.priceToman)
                .multiply(MoneyMath.CARAT_999_BD)
                .divide(MoneyMath.CARAT_750_BD, MoneyMath.DIVISION_SCALE, MoneyMath.ROUNDING_MODE)
                .setScale(0, MoneyMath.ROUNDING_MODE)
            if (derived24kBd.signum() > 0 && derived24kBd.compareTo(BIG_LONG_MAX) <= 0) {
                ResolvedMarketRate(
                    symbolKey = r18.symbolKey,
                    priceToman = derived24kBd.toLong(),
                    status = r18.status,
                    effectiveTimestampMs = r18.effectiveTimestampMs,
                    isDerivedFrom18k = true
                )
            } else {
                null
            }
        }

        return ResolvedInventoryMarketIndex(
            rate18k = best18k,
            rate24k = effective24k,
            bankCoinRates = bestCoins
        )
    }

    private fun pickBetterRate(
        current: ResolvedMarketRate?,
        candidate: ResolvedMarketRate
    ): ResolvedMarketRate {
        if (current == null) return candidate
        // اولویت با VALID نسبت به STALE
        if (candidate.status == PriceStatus.VALID && current.status != PriceStatus.VALID) {
            return candidate
        }
        if (current.status == PriceStatus.VALID && candidate.status != PriceStatus.VALID) {
            return current
        }
        // در وضعیت برابر، نرخ با timestamp مؤثر جدیدتر انتخاب می‌شود
        return if (candidate.effectiveTimestampMs > current.effectiveTimestampMs) {
            candidate
        } else {
            current
        }
    }

    /**
     * تشخیص دقیق نوع سکه بانکی بدون Fallback به امامی و بدون اشتباه گرفتن با پارسیان.
     */
    fun resolveBankCoinType(item: GoldItemEntity): CoinType? {
        if (!InventoryStockChecker.isStandardBankCoin(item)) return null
        return resolveBankCoinTypeUnchecked(item)
    }

    private fun resolveBankCoinTypeUnchecked(item: GoldItemEntity): CoinType? {
        val resolved = CoinType.resolve(
            goldTypeKey = item.goldType,
            title = item.title,
            carat = 0
        )
        return resolved?.takeIf { it != CoinType.PARSIAN }
    }

    private fun resolveFastUnitCount(item: GoldItemEntity): Int {
        return if (item.status != GoldItemEntity.STATUS_SOLD && item.serialBarcodes.isEmpty()) {
            item.quantity.coerceAtLeast(0)
        } else {
            InventoryStockChecker.resolveInventoryUnitCount(item)
        }
    }

    /**
     * محاسبه دقیق و تک‌گذری ارزش تخمینی موجودی انبار.
     *
     * @param physicallyPresentItems لیست اقلام موجود فیزیکی (تولیدشده توسط InventoryListProcessor / InventoryStockChecker)
     * @param marketItems لیست نمادهای بازار از State/Room
     * @param isMarketPricesLoaded آیا بارگذاری اولیه قیمت‌های کش‌شده از Room به پایان رسیده است
     * @param isInventoryStatsReady آیا آمار موجودی فیزیکی آماده است
     * @param nowMs زمان فعلی سیستم برای ارزیابی تازگی نرخ‌ها (تزریق‌پذیر برای تست قطعی)
     */
    data class ItemMarketValuationResult(
        val valueToman: Long?,
        val rate: ResolvedMarketRate?,
        val hasOverflow: Boolean = false
    )

    /**
     * ارزش‌گذاری بازار یک پارت واحد با استفاده از ایندکس از پیش ساخته‌شده نرخ‌های معتبر بازار.
     * منبع حقیقت مشترک بین ارزش‌گذاری کل انبار (INV-02) و گزارش سرمایه راکد (INV-03C).
     */
    fun valueSingleItem(
        item: GoldItemEntity,
        index: ResolvedInventoryMarketIndex,
        caratRateCache: MutableMap<Int, BigDecimal> = HashMap(8)
    ): ItemMarketValuationResult {
        val unitCount = resolveFastUnitCount(item)
        if (InventoryStockChecker.isStandardBankCoin(item)) {
            val coinType = resolveBankCoinTypeUnchecked(item)
            val coinRate = coinType?.let { index.bankCoinRates[it] }
            if (coinRate != null && unitCount > 0) {
                val itemValueBd = BigDecimal.valueOf(coinRate.priceToman)
                    .multiply(BigDecimal.valueOf(unitCount.toLong()))
                if (itemValueBd.compareTo(BIG_LONG_MAX) > 0) {
                    return ItemMarketValuationResult(null, coinRate, hasOverflow = true)
                }
                return ItemMarketValuationResult(itemValueBd.toLong(), coinRate)
            }
            return ItemMarketValuationResult(null, null)
        }

        val itemNetWeight = if (item.netWeight > 0.0) {
            item.netWeight
        } else {
            (item.weight - item.stoneWeight).coerceAtLeast(0.0)
        }
        if (!itemNetWeight.isFinite() || itemNetWeight <= 0.0) {
            return ItemMarketValuationResult(null, null)
        }

        val effectiveCarat = if (item.carat > 0) {
            item.carat
        } else {
            when {
                item.goldType.equals("GOLD_24K", ignoreCase = true) ||
                    item.goldType.equals("GOLD_INGOT", ignoreCase = true) ||
                    item.goldType.contains("۲۴") ||
                    item.goldType.contains("شمش") ||
                    item.title.contains("۲۴") ||
                    item.title.contains("شمش") -> 999
                else -> 750
            }
        }
        val baseRate = (if (effectiveCarat >= 990) index.rate24k else index.rate18k)
            ?: return ItemMarketValuationResult(null, null)

        val ratePerGramBd = caratRateCache.getOrPut(effectiveCarat) {
            if (effectiveCarat >= 990) {
                MoneyMath.bd(baseRate.priceToman)
                    .multiply(MoneyMath.bd(effectiveCarat))
                    .divide(
                        MoneyMath.CARAT_999_BD,
                        MoneyMath.DIVISION_SCALE,
                        MoneyMath.ROUNDING_MODE
                    )
            } else {
                MoneyMath.bd(baseRate.priceToman)
                    .multiply(MoneyMath.bd(effectiveCarat))
                    .divide(
                        MoneyMath.CARAT_750_BD,
                        MoneyMath.DIVISION_SCALE,
                        MoneyMath.ROUNDING_MODE
                    )
            }
        }

        val weightBd = try {
            MoneyMath.bdStrict(itemNetWeight, "وزن خالص کالا")
        } catch (_: IllegalArgumentException) {
            return ItemMarketValuationResult(null, null)
        }

        val itemValueBd = weightBd
            .multiply(ratePerGramBd)
            .setScale(0, MoneyMath.ROUNDING_MODE)
        if (itemValueBd.compareTo(BIG_LONG_MAX) > 0) {
            return ItemMarketValuationResult(null, baseRate, hasOverflow = true)
        }
        return ItemMarketValuationResult(itemValueBd.toLong(), baseRate)
    }

    fun calculateValuation(
        physicallyPresentItems: List<GoldItemEntity>,
        marketItems: List<MarketItem>,
        isMarketPricesLoaded: Boolean = true,
        isInventoryStatsReady: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): InventoryValuationResult {
        if (!isMarketPricesLoaded || !isInventoryStatsReady) {
            return InventoryValuationResult(
                status = InventoryValuationStatus.LOADING,
                totalValueToman = null,
                pricedItemCount = 0,
                unpricedItemCount = 0,
                totalItemCount = physicallyPresentItems.size,
                pricedUnitCount = 0,
                unpricedUnitCount = 0,
                totalUnitCount = 0,
                usesStalePrice = false,
                oldestEffectiveTimestampMs = null,
                newestEffectiveTimestampMs = null
            )
        }

        if (physicallyPresentItems.isEmpty()) {
            return InventoryValuationResult(
                status = InventoryValuationStatus.EMPTY_INVENTORY,
                totalValueToman = 0L,
                pricedItemCount = 0,
                unpricedItemCount = 0,
                totalItemCount = 0,
                pricedUnitCount = 0,
                unpricedUnitCount = 0,
                totalUnitCount = 0,
                usesStalePrice = false,
                oldestEffectiveTimestampMs = null,
                newestEffectiveTimestampMs = null
            )
        }

        val index = buildMarketIndex(marketItems = marketItems, nowMs = nowMs)
        val caratRateCache = HashMap<Int, BigDecimal>(8)

        var totalValueBd = BigDecimal.ZERO
        var pricedItemCount = 0
        var unpricedItemCount = 0
        var pricedUnitCount = 0
        var unpricedUnitCount = 0
        var usesStalePrice = false
        var oldestTs: Long? = null
        var newestTs: Long? = null
        val usedTimestampsSet = HashSet<Long>(8)
        var lastRecordedRate: ResolvedMarketRate? = null

        fun recordUsedRate(rate: ResolvedMarketRate) {
            if (rate === lastRecordedRate) return
            lastRecordedRate = rate
            if (rate.status != PriceStatus.VALID) {
                usesStalePrice = true
            }
            val ts = rate.effectiveTimestampMs
            if (ts > MIN_VALID_TIMESTAMP_MS) {
                usedTimestampsSet.add(ts)
                val curOld = oldestTs
                if (curOld == null || ts < curOld) oldestTs = ts
                val curNew = newestTs
                if (curNew == null || ts > curNew) newestTs = ts
            }
        }

        for (item in physicallyPresentItems) {
            val unitCount = resolveFastUnitCount(item)
            val single = valueSingleItem(item, index, caratRateCache)
            if (single.hasOverflow) {
                if (single.rate != null) recordUsedRate(single.rate)
                return InventoryValuationResult(
                    status = InventoryValuationStatus.UNAVAILABLE,
                    totalValueToman = null,
                    pricedItemCount = pricedItemCount,
                    unpricedItemCount = unpricedItemCount + 1,
                    totalItemCount = physicallyPresentItems.size,
                    pricedUnitCount = pricedUnitCount,
                    unpricedUnitCount = unpricedUnitCount + unitCount,
                    totalUnitCount = pricedUnitCount + unpricedUnitCount + unitCount,
                    usesStalePrice = usesStalePrice,
                    oldestEffectiveTimestampMs = oldestTs,
                    newestEffectiveTimestampMs = newestTs,
                    usedRateTimestampsMs = usedTimestampsSet.sorted(),
                    hasPrecisionOverflow = true
                )
            }
            val itemValue = single.valueToman
            val usedRate = single.rate
            if (itemValue != null && usedRate != null) {
                totalValueBd = totalValueBd.add(BigDecimal.valueOf(itemValue))
                pricedItemCount++
                pricedUnitCount += unitCount
                recordUsedRate(usedRate)
            } else {
                unpricedItemCount++
                unpricedUnitCount += unitCount
            }
        }

        val totalItemCount = physicallyPresentItems.size
        val totalUnitCount = pricedUnitCount + unpricedUnitCount

        if (totalValueBd.compareTo(BIG_LONG_MAX) > 0) {
            return InventoryValuationResult(
                status = InventoryValuationStatus.UNAVAILABLE,
                totalValueToman = null,
                pricedItemCount = pricedItemCount,
                unpricedItemCount = unpricedItemCount,
                totalItemCount = totalItemCount,
                pricedUnitCount = pricedUnitCount,
                unpricedUnitCount = unpricedUnitCount,
                totalUnitCount = totalUnitCount,
                usesStalePrice = usesStalePrice,
                oldestEffectiveTimestampMs = oldestTs,
                newestEffectiveTimestampMs = newestTs,
                usedRateTimestampsMs = usedTimestampsSet.sorted(),
                hasPrecisionOverflow = true
            )
        }

        val sortedTimestamps = usedTimestampsSet.sorted()

        return when {
            pricedItemCount == 0 -> InventoryValuationResult(
                status = InventoryValuationStatus.UNAVAILABLE,
                totalValueToman = null,
                pricedItemCount = 0,
                unpricedItemCount = unpricedItemCount,
                totalItemCount = totalItemCount,
                pricedUnitCount = 0,
                unpricedUnitCount = unpricedUnitCount,
                totalUnitCount = totalUnitCount,
                usesStalePrice = false,
                oldestEffectiveTimestampMs = null,
                newestEffectiveTimestampMs = null,
                usedRateTimestampsMs = emptyList()
            )
            unpricedItemCount > 0 -> InventoryValuationResult(
                status = InventoryValuationStatus.PARTIAL,
                totalValueToman = totalValueBd.toLong(),
                pricedItemCount = pricedItemCount,
                unpricedItemCount = unpricedItemCount,
                totalItemCount = totalItemCount,
                pricedUnitCount = pricedUnitCount,
                unpricedUnitCount = unpricedUnitCount,
                totalUnitCount = totalUnitCount,
                usesStalePrice = usesStalePrice,
                oldestEffectiveTimestampMs = oldestTs,
                newestEffectiveTimestampMs = newestTs,
                usedRateTimestampsMs = sortedTimestamps
            )
            else -> InventoryValuationResult(
                status = InventoryValuationStatus.COMPLETE,
                totalValueToman = totalValueBd.toLong(),
                pricedItemCount = pricedItemCount,
                unpricedItemCount = 0,
                totalItemCount = totalItemCount,
                pricedUnitCount = pricedUnitCount,
                unpricedUnitCount = 0,
                totalUnitCount = totalUnitCount,
                usesStalePrice = usesStalePrice,
                oldestEffectiveTimestampMs = oldestTs,
                newestEffectiveTimestampMs = newestTs,
                usedRateTimestampsMs = sortedTimestamps
            )
        }
    }

    /**
     * اجرای غیرهم‌زمان محاسبه ارزش موجودی خارج از Main Thread (روی Dispatchers.Default).
     */
    suspend fun calculateValuationAsync(
        physicallyPresentItems: List<GoldItemEntity>,
        marketItems: List<MarketItem>,
        isMarketPricesLoaded: Boolean = true,
        isInventoryStatsReady: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
        dispatcher: CoroutineDispatcher = Dispatchers.Default
    ): InventoryValuationResult = withContext(dispatcher) {
        coroutineContext.ensureActive()
        calculateValuation(
            physicallyPresentItems = physicallyPresentItems,
            marketItems = marketItems,
            isMarketPricesLoaded = isMarketPricesLoaded,
            isInventoryStatsReady = isInventoryStatsReady,
            nowMs = nowMs
        )
    }

    /**
     * قالب‌بندی تاریخ و ساعت واقعی نرخ‌های مصرف‌شده (شمسی و اعداد فارسی).
     * در صورت وجود چند نماد با زمان‌های متفاوت، قدیمی‌ترین زمان یا بازه (قدیمی‌ترین تا جدیدترین) نمایش داده می‌شود
     * تا هرگز فقط زمان جدیدتر نشان داده نشود.
     */
    fun formatValuationTimestampLabel(
        result: InventoryValuationResult,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val oldest = result.oldestEffectiveTimestampMs ?: return ""
        val newest = result.newestEffectiveTimestampMs ?: oldest

        val (oldDate, oldTime) = formatShamsiDateAndTimeParts(oldest, timeZone)
        val (newDate, newTime) = formatShamsiDateAndTimeParts(newest, timeZone)

        val formatted = when {
            oldDate == newDate && oldTime == newTime -> "$oldDate - $oldTime"
            oldDate == newDate -> "$oldDate ($oldTime تا $newTime)"
            else -> "$oldDate $oldTime تا $newDate $newTime"
        }
        return PersianFormatters.toPersianDigits(formatted)
    }

    private fun formatShamsiDateAndTimeParts(timestampMs: Long, timeZone: TimeZone): Pair<String, String> {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = timestampMs }
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)
        val jalali = PersianFormatters.gregorianToJalali(gy, gm, gd)
        val dateStr = PersianFormatters.formatShamsiDate(jalali, "/")
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val timeStr = String.format(Locale.US, "%02d:%02d", hour, minute)
        return dateStr to timeStr
    }

    /**
     * متن شفاف هشدار ارزش‌گذاری ناقص، سازگار با شمارش اقلام/پارت‌ها و تعداد واحد/قطعه در پروژه.
     */
    fun formatPartialValuationWarning(result: InventoryValuationResult): String {
        if (result.status != InventoryValuationStatus.PARTIAL) return ""
        val unpricedItemsFa = PersianFormatters.toPersianDigits(result.unpricedItemCount.toString())
        val totalItemsFa = PersianFormatters.toPersianDigits(result.totalItemCount.toString())
        return if (result.totalUnitCount == result.totalItemCount) {
            "ارزش‌گذاری ناقص است. قیمت $unpricedItemsFa قلم از $totalItemsFa قلم موجودی در دسترس نیست."
        } else {
            val unpricedUnitsFa = PersianFormatters.toPersianDigits(result.unpricedUnitCount.toString())
            val totalUnitsFa = PersianFormatters.toPersianDigits(result.totalUnitCount.toString())
            "ارزش‌گذاری ناقص است. قیمت $unpricedItemsFa قلم ($unpricedUnitsFa عدد) از $totalItemsFa قلم ($totalUnitsFa عدد) موجودی در دسترس نیست."
        }
    }

    /**
     * متن شفاف توضیح قیمت ذخیره‌شده (آفلاین/قدیمی) همراه با تاریخ و ساعت واقعی.
     */
    fun formatStaleNotice(
        result: InventoryValuationResult,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (!result.usesStalePrice || !result.hasPricedValue) return ""
        val tsLabel = formatValuationTimestampLabel(result, timeZone)
        return if (tsLabel.isNotBlank()) {
            "$MESSAGE_STALE_PREFIX ($tsLabel)"
        } else {
            MESSAGE_STALE_PREFIX
        }
    }
}
