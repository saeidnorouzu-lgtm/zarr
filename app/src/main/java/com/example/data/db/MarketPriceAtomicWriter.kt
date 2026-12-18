package com.example.data.db

import androidx.annotation.VisibleForTesting
import androidx.room.withTransaction
import com.example.data.util.InventoryValuationUtil
import com.example.data.util.InventoryValuationUtil.IncomingMarketQuoteDecision
import com.example.data.util.InventoryValuationUtil.IncomingQuoteDecisionReason
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * درخواست اتمیک اعتبارسنجی نهایی و ذخیره یک قیمت دریافتی از سرور در جدول `market_prices`.
 *
 * درخواست شبکه باید همیشه خارج از تراکنش دیتابیس انجام شود و سپس این مدل به
 * [MarketPriceAtomicWriter] تحویل داده شود.
 */
data class IncomingMarketQuoteRequest(
    val expectedSymbolKey: String,
    val responseSymbol: String?,
    val isSuccess: Boolean,
    val incomingPrice: Double,
    val incomingChangePercent: Double,
    val incomingPoints: List<Float>,
    val incomingSourceTimestamp: Long?,
    val fetchTimestamp: Long,
    val fallbackTitle: String,
    val fallbackCurrency: String = "تومان"
)

/**
 * نتیجه قطعی و اتمیک اعتبارسنجی نهایی و ذخیره یک نماد در `market_prices`.
 *
 * - اگر [wasWritten] برابر `true` باشد، [persistedEntity] همان رکورد تازه‌ذخیره‌شده است.
 * - اگر [wasWritten] برابر `false` باشد، درخواست دریافتی رد شده و [persistedEntity]
 *   آخرین رکورد واقعی و زنده موجود در دیتابیس (در صورت وجود) است تا تمام مصرف‌کنندگان
 *   (ViewModel، ارزش‌گذاری، ویجت، هشدار قیمت و نمودار) فقط از رکورد معتبر نهایی استفاده کنند.
 */
data class AtomicQuoteWriteResult(
    val symbolKey: String,
    val decision: IncomingMarketQuoteDecision,
    val wasWritten: Boolean,
    val persistedEntity: MarketPriceEntity?
)

/**
 * تنها مسیر مشترک و اتمیک برای اعتبارسنجی نهایی و نوشتن قیمت نمادها در جدول `market_prices` (INV-02).
 *
 * ویژگی‌ها:
 * - شبکه کاملاً خارج از تراکنش دیتابیس اجرا می‌شود (بدون نگه داشتن قفل SQLite یا `financialMutex`).
 * - آخرین وضعیت زنده جدول داخل `db.withTransaction` بازخوانی و مبنای اعتبارسنجی قرار می‌گیرد.
 * - مقایسه و نوشتن به‌صورت اتمیک انجام می‌شوند تا سناریوی رقابت App / Widget / PriceAlertManager
 *   نتواند قیمت جدیدتر را با پاسخ قدیمی‌تر بازنویسی کند.
 * - در نوشتن گروهی ([upsertQuotesAtomically]) فقط یک `getAllPrices()` و یک `insertOrUpdatePrices()`
 *   داخل تراکنش اجرا می‌شود (بدون N+1 کوئری) و اعتبارسنجی هر نماد کاملاً مستقل است.
 *
 * سیاست هم‌زمان بودن Timestamp (`incomingSourceTimestamp == existingSourceTimestamp`):
 * - قیمت جدیدتر (`>`) پذیرفته می‌شود.
 * - قیمت قدیمی‌تر (`<`) قاطعانه رد می‌شود (حتی با `fetchTimestamp` جدیدتر).
 * - قیمت دارای زمان یکسان (`==`) پذیرفته می‌شود تا درصد تغییر/نقاط نمودار درون‌روزی یا
 *   زمان دریافت (`fetchTimestamp`) تازه با همان تیک منبع به‌روزرسانی شوند.
 * - قیمت فاقد زمان معتبر در برابر رکورد دارای زمان معتبر جدیدتر رد می‌شود.
 */
object MarketPriceAtomicWriter {

    const val BATCH_TEST_HOOK_KEY = "__BATCH__"

    @Volatile
    @VisibleForTesting
    internal var onBeforeAtomicWriteForTest: (suspend (symbolKey: String) -> Unit)? = null

    suspend fun upsertQuoteAtomically(
        db: AppDatabase,
        request: IncomingMarketQuoteRequest
    ): AtomicQuoteWriteResult {
        val symbolKey = request.expectedSymbolKey.trim()
        if (symbolKey.isEmpty()) {
            return AtomicQuoteWriteResult(
                symbolKey = "",
                decision = IncomingMarketQuoteDecision(
                    accepted = false,
                    reason = IncomingQuoteDecisionReason.REJECTED_SYMBOL_MISMATCH
                ),
                wasWritten = false,
                persistedEntity = null
            )
        }

        // قلاب تست خارج از تراکنش اجرا می‌شود تا تست‌های هم‌زمانی CountDownLatch دچار Deadlock نشوند.
        onBeforeAtomicWriteForTest?.invoke(symbolKey)
        currentCoroutineContext().ensureActive()

        return db.withTransaction {
            val existing = db.marketPriceDao().getPriceBySymbol(symbolKey)
            val (decision, entityToWrite) = evaluateAndBuildEntity(
                symbolKey = symbolKey,
                request = request,
                existing = existing
            )
            if (decision.accepted && entityToWrite != null) {
                db.marketPriceDao().insertOrUpdatePrice(entityToWrite)
                AtomicQuoteWriteResult(
                    symbolKey = symbolKey,
                    decision = decision,
                    wasWritten = true,
                    persistedEntity = entityToWrite
                )
            } else {
                AtomicQuoteWriteResult(
                    symbolKey = symbolKey,
                    decision = decision,
                    wasWritten = false,
                    persistedEntity = existing
                )
            }
        }
    }

