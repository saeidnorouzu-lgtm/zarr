package com.example.data.db

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.example.data.model.InvoiceGoldItem
import com.example.data.util.MoneyMath
import com.example.ui.viewmodel.DailyStoreSummaryLoadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicInteger

data class DailySummaryTimeWindow(
    val startOfTodayMs: Long,
    val startOfTomorrowMs: Long,
    val endOfNext7DaysExclusiveMs: Long
)

/**
 * مخزن بسیار سبک و هدفمند خلاصه روزانه فروشگاه برای نوار مدیریتی حالت Landscape.
 *
 * قراردادهای معماری و عملکردی:
 * - تنها از کوئری‌های تجمیعی و ایندکس‌شده Room (Schema 35 بدون هیچ تغییر ساختار) استفاده می‌کند.
 * - هیچ لیست کامل فاکتور، کالا یا چک در حافظه بارگذاری نمی‌شود.
 * - سود و زیان روزانه دقیقاً منطبق بر فرمول رسمی ترازنامه (`calculateGoldBalance`) محاسبه می‌شود:
 *   (سود فروشنده + اجرت ساخت + متعلقات - تخفیف‌ها) + (سود/زیان بوته‌های ذوب تکمیل‌شده امروز - هزینه‌های آبشده دستی امروز)
 * - هیچ Polling، Timer دائمی، WorkManager یا AlarmManager ایجاد نمی‌شود؛ تغییر روز از طریق تعلیق یک‌باره تا نیمه‌شب،
 *   شنونده سبک رویداد تغییر تاریخ سیستم (در طول چرخه حیات Collector) و بازگشت به صفحه (ON_START) مدیریت می‌شود.
 */
object DailyStoreSummaryRepository {

    const val UPCOMING_CHEQUES_DAYS_AHEAD = 7

    private val WATCHED_TABLES = arrayOf(
        "sales_invoices",
        "melt_batches",
        "inventory",
        "cheques"
    )

    /** شمارنده سبک فراخوانی‌های واقعی محاسبه و کوئری‌های SQL برای پایش عملکرد و تست‌های خودکار */
    internal val refreshInvocationCounter = AtomicInteger(0)
    internal val sqlQueryExecutionCounter = AtomicInteger(0)
    internal val activeCollectorCounter = AtomicInteger(0)

    internal fun resetDiagnosticCounters() {
        refreshInvocationCounter.set(0)
        sqlQueryExecutionCounter.set(0)
    }

    /**
     * محاسبه دقیق پنجره زمانی امروز (از ۰۰:۰۰:۰۰.۰۰۰ بامداد امروز تا ۰۰:۰۰:۰۰.۰۰۰ بامداد فردا)
     * و بازه چک‌های سررسید امروز تا ۷ روز آینده (شامل روز ۰ تا روز ۷ تقویمی) با رعایت منطقه زمانی و DST.
     */
    fun computeTimeWindow(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DailySummaryTimeWindow {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val startOfTomorrow = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, UPCOMING_CHEQUES_DAYS_AHEAD)
        val endOfNext7DaysExclusive = cal.timeInMillis
        return DailySummaryTimeWindow(
            startOfTodayMs = startOfToday,
            startOfTomorrowMs = startOfTomorrow,
            endOfNext7DaysExclusiveMs = endOfNext7DaysExclusive
        )
    }

    fun computeMillisUntilNextMidnight(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val window = computeTimeWindow(nowMs = nowMs, timeZone = timeZone)
        return (window.startOfTomorrowMs - nowMs).coerceAtLeast(1L)
    }

