package com.example.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.JsonWriter
import android.util.Log
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.core.content.FileProvider
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.preferences.LabelPrintConfig
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.StringWriter
import java.nio.charset.StandardCharsets

/**
 * مدیریت یکپارچه تهیه و بازیابی فایل پشتیبان (Backup & Restore)
 * شامل فاکتورها، مشتریان، اعتبارات خرید، انبار، ذوب و ری‌گیری، چک‌ها، هشدار قیمت و تنظیمات فروشگاه/چاپ لیبل در یک فایل واحد JSON
 */
object DataBackupManager {

    private const val BACKUP_TYPE = "ZARNEGAR_UNIFIED_BACKUP"
    private const val CURRENT_BACKUP_VERSION = 4

    data class StoreBackupSettings(
        val storeName: String = "",
        val storePhone: String = "",
        val storeAddress: String = "",
        val isSellerProfileEnabled: Boolean = true,
        val isSellerMode: Boolean = false,
        val logoBase64: String = "",
        val bankAccounts: List<SellerBankAccount> = emptyList(),
        val posDevices: List<SellerPosDevice> = emptyList(),
        val discountPresets: List<Double> = emptyList(),
        val labelPrintConfig: LabelPrintConfig? = null,
        val inventoryCategories: List<String> = emptyList()
    )

    data class BackupSummary(
        val version: Int,
        val createdAtShamsi: String,
        val timestamp: Long,
        val customersCount: Int,
        val invoicesCount: Int,
        val inventoryCount: Int,
        val customerCreditsCount: Int,
        val meltBatchesCount: Int,
        val chequesCount: Int,
        val priceAlertsCount: Int,
        val storeSettings: StoreBackupSettings? = null,
        val referencedImageRefs: Set<String> = emptySet(),
        val inventoryPartEventsCount: Int = 0
    ) {
        val totalRecords: Int
            get() = customersCount + invoicesCount + inventoryCount +
                customerCreditsCount + meltBatchesCount + chequesCount + priceAlertsCount +
                inventoryPartEventsCount
    }

    data class BackupPayload(
        val version: Int,
        val createdAtShamsi: String,
        val timestamp: Long,
        val customers: List<CustomerEntity>,
        val invoices: List<SalesInvoiceEntity>,
        val inventory: List<GoldItemEntity> = emptyList(),
        val customerCredits: List<CustomerCreditEntity> = emptyList(),
        val meltBatches: List<MeltBatchEntity> = emptyList(),
        val cheques: List<ChequeEntity> = emptyList(),
        val priceAlerts: List<PriceAlertEntity> = emptyList(),
        val storeSettings: StoreBackupSettings? = null,
        val inventoryPartEvents: List<InventoryPartEventEntity> = emptyList()
    ) {
        fun toSummary(referencedImageRefs: Set<String> = emptySet()): BackupSummary = BackupSummary(
            version = version,
            createdAtShamsi = createdAtShamsi,
            timestamp = timestamp,
            customersCount = customers.size,
            invoicesCount = invoices.size,
            inventoryCount = inventory.size,
            customerCreditsCount = customerCredits.size,
            meltBatchesCount = meltBatches.size,
            chequesCount = cheques.size,
            priceAlertsCount = priceAlerts.size,
            storeSettings = storeSettings,
            referencedImageRefs = referencedImageRefs,
            inventoryPartEventsCount = inventoryPartEvents.size
        )
    }