    suspend fun upsertQuotesAtomically(
        db: AppDatabase,
        requests: List<IncomingMarketQuoteRequest>
    ): List<AtomicQuoteWriteResult> {
        if (requests.isEmpty()) return emptyList()

        // قلاب تست خارج از تراکنش اجرا می‌شود تا تست‌های هم‌زمانی CountDownLatch دچار Deadlock نشوند.
        onBeforeAtomicWriteForTest?.invoke(BATCH_TEST_HOOK_KEY)
        currentCoroutineContext().ensureActive()

        return db.withTransaction {
            // تنها یک کوئری خواندن برای کل دسته (بدون N+1)
            val liveMap = db.marketPriceDao().getAllPrices()
                .associateBy { it.symbolKey }
                .toMutableMap()
            val pendingWrites = LinkedHashMap<String, MarketPriceEntity>(requests.size)

            val rawOutcomes = requests.map { request ->
                val symbolKey = request.expectedSymbolKey.trim()
                if (symbolKey.isEmpty()) {
                    return@map Triple(
                        symbolKey,
                        IncomingMarketQuoteDecision(
                            accepted = false,
                            reason = IncomingQuoteDecisionReason.REJECTED_SYMBOL_MISMATCH
                        ),
                        false
                    )
                }
                val existing = liveMap[symbolKey]
                val (decision, entityToWrite) = evaluateAndBuildEntity(
                    symbolKey = symbolKey,
                    request = request,
                    existing = existing
                )
                if (decision.accepted && entityToWrite != null) {
                    liveMap[symbolKey] = entityToWrite
                    pendingWrites[symbolKey] = entityToWrite
                    Triple(symbolKey, decision, true)
                } else {
                    Triple(symbolKey, decision, false)
                }
            }

            // تنها یک کوئری نوشتن دسته‌ای برای تمام نمادهای پذیرفته‌شده
            if (pendingWrites.isNotEmpty()) {
                db.marketPriceDao().insertOrUpdatePrices(pendingWrites.values.toList())
            }

            rawOutcomes.map { (symbolKey, decision, wasWritten) ->
                val authoritative = if (symbolKey.isEmpty()) null else liveMap[symbolKey]
                AtomicQuoteWriteResult(
                    symbolKey = symbolKey,
                    decision = decision,
                    wasWritten = wasWritten,
                    persistedEntity = authoritative
                )
            }
        }
    }

    private fun evaluateAndBuildEntity(
        symbolKey: String,
        request: IncomingMarketQuoteRequest,
        existing: MarketPriceEntity?
    ): Pair<IncomingMarketQuoteDecision, MarketPriceEntity?> {
        val decision = InventoryValuationUtil.validateIncomingMarketQuote(
            expectedSymbolKey = symbolKey,
            responseSymbol = request.responseSymbol,
            isSuccess = request.isSuccess,
            incomingPrice = request.incomingPrice,
            incomingChangePercent = request.incomingChangePercent,
            incomingPoints = request.incomingPoints,
            incomingSourceTimestamp = request.incomingSourceTimestamp,
            existingPrice = existing?.price,
            existingSourceTimestamp = existing?.sourceTimestamp,
            existingFetchTimestamp = existing?.fetchTimestamp,
            nowMs = request.fetchTimestamp
        )

        if (!decision.accepted) {
            return decision to null
        }

        val srcTs = decision.normalizedSourceTimestamp
        val resolvedTitle = request.fallbackTitle.trim()
            .ifBlank { existing?.title?.trim().orEmpty() }
            .ifBlank { symbolKey }
        val resolvedCurrency = request.fallbackCurrency.trim()
            .ifBlank { existing?.currency?.trim().orEmpty() }
            .ifBlank { "تومان" }
        val resolvedSparkline = if (decision.sanitizedPoints.isNotEmpty()) {
            decision.sanitizedPoints.joinToString(",")
        } else if (existing != null && existing.sourceTimestamp == srcTs) {
            existing.sparklinePoints
        } else {
            ""
        }

        val entity = MarketPriceEntity(
            symbolKey = symbolKey,
            title = resolvedTitle,
            price = decision.sanitizedPrice,
            priceFormatted = PersianFormatters.formatCurrency(decision.sanitizedPrice),
            changePercent = decision.sanitizedChangePercent,
            sparklinePoints = resolvedSparkline,
            currency = resolvedCurrency,
            lastUpdatedTimestamp = srcTs,
            sourceTimestamp = srcTs,
            fetchTimestamp = request.fetchTimestamp
        )
        return decision to entity
    }
}
