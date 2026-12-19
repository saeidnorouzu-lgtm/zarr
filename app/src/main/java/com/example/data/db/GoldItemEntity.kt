package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * انتیتی پایگاه‌داده برای مدیریت موجودی انبار طلا و جواهر
 */
@Entity(
    tableName = "inventory",
    indices = [
        Index(value = ["barcode"], unique = false),
        Index(value = ["status", "isActive"]),
        Index(value = ["location"]),
        Index(value = ["parentId"]),
        Index(value = ["soldInvoiceNumber"])
    ]
)
data class GoldItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val parentId: Long = 0L, // آیدی کالای مبدا/اصلی در صورت شارژ مجدد پارت جدید
    @ColumnInfo(collate = ColumnInfo.NOCASE)
    val barcode: String,
    val title: String = "مصنوع طلا",
    val goldType: String = "GOLD_18K",
    val weight: Double = 0.0, // وزن ناخالص (گرم)
    val carat: Int = 750, // عیار (۷۵۰، ۹۹۹ و...)
    val stoneWeight: Double = 0.0, // کسر سنگ/نگین
    val netWeight: Double = weight - stoneWeight, // وزن خالص
    val wagePercent: Double = 0.0, // درصد اجرت
    val wageAmount: Long = 0L, // اجرت ثابت (تومان صحیح)
    val purchasePricePerGram: Long = 0L, // قیمت خرید هر گرم (تومان صحیح)
    val status: String = STATUS_AVAILABLE, // موجود، در حال فروش، فروخته شده
    val createdAt: Long = System.currentTimeMillis(),
    val soldTimestamp: Long = 0L,
    val soldInvoiceNumber: String = "",
    val notes: String = "",
    val imageUri: String = "",
    val profitPercent: Double = 7.0,
    val quantity: Int = 1,
    val accessories: String = "",
    val location: String = LOCATION_SHOWCASE, // ویترین، گاوصندوق، کارگاه، پشت ویترین
    val meltingFee: Long = 0L, // هزینه ذوب و ری‌گیری (تومان صحیح) - مخصوص طلای آبشده
    val burnedExpense: Long = 0L, // هزینه سوخت‌شده (تومان صحیح) - اجرت خرید + متعلقات سوخت‌شده
    val assayNumber: String = "", // شماره انگ / آزمایشگاه
    val isActive: Boolean = true, // وضعیت فعال/غیرفعال بودن مدل و پارت در انبار و فروش
    val serialBarcodes: String = "", // لیست بارکدهای سریالی فعال پارت (با کاما جدا شده، مخصوص سکه پارسیان، شمش و سکه بانکی)
    val soldSerialBarcodes: String = "", // لیست بارکدهای سریالی فروخته‌شده از این پارت
    val purchaseWagePercent: Double = 0.0, // درصد اجرت خرید (INV-03B)
    val purchaseWageAmount: Long = 0L, // اجرت خرید ثابت (تومان صحیح)
    val purchaseTaxPercent: Double = 0.0, // درصد مالیات خرید (INV-03B)
    val accessoriesAmount: Long = 0L, // مبلغ ساختاریافته متعلقات خرید (تومان صحیح)
    val initialQuantity: Int = 0, // تعداد اولیه هنگام ثبت پارت (۰ یعنی نامشخص/قدیمی)
    val initialNetWeight: Double = 0.0, // وزن خالص اولیه هنگام ثبت پارت (گرم)
    val initialCostBasis: Long = 0L, // بهای تمام‌شده اولیه کل پارت (تومان صحیح)
    val remainingCostBasis: Long = 0L, // بهای تمام‌شده باقی‌مانده پارت (تومان صحیح)
    val costBasisStatus: String = COST_BASIS_UNKNOWN // COMPLETE | PARTIAL | UNKNOWN
) {
    companion object {
        const val STATUS_AVAILABLE = "موجود"
        const val STATUS_IN_SALE = "در حال فروش"
        const val STATUS_SOLD = "فروخته شده"
        const val STATUS_RETURNED = "مرجوعی"
        const val STATUS_IN_REPAIR = "در دست تعمیر"
        const val STATUS_IN_MELTING = "در حال ذوب"
        const val STATUS_MELTED = "ذوب شده"

        const val COST_BASIS_COMPLETE = "COMPLETE"
        const val COST_BASIS_PARTIAL = "PARTIAL"
        const val COST_BASIS_UNKNOWN = "UNKNOWN"

        const val LOCATION_SHOWCASE = "ویترین"
        const val LOCATION_SAFE = "گاوصندوق"
        const val LOCATION_WORKSHOP = "کارگاه"
        const val LOCATION_BACKSTOCK = "پشت ویترین"
        const val LOCATION_RETURNED = "مرجوعی"
        const val LOCATION_MELTING = "کوره ذوب"

        val ALL_LOCATIONS = listOf(
            LOCATION_SHOWCASE,
            LOCATION_SAFE,
            LOCATION_WORKSHOP,
            LOCATION_BACKSTOCK
        )
    }
}
