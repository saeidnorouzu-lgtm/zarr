package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cheques",
    indices = [
        Index(
            value = ["dueTimestamp", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC]
        ),
        Index(
            value = ["type", "dueTimestamp", "id"],
            orders = [Index.Order.ASC, Index.Order.ASC, Index.Order.DESC]
        ),
        Index(value = ["hasAlarm", "status"])
    ]
)
data class ChequeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val type: String, // TYPE_RECEIVABLE or TYPE_PAYABLE
    val chequeNumber: String, // شماره سریال یا شماره صیادی ۱۶ رقمی
    val bankName: String, // نام بانک
    val accountHolder: String, // صادرکننده یا دریافت‌کننده (مشتری یا بنکدار)
    val amount: Long, // مبلغ به تومان (عدد صحیح)
    val issueDateShamsi: String, // تاریخ صدور شمسی
    val dueDateShamsi: String, // تاریخ سررسید شمسی
    val dueTimestamp: Long = 0L, // تایم‌استمپ تقریبی سررسید برای سورت
    val status: String = STATUS_IN_PROGRESS, // وضعیت چک
    val hasAlarm: Boolean = true, // هشدار فعال است؟
    val alarmDaysBefore: Int = 1, // چند روز قبل از سررسید یادآوری کند (0: همان روز، 1: یک روز قبل، و...)
    val description: String = "", // بابت / توضیحات
    val registeredDateShamsi: String = "", // تاریخ ثبت
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_RECEIVABLE = "دریافتی" // دریافتی از مشتری
        const val TYPE_PAYABLE = "پرداختی" // پرداختی به بنکدار / همکار

        const val STATUS_IN_PROGRESS = "در جریان"
        const val STATUS_PASSED = "پاس شده"
        const val STATUS_BOUNCED = "برگشتی"
        const val STATUS_SPENT = "خرج شده"
    }
}
