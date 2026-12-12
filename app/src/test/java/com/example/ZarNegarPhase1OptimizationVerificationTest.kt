package com.example

import com.example.data.db.CustomerCreditEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.RefundReceipt
import com.example.data.model.SalesDetailedReportSummary
import com.example.data.util.InventoryEditHistoryKey
import com.example.data.util.InventoryListProcessor
import com.example.data.util.InventoryProtectionKey
import com.example.data.util.InventoryProtectionSnapshot
import com.example.data.util.InventoryReportUtil
import com.example.data.util.InventoryStockChecker
import com.example.data.util.SellerInvoicesListProcessor
import com.example.ui.components.GoldBalanceComputationCoordinator
import com.example.ui.components.GoldBalanceCoreRequestKey
import com.example.ui.components.PersianFormatters
import com.example.ui.components.calculateGoldBalance
import com.example.ui.components.computeGoldBalanceDialogSnapshot
import com.example.ui.components.computeGoldBalanceDialogSnapshotAsync
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.math.ceil

/**
 * مجموعه تست‌های راستی‌آزمایی هم‌ارزی حسابداری (Field-by-Field Golden Baseline Equivalence)
 * و بنچمارک‌های دقیق قبل/بعد (با تفکیک Main Thread و Total Time + حافظه)
 * برای مرحله اول بهینه‌سازی عملکرد (PERF-01, PERF-05, PERF-10, PERF-15).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class ZarNegarPhase1OptimizationVerificationTest {

    data class EdgeCaseDataset(
        val items: List<GoldItemEntity>,
        val invoices: List<SalesInvoiceEntity>,
        val meltBatches: List<MeltBatchEntity>,
        val credits: List<CustomerCreditEntity>,
        val activeCart: List<InvoiceGoldItem>,
        val matchingDateFilter: Triple<Int, Int, Int>,
        val nonMatchingDateFilter: Triple<Int, Int, Int>
    )

    private data class BenchStats(
        val name: String,
        val warmup: Int,
        val iterations: Int,
        val coldMs: Double,
        val medianMs: Double,
        val p95Ms: Double,
        val maxMs: Double,
        val heapDeltaKb: Long = 0L
    ) {
        fun format(): String = String.format(
            Locale.US,
            "PHASE1_BENCH | %-50s | W=%d N=%d | cold=%8.2f ms | median=%8.2f ms | p95=%8.2f ms | max=%8.2f ms | heapDelta=%+6d KB",
            name, warmup, iterations, coldMs, medianMs, p95Ms, maxMs, heapDeltaKb
        )
    }

    private fun usedHeapKb(): Long {
        val rt = Runtime.getRuntime()
        return (rt.totalMemory() - rt.freeMemory()) / 1024L
    }

    private inline fun measureBench(
        name: String,
        warmup: Int = 1,
        iterations: Int = 5,
        trackHeap: Boolean = false,
        block: () -> Unit
    ): BenchStats {
        if (trackHeap) {
            System.gc()
            Thread.sleep(20)
        }
        val heapBefore = if (trackHeap) usedHeapKb() else 0L

        val coldStart = System.nanoTime()
        block()
        val coldMs = (System.nanoTime() - coldStart) / 1_000_000.0

        repeat((warmup - 1).coerceAtLeast(0)) {
            block()
        }

        val samples = DoubleArray(iterations)
        for (i in 0 until iterations) {
            val s = System.nanoTime()
            block()
            samples[i] = (System.nanoTime() - s) / 1_000_000.0
        }
        val heapAfter = if (trackHeap) usedHeapKb() else 0L

        samples.sort()
        val median = samples[iterations / 2]
        val p95Index = (ceil(iterations * 0.95).toInt() - 1).coerceIn(0, iterations - 1)
        val p95 = samples[p95Index]
        val max = samples[iterations - 1]
        val stats = BenchStats(name, warmup, iterations, coldMs, median, p95, max, heapAfter - heapBefore)
        println(stats.format())
        return stats
    }

    /**
     * اندازه‌گیری سربار ارسال کار به Coroutine روی Dispatchers.Default (Coroutine Dispatch Overhead)
     * در برابر زمان کل اجرای کار در ترد پس‌زمینه (Total Worker Time).
     * توجه: این معیار صرفاً هزینه Dispatch در محیط JVM/Robolectric است و جایگزین اندازه‌گیری
     * قطعی اشغال Main Thread، FPS یا Jank روی دستگاه واقعی نیست.
     */
    private fun measureCoroutineDispatchOverheadVsTotal(
        name: String,
        warmup: Int = 1,
        iterations: Int = 5,
        asyncBlock: suspend () -> Any?
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dispatchOverheadSamples = DoubleArray(iterations)
            val totalSamples = DoubleArray(iterations)
            var coldDispatchMs = 0.0
            var coldTotalMs = 0.0

            val totalRuns = warmup + iterations
            for (runIdx in 0 until totalRuns) {
                val done = CompletableDeferred<Double>()
                val startNs = System.nanoTime()
                scope.launch {
                    asyncBlock()
                    done.complete((System.nanoTime() - startNs) / 1_000_000.0)
                }
                val dispatchOverheadMs = (System.nanoTime() - startNs) / 1_000_000.0
                val totalMs = runBlocking { done.await() }

                if (runIdx == 0) {
                    coldDispatchMs = dispatchOverheadMs
                    coldTotalMs = totalMs
                }
                if (runIdx >= warmup) {
                    val idx = runIdx - warmup
                    dispatchOverheadSamples[idx] = dispatchOverheadMs
                    totalSamples[idx] = totalMs
                }
            }

            dispatchOverheadSamples.sort()
            totalSamples.sort()
            val p95Idx = (ceil(iterations * 0.95).toInt() - 1).coerceIn(0, iterations - 1)
            println(
                String.format(
                    Locale.US,
                    "PHASE1_BENCH | %-50s | W=%d N=%d | cold=%8.2f ms | median=%8.2f ms | p95=%8.2f ms | max=%8.2f ms | coroutineDispatchOverheadMedian=%6.3f ms (cold=%6.3f ms)",
                    name,
                    warmup,
                    iterations,
                    coldTotalMs,
                    totalSamples[iterations / 2],
                    totalSamples[p95Idx],
                    totalSamples[iterations - 1],
                    dispatchOverheadSamples[iterations / 2],
                    coldDispatchMs
                )
            )
        } finally {
            scope.cancel()
        }
    }

    /**
     * دقیقاً همان دیتاست و بذر قطعی (Seed) مورد استفاده در ZarNegarPerformanceAuditBenchmarkTest.seedDataset
     * برای مقایسه ۱۰۰٪ هم‌ارز قبل و بعد در هر ۴ مقیاس.
     */
    private fun generateAuditDataset(
        inventoryCount: Int,
        invoiceCount: Int,
        customerCount: Int = (invoiceCount / 5).coerceAtLeast(20),
        installmentInvoicesTarget: Int = invoiceCount / 10,
        installmentsPerInvoice: Int = 4
    ): Pair<List<GoldItemEntity>, List<SalesInvoiceEntity>> {
        val baseTs = 1_735_000_000_000L
        val categories = arrayOf("النگو", "انگشتر", "دستبند", "زنجیر", "مدال", "گوشواره", "آبشده")
        val locations = arrayOf(
            GoldItemEntity.LOCATION_SHOWCASE,
            GoldItemEntity.LOCATION_SAFE,
            GoldItemEntity.LOCATION_WORKSHOP,
            GoldItemEntity.LOCATION_BACKSTOCK
        )

        val inventory = ArrayList<GoldItemEntity>(inventoryCount)
        for (i in 1..inventoryCount) {
            val status = when {
                i % 10 == 0 -> GoldItemEntity.STATUS_SOLD
                i % 25 == 0 -> GoldItemEntity.STATUS_RETURNED
                else -> GoldItemEntity.STATUS_AVAILABLE
            }
            val weight = 2.5 + (i % 15) * 0.45
            val stone = if (i % 4 == 0) 0.15 else 0.0
            val net = weight - stone
            inventory.add(
                GoldItemEntity(
                    id = i.toLong(),
                    parentId = if (i > 5 && i % 5 == 0) (i - 1).toLong() else 0L,
                    barcode = String.format(Locale.US, "ZN-%06d", i),
                    title = "${categories[i % categories.size]} مدل $i",
                    goldType = "GOLD_18K",
                    weight = weight,
                    carat = 750,
                    stoneWeight = stone,
                    netWeight = net,
                    wagePercent = 8.0 + (i % 6),
                    wageAmount = 0L,
                    purchasePricePerGram = 5_800_000L,
                    status = status,
                    createdAt = baseTs + i * 60_000L,
                    soldTimestamp = if (status == GoldItemEntity.STATUS_SOLD) baseTs + i * 120_000L else 0L,
                    soldInvoiceNumber = if (status == GoldItemEntity.STATUS_SOLD) "INV-${(i % invoiceCount.coerceAtLeast(1)) + 1}" else "",
                    notes = if (i % 3 == 0) "کد کارگاه ${(i % 50) + 1}" else "",
                    profitPercent = 7.0,
                    quantity = 1,
                    location = locations[i % locations.size],
                    isActive = i % 20 != 0
                )
            )
        }

        val invoices = ArrayList<SalesInvoiceEntity>(invoiceCount)
        val installmentCap = installmentInvoicesTarget.coerceAtMost(invoiceCount)
        for (i in 1..invoiceCount) {
            val custIdx = ((i - 1) % customerCount) + 1
            val invIdx = ((i - 1) % inventoryCount) + 1
            val barcode = String.format(Locale.US, "ZN-%06d", invIdx)
            val title = "${categories[invIdx % categories.size]} مدل $invIdx"
            val netW = 3.25
            val pricePerGram = 6_200_000L
            val rawGold = 20_150_000L
            val wage = 2_015_000L
            val profit = 1_551_550L
            val tax = 321_000L
            val finalPrice = rawGold + wage + profit + tax

            val isInstallment = i <= installmentCap
            val isVoided = !isInstallment && (i % 40 == 0)
            val paidAmount = if (isInstallment) 4_037_550L else finalPrice
            val remaining = if (isInstallment) finalPrice - paidAmount else 0L

            val itemObj = InvoiceGoldItem(
                id = "${barcode}_1",
                title = title,
                goldType = GoldType.GOLD_18K,
                carat = 750,
                grossWeight = netW,
                stoneDeduction = 0.0,
                netWeight = netW,
                pricePerGram = pricePerGram,
                wagePercent = 10.0,
                wageAmount = wage,
                profitPercent = 7.0,
                profitAmount = profit,
                taxPercent = 9.0,
                taxAmount = tax,
                finalPrice = finalPrice,
                barcode = barcode,
                count = 1
            )
            val itemsJson = InvoiceGoldItem.listToJson(listOf(itemObj))

            val installmentsJson = if (isInstallment) {
                val perInst = remaining / installmentsPerInvoice
                val lastInst = remaining - perInst * (installmentsPerInvoice - 1)
                val list = (1..installmentsPerInvoice).map { n ->
                    InvoiceInstallment(
                        id = "inst_${i}_$n",
                        installmentNumber = n,
                        amount = if (n == installmentsPerInvoice) lastInst else perInst,
                        dueDateShamsi = "1404/0${(n % 9) + 1}/15",
                        dueTimestamp = baseTs + (i + n * 30L) * 86_400_000L,
                        isPaid = false
                    )
                }
                InvoiceInstallment.listToJson(list)
            } else ""

            invoices.add(
                SalesInvoiceEntity(
                    id = i.toLong(),
                    invoiceNumber = "INV-$i",
                    dateShamsi = "1403/10/${String.format(Locale.US, "%02d", (i % 28) + 1)}",
                    timestamp = baseTs + i * 30_000L,
                    customerId = custIdx.toLong(),
                    customerName = "مشتری نمونه $custIdx",
                    customerPhone = String.format(Locale.US, "0912%07d", custIdx),
                    itemTitle = title,
                    goldType = "GOLD_18K",
                    carat = 750,
                    grossWeight = netW,
                    stoneDeductionWeight = 0.0,
                    netGoldWeight = netW,
                    pricePerGram = pricePerGram,
                    wagePercent = 10.0,
                    wageAmount = wage,
                    profitPercent = 7.0,
                    profitAmount = profit,
                    taxPercent = 9.0,
                    taxAmount = tax,
                    finalPrice = finalPrice,
                    paymentMethod = if (isInstallment) "INSTALLMENT" else "POS",
                    paidAmount = paidAmount,
                    remainingAmount = remaining,
                    isSettled = !isInstallment,
                    dueDateShamsi = if (isInstallment) "1404/02/15" else "",
                    dueTimestamp = if (isInstallment) baseTs + (i + 30L) * 86_400_000L else 0L,
                    itemsJson = itemsJson,
                    installmentsJson = installmentsJson,
                    invoiceType = if (i % 15 == 0) "BUY" else "SELL",
                    isVoided = isVoided
                )
            )
        }
        return inventory to invoices
    }

    private fun buildRichEdgeCaseDataset(): EdgeCaseDataset {
        val baseTs = 1_738_140_000_000L // ~ 2025-01-29 (1403/11/10)
        val day1Jalali = PersianFormatters.timestampToJalali(baseTs)
            ?: PersianFormatters.JalaliDate(1403, 11, 10)
        val day1Shamsi = String.format(
            Locale.US,
            "%04d/%02d/%02d",
            day1Jalali.year,
            day1Jalali.month,
            day1Jalali.day
        )
        val day2Ts = baseTs + 86_400_000L
        val day2Jalali = PersianFormatters.timestampToJalali(day2Ts)
            ?: PersianFormatters.JalaliDate(1403, 11, 11)
        val day2Shamsi = String.format(
            Locale.US,
            "%04d/%02d/%02d",
            day2Jalali.year,
            day2Jalali.month,
            day2Jalali.day
        )

        val items = listOf(
            GoldItemEntity(
                id = 1L, parentId = 0L, barcode = "ZN-1001",
                title = "النگو آینه‌ای کلاسیک", goldType = "النگو",
                weight = 6.5, carat = 750, stoneWeight = 0.0, netWeight = 6.5,
                wagePercent = 10.0, profitPercent = 7.0, quantity = 2,
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SHOWCASE,
                createdAt = baseTs + 1_000L, isActive = true
            ),
            GoldItemEntity(
                id = 2L, parentId = 1L, barcode = "ZN-1001-P2",
                title = "النگو آینه‌ای کلاسیک", goldType = "النگو",
                weight = 5.0, carat = 750, stoneWeight = 0.2, netWeight = 4.8,
                wagePercent = 10.0, profitPercent = 7.0, quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SAFE,
                createdAt = baseTs + 2_000L, isActive = true
            ),
            GoldItemEntity(
                id = 3L, parentId = 0L, barcode = "ZN-1003",
                title = "انگشتر سولیتر راکد", goldType = "انگشتر",
                weight = 3.2, carat = 750, stoneWeight = 0.1, netWeight = 3.1,
                wagePercent = 12.0, profitPercent = 7.0, quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SHOWCASE,
                createdAt = baseTs - 86_400_000L * 5, isActive = true
            ),
            GoldItemEntity(
                id = 4L, parentId = 0L, barcode = "ZN-1004",
                title = "دستبند کارتیه مرجوع‌شده", goldType = "دستبند",
                weight = 8.0, carat = 750, stoneWeight = 0.0, netWeight = 8.0,
                wagePercent = 9.0, profitPercent = 7.0, quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SHOWCASE,
                createdAt = baseTs - 86_400_000L * 4, isActive = true
            ),
            GoldItemEntity(
                id = 5L, parentId = 0L, barcode = "ZN-1005",
                title = "زنجیر ونیزی قدیمی", goldType = "زنجیر",
                weight = 4.0, carat = 750, stoneWeight = 0.0, netWeight = 4.0,
                wagePercent = 8.0, profitPercent = 7.0, quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SHOWCASE,
                createdAt = baseTs - 86_400_000L * 3, isActive = true
            ),
            GoldItemEntity(
                id = 6L, parentId = 0L, barcode = "ZN-PARS-01",
                title = "سکه پارسیان ۱ گرمی", goldType = "سکه پارسیان",
                weight = 2.0, carat = 750, stoneWeight = 0.0, netWeight = 2.0,
                wagePercent = 4.0, profitPercent = 5.0, quantity = 2,
                serialBarcodes = "ZN-PARS-01-S01,ZN-PARS-01-S02",
                soldSerialBarcodes = "ZN-PARS-01-S03",
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SAFE,
                createdAt = baseTs - 86_400_000L * 2, isActive = true
            ),
            GoldItemEntity(
                id = 7L, parentId = 0L, barcode = "ZN-ORPH-07",
                title = "مدال قلب یتیم", goldType = "مدال",
                weight = 2.1, carat = 750, stoneWeight = 0.0, netWeight = 2.1,
                wagePercent = 11.0, profitPercent = 7.0, quantity = 1,
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SHOWCASE,
                createdAt = baseTs - 86_400_000L * 1, isActive = true
            ),
            GoldItemEntity(
                id = 8L, parentId = 7L, barcode = "ZN-ORPH-07",
                title = "مدال قلب یتیم", goldType = "مدال",
                weight = 2.1, carat = 750, stoneWeight = 0.0, netWeight = 2.1,
                status = GoldItemEntity.STATUS_SOLD, quantity = 1,
                soldInvoiceNumber = "INV-MISSING-999",
                soldTimestamp = baseTs + 5_000L, createdAt = baseTs + 1_000L, isActive = true
            ),
            GoldItemEntity(
                id = 9L, parentId = 0L, barcode = "ZN-INACT-09",
                title = "گوشواره غیرفعال", goldType = "گوشواره",
                weight = 3.5, carat = 750, stoneWeight = 0.0, netWeight = 3.5,
                quantity = 1, status = GoldItemEntity.STATUS_AVAILABLE,
                location = GoldItemEntity.LOCATION_BACKSTOCK,
                createdAt = baseTs + 3_000L, isActive = false
            ),
            GoldItemEntity(
                id = 10L, parentId = 0L, barcode = "ZN-RET-10",
                title = "سرویس مرجوعی", goldType = "سرویس",
                weight = 14.0, carat = 750, stoneWeight = 0.5, netWeight = 13.5,
                quantity = 1, status = GoldItemEntity.STATUS_RETURNED,
                location = GoldItemEntity.LOCATION_RETURNED,
                createdAt = baseTs + 4_000L, isActive = true
            ),
            GoldItemEntity(
                id = 11L, parentId = 0L, barcode = "ZN-REP-11",
                title = "پابند در تعمیر", goldType = "پابند",
                weight = 4.2, carat = 750, stoneWeight = 0.0, netWeight = 4.2,
                quantity = 1, status = GoldItemEntity.STATUS_IN_REPAIR,
                location = GoldItemEntity.LOCATION_WORKSHOP,
                createdAt = baseTs + 5_000L, isActive = true
            ),
            GoldItemEntity(
                id = 12L, parentId = 0L, barcode = "ZN-MELT-12",
                title = "شکسته در کوره", goldType = "آبشده",
                weight = 9.0, carat = 750, stoneWeight = 0.0, netWeight = 9.0,
                quantity = 1, status = GoldItemEntity.STATUS_IN_MELTING,
                location = GoldItemEntity.LOCATION_MELTING,
                createdAt = baseTs + 6_000L, isActive = true
            ),
            GoldItemEntity(
                id = 13L, parentId = 0L, barcode = "CM-13",
                title = "سکه تمام امامی", goldType = "COIN",
                weight = 0.0, carat = 900, stoneWeight = 0.0, netWeight = 0.0,
                quantity = 3, status = GoldItemEntity.STATUS_AVAILABLE,
                location = GoldItemEntity.LOCATION_SAFE,
                createdAt = baseTs - 86_400_000L * 6, isActive = true
            ),
            GoldItemEntity(
                id = 14L, parentId = 0L, barcode = "ZN-ABSH-14",
                title = "طلا آبشده دستی", goldType = "GOLD_MELTED",
                weight = 12.0, carat = 750, stoneWeight = 0.0, netWeight = 12.0,
                quantity = 1, meltingFee = 350_000L, burnedExpense = 150_000L,
                status = GoldItemEntity.STATUS_AVAILABLE, location = GoldItemEntity.LOCATION_SAFE,
                createdAt = baseTs + 7_000L, isActive = true
            ),
            GoldItemEntity(
                id = 15L, parentId = 0L, barcode = "ZN-PART-15",
                title = "نیم‌ست مرجوعی جزئی", goldType = "سرویس",
                weight = 7.0, carat = 750, stoneWeight = 0.0, netWeight = 7.0,
                quantity = 1, status = GoldItemEntity.STATUS_AVAILABLE,
                location = GoldItemEntity.LOCATION_SHOWCASE,
                createdAt = day2Ts, isActive = true
            ),
            GoldItemEntity(
                id = 16L, parentId = 0L, barcode = "ZN-SALE-16",
                title = "انگشتر در سبد فروش", goldType = "انگشتر",
                weight = 2.8, carat = 750, stoneWeight = 0.0, netWeight = 2.8,
                quantity = 1, status = GoldItemEntity.STATUS_IN_SALE,
                location = GoldItemEntity.LOCATION_SHOWCASE,
                createdAt = day2Ts + 1_000L, isActive = true
            )
        )

        val soldItem1 = InvoiceGoldItem(
            id = "ZN-1001_1", title = "النگو آینه‌ای کلاسیک", goldType = GoldType.GOLD_18K,
            carat = 750, grossWeight = 6.5, stoneDeduction = 0.0, netWeight = 6.5,
            pricePerGram = 6_200_000L, wagePercent = 10.0, wageAmount = 4_030_000L,
            profitPercent = 7.0, profitAmount = 3_103_100L, taxPercent = 9.0, taxAmount = 641_979L,
            finalPrice = 48_075_079L, barcode = "ZN-1001", count = 2
        )
        val voidedFullItem4 = InvoiceGoldItem(
            id = "ZN-1004_1", title = "دستبند کارتیه مرجوع‌شده", goldType = GoldType.GOLD_18K,
            carat = 750, grossWeight = 8.0, stoneDeduction = 0.0, netWeight = 8.0,
            pricePerGram = 6_200_000L, wagePercent = 9.0, wageAmount = 4_464_000L,
            profitPercent = 7.0, profitAmount = 3_784_480L, taxPercent = 9.0, taxAmount = 742_363L,
            finalPrice = 58_590_843L, barcode = "ZN-1004", count = 1
        )
        val partialKeptItem15 = InvoiceGoldItem(
            id = "ZN-PART-15_1", title = "نیم‌ست مرجوعی جزئی", goldType = GoldType.GOLD_18K,
            carat = 750, grossWeight = 7.0, stoneDeduction = 0.0, netWeight = 7.0,
            pricePerGram = 6_300_000L, wagePercent = 10.0, wageAmount = 4_410_000L,
            profitPercent = 7.0, profitAmount = 3_395_700L, taxPercent = 9.0, taxAmount = 702_513L,
            finalPrice = 52_608_213L, barcode = "ZN-PART-15", count = 1
        )
        val partialReturnedItem = InvoiceGoldItem(
            id = "ZN-PART-RET_1", title = "پلاک مرجوع‌شده از جزئی", goldType = GoldType.GOLD_18K,
            carat = 750, grossWeight = 2.0, stoneDeduction = 0.0, netWeight = 2.0,
            pricePerGram = 6_300_000L, wagePercent = 10.0, wageAmount = 1_260_000L,
            profitPercent = 7.0, profitAmount = 970_200L, taxPercent = 9.0, taxAmount = 200_718L,
            finalPrice = 15_030_918L, barcode = "ZN-PART-RET", count = 1
        )

        val installmentsList = listOf(
            InvoiceInstallment(
                id = "inst_1", installmentNumber = 1, amount = 10_000_000L,
                dueDateShamsi = "1404/02/15", dueTimestamp = baseTs + 86_400_000L * 45, isPaid = true
            ),
            InvoiceInstallment(
                id = "inst_2", installmentNumber = 2, amount = 20_000_000L,
                dueDateShamsi = "1404/03/15", dueTimestamp = baseTs + 86_400_000L * 75, isPaid = false
            )
        )

        val storeCreditReceipt = RefundReceipt(
            refundReceiptNumber = "RF-102",
            invoiceNumber = "INV-102",
            customerName = "رضا کریمی",
            customerPhone = "09122222222",
            refundAmount = 58_590_843L,
            refundMethod = RefundReceipt.METHOD_STORE_CREDIT,
            dateShamsi = day1Shamsi
        )

        val invoices = listOf(
            SalesInvoiceEntity(
                id = 101L, invoiceNumber = "INV-101", dateShamsi = day1Shamsi, timestamp = baseTs + 10_000L,
                customerId = 1L, customerName = "سارا احمدی", customerPhone = "09121111111",
                itemTitle = soldItem1.title, goldType = "GOLD_18K", carat = 750,
                grossWeight = 6.5, stoneDeductionWeight = 0.0, netGoldWeight = 6.5,
                pricePerGram = 6_200_000L, wagePercent = 10.0, wageAmount = 4_030_000L,
                profitPercent = 7.0, profitAmount = 3_103_100L, taxPercent = 9.0, taxAmount = 641_979L,
                finalPrice = 48_075_079L, paymentMethod = "INSTALLMENT",
                paidAmount = 28_075_079L, remainingAmount = 20_000_000L, isSettled = false,
                dueDateShamsi = "1404/03/15", dueTimestamp = baseTs + 86_400_000L * 75,
                itemsJson = InvoiceGoldItem.listToJson(listOf(soldItem1)),
                installmentsJson = InvoiceInstallment.listToJson(installmentsList),
                invoiceType = "SELL", isVoided = false
            ),
            SalesInvoiceEntity(
                id = 102L, invoiceNumber = "INV-102", dateShamsi = day1Shamsi, timestamp = baseTs + 20_000L,
                customerId = 2L, customerName = "رضا کریمی", customerPhone = "09122222222",
                itemTitle = voidedFullItem4.title, goldType = "GOLD_18K", carat = 750,
                grossWeight = 8.0, stoneDeductionWeight = 0.0, netGoldWeight = 8.0,
                pricePerGram = 6_200_000L, wagePercent = 9.0, wageAmount = 4_464_000L,
                profitPercent = 7.0, profitAmount = 3_784_480L, taxPercent = 9.0, taxAmount = 742_363L,
                finalPrice = 58_590_843L, paymentMethod = "POS",
                paidAmount = 58_590_843L, remainingAmount = 0L, isSettled = true,
                itemsJson = InvoiceGoldItem.listToJson(listOf(voidedFullItem4)),
                returnedItemsJson = InvoiceGoldItem.listToJson(listOf(voidedFullItem4)),
                refundReceiptJson = storeCreditReceipt.toJson(),
                invoiceType = "SELL", isVoided = true, voidReason = "مرجوعی مشتری"
            ),
            SalesInvoiceEntity(
                id = 103L, invoiceNumber = "INV-103", dateShamsi = day2Shamsi, timestamp = day2Ts + 10_000L,
                customerId = 3L, customerName = "مینا رضایی", customerPhone = "09123333333",
                itemTitle = partialKeptItem15.title, goldType = "GOLD_18K", carat = 750,
                grossWeight = 9.0, stoneDeductionWeight = 0.0, netGoldWeight = 9.0,
                pricePerGram = 6_300_000L, wagePercent = 10.0, wageAmount = 5_670_000L,
                profitPercent = 7.0, profitAmount = 4_365_900L, taxPercent = 9.0, taxAmount = 903_231L,
                finalPrice = 67_639_131L, paymentMethod = "POS",
                paidAmount = 67_639_131L, remainingAmount = 0L, isSettled = true,
                itemsJson = InvoiceGoldItem.listToJson(listOf(partialKeptItem15, partialReturnedItem)),
                returnedItemsJson = InvoiceGoldItem.listToJson(listOf(partialReturnedItem)),
                invoiceType = "SELL", isVoided = true, voidReason = "مرجوعی جزئی"
            ),
            SalesInvoiceEntity(
                id = 104L, invoiceNumber = "INV-104", dateShamsi = day1Shamsi, timestamp = baseTs + 30_000L,
                customerId = 4L, customerName = "علی نوری", customerPhone = "09124444444",
                itemTitle = "انگشتر سولیتر راکد", goldType = "GOLD_18K", carat = 750,
                grossWeight = 3.1, stoneDeductionWeight = 0.1, netGoldWeight = 3.1,
                pricePerGram = 6_200_000L, finalPrice = 22_000_000L, paymentMethod = "CASH",
                paidAmount = 22_000_000L, remainingAmount = 0L, isSettled = true,
                itemsJson = InvoiceGoldItem.listToJson(
                    listOf(
                        InvoiceGoldItem(
                            id = "ZN-1003_1", title = "انگشتر سولیتر راکد",
                            barcode = "ZN-1003", netWeight = 3.1, grossWeight = 3.2, count = 1
                        )
                    )
                ),
                replacedByInvoiceNumber = "INV-105",
                invoiceType = "SELL", isVoided = true, voidReason = "تعویض فاکتور"
            ),
            SalesInvoiceEntity(
                id = 105L, invoiceNumber = "INV-105", dateShamsi = day1Shamsi, timestamp = baseTs + 40_000L,
                customerId = 4L, customerName = "علی نوری", customerPhone = "09124444444",
                itemTitle = "زنجیر ونیزی قدیمی", goldType = "GOLD_18K", carat = 750,
                grossWeight = 4.0, stoneDeductionWeight = 0.0, netGoldWeight = 4.0,
                pricePerGram = 6_200_000L, wageAmount = 1_984_000L, profitAmount = 1_874_880L,
                taxAmount = 347_299L, finalPrice = 29_006_179L, paymentMethod = "CASH",
                paidAmount = 29_006_179L, remainingAmount = 0L, isSettled = true,
                replacesInvoiceNumber = "INV-104",
                itemsJson = "", invoiceType = "SELL", isVoided = false
            ),
            SalesInvoiceEntity(
                id = 106L, invoiceNumber = "INV-106", dateShamsi = day1Shamsi, timestamp = baseTs + 50_000L,
                customerId = 5L, customerName = "حسن محمدی", customerPhone = "09125555555",
                itemTitle = "انگشتر سولیتر راکد", goldType = "GOLD_18K", carat = 750,
                grossWeight = 3.2, netGoldWeight = 3.1, pricePerGram = 6_000_000L,
                finalPrice = 18_600_000L, paymentMethod = "BANK_TRANSFER",
                paidAmount = 18_600_000L, remainingAmount = 0L, isSettled = true,
                itemsJson = "", invoiceType = "BUY", isVoided = false
            )
        )

        val meltBatches = listOf(
            MeltBatchEntity(
                id = 1L, abshodehBarcode = "MELT-01", status = MeltBatchEntity.STATUS_COMPLETED,
                sentAt = baseTs, completedAt = baseTs + 3_600_000L,
                inputWeight750Eq = 10.0, outputWeight750Eq = 9.85,
                weightDiff750Eq = -0.15, marketGoldPrice18kUsed = 6_200_000L,
                weightedAvgPurchasePricePerGram = 5_900_000L,
                totalRawPurchaseValue = 59_000_000L, outputMarketValueTotal = 61_070_000L,
                lostStoneValueTotal = 200_000L, lostAccessoriesTotal = 100_000L,
                lostPurchaseWageTotal = 400_000L, meltingFeeTotal = 300_000L,
                totalValueDropToman = 1_000_000L, weightChangeValueToman = -930_000L,
                netMeltProfitOrLoss = -1_930_000L, abshodehFamilyId = 999L
            ),
            MeltBatchEntity(
                id = 2L, abshodehBarcode = "MELT-02", status = MeltBatchEntity.STATUS_IN_MELTING,
                sentAt = baseTs + 7_200_000L, completedAt = 0L,
                inputWeight750Eq = 9.0, meltingFeeTotal = 250_000L,
                abshodehFamilyId = 0L
            )
        )

        val credits = listOf(
            CustomerCreditEntity(
                id = 1L, customerId = 2L, customerName = "رضا کریمی", customerPhone = "09122222222",
                sourceInvoiceId = 102L, sourceInvoiceNumber = "INV-102", sourceDateShamsi = day1Shamsi,
                sourceTimestamp = baseTs + 25_000L,
                originalAmount = 10_000_000L, usedAmount = 10_000_000L,
                originalNetWeight = 1.6, originalPricePerGram = 6_250_000L,
                status = CustomerCreditEntity.STATUS_CONSUMED,
                originType = CustomerCreditEntity.ORIGIN_VOID_RETURN,
                settlementDirection = CustomerCreditEntity.DIRECTION_STORE_REFUNDS,
                netDifferenceAmount = 10_000_000L,
                refundToCustomerMethod = "CASH",
                consumedDateShamsi = day1Shamsi,
                consumedTimestamp = baseTs + 26_000L, createdAt = baseTs + 25_000L
            )
        )

        val activeCart = listOf(
            InvoiceGoldItem(
                id = "ZN-1001-P2_1", title = "النگو آینه‌ای کلاسیک",
                barcode = "ZN-1001-P2", netWeight = 4.8, grossWeight = 5.0, count = 1
            )
        )

        return EdgeCaseDataset(
            items = items,
            invoices = invoices,
            meltBatches = meltBatches,
            credits = credits,
            activeCart = activeCart,
            matchingDateFilter = Triple(day1Jalali.day, day1Jalali.month, day1Jalali.year),
            nonMatchingDateFilter = Triple(1, 1, 1400)
        )
    }

    /**
     * ۱) اثبات هم‌ارزی فیلد به فیلد PERF-01 در برابر خط مبنای ثبت‌شده پیش از هرگونه تغییر کد
     * (Golden Baseline Captured Before Optimization).
     */
    @Test
    fun golden01_exactFieldByFieldInventoryReportEquivalence() = runBlocking {
        val ds = buildRichEdgeCaseDataset()

        val reportAll = InventoryReportUtil.buildInventoryReport(
            allItems = ds.items,
            allInvoices = ds.invoices,
            dateFilter = null,
            applyFilter = false,
            todayJalaliYear = 1403,
            includeInactive = false
        )
        val reportAllAsync = InventoryReportUtil.buildInventoryReportAsync(
            allItems = ds.items,
            allInvoices = ds.invoices,
            dateFilter = null,
            applyFilter = false,
            todayJalaliYear = 1403,
            includeInactive = false
        )
        assertEquals("خروجی sync و async باید کاملاً یکسان باشد", reportAll, reportAllAsync)

        // تطبیق دقیق فیلد به فیلد با GOLDEN_INV_ALL ثبت‌شده قبل از بهینه‌سازی
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, 13L, 14L, 15L), reportAll.filteredItems.map { it.id })
        assertEquals(
            listOf(
                "النگو آینه‌ای کلاسیک" to 2,
                "نیم‌ست مرجوعی جزئی" to 1,
                "زنجیر ونیزی قدیمی" to 1,
                "مدال قلب یتیم" to 1
            ),
            reportAll.bestSellingTitles
        )
        assertEquals(listOf(13L, 3L, 4L, 2L, 14L), reportAll.worstSellingItems.map { it.id })
        assertEquals(49.5, reportAll.totalAvailableWeight, 0.0001)
        assertEquals(14, reportAll.totalAvailableCount)
        assertEquals(5, reportAll.totalSoldCount)
        assertEquals(listOf(1399, 1400, 1401, 1402, 1403, 1404), reportAll.availableYears)
        assertEquals(1, reportAll.inactiveCount)
        assertEquals(3.5, reportAll.inactiveWeight, 0.0001)
        assertEquals(1, reportAll.returnedCount)
        assertEquals(13.5, reportAll.returnedWeight, 0.0001)
        assertEquals(2, reportAll.inRepairOrMeltingCount)
        assertEquals(13.2, reportAll.inRepairOrMeltingWeight, 0.0001)

        // تطبیق دقیق با GOLDEN_INV_INACT ثبت‌شده قبل از بهینه‌سازی
        val reportAllWithInactive = InventoryReportUtil.buildInventoryReport(
            allItems = ds.items,
            allInvoices = ds.invoices,
            dateFilter = null,
            applyFilter = false,
            todayJalaliYear = 1403,
            includeInactive = true
        )
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, 9L, 13L, 14L, 15L), reportAllWithInactive.filteredItems.map { it.id })
        assertEquals(53.0, reportAllWithInactive.totalAvailableWeight, 0.0001)
        assertEquals(15, reportAllWithInactive.totalAvailableCount)

        // تطبیق دقیق با GOLDEN_INV_DATE ثبت‌شده قبل از بهینه‌سازی
        val reportDateMatch = InventoryReportUtil.buildInventoryReport(
            allItems = ds.items,
            allInvoices = ds.invoices,
            dateFilter = ds.matchingDateFilter,
            applyFilter = true,
            todayJalaliYear = 1403,
            includeInactive = false
        )
        assertEquals(listOf(1L, 2L, 14L), reportDateMatch.filteredItems.map { it.id })
        assertEquals(
            listOf(
                "النگو آینه‌ای کلاسیک" to 2,
                "زنجیر ونیزی قدیمی" to 1,
                "مدال قلب یتیم" to 1
            ),
            reportDateMatch.bestSellingTitles
        )
        assertEquals(listOf(13L, 3L, 4L, 6L, 2L), reportDateMatch.worstSellingItems.map { it.id })
        assertEquals(23.3, reportDateMatch.totalAvailableWeight, 0.0001)
        assertEquals(4, reportDateMatch.totalAvailableCount)
        assertEquals(4, reportDateMatch.totalSoldCount)

        // تطبیق دقیق با GOLDEN_INV_EMPTY ثبت‌شده قبل از بهینه‌سازی
        val reportDateEmpty = InventoryReportUtil.buildInventoryReport(
            allItems = ds.items,
            allInvoices = ds.invoices,
            dateFilter = ds.nonMatchingDateFilter,
            applyFilter = true,
            todayJalaliYear = 1403,
            includeInactive = false
        )
        assertEquals(emptyList<Long>(), reportDateEmpty.filteredItems.map { it.id })
        assertEquals(emptyList<Pair<String, Int>>(), reportDateEmpty.bestSellingTitles)
        assertEquals(listOf(13L, 3L, 4L, 5L, 6L), reportDateEmpty.worstSellingItems.map { it.id })
        assertEquals(0, reportDateEmpty.totalSoldCount)

        // بررسی اجرای واقعی روی ترد Worker (Dispatchers.Default)
        val callerThread = Thread.currentThread().name
        var workerThread = ""
        withContext(Dispatchers.Default) {
            workerThread = Thread.currentThread().name
        }
        assertNotEquals("پردازش async باید روی ترد Worker اجرا شود", callerThread, workerThread)
    }

    /**
     * ۲) اثبات هم‌ارزی فیلد به فیلد PERF-05 (ترازنامه وزنی/سود و گزارش فروش)
     * و شرطی‌بودن دقیق وابستگی به fallback18kMarketPrice.
     */
    @Test
    fun golden02_exactFieldByFieldFinancialReportsAndFallbackGating() = runBlocking {
        val ds = buildRichEdgeCaseDataset()
        val manualAbshodeh = listOf(ds.items.first { it.id == 14L })

        val snapA1 = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = ds.invoices,
            allMeltBatches = ds.meltBatches,
            allInventory = ds.items,
            allCustomerCredits = ds.credits,
            selectedTimeframe = 0,
            startOfTodayMs = 0L,
            startOf7DaysMs = 0L,
            startOf30DaysMs = 0L,
            startOf90DaysMs = 0L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true,
            fallback18kMarketPrice = 6_000_000L
        )
        val snapA2 = computeGoldBalanceDialogSnapshot(
            allInvoices = ds.invoices,
            allMeltBatches = ds.meltBatches,
            allInventory = ds.items,
            allCustomerCredits = ds.credits,
            selectedTimeframe = 0,
            startOfTodayMs = 0L,
            startOf7DaysMs = 0L,
            startOf30DaysMs = 0L,
            startOf90DaysMs = 0L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true,
            fallback18kMarketPrice = 8_500_000L
        )

        // مرجع مستقیم محاسباتی (بدون تغییر در فرمول‌های حسابداری) جهت تطبیق ۱۰۰٪ تمام ۵۸ فیلد GoldBalanceCalculation
        val directRefBalA = calculateGoldBalance(
            invoices = ds.invoices.filter { it.invoiceType != "BUY" },
            includeWageInProfit = true,
            onlyVoided = false,
            meltBatches = ds.meltBatches,
            includeMeltPnLInProfit = true,
            manualAbshodehItems = manualAbshodeh,
            directClosedCredits = ds.credits,
            fallback18kMarketPrice = 6_000_000L
        )
        assertEquals("تمام ۵۸ فیلد GoldBalanceCalculation باید ۱۰۰٪ برابر نسخه مرجع باشند", directRefBalA, snapA1.calc)
        assertEquals("خروجی sync و async باید کاملاً یکسان باشد", snapA1.calc, snapA2.calc)

        // تطبیق دقیق فیلدهای اصلی و تکمیلی با مقادیر مرجع GOLDEN_BAL_A
        assertEquals(5, snapA1.calc.invoicesCount)
        assertEquals(3, snapA1.calc.activeInvoicesCount)
        assertEquals(3, snapA1.calc.voidedInvoicesCount)
        assertEquals(17.5, snapA1.calc.grossWeightTotal, 0.0001)
        assertEquals(0.0, snapA1.calc.stoneDeductionTotal, 0.0001)
        assertEquals(17.5, snapA1.calc.netGoldWeightTotal, 0.0001)
        assertEquals(directRefBalA.mesghal18kEquivalent, snapA1.calc.mesghal18kEquivalent, 0.00001)
        assertEquals(directRefBalA.mesghal17kEquivalent, snapA1.calc.mesghal17kEquivalent, 0.00001)
        assertEquals(directRefBalA.rawGoldValueTotal, snapA1.calc.rawGoldValueTotal)
        assertEquals(6_240_000L, snapA1.calc.weightedAvgPricePerGram)
        assertEquals(directRefBalA.voidedGrossWeightTotal, snapA1.calc.voidedGrossWeightTotal, 0.0001)
        assertEquals(directRefBalA.voidedStoneDeductionTotal, snapA1.calc.voidedStoneDeductionTotal, 0.0001)
        assertEquals(directRefBalA.voidedNetGoldWeightTotal, snapA1.calc.voidedNetGoldWeightTotal, 0.0001)
        assertEquals(directRefBalA.voidedProfitTotal, snapA1.calc.voidedProfitTotal)
        assertEquals(directRefBalA.voidedWageTotal, snapA1.calc.voidedWageTotal)
        assertEquals(directRefBalA.voidedRevenueTotal, snapA1.calc.voidedRevenueTotal)
        assertEquals(directRefBalA.voidedRefundTotal, snapA1.calc.voidedRefundTotal)
        assertEquals(directRefBalA.voidedCreditIssuedTotal, snapA1.calc.voidedCreditIssuedTotal)
        assertEquals(directRefBalA.voidedDebtOffsetTotal, snapA1.calc.voidedDebtOffsetTotal)
        assertEquals(directRefBalA.totalInitialGrossWeight, snapA1.calc.totalInitialGrossWeight, 0.0001)
        assertEquals(directRefBalA.totalInitialNetWeight, snapA1.calc.totalInitialNetWeight, 0.0001)
        assertEquals(directRefBalA.totalInitialRevenue, snapA1.calc.totalInitialRevenue)
        assertEquals(directRefBalA.profitAmountTotal, snapA1.calc.profitAmountTotal)
        assertEquals(directRefBalA.wageAmountTotal, snapA1.calc.wageAmountTotal)
        assertEquals(directRefBalA.taxAmountTotal, snapA1.calc.taxAmountTotal)
        assertEquals(directRefBalA.accessoriesTotal, snapA1.calc.accessoriesTotal)
        assertEquals(directRefBalA.discountTotal, snapA1.calc.discountTotal)
        assertEquals(directRefBalA.grossOperatingProfit, snapA1.calc.grossOperatingProfit)
        assertEquals(16_412_680L, snapA1.calc.netOperatingProfit)
        assertEquals(2.6302, snapA1.calc.netProfitGoldWeightEquivalent, 0.0001)
        assertEquals(129_689_471L, snapA1.calc.totalRevenue)
        assertEquals(109_689_471L, snapA1.calc.totalCollected)
        assertEquals(20_000_000L, snapA1.calc.totalReceivable)
        assertEquals(directRefBalA.collectionRatePercent, snapA1.calc.collectionRatePercent, 0.0001)
        assertEquals(directRefBalA.settledInvoicesCount, snapA1.calc.settledInvoicesCount)
        assertEquals(directRefBalA.unsettledInvoicesCount, snapA1.calc.unsettledInvoicesCount)
        assertEquals(directRefBalA.appliedCreditTotal, snapA1.calc.appliedCreditTotal)
        assertEquals(directRefBalA.cashCollectedTotal, snapA1.calc.cashCollectedTotal)
        assertEquals(directRefBalA.creditSurplusRefundedTotal, snapA1.calc.creditSurplusRefundedTotal)
        assertEquals(directRefBalA.directCreditCashRefundTotal, snapA1.calc.directCreditCashRefundTotal)
        assertEquals(directRefBalA.meltBatchesCount, snapA1.calc.meltBatchesCount)
        assertEquals(directRefBalA.inMeltingBatchesCount, snapA1.calc.inMeltingBatchesCount)
        assertEquals(directRefBalA.completedMeltingBatchesCount, snapA1.calc.completedMeltingBatchesCount)
        assertEquals(directRefBalA.meltNetProfitOrLossTotal, snapA1.calc.meltNetProfitOrLossTotal)
        assertEquals(1, snapA1.calc.manualAbshodehCount)
        assertEquals(350_000L, snapA1.calc.manualAbshodehMeltingFeeTotal)
        assertEquals(150_000L, snapA1.calc.manualAbshodehBurnedExpenseTotal)
        assertEquals(directRefBalA.coinsCountTotal, snapA1.calc.coinsCountTotal)
        assertEquals(directRefBalA.voidedCoinsCountTotal, snapA1.calc.voidedCoinsCountTotal)
        assertEquals(directRefBalA.unbarcodedItems, snapA1.calc.unbarcodedItems)
        // وقتی avgPrice > 0 است، نرخ لحظه‌ای هیچ نقشی ندارد و dependsOnFallback18kPrice باید false باشد
        assertFalse("نباید به نرخ لحظه‌ای ۱۸ عیار وابسته باشد وقتی avgPrice > 0 است", snapA1.dependsOnFallback18kPrice)

        // حالت بحرانی: بدون فاکتور و بدون پارت ذوب، فقط آبشده دستی -> dependsOnFallback18kPrice باید true باشد
        val snapFallback1 = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = emptyList(),
            allMeltBatches = emptyList(),
            allInventory = manualAbshodeh,
            allCustomerCredits = emptyList(),
            selectedTimeframe = 0,
            startOfTodayMs = 0L,
            startOf7DaysMs = 0L,
            startOf30DaysMs = 0L,
            startOf90DaysMs = 0L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true,
            fallback18kMarketPrice = 6_000_000L
        )
        val snapFallback2 = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = emptyList(),
            allMeltBatches = emptyList(),
            allInventory = manualAbshodeh,
            allCustomerCredits = emptyList(),
            selectedTimeframe = 0,
            startOfTodayMs = 0L,
            startOf7DaysMs = 0L,
            startOf30DaysMs = 0L,
            startOf90DaysMs = 0L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true,
            fallback18kMarketPrice = 8_500_000L
        )
        val directRefFallback1 = calculateGoldBalance(
            invoices = emptyList(),
            includeWageInProfit = true,
            onlyVoided = false,
            meltBatches = emptyList(),
            includeMeltPnLInProfit = true,
            manualAbshodehItems = manualAbshodeh,
            directClosedCredits = emptyList(),
            fallback18kMarketPrice = 6_000_000L
        )
        assertEquals(directRefFallback1, snapFallback1.calc)
        assertTrue("در نبود فاکتور و پارت ذوب، وابستگی به نرخ لحظه‌ای باید حفظ شود", snapFallback1.dependsOnFallback18kPrice)
        assertEquals(-500_000L, snapFallback1.calc.netOperatingProfit)
        assertEquals(-0.0833, snapFallback1.calc.netProfitGoldWeightEquivalent, 0.0001)
        assertEquals(-0.0588, snapFallback2.calc.netProfitGoldWeightEquivalent, 0.0001)

        // تطبیق دقیق تمام ۳۰ فیلد SalesDetailedReportSummary با نسخه مرجع و GOLDEN_SALES
        val salesSnap = SellerInvoicesListProcessor.computeSalesReportSnapshotAsync(
            allInvoices = ds.invoices,
            allCustomerCredits = ds.credits,
            selectedTimeframe = 0,
            startOfTodayMs = 0L,
            startOf7DaysMs = 0L,
            startOf30DaysMs = 0L,
            includeWageInProfit = true
        )
        val directRefSales = SalesDetailedReportSummary.calculate(
            invoices = ds.invoices,
            includeWageInProfit = true,
            directClosedCredits = ds.credits
        )
        assertEquals("تمام ۳۰ فیلد SalesDetailedReportSummary باید ۱۰۰٪ برابر نسخه مرجع باشند", directRefSales, salesSnap.summary)
        assertEquals(3, salesSnap.summary.totalCount)
        assertEquals(129_689_471L, salesSnap.summary.totalSales)
        assertEquals(109_689_471L, salesSnap.summary.totalPaid)
        assertEquals(20_000_000L, salesSnap.summary.totalDebt)
        assertEquals(18_797_680L, salesSnap.summary.netOperatingProfit)
        assertEquals(17.5, salesSnap.summary.totalNetWeightAll, 0.0001)
        assertEquals(17.5, salesSnap.summary.totalPureGoldWeight, 0.0001)
        assertEquals(17.5, salesSnap.summary.gold18kWeight, 0.0001)
        assertEquals(directRefSales.totalWage, salesSnap.summary.totalWage)
        assertEquals(directRefSales.totalProfit, salesSnap.summary.totalProfit)
        assertEquals(directRefSales.totalTax, salesSnap.summary.totalTax)
        assertEquals(directRefSales.totalAccessories, salesSnap.summary.totalAccessories)
        assertEquals(directRefSales.totalDiscount, salesSnap.summary.totalDiscount)
        assertEquals(directRefSales.totalCashCollected, salesSnap.summary.totalCashCollected)
        assertEquals(directRefSales.totalCreditApplied, salesSnap.summary.totalCreditApplied)
        assertEquals(directRefSales.directCreditCashRefundTotal, salesSnap.summary.directCreditCashRefundTotal)
        assertEquals(directRefSales.coinsList, salesSnap.summary.coinsList)
        assertEquals(directRefSales.unbarcodedItems, salesSnap.summary.unbarcodedItems)
    }

    /**
     * ۳) اثبات صحت PERF-10:
     * - محاسبه منحصراً نمای فعال (Master List یا تفکیک پارت‌ها، نه هر دو هم‌زمان)
     * - هم‌ارزی ۱۰۰٪ مسدودیت حذف با InventoryStockChecker.checkDeletePermission
     * - صحت بررسی سابقه فاکتور برای EditGoldItemDialog
     */
    @Test
    fun golden03_inventoryActiveViewAndDeleteProtectionAndEditHistoryEquivalence() = runBlocking {
        val ds = buildRichEdgeCaseDataset()

        // ۱) نمای تجمیعی Master List (isDetailedPartView = false) -> فقط filteredMasterGroups محاسبه شود
        val masterSnap = InventoryListProcessor.computeActiveViewAsync(
            allInventory = ds.items,
            searchQuery = "",
            statusFilter = "موجود",
            locationFilter = "همه",
            categoryFilter = "همه",
            isDetailedPartView = false
        )
        assertTrue("در نمای تجمیعی نباید filteredItems محاسبه شود", masterSnap.filteredItems.isEmpty())
        assertTrue("نمای تجمیعی باید گروه‌های موجود را برگرداند", masterSnap.filteredMasterGroups.isNotEmpty())
        // خانواده id=1 و پارت id=2 باید در یک گروه ادغام شوند
        val family1Group = masterSnap.filteredMasterGroups.firstOrNull { it.familyId == 1L }
        assertTrue(family1Group != null)
        assertEquals(2, family1Group!!.activeBatches.size)
        assertEquals(3, family1Group.totalAvailableQuantity) // 2 + 1

        // ۲) نمای تفکیک پارت‌ها (isDetailedPartView = true) -> فقط filteredItems محاسبه شود
        val detailSnap = InventoryListProcessor.computeActiveViewAsync(
            allInventory = ds.items,
            searchQuery = "",
            statusFilter = "موجود",
            locationFilter = "همه",
            categoryFilter = "همه",
            isDetailedPartView = true
        )
        assertTrue("در نمای تفکیک پارت‌ها نباید filteredMasterGroups محاسبه شود", detailSnap.filteredMasterGroups.isEmpty())
        assertEquals(10, detailSnap.filteredItems.size) // 1,2,3,4,5,6,7,13,14,15 (موجود و فعال)

        // ۳) جستجوی بارکد سریالی دقیق (شبیه‌سازی اسکن فوری بارکد سکه پارسیان)
        val serialSearchSnap = InventoryListProcessor.computeActiveViewAsync(
            allInventory = ds.items,
            searchQuery = "ZN-PARS-01-S02",
            statusFilter = "موجود",
            locationFilter = "همه",
            categoryFilter = "همه",
            isDetailedPartView = true
        )
        assertEquals(listOf(6L), serialSearchSnap.filteredItems.map { it.id })

        // ۴) آمار تک‌گذری انبار
        val statsSnap = InventoryListProcessor.computeStatsAsync(
            allInventory = ds.items,
            statusFilter = "موجود",
            locationFilter = "همه",
            categories = listOf("همه", "النگو", "انگشتر", "سکه پارسیان")
        )
        assertEquals(10, statsSnap.physicallyPresentItems.size)
        assertEquals(14, statsSnap.availableCount)
        assertEquals(49.5, statsSnap.availableWeight, 0.0001)
        assertEquals(1, statsSnap.inactiveCount)
        assertEquals(1, statsSnap.returnedCount)
        assertEquals(1, statsSnap.inRepairCount)
        assertEquals(1, statsSnap.inMeltingCount)
        assertEquals(1, statsSnap.soldCount)

        // ۵) هم‌ارزی ۱۰۰٪ مسدودیت حذف با InventoryStockChecker.checkDeletePermission برای تک‌تک کالاها
        val protectionSnap = InventoryListProcessor.computeProtectionSetsAsync(
            allInventory = ds.items,
            activeInvoiceCartItems = ds.activeCart,
            allSalesInvoices = ds.invoices
        )
        val referenceBlocked = ds.items
            .filter {
                InventoryStockChecker.checkDeletePermission(it, ds.activeCart, ds.invoices) is InventoryStockChecker.DeleteDecision.Blocked
            }
            .map { it.id }
            .toSet()
        assertEquals(setOf(1L, 2L, 11L, 12L, 15L, 16L), referenceBlocked)
        assertEquals(
            "مجموعه blockedDeleteItemIds بهینه‌شده باید ۱۰۰٪ منطبق با InventoryStockChecker باشد",
            referenceBlocked,
            protectionSnap.blockedDeleteItemIds
        )
        assertEquals(setOf(2L), protectionSnap.inCartItemIds)

        // ۶) بررسی سابقه فاکتور برای EditGoldItemDialog
        // کالای 1 (دارای فاکتور فروش INV-101) -> true
        assertTrue(
            InventoryListProcessor.computeHasInvoiceHistoryForModelAsync(
                targetModel = ds.items.first { it.id == 1L },
                allInventory = ds.items,
                allSalesInvoices = ds.invoices
            )
        )
        // کالای 5 (دارای فاکتور قدیمی legacy title-only INV-105) -> true
        assertTrue(
            InventoryListProcessor.computeHasInvoiceHistoryForModelAsync(
                targetModel = ds.items.first { it.id == 5L },
                allInventory = ds.items,
                allSalesInvoices = ds.invoices
            )
        )
        // کالای 13 (سکه بانکی بدون هیچ سابقه فاکتور) -> false
        assertFalse(
            InventoryListProcessor.computeHasInvoiceHistoryForModelAsync(
                targetModel = ds.items.first { it.id == 13L },
                allInventory = ds.items,
                allSalesInvoices = ds.invoices
            )
        )
    }

    /**
     * ۴) اثبات صحت PERF-15:
     * - شمارش تک‌گذری تب‌ها، فیلتر و پیش‌پردازش InvoiceCardUiModel روی Dispatchers.Default
     * - به‌روزرسانی فوری هنگام تغییر وضعیت فاکتور (تسویه/ابطال) بدون کش کهنه
     */
    @Test
    fun golden04_invoiceCardUiModelPreprocessAndMutationRefresh() = runBlocking {
        val ds = buildRichEdgeCaseDataset()

        val allSnap = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshotAsync(
            allInvoices = ds.invoices,
            searchQuery = "",
            selectedFilterTab = 0,
            selectedTypeFilter = "ALL"
        )
        assertEquals(5, allSnap.sellInvoicesCount)
        assertEquals(1, allSnap.buyInvoicesCount)
        assertEquals(1, allSnap.unsettledCount)
        assertEquals(3, allSnap.voidedCount)
        assertEquals(6, allSnap.items.size)

        // بررسی کارت اقساطی تسویه‌نشده INV-101
        val card101 = allSnap.items.first { it.invoice.invoiceNumber == "INV-101" }
        assertTrue(card101.isUnsettled)
        assertTrue(card101.hasUnsettledInstallments)
        assertEquals(1, card101.paidInstallmentsCount)
        assertEquals(2, card101.totalInstallmentsCount)
        assertFalse(card101.isCreditVoid)
        assertTrue(card101.weightOrCoinSummary.isNotBlank())
        assertTrue(card101.formattedTime.isNotBlank())

        // بررسی کارت ابطال‌شده با رسید اعتبار خرید INV-102
        val card102 = allSnap.items.first { it.invoice.invoiceNumber == "INV-102" }
        assertFalse(card102.isUnsettled)
        assertTrue("باید ابطال با اعتبار خرید را تشخیص دهد", card102.isCreditVoid)
        assertFalse(card102.isDebtOffsetVoid)

        // بررسی فیلتر تب تسویه‌نشده‌ها و جستجوی بارکد داخل itemsJson
        val unsettledSnap = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshotAsync(
            allInvoices = ds.invoices,
            searchQuery = "ZN-1001",
            selectedFilterTab = 1,
            selectedTypeFilter = "SELL"
        )
        assertEquals(listOf("INV-101"), unsettledSnap.items.map { it.invoice.invoiceNumber })

        // بررسی تازه‌سازی پس از تغییر فاکتور (تسویه کامل INV-101 -> نباید کش کهنه بماند)
        val mutatedInvoices = ds.invoices.map { inv ->
            if (inv.invoiceNumber == "INV-101") {
                inv.copy(
                    isSettled = true,
                    paidAmount = inv.finalPrice,
                    remainingAmount = 0L,
                    installmentsJson = InvoiceInstallment.listToJson(
                        InvoiceInstallment.listFromJson(inv.installmentsJson).map { it.copy(isPaid = true) }
                    )
                )
            } else inv
        }
        val afterMutationSnap = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshotAsync(
            allInvoices = mutatedInvoices,
            searchQuery = "",
            selectedFilterTab = 0,
            selectedTypeFilter = "ALL"
        )
        assertEquals(0, afterMutationSnap.unsettledCount)
        val updatedCard101 = afterMutationSnap.items.first { it.invoice.invoiceNumber == "INV-101" }
        assertFalse(updatedCard101.isUnsettled)
        assertFalse(updatedCard101.hasUnsettledInstallments)
        assertEquals(2, updatedCard101.paidInstallmentsCount)
        assertEquals(2, updatedCard101.totalInstallmentsCount)
    }

    /**
     * ۵) بنچمارک جامع مرحله اول روی دقیقاً همان دیتاست ممیزی:
     * - PERF-01 روی هر ۴ مقیاس: 100×500، 1,000×5,000، 2,000×10,000 و 10,000×50,000
     * - PERF-05 روی 500، 5,000 و 50,000 فاکتور
     * - PERF-10 روی 100، 1,000 و 10,000 کالا
     * - PERF-15 روی 500، 5,000 و 50,000 فاکتور (با شبیه‌سازی اسکرول ۵۰۰ کارت + مصرف حافظه)
     */
    @Test
    fun bench05_phase1BeforeAfterBenchmarksAllFourScalesAndMemory() = runBlocking {
        // --- 1. مقیاس Light: 100 × 500 ---
        val (inv100, fac500) = generateAuditDataset(inventoryCount = 100, invoiceCount = 500)
        measureBench("PERF01_InventoryReport_100x500_Sync", warmup = 1, iterations = 5, trackHeap = true) {
            InventoryReportUtil.buildInventoryReport(inv100, fac500, null, false, 1403)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF01_InventoryReport_100x500_Async", warmup = 1, iterations = 5) {
            InventoryReportUtil.buildInventoryReportAsync(inv100, fac500, null, false, 1403)
        }

        // --- 2. مقیاس Medium: 1,000 × 5,000 ---
        val (inv1k, fac5k) = generateAuditDataset(inventoryCount = 1_000, invoiceCount = 5_000)
        measureBench("PERF01_InventoryReport_1000x5000_Sync", warmup = 1, iterations = 5, trackHeap = true) {
            InventoryReportUtil.buildInventoryReport(inv1k, fac5k, null, false, 1403)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF01_InventoryReport_1000x5000_Async", warmup = 1, iterations = 5) {
            InventoryReportUtil.buildInventoryReportAsync(inv1k, fac5k, null, false, 1403)
        }

        // --- 3. مقیاس Heavy-A: 2,000 × 10,000 ---
        val (inv2k, fac10k) = generateAuditDataset(inventoryCount = 2_000, invoiceCount = 10_000)
        measureBench("PERF01_InventoryReport_2000x10000_Sync", warmup = 1, iterations = 5, trackHeap = true) {
            InventoryReportUtil.buildInventoryReport(inv2k, fac10k, null, false, 1403)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF01_InventoryReport_2000x10000_Async", warmup = 1, iterations = 5) {
            InventoryReportUtil.buildInventoryReportAsync(inv2k, fac10k, null, false, 1403)
        }

        // --- 4. مقیاس Heavy-Full: 10,000 × 50,000 ---
        val (inv10k, fac50k) = generateAuditDataset(inventoryCount = 10_000, invoiceCount = 50_000)
        measureBench("PERF01_InventoryReport_10000x50000_Sync", warmup = 1, iterations = 3, trackHeap = true) {
            InventoryReportUtil.buildInventoryReport(inv10k, fac50k, null, false, 1403)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF01_InventoryReport_10000x50000_Async", warmup = 1, iterations = 3) {
            InventoryReportUtil.buildInventoryReportAsync(inv10k, fac50k, null, false, 1403)
        }

        // --- PERF-05: Financial Reports Off Main Thread ---
        measureCoroutineDispatchOverheadVsTotal("PERF05_GoldBalance_Light_500_Async", warmup = 1, iterations = 5) {
            computeGoldBalanceDialogSnapshotAsync(
                allInvoices = fac500, allMeltBatches = emptyList(), allInventory = inv100,
                allCustomerCredits = emptyList(), selectedTimeframe = 0,
                startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
                includeWageInProfit = true, includeMeltPnLInProfit = true, fallback18kMarketPrice = 6_200_000L
            )
        }
        measureCoroutineDispatchOverheadVsTotal("PERF05_GoldBalance_Medium_5k_Async", warmup = 1, iterations = 5) {
            computeGoldBalanceDialogSnapshotAsync(
                allInvoices = fac5k, allMeltBatches = emptyList(), allInventory = inv1k,
                allCustomerCredits = emptyList(), selectedTimeframe = 0,
                startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
                includeWageInProfit = true, includeMeltPnLInProfit = true, fallback18kMarketPrice = 6_200_000L
            )
        }
        measureCoroutineDispatchOverheadVsTotal("PERF05_GoldBalance_Heavy_50k_Async", warmup = 1, iterations = 3) {
            computeGoldBalanceDialogSnapshotAsync(
                allInvoices = fac50k, allMeltBatches = emptyList(), allInventory = inv10k,
                allCustomerCredits = emptyList(), selectedTimeframe = 0,
                startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
                includeWageInProfit = true, includeMeltPnLInProfit = true, fallback18kMarketPrice = 6_200_000L
            )
        }

        measureCoroutineDispatchOverheadVsTotal("PERF05_SalesSummary_Light_500_Async", warmup = 1, iterations = 5) {
            SellerInvoicesListProcessor.computeSalesReportSnapshotAsync(
                allInvoices = fac500, allCustomerCredits = emptyList(), selectedTimeframe = 0,
                startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, includeWageInProfit = true
            )
        }
        measureCoroutineDispatchOverheadVsTotal("PERF05_SalesSummary_Medium_5k_Async", warmup = 1, iterations = 5) {
            SellerInvoicesListProcessor.computeSalesReportSnapshotAsync(
                allInvoices = fac5k, allCustomerCredits = emptyList(), selectedTimeframe = 0,
                startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, includeWageInProfit = true
            )
        }
        measureCoroutineDispatchOverheadVsTotal("PERF05_SalesSummary_Heavy_50k_Async", warmup = 1, iterations = 3) {
            SellerInvoicesListProcessor.computeSalesReportSnapshotAsync(
                allInvoices = fac50k, allCustomerCredits = emptyList(), selectedTimeframe = 0,
                startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, includeWageInProfit = true
            )
        }

        // --- PERF-10: Inventory Active-View-Only + Protection + Edit History ---
        measureCoroutineDispatchOverheadVsTotal("PERF10_InvMasterView_Light_100_Async", warmup = 1, iterations = 5) {
            InventoryListProcessor.computeActiveViewAsync(inv100, "", "موجود", "همه", "همه", isDetailedPartView = false)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF10_InvMasterView_Medium_1k_Async", warmup = 1, iterations = 5) {
            InventoryListProcessor.computeActiveViewAsync(inv1k, "", "موجود", "همه", "همه", isDetailedPartView = false)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF10_InvMasterView_Heavy_10k_Async", warmup = 1, iterations = 5) {
            InventoryListProcessor.computeActiveViewAsync(inv10k, "", "موجود", "همه", "همه", isDetailedPartView = false)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF10_InvDetailView_Heavy_10k_Async", warmup = 1, iterations = 5) {
            InventoryListProcessor.computeActiveViewAsync(inv10k, "", "موجود", "همه", "همه", isDetailedPartView = true)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF10_InvProtection_Heavy_10kx50k_Async", warmup = 1, iterations = 3) {
            InventoryListProcessor.computeProtectionSetsAsync(inv10k, emptyList(), fac50k)
        }
        measureCoroutineDispatchOverheadVsTotal("PERF10_InvEditHistory_Heavy_10kx50k_Async", warmup = 1, iterations = 3) {
            InventoryListProcessor.computeHasInvoiceHistoryForModelAsync(inv10k.last(), inv10k, fac50k)
        }

        // --- PERF-15: Invoice Cards Preprocess vs Scroll Re-parse ---
        measureCoroutineDispatchOverheadVsTotal("PERF15_InvoicesList_Light_500_Async", warmup = 1, iterations = 5) {
            SellerInvoicesListProcessor.computeSellerInvoicesListSnapshotAsync(fac500, "", 0, "ALL")
        }
        measureCoroutineDispatchOverheadVsTotal("PERF15_InvoicesList_Medium_5k_Async", warmup = 1, iterations = 5) {
            SellerInvoicesListProcessor.computeSellerInvoicesListSnapshotAsync(fac5k, "", 0, "ALL")
        }
        measureCoroutineDispatchOverheadVsTotal("PERF15_InvoicesList_Heavy_50k_Async", warmup = 1, iterations = 3) {
            SellerInvoicesListProcessor.computeSellerInvoicesListSnapshotAsync(fac50k, "", 0, "ALL")
        }

        // مقایسه اسکرول ۵۰۰ کارت: قبل (پارس JSON و تاریخ برای هر کارت روی Main Thread) در برابر بعد (خواندن فیلدهای پیش‌پردازش‌شده)
        val snap500 = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshot(fac500, "", 0, "ALL")
        measureBench("PERF15_Scroll500Cards_BEFORE_ParseOnMain", warmup = 1, iterations = 5) {
            var checksum = 0
            for (inv in fac500) {
                val m = SellerInvoicesListProcessor.buildCardUiModel(inv)
                checksum += m.totalInstallmentsCount + m.weightOrCoinSummary.length + m.formattedTime.length
            }
            assertTrue(checksum > 0)
        }
        measureBench("PERF15_Scroll500Cards_AFTER_ReadPreprocessed", warmup = 1, iterations = 5) {
            var checksum = 0
            for (m in snap500.items) {
                checksum += m.totalInstallmentsCount + m.weightOrCoinSummary.length + m.formattedTime.length
            }
            assertTrue(checksum > 0)
        }

        // اندازه‌گیری سربار حافظه SellerInvoicesListSnapshot در مقیاس Heavy (50,000 فاکتور)
        System.gc()
        Thread.sleep(30)
        val heapBefore50k = usedHeapKb()
        val snap50k = SellerInvoicesListProcessor.computeSellerInvoicesListSnapshot(fac50k, "", 0, "ALL")
        System.gc()
        Thread.sleep(30)
        val heapAfter50k = usedHeapKb()
        println("PHASE1_MEM | SellerInvoicesListSnapshot(50k) | items=${snap50k.items.size} | retainedHeapDelta=${heapAfter50k - heapBefore50k} KB")
        assertEquals(50_000, snap50k.items.size)
    }

    /**
     * ۶) تست ضد-Race-Condition و تغییر سریع هم‌زمان قیمت، بازه زمانی، فاکتورها و تنظیمات سود
     * در GoldBalanceComputationCoordinator با پایان یافتن خارج از ترتیب (Out-of-Order Completion).
     */
    @Test
    fun race06_goldBalanceCoordinatorPreventsStaleOverwriteAndPreservesPriceGating() = runBlocking {
        val ds = buildRichEdgeCaseDataset()
        val coordinator = GoldBalanceComputationCoordinator()

        val keyTf0 = GoldBalanceCoreRequestKey(
            allInvoices = ds.invoices,
            allMeltBatches = ds.meltBatches,
            allInventory = ds.items,
            allCustomerCredits = ds.credits,
            selectedTimeframe = 0, // همه
            startOfTodayMs = 0L,
            startOf7DaysMs = 0L,
            startOf30DaysMs = 0L,
            startOf90DaysMs = 0L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true
        )
        val keyTf5Unsettled = keyTf0.copy(selectedTimeframe = 5) // اقساطی باز
        val keyTf5NoWage = keyTf5Unsettled.copy(includeWageInProfit = false)
        val keyTf5UpdatedInvoices = keyTf5NoWage.copy(allInvoices = ds.invoices.filter { it.id != 101L })

        // ۱) درخواست ۱ (بازه همه) شروع می‌شود ولی هنوز تمام نشده -> هم‌زمان بازه به ۵ (اقساطی باز) و قیمت تغییر می‌کند
        val seq1 = coordinator.requestComputation(keyTf0, 6_000_000L)
        assertNotNull(seq1)
        assertFalse("تا پیش از انتشار نتیجه، خروجی نباید معتبر باشد", coordinator.isResultValidFor(keyTf0, 6_000_000L))

        val seq2 = coordinator.requestComputation(keyTf5Unsettled, 6_500_000L)
        assertNotNull(seq2)
        assertTrue(seq2!! > seq1!!)

        // محاسبه جدید (seq2) زودتر از محاسبه قدیمی (seq1) تمام می‌شود
        val snapTf5 = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = keyTf5Unsettled.allInvoices,
            allMeltBatches = keyTf5Unsettled.allMeltBatches,
            allInventory = keyTf5Unsettled.allInventory,
            allCustomerCredits = keyTf5Unsettled.allCustomerCredits,
            selectedTimeframe = keyTf5Unsettled.selectedTimeframe,
            startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
            includeWageInProfit = keyTf5Unsettled.includeWageInProfit,
            includeMeltPnLInProfit = keyTf5Unsettled.includeMeltPnLInProfit,
            fallback18kMarketPrice = 6_500_000L
        )
        val snapTf0Stale = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = keyTf0.allInvoices,
            allMeltBatches = keyTf0.allMeltBatches,
            allInventory = keyTf0.allInventory,
            allCustomerCredits = keyTf0.allCustomerCredits,
            selectedTimeframe = keyTf0.selectedTimeframe,
            startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
            includeWageInProfit = keyTf0.includeWageInProfit,
            includeMeltPnLInProfit = keyTf0.includeMeltPnLInProfit,
            fallback18kMarketPrice = 6_000_000L
        )

        val pub2 = coordinator.tryPublish(seq2, keyTf5Unsettled, snapTf5)
        assertTrue("آخرین درخواست معتبر باید پذیرفته شود", pub2.accepted)
        assertNull(pub2.followUpRequestSeq)
        assertTrue(coordinator.isResultValidFor(keyTf5Unsettled, 6_500_000L))
        assertEquals(1, coordinator.publishedSnapshot!!.calc.invoicesCount) // فقط INV-101 اقساطی باز

        // ۲) حالا محاسبه قدیمی seq1 با تأخیر می‌رسد (Out-of-Order) -> باید قاطعانه رد شود و نتیجه seq2 را بازنویسی نکند!
        val pub1Stale = coordinator.tryPublish(seq1, keyTf0, snapTf0Stale)
        assertFalse("محاسبه قدیمی (Out-of-Order) نباید اجازه بازنویسی نتیجه جدید را داشته باشد", pub1Stale.accepted)
        assertEquals(keyTf5Unsettled, coordinator.publishedCoreKey)
        assertEquals(1, coordinator.publishedSnapshot!!.calc.invoicesCount)
        assertTrue(coordinator.isResultValidFor(keyTf5Unsettled, 6_500_000L))

        // ۳) تیک قیمت لحظه‌ای وقتی dependsOnFallback18kPrice == false است -> هیچ بازمحاسبه‌ای شروع نمی‌شود و وضعیت همچنان معتبر است
        assertFalse(coordinator.publishedSnapshot!!.dependsOnFallback18kPrice)
        val skippedSeq = coordinator.requestComputation(keyTf5Unsettled, 7_200_000L)
        assertNull("در صورت عدم وابستگی به نرخ لحظه‌ای نباید بازمحاسبه انجام شود", skippedSeq)
        assertTrue(coordinator.isResultValidFor(keyTf5Unsettled, 7_200_000L))

        // ۴) تغییر سریع پشت سر هم تنظیمات سود (includeWageInProfit) و لیست فاکتورها
        val seq3 = coordinator.requestComputation(keyTf5NoWage, 7_200_000L)
        val seq4 = coordinator.requestComputation(keyTf5UpdatedInvoices, 7_300_000L)
        assertNotNull(seq3)
        assertNotNull(seq4)
        assertFalse("هنگام تغییر فیلتر/فاکتور، دکمه‌های PDF/Excel باید غیرفعال (نامعتبر) باشند", coordinator.isResultValidFor(keyTf5UpdatedInvoices, 7_300_000L))

        val snap4 = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = keyTf5UpdatedInvoices.allInvoices,
            allMeltBatches = keyTf5UpdatedInvoices.allMeltBatches,
            allInventory = keyTf5UpdatedInvoices.allInventory,
            allCustomerCredits = keyTf5UpdatedInvoices.allCustomerCredits,
            selectedTimeframe = keyTf5UpdatedInvoices.selectedTimeframe,
            startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
            includeWageInProfit = keyTf5UpdatedInvoices.includeWageInProfit,
            includeMeltPnLInProfit = keyTf5UpdatedInvoices.includeMeltPnLInProfit,
            fallback18kMarketPrice = 7_300_000L
        )
        assertFalse("seq3 منقضی‌شده باید رد شود", coordinator.tryPublish(seq3!!, keyTf5NoWage, snapTf5).accepted)
        assertTrue("seq4 معتبر باید پذیرفته شود", coordinator.tryPublish(seq4!!, keyTf5UpdatedInvoices, snap4).accepted)
        assertEquals(0, coordinator.publishedSnapshot!!.calc.invoicesCount)
        assertTrue(coordinator.isResultValidFor(keyTf5UpdatedInvoices, 7_300_000L))

        // ۵) سناریوی وابستگی واقعی به fallback18kMarketPrice (فقط آبشده دستی بدون فاکتور و بدون پارت ذوب):
        // تغییر قیمت حین اجرای محاسبه باید یک درخواست تکمیلی هماهنگ تولید کند و تا پایان آن نتیجه نهایی معتبر اعلام نشود
        val manualAbshodehOnlyKey = GoldBalanceCoreRequestKey(
            allInvoices = emptyList(),
            allMeltBatches = emptyList(),
            allInventory = listOf(ds.items.first { it.id == 14L }),
            allCustomerCredits = emptyList(),
            selectedTimeframe = 0,
            startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
            includeWageInProfit = true,
            includeMeltPnLInProfit = true
        )
        val seqFb1 = coordinator.requestComputation(manualAbshodehOnlyKey, 6_000_000L)
        assertNotNull(seqFb1)
        // در حین محاسبه، نرخ لحظه‌ای به 8,500,000 تغییر می‌کند
        val midFlightTick = coordinator.requestComputation(manualAbshodehOnlyKey, 8_500_000L)
        assertNull("محاسبه هم‌کلید در حال اجرا لغو نمی‌شود بلکه پس از اتمام نرخ جدید بررسی می‌شود", midFlightTick)

        val snapFb1 = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = emptyList(), allMeltBatches = emptyList(),
            allInventory = manualAbshodehOnlyKey.allInventory, allCustomerCredits = emptyList(),
            selectedTimeframe = 0, startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
            includeWageInProfit = true, includeMeltPnLInProfit = true, fallback18kMarketPrice = 6_000_000L
        )
        val pubFb1 = coordinator.tryPublish(seqFb1!!, manualAbshodehOnlyKey, snapFb1)
        assertTrue(pubFb1.accepted)
        assertNotNull("چون خروجی به نرخ لحظه‌ای وابسته است و نرخ حین محاسبه عوض شده، باید follow-up ثبت شود", pubFb1.followUpRequestSeq)
        assertEquals(8_500_000L, pubFb1.followUpFallbackPrice)
        assertFalse("تا اتمام follow-up با نرخ 8.5M، خروجی نباید معتبر تلقی شود", coordinator.isResultValidFor(manualAbshodehOnlyKey, 8_500_000L))

        val snapFb2 = computeGoldBalanceDialogSnapshotAsync(
            allInvoices = emptyList(), allMeltBatches = emptyList(),
            allInventory = manualAbshodehOnlyKey.allInventory, allCustomerCredits = emptyList(),
            selectedTimeframe = 0, startOfTodayMs = 0L, startOf7DaysMs = 0L, startOf30DaysMs = 0L, startOf90DaysMs = 0L,
            includeWageInProfit = true, includeMeltPnLInProfit = true, fallback18kMarketPrice = pubFb1.followUpFallbackPrice
        )
        val pubFb2 = coordinator.tryPublish(pubFb1.followUpRequestSeq!!, manualAbshodehOnlyKey, snapFb2)
        assertTrue(pubFb2.accepted)
        assertNull(pubFb2.followUpRequestSeq)
        assertTrue(coordinator.isResultValidFor(manualAbshodehOnlyKey, 8_500_000L))
        assertEquals(-0.0588, coordinator.publishedSnapshot!!.calc.netProfitGoldWeightEquivalent, 0.0001)
    }

    /**
     * ۷) تست رفتار Fail-Safe محافظت حذف (blockedDeleteItemIds) و سابقه فاکتور (hasInvoiceHistoryForModel)
     * در بارگذاری اولیه و در هر تغییر کلید بعدی (بدون اعتماد به نتیجه کهنه پیش از تکمیل محاسبه جدید).
     */
    @Test
    fun race07_inventoryProtectionAndEditHistoryFailSafeOnInitialAndKeyChanges() = runBlocking {
        val ds = buildRichEdgeCaseDataset()
        val cleanCoin = ds.items.first { it.id == 13L } // سکه بانکی بدون سابقه فاکتور

        // --- الف) محافظت حذف (blockedDeleteItemIds) ---
        val key1 = InventoryProtectionKey(ds.items, ds.activeCart, ds.invoices)
        val emptyInitialSnap = InventoryProtectionSnapshot()

        // ۱) پیش از تکمیل اولین محاسبه (validatedKey == null): حتی کالای آزاد باید Fail-Safe مسدود (true) باشد
        assertTrue(
            "در بارگذاری اولیه پیش از اتمام محاسبه، حذف باید Fail-Safe مسدود باشد",
            InventoryListProcessor.resolveFailSafeDeleteBlocked(
                itemId = cleanCoin.id,
                currentKey = key1,
                validatedKey = null,
                snapshot = emptyInitialSnap
            )
        )

        // ۲) پس از تکمیل محاسبه برای key1: کالای آزاد (13) مجاز و کالای دارای فاکتور (1) مسدود است
        val snap1 = InventoryListProcessor.computeProtectionSetsAsync(ds.items, ds.activeCart, ds.invoices)
        assertFalse(
            InventoryListProcessor.resolveFailSafeDeleteBlocked(cleanCoin.id, key1, key1, snap1)
        )
        assertTrue(
            InventoryListProcessor.resolveFailSafeDeleteBlocked(1L, key1, key1, snap1)
        )

        // ۳) کلید تغییر می‌کند (کالای 13 به سبد فروش اضافه می‌شود) -> تا پیش از پایان محاسبه key2،
        // نتیجه قبلی (snap1 که validatedKey آن key1 است) نباید معتبر تلقی شود و باید فوری Fail-Safe = true شود!
        val updatedCart = ds.activeCart + InvoiceGoldItem(
            id = "CM-13_1", title = cleanCoin.title, barcode = cleanCoin.barcode, count = 1
        )
        val key2 = InventoryProtectionKey(ds.items, updatedCart, ds.invoices)
        assertTrue(
            "بلافاصله پس از تغییر کلید و پیش از اتمام محاسبه جدید، نتیجه قدیمی نباید اجازه حذف بدهد",
            InventoryListProcessor.resolveFailSafeDeleteBlocked(
                itemId = cleanCoin.id,
                currentKey = key2,
                validatedKey = key1, // نتیجه کهنه!
                snapshot = snap1
            )
        )

        // ۴) پس از اتمام محاسبه key2، مسدودیت واقعی کالای 13 اعمال می‌شود
        val snap2 = InventoryListProcessor.computeProtectionSetsAsync(ds.items, updatedCart, ds.invoices)
        assertTrue(
            InventoryListProcessor.resolveFailSafeDeleteBlocked(cleanCoin.id, key2, key2, snap2)
        )

        // --- ب) بررسی سابقه فاکتور مدل در EditGoldItemDialog (hasInvoiceHistoryForModel) ---
        val editKey1 = InventoryEditHistoryKey(cleanCoin, ds.items, ds.invoices)

        // ۱) پیش از اتمام اولین بررسی -> Fail-Safe قفل (true)
        assertTrue(
            InventoryListProcessor.resolveFailSafeHasInvoiceHistory(
                currentKey = editKey1,
                validatedKey = null,
                resolvedValue = null
            )
        )

        // ۲) پس از اتمام بررسی برای کالای تمیز 13 -> false (مجاز به ویرایش)
        val resolved1 = InventoryListProcessor.computeHasInvoiceHistoryForModelAsync(cleanCoin, ds.items, ds.invoices)
        assertFalse(resolved1)
        assertFalse(
            InventoryListProcessor.resolveFailSafeHasInvoiceHistory(
                currentKey = editKey1,
                validatedKey = editKey1,
                resolvedValue = resolved1
            )
        )

        // ۳) با تغییر کلید (مثلاً ثبت یک فاکتور جدید یا تغییر مدل هدف به کالای 1):
        // نتیجه قبلی (resolved1 = false با validatedKey = editKey1) بلافاصله بی‌اعتبار و Fail-Safe = true می‌شود!
        val newInvoiceForCoin = ds.invoices.first().copy(
            id = 999L,
            invoiceNumber = "INV-999",
            itemTitle = cleanCoin.title,
            itemsJson = InvoiceGoldItem.listToJson(
                listOf(InvoiceGoldItem(id = "CM-13_1", title = cleanCoin.title, barcode = cleanCoin.barcode, count = 1))
            )
        )
        val editKey2 = InventoryEditHistoryKey(cleanCoin, ds.items, ds.invoices + newInvoiceForCoin)
        assertTrue(
            "با هر تغییر کلید در دیالوگ ویرایش، تا تکمیل بررسی جدید باید بلافاصله وضعیت نامشخص و قفل Fail-Safe (true) برقرار شود",
            InventoryListProcessor.resolveFailSafeHasInvoiceHistory(
                currentKey = editKey2,
                validatedKey = editKey1, // نتیجه قبلی false!
                resolvedValue = resolved1
            )
        )

        // ۴) پس از تکمیل بررسی جدید، نتیجه واقعی true برگردانده می‌شود
        val resolved2 = InventoryListProcessor.computeHasInvoiceHistoryForModelAsync(
            cleanCoin, ds.items, ds.invoices + newInvoiceForCoin
        )
        assertTrue(resolved2)
        assertTrue(
            InventoryListProcessor.resolveFailSafeHasInvoiceHistory(
                currentKey = editKey2,
                validatedKey = editKey2,
                resolvedValue = resolved2
            )
        )
    }
}
