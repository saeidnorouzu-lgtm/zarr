package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.ItemDormancyEventAgg
import com.example.data.model.MarketIconType
import com.example.data.model.MarketItem
import com.example.data.model.PriceStatus
import com.example.data.util.DormancyAnchorType
import com.example.data.util.DormancyBaseSnapshot
import com.example.data.util.DormancyPreset
import com.example.data.util.DormancySortOption
import com.example.data.util.InventoryDormancyExportUtil
import com.example.data.util.InventoryDormancyUtil
import com.example.data.util.InventoryStockChecker
import com.example.data.util.InventoryValuationUtil
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.TimeZone

/**
 * تست‌های جامع موتور گزارش رکود و سرمایه راکد، خروجی‌های PDF/CSV و هم‌خوانی ارزش‌گذاری بازار (INV-03C).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [TestPdfDocumentShadow::class])
class ZarNegarDormancyReportTest {

    private val tehranTz: TimeZone = TimeZone.getTimeZone("Asia/Tehran")
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        TestPdfDocumentShadow.resetCounters()
    }

    private fun tehranTs(year: Int, month1Based: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        return Calendar.getInstance(tehranTz).apply {
            clear()
            set(year, month1Based - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun marketItem(
        symbolKey: String,
        price: Double,
        status: PriceStatus = PriceStatus.VALID,
        tsMs: Long,
        icon: MarketIconType = MarketIconType.GOLD_BAR
    ) = MarketItem(
        id = symbolKey,
        title = symbolKey,
        price = price,
        priceFormatted = price.toLong().toString(),
        changePercent = 0.0,
        sparklinePoints = emptyList(),
        iconType = icon,
        symbolKey = symbolKey,
        status = status,
        sourceTimestamp = tsMs,
        fetchTimestamp = tsMs
    )

    private fun defaultMarket(nowMs: Long): List<MarketItem> = listOf(
        marketItem("geram18", 6_000_000.0, PriceStatus.VALID, nowMs, MarketIconType.GOLD_BAR),
        marketItem("geram24", 8_000_000.0, PriceStatus.VALID, nowMs, MarketIconType.GOLD_BAR),
        marketItem("sekee", 75_000_000.0, PriceStatus.VALID, nowMs, MarketIconType.FULL_COIN),
        marketItem("nim", 40_000_000.0, PriceStatus.VALID, nowMs, MarketIconType.HALF_COIN),
        marketItem("rob", 22_000_000.0, PriceStatus.VALID, nowMs, MarketIconType.QUARTER_COIN)
    )

    private fun makeItem(
        id: Long,
        title: String = "النگو طلای ۱۸ عیار",
        barcode: String = "BC-$id",
        goldType: String = "GOLD_18K",
        weight: Double = 10.0,
        stoneWeight: Double = 0.0,
        carat: Int = 750,
        quantity: Int = 1,
        status: String = GoldItemEntity.STATUS_AVAILABLE,
        isActive: Boolean = true,
        createdAt: Long,
        location: String = "ویترین ۱",
        costBasis: Long = 50_000_000L,
        costStatus: String = GoldItemEntity.COST_BASIS_COMPLETE,
        serials: String = ""
    ): GoldItemEntity {
        val net = (weight - stoneWeight).coerceAtLeast(0.0)
        return GoldItemEntity(
            id = id,
            title = title,
            barcode = barcode,
            serialBarcodes = serials,
            goldType = goldType,
            weight = weight,
            stoneWeight = stoneWeight,
            netWeight = net,
            carat = carat,
            quantity = quantity,
            location = location,
            status = status,
            isActive = isActive,
            createdAt = createdAt,
            initialQuantity = quantity,
            initialNetWeight = net,
            initialCostBasis = costBasis,
            remainingCostBasis = costBasis,
            costBasisStatus = costStatus
        )
    }

    @Test
    fun `calendar day difference handles today midnight crossing and leap year`() {
        val sameDayMorning = tehranTs(2026, 6, 15, 0, 5)
        val sameDayNight = tehranTs(2026, 6, 15, 23, 55)
        assertEquals(0, InventoryDormancyUtil.computeCalendarDaysBetween(sameDayMorning, sameDayNight, tehranTz))

        // عبور از نیمه‌شب تهران (۲۳:۵۹ تا ۰۰:۰۱ فردا = ۱ روز تقویمی)
        val beforeMidnight = tehranTs(2026, 6, 15, 23, 59)
        val afterMidnight = tehranTs(2026, 6, 16, 0, 1)
        assertEquals(1, InventoryDormancyUtil.computeCalendarDaysBetween(beforeMidnight, afterMidnight, tehranTz))

        // سال کبیسه میلادی ۲۰۲۴ (۲۹ فوریه تا ۱ مارس = ۱ روز)
        val leapDay = tehranTs(2024, 2, 29, 10, 0)
        val mar1 = tehranTs(2024, 3, 1, 10, 0)
        assertEquals(1, InventoryDormancyUtil.computeCalendarDaysBetween(leapDay, mar1, tehranTz))

        // ۸۹ و ۹۰ روز دقیق
        val now = tehranTs(2026, 6, 15, 12, 0)
        val d89 = now - 89L * 86_400_000L
        val d90 = now - 90L * 86_400_000L
        assertEquals(89, InventoryDormancyUtil.computeCalendarDaysBetween(d89, now, tehranTz))
        assertEquals(90, InventoryDormancyUtil.computeCalendarDaysBetween(d90, now, tehranTz))
    }

    @Test
    fun `fixed dormancy presets contain exact 5 options with default 90 and inclusive threshold`() {
        assertEquals(listOf(30, 60, 90, 180, 365), DormancyPreset.entries.map { it.days })
        assertEquals(DormancyPreset.D90, DormancyPreset.DEFAULT)

        val now = tehranTs(2026, 10, 1, 12, 0)
        val items = listOf(
            makeItem(1, createdAt = now - 29L * 86_400_000L),
            makeItem(2, createdAt = now - 30L * 86_400_000L),
            makeItem(3, createdAt = now - 89L * 86_400_000L),
            makeItem(4, createdAt = now - 90L * 86_400_000L),
            makeItem(5, createdAt = now - 180L * 86_400_000L),
            makeItem(6, createdAt = now - 365L * 86_400_000L)
        )
        val snap = DormancyBaseSnapshot(items, emptyMap())
        val market = defaultMarket(now)

        assertEquals(listOf(6L, 5L, 4L, 3L, 2L), InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D30, now, tehranTz).dormantItems.map { it.item.id })
        assertEquals(listOf(6L, 5L, 4L, 3L), InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D60, now, tehranTz).dormantItems.map { it.item.id })
        assertEquals(listOf(6L, 5L, 4L), InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D90, now, tehranTz).dormantItems.map { it.item.id })
        assertEquals(listOf(6L, 5L), InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D180, now, tehranTz).dormantItems.map { it.item.id })
        assertEquals(listOf(6L), InventoryDormancyUtil.buildDormancyReport(snap, market, DormancyPreset.D365, now, tehranTz).dormantItems.map { it.item.id })
    }

    @Test
    fun `partial sale resets only that exact itemId and re-enters dormancy after 90 days`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val createdOld = now - 150L * 86_400_000L
        val partialSoldRecent = now - 10L * 86_400_000L

        val partA = makeItem(10, title = "مدل یکسان", barcode = "SAME-BC", createdAt = createdOld)
        val partB = makeItem(11, title = "مدل یکسان", barcode = "SAME-BC", createdAt = createdOld)
        val events = InventoryDormancyUtil.indexEventsByItem(
            listOf(
                ItemDormancyEventAgg(
                    itemId = partA.id,
                    eventType = InventoryPartEventEntity.EVENT_PARTIAL_SOLD,
                    lastTimestamp = partialSoldRecent
                )
            )
        )
        val snap = DormancyBaseSnapshot(listOf(partA, partB), events)
        val report = InventoryDormancyUtil.buildDormancyReport(snap, defaultMarket(now), DormancyPreset.D90, now, tehranTz)

        // پارت A از لیست ۹۰ روزه خارج می‌شود، ولی پارت B با همان مدل و بارکد همچنان راکد می‌ماند
        assertEquals(listOf(partB.id), report.dormantItems.map { it.item.id })

        // ۹۰ روز پس از فروش جزئی پارت A، دوباره وارد گزارش می‌شود با مبنای PARTIAL_SOLD
        val futureNow = partialSoldRecent + 90L * 86_400_000L
        val reportFuture = InventoryDormancyUtil.buildDormancyReport(snap, defaultMarket(futureNow), DormancyPreset.D90, futureNow, tehranTz)
        val recA = reportFuture.dormantItems.first { it.item.id == partA.id }
        assertEquals(90, recA.dormancyDays)
        assertEquals(DormancyAnchorType.PARTIAL_SOLD, recA.anchorType)
    }

    @Test
    fun `non-sale events never reset dormancy and repair completion never overwrites return date`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val createdOld = now - 120L * 86_400_000L
        val returnedTs = now - 95L * 86_400_000L
        val recentNonSaleTs = now - 2L * 86_400_000L

        val regular = makeItem(1, createdAt = createdOld)
        val returnedPart = makeItem(2, barcode = "BC-2-RET", createdAt = returnedTs)

        val events = InventoryDormancyUtil.indexEventsByItem(
            listOf(
                ItemDormancyEventAgg(1, InventoryPartEventEntity.EVENT_LOCATION_TRANSFER, recentNonSaleTs),
                ItemDormancyEventAgg(1, InventoryPartEventEntity.EVENT_EDITED, recentNonSaleTs),
                ItemDormancyEventAgg(1, InventoryPartEventEntity.EVENT_STATUS_TOGGLED, recentNonSaleTs),
                ItemDormancyEventAgg(1, InventoryPartEventEntity.EVENT_MELT_CANCELLED, recentNonSaleTs),
                ItemDormancyEventAgg(2, InventoryPartEventEntity.EVENT_RETURNED, returnedTs),
                ItemDormancyEventAgg(2, InventoryPartEventEntity.EVENT_REPAIR_COMPLETED, recentNonSaleTs)
            )
        )

        val snap = DormancyBaseSnapshot(listOf(regular, returnedPart), events)
        val report = InventoryDormancyUtil.buildDormancyReport(snap, defaultMarket(now), DormancyPreset.D90, now, tehranTz)

        val r1 = report.dormantItems.first { it.item.id == 1L }
        assertEquals(120, r1.dormancyDays)
        assertEquals(DormancyAnchorType.CREATED, r1.anchorType)

        val r2 = report.dormantItems.first { it.item.id == 2L }
        assertEquals(95, r2.dormancyDays)
        assertEquals(DormancyAnchorType.RETURNED, r2.anchorType)
    }

    @Test
    fun `non-sellable statuses inactive items and zero quantity are excluded`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val old = now - 120L * 86_400_000L

        val items = listOf(
            makeItem(1, status = GoldItemEntity.STATUS_AVAILABLE, createdAt = old),
            makeItem(2, status = GoldItemEntity.STATUS_RETURNED, createdAt = old),
            makeItem(3, status = GoldItemEntity.STATUS_IN_REPAIR, createdAt = old),
            makeItem(4, status = GoldItemEntity.STATUS_SOLD, createdAt = old),
            makeItem(5, status = GoldItemEntity.STATUS_MELTED, createdAt = old),
            makeItem(6, status = GoldItemEntity.STATUS_IN_MELTING, createdAt = old),
            makeItem(7, status = GoldItemEntity.STATUS_IN_SALE, createdAt = old),
            makeItem(8, status = GoldItemEntity.STATUS_AVAILABLE, isActive = false, createdAt = old),
            makeItem(9, status = GoldItemEntity.STATUS_AVAILABLE, quantity = 0, createdAt = old)
        )
        val report = InventoryDormancyUtil.buildDormancyReport(
            DormancyBaseSnapshot(items, emptyMap()),
            defaultMarket(now),
            DormancyPreset.D90,
            now,
            tehranTz
        )
        assertEquals(1, report.totalSellableItemCount)
        assertEquals(listOf(1L), report.dormantItems.map { it.item.id })
    }

    @Test
    fun `unknown anchor is counted separately and percentages are null when data is incomplete`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val old = now - 100L * 86_400_000L

        val knownDormant = makeItem(1, weight = 10.0, createdAt = old, costBasis = 60_000_000L)
        val missingCost = makeItem(
            2,
            weight = 5.0,
            createdAt = now - 10L * 86_400_000L,
            costBasis = 0L,
            costStatus = GoldItemEntity.COST_BASIS_UNKNOWN
        )
        val unknownAnchor = makeItem(3, weight = 3.0, createdAt = 0L, costBasis = 20_000_000L)
        val geramiCoin = makeItem(
            4,
            title = "سکه گرمی بانکی",
            goldType = "سکه گرمی",
            carat = 0,
            weight = 1.01,
            createdAt = old,
            costBasis = 15_000_000L
        )

        val snap = DormancyBaseSnapshot(listOf(knownDormant, missingCost, unknownAnchor, geramiCoin), emptyMap())
        val report = InventoryDormancyUtil.buildDormancyReport(snap, defaultMarket(now), DormancyPreset.D90, now, tehranTz)

        assertEquals(4, report.totalSellableItemCount)
        assertEquals(1, report.unknownAnchorCount)
        assertEquals(1, report.sellableMissingCostCount)
        assertEquals(1, report.sellableMissingMarketCount) // سکه گرمی نرخ ندارد
        assertNull(report.dormantCostPercent)
        assertNull(report.dormantMarketPercent)
        // سکه بانکی نباید به وزن خالص طلای راکد اضافه شود
        assertEquals(10.0, report.dormantTotalNetWeight, 0.0001)
    }

    @Test
    fun `complete data yields accurate cost and market percentages and matches valueSingleItem`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val old = now - 100L * 86_400_000L
        val recent = now - 10L * 86_400_000L

        val dormant = makeItem(1, weight = 10.0, createdAt = old, costBasis = 40_000_000L)
        val fresh = makeItem(2, weight = 10.0, createdAt = recent, costBasis = 60_000_000L)
        val items = listOf(dormant, fresh)
        val market = defaultMarket(now)

        val report = InventoryDormancyUtil.buildDormancyReport(
            DormancyBaseSnapshot(items, emptyMap()),
            market,
            DormancyPreset.D90,
            now,
            tehranTz
        )

        assertEquals(40.0, report.dormantCostPercent!!, 0.001)
        assertEquals(50.0, report.dormantMarketPercent!!, 0.001)

        // هم‌خوانی ۱۰۰٪ valueSingleItem با calculateValuation در INV-02
        val totalVal = InventoryValuationUtil.calculateValuation(
            physicallyPresentItems = items,
            marketItems = market,
            isMarketPricesLoaded = true,
            isInventoryStatsReady = true,
            nowMs = now
        )
        assertEquals(totalVal.totalValueToman, report.totalSellableKnownMarketToman)
        assertEquals(120_000_000L, totalVal.totalValueToman)
    }

    @Test
    fun `search supports Persian digits and sort places unknown values last`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val old = now - 100L * 86_400_000L
        val items = listOf(
            makeItem(1, title = "گردنبند مدل ۲۴", barcode = "AB-1025", serials = "SR-9001", createdAt = old, costBasis = 0L, costStatus = GoldItemEntity.COST_BASIS_UNKNOWN),
            makeItem(2, title = "انگشتر ۱۲", barcode = "AB-2050", location = "گاوصندوق", createdAt = old, costBasis = 80_000_000L),
            makeItem(3, title = "دستبند کلاسیک", barcode = "CD-3099", location = "ویترین ۱", createdAt = old, costBasis = 30_000_000L)
        )
        val report = InventoryDormancyUtil.buildDormancyReport(
            DormancyBaseSnapshot(items, emptyMap()),
            defaultMarket(now),
            DormancyPreset.D90,
            now,
            tehranTz
        )

        val searchByPersianBarcode = InventoryDormancyUtil.filterAndSortItems(report.dormantItems, searchQuery = "۱۰۲۵")
        assertEquals(listOf(1L), searchByPersianBarcode.map { it.item.id })

        val searchByPersianSerial = InventoryDormancyUtil.filterAndSortItems(report.dormantItems, searchQuery = "۹۰۰۱")
        assertEquals(listOf(1L), searchByPersianSerial.map { it.item.id })

        val filterByLoc = InventoryDormancyUtil.filterAndSortItems(report.dormantItems, locationFilter = "گاوصندوق")
        assertEquals(listOf(2L), filterByLoc.map { it.item.id })

        val sortedByCost = InventoryDormancyUtil.filterAndSortItems(report.dormantItems, sortOption = DormancySortOption.COST_BASIS_DESC)
        assertEquals(listOf(2L, 3L, 1L), sortedByCost.map { it.item.id })
    }

    @Test
    fun `csv export includes UTF-8 BOM Persian content and neutralizes formula injection`() = runTest {
        assertEquals("\"'=SUM(A1)\"", InventoryDormancyExportUtil.escapeCsvCell("=SUM(A1)"))
        assertEquals("\"'+cmd\"", InventoryDormancyExportUtil.escapeCsvCell("+cmd"))
        assertEquals("\"'-1+1\"", InventoryDormancyExportUtil.escapeCsvCell("-1+1"))
        assertEquals("\"'@cmd\"", InventoryDormancyExportUtil.escapeCsvCell("@cmd"))
        assertEquals("\"12345\"", InventoryDormancyExportUtil.escapeCsvCell("12345", isNumeric = true))
        assertEquals("\"-10\"", InventoryDormancyExportUtil.escapeCsvCell("-10", isNumeric = true))

        val now = tehranTs(2026, 10, 1, 12, 0)
        val maliciousItem = makeItem(
            id = 1,
            title = "=HYPERLINK(\"http://bad\",\"کلیک\")",
            barcode = "+BC-1",
            createdAt = now - 100L * 86_400_000L,
            costBasis = 50_000_000L
        )
        val report = InventoryDormancyUtil.buildDormancyReport(
            DormancyBaseSnapshot(listOf(maliciousItem), emptyMap()),
            defaultMarket(now),
            DormancyPreset.D90,
            now,
            tehranTz
        )

        val file = InventoryDormancyExportUtil.exportToExcelCsvAsync(
            context = context,
            report = report,
            items = report.dormantItems,
            reportDateText = "1405/07/09"
        )
        assertTrue(file.exists())
        val bytes = file.readBytes()
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])

        val text = String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        assertTrue(text.contains("گزارش کالاهای راکد و سرمایه راکد زرنگار"))
        assertTrue(text.contains("'=HYPERLINK"))
        assertTrue(text.contains("'+BC-1"))
        file.delete()
    }

    @Test
    fun `pdf export generates valid multi-page A4 landscape document without leaking PdfDocument`() = runTest {
        TestPdfDocumentShadow.capturePixelHash = false
        val now = tehranTs(2026, 10, 1, 12, 0)
        val old = now - 120L * 86_400_000L
        val items = (1L..55L).map { idx ->
            makeItem(idx, title = "پارت شماره $idx طلای ۱۸ عیار", createdAt = old, costBasis = 10_000_000L * idx)
        }
        val report = InventoryDormancyUtil.buildDormancyReport(
            DormancyBaseSnapshot(items, emptyMap()),
            defaultMarket(now),
            DormancyPreset.D90,
            now,
            tehranTz
        )

        val file = InventoryDormancyExportUtil.exportToPdfAsync(
            context = context,
            report = report,
            items = report.dormantItems,
            reportDateText = "1405/07/09"
        )
        assertTrue(file.exists())
        assertTrue(file.length() > 200L)
        val pages = TestPdfDocumentShadow.lastWrittenPages
        assertTrue("Expected multi-page PDF for 55 rows, got ${pages.size}", pages.size >= 2)
        assertEquals(842, pages.first().width)
        assertEquals(595, pages.first().height)
        assertEquals(0, TestPdfDocumentShadow.openDocumentsCount.get())
        assertFalse(InventoryStockChecker.isSellableAvailable(makeItem(99, status = GoldItemEntity.STATUS_RETURNED, createdAt = old)))
        assertNotNull(report.dormantCostBasisToman)
        file.delete()
    }

    @Test
    fun `PARTIAL cost basis suppresses definitive cost percentage and labels CSV as incomplete`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val old = now - 100L * 86_400_000L

        val completeDormant = makeItem(1, weight = 10.0, createdAt = old, costBasis = 60_000_000L, costStatus = GoldItemEntity.COST_BASIS_COMPLETE)
        val partialDormant = makeItem(2, weight = 5.0, createdAt = old, costBasis = 40_000_000L, costStatus = GoldItemEntity.COST_BASIS_PARTIAL)
        val freshComplete = makeItem(3, weight = 10.0, createdAt = now - 10L * 86_400_000L, costBasis = 50_000_000L, costStatus = GoldItemEntity.COST_BASIS_COMPLETE)

        val report = InventoryDormancyUtil.buildDormancyReport(
            DormancyBaseSnapshot(listOf(completeDormant, partialDormant, freshComplete), emptyMap()),
            defaultMarket(now),
            DormancyPreset.D90,
            now,
            tehranTz
        )

        assertEquals(1, report.sellablePartialCostCount)
        assertEquals(1, report.dormantPartialCostCount)
        assertTrue(report.hasIncompleteCostData)
        assertTrue(report.hasIncompleteDormantCostData)
        assertEquals(100_000_000L, report.dormantCostBasisToman) // جمع قابل محاسبه نمایش داده می‌شود
        assertNull(report.dormantCostPercent) // درصد قطعی نمایش داده نمی‌شود
        assertNotNull(report.dormantMarketPercent) // نرخ بازار همه کامل است و مبناها همگی معلوم

        val csv = InventoryDormancyExportUtil.buildCsvContent(report, report.dormantItems, "1405/07/09")
        assertTrue(csv.contains("100000000 (اطلاعات ناقص)"))
        assertTrue(csv.contains("نامشخص (اطلاعات ناقص)"))
    }

    @Test
    fun `unknown dormancy anchor alone suppresses both cost and market definitive percentages`() {
        val now = tehranTs(2026, 10, 1, 12, 0)
        val old = now - 100L * 86_400_000L

        val knownDormant = makeItem(1, weight = 10.0, createdAt = old, costBasis = 50_000_000L, costStatus = GoldItemEntity.COST_BASIS_COMPLETE)
        val unknownAnchor = makeItem(2, weight = 10.0, createdAt = 0L, costBasis = 50_000_000L, costStatus = GoldItemEntity.COST_BASIS_COMPLETE)

        val report = InventoryDormancyUtil.buildDormancyReport(
            DormancyBaseSnapshot(listOf(knownDormant, unknownAnchor), emptyMap()),
            defaultMarket(now),
            DormancyPreset.D90,
            now,
            tehranTz
        )

        assertEquals(1, report.unknownAnchorCount)
        assertEquals(0, report.sellableMissingCostCount)
        assertEquals(0, report.sellablePartialCostCount)
        assertEquals(0, report.sellableMissingMarketCount)
        assertNull(report.dormantCostPercent)
        assertNull(report.dormantMarketPercent)
    }
}