    /**
     * تولید متن JSON فشرده و جریانی با [JsonWriter] بدون ساخت درخت DOM (`JSONObject`/`JSONArray`)
     * حاوی کلیه اطلاعات فروشگاه، انبار، ذوب، چک‌ها و تنظیمات.
     */
    fun createBackupJson(
        customers: List<CustomerEntity>,
        invoices: List<SalesInvoiceEntity>,
        inventory: List<GoldItemEntity> = emptyList(),
        customerCredits: List<CustomerCreditEntity> = emptyList(),
        meltBatches: List<MeltBatchEntity> = emptyList(),
        cheques: List<ChequeEntity> = emptyList(),
        priceAlerts: List<PriceAlertEntity> = emptyList(),
        storeSettings: StoreBackupSettings? = null,
        inventoryPartEvents: List<InventoryPartEventEntity> = emptyList()
    ): String {
        val now = System.currentTimeMillis()
        val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
        val shamsiDateStr = PersianFormatters.formatShamsiDate(jalali, "/")
        val source = BackupJsonStreamWriter.ListBackupSource(
            customers = customers,
            invoices = invoices,
            inventory = inventory,
            customerCredits = customerCredits,
            meltBatches = meltBatches,
            cheques = cheques,
            priceAlerts = priceAlerts,
            storeSettings = storeSettings,
            inventoryPartEvents = inventoryPartEvents
        )
        val sw = StringWriter(16 * 1024)
        JsonWriter(sw).use { writer ->
            writer.setIndent("")
            runBlocking {
                BackupJsonStreamWriter.writeBackupJsonBody(
                    writer = writer,
                    source = source,
                    now = now,
                    shamsiDateStr = shamsiDateStr
                )
            }
            writer.flush()
        }
        return sw.toString()
    }

