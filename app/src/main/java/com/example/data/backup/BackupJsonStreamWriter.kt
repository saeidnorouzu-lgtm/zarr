package com.example.data.backup

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * موتور نگارش جریانی (Streaming) فایل `backup.json` با استفاده از `android.util.JsonWriter`.
 *
 * ویژگی‌ها:
 * - بدون ساخت درخت DOM (`JSONObject` / `JSONArray`)، بدون Pretty-Print سنگین و بدون نگه داشتن
 *   متن کامل JSON یا آرایه بایتی آن در RAM.
 * - بازنویسی مسیر تصاویر (Inventory / Invoices / Credits) در لحظه (On-the-fly) بدون کلون کردن لیست‌ها.
 * - محاسبه هم‌زمان SHA-256 و اندازه دقیق بایتی در حین نوشتن روی فایل موقت دیسک.
 * - اعمال هم‌زمان سقف حجم (`maxJsonBytes`)، سقف تعداد رکورد (`maxTotalRecords`)، بررسی فضای دیسک
 *   و پشتیبانی از لغو امن Coroutine (`ensureActive`).
 */
internal object BackupJsonStreamWriter {

    private const val BACKUP_TYPE = "ZARNEGAR_UNIFIED_BACKUP"
    const val CURRENT_BACKUP_VERSION = 4
    private const val WRITE_BUFFER_BYTES = 32 * 1024
    private const val CANCEL_CHECK_INTERVAL = 250

    interface StreamingBackupSource {
        val customersCount: Int
        val invoicesCount: Int
        val inventoryCount: Int
        val customerCreditsCount: Int
        val meltBatchesCount: Int
        val chequesCount: Int
        val priceAlertsCount: Int
        val inventoryPartEventsCount: Int get() = 0
        val storeSettings: DataBackupManager.StoreBackupSettings?

        suspend fun forEachCustomer(action: suspend (CustomerEntity) -> Unit)
        suspend fun forEachInvoice(action: suspend (SalesInvoiceEntity) -> Unit)
        suspend fun forEachInventory(action: suspend (GoldItemEntity) -> Unit)
        suspend fun forEachCustomerCredit(action: suspend (CustomerCreditEntity) -> Unit)
        suspend fun forEachMeltBatch(action: suspend (MeltBatchEntity) -> Unit)
        suspend fun forEachCheque(action: suspend (ChequeEntity) -> Unit)
        suspend fun forEachPriceAlert(action: suspend (PriceAlertEntity) -> Unit)
        suspend fun forEachInventoryPartEvent(action: suspend (InventoryPartEventEntity) -> Unit) {}
    }

    class ListBackupSource(
        private val customers: List<CustomerEntity>,
        private val invoices: List<SalesInvoiceEntity>,
        private val inventory: List<GoldItemEntity>,
        private val customerCredits: List<CustomerCreditEntity>,
        private val meltBatches: List<MeltBatchEntity>,
        private val cheques: List<ChequeEntity>,
        private val priceAlerts: List<PriceAlertEntity>,
        override val storeSettings: DataBackupManager.StoreBackupSettings?,
        private val inventoryPartEvents: List<InventoryPartEventEntity> = emptyList()
    ) : StreamingBackupSource {
        override val customersCount: Int get() = customers.size
        override val invoicesCount: Int get() = invoices.size
        override val inventoryCount: Int get() = inventory.size
        override val customerCreditsCount: Int get() = customerCredits.size
        override val meltBatchesCount: Int get() = meltBatches.size
        override val chequesCount: Int get() = cheques.size
        override val priceAlertsCount: Int get() = priceAlerts.size
        override val inventoryPartEventsCount: Int get() = inventoryPartEvents.size

        override suspend fun forEachCustomer(action: suspend (CustomerEntity) -> Unit) {
            for (c in customers) action(c)
        }

        override suspend fun forEachInvoice(action: suspend (SalesInvoiceEntity) -> Unit) {
            for (i in invoices) action(i)
        }

        override suspend fun forEachInventory(action: suspend (GoldItemEntity) -> Unit) {
            for (item in inventory) action(item)
        }

        override suspend fun forEachCustomerCredit(action: suspend (CustomerCreditEntity) -> Unit) {
            for (cr in customerCredits) action(cr)
        }

        override suspend fun forEachMeltBatch(action: suspend (MeltBatchEntity) -> Unit) {
            for (mb in meltBatches) action(mb)
        }

        override suspend fun forEachCheque(action: suspend (ChequeEntity) -> Unit) {
            for (ch in cheques) action(ch)
        }

        override suspend fun forEachPriceAlert(action: suspend (PriceAlertEntity) -> Unit) {
            for (al in priceAlerts) action(al)
        }

        override suspend fun forEachInventoryPartEvent(action: suspend (InventoryPartEventEntity) -> Unit) {
            for (ev in inventoryPartEvents) action(ev)
        }
    }

