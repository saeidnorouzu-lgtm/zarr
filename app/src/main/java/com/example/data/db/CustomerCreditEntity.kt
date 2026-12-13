package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customer_credits",
    indices = [
        Index(
            value = ["status", "createdAt", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.DESC]
        ),
        Index(value = ["createdAt"]),
        Index(value = ["customerPhone"]),
        Index(value = ["customerId"]),
        Index(value = ["sourceInvoiceId"]),
        Index(value = ["consumedInvoiceId"])
    ]
)
data class CustomerCreditEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val customerId: Long = 0,
    val customerName: String = "",
    val customerPhone: String = "",
    val sourceInvoiceId: Long = 0,
    val sourceInvoiceNumber: String = "",
    val sourceDateShamsi: String = "",
    val sourceTimestamp: Long = 0L,
    val returnedItemsJson: String = "",
    val originalAmount: Long = 0L,
    val usedAmount: Long = 0L,
    val originalNetWeight: Double = 0.0,
    val originalPricePerGram: Long = 0L,
    val notes: String = "",
    val status: String = STATUS_ACTIVE, // "ACTIVE", "CONSUMED", "CANCELLED"
    val consumedInvoiceId: Long = 0L,
    val consumedInvoiceNumber: String = "",
    val consumedTimestamp: Long = 0L,
    val consumedDateShamsi: String = "",
    val todayGoldPrice18kUsed: Long = 0L,
    val revaluedCreditAmount: Long = 0L,
    val newInvoiceFinalPrice: Long = 0L,
    val settlementDirection: String = "", // "", "CUSTOMER_PAYS", "EXACT_ZERO", "STORE_REFUNDS"
    val netDifferenceAmount: Long = 0L,
    val refundToCustomerMethod: String = "", // "", "CASH", "BANK_TRANSFER"
    val refundToCustomerInfo: String = "",
    val creditKind: String = KIND_GOLD_WEIGHT, // "GOLD_WEIGHT", "FIXED_TOMAN"
    val originType: String = ORIGIN_VOID_RETURN, // "VOID_RETURN", "MANUAL_PRIOR_BALANCE", "MANUAL_DEPOSIT", "MANUAL_GOLD_CREDIT", "GOLD_SURPLUS"
    val manualPaymentMethod: String = "", // برای بیعانه دستی: "CASH", "POS", "DEPOSIT"
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_CONSUMED = "CONSUMED"
        const val STATUS_CANCELLED = "CANCELLED"

        const val KIND_GOLD_WEIGHT = "GOLD_WEIGHT"
        const val KIND_FIXED_TOMAN = "FIXED_TOMAN"

        const val ORIGIN_VOID_RETURN = "VOID_RETURN"
        const val ORIGIN_MANUAL_PRIOR_BALANCE = "MANUAL_PRIOR_BALANCE"
        const val ORIGIN_MANUAL_DEPOSIT = "MANUAL_DEPOSIT"
        const val ORIGIN_MANUAL_GOLD_CREDIT = "MANUAL_GOLD_CREDIT"
        const val ORIGIN_GOLD_SURPLUS = "GOLD_SURPLUS"

        const val DIRECTION_CUSTOMER_PAYS = "CUSTOMER_PAYS"
        const val DIRECTION_EXACT_ZERO = "EXACT_ZERO"
        const val DIRECTION_STORE_REFUNDS = "STORE_REFUNDS"
    }
}