    /**
     * پیاده‌سازی مرجع DOM قبلی (با Pretty-Print دو فاصله‌ای) صرفاً جهت تست‌های هم‌ارزی داده (Data Equivalence)
     * و آزمایش سازگاری با فرمت قدیمی‌تر. در مسیر تولید برنامه استفاده نمی‌شود.
     */
    @VisibleForTesting
    internal fun createBackupJsonLegacyDomForTest(
        customers: List<CustomerEntity>,
        invoices: List<SalesInvoiceEntity>,
        inventory: List<GoldItemEntity> = emptyList(),
        customerCredits: List<CustomerCreditEntity> = emptyList(),
        meltBatches: List<MeltBatchEntity> = emptyList(),
        cheques: List<ChequeEntity> = emptyList(),
        priceAlerts: List<PriceAlertEntity> = emptyList(),
        storeSettings: StoreBackupSettings? = null
    ): String {
        val root = JSONObject()
        val now = System.currentTimeMillis()
        val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
        val shamsiDateStr = PersianFormatters.formatShamsiDate(jalali, "/")

        root.put("app", "Zarnegar")
        root.put("appNameFa", "سامانه زرنگر")
        root.put("backupType", BACKUP_TYPE)
        root.put("version", CURRENT_BACKUP_VERSION)
        root.put("timestamp", now)
        root.put("createdAtShamsi", shamsiDateStr)
        root.put("customersCount", customers.size)
        root.put("invoicesCount", invoices.size)
        root.put("inventoryCount", inventory.size)
        root.put("customerCreditsCount", customerCredits.size)
        root.put("meltBatchesCount", meltBatches.size)
        root.put("chequesCount", cheques.size)
        root.put("priceAlertsCount", priceAlerts.size)

        val customersArray = JSONArray()
        for (c in customers) {
            val obj = JSONObject()
            obj.put("id", c.id)
            obj.put("name", c.name)
            obj.put("phone", c.phone)
            obj.put("createdAt", c.createdAt)
            obj.put("totalPurchasesCount", c.totalPurchasesCount)
            obj.put("totalPurchasesAmount", c.totalPurchasesAmount)
            obj.put("bankAccountsJson", c.bankAccountsJson)
            customersArray.put(obj)
        }
        root.put("customers", customersArray)

        val invoicesArray = JSONArray()
        for (inv in invoices) {
            val obj = JSONObject()
            obj.put("id", inv.id)
            obj.put("invoiceNumber", inv.invoiceNumber)
            obj.put("dateShamsi", inv.dateShamsi)
            obj.put("timestamp", inv.timestamp)
            obj.put("customerId", inv.customerId)
            obj.put("customerName", inv.customerName)
            obj.put("customerPhone", inv.customerPhone)
            obj.put("itemTitle", inv.itemTitle)
            obj.put("goldType", inv.goldType)
            obj.put("carat", inv.carat)
            obj.put("grossWeight", inv.grossWeight)
            obj.put("stoneDeductionWeight", inv.stoneDeductionWeight)
            obj.put("netGoldWeight", inv.netGoldWeight)
            obj.put("pricePerGram", inv.pricePerGram)
            obj.put("mesghalPrice", inv.mesghalPrice)
            obj.put("wagePercent", inv.wagePercent)
            obj.put("wageAmount", inv.wageAmount)
            obj.put("profitPercent", inv.profitPercent)
            obj.put("profitAmount", inv.profitAmount)
            obj.put("taxPercent", inv.taxPercent)
            obj.put("taxAmount", inv.taxAmount)
            obj.put("accessoriesPrice", inv.accessoriesPrice)
            obj.put("discountAmount", inv.discountAmount)
            obj.put("finalPrice", inv.finalPrice)
            obj.put("notes", inv.notes)
            obj.put("paymentMethod", inv.paymentMethod)
            obj.put("installmentPrepaymentMethod", inv.installmentPrepaymentMethod)
            obj.put("paidAmount", inv.paidAmount)
            obj.put("remainingAmount", inv.remainingAmount)
            obj.put("isSettled", inv.isSettled)
            obj.put("dueDateShamsi", inv.dueDateShamsi)
            obj.put("dueTimestamp", inv.dueTimestamp)
            obj.put("hasDueReminder", inv.hasDueReminder)
            obj.put("bankAccountInfo", inv.bankAccountInfo)
            obj.put("itemsJson", inv.itemsJson)
            obj.put("installmentsJson", inv.installmentsJson)
            obj.put("invoiceType", inv.invoiceType)
            obj.put("isVoided", inv.isVoided)
            obj.put("voidReason", inv.voidReason)
            obj.put("voidTimestamp", inv.voidTimestamp)
            obj.put("returnedItemsJson", inv.returnedItemsJson)
            obj.put("refundReceiptJson", inv.refundReceiptJson)
            obj.put("appliedCreditId", inv.appliedCreditId)
            obj.put("appliedCreditAmount", inv.appliedCreditAmount)
            obj.put("appliedCreditDetailsJson", inv.appliedCreditDetailsJson)
            obj.put("creditRefundToCustomerAmount", inv.creditRefundToCustomerAmount)
            obj.put("creditRefundToCustomerMethod", inv.creditRefundToCustomerMethod)
            obj.put("creditRefundToCustomerInfo", inv.creditRefundToCustomerInfo)
            obj.put("replacedByInvoiceNumber", inv.replacedByInvoiceNumber)
            obj.put("replacesInvoiceNumber", inv.replacesInvoiceNumber)
            invoicesArray.put(obj)
        }
        root.put("invoices", invoicesArray)

        val inventoryArray = JSONArray()
        for (item in inventory) {
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("parentId", item.parentId)
            obj.put("barcode", item.barcode)
            obj.put("title", item.title)
            obj.put("goldType", item.goldType)
            obj.put("weight", item.weight)
            obj.put("carat", item.carat)
            obj.put("stoneWeight", item.stoneWeight)
            obj.put("netWeight", item.netWeight)
            obj.put("wagePercent", item.wagePercent)
            obj.put("wageAmount", item.wageAmount)
            obj.put("purchasePricePerGram", item.purchasePricePerGram)
            obj.put("status", item.status)
            obj.put("createdAt", item.createdAt)
            obj.put("soldTimestamp", item.soldTimestamp)
            obj.put("soldInvoiceNumber", item.soldInvoiceNumber)
            obj.put("notes", item.notes)
            obj.put("imageUri", item.imageUri)
            obj.put("profitPercent", item.profitPercent)
            obj.put("quantity", item.quantity)
            obj.put("accessories", item.accessories)
            obj.put("location", item.location)
            obj.put("meltingFee", item.meltingFee)
            obj.put("burnedExpense", item.burnedExpense)
            obj.put("assayNumber", item.assayNumber)
            obj.put("isActive", item.isActive)
            obj.put("serialBarcodes", item.serialBarcodes)
            obj.put("soldSerialBarcodes", item.soldSerialBarcodes)
            obj.put("purchaseWagePercent", item.purchaseWagePercent)
            obj.put("purchaseWageAmount", item.purchaseWageAmount)
            obj.put("purchaseTaxPercent", item.purchaseTaxPercent)
            obj.put("accessoriesAmount", item.accessoriesAmount)
            obj.put("initialQuantity", item.initialQuantity)
            obj.put("initialNetWeight", item.initialNetWeight)
            obj.put("initialCostBasis", item.initialCostBasis)
            obj.put("remainingCostBasis", item.remainingCostBasis)
            obj.put("costBasisStatus", item.costBasisStatus)
            inventoryArray.put(obj)
        }
        root.put("inventory", inventoryArray)

        val creditsArray = JSONArray()
        for (credit in customerCredits) {
            val obj = JSONObject()
            obj.put("id", credit.id)
            obj.put("customerId", credit.customerId)
            obj.put("customerName", credit.customerName)
            obj.put("customerPhone", credit.customerPhone)
            obj.put("sourceInvoiceId", credit.sourceInvoiceId)
            obj.put("sourceInvoiceNumber", credit.sourceInvoiceNumber)
            obj.put("sourceDateShamsi", credit.sourceDateShamsi)
            obj.put("sourceTimestamp", credit.sourceTimestamp)
            obj.put("returnedItemsJson", credit.returnedItemsJson)
            obj.put("originalAmount", credit.originalAmount)
            obj.put("usedAmount", credit.usedAmount)
            obj.put("originalNetWeight", credit.originalNetWeight)
            obj.put("originalPricePerGram", credit.originalPricePerGram)
            obj.put("notes", credit.notes)
            obj.put("status", credit.status)
            obj.put("consumedInvoiceId", credit.consumedInvoiceId)
            obj.put("consumedInvoiceNumber", credit.consumedInvoiceNumber)
            obj.put("consumedTimestamp", credit.consumedTimestamp)
            obj.put("consumedDateShamsi", credit.consumedDateShamsi)
            obj.put("todayGoldPrice18kUsed", credit.todayGoldPrice18kUsed)
            obj.put("revaluedCreditAmount", credit.revaluedCreditAmount)
            obj.put("newInvoiceFinalPrice", credit.newInvoiceFinalPrice)
            obj.put("settlementDirection", credit.settlementDirection)
            obj.put("netDifferenceAmount", credit.netDifferenceAmount)
            obj.put("refundToCustomerMethod", credit.refundToCustomerMethod)
            obj.put("refundToCustomerInfo", credit.refundToCustomerInfo)
            obj.put("creditKind", credit.creditKind)
            obj.put("originType", credit.originType)
            obj.put("manualPaymentMethod", credit.manualPaymentMethod)
            obj.put("createdAt", credit.createdAt)
            creditsArray.put(obj)
        }
        root.put("customerCredits", creditsArray)

        val meltBatchesArray = JSONArray()
        for (mb in meltBatches) {
            val obj = JSONObject()
            obj.put("id", mb.id)
            obj.put("abshodehFamilyId", mb.abshodehFamilyId)
            obj.put("abshodehBarcode", mb.abshodehBarcode)
            obj.put("title", mb.title)
            obj.put("status", mb.status)
            obj.put("sourceItemIdsCsv", mb.sourceItemIdsCsv)
            obj.put("sourceBarcodesSummary", mb.sourceBarcodesSummary)
            obj.put("sourceItemCount", mb.sourceItemCount)
            obj.put("inputGrossWeight", mb.inputGrossWeight)
            obj.put("inputStoneWeight", mb.inputStoneWeight)
            obj.put("inputNetWeight", mb.inputNetWeight)
            obj.put("inputWeight750Eq", mb.inputWeight750Eq)
            obj.put("weightedAvgPurchasePricePerGram", mb.weightedAvgPurchasePricePerGram)
            obj.put("totalRawPurchaseValue", mb.totalRawPurchaseValue)
            obj.put("lostPurchaseWageTotal", mb.lostPurchaseWageTotal)
            obj.put("lostAccessoriesTotal", mb.lostAccessoriesTotal)
            obj.put("lostStoneValueTotal", mb.lostStoneValueTotal)
            obj.put("meltingFeeTotal", mb.meltingFeeTotal)
            obj.put("totalCostBasis", mb.totalCostBasis)
            obj.put("outputNetWeight", mb.outputNetWeight)
            obj.put("outputCarat", mb.outputCarat)
            obj.put("outputWeight750Eq", mb.outputWeight750Eq)
            obj.put("weightDiff750Eq", mb.weightDiff750Eq)
            obj.put("ingotCount", mb.ingotCount)
            obj.put("ingotWeightsSummary", mb.ingotWeightsSummary)
            obj.put("assayNumber", mb.assayNumber)
            obj.put("marketGoldPrice18kUsed", mb.marketGoldPrice18kUsed)
            obj.put("outputMarketValueTotal", mb.outputMarketValueTotal)
            obj.put("weightChangeValueToman", mb.weightChangeValueToman)
            obj.put("totalValueDropToman", mb.totalValueDropToman)
            obj.put("netMeltProfitOrLoss", mb.netMeltProfitOrLoss)
            obj.put("sentAt", mb.sentAt)
            obj.put("completedAt", mb.completedAt)
            obj.put("notes", mb.notes)
            meltBatchesArray.put(obj)
        }
        root.put("meltBatches", meltBatchesArray)

        val chequesArray = JSONArray()
        for (ch in cheques) {
            val obj = JSONObject()
            obj.put("id", ch.id)
            obj.put("type", ch.type)
            obj.put("chequeNumber", ch.chequeNumber)
            obj.put("bankName", ch.bankName)
            obj.put("accountHolder", ch.accountHolder)
            obj.put("amount", ch.amount)
            obj.put("issueDateShamsi", ch.issueDateShamsi)
            obj.put("dueDateShamsi", ch.dueDateShamsi)
            obj.put("dueTimestamp", ch.dueTimestamp)
            obj.put("status", ch.status)
            obj.put("hasAlarm", ch.hasAlarm)
            obj.put("alarmDaysBefore", ch.alarmDaysBefore)
            obj.put("description", ch.description)
            obj.put("registeredDateShamsi", ch.registeredDateShamsi)
            obj.put("createdAt", ch.createdAt)
            chequesArray.put(obj)
        }
        root.put("cheques", chequesArray)

        val alertsArray = JSONArray()
        for (al in priceAlerts) {
            val obj = JSONObject()
            obj.put("id", al.id)
            obj.put("symbolKey", al.symbolKey)
            obj.put("symbolTitle", al.symbolTitle)
            obj.put("targetPrice", al.targetPrice)
            obj.put("conditionType", al.conditionType)
            obj.put("validityDurationHours", al.validityDurationHours)
            obj.put("createdAt", al.createdAt)
            obj.put("expiresAt", al.expiresAt)
            obj.put("isEnabled", al.isEnabled)
            obj.put("isTriggered", al.isTriggered)
            obj.put("triggeredAt", al.triggeredAt ?: -1L)
            obj.put("lastTriggeredPrice", al.lastTriggeredPrice ?: -1.0)
            obj.put("note", al.note)
            alertsArray.put(obj)
        }
        root.put("priceAlerts", alertsArray)

        if (storeSettings != null) {
            val settingsObj = JSONObject()
            settingsObj.put("storeName", storeSettings.storeName)
            settingsObj.put("storePhone", storeSettings.storePhone)
            settingsObj.put("storeAddress", storeSettings.storeAddress)
            settingsObj.put("isSellerProfileEnabled", storeSettings.isSellerProfileEnabled)
            settingsObj.put("isSellerMode", storeSettings.isSellerMode)
            settingsObj.put("logoBase64", storeSettings.logoBase64)

            val banksArr = JSONArray()
            storeSettings.bankAccounts.forEach { acc ->
                banksArr.put(JSONObject().apply {
                    put("id", acc.id)
                    put("bankName", acc.bankName)
                    put("accountOwner", acc.accountOwner)
                    put("accountNumber", acc.accountNumber)
                    put("cardNumber", acc.cardNumber)
                    put("shabaNumber", acc.shabaNumber)
                    put("isDefault", acc.isDefault)
                    put("entryType", acc.entryType)
                })
            }
            settingsObj.put("bankAccounts", banksArr)

            val posArr = JSONArray()
            storeSettings.posDevices.forEach { dev ->
                posArr.put(JSONObject().apply {
                    put("id", dev.id)
                    put("name", dev.name)
                    put("terminalNumber", dev.terminalNumber)
                    put("isDefault", dev.isDefault)
                })
            }
            settingsObj.put("posDevices", posArr)

            val discountsArr = JSONArray()
            storeSettings.discountPresets.forEach { discountsArr.put(it) }
            settingsObj.put("discountPresets", discountsArr)

            storeSettings.labelPrintConfig?.let { lp ->
                settingsObj.put("labelPrintConfig", JSONObject().apply {
                    put("labelTypeId", lp.labelType.id)
                    put("defaultCopies", lp.defaultCopies)
                    put("defaultRotation", lp.defaultRotation.toDouble())
                    put("showStoreName", lp.showStoreName)
                    put("customStoreName", lp.customStoreName)
                    put("showWage", lp.showWage)
                    put("showBrandWatermark", lp.showBrandWatermark)
                    put("verticalAlignmentId", lp.verticalAlignment.id)
                    put("verticalOffsetMm", lp.verticalOffsetMm.toDouble())
                    put("showOuterBorders", lp.showOuterBorders)
                    put("horizontalOffsetMm", lp.horizontalOffsetMm.toDouble())
                    put("butterflyMiddleGapMm", lp.butterflyMiddleGapMm)
                })
            }

            val catArr = JSONArray()
            storeSettings.inventoryCategories.forEach { catArr.put(it) }
            settingsObj.put("inventoryCategories", catArr)

            root.put("storeSettings", settingsObj)
        }

        return root.toString(2)
    }

