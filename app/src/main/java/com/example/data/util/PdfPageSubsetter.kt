package com.example.data.util

import android.print.PageRange
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import java.util.ArrayDeque
import java.util.Locale

/**
 * تجزیه‌گر و زیرمجموعه‌ساز بدون اتلاف (Lossless Vector Subsetter) برای فایل‌های PDF استاندارد (SkPDF و PDF 1.4+):
 * - بدون هیچ‌گونه Rasterization و بدون نیاز به کتابخانه جانبی، صفحات انتخابی (پیوسته یا غیرپیوسته) را با حفظ کامل
 *   فونت‌ها، بردارها، شکل حروف فارسی، بارکد و ابعاد واقعی `/MediaBox` استخراج می‌کند.
 * - هم فایل‌های دارای جدول `xref` (با `/Length` مستقیم یا غیرمستقیم `N 0 R`) و هم فایل‌های بدون `xref` (مانند خروجی Shadow تست)
 *   را پشتیبانی می‌کند.
 * - برای انتخاب تمام صفحات، با کپی جریانی مستقیم (Zero-Copy) بدون بازسازی ساختار عمل می‌کند.
 */
object PdfPageSubsetter {

    internal data class SubsetResult(
        val totalPages: Int,
        val writtenZeroBasedIndices: List<Int>,
        val writtenRanges: Array<PageRange>
    )

    private data class ByteSpan(val start: Int, val end: Int)

    private data class PdfObjectRecord(
        val objNum: Int,
        val genNum: Int,
        val rawObjStart: Int,
        val rawObjEnd: Int,
        val bodyStart: Int,
        val bodyEnd: Int,
        val dictEntries: List<Pair<String, ByteSpan>>?,
        val dictStart: Int,
        val dictEnd: Int,
        val hasStream: Boolean,
        val needsLengthResolve: Boolean
    )

    private data class PageEntry(
        val objNum: Int,
        val inheritedEntries: LinkedHashMap<String, ByteArray>
    )

    private class ParsedPdf(
        val data: ByteArray,
        val objects: Map<Int, PdfObjectRecord>,
        val catalogObjNum: Int,
        val pagesRootObjNum: Int,
        val pages: List<PageEntry>
    )

