package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * جدول append-only تاریخچه کامل و مستقل رویدادهای هر پارت انبار (Schema 36+).
 *
 * اصول طراحی:
 * - بدون ForeignKey / ON DELETE CASCADE تا پس از حذف کامل یک پارت نیز تاریخچه و اسنپ‌شات
 *   بارکد و عنوان آن برای حسابرسی مدیر فروشگاه حفظ شود.
 * - پوشش کامل همه دسته‌ها: طلای استاندارد، پارت‌های چندعددی، سکه/پارسیان/شمش با بارکد سریالی
 *   ([affectedSerials]) و طلای آبشده ([weightBefore]/[weightAfter]، [carat]، [assayNumber]، [relatedBatchId]).
 * - آماده برای توسعه چندفروشنده‌ای آینده با ستون‌های [actorId] و [actorName].
 */
@Entity(
    tableName = "inventory_part_events",
    indices = [
        Index(
            name = "index_inventory_part_events_itemId_timestamp_id",
            value = ["itemId", "timestamp", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.DESC]
        ),
        Index(
            name = "index_inventory_part_events_familyId_timestamp_id",
            value = ["familyId", "timestamp", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.DESC]
        ),
        Index(
            name = "index_inventory_part_events_timestamp_id",
            value = ["timestamp", "id"],
            orders = [Index.Order.DESC, Index.Order.DESC]
        ),
        Index(
            name = "index_inventory_part_events_eventType_timestamp_id",
            value = ["eventType", "timestamp", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.DESC]
        ),
        Index(
            name = "index_inventory_part_events_actorId_timestamp_id",
            value = ["actorId", "timestamp", "id"],
            orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.DESC]
        ),
        Index(
            name = "index_inventory_part_events_barcode",
            value = ["barcode"]
        )
    ]
)
data class InventoryPartEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    /** شناسه پارت در جدول inventory (حتی پس از حذف پارت جهت ردیابی حفظ می‌شود) */
    val itemId: Long,

    /** شناسه خانواده مدل (parentId > 0 ? parentId : id) — در صورت ارتقای سرگروه remapped می‌شود */
    val familyId: Long,

    /** اسنپ‌شات بارکد پایه پارت در زمان وقوع رویداد */
    @ColumnInfo(collate = ColumnInfo.NOCASE)
    val barcode: String,

    /** اسنپ‌شات عنوان پارت در زمان وقوع رویداد */
    val itemTitle: String,

    /** اسنپ‌شات دسته‌بندی/نوع طلا در زمان وقوع رویداد */
    val goldType: String = "",

    /** نوع رویداد (از ثابت‌های EVENT_*) */
    val eventType: String,

    /** زمان دقیق وقوع رویداد (Epoch Millis) */
    val timestamp: Long,

    /** موقعیت مبدا (در انتقال، تعمیر، ذوب و...) */
    val fromLocation: String = "",

    /** موقعیت مقصد */
    val toLocation: String = "",

    /** وضعیت قبل از عملیات */
    val fromStatus: String = "",

    /** وضعیت بعد از عملیات */
    val toStatus: String = "",

    /** تعداد قبل از عملیات */
    val quantityBefore: Int = 0,

    /** تعداد بعد از عملیات */
    val quantityAfter: Int = 0,

    /** وزن مؤثر (خالص یا کل) قبل از عملیات به گرم */
    val weightBefore: Double = 0.0,

    /** وزن مؤثر (خالص یا کل) بعد از عملیات به گرم */
    val weightAfter: Double = 0.0,

    /** عیار طلا (به‌ویژه برای آبشده، شمش و تغییرات عیار) */
    val carat: Int = 0,

    /** شماره انگ / ری‌گیری (برای آبشده) */
    val assayNumber: String = "",

    /** شماره فاکتور مرتبط (فروش، فروش جزئی، مرجوعی) */
    val invoiceNumber: String = "",

    /** شناسه رکورد مرتبط (مانند شناسه MeltBatchEntity یا پارت مبدا/مقصد) */
    val relatedBatchId: Long = 0L,

    /** لیست CSV بارکدهای سریالی درگیر در این رویداد (سکه، پارسیان، شمش پلمپ‌شده) */
    val affectedSerials: String = "",

    /** شرح خوانای تغییرات و توضیحات (شامل دیف «قبل ← بعد» در ویرایش و یادداشت‌ها) */
    val changeSummary: String = "",

    /** شناسه کاربر/فروشنده انجام‌دهنده عملیات (آماده برای نسخه چندفروشنده‌ای آینده) */
    val actorId: String = "",

    /** نام نمایشی کاربر/فروشنده انجام‌دهنده عملیات */
    val actorName: String = "",

    /** سهم بهای تمام‌شده تخصیص‌یافته به این رویداد (تومان صحیح، INV-03B) */
    val costBasisAllocated: Long = 0L,

    /** وضعیت اعتبار بهای تمام‌شده رویداد (COMPLETE | PARTIAL | UNKNOWN یا خالی برای رویدادهای غیرمالی) */
    val costBasisStatus: String = ""
) {
    companion object {
        const val EVENT_CREATED = "CREATED"
        const val EVENT_LOCATION_TRANSFER = "LOCATION_TRANSFER"
        const val EVENT_EDITED = "EDITED"
        const val EVENT_SOLD = "SOLD"
        const val EVENT_PARTIAL_SOLD = "PARTIAL_SOLD"
        const val EVENT_RETURNED = "RETURNED"
        const val EVENT_RETURNED_TO_MANUFACTURER = "RETURNED_TO_MANUFACTURER"
        const val EVENT_REPAIR_SENT = "REPAIR_SENT"
        const val EVENT_REPAIR_COMPLETED = "REPAIR_COMPLETED"
        const val EVENT_MELT_SENT = "MELT_SENT"
        const val EVENT_MELT_COMPLETED = "MELT_COMPLETED"
        const val EVENT_MELT_CANCELLED = "MELT_CANCELLED"
        const val EVENT_STATUS_TOGGLED = "STATUS_TOGGLED"
        const val EVENT_DELETED = "DELETED"

        val ALL_EVENT_TYPES: Set<String> = setOf(
            EVENT_CREATED,
            EVENT_LOCATION_TRANSFER,
            EVENT_EDITED,
            EVENT_SOLD,
            EVENT_PARTIAL_SOLD,
            EVENT_RETURNED,
            EVENT_RETURNED_TO_MANUFACTURER,
            EVENT_REPAIR_SENT,
            EVENT_REPAIR_COMPLETED,
            EVENT_MELT_SENT,
            EVENT_MELT_COMPLETED,
            EVENT_MELT_CANCELLED,
            EVENT_STATUS_TOGGLED,
            EVENT_DELETED
        )
    }
}
