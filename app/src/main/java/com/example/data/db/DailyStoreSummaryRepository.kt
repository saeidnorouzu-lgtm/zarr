package com.example.data.db

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.room.deferredTransaction
import androidx.room.useReaderConnection
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.util.MoneyMath
import com.example.ui.viewmodel.DailyStoreSummaryLoadState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class DailySummaryTimeWindow(
    val startOfTodayMs: Long,
    val startOfTomorrowMs: Long,
    val endOfNext7DaysExclusiveMs: Long
)

/**
 * مخزن بسیار سبک، سازگار و دقیق خلاصه روزانه فروشگاه برای نوار مدیریتی حالت Landscape.
 *
 * قراردادهای معماری، سازگاری داده و عملکردی:
 * - تمامی ۴ کوئری SELECT در قالب یک تراکنش خواندنی منسجم Room (`useReaderConnection` + `deferredTransaction`)
 *   اجرا می‌شوند تا بدون هیچ قفل نوشتن یا تداخل با `financialMutex`، تصویر واحد و بدون گسست (Consistent Snapshot)
 *   از فاکتورها، بوته‌های ذوب، آبشده دستی و چک‌ها خوانده شود.
 * - محاسبه وزن خالص (به استثنای سکه‌های استاندارد و با احتساب پارسیان)، مرجوعی کامل/جزئی، فاکتور جایگزین،
 *   فاکتورهای قدیمی (`itemsJson == ""`) و سود و زیان با دقت کامل `BigDecimal` (`MoneyMath.bdStrict` و
 *   `MoneyMath.roundWeight`) و تطابق ۱۰۰٪ با `calculateGoldBalance` و `SalesDetailedReportSummary.calculate` انجام می‌شود.
 * - هیچ Polling، Timer دائمی، WorkManager یا AlarmManager ایجاد نمی‌شود؛ تغییر روز در نیمه‌شب یا در اثر
 *   تغییر دستی ساعت/منطقه زمانی گوشی (`ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED`)
 *   تأخیر نیمه‌شب قبلی را لغو و بلافاصله بر اساس زمان و منطقه زمانی جدید زمان‌بندی مجدد می‌کند.
 */
object DailyStoreSummaryRepository {

    const val UPCOMING_CHEQUES_DAYS_AHEAD = 7

    private val WATCHED_TABLES = arrayOf(
        "sales_invoices",
        "melt_batches",
        "inventory",
        "cheques"
    )

    /** شمارنده‌های سبک پایش برای تست‌های خودکار و بنچمارک */
    internal val refreshInvocationCounter = AtomicInteger(0)
    internal val sqlQueryExecutionCounter = AtomicInteger(0)
    internal val activeCollectorCounter = AtomicInteger(0)
    internal val midnightScheduleCounter = AtomicInteger(0)
    internal val lastScheduledMidnightWaitMs = AtomicLong(0L)
    internal val lastSnapshotRanInsideReadTransaction = AtomicBoolean(false)

    /**
     * قلاب اختیاری صرفاً برای تست‌های همزمانی (تزریق نوشتن همزمان در میانه یک Read Snapshot).
     * در محیط اجرا همیشه null است و هیچ سرباری ایجاد نمی‌کند.
     */
    @Volatile
    @VisibleForTesting
    internal var onAfterInvoiceQueryInsideSnapshotForTesting: (() -> Unit)? = null

    internal fun resetDiagnosticCounters() {
        refreshInvocationCounter.set(0)
        sqlQueryExecutionCounter.set(0)
        midnightScheduleCounter.set(0)
        lastScheduledMidnightWaitMs.set(0L)
        lastSnapshotRanInsideReadTransaction.set(false)
        onAfterInvoiceQueryInsideSnapshotForTesting = null
    }

    private data class RawDailySnapshotRows(
        val invoices: List<DailySummaryInvoiceRow>,
        val completedMeltBatches: List<DailyMeltPnLRow>,
        val manualAbshodehExpenseTotal: Long,
        val upcomingChequesCount: Int
    )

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
     * اجرای تمامی ۴ کوئری سبک SELECT خلاصه روزانه در قالب یک تراکنش خواندنی منسجم Room
     * (`useReaderConnection` + `deferredTransaction`) خارج از Main Thread و محاسبه دقیق حسابداری
     * خارج از تراکنش دیتابیس تا زمان نگهداری Snapshot خواندنی در حداقل ممکن باقی بماند.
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

