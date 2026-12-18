package com.example

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.alert.BootReceiver
import com.example.data.alert.ChequeDueAlarmReceiver
import com.example.data.alert.InvoiceDueAlarmReceiver
import com.example.data.alert.NewsAlertWorker
import com.example.data.alert.PriceAlertReceiver
import com.example.data.alert.PriceAlertWorker
import com.example.data.db.AppDatabase
import com.example.data.db.CalculationEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.CoinType
import com.example.data.model.GoldType
import com.example.data.model.PriceStatus
import com.example.data.util.MoneyMath
import com.example.ui.components.PdfExportHelper
import com.example.ui.components.WalletFileBackupHelper
import com.example.ui.viewmodel.EconomicCalendarViewModel
import com.example.ui.viewmodel.GoldCalculatorViewModel
import com.example.ui.viewmodel.LearningIdeasViewModel
import com.example.ui.viewmodel.NewsViewModel
import com.example.widget.DollarWidgetProvider
import com.example.widget.EuroWidgetProvider
import com.example.widget.GoldMarketWidgetProvider
import com.example.widget.GoldMesghalWidgetProvider
import com.example.widget.WidgetSyncWorker
import com.google.mlkit.common.sdkinternal.MlKitContext
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ZarNegarPhase7OptimizationTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    private data class WebpHeaderInfo(
        val width: Int,
        val height: Int,
        val hasAlpha: Boolean,
        val chunkType: String
    )

    private fun readWebpHeader(resId: Int): WebpHeaderInfo {
        val bytes = app.resources.openRawResource(resId).use { it.readBytes() }
        assertTrue("WebP resource $resId too short", bytes.size >= 30)
        assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WEBP", String(bytes, 8, 4, Charsets.US_ASCII))
        val chunk = String(bytes, 12, 4, Charsets.US_ASCII)
        return when (chunk) {
            "VP8X" -> {
                val flags = bytes[20].toInt() and 0xFF
                val hasAlpha = (flags and 0x10) != 0
                val w = 1 + ((bytes[24].toInt() and 0xFF) or ((bytes[25].toInt() and 0xFF) shl 8) or ((bytes[26].toInt() and 0xFF) shl 16))
                val h = 1 + ((bytes[27].toInt() and 0xFF) or ((bytes[28].toInt() and 0xFF) shl 8) or ((bytes[29].toInt() and 0xFF) shl 16))
                WebpHeaderInfo(w, h, hasAlpha, chunk)
            }
            "VP8L" -> {
                assertEquals(0x2f, bytes[20].toInt() and 0xFF)
                val b0 = bytes[21].toInt() and 0xFF
                val b1 = bytes[22].toInt() and 0xFF
                val b2 = bytes[23].toInt() and 0xFF
                val b3 = bytes[24].toInt() and 0xFF
                val bits = b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
                val w = (bits and 0x3FFF) + 1
                val h = ((bits ushr 14) and 0x3FFF) + 1
                val hasAlpha = ((bits ushr 28) and 0x1) != 0
                WebpHeaderInfo(w, h, hasAlpha, chunk)
            }
            "VP8 " -> {
                val w = ((bytes[26].toInt() and 0xFF) or ((bytes[27].toInt() and 0x3F) shl 8))
                val h = ((bytes[28].toInt() and 0xFF) or ((bytes[29].toInt() and 0x3F) shl 8))
                WebpHeaderInfo(w, h, false, chunk)
            }
            else -> error("Unsupported WebP chunk '$chunk' in resId=$resId")
        }
    }

    @Test
    fun optimizedWebpAndCornerDrawables_haveValidHeadersDimensionsAndAlpha() {
        val corners = listOf(
            R.drawable.invoice_corner_left to (350 to 327),
            R.drawable.invoice_corner_right to (352 to 324),
            R.drawable.flower_corner_gold to (350 to 344)
        )
        corners.forEach { (resId, expectedDim) ->
            assertNotNull("Corner drawable $resId must resolve via BitmapFactory", BitmapFactory.decodeResource(app.resources, resId))
            val info = readWebpHeader(resId)
            assertEquals("Width mismatch for $resId", expectedDim.first, info.width)
            assertEquals("Height mismatch for $resId", expectedDim.second, info.height)
            assertTrue("Alpha must be preserved for $resId (${info.chunkType})", info.hasAlpha)
        }

        val nimInfo = readWebpHeader(R.drawable.img_item_nim)
        assertEquals(282, nimInfo.width)
        assertEquals(501, nimInfo.height)

        val cardWebpDrawables = listOf(
            R.drawable.img_bourse,
            R.drawable.img_derham,
            R.drawable.img_dollar,
            R.drawable.img_item_bahar,
            R.drawable.img_item_bitcoin,
            R.drawable.img_item_dinar,
            R.drawable.img_item_emami,
            R.drawable.img_item_ethereum,
            R.drawable.img_item_euro,
            R.drawable.img_item_gold18,
            R.drawable.img_item_gold24,
            R.drawable.img_item_mesghal,
            R.drawable.img_item_nim,
            R.drawable.img_item_oil,
            R.drawable.img_item_old,
            R.drawable.img_item_pond,
            R.drawable.img_item_rob,
            R.drawable.img_item_rubl,
            R.drawable.img_item_silver,
            R.drawable.img_item_silver_ons,
            R.drawable.img_item_usdt,
            R.drawable.img_item_usdtgold,
            R.drawable.img_item_yuan,
            R.drawable.img_lir
        )
        cardWebpDrawables.forEach { resId ->
            assertNotNull("Drawable $resId must resolve", BitmapFactory.decodeResource(app.resources, resId))
            val info = readWebpHeader(resId)
            assertTrue("Drawable $resId dimensions must be 280..320 x 450..510, got ${info.width}x${info.height}",
                info.width in 280..320 && info.height in 450..510)
        }

        val appIcon = BitmapFactory.decodeResource(app.resources, R.drawable.custom_app_icon)
        assertNotNull(appIcon)
        assertTrue(appIcon.width > 100 && appIcon.height > 100)
        appIcon.recycle()
    }

    @Test
    fun invoicePdfSummaryAndPagination_remainDeterministicAfterResourceOptimization() {
        val invoice = SalesInvoiceEntity(
            invoiceNumber = "ZN-1405-701",
            dateShamsi = "1405/09/23",
            customerName = "مشتری نمونه زرنگار",
            customerPhone = "09120000000",
            itemTitle = "انگشتر ۱۸ عیار",
            goldType = GoldType.GOLD_18K.name,
            carat = 750,
            grossWeight = 5.25,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 5.25,
            pricePerGram = 4_850_000L,
            wagePercent = 7.0,
            wageAmount = 1_782_375L,
            profitPercent = 7.0,
            profitAmount = 1_907_141L,
            taxPercent = 9.0,
            taxAmount = 332_056L,
            finalPrice = 29_484_072L
        )
        val summary = PdfExportHelper.buildInvoicePdfFinancialSummary(invoice)
        assertEquals(1_782_375L, summary.wageTotal)
        assertEquals(1_907_141L, summary.profitTotal)
        assertTrue(summary.rows.isNotEmpty())
        val plan = PdfExportHelper.planInvoicePdfPagination(
            rowHeights = listOf(28f, 28f),
            actualItemCount = 2,
            page1StartY = 200f,
            contPageStartY = 60f,
            maxTableBottomY = 440f,
            summaryAndNotesHeight = 90f,
            signatureBlockHeight = 40f,
            summaryContTopY = 60f,
            maxContentBottomY = 460f
        )
        assertEquals(1, plan.itemPageRanges.size)
        assertEquals(1, plan.totalPages)
    }

    @Test
    fun persistedEnums_andR8KeptComponents_preserveContracts() {
        GoldType.values().forEach { assertEquals(it, GoldType.valueOf(it.name)) }
        CoinType.values().forEach { assertEquals(it, CoinType.valueOf(it.name)) }
        PriceStatus.values().forEach { assertEquals(it, PriceStatus.valueOf(it.name)) }

        assertEquals(36, AppDatabase.DATABASE_VERSION)
        assertNotNull(AppDatabase.MIGRATION_34_35)
        assertNotNull(AppDatabase.MIGRATION_35_36)

        val workerClasses = listOf(
            PriceAlertWorker::class.java,
            NewsAlertWorker::class.java,
            WidgetSyncWorker::class.java
        )
        workerClasses.forEach { cls ->
            assertTrue(CoroutineWorker::class.java.isAssignableFrom(cls))
            assertNotNull(cls.getConstructor(Context::class.java, WorkerParameters::class.java))
        }

        val receiverClasses = listOf(
            PriceAlertReceiver::class.java,
            InvoiceDueAlarmReceiver::class.java,
            ChequeDueAlarmReceiver::class.java,
            BootReceiver::class.java,
            GoldMarketWidgetProvider::class.java,
            GoldMesghalWidgetProvider::class.java,
            DollarWidgetProvider::class.java,
            EuroWidgetProvider::class.java
        )
        receiverClasses.forEach { cls ->
            assertNotNull(cls.getConstructor())
        }

        assertNotNull(GoldCalculatorViewModel::class.java.getConstructor(Application::class.java))
        assertNotNull(NewsViewModel::class.java.getConstructor(Application::class.java))
        assertNotNull(LearningIdeasViewModel::class.java.getConstructor(Application::class.java))
        assertNotNull(EconomicCalendarViewModel::class.java.getConstructor())
    }

    @Test
    fun offlineMlKitBarcodeClient_andWalletJsonRoundtrip_andFinancialMath_intact() {
        val appInfo = app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA)
        assertEquals("barcode", appInfo.metaData?.getString("com.google.mlkit.vision.DEPENDENCIES"))

        val assetFiles = app.assets.list("mlkit_barcode_models")?.toSet().orEmpty()
        assertTrue(
            "Bundled ML Kit models must stay offline in assets/mlkit_barcode_models",
            assetFiles.containsAll(
                listOf(
                    "barcode_ssd_mobilenet_v1_dmp25_quant.tflite",
                    "oned_auto_regressor_mobile.tflite",
                    "oned_feature_extractor_mobile.tflite"
                )
            )
        )

        MlKitContext.initializeIfNeeded(app)
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        val client = BarcodeScanning.getClient(options)
        assertNotNull(client)
        client.close()

        val sampleItems = listOf(
            CalculationEntity(
                goldType = "طلای ۱۸ عیار",
                goldPricePerGram = 4_700_000L,
                weight = 4.25,
                carat = 750,
                finalSellPrice = 23_500_000L,
                finalBuyPrice = 19_975_000L,
                profitAmount = 1_500_000L,
                wageAmount = 1_600_000L,
                rawGoldValue = 19_975_000L,
                goldTypeKey = GoldType.GOLD_18K.name
            )
        )
        val exportedJson = WalletFileBackupHelper.createBackupJson(sampleItems)
        val parsed = WalletFileBackupHelper.parseBackupFromJson(exportedJson)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.size)
        assertEquals(GoldType.GOLD_18K.name, parsed[0].goldTypeKey)
        assertEquals(4.25, parsed[0].weight, 0.0001)

        assertEquals(10_000_000L, MoneyMath.tomanFromDoubleOrZero(10_000_000.0))
        assertFalse(MoneyMath.tomanFromDoubleOrZero(Double.NaN) != 0L)
    }
}
