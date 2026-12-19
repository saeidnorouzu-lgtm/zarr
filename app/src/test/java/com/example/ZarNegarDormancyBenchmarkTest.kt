package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.PriceStatus
import com.example.data.util.DormancyBaseSnapshot
import com.example.data.util.DormancyPreset
import com.example.data.util.DormancySortOption
import com.example.data.util.InventoryDormancyUtil
import com.example.data.util.InventoryStockChecker
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * بنچمارک واقعی عملکرد مسیر گزارش رکود و سرمایه راکد روی دیتابیس Room واقعی (فایل‌محور).
 * نکته شفاف‌سازی: این اعداد روی JVM / Robolectric اندازه‌گیری شده‌اند و معادل سرعت دستگاه فیزیکی اندروید نیستند.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarDormancyBenchmarkTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private data class TimingStats(val minMs: Double, val medianMs: Double, val maxMs: Double) {
        fun format(): String = String.format(Locale.US, "min=%.2fms median=%.2fms max=%.2fms", minMs, medianMs, maxMs)
    }

    private suspend fun measure(warmups: Int = 2, iterations: Int = 10, block: suspend () -> Unit): TimingStats {
        repeat(warmups) { block() }
        val samples = DoubleArray(iterations)
        for (i in 0 until iterations) {
            val t0 = System.nanoTime()
            block()
            samples[i] = (System.nanoTime() - t0) / 1_000_000.0
        }
        samples.sort()
        val median = if (samples.size % 2 == 1) {
            samples[samples.size / 2]
        } else {
            (samples[samples.size / 2 - 1] + samples[samples.size / 2]) / 2.0
        }
        return TimingStats(samples.first(), median, samples.last())
    }

    private fun buildMarket(nowMs: Long): List<MarketItem> = listOf(
        MarketItem("geram18", "طلا ۱۸", 6_000_000.0, "6,000,000", 0.0, emptyList(), MarketIconType.GOLD_BAR, symbolKey = "geram18", status = PriceStatus.VALID, sourceTimestamp = nowMs, fetchTimestamp = nowMs),
        MarketItem("geram24", "طلا ۲۴", 8_000_000.0, "8,000,000", 0.0, emptyList(), MarketIconType.GOLD_BAR, symbolKey = "geram24", status = PriceStatus.VALID, sourceTimestamp = nowMs, fetchTimestamp = nowMs),
        MarketItem("sekee", "امامی", 75_000_000.0, "75,000,000", 0.0, emptyList(), MarketIconType.FULL_COIN, symbolKey = "sekee", status = PriceStatus.VALID, sourceTimestamp = nowMs, fetchTimestamp = nowMs)
    )

    private fun buildSampleItems(count: Int, nowMs: Long): List<GoldItemEntity> {
        val locations = listOf("ویترین ۱", "ویترین ۲", "گاوصندوق", "کارگاه")
        return (1..count).map { i ->
            val ageDays = (i % 420).toLong()
            GoldItemEntity(
                id = i.toLong(),
                title = "پارت طلا $i",
                barcode = "BC-${10000 + i}",
                goldType = if (i % 10 == 0) "سکه تمام امامی" else "GOLD_18K",
                weight = if (i % 10 == 0) 8.133 else 5.0 + (i % 15) * 0.5,
                netWeight = if (i % 10 == 0) 8.133 else 5.0 + (i % 15) * 0.5,
                carat = if (i % 10 == 0) 0 else 750,
                quantity = 1,
                location = locations[i % locations.size],
                status = GoldItemEntity.STATUS_AVAILABLE,
                isActive = true,
                createdAt = nowMs - ageDays * 86_400_000L,
                initialQuantity = 1,
                initialNetWeight = 5.0,
                initialCostBasis = 30_000_000L + (i % 20) * 1_000_000L,
                remainingCostBasis = 30_000_000L + (i % 20) * 1_000_000L,
                costBasisStatus = GoldItemEntity.COST_BASIS_COMPLETE
            )
        }
    }

    @Test
    fun `benchmark dormancy engine on 1k 5k 10k items and real Room DB with 50k and 100k events`() = runTest {
        val nowMs = 1_790_856_000_000L // 2026-10-01
        val market = buildMarket(nowMs)

        // ۱. بنچمارک الگوریتمی در حافظه برای 1k / 5k / 10k کالا
        for (itemCount in listOf(1_000, 5_000, 10_000)) {
            val items = buildSampleItems(itemCount, nowMs)
            val eventAgg = (1..itemCount step 4).map { i ->
                com.example.data.db.ItemDormancyEventAgg(
                    itemId = i.toLong(),
                    eventType = InventoryPartEventEntity.EVENT_PARTIAL_SOLD,
                    lastTimestamp = nowMs - (i % 150) * 86_400_000L
                )
            }
            val indexStats = measure(warmups = 2, iterations = 10) {
                val indexed = InventoryDormancyUtil.indexEventsByItem(eventAgg)
                assertTrue(indexed.isNotEmpty())
            }
            val indexed = InventoryDormancyUtil.indexEventsByItem(eventAgg)
            val snap = DormancyBaseSnapshot(items, indexed)
            var lastReport = InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D90, nowMs)
            val reportStats = measure(warmups = 2, iterations = 10) {
                lastReport = InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D90, nowMs)
            }
            val presetStats = measure(warmups = 2, iterations = 10) {
                InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D30, nowMs)
            }
            val filterSortStats = measure(warmups = 2, iterations = 10) {
                InventoryDormancyUtil.filterAndSortItems(
                    lastReport.dormantItems,
                    searchQuery = "۱۰۲",
                    locationFilter = "ویترین ۱",
                    sortOption = DormancySortOption.COST_BASIS_DESC
                )
            }
            println("[BENCH-JVM] items=$itemCount | index={${indexStats.format()}} | report90={${reportStats.format()}} | preset30={${presetStats.format()}} | searchSort={${filterSortStats.format()}} | dormant=${lastReport.dormantItemCount}")
            assertEquals(itemCount, lastReport.totalSellableItemCount)
        }

        // ۲. بنچمارک واقعی فایل‌محور Room برای 50k و 100k رویداد
        for ((itemCount, eventCount) in listOf(1_000 to 50_000, 5_000 to 100_000)) {
            val dbFile = File.createTempFile("zarnegar_bench_${itemCount}_${eventCount}_", ".db", context.cacheDir)
            dbFile.delete()
            val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
                .allowMainThreadQueries()
                .build()
            try {
                val items = buildSampleItems(itemCount, nowMs)
                db.inventoryDao().insertItems(items)

                val chunkSize = 2_000
                var inserted = 0
                val eventTypes = arrayOf(
                    InventoryPartEventEntity.EVENT_LOCATION_TRANSFER,
                    InventoryPartEventEntity.EVENT_EDITED,
                    InventoryPartEventEntity.EVENT_PARTIAL_SOLD,
                    InventoryPartEventEntity.EVENT_RETURNED
                )
                while (inserted < eventCount) {
                    val count = minOf(chunkSize, eventCount - inserted)
                    val batch = (0 until count).map { offset ->
                        val seq = inserted + offset
                        val itemId = ((seq % itemCount) + 1).toLong()
                        InventoryPartEventEntity(
                            itemId = itemId,
                            familyId = itemId,
                            barcode = "BC-${10000 + itemId}",
                            itemTitle = "پارت $itemId",
                            eventType = eventTypes[seq % eventTypes.size],
                            timestamp = nowMs - ((seq % 300) * 86_400_000L)
                        )
                    }
                    db.inventoryPartEventDao().insertEvents(batch)
                    inserted += count
                }

                var fetchedItems = emptyList<GoldItemEntity>()
                var fetchedAgg = emptyList<com.example.data.db.ItemDormancyEventAgg>()
                val roomItemsStats = measure(warmups = 2, iterations = 10) {
                    fetchedItems = db.inventoryDao().getAllInventoryList().filter { InventoryStockChecker.isSellableAvailable(it) }
                }
                val roomEventsStats = measure(warmups = 2, iterations = 10) {
                    fetchedAgg = db.inventoryPartEventDao().getLatestDormancyEventsByItem()
                }
                val endToEndStats = measure(warmups = 2, iterations = 10) {
                    val indexed = InventoryDormancyUtil.indexEventsByItem(fetchedAgg)
                    InventoryDormancyUtil.buildDormancyReport(DormancyBaseSnapshot(fetchedItems, indexed), market, DormancyPreset.D90, nowMs)
                }
                println("[BENCH-ROOM-JVM] items=$itemCount events=$eventCount | readItems={${roomItemsStats.format()}} | aggEvents={${roomEventsStats.format()}} | buildReport={${endToEndStats.format()}} | aggRows=${fetchedAgg.size}")
                assertEquals(itemCount, fetchedItems.size)
                assertTrue(fetchedAgg.isNotEmpty())
            } finally {
                db.close()
                dbFile.delete()
                File(dbFile.absolutePath + "-wal").delete()
                File(dbFile.absolutePath + "-shm").delete()
            }
        }
    }
}
