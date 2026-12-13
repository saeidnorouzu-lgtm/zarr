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

    private const val UNICODE_FALLBACK_CHUNK_SIZE = 200

    internal fun hasNonAsciiCasedChars(query: String, locale: Locale = Locale.getDefault()): Boolean {
        for (ch in query) {
            if (ch.code > 127) {
                if (ch.lowercaseChar() != ch.uppercaseChar()) return true
                val s = ch.toString()
                if (s.lowercase(locale) != s.uppercase(locale)) return true
            }
        }
        return false
    }

    /**
     * تنها حروف ASCII که در استاندارد Unicode/JVM دارای معادل غیرASCII تحت ignoreCase هستند:
     * - K/k ↔ K (U+212A Kelvin Sign)
     * - S/s ↔ ſ (U+017F Latin Small Letter Long S)
     * - I/i ↔ İ (U+0130) و ı (U+0131)
     */
    internal fun hasAsciiCrossScriptFoldChars(query: String): Boolean {
        for (ch in query) {
            if (ch == 'k' || ch == 'K' || ch == 's' || ch == 'S' || ch == 'i' || ch == 'I') {
                return true
            }
        }
        return false
    }

    private fun matchesKotlinSearchQuery(invoice: SalesInvoiceEntity, trimmedQuery: String): Boolean {
        return invoice.customerName.contains(trimmedQuery, ignoreCase = true) ||
            invoice.customerPhone.contains(trimmedQuery) ||
            invoice.invoiceNumber.contains(trimmedQuery, ignoreCase = true) ||
            invoice.itemTitle.contains(trimmedQuery, ignoreCase = true) ||
            invoice.itemsJson.contains(trimmedQuery, ignoreCase = true)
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
        val trimmedQuery = searchQuery.trim()
        val escapedQuery = escapeSqlLike(trimmedQuery)
        val isUnfiltered = selectedFilterTab == 0 &&
            selectedTypeFilter == "ALL" &&
            escapedQuery.isEmpty()
        val crossScriptFold = if (escapedQuery.isNotEmpty() && hasAsciiCrossScriptFoldChars(trimmedQuery)) 1 else 0

        val rawRows = withContext(Dispatchers.IO) {
            if (trimmedQuery.isNotEmpty() && hasNonAsciiCasedChars(trimmedQuery, locale)) {
                // SQLite LIKE فقط برای حروف ASCII غیرحساس به بزرگ/کوچکی است؛ برای حروف یونیکد دارای Case (مانند É/é، Ü/ü، Б/б)
                // با پیمایش Keyset صفحه‌بندی‌شده دقیقاً همان منطق Kotlin contains(q, ignoreCase = true) اعمال می‌شود.
                val collected = ArrayList<SalesInvoiceEntity>(fetchLimit)
                var scanTs = cursorTimestamp
                var scanId = cursorId
                while (collected.size < fetchLimit) {
                    val chunk = if (scanTs == null || scanId == null) {
                        dao.getFilteredInvoicesFirstPage(
                            tab = selectedFilterTab,
                            typeFilter = selectedTypeFilter,
                            escapedQuery = "",
                            limit = UNICODE_FALLBACK_CHUNK_SIZE
                        )
                    } else {
                        dao.getFilteredInvoicesNextPage(
                            tab = selectedFilterTab,
                            typeFilter = selectedTypeFilter,
                            escapedQuery = "",
                            cursorTimestamp = scanTs,
                            cursorId = scanId,
                            limit = UNICODE_FALLBACK_CHUNK_SIZE
                        )
                    }
                    if (chunk.isEmpty()) break
                    for (row in chunk) {
                        if (matchesKotlinSearchQuery(row, trimmedQuery)) {
                            collected.add(row)
                            if (collected.size >= fetchLimit) break
                        }
                    }
                    if (chunk.size < UNICODE_FALLBACK_CHUNK_SIZE) break
                    val last = chunk.last()
                    scanTs = last.timestamp
                    scanId = last.id
                }
                collected
            } else if (cursorTimestamp == null || cursorId == null) {
                if (isUnfiltered) {
                    dao.getAllInvoicesFirstPage(fetchLimit)
                } else {
                    dao.getFilteredInvoicesFirstPage(
                        tab = selectedFilterTab,
                        typeFilter = selectedTypeFilter,
                        escapedQuery = escapedQuery,
                        limit = fetchLimit,
                        crossScriptFold = crossScriptFold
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
                        limit = fetchLimit,
                        crossScriptFold = crossScriptFold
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
