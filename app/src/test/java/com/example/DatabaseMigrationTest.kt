package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.ui.components.DatabaseDowngradeGuardScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseMigrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val createdDbNames = mutableListOf<String>()

    @After
    fun tearDown() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        createdDbNames.forEach { context.deleteDatabase(it) }
        context.deleteDatabase(AppDatabase.DATABASE_NAME)
    }

    @Test
    fun `allMigrations cover continuous chain from version 7 to current version`() {
        val migrations = AppDatabase.ALL_MIGRATIONS.toList()
        for (version in 7 until AppDatabase.DATABASE_VERSION) {
            val hasStep = migrations.any { it.startVersion == version && it.endVersion == version + 1 }
            assertTrue(
                "Missing consecutive Room migration ${version} -> ${version + 1} in AppDatabase.ALL_MIGRATIONS",
                hasStep
            )
        }
    }

    @Test
    fun `migrating from version 7 to current version preserves data and validates schema`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v7_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        // Seed a real SQLite database at schema version 7
        val v7Helper = object : SQLiteOpenHelper(context, dbName, null, 7) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calculation_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `goldPricePerGram` REAL NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `finalSellPrice` REAL NOT NULL,
                        `finalBuyPrice` REAL NOT NULL,
                        `profitAmount` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `rawGoldValue` REAL NOT NULL,
                        `taxAmount` REAL NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `note` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bank_calculator_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `selectedTab` INTEGER NOT NULL,
                        `loanAmount` TEXT NOT NULL,
                        `loanRate` TEXT NOT NULL,
                        `loanTermMonths` TEXT NOT NULL,
                        `depositAmount` TEXT NOT NULL,
                        `depositRate` TEXT NOT NULL,
                        `depositDaysInMonth` INTEGER NOT NULL,
                        `rateDepositAmount` TEXT NOT NULL,
                        `rateInterestReceived` TEXT NOT NULL,
                        `rateDaysInMonth` INTEGER NOT NULL,
                        `lastUpdated` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `price_alerts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `symbolKey` TEXT NOT NULL,
                        `symbolTitle` TEXT NOT NULL,
                        `targetPrice` REAL NOT NULL,
                        `conditionType` TEXT NOT NULL,
                        `validityDurationHours` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `expiresAt` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `isTriggered` INTEGER NOT NULL,
                        `triggeredAt` INTEGER,
                        `lastTriggeredPrice` REAL,
                        `note` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `market_prices` (
                        `symbolKey` TEXT NOT NULL PRIMARY KEY,
                        `title` TEXT NOT NULL,
                        `price` REAL NOT NULL,
                        `priceFormatted` TEXT NOT NULL,
                        `changePercent` REAL NOT NULL,
                        `sparklinePoints` TEXT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `lastUpdatedTimestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `yield_calculator_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `selectedSymbolKey` TEXT NOT NULL,
                        `purchaseYear` TEXT NOT NULL,
                        `purchaseMonth` TEXT NOT NULL,
                        `purchaseDay` TEXT NOT NULL,
                        `selectedPreset` TEXT,
                        `quantity` TEXT NOT NULL,
                        `lastUpdated` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gold_specs_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `goldType` TEXT NOT NULL,
                        `selectedCoinType` TEXT NOT NULL,
                        `goldPriceInput` TEXT NOT NULL,
                        `weightInput` TEXT NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `caratInput` TEXT NOT NULL,
                        `wagePercentInput` TEXT NOT NULL,
                        `profitPercentInput` TEXT NOT NULL,
                        `taxPercentInput` TEXT NOT NULL,
                        `wageFixedInput` TEXT NOT NULL,
                        `lastUpdated` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO `calculation_history`
                    (`goldType`, `goldPricePerGram`, `weight`, `carat`, `wagePercent`, `profitPercent`, `taxPercent`,
                     `finalSellPrice`, `finalBuyPrice`, `profitAmount`, `wageAmount`, `rawGoldValue`, `taxAmount`, `timestamp`, `note`)
                    VALUES ('طلای ۱۸ عیار', 5000000.0, 4.5, 750, 8.0, 7.0, 10.0, 26000000.0, 22500000.0, 1700000.0, 1800000.0, 22500000.0, 350000.0, 1700000000000, 'محاسبه تست v7')
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `market_prices`
                    (`symbolKey`, `title`, `price`, `priceFormatted`, `changePercent`, `sparklinePoints`, `currency`, `lastUpdatedTimestamp`)
                    VALUES ('gold18', 'طلای ۱۸ عیار', 5000000.0, '5,000,000', 1.2, '4.9,5.0', 'تومان', 1700000000000)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v7Helper.writableDatabase.close()
        v7Helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val calculations = roomDb.calculationDao().getAllHistoryList()
            assertEquals(1, calculations.size)
            assertEquals("محاسبه تست v7", calculations.first().note)
            assertEquals(5_000_000L, calculations.first().goldPricePerGram)
            assertEquals(26_000_000L, calculations.first().finalSellPrice)

            val prices = roomDb.marketPriceDao().getAllPrices()
            assertEquals(1, prices.size)
            assertEquals("gold18", prices.first().symbolKey)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `migrating from version 10 to current version preserves financial customers and invoices`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v10_financial_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        val v10Helper = object : SQLiteOpenHelper(context, dbName, null, 10) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calculation_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `goldPricePerGram` REAL NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `finalSellPrice` REAL NOT NULL,
                        `finalBuyPrice` REAL NOT NULL,
                        `profitAmount` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `rawGoldValue` REAL NOT NULL,
                        `taxAmount` REAL NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `wageFixed` REAL NOT NULL DEFAULT 0.0,
                        `goldTypeKey` TEXT NOT NULL DEFAULT '',
                        `coinTypeKey` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bank_calculator_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `selectedTab` INTEGER NOT NULL,
                        `loanAmount` TEXT NOT NULL,
                        `loanRate` TEXT NOT NULL,
                        `loanTermMonths` TEXT NOT NULL,
                        `depositAmount` TEXT NOT NULL,
                        `depositRate` TEXT NOT NULL,
                        `depositDaysInMonth` INTEGER NOT NULL,
                        `rateDepositAmount` TEXT NOT NULL,
                        `rateInterestReceived` TEXT NOT NULL,
                        `rateDaysInMonth` INTEGER NOT NULL,
                        `lastUpdated` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `price_alerts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `symbolKey` TEXT NOT NULL,
                        `symbolTitle` TEXT NOT NULL,
                        `targetPrice` REAL NOT NULL,
                        `conditionType` TEXT NOT NULL,
                        `validityDurationHours` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `expiresAt` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `isTriggered` INTEGER NOT NULL,
                        `triggeredAt` INTEGER,
                        `lastTriggeredPrice` REAL,
                        `note` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `market_prices` (
                        `symbolKey` TEXT NOT NULL PRIMARY KEY,
                        `title` TEXT NOT NULL,
                        `price` REAL NOT NULL,
                        `priceFormatted` TEXT NOT NULL,
                        `changePercent` REAL NOT NULL,
                        `sparklinePoints` TEXT NOT NULL,
                        `currency` TEXT NOT NULL,
                        `lastUpdatedTimestamp` INTEGER NOT NULL,
                        `sourceTimestamp` INTEGER NOT NULL DEFAULT 0,
                        `fetchTimestamp` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `yield_calculator_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `selectedSymbolKey` TEXT NOT NULL,
                        `purchaseYear` TEXT NOT NULL,
                        `purchaseMonth` TEXT NOT NULL,
                        `purchaseDay` TEXT NOT NULL,
                        `selectedPreset` TEXT,
                        `quantity` TEXT NOT NULL,
                        `lastUpdated` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `gold_specs_settings` (
                        `id` INTEGER NOT NULL PRIMARY KEY,
                        `goldType` TEXT NOT NULL,
                        `selectedCoinType` TEXT NOT NULL,
                        `goldPriceInput` TEXT NOT NULL,
                        `weightInput` TEXT NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `caratInput` TEXT NOT NULL,
                        `wagePercentInput` TEXT NOT NULL,
                        `profitPercentInput` TEXT NOT NULL,
                        `taxPercentInput` TEXT NOT NULL,
                        `wageFixedInput` TEXT NOT NULL,
                        `lastUpdated` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `customers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `totalPurchasesCount` INTEGER NOT NULL DEFAULT 0,
                        `totalPurchasesAmount` REAL NOT NULL DEFAULT 0.0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sales_invoices` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `dateShamsi` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `itemTitle` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `grossWeight` REAL NOT NULL,
                        `stoneDeductionWeight` REAL NOT NULL,
                        `netGoldWeight` REAL NOT NULL,
                        `pricePerGram` REAL NOT NULL,
                        `mesghalPrice` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `profitAmount` REAL NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `taxAmount` REAL NOT NULL,
                        `accessoriesPrice` REAL NOT NULL,
                        `discountAmount` REAL NOT NULL,
                        `finalPrice` REAL NOT NULL,
                        `notes` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    "INSERT INTO `customers` (`name`, `phone`, `createdAt`, `totalPurchasesCount`, `totalPurchasesAmount`) VALUES ('مریم کریمی', '09120001122', 1700000000000, 1, 75000000.0)"
                )
                db.execSQL(
                    """
                    INSERT INTO `sales_invoices`
                    (`invoiceNumber`, `dateShamsi`, `timestamp`, `customerName`, `customerPhone`, `itemTitle`, `goldType`, `carat`,
                     `grossWeight`, `stoneDeductionWeight`, `netGoldWeight`, `pricePerGram`, `mesghalPrice`, `wagePercent`, `wageAmount`,
                     `profitPercent`, `profitAmount`, `taxPercent`, `taxAmount`, `accessoriesPrice`, `discountAmount`, `finalPrice`, `notes`)
                    VALUES ('INV-1001', '1403/08/01', 1700000000000, 'مریم کریمی', '09120001122', 'دستبند طلا', 'طلای ۱۸ عیار', 750,
                            10.0, 0.0, 10.0, 6500000.0, 28150000.0, 8.0, 5200000.0, 7.0, 4914000.0, 0.0, 0.0, 0.0, 114000.0, 75000000.6, 'فاکتور قدیمی v10')
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v10Helper.writableDatabase.close()
        v10Helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val customers = roomDb.customerDao().getAllCustomers().first()
            assertEquals(1, customers.size)
            assertEquals("مریم کریمی", customers.first().name)
            assertEquals("09120001122", customers.first().phone)
            assertEquals(75_000_000L, customers.first().totalPurchasesAmount)

            val invoices = roomDb.salesInvoiceDao().getAllInvoices().first()
            assertEquals(1, invoices.size)
            assertEquals("INV-1001", invoices.first().invoiceNumber)
            // Verify v33->v34 REAL->INTEGER migration rounds 75000000.6 accurately to 75000001L
            assertEquals(75_000_001L, invoices.first().finalPrice)
            assertEquals(6_500_000L, invoices.first().pricePerGram)
            assertEquals("فاکتور قدیمی v10", invoices.first().notes)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `downgrading from newer database version fails safely without deleting records and triggers guard`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(AppDatabase.DATABASE_NAME)

        val newerVersion = AppDatabase.DATABASE_VERSION + 1
        val futureHelper = object : SQLiteOpenHelper(context, AppDatabase.DATABASE_NAME, null, newerVersion) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `preserved_financial_data` (`id` INTEGER PRIMARY KEY, `invoiceNo` TEXT NOT NULL)")
                db.execSQL("INSERT INTO `preserved_financial_data` (`id`, `invoiceNo`) VALUES (1, 'INV-FUTURE-999')")
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        futureHelper.writableDatabase.close()
        futureHelper.close()

        val compatibility = AppDatabase.checkVersionCompatibility(context)
        assertTrue(compatibility is AppDatabase.DatabaseCompatibility.DowngradeDetected)
        val downgrade = compatibility as AppDatabase.DatabaseCompatibility.DowngradeDetected
        assertEquals(newerVersion, downgrade.onDiskVersion)
        assertEquals(AppDatabase.DATABASE_VERSION, downgrade.appVersion)

        // Opening Room directly without destructive fallback must throw rather than wiping data
        val testDb = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.DATABASE_NAME)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        try {
            testDb.openHelper.writableDatabase
            fail("Expected IllegalStateException when downgrading without destructive fallback")
        } catch (expected: IllegalStateException) {
            assertNotNull(expected.message)
        } finally {
            testDb.close()
        }

        // Verify the record on disk was NOT wiped
        val dbFile = context.getDatabasePath(AppDatabase.DATABASE_NAME)
        SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { sqliteDb ->
            sqliteDb.rawQuery("SELECT invoiceNo FROM preserved_financial_data WHERE id = 1", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("INV-FUTURE-999", cursor.getString(0))
            }
        }
    }

    @Test
    fun `downgrade guard screen renders warning and triggers exit action`() {
        var exitClicked = false
        composeTestRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                DatabaseDowngradeGuardScreen(
                    onDiskVersion = 35,
                    appVersion = 33,
                    onExitClick = { exitClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("db_downgrade_guard_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("db_downgrade_exit_button").assertIsDisplayed().performClick()
        assertTrue(exitClicked)
    }

    @Test
    fun `exported Room baseline schema file exists for independent baseline version 34`() {
        assertEquals(34, AppDatabase.BASELINE_SCHEMA_VERSION)
        assertTrue(
            "DATABASE_VERSION (${AppDatabase.DATABASE_VERSION}) must be >= BASELINE_SCHEMA_VERSION (${AppDatabase.BASELINE_SCHEMA_VERSION})",
            AppDatabase.DATABASE_VERSION >= AppDatabase.BASELINE_SCHEMA_VERSION
        )
        val baselineCandidates = listOf(
            java.io.File("schemas/com.example.data.db.AppDatabase/${AppDatabase.BASELINE_SCHEMA_VERSION}.json"),
            java.io.File("app/schemas/com.example.data.db.AppDatabase/${AppDatabase.BASELINE_SCHEMA_VERSION}.json")
        )
        val baselineFile = baselineCandidates.firstOrNull { it.exists() && it.isFile }
        assertNotNull(
            "Expected exported Room baseline schema JSON for version ${AppDatabase.BASELINE_SCHEMA_VERSION} in ${baselineCandidates.map { it.absolutePath }}",
            baselineFile
        )
        val baselineJson = org.json.JSONObject(baselineFile!!.readText())
        val baselineDbObj = baselineJson.getJSONObject("database")
        assertEquals(AppDatabase.BASELINE_SCHEMA_VERSION, baselineDbObj.getInt("version"))

        val currentCandidates = listOf(
            java.io.File("schemas/com.example.data.db.AppDatabase/${AppDatabase.DATABASE_VERSION}.json"),
            java.io.File("app/schemas/com.example.data.db.AppDatabase/${AppDatabase.DATABASE_VERSION}.json")
        )
        val currentFile = currentCandidates.firstOrNull { it.exists() && it.isFile }
        assertNotNull(
            "Expected exported Room schema JSON for current version ${AppDatabase.DATABASE_VERSION}",
            currentFile
        )
        assertEquals(AppDatabase.DATABASE_VERSION, org.json.JSONObject(currentFile!!.readText()).getJSONObject("database").getInt("version"))
    }

    private fun seedSharedPreV18BaseTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `calculation_history` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `goldType` TEXT NOT NULL,
                `goldPricePerGram` REAL NOT NULL,
                `weight` REAL NOT NULL,
                `carat` INTEGER NOT NULL,
                `wagePercent` REAL NOT NULL,
                `profitPercent` REAL NOT NULL,
                `taxPercent` REAL NOT NULL,
                `finalSellPrice` REAL NOT NULL,
                `finalBuyPrice` REAL NOT NULL,
                `profitAmount` REAL NOT NULL,
                `wageAmount` REAL NOT NULL,
                `rawGoldValue` REAL NOT NULL,
                `taxAmount` REAL NOT NULL,
                `timestamp` INTEGER NOT NULL,
                `note` TEXT NOT NULL,
                `wageFixed` REAL NOT NULL DEFAULT 0.0,
                `goldTypeKey` TEXT NOT NULL DEFAULT '',
                `coinTypeKey` TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `bank_calculator_settings` (
                `id` INTEGER NOT NULL PRIMARY KEY,
                `selectedTab` INTEGER NOT NULL,
                `loanAmount` TEXT NOT NULL,
                `loanRate` TEXT NOT NULL,
                `loanTermMonths` TEXT NOT NULL,
                `depositAmount` TEXT NOT NULL,
                `depositRate` TEXT NOT NULL,
                `depositDaysInMonth` INTEGER NOT NULL,
                `rateDepositAmount` TEXT NOT NULL,
                `rateInterestReceived` TEXT NOT NULL,
                `rateDaysInMonth` INTEGER NOT NULL,
                `lastUpdated` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `price_alerts` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `symbolKey` TEXT NOT NULL,
                `symbolTitle` TEXT NOT NULL,
                `targetPrice` REAL NOT NULL,
                `conditionType` TEXT NOT NULL,
                `validityDurationHours` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `expiresAt` INTEGER NOT NULL,
                `isEnabled` INTEGER NOT NULL,
                `isTriggered` INTEGER NOT NULL,
                `triggeredAt` INTEGER,
                `lastTriggeredPrice` REAL,
                `note` TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `market_prices` (
                `symbolKey` TEXT NOT NULL PRIMARY KEY,
                `title` TEXT NOT NULL,
                `price` REAL NOT NULL,
                `priceFormatted` TEXT NOT NULL,
                `changePercent` REAL NOT NULL,
                `sparklinePoints` TEXT NOT NULL,
                `currency` TEXT NOT NULL,
                `lastUpdatedTimestamp` INTEGER NOT NULL,
                `sourceTimestamp` INTEGER NOT NULL DEFAULT 0,
                `fetchTimestamp` INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `yield_calculator_settings` (
                `id` INTEGER NOT NULL PRIMARY KEY,
                `selectedSymbolKey` TEXT NOT NULL,
                `purchaseYear` TEXT NOT NULL,
                `purchaseMonth` TEXT NOT NULL,
                `purchaseDay` TEXT NOT NULL,
                `selectedPreset` TEXT,
                `quantity` TEXT NOT NULL,
                `lastUpdated` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `gold_specs_settings` (
                `id` INTEGER NOT NULL PRIMARY KEY,
                `goldType` TEXT NOT NULL,
                `selectedCoinType` TEXT NOT NULL,
                `goldPriceInput` TEXT NOT NULL,
                `weightInput` TEXT NOT NULL,
                `carat` INTEGER NOT NULL,
                `caratInput` TEXT NOT NULL,
                `wagePercentInput` TEXT NOT NULL,
                `profitPercentInput` TEXT NOT NULL,
                `taxPercentInput` TEXT NOT NULL,
                `wageFixedInput` TEXT NOT NULL,
                `lastUpdated` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `customers` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `phone` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `totalPurchasesCount` INTEGER NOT NULL DEFAULT 0,
                `totalPurchasesAmount` REAL NOT NULL DEFAULT 0.0,
                `bankAccountsJson` TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    @Test
    fun `migrating from version 18 to current version preserves inventory items and schema integrity`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v18_inventory_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        val v18Helper = object : SQLiteOpenHelper(context, dbName, null, 18) {
            override fun onCreate(db: SQLiteDatabase) {
                seedSharedPreV18BaseTables(db)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sales_invoices` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `dateShamsi` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `itemTitle` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `grossWeight` REAL NOT NULL,
                        `stoneDeductionWeight` REAL NOT NULL,
                        `netGoldWeight` REAL NOT NULL,
                        `pricePerGram` REAL NOT NULL,
                        `mesghalPrice` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `profitAmount` REAL NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `taxAmount` REAL NOT NULL,
                        `accessoriesPrice` REAL NOT NULL,
                        `discountAmount` REAL NOT NULL,
                        `finalPrice` REAL NOT NULL,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `paymentMethod` TEXT NOT NULL DEFAULT 'CASH',
                        `installmentPrepaymentMethod` TEXT NOT NULL DEFAULT 'POS',
                        `paidAmount` REAL NOT NULL DEFAULT 0.0,
                        `remainingAmount` REAL NOT NULL DEFAULT 0.0,
                        `isSettled` INTEGER NOT NULL DEFAULT 1,
                        `dueDateShamsi` TEXT NOT NULL DEFAULT '',
                        `dueTimestamp` INTEGER NOT NULL DEFAULT 0,
                        `hasDueReminder` INTEGER NOT NULL DEFAULT 1,
                        `bankAccountInfo` TEXT NOT NULL DEFAULT '',
                        `itemsJson` TEXT NOT NULL DEFAULT '',
                        `installmentsJson` TEXT NOT NULL DEFAULT '',
                        `invoiceType` TEXT NOT NULL DEFAULT 'SELL'
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `inventory` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `stoneWeight` REAL NOT NULL,
                        `netWeight` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `purchasePricePerGram` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `soldTimestamp` INTEGER NOT NULL,
                        `soldInvoiceNumber` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `imageUri` TEXT NOT NULL DEFAULT '',
                        `profitPercent` REAL NOT NULL DEFAULT 7.0,
                        `quantity` INTEGER NOT NULL DEFAULT 1,
                        `accessories` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_barcode` ON `inventory` (`barcode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_status` ON `inventory` (`status`)")
                db.execSQL(
                    """
                    INSERT INTO `inventory`
                    (`barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`, `wagePercent`,
                     `wageAmount`, `purchasePricePerGram`, `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`, `notes`)
                    VALUES ('INV-V18-1', 'زنجیر کارتیر', 'GOLD_18K', 8.5, 750, 0.0, 8.5, 6.0, 350000.6, 5400000.4, 'موجود', 1700000000000, 0, '', 'آیتم v18')
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v18Helper.writableDatabase.close()
        v18Helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val items = roomDb.inventoryDao().getAllInventoryList()
            assertEquals(1, items.size)
            val item = items.first()
            assertEquals("INV-V18-1", item.barcode)
            assertEquals("زنجیر کارتیر", item.title)
            assertEquals(350_001L, item.wageAmount)
            assertEquals(5_400_000L, item.purchasePricePerGram)
            assertEquals("ویترین", item.location)
            assertTrue(item.isActive)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `migrating from version 25 to current version preserves cheques inventory and melt batches`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v25_full_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        val v25Helper = object : SQLiteOpenHelper(context, dbName, null, 25) {
            override fun onCreate(db: SQLiteDatabase) {
                seedSharedPreV18BaseTables(db)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sales_invoices` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `dateShamsi` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `itemTitle` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `grossWeight` REAL NOT NULL,
                        `stoneDeductionWeight` REAL NOT NULL,
                        `netGoldWeight` REAL NOT NULL,
                        `pricePerGram` REAL NOT NULL,
                        `mesghalPrice` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `profitAmount` REAL NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `taxAmount` REAL NOT NULL,
                        `accessoriesPrice` REAL NOT NULL,
                        `discountAmount` REAL NOT NULL,
                        `finalPrice` REAL NOT NULL,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `paymentMethod` TEXT NOT NULL DEFAULT 'CASH',
                        `installmentPrepaymentMethod` TEXT NOT NULL DEFAULT 'POS',
                        `paidAmount` REAL NOT NULL DEFAULT 0.0,
                        `remainingAmount` REAL NOT NULL DEFAULT 0.0,
                        `isSettled` INTEGER NOT NULL DEFAULT 1,
                        `dueDateShamsi` TEXT NOT NULL DEFAULT '',
                        `dueTimestamp` INTEGER NOT NULL DEFAULT 0,
                        `hasDueReminder` INTEGER NOT NULL DEFAULT 1,
                        `bankAccountInfo` TEXT NOT NULL DEFAULT '',
                        `itemsJson` TEXT NOT NULL DEFAULT '',
                        `installmentsJson` TEXT NOT NULL DEFAULT '',
                        `invoiceType` TEXT NOT NULL DEFAULT 'SELL',
                        `isVoided` INTEGER NOT NULL DEFAULT 0,
                        `voidReason` TEXT NOT NULL DEFAULT '',
                        `voidTimestamp` INTEGER NOT NULL DEFAULT 0,
                        `returnedItemsJson` TEXT NOT NULL DEFAULT '',
                        `refundReceiptJson` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `inventory` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `stoneWeight` REAL NOT NULL,
                        `netWeight` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `purchasePricePerGram` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `soldTimestamp` INTEGER NOT NULL,
                        `soldInvoiceNumber` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `imageUri` TEXT NOT NULL DEFAULT '',
                        `profitPercent` REAL NOT NULL DEFAULT 7.0,
                        `quantity` INTEGER NOT NULL DEFAULT 1,
                        `accessories` TEXT NOT NULL DEFAULT '',
                        `location` TEXT NOT NULL DEFAULT 'ویترین',
                        `parentId` INTEGER NOT NULL DEFAULT 0,
                        `meltingFee` REAL NOT NULL DEFAULT 0.0,
                        `burnedExpense` REAL NOT NULL DEFAULT 0.0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_barcode` ON `inventory` (`barcode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_status` ON `inventory` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_location` ON `inventory` (`location`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cheques` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `chequeNumber` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `accountHolder` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `issueDateShamsi` TEXT NOT NULL,
                        `dueDateShamsi` TEXT NOT NULL,
                        `dueTimestamp` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `hasAlarm` INTEGER NOT NULL,
                        `alarmDaysBefore` INTEGER NOT NULL,
                        `description` TEXT NOT NULL,
                        `registeredDateShamsi` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `melt_batches` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `abshodehFamilyId` INTEGER NOT NULL DEFAULT 0,
                        `abshodehBarcode` TEXT NOT NULL DEFAULT '',
                        `title` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'در حال ذوب',
                        `sourceItemIdsCsv` TEXT NOT NULL DEFAULT '',
                        `sourceBarcodesSummary` TEXT NOT NULL DEFAULT '',
                        `sourceItemCount` INTEGER NOT NULL DEFAULT 0,
                        `inputGrossWeight` REAL NOT NULL DEFAULT 0.0,
                        `inputStoneWeight` REAL NOT NULL DEFAULT 0.0,
                        `inputNetWeight` REAL NOT NULL DEFAULT 0.0,
                        `inputWeight750Eq` REAL NOT NULL DEFAULT 0.0,
                        `weightedAvgPurchasePricePerGram` REAL NOT NULL DEFAULT 0.0,
                        `totalRawPurchaseValue` REAL NOT NULL DEFAULT 0.0,
                        `lostPurchaseWageTotal` REAL NOT NULL DEFAULT 0.0,
                        `lostAccessoriesTotal` REAL NOT NULL DEFAULT 0.0,
                        `lostStoneValueTotal` REAL NOT NULL DEFAULT 0.0,
                        `meltingFeeTotal` REAL NOT NULL DEFAULT 0.0,
                        `totalCostBasis` REAL NOT NULL DEFAULT 0.0,
                        `outputNetWeight` REAL NOT NULL DEFAULT 0.0,
                        `outputCarat` INTEGER NOT NULL DEFAULT 750,
                        `outputWeight750Eq` REAL NOT NULL DEFAULT 0.0,
                        `weightDiff750Eq` REAL NOT NULL DEFAULT 0.0,
                        `ingotCount` INTEGER NOT NULL DEFAULT 1,
                        `ingotWeightsSummary` TEXT NOT NULL DEFAULT '',
                        `assayNumber` TEXT NOT NULL DEFAULT '',
                        `marketGoldPrice18kUsed` REAL NOT NULL DEFAULT 0.0,
                        `outputMarketValueTotal` REAL NOT NULL DEFAULT 0.0,
                        `weightChangeValueToman` REAL NOT NULL DEFAULT 0.0,
                        `totalValueDropToman` REAL NOT NULL DEFAULT 0.0,
                        `netMeltProfitOrLoss` REAL NOT NULL DEFAULT 0.0,
                        `sentAt` INTEGER NOT NULL DEFAULT 0,
                        `completedAt` INTEGER NOT NULL DEFAULT 0,
                        `notes` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_melt_batches_abshodehFamilyId` ON `melt_batches` (`abshodehFamilyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_melt_batches_status` ON `melt_batches` (`status`)")

                db.execSQL(
                    """
                    INSERT INTO `cheques` (`type`, `chequeNumber`, `bankName`, `accountHolder`, `amount`, `issueDateShamsi`,
                        `dueDateShamsi`, `dueTimestamp`, `status`, `hasAlarm`, `alarmDaysBefore`, `description`, `registeredDateShamsi`, `createdAt`)
                    VALUES ('RECEIVABLE', 'CHQ-2501', 'ملت', 'مهدی حسینی', 45000000.6, '1404/05/01', '1404/06/01', 1750000000000, 'IN_PROGRESS', 1, 2, 'چک v25', '1404/05/01', 1749000000000)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `inventory` (`barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`, `wagePercent`,
                        `wageAmount`, `purchasePricePerGram`, `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`, `notes`,
                        `location`, `parentId`, `meltingFee`, `burnedExpense`)
                    VALUES ('INV-V25-1', 'سرویس تراش', 'GOLD_18K', 15.0, 750, 0.0, 15.0, 5.0, 420000.0, 6200000.0, 'موجود', 1749000000000, 0, '', 'انبار v25', 'گاوصندوق', 0, 150000.5, 25000.2)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `melt_batches` (`abshodehFamilyId`, `abshodehBarcode`, `title`, `status`, `sourceItemCount`,
                        `inputNetWeight`, `inputWeight750Eq`, `weightedAvgPurchasePricePerGram`, `meltingFeeTotal`, `totalCostBasis`,
                        `outputNetWeight`, `outputCarat`, `outputWeight750Eq`, `netMeltProfitOrLoss`, `sentAt`, `completedAt`)
                    VALUES (10, 'MELT-V25', 'شمش ذوبی v25', 'تکمیل‌شده', 2, 12.5, 12.5, 6000000.0, 250000.7, 75250000.3, 12.4, 750, 12.4, -850000.4, 1749000000000, 1749050000000)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v25Helper.writableDatabase.close()
        v25Helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val cheques = roomDb.chequeDao().getAllChequesList()
            assertEquals(1, cheques.size)
            assertEquals("CHQ-2501", cheques.first().chequeNumber)
            assertEquals(45_000_001L, cheques.first().amount)

            val inv = roomDb.inventoryDao().getAllInventoryList()
            assertEquals(1, inv.size)
            assertEquals("گاوصندوق", inv.first().location)
            assertEquals(150_001L, inv.first().meltingFee)
            assertEquals(25_000L, inv.first().burnedExpense)

            val batches = roomDb.meltBatchDao().getAllMeltBatchesList()
            assertEquals(1, batches.size)
            assertEquals("MELT-V25", batches.first().abshodehBarcode)
            assertEquals(250_001L, batches.first().meltingFeeTotal)
            assertEquals(75_250_000L, batches.first().totalCostBasis)
            assertEquals(-850_000L, batches.first().netMeltProfitOrLoss)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `migrating from version 33 to 34 preserves and rounds customer credits cheques inventory melt batches and invoices`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v33_to_v34_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        val v33Helper = object : SQLiteOpenHelper(context, dbName, null, 33) {
            override fun onCreate(db: SQLiteDatabase) {
                seedSharedPreV18BaseTables(db)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sales_invoices` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `dateShamsi` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `itemTitle` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `grossWeight` REAL NOT NULL,
                        `stoneDeductionWeight` REAL NOT NULL,
                        `netGoldWeight` REAL NOT NULL,
                        `pricePerGram` REAL NOT NULL,
                        `mesghalPrice` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `profitAmount` REAL NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `taxAmount` REAL NOT NULL,
                        `accessoriesPrice` REAL NOT NULL,
                        `discountAmount` REAL NOT NULL,
                        `finalPrice` REAL NOT NULL,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `paymentMethod` TEXT NOT NULL DEFAULT 'CASH',
                        `installmentPrepaymentMethod` TEXT NOT NULL DEFAULT 'POS',
                        `paidAmount` REAL NOT NULL DEFAULT 0.0,
                        `remainingAmount` REAL NOT NULL DEFAULT 0.0,
                        `isSettled` INTEGER NOT NULL DEFAULT 1,
                        `dueDateShamsi` TEXT NOT NULL DEFAULT '',
                        `dueTimestamp` INTEGER NOT NULL DEFAULT 0,
                        `hasDueReminder` INTEGER NOT NULL DEFAULT 1,
                        `bankAccountInfo` TEXT NOT NULL DEFAULT '',
                        `itemsJson` TEXT NOT NULL DEFAULT '',
                        `installmentsJson` TEXT NOT NULL DEFAULT '',
                        `invoiceType` TEXT NOT NULL DEFAULT 'SELL',
                        `isVoided` INTEGER NOT NULL DEFAULT 0,
                        `voidReason` TEXT NOT NULL DEFAULT '',
                        `voidTimestamp` INTEGER NOT NULL DEFAULT 0,
                        `returnedItemsJson` TEXT NOT NULL DEFAULT '',
                        `refundReceiptJson` TEXT NOT NULL DEFAULT '',
                        `appliedCreditId` INTEGER NOT NULL DEFAULT 0,
                        `appliedCreditAmount` REAL NOT NULL DEFAULT 0.0,
                        `appliedCreditDetailsJson` TEXT NOT NULL DEFAULT '',
                        `creditRefundToCustomerAmount` REAL NOT NULL DEFAULT 0.0,
                        `creditRefundToCustomerMethod` TEXT NOT NULL DEFAULT '',
                        `creditRefundToCustomerInfo` TEXT NOT NULL DEFAULT '',
                        `replacedByInvoiceNumber` TEXT NOT NULL DEFAULT '',
                        `replacesInvoiceNumber` TEXT NOT NULL DEFAULT '',
                        `customerId` INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `inventory` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `stoneWeight` REAL NOT NULL,
                        `netWeight` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` REAL NOT NULL,
                        `purchasePricePerGram` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `soldTimestamp` INTEGER NOT NULL,
                        `soldInvoiceNumber` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `imageUri` TEXT NOT NULL DEFAULT '',
                        `profitPercent` REAL NOT NULL DEFAULT 7.0,
                        `quantity` INTEGER NOT NULL DEFAULT 1,
                        `accessories` TEXT NOT NULL DEFAULT '',
                        `location` TEXT NOT NULL DEFAULT 'ویترین',
                        `parentId` INTEGER NOT NULL DEFAULT 0,
                        `meltingFee` REAL NOT NULL DEFAULT 0.0,
                        `burnedExpense` REAL NOT NULL DEFAULT 0.0,
                        `assayNumber` TEXT NOT NULL DEFAULT '',
                        `isActive` INTEGER NOT NULL DEFAULT 1,
                        `serialBarcodes` TEXT NOT NULL DEFAULT '',
                        `soldSerialBarcodes` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_barcode` ON `inventory` (`barcode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_status` ON `inventory` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_location` ON `inventory` (`location`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cheques` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `chequeNumber` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `accountHolder` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `issueDateShamsi` TEXT NOT NULL,
                        `dueDateShamsi` TEXT NOT NULL,
                        `dueTimestamp` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `hasAlarm` INTEGER NOT NULL,
                        `alarmDaysBefore` INTEGER NOT NULL,
                        `description` TEXT NOT NULL,
                        `registeredDateShamsi` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `melt_batches` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `abshodehFamilyId` INTEGER NOT NULL DEFAULT 0,
                        `abshodehBarcode` TEXT NOT NULL DEFAULT '',
                        `title` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'در حال ذوب',
                        `sourceItemIdsCsv` TEXT NOT NULL DEFAULT '',
                        `sourceBarcodesSummary` TEXT NOT NULL DEFAULT '',
                        `sourceItemCount` INTEGER NOT NULL DEFAULT 0,
                        `inputGrossWeight` REAL NOT NULL DEFAULT 0.0,
                        `inputStoneWeight` REAL NOT NULL DEFAULT 0.0,
                        `inputNetWeight` REAL NOT NULL DEFAULT 0.0,
                        `inputWeight750Eq` REAL NOT NULL DEFAULT 0.0,
                        `weightedAvgPurchasePricePerGram` REAL NOT NULL DEFAULT 0.0,
                        `totalRawPurchaseValue` REAL NOT NULL DEFAULT 0.0,
                        `lostPurchaseWageTotal` REAL NOT NULL DEFAULT 0.0,
                        `lostAccessoriesTotal` REAL NOT NULL DEFAULT 0.0,
                        `lostStoneValueTotal` REAL NOT NULL DEFAULT 0.0,
                        `meltingFeeTotal` REAL NOT NULL DEFAULT 0.0,
                        `totalCostBasis` REAL NOT NULL DEFAULT 0.0,
                        `outputNetWeight` REAL NOT NULL DEFAULT 0.0,
                        `outputCarat` INTEGER NOT NULL DEFAULT 750,
                        `outputWeight750Eq` REAL NOT NULL DEFAULT 0.0,
                        `weightDiff750Eq` REAL NOT NULL DEFAULT 0.0,
                        `ingotCount` INTEGER NOT NULL DEFAULT 1,
                        `ingotWeightsSummary` TEXT NOT NULL DEFAULT '',
                        `assayNumber` TEXT NOT NULL DEFAULT '',
                        `marketGoldPrice18kUsed` REAL NOT NULL DEFAULT 0.0,
                        `outputMarketValueTotal` REAL NOT NULL DEFAULT 0.0,
                        `weightChangeValueToman` REAL NOT NULL DEFAULT 0.0,
                        `totalValueDropToman` REAL NOT NULL DEFAULT 0.0,
                        `netMeltProfitOrLoss` REAL NOT NULL DEFAULT 0.0,
                        `sentAt` INTEGER NOT NULL DEFAULT 0,
                        `completedAt` INTEGER NOT NULL DEFAULT 0,
                        `notes` TEXT NOT NULL DEFAULT ''
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_melt_batches_abshodehFamilyId` ON `melt_batches` (`abshodehFamilyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_melt_batches_status` ON `melt_batches` (`status`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `customer_credits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `customerId` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `sourceInvoiceId` INTEGER NOT NULL,
                        `sourceInvoiceNumber` TEXT NOT NULL,
                        `sourceDateShamsi` TEXT NOT NULL,
                        `sourceTimestamp` INTEGER NOT NULL,
                        `returnedItemsJson` TEXT NOT NULL,
                        `originalAmount` REAL NOT NULL,
                        `originalNetWeight` REAL NOT NULL,
                        `originalPricePerGram` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `consumedInvoiceId` INTEGER NOT NULL,
                        `consumedInvoiceNumber` TEXT NOT NULL,
                        `consumedTimestamp` INTEGER NOT NULL,
                        `consumedDateShamsi` TEXT NOT NULL,
                        `todayGoldPrice18kUsed` REAL NOT NULL,
                        `revaluedCreditAmount` REAL NOT NULL,
                        `newInvoiceFinalPrice` REAL NOT NULL,
                        `settlementDirection` TEXT NOT NULL,
                        `netDifferenceAmount` REAL NOT NULL,
                        `refundToCustomerMethod` TEXT NOT NULL,
                        `refundToCustomerInfo` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `creditKind` TEXT NOT NULL DEFAULT 'GOLD_WEIGHT',
                        `originType` TEXT NOT NULL DEFAULT 'VOID_RETURN',
                        `manualPaymentMethod` TEXT NOT NULL DEFAULT '',
                        `usedAmount` REAL NOT NULL DEFAULT 0.0
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_status` ON `customer_credits` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_customerPhone` ON `customer_credits` (`customerPhone`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_sourceInvoiceId` ON `customer_credits` (`sourceInvoiceId`)")

                db.execSQL(
                    "INSERT INTO `customers` (`name`, `phone`, `createdAt`, `totalPurchasesCount`, `totalPurchasesAmount`) VALUES ('امیر قاسمی', '09128889900', 1750000000000, 1, 20000000.6)"
                )
                db.execSQL(
                    """
                    INSERT INTO `customer_credits`
                    (`customerId`, `customerName`, `customerPhone`, `sourceInvoiceId`, `sourceInvoiceNumber`, `sourceDateShamsi`, `sourceTimestamp`,
                     `returnedItemsJson`, `originalAmount`, `originalNetWeight`, `originalPricePerGram`, `notes`, `status`,
                     `consumedInvoiceId`, `consumedInvoiceNumber`, `consumedTimestamp`, `consumedDateShamsi`, `todayGoldPrice18kUsed`,
                     `revaluedCreditAmount`, `newInvoiceFinalPrice`, `settlementDirection`, `netDifferenceAmount`, `refundToCustomerMethod`,
                     `refundToCustomerInfo`, `createdAt`, `creditKind`, `originType`, `usedAmount`)
                    VALUES (1, 'امیر قاسمی', '09128889900', 1, 'INV-33', '1404/09/01', 1750000000000, '',
                            18500000.5, 3.0, 6166666.7, 'اعتبار v33', 'ACTIVE', 0, '', 0, '', 6500000.0,
                            19500000.3, 0.0, '', 0.0, '', '', 1750000000000, 'FIXED_TOMAN', 'MANUAL_DEPOSIT', 3500000.4)
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `cheques` (`type`, `chequeNumber`, `bankName`, `accountHolder`, `amount`, `issueDateShamsi`,
                        `dueDateShamsi`, `dueTimestamp`, `status`, `hasAlarm`, `alarmDaysBefore`, `description`, `registeredDateShamsi`, `createdAt`)
                    VALUES ('PAYABLE', 'CHQ-3301', 'سامان', 'همکار زرگر', 33000000.5, '1404/09/01', '1404/10/01', 1755000000000, 'IN_PROGRESS', 1, 1, 'چک v33', '1404/09/01', 1750000000000)
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v33Helper.writableDatabase.close()
        v33Helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val cust = roomDb.customerDao().getAllCustomersList().first()
            assertEquals(20_000_001L, cust.totalPurchasesAmount)

            val credits = roomDb.customerCreditDao().getAllCreditsList()
            assertEquals(1, credits.size)
            val cr = credits.first()
            assertEquals(18_500_001L, cr.originalAmount)
            assertEquals(6_166_667L, cr.originalPricePerGram)
            assertEquals(19_500_000L, cr.revaluedCreditAmount)
            assertEquals(3_500_000L, cr.usedAmount)

            val cheques = roomDb.chequeDao().getAllChequesList()
            assertEquals(1, cheques.size)
            assertEquals(33_000_001L, cheques.first().amount)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `migrating from version 35 to 36 creates inventory_part_events with indices and preserves data without cascade`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v35_to_v36_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        val v35SchemaFile = listOf(
            java.io.File("schemas/com.example.data.db.AppDatabase/35.json"),
            java.io.File("app/schemas/com.example.data.db.AppDatabase/35.json")
        ).firstOrNull { it.exists() && it.isFile }
        assertNotNull("Expected exported Room schema JSON for version 35", v35SchemaFile)
        val v35DbObj = org.json.JSONObject(v35SchemaFile!!.readText()).getJSONObject("database")
        val entitiesArray = v35DbObj.getJSONArray("entities")

        val v35Helper = object : SQLiteOpenHelper(context, dbName, null, 35) {
            override fun onCreate(db: SQLiteDatabase) {
                for (i in 0 until entitiesArray.length()) {
                    val entityObj = entitiesArray.getJSONObject(i)
                    val tableName = entityObj.getString("tableName")
                    val createSql = entityObj.getString("createSql").replace("\${TABLE_NAME}", tableName)
                    db.execSQL(createSql)
                    val indices = entityObj.optJSONArray("indices")
                    if (indices != null) {
                        for (j in 0 until indices.length()) {
                            val idxSql = indices.getJSONObject(j)
                                .getString("createSql")
                                .replace("\${TABLE_NAME}", tableName)
                            db.execSQL(idxSql)
                        }
                    }
                }
                db.execSQL(
                    """
                    INSERT INTO `inventory`
                    (`barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`, `wagePercent`,
                     `wageAmount`, `purchasePricePerGram`, `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`,
                     `notes`, `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`, `parentId`,
                     `meltingFee`, `burnedExpense`, `isActive`, `assayNumber`, `serialBarcodes`, `soldSerialBarcodes`)
                    VALUES ('BR-V35-01', 'دستبند قدیمی', 'طلای ۱۸ عیار', 8.5, 750, 0.0, 8.5, 7.0, 250000, 7200000,
                            'موجود', 1750000000000, 0, '', 'پارت قبل از نسخه ۳۶', '', 7.0, 1, '', 'ویترین', 0,
                            0, 0, 1, '', '', '')
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        v35Helper.writableDatabase.close()
        v35Helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            // Existing v35 inventory row preserved losslessly
            val items = roomDb.inventoryDao().getAllInventoryList()
            assertEquals(1, items.size)
            val legacyItem = items.first()
            assertEquals("BR-V35-01", legacyItem.barcode)
            assertEquals("دستبند قدیمی", legacyItem.title)
            assertEquals(7_200_000L, legacyItem.purchasePricePerGram)

            // Verify all 6 indices exist on inventory_part_events
            val expectedIndices = setOf(
                "index_inventory_part_events_itemId_timestamp_id",
                "index_inventory_part_events_familyId_timestamp_id",
                "index_inventory_part_events_timestamp_id",
                "index_inventory_part_events_eventType_timestamp_id",
                "index_inventory_part_events_actorId_timestamp_id",
                "index_inventory_part_events_barcode"
            )
            val actualIndices = mutableSetOf<String>()
            roomDb.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type='index' AND tbl_name='inventory_part_events'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    actualIndices.add(cursor.getString(0))
                }
            }
            assertTrue(
                "Expected indices $expectedIndices, found $actualIndices",
                actualIndices.containsAll(expectedIndices)
            )

            // Verify append-only durability (deleting inventory row does NOT cascade-delete its history)
            roomDb.inventoryPartEventDao().insertEvent(
                com.example.data.db.InventoryPartEventEntity(
                    itemId = legacyItem.id,
                    familyId = legacyItem.id,
                    barcode = legacyItem.barcode,
                    itemTitle = legacyItem.title,
                    goldType = legacyItem.goldType,
                    eventType = com.example.data.db.InventoryPartEventEntity.EVENT_LOCATION_TRANSFER,
                    timestamp = 1_750_000_500_000L,
                    fromLocation = "ویترین",
                    toLocation = "گاوصندوق"
                )
            )
            roomDb.inventoryDao().deleteById(legacyItem.id)
            assertEquals(0, roomDb.inventoryDao().getAllInventoryList().size)

            val remainingEvents = roomDb.inventoryPartEventDao().getAllEventsList()
            assertEquals(1, remainingEvents.size)
            assertEquals("BR-V35-01", remainingEvents.first().barcode)
            assertEquals("گاوصندوق", remainingEvents.first().toLocation)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `migrating from version 36 to 37 adds cost basis columns with UNKNOWN default and preserves all existing data`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_v36_to_v37_test.db"
        createdDbNames.add(dbName)
        context.deleteDatabase(dbName)

        val v36SchemaFile = listOf(
            java.io.File("schemas/com.example.data.db.AppDatabase/36.json"),
            java.io.File("app/schemas/com.example.data.db.AppDatabase/36.json")
        ).firstOrNull { it.exists() && it.isFile }

        if (v36SchemaFile != null) {
            val v36DbObj = org.json.JSONObject(v36SchemaFile.readText()).getJSONObject("database")
            val entitiesArray = v36DbObj.getJSONArray("entities")
            val v36Helper = object : SQLiteOpenHelper(context, dbName, null, 36) {
                override fun onCreate(db: SQLiteDatabase) {
                    for (i in 0 until entitiesArray.length()) {
                        val entityObj = entitiesArray.getJSONObject(i)
                        val tableName = entityObj.getString("tableName")
                        val createSql = entityObj.getString("createSql").replace("\${TABLE_NAME}", tableName)
                        db.execSQL(createSql)
                        val indices = entityObj.optJSONArray("indices")
                        if (indices != null) {
                            for (j in 0 until indices.length()) {
                                val idxSql = indices.getJSONObject(j)
                                    .getString("createSql")
                                    .replace("\${TABLE_NAME}", tableName)
                                db.execSQL(idxSql)
                            }
                        }
                    }
                    db.execSQL(
                        """
                        INSERT INTO `inventory`
                        (`barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`, `wagePercent`,
                         `wageAmount`, `purchasePricePerGram`, `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`,
                         `notes`, `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`, `parentId`,
                         `meltingFee`, `burnedExpense`, `isActive`, `assayNumber`, `serialBarcodes`, `soldSerialBarcodes`)
                        VALUES ('BR-V36-01', 'گردنبند ۱۸ عیار', 'GOLD_18K', 10.0, 750, 1.0, 9.0, 12.0, 0, 15000000,
                                'موجود', 1750000000000, 0, '', 'یادداشت قبلی', 'img_ref_1', 7.0, 1, '500000', 'ویترین', 0,
                                0, 0, 1, '', '', '')
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        INSERT INTO `inventory_part_events`
                        (`itemId`, `familyId`, `barcode`, `itemTitle`, `goldType`, `eventType`, `timestamp`,
                         `fromLocation`, `toLocation`, `fromStatus`, `toStatus`, `quantityBefore`, `quantityAfter`,
                         `weightBefore`, `weightAfter`, `carat`, `assayNumber`, `invoiceNumber`, `relatedBatchId`,
                         `affectedSerials`, `changeSummary`, `actorId`, `actorName`)
                        VALUES (1, 1, 'BR-V36-01', 'گردنبند ۱۸ عیار', 'GOLD_18K', 'CREATED', 1750000000000,
                                '', 'ویترین', '', 'موجود', 0, 1, 0.0, 9.0, 750, '', '', 0, '', 'ثبت اولیه', '', '')
                        """.trimIndent()
                    )
                }

                override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }
            v36Helper.writableDatabase.close()
            v36Helper.close()
        } else {
            val v35SchemaFile = listOf(
                java.io.File("schemas/com.example.data.db.AppDatabase/35.json"),
                java.io.File("app/schemas/com.example.data.db.AppDatabase/35.json")
            ).firstOrNull { it.exists() && it.isFile }
            assertNotNull("Expected exported Room schema JSON for version 35 or 36", v35SchemaFile)
            val v35DbObj = org.json.JSONObject(v35SchemaFile!!.readText()).getJSONObject("database")
            val entitiesArray = v35DbObj.getJSONArray("entities")
            val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(36) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        for (i in 0 until entitiesArray.length()) {
                            val entityObj = entitiesArray.getJSONObject(i)
                            val tableName = entityObj.getString("tableName")
                            val createSql = entityObj.getString("createSql").replace("\${TABLE_NAME}", tableName)
                            db.execSQL(createSql)
                            val indices = entityObj.optJSONArray("indices")
                            if (indices != null) {
                                for (j in 0 until indices.length()) {
                                    val idxSql = indices.getJSONObject(j)
                                        .getString("createSql")
                                        .replace("\${TABLE_NAME}", tableName)
                                    db.execSQL(idxSql)
                                }
                            }
                        }
                        AppDatabase.MIGRATION_35_36.migrate(db)
                        db.execSQL(
                            """
                            INSERT INTO `inventory`
                            (`barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`, `wagePercent`,
                             `wageAmount`, `purchasePricePerGram`, `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`,
                             `notes`, `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`, `parentId`,
                             `meltingFee`, `burnedExpense`, `isActive`, `assayNumber`, `serialBarcodes`, `soldSerialBarcodes`)
                            VALUES ('BR-V36-01', 'گردنبند ۱۸ عیار', 'GOLD_18K', 10.0, 750, 1.0, 9.0, 12.0, 0, 15000000,
                                    'موجود', 1750000000000, 0, '', 'یادداشت قبلی', 'img_ref_1', 7.0, 1, '500000', 'ویترین', 0,
                                    0, 0, 1, '', '', '')
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO `inventory_part_events`
                            (`itemId`, `familyId`, `barcode`, `itemTitle`, `goldType`, `eventType`, `timestamp`,
                             `fromLocation`, `toLocation`, `fromStatus`, `toStatus`, `quantityBefore`, `quantityAfter`,
                             `weightBefore`, `weightAfter`, `carat`, `assayNumber`, `invoiceNumber`, `relatedBatchId`,
                             `affectedSerials`, `changeSummary`, `actorId`, `actorName`)
                            VALUES (1, 1, 'BR-V36-01', 'گردنبند ۱۸ عیار', 'GOLD_18K', 'CREATED', 1750000000000,
                                    '', 'ویترین', '', 'موجود', 0, 1, 0.0, 9.0, 750, '', '', 0, '', 'ثبت اولیه', '', '')
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
            helper.writableDatabase.close()
            helper.close()
        }

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

        try {
            val items = roomDb.inventoryDao().getAllInventoryList()
            assertEquals(1, items.size)
            val item = items.first()
            assertEquals("BR-V36-01", item.barcode)
            assertEquals("گردنبند ۱۸ عیار", item.title)
            assertEquals(9.0, item.netWeight, 0.0001)
            assertEquals(15_000_000L, item.purchasePricePerGram)
            assertEquals("img_ref_1", item.imageUri)
            // Must NOT fabricate 0 as complete cost basis for pre-37 rows
            assertEquals(com.example.data.db.GoldItemEntity.COST_BASIS_UNKNOWN, item.costBasisStatus)
            assertEquals(0L, item.initialCostBasis)
            assertEquals(0L, item.remainingCostBasis)
            org.junit.Assert.assertNull(com.example.data.util.InventoryCostBasisUtil.resolveRemainingCostBasis(item))
            assertEquals(0.0, item.purchaseWagePercent, 0.0001)
            assertEquals(0.0, item.purchaseTaxPercent, 0.0001)
            assertEquals(0L, item.accessoriesAmount)
            assertEquals(0, item.initialQuantity)
            assertEquals(0.0, item.initialNetWeight, 0.0001)

            val events = roomDb.inventoryPartEventDao().getAllEventsList()
            assertEquals(1, events.size)
            assertEquals(0L, events.first().costBasisAllocated)
            assertEquals("", events.first().costBasisStatus)
            assertEquals("CREATED", events.first().eventType)
        } finally {
            roomDb.close()
        }
    }
}

