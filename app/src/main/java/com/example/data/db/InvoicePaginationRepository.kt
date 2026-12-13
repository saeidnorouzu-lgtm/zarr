package com.example.data.db

import com.example.data.util.InvoiceCardUiModel
import com.example.data.util.SellerInvoicesListProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

data class InvoicePageResult(
    val items: List<InvoiceCardUiModel>,
    val hasMore: Boolean,
    val lastTimestamp: Long,
    val lastId: Long
)

/**
 * صفحه‌بندی Keyset برای جدول sales_invoices (PERF-02):
 * - استفاده مستقیم از ایندکس timestamp بدون OFFSET (کارایی O(log N + pageSize) حتی در ۵۰٬۰۰۰ فاکتور)
 * - حفظ دقیق ترتیب (timestamp DESC, id DESC)، تمام تب‌ها، فیلتر نوع و جستجوی متنی/بارکد/JSON
 * - پیش‌پردازش کارت‌های صفحه روی Dispatchers.Default تا Main Thread بدون وقفه بماند
 */
object InvoicePaginationRepository {

    const val DEFAULT_PAGE_SIZE = 40

    fun escapeSqlLike(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder(trimmed.length + 4)
        for (ch in trimmed) {
            when (ch) {
                '\\', '%', '_' -> {
                    sb.append('\\')
                    sb.append(ch)
                }
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    suspend fun loadPage(
        dao: SalesInvoiceDao,
        selectedFilterTab: Int,
        selectedTypeFilter: String,
        searchQuery: String,
        cursorTimestamp: Long? = null,
        cursorId: Long? = null,
        pageSize: Int = DEFAULT_PAGE_SIZE,
        locale: Locale = Locale.getDefault()
    ): InvoicePageResult {
        val safePageSize = pageSize.coerceAtLeast(1)
        val fetchLimit = safePageSize + 1
        val escapedQuery = escapeSqlLike(searchQuery)
        val isUnfiltered = selectedFilterTab == 0 &&
            selectedTypeFilter == "ALL" &&
            escapedQuery.isEmpty()

        val rawRows = withContext(Dispatchers.IO) {
            if (cursorTimestamp == null || cursorId == null) {
                if (isUnfiltered) {
                    dao.getAllInvoicesFirstPage(fetchLimit)
                } else {
                    dao.getFilteredInvoicesFirstPage(
                        tab = selectedFilterTab,
                        typeFilter = selectedTypeFilter,
                        escapedQuery = escapedQuery,
                        limit = fetchLimit
                    )
                }
            } else {
                if (isUnfiltered) {
                    dao.getAllInvoicesNextPage(
                        cursorTimestamp = cursorTimestamp,
                        cursorId = cursorId,
                        limit = fetchLimit
                    )
                } else {
                    dao.getFilteredInvoicesNextPage(
                        tab = selectedFilterTab,
                        typeFilter = selectedTypeFilter,
                        escapedQuery = escapedQuery,
                        cursorTimestamp = cursorTimestamp,
                        cursorId = cursorId,
                        limit = fetchLimit
                    )
                }
            }
        }

        val hasMore = rawRows.size > safePageSize
        val pageRows = if (hasMore) rawRows.subList(0, safePageSize) else rawRows

        val uiCards = withContext(Dispatchers.Default) {
            val timeFormat = SimpleDateFormat("HH:mm", locale)
            pageRows.map { SellerInvoicesListProcessor.buildCardUiModel(it, timeFormat) }
        }

        val lastRow = pageRows.lastOrNull()
        return InvoicePageResult(
            items = uiCards,
            hasMore = hasMore,
            lastTimestamp = lastRow?.timestamp ?: 0L,
            lastId = lastRow?.id ?: 0L
        )
    }
}
