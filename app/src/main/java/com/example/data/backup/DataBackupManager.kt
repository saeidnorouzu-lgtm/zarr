package com.example.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.InvoiceInstallment
import com.example.data.model.RefundReceipt
import com.example.data.preferences.LabelPrintConfig
import com.example.data.preferences.LabelType
import com.example.data.preferences.LabelVerticalAlignment
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.data.util.MoneyMath
import com.example.ui.components.PersianFormatters
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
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
        val storeSettings: StoreBackupSettings? = null
    )

    /**
     * تولید متن فرمت‌شده JSON حاوی کلیه اطلاعات فروشگاه، انبار، ذوب، چک‌ها و تنظیمات
     */
    fun createBackupJson(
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

        // سریالایز مشتریان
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

        // سریالایز فاکتورها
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

        // سریالایز موجودی انبار طلا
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
            inventoryArray.put(obj)
        }
        root.put("inventory", inventoryArray)

        // سریالایز اعتبارات خرید مشتریان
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

        // سریالایز اسناد بوته‌های ذوب و ترازنامه ذوب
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

        // سریالایز چک‌های دریافتی و پرداختی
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

        // سریالایز هشدارهای قیمت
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

        // سریالایز تنظیمات فروشگاه، حساب‌های بانکی، کارتخوان‌ها، تخفیف‌ها، چاپ لیبل و دسته‌بندی‌های انبار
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
     * اعتبارسنجی و خواندن داده‌ها از متن JSON فایل پشتیبان
     */
    fun parseBackupJson(jsonString: String): Result<BackupPayload> {
        return try {
            val root = JSONObject(jsonString)

            // بررسی هویت فایل پشتیبان
            val hasZarnegarApp = root.optString("app", "").equals("Zarnegar", ignoreCase = true)
            val hasValidType = root.optString("backupType", "") == BACKUP_TYPE ||
                root.has("customers") ||
                root.has("invoices") ||
                root.has("inventory") ||
                root.has("cheques") ||
                root.has("meltBatches")

            if (!hasZarnegarApp && !hasValidType) {
                return Result.failure(IllegalArgumentException("فرمت فایل معتبر نیست و مربوط به پشتیبان زرنگر نمی‌باشد."))
            }

            val version = root.optInt("version", 1)
            val createdAtShamsi = root.optString("createdAtShamsi", "نامشخص")
            val timestamp = root.optLong("timestamp", System.currentTimeMillis())

            val customersList = mutableListOf<CustomerEntity>()
            if (root.has("customers")) {
                val arr = root.getJSONArray("customers")
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val customer = CustomerEntity(
                        id = obj.optLong("id", 0L),
                        name = obj.optString("name", "مشتری"),
                        phone = obj.optString("phone", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        totalPurchasesCount = obj.optInt("totalPurchasesCount", 0),
                        totalPurchasesAmount = MoneyMath.jsonToToman(obj, "totalPurchasesAmount", 0L, strict = true),
                        bankAccountsJson = obj.optString("bankAccountsJson", "")
                    )
                    customersList.add(customer)
                }
            }

            val invoicesList = mutableListOf<SalesInvoiceEntity>()
            if (root.has("invoices")) {
                val arr = root.getJSONArray("invoices")
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val invoice = SalesInvoiceEntity(
                        id = obj.optLong("id", 0L),
                        invoiceNumber = obj.optString("invoiceNumber", "INV-${System.currentTimeMillis()}"),
                        dateShamsi = obj.optString("dateShamsi", ""),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        customerId = obj.optLong("customerId", 0L),
                        customerName = obj.optString("customerName", "مشتری"),
                        customerPhone = obj.optString("customerPhone", ""),
                        itemTitle = obj.optString("itemTitle", "طلا"),
                        goldType = obj.optString("goldType", "GOLD"),
                        carat = obj.optInt("carat", 750),
                        grossWeight = MoneyMath.jsonToFiniteDouble(obj, "grossWeight", 0.0, strict = true),
                        stoneDeductionWeight = MoneyMath.jsonToFiniteDouble(obj, "stoneDeductionWeight", 0.0, strict = true),
                        netGoldWeight = MoneyMath.jsonToFiniteDouble(obj, "netGoldWeight", 0.0, strict = true),
                        pricePerGram = MoneyMath.jsonToToman(obj, "pricePerGram", 0L, strict = true),
                        mesghalPrice = MoneyMath.jsonToToman(obj, "mesghalPrice", 0L, strict = true),
                        wagePercent = MoneyMath.jsonToFiniteDouble(obj, "wagePercent", 0.0, strict = true),
                        wageAmount = MoneyMath.jsonToToman(obj, "wageAmount", 0L, strict = true),
                        profitPercent = MoneyMath.jsonToFiniteDouble(obj, "profitPercent", 0.0, strict = true),
                        profitAmount = MoneyMath.jsonToToman(obj, "profitAmount", 0L, strict = true),
                        taxPercent = MoneyMath.jsonToFiniteDouble(obj, "taxPercent", 0.0, strict = true),
                        taxAmount = MoneyMath.jsonToToman(obj, "taxAmount", 0L, strict = true),
                        accessoriesPrice = MoneyMath.jsonToToman(obj, "accessoriesPrice", 0L, strict = true),
                        discountAmount = MoneyMath.jsonToToman(obj, "discountAmount", 0L, strict = true),
                        finalPrice = MoneyMath.jsonToToman(obj, "finalPrice", 0L, strict = true),
                        notes = obj.optString("notes", ""),
                        paymentMethod = obj.optString("paymentMethod", "CASH"),
                        installmentPrepaymentMethod = obj.optString("installmentPrepaymentMethod", "POS"),
                        paidAmount = MoneyMath.jsonToToman(obj, "paidAmount", 0L, strict = true),
                        remainingAmount = MoneyMath.jsonToToman(obj, "remainingAmount", 0L, strict = true),
                        isSettled = obj.optBoolean("isSettled", true),
                        dueDateShamsi = obj.optString("dueDateShamsi", ""),
                        dueTimestamp = obj.optLong("dueTimestamp", 0L),
                        hasDueReminder = obj.optBoolean("hasDueReminder", true),
                        bankAccountInfo = obj.optString("bankAccountInfo", ""),
                        itemsJson = obj.optString("itemsJson", ""),
                        installmentsJson = obj.optString("installmentsJson", ""),
                        invoiceType = obj.optString("invoiceType", "SELL"),
                        isVoided = obj.optBoolean("isVoided", false),
                        voidReason = obj.optString("voidReason", ""),
                        voidTimestamp = obj.optLong("voidTimestamp", 0L),
                        returnedItemsJson = obj.optString("returnedItemsJson", ""),
                        refundReceiptJson = obj.optString("refundReceiptJson", ""),
                        appliedCreditId = obj.optLong("appliedCreditId", 0L),
                        appliedCreditAmount = MoneyMath.jsonToToman(obj, "appliedCreditAmount", 0L, strict = true),
                        appliedCreditDetailsJson = obj.optString("appliedCreditDetailsJson", ""),
                        creditRefundToCustomerAmount = MoneyMath.jsonToToman(obj, "creditRefundToCustomerAmount", 0L, strict = true),
                        creditRefundToCustomerMethod = obj.optString("creditRefundToCustomerMethod", ""),
                        creditRefundToCustomerInfo = obj.optString("creditRefundToCustomerInfo", ""),
                        replacedByInvoiceNumber = obj.optString("replacedByInvoiceNumber", ""),
                        replacesInvoiceNumber = obj.optString("replacesInvoiceNumber", "")
                    )
                    invoicesList.add(invoice)
                }
            }

            val inventoryList = mutableListOf<GoldItemEntity>()
            if (root.has("inventory")) {
                val arr = root.getJSONArray("inventory")
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val item = GoldItemEntity(
                        id = obj.optLong("id", 0L),
                        parentId = obj.optLong("parentId", 0L),
                        barcode = obj.optString("barcode", ""),
                        title = obj.optString("title", "مصنوع طلا"),
                        goldType = obj.optString("goldType", "GOLD_18K"),
                        weight = MoneyMath.jsonToFiniteDouble(obj, "weight", 0.0, strict = true),
                        carat = obj.optInt("carat", 750),
                        stoneWeight = MoneyMath.jsonToFiniteDouble(obj, "stoneWeight", 0.0, strict = true),
                        netWeight = MoneyMath.jsonToFiniteDouble(obj, "netWeight", 0.0, strict = true),
                        wagePercent = MoneyMath.jsonToFiniteDouble(obj, "wagePercent", 0.0, strict = true),
                        wageAmount = MoneyMath.jsonToToman(obj, "wageAmount", 0L, strict = true),
                        purchasePricePerGram = MoneyMath.jsonToToman(obj, "purchasePricePerGram", 0L, strict = true),
                        status = obj.optString("status", GoldItemEntity.STATUS_AVAILABLE),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        soldTimestamp = obj.optLong("soldTimestamp", 0L),
                        soldInvoiceNumber = obj.optString("soldInvoiceNumber", ""),
                        notes = obj.optString("notes", ""),
                        imageUri = obj.optString("imageUri", ""),
                        profitPercent = MoneyMath.jsonToFiniteDouble(obj, "profitPercent", 7.0, strict = true),
                        quantity = obj.optInt("quantity", 1),
                        accessories = obj.optString("accessories", ""),
                        location = obj.optString("location", GoldItemEntity.LOCATION_SHOWCASE),
                        meltingFee = MoneyMath.jsonToToman(obj, "meltingFee", 0L, strict = true),
                        burnedExpense = MoneyMath.jsonToToman(obj, "burnedExpense", 0L, strict = true),
                        assayNumber = obj.optString("assayNumber", ""),
                        isActive = obj.optBoolean("isActive", true),
                        serialBarcodes = obj.optString("serialBarcodes", ""),
                        soldSerialBarcodes = obj.optString("soldSerialBarcodes", "")
                    )
                    if (item.barcode.isNotBlank()) {
                        inventoryList.add(item)
                    }
                }
            }

            val creditsList = mutableListOf<CustomerCreditEntity>()
            if (root.has("customerCredits")) {
                val arr = root.getJSONArray("customerCredits")
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    creditsList.add(
                        CustomerCreditEntity(
                            id = obj.optLong("id", 0L),
                            customerId = obj.optLong("customerId", 0L),
                            customerName = obj.optString("customerName", ""),
                            customerPhone = obj.optString("customerPhone", ""),
                            sourceInvoiceId = obj.optLong("sourceInvoiceId", 0L),
                            sourceInvoiceNumber = obj.optString("sourceInvoiceNumber", ""),
                            sourceDateShamsi = obj.optString("sourceDateShamsi", ""),
                            sourceTimestamp = obj.optLong("sourceTimestamp", 0L),
                            returnedItemsJson = obj.optString("returnedItemsJson", ""),
                            originalAmount = MoneyMath.jsonToToman(obj, "originalAmount", 0L, strict = true),
                            usedAmount = MoneyMath.jsonToToman(obj, "usedAmount", 0L, strict = true),
                            originalNetWeight = MoneyMath.jsonToFiniteDouble(obj, "originalNetWeight", 0.0, strict = true),
                            originalPricePerGram = MoneyMath.jsonToToman(obj, "originalPricePerGram", 0L, strict = true),
                            notes = obj.optString("notes", ""),
                            status = obj.optString("status", CustomerCreditEntity.STATUS_ACTIVE),
                            consumedInvoiceId = obj.optLong("consumedInvoiceId", 0L),
                            consumedInvoiceNumber = obj.optString("consumedInvoiceNumber", ""),
                            consumedTimestamp = obj.optLong("consumedTimestamp", 0L),
                            consumedDateShamsi = obj.optString("consumedDateShamsi", ""),
                            todayGoldPrice18kUsed = MoneyMath.jsonToToman(obj, "todayGoldPrice18kUsed", 0L, strict = true),
                            revaluedCreditAmount = MoneyMath.jsonToToman(obj, "revaluedCreditAmount", 0L, strict = true),
                            newInvoiceFinalPrice = MoneyMath.jsonToToman(obj, "newInvoiceFinalPrice", 0L, strict = true),
                            settlementDirection = obj.optString("settlementDirection", ""),
                            netDifferenceAmount = MoneyMath.jsonToToman(obj, "netDifferenceAmount", 0L, strict = true),
                            refundToCustomerMethod = obj.optString("refundToCustomerMethod", ""),
                            refundToCustomerInfo = obj.optString("refundToCustomerInfo", ""),
                            creditKind = obj.optString("creditKind", CustomerCreditEntity.KIND_GOLD_WEIGHT),
                            originType = obj.optString("originType", CustomerCreditEntity.ORIGIN_VOID_RETURN),
                            manualPaymentMethod = obj.optString("manualPaymentMethod", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val meltBatchesList = mutableListOf<MeltBatchEntity>()
            if (root.has("meltBatches")) {
                val arr = root.getJSONArray("meltBatches")
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    meltBatchesList.add(
                        MeltBatchEntity(
                            id = obj.optLong("id", 0L),
                            abshodehFamilyId = obj.optLong("abshodehFamilyId", 0L),
                            abshodehBarcode = obj.optString("abshodehBarcode", ""),
                            title = obj.optString("title", "طلای آبشده (ذوب مرجوعی)"),
                            status = obj.optString("status", MeltBatchEntity.STATUS_IN_MELTING),
                            sourceItemIdsCsv = obj.optString("sourceItemIdsCsv", ""),
                            sourceBarcodesSummary = obj.optString("sourceBarcodesSummary", ""),
                            sourceItemCount = obj.optInt("sourceItemCount", 0),
                            inputGrossWeight = MoneyMath.jsonToFiniteDouble(obj, "inputGrossWeight", 0.0, strict = true),
                            inputStoneWeight = MoneyMath.jsonToFiniteDouble(obj, "inputStoneWeight", 0.0, strict = true),
                            inputNetWeight = MoneyMath.jsonToFiniteDouble(obj, "inputNetWeight", 0.0, strict = true),
                            inputWeight750Eq = MoneyMath.jsonToFiniteDouble(obj, "inputWeight750Eq", 0.0, strict = true),
                            weightedAvgPurchasePricePerGram = MoneyMath.jsonToToman(obj, "weightedAvgPurchasePricePerGram", 0L, strict = true),
                            totalRawPurchaseValue = MoneyMath.jsonToToman(obj, "totalRawPurchaseValue", 0L, strict = true),
                            lostPurchaseWageTotal = MoneyMath.jsonToToman(obj, "lostPurchaseWageTotal", 0L, strict = true),
                            lostAccessoriesTotal = MoneyMath.jsonToToman(obj, "lostAccessoriesTotal", 0L, strict = true),
                            lostStoneValueTotal = MoneyMath.jsonToToman(obj, "lostStoneValueTotal", 0L, strict = true),
                            meltingFeeTotal = MoneyMath.jsonToToman(obj, "meltingFeeTotal", 0L, strict = true),
                            totalCostBasis = MoneyMath.jsonToToman(obj, "totalCostBasis", 0L, strict = true),
                            outputNetWeight = MoneyMath.jsonToFiniteDouble(obj, "outputNetWeight", 0.0, strict = true),
                            outputCarat = obj.optInt("outputCarat", 750),
                            outputWeight750Eq = MoneyMath.jsonToFiniteDouble(obj, "outputWeight750Eq", 0.0, strict = true),
                            weightDiff750Eq = MoneyMath.jsonToFiniteDouble(obj, "weightDiff750Eq", 0.0, strict = true),
                            ingotCount = obj.optInt("ingotCount", 1),
                            ingotWeightsSummary = obj.optString("ingotWeightsSummary", ""),
                            assayNumber = obj.optString("assayNumber", ""),
                            marketGoldPrice18kUsed = MoneyMath.jsonToToman(obj, "marketGoldPrice18kUsed", 0L, strict = true),
                            outputMarketValueTotal = MoneyMath.jsonToToman(obj, "outputMarketValueTotal", 0L, strict = true),
                            weightChangeValueToman = MoneyMath.jsonToToman(obj, "weightChangeValueToman", 0L, strict = true),
                            totalValueDropToman = MoneyMath.jsonToToman(obj, "totalValueDropToman", 0L, strict = true),
                            netMeltProfitOrLoss = MoneyMath.jsonToToman(obj, "netMeltProfitOrLoss", 0L, strict = true),
                            sentAt = obj.optLong("sentAt", 0L),
                            completedAt = obj.optLong("completedAt", 0L),
                            notes = obj.optString("notes", "")
                        )
                    )
                }
            }

            val chequesList = mutableListOf<ChequeEntity>()
            if (root.has("cheques")) {
                val arr = root.getJSONArray("cheques")
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    chequesList.add(
                        ChequeEntity(
                            id = obj.optLong("id", 0L),
                            type = obj.optString("type", ChequeEntity.TYPE_RECEIVABLE),
                            chequeNumber = obj.optString("chequeNumber", ""),
                            bankName = obj.optString("bankName", ""),
                            accountHolder = obj.optString("accountHolder", ""),
                            amount = MoneyMath.jsonToToman(obj, "amount", 0L, strict = true),
                            issueDateShamsi = obj.optString("issueDateShamsi", ""),
                            dueDateShamsi = obj.optString("dueDateShamsi", ""),
                            dueTimestamp = obj.optLong("dueTimestamp", 0L),
                            status = obj.optString("status", ChequeEntity.STATUS_IN_PROGRESS),
                            hasAlarm = obj.optBoolean("hasAlarm", true),
                            alarmDaysBefore = obj.optInt("alarmDaysBefore", 1),
                            description = obj.optString("description", ""),
                            registeredDateShamsi = obj.optString("registeredDateShamsi", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val priceAlertsList = mutableListOf<PriceAlertEntity>()
            if (root.has("priceAlerts")) {
                val arr = root.getJSONArray("priceAlerts")
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val trigAtRaw = obj.optLong("triggeredAt", -1L)
                    val trigPriceRaw = if (obj.has("lastTriggeredPrice") && !obj.isNull("lastTriggeredPrice")) {
                        MoneyMath.jsonToFiniteDouble(obj, "lastTriggeredPrice", -1.0, strict = true)
                    } else -1.0
                    priceAlertsList.add(
                        PriceAlertEntity(
                            id = obj.optLong("id", 0L),
                            symbolKey = obj.optString("symbolKey", ""),
                            symbolTitle = obj.optString("symbolTitle", ""),
                            targetPrice = MoneyMath.jsonToFiniteDouble(obj, "targetPrice", 0.0, strict = true),
                            conditionType = obj.optString("conditionType", "ABOVE"),
                            validityDurationHours = obj.optInt("validityDurationHours", 0),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            expiresAt = obj.optLong("expiresAt", 0L),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            isTriggered = obj.optBoolean("isTriggered", false),
                            triggeredAt = trigAtRaw.takeIf { it > 0L },
                            lastTriggeredPrice = trigPriceRaw.takeIf { it >= 0.0 },
                            note = obj.optString("note", "")
                        )
                    )
                }
            }

            val storeSettings: StoreBackupSettings? = if (root.has("storeSettings")) {
                val sObj = root.optJSONObject("storeSettings")
                if (sObj != null) {
                    val banks = mutableListOf<SellerBankAccount>()
                    sObj.optJSONArray("bankAccounts")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            banks.add(
                                SellerBankAccount(
                                    id = o.optString("id", java.util.UUID.randomUUID().toString()),
                                    bankName = o.optString("bankName", ""),
                                    accountOwner = o.optString("accountOwner", ""),
                                    accountNumber = o.optString("accountNumber", ""),
                                    cardNumber = o.optString("cardNumber", ""),
                                    shabaNumber = o.optString("shabaNumber", ""),
                                    isDefault = o.optBoolean("isDefault", false),
                                    entryType = o.optString("entryType", "")
                                )
                            )
                        }
                    }

                    val posList = mutableListOf<SellerPosDevice>()
                    sObj.optJSONArray("posDevices")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            posList.add(
                                SellerPosDevice(
                                    id = o.optString("id", java.util.UUID.randomUUID().toString()),
                                    name = o.optString("name", ""),
                                    terminalNumber = o.optString("terminalNumber", ""),
                                    isDefault = o.optBoolean("isDefault", false)
                                )
                            )
                        }
                    }

                    val discounts = mutableListOf<Double>()
                    sObj.optJSONArray("discountPresets")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val v = arr.optDouble(i, 0.0)
                            if (v > 0.0) discounts.add(v)
                        }
                    }

                    val lpCfg = sObj.optJSONObject("labelPrintConfig")?.let { lp ->
                        LabelPrintConfig(
                            labelType = LabelType.fromId(lp.optString("labelTypeId", LabelType.BUTTERFLY.id)),
                            defaultCopies = lp.optInt("defaultCopies", 1).coerceIn(1, 99),
                            defaultRotation = lp.optDouble("defaultRotation", 0.0).toFloat(),
                            showStoreName = lp.optBoolean("showStoreName", true),
                            customStoreName = lp.optString("customStoreName", ""),
                            showWage = lp.optBoolean("showWage", true),
                            showBrandWatermark = lp.optBoolean("showBrandWatermark", true),
                            verticalAlignment = LabelVerticalAlignment.fromId(lp.optString("verticalAlignmentId", LabelVerticalAlignment.CENTER.id)),
                            verticalOffsetMm = lp.optDouble("verticalOffsetMm", 0.0).toFloat().coerceIn(-5f, 5f),
                            showOuterBorders = lp.optBoolean("showOuterBorders", true),
                            horizontalOffsetMm = lp.optDouble("horizontalOffsetMm", 0.0).toFloat().coerceIn(-10f, 10f),
                            butterflyMiddleGapMm = lp.optInt("butterflyMiddleGapMm", 35).coerceIn(10, 65)
                        )
                    }

                    val cats = mutableListOf<String>()
                    sObj.optJSONArray("inventoryCategories")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            val c = arr.optString(i, "").trim()
                            if (c.isNotBlank()) cats.add(c)
                        }
                    }

                    StoreBackupSettings(
                        storeName = sObj.optString("storeName", ""),
                        storePhone = sObj.optString("storePhone", ""),
                        storeAddress = sObj.optString("storeAddress", ""),
                        isSellerProfileEnabled = sObj.optBoolean("isSellerProfileEnabled", true),
                        isSellerMode = sObj.optBoolean("isSellerMode", false),
                        logoBase64 = sObj.optString("logoBase64", ""),
                        bankAccounts = banks,
                        posDevices = posList,
                        discountPresets = discounts,
                        labelPrintConfig = lpCfg,
                        inventoryCategories = cats
                    )
                } else null
            } else null

            val payload = BackupPayload(
                version = version,
                createdAtShamsi = createdAtShamsi,
                timestamp = timestamp,
                customers = customersList,
                invoices = invoicesList,
                inventory = inventoryList,
                customerCredits = creditsList,
                meltBatches = meltBatchesList,
                cheques = chequesList,
                priceAlerts = priceAlertsList,
                storeSettings = storeSettings
            )
            validateBackupPayload(payload)
            Result.success(payload)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * اعتبارسنجی کامل ساختار، تراز حسابداری، روابط ارجاعی، مقادیر عددی و سلامت رشته‌های JSON پیش از پاک‌سازی یا درج در دیتابیس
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
            payload.storeSettings == null
        ) {
            throw IllegalArgumentException("فایل پشتیبان فاقد اطلاعات معتبر است.")
        }

        fun requireNonNeg(v: Long, label: String) {
            if (v < 0L) {
                throw IllegalArgumentException("مقدار نامعتبر یا منفی در فایل پشتیبان: $label")
            }
        }

        fun requireFiniteNonNeg(v: Double, label: String) {
            if (!v.isFinite() || v < -0.01) {
                throw IllegalArgumentException("مقدار نامعتبر یا منفی در فایل پشتیبان: $label")
            }
        }

        fun requireFinite(v: Double, label: String) {
            if (!v.isFinite()) {
                throw IllegalArgumentException("مقدار غیرعددی (NaN/Infinity) در فایل پشتیبان: $label")
            }
        }

        val customerIds = mutableSetOf<Long>()
        payload.customers.forEachIndexed { idx, c ->
            if (c.id > 0L) customerIds.add(c.id)
            if (c.totalPurchasesCount < 0) {
                throw IllegalArgumentException("تعداد خرید منفی در ردیف مشتری شماره ${idx + 1}")
            }
            requireNonNeg(c.totalPurchasesAmount, "مجموع خرید مشتری شماره ${idx + 1}")
            if (c.bankAccountsJson.isNotBlank()) {
                try {
                    JSONArray(c.bankAccountsJson)
                } catch (_: Exception) {
                    throw IllegalArgumentException("ساختار JSON حساب بانکی مشتری شماره ${idx + 1} خراب است.")
                }
            }
        }

        payload.inventory.forEachIndexed { idx, item ->
            if (item.quantity < 0) {
                throw IllegalArgumentException("تعداد منفی در قلم انبار شماره ${idx + 1}")
            }
            requireFiniteNonNeg(item.weight, "وزن قلم انبار شماره ${idx + 1}")
            requireFiniteNonNeg(item.netWeight, "وزن خالص قلم انبار شماره ${idx + 1}")
            requireFiniteNonNeg(item.stoneWeight, "وزن سنگ قلم انبار شماره ${idx + 1}")
            requireFiniteNonNeg(item.wagePercent, "درصد اجرت قلم انبار شماره ${idx + 1}")
            requireFiniteNonNeg(item.profitPercent, "درصد سود قلم انبار شماره ${idx + 1}")
            requireNonNeg(item.wageAmount, "اجرت قلم انبار شماره ${idx + 1}")
            requireNonNeg(item.purchasePricePerGram, "نرخ خرید قلم انبار شماره ${idx + 1}")
            requireNonNeg(item.meltingFee, "هزینه ذوب قلم انبار شماره ${idx + 1}")
            requireNonNeg(item.burnedExpense, "هزینه سوخته قلم انبار شماره ${idx + 1}")
        }

        val validCreditIds = payload.customerCredits.mapNotNull { it.id.takeIf { id -> id > 0L } }.toSet()
        val validInvoiceIds = payload.invoices.mapNotNull { it.id.takeIf { id -> id > 0L } }.toSet()
        val validInvoiceNumbers = payload.invoices.map { it.invoiceNumber.trim() }.filter { it.isNotBlank() }.toSet()

        payload.invoices.forEachIndexed { idx, inv ->
            val labelNum = inv.invoiceNumber.ifBlank { (idx + 1).toString() }
            requireNonNeg(inv.finalPrice, "مبلغ نهایی فاکتور $labelNum")
            requireNonNeg(inv.paidAmount, "مبلغ پرداختی فاکتور $labelNum")
            requireNonNeg(inv.remainingAmount, "مانده بدهی فاکتور $labelNum")
            requireFiniteNonNeg(inv.grossWeight, "وزن ناخالص فاکتور $labelNum")
            requireFiniteNonNeg(inv.netGoldWeight, "وزن خالص فاکتور $labelNum")
            requireFiniteNonNeg(inv.stoneDeductionWeight, "کسر سنگ فاکتور $labelNum")
            requireFiniteNonNeg(inv.wagePercent, "درصد اجرت فاکتور $labelNum")
            requireFiniteNonNeg(inv.profitPercent, "درصد سود فاکتور $labelNum")
            requireFiniteNonNeg(inv.taxPercent, "درصد مالیات فاکتور $labelNum")
            requireNonNeg(inv.pricePerGram, "نرخ گرم فاکتور $labelNum")
            requireNonNeg(inv.mesghalPrice, "نرخ مثقال فاکتور $labelNum")
            requireNonNeg(inv.wageAmount, "اجرت فاکتور $labelNum")
            requireNonNeg(inv.profitAmount, "سود فاکتور $labelNum")
            requireNonNeg(inv.taxAmount, "مالیات فاکتور $labelNum")
            requireNonNeg(inv.accessoriesPrice, "متعلقات فاکتور $labelNum")
            requireNonNeg(inv.discountAmount, "تخفیف فاکتور $labelNum")
            requireNonNeg(inv.appliedCreditAmount, "اعتبار مصرف‌شده فاکتور $labelNum")
            requireNonNeg(inv.creditRefundToCustomerAmount, "استرداد مازاد فاکتور $labelNum")

            if (inv.paidAmount > inv.finalPrice) {
                throw IllegalArgumentException("تضاد حسابداری در فاکتور $labelNum: مبلغ پرداختی از مبلغ نهایی بیشتر است.")
            }

            if (inv.isVoided) {
                if (inv.remainingAmount != 0L || !inv.isSettled) {
                    throw IllegalArgumentException("تضاد حسابداری در فاکتور باطل‌شده $labelNum: مانده بدهی باید صفر و وضعیت تسویه بسته باشد.")
                }
            } else {
                val expectedRemaining = inv.finalPrice - inv.paidAmount
                if (inv.remainingAmount != expectedRemaining) {
                    throw IllegalArgumentException("تضاد حسابداری در فاکتور $labelNum: مانده بدهی (${inv.remainingAmount}) با مابه‌التفاوت مبلغ نهایی و پرداختی ($expectedRemaining) برابر نیست.")
                }
                val expectedSettled = expectedRemaining == 0L
                if (inv.isSettled != expectedSettled) {
                    throw IllegalArgumentException("تضاد وضعیت تسویه در فاکتور $labelNum: وضعیت تسویه با مانده بدهی هماهنگ نیست.")
                }
                if (inv.invoiceType.equals("BUY", ignoreCase = true) &&
                    (!inv.isSettled || inv.remainingAmount != 0L || inv.paidAmount != inv.finalPrice)
                ) {
                    throw IllegalArgumentException("تضاد حسابداری در فاکتور خرید $labelNum: فاکتور خرید باید تسویه کامل باشد.")
                }
            }

            if (inv.itemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJsonStrict(inv.itemsJson)
            }
            if (inv.returnedItemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJsonStrict(inv.returnedItemsJson)
            }
            if (inv.refundReceiptJson.isNotBlank()) {
                RefundReceipt.fromJsonStrict(inv.refundReceiptJson)
            }
            if (inv.installmentsJson.isNotBlank()) {
                val installments = InvoiceInstallment.listFromJsonStrict(inv.installmentsJson)
                val seenInstIds = mutableSetOf<String>()
                installments.forEach { inst ->
                    if (!seenInstIds.add(inst.id.trim())) {
                        throw IllegalArgumentException("شناسه قسط تکراری در فاکتور $labelNum.")
                    }
                }
                if (installments.isNotEmpty() && !inv.isVoided) {
                    val unpaidSum = installments.filter { !it.isPaid }.sumOf { it.amount }
                    if (inv.isSettled) {
                        if (installments.any { !it.isPaid }) {
                            throw IllegalArgumentException("فاکتور تسویه‌شده $labelNum نباید قسط پرداخت‌نشده داشته باشد.")
                        }
                    } else if (unpaidSum != inv.remainingAmount) {
                        throw IllegalArgumentException("جمع اقساط پرداخت‌نشده فاکتور $labelNum ($unpaidSum) با مانده بدهی (${inv.remainingAmount}) برابر نیست.")
                    }
                }
            }
            if (inv.appliedCreditDetailsJson.isNotBlank()) {
                val detailsObj = try {
                    JSONObject(inv.appliedCreditDetailsJson)
                } catch (_: Exception) {
                    throw IllegalArgumentException("ساختار JSON جزئیات اعتبار مصرف‌شده در فاکتور $labelNum خراب است.")
                }
                listOf(
                    "todayGoldPrice18kUsed",
                    "totalGoldCreditValue",
                    "goldAppliedToInvoice",
                    "tomanAmountDeducted",
                    "goldSurplusAmount",
                    "goldSurplusToFixedCredit",
                    "revaluedCreditAmount",
                    "newInvoiceFinalPrice",
                    "netDifferenceAmount",
                    "refundToCustomerAmount"
                ).forEach { key ->
                    if (detailsObj.has(key) && !detailsObj.isNull(key)) {
                        val v = MoneyMath.jsonToToman(detailsObj, key, 0L, strict = true)
                        requireNonNeg(v, "جزئیات اعتبار ($key) در فاکتور $labelNum")
                    }
                }
                if (strictReferentialIntegrity) {
                    val detailCreditId = detailsObj.optLong("creditId", 0L)
                    if (detailCreditId > 0L && detailCreditId !in validCreditIds) {
                        throw IllegalArgumentException("ارجاع نامعتبر اعتبار ($detailCreditId) در جزئیات فاکتور $labelNum.")
                    }
                    val detailSourceInvId = detailsObj.optLong("sourceInvoiceId", 0L)
                    if (detailSourceInvId > 0L && detailSourceInvId !in validInvoiceIds) {
                        throw IllegalArgumentException("ارجاع نامعتبر فاکتور مبدا ($detailSourceInvId) در جزئیات اعتبار فاکتور $labelNum.")
                    }
                }
                val goldArr = detailsObj.optJSONArray("goldCreditsApplied")
                if (goldArr != null) {
                    for (gIdx in 0 until goldArr.length()) {
                        val gObj = try {
                            goldArr.getJSONObject(gIdx)
                        } catch (_: Exception) {
                            throw IllegalArgumentException("ردیف نامعتبر در آرایه اعتبارات طلایی فاکتور $labelNum.")
                        }
                        if (gObj.has("originalNetWeight") && !gObj.isNull("originalNetWeight")) {
                            requireFiniteNonNeg(
                                MoneyMath.jsonToFiniteDouble(gObj, "originalNetWeight", 0.0, strict = true),
                                "وزن اعتبار طلایی در فاکتور $labelNum"
                            )
                        }
                        if (gObj.has("revaluedAmount") && !gObj.isNull("revaluedAmount")) {
                            requireNonNeg(
                                MoneyMath.jsonToToman(gObj, "revaluedAmount", 0L, strict = true),
                                "ارزش اعتبار طلایی در فاکتور $labelNum"
                            )
                        }
                        if (strictReferentialIntegrity) {
                            val gCreditId = gObj.optLong("creditId", 0L)
                            if (gCreditId > 0L && gCreditId !in validCreditIds) {
                                throw IllegalArgumentException("ارجاع نامعتبر اعتبار طلایی ($gCreditId) در فاکتور $labelNum.")
                            }
                        }
                    }
                }
            }

            if (strictReferentialIntegrity) {
                if (inv.customerId > 0L && inv.customerId !in customerIds) {
                    throw IllegalArgumentException("ارجاع نامعتبر مشتری (شناسه ${inv.customerId}) در فاکتور $labelNum.")
                }
                if (inv.appliedCreditId > 0L && inv.appliedCreditId !in validCreditIds) {
                    throw IllegalArgumentException("ارجاع نامعتبر اعتبار خرید (شناسه ${inv.appliedCreditId}) در فاکتور $labelNum.")
                }
                if (inv.replacesInvoiceNumber.isNotBlank() && inv.replacesInvoiceNumber.trim() !in validInvoiceNumbers) {
                    throw IllegalArgumentException("ارجاع نامعتبر فاکتور مبدا (${inv.replacesInvoiceNumber}) در فاکتور جایگزین $labelNum.")
                }
            }
        }

        payload.customerCredits.forEachIndexed { idx, cr ->
            requireNonNeg(cr.originalAmount, "مبلغ اعتبار شماره ${idx + 1}")
            requireNonNeg(cr.usedAmount, "مبلغ مصرفی اعتبار شماره ${idx + 1}")
            requireFiniteNonNeg(cr.originalNetWeight, "وزن اعتبار شماره ${idx + 1}")
            requireNonNeg(cr.originalPricePerGram, "نرخ اعتبار شماره ${idx + 1}")
            requireNonNeg(cr.todayGoldPrice18kUsed, "نرخ روز اعتبار شماره ${idx + 1}")
            requireNonNeg(cr.revaluedCreditAmount, "ارزش روز اعتبار شماره ${idx + 1}")
            requireNonNeg(cr.newInvoiceFinalPrice, "مبلغ فاکتور جدید اعتبار شماره ${idx + 1}")
            requireNonNeg(cr.netDifferenceAmount, "مابه‌التفاوت اعتبار شماره ${idx + 1}")

            if (cr.returnedItemsJson.isNotBlank()) {
                InvoiceGoldItem.listFromJsonStrict(cr.returnedItemsJson)
            }
            if (cr.status !in setOf(
                    CustomerCreditEntity.STATUS_ACTIVE,
                    CustomerCreditEntity.STATUS_CONSUMED,
                    CustomerCreditEntity.STATUS_CANCELLED
                )
            ) {
                throw IllegalArgumentException("وضعیت نامعتبر (${cr.status}) در اعتبار خرید شماره ${idx + 1}.")
            }
            if (cr.creditKind !in setOf(
                    CustomerCreditEntity.KIND_GOLD_WEIGHT,
                    CustomerCreditEntity.KIND_FIXED_TOMAN
                )
            ) {
                throw IllegalArgumentException("نوع اعتبار نامعتبر (${cr.creditKind}) در اعتبار خرید شماره ${idx + 1}.")
            }
            if (cr.creditKind == CustomerCreditEntity.KIND_FIXED_TOMAN) {
                if (cr.usedAmount > cr.originalAmount) {
                    throw IllegalArgumentException("مبلغ مصرف‌شده اعتبار ثابت تومانی شماره ${idx + 1} از مبلغ اولیه بیشتر است.")
                }
                if (cr.status == CustomerCreditEntity.STATUS_ACTIVE && cr.originalAmount > 0L && cr.usedAmount >= cr.originalAmount) {
                    throw IllegalArgumentException("اعتبار تومانی فعال شماره ${idx + 1} نباید تمام موجودی خود را مصرف کرده باشد.")
                }
            } else if (cr.revaluedCreditAmount > 0L && cr.usedAmount > cr.revaluedCreditAmount) {
                throw IllegalArgumentException("مبلغ مصرف‌شده اعتبار وزنی شماره ${idx + 1} از ارزش روز آن بیشتر است.")
            }

            if (strictReferentialIntegrity) {
                if (cr.customerId > 0L && cr.customerId !in customerIds) {
                    throw IllegalArgumentException("ارجاع نامعتبر مشتری (شناسه ${cr.customerId}) در اعتبار خرید شماره ${idx + 1}.")
                }
                if (cr.sourceInvoiceId > 0L && cr.sourceInvoiceId !in validInvoiceIds) {
                    throw IllegalArgumentException("ارجاع نامعتبر فاکتور مبدا (شناسه ${cr.sourceInvoiceId}) در اعتبار خرید شماره ${idx + 1}.")
                }
                if (cr.consumedInvoiceId > 0L && cr.consumedInvoiceId !in validInvoiceIds) {
                    throw IllegalArgumentException("ارجاع نامعتبر فاکتور مصرف‌کننده (شناسه ${cr.consumedInvoiceId}) در اعتبار خرید شماره ${idx + 1}.")
                }
            }
        }

        payload.meltBatches.forEachIndexed { idx, mb ->
            requireFiniteNonNeg(mb.inputGrossWeight, "وزن ورودی ذوب شماره ${idx + 1}")
            requireFiniteNonNeg(mb.inputStoneWeight, "وزن سنگ ورودی ذوب شماره ${idx + 1}")
            requireFiniteNonNeg(mb.inputNetWeight, "وزن خالص ورودی ذوب شماره ${idx + 1}")
            requireFiniteNonNeg(mb.inputWeight750Eq, "هم‌ارز ۷۵۰ ورودی ذوب شماره ${idx + 1}")
            requireFiniteNonNeg(mb.outputNetWeight, "وزن خروجی ذوب شماره ${idx + 1}")
            requireFiniteNonNeg(mb.outputWeight750Eq, "هم‌ارز ۷۵۰ خروجی ذوب شماره ${idx + 1}")
            requireNonNeg(mb.meltingFeeTotal, "هزینه ذوب شماره ${idx + 1}")
            requireNonNeg(mb.totalCostBasis, "بهای تمام‌شده ذوب شماره ${idx + 1}")
            requireNonNeg(mb.outputMarketValueTotal, "ارزش بازار خروجی ذوب شماره ${idx + 1}")
            requireFinite(mb.weightDiff750Eq, "تغییر وزن ذوب شماره ${idx + 1}")
        }

        payload.cheques.forEachIndexed { idx, ch ->
            requireNonNeg(ch.amount, "مبلغ چک شماره ${idx + 1}")
        }

        payload.priceAlerts.forEachIndexed { idx, al ->
            requireFiniteNonNeg(al.targetPrice, "قیمت هدف هشدار شماره ${idx + 1}")
            al.lastTriggeredPrice?.let { requireFinite(it, "آخرین قیمت فعال‌سازی هشدار شماره ${idx + 1}") }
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
