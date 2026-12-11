package com.example.data.model

import com.example.data.util.MoneyMath
import org.json.JSONArray
import org.json.JSONObject

/**
 * مدل منبع و مبدا پرداخت وجه عودت فاکتور (مشابه صدور فاکتور خرید با امکان افزودن چند مبدا)
 */
data class RefundPaymentSource(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sourceType: String = "STORE_ACCOUNT", // "STORE_ACCOUNT" یا "THIRD_PARTY"
    val storeBankTitle: String = "",
    val destinationType: String = "CARD", // "CARD", "ACCOUNT", "SHABA", "CASH"
    val amount: Long = 0L,
    val thirdPartyPayerName: String = "",
    val thirdPartyDate: String = "",
    val targetCustomerAccount: String = "",
    val trackingCode: String = "",
    val paymentDate: String = ""
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("sourceType", sourceType)
            put("storeBankTitle", storeBankTitle)
            put("destinationType", destinationType)
            put("amount", amount)
            put("thirdPartyPayerName", thirdPartyPayerName)
            put("thirdPartyDate", thirdPartyDate)
            put("targetCustomerAccount", targetCustomerAccount)
            put("trackingCode", trackingCode)
            put("paymentDate", paymentDate)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject, strict: Boolean = false): RefundPaymentSource {
            val amt = MoneyMath.jsonToToman(obj, "amount", 0L, strict = strict, required = strict)
            if (strict && amt < 0L) {
                throw IllegalArgumentException("مبلغ منبع عودت وجه نمی‌تواند منفی باشد.")
            }
            return RefundPaymentSource(
                id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                sourceType = obj.optString("sourceType", "STORE_ACCOUNT"),
                storeBankTitle = obj.optString("storeBankTitle", ""),
                destinationType = obj.optString("destinationType", "CARD"),
                amount = amt,
                thirdPartyPayerName = obj.optString("thirdPartyPayerName", ""),
                thirdPartyDate = obj.optString("thirdPartyDate", ""),
                targetCustomerAccount = obj.optString("targetCustomerAccount", ""),
                trackingCode = obj.optString("trackingCode", ""),
                paymentDate = obj.optString("paymentDate", "")
            )
        }
    }
}

/**
 * مدل داده‌ای رسید رسمی عودت وجه و مرجوعی طلا
 */
