package com.example.data.util

import com.example.data.db.ChequeEntity
import com.example.ui.components.PersianFormatters
import java.util.Calendar

/**
 * اعتبارسنجی یکپارچه و مشترک چک‌ها برای ثبت، ویرایش و بازیابی فایل پشتیبان.
 * توجه: بر اساس منطق فعلی فرم ثبت چک (ChequeManagementBottomSheet)، شماره چک و نام بانک
 * به صورت عمدی اختیاری هستند و شماره سریال معمولی چک با شناسه صیادی ۱۶ رقمی محدود نمی‌شود.
 */
object ChequeValidation {

    const val MIN_ALARM_DAYS_BEFORE = 0
    const val MAX_ALARM_DAYS_BEFORE = 30

    val VALID_TYPES: Set<String> = setOf(
        ChequeEntity.TYPE_RECEIVABLE,
        ChequeEntity.TYPE_PAYABLE
    )

    val VALID_STATUSES: Set<String> = setOf(
        ChequeEntity.STATUS_IN_PROGRESS,
        ChequeEntity.STATUS_PASSED,
        ChequeEntity.STATUS_BOUNCED,
        ChequeEntity.STATUS_SPENT
    )

    /**
     * محاسبه تایم‌استمپ استاندارد ساعت ۱۰ صبح روز سررسید بر اساس تاریخ شمسی معتبر (هم‌راستا با فرم ثبت چک).
     */
    fun computeDueTimestamp(dueDateShamsi: String): Long {
        val parsed = PersianFormatters.parseShamsiDateTriple(dueDateShamsi)
            ?: throw IllegalArgumentException("تاریخ سررسید شمسی نامعتبر است.")
        val targetDate = PersianFormatters.jalaliToGregorian(parsed.year, parsed.month, parsed.day)
        val cal = Calendar.getInstance().apply {
            time = targetDate
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * اعتبارسنجی کامل یک رکورد چک و بازگرداندن نسخه نرمال‌شده (trim شده).
     * در صورت هرگونه مغایرت، [IllegalArgumentException] با پیام شفاف فارسی پرتاب می‌شود.
     */
    fun validateCheque(cheque: ChequeEntity, label: String = ""): ChequeEntity {
        val suffix = if (label.isNotBlank()) " $label" else ""

        // ۱. مبلغ مثبت و معتبر
        MoneyMath.requirePositiveToman(cheque.amount, "مبلغ چک$suffix")

        // ۲. نوع و وضعیت معتبر چک
        val cleanType = cheque.type.trim()
        if (cleanType !in VALID_TYPES) {
            throw IllegalArgumentException("نوع چک$suffix («$cleanType») معتبر نیست.")
        }
        val cleanStatus = cheque.status.trim()
        if (cleanStatus !in VALID_STATUSES) {
            throw IllegalArgumentException("وضعیت چک$suffix («$cleanStatus») معتبر نیست.")
        }

        // ۳. نام معتبر صاحب حساب یا طرف حساب
        val cleanHolder = cheque.accountHolder.trim()
        if (cleanHolder.isEmpty()) {
            throw IllegalArgumentException("نام صاحب حساب یا طرف حساب چک$suffix نمی‌تواند خالی باشد.")
        }

        // ۴. تاریخ شمسی معتبر سررسید
        val cleanDueDate = cheque.dueDateShamsi.trim()
        if (cleanDueDate.isEmpty()) {
            throw IllegalArgumentException("تاریخ سررسید چک$suffix نمی‌تواند خالی باشد.")
        }
        val parsedDueDate = PersianFormatters.parseShamsiDateTriple(cleanDueDate)
            ?: throw IllegalArgumentException("تاریخ سررسید شمسی چک$suffix («$cleanDueDate») معتبر نیست.")

        // تاریخ صدور در صورت وارد شدن باید معتبر باشد
        val cleanIssueDate = cheque.issueDateShamsi.trim()
        if (cleanIssueDate.isNotEmpty() && PersianFormatters.parseShamsiDateTriple(cleanIssueDate) == null) {
            throw IllegalArgumentException("تاریخ صدور شمسی چک$suffix («$cleanIssueDate») معتبر نیست.")
        }

        // ۵. تطابق تاریخ سررسید با dueTimestamp
        if (cheque.dueTimestamp <= 0L) {
            throw IllegalArgumentException("تایم‌استمپ سررسید چک$suffix معتبر نیست.")
        }
        val tsCal = Calendar.getInstance().apply { timeInMillis = cheque.dueTimestamp }
        val tsJalali = PersianFormatters.gregorianToJalali(
            tsCal.get(Calendar.YEAR),
            tsCal.get(Calendar.MONTH) + 1,
            tsCal.get(Calendar.DAY_OF_MONTH)
        )
        if (tsJalali != parsedDueDate) {
            throw IllegalArgumentException(
                "تاریخ سررسید چک$suffix ($cleanDueDate) با تایم‌استمپ ثبت‌شده همخوانی ندارد."
            )
        }

        // ۶. تعداد روزهای یادآوری معتبر
        if (cheque.alarmDaysBefore !in MIN_ALARM_DAYS_BEFORE..MAX_ALARM_DAYS_BEFORE) {
            throw IllegalArgumentException(
                "تعداد روزهای یادآوری چک$suffix (${cheque.alarmDaysBefore}) باید بین $MIN_ALARM_DAYS_BEFORE تا $MAX_ALARM_DAYS_BEFORE روز باشد."
            )
        }

        return cheque.copy(
            type = cleanType,
            status = cleanStatus,
            chequeNumber = cheque.chequeNumber.trim(),
            bankName = cheque.bankName.trim(),
            accountHolder = cleanHolder,
            issueDateShamsi = cleanIssueDate,
            dueDateShamsi = cleanDueDate,
            description = cheque.description.trim()
        )
    }
}
