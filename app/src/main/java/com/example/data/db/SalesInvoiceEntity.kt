package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "sales_invoices",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["invoiceNumber"]),
        Index(value = ["customerPhone", "timestamp"]),
        Index(value = ["customerId", "timestamp"]),
        Index(
            value = ["isSettled", "isVoided", "dueTimestamp", "timestamp"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.ASC, Index.Order.DESC]
        ),
        Index(value = ["appliedCreditId"])
    ]
)
data class SalesInvoiceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val invoiceNumber: String,
    val dateShamsi: String,
    val timestamp: Long = System.currentTimeMillis(),
    val customerId: Long = 0L,
    val customerName: String,
    val customerPhone: String,
    val itemTitle: String,
    val goldType: String,
    val carat: Int = 750,
    val grossWeight: Double,
    val stoneDeductionWeight: Double = 0.0,
    val netGoldWeight: Double,
    val pricePerGram: Long,
    val mesghalPrice: Long = 0L,
    val wagePercent: Double = 0.0,
    val wageAmount: Long = 0L,
    val profitPercent: Double = 0.0,
    val profitAmount: Long = 0L,
    val taxPercent: Double = 0.0,
    val taxAmount: Long = 0L,
    val accessoriesPrice: Long = 0L,
    val discountAmount: Long = 0L,
    val finalPrice: Long,
    val notes: String = "",
    // Payment & Installment Information (واحد تمام مبالغ پولی: تومان صحیح)
    val paymentMethod: String = "CASH", // "CASH", "POS", "INSTALLMENT"
    val installmentPrepaymentMethod: String = "POS", // "CASH", "POS"
    val paidAmount: Long = finalPrice,
    val remainingAmount: Long = 0L,
    val isSettled: Boolean = true,
    val dueDateShamsi: String = "",
    val dueTimestamp: Long = 0L,
    val hasDueReminder: Boolean = true,
    val bankAccountInfo: String = "",
    val itemsJson: String = "",
    val installmentsJson: String = "",
    val invoiceType: String = "SELL", // "SELL" (فروش به مشتری) یا "BUY" (خرید از مشتری)
    val isVoided: Boolean = false,
    val voidReason: String = "",
    val voidTimestamp: Long = 0L,
    val returnedItemsJson: String = "",
    val refundReceiptJson: String = "",
    val appliedCreditId: Long = 0L,
    val appliedCreditAmount: Long = 0L,
    val appliedCreditDetailsJson: String = "",
    val creditRefundToCustomerAmount: Long = 0L,
    val creditRefundToCustomerMethod: String = "",
    val creditRefundToCustomerInfo: String = "",
    val replacedByInvoiceNumber: String = "",
    val replacesInvoiceNumber: String = ""
)
