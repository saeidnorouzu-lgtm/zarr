package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * انتیتی ثبت عملیات ذوب طلای مرجوعی و تطبیق کامل وزنی و مالی (سود و زیان ذوب)
 * هماهنگ با انبار (Parent ID مدل آبشده) و ترازنامه وزنی طلا و سود و زیان
 */
@Entity(
    tableName = "melt_batches",
    indices = [
        Index(value = ["abshodehFamilyId"]),
        Index(value = ["status"])
    ]
)
data class MeltBatchEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val abshodehFamilyId: Long = 0L, // شناسه والد (Parent ID) مدل آبشده در انبار
    val abshodehBarcode: String = "",
    val title: String = "طلای آبشده (ذوب مرجوعی)",
    val status: String = STATUS_IN_MELTING, // در حال ذوب / تکمیل شده
    val sourceItemIdsCsv: String = "",
    val sourceBarcodesSummary: String = "",
    val sourceItemCount: Int = 0,

    // مشخصات ورودی قبل از ذوب
    val inputGrossWeight: Double = 0.0,
    val inputStoneWeight: Double = 0.0,
    val inputNetWeight: Double = 0.0,
    val inputWeight750Eq: Double = 0.0,
    val weightedAvgPurchasePricePerGram: Long = 0L,
    val totalRawPurchaseValue: Long = 0L,

    // تفکیک افت ارزش و هزینه‌های ذوب (تومان صحیح)
    val lostPurchaseWageTotal: Long = 0L,
    val lostAccessoriesTotal: Long = 0L,
    val lostStoneValueTotal: Long = 0L,
    val meltingFeeTotal: Long = 0L,
    val totalCostBasis: Long = 0L, // جمع کل بهای تمام‌شده (طلای خام + اجرت خرید + متعلقات + کسر سنگ + هزینه ذوب)

    // مشخصات خروجی پس از اتمام ذوب و ری‌گیری
    val outputNetWeight: Double = 0.0,
    val outputCarat: Int = 750,
    val outputWeight750Eq: Double = 0.0,
    val weightDiff750Eq: Double = 0.0, // مثبت = مازاد، منفی = کسری جرم/کوره و افت عیار
    val ingotCount: Int = 1,
    val ingotWeightsSummary: String = "",
    val assayNumber: String = "",

    // محاسبات مالی و سود/زیان ذوب (تومان صحیح)
    val marketGoldPrice18kUsed: Long = 0L,
    val outputMarketValueTotal: Long = 0L,
    val weightChangeValueToman: Long = 0L,
    val totalValueDropToman: Long = 0L, // جمع افت ارزش (سنگ + متعلقات + اجرت + هزینه ذوب)
    val netMeltProfitOrLoss: Long = 0L, // outputMarketValueTotal - totalCostBasis

    val sentAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L,
    val notes: String = ""
) {
    companion object {
        const val STATUS_IN_MELTING = "در حال ذوب"
        const val STATUS_COMPLETED = "تکمیل شده"
    }
}
