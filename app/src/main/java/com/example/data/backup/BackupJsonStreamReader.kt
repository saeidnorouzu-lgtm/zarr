package com.example.data.backup

import android.util.JsonReader
import android.util.JsonToken
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.preferences.LabelPrintConfig
import com.example.data.preferences.LabelType
import com.example.data.preferences.LabelVerticalAlignment
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.data.util.MoneyMath
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.io.StringReader
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID

/**
 * موتور خوانش و اعتبارسنجی جریانی (Streaming) فایل `backup.json` با استفاده از `android.util.JsonReader`.
 *
 * ویژگی‌ها:
 * - بدون خواندن کل فایل به `ByteArray`/`String` و بدون ساخت درخت DOM (`JSONObject`/`JSONArray`).
 * - خواندن و اعتبارسنجی رکوردبه‌رکورد با حفظ کامل دقت `Long`/`BigDecimal` و تمام قوانین حسابداری.
 * - بررسی یکپارچگی ارجاعی (Referential Integrity) با استفاده از [BackupRecordValidator.PrimitiveLongSet]
 *   (بیشتر ارجاعات در Pass اول و ارجاعات پیشرو یا غیرمرتب در پایان یا Pass 2 جریانی بررسی می‌شوند).
 * - خوانش دسته‌ای (Batched Streaming) برای درج مستقیم داخل تراکنش اتمی Room در مرحله Restore.
 */
internal object BackupJsonStreamReader {

    private const val BACKUP_TYPE = "ZARNEGAR_UNIFIED_BACKUP"
    private const val READ_BUFFER_BYTES = 32 * 1024
    private const val CANCEL_CHECK_INTERVAL = 250
    private const val MAX_INLINE_PENDING_REFS = 15_000

    private class CountingDigestInputStream(
        delegate: InputStream
    ) : FilterInputStream(delegate) {
        private val digest = MessageDigest.getInstance("SHA-256")
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = super.read()
            if (b >= 0) {
                digest.update(b.toByte())
                bytesRead++
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                digest.update(b, off, n)
                bytesRead += n
            }
            return n
        }