    /**
     * محاسبه مستقیم و خارج از Main Thread خلاصه روزانه با استفاده از ۴ کوئری سبک SQL
     * (و در صورت وجود مرجوعی جزئی قدیمیِ ثبت‌شده روی همان فاکتور، ۱ کوئری هدفمند چهارستونی).
     */
    suspend fun loadDailySummarySnapshot(
        db: AppDatabase,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DailyStoreSummaryLoadState.Ready = withContext(Dispatchers.IO) {
        refreshInvocationCounter.incrementAndGet()
        val window = computeTimeWindow(nowMs = nowMs, timeZone = timeZone)

        val salesDao = db.salesInvoiceDao()
        val meltDao = db.meltBatchDao()
        val inventoryDao = db.inventoryDao()
        val chequeDao = db.chequeDao()

        // کوئری ۱: تجمیع فروش فعال، خرید فعال، اجزای سود و زیان و شمارش مرجوعی‌های جزئی قدیمی امروز (Index Range Scan روی timestamp)
        sqlQueryExecutionCounter.incrementAndGet()
        val invoiceAgg = salesDao.getDailySummaryInvoiceAggregates(
            startOfTodayMs = window.startOfTodayMs,
            startOfTomorrowMs = window.startOfTomorrowMs
        )

        var sellRevenue = invoiceAgg.activeSellRevenue
        var sellWeightBd = MoneyMath.bd(invoiceAgg.activeSellNetWeight)
        var sellProfit = invoiceAgg.activeSellProfit
        var sellWage = invoiceAgg.activeSellWage
        var sellAccessories = invoiceAgg.activeSellAccessories
        var sellDiscount = invoiceAgg.activeSellDiscount

        // کوئری ۲ (شرطی - فقط در صورت وجود مرجوعی جزئی قدیمی بدون فاکتور جایگزین در امروز؛ در شرایط عادی ۰ بار اجرا می‌شود)
        if (invoiceAgg.legacyPartialReturnCount > 0) {
            sqlQueryExecutionCounter.incrementAndGet()
            val partialRows = salesDao.getDailyLegacyPartialReturnRows(
                startOfTodayMs = window.startOfTodayMs,
                startOfTomorrowMs = window.startOfTomorrowMs
            )
            for (row in partialRows) {
                val parsedRaw = if (row.itemsJson.isNotBlank()) {
                    InvoiceGoldItem.listFromJson(row.itemsJson)
                } else {
                    emptyList()
                }
                val returnedItems = if (row.returnedItemsJson.isNotBlank()) {
                    InvoiceGoldItem.listFromJson(row.returnedItemsJson)
                } else {
                    emptyList()
                }

                if (parsedRaw.isEmpty() || returnedItems.isEmpty()) {
                    // مطابق دقیق منطق calculateGoldBalance و SalesDetailedReportSummary:
                    // اگر فاکتور باطل نشده ولی returnedItemsJson نامعتبر/خالی بوده، همچنان فعال محسوب می‌شود.
                    if (!row.isVoided) {
                        sellRevenue += row.finalPrice
                        sellWeightBd = sellWeightBd.add(MoneyMath.bd(row.netGoldWeight))
                        sellProfit += row.profitAmount
                        sellWage += row.wageAmount
                        sellAccessories += row.accessoriesPrice
                        sellDiscount += row.discountAmount
                    }
                    continue
                }

                val parsedItems = parsedRaw.mapIndexed { idx, itm ->
                    val uniqueId = if (itm.id.isNotBlank() && parsedRaw.count { it.id == itm.id } == 1) {
                        itm.id
                    } else {
                        "${itm.id.ifBlank { "row" }}_idx_$idx"
                    }
                    itm.copy(rowIndex = idx, id = uniqueId)
                }
                val returnedIndices = InvoiceGoldItem.computeReturnedRowIndices(parsedItems, returnedItems)
                val remainingItems = if (returnedIndices.isEmpty()) {
                    emptyList()
                } else {
                    InvoiceGoldItem.computeRemainingItemsAfterReturn(parsedItems, returnedItems)
                }

                if (remainingItems.isEmpty() || (row.isVoided && returnedIndices.isEmpty())) {
                    // کل فاکتور مرجوع شده است -> صفر
                    continue
                }

                for (rem in remainingItems) {
                    if (!rem.isStandardCoinItem()) {
                        sellWeightBd = sellWeightBd.add(MoneyMath.bdStrict(rem.netWeight, "وزن خالص"))
                    }
                    sellRevenue += rem.finalPrice
                    sellProfit += rem.profitAmount
                    sellWage += rem.wageAmount
                    sellAccessories += rem.accessoriesPrice
                    sellDiscount += rem.discountAmount
                }
            }
        }

        // کوئری ۳: سود یا زیان بوته‌های ذوب تکمیل‌شده امروز (Index Scan روی status)
        sqlQueryExecutionCounter.incrementAndGet()
        val completedMeltBatchesToday = meltDao.getCompletedMeltBatchesForDailySummary(
            startOfTodayMs = window.startOfTodayMs,
            startOfTomorrowMs = window.startOfTomorrowMs
        )
        var meltPnLTotal = 0L
        for (batch in completedMeltBatchesToday) {
            val batchNetPnL = if (batch.weightedAvgPurchasePricePerGram > 0L) {
                val weightDiffToman = MoneyMath.toToman(
                    MoneyMath.bdStrict(batch.weightDiff750Eq, "اختلاف وزن ۷۵۰ ذوب")
                        .multiply(MoneyMath.bd(batch.weightedAvgPurchasePricePerGram))
                )
                weightDiffToman - batch.totalValueDropToman
            } else {
                batch.netMeltProfitOrLoss
            }
            meltPnLTotal += batchNetPnL
        }

        // کوئری ۴: هزینه‌های ذوب و سوخت آبشده‌های دستی امروز (خارج از بوته‌های ذوب، مقدار اسکالر واحد)
        sqlQueryExecutionCounter.incrementAndGet()
        val manualAbshodehExpenseTotal = inventoryDao.getManualAbshodehExpensesForDay(
            startOfTodayMs = window.startOfTodayMs,
            startOfTomorrowMs = window.startOfTomorrowMs
        )

        // کوئری ۵: شمارش چک‌های در جریان سررسید امروز یا طی ۷ روز آینده (Index Range Scan روی dueTimestamp)
        sqlQueryExecutionCounter.incrementAndGet()
        val upcomingChequesCount = chequeDao.countUpcomingDueCheques(
            startOfTodayMs = window.startOfTodayMs,
            endOfNext7DaysExclusiveMs = window.endOfNext7DaysExclusiveMs
        )

        // فرمول ۱۰۰٪ منطبق با ترازنامه رسمی (calculateGoldBalance با includeWageInProfit = true و includeMeltPnLInProfit = true)
        val baseNetProfit = (sellProfit + sellWage + sellAccessories) - sellDiscount
        val netProfitOrLoss = baseNetProfit + meltPnLTotal - manualAbshodehExpenseTotal

        DailyStoreSummaryLoadState.Ready(
            salesWeightGrams = MoneyMath.roundWeight(sellWeightBd),
            salesAmountToman = sellRevenue,
            purchaseWeightGrams = MoneyMath.roundWeight(MoneyMath.bd(invoiceAgg.activeBuyNetWeight)),
            purchaseAmountToman = invoiceAgg.activeBuyAmount,
            netProfitOrLossToman = netProfitOrLoss,
            upcomingChequesCount = upcomingChequesCount,
            dayStartMillis = window.startOfTodayMs
        )
    }

    /**
     * جریان سرد (Cold Flow) واکنش‌گرا به تغییرات جداول مالی مرتبط و تغییر روز در نیمه‌شب.
     * - تنها زمانی فعال است که Collector فعال وجود داشته باشد (حالت Landscape و حداقل وضعیت STARTED).
     * - با قطع Collection (تغییر به Portrait یا ON_STOP)، تمامی Observerها، Receiver تغییر تاریخ و
     *   تعلیق نیمه‌شب به‌صورت آنی لغو و آزاد می‌شوند.
     */
    fun observeDailySummary(
        appContext: Context,
        ensureDbCompatible: suspend () -> Boolean,
        dbProvider: () -> AppDatabase,
        nowMillisProvider: () -> Long = System::currentTimeMillis,
        timeZoneProvider: () -> TimeZone = TimeZone::getDefault
    ): Flow<DailyStoreSummaryLoadState> = channelFlow {
        activeCollectorCounter.incrementAndGet()
        try {
            send(DailyStoreSummaryLoadState.Loading)

            val compatible = try {
                ensureDbCompatible()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                send(DailyStoreSummaryLoadState.Error(e.message ?: "دیتابیس آماده نیست"))
                return@channelFlow
            }

            if (!compatible) {
                send(DailyStoreSummaryLoadState.Error("دیتابیس برنامه آماده یا سازگار نیست"))
                return@channelFlow
            }

            val db = try {
                dbProvider()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                send(DailyStoreSummaryLoadState.Error(e.message ?: "خطا در دسترسی به دیتابیس"))
                return@channelFlow
            }

            val triggerChannel = kotlinx.coroutines.channels.Channel<Unit>(
                capacity = kotlinx.coroutines.channels.Channel.CONFLATED
            )

            // ۱. شنونده تغییر جداول مرتبط Room (فقط ۴ جدول: sales_invoices, melt_batches, inventory, cheques)
            val invalidationJob = launch(Dispatchers.IO) {
                db.invalidationTracker
                    .createFlow(*WATCHED_TABLES, emitInitialState = true)
                    .conflate()
                    .collect {
                        triggerChannel.trySend(Unit)
                    }
            }

            // ۲. تعلیق تک‌مرحله‌ای تا تغییر روز در نیمه‌شب (بدون Polling یا Timer دوره‌ای)
            val midnightJob = launch(Dispatchers.Default) {
                while (isActive) {
                    val now = nowMillisProvider()
                    val tz = timeZoneProvider()
                    val waitMs = computeMillisUntilNextMidnight(nowMs = now, timeZone = tz) + 50L
                    delay(waitMs)
                    triggerChannel.trySend(Unit)
                }
            }

            // ۳. شنونده تغییر تاریخ/ساعت/منطقه زمانی سیستم فقط در طول فعال بودن جریان
            val dateChangeReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    triggerChannel.trySend(Unit)
                }
            }
            val dateFilter = IntentFilter().apply {
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            val receiverRegistered = runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    dateChangeReceiver,
                    dateFilter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                true
            }.getOrDefault(false)

            // ۴. اجرای کوئری‌های سبک روی Dispatchers.IO به ازای هر سیگنال ادغام‌شده
            val consumerJob = launch(Dispatchers.IO) {
                for (signal in triggerChannel) {
                    try {
                        val readyState = loadDailySummarySnapshot(
                            db = db,
                            nowMs = nowMillisProvider(),
                            timeZone = timeZoneProvider()
                        )
                        send(readyState)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        send(DailyStoreSummaryLoadState.Error(e.message ?: "خطا در خواندن خلاصه روزانه"))
                    }
                }
            }

            awaitClose {
                invalidationJob.cancel()
                midnightJob.cancel()
                consumerJob.cancel()
                triggerChannel.close()
                if (receiverRegistered) {
                    runCatching { appContext.unregisterReceiver(dateChangeReceiver) }
                }
            }
        } finally {
            activeCollectorCounter.decrementAndGet()
        }
    }
        .distinctUntilChanged()
        .flowOn(Dispatchers.IO)
}