        val rawSnapshot = db.useReaderConnection { transactor ->
            transactor.deferredTransaction {
                lastSnapshotRanInsideReadTransaction.set(transactor.inTransaction())

                // هر ۴ کوئری به‌صورت همگام (بدون هیچ نقطه تعلیق / Thread Hop) درون همین تراکنش خواندنی اجرا می‌شوند
                // تا ThreadLocal<SQLiteSession> در SupportSQLiteDatabase هرگز میان تردها جابه‌جا نشود.
                // کوئری ۱: واکشی فشرده ۱۷ ستون فاکتورهای امروز (Index Range Scan روی index_sales_invoices_timestamp)
                sqlQueryExecutionCounter.incrementAndGet()
                val todayInvoiceRows = salesDao.getDailySummaryInvoiceRowsSync(
                    startOfTodayMs = window.startOfTodayMs,
                    startOfTomorrowMs = window.startOfTomorrowMs
                )

                onAfterInvoiceQueryInsideSnapshotForTesting?.invoke()

                // کوئری ۲: بوته‌های ذوب تکمیل‌شده امروز (Index Scan روی index_melt_batches_status)
                sqlQueryExecutionCounter.incrementAndGet()
                val completedMeltBatchesToday = meltDao.getCompletedMeltBatchesForDailySummarySync(
                    startOfTodayMs = window.startOfTodayMs,
                    startOfTomorrowMs = window.startOfTomorrowMs
                )

                // کوئری ۳: هزینه‌های ذوب و سوخت آبشده‌های دستی امروز (خارج از بوته‌های ذوب، مقدار اسکالر واحد)
                sqlQueryExecutionCounter.incrementAndGet()
                val manualAbshodehExpenseTotal = inventoryDao.getManualAbshodehExpensesForDaySync(
                    startOfTodayMs = window.startOfTodayMs,
                    startOfTomorrowMs = window.startOfTomorrowMs
                )

                // کوئری ۴: شمارش چک‌های در جریان سررسید امروز یا طی ۷ روز آینده (Index Range Scan روی index_cheques_dueTimestamp_id)
                sqlQueryExecutionCounter.incrementAndGet()
                val upcomingChequesCount = chequeDao.countUpcomingDueChequesSync(
                    startOfTodayMs = window.startOfTodayMs,
                    endOfNext7DaysExclusiveMs = window.endOfNext7DaysExclusiveMs
                )

                RawDailySnapshotRows(
                    invoices = todayInvoiceRows,
                    completedMeltBatches = completedMeltBatchesToday,
                    manualAbshodehExpenseTotal = manualAbshodehExpenseTotal,
                    upcomingChequesCount = upcomingChequesCount
                )
            }
        }