        fun digestHex(): String =
            digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * بررسی و اعتبارسنجی کامل یک فایل `backup.json` به‌صورت کاملاً جریانی (بدون نگه داشتن رکوردها در RAM).
     */
    suspend fun inspectAndValidateFile(
        jsonFile: File,
        strictReferentialIntegrity: Boolean = true,
        validateImageRefsSafe: Boolean = true,
        maxTotalRecords: Int = ZipBackupManager.effectiveMaxTotalRecords(),
        onProgress: ((recordsValidated: Int) -> Unit)? = null
    ): DataBackupManager.BackupSummary {
        var hasZarnegarApp = false
        var hasValidType = false
        var version = 1
        var createdAtShamsi = "نامشخص"
        var timestamp = System.currentTimeMillis()
        var storeSettings: DataBackupManager.StoreBackupSettings? = null

        var customersCount = 0
        var invoicesCount = 0
        var inventoryCount = 0
        var creditsCount = 0
        var meltBatchesCount = 0
        var chequesCount = 0
        var priceAlertsCount = 0
        var inventoryPartEventsCount = 0
        var totalRecords = 0

        val referencedImageRefs = LinkedHashSet<String>()
        val customerIds = BackupRecordValidator.PrimitiveLongSet(256)
        val creditIds = BackupRecordValidator.PrimitiveLongSet(256)
        val invoiceIds = BackupRecordValidator.PrimitiveLongSet(1024)
        val invoiceNumbers = HashSet<String>(1024)

        var customersSectionDone = false
        var invoicesSectionDone = false
        var creditsSectionDone = false
        var needsPass2RefCheck = false

        val pendingInvoiceRefs = ArrayList<BackupRecordValidator.PendingInvoiceRefs>()
        val pendingCreditRefs = ArrayList<BackupRecordValidator.PendingCreditRefs>()

        suspend fun bumpRecordCount() {
            totalRecords++
            if (maxTotalRecords > 0 && totalRecords > maxTotalRecords) {
                throw SecurityException(
                    "تعداد کل رکوردهای فایل پشتیبان از سقف مجاز (${PersianFormatters.toPersianDigits(maxTotalRecords.toString())}) فراتر رفت."
                )
            }
            if (totalRecords % CANCEL_CHECK_INTERVAL == 0) {
                currentCoroutineContext().ensureActive()
                onProgress?.invoke(totalRecords)
            }
        }

        openFileJsonReader(jsonFile) { reader ->
            expectBeginObject(reader)
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "app" -> {
                        val appStr = nextStringOrDefault(reader, "")
                        if (appStr.equals("Zarnegar", ignoreCase = true)) hasZarnegarApp = true
                    }
                    "backupType" -> {
                        if (nextStringOrDefault(reader, "") == BACKUP_TYPE) hasValidType = true
                    }
                    "version" -> version = nextIntOrDefault(reader, 1)
                    "createdAtShamsi" -> createdAtShamsi = nextStringOrDefault(reader, "نامشخص")
                    "timestamp" -> timestamp = nextLongOrDefault(reader, System.currentTimeMillis())

                    "customers" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                customersCount++
                                val c = readCustomer(reader)
                                BackupRecordValidator.validateCustomer(c, customersCount)
                                if (strictReferentialIntegrity && c.id > 0L) {
                                    customerIds.add(c.id)
                                }
                            }
                        }
                        customersSectionDone = true
                    }

                    "invoices" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                invoicesCount++
                                val inv = readInvoice(reader, normalizeImageRefs = false)
                                val pending = BackupRecordValidator.validateInvoice(
                                    inv = inv,
                                    index1Based = invoicesCount,
                                    validateImageRefsSafe = validateImageRefsSafe,
                                    referencedImagesSink = referencedImageRefs
                                )
                                if (strictReferentialIntegrity) {
                                    if (inv.id > 0L) invoiceIds.add(inv.id)
                                    val trimmedNum = inv.invoiceNumber.trim()
                                    if (trimmedNum.isNotBlank()) invoiceNumbers.add(trimmedNum)
                                    if (pending != null) {
                                        // اگر مشتریان قبلاً خوانده شده‌اند، ارجاع مشتری را همین‌جا بررسی می‌کنیم (۰ حافظه!)
                                        if (customersSectionDone && pending.customerId > 0L && pending.customerId !in customerIds) {
                                            throw IllegalArgumentException(
                                                "ارجاع نامعتبر مشتری (شناسه ${pending.customerId}) در فاکتور ${pending.label}."
                                            )
                                        }
                                        val hasForwardRef =
                                            (!customersSectionDone && pending.customerId > 0L) ||
                                                pending.appliedCreditId > 0L ||
                                                pending.replacesInvoiceNumber.isNotBlank() ||
                                                pending.detailSourceInvoiceId > 0L ||
                                                pending.detailCreditIds.isNotEmpty()
                                        if (hasForwardRef) {
                                            if (pendingInvoiceRefs.size < MAX_INLINE_PENDING_REFS) {
                                                pendingInvoiceRefs.add(pending)
                                            } else {
                                                needsPass2RefCheck = true
                                                pendingInvoiceRefs.clear()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        invoicesSectionDone = true
                    }

                    "inventory" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                val item = readInventoryItem(reader, normalizeImageRefs = false)
                                if (item.barcode.isNotBlank()) {
                                    inventoryCount++
                                    BackupRecordValidator.validateInventoryItem(
                                        item = item,
                                        index1Based = inventoryCount,
                                        validateImageRefsSafe = validateImageRefsSafe,
                                        referencedImagesSink = referencedImageRefs
                                    )
                                }
                            }
                        }
                    }

                    "customerCredits" -> {
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                creditsCount++
                                val cr = readCustomerCredit(reader, normalizeImageRefs = false)
                                val pending = BackupRecordValidator.validateCustomerCredit(
                                    cr = cr,
                                    index1Based = creditsCount,
                                    validateImageRefsSafe = validateImageRefsSafe,
                                    referencedImagesSink = referencedImageRefs
                                )
                                if (strictReferentialIntegrity) {
                                    if (cr.id > 0L) creditIds.add(cr.id)
                                    if (pending != null) {
                                        if (customersSectionDone && invoicesSectionDone) {
                                            BackupRecordValidator.validateCreditCrossRefs(pending, customerIds, invoiceIds)
                                        } else if (pendingCreditRefs.size < MAX_INLINE_PENDING_REFS) {
                                            pendingCreditRefs.add(pending)
                                        } else {
                                            needsPass2RefCheck = true
                                            pendingCreditRefs.clear()
                                        }
                                    }
                                }
                            }
                        }
                        creditsSectionDone = true
                    }

                    "meltBatches" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                meltBatchesCount++
                                val mb = readMeltBatch(reader)
                                BackupRecordValidator.validateMeltBatch(mb, meltBatchesCount)
                            }
                        }
                    }

                    "cheques" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                chequesCount++
                                val ch = readCheque(reader)
                                BackupRecordValidator.validateCheque(ch, chequesCount)
                            }
                        }
                    }

                    "priceAlerts" -> {
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                priceAlertsCount++
                                val al = readPriceAlert(reader)
                                BackupRecordValidator.validatePriceAlert(al, priceAlertsCount)
                            }
                        }
                    }

                    "inventoryPartEvents" -> {
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                bumpRecordCount()
                                inventoryPartEventsCount++
                                val ev = readInventoryPartEvent(reader)
                                BackupRecordValidator.validateInventoryPartEvent(ev, inventoryPartEventsCount)
                            }
                        }
                    }

                    "storeSettings" -> {
                        storeSettings = if (reader.peek() == JsonToken.NULL) {
                            reader.nextNull()
                            null
                        } else {
                            readStoreSettings(reader)
                        }
                    }

                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            ensureEndOfDocument(reader)
        }

        if (!hasZarnegarApp && !hasValidType) {
            throw IllegalArgumentException("فرمت فایل معتبر نیست و مربوط به پشتیبان زرنگر نمی‌باشد.")
        }

        if (customersCount == 0 &&
            invoicesCount == 0 &&
            inventoryCount == 0 &&
            creditsCount == 0 &&
            meltBatchesCount == 0 &&
            chequesCount == 0 &&
            priceAlertsCount == 0 &&
            inventoryPartEventsCount == 0 &&
            storeSettings == null
        ) {
            throw IllegalArgumentException("فایل پشتیبان فاقد اطلاعات معتبر است.")
        }

        // بررسی ارجاعات پیشرو / بین‌جدولی
        if (strictReferentialIntegrity) {
            if (!needsPass2RefCheck) {
                for (ref in pendingInvoiceRefs) {
                    BackupRecordValidator.validateInvoiceCrossRefs(ref, customerIds, creditIds, invoiceIds, invoiceNumbers)
                }
                for (ref in pendingCreditRefs) {
                    BackupRecordValidator.validateCreditCrossRefs(ref, customerIds, invoiceIds)
                }
            } else {
                // Pass 2 جریانی سبک فقط در صورت ترتیب غیرمعمول یا تعداد بسیار بالای ارجاعات پیشرو
                runPass2ReferentialIntegrityCheck(
                    jsonFile = jsonFile,
                    customerIds = customerIds,
                    creditIds = creditIds,
                    invoiceIds = invoiceIds,
                    invoiceNumbers = invoiceNumbers
                )
            }
        }

        return DataBackupManager.BackupSummary(
            version = version,
            createdAtShamsi = createdAtShamsi,
            timestamp = timestamp,
            customersCount = customersCount,
            invoicesCount = invoicesCount,
            inventoryCount = inventoryCount,
            customerCreditsCount = creditsCount,
            meltBatchesCount = meltBatchesCount,
            chequesCount = chequesCount,
            priceAlertsCount = priceAlertsCount,
            storeSettings = storeSettings,
            referencedImageRefs = referencedImageRefs,
            inventoryPartEventsCount = inventoryPartEventsCount
        )
    }

    private suspend fun runPass2ReferentialIntegrityCheck(
        jsonFile: File,
        customerIds: BackupRecordValidator.PrimitiveLongSet,
        creditIds: BackupRecordValidator.PrimitiveLongSet,
        invoiceIds: BackupRecordValidator.PrimitiveLongSet,
        invoiceNumbers: Set<String>
    ) {
        var invIdx = 0
        var crIdx = 0
        var checked = 0
        openFileJsonReader(jsonFile) { reader ->
            expectBeginObject(reader)
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "invoices" -> {
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                checked++
                                if (checked % CANCEL_CHECK_INTERVAL == 0) currentCoroutineContext().ensureActive()
                                invIdx++
                                val inv = readInvoice(reader, normalizeImageRefs = false)
                                val pending = BackupRecordValidator.validateInvoice(
                                    inv = inv,
                                    index1Based = invIdx,
                                    validateImageRefsSafe = false,
                                    referencedImagesSink = null
                                )
                                if (pending != null) {
                                    BackupRecordValidator.validateInvoiceCrossRefs(
                                        pending, customerIds, creditIds, invoiceIds, invoiceNumbers
                                    )
                                }
                            }
                        }
                    }
                    "customerCredits" -> {
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                checked++
                                if (checked % CANCEL_CHECK_INTERVAL == 0) currentCoroutineContext().ensureActive()
                                crIdx++
                                val cr = readCustomerCredit(reader, normalizeImageRefs = false)
                                val pending = BackupRecordValidator.validateCustomerCredit(
                                    cr = cr,
                                    index1Based = crIdx,
                                    validateImageRefsSafe = false,
                                    referencedImagesSink = null
                                )
                                if (pending != null) {
                                    BackupRecordValidator.validateCreditCrossRefs(pending, customerIds, invoiceIds)
                                }
                            }
                        }
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
    }

    /**
     * پارس جریانی به [DataBackupManager.BackupPayload] برای سازگاری کامل با متد `parseBackupJson`
     * و تست‌های قدیمی‌تر بدون ساخت درخت DOM (`JSONObject`).
     */
    fun parsePayloadFromReader(
        rawReader: Reader,
        validatePayload: Boolean = true
    ): DataBackupManager.BackupPayload {
        var hasZarnegarApp = false
        var hasValidType = false
        var version = 1
        var createdAtShamsi = "نامشخص"
        var timestamp = System.currentTimeMillis()
        var storeSettings: DataBackupManager.StoreBackupSettings? = null

        val customers = ArrayList<CustomerEntity>()
        val invoices = ArrayList<SalesInvoiceEntity>()
        val inventory = ArrayList<GoldItemEntity>()
        val credits = ArrayList<CustomerCreditEntity>()
        val meltBatches = ArrayList<MeltBatchEntity>()
        val cheques = ArrayList<ChequeEntity>()
        val priceAlerts = ArrayList<PriceAlertEntity>()
        val inventoryPartEvents = ArrayList<InventoryPartEventEntity>()

        JsonReader(rawReader).use { reader ->
            reader.isLenient = false
            expectBeginObject(reader)
            while (reader.hasNext()) {
                when (reader.nextName()) {
                    "app" -> if (nextStringOrDefault(reader, "").equals("Zarnegar", ignoreCase = true)) hasZarnegarApp = true
                    "backupType" -> if (nextStringOrDefault(reader, "") == BACKUP_TYPE) hasValidType = true
                    "version" -> version = nextIntOrDefault(reader, 1)
                    "createdAtShamsi" -> createdAtShamsi = nextStringOrDefault(reader, "نامشخص")
                    "timestamp" -> timestamp = nextLongOrDefault(reader, System.currentTimeMillis())
                    "customers" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) { while (reader.hasNext()) customers.add(readCustomer(reader)) }
                    }
                    "invoices" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) { while (reader.hasNext()) invoices.add(readInvoice(reader, false)) }
                    }
                    "inventory" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) {
                            while (reader.hasNext()) {
                                val item = readInventoryItem(reader, false)
                                if (item.barcode.isNotBlank()) inventory.add(item)
                            }
                        }
                    }
                    "customerCredits" -> {
                        readArrayOrSkipNull(reader) { while (reader.hasNext()) credits.add(readCustomerCredit(reader, false)) }
                    }
                    "meltBatches" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) { while (reader.hasNext()) meltBatches.add(readMeltBatch(reader)) }
                    }
                    "cheques" -> {
                        hasValidType = true
                        readArrayOrSkipNull(reader) { while (reader.hasNext()) cheques.add(readCheque(reader)) }
                    }
                    "priceAlerts" -> {
                        readArrayOrSkipNull(reader) { while (reader.hasNext()) priceAlerts.add(readPriceAlert(reader)) }
                    }
                    "inventoryPartEvents" -> {
                        readArrayOrSkipNull(reader) { while (reader.hasNext()) inventoryPartEvents.add(readInventoryPartEvent(reader)) }
                    }
                    "storeSettings" -> {
                        storeSettings = if (reader.peek() == JsonToken.NULL) {
                            reader.nextNull(); null
                        } else readStoreSettings(reader)
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
            ensureEndOfDocument(reader)
        }

        if (!hasZarnegarApp && !hasValidType) {
            throw IllegalArgumentException("فرمت فایل معتبر نیست و مربوط به پشتیبان زرنگر نمی‌باشد.")
        }

        val payload = DataBackupManager.BackupPayload(
            version = version,
            createdAtShamsi = createdAtShamsi,
            timestamp = timestamp,
            customers = customers,
            invoices = invoices,
            inventory = inventory,
            customerCredits = credits,
            meltBatches = meltBatches,
            cheques = cheques,
            priceAlerts = priceAlerts,
            storeSettings = storeSettings,
            inventoryPartEvents = inventoryPartEvents
        )
        if (validatePayload) {
            DataBackupManager.validateBackupPayload(payload)
        }
        return payload
    }

    fun parsePayloadFromString(jsonString: String): DataBackupManager.BackupPayload {
        return parsePayloadFromReader(StringReader(jsonString), validatePayload = true)
    }

    fun parsePayloadFromFile(jsonFile: File, validatePayload: Boolean = false): DataBackupManager.BackupPayload {
        FileInputStream(jsonFile).use { fis ->
            BufferedInputStream(fis, READ_BUFFER_BYTES).use { bis ->
                InputStreamReader(bis, StandardCharsets.UTF_8).use { isr ->
                    return parsePayloadFromReader(isr, validatePayload = validatePayload)
                }
            }
        }
    }

    // =========================================================================
    // خوانش دسته‌ای جریانی (Batched Section Streaming) جهت Restore بدون بارگذاری کامل در RAM
    // =========================================================================

    /**
     * خوانش جریانی یک فایل `backup.json` در دسته‌های [batchSize] برای درج مستقیم در تراکنش Room.
     * بخش‌هایی که ترتیب وابستگی‌شان رعایت شده در همان یک Pass مصرف می‌شوند؛ اگر فایل قدیمی/دستی
     * بخشی را زودتر از وابستگی‌اش آورده باشد، آن بخش به [deferredSections] اضافه می‌شود تا در یک Pass کوتاه ثانویه خوانده شود.
     */
    suspend fun streamForRestoreSinglePass(
        jsonFile: File,
        batchSize: Int = 500,
        normalizeImageRefs: Boolean = true,
        expectedSize: Long? = null,
        expectedSha256: String? = null,
        canConsumeSection: (String) -> Boolean,
        onCustomersBatch: suspend (List<CustomerEntity>) -> Unit,
        onCustomersSectionEnd: suspend () -> Unit,
        onInventoryBatch: suspend (List<GoldItemEntity>) -> Unit,
        onInventorySectionEnd: suspend () -> Unit,
        onInvoicesBatch: suspend (List<SalesInvoiceEntity>) -> Unit,
        onInvoicesSectionEnd: suspend () -> Unit,
        onCustomerCreditsBatch: suspend (List<CustomerCreditEntity>) -> Unit,
        onCustomerCreditsSectionEnd: suspend () -> Unit,
        onMeltBatchesBatch: suspend (List<MeltBatchEntity>) -> Unit,
        onMeltBatchesSectionEnd: suspend () -> Unit,
        onChequesBatch: suspend (List<ChequeEntity>) -> Unit,
        onChequesSectionEnd: suspend () -> Unit,
        onPriceAlertsBatch: suspend (List<PriceAlertEntity>) -> Unit,
        onPriceAlertsSectionEnd: suspend () -> Unit,
        onInventoryPartEventsBatch: suspend (List<InventoryPartEventEntity>) -> Unit = {},
        onInventoryPartEventsSectionEnd: suspend () -> Unit = {}
    ): Set<String> {
        val deferred = LinkedHashSet<String>()
        openFileJsonReader(
            jsonFile = jsonFile,
            expectedSize = expectedSize,
            expectedSha256 = expectedSha256
        ) { reader ->
            expectBeginObject(reader)
            while (reader.hasNext()) {
                val section = reader.nextName()
                when (section) {
                    "customers" -> if (canConsumeSection(section)) {
                        streamBatchedArray(reader, batchSize, { readCustomer(it) }, onCustomersBatch)
                        onCustomersSectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    "inventory" -> if (canConsumeSection(section)) {
                        streamBatchedArrayFiltered(reader, batchSize, { readInventoryItem(it, normalizeImageRefs) }, { it.barcode.isNotBlank() }, onInventoryBatch)
                        onInventorySectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    "invoices" -> if (canConsumeSection(section)) {
                        streamBatchedArray(reader, batchSize, { readInvoice(it, normalizeImageRefs) }, onInvoicesBatch)
                        onInvoicesSectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    "customerCredits" -> if (canConsumeSection(section)) {
                        streamBatchedArray(reader, batchSize, { readCustomerCredit(it, normalizeImageRefs) }, onCustomerCreditsBatch)
                        onCustomerCreditsSectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    "meltBatches" -> if (canConsumeSection(section)) {
                        streamBatchedArray(reader, batchSize, { readMeltBatch(it) }, onMeltBatchesBatch)
                        onMeltBatchesSectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    "cheques" -> if (canConsumeSection(section)) {
                        streamBatchedArray(reader, batchSize, { readCheque(it) }, onChequesBatch)
                        onChequesSectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    "priceAlerts" -> if (canConsumeSection(section)) {
                        streamBatchedArray(reader, batchSize, { readPriceAlert(it) }, onPriceAlertsBatch)
                        onPriceAlertsSectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    "inventoryPartEvents" -> if (canConsumeSection(section)) {
                        streamBatchedArray(reader, batchSize, { readInventoryPartEvent(it) }, onInventoryPartEventsBatch)
                        onInventoryPartEventsSectionEnd()
                    } else {
                        deferred.add(section); reader.skipValue()
                    }
                    else -> reader.skipValue()
                }
            }
            reader.endObject()
        }
        return deferred
    }

    suspend fun <T> streamSingleSectionFromFile(
        jsonFile: File,
        sectionName: String,
        batchSize: Int = 500,
        expectedSize: Long? = null,
        expectedSha256: String? = null,
        itemReader: (JsonReader) -> T,
        filter: (T) -> Boolean = { true },
        onBatch: suspend (List<T>) -> Unit
    ) {
        openFileJsonReader(
            jsonFile = jsonFile,
            expectedSize = expectedSize,
            expectedSha256 = expectedSha256
        ) { reader ->
            expectBeginObject(reader)
            while (reader.hasNext()) {
                val name = reader.nextName()
                if (name == sectionName) {
                    streamBatchedArrayFiltered(reader, batchSize, itemReader, filter, onBatch)
                } else {
                    reader.skipValue()
                }
            }
            reader.endObject()
        }
    }

    private suspend inline fun <T> streamBatchedArray(
        reader: JsonReader,
        batchSize: Int,
        itemReader: (JsonReader) -> T,
        onBatch: suspend (List<T>) -> Unit
    ) {
        streamBatchedArrayFiltered(reader, batchSize, itemReader, { true }, onBatch)
    }

    private suspend inline fun <T> streamBatchedArrayFiltered(
        reader: JsonReader,
        batchSize: Int,
        itemReader: (JsonReader) -> T,
        filter: (T) -> Boolean,
        onBatch: suspend (List<T>) -> Unit
    ) {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return
        }
        val batch = ArrayList<T>(batchSize)
        reader.beginArray()
        while (reader.hasNext()) {
            val item = itemReader(reader)
            if (filter(item)) {
                batch.add(item)
                if (batch.size >= batchSize) {
                    onBatch(batch)
                    batch.clear()
                }
            }
        }
        reader.endArray()
        if (batch.isNotEmpty()) {
            onBatch(batch)
            batch.clear()
        }
    }

    // =========================================================================
    // خواننده‌های تک‌موجودیتی با انطباق کامل با DataBackupManager.parseBackupJson
    // =========================================================================

    private inline fun openFileJsonReader(
        jsonFile: File,
        expectedSize: Long? = null,
        expectedSha256: String? = null,
        block: (JsonReader) -> Unit
    ) {
        if (expectedSize != null && expectedSize > 0L && jsonFile.length() != expectedSize) {
            throw IllegalArgumentException(
                "اندازه فایل موقت backup.json با مقدار تاییدشده همخوانی ندارد؛ احتمال تغییر یا خرابی فایل وجود دارد."
            )
        }
        try {
            FileInputStream(jsonFile).use { fis ->
                val counting = CountingDigestInputStream(fis)
                BufferedInputStream(counting, READ_BUFFER_BYTES).use { bis ->
                    InputStreamReader(bis, StandardCharsets.UTF_8).use { isr ->
                        JsonReader(isr).use { reader ->
                            reader.isLenient = false
                            block(reader)
                            ensureEndOfDocument(reader)
                            val drainBuf = ByteArray(512)
                            while (true) {
                                val n = bis.read(drainBuf)
                                if (n <= 0) break
                            }
                        }
                    }
                }
                if (expectedSize != null && expectedSha256 != null) {
                    val actualSha = counting.digestHex()
                    if (counting.bytesRead != expectedSize || !actualSha.equals(expectedSha256, ignoreCase = true)) {
                        throw IllegalArgumentException(
                            "یکپارچگی و امضای SHA-256 فایل داده‌های مالی (backup.json) همخوانی ندارد یا فایل پس از بررسی دستکاری شده است."
                        )
                    }
                }
            }
        } catch (e: EOFException) {
            throw IllegalArgumentException("فایل JSON پشتیبان ناقص یا بریده شده است (EOF).", e)
        } catch (e: android.util.MalformedJsonException) {
            throw IllegalArgumentException("ساختار فایل JSON پشتیبان خراب یا نامعتبر است.", e)
        }
    }

    private fun expectBeginObject(reader: JsonReader) {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) {
            throw IllegalArgumentException("ساختار ریشه فایل JSON پشتیبان معتبر نیست.")
        }
        reader.beginObject()
    }

    private fun ensureEndOfDocument(reader: JsonReader) {
        if (reader.peek() != JsonToken.END_DOCUMENT) {
            throw IllegalArgumentException("داده‌های اضافی یا خراب در انتهای فایل JSON پشتیبان یافت شد.")
        }
    }

    private inline fun readArrayOrSkipNull(reader: JsonReader, body: () -> Unit) {
        if (reader.peek() == JsonToken.NULL) {
            reader.nextNull()
            return
        }
        if (reader.peek() != JsonToken.BEGIN_ARRAY) {
            throw IllegalArgumentException("ساختار آرایه در فایل JSON پشتیبان نامعتبر است.")
        }
        reader.beginArray()
        body()
        reader.endArray()
    }

    internal fun readCustomer(reader: JsonReader): CustomerEntity {
        val now = System.currentTimeMillis()
        var id = 0L
        var name = "مشتری"
        var phone = ""
        var createdAt = now
        var totalPurchasesCount = 0
        var totalPurchasesAmount = 0L
        var bankAccountsJson = ""

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "name" -> name = nextStringOrDefault(reader, "مشتری")
                "phone" -> phone = nextStringOrDefault(reader, "")
                "createdAt" -> createdAt = nextLongOrDefault(reader, now)
                "totalPurchasesCount" -> totalPurchasesCount = nextIntOrDefault(reader, 0)
                "totalPurchasesAmount" -> totalPurchasesAmount = nextTomanStrict(reader, "totalPurchasesAmount", 0L, required = false)
                "bankAccountsJson" -> bankAccountsJson = nextStringOrDefault(reader, "")
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return CustomerEntity(
            id = id,
            name = name,
            phone = phone,
            createdAt = createdAt,
            totalPurchasesCount = totalPurchasesCount,
            totalPurchasesAmount = totalPurchasesAmount,
            bankAccountsJson = bankAccountsJson
        )
    }

    internal fun readInvoice(reader: JsonReader, normalizeImageRefs: Boolean): SalesInvoiceEntity {
        val now = System.currentTimeMillis()
        var id = 0L
        var invoiceNumber = "INV-$now"
        var dateShamsi = ""
        var timestamp = now
        var customerId = 0L
        var customerName = "مشتری"
        var customerPhone = ""
        var itemTitle = "طلا"
        var goldType = "GOLD"
        var carat = 750
        var grossWeight = 0.0
        var stoneDeductionWeight = 0.0
        var netGoldWeight = 0.0
        var pricePerGram = 0L
        var mesghalPrice = 0L
        var wagePercent = 0.0
        var wageAmount = 0L
        var profitPercent = 0.0
        var profitAmount = 0L
        var taxPercent = 0.0
        var taxAmount = 0L
        var accessoriesPrice = 0L
        var discountAmount = 0L
        var finalPrice = 0L
        var hasFinalPrice = false
        var notes = ""
        var paymentMethod = "CASH"
        var installmentPrepaymentMethod = "POS"
        var paidAmount = 0L
        var hasPaidAmount = false
        var remainingAmount = 0L
        var hasRemainingAmount = false
        var isSettled = true
        var dueDateShamsi = ""
        var dueTimestamp = 0L
        var hasDueReminder = true
        var bankAccountInfo = ""
        var itemsJson = ""
        var installmentsJson = ""
        var invoiceType = "SELL"
        var isVoided = false
        var voidReason = ""
        var voidTimestamp = 0L
        var returnedItemsJson = ""
        var refundReceiptJson = ""
        var appliedCreditId = 0L
        var appliedCreditAmount = 0L
        var appliedCreditDetailsJson = ""
        var creditRefundToCustomerAmount = 0L
        var creditRefundToCustomerMethod = ""
        var creditRefundToCustomerInfo = ""
        var replacedByInvoiceNumber = ""
        var replacesInvoiceNumber = ""

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "invoiceNumber" -> invoiceNumber = nextStringOrDefault(reader, "INV-$now")
                "dateShamsi" -> dateShamsi = nextStringOrDefault(reader, "")
                "timestamp" -> timestamp = nextLongOrDefault(reader, now)
                "customerId" -> customerId = nextLongOrDefault(reader, 0L)
                "customerName" -> customerName = nextStringOrDefault(reader, "مشتری")
                "customerPhone" -> customerPhone = nextStringOrDefault(reader, "")
                "itemTitle" -> itemTitle = nextStringOrDefault(reader, "طلا")
                "goldType" -> goldType = nextStringOrDefault(reader, "GOLD")
                "carat" -> carat = nextIntOrDefault(reader, 750)
                "grossWeight" -> grossWeight = nextFiniteDoubleStrict(reader, "grossWeight", 0.0, required = false)
                "stoneDeductionWeight" -> stoneDeductionWeight = nextFiniteDoubleStrict(reader, "stoneDeductionWeight", 0.0, required = false)
                "netGoldWeight" -> netGoldWeight = nextFiniteDoubleStrict(reader, "netGoldWeight", 0.0, required = false)
                "pricePerGram" -> pricePerGram = nextTomanStrict(reader, "pricePerGram", 0L, required = false)
                "mesghalPrice" -> mesghalPrice = nextTomanStrict(reader, "mesghalPrice", 0L, required = false)
                "wagePercent" -> wagePercent = nextFiniteDoubleStrict(reader, "wagePercent", 0.0, required = false)
                "wageAmount" -> wageAmount = nextTomanStrict(reader, "wageAmount", 0L, required = false)
                "profitPercent" -> profitPercent = nextFiniteDoubleStrict(reader, "profitPercent", 0.0, required = false)
                "profitAmount" -> profitAmount = nextTomanStrict(reader, "profitAmount", 0L, required = false)
                "taxPercent" -> taxPercent = nextFiniteDoubleStrict(reader, "taxPercent", 0.0, required = false)
                "taxAmount" -> taxAmount = nextTomanStrict(reader, "taxAmount", 0L, required = false)
                "accessoriesPrice" -> accessoriesPrice = nextTomanStrict(reader, "accessoriesPrice", 0L, required = false)
                "discountAmount" -> discountAmount = nextTomanStrict(reader, "discountAmount", 0L, required = false)
                "finalPrice" -> {
                    finalPrice = nextTomanStrict(reader, "finalPrice", 0L, required = true)
                    hasFinalPrice = true
                }
                "notes" -> notes = nextStringOrDefault(reader, "")
                "paymentMethod" -> paymentMethod = nextStringOrDefault(reader, "CASH")
                "installmentPrepaymentMethod" -> installmentPrepaymentMethod = nextStringOrDefault(reader, "POS")
                "paidAmount" -> {
                    paidAmount = nextTomanStrict(reader, "paidAmount", 0L, required = true)
                    hasPaidAmount = true
                }
                "remainingAmount" -> {
                    remainingAmount = nextTomanStrict(reader, "remainingAmount", 0L, required = true)
                    hasRemainingAmount = true
                }
                "isSettled" -> isSettled = nextBooleanOrDefault(reader, true)
                "dueDateShamsi" -> dueDateShamsi = nextStringOrDefault(reader, "")
                "dueTimestamp" -> dueTimestamp = nextLongOrDefault(reader, 0L)
                "hasDueReminder" -> hasDueReminder = nextBooleanOrDefault(reader, true)
                "bankAccountInfo" -> bankAccountInfo = nextStringOrDefault(reader, "")
                "itemsJson" -> itemsJson = nextStringOrDefault(reader, "")
                "installmentsJson" -> installmentsJson = nextStringOrDefault(reader, "")
                "invoiceType" -> invoiceType = nextStringOrDefault(reader, "SELL")
                "isVoided" -> isVoided = nextBooleanOrDefault(reader, false)
                "voidReason" -> voidReason = nextStringOrDefault(reader, "")
                "voidTimestamp" -> voidTimestamp = nextLongOrDefault(reader, 0L)
                "returnedItemsJson" -> returnedItemsJson = nextStringOrDefault(reader, "")
                "refundReceiptJson" -> refundReceiptJson = nextStringOrDefault(reader, "")
                "appliedCreditId" -> appliedCreditId = nextLongOrDefault(reader, 0L)
                "appliedCreditAmount" -> appliedCreditAmount = nextTomanStrict(reader, "appliedCreditAmount", 0L, required = false)
                "appliedCreditDetailsJson" -> appliedCreditDetailsJson = nextStringOrDefault(reader, "")
                "creditRefundToCustomerAmount" -> creditRefundToCustomerAmount = nextTomanStrict(reader, "creditRefundToCustomerAmount", 0L, required = false)
                "creditRefundToCustomerMethod" -> creditRefundToCustomerMethod = nextStringOrDefault(reader, "")
                "creditRefundToCustomerInfo" -> creditRefundToCustomerInfo = nextStringOrDefault(reader, "")
                "replacedByInvoiceNumber" -> replacedByInvoiceNumber = nextStringOrDefault(reader, "")
                "replacesInvoiceNumber" -> replacesInvoiceNumber = nextStringOrDefault(reader, "")
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (!hasFinalPrice) throw IllegalArgumentException("فیلد الزامی finalPrice در داده‌های مالی وجود ندارد یا خالی است.")
        if (!hasPaidAmount) throw IllegalArgumentException("فیلد الزامی paidAmount در داده‌های مالی وجود ندارد یا خالی است.")
        if (!hasRemainingAmount) throw IllegalArgumentException("فیلد الزامی remainingAmount در داده‌های مالی وجود ندارد یا خالی است.")

        if (normalizeImageRefs) {
            itemsJson = ProductImageStorage.rewriteGoldItemsJsonImageRefs(itemsJson) { raw ->
                ProductImageStorage.normalizeToCanonicalRef(raw) ?: ""
            }
            returnedItemsJson = ProductImageStorage.rewriteGoldItemsJsonImageRefs(returnedItemsJson) { raw ->
                ProductImageStorage.normalizeToCanonicalRef(raw) ?: ""
            }
        }

        return SalesInvoiceEntity(
            id = id,
            invoiceNumber = invoiceNumber,
            dateShamsi = dateShamsi,
            timestamp = timestamp,
            customerId = customerId,
            customerName = customerName,
            customerPhone = customerPhone,
            itemTitle = itemTitle,
            goldType = goldType,
            carat = carat,
            grossWeight = grossWeight,
            stoneDeductionWeight = stoneDeductionWeight,
            netGoldWeight = netGoldWeight,
            pricePerGram = pricePerGram,
            mesghalPrice = mesghalPrice,
            wagePercent = wagePercent,
            wageAmount = wageAmount,
            profitPercent = profitPercent,
            profitAmount = profitAmount,
            taxPercent = taxPercent,
            taxAmount = taxAmount,
            accessoriesPrice = accessoriesPrice,
            discountAmount = discountAmount,
            finalPrice = finalPrice,
            notes = notes,
            paymentMethod = paymentMethod,
            installmentPrepaymentMethod = installmentPrepaymentMethod,
            paidAmount = paidAmount,
            remainingAmount = remainingAmount,
            isSettled = isSettled,
            dueDateShamsi = dueDateShamsi,
            dueTimestamp = dueTimestamp,
            hasDueReminder = hasDueReminder,
            bankAccountInfo = bankAccountInfo,
            itemsJson = itemsJson,
            installmentsJson = installmentsJson,
            invoiceType = invoiceType,
            isVoided = isVoided,
            voidReason = voidReason,
            voidTimestamp = voidTimestamp,
            returnedItemsJson = returnedItemsJson,
            refundReceiptJson = refundReceiptJson,
            appliedCreditId = appliedCreditId,
            appliedCreditAmount = appliedCreditAmount,
            appliedCreditDetailsJson = appliedCreditDetailsJson,
            creditRefundToCustomerAmount = creditRefundToCustomerAmount,
            creditRefundToCustomerMethod = creditRefundToCustomerMethod,
            creditRefundToCustomerInfo = creditRefundToCustomerInfo,
            replacedByInvoiceNumber = replacedByInvoiceNumber,
            replacesInvoiceNumber = replacesInvoiceNumber
        )
    }

    internal fun readInventoryItem(reader: JsonReader, normalizeImageRefs: Boolean): GoldItemEntity {
        val now = System.currentTimeMillis()
        var id = 0L
        var parentId = 0L
        var barcode = ""
        var title = "مصنوع طلا"
        var goldType = "GOLD_18K"
        var weight = 0.0
        var carat = 750
        var stoneWeight = 0.0
        var netWeight = 0.0
        var wagePercent = 0.0
        var wageAmount = 0L
        var purchasePricePerGram = 0L
        var status = GoldItemEntity.STATUS_AVAILABLE
        var createdAt = now
        var soldTimestamp = 0L
        var soldInvoiceNumber = ""
        var notes = ""
        var imageUri = ""
        var profitPercent = 7.0
        var quantity = 1
        var accessories = ""
        var location = GoldItemEntity.LOCATION_SHOWCASE
        var meltingFee = 0L
        var burnedExpense = 0L
        var assayNumber = ""
        var isActive = true
        var serialBarcodes = ""
        var soldSerialBarcodes = ""
        var purchaseWagePercent = 0.0
        var purchaseWageAmount = 0L
        var purchaseTaxPercent = 0.0
        var accessoriesAmount = 0L
        var initialQuantity = 0
        var initialNetWeight = 0.0
        var initialCostBasis = 0L
        var remainingCostBasis = 0L
        var costBasisStatus = GoldItemEntity.COST_BASIS_UNKNOWN

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "parentId" -> parentId = nextLongOrDefault(reader, 0L)
                "barcode" -> barcode = nextStringOrDefault(reader, "")
                "title" -> title = nextStringOrDefault(reader, "مصنوع طلا")
                "goldType" -> goldType = nextStringOrDefault(reader, "GOLD_18K")
                "weight" -> weight = nextFiniteDoubleStrict(reader, "weight", 0.0, required = false)
                "carat" -> carat = nextIntOrDefault(reader, 750)
                "stoneWeight" -> stoneWeight = nextFiniteDoubleStrict(reader, "stoneWeight", 0.0, required = false)
                "netWeight" -> netWeight = nextFiniteDoubleStrict(reader, "netWeight", 0.0, required = false)
                "wagePercent" -> wagePercent = nextFiniteDoubleStrict(reader, "wagePercent", 0.0, required = false)
                "wageAmount" -> wageAmount = nextTomanStrict(reader, "wageAmount", 0L, required = false)
                "purchasePricePerGram" -> purchasePricePerGram = nextTomanStrict(reader, "purchasePricePerGram", 0L, required = false)
                "status" -> status = nextStringOrDefault(reader, GoldItemEntity.STATUS_AVAILABLE)
                "createdAt" -> createdAt = nextLongOrDefault(reader, now)
                "soldTimestamp" -> soldTimestamp = nextLongOrDefault(reader, 0L)
                "soldInvoiceNumber" -> soldInvoiceNumber = nextStringOrDefault(reader, "")
                "notes" -> notes = nextStringOrDefault(reader, "")
                "imageUri" -> imageUri = nextStringOrDefault(reader, "")
                "profitPercent" -> profitPercent = nextFiniteDoubleStrict(reader, "profitPercent", 7.0, required = false)
                "quantity" -> quantity = nextIntOrDefault(reader, 1)
                "accessories" -> accessories = nextStringOrDefault(reader, "")
                "location" -> location = nextStringOrDefault(reader, GoldItemEntity.LOCATION_SHOWCASE)
                "meltingFee" -> meltingFee = nextTomanStrict(reader, "meltingFee", 0L, required = false)
                "burnedExpense" -> burnedExpense = nextTomanStrict(reader, "burnedExpense", 0L, required = false)
                "assayNumber" -> assayNumber = nextStringOrDefault(reader, "")
                "isActive" -> isActive = nextBooleanOrDefault(reader, true)
                "serialBarcodes" -> serialBarcodes = nextStringOrDefault(reader, "")
                "soldSerialBarcodes" -> soldSerialBarcodes = nextStringOrDefault(reader, "")
                "purchaseWagePercent" -> purchaseWagePercent = nextFiniteDoubleStrict(reader, "purchaseWagePercent", 0.0, required = false)
                "purchaseWageAmount" -> purchaseWageAmount = nextTomanStrict(reader, "purchaseWageAmount", 0L, required = false)
                "purchaseTaxPercent" -> purchaseTaxPercent = nextFiniteDoubleStrict(reader, "purchaseTaxPercent", 0.0, required = false)
                "accessoriesAmount" -> accessoriesAmount = nextTomanStrict(reader, "accessoriesAmount", 0L, required = false)
                "initialQuantity" -> initialQuantity = nextIntOrDefault(reader, 0)
                "initialNetWeight" -> initialNetWeight = nextFiniteDoubleStrict(reader, "initialNetWeight", 0.0, required = false)
                "initialCostBasis" -> initialCostBasis = nextTomanStrict(reader, "initialCostBasis", 0L, required = false)
                "remainingCostBasis" -> remainingCostBasis = nextTomanStrict(reader, "remainingCostBasis", 0L, required = false)
                "costBasisStatus" -> costBasisStatus = nextStringOrDefault(reader, GoldItemEntity.COST_BASIS_UNKNOWN)
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (normalizeImageRefs && imageUri.isNotBlank()) {
            imageUri = ProductImageStorage.normalizeToCanonicalRef(imageUri) ?: ""
        }

        return GoldItemEntity(
            id = id,
            parentId = parentId,
            barcode = barcode,
            title = title,
            goldType = goldType,
            weight = weight,
            carat = carat,
            stoneWeight = stoneWeight,
            netWeight = netWeight,
            wagePercent = wagePercent,
            wageAmount = wageAmount,
            purchasePricePerGram = purchasePricePerGram,
            status = status,
            createdAt = createdAt,
            soldTimestamp = soldTimestamp,
            soldInvoiceNumber = soldInvoiceNumber,
            notes = notes,
            imageUri = imageUri,
            profitPercent = profitPercent,
            quantity = quantity,
            accessories = accessories,
            location = location,
            meltingFee = meltingFee,
            burnedExpense = burnedExpense,
            assayNumber = assayNumber,
            isActive = isActive,
            serialBarcodes = serialBarcodes,
            soldSerialBarcodes = soldSerialBarcodes,
            purchaseWagePercent = purchaseWagePercent,
            purchaseWageAmount = purchaseWageAmount,
            purchaseTaxPercent = purchaseTaxPercent,
            accessoriesAmount = accessoriesAmount,
            initialQuantity = initialQuantity,
            initialNetWeight = initialNetWeight,
            initialCostBasis = initialCostBasis,
            remainingCostBasis = remainingCostBasis,
            costBasisStatus = costBasisStatus
        )
    }

    internal fun readCustomerCredit(reader: JsonReader, normalizeImageRefs: Boolean): CustomerCreditEntity {
        val now = System.currentTimeMillis()
        var id = 0L
        var customerId = 0L
        var customerName = ""
        var customerPhone = ""
        var sourceInvoiceId = 0L
        var sourceInvoiceNumber = ""
        var sourceDateShamsi = ""
        var sourceTimestamp = 0L
        var returnedItemsJson = ""
        var originalAmount = 0L
        var hasOriginalAmount = false
        var usedAmount = 0L
        var originalNetWeight = 0.0
        var originalPricePerGram = 0L
        var notes = ""
        var status = CustomerCreditEntity.STATUS_ACTIVE
        var consumedInvoiceId = 0L
        var consumedInvoiceNumber = ""
        var consumedTimestamp = 0L
        var consumedDateShamsi = ""
        var todayGoldPrice18kUsed = 0L
        var revaluedCreditAmount = 0L
        var newInvoiceFinalPrice = 0L
        var settlementDirection = ""
        var netDifferenceAmount = 0L
        var refundToCustomerMethod = ""
        var refundToCustomerInfo = ""
        var creditKind = CustomerCreditEntity.KIND_GOLD_WEIGHT
        var originType = CustomerCreditEntity.ORIGIN_VOID_RETURN
        var manualPaymentMethod = ""
        var createdAt = now

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "customerId" -> customerId = nextLongOrDefault(reader, 0L)
                "customerName" -> customerName = nextStringOrDefault(reader, "")
                "customerPhone" -> customerPhone = nextStringOrDefault(reader, "")
                "sourceInvoiceId" -> sourceInvoiceId = nextLongOrDefault(reader, 0L)
                "sourceInvoiceNumber" -> sourceInvoiceNumber = nextStringOrDefault(reader, "")
                "sourceDateShamsi" -> sourceDateShamsi = nextStringOrDefault(reader, "")
                "sourceTimestamp" -> sourceTimestamp = nextLongOrDefault(reader, 0L)
                "returnedItemsJson" -> returnedItemsJson = nextStringOrDefault(reader, "")
                "originalAmount" -> {
                    originalAmount = nextTomanStrict(reader, "originalAmount", 0L, required = true)
                    hasOriginalAmount = true
                }
                "usedAmount" -> usedAmount = nextTomanStrict(reader, "usedAmount", 0L, required = false)
                "originalNetWeight" -> originalNetWeight = nextFiniteDoubleStrict(reader, "originalNetWeight", 0.0, required = false)
                "originalPricePerGram" -> originalPricePerGram = nextTomanStrict(reader, "originalPricePerGram", 0L, required = false)
                "notes" -> notes = nextStringOrDefault(reader, "")
                "status" -> status = nextStringOrDefault(reader, CustomerCreditEntity.STATUS_ACTIVE)
                "consumedInvoiceId" -> consumedInvoiceId = nextLongOrDefault(reader, 0L)
                "consumedInvoiceNumber" -> consumedInvoiceNumber = nextStringOrDefault(reader, "")
                "consumedTimestamp" -> consumedTimestamp = nextLongOrDefault(reader, 0L)
                "consumedDateShamsi" -> consumedDateShamsi = nextStringOrDefault(reader, "")
                "todayGoldPrice18kUsed" -> todayGoldPrice18kUsed = nextTomanStrict(reader, "todayGoldPrice18kUsed", 0L, required = false)
                "revaluedCreditAmount" -> revaluedCreditAmount = nextTomanStrict(reader, "revaluedCreditAmount", 0L, required = false)
                "newInvoiceFinalPrice" -> newInvoiceFinalPrice = nextTomanStrict(reader, "newInvoiceFinalPrice", 0L, required = false)
                "settlementDirection" -> settlementDirection = nextStringOrDefault(reader, "")
                "netDifferenceAmount" -> netDifferenceAmount = nextTomanStrict(reader, "netDifferenceAmount", 0L, required = false)
                "refundToCustomerMethod" -> refundToCustomerMethod = nextStringOrDefault(reader, "")
                "refundToCustomerInfo" -> refundToCustomerInfo = nextStringOrDefault(reader, "")
                "creditKind" -> creditKind = nextStringOrDefault(reader, CustomerCreditEntity.KIND_GOLD_WEIGHT)
                "originType" -> originType = nextStringOrDefault(reader, CustomerCreditEntity.ORIGIN_VOID_RETURN)
                "manualPaymentMethod" -> manualPaymentMethod = nextStringOrDefault(reader, "")
                "createdAt" -> createdAt = nextLongOrDefault(reader, now)
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (!hasOriginalAmount) {
            throw IllegalArgumentException("فیلد الزامی originalAmount در داده‌های مالی وجود ندارد یا خالی است.")
        }

        if (normalizeImageRefs) {
            returnedItemsJson = ProductImageStorage.rewriteGoldItemsJsonImageRefs(returnedItemsJson) { raw ->
                ProductImageStorage.normalizeToCanonicalRef(raw) ?: ""
            }
        }

        return CustomerCreditEntity(
            id = id,
            customerId = customerId,
            customerName = customerName,
            customerPhone = customerPhone,
            sourceInvoiceId = sourceInvoiceId,
            sourceInvoiceNumber = sourceInvoiceNumber,
            sourceDateShamsi = sourceDateShamsi,
            sourceTimestamp = sourceTimestamp,
            returnedItemsJson = returnedItemsJson,
            originalAmount = originalAmount,
            usedAmount = usedAmount,
            originalNetWeight = originalNetWeight,
            originalPricePerGram = originalPricePerGram,
            notes = notes,
            status = status,
            consumedInvoiceId = consumedInvoiceId,
            consumedInvoiceNumber = consumedInvoiceNumber,
            consumedTimestamp = consumedTimestamp,
            consumedDateShamsi = consumedDateShamsi,
            todayGoldPrice18kUsed = todayGoldPrice18kUsed,
            revaluedCreditAmount = revaluedCreditAmount,
            newInvoiceFinalPrice = newInvoiceFinalPrice,
            settlementDirection = settlementDirection,
            netDifferenceAmount = netDifferenceAmount,
            refundToCustomerMethod = refundToCustomerMethod,
            refundToCustomerInfo = refundToCustomerInfo,
            creditKind = creditKind,
            originType = originType,
            manualPaymentMethod = manualPaymentMethod,
            createdAt = createdAt
        )
    }

    internal fun readMeltBatch(reader: JsonReader): MeltBatchEntity {
        var id = 0L
        var abshodehFamilyId = 0L
        var abshodehBarcode = ""
        var title = "طلای آبشده (ذوب مرجوعی)"
        var status = MeltBatchEntity.STATUS_IN_MELTING
        var sourceItemIdsCsv = ""
        var sourceBarcodesSummary = ""
        var sourceItemCount = 0
        var inputGrossWeight = 0.0
        var inputStoneWeight = 0.0
        var inputNetWeight = 0.0
        var inputWeight750Eq = 0.0
        var weightedAvgPurchasePricePerGram = 0L
        var totalRawPurchaseValue = 0L
        var lostPurchaseWageTotal = 0L
        var lostAccessoriesTotal = 0L
        var lostStoneValueTotal = 0L
        var meltingFeeTotal = 0L
        var totalCostBasis = 0L
        var outputNetWeight = 0.0
        var outputCarat = 750
        var outputWeight750Eq = 0.0
        var weightDiff750Eq = 0.0
        var ingotCount = 1
        var ingotWeightsSummary = ""
        var assayNumber = ""
        var marketGoldPrice18kUsed = 0L
        var outputMarketValueTotal = 0L
        var weightChangeValueToman = 0L
        var totalValueDropToman = 0L
        var netMeltProfitOrLoss = 0L
        var sentAt = 0L
        var completedAt = 0L
        var notes = ""

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "abshodehFamilyId" -> abshodehFamilyId = nextLongOrDefault(reader, 0L)
                "abshodehBarcode" -> abshodehBarcode = nextStringOrDefault(reader, "")
                "title" -> title = nextStringOrDefault(reader, "طلای آبشده (ذوب مرجوعی)")
                "status" -> status = nextStringOrDefault(reader, MeltBatchEntity.STATUS_IN_MELTING)
                "sourceItemIdsCsv" -> sourceItemIdsCsv = nextStringOrDefault(reader, "")
                "sourceBarcodesSummary" -> sourceBarcodesSummary = nextStringOrDefault(reader, "")
                "sourceItemCount" -> sourceItemCount = nextIntOrDefault(reader, 0)
                "inputGrossWeight" -> inputGrossWeight = nextFiniteDoubleStrict(reader, "inputGrossWeight", 0.0, required = false)
                "inputStoneWeight" -> inputStoneWeight = nextFiniteDoubleStrict(reader, "inputStoneWeight", 0.0, required = false)
                "inputNetWeight" -> inputNetWeight = nextFiniteDoubleStrict(reader, "inputNetWeight", 0.0, required = false)
                "inputWeight750Eq" -> inputWeight750Eq = nextFiniteDoubleStrict(reader, "inputWeight750Eq", 0.0, required = false)
                "weightedAvgPurchasePricePerGram" -> weightedAvgPurchasePricePerGram = nextTomanStrict(reader, "weightedAvgPurchasePricePerGram", 0L, required = false)
                "totalRawPurchaseValue" -> totalRawPurchaseValue = nextTomanStrict(reader, "totalRawPurchaseValue", 0L, required = false)
                "lostPurchaseWageTotal" -> lostPurchaseWageTotal = nextTomanStrict(reader, "lostPurchaseWageTotal", 0L, required = false)
                "lostAccessoriesTotal" -> lostAccessoriesTotal = nextTomanStrict(reader, "lostAccessoriesTotal", 0L, required = false)
                "lostStoneValueTotal" -> lostStoneValueTotal = nextTomanStrict(reader, "lostStoneValueTotal", 0L, required = false)
                "meltingFeeTotal" -> meltingFeeTotal = nextTomanStrict(reader, "meltingFeeTotal", 0L, required = false)
                "totalCostBasis" -> totalCostBasis = nextTomanStrict(reader, "totalCostBasis", 0L, required = false)
                "outputNetWeight" -> outputNetWeight = nextFiniteDoubleStrict(reader, "outputNetWeight", 0.0, required = false)
                "outputCarat" -> outputCarat = nextIntOrDefault(reader, 750)
                "outputWeight750Eq" -> outputWeight750Eq = nextFiniteDoubleStrict(reader, "outputWeight750Eq", 0.0, required = false)
                "weightDiff750Eq" -> weightDiff750Eq = nextFiniteDoubleStrict(reader, "weightDiff750Eq", 0.0, required = false)
                "ingotCount" -> ingotCount = nextIntOrDefault(reader, 1)
                "ingotWeightsSummary" -> ingotWeightsSummary = nextStringOrDefault(reader, "")
                "assayNumber" -> assayNumber = nextStringOrDefault(reader, "")
                "marketGoldPrice18kUsed" -> marketGoldPrice18kUsed = nextTomanStrict(reader, "marketGoldPrice18kUsed", 0L, required = false)
                "outputMarketValueTotal" -> outputMarketValueTotal = nextTomanStrict(reader, "outputMarketValueTotal", 0L, required = false)
                "weightChangeValueToman" -> weightChangeValueToman = nextTomanStrict(reader, "weightChangeValueToman", 0L, required = false)
                "totalValueDropToman" -> totalValueDropToman = nextTomanStrict(reader, "totalValueDropToman", 0L, required = false)
                "netMeltProfitOrLoss" -> netMeltProfitOrLoss = nextTomanStrict(reader, "netMeltProfitOrLoss", 0L, required = false)
                "sentAt" -> sentAt = nextLongOrDefault(reader, 0L)
                "completedAt" -> completedAt = nextLongOrDefault(reader, 0L)
                "notes" -> notes = nextStringOrDefault(reader, "")
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        return MeltBatchEntity(
            id = id,
            abshodehFamilyId = abshodehFamilyId,
            abshodehBarcode = abshodehBarcode,
            title = title,
            status = status,
            sourceItemIdsCsv = sourceItemIdsCsv,
            sourceBarcodesSummary = sourceBarcodesSummary,
            sourceItemCount = sourceItemCount,
            inputGrossWeight = inputGrossWeight,
            inputStoneWeight = inputStoneWeight,
            inputNetWeight = inputNetWeight,
            inputWeight750Eq = inputWeight750Eq,
            weightedAvgPurchasePricePerGram = weightedAvgPurchasePricePerGram,
            totalRawPurchaseValue = totalRawPurchaseValue,
            lostPurchaseWageTotal = lostPurchaseWageTotal,
            lostAccessoriesTotal = lostAccessoriesTotal,
            lostStoneValueTotal = lostStoneValueTotal,
            meltingFeeTotal = meltingFeeTotal,
            totalCostBasis = totalCostBasis,
            outputNetWeight = outputNetWeight,
            outputCarat = outputCarat,
            outputWeight750Eq = outputWeight750Eq,
            weightDiff750Eq = weightDiff750Eq,
            ingotCount = ingotCount,
            ingotWeightsSummary = ingotWeightsSummary,
            assayNumber = assayNumber,
            marketGoldPrice18kUsed = marketGoldPrice18kUsed,
            outputMarketValueTotal = outputMarketValueTotal,
            weightChangeValueToman = weightChangeValueToman,
            totalValueDropToman = totalValueDropToman,
            netMeltProfitOrLoss = netMeltProfitOrLoss,
            sentAt = sentAt,
            completedAt = completedAt,
            notes = notes
        )
    }

    internal fun readCheque(reader: JsonReader): ChequeEntity {
        val now = System.currentTimeMillis()
        var id = 0L
        var type = ChequeEntity.TYPE_RECEIVABLE
        var chequeNumber = ""
        var bankName = ""
        var accountHolder = ""
        var amount = 0L
        var hasAmount = false
        var issueDateShamsi = ""
        var dueDateShamsi = ""
        var dueTimestamp = 0L
        var status = ChequeEntity.STATUS_IN_PROGRESS
        var hasAlarm = true
        var alarmDaysBefore = 1
        var description = ""
        var registeredDateShamsi = ""
        var createdAt = now

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "type" -> type = nextStringOrDefault(reader, ChequeEntity.TYPE_RECEIVABLE)
                "chequeNumber" -> chequeNumber = nextStringOrDefault(reader, "")
                "bankName" -> bankName = nextStringOrDefault(reader, "")
                "accountHolder" -> accountHolder = nextStringOrDefault(reader, "")
                "amount" -> {
                    amount = nextTomanStrict(reader, "amount", 0L, required = true)
                    hasAmount = true
                }
                "issueDateShamsi" -> issueDateShamsi = nextStringOrDefault(reader, "")
                "dueDateShamsi" -> dueDateShamsi = nextStringOrDefault(reader, "")
                "dueTimestamp" -> dueTimestamp = nextLongOrDefault(reader, 0L)
                "status" -> status = nextStringOrDefault(reader, ChequeEntity.STATUS_IN_PROGRESS)
                "hasAlarm" -> hasAlarm = nextBooleanOrDefault(reader, true)
                "alarmDaysBefore" -> alarmDaysBefore = nextIntOrDefault(reader, 1)
                "description" -> description = nextStringOrDefault(reader, "")
                "registeredDateShamsi" -> registeredDateShamsi = nextStringOrDefault(reader, "")
                "createdAt" -> createdAt = nextLongOrDefault(reader, now)
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (!hasAmount) {
            throw IllegalArgumentException("فیلد الزامی amount در داده‌های مالی وجود ندارد یا خالی است.")
        }

        return ChequeEntity(
            id = id,
            type = type,
            chequeNumber = chequeNumber,
            bankName = bankName,
            accountHolder = accountHolder,
            amount = amount,
            issueDateShamsi = issueDateShamsi,
            dueDateShamsi = dueDateShamsi,
            dueTimestamp = dueTimestamp,
            status = status,
            hasAlarm = hasAlarm,
            alarmDaysBefore = alarmDaysBefore,
            description = description,
            registeredDateShamsi = registeredDateShamsi,
            createdAt = createdAt
        )
    }

    internal fun readPriceAlert(reader: JsonReader): PriceAlertEntity {
        val now = System.currentTimeMillis()
        var id = 0L
        var symbolKey = ""
        var symbolTitle = ""
        var targetPrice = 0.0
        var hasTargetPrice = false
        var conditionType = "ABOVE"
        var validityDurationHours = 0
        var createdAt = now
        var expiresAt = 0L
        var isEnabled = true
        var isTriggered = false
        var triggeredAtRaw = -1L
        var lastTriggeredPriceRaw = -1.0
        var note = ""

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "symbolKey" -> symbolKey = nextStringOrDefault(reader, "")
                "symbolTitle" -> symbolTitle = nextStringOrDefault(reader, "")
                "targetPrice" -> {
                    targetPrice = nextFiniteDoubleStrict(reader, "targetPrice", 0.0, required = true)
                    hasTargetPrice = true
                }
                "conditionType" -> conditionType = nextStringOrDefault(reader, "ABOVE")
                "validityDurationHours" -> validityDurationHours = nextIntOrDefault(reader, 0)
                "createdAt" -> createdAt = nextLongOrDefault(reader, now)
                "expiresAt" -> expiresAt = nextLongOrDefault(reader, 0L)
                "isEnabled" -> isEnabled = nextBooleanOrDefault(reader, true)
                "isTriggered" -> isTriggered = nextBooleanOrDefault(reader, false)
                "triggeredAt" -> triggeredAtRaw = nextLongOrDefault(reader, -1L)
                "lastTriggeredPrice" -> {
                    lastTriggeredPriceRaw = if (reader.peek() == JsonToken.NULL) {
                        reader.nextNull()
                        -1.0
                    } else {
                        nextFiniteDoubleStrict(reader, "lastTriggeredPrice", -1.0, required = false)
                    }
                }
                "note" -> note = nextStringOrDefault(reader, "")
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        if (!hasTargetPrice) {
            throw IllegalArgumentException("فیلد الزامی targetPrice در داده‌های مالی وجود ندارد یا خالی است.")
        }

        return PriceAlertEntity(
            id = id,
            symbolKey = symbolKey,
            symbolTitle = symbolTitle,
            targetPrice = targetPrice,
            conditionType = conditionType,
            validityDurationHours = validityDurationHours,
            createdAt = createdAt,
            expiresAt = expiresAt,
            isEnabled = isEnabled,
            isTriggered = isTriggered,
            triggeredAt = triggeredAtRaw.takeIf { it > 0L },
            lastTriggeredPrice = lastTriggeredPriceRaw.takeIf { it >= 0.0 },
            note = note
        )
    }

    internal fun readInventoryPartEvent(reader: JsonReader): InventoryPartEventEntity {
        val now = System.currentTimeMillis()
        var id = 0L
        var itemId = 0L
        var familyId = 0L
        var barcode = ""
        var itemTitle = ""
        var goldType = ""
        var eventType = ""
        var timestamp = now
        var fromLocation = ""
        var toLocation = ""
        var fromStatus = ""
        var toStatus = ""
        var quantityBefore = 0
        var quantityAfter = 0
        var weightBefore = 0.0
        var weightAfter = 0.0
        var carat = 0
        var assayNumber = ""
        var invoiceNumber = ""
        var relatedBatchId = 0L
        var affectedSerials = ""
        var changeSummary = ""
        var actorId = ""
        var actorName = ""
        var costBasisAllocated = 0L
        var costBasisStatus = ""

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextLongOrDefault(reader, 0L)
                "itemId" -> itemId = nextLongOrDefault(reader, 0L)
                "familyId" -> familyId = nextLongOrDefault(reader, 0L)
                "barcode" -> barcode = nextStringOrDefault(reader, "")
                "itemTitle" -> itemTitle = nextStringOrDefault(reader, "")
                "goldType" -> goldType = nextStringOrDefault(reader, "")
                "eventType" -> eventType = nextStringOrDefault(reader, "")
                "timestamp" -> timestamp = nextLongOrDefault(reader, now)
                "fromLocation" -> fromLocation = nextStringOrDefault(reader, "")
                "toLocation" -> toLocation = nextStringOrDefault(reader, "")
                "fromStatus" -> fromStatus = nextStringOrDefault(reader, "")
                "toStatus" -> toStatus = nextStringOrDefault(reader, "")
                "quantityBefore" -> quantityBefore = nextIntOrDefault(reader, 0)
                "quantityAfter" -> quantityAfter = nextIntOrDefault(reader, 0)
                "weightBefore" -> weightBefore = nextFiniteDoubleStrict(reader, "weightBefore", 0.0, required = false)
                "weightAfter" -> weightAfter = nextFiniteDoubleStrict(reader, "weightAfter", 0.0, required = false)
                "carat" -> carat = nextIntOrDefault(reader, 0)
                "assayNumber" -> assayNumber = nextStringOrDefault(reader, "")
                "invoiceNumber" -> invoiceNumber = nextStringOrDefault(reader, "")
                "relatedBatchId" -> relatedBatchId = nextLongOrDefault(reader, 0L)
                "affectedSerials" -> affectedSerials = nextStringOrDefault(reader, "")
                "changeSummary" -> changeSummary = nextStringOrDefault(reader, "")
                "actorId" -> actorId = nextStringOrDefault(reader, "")
                "actorName" -> actorName = nextStringOrDefault(reader, "")
                "costBasisAllocated" -> costBasisAllocated = nextTomanStrict(reader, "costBasisAllocated", 0L, required = false)
                "costBasisStatus" -> costBasisStatus = nextStringOrDefault(reader, "")
                else -> reader.skipValue()
            }
        }
        reader.endObject()

        return InventoryPartEventEntity(
            id = id,
            itemId = itemId,
            familyId = familyId,
            barcode = barcode,
            itemTitle = itemTitle,
            goldType = goldType,
            eventType = eventType,
            timestamp = timestamp,
            fromLocation = fromLocation,
            toLocation = toLocation,
            fromStatus = fromStatus,
            toStatus = toStatus,
            quantityBefore = quantityBefore,
            quantityAfter = quantityAfter,
            weightBefore = weightBefore,
            weightAfter = weightAfter,
            carat = carat,
            assayNumber = assayNumber,
            invoiceNumber = invoiceNumber,
            relatedBatchId = relatedBatchId,
            affectedSerials = affectedSerials,
            changeSummary = changeSummary,
            actorId = actorId,
            actorName = actorName,
            costBasisAllocated = costBasisAllocated,
            costBasisStatus = costBasisStatus
        )
    }

    private fun readStoreSettings(reader: JsonReader): DataBackupManager.StoreBackupSettings {
        var storeName = ""
        var storePhone = ""
        var storeAddress = ""
        var isSellerProfileEnabled = true
        var isSellerMode = false
        var logoBase64 = ""
        val banks = ArrayList<SellerBankAccount>()
        val posList = ArrayList<SellerPosDevice>()
        val discounts = ArrayList<Double>()
        var lpCfg: LabelPrintConfig? = null
        val cats = ArrayList<String>()

        expectBeginObject(reader)
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "storeName" -> storeName = nextStringOrDefault(reader, "")
                "storePhone" -> storePhone = nextStringOrDefault(reader, "")
                "storeAddress" -> storeAddress = nextStringOrDefault(reader, "")
                "isSellerProfileEnabled" -> isSellerProfileEnabled = nextBooleanOrDefault(reader, true)
                "isSellerMode" -> isSellerMode = nextBooleanOrDefault(reader, false)
                "logoBase64" -> logoBase64 = nextStringOrDefault(reader, "")
                "bankAccounts" -> readArrayOrSkipNull(reader) {
                    while (reader.hasNext()) {
                        var id = UUID.randomUUID().toString()
                        var bankName = ""
                        var accountOwner = ""
                        var accountNumber = ""
                        var cardNumber = ""
                        var shabaNumber = ""
                        var isDefault = false
                        var entryType = ""
                        expectBeginObject(reader)
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "id" -> id = nextStringOrDefault(reader, id)
                                "bankName" -> bankName = nextStringOrDefault(reader, "")
                                "accountOwner" -> accountOwner = nextStringOrDefault(reader, "")
                                "accountNumber" -> accountNumber = nextStringOrDefault(reader, "")
                                "cardNumber" -> cardNumber = nextStringOrDefault(reader, "")
                                "shabaNumber" -> shabaNumber = nextStringOrDefault(reader, "")
                                "isDefault" -> isDefault = nextBooleanOrDefault(reader, false)
                                "entryType" -> entryType = nextStringOrDefault(reader, "")
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        banks.add(
                            SellerBankAccount(
                                id = id,
                                bankName = bankName,
                                accountOwner = accountOwner,
                                accountNumber = accountNumber,
                                cardNumber = cardNumber,
                                shabaNumber = shabaNumber,
                                isDefault = isDefault,
                                entryType = entryType
                            )
                        )
                    }
                }
                "posDevices" -> readArrayOrSkipNull(reader) {
                    while (reader.hasNext()) {
                        var id = UUID.randomUUID().toString()
                        var name = ""
                        var terminalNumber = ""
                        var isDefault = false
                        expectBeginObject(reader)
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "id" -> id = nextStringOrDefault(reader, id)
                                "name" -> name = nextStringOrDefault(reader, "")
                                "terminalNumber" -> terminalNumber = nextStringOrDefault(reader, "")
                                "isDefault" -> isDefault = nextBooleanOrDefault(reader, false)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        posList.add(SellerPosDevice(id = id, name = name, terminalNumber = terminalNumber, isDefault = isDefault))
                    }
                }
                "discountPresets" -> readArrayOrSkipNull(reader) {
                    while (reader.hasNext()) {
                        val v = nextDoubleLenientOrDefault(reader, 0.0)
                        if (v > 0.0) discounts.add(v)
                    }
                }
                "labelPrintConfig" -> {
                    lpCfg = if (reader.peek() == JsonToken.NULL) {
                        reader.nextNull(); null
                    } else {
                        var labelTypeId = LabelType.BUTTERFLY.id
                        var defaultCopies = 1
                        var defaultRotation = 0.0
                        var showStoreName = true
                        var customStoreName = ""
                        var showWage = true
                        var showBrandWatermark = true
                        var verticalAlignmentId = LabelVerticalAlignment.CENTER.id
                        var verticalOffsetMm = 0.0
                        var showOuterBorders = true
                        var horizontalOffsetMm = 0.0
                        var butterflyMiddleGapMm = 35
                        expectBeginObject(reader)
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "labelTypeId" -> labelTypeId = nextStringOrDefault(reader, labelTypeId)
                                "defaultCopies" -> defaultCopies = nextIntOrDefault(reader, 1)
                                "defaultRotation" -> defaultRotation = nextDoubleLenientOrDefault(reader, 0.0)
                                "showStoreName" -> showStoreName = nextBooleanOrDefault(reader, true)
                                "customStoreName" -> customStoreName = nextStringOrDefault(reader, "")
                                "showWage" -> showWage = nextBooleanOrDefault(reader, true)
                                "showBrandWatermark" -> showBrandWatermark = nextBooleanOrDefault(reader, true)
                                "verticalAlignmentId" -> verticalAlignmentId = nextStringOrDefault(reader, verticalAlignmentId)
                                "verticalOffsetMm" -> verticalOffsetMm = nextDoubleLenientOrDefault(reader, 0.0)
                                "showOuterBorders" -> showOuterBorders = nextBooleanOrDefault(reader, true)
                                "horizontalOffsetMm" -> horizontalOffsetMm = nextDoubleLenientOrDefault(reader, 0.0)
                                "butterflyMiddleGapMm" -> butterflyMiddleGapMm = nextIntOrDefault(reader, 35)
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        LabelPrintConfig(
                            labelType = LabelType.fromId(labelTypeId),
                            defaultCopies = defaultCopies.coerceIn(1, 99),
                            defaultRotation = defaultRotation.toFloat(),
                            showStoreName = showStoreName,
                            customStoreName = customStoreName,
                            showWage = showWage,
                            showBrandWatermark = showBrandWatermark,
                            verticalAlignment = LabelVerticalAlignment.fromId(verticalAlignmentId),
                            verticalOffsetMm = verticalOffsetMm.toFloat().coerceIn(-5f, 5f),
                            showOuterBorders = showOuterBorders,
                            horizontalOffsetMm = horizontalOffsetMm.toFloat().coerceIn(-10f, 10f),
                            butterflyMiddleGapMm = butterflyMiddleGapMm.coerceIn(10, 65)
                        )
                    }
                }
                "inventoryCategories" -> readArrayOrSkipNull(reader) {
                    while (reader.hasNext()) {
                        val c = nextStringOrDefault(reader, "").trim()
                        if (c.isNotBlank()) cats.add(c)
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return DataBackupManager.StoreBackupSettings(
            storeName = storeName,
            storePhone = storePhone,
            storeAddress = storeAddress,
            isSellerProfileEnabled = isSellerProfileEnabled,
            isSellerMode = isSellerMode,
            logoBase64 = logoBase64,
            bankAccounts = banks,
            posDevices = posList,
            discountPresets = discounts,
            labelPrintConfig = lpCfg,
            inventoryCategories = cats
        )
    }

    // =========================================================================
    // توابع پایه خوانش سخت‌گیرانه مقادیر عددی و مالی از JsonReader
    // =========================================================================

    private fun nextTomanStrict(reader: JsonReader, key: String, defaultValue: Long, required: Boolean): Long {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                if (required) throw IllegalArgumentException("فیلد الزامی $key در داده‌های مالی خالی است.")
                defaultValue
            }
            JsonToken.NUMBER -> {
                val raw = reader.nextString()
                if (raw.indexOf('.') < 0 && raw.indexOf('e') < 0 && raw.indexOf('E') < 0) {
                    raw.toLongOrNull() ?: parseBigDecimalToman(raw, key)
                } else {
                    parseBigDecimalToman(raw, key)
                }
            }
            JsonToken.STRING -> {
                val trimmed = reader.nextString().trim()
                if (trimmed.isEmpty()) {
                    throw IllegalArgumentException("مقدار فیلد $key در داده‌های مالی خالی است.")
                }
                parseBigDecimalToman(PersianFormatters.normalizeToEnglishDigits(trimmed), key)
            }
            else -> {
                reader.skipValue()
                throw IllegalArgumentException("نوع داده نامعتبر برای فیلد $key")
            }
        }
    }

    private fun parseBigDecimalToman(raw: String, key: String): Long {
        return try {
            MoneyMath.toToman(BigDecimal(raw))
        } catch (_: Exception) {
            throw IllegalArgumentException("مقدار نامعتبر برای فیلد $key: $raw")
        }
    }

    private fun nextFiniteDoubleStrict(reader: JsonReader, key: String, defaultValue: Double, required: Boolean): Double {
        return when (reader.peek()) {
            JsonToken.NULL -> {
                reader.nextNull()
                if (required) throw IllegalArgumentException("فیلد الزامی $key در داده‌های مالی خالی است.")
                defaultValue
            }
            JsonToken.NUMBER -> {
                val d = reader.nextDouble()
                if (!d.isFinite()) throw IllegalArgumentException("مقدار غیرعددی (NaN/Infinity) برای فیلد $key")
                d
            }
            JsonToken.STRING -> {
                val trimmed = reader.nextString().trim()
                if (trimmed.isEmpty()) {
                    throw IllegalArgumentException("مقدار فیلد $key در داده‌های مالی خالی است.")
                }
                val parsed = PersianFormatters.normalizeToEnglishDigits(trimmed).toDoubleOrNull()
                if (parsed == null || !parsed.isFinite()) {
                    throw IllegalArgumentException("مقدار نامعتبر برای فیلد $key: $trimmed")
                }
                parsed
            }
            else -> {
                reader.skipValue()
                throw IllegalArgumentException("نوع داده نامعتبر برای فیلد $key")
            }
        }
    }

    private fun nextDoubleLenientOrDefault(reader: JsonReader, defaultValue: Double): Double {
        return when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); defaultValue }
            JsonToken.NUMBER -> runCatching { reader.nextDouble() }.getOrDefault(defaultValue)
            JsonToken.STRING -> reader.nextString().trim().toDoubleOrNull() ?: defaultValue
            else -> { reader.skipValue(); defaultValue }
        }
    }

    private fun nextStringOrDefault(reader: JsonReader, defaultValue: String): String {
        return when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); defaultValue }
            JsonToken.STRING, JsonToken.NUMBER -> reader.nextString()
            JsonToken.BOOLEAN -> reader.nextBoolean().toString()
            else -> { reader.skipValue(); defaultValue }
        }
    }

    private fun nextLongOrDefault(reader: JsonReader, defaultValue: Long): Long {
        return when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); defaultValue }
            JsonToken.NUMBER -> {
                val raw = reader.nextString()
                raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong() ?: defaultValue
            }
            JsonToken.STRING -> {
                val raw = reader.nextString().trim()
                raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong() ?: defaultValue
            }
            else -> { reader.skipValue(); defaultValue }
        }
    }

    private fun nextIntOrDefault(reader: JsonReader, defaultValue: Int): Int {
        return when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); defaultValue }
            JsonToken.NUMBER -> {
                val raw = reader.nextString()
                raw.toIntOrNull() ?: raw.toDoubleOrNull()?.toInt() ?: defaultValue
            }
            JsonToken.STRING -> {
                val raw = reader.nextString().trim()
                raw.toIntOrNull() ?: raw.toDoubleOrNull()?.toInt() ?: defaultValue
            }
            else -> { reader.skipValue(); defaultValue }
        }
    }

    private fun nextBooleanOrDefault(reader: JsonReader, defaultValue: Boolean): Boolean {
        return when (reader.peek()) {
            JsonToken.NULL -> { reader.nextNull(); defaultValue }
            JsonToken.BOOLEAN -> reader.nextBoolean()
            JsonToken.STRING -> {
                val s = reader.nextString().trim()
                when {
                    s.equals("true", ignoreCase = true) -> true
                    s.equals("false", ignoreCase = true) -> false
                    else -> defaultValue
                }
            }
            JsonToken.NUMBER -> reader.nextInt() != 0
            else -> { reader.skipValue(); defaultValue }
        }
    }
}
