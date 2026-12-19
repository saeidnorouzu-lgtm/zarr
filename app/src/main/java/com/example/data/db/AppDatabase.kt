package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CalculationEntity::class,
        BankCalculatorEntity::class,
        PriceAlertEntity::class,
        MarketPriceEntity::class,
        YieldCalculatorEntity::class,
        GoldSpecsEntity::class,
        CustomerEntity::class,
        SalesInvoiceEntity::class,
        GoldItemEntity::class,
        ChequeEntity::class,
        MeltBatchEntity::class,
        CustomerCreditEntity::class,
        InventoryPartEventEntity::class
    ],
    version = AppDatabase.DATABASE_VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun calculationDao(): CalculationDao
    abstract fun bankCalculatorDao(): BankCalculatorDao
    abstract fun priceAlertDao(): PriceAlertDao
    abstract fun marketPriceDao(): MarketPriceDao
    abstract fun yieldCalculatorDao(): YieldCalculatorDao
    abstract fun goldSpecsDao(): GoldSpecsDao
    abstract fun customerDao(): CustomerDao
    abstract fun salesInvoiceDao(): SalesInvoiceDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun chequeDao(): ChequeDao
    abstract fun meltBatchDao(): MeltBatchDao
    abstract fun customerCreditDao(): CustomerCreditDao
    abstract fun inventoryPartEventDao(): InventoryPartEventDao

    sealed interface DatabaseCompatibility {
        sealed interface Compatible : DatabaseCompatibility {
            /** دیتابیس هنوز روی دیسک ایجاد نشده است (نصب جدید یا حذف‌شده). */
            data object NotCreatedYet : Compatible

            /** دیتابیس روی دیسک موجود، قابل خواندن و از نظر نسخه سازگار با برنامه است. */
            data class ExistingValid(val onDiskVersion: Int) : Compatible
        }

        data class DowngradeDetected(
            val onDiskVersion: Int,
            val appVersion: Int
        ) : DatabaseCompatibility

        /** فایل دیتابیس روی دیسک وجود دارد اما نسخه آن به‌علت خرابی، ناقص بودن یا خطای دسترسی قابل تشخیص نیست. */
        data class UnreadableOrCorrupted(
            val reason: String,
            val causeClass: String? = null
        ) : DatabaseCompatibility
    }

    companion object {
        const val DATABASE_NAME = "gold_calculator_db"
        const val DATABASE_VERSION = 37

        /**
         * خط مبنای رسمی و مستقل اسکیمای دیتابیس (Production Baseline Schema Version).
         *
         * سیاست پشتیبانی مهاجرت دیتابیس (Database Migration Support Policy):
         * - این برنامه هنوز به‌صورت عمومی منتشر نشده است؛ بنابراین نسخه‌های پایین‌تر از ۳۴ (نسخه‌های ۱ تا ۳۳)
         *   صرفاً مهاجرت‌های دوره توسعه پیش از انتشار (Pre-release / Experimental) محسوب می‌شوند و مسیرهای
         *   تاریخی آن‌ها (از جمله بازسازی جدول چک در 19->20 و 19->21) تضمین ارتقای بدون از دست رفتن داده در
         *   محیط تولید ندارند.
         * - نسخه ۳۴ نخستین اسکیمای مبنای رسمی تولید (با خروجی مستندسازی‌شده در app/schemas/.../34.json) است.
         * - این ثابت به‌صورت مستقل از [DATABASE_VERSION] نگهداری می‌شود تا با ارتقای آینده به نسخه‌های ۳۵ و
         *   بالاتر جابه‌جا نشود؛ تمام مهاجرت‌های پس از نسخه ۳۴ باید همراه با اسکیمای صادرشده و تست‌های
         *   خودکار حفظ کامل داده‌ها (Lossless Migration Tests) ارائه شوند.
         */
        const val BASELINE_SCHEMA_VERSION = 34

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE calculation_history ADD COLUMN wageFixed REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE calculation_history ADD COLUMN goldTypeKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE calculation_history ADD COLUMN coinTypeKey TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val existingColumns = mutableSetOf<String>()
                val cursor = db.query("PRAGMA table_info(`market_prices`)")
                cursor.use { c ->
                    val nameIndex = c.getColumnIndex("name")
                    if (nameIndex != -1) {
                        while (c.moveToNext()) {
                            existingColumns.add(c.getString(nameIndex))
                        }
                    }
                }

                if (!existingColumns.contains("sourceTimestamp")) {
                    db.execSQL("ALTER TABLE `market_prices` ADD COLUMN `sourceTimestamp` INTEGER NOT NULL DEFAULT 0")
                }
                if (!existingColumns.contains("fetchTimestamp")) {
                    db.execSQL("ALTER TABLE `market_prices` ADD COLUMN `fetchTimestamp` INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `paymentMethod` TEXT NOT NULL DEFAULT 'CASH'")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `installmentPrepaymentMethod` TEXT NOT NULL DEFAULT 'POS'")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `paidAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `remainingAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `isSettled` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `dueDateShamsi` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `dueTimestamp` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `hasDueReminder` INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `bankAccountInfo` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `itemsJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `installmentsJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `invoiceType` TEXT NOT NULL DEFAULT 'SELL'")
                db.execSQL("ALTER TABLE `customers` ADD COLUMN `bankAccountsJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_barcode` ON `inventory` (`barcode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_status` ON `inventory` (`status`)")
            }
        }

        private val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `imageUri` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `profitPercent` REAL NOT NULL DEFAULT 7.0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `quantity` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `accessories` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `location` TEXT NOT NULL DEFAULT 'ویترین'")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_location` ON `inventory` (`location`)")
            }
        }

        private val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `cheques`")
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
            }
        }

        private val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cheques_new` (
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
                try {
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `cheques_new` (`id`, `type`, `chequeNumber`, `bankName`, `accountHolder`, `amount`, `issueDateShamsi`, `dueDateShamsi`, `dueTimestamp`, `status`, `hasAlarm`, `alarmDaysBefore`, `description`, `registeredDateShamsi`, `createdAt`)
                        SELECT `id`, `type`, `chequeNumber`, `bankName`, `accountHolder`, `amount`, `issueDateShamsi`, `dueDateShamsi`, `dueTimestamp`, `status`, `hasAlarm`, `alarmDaysBefore`, `description`, `registeredDateShamsi`, `createdAt` FROM `cheques`
                        """.trimIndent()
                    )
                } catch (_: Exception) {}
                db.execSQL("DROP TABLE IF EXISTS `cheques`")
                db.execSQL("ALTER TABLE `cheques_new` RENAME TO `cheques`")
            }
        }

        private val MIGRATION_19_21 = object : Migration(19, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `cheques`")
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
            }
        }

        private val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `isVoided` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `voidReason` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `voidTimestamp` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `returnedItemsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `refundReceiptJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `parentId` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
            }
        }

        private val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `meltingFee` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `burnedExpense` REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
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
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_status` ON `customer_credits` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_customerPhone` ON `customer_credits` (`customerPhone`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_sourceInvoiceId` ON `customer_credits` (`sourceInvoiceId`)")

                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `appliedCreditId` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `appliedCreditAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `appliedCreditDetailsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `creditRefundToCustomerAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `creditRefundToCustomerMethod` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `creditRefundToCustomerInfo` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `customer_credits` ADD COLUMN `creditKind` TEXT NOT NULL DEFAULT 'GOLD_WEIGHT'")
                db.execSQL("ALTER TABLE `customer_credits` ADD COLUMN `originType` TEXT NOT NULL DEFAULT 'VOID_RETURN'")
                db.execSQL("ALTER TABLE `customer_credits` ADD COLUMN `manualPaymentMethod` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `customer_credits` ADD COLUMN `usedAmount` REAL NOT NULL DEFAULT 0.0")
            }
        }

        private val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `assayNumber` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `isActive` INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_30_31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `serialBarcodes` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `soldSerialBarcodes` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_31_32 = object : Migration(31, 32) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `replacedByInvoiceNumber` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `replacesInvoiceNumber` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_32_33 = object : Migration(32, 33) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `customerId` INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // ۱. تبدیل ستون‌های مالی sales_invoices از REAL به INTEGER (تومان صحیح)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sales_invoices_v34` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `dateShamsi` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `customerId` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `itemTitle` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `grossWeight` REAL NOT NULL,
                        `stoneDeductionWeight` REAL NOT NULL,
                        `netGoldWeight` REAL NOT NULL,
                        `pricePerGram` INTEGER NOT NULL,
                        `mesghalPrice` INTEGER NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` INTEGER NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `profitAmount` INTEGER NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `taxAmount` INTEGER NOT NULL,
                        `accessoriesPrice` INTEGER NOT NULL,
                        `discountAmount` INTEGER NOT NULL,
                        `finalPrice` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `installmentPrepaymentMethod` TEXT NOT NULL,
                        `paidAmount` INTEGER NOT NULL,
                        `remainingAmount` INTEGER NOT NULL,
                        `isSettled` INTEGER NOT NULL,
                        `dueDateShamsi` TEXT NOT NULL,
                        `dueTimestamp` INTEGER NOT NULL,
                        `hasDueReminder` INTEGER NOT NULL,
                        `bankAccountInfo` TEXT NOT NULL,
                        `itemsJson` TEXT NOT NULL,
                        `installmentsJson` TEXT NOT NULL,
                        `invoiceType` TEXT NOT NULL,
                        `isVoided` INTEGER NOT NULL,
                        `voidReason` TEXT NOT NULL,
                        `voidTimestamp` INTEGER NOT NULL,
                        `returnedItemsJson` TEXT NOT NULL,
                        `refundReceiptJson` TEXT NOT NULL,
                        `appliedCreditId` INTEGER NOT NULL,
                        `appliedCreditAmount` INTEGER NOT NULL,
                        `appliedCreditDetailsJson` TEXT NOT NULL,
                        `creditRefundToCustomerAmount` INTEGER NOT NULL,
                        `creditRefundToCustomerMethod` TEXT NOT NULL,
                        `creditRefundToCustomerInfo` TEXT NOT NULL,
                        `replacedByInvoiceNumber` TEXT NOT NULL,
                        `replacesInvoiceNumber` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `sales_invoices_v34` (
                        `id`, `invoiceNumber`, `dateShamsi`, `timestamp`, `customerId`, `customerName`, `customerPhone`,
                        `itemTitle`, `goldType`, `carat`, `grossWeight`, `stoneDeductionWeight`, `netGoldWeight`,
                        `pricePerGram`, `mesghalPrice`, `wagePercent`, `wageAmount`, `profitPercent`, `profitAmount`,
                        `taxPercent`, `taxAmount`, `accessoriesPrice`, `discountAmount`, `finalPrice`, `notes`,
                        `paymentMethod`, `installmentPrepaymentMethod`, `paidAmount`, `remainingAmount`, `isSettled`,
                        `dueDateShamsi`, `dueTimestamp`, `hasDueReminder`, `bankAccountInfo`, `itemsJson`, `installmentsJson`,
                        `invoiceType`, `isVoided`, `voidReason`, `voidTimestamp`, `returnedItemsJson`, `refundReceiptJson`,
                        `appliedCreditId`, `appliedCreditAmount`, `appliedCreditDetailsJson`, `creditRefundToCustomerAmount`,
                        `creditRefundToCustomerMethod`, `creditRefundToCustomerInfo`, `replacedByInvoiceNumber`, `replacesInvoiceNumber`
                    )
                    SELECT
                        `id`, `invoiceNumber`, `dateShamsi`, `timestamp`, `customerId`, `customerName`, `customerPhone`,
                        `itemTitle`, `goldType`, `carat`, `grossWeight`, `stoneDeductionWeight`, `netGoldWeight`,
                        CAST(ROUND(COALESCE(`pricePerGram`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`mesghalPrice`, 0)) AS INTEGER),
                        `wagePercent`,
                        CAST(ROUND(COALESCE(`wageAmount`, 0)) AS INTEGER),
                        `profitPercent`,
                        CAST(ROUND(COALESCE(`profitAmount`, 0)) AS INTEGER),
                        `taxPercent`,
                        CAST(ROUND(COALESCE(`taxAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`accessoriesPrice`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`discountAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`finalPrice`, 0)) AS INTEGER),
                        `notes`, `paymentMethod`, `installmentPrepaymentMethod`,
                        CAST(ROUND(COALESCE(`paidAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`remainingAmount`, 0)) AS INTEGER),
                        `isSettled`, `dueDateShamsi`, `dueTimestamp`, `hasDueReminder`, `bankAccountInfo`,
                        `itemsJson`, `installmentsJson`, `invoiceType`, `isVoided`, `voidReason`, `voidTimestamp`,
                        `returnedItemsJson`, `refundReceiptJson`, `appliedCreditId`,
                        CAST(ROUND(COALESCE(`appliedCreditAmount`, 0)) AS INTEGER),
                        `appliedCreditDetailsJson`,
                        CAST(ROUND(COALESCE(`creditRefundToCustomerAmount`, 0)) AS INTEGER),
                        `creditRefundToCustomerMethod`, `creditRefundToCustomerInfo`,
                        `replacedByInvoiceNumber`, `replacesInvoiceNumber`
                    FROM `sales_invoices`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `sales_invoices`")
                db.execSQL("ALTER TABLE `sales_invoices_v34` RENAME TO `sales_invoices`")

                // ۲. تبدیل ستون‌های مالی customer_credits به INTEGER
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `customer_credits_v34` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `customerId` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `sourceInvoiceId` INTEGER NOT NULL,
                        `sourceInvoiceNumber` TEXT NOT NULL,
                        `sourceDateShamsi` TEXT NOT NULL,
                        `sourceTimestamp` INTEGER NOT NULL,
                        `returnedItemsJson` TEXT NOT NULL,
                        `originalAmount` INTEGER NOT NULL,
                        `usedAmount` INTEGER NOT NULL,
                        `originalNetWeight` REAL NOT NULL,
                        `originalPricePerGram` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `consumedInvoiceId` INTEGER NOT NULL,
                        `consumedInvoiceNumber` TEXT NOT NULL,
                        `consumedTimestamp` INTEGER NOT NULL,
                        `consumedDateShamsi` TEXT NOT NULL,
                        `todayGoldPrice18kUsed` INTEGER NOT NULL,
                        `revaluedCreditAmount` INTEGER NOT NULL,
                        `newInvoiceFinalPrice` INTEGER NOT NULL,
                        `settlementDirection` TEXT NOT NULL,
                        `netDifferenceAmount` INTEGER NOT NULL,
                        `refundToCustomerMethod` TEXT NOT NULL,
                        `refundToCustomerInfo` TEXT NOT NULL,
                        `creditKind` TEXT NOT NULL,
                        `originType` TEXT NOT NULL,
                        `manualPaymentMethod` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `customer_credits_v34` (
                        `id`, `customerId`, `customerName`, `customerPhone`, `sourceInvoiceId`, `sourceInvoiceNumber`,
                        `sourceDateShamsi`, `sourceTimestamp`, `returnedItemsJson`, `originalAmount`, `usedAmount`,
                        `originalNetWeight`, `originalPricePerGram`, `notes`, `status`, `consumedInvoiceId`,
                        `consumedInvoiceNumber`, `consumedTimestamp`, `consumedDateShamsi`, `todayGoldPrice18kUsed`,
                        `revaluedCreditAmount`, `newInvoiceFinalPrice`, `settlementDirection`, `netDifferenceAmount`,
                        `refundToCustomerMethod`, `refundToCustomerInfo`, `creditKind`, `originType`,
                        `manualPaymentMethod`, `createdAt`
                    )
                    SELECT
                        `id`, `customerId`, `customerName`, `customerPhone`, `sourceInvoiceId`, `sourceInvoiceNumber`,
                        `sourceDateShamsi`, `sourceTimestamp`, `returnedItemsJson`,
                        CAST(ROUND(COALESCE(`originalAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`usedAmount`, 0)) AS INTEGER),
                        `originalNetWeight`,
                        CAST(ROUND(COALESCE(`originalPricePerGram`, 0)) AS INTEGER),
                        `notes`, `status`, `consumedInvoiceId`, `consumedInvoiceNumber`, `consumedTimestamp`,
                        `consumedDateShamsi`,
                        CAST(ROUND(COALESCE(`todayGoldPrice18kUsed`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`revaluedCreditAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`newInvoiceFinalPrice`, 0)) AS INTEGER),
                        `settlementDirection`,
                        CAST(ROUND(COALESCE(`netDifferenceAmount`, 0)) AS INTEGER),
                        `refundToCustomerMethod`, `refundToCustomerInfo`, `creditKind`, `originType`,
                        `manualPaymentMethod`, `createdAt`
                    FROM `customer_credits`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `customer_credits`")
                db.execSQL("ALTER TABLE `customer_credits_v34` RENAME TO `customer_credits`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_status` ON `customer_credits` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_customerPhone` ON `customer_credits` (`customerPhone`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_sourceInvoiceId` ON `customer_credits` (`sourceInvoiceId`)")

                // ۳. تبدیل ستون مبلغ cheques به INTEGER
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cheques_v34` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `type` TEXT NOT NULL,
                        `chequeNumber` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `accountHolder` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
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
                    INSERT INTO `cheques_v34` (
                        `id`, `type`, `chequeNumber`, `bankName`, `accountHolder`, `amount`, `issueDateShamsi`,
                        `dueDateShamsi`, `dueTimestamp`, `status`, `hasAlarm`, `alarmDaysBefore`, `description`,
                        `registeredDateShamsi`, `createdAt`
                    )
                    SELECT
                        `id`, `type`, `chequeNumber`, `bankName`, `accountHolder`,
                        CAST(ROUND(COALESCE(`amount`, 0)) AS INTEGER),
                        `issueDateShamsi`, `dueDateShamsi`, `dueTimestamp`, `status`, `hasAlarm`,
                        `alarmDaysBefore`, `description`, `registeredDateShamsi`, `createdAt`
                    FROM `cheques`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `cheques`")
                db.execSQL("ALTER TABLE `cheques_v34` RENAME TO `cheques`")

                // ۴. تبدیل ستون مجموع خرید customers به INTEGER
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `customers_v34` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `totalPurchasesCount` INTEGER NOT NULL,
                        `totalPurchasesAmount` INTEGER NOT NULL,
                        `bankAccountsJson` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `customers_v34` (
                        `id`, `name`, `phone`, `createdAt`, `totalPurchasesCount`, `totalPurchasesAmount`, `bankAccountsJson`
                    )
                    SELECT
                        `id`, `name`, `phone`, `createdAt`, `totalPurchasesCount`,
                        CAST(ROUND(COALESCE(`totalPurchasesAmount`, 0)) AS INTEGER),
                        `bankAccountsJson`
                    FROM `customers`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `customers`")
                db.execSQL("ALTER TABLE `customers_v34` RENAME TO `customers`")

                // ۵. تبدیل ستون‌های مالی inventory به INTEGER
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `inventory_v34` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `parentId` INTEGER NOT NULL,
                        `barcode` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `stoneWeight` REAL NOT NULL,
                        `netWeight` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` INTEGER NOT NULL,
                        `purchasePricePerGram` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `soldTimestamp` INTEGER NOT NULL,
                        `soldInvoiceNumber` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `imageUri` TEXT NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `accessories` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `meltingFee` INTEGER NOT NULL,
                        `burnedExpense` INTEGER NOT NULL,
                        `assayNumber` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `serialBarcodes` TEXT NOT NULL,
                        `soldSerialBarcodes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `inventory_v34` (
                        `id`, `parentId`, `barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`,
                        `wagePercent`, `wageAmount`, `purchasePricePerGram`, `status`, `createdAt`, `soldTimestamp`,
                        `soldInvoiceNumber`, `notes`, `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`,
                        `meltingFee`, `burnedExpense`, `assayNumber`, `isActive`, `serialBarcodes`, `soldSerialBarcodes`
                    )
                    SELECT
                        `id`, `parentId`, `barcode`, `title`, `goldType`, `weight`, `carat`, `stoneWeight`, `netWeight`,
                        `wagePercent`,
                        CAST(ROUND(COALESCE(`wageAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`purchasePricePerGram`, 0)) AS INTEGER),
                        `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`, `notes`, `imageUri`,
                        `profitPercent`, `quantity`, `accessories`, `location`,
                        CAST(ROUND(COALESCE(`meltingFee`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`burnedExpense`, 0)) AS INTEGER),
                        `assayNumber`, `isActive`, `serialBarcodes`, `soldSerialBarcodes`
                    FROM `inventory`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `inventory`")
                db.execSQL("ALTER TABLE `inventory_v34` RENAME TO `inventory`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_barcode` ON `inventory` (`barcode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_status` ON `inventory` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_location` ON `inventory` (`location`)")

                // ۶. تبدیل ستون‌های مالی melt_batches به INTEGER
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `melt_batches_v34` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `abshodehFamilyId` INTEGER NOT NULL,
                        `abshodehBarcode` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `sourceItemIdsCsv` TEXT NOT NULL,
                        `sourceBarcodesSummary` TEXT NOT NULL,
                        `sourceItemCount` INTEGER NOT NULL,
                        `inputGrossWeight` REAL NOT NULL,
                        `inputStoneWeight` REAL NOT NULL,
                        `inputNetWeight` REAL NOT NULL,
                        `inputWeight750Eq` REAL NOT NULL,
                        `weightedAvgPurchasePricePerGram` INTEGER NOT NULL,
                        `totalRawPurchaseValue` INTEGER NOT NULL,
                        `lostPurchaseWageTotal` INTEGER NOT NULL,
                        `lostAccessoriesTotal` INTEGER NOT NULL,
                        `lostStoneValueTotal` INTEGER NOT NULL,
                        `meltingFeeTotal` INTEGER NOT NULL,
                        `totalCostBasis` INTEGER NOT NULL,
                        `outputNetWeight` REAL NOT NULL,
                        `outputCarat` INTEGER NOT NULL,
                        `outputWeight750Eq` REAL NOT NULL,
                        `weightDiff750Eq` REAL NOT NULL,
                        `ingotCount` INTEGER NOT NULL,
                        `ingotWeightsSummary` TEXT NOT NULL,
                        `assayNumber` TEXT NOT NULL,
                        `marketGoldPrice18kUsed` INTEGER NOT NULL,
                        `outputMarketValueTotal` INTEGER NOT NULL,
                        `weightChangeValueToman` INTEGER NOT NULL,
                        `totalValueDropToman` INTEGER NOT NULL,
                        `netMeltProfitOrLoss` INTEGER NOT NULL,
                        `sentAt` INTEGER NOT NULL,
                        `completedAt` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `melt_batches_v34` (
                        `id`, `abshodehFamilyId`, `abshodehBarcode`, `title`, `status`, `sourceItemIdsCsv`,
                        `sourceBarcodesSummary`, `sourceItemCount`, `inputGrossWeight`, `inputStoneWeight`,
                        `inputNetWeight`, `inputWeight750Eq`, `weightedAvgPurchasePricePerGram`, `totalRawPurchaseValue`,
                        `lostPurchaseWageTotal`, `lostAccessoriesTotal`, `lostStoneValueTotal`, `meltingFeeTotal`,
                        `totalCostBasis`, `outputNetWeight`, `outputCarat`, `outputWeight750Eq`, `weightDiff750Eq`,
                        `ingotCount`, `ingotWeightsSummary`, `assayNumber`, `marketGoldPrice18kUsed`,
                        `outputMarketValueTotal`, `weightChangeValueToman`, `totalValueDropToman`,
                        `netMeltProfitOrLoss`, `sentAt`, `completedAt`, `notes`
                    )
                    SELECT
                        `id`, `abshodehFamilyId`, `abshodehBarcode`, `title`, `status`, `sourceItemIdsCsv`,
                        `sourceBarcodesSummary`, `sourceItemCount`, `inputGrossWeight`, `inputStoneWeight`,
                        `inputNetWeight`, `inputWeight750Eq`,
                        CAST(ROUND(COALESCE(`weightedAvgPurchasePricePerGram`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`totalRawPurchaseValue`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`lostPurchaseWageTotal`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`lostAccessoriesTotal`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`lostStoneValueTotal`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`meltingFeeTotal`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`totalCostBasis`, 0)) AS INTEGER),
                        `outputNetWeight`, `outputCarat`, `outputWeight750Eq`, `weightDiff750Eq`,
                        `ingotCount`, `ingotWeightsSummary`, `assayNumber`,
                        CAST(ROUND(COALESCE(`marketGoldPrice18kUsed`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`outputMarketValueTotal`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`weightChangeValueToman`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`totalValueDropToman`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`netMeltProfitOrLoss`, 0)) AS INTEGER),
                        `sentAt`, `completedAt`, `notes`
                    FROM `melt_batches`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `melt_batches`")
                db.execSQL("ALTER TABLE `melt_batches_v34` RENAME TO `melt_batches`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_melt_batches_abshodehFamilyId` ON `melt_batches` (`abshodehFamilyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_melt_batches_status` ON `melt_batches` (`status`)")

                // ۷. تبدیل ستون‌های مالی calculation_history به INTEGER
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `calculation_history_v34` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `goldPricePerGram` INTEGER NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `taxPercent` REAL NOT NULL,
                        `finalSellPrice` INTEGER NOT NULL,
                        `finalBuyPrice` INTEGER NOT NULL,
                        `profitAmount` INTEGER NOT NULL,
                        `wageAmount` INTEGER NOT NULL,
                        `rawGoldValue` INTEGER NOT NULL,
                        `taxAmount` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `wageFixed` INTEGER NOT NULL,
                        `goldTypeKey` TEXT NOT NULL,
                        `coinTypeKey` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `calculation_history_v34` (
                        `id`, `goldType`, `goldPricePerGram`, `weight`, `carat`, `wagePercent`, `profitPercent`,
                        `taxPercent`, `finalSellPrice`, `finalBuyPrice`, `profitAmount`, `wageAmount`,
                        `rawGoldValue`, `taxAmount`, `timestamp`, `note`, `wageFixed`, `goldTypeKey`, `coinTypeKey`
                    )
                    SELECT
                        `id`, `goldType`,
                        CAST(ROUND(COALESCE(`goldPricePerGram`, 0)) AS INTEGER),
                        `weight`, `carat`, `wagePercent`, `profitPercent`, `taxPercent`,
                        CAST(ROUND(COALESCE(`finalSellPrice`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`finalBuyPrice`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`profitAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`wageAmount`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`rawGoldValue`, 0)) AS INTEGER),
                        CAST(ROUND(COALESCE(`taxAmount`, 0)) AS INTEGER),
                        `timestamp`, `note`,
                        CAST(ROUND(COALESCE(`wageFixed`, 0)) AS INTEGER),
                        `goldTypeKey`, `coinTypeKey`
                    FROM `calculation_history`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `calculation_history`")
                db.execSQL("ALTER TABLE `calculation_history_v34` RENAME TO `calculation_history`")
            }
        }

        /**
         * مهاجرت بدون از دست رفتن داده از نسخه ۳۴ به ۳۵ (فاز سوم بهینه‌سازی دیتابیس):
         * - PERF-06: بازسازی ایمن جدول inventory جهت هم‌تراز کردن collation ستون barcode به COLLATE NOCASE
         *   با ایندکس غیرتک‌مقداره (بدون حذف، ادغام یا تغییر هیچ بارکد موجود حتی در صورت برخورد حروف کوچک/بزرگ)
         *   و ارتقای ایندکس status به (status, isActive) و افزودن ایندکس‌های parentId و soldInvoiceNumber.
         * - PERF-02: افزودن ایندکس‌های اثبات‌شده و غیرتکراری روی sales_invoices.
         * - PERF-16: افزودن ایندکس‌های اثبات‌شده روی customers، cheques، customer_credits، price_alerts و calculation_history.
         */
        val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1) بازسازی بدون اتلاف جدول inventory برای هم‌ترازی COLLATE NOCASE روی ستون barcode (PERF-06)
                // حفظ مقدار AUTOINCREMENT در sqlite_sequence پیش از حذف جدول تا شناسه‌های حذف‌شده هرگز بازتولید نشوند
                var previousInventorySeq = 0L
                var hasSqliteSequence = false
                db.query("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'sqlite_sequence' LIMIT 1").use { c ->
                    hasSqliteSequence = c.moveToFirst()
                }
                if (hasSqliteSequence) {
                    db.query("SELECT seq FROM sqlite_sequence WHERE name = 'inventory' LIMIT 1").use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) {
                            previousInventorySeq = c.getLong(0)
                        }
                    }
                }
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `inventory_v35` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `parentId` INTEGER NOT NULL,
                        `barcode` TEXT NOT NULL COLLATE NOCASE,
                        `title` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `weight` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `stoneWeight` REAL NOT NULL,
                        `netWeight` REAL NOT NULL,
                        `wagePercent` REAL NOT NULL,
                        `wageAmount` INTEGER NOT NULL,
                        `purchasePricePerGram` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `soldTimestamp` INTEGER NOT NULL,
                        `soldInvoiceNumber` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `imageUri` TEXT NOT NULL,
                        `profitPercent` REAL NOT NULL,
                        `quantity` INTEGER NOT NULL,
                        `accessories` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `meltingFee` INTEGER NOT NULL,
                        `burnedExpense` INTEGER NOT NULL,
                        `assayNumber` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `serialBarcodes` TEXT NOT NULL,
                        `soldSerialBarcodes` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `inventory_v35` (
                        `id`, `parentId`, `barcode`, `title`, `goldType`, `weight`, `carat`,
                        `stoneWeight`, `netWeight`, `wagePercent`, `wageAmount`, `purchasePricePerGram`,
                        `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`, `notes`,
                        `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`,
                        `meltingFee`, `burnedExpense`, `assayNumber`, `isActive`,
                        `serialBarcodes`, `soldSerialBarcodes`
                    )
                    SELECT
                        `id`, `parentId`, `barcode`, `title`, `goldType`, `weight`, `carat`,
                        `stoneWeight`, `netWeight`, `wagePercent`, `wageAmount`, `purchasePricePerGram`,
                        `status`, `createdAt`, `soldTimestamp`, `soldInvoiceNumber`, `notes`,
                        `imageUri`, `profitPercent`, `quantity`, `accessories`, `location`,
                        `meltingFee`, `burnedExpense`, `assayNumber`, `isActive`,
                        `serialBarcodes`, `soldSerialBarcodes`
                    FROM `inventory`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `inventory`")
                db.execSQL("ALTER TABLE `inventory_v35` RENAME TO `inventory`")
                // بازنشانی ایمن sqlite_sequence برای inventory پس از بازسازی جدول
                var hasSeqAfterRename = hasSqliteSequence
                if (!hasSeqAfterRename) {
                    db.query("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'sqlite_sequence' LIMIT 1").use { c ->
                        hasSeqAfterRename = c.moveToFirst()
                    }
                }
                if (hasSeqAfterRename) {
                    var currentMaxId = 0L
                    db.query("SELECT COALESCE(MAX(id), 0) FROM `inventory`").use { c ->
                        if (c.moveToFirst() && !c.isNull(0)) {
                            currentMaxId = c.getLong(0)
                        }
                    }
                    val preservedSeq = maxOf(previousInventorySeq, currentMaxId)
                    db.execSQL("DELETE FROM sqlite_sequence WHERE name IN ('inventory', 'inventory_v35')")
                    if (preservedSeq > 0L) {
                        db.execSQL(
                            "INSERT INTO sqlite_sequence(name, seq) VALUES('inventory', ?)",
                            arrayOf<Any>(preservedSeq)
                        )
                    }
                }
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_barcode` ON `inventory` (`barcode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_status_isActive` ON `inventory` (`status`, `isActive`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_location` ON `inventory` (`location`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_parentId` ON `inventory` (`parentId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_soldInvoiceNumber` ON `inventory` (`soldInvoiceNumber`)")

                // 2) ایندکس‌های اثبات‌شده و غیرتکراری روی sales_invoices (PERF-02)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_timestamp` ON `sales_invoices` (`timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_invoiceNumber` ON `sales_invoices` (`invoiceNumber`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_customerPhone_timestamp` ON `sales_invoices` (`customerPhone`, `timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_customerId_timestamp` ON `sales_invoices` (`customerId`, `timestamp`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_isSettled_isVoided_dueTimestamp_timestamp` ON `sales_invoices` (`isSettled` ASC, `isVoided` ASC, `dueTimestamp` ASC, `timestamp` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_appliedCreditId` ON `sales_invoices` (`appliedCreditId`)")

                // 3) ایندکس‌های سایر جداول (PERF-16)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customers_phone` ON `customers` (`phone`)")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cheques_dueTimestamp_id` ON `cheques` (`dueTimestamp` ASC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cheques_type_dueTimestamp_id` ON `cheques` (`type` ASC, `dueTimestamp` ASC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cheques_hasAlarm_status` ON `cheques` (`hasAlarm`, `status`)")

                db.execSQL("DROP INDEX IF EXISTS `index_customer_credits_status`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_status_createdAt_id` ON `customer_credits` (`status` ASC, `createdAt` DESC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_createdAt` ON `customer_credits` (`createdAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_customerPhone` ON `customer_credits` (`customerPhone`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_customerId` ON `customer_credits` (`customerId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_sourceInvoiceId` ON `customer_credits` (`sourceInvoiceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_credits_consumedInvoiceId` ON `customer_credits` (`consumedInvoiceId`)")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_price_alerts_isEnabled_isTriggered` ON `price_alerts` (`isEnabled`, `isTriggered`)")

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_calculation_history_timestamp` ON `calculation_history` (`timestamp`)")
            }
        }

        /**
         * مهاجرت بدون اتلاف ۳۵ به ۳۶ (Inventory Part & Global Audit History):
         * ایجاد جدول append-only `inventory_part_events` بدون CASCADE و با ایندکس‌های بهینه
         * برای تاریخچه اختصاصی هر پارت، تاریخچه کل انبار، فیلتر تاریخ/نوع/بارکد و زیرساخت فروشندگان آینده.
         */
        val MIGRATION_35_36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `inventory_part_events` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `itemId` INTEGER NOT NULL,
                        `familyId` INTEGER NOT NULL,
                        `barcode` TEXT NOT NULL COLLATE NOCASE,
                        `itemTitle` TEXT NOT NULL,
                        `goldType` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `fromLocation` TEXT NOT NULL,
                        `toLocation` TEXT NOT NULL,
                        `fromStatus` TEXT NOT NULL,
                        `toStatus` TEXT NOT NULL,
                        `quantityBefore` INTEGER NOT NULL,
                        `quantityAfter` INTEGER NOT NULL,
                        `weightBefore` REAL NOT NULL,
                        `weightAfter` REAL NOT NULL,
                        `carat` INTEGER NOT NULL,
                        `assayNumber` TEXT NOT NULL,
                        `invoiceNumber` TEXT NOT NULL,
                        `relatedBatchId` INTEGER NOT NULL,
                        `affectedSerials` TEXT NOT NULL,
                        `changeSummary` TEXT NOT NULL,
                        `actorId` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_part_events_itemId_timestamp_id` ON `inventory_part_events` (`itemId` ASC, `timestamp` DESC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_part_events_familyId_timestamp_id` ON `inventory_part_events` (`familyId` ASC, `timestamp` DESC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_part_events_timestamp_id` ON `inventory_part_events` (`timestamp` DESC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_part_events_eventType_timestamp_id` ON `inventory_part_events` (`eventType` ASC, `timestamp` DESC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_part_events_actorId_timestamp_id` ON `inventory_part_events` (`actorId` ASC, `timestamp` DESC, `id` DESC)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_inventory_part_events_barcode` ON `inventory_part_events` (`barcode`)")
            }
        }

        /**
         * مهاجرت بدون اتلاف ۳۶ به ۳۷ (INV-03B Structured Cost Basis):
         * افزودن ستون‌های ساختاریافته بهای تمام‌شده به جدول `inventory` و سهم بهای تمام‌شده رویداد
         * به جدول `inventory_part_events`. هیچ مقدار جعلی صفر برای بهای نامشخص ساخته نمی‌شود
         * (پیش‌فرض `costBasisStatus = 'UNKNOWN'`).
         */
        val MIGRATION_36_37 = object : Migration(36, 37) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `purchaseWagePercent` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `purchaseWageAmount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `purchaseTaxPercent` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `accessoriesAmount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `initialQuantity` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `initialNetWeight` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `initialCostBasis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `remainingCostBasis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `inventory` ADD COLUMN `costBasisStatus` TEXT NOT NULL DEFAULT 'UNKNOWN'")

                db.execSQL("ALTER TABLE `inventory_part_events` ADD COLUMN `costBasisAllocated` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `inventory_part_events` ADD COLUMN `costBasisStatus` TEXT NOT NULL DEFAULT ''")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11,
            MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15,
            MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19,
            MIGRATION_19_20, MIGRATION_20_21, MIGRATION_19_21, MIGRATION_21_22,
            MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26,
            MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29, MIGRATION_29_30,
            MIGRATION_30_31, MIGRATION_31_32, MIGRATION_32_33, MIGRATION_33_34,
            MIGRATION_34_35, MIGRATION_35_36, MIGRATION_36_37
        )

        fun readOnDiskDatabaseVersion(context: Context): Int? {
            return when (val compat = checkVersionCompatibility(context)) {
                is DatabaseCompatibility.Compatible.ExistingValid -> compat.onDiskVersion
                is DatabaseCompatibility.DowngradeDetected -> compat.onDiskVersion
                is DatabaseCompatibility.Compatible.NotCreatedYet,
                is DatabaseCompatibility.UnreadableOrCorrupted -> null
            }
        }

        fun checkVersionCompatibility(context: Context): DatabaseCompatibility {
            val dbFile = context.getDatabasePath(DATABASE_NAME)
            if (!dbFile.exists()) {
                return DatabaseCompatibility.Compatible.NotCreatedYet
            }
            if (!dbFile.isFile) {
                return DatabaseCompatibility.UnreadableOrCorrupted(
                    reason = "مسیر دیتابیس فایل معتبر نیست."
                )
            }
            if (!dbFile.canRead()) {
                return DatabaseCompatibility.UnreadableOrCorrupted(
                    reason = "دسترسی خواندن فایل دیتابیس وجود ندارد."
                )
            }
            if (dbFile.length() < 100L) {
                return DatabaseCompatibility.UnreadableOrCorrupted(
                    reason = "فایل دیتابیس موجود ناقص یا آسیب‌دیده است (حجم: ${dbFile.length()} بایت)."
                )
            }
            val expectedMagic = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
            val headerOk = try {
                java.io.FileInputStream(dbFile).use { fis ->
                    val header = ByteArray(16)
                    val read = fis.read(header)
                    read == 16 && header.contentEquals(expectedMagic)
                }
            } catch (e: Exception) {
                return DatabaseCompatibility.UnreadableOrCorrupted(
                    reason = e.message ?: "خطا در خواندن سرآیند فایل دیتابیس",
                    causeClass = e::class.java.simpleName
                )
            }
            if (!headerOk) {
                return DatabaseCompatibility.UnreadableOrCorrupted(
                    reason = "سرآیند فایل دیتابیس معتبر نیست (فایل غیرSQLite یا آسیب‌دیده)."
                )
            }
            return try {
                // خواندن نسخه از طریق SQLiteDatabase تا وضعیت WAL به‌درستی لحاظ شود.
                // از DatabaseErrorHandler بدون عملیات استفاده می‌شود تا SQLite هرگز فایل خراب را حذف نکند.
                val noOpErrorHandler = android.database.DatabaseErrorHandler { /* حفظ فایل آسیب‌دیده برای بازیابی */ }
                val (onDiskVersion, quickCheckResult) = android.database.sqlite.SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    android.database.sqlite.SQLiteDatabase.OPEN_READONLY or
                        android.database.sqlite.SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                    noOpErrorHandler
                ).use { sqliteDb ->
                    val ver = sqliteDb.rawQuery("PRAGMA user_version", null).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getInt(0) else null
                    }
                    val qc = sqliteDb.rawQuery("PRAGMA quick_check(1)", null).use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                    Pair(ver, qc)
                }
                when {
                    onDiskVersion == null || onDiskVersion < 0 -> DatabaseCompatibility.UnreadableOrCorrupted(
                        reason = "خواندن PRAGMA user_version نتیجه‌ای برنگرداند."
                    )
                    !quickCheckResult.equals("ok", ignoreCase = true) -> DatabaseCompatibility.UnreadableOrCorrupted(
                        reason = "بررسی سلامت ساختار SQLite (quick_check) خطا گزارش داد: ${quickCheckResult ?: "نامشخص"}"
                    )
                    onDiskVersion > DATABASE_VERSION -> DatabaseCompatibility.DowngradeDetected(
                        onDiskVersion = onDiskVersion,
                        appVersion = DATABASE_VERSION
                    )
                    else -> DatabaseCompatibility.Compatible.ExistingValid(onDiskVersion)
                }
            } catch (e: Exception) {
                DatabaseCompatibility.UnreadableOrCorrupted(
                    reason = e.message ?: "خطا در باز کردن یا خواندن نسخه فایل دیتابیس",
                    causeClass = e::class.java.simpleName
                )
            }
        }

        @Volatile
        private var isVerifiedOpen: Boolean = false

        internal fun markInstanceVerifiedOpen(db: AppDatabase) {
            synchronized(this) {
                if (INSTANCE === db) {
                    isVerifiedOpen = true
                }
            }
        }

        internal fun invalidateFailedInstance(failed: AppDatabase?) {
            synchronized(this) {
                if (failed == null || INSTANCE === failed) {
                    INSTANCE = null
                    isVerifiedOpen = false
                }
            }
            if (failed != null) {
                try {
                    failed.close()
                } catch (_: Exception) {
                }
            }
        }

        /**
         * بازگرداندن نمونه دیتابیس تنها در صورت تأیید سازگاری و باز شدن واقعی و موفق Room
         * (مناسب سرویس‌های پس‌زمینه، گیرنده‌ها، ویجت‌ها و راه‌اندازی ایمن).
         * - در صورت تشخیص Downgrade یا خرابی فایل (چه در هدر/نسخه و چه هنگام باز شدن واقعی Room)،
         *   هرگز Singleton ناموفق کش نمی‌شود، فایل خراب حذف نمی‌گردد و مقدار null برگردانده می‌شود.
         */
        fun getInstanceIfCompatible(context: Context): AppDatabase? {
            val existing = INSTANCE
            if (existing != null && isVerifiedOpen && existing.isOpen) {
                return existing
            }
            val appContext = context.applicationContext
            return synchronized(this) {
                val cached = INSTANCE
                if (cached != null && isVerifiedOpen && cached.isOpen) {
                    return@synchronized cached
                }
                when (checkVersionCompatibility(appContext)) {
                    is DatabaseCompatibility.Compatible -> {
                        val candidate = if (cached != null) {
                            cached
                        } else {
                            Room.databaseBuilder(
                                appContext,
                                AppDatabase::class.java,
                                DATABASE_NAME
                            ).addMigrations(*ALL_MIGRATIONS)
                                .build()
                        }
                        try {
                            // باز کردن واقعی Room و اجرای Migrationها پیش از انتشار Singleton
                            candidate.openHelper.writableDatabase
                            INSTANCE = candidate
                            isVerifiedOpen = true
                            candidate
                        } catch (e: Exception) {
                            if (INSTANCE === candidate) {
                                INSTANCE = null
                            }
                            isVerifiedOpen = false
                            try {
                                candidate.close()
                            } catch (_: Exception) {
                            }
                            null
                        }
                    }
                    is DatabaseCompatibility.DowngradeDetected,
                    is DatabaseCompatibility.UnreadableOrCorrupted -> {
                        if (cached != null && !isVerifiedOpen) {
                            INSTANCE = null
                            try {
                                cached.close()
                            } catch (_: Exception) {
                            }
                        }
                        null
                    }
                }
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                ).addMigrations(*ALL_MIGRATIONS)
                    .build()
                    .also {
                        isVerifiedOpen = false
                        INSTANCE = it
                    }
            }
        }
    }
}