    /**
     * اعتبارسنجی و خواندن جریانی داده‌ها از متن JSON فایل پشتیبان (بدون ساخت درخت DOM)
     */
    fun parseBackupJson(jsonString: String): Result<BackupPayload> {
        return try {
            Result.success(BackupJsonStreamReader.parsePayloadFromString(jsonString))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * اعتبارسنجی کامل ساختار، تراز حسابداری، روابط ارجاعی، مقادیر عددی و سلامت رشته‌های JSON پیش از پاک‌سازی یا درج در دیتابیس.
     * قوانین تک‌رکوردی و ارجاعی دقیقاً با [BackupRecordValidator] (مورد استفاده در مسیر Streaming) یکسان است.
     */
    fun validateBackupPayload(
        payload: BackupPayload,
        strictReferentialIntegrity: Boolean = true
    ) {
        if (payload.customers.isEmpty() &&
            payload.invoices.isEmpty() &&
            payload.inventory.isEmpty() &&
            payload.customerCredits.isEmpty() &&
            payload.meltBatches.isEmpty() &&
            payload.cheques.isEmpty() &&
            payload.priceAlerts.isEmpty() &&
            payload.inventoryPartEvents.isEmpty() &&
            payload.storeSettings == null
        ) {
            throw IllegalArgumentException("فایل پشتیبان فاقد اطلاعات معتبر است.")
        }

        val customerIds = BackupRecordValidator.PrimitiveLongSet(maxOf(16, payload.customers.size))
        payload.customers.forEachIndexed { idx, c ->
            if (c.id > 0L) customerIds.add(c.id)
            BackupRecordValidator.validateCustomer(c, idx + 1)
        }

        payload.inventory.forEachIndexed { idx, item ->
            BackupRecordValidator.validateInventoryItem(
                item = item,
                index1Based = idx + 1,
                validateImageRefsSafe = false,
                referencedImagesSink = null
            )
        }

        val validCreditIds = BackupRecordValidator.PrimitiveLongSet(maxOf(16, payload.customerCredits.size))
        payload.customerCredits.forEach { if (it.id > 0L) validCreditIds.add(it.id) }

        val validInvoiceIds = BackupRecordValidator.PrimitiveLongSet(maxOf(16, payload.invoices.size))
        val validInvoiceNumbers = HashSet<String>(maxOf(16, payload.invoices.size))
        payload.invoices.forEach { inv ->
            if (inv.id > 0L) validInvoiceIds.add(inv.id)
            val trimmed = inv.invoiceNumber.trim()
            if (trimmed.isNotBlank()) validInvoiceNumbers.add(trimmed)
        }

        payload.invoices.forEachIndexed { idx, inv ->
            val pending = BackupRecordValidator.validateInvoice(
                inv = inv,
                index1Based = idx + 1,
                validateImageRefsSafe = false,
                referencedImagesSink = null
            )
            if (strictReferentialIntegrity && pending != null) {
                BackupRecordValidator.validateInvoiceCrossRefs(
                    refs = pending,
                    customerIds = customerIds,
                    creditIds = validCreditIds,
                    invoiceIds = validInvoiceIds,
                    invoiceNumbers = validInvoiceNumbers
                )
            }
        }

        payload.customerCredits.forEachIndexed { idx, cr ->
            val pending = BackupRecordValidator.validateCustomerCredit(
                cr = cr,
                index1Based = idx + 1,
                validateImageRefsSafe = false,
                referencedImagesSink = null
            )
            if (strictReferentialIntegrity && pending != null) {
                BackupRecordValidator.validateCreditCrossRefs(
                    refs = pending,
                    customerIds = customerIds,
                    invoiceIds = validInvoiceIds
                )
            }
        }

        payload.meltBatches.forEachIndexed { idx, mb ->
            BackupRecordValidator.validateMeltBatch(mb, idx + 1)
        }

        payload.cheques.forEachIndexed { idx, ch ->
            BackupRecordValidator.validateCheque(ch, idx + 1)
        }

        payload.priceAlerts.forEachIndexed { idx, al ->
            BackupRecordValidator.validatePriceAlert(al, idx + 1)
        }

        payload.inventoryPartEvents.forEachIndexed { idx, ev ->
            BackupRecordValidator.validateInventoryPartEvent(ev, idx + 1)
        }
    }

    /**
     * ایجاد فایل پشتیبان در کش برنامه برای ارسال و اشتراک‌گذاری
     */
    fun createBackupFileForSharing(context: Context, jsonString: String): File {
        val backupDir = File(context.cacheDir, "backups")
        if (!backupDir.exists()) backupDir.mkdirs()

        val jalali = PersianFormatters.getShamsiDateDaysAgo(0)
        val compactDate = "${jalali.year}${jalali.month.toString().padStart(2, '0')}${jalali.day.toString().padStart(2, '0')}"
        val fileName = "پشتیبان_زرنگر_${compactDate}_${System.currentTimeMillis() % 100000}.json"
        val file = File(backupDir, fileName)

        FileOutputStream(file).use { fos ->
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.write(jsonString)
                writer.flush()
            }
        }
        return file
    }

    /**
     * اشتراک‌گذاری فایل پشتیبان از طریق اینتنت سیستم
     */
    fun shareBackupFile(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "فایل پشتیبان جامع سامانه زرنگر")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "فایل پشتیبان یکپارچه شامل فاکتورها، مشتریان، اعتبارات، انبار طلا، ذوب، چک‌ها و تنظیمات فروشگاه صادر شده از سامانه زرنگر."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "ارسال و اشتراک‌گذاری فایل پشتیبان")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "خطا در اشتراک‌گذاری: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * ذخیره متن فایل پشتیبان در آدرس انتخابی کاربر از طریق SAF
     */
    fun writeBackupToUri(context: Context, uri: Uri, jsonString: String): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                OutputStreamWriter(os, StandardCharsets.UTF_8).use { writer ->
                    writer.write(jsonString)
                    writer.flush()
                }
            }
            true
        } catch (e: Exception) {
            Log.e("DataBackupManager", "Failed to write backup to URI: ${e::class.java.simpleName}")
            false
        }
    }

    /**
     * خواندن متن فایل پشتیبان از آدرس انتخاب شده توسط کاربر از طریق SAF
     */
    fun readBackupFromUri(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            }
        } catch (e: Exception) {
            Log.e("DataBackupManager", "Failed to read backup from URI: ${e::class.java.simpleName}")
            null
        }
    }
}