    /**
     * شمارش سریع و ایمن تعداد صفحات واقعی فایل PDF با پیمایش درخت `/Catalog -> /Pages`.
     * در صورت نامعتبر بودن یا خالی بودن فایل مقدار -1 برمی‌گرداند.
     */
    fun countPages(pdfFile: File, isCancelled: () -> Boolean = { false }): Int {
        if (!pdfFile.exists() || !pdfFile.isFile || pdfFile.length() < 8L) return -1
        return try {
            if (isCancelled()) return -1
            val parsed = parsePdf(pdfFile, isCancelled) ?: return -1
            parsed.pages.size.takeIf { it > 0 } ?: -1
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
     * نوشتن فایل PDF (تمام صفحات با کپی جریانی مستقیم، یا زیرمجموعه انتخابی صفحات بدون اتلاف کیفیت) در [output].
     */
    @Throws(IOException::class)
    internal fun writeSubsetPdf(
        pdfFile: File,
        requestedRanges: Array<out PageRange>?,
        output: OutputStream,
        isCancelled: () -> Boolean = { false }
    ): SubsetResult {
        if (isCancelled()) throw InterruptedWriteException()
        if (!pdfFile.exists() || !pdfFile.isFile || pdfFile.length() <= 0L) {
            throw IOException("فایل PDF آماده چاپ یافت نشد یا خالی است.")
        }

        // اگر کاربر Explicitly بازه خالی داده باشد، خروجی خالی است
        if (requestedRanges != null && requestedRanges.isEmpty()) {
            return SubsetResult(0, emptyList(), emptyArray())
        }

        val parsed = parsePdf(pdfFile, isCancelled)
            ?: throw IOException("ساختار فایل PDF برای چاپ معتبر نیست.")
        val totalPages = parsed.pages.size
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

        writeRebuiltSubset(parsed, selectedIndices, output, isCancelled)
        val ranges = PrintUtil.computeWrittenPageRanges(selectedIndices, totalPages)
        return SubsetResult(totalPages, selectedIndices, ranges)
    }

    internal class InterruptedWriteException : IOException("عملیات چاپ توسط کاربر لغو شد.")

    private fun copyFullFileStreaming(
        pdfFile: File,
        output: OutputStream,
        isCancelled: () -> Boolean
    ) {
        val buf = ByteArray(16 * 1024)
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

    private fun writeRebuiltSubset(
        parsed: ParsedPdf,
        selectedIndices: List<Int>,
        rawOutput: OutputStream,
        isCancelled: () -> Boolean
    ) {
        val data = parsed.data
        val objects = parsed.objects
        val pagesRootObjNum = parsed.pagesRootObjNum
        val catalogObjNum = parsed.catalogObjNum

        val keptPageObjs = selectedIndices.map { parsed.pages[it] }
        val keptPageObjNums = keptPageObjs.map { it.objNum }
        val keptPageObjSet = keptPageObjNums.toHashSet()

        // ساخت بایت‌های بازنویسی‌شده برای Catalog، ریشه Pages و هر صفحه انتخاب‌شده
        val rewrittenObjectBodies = HashMap<Int, ByteArray>(keptPageObjs.size + 2)

        // ۱) بازنویسی Catalog: حذف /Outlines و /StructTreeRoot تا صفحات حذف‌شده وارد گراف ارجاع نشوند
        val catalogRec = objects[catalogObjNum]
            ?: throw IOException("شیء ریشه Catalog در PDF یافت نشد.")
        rewrittenObjectBodies[catalogObjNum] = buildRewrittenDictBody(
            data = data,
            entries = catalogRec.dictEntries.orEmpty(),
            overrides = linkedMapOf(
                "Type" to "/Catalog".toLatinBytes(),
                "Pages" to "$pagesRootObjNum 0 R".toLatinBytes()
            ),
            excludeKeys = setOf("Outlines", "StructTreeRoot", "PageLabels", "Dests", "Names")
        )

        // ۲) بازنویسی ریشه /Pages فقط با /Kids و /Count صفحات انتخابی
        val kidsContent = keptPageObjNums.joinToString(" ") { "$it 0 R" }
        val newPagesBody = "<< /Type /Pages /Kids [$kidsContent] /Count ${keptPageObjNums.size} >>".toLatinBytes()
        rewrittenObjectBodies[pagesRootObjNum] = newPagesBody

        // ۳) بازنویسی هر صفحه انتخاب‌شده با /Parent جدید و ویژگی‌های ارث‌بری‌شده (/MediaBox، /Resources و ...)
        for (pageEntry in keptPageObjs) {
            if (isCancelled()) throw InterruptedWriteException()
            val pageRec = objects[pageEntry.objNum]
                ?: throw IOException("شیء صفحه ${pageEntry.objNum} در PDF یافت نشد.")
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
                data = data,
                entries = origEntries,
                overrides = overrides,
                excludeKeys = emptySet()
            )
        }

        // ۴) پیمایش BFS روی گراف ارجاعات برای نگه داشتن دقیق تمام فونت‌ها، استریم‌ها، XObjectها و منابع صفحات انتخابی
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
                    if (objects.containsKey(targetId)) {
                        enqueue(targetId)
                    }
                }
            } else {
                val rec = objects[curId] ?: continue
                // فقط بخش دیکشنری/بدنه غیر-استریم را برای یافتن ارجاعات غیرمستقیم اسکن می‌کنیم
                if (rec.hasStream && rec.dictEnd > rec.dictStart) {
                    collectIndirectRefs(data, rec.dictStart, rec.dictEnd) { targetId ->
                        if (objects.containsKey(targetId)) enqueue(targetId)
                    }
                } else {
                    collectIndirectRefs(data, rec.bodyStart, rec.bodyEnd) { targetId ->
                        if (objects.containsKey(targetId)) enqueue(targetId)
                    }
                }
            }
        }

        // ۵) نوشتن فایل PDF خروجی به همراه جدول xref دقیق ۲۰-بایتی و trailer معتبر
        val out = BufferedOutputStream(rawOutput, 16 * 1024)
        var offset = 0L
        fun writeBytes(bytes: ByteArray, start: Int = 0, len: Int = bytes.size) {
            out.write(bytes, start, len)
            offset += len
        }
        fun writeAscii(text: String) {
            val b = text.toLatinBytes()
            writeBytes(b)
        }

        val header = extractPdfHeader(data)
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
                val rec = objects[id] ?: continue
                writeAscii("$id ${rec.genNum} obj\n")
                writeBytes(data, rec.bodyStart, rec.bodyEnd - rec.bodyStart)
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

