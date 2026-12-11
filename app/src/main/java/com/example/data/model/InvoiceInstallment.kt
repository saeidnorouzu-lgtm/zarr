package com.example.data.model

import com.example.data.util.MoneyMath
import org.json.JSONArray
import org.json.JSONObject

data class InvoiceInstallment(
    val id: String = java.util.UUID.randomUUID().toString(),
    val installmentNumber: Int = 1,
    val amount: Long = 0L,
    val dueDateShamsi: String = "",
    val dueTimestamp: Long = 0L,
    val isPaid: Boolean = false,
    val paidDateShamsi: String = "",
    val paidTimestamp: Long = 0L,
    val paymentMethod: String = "POS",
    val notes: String = ""
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("installmentNumber", installmentNumber)
            put("amount", amount)
            put("dueDateShamsi", dueDateShamsi)
            put("dueTimestamp", dueTimestamp)
            put("isPaid", isPaid)
            put("paidDateShamsi", paidDateShamsi)
            put("paidTimestamp", paidTimestamp)
            put("paymentMethod", paymentMethod)
            put("notes", notes)
        }
    }

    companion object {
        fun fromJson(json: JSONObject, strict: Boolean = false): InvoiceInstallment {
            val rawId = json.optString("id", "").trim()
            val resolvedId = if (strict) {
                if (rawId.isEmpty()) {
                    throw IllegalArgumentException("شناسه قسط در داده‌های مالی نامعتبر یا خالی است.")
                }
                rawId
            } else {
                rawId.ifEmpty { java.util.UUID.randomUUID().toString() }
            }
            val amt = MoneyMath.jsonToToman(json, "amount", 0L, strict = strict, required = strict)
            if (strict && amt < 0L) {
                throw IllegalArgumentException("مبلغ قسط در داده‌های مالی نمی‌تواند منفی باشد.")
            }
            val instNumber = json.optInt("installmentNumber", 1)
            if (strict && instNumber <= 0) {
                throw IllegalArgumentException("شماره قسط در داده‌های مالی باید عددی مثبت باشد.")
            }
            return InvoiceInstallment(
                id = resolvedId,
                installmentNumber = instNumber,
                amount = amt,
                dueDateShamsi = json.optString("dueDateShamsi", ""),
                dueTimestamp = json.optLong("dueTimestamp", 0L),
                isPaid = json.optBoolean("isPaid", false),
                paidDateShamsi = json.optString("paidDateShamsi", ""),
                paidTimestamp = json.optLong("paidTimestamp", 0L),
                paymentMethod = json.optString("paymentMethod", "POS"),
                notes = json.optString("notes", "")
            )
        }

        fun listToJson(list: List<InvoiceInstallment>): String {
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            return array.toString()
        }

        fun listFromJson(jsonStr: String): List<InvoiceInstallment> {
            if (jsonStr.isBlank()) return emptyList()
            return try {
                val array = JSONArray(jsonStr)
                val list = mutableListOf<InvoiceInstallment>()
                for (i in 0 until array.length()) {
                    list.add(fromJson(array.getJSONObject(i), strict = false))
                }
                list.sortedBy { it.installmentNumber }
            } catch (_: Exception) {
                emptyList()
            }
        }

        /**
         * پردازش سخت‌گیرانه JSON اقساط برای عملیات مالی، تسویه و اعتبارسنجی بکاپ.
         * در صورت خرابی ساختار JSON یا مقادیر نامعتبر، به‌جای لیست خالی استثنا صادر می‌کند.
         */
        fun listFromJsonStrict(jsonStr: String): List<InvoiceInstallment> {
            if (jsonStr.isBlank()) return emptyList()
            val array = try {
                JSONArray(jsonStr)
            } catch (e: Exception) {
                throw IllegalArgumentException("ساختار JSON اقساط فاکتور خراب است.", e)
            }
            val list = mutableListOf<InvoiceInstallment>()
            for (i in 0 until array.length()) {
                val obj = try {
                    array.getJSONObject(i)
                } catch (e: Exception) {
                    throw IllegalArgumentException("آیتم شماره ${i + 1} در JSON اقساط فاکتور نامعتبر است.", e)
                }
                list.add(fromJson(obj, strict = true))
            }
            return list.sortedBy { it.installmentNumber }
        }
    }
}