        computeReadyStateFromSnapshotRows(
            rawSnapshot = rawSnapshot,
            dayStartMillis = window.startOfTodayMs
        )
    }

    private fun computeReadyStateFromSnapshotRows(
        rawSnapshot: RawDailySnapshotRows,
        dayStartMillis: Long
    ): DailyStoreSummaryLoadState.Ready {
        var sellRevenue = 0L
        var sellWeightBd = BigDecimal.ZERO
        var sellProfit = 0L
        var sellWage = 0L
        var sellAccessories = 0L
        var sellDiscount = 0L

        var buyAmount = 0L
        var buyWeightBd = BigDecimal.ZERO

        for (row in rawSnapshot.invoices) {
            if (row.invoiceType == "BUY") {
                if (row.isVoided) continue
                buyAmount += row.finalPrice
                val parsedItemsRaw = if (row.itemsJson.isNotBlank()) {
                    InvoiceGoldItem.listFromJson(row.itemsJson)
                } else {
                    emptyList()
                }
                if (parsedItemsRaw.isNotEmpty()) {
                    for (itm in parsedItemsRaw) {
                        val effectiveItem = itm.copy(
                            carat = if (itm.carat > 0) itm.carat else row.carat
                        )
                        if (!effectiveItem.isStandardCoinItem()) {
                            buyWeightBd = buyWeightBd.add(
                                MoneyMath.bdStrict(effectiveItem.netWeight, "وزن خالص خرید")
                            )
                        }
                    }
                } else {
                    val legacyItem = buildLegacySingleItem(row)
                    if (!legacyItem.isStandardCoinItem()) {
                        buyWeightBd = buyWeightBd.add(
                            MoneyMath.bdStrict(legacyItem.netWeight, "وزن خالص خرید")
                        )
                    }
                }
                continue
            }

            // فاکتورهای فروش (SELL) — منطبق ۱۰۰٪ با calculateGoldBalance و SalesDetailedReportSummary.calculate
            if (row.isVoided && row.replacedByInvoiceNumber.isNotBlank()) {
                // فاکتور مرجوعی جزئی با فاکتور جایگزین: اقلام سالم روی فاکتور جایگزین شمارش می‌شوند.
                continue
            }

            val returnedItems = if (row.returnedItemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJson(row.returnedItemsJson)
            } else {
                emptyList()
            }
            val hasReturnedItems = returnedItems.isNotEmpty()

            if (row.isVoided && !hasReturnedItems) {
                // فاکتور کلاً ابطال شده است -> صفر
                continue
            }

            val parsedItemsRaw = if (row.itemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJson(row.itemsJson)
            } else {
                emptyList()
            }
            val rawList = if (parsedItemsRaw.isNotEmpty()) {
                parsedItemsRaw
            } else {
                listOf(buildLegacySingleItem(row))
            }

            if (!row.isVoided && !hasReturnedItems) {
                // فاکتور کاملاً فعال (شامل فاکتورهای جایگزین، چندقلمی، ترکیبی طلا+سکه، پارسیان و قدیمی)
                for (itm in rawList) {
                    val effectiveItem = itm.copy(
                        carat = if (itm.carat > 0) itm.carat else row.carat
                    )
                    if (!effectiveItem.isStandardCoinItem()) {
                        sellWeightBd = sellWeightBd.add(
                            MoneyMath.bdStrict(effectiveItem.netWeight, "وزن خالص")
                        )
                    }
                }
                sellRevenue += row.finalPrice
                sellProfit += row.profitAmount
                sellWage += row.wageAmount
                sellAccessories += row.accessoriesPrice
                sellDiscount += row.discountAmount
            } else {
                // فاکتور قدیمی دارای اقلام مرجوعی مشخص بدون فاکتور جایگزین (تفکیک دقیق ردیف/سریال)
                val parsedItems = rawList.mapIndexed { idx, itm ->
                    val uniqueId = if (itm.id.isNotBlank() && rawList.count { it.id == itm.id } == 1) {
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
                    val effectiveRem = rem.copy(
                        carat = if (rem.carat > 0) rem.carat else row.carat
                    )
                    if (!effectiveRem.isStandardCoinItem()) {
                        sellWeightBd = sellWeightBd.add(
                            MoneyMath.bdStrict(effectiveRem.netWeight, "وزن خالص")
                        )
                    }
                    sellRevenue += rem.finalPrice
                    sellProfit += rem.profitAmount
                    sellWage += rem.wageAmount
                    sellAccessories += rem.accessoriesPrice
                    sellDiscount += rem.discountAmount
                }
            }
        }

        // سود و زیان بوته‌های ذوب تکمیل‌شده امروز (منطبق ۱۰۰٪ با calculateGoldBalance)
        var meltPnLTotal = 0L
        for (batch in rawSnapshot.completedMeltBatches) {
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

        val baseNetProfit = (sellProfit + sellWage + sellAccessories) - sellDiscount
        val netProfitOrLoss = baseNetProfit + meltPnLTotal - rawSnapshot.manualAbshodehExpenseTotal

        return DailyStoreSummaryLoadState.Ready(
            salesWeightGrams = MoneyMath.roundWeight(sellWeightBd),
            salesAmountToman = sellRevenue,
            purchaseWeightGrams = MoneyMath.roundWeight(buyWeightBd),
            purchaseAmountToman = buyAmount,
            netProfitOrLossToman = netProfitOrLoss,
            upcomingChequesCount = rawSnapshot.upcomingChequesCount,
            dayStartMillis = dayStartMillis
        )
    }

    private fun buildLegacySingleItem(row: DailySummaryInvoiceRow): InvoiceGoldItem {
        val parsedType = InvoiceGoldItem.parseGoldType(row.goldType, row.itemTitle)
        val isLegacyStdCoin = parsedType == GoldType.COIN &&
            row.netGoldWeight <= 0.0001 &&
            !row.itemTitle.contains("پارسیان")
        return InvoiceGoldItem(
            id = row.invoiceNumber,
            rowIndex = 0,
            title = row.itemTitle.ifBlank { "طلا" },
            barcode = "",
            goldType = parsedType,
            carat = row.carat,
            grossWeight = row.grossWeight,
            stoneDeduction = 0.0,
            netWeight = row.netGoldWeight,
            pricePerGram = 0L,
            mesghalPrice = 0L,
            wagePercent = 0.0,
            wageAmount = row.wageAmount,
            profitPercent = 0.0,
            profitAmount = row.profitAmount,
            taxPercent = 0.0,
            taxAmount = 0L,
            accessoriesPrice = row.accessoriesPrice,
            discountAmount = row.discountAmount,
            finalPrice = row.finalPrice,
            count = if (isLegacyStdCoin) row.grossWeight.toInt().coerceAtLeast(1) else 1
        )
    }

    /**
     * جریان سرد (Cold Flow) واکنش‌گرا به تغییرات جداول مالی مرتبط و تغییر روز/ساعت/منطقه زمانی.
     * - تنها زمانی فعال است که Collector فعال وجود داشته باشد (حالت Landscape، حداقل STARTED و بدون Sheet تمام‌صفحه باز).
     * - با دریافت `ACTION_DATE_CHANGED`، `ACTION_TIME_CHANGED` یا `ACTION_TIMEZONE_CHANGED`، تأخیر نیمه‌شب قبلی
     *   فوراً لغو و بر اساس زمان و منطقه زمانی جدید زمان‌بندی مجدد می‌شود.
     * - با قطع Collection (تغییر به Portrait، باز شدن Sheet یا ON_STOP)، تمامی Observerها، Receiver و
     *   تأخیر نیمه‌شب به‌صورت آنی لغو و آزاد می‌شوند.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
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

            val triggerChannel = Channel<Unit>(capacity = Channel.CONFLATED)
            val rescheduleMidnightChannel = Channel<Unit>(capacity = Channel.CONFLATED)

            // ۱. شنونده تغییر جداول مرتبط Room (فقط ۴ جدول: sales_invoices, melt_batches, inventory, cheques)
            val invalidationJob = launch(Dispatchers.IO) {
                db.invalidationTracker
                    .createFlow(*WATCHED_TABLES, emitInitialState = true)
                    .conflate()
                    .collect {
                        triggerChannel.trySend(Unit)
                    }
            }

            // ۲. تعلیق تک‌مرحله‌ای تا تغییر روز در نیمه‌شب با قابلیت لغو فوری و زمان‌بندی مجدد در تغییر ساعت/منطقه زمانی
            rescheduleMidnightChannel.trySend(Unit)
            val midnightJob = launch(Dispatchers.Default) {
                rescheduleMidnightChannel.consumeAsFlow().collectLatest {
                    while (isActive) {
                        val now = nowMillisProvider()
                        val tz = timeZoneProvider()
                        val waitMs = computeMillisUntilNextMidnight(nowMs = now, timeZone = tz) + 50L
                        midnightScheduleCounter.incrementAndGet()
                        lastScheduledMidnightWaitMs.set(waitMs)
                        delay(waitMs)
                        triggerChannel.trySend(Unit)
                    }
                }
            }

            // ۳. شنونده تغییر تاریخ/ساعت/منطقه زمانی سیستم فقط در طول فعال بودن جریان
            val dateChangeReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    // ابتدا delay نیمه‌شب قبلی را لغو و بر اساس زمان/منطقه زمانی جدید زمان‌بندی مجدد کن
                    rescheduleMidnightChannel.trySend(Unit)
                    // و هم‌زمان خلاصه روزانه را با بازه زمانی جدید بازمحاسبه کن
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
                rescheduleMidnightChannel.close()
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
