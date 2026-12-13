package com.example.data.util

import android.print.PageRange
import androidx.annotation.VisibleForTesting
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * تجزیه‌گر و زیرمجموعه‌ساز بدون اتلاف (Lossless Vector Subsetter) با دسترسی جریانی و RandomAccessFile (PERF-04 / PERF-18):
 * - در چاپ `ALL_PAGES` (یا انتخاب کامل صفحات با `knownTotalPages` مشخص)، بدون فراخوانی `readBytes()` و بدون تجزیه ساختار PDF،
 *   فایل را مستقیماً به‌صورت جریانی با بافر ۱۶ کیلوبایتی کپی می‌کند (برابری بایت‌به‌بایت و حافظه ثابت).
 * - در شمارش صفحات و استخراج زیرمجموعه جزئی/غیرپیوسته (`PageRange[]`)، به‌جای بارگذاری کامل فایل در Heap، از `RandomAccessFile`
 *   و جدول `xref` استفاده می‌کند و تنها دیکشنری‌های ضروری را می‌خواند؛ استریم‌های باینری (فونت، تصویر، محتوا) بدون ورود به RAM
 *   به‌صورت جریانی به خروجی منتقل می‌شوند.
 * - محدودیت‌های پشتیبانی‌شده: برای فایل‌های رمزگذاری‌شده (`/Encrypt`) یا دارای استریم اشیای فشرده PDF 1.5+ (`/Type /XRef` / `/Type /ObjStm`)
 *   در استخراج جزئی، خطای واضح اعلام می‌کند تا فایل ناقص یا اشتباه چاپ نشود (در حالی که چاپ `ALL_PAGES` برای آن‌ها همچنان کار می‌کند).
 */
object PdfPageSubsetter {

    private const val MAX_SUBSET_FILE_BYTES = 128L * 1024L * 1024L
    private const val MAX_DICT_SLICE_BYTES = 4 * 1024 * 1024
    private const val STREAM_BUFFER_BYTES = 16 * 1024
    private const val RAF_WINDOW_BYTES = 64 * 1024
    private const val MAX_KNOWN_PAGE_COUNTS = 64

    @VisibleForTesting
    internal val parseInvocationCountForTest = AtomicInteger(0)

    private data class KnownPageCountEntry(
        val length: Long,
        val lastModified: Long,
        val pageCount: Int
    )