    /**
     * منبع جریانی مبتنی بر Room با Keyset Pagination (`WHERE id > :lastId ORDER BY id ASC LIMIT :pageSize`)
     * که باید درون یک تراکنش خواندنی سازگار (`db.withTransaction`) مصرف شود.
     */
    class PagedDatabaseBackupSource(
        private val db: AppDatabase,
        override val customersCount: Int,
        override val invoicesCount: Int,
        override val inventoryCount: Int,
        override val customerCreditsCount: Int,
        override val meltBatchesCount: Int,
        override val chequesCount: Int,
        override val priceAlertsCount: Int,
        override val storeSettings: DataBackupManager.StoreBackupSettings?,
        private val pageSize: Int = 500,
        override val inventoryPartEventsCount: Int = 0
    ) : StreamingBackupSource {
        override suspend fun forEachCustomer(action: suspend (CustomerEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.customerDao().getCustomersPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }

        override suspend fun forEachInvoice(action: suspend (SalesInvoiceEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.salesInvoiceDao().getInvoicesPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }

        override suspend fun forEachInventory(action: suspend (GoldItemEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.inventoryDao().getInventoryPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }

        override suspend fun forEachCustomerCredit(action: suspend (CustomerCreditEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.customerCreditDao().getCreditsPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }

        override suspend fun forEachMeltBatch(action: suspend (MeltBatchEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.meltBatchDao().getMeltBatchesPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }

        override suspend fun forEachCheque(action: suspend (ChequeEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.chequeDao().getChequesPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }

        override suspend fun forEachPriceAlert(action: suspend (PriceAlertEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.priceAlertDao().getAlertsPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }

        override suspend fun forEachInventoryPartEvent(action: suspend (InventoryPartEventEntity) -> Unit) {
            var lastId = 0L
            while (true) {
                val page = db.inventoryPartEventDao().getEventsPage(lastId, pageSize)
                if (page.isEmpty()) break
                for (row in page) action(row)
                lastId = page.last().id
                if (page.size < pageSize) break
            }
        }
    }

    data class StreamingWriteResult(
        val bytesWritten: Long,
        val sha256Hex: String,
        val totalRecords: Int,
        val version: Int,
        val createdAtShamsi: String,
        val timestamp: Long
    )

    private class BoundedCountingDigestOutputStream(
        private val delegate: OutputStream,
        private val maxBytes: Long,
        private val maxAllowedDiskBytes: Long
    ) : OutputStream() {
        private val md = MessageDigest.getInstance("SHA-256")
        var bytesWritten: Long = 0L
            private set

        private fun checkLimits(add: Int) {
            bytesWritten += add.toLong()
            if (maxBytes > 0L && bytesWritten > maxBytes) {
                throw IllegalStateException(
                    "حجم فایل داده‌های مالی (backup.json) از سقف مجاز بازیابی (${ZipBackupManager.formatBytesPersian(maxBytes)}) بیشتر است."
                )
            }
            if (maxAllowedDiskBytes > 0L && bytesWritten > maxAllowedDiskBytes) {
                throw IllegalStateException(
                    "فضای ذخیره‌سازی دستگاه حین نوشتن داده‌های پشتیبان کافی نیست."
                )
            }
        }

        override fun write(b: Int) {
            checkLimits(1)
            delegate.write(b)
            md.update(b.toByte())
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            checkLimits(len)
            delegate.write(b, off, len)
            md.update(b, off, len)
        }

        override fun flush() {
            delegate.flush()
        }

        override fun close() {
            delegate.close()
        }

        fun digestHex(): String {
            val bytes = md.digest()
            val chars = CharArray(bytes.size * 2)
            val hex = "0123456789abcdef"
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                chars[i * 2] = hex[v ushr 4]
                chars[i * 2 + 1] = hex[v and 0x0F]
            }
            return String(chars)
        }
    }

    suspend fun writeBackupJsonToFileStreaming(
        source: StreamingBackupSource,
        targetFile: File,
        maxJsonBytes: Long,
        maxTotalRecords: Int,
        availableDiskBytes: Long = Long.MAX_VALUE,
        imageRefMapper: ((String) -> String)? = null,
        onRecordsProgress: ((written: Int, total: Int) -> Unit)? = null
    ): StreamingWriteResult {
        val declaredTotalRecords = source.customersCount.toLong() +
            source.invoicesCount.toLong() +
            source.inventoryCount.toLong() +
            source.customerCreditsCount.toLong() +
            source.meltBatchesCount.toLong() +
            source.chequesCount.toLong() +
            source.priceAlertsCount.toLong() +
            source.inventoryPartEventsCount.toLong()

        if (maxTotalRecords > 0 && declaredTotalRecords > maxTotalRecords.toLong()) {
            throw IllegalStateException(
                "تعداد کل رکوردهای مالی (${PersianFormatters.toPersianDigits(declaredTotalRecords.toString())}) از سقف مجاز بازیابی (${PersianFormatters.toPersianDigits(maxTotalRecords.toString())}) بیشتر است."
            )
        }

        val maxAllowedDisk = if (availableDiskBytes == Long.MAX_VALUE) {
            Long.MAX_VALUE
        } else {
            (availableDiskBytes - ZipBackupManager.STORAGE_SAFETY_MARGIN_BYTES).coerceAtLeast(0L)
        }
        if (maxAllowedDisk == 0L && availableDiskBytes != Long.MAX_VALUE) {
            throw IllegalStateException("فضای ذخیره‌سازی دستگاه برای تهیه فایل پشتیبان کافی نیست.")
        }

        val now = System.currentTimeMillis()
        val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
        val shamsiDateStr = PersianFormatters.formatShamsiDate(jalali, "/")

        var digestHex = ""
        var bytesWritten = 0L
        var actualRecordsWritten = 0

        FileOutputStream(targetFile).use { fos ->
            BufferedOutputStream(fos, WRITE_BUFFER_BYTES).use { bos ->
                val counting = BoundedCountingDigestOutputStream(
                    delegate = bos,
                    maxBytes = maxJsonBytes,
                    maxAllowedDiskBytes = maxAllowedDisk
                )
                OutputStreamWriter(counting, StandardCharsets.UTF_8).use { osw ->
                    JsonWriter(osw).use { writer ->
                        writer.setIndent("")
                        actualRecordsWritten = writeBackupJsonBody(
                            writer = writer,
                            source = source,
                            now = now,
                            shamsiDateStr = shamsiDateStr,
                            maxTotalRecords = maxTotalRecords,
                            imageRefMapper = imageRefMapper,
                            onRecordsProgress = onRecordsProgress
                        )
                    }
                }
                bytesWritten = counting.bytesWritten
                digestHex = counting.digestHex()
            }
        }

        return StreamingWriteResult(
            bytesWritten = bytesWritten,
            sha256Hex = digestHex,
            totalRecords = actualRecordsWritten,
            version = CURRENT_BACKUP_VERSION,
            createdAtShamsi = shamsiDateStr,
            timestamp = now
        )
    }

    /**
     * بازنویسی جریانی ارجاعات تصویر (`imageUri`, `itemsJson`, `returnedItemsJson`) روی فایل موقت `backup.json`
     * بدون بارگذاری کل فایل در RAM و بدون نیاز به نگه داشتن قفل دیتابیس.
     */
    suspend fun rewriteImageRefsStreaming(
        sourceFile: File,
        targetFile: File,
        maxJsonBytes: Long,
        availableDiskBytes: Long = Long.MAX_VALUE,
        imageRefMapper: (String) -> String
    ): Pair<Long, String> {
        val maxAllowedDisk = if (availableDiskBytes == Long.MAX_VALUE) {
            Long.MAX_VALUE
        } else {
            (availableDiskBytes - ZipBackupManager.STORAGE_SAFETY_MARGIN_BYTES).coerceAtLeast(0L)
        }
        if (maxAllowedDisk == 0L && availableDiskBytes != Long.MAX_VALUE) {
            throw IllegalStateException("فضای ذخیره‌سازی دستگاه برای تهیه فایل پشتیبان کافی نیست.")
        }

        var bytesWritten = 0L
        var digestHex = ""
        var opsCounter = 0

        suspend fun tickCancel() {
            opsCounter++
            if (opsCounter % CANCEL_CHECK_INTERVAL == 0) {
                currentCoroutineContext().ensureActive()
            }
        }

        fun copyPrimitiveOrNested(reader: JsonReader, writer: JsonWriter) {
            when (reader.peek()) {
                JsonToken.BEGIN_OBJECT -> {
                    reader.beginObject()
                    writer.beginObject()
                    while (reader.hasNext()) {
                        writer.name(reader.nextName())
                        copyPrimitiveOrNested(reader, writer)
                    }
                    reader.endObject()
                    writer.endObject()
                }
                JsonToken.BEGIN_ARRAY -> {
                    reader.beginArray()
                    writer.beginArray()
                    while (reader.hasNext()) {
                        copyPrimitiveOrNested(reader, writer)
                    }
                    reader.endArray()
                    writer.endArray()
                }
                JsonToken.STRING -> writer.value(reader.nextString())
                JsonToken.NUMBER -> {
                    val raw = reader.nextString()
                    if (raw.indexOf('.') < 0 && raw.indexOf('e') < 0 && raw.indexOf('E') < 0) {
                        val longVal = raw.toLongOrNull()
                        if (longVal != null) writer.value(longVal) else writer.value(BigDecimal(raw))
                    } else {
                        writer.value(BigDecimal(raw))
                    }
                }
                JsonToken.BOOLEAN -> writer.value(reader.nextBoolean())
                JsonToken.NULL -> {
                    reader.nextNull()
                    writer.nullValue()
                }
                else -> reader.skipValue()
            }
        }

        FileInputStream(sourceFile).use { fis ->
            BufferedInputStream(fis, WRITE_BUFFER_BYTES).use { bis ->
                InputStreamReader(bis, StandardCharsets.UTF_8).use { isr ->
                    JsonReader(isr).use { reader ->
                        reader.isLenient = false
                        FileOutputStream(targetFile).use { fos ->
                            BufferedOutputStream(fos, WRITE_BUFFER_BYTES).use { bos ->
                                val counting = BoundedCountingDigestOutputStream(
                                    delegate = bos,
                                    maxBytes = maxJsonBytes,
                                    maxAllowedDiskBytes = maxAllowedDisk
                                )
                                OutputStreamWriter(counting, StandardCharsets.UTF_8).use { osw ->
                                    JsonWriter(osw).use { writer ->
                                        writer.setIndent("")
                                        reader.beginObject()
                                        writer.beginObject()
                                        while (reader.hasNext()) {
                                            val section = reader.nextName()
                                            writer.name(section)
                                            when (section) {
                                                "inventory", "invoices", "customerCredits" -> {
                                                    if (reader.peek() == JsonToken.NULL) {
                                                        reader.nextNull()
                                                        writer.nullValue()
                                                    } else {
                                                        reader.beginArray()
                                                        writer.beginArray()
                                                        while (reader.hasNext()) {
                                                            tickCancel()
                                                            reader.beginObject()
                                                            writer.beginObject()
                                                            while (reader.hasNext()) {
                                                                val field = reader.nextName()
                                                                writer.name(field)
                                                                if (section == "inventory" && field == "imageUri" && reader.peek() == JsonToken.STRING) {
                                                                    val raw = reader.nextString()
                                                                    writer.value(if (raw.isBlank()) raw else imageRefMapper(raw))
                                                                } else if ((section == "invoices" || section == "customerCredits") &&
                                                                    (field == "itemsJson" || field == "returnedItemsJson") &&
                                                                    reader.peek() == JsonToken.STRING
                                                                ) {
                                                                    val raw = reader.nextString()
                                                                    writer.value(ProductImageStorage.rewriteGoldItemsJsonImageRefs(raw, imageRefMapper))
                                                                } else {
                                                                    copyPrimitiveOrNested(reader, writer)
                                                                }
                                                            }
                                                            reader.endObject()
                                                            writer.endObject()
                                                        }
                                                        reader.endArray()
                                                        writer.endArray()
                                                    }
                                                }
                                                else -> copyPrimitiveOrNested(reader, writer)
                                            }
                                        }
                                        reader.endObject()
                                        writer.endObject()
                                    }
                                }
                                bytesWritten = counting.bytesWritten
                                digestHex = counting.digestHex()
                            }
                        }
                    }
                }
            }
        }
        return bytesWritten to digestHex
    }

    /**
     * نگارش مستقیم روی یک [JsonWriter] (برای اشتراک کد میان خروجی فایل Streaming و متد سازگار `createBackupJson`).
     */
    internal suspend fun writeBackupJsonBody(
        writer: JsonWriter,
        source: StreamingBackupSource,
        now: Long,
        shamsiDateStr: String,
        maxTotalRecords: Int = Int.MAX_VALUE,
        imageRefMapper: ((String) -> String)? = null,
        onRecordsProgress: ((written: Int, total: Int) -> Unit)? = null
    ): Int {
        val totalExpected = (
            source.customersCount +
                source.invoicesCount +
                source.inventoryCount +
                source.customerCreditsCount +
                source.meltBatchesCount +
                source.chequesCount +
                source.priceAlertsCount +
                source.inventoryPartEventsCount
            ).coerceAtLeast(1)

        var recordsWritten = 0
        suspend fun tickRecord() {
            recordsWritten++
            if (maxTotalRecords > 0 && recordsWritten > maxTotalRecords) {
                throw IllegalStateException(
                    "تعداد کل رکوردهای مالی از سقف مجاز بازیابی (${PersianFormatters.toPersianDigits(maxTotalRecords.toString())}) فراتر رفت."
                )
            }
            if (recordsWritten % CANCEL_CHECK_INTERVAL == 0) {
                currentCoroutineContext().ensureActive()
                onRecordsProgress?.invoke(recordsWritten, totalExpected)
            }
        }

        fun safeDouble(v: Double): Double = if (v.isFinite()) v else 0.0

        writer.beginObject()
        writer.name("app").value("Zarnegar")
        writer.name("appNameFa").value("سامانه زرنگر")
        writer.name("backupType").value(BACKUP_TYPE)
        writer.name("version").value(CURRENT_BACKUP_VERSION)
        writer.name("timestamp").value(now)
        writer.name("createdAtShamsi").value(shamsiDateStr)
        writer.name("customersCount").value(source.customersCount)
        writer.name("invoicesCount").value(source.invoicesCount)
        writer.name("inventoryCount").value(source.inventoryCount)
        writer.name("customerCreditsCount").value(source.customerCreditsCount)
        writer.name("meltBatchesCount").value(source.meltBatchesCount)
        writer.name("chequesCount").value(source.chequesCount)
        writer.name("priceAlertsCount").value(source.priceAlertsCount)
        writer.name("inventoryPartEventsCount").value(source.inventoryPartEventsCount)

        // ۱. مشتریان
        writer.name("customers").beginArray()
        source.forEachCustomer { c ->
            tickRecord()
            writer.beginObject()
            writer.name("id").value(c.id)
            writer.name("name").value(c.name)
            writer.name("phone").value(c.phone)
            writer.name("createdAt").value(c.createdAt)
            writer.name("totalPurchasesCount").value(c.totalPurchasesCount)
            writer.name("totalPurchasesAmount").value(c.totalPurchasesAmount)
            writer.name("bankAccountsJson").value(c.bankAccountsJson)
            writer.endObject()
        }
        writer.endArray()

        // ۲. فاکتورها (بازنویسی جریانی مسیر تصاویر در itemsJson و returnedItemsJson بدون کلون کردن لیست)
        writer.name("invoices").beginArray()
        source.forEachInvoice { inv ->
            tickRecord()
            val mappedItemsJson = if (imageRefMapper != null) {
                ProductImageStorage.rewriteGoldItemsJsonImageRefs(inv.itemsJson, imageRefMapper)
            } else inv.itemsJson
            val mappedReturnedJson = if (imageRefMapper != null) {
                ProductImageStorage.rewriteGoldItemsJsonImageRefs(inv.returnedItemsJson, imageRefMapper)
            } else inv.returnedItemsJson

            writer.beginObject()
            writer.name("id").value(inv.id)
            writer.name("invoiceNumber").value(inv.invoiceNumber)
            writer.name("dateShamsi").value(inv.dateShamsi)
            writer.name("timestamp").value(inv.timestamp)
            writer.name("customerId").value(inv.customerId)
            writer.name("customerName").value(inv.customerName)
            writer.name("customerPhone").value(inv.customerPhone)
            writer.name("itemTitle").value(inv.itemTitle)
            writer.name("goldType").value(inv.goldType)
            writer.name("carat").value(inv.carat)
            writer.name("grossWeight").value(safeDouble(inv.grossWeight))
            writer.name("stoneDeductionWeight").value(safeDouble(inv.stoneDeductionWeight))
            writer.name("netGoldWeight").value(safeDouble(inv.netGoldWeight))
            writer.name("pricePerGram").value(inv.pricePerGram)
            writer.name("mesghalPrice").value(inv.mesghalPrice)
            writer.name("wagePercent").value(safeDouble(inv.wagePercent))
            writer.name("wageAmount").value(inv.wageAmount)
            writer.name("profitPercent").value(safeDouble(inv.profitPercent))
            writer.name("profitAmount").value(inv.profitAmount)
            writer.name("taxPercent").value(safeDouble(inv.taxPercent))
            writer.name("taxAmount").value(inv.taxAmount)
            writer.name("accessoriesPrice").value(inv.accessoriesPrice)
            writer.name("discountAmount").value(inv.discountAmount)
            writer.name("finalPrice").value(inv.finalPrice)
            writer.name("notes").value(inv.notes)
            writer.name("paymentMethod").value(inv.paymentMethod)
            writer.name("installmentPrepaymentMethod").value(inv.installmentPrepaymentMethod)
            writer.name("paidAmount").value(inv.paidAmount)
            writer.name("remainingAmount").value(inv.remainingAmount)
            writer.name("isSettled").value(inv.isSettled)
            writer.name("dueDateShamsi").value(inv.dueDateShamsi)
            writer.name("dueTimestamp").value(inv.dueTimestamp)
            writer.name("hasDueReminder").value(inv.hasDueReminder)
            writer.name("bankAccountInfo").value(inv.bankAccountInfo)
            writer.name("itemsJson").value(mappedItemsJson)
            writer.name("installmentsJson").value(inv.installmentsJson)
            writer.name("invoiceType").value(inv.invoiceType)
            writer.name("isVoided").value(inv.isVoided)
            writer.name("voidReason").value(inv.voidReason)
            writer.name("voidTimestamp").value(inv.voidTimestamp)
            writer.name("returnedItemsJson").value(mappedReturnedJson)
            writer.name("refundReceiptJson").value(inv.refundReceiptJson)
            writer.name("appliedCreditId").value(inv.appliedCreditId)
            writer.name("appliedCreditAmount").value(inv.appliedCreditAmount)
            writer.name("appliedCreditDetailsJson").value(inv.appliedCreditDetailsJson)
            writer.name("creditRefundToCustomerAmount").value(inv.creditRefundToCustomerAmount)
            writer.name("creditRefundToCustomerMethod").value(inv.creditRefundToCustomerMethod)
            writer.name("creditRefundToCustomerInfo").value(inv.creditRefundToCustomerInfo)
            writer.name("replacedByInvoiceNumber").value(inv.replacedByInvoiceNumber)
            writer.name("replacesInvoiceNumber").value(inv.replacesInvoiceNumber)
            writer.endObject()
        }
        writer.endArray()

        // ۳. موجودی انبار طلا
        writer.name("inventory").beginArray()
        source.forEachInventory { item ->
            tickRecord()
            val mappedImageUri = if (imageRefMapper != null && item.imageUri.isNotBlank()) {
                imageRefMapper(item.imageUri)
            } else item.imageUri

            writer.beginObject()
            writer.name("id").value(item.id)
            writer.name("parentId").value(item.parentId)
            writer.name("barcode").value(item.barcode)
            writer.name("title").value(item.title)
            writer.name("goldType").value(item.goldType)
            writer.name("weight").value(safeDouble(item.weight))
            writer.name("carat").value(item.carat)
            writer.name("stoneWeight").value(safeDouble(item.stoneWeight))
            writer.name("netWeight").value(safeDouble(item.netWeight))
            writer.name("wagePercent").value(safeDouble(item.wagePercent))
            writer.name("wageAmount").value(item.wageAmount)
            writer.name("purchasePricePerGram").value(item.purchasePricePerGram)
            writer.name("status").value(item.status)
            writer.name("createdAt").value(item.createdAt)
            writer.name("soldTimestamp").value(item.soldTimestamp)
            writer.name("soldInvoiceNumber").value(item.soldInvoiceNumber)
            writer.name("notes").value(item.notes)
            writer.name("imageUri").value(mappedImageUri)
            writer.name("profitPercent").value(safeDouble(item.profitPercent))
            writer.name("quantity").value(item.quantity)
            writer.name("accessories").value(item.accessories)
            writer.name("location").value(item.location)
            writer.name("meltingFee").value(item.meltingFee)
            writer.name("burnedExpense").value(item.burnedExpense)
            writer.name("assayNumber").value(item.assayNumber)
            writer.name("isActive").value(item.isActive)
            writer.name("serialBarcodes").value(item.serialBarcodes)
            writer.name("soldSerialBarcodes").value(item.soldSerialBarcodes)
            writer.name("purchaseWagePercent").value(safeDouble(item.purchaseWagePercent))
            writer.name("purchaseWageAmount").value(item.purchaseWageAmount)
            writer.name("purchaseTaxPercent").value(safeDouble(item.purchaseTaxPercent))
            writer.name("accessoriesAmount").value(item.accessoriesAmount)
            writer.name("initialQuantity").value(item.initialQuantity)
            writer.name("initialNetWeight").value(safeDouble(item.initialNetWeight))
            writer.name("initialCostBasis").value(item.initialCostBasis)
            writer.name("remainingCostBasis").value(item.remainingCostBasis)
            writer.name("costBasisStatus").value(item.costBasisStatus)
            writer.endObject()
        }
        writer.endArray()

        // ۴. اعتبارات خرید مشتریان
        writer.name("customerCredits").beginArray()
        source.forEachCustomerCredit { credit ->
            tickRecord()
            val mappedReturned = if (imageRefMapper != null) {
                ProductImageStorage.rewriteGoldItemsJsonImageRefs(credit.returnedItemsJson, imageRefMapper)
            } else credit.returnedItemsJson

            writer.beginObject()
            writer.name("id").value(credit.id)
            writer.name("customerId").value(credit.customerId)
            writer.name("customerName").value(credit.customerName)
            writer.name("customerPhone").value(credit.customerPhone)
            writer.name("sourceInvoiceId").value(credit.sourceInvoiceId)
            writer.name("sourceInvoiceNumber").value(credit.sourceInvoiceNumber)
            writer.name("sourceDateShamsi").value(credit.sourceDateShamsi)
            writer.name("sourceTimestamp").value(credit.sourceTimestamp)
            writer.name("returnedItemsJson").value(mappedReturned)
            writer.name("originalAmount").value(credit.originalAmount)
            writer.name("usedAmount").value(credit.usedAmount)
            writer.name("originalNetWeight").value(safeDouble(credit.originalNetWeight))
            writer.name("originalPricePerGram").value(credit.originalPricePerGram)
            writer.name("notes").value(credit.notes)
            writer.name("status").value(credit.status)
            writer.name("consumedInvoiceId").value(credit.consumedInvoiceId)
            writer.name("consumedInvoiceNumber").value(credit.consumedInvoiceNumber)
            writer.name("consumedTimestamp").value(credit.consumedTimestamp)
            writer.name("consumedDateShamsi").value(credit.consumedDateShamsi)
            writer.name("todayGoldPrice18kUsed").value(credit.todayGoldPrice18kUsed)
            writer.name("revaluedCreditAmount").value(credit.revaluedCreditAmount)
            writer.name("newInvoiceFinalPrice").value(credit.newInvoiceFinalPrice)
            writer.name("settlementDirection").value(credit.settlementDirection)
            writer.name("netDifferenceAmount").value(credit.netDifferenceAmount)
            writer.name("refundToCustomerMethod").value(credit.refundToCustomerMethod)
            writer.name("refundToCustomerInfo").value(credit.refundToCustomerInfo)
            writer.name("creditKind").value(credit.creditKind)
            writer.name("originType").value(credit.originType)
            writer.name("manualPaymentMethod").value(credit.manualPaymentMethod)
            writer.name("createdAt").value(credit.createdAt)
            writer.endObject()
        }
        writer.endArray()

        // ۵. اسناد بوته‌های ذوب و ترازنامه ذوب
        writer.name("meltBatches").beginArray()
        source.forEachMeltBatch { mb ->
            tickRecord()
            writer.beginObject()
            writer.name("id").value(mb.id)
            writer.name("abshodehFamilyId").value(mb.abshodehFamilyId)
            writer.name("abshodehBarcode").value(mb.abshodehBarcode)
            writer.name("title").value(mb.title)
            writer.name("status").value(mb.status)
            writer.name("sourceItemIdsCsv").value(mb.sourceItemIdsCsv)
            writer.name("sourceBarcodesSummary").value(mb.sourceBarcodesSummary)
            writer.name("sourceItemCount").value(mb.sourceItemCount)
            writer.name("inputGrossWeight").value(safeDouble(mb.inputGrossWeight))
            writer.name("inputStoneWeight").value(safeDouble(mb.inputStoneWeight))
            writer.name("inputNetWeight").value(safeDouble(mb.inputNetWeight))
            writer.name("inputWeight750Eq").value(safeDouble(mb.inputWeight750Eq))
            writer.name("weightedAvgPurchasePricePerGram").value(mb.weightedAvgPurchasePricePerGram)
            writer.name("totalRawPurchaseValue").value(mb.totalRawPurchaseValue)
            writer.name("lostPurchaseWageTotal").value(mb.lostPurchaseWageTotal)
            writer.name("lostAccessoriesTotal").value(mb.lostAccessoriesTotal)
            writer.name("lostStoneValueTotal").value(mb.lostStoneValueTotal)
            writer.name("meltingFeeTotal").value(mb.meltingFeeTotal)
            writer.name("totalCostBasis").value(mb.totalCostBasis)
            writer.name("outputNetWeight").value(safeDouble(mb.outputNetWeight))
            writer.name("outputCarat").value(mb.outputCarat)
            writer.name("outputWeight750Eq").value(safeDouble(mb.outputWeight750Eq))
            writer.name("weightDiff750Eq").value(safeDouble(mb.weightDiff750Eq))
            writer.name("ingotCount").value(mb.ingotCount)
            writer.name("ingotWeightsSummary").value(mb.ingotWeightsSummary)
            writer.name("assayNumber").value(mb.assayNumber)
            writer.name("marketGoldPrice18kUsed").value(mb.marketGoldPrice18kUsed)
            writer.name("outputMarketValueTotal").value(mb.outputMarketValueTotal)
            writer.name("weightChangeValueToman").value(mb.weightChangeValueToman)
            writer.name("totalValueDropToman").value(mb.totalValueDropToman)
            writer.name("netMeltProfitOrLoss").value(mb.netMeltProfitOrLoss)
            writer.name("sentAt").value(mb.sentAt)
            writer.name("completedAt").value(mb.completedAt)
            writer.name("notes").value(mb.notes)
            writer.endObject()
        }
        writer.endArray()

        // ۶. چک‌های دریافتی و پرداختی
        writer.name("cheques").beginArray()
        source.forEachCheque { ch ->
            tickRecord()
            writer.beginObject()
            writer.name("id").value(ch.id)
            writer.name("type").value(ch.type)
            writer.name("chequeNumber").value(ch.chequeNumber)
            writer.name("bankName").value(ch.bankName)
            writer.name("accountHolder").value(ch.accountHolder)
            writer.name("amount").value(ch.amount)
            writer.name("issueDateShamsi").value(ch.issueDateShamsi)
            writer.name("dueDateShamsi").value(ch.dueDateShamsi)
            writer.name("dueTimestamp").value(ch.dueTimestamp)
            writer.name("status").value(ch.status)
            writer.name("hasAlarm").value(ch.hasAlarm)
            writer.name("alarmDaysBefore").value(ch.alarmDaysBefore)
            writer.name("description").value(ch.description)
            writer.name("registeredDateShamsi").value(ch.registeredDateShamsi)
            writer.name("createdAt").value(ch.createdAt)
            writer.endObject()
        }
        writer.endArray()

        // ۷. هشدارهای قیمت
        writer.name("priceAlerts").beginArray()
        source.forEachPriceAlert { al ->
            tickRecord()
            writer.beginObject()
            writer.name("id").value(al.id)
            writer.name("symbolKey").value(al.symbolKey)
            writer.name("symbolTitle").value(al.symbolTitle)
            writer.name("targetPrice").value(safeDouble(al.targetPrice))
            writer.name("conditionType").value(al.conditionType)
            writer.name("validityDurationHours").value(al.validityDurationHours)
            writer.name("createdAt").value(al.createdAt)
            writer.name("expiresAt").value(al.expiresAt)
            writer.name("isEnabled").value(al.isEnabled)
            writer.name("isTriggered").value(al.isTriggered)
            writer.name("triggeredAt").value(al.triggeredAt ?: -1L)
            writer.name("lastTriggeredPrice").value(safeDouble(al.lastTriggeredPrice ?: -1.0))
            writer.name("note").value(al.note)
            writer.endObject()
        }
        writer.endArray()

        // ۷-ب. تاریخچه کامل رویدادهای پارت‌های انبار (Append-only Audit Log)
        writer.name("inventoryPartEvents").beginArray()
        source.forEachInventoryPartEvent { ev ->
            tickRecord()
            writer.beginObject()
            writer.name("id").value(ev.id)
            writer.name("itemId").value(ev.itemId)
            writer.name("familyId").value(ev.familyId)
            writer.name("barcode").value(ev.barcode)
            writer.name("itemTitle").value(ev.itemTitle)
            writer.name("goldType").value(ev.goldType)
            writer.name("eventType").value(ev.eventType)
            writer.name("timestamp").value(ev.timestamp)
            writer.name("fromLocation").value(ev.fromLocation)
            writer.name("toLocation").value(ev.toLocation)
            writer.name("fromStatus").value(ev.fromStatus)
            writer.name("toStatus").value(ev.toStatus)
            writer.name("quantityBefore").value(ev.quantityBefore)
            writer.name("quantityAfter").value(ev.quantityAfter)
            writer.name("weightBefore").value(safeDouble(ev.weightBefore))
            writer.name("weightAfter").value(safeDouble(ev.weightAfter))
            writer.name("carat").value(ev.carat)
            writer.name("assayNumber").value(ev.assayNumber)
            writer.name("invoiceNumber").value(ev.invoiceNumber)
            writer.name("relatedBatchId").value(ev.relatedBatchId)
            writer.name("affectedSerials").value(ev.affectedSerials)
            writer.name("changeSummary").value(ev.changeSummary)
            writer.name("actorId").value(ev.actorId)
            writer.name("actorName").value(ev.actorName)
            writer.name("costBasisAllocated").value(ev.costBasisAllocated)
            writer.name("costBasisStatus").value(ev.costBasisStatus)
            writer.endObject()
        }
        writer.endArray()

        // ۸. تنظیمات فروشگاه و چاپ لیبل
        source.storeSettings?.let { s ->
            writer.name("storeSettings").beginObject()
            writer.name("storeName").value(s.storeName)
            writer.name("storePhone").value(s.storePhone)
            writer.name("storeAddress").value(s.storeAddress)
            writer.name("isSellerProfileEnabled").value(s.isSellerProfileEnabled)
            writer.name("isSellerMode").value(s.isSellerMode)
            writer.name("logoBase64").value(s.logoBase64)

            writer.name("bankAccounts").beginArray()
            for (acc in s.bankAccounts) {
                writer.beginObject()
                writer.name("id").value(acc.id)
                writer.name("bankName").value(acc.bankName)
                writer.name("accountOwner").value(acc.accountOwner)
                writer.name("accountNumber").value(acc.accountNumber)
                writer.name("cardNumber").value(acc.cardNumber)
                writer.name("shabaNumber").value(acc.shabaNumber)
                writer.name("isDefault").value(acc.isDefault)
                writer.name("entryType").value(acc.entryType)
                writer.endObject()
            }
            writer.endArray()

            writer.name("posDevices").beginArray()
            for (dev in s.posDevices) {
                writer.beginObject()
                writer.name("id").value(dev.id)
                writer.name("name").value(dev.name)
                writer.name("terminalNumber").value(dev.terminalNumber)
                writer.name("isDefault").value(dev.isDefault)
                writer.endObject()
            }
            writer.endArray()

            writer.name("discountPresets").beginArray()
            for (d in s.discountPresets) {
                writer.value(safeDouble(d))
            }
            writer.endArray()

            s.labelPrintConfig?.let { lp ->
                writer.name("labelPrintConfig").beginObject()
                writer.name("labelTypeId").value(lp.labelType.id)
                writer.name("defaultCopies").value(lp.defaultCopies)
                writer.name("defaultRotation").value(safeDouble(lp.defaultRotation.toDouble()))
                writer.name("showStoreName").value(lp.showStoreName)
                writer.name("customStoreName").value(lp.customStoreName)
                writer.name("showWage").value(lp.showWage)
                writer.name("showBrandWatermark").value(lp.showBrandWatermark)
                writer.name("verticalAlignmentId").value(lp.verticalAlignment.id)
                writer.name("verticalOffsetMm").value(safeDouble(lp.verticalOffsetMm.toDouble()))
                writer.name("showOuterBorders").value(lp.showOuterBorders)
                writer.name("horizontalOffsetMm").value(safeDouble(lp.horizontalOffsetMm.toDouble()))
                writer.name("butterflyMiddleGapMm").value(lp.butterflyMiddleGapMm)
                writer.endObject()
            }

            writer.name("inventoryCategories").beginArray()
            for (cat in s.inventoryCategories) {
                writer.value(cat)
            }
            writer.endArray()

            writer.endObject()
        }

        writer.endObject()
        onRecordsProgress?.invoke(recordsWritten, totalExpected)
        return recordsWritten
    }
}
