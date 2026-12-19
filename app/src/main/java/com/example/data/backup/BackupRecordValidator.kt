package com.example.data.backup

import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.InvoiceGoldItem
import com.example.data.model.RefundReceipt
import com.example.data.util.ChequeValidation
import com.example.data.util.InvoicePaymentLogic
import com.example.data.util.MoneyMath
import com.example.data.util.ProductImageStorage
import org.json.JSONArray
import org.json.JSONObject

/**
 * مجموعه اعتبارسنجی‌های تک‌رکوردی و ارجاعی مشترک میان مسیرهای DOM و Streaming
 * تا تمامی قواعد سخت‌گیرانه حسابداری، اقساط، اعتبارات، ذوب، چک‌ها و ایمنی مسیر تصاویر
 * با ۱۰۰٪ هم‌ارزی بدون نیاز به نگه داشتن کل لیست‌ها در RAM اعمال شوند.
 */
internal object BackupRecordValidator {

    /**
     * مجموعه کم‌مصرف (بدون Boxing) برای نگهداری ده‌ها هزار شناسه [Long] با مصرف حافظه بسیار پایین.
     */
    class PrimitiveLongSet(initialCapacity: Int = 64) {
        private var table: LongArray
        private var mask: Int
        private var threshold: Int
        var size: Int = 0
            private set

        init {
            var cap = 16
            while (cap < initialCapacity * 2) cap = cap shl 1
            table = LongArray(cap) { EMPTY }
            mask = cap - 1
            threshold = (cap * 0.65).toInt()
        }

        fun add(value: Long): Boolean {
            if (value == EMPTY) return false
            if (size >= threshold) grow()
            var idx = mix(value) and mask
            while (true) {
                val cur = table[idx]
                if (cur == EMPTY) {
                    table[idx] = value
                    size++
                    return true
                }
                if (cur == value) return false
                idx = (idx + 1) and mask
            }
        }

        operator fun contains(value: Long): Boolean {
            if (value == EMPTY || size == 0) return false
            var idx = mix(value) and mask
            while (true) {
                val cur = table[idx]
                if (cur == EMPTY) return false
                if (cur == value) return true
                idx = (idx + 1) and mask
            }
        }

        private fun grow() {
            val old = table
            val newCap = old.size shl 1
            val next = LongArray(newCap) { EMPTY }
            val newMask = newCap - 1
            for (v in old) {
                if (v != EMPTY) {
                    var idx = mix(v) and newMask
                    while (next[idx] != EMPTY) {
                        idx = (idx + 1) and newMask
                    }
                    next[idx] = v
                }
            }
            table = next
            mask = newMask
            threshold = (newCap * 0.65).toInt()
        }

        companion object {
            private const val EMPTY = Long.MIN_VALUE

            private fun mix(x: Long): Int {
                var h = x
                h = h xor (h ushr 33)
                h *= -0xae502812aa7333L
                h = h xor (h ushr 33)
                return h.toInt()
            }
        }
    }

    data class PendingInvoiceRefs(
        val label: String,
        val customerId: Long,
        val appliedCreditId: Long,
        val replacesInvoiceNumber: String,
        val detailCreditIds: LongArray,
        val detailSourceInvoiceId: Long
    )

    data class PendingCreditRefs(
        val index1Based: Int,
        val customerId: Long,
        val sourceInvoiceId: Long,
        val consumedInvoiceId: Long
    )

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

    fun validateCustomer(c: CustomerEntity, index1Based: Int) {
        if (c.totalPurchasesCount < 0) {
            throw IllegalArgumentException("تعداد خرید منفی در ردیف مشتری شماره $index1Based")
        }
        requireNonNeg(c.totalPurchasesAmount, "مجموع خرید مشتری شماره $index1Based")
        if (c.bankAccountsJson.isNotBlank()) {
            try {
                JSONArray(c.bankAccountsJson)
            } catch (_: Exception) {
                throw IllegalArgumentException("ساختار JSON حساب بانکی مشتری شماره $index1Based خراب است.")
            }
        }
    }