    private val knownPageCounts = object : LinkedHashMap<String, KnownPageCountEntry>(MAX_KNOWN_PAGE_COUNTS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, KnownPageCountEntry>?): Boolean {
            return size > MAX_KNOWN_PAGE_COUNTS
        }
    }

    internal data class SubsetResult(
        val totalPages: Int,
        val writtenZeroBasedIndices: List<Int>,
        val writtenRanges: Array<PageRange>
    )

    internal class InterruptedWriteException : IOException("عملیات چاپ توسط کاربر لغو شد.")

    internal class UnsupportedPdfStructureException(message: String) : IOException(message)

    private data class ByteSpan(val start: Int, val end: Int)

    private data class PdfObjectSpan(
        val objNum: Int,
        val genNum: Int,
        val bodyStart: Long,
        val bodyEnd: Long,
        val dictBytes: ByteArray?,
        val dictEntries: List<Pair<String, ByteSpan>>?,
        val hasStream: Boolean,
        val needsLengthResolve: Boolean,
        val rawObjStart: Long = -1L,
        val rawObjEnd: Long = -1L
    )

    private data class PageEntry(
        val objNum: Int,
        val inheritedEntries: LinkedHashMap<String, ByteArray>
    )

    private data class XrefParseResult(
        val offsets: HashMap<Int, Long>,
        val catalogObjNum: Int
    )

    private class BufferedRafReader(private val raf: RandomAccessFile) {
        val length: Long = raf.length()
        private val buf = ByteArray(RAF_WINDOW_BYTES)
        private var bufStart: Long = -1L
        private var bufLen: Int = 0

        fun byteAt(pos: Long): Int {
            if (pos < 0L || pos >= length) return -1
            if (bufStart < 0L || pos < bufStart || pos >= bufStart + bufLen) {
                raf.seek(pos)
                val toRead = minOf(buf.size.toLong(), length - pos).toInt()
                val n = raf.read(buf, 0, toRead)
                if (n <= 0) return -1
                bufStart = pos
                bufLen = n
            }
            return buf[(pos - bufStart).toInt()].toInt() and 0xFF
        }

        fun readSlice(pos: Long, count: Int): ByteArray {
            if (count < 0 || count > MAX_DICT_SLICE_BYTES || pos < 0L || pos + count > length) {
                throw IOException("بازه خواندن ساختار PDF نامعتبر است.")
            }
            if (count == 0) return ByteArray(0)
            val out = ByteArray(count)
            raf.seek(pos)
            var off = 0
            while (off < count) {
                val n = raf.read(out, off, count - off)
                if (n <= 0) throw IOException("پایان غیرمنتظره فایل PDF هنگام خواندن ساختار.")
                off += n
            }
            return out
        }

        fun copyRange(start: Long, totalBytes: Long, out: OutputStream, isCancelled: () -> Boolean) {
            if (totalBytes < 0L || start < 0L || start + totalBytes > length) {
                throw IOException("محدوده شیء PDF برای کپی نامعتبر است.")
            }
            val chunk = ByteArray(STREAM_BUFFER_BYTES)
            raf.seek(start)
            var remaining = totalBytes
            while (remaining > 0L) {
                if (isCancelled()) throw InterruptedWriteException()
                val toRead = minOf(chunk.size.toLong(), remaining).toInt()
                val n = raf.read(chunk, 0, toRead)
                if (n <= 0) throw IOException("پایان غیرمنتظره فایل هنگام نوشتن شیء PDF.")
                if (isCancelled()) throw InterruptedWriteException()
                out.write(chunk, 0, n)
                remaining -= n
            }
        }
    }

    /**
     * ثبت تعداد صفحات فایل تولیدشده برای جلوگیری از شمارش مجدد غیرضروری در مرحله `onLayout` چاپ.
     */
    fun registerKnownPageCount(pdfFile: File, pageCount: Int) {
        if (pageCount <= 0 || !pdfFile.exists() || !pdfFile.isFile) return
        val key = runCatching { pdfFile.canonicalPath }.getOrElse { pdfFile.absolutePath }
        val len = pdfFile.length()
        val mtime = pdfFile.lastModified()
        if (len <= 0L) return
        synchronized(knownPageCounts) {
            knownPageCounts[key] = KnownPageCountEntry(len, mtime, pageCount)
        }
    }

    /**
     * بازیابی تعداد صفحات ثبت‌شده تنها در صورتی که اندازه و زمان تغییر فایل دست‌نخورده باقی مانده باشد.
     */
    fun lookupKnownPageCount(pdfFile: File): Int? {
        if (!pdfFile.exists() || !pdfFile.isFile) return null
        val key = runCatching { pdfFile.canonicalPath }.getOrElse { pdfFile.absolutePath }
        val len = pdfFile.length()
        val mtime = pdfFile.lastModified()
        synchronized(knownPageCounts) {
            val entry = knownPageCounts[key] ?: return null
            if (entry.length == len && entry.lastModified == mtime && entry.pageCount > 0) {
                return entry.pageCount
            }
            knownPageCounts.remove(key)
            return null
        }
    }

    /**
     * شمارش سریع و ایمن تعداد صفحات واقعی فایل PDF با پیمایش درخت `/Catalog -> /Pages` روی `RandomAccessFile`.
     * در صورت نامعتبر یا غیرقابل‌پشتیبانی بودن ساختار، مقدار -1 برمی‌گرداند.
     */
    fun countPages(pdfFile: File, isCancelled: () -> Boolean = { false }): Int {
        if (!pdfFile.exists() || !pdfFile.isFile) return -1
        val fileLen = pdfFile.length()
        if (fileLen < 8L || fileLen > MAX_SUBSET_FILE_BYTES) return -1
        return try {
            if (isCancelled()) return -1
            parseInvocationCountForTest.incrementAndGet()
            RandomAccessFile(pdfFile, "r").use { raf ->
                val reader = BufferedRafReader(raf)
                val headerIdx = findPdfHeaderOffset(reader)
                if (headerIdx < 0L) return -1
                val pages = loadPageTree(reader, headerIdx, isCancelled).pages
                pages.size.takeIf { it > 0 } ?: -1
            }
        } catch (_: Exception) {
            -1
        }
    }

    /**
     * تبدیل آرایه [PageRange] سیستم چاپ اندروید به لیست مرتب و یکتای شماره صفحات (صفر-مبنا).
     */
    internal fun resolveRequestedZeroBasedPages(
        requestedRanges: Array<out PageRange>?,
        totalPages: Int
    ): List<Int> {
        if (totalPages <= 0) return emptyList()
        if (requestedRanges == null) {
            return (0 until totalPages).toList()
        }
        if (requestedRanges.isEmpty()) {
            return emptyList()
        }
        val selected = BooleanArray(totalPages)
        var anyAll = false
        for (range in requestedRanges) {
            if (range == PageRange.ALL_PAGES || (range.start == 0 && range.end == Int.MAX_VALUE)) {
                anyAll = true
                break
            }
            val s = range.start.coerceAtLeast(0)
            val e = range.end.coerceAtMost(totalPages - 1)
            if (s <= e) {
                for (i in s..e) {
                    selected[i] = true
                }
            }
        }
        if (anyAll) {
            return (0 until totalPages).toList()
        }
        val out = ArrayList<Int>(totalPages)
        for (i in 0 until totalPages) {
            if (selected[i]) out.add(i)
        }
        return out
    }

    /**
     * تشخیص درخواست چاپ تمام صفحات بدون نیاز به بازکردن یا تجزیه ساختار PDF.
     */
    internal fun isDirectAllPagesRequest(
        requestedRanges: Array<out PageRange>?,
        knownTotalPages: Int = -1
    ): Boolean {
        if (requestedRanges == null) return true
        if (requestedRanges.isEmpty()) return false
        for (range in requestedRanges) {
            if (range == PageRange.ALL_PAGES || (range.start == 0 && range.end == Int.MAX_VALUE)) {
                return true
            }
        }
        if (knownTotalPages > 0) {
            val selected = resolveRequestedZeroBasedPages(requestedRanges, knownTotalPages)
            if (selected.size == knownTotalPages && selected.first() == 0 && selected.last() == knownTotalPages - 1) {
                return true
            }
        }
        return false
    }

    /**
     * نوشتن فایل PDF در [output]:
     * - برای چاپ تمام صفحات (`ALL_PAGES` یا بازه کامل با `knownTotalPages` مشخص)، بدون تجزیه و بدون بارگذاری در Heap،
     *   مستقیماً کپی جریانی بایت‌به‌بایت انجام می‌دهد.
     * - برای بازه‌های جزئی یا غیرپیوسته، با `RandomAccessFile` و گراف اشیا زیرمجموعه‌سازی بدون اتلاف انجام می‌دهد.
     */
    @Throws(IOException::class)
    internal fun writeSubsetPdf(
        pdfFile: File,
        requestedRanges: Array<out PageRange>?,
        output: OutputStream,
        isCancelled: () -> Boolean = { false },
        knownTotalPages: Int = -1
    ): SubsetResult {
        if (isCancelled()) throw InterruptedWriteException()
        if (!pdfFile.exists() || !pdfFile.isFile || pdfFile.length() < 8L) {
            throw IOException("فایل PDF آماده چاپ یافت نشد یا خالی است.")
        }

        if (requestedRanges != null && requestedRanges.isEmpty()) {
            return SubsetResult(0, emptyList(), emptyArray())
        }

        // مسیر سریع و بدون حافظه برای ALL_PAGES: فقط هدر %PDF- بررسی و فایل مستقیماً stream می‌شود
        if (isDirectAllPagesRequest(requestedRanges, knownTotalPages)) {
            if (!hasValidPdfMagicHeader(pdfFile)) {
                throw IOException("فایل انتخاب‌شده یک سند PDF معتبر نیست.")
            }
            copyFullFileStreaming(pdfFile, output, isCancelled)
            val total = if (knownTotalPages > 0) knownTotalPages else -1
            val indices = if (knownTotalPages > 0) (0 until knownTotalPages).toList() else emptyList()
            return SubsetResult(total, indices, arrayOf(PageRange.ALL_PAGES))
        }

        if (pdfFile.length() > MAX_SUBSET_FILE_BYTES) {
            throw UnsupportedPdfStructureException(
                "حجم فایل PDF برای انتخاب صفحات جزئی بیش از حد مجاز است؛ لطفاً گزینه «همه صفحات» را انتخاب کنید."
            )
        }

        parseInvocationCountForTest.incrementAndGet()
        RandomAccessFile(pdfFile, "r").use { raf ->
            val reader = BufferedRafReader(raf)
            val headerIdx = findPdfHeaderOffset(reader)
            if (headerIdx < 0L) {
                throw IOException("ساختار فایل PDF برای چاپ معتبر نیست.")
            }

            val loaded = loadPageTree(reader, headerIdx, isCancelled)
            val totalPages = loaded.pages.size
            if (totalPages <= 0) {
                throw IOException("هیچ صفحه‌ای در فایل PDF یافت نشد.")
            }

            val selectedIndices = resolveRequestedZeroBasedPages(requestedRanges, totalPages)
            if (selectedIndices.isEmpty()) {
                throw IOException("بازه‌ی صفحات انتخاب‌شده خارج از محدوده صفحات سند (۱ تا $totalPages) است.")
            }

            val isFullDocument = selectedIndices.size == totalPages &&
                selectedIndices.first() == 0 &&
                selectedIndices.last() == totalPages - 1

            if (isFullDocument) {
                copyFullFileStreaming(pdfFile, output, isCancelled)
                val ranges = PrintUtil.computeWrittenPageRanges(selectedIndices, totalPages)
                return SubsetResult(totalPages, selectedIndices, ranges)
            }

            writeRebuiltSubset(reader, loaded, selectedIndices, output, isCancelled)
            val ranges = PrintUtil.computeWrittenPageRanges(selectedIndices, totalPages)
            return SubsetResult(totalPages, selectedIndices, ranges)
        }
    }

    private fun hasValidPdfMagicHeader(pdfFile: File): Boolean {
        val probe = ByteArray(1024)
        val readCount = FileInputStream(pdfFile).use { input ->
            var total = 0
            while (total < probe.size) {
                val n = input.read(probe, total, probe.size - total)
                if (n <= 0) break
                total += n
            }
            total
        }
        if (readCount < 5) return false
        return indexOfAscii(probe, "%PDF-", 0, readCount) >= 0
    }

    private fun copyFullFileStreaming(
        pdfFile: File,
        output: OutputStream,
        isCancelled: () -> Boolean
    ) {
        val buf = ByteArray(STREAM_BUFFER_BYTES)
        FileInputStream(pdfFile).use { input ->
            while (true) {
                if (isCancelled()) throw InterruptedWriteException()
                val n = input.read(buf)
                if (n <= 0) break
                if (isCancelled()) throw InterruptedWriteException()
                output.write(buf, 0, n)
            }
            output.flush()
        }
    }

    private class LoadedPdfModel(
        val objects: MutableMap<Int, PdfObjectSpan>,
        val xrefOffsets: Map<Int, Long>,
        val catalogObjNum: Int,
        val pagesRootObjNum: Int,
        val pages: List<PageEntry>
    ) {
        fun getOrLoadObject(reader: BufferedRafReader, objNum: Int): PdfObjectSpan? {
            objects[objNum]?.let { return it }
            val offset = xrefOffsets[objNum] ?: return null
            val parsed = parseSingleObjectAtOffset(reader, objNum, offset, xrefOffsets, objects) ?: return null
            objects[objNum] = parsed
            return parsed
        }
    }

    private fun loadPageTree(
        reader: BufferedRafReader,
        headerIdx: Long,
        isCancelled: () -> Boolean
    ): LoadedPdfModel {
        val objects = LinkedHashMap<Int, PdfObjectSpan>()
        val xrefAttempt = tryParseXrefOffsetsIfPresent(reader, isCancelled)

        var catalogObjNum = -1
        val xrefOffsets: Map<Int, Long>
        if (xrefAttempt != null && xrefAttempt.offsets.isNotEmpty() && xrefAttempt.catalogObjNum > 0) {
            xrefOffsets = xrefAttempt.offsets
            catalogObjNum = xrefAttempt.catalogObjNum
        } else {
            // مسیر جایگزین برای PDFهای بدون جدول xref (مانند TestPdfDocumentShadow): اسکن جریانی با پنجره بایت محدود
            xrefOffsets = emptyMap()
            scanAllObjectsStreaming(reader, headerIdx, objects, isCancelled)
            if (objects.isEmpty()) {
                throw IOException("ساختار اشیای فایل PDF قابل شناسایی نیست.")
            }
            catalogObjNum = findRootFromTrailerTail(reader) ?: -1
            if (catalogObjNum !in objects) {
                catalogObjNum = objects.values.firstOrNull { rec ->
                    val d = rec.dictBytes ?: return@firstOrNull false
                    rec.dictEntries?.any { (k, span) ->
                        k == "Type" && readNameValue(d, span) == "Catalog"
                    } == true
                }?.objNum ?: -1
            }
        }

        if (catalogObjNum <= 0) {
            throw IOException("شیء ریشه Catalog در PDF یافت نشد.")
        }

        val model = LoadedPdfModel(
            objects = objects,
            xrefOffsets = xrefOffsets,
            catalogObjNum = catalogObjNum,
            pagesRootObjNum = -1,
            pages = emptyList()
        )
        val catalogRec = model.getOrLoadObject(reader, catalogObjNum)
            ?: throw IOException("شیء ریشه Catalog در PDF قابل خواندن نیست.")
        val catalogBytes = catalogRec.dictBytes
            ?: throw IOException("دیکشنری Catalog در PDF معتبر نیست.")
        val pagesRootSpan = catalogRec.dictEntries?.firstOrNull { it.first == "Pages" }?.second
            ?: throw IOException("کلید /Pages در ریشه PDF یافت نشد.")
        val pagesRootObjNum = parseSingleIndirectRef(catalogBytes, pagesRootSpan.start, pagesRootSpan.end)
            ?: throw IOException("ارجاع /Pages در ریشه PDF معتبر نیست.")

        val collectedPages = ArrayList<PageEntry>()
        val visitedNodes = HashSet<Int>()
        collectPagesRecursive(
            reader = reader,
            model = model,
            nodeObjNum = pagesRootObjNum,
            inherited = LinkedHashMap(),
            visitedNodes = visitedNodes,
            outPages = collectedPages,
            isCancelled = isCancelled
        )

        if (collectedPages.isEmpty()) {
            throw IOException("هیچ صفحه‌ای در درخت صفحات PDF یافت نشد.")
        }

        return LoadedPdfModel(
            objects = objects,
            xrefOffsets = xrefOffsets,
            catalogObjNum = catalogObjNum,
            pagesRootObjNum = pagesRootObjNum,
            pages = collectedPages
        )
    }

    private fun collectPagesRecursive(
        reader: BufferedRafReader,
        model: LoadedPdfModel,
        nodeObjNum: Int,
        inherited: LinkedHashMap<String, ByteArray>,
        visitedNodes: MutableSet<Int>,
        outPages: MutableList<PageEntry>,
        isCancelled: () -> Boolean
    ) {
        if (isCancelled()) throw InterruptedWriteException()
        if (!visitedNodes.add(nodeObjNum)) return
        val rec = model.getOrLoadObject(reader, nodeObjNum)
            ?: throw UnsupportedPdfStructureException(
                "گره صفحه ($nodeObjNum) در جدول اشیای PDF یافت نشد (احتمالاً درون ObjStm فشرده است)."
            )
        val entries = rec.dictEntries ?: throw IOException("گره صفحه ($nodeObjNum) فاقد دیکشنری معتبر است.")
        val dBytes = rec.dictBytes ?: throw IOException("داده دیکشنری صفحه ($nodeObjNum) در دسترس نیست.")

        val typeName = entries.firstOrNull { it.first == "Type" }?.let { readNameValue(dBytes, it.second) }
        if (typeName == "ObjStm" || typeName == "XRef") {
            throw UnsupportedPdfStructureException(
                "ساختار فشرده $typeName در انتخاب صفحه جزئی پشتیبانی نمی‌شود؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
            )
        }
        val kidsSpan = entries.firstOrNull { it.first == "Kids" }?.second

        val nextInherited = LinkedHashMap<String, ByteArray>(inherited)
        for (key in INHERITABLE_PAGE_KEYS) {
            val span = entries.firstOrNull { it.first == key }?.second
            if (span != null) {
                nextInherited[key] = dBytes.copyOfRange(span.start, span.end)
            }
        }

        if (kidsSpan != null && typeName != "Page") {
            val kidsRefs = ArrayList<Int>()
            collectIndirectRefs(dBytes, kidsSpan.start, kidsSpan.end) { refId -> kidsRefs.add(refId) }
            for (kidId in kidsRefs) {
                collectPagesRecursive(
                    reader = reader,
                    model = model,
                    nodeObjNum = kidId,
                    inherited = nextInherited,
                    visitedNodes = visitedNodes,
                    outPages = outPages,
                    isCancelled = isCancelled
                )
            }
        } else if (typeName == "Page" || kidsSpan == null) {
            outPages.add(PageEntry(objNum = nodeObjNum, inheritedEntries = nextInherited))
        }
    }

    private fun writeRebuiltSubset(
        reader: BufferedRafReader,
        model: LoadedPdfModel,
        selectedIndices: List<Int>,
        rawOutput: OutputStream,
        isCancelled: () -> Boolean
    ) {
        val pagesRootObjNum = model.pagesRootObjNum
        val catalogObjNum = model.catalogObjNum

        val keptPageObjs = selectedIndices.map { model.pages[it] }
        val keptPageObjNums = keptPageObjs.map { it.objNum }
        val keptPageObjSet = keptPageObjNums.toHashSet()

        val rewrittenObjectBodies = HashMap<Int, ByteArray>(keptPageObjs.size + 2)

        // ۱) بازنویسی Catalog بدون Outlines/StructTreeRoot تا صفحات حذف‌شده وارد گراف نشوند
        val catalogRec = model.getOrLoadObject(reader, catalogObjNum)
            ?: throw IOException("شیء ریشه Catalog در PDF یافت نشد.")
        val catalogBytes = catalogRec.dictBytes ?: throw IOException("دیکشنری Catalog معتبر نیست.")
        rewrittenObjectBodies[catalogObjNum] = buildRewrittenDictBody(
            data = catalogBytes,
            entries = catalogRec.dictEntries.orEmpty(),
            overrides = linkedMapOf(
                "Type" to "/Catalog".toLatinBytes(),
                "Pages" to "$pagesRootObjNum 0 R".toLatinBytes()
            ),
            excludeKeys = setOf("Outlines", "StructTreeRoot", "PageLabels", "Dests", "Names")
        )

        // ۲) بازنویسی ریشه /Pages فقط با /Kids و /Count صفحات انتخابی
        val kidsContent = keptPageObjNums.joinToString(" ") { "$it 0 R" }
        rewrittenObjectBodies[pagesRootObjNum] =
            "<< /Type /Pages /Kids [$kidsContent] /Count ${keptPageObjNums.size} >>".toLatinBytes()

        // ۳) بازنویسی هر صفحه انتخاب‌شده با /Parent جدید و ویژگی‌های ارث‌بری‌شده
        for (pageEntry in keptPageObjs) {
            if (isCancelled()) throw InterruptedWriteException()
            val pageRec = model.getOrLoadObject(reader, pageEntry.objNum)
                ?: throw IOException("شیء صفحه ${pageEntry.objNum} در PDF یافت نشد.")
            val pageDictBytes = pageRec.dictBytes ?: throw IOException("دیکشنری صفحه معتبر نیست.")
            val overrides = LinkedHashMap<String, ByteArray>()
            overrides["Type"] = "/Page".toLatinBytes()
            overrides["Parent"] = "$pagesRootObjNum 0 R".toLatinBytes()

            val origEntries = pageRec.dictEntries.orEmpty()
            val presentKeys = origEntries.map { it.first }.toHashSet()
            for ((inhKey, inhVal) in pageEntry.inheritedEntries) {
                if (inhKey !in presentKeys) {
                    overrides[inhKey] = inhVal
                }
            }
            rewrittenObjectBodies[pageEntry.objNum] = buildRewrittenDictBody(
                data = pageDictBytes,
                entries = origEntries,
                overrides = overrides,
                excludeKeys = emptySet()
            )
        }

        // ۴) پیمایش BFS روی گراف ارجاعات با بارگذاری تنبل (Lazy) اشیای غیربازنویسی‌شده از روی RandomAccessFile
        val reachable = LinkedHashSet<Int>()
        val queue = ArrayDeque<Int>()
        fun enqueue(objNum: Int) {
            if (objNum > 0 && reachable.add(objNum)) {
                queue.addLast(objNum)
            }
        }

        enqueue(catalogObjNum)
        enqueue(pagesRootObjNum)
        for (p in keptPageObjNums) enqueue(p)

        while (queue.isNotEmpty()) {
            if (isCancelled()) throw InterruptedWriteException()
            val curId = queue.removeFirst()
            val rewritten = rewrittenObjectBodies[curId]
            if (rewritten != null) {
                collectIndirectRefs(rewritten, 0, rewritten.size) { targetId ->
                    if (curId in keptPageObjSet && targetId == pagesRootObjNum) return@collectIndirectRefs
                    enqueue(targetId)
                }
            } else {
                val rec = model.getOrLoadObject(reader, curId)
                    ?: throw UnsupportedPdfStructureException(
                        "شیء ارجاع‌شده ($curId) قابل دسترس نیست؛ احتمالاً از ساختار فشرده ObjStm استفاده می‌کند."
                    )
                val dictBytes = rec.dictBytes
                if (dictBytes != null && rec.dictEntries != null) {
                    val typeName = rec.dictEntries.firstOrNull { it.first == "Type" }
                        ?.let { readNameValue(dictBytes, it.second) }
                    if (typeName == "ObjStm" || typeName == "XRef") {
                        throw UnsupportedPdfStructureException(
                            "ساختار فشرده $typeName در انتخاب صفحه جزئی پشتیبانی نمی‌شود؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
                        )
                    }
                    collectIndirectRefs(dictBytes, 0, dictBytes.size) { targetId ->
                        enqueue(targetId)
                    }
                } else {
                    // شیء غیردیکشنری (مانند آرایه یا عدد طول غیرمستقیم) — حداکثر چند بایت تا چند کیلوبایت
                    val bodyLen = (rec.bodyEnd - rec.bodyStart).toInt()
                    if (bodyLen > 0) {
                        val rawBody = reader.readSlice(rec.bodyStart, bodyLen)
                        collectIndirectRefs(rawBody, 0, rawBody.size) { targetId ->
                            enqueue(targetId)
                        }
                    }
                }
            }
        }

        // ۵) نوشتن فایل PDF خروجی با کپی جریانی ۱۶ کیلوبایتی برای اشیا و استریم‌های اصلی (بدون نگه داشتن استریم در RAM)
        val out = BufferedOutputStream(rawOutput, STREAM_BUFFER_BYTES)
        var offset = 0L
        fun writeBytes(bytes: ByteArray, start: Int = 0, len: Int = bytes.size) {
            out.write(bytes, start, len)
            offset += len
        }
        fun writeAscii(text: String) {
            writeBytes(text.toLatinBytes())
        }

        val header = extractPdfHeader(reader)
        writeAscii("$header\n%\u00E2\u00E3\u00CF\u00D3\n")

        val sortedIds = reachable.sorted()
        val maxObjNum = sortedIds.maxOrNull() ?: 0
        val offsets = LongArray(maxObjNum + 1) { -1L }

        for (id in sortedIds) {
            if (isCancelled()) throw InterruptedWriteException()
            val rewritten = rewrittenObjectBodies[id]
            offsets[id] = offset
            if (rewritten != null) {
                writeAscii("$id 0 obj\n")
                writeBytes(rewritten)
                writeAscii("\nendobj\n")
            } else {
                val rec = model.objects[id] ?: continue
                writeAscii("$id ${rec.genNum} obj\n")
                val bodyLen = rec.bodyEnd - rec.bodyStart
                reader.copyRange(rec.bodyStart, bodyLen, out, isCancelled)
                offset += bodyLen
                writeAscii("\nendobj\n")
            }
        }

        val xrefOffset = offset
        val totalSize = maxObjNum + 1
        writeAscii("xref\n0 $totalSize\n")
        writeAscii("0000000000 65535 f \n")
        for (id in 1 until totalSize) {
            val off = offsets[id]
            if (off >= 0L) {
                writeAscii(String.format(Locale.US, "%010d 00000 n \n", off))
            } else {
                writeAscii("0000000000 65535 f \n")
            }
        }
        writeAscii("trailer\n<< /Size $totalSize /Root $catalogObjNum 0 R >>\n")
        writeAscii("startxref\n$xrefOffset\n%%EOF\n")
        out.flush()
    }

    private fun extractPdfHeader(reader: BufferedRafReader): String {
        val maxLen = minOf(reader.length, 16L).toInt()
        val buf = reader.readSlice(0L, maxLen)
        var lineEnd = 0
        while (lineEnd < buf.size && buf[lineEnd] != '\n'.code.toByte() && buf[lineEnd] != '\r'.code.toByte()) {
            lineEnd++
        }
        val raw = String(buf, 0, lineEnd, Charsets.ISO_8859_1)
        return if (raw.startsWith("%PDF-")) raw else "%PDF-1.4"
    }

    private fun findPdfHeaderOffset(reader: BufferedRafReader): Long {
        val probeLen = minOf(reader.length, 1024L).toInt()
        if (probeLen < 5) return -1L
        val probe = reader.readSlice(0L, probeLen)
        val idx = indexOfAscii(probe, "%PDF-", 0, probe.size)
        return if (idx >= 0) idx.toLong() else -1L
    }

    private fun scanAllObjectsStreaming(
        reader: BufferedRafReader,
        headerIdx: Long,
        objects: MutableMap<Int, PdfObjectSpan>,
        isCancelled: () -> Boolean
    ) {
        var pos = headerIdx
        var unresolvedCount = 0
        while (pos < reader.length) {
            if ((objects.size and 31) == 0 && isCancelled()) throw InterruptedWriteException()
            val header = findNextObjHeaderStreaming(reader, pos) ?: break
            val parsedObj = parseSingleObjectAtOffset(
                reader = reader,
                objNum = header.objNum,
                offset = header.rawStart,
                xrefOffsets = emptyMap(),
                knownObjects = objects,
                preParsedHeader = header
            )
            if (parsedObj == null) {
                pos = header.bodyStart + 1L
                continue
            }
            if (parsedObj.needsLengthResolve) unresolvedCount++
            objects[header.objNum] = parsedObj
            pos = parsedObj.rawObjEnd
        }

        if (unresolvedCount > 0) {
            for ((objNum, rec) in objects.toList()) {
                if (!rec.needsLengthResolve || rec.rawObjStart < 0L) continue
                val reParsed = parseSingleObjectAtOffset(
                    reader = reader,
                    objNum = objNum,
                    offset = rec.rawObjStart,
                    xrefOffsets = emptyMap(),
                    knownObjects = objects
                )
                if (reParsed != null) {
                    objects[objNum] = reParsed
                }
            }
        }
    }

    private data class ObjHeaderMatch(
        val objNum: Int,
        val genNum: Int,
        val rawStart: Long,
        val bodyStart: Long
    )

    private fun findNextObjHeaderStreaming(reader: BufferedRafReader, from: Long): ObjHeaderMatch? {
        var i = from
        val n = reader.length
        while (i < n) {
            val b = reader.byteAt(i)
            if (b < 0) break
            if (b == '%'.code) {
                i = skipLineStreaming(reader, i)
                continue
            }
            val prevByte = if (i == 0L) -1 else reader.byteAt(i - 1L)
            if (b in '0'.code..'9'.code && (i == 0L || (prevByte >= 0 && isPdfDelimiterOrSpace(prevByte.toByte())))) {
                val rawStart = i
                var cur = i
                while (cur < n && (cur - i) <= 10L) {
                    val d = reader.byteAt(cur)
                    if (d !in '0'.code..'9'.code) break
                    cur++
                }
                val objNum = parseAsciiIntStreaming(reader, i, cur)
                if (objNum != null && cur < n && isPdfSpaceByte(reader.byteAt(cur))) {
                    val s1 = skipSpacesOnlyStreaming(reader, cur)
                    var gEnd = s1
                    while (gEnd < n && (gEnd - s1) <= 5L) {
                        val d = reader.byteAt(gEnd)
                        if (d !in '0'.code..'9'.code) break
                        gEnd++
                    }
                    val genNum = if (gEnd > s1) parseAsciiIntStreaming(reader, s1, gEnd) else null
                    if (genNum != null && gEnd < n && isPdfSpaceByte(reader.byteAt(gEnd))) {
                        val s2 = skipSpacesOnlyStreaming(reader, gEnd)
                        if (matchesWordStreaming(reader, s2, "obj")) {
                            val bodyStart = skipWsAndCommentsStreaming(reader, s2 + 3L)
                            return ObjHeaderMatch(objNum, genNum, rawStart, bodyStart)
                        }
                    }
                }
            }
            i++
        }
        return null
    }

    private fun parseSingleObjectAtOffset(
        reader: BufferedRafReader,
        objNum: Int,
        offset: Long,
        xrefOffsets: Map<Int, Long>,
        knownObjects: Map<Int, PdfObjectSpan>,
        preParsedHeader: ObjHeaderMatch? = null
    ): PdfObjectSpan? {
        val header = preParsedHeader ?: findNextObjHeaderStreaming(reader, offset) ?: return null
        if (header.objNum != objNum) return null

        val firstStart = skipWsAndCommentsStreaming(reader, header.bodyStart)
        if (firstStart >= reader.length) return null

        val valueEnd = skipPdfValueStreaming(reader, firstStart)
        if (valueEnd <= firstStart) return null

        val isDict = reader.byteAt(firstStart) == '<'.code && reader.byteAt(firstStart + 1L) == '<'.code
        var dictBytes: ByteArray? = null
        var dictEntries: List<Pair<String, ByteSpan>>? = null
        if (isDict) {
            val sliceLen = (valueEnd - firstStart).toInt()
            if (sliceLen in 4..MAX_DICT_SLICE_BYTES) {
                val rawDict = reader.readSlice(firstStart, sliceLen)
                val parsedDict = parseDictionaryEntries(rawDict, 0) ?: return null
                dictBytes = rawDict
                dictEntries = parsedDict.first
                val typeName = dictEntries.firstOrNull { it.first == "Type" }?.let { readNameValue(rawDict, it.second) }
                if (typeName == "XRef" || typeName == "ObjStm") {
                    throw UnsupportedPdfStructureException(
                        "ساختار فشرده $typeName در انتخاب صفحه جزئی پشتیبانی نمی‌شود؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
                    )
                }
                if (dictEntries.any { it.first == "Encrypt" }) {
                    throw UnsupportedPdfStructureException(
                        "فایل PDF رمزگذاری‌شده است؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
                    )
                }
            }
        }

        val afterVal = skipWsAndCommentsStreaming(reader, valueEnd)
        if (matchesWordStreaming(reader, afterVal, "stream")) {
            var streamDataStart = afterVal + 6L
            if (reader.byteAt(streamDataStart) == '\r'.code) streamDataStart++
            if (reader.byteAt(streamDataStart) == '\n'.code) streamDataStart++

            val lengthSpan = dictEntries?.firstOrNull { it.first == "Length" }?.second
            var resolvedLength: Long? = null
            var needsResolve = false
            if (lengthSpan != null && dictBytes != null) {
                val direct = parseSimpleInt(dictBytes, lengthSpan.start, lengthSpan.end)
                if (direct != null && direct >= 0) {
                    resolvedLength = direct.toLong()
                } else {
                    val refId = parseSingleIndirectRef(dictBytes, lengthSpan.start, lengthSpan.end)
                    if (refId != null) {
                        resolvedLength = resolveIntObjectValueStreaming(reader, refId, knownObjects, xrefOffsets)
                        if (resolvedLength == null) needsResolve = true
                    }
                }
            }

            val endStreamIdx = if (resolvedLength != null && streamDataStart + resolvedLength <= reader.length) {
                val candidate = skipSpacesOnlyStreaming(reader, streamDataStart + resolvedLength)
                if (matchesWordStreaming(reader, candidate, "endstream")) {
                    candidate
                } else {
                    findEndStreamStreamingFallback(reader, streamDataStart)
                }
            } else {
                findEndStreamStreamingFallback(reader, streamDataStart)
            } ?: return null

            val afterEndStream = skipWsAndCommentsStreaming(reader, endStreamIdx + 9L)
            if (!matchesWordStreaming(reader, afterEndStream, "endobj")) return null

            return PdfObjectSpan(
                objNum = objNum,
                genNum = header.genNum,
                bodyStart = firstStart,
                bodyEnd = endStreamIdx + 9L,
                dictBytes = dictBytes,
                dictEntries = dictEntries,
                hasStream = true,
                needsLengthResolve = needsResolve,
                rawObjStart = header.rawStart,
                rawObjEnd = afterEndStream + 6L
            )
        }

        if (matchesWordStreaming(reader, afterVal, "endobj")) {
            return PdfObjectSpan(
                objNum = objNum,
                genNum = header.genNum,
                bodyStart = firstStart,
                bodyEnd = valueEnd,
                dictBytes = dictBytes,
                dictEntries = dictEntries,
                hasStream = false,
                needsLengthResolve = false,
                rawObjStart = header.rawStart,
                rawObjEnd = afterVal + 6L
            )
        }
        return null
    }

    private fun resolveIntObjectValueStreaming(
        reader: BufferedRafReader,
        objNum: Int,
        knownObjects: Map<Int, PdfObjectSpan>,
        xrefOffsets: Map<Int, Long>
    ): Long? {
        knownObjects[objNum]?.let { rec ->
            val len = (rec.bodyEnd - rec.bodyStart).toInt()
            if (len in 1..64) {
                val slice = reader.readSlice(rec.bodyStart, len)
                return parseSimpleInt(slice, 0, slice.size)?.toLong()
            }
        }
        val off = xrefOffsets[objNum] ?: return null
        val header = findNextObjHeaderStreaming(reader, off) ?: return null
        if (header.objNum != objNum) return null
        val endVal = skipPdfValueStreaming(reader, header.bodyStart)
        val len = (endVal - header.bodyStart).toInt()
        if (len !in 1..64) return null
        val slice = reader.readSlice(header.bodyStart, len)
        return parseSimpleInt(slice, 0, slice.size)?.toLong()
    }

    private fun findEndStreamStreamingFallback(reader: BufferedRafReader, start: Long): Long? {
        var i = start
        val n = reader.length
        while (i + 9L <= n) {
            if (reader.byteAt(i) == 'e'.code && matchesWordStreaming(reader, i, "endstream")) {
                val after = skipWsAndCommentsStreaming(reader, i + 9L)
                if (matchesWordStreaming(reader, after, "endobj")) {
                    return i
                }
            }
            i++
        }
        return null
    }

    private fun skipPdfValueStreaming(reader: BufferedRafReader, start: Long): Long {
        if (start < 0L || start >= reader.length) return -1L
        val b = reader.byteAt(start)
        return when {
            b == '<'.code && reader.byteAt(start + 1L) == '<'.code -> {
                var pos = skipWsAndCommentsStreaming(reader, start + 2L)
                while (pos < reader.length) {
                    if (reader.byteAt(pos) == '>'.code && reader.byteAt(pos + 1L) == '>'.code) {
                        return pos + 2L
                    }
                    val next = skipPdfValueStreaming(reader, pos)
                    if (next <= pos) return -1L
                    pos = skipWsAndCommentsStreaming(reader, next)
                }
                -1L
            }
            b == '<'.code -> {
                var pos = start + 1L
                while (pos < reader.length && reader.byteAt(pos) != '>'.code) pos++
                if (pos < reader.length) pos + 1L else -1L
            }
            b == '('.code -> {
                var pos = start + 1L
                var depth = 1
                while (pos < reader.length && depth > 0) {
                    val ch = reader.byteAt(pos)
                    if (ch == '\\'.code) {
                        pos += 2L
                        continue
                    } else if (ch == '('.code) {
                        depth++
                    } else if (ch == ')'.code) {
                        depth--
                    }
                    pos++
                }
                if (depth == 0) pos else -1L
            }
            b == '['.code -> {
                var pos = skipWsAndCommentsStreaming(reader, start + 1L)
                while (pos < reader.length) {
                    if (reader.byteAt(pos) == ']'.code) return pos + 1L
                    val next = skipPdfValueStreaming(reader, pos)
                    if (next <= pos) return -1L
                    pos = skipWsAndCommentsStreaming(reader, next)
                }
                -1L
            }
            b == '/'.code -> {
                var pos = start + 1L
                while (pos < reader.length) {
                    val ch = reader.byteAt(pos)
                    if (ch < 0 || isPdfDelimiterOrSpace(ch.toByte())) break
                    pos++
                }
                pos
            }
            else -> {
                var pos = start
                var allDigits = true
                while (pos < reader.length) {
                    val ch = reader.byteAt(pos)
                    if (ch < 0 || isPdfDelimiterOrSpace(ch.toByte())) break
                    if (ch !in '0'.code..'9'.code) allDigits = false
                    pos++
                }
                if (pos == start) return -1L
                if (allDigits) {
                    val s1 = skipWsAndCommentsStreaming(reader, pos)
                    var gEnd = s1
                    while (gEnd < reader.length && reader.byteAt(gEnd) in '0'.code..'9'.code) gEnd++
                    if (gEnd > s1 && gEnd < reader.length && isPdfSpaceByte(reader.byteAt(gEnd))) {
                        val s2 = skipWsAndCommentsStreaming(reader, gEnd)
                        if (s2 < reader.length && reader.byteAt(s2) == 'R'.code) {
                            val afterR = reader.byteAt(s2 + 1L)
                            if (afterR < 0 || isPdfDelimiterOrSpace(afterR.toByte())) {
                                return s2 + 1L
                            }
                        }
                    }
                }
                pos
            }
        }
    }

    private fun tryParseXrefOffsetsIfPresent(
        reader: BufferedRafReader,
        isCancelled: () -> Boolean
    ): XrefParseResult? {
        val tailSize = minOf(reader.length, 16384L).toInt()
        if (tailSize < 12) return null
        val tailStart = reader.length - tailSize
        val tail = reader.readSlice(tailStart, tailSize)
        val sxIdx = lastIndexOfAscii(tail, "startxref", 0, tail.size)
        if (sxIdx < 0) return null
        val numStart = skipWs(tail, sxIdx + 9)
        var numEnd = numStart
        while (numEnd < tail.size && tail[numEnd] in '0'.code.toByte()..'9'.code.toByte()) numEnd++
        var xrefPos = parseAsciiLong(tail, numStart, numEnd) ?: return null

        val offsets = HashMap<Int, Long>()
        var catalogObjNum = -1
        val visitedXref = HashSet<Long>()
        while (xrefPos in 0L until reader.length && visitedXref.add(xrefPos)) {
            if (isCancelled()) throw InterruptedWriteException()
            val pos = skipSpacesOnlyStreaming(reader, xrefPos)
            if (!matchesWordStreaming(reader, pos, "xref")) {
                // احتمال جدول XRef فشرده (PDF 1.5+)؛ با خواندن شیء اول بررسی و در صورت نیاز خطای روشن صادر می‌شود
                val header = findNextObjHeaderStreaming(reader, pos)
                if (header != null && header.rawStart - pos < 64L) {
                    val dictStart = skipWsAndCommentsStreaming(reader, header.bodyStart)
                    if (reader.byteAt(dictStart) == '<'.code && reader.byteAt(dictStart + 1L) == '<'.code) {
                        val dictEnd = skipPdfValueStreaming(reader, dictStart)
                        if (dictEnd > dictStart && dictEnd - dictStart <= 65536L) {
                            val rawDict = reader.readSlice(dictStart, (dictEnd - dictStart).toInt())
                            val entries = parseDictionaryEntries(rawDict, 0)?.first
                            if (entries?.any { it.first == "Encrypt" } == true) {
                                throw UnsupportedPdfStructureException(
                                    "فایل PDF رمزگذاری‌شده است؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
                                )
                            }
                            val typeVal = entries?.firstOrNull { it.first == "Type" }?.let { readNameValue(rawDict, it.second) }
                            if (typeVal == "XRef") {
                                throw UnsupportedPdfStructureException(
                                    "ساختار جدول XRef فشرده (PDF 1.5+) در انتخاب صفحه جزئی پشتیبانی نمی‌شود؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
                                )
                            }
                        }
                    }
                }
                return null
            }

            var cur = skipSpacesOnlyStreaming(reader, pos + 4L)
            while (cur < reader.length && !matchesWordStreaming(reader, cur, "trailer")) {
                var aEnd = cur
                while (aEnd < reader.length && reader.byteAt(aEnd) in '0'.code..'9'.code) aEnd++
                val startObj = parseAsciiIntStreaming(reader, cur, aEnd) ?: break
                val s1 = skipSpacesOnlyStreaming(reader, aEnd)
                var bEnd = s1
                while (bEnd < reader.length && reader.byteAt(bEnd) in '0'.code..'9'.code) bEnd++
                val count = parseAsciiIntStreaming(reader, s1, bEnd) ?: break
                cur = skipSpacesOnlyStreaming(reader, bEnd)
                for (k in 0 until count) {
                    if (isCancelled() && (k and 255) == 0) throw InterruptedWriteException()
                    if (cur + 18L > reader.length) break
                    val lineEnd = findLineEndStreaming(reader, cur)
                    val lineBytes = reader.readSlice(cur, (lineEnd - cur).toInt().coerceAtLeast(0))
                    val line = String(lineBytes, Charsets.ISO_8859_1).trim()
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3 && parts[2] == "n") {
                        parts[0].toLongOrNull()?.let { off ->
                            if (off > 0L) offsets.putIfAbsent(startObj + k, off)
                        }
                    }
                    cur = skipSpacesOnlyStreaming(reader, lineEnd)
                }
            }

            if (!matchesWordStreaming(reader, cur, "trailer")) break
            val dictStart = skipWsAndCommentsStreaming(reader, cur + 7L)
            val dictEnd = skipPdfValueStreaming(reader, dictStart)
            if (dictEnd <= dictStart || dictEnd - dictStart > MAX_DICT_SLICE_BYTES) break
            val rawTrailer = reader.readSlice(dictStart, (dictEnd - dictStart).toInt())
            val entries = parseDictionaryEntries(rawTrailer, 0)?.first ?: break

            if (entries.any { it.first == "Encrypt" }) {
                throw UnsupportedPdfStructureException(
                    "فایل PDF رمزگذاری‌شده است؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
                )
            }
            if (entries.any { it.first == "XRefStm" }) {
                throw UnsupportedPdfStructureException(
                    "فایل PDF دارای XRefStm فشرده است و انتخاب صفحات جزئی پشتیبانی نمی‌شود؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
                )
            }
            if (catalogObjNum <= 0) {
                entries.firstOrNull { it.first == "Root" }?.second?.let { rootSpan ->
                    catalogObjNum = parseSingleIndirectRef(rawTrailer, rootSpan.start, rootSpan.end) ?: -1
                }
            }
            val prevSpan = entries.firstOrNull { it.first == "Prev" }?.second ?: break
            xrefPos = parseSimpleLong(rawTrailer, prevSpan.start, prevSpan.end) ?: break
        }
        return if (offsets.isNotEmpty() && catalogObjNum > 0) {
            XrefParseResult(offsets, catalogObjNum)
        } else {
            null
        }
    }

    private fun findRootFromTrailerTail(reader: BufferedRafReader): Int? {
        val tailSize = minOf(reader.length, 8192L).toInt()
        if (tailSize < 8) return null
        val tail = reader.readSlice(reader.length - tailSize, tailSize)
        val idx = lastIndexOfAscii(tail, "trailer", 0, tail.size)
        if (idx < 0) return null
        val dictStart = skipWsAndComments(tail, idx + 7)
        val entries = parseDictionaryEntries(tail, dictStart)?.first ?: return null
        if (entries.any { it.first == "Encrypt" }) {
            throw UnsupportedPdfStructureException(
                "فایل PDF رمزگذاری‌شده است؛ لطفاً گزینه «همه صفحات» را چاپ کنید."
            )
        }
        val rootSpan = entries.firstOrNull { it.first == "Root" }?.second ?: return null
        return parseSingleIndirectRef(tail, rootSpan.start, rootSpan.end)
    }

    private fun buildRewrittenDictBody(
        data: ByteArray,
        entries: List<Pair<String, ByteSpan>>,
        overrides: LinkedHashMap<String, ByteArray>,
        excludeKeys: Set<String>
    ): ByteArray {
        val sb = ByteArrayOutputStream(256)
        sb.write("<<".toLatinBytes())
        val written = HashSet<String>()
        for ((key, span) in entries) {
            if (key in excludeKeys) continue
            val replacement = overrides[key]
            sb.write(" /".toLatinBytes())
            sb.write(key.toLatinBytes())
            sb.write(' '.code)
            if (replacement != null) {
                sb.write(replacement)
            } else {
                sb.write(data, span.start, span.end - span.start)
            }
            written.add(key)
        }
        for ((key, bytes) in overrides) {
            if (key !in written && key !in excludeKeys) {
                sb.write(" /".toLatinBytes())
                sb.write(key.toLatinBytes())
                sb.write(' '.code)
                sb.write(bytes)
            }
        }
        sb.write(" >>".toLatinBytes())
        return sb.toByteArray()
    }

    private fun parseDictionaryEntries(data: ByteArray, start: Int): Pair<List<Pair<String, ByteSpan>>, Int>? {
        if (start + 1 >= data.size || data[start] != '<'.code.toByte() || data[start + 1] != '<'.code.toByte()) {
            return null
        }
        val list = ArrayList<Pair<String, ByteSpan>>()
        var pos = skipWsAndComments(data, start + 2)
        while (pos < data.size) {
            if (pos + 1 < data.size && data[pos] == '>'.code.toByte() && data[pos + 1] == '>'.code.toByte()) {
                return Pair(list, pos + 2)
            }
            if (data[pos] != '/'.code.toByte()) {
                return null
            }
            val nameStart = pos + 1
            var nameEnd = nameStart
            while (nameEnd < data.size && !isPdfDelimiterOrSpace(data[nameEnd])) {
                nameEnd++
            }
            val key = String(data, nameStart, nameEnd - nameStart, Charsets.ISO_8859_1)
            val valStart = skipWsAndComments(data, nameEnd)
            val valEnd = skipPdfValue(data, valStart)
            if (valEnd <= valStart) return null
            list.add(key to ByteSpan(valStart, valEnd))
            pos = skipWsAndComments(data, valEnd)
        }
        return null
    }

    private fun skipPdfValue(data: ByteArray, start: Int): Int {
        if (start >= data.size) return -1
        val b = data[start]
        return when {
            b == '<'.code.toByte() && start + 1 < data.size && data[start + 1] == '<'.code.toByte() -> {
                var pos = skipWsAndComments(data, start + 2)
                while (pos < data.size) {
                    if (pos + 1 < data.size && data[pos] == '>'.code.toByte() && data[pos + 1] == '>'.code.toByte()) {
                        return pos + 2
                    }
                    val next = skipPdfValue(data, pos)
                    if (next <= pos) return -1
                    pos = skipWsAndComments(data, next)
                }
                -1
            }
            b == '<'.code.toByte() -> {
                var pos = start + 1
                while (pos < data.size && data[pos] != '>'.code.toByte()) pos++
                if (pos < data.size) pos + 1 else -1
            }
            b == '('.code.toByte() -> {
                var pos = start + 1
                var depth = 1
                while (pos < data.size && depth > 0) {
                    val ch = data[pos]
                    if (ch == '\\'.code.toByte()) {
                        pos += 2
                        continue
                    } else if (ch == '('.code.toByte()) {
                        depth++
                    } else if (ch == ')'.code.toByte()) {
                        depth--
                    }
                    pos++
                }
                if (depth == 0) pos else -1
            }
            b == '['.code.toByte() -> {
                var pos = skipWsAndComments(data, start + 1)
                while (pos < data.size) {
                    if (data[pos] == ']'.code.toByte()) return pos + 1
                    val next = skipPdfValue(data, pos)
                    if (next <= pos) return -1
                    pos = skipWsAndComments(data, next)
                }
                -1
            }
            b == '/'.code.toByte() -> {
                var pos = start + 1
                while (pos < data.size && !isPdfDelimiterOrSpace(data[pos])) pos++
                pos
            }
            else -> {
                var pos = start
                while (pos < data.size && !isPdfDelimiterOrSpace(data[pos])) pos++
                if (pos == start) return -1
                if (isAllDigits(data, start, pos)) {
                    val s1 = skipWsAndComments(data, pos)
                    var gEnd = s1
                    while (gEnd < data.size && data[gEnd] in '0'.code.toByte()..'9'.code.toByte()) gEnd++
                    if (gEnd > s1 && gEnd < data.size && isPdfSpace(data[gEnd])) {
                        val s2 = skipWsAndComments(data, gEnd)
                        if (s2 < data.size && data[s2] == 'R'.code.toByte() &&
                            (s2 + 1 >= data.size || isPdfDelimiterOrSpace(data[s2 + 1]))
                        ) {
                            return s2 + 1
                        }
                    }
                }
                pos
            }
        }
    }

    private fun collectIndirectRefs(
        data: ByteArray,
        start: Int,
        end: Int,
        onRef: (Int) -> Unit
    ) {
        var i = start
        while (i < end) {
            val b = data[i]
            when {
                b == '%'.code.toByte() -> {
                    while (i < end && data[i] != '\n'.code.toByte() && data[i] != '\r'.code.toByte()) i++
                }
                b == '('.code.toByte() -> {
                    i++
                    var depth = 1
                    while (i < end && depth > 0) {
                        val ch = data[i]
                        if (ch == '\\'.code.toByte()) {
                            i += 2
                            continue
                        } else if (ch == '('.code.toByte()) depth++
                        else if (ch == ')'.code.toByte()) depth--
                        i++
                    }
                }
                b == '<'.code.toByte() -> {
                    if (i + 1 < end && data[i + 1] == '<'.code.toByte()) {
                        i += 2
                    } else {
                        i++
                        while (i < end && data[i] != '>'.code.toByte()) i++
                        if (i < end) i++
                    }
                }
                b == '/'.code.toByte() -> {
                    i++
                    while (i < end && !isPdfDelimiterOrSpace(data[i])) i++
                }
                b in '0'.code.toByte()..'9'.code.toByte() && (i == start || isPdfDelimiterOrSpace(data[i - 1])) -> {
                    var nEnd = i
                    while (nEnd < end && data[nEnd] in '0'.code.toByte()..'9'.code.toByte()) nEnd++
                    val objNum = parseAsciiInt(data, i, nEnd)
                    if (objNum != null && nEnd < end && isPdfSpace(data[nEnd])) {
                        val s1 = skipWsOnlyBounded(data, nEnd, end)
                        var gEnd = s1
                        while (gEnd < end && data[gEnd] in '0'.code.toByte()..'9'.code.toByte()) gEnd++
                        if (gEnd > s1 && gEnd < end && isPdfSpace(data[gEnd])) {
                            val s2 = skipWsOnlyBounded(data, gEnd, end)
                            if (s2 < end && data[s2] == 'R'.code.toByte() &&
                                (s2 + 1 >= end || isPdfDelimiterOrSpace(data[s2 + 1]))
                            ) {
                                onRef(objNum)
                                i = s2 + 1
                                continue
                            }
                        }
                    }
                    i = nEnd
                }
                else -> i++
            }
        }
    }

    private fun parseSingleIndirectRef(data: ByteArray, start: Int, end: Int): Int? {
        var found: Int? = null
        collectIndirectRefs(data, start, end) { id ->
            if (found == null) found = id
        }
        return found
    }

    private fun readNameValue(data: ByteArray, span: ByteSpan): String? {
        if (span.start >= span.end || data[span.start] != '/'.code.toByte()) return null
        return String(data, span.start + 1, span.end - span.start - 1, Charsets.ISO_8859_1)
    }

    private fun parseSimpleInt(data: ByteArray, start: Int, end: Int): Int? =
        parseSimpleLong(data, start, end)?.takeIf { it <= Int.MAX_VALUE }?.toInt()

    private fun parseSimpleLong(data: ByteArray, start: Int, end: Int): Long? {
        var s = start
        while (s < end && isPdfSpace(data[s])) s++
        var e = end
        while (e > s && isPdfSpace(data[e - 1])) e--
        if (s >= e) return null
        return parseAsciiLong(data, s, e)
    }

    private fun parseAsciiInt(data: ByteArray, start: Int, end: Int): Int? =
        parseAsciiLong(data, start, end)?.takeIf { it <= Int.MAX_VALUE }?.toInt()

    private fun parseAsciiLong(data: ByteArray, start: Int, end: Int): Long? {
        if (start >= end || end - start > 18) return null
        var v = 0L
        for (i in start until end) {
            val d = data[i] - '0'.code.toByte()
            if (d < 0 || d > 9) return null
            v = v * 10L + d
        }
        return v
    }

    private fun parseAsciiIntStreaming(reader: BufferedRafReader, start: Long, end: Long): Int? {
        if (start >= end || end - start > 10L) return null
        var v = 0L
        var i = start
        while (i < end) {
            val ch = reader.byteAt(i)
            val d = ch - '0'.code
            if (d < 0 || d > 9) return null
            v = v * 10L + d
            i++
        }
        return if (v <= Int.MAX_VALUE.toLong()) v.toInt() else null
    }

    private fun isAllDigits(data: ByteArray, start: Int, end: Int): Boolean {
        if (start >= end) return false
        for (i in start until end) {
            if (data[i] < '0'.code.toByte() || data[i] > '9'.code.toByte()) return false
        }
        return true
    }

    private fun isPdfSpaceByte(b: Int): Boolean =
        b == 0 || b == 9 || b == 10 || b == 12 || b == 13 || b == 32

    private fun isPdfSpace(b: Byte): Boolean = isPdfSpaceByte(b.toInt() and 0xFF)

    private fun isPdfDelimiter(b: Byte): Boolean =
        b == '('.code.toByte() || b == ')'.code.toByte() ||
            b == '<'.code.toByte() || b == '>'.code.toByte() ||
            b == '['.code.toByte() || b == ']'.code.toByte() ||
            b == '{'.code.toByte() || b == '}'.code.toByte() ||
            b == '/'.code.toByte() || b == '%'.code.toByte()

    private fun isPdfDelimiterOrSpace(b: Byte): Boolean = isPdfSpace(b) || isPdfDelimiter(b)

    private fun skipSpacesOnlyStreaming(reader: BufferedRafReader, from: Long): Long {
        var i = from
        while (i < reader.length) {
            val b = reader.byteAt(i)
            if (b < 0 || !isPdfSpaceByte(b)) break
            i++
        }
        return i
    }

    private fun skipLineStreaming(reader: BufferedRafReader, from: Long): Long {
        var i = from
        while (i < reader.length) {
            val b = reader.byteAt(i)
            if (b < 0 || b == '\n'.code || b == '\r'.code) break
            i++
        }
        while (i < reader.length) {
            val b = reader.byteAt(i)
            if (b != '\n'.code && b != '\r'.code) break
            i++
        }
        return i
    }

    private fun findLineEndStreaming(reader: BufferedRafReader, from: Long): Long {
        var i = from
        while (i < reader.length) {
            val b = reader.byteAt(i)
            if (b < 0 || b == '\n'.code || b == '\r'.code) break
            i++
        }
        return i
    }

    private fun skipWsAndCommentsStreaming(reader: BufferedRafReader, from: Long): Long {
        var i = from
        while (i < reader.length) {
            val b = reader.byteAt(i)
            if (b < 0) break
            if (isPdfSpaceByte(b)) {
                i++
            } else if (b == '%'.code) {
                i = skipLineStreaming(reader, i)
            } else {
                break
            }
        }
        return i
    }

    private fun matchesWordStreaming(reader: BufferedRafReader, offset: Long, word: String): Boolean {
        if (offset < 0L || offset + word.length > reader.length) return false
        for (i in word.indices) {
            if (reader.byteAt(offset + i) != word[i].code) return false
        }
        val after = offset + word.length
        if (after >= reader.length) return true
        val afterByte = reader.byteAt(after)
        return afterByte < 0 || isPdfDelimiterOrSpace(afterByte.toByte())
    }

    private fun skipWs(data: ByteArray, from: Int): Int {
        var i = from
        while (i < data.size && isPdfSpace(data[i])) i++
        return i
    }

    private fun skipWsOnlyBounded(data: ByteArray, from: Int, end: Int): Int {
        var i = from
        while (i < end && isPdfSpace(data[i])) i++
        return i
    }

    private fun skipLine(data: ByteArray, from: Int): Int {
        var i = from
        while (i < data.size && data[i] != '\n'.code.toByte() && data[i] != '\r'.code.toByte()) i++
        while (i < data.size && (data[i] == '\n'.code.toByte() || data[i] == '\r'.code.toByte())) i++
        return i
    }

    private fun skipWsAndComments(data: ByteArray, from: Int): Int {
        var i = from
        while (i < data.size) {
            if (isPdfSpace(data[i])) {
                i++
            } else if (data[i] == '%'.code.toByte()) {
                i = skipLine(data, i)
            } else {
                break
            }
        }
        return i
    }

    private fun indexOfAscii(data: ByteArray, needle: String, from: Int, to: Int): Int {
        val limit = minOf(to, data.size) - needle.length
        for (i in maxOf(0, from)..limit) {
            var ok = true
            for (j in needle.indices) {
                if (data[i + j] != needle[j].code.toByte()) {
                    ok = false
                    break
                }
            }
            if (ok) return i
        }
        return -1
    }

    private fun lastIndexOfAscii(data: ByteArray, needle: String, from: Int, to: Int): Int {
        val startMax = minOf(to, data.size) - needle.length
        val startMin = maxOf(0, from)
        for (i in startMax downTo startMin) {
            var ok = true
            for (j in needle.indices) {
                if (data[i + j] != needle[j].code.toByte()) {
                    ok = false
                    break
                }
            }
            if (ok) return i
        }
        return -1
    }

    private fun String.toLatinBytes(): ByteArray = toByteArray(Charsets.ISO_8859_1)

    private val INHERITABLE_PAGE_KEYS = arrayOf("MediaBox", "CropBox", "Resources", "Rotate")
}