data class RefundReceipt(
    val id: String = java.util.UUID.randomUUID().toString(),
    val invoiceNumber: String,
    val refundReceiptNumber: String = "REF-${(System.currentTimeMillis() % 1000000).toString().padStart(6, '0')}",
    val customerName: String,
    val customerPhone: String,
    val customerCardNumber: String = "",
    val customerShebaNumber: String = "",
    val customerAccountNumber: String = "",
    val customerBankName: String = "",
    val refundAmount: Long = 0L,
    val refundMethod: String = "STORE_ACCOUNT", // "STORE_ACCOUNT", "THIRD_PARTY", "COMBINED", "CASH", "CARD_TO_CARD"
    val trackingCode: String = "",
    val dateShamsi: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val returnedItems: List<InvoiceGoldItem> = emptyList(),
    val notes: String = "",
    // مبداهای پرداخت عودت وجه (همانند فاکتور رسمی خرید با امکان افزودن چند مبدا)
    val paymentSources: List<RefundPaymentSource> = emptyList(),
    // تفکیک خلاصه مبالغ (تومان صحیح)
    val cardRefundAmount: Long = 0L,
    val shabaRefundAmount: Long = 0L,
    val accountRefundAmount: Long = 0L,
    val cashRefundAmount: Long = 0L,
    val creditRefundAmount: Long = 0L,
    val debtOffsetAmount: Long = 0L
) {
    val isDebtOffsetOnly: Boolean
        get() = refundMethod == METHOD_DEBT_OFFSET ||
            (refundMethod != METHOD_STORE_CREDIT && refundAmount <= 0L && debtOffsetAmount > 0L)

    val isStoreCredit: Boolean
        get() = refundMethod == METHOD_STORE_CREDIT

    fun resolveDebtOffsetAmount(returnedTotal: Long): Long {
        if (debtOffsetAmount > 0L) return debtOffsetAmount
        if (refundMethod == METHOD_DEBT_OFFSET) return returnedTotal.coerceAtLeast(0L)
        return (returnedTotal - refundAmount.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun toJson(): String {
        val obj = JSONObject().apply {
            put("id", id)
            put("invoiceNumber", invoiceNumber)
            put("refundReceiptNumber", refundReceiptNumber)
            put("customerName", customerName)
            put("customerPhone", customerPhone)
            put("customerCardNumber", customerCardNumber)
            put("customerShebaNumber", customerShebaNumber)
            put("customerAccountNumber", customerAccountNumber)
            put("customerBankName", customerBankName)
            put("refundAmount", refundAmount)
            put("refundMethod", refundMethod)
            put("trackingCode", trackingCode)
            put("dateShamsi", dateShamsi)
            put("timestamp", timestamp)
            put("notes", notes)
            put("cardRefundAmount", cardRefundAmount)
            put("shabaRefundAmount", shabaRefundAmount)
            put("accountRefundAmount", accountRefundAmount)
            put("cashRefundAmount", cashRefundAmount)
            put("creditRefundAmount", creditRefundAmount)
            put("debtOffsetAmount", debtOffsetAmount)
            val itemsArr = JSONArray()
            returnedItems.forEach { itemsArr.put(it.toJson()) }
            put("returnedItems", itemsArr)

            val sourcesArr = JSONArray()
            paymentSources.forEach { sourcesArr.put(it.toJson()) }
            put("paymentSources", sourcesArr)
        }
        return obj.toString()
    }

    companion object {
        const val METHOD_DEBT_OFFSET = "DEBT_OFFSET"
        const val METHOD_STORE_CREDIT = "STORE_CREDIT"

        private fun parseReceiptInternal(jsonStr: String, strict: Boolean): RefundReceipt {
            val obj = JSONObject(jsonStr)
            val itemsArr = obj.optJSONArray("returnedItems")
            if (strict && obj.has("returnedItems") && !obj.isNull("returnedItems") && itemsArr == null) {
                throw IllegalArgumentException("فهرست اقلام رسید عودت نامعتبر است.")
            }
            val itemsList = mutableListOf<InvoiceGoldItem>()
            if (itemsArr != null) {
                for (i in 0 until itemsArr.length()) {
                    itemsList.add(InvoiceGoldItem.fromJson(itemsArr.getJSONObject(i), strict = strict))
                }
            }

            val sourcesArr = obj.optJSONArray("paymentSources")
            if (strict && obj.has("paymentSources") && !obj.isNull("paymentSources") && sourcesArr == null) {
                throw IllegalArgumentException("فهرست منابع پرداخت رسید عودت نامعتبر است.")
            }
            val sourcesList = mutableListOf<RefundPaymentSource>()
            if (sourcesArr != null) {
                for (i in 0 until sourcesArr.length()) {
                    sourcesList.add(RefundPaymentSource.fromJson(sourcesArr.getJSONObject(i), strict = strict))
                }
            }

            val refundAmt = MoneyMath.jsonToToman(obj, "refundAmount", 0L, strict = strict, required = strict)
            val cardAmt = MoneyMath.jsonToToman(obj, "cardRefundAmount", 0L, strict = strict)
            val shabaAmt = MoneyMath.jsonToToman(obj, "shabaRefundAmount", 0L, strict = strict)
            val accAmt = MoneyMath.jsonToToman(obj, "accountRefundAmount", 0L, strict = strict)
            val cashAmt = MoneyMath.jsonToToman(obj, "cashRefundAmount", 0L, strict = strict)
            val credAmt = MoneyMath.jsonToToman(obj, "creditRefundAmount", 0L, strict = strict)
            val offsetAmt = MoneyMath.jsonToToman(obj, "debtOffsetAmount", 0L, strict = strict)
            if (strict && (refundAmt < 0L || cardAmt < 0L || shabaAmt < 0L || accAmt < 0L || cashAmt < 0L || credAmt < 0L || offsetAmt < 0L)) {
                throw IllegalArgumentException("مبلغ منفی در رسید عودت وجه مجاز نیست.")
            }

            return RefundReceipt(
                id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                invoiceNumber = obj.optString("invoiceNumber", ""),
                refundReceiptNumber = obj.optString("refundReceiptNumber", "REF-000000"),
                customerName = obj.optString("customerName", ""),
                customerPhone = obj.optString("customerPhone", ""),
                customerCardNumber = obj.optString("customerCardNumber", ""),
                customerShebaNumber = obj.optString("customerShebaNumber", ""),
                customerAccountNumber = obj.optString("customerAccountNumber", ""),
                customerBankName = obj.optString("customerBankName", ""),
                refundAmount = refundAmt,
                refundMethod = obj.optString("refundMethod", "STORE_ACCOUNT"),
                trackingCode = obj.optString("trackingCode", ""),
                dateShamsi = obj.optString("dateShamsi", ""),
                timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                returnedItems = itemsList,
                notes = obj.optString("notes", ""),
                paymentSources = sourcesList,
                cardRefundAmount = cardAmt,
                shabaRefundAmount = shabaAmt,
                accountRefundAmount = accAmt,
                cashRefundAmount = cashAmt,
                creditRefundAmount = credAmt,
                debtOffsetAmount = offsetAmt
            )
        }

        fun fromJson(jsonStr: String): RefundReceipt? {
            if (jsonStr.isBlank()) return null
            return try {
                parseReceiptInternal(jsonStr, strict = false)
            } catch (_: Exception) {
                null
            }
        }

        /**
         * پردازش سخت‌گیرانه JSON رسید عودت و مرجوعی برای اعتبارسنجی حسابداری و بکاپ.
         */
        fun fromJsonStrict(jsonStr: String): RefundReceipt? {
            if (jsonStr.isBlank()) return null
            return try {
                parseReceiptInternal(jsonStr, strict = true)
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (e: Exception) {
                throw IllegalArgumentException("ساختار JSON رسید عودت و مرجوعی خراب است.", e)
            }
        }
    }
}