    fun validateInventoryItem(
        item: GoldItemEntity,
        index1Based: Int,
        validateImageRefsSafe: Boolean = false,
        referencedImagesSink: MutableSet<String>? = null
    ) {
        if (item.quantity < 0) {
            throw IllegalArgumentException("تعداد منفی در قلم انبار شماره $index1Based")
        }
        requireFiniteNonNeg(item.weight, "وزن قلم انبار شماره $index1Based")
        requireFiniteNonNeg(item.netWeight, "وزن خالص قلم انبار شماره $index1Based")
        requireFiniteNonNeg(item.stoneWeight, "وزن سنگ قلم انبار شماره $index1Based")
        requireFiniteNonNeg(item.wagePercent, "درصد اجرت قلم انبار شماره $index1Based")
        requireFiniteNonNeg(item.profitPercent, "درصد سود قلم انبار شماره $index1Based")
        requireNonNeg(item.wageAmount, "اجرت قلم انبار شماره $index1Based")
        requireNonNeg(item.purchasePricePerGram, "نرخ خرید قلم انبار شماره $index1Based")
        requireNonNeg(item.meltingFee, "هزینه ذوب قلم انبار شماره $index1Based")
        requireNonNeg(item.burnedExpense, "هزینه سوخته قلم انبار شماره $index1Based")
        requireFiniteNonNeg(item.purchaseWagePercent, "درصد اجرت خرید قلم انبار شماره $index1Based")
        requireNonNeg(item.purchaseWageAmount, "اجرت خرید ثابت قلم انبار شماره $index1Based")
        requireFiniteNonNeg(item.purchaseTaxPercent, "درصد مالیات خرید قلم انبار شماره $index1Based")
        requireNonNeg(item.accessoriesAmount, "متعلقات قلم انبار شماره $index1Based")
        if (item.initialQuantity < 0) {
            throw IllegalArgumentException("تعداد اولیه منفی در قلم انبار شماره $index1Based")
        }
        requireFiniteNonNeg(item.initialNetWeight, "وزن خالص اولیه قلم انبار شماره $index1Based")
        requireNonNeg(item.initialCostBasis, "بهای تمام‌شده اولیه قلم انبار شماره $index1Based")
        requireNonNeg(item.remainingCostBasis, "بهای تمام‌شده باقی‌مانده قلم انبار شماره $index1Based")

        if (item.imageUri.isNotBlank()) {
            val canonical = ProductImageStorage.normalizeToCanonicalRef(item.imageUri)
            if (canonical == null) {
                if (validateImageRefsSafe) {
                    throw SecurityException("مسیر تصویر نامعتبر در کالای «${item.title}» شناسایی شد.")
                }
            } else {
                referencedImagesSink?.add(canonical)
            }
        }
    }

    /**
     * اعتبارسنجی کامل یک رکورد فاکتور + استخراج ارجاعات تصاویر و ارجاعات کلید خارجی.
     * در صورت وجود ارجاع به جداول دیگر، یک [PendingInvoiceRefs] سبک برمی‌گرداند تا در پایان یا Pass 2 بررسی شود.
     */
    fun validateInvoice(
        inv: SalesInvoiceEntity,
        index1Based: Int,
        validateImageRefsSafe: Boolean = false,
        referencedImagesSink: MutableSet<String>? = null
    ): PendingInvoiceRefs? {
        val labelNum = inv.invoiceNumber.ifBlank { index1Based.toString() }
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
            val parsedItems = InvoiceGoldItem.listFromJsonStrict(inv.itemsJson)
            collectAndCheckGoldItemImageRefs(
                items = parsedItems,
                ownerLabel = "فاکتور ${inv.invoiceNumber}",
                validateImageRefsSafe = validateImageRefsSafe,
                referencedImagesSink = referencedImagesSink
            )
        }
        if (inv.returnedItemsJson.isNotBlank()) {
            val parsedReturned = InvoiceGoldItem.listFromJsonStrict(inv.returnedItemsJson)
            collectAndCheckGoldItemImageRefs(
                items = parsedReturned,
                ownerLabel = "مرجوعی فاکتور ${inv.invoiceNumber}",
                validateImageRefsSafe = validateImageRefsSafe,
                referencedImagesSink = referencedImagesSink
            )
        }
        if (inv.refundReceiptJson.isNotBlank()) {
            RefundReceipt.fromJsonStrict(inv.refundReceiptJson)
        }
        InvoicePaymentLogic.validateInvoiceInstallmentsConsistency(
            paymentMethod = inv.paymentMethod,
            remainingAmount = inv.remainingAmount,
            isSettled = inv.isSettled,
            isVoided = inv.isVoided,
            installmentsJson = inv.installmentsJson,
            invoiceLabel = labelNum
        )