    private fun extractPdfHeader(data: ByteArray): String {
        val maxLen = minOf(data.size, 16)
        var lineEnd = 0
        while (lineEnd < maxLen && data[lineEnd] != '\n'.code.toByte() && data[lineEnd] != '\r'.code.toByte()) {
            lineEnd++
        }
        val raw = String(data, 0, lineEnd, Charsets.ISO_8859_1)
        return if (raw.startsWith("%PDF-")) raw else "%PDF-1.4"
    }

    private fun buildRewrittenDictBody(
        data: ByteArray,
        entries: List<Pair<String, ByteSpan>>,
        overrides: LinkedHashMap<String, ByteArray>,
        excludeKeys: Set<String>
    ): ByteArray {
        val sb = java.io.ByteArrayOutputStream(256)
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

    private fun parsePdf(pdfFile: File, isCancelled: () -> Boolean): ParsedPdf? {
        val data = pdfFile.readBytes()
        if (data.size < 8) return null
        val headerIdx = indexOfAscii(data, "%PDF-", 0, minOf(data.size, 1024))
        if (headerIdx < 0) return null

        val objects = LinkedHashMap<Int, PdfObjectRecord>()
        val xrefOffsets = parseXrefOffsetsIfPresent(data)

        // گام ۱: اسکن خطی تمام اشیای `N G obj ... endobj` با رد کردن ایمن استریم‌ها
        var pos = headerIdx
        var unresolvedCount = 0
        while (pos < data.size) {
            if ((objects.size and 31) == 0 && isCancelled()) throw InterruptedWriteException()
            val header = findNextObjHeader(data, pos) ?: break
            val objNum = header.objNum
            val genNum = header.genNum
            val bodyStart = header.bodyStart
            val parsedObj = parseSingleObjectAt(
                data = data,
                objNum = objNum,
                genNum = genNum,
                rawObjStart = header.rawStart,
                bodyStart = bodyStart,
                knownObjects = objects,
                xrefOffsets = xrefOffsets
            )
            if (parsedObj == null) {
                pos = bodyStart + 1
                continue
            }
            if (parsedObj.needsLengthResolve) unresolvedCount++
            objects[objNum] = parsedObj
            pos = parsedObj.rawObjEnd
        }

        // گام ۲ (در صورت وجود استریم با /Length غیرمستقیم روبه‌جلو): بازخوانی دقیق شیء با طول واقعی
        if (unresolvedCount > 0) {
            for ((objNum, rec) in objects.toList()) {
                if (!rec.needsLengthResolve) continue
                val reParsed = parseSingleObjectAt(
                    data = data,
                    objNum = objNum,
                    genNum = rec.genNum,
                    rawObjStart = rec.rawObjStart,
                    bodyStart = rec.bodyStart,
                    knownObjects = objects,
                    xrefOffsets = xrefOffsets
                )
                if (reParsed != null) {
                    objects[objNum] = reParsed
                }
            }
        }

        if (objects.isEmpty()) return null

        // یافتن Catalog از روی trailer یا /Type /Catalog
        var catalogObjNum = findRootFromTrailer(data) ?: -1
        if (catalogObjNum !in objects) {
            catalogObjNum = objects.values.firstOrNull { rec ->
                rec.dictEntries?.any { (k, span) ->
                    k == "Type" && readNameValue(data, span) == "Catalog"
                } == true
            }?.objNum ?: -1
        }
        if (catalogObjNum <= 0) return null

        val catalogRec = objects[catalogObjNum] ?: return null
        val pagesRootSpan = catalogRec.dictEntries?.firstOrNull { it.first == "Pages" }?.second ?: return null
        val pagesRootObjNum = parseSingleIndirectRef(data, pagesRootSpan.start, pagesRootSpan.end) ?: return null

        val collectedPages = ArrayList<PageEntry>()
        val visitedNodes = HashSet<Int>()
        collectPagesRecursive(
            data = data,
            objects = objects,
            nodeObjNum = pagesRootObjNum,
            inherited = LinkedHashMap(),
            visitedNodes = visitedNodes,
            outPages = collectedPages,
            isCancelled = isCancelled
        )

        return ParsedPdf(
            data = data,
            objects = objects,
            catalogObjNum = catalogObjNum,
            pagesRootObjNum = pagesRootObjNum,
            pages = collectedPages
        )
    }

    private fun collectPagesRecursive(
        data: ByteArray,
        objects: Map<Int, PdfObjectRecord>,
        nodeObjNum: Int,
        inherited: LinkedHashMap<String, ByteArray>,
        visitedNodes: MutableSet<Int>,
        outPages: MutableList<PageEntry>,
        isCancelled: () -> Boolean
    ) {
        if (isCancelled()) throw InterruptedWriteException()
        if (!visitedNodes.add(nodeObjNum)) return
        val rec = objects[nodeObjNum] ?: return
        val entries = rec.dictEntries ?: return

        val typeName = entries.firstOrNull { it.first == "Type" }?.let { readNameValue(data, it.second) }
        val kidsSpan = entries.firstOrNull { it.first == "Kids" }?.second

        val nextInherited = LinkedHashMap<String, ByteArray>(inherited)
        for (key in INHERITABLE_PAGE_KEYS) {
            val span = entries.firstOrNull { it.first == key }?.second
            if (span != null) {
                nextInherited[key] = data.copyOfRange(span.start, span.end)
            }
        }

        if (kidsSpan != null && typeName != "Page") {
            val kidsRefs = ArrayList<Int>()
            collectIndirectRefs(data, kidsSpan.start, kidsSpan.end) { refId -> kidsRefs.add(refId) }
            for (kidId in kidsRefs) {
                collectPagesRecursive(
                    data = data,
                    objects = objects,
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

    private data class ObjHeaderMatch(val objNum: Int, val genNum: Int, val rawStart: Int, val bodyStart: Int)

    private fun findNextObjHeader(data: ByteArray, from: Int): ObjHeaderMatch? {
        var i = from
        val n = data.size
        while (i < n) {
            // پرش از کامنت‌ها و فقط شروع در مرز توکن
            val b = data[i]
            if (b == '%'.code.toByte()) {
                i = skipLine(data, i)
                continue
            }
            if (b in '0'.code.toByte()..'9'.code.toByte() && (i == 0 || isPdfDelimiterOrSpace(data[i - 1]))) {
                val rawStart = i
                var cur = i
                while (cur < n && data[cur] in '0'.code.toByte()..'9'.code.toByte()) cur++
                val objNum = parseAsciiInt(data, i, cur)
                if (objNum != null && cur < n && isPdfSpace(data[cur])) {
                    val s1 = skipSpacesOnly(data, cur)
                    var gEnd = s1
                    while (gEnd < n && data[gEnd] in '0'.code.toByte()..'9'.code.toByte()) gEnd++
                    val genNum = if (gEnd > s1) parseAsciiInt(data, s1, gEnd) else null
                    if (genNum != null && gEnd < n && isPdfSpace(data[gEnd])) {
                        val s2 = skipSpacesOnly(data, gEnd)
                        if (matchesWordAt(data, s2, "obj")) {
                            val bodyStart = skipWsAndComments(data, s2 + 3)
                            return ObjHeaderMatch(objNum, genNum, rawStart, bodyStart)
                        }
                    }
                }
            }
            i++
        }
        return null
    }

    private fun parseSingleObjectAt(
        data: ByteArray,
        objNum: Int,
        genNum: Int,
        rawObjStart: Int,
        bodyStart: Int,
        knownObjects: Map<Int, PdfObjectRecord>,
        xrefOffsets: Map<Int, Int>
    ): PdfObjectRecord? {
        val firstStart = skipWsAndComments(data, bodyStart)
        if (firstStart >= data.size) return null

        var dictEntries: List<Pair<String, ByteSpan>>? = null
        var dictStart = -1
        var dictEnd = -1

        val valueEnd: Int
        if (firstStart + 1 < data.size && data[firstStart] == '<'.code.toByte() && data[firstStart + 1] == '<'.code.toByte()) {
            val parsedDict = parseDictionaryEntries(data, firstStart) ?: return null
            dictEntries = parsedDict.first
            dictStart = firstStart
            dictEnd = parsedDict.second
            valueEnd = dictEnd
        } else {
            valueEnd = skipPdfValue(data, firstStart)
            if (valueEnd < 0) return null
        }

        val afterVal = skipWsAndComments(data, valueEnd)
        if (matchesWordAt(data, afterVal, "stream")) {
            var streamDataStart = afterVal + 6
            if (streamDataStart < data.size && data[streamDataStart] == '\r'.code.toByte()) streamDataStart++
            if (streamDataStart < data.size && data[streamDataStart] == '\n'.code.toByte()) streamDataStart++

            val lengthSpan = dictEntries?.firstOrNull { it.first == "Length" }?.second
            var resolvedLength: Int? = null
            var needsResolve = false
            if (lengthSpan != null) {
                val direct = parseSimpleInt(data, lengthSpan.start, lengthSpan.end)
                if (direct != null && direct >= 0) {
                    resolvedLength = direct
                } else {
                    val refId = parseSingleIndirectRef(data, lengthSpan.start, lengthSpan.end)
                    if (refId != null) {
                        resolvedLength = resolveIntObjectValue(data, refId, knownObjects, xrefOffsets)
                        if (resolvedLength == null) needsResolve = true
                    }
                }
            }

            val endStreamIdx = if (resolvedLength != null && streamDataStart + resolvedLength <= data.size) {
                val candidate = skipWs(data, streamDataStart + resolvedLength)
                if (matchesWordAt(data, candidate, "endstream")) {
                    candidate
                } else {
                    findEndStreamFallback(data, streamDataStart)
                }
            } else {
                findEndStreamFallback(data, streamDataStart)
            } ?: return null

            val afterEndStream = skipWsAndComments(data, endStreamIdx + 9)
            if (!matchesWordAt(data, afterEndStream, "endobj")) return null
            return PdfObjectRecord(
                objNum = objNum,
                genNum = genNum,
                rawObjStart = rawObjStart,
                rawObjEnd = afterEndStream + 6,
                bodyStart = firstStart,
                bodyEnd = endStreamIdx + 9,
                dictEntries = dictEntries,
                dictStart = dictStart,
                dictEnd = dictEnd,
                hasStream = true,
                needsLengthResolve = needsResolve
            )
        }

        if (matchesWordAt(data, afterVal, "endobj")) {
            return PdfObjectRecord(
                objNum = objNum,
                genNum = genNum,
                rawObjStart = rawObjStart,
                rawObjEnd = afterVal + 6,
                bodyStart = firstStart,
                bodyEnd = valueEnd,
                dictEntries = dictEntries,
                dictStart = dictStart,
                dictEnd = dictEnd,
                hasStream = false,
                needsLengthResolve = false
            )
        }
        return null
    }

    private fun resolveIntObjectValue(
        data: ByteArray,
        objNum: Int,
        knownObjects: Map<Int, PdfObjectRecord>,
        xrefOffsets: Map<Int, Int>
    ): Int? {
        knownObjects[objNum]?.let { rec ->
            return parseSimpleInt(data, rec.bodyStart, rec.bodyEnd)
        }
        val off = xrefOffsets[objNum] ?: return null
        val header = findNextObjHeader(data, off) ?: return null
        if (header.objNum != objNum) return null
        val endVal = skipPdfValue(data, header.bodyStart)
        if (endVal <= header.bodyStart) return null
        return parseSimpleInt(data, header.bodyStart, endVal)
    }

    private fun findEndStreamFallback(data: ByteArray, start: Int): Int? {
        var i = start
        val n = data.size
        while (i + 9 <= n) {
            if (matchesWordAt(data, i, "endstream")) {
                val after = skipWsAndComments(data, i + 9)
                if (matchesWordAt(data, after, "endobj")) {
                    return i
                }
            }
            i++
        }
        return null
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
                // ممکن است ارجاع غیرمستقیم `N G R` باشد یا عدد/بولین/null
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

    private fun findRootFromTrailer(data: ByteArray): Int? {
        val searchFrom = maxOf(0, data.size - 8192)
        val idx = lastIndexOfAscii(data, "trailer", searchFrom, data.size)
        if (idx < 0) return null
        val dictStart = skipWsAndComments(data, idx + 7)
        val entries = parseDictionaryEntries(data, dictStart)?.first ?: return null
        val rootSpan = entries.firstOrNull { it.first == "Root" }?.second ?: return null
        return parseSingleIndirectRef(data, rootSpan.start, rootSpan.end)
    }

    private fun parseXrefOffsetsIfPresent(data: ByteArray): Map<Int, Int> {
        val result = HashMap<Int, Int>()
        val searchFrom = maxOf(0, data.size - 128)
        val sxIdx = lastIndexOfAscii(data, "startxref", searchFrom, data.size)
        if (sxIdx < 0) return result
        val numStart = skipWs(data, sxIdx + 9)
        var numEnd = numStart
        while (numEnd < data.size && data[numEnd] in '0'.code.toByte()..'9'.code.toByte()) numEnd++
        var xrefPos = parseAsciiInt(data, numStart, numEnd) ?: return result

        val visitedXref = HashSet<Int>()
        while (xrefPos in 0 until data.size && visitedXref.add(xrefPos)) {
            val pos = skipWs(data, xrefPos)
            if (!matchesWordAt(data, pos, "xref")) break
            var cur = skipWs(data, pos + 4)
            while (cur < data.size && !matchesWordAt(data, cur, "trailer")) {
                var aEnd = cur
                while (aEnd < data.size && data[aEnd] in '0'.code.toByte()..'9'.code.toByte()) aEnd++
                val startObj = parseAsciiInt(data, cur, aEnd) ?: break
                val s1 = skipWs(data, aEnd)
                var bEnd = s1
                while (bEnd < data.size && data[bEnd] in '0'.code.toByte()..'9'.code.toByte()) bEnd++
                val count = parseAsciiInt(data, s1, bEnd) ?: break
                cur = skipWs(data, bEnd)
                for (k in 0 until count) {
                    if (cur + 18 > data.size) break
                    val lineEnd = findLineEnd(data, cur)
                    val line = String(data, cur, lineEnd - cur, Charsets.ISO_8859_1).trim()
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3 && parts[2] == "n") {
                        parts[0].toIntOrNull()?.let { off ->
                            if (off > 0) result.putIfAbsent(startObj + k, off)
                        }
                    }
                    cur = skipWs(data, lineEnd)
                }
            }
            if (!matchesWordAt(data, cur, "trailer")) break
            val dictStart = skipWsAndComments(data, cur + 7)
            val entries = parseDictionaryEntries(data, dictStart)?.first ?: break
            val prevSpan = entries.firstOrNull { it.first == "Prev" }?.second ?: break
            xrefPos = parseSimpleInt(data, prevSpan.start, prevSpan.end) ?: break
        }
        return result
    }

    private fun readNameValue(data: ByteArray, span: ByteSpan): String? {
        if (span.start >= span.end || data[span.start] != '/'.code.toByte()) return null
        return String(data, span.start + 1, span.end - span.start - 1, Charsets.ISO_8859_1)
    }

    private fun parseSimpleInt(data: ByteArray, start: Int, end: Int): Int? {
        var s = start
        while (s < end && isPdfSpace(data[s])) s++
        var e = end
        while (e > s && isPdfSpace(data[e - 1])) e--
        if (s >= e) return null
        return parseAsciiInt(data, s, e)
    }

    private fun parseAsciiInt(data: ByteArray, start: Int, end: Int): Int? {
        if (start >= end || end - start > 10) return null
        var v = 0L
        for (i in start until end) {
            val d = data[i] - '0'.code.toByte()
            if (d < 0 || d > 9) return null
            v = v * 10L + d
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

    private fun isPdfSpace(b: Byte): Boolean =
        b == 0.toByte() || b == 9.toByte() || b == 10.toByte() ||
            b == 12.toByte() || b == 13.toByte() || b == 32.toByte()

    private fun isPdfDelimiter(b: Byte): Boolean =
        b == '('.code.toByte() || b == ')'.code.toByte() ||
            b == '<'.code.toByte() || b == '>'.code.toByte() ||
            b == '['.code.toByte() || b == ']'.code.toByte() ||
            b == '{'.code.toByte() || b == '}'.code.toByte() ||
            b == '/'.code.toByte() || b == '%'.code.toByte()

    private fun isPdfDelimiterOrSpace(b: Byte): Boolean = isPdfSpace(b) || isPdfDelimiter(b)

    private fun skipSpacesOnly(data: ByteArray, from: Int): Int {
        var i = from
        while (i < data.size && isPdfSpace(data[i])) i++
        return i
    }

    private fun skipWs(data: ByteArray, from: Int): Int = skipSpacesOnly(data, from)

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

    private fun findLineEnd(data: ByteArray, from: Int): Int {
        var i = from
        while (i < data.size && data[i] != '\n'.code.toByte() && data[i] != '\r'.code.toByte()) i++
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

    private fun matchesWordAt(data: ByteArray, offset: Int, word: String): Boolean {
        if (offset < 0 || offset + word.length > data.size) return false
        for (i in word.indices) {
            if (data[offset + i] != word[i].code.toByte()) return false
        }
        val after = offset + word.length
        return after >= data.size || isPdfDelimiterOrSpace(data[after])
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
