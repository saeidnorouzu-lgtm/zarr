package com.example.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * مدل حساب یا کارت یا شماره شبای مشتری (فروشنده طلا به فروشگاه)
 */
data class CustomerBankAccount(
    val id: String = java.util.UUID.randomUUID().toString(),
    val bankName: String = "",
    val cardNumber: String = "",
    val accountNumber: String = "",
    val shabaNumber: String = "",
    val ownerName: String = ""
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("bankName", bankName)
            put("cardNumber", cardNumber)
            put("accountNumber", accountNumber)
            put("shabaNumber", shabaNumber)
            put("ownerName", ownerName)
        }
    }

    val displaySummary: String
        get() {
            val parts = mutableListOf<String>()
            if (bankName.isNotBlank()) parts.add(bankName)
            if (cardNumber.isNotBlank()) parts.add("کارت: $cardNumber")
            if (accountNumber.isNotBlank()) parts.add("حساب: $accountNumber")
            if (shabaNumber.isNotBlank()) parts.add("شبا: $shabaNumber")
            return if (parts.isNotEmpty()) parts.joinToString(" | ") else "اطلاعات حساب بانکی"
        }

    fun getDisplayNumber(type: String): String {
        return when (type) {
            "CARD" -> cardNumber
            "ACCOUNT" -> accountNumber
            "SHABA" -> shabaNumber
            "CASH" -> "نقدی"
            else -> cardNumber.ifBlank { accountNumber.ifBlank { shabaNumber } }
        }
    }

    val displayShort: String
        get() {
            val b = bankName.ifBlank { "بانک" }
            val num = when {
                cardNumber.isNotBlank() -> "کارت: $cardNumber"
                accountNumber.isNotBlank() -> "حساب: $accountNumber"
                shabaNumber.isNotBlank() -> "شبا: $shabaNumber"
                else -> ""
            }
            return if (num.isNotBlank()) "$b ($num)" else b
        }

    companion object {
        fun fromJson(obj: JSONObject): CustomerBankAccount {
            return CustomerBankAccount(
                id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                bankName = obj.optString("bankName", ""),
                cardNumber = obj.optString("cardNumber", ""),
                accountNumber = obj.optString("accountNumber", ""),
                shabaNumber = obj.optString("shabaNumber", ""),
                ownerName = obj.optString("ownerName", "")
            )
        }

        fun parseList(json: String?): List<CustomerBankAccount> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                val list = mutableListOf<CustomerBankAccount>()
                for (i in 0 until array.length()) {
                    list.add(fromJson(array.getJSONObject(i)))
                }
                list
            } catch (e: Exception) {
                emptyList()
            }
        }

        fun toJsonArray(list: List<CustomerBankAccount>): String {
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            return array.toString()
        }
    }
}