        var detailSourceInvId = 0L
        var detailCreditIds: MutableList<Long>? = null
        if (inv.appliedCreditDetailsJson.isNotBlank()) {
            val detailsObj = try {
                JSONObject(inv.appliedCreditDetailsJson)
            } catch (_: Exception) {
                throw IllegalArgumentException("ساختار JSON جزئیات اعتبار مصرف‌شده در فاکتور $labelNum خراب است.")
            }
            for (key in APPLIED_CREDIT_DETAIL_MONEY_KEYS) {
                if (detailsObj.has(key) && !detailsObj.isNull(key)) {
                    val v = MoneyMath.jsonToToman(detailsObj, key, 0L, strict = true)
                    requireNonNeg(v, "جزئیات اعتبار ($key) در فاکتور $labelNum")
                }
            }
            val dCreditId = detailsObj.optLong("creditId", 0L)
            if (dCreditId > 0L) {
                if (detailCreditIds == null) detailCreditIds = ArrayList(2)
                detailCreditIds.add(dCreditId)
            }
            detailSourceInvId = detailsObj.optLong("sourceInvoiceId", 0L)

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
                    val gCreditId = gObj.optLong("creditId", 0L)
                    if (gCreditId > 0L) {
                        if (detailCreditIds == null) detailCreditIds = ArrayList(2)
                        detailCreditIds.add(gCreditId)
                    }
                }
            }
        }

        val hasCrossRef = inv.customerId > 0L ||
            inv.appliedCreditId > 0L ||
            inv.replacesInvoiceNumber.isNotBlank() ||
            detailSourceInvId > 0L ||
            (detailCreditIds != null && detailCreditIds.isNotEmpty())

        return if (hasCrossRef) {
            PendingInvoiceRefs(
                label = labelNum,
                customerId = inv.customerId,
                appliedCreditId = inv.appliedCreditId,
                replacesInvoiceNumber = inv.replacesInvoiceNumber.trim(),
                detailCreditIds = detailCreditIds?.toLongArray() ?: EMPTY_LONG_ARRAY,
                detailSourceInvoiceId = detailSourceInvId
            )
        } else {
            null
        }
    }

    fun validateInvoiceCrossRefs(
        refs: PendingInvoiceRefs,
        customerIds: PrimitiveLongSet,
        creditIds: PrimitiveLongSet,
        invoiceIds: PrimitiveLongSet,
        invoiceNumbers: Set<String>
    ) {
        if (refs.customerId > 0L && refs.customerId !in customerIds) {
            throw IllegalArgumentException("ارجاع نامعتبر مشتری (شناسه ${refs.customerId}) در فاکتور ${refs.label}.")
        }
        if (refs.appliedCreditId > 0L && refs.appliedCreditId !in creditIds) {
            throw IllegalArgumentException("ارجاع نامعتبر اعتبار خرید (شناسه ${refs.appliedCreditId}) در فاکتور ${refs.label}.")
        }
        if (refs.replacesInvoiceNumber.isNotBlank() && refs.replacesInvoiceNumber !in invoiceNumbers) {
            throw IllegalArgumentException("ارجاع نامعتبر فاکتور مبدا (${refs.replacesInvoiceNumber}) در فاکتور جایگزین ${refs.label}.")
        }
        if (refs.detailSourceInvoiceId > 0L && refs.detailSourceInvoiceId !in invoiceIds) {
            throw IllegalArgumentException("ارجاع نامعتبر فاکتور مبدا (${refs.detailSourceInvoiceId}) در جزئیات اعتبار فاکتور ${refs.label}.")
        }
        for (cid in refs.detailCreditIds) {
            if (cid > 0L && cid !in creditIds) {
                throw IllegalArgumentException("ارجاع نامعتبر اعتبار ($cid) در جزئیات فاکتور ${refs.label}.")
            }
        }
    }

    fun validateCustomerCredit(
        cr: CustomerCreditEntity,
        index1Based: Int,
        validateImageRefsSafe: Boolean = false,
        referencedImagesSink: MutableSet<String>? = null
    ): PendingCreditRefs? {
        requireNonNeg(cr.originalAmount, "مبلغ اعتبار شماره $index1Based")
        requireNonNeg(cr.usedAmount, "مبلغ مصرفی اعتبار شماره $index1Based")
        requireFiniteNonNeg(cr.originalNetWeight, "وزن اعتبار شماره $index1Based")
        requireNonNeg(cr.originalPricePerGram, "نرخ اعتبار شماره $index1Based")
        requireNonNeg(cr.todayGoldPrice18kUsed, "نرخ روز اعتبار شماره $index1Based")
        requireNonNeg(cr.revaluedCreditAmount, "ارزش روز اعتبار شماره $index1Based")
        requireNonNeg(cr.newInvoiceFinalPrice, "مبلغ فاکتور جدید اعتبار شماره $index1Based")
        requireNonNeg(cr.netDifferenceAmount, "مابه‌التفاوت اعتبار شماره $index1Based")

        if (cr.returnedItemsJson.isNotBlank()) {
            val parsedReturned = InvoiceGoldItem.listFromJsonStrict(cr.returnedItemsJson)
            collectAndCheckGoldItemImageRefs(
                items = parsedReturned,
                ownerLabel = "اعتبار مشتری ${cr.customerName}",
                validateImageRefsSafe = validateImageRefsSafe,
                referencedImagesSink = referencedImagesSink
            )
        }
        if (cr.status != CustomerCreditEntity.STATUS_ACTIVE &&
            cr.status != CustomerCreditEntity.STATUS_CONSUMED &&
            cr.status != CustomerCreditEntity.STATUS_CANCELLED
        ) {
            throw IllegalArgumentException("وضعیت نامعتبر (${cr.status}) در اعتبار خرید شماره $index1Based.")
        }
        if (cr.creditKind != CustomerCreditEntity.KIND_GOLD_WEIGHT &&
            cr.creditKind != CustomerCreditEntity.KIND_FIXED_TOMAN
        ) {
            throw IllegalArgumentException("نوع اعتبار نامعتبر (${cr.creditKind}) در اعتبار خرید شماره $index1Based.")
        }
        if (cr.creditKind == CustomerCreditEntity.KIND_FIXED_TOMAN) {
            if (cr.usedAmount > cr.originalAmount) {
                throw IllegalArgumentException("مبلغ مصرف‌شده اعتبار ثابت تومانی شماره $index1Based از مبلغ اولیه بیشتر است.")
            }
            if (cr.status == CustomerCreditEntity.STATUS_ACTIVE && cr.originalAmount > 0L && cr.usedAmount >= cr.originalAmount) {
                throw IllegalArgumentException("اعتبار تومانی فعال شماره $index1Based نباید تمام موجودی خود را مصرف کرده باشد.")
            }
        } else if (cr.revaluedCreditAmount > 0L && cr.usedAmount > cr.revaluedCreditAmount) {
            throw IllegalArgumentException("مبلغ مصرف‌شده اعتبار وزنی شماره $index1Based از ارزش روز آن بیشتر است.")
        }

        return if (cr.customerId > 0L || cr.sourceInvoiceId > 0L || cr.consumedInvoiceId > 0L) {
            PendingCreditRefs(
                index1Based = index1Based,
                customerId = cr.customerId,
                sourceInvoiceId = cr.sourceInvoiceId,
                consumedInvoiceId = cr.consumedInvoiceId
            )
        } else null
    }

    fun validateCreditCrossRefs(
        refs: PendingCreditRefs,
        customerIds: PrimitiveLongSet,
        invoiceIds: PrimitiveLongSet
    ) {
        if (refs.customerId > 0L && refs.customerId !in customerIds) {
            throw IllegalArgumentException("ارجاع نامعتبر مشتری (شناسه ${refs.customerId}) در اعتبار خرید شماره ${refs.index1Based}.")
        }
        if (refs.sourceInvoiceId > 0L && refs.sourceInvoiceId !in invoiceIds) {
            throw IllegalArgumentException("ارجاع نامعتبر فاکتور مبدا (شناسه ${refs.sourceInvoiceId}) در اعتبار خرید شماره ${refs.index1Based}.")
        }
        if (refs.consumedInvoiceId > 0L && refs.consumedInvoiceId !in invoiceIds) {
            throw IllegalArgumentException("ارجاع نامعتبر فاکتور مصرف‌کننده (شناسه ${refs.consumedInvoiceId}) در اعتبار خرید شماره ${refs.index1Based}.")
        }
    }

    fun validateMeltBatch(mb: MeltBatchEntity, index1Based: Int) {
        requireFiniteNonNeg(mb.inputGrossWeight, "وزن ورودی ذوب شماره $index1Based")
        requireFiniteNonNeg(mb.inputStoneWeight, "وزن سنگ ورودی ذوب شماره $index1Based")
        requireFiniteNonNeg(mb.inputNetWeight, "وزن خالص ورودی ذوب شماره $index1Based")
        requireFiniteNonNeg(mb.inputWeight750Eq, "هم‌ارز ۷۵۰ ورودی ذوب شماره $index1Based")
        requireFiniteNonNeg(mb.outputNetWeight, "وزن خروجی ذوب شماره $index1Based")
        requireFiniteNonNeg(mb.outputWeight750Eq, "هم‌ارز ۷۵۰ خروجی ذوب شماره $index1Based")
        requireNonNeg(mb.meltingFeeTotal, "هزینه ذوب شماره $index1Based")
        requireNonNeg(mb.totalCostBasis, "بهای تمام‌شده ذوب شماره $index1Based")
        requireNonNeg(mb.outputMarketValueTotal, "ارزش بازار خروجی ذوب شماره $index1Based")
        requireFinite(mb.weightDiff750Eq, "تغییر وزن ذوب شماره $index1Based")
    }

    fun validateCheque(ch: ChequeEntity, index1Based: Int) {
        ChequeValidation.validateCheque(ch, "شماره $index1Based")
    }

    fun validatePriceAlert(al: PriceAlertEntity, index1Based: Int) {
        requireFiniteNonNeg(al.targetPrice, "قیمت هدف هشدار شماره $index1Based")
        al.lastTriggeredPrice?.let { requireFinite(it, "آخرین قیمت فعال‌سازی هشدار شماره $index1Based") }
    }

    fun validateInventoryPartEvent(ev: InventoryPartEventEntity, index1Based: Int) {
        if (ev.eventType.isBlank()) {
            throw IllegalArgumentException("نوع رویداد تاریخچه انبار شماره $index1Based خالی است.")
        }
        if (ev.quantityBefore < 0 || ev.quantityAfter < 0) {
            throw IllegalArgumentException("تعداد منفی در رکورد تاریخچه انبار شماره $index1Based")
        }
        requireFiniteNonNeg(ev.weightBefore, "وزن قبلی در رکورد تاریخچه انبار شماره $index1Based")
        requireFiniteNonNeg(ev.weightAfter, "وزن بعدی در رکورد تاریخچه انبار شماره $index1Based")
        if (ev.carat < 0 || ev.carat > 1000) {
            throw IllegalArgumentException("عیار نامعتبر (${ev.carat}) در رکورد تاریخچه انبار شماره $index1Based")
        }
        requireNonNeg(ev.costBasisAllocated, "بهای تمام‌شده تخصیصی در رکورد تاریخچه انبار شماره $index1Based")
    }

    private fun collectAndCheckGoldItemImageRefs(
        items: List<InvoiceGoldItem>,
        ownerLabel: String,
        validateImageRefsSafe: Boolean,
        referencedImagesSink: MutableSet<String>?
    ) {
        if (!validateImageRefsSafe && referencedImagesSink == null) return
        for (it in items) {
            val uri = it.imageUri.trim()
            if (uri.isEmpty()) continue
            val canonical = ProductImageStorage.normalizeToCanonicalRef(uri)
            if (canonical == null) {
                if (validateImageRefsSafe) {
                    throw SecurityException("مسیر تصویر نامعتبر در اقلام $ownerLabel شناسایی شد.")
                }
            } else {
                referencedImagesSink?.add(canonical)
            }
        }
    }

    private val EMPTY_LONG_ARRAY = LongArray(0)

    private val APPLIED_CREDIT_DETAIL_MONEY_KEYS = arrayOf(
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
    )
}
