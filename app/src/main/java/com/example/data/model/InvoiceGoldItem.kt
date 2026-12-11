package com.example.data.model

import com.example.data.util.MoneyMath
import org.json.JSONArray
import org.json.JSONObject

data class InvoiceGoldItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val rowIndex: Int = -1,
    val title: String,
    val barcode: String = "",
    val goldType: GoldType = GoldType.GOLD_18K,
    val carat: Int = 750,
    val grossWeight: Double = 0.0,
    val stoneDeduction: Double = 0.0,
    val netWeight: Double = 0.0,
    val pricePerGram: Long = 0L,
    val mesghalPrice: Long = 0L,
    val wagePercent: Double = 0.0,
    val wageAmount: Long = 0L,
    val profitPercent: Double = 0.0,
    val profitAmount: Long = 0L,
    val taxPercent: Double = 0.0,
    val taxAmount: Long = 0L,
    val accessoriesPrice: Long = 0L,
    val discountAmount: Long = 0L,
    val finalPrice: Long = 0L,
    val count: Int = 1,
    val imageUri: String = "",
    val description: String = "",
    val assayNumber: String = "",
    val serialBarcodes: List<String> = emptyList(),
    val coinTypeKey: String = ""
) {
    fun resolvedSerialList(): List<String> {
        val explicit = serialBarcodes
            .map { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
            .filter { it.isNotBlank() }
            .distinct()
        if (explicit.isNotEmpty()) return explicit
        return com.example.data.util.GoldBarcodeUtil.parseSerialList(barcode)
    }

    fun containsAnyBatchMatch(batch: com.example.data.db.GoldItemEntity): Boolean {
        val serials = resolvedSerialList()
        if (serials.any { com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(batch, it) }) {
            return true
        }
        val idPrefix = id.substringBefore("_").trim()
        return idPrefix.isNotBlank() && com.example.data.util.GoldBarcodeUtil.matchesAnyBatchBarcode(batch, idPrefix)
    }

    fun resolvedCoinType(): CoinType? {
        if (goldType != GoldType.COIN && coinTypeKey.isBlank()) return null
        return CoinType.resolve(
            coinTypeKey = coinTypeKey,
            title = title,
            carat = carat
        )
    }

    fun isStandardCoinItem(): Boolean {
        val resolvedCoin = resolvedCoinType()
        if (resolvedCoin != null) {
            return goldType == GoldType.COIN && resolvedCoin != CoinType.PARSIAN && netWeight <= 0.0001
        }
        return goldType == GoldType.COIN && netWeight <= 0.0001 && !title.contains("پارسیان")
    }

    fun computeRawGoldValue(): Long {
        return if (isStandardCoinItem()) {
            MoneyMath.coinRawValueToman(pricePerGram, count.coerceAtLeast(1))
        } else {
            val effectiveCarat = if (carat > 0) carat else MoneyMath.CARAT_STANDARD
            MoneyMath.rawGoldValueToman(pricePerGram, netWeight, effectiveCarat)
        }
    }

    fun buildUnbarcodedDescription(invoiceNotes: String = ""): String {
        val specPart = if (isStandardCoinItem()) {
            "ثبت آزاد (بدون بارکد) • ${com.example.ui.components.PersianFormatters.toPersianDigits(count.coerceAtLeast(1).toString())} عدد سکه"
        } else {
            val caratDisplay = if (carat > 0) carat else 750
            "ثبت آزاد (بدون بارکد) • ${goldType.title} • عیار ${com.example.ui.components.PersianFormatters.toPersianDigits(caratDisplay.toString())} • ${com.example.ui.components.PersianFormatters.formatWeight(netWeight)} گرم"
        }
        val noteText = listOf(description.trim(), invoiceNotes.trim())
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" | ")
        return if (noteText.isNotBlank()) "$specPart | توضیح: $noteText" else specPart
    }

    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("rowIndex", rowIndex)
            put("title", title)
            put("barcode", barcode)
            put("goldType", goldType.name)
            put("carat", carat)
            put("grossWeight", grossWeight)
            put("stoneDeduction", stoneDeduction)
            put("netWeight", netWeight)
            put("pricePerGram", pricePerGram)
            put("mesghalPrice", mesghalPrice)
            put("wagePercent", wagePercent)
            put("wageAmount", wageAmount)
            put("profitPercent", profitPercent)
            put("profitAmount", profitAmount)
            put("taxPercent", taxPercent)
            put("taxAmount", taxAmount)
            put("accessoriesPrice", accessoriesPrice)
            put("discountAmount", discountAmount)
            put("finalPrice", finalPrice)
            put("count", count)
            put("imageUri", imageUri)
            put("description", description)
            put("assayNumber", assayNumber)
            val normalizedSerials = resolvedSerialList()
            if (normalizedSerials.isNotEmpty()) {
                put("serialBarcodes", com.example.data.util.GoldBarcodeUtil.serializeSerialList(normalizedSerials))
            }
            if (coinTypeKey.isNotBlank()) {
                put("coinTypeKey", coinTypeKey)
            }
        }
    }

    companion object {
        fun parseGoldType(rawGoldType: String, itemTitle: String = ""): GoldType {
            return try {
                GoldType.valueOf(rawGoldType)
            } catch (_: Exception) {
                when {
                    rawGoldType.contains("COIN", ignoreCase = true) || rawGoldType.contains("سکه") -> GoldType.COIN
                    rawGoldType.contains("INGOT", ignoreCase = true) || rawGoldType.contains("شمش") || itemTitle.trim().startsWith("شمش") -> GoldType.GOLD_INGOT
                    rawGoldType.contains("MELTED", ignoreCase = true) || rawGoldType.contains("آبشده") || itemTitle.contains("آبشده") -> GoldType.GOLD_MELTED
                    rawGoldType.contains("NO_WAGE", ignoreCase = true) || rawGoldType.contains("بدون اجرت") || itemTitle.contains("بدون اجرت") || itemTitle.contains("مستعمل") -> GoldType.GOLD_NO_WAGE
                    rawGoldType.contains("24K", ignoreCase = true) || rawGoldType.contains("۲۴") -> GoldType.GOLD_24K
                    else -> GoldType.GOLD_18K
                }
            }
        }

        fun formatWeightOrCoinSummary(
            itemsJson: String,
            goldType: String,
            itemTitle: String,
            grossWeight: Double,
            netWeight: Double
        ): String {
            val items = listFromJson(itemsJson)
            if (items.isNotEmpty()) {
                val coinCount = items.filter { it.isStandardCoinItem() }.sumOf { it.count.coerceAtLeast(1) }
                val totalGram = MoneyMath.sumWeights(items.filterNot { it.isStandardCoinItem() }.map { it.netWeight })
                return when {
                    totalGram > 0.0001 && coinCount > 0 ->
                        "${com.example.ui.components.PersianFormatters.formatWeight(totalGram)} گرم + ${com.example.ui.components.PersianFormatters.toPersianDigits(coinCount.toString())} سکه"
                    coinCount > 0 ->
                        "${com.example.ui.components.PersianFormatters.toPersianDigits(coinCount.toString())} عدد سکه"
                    else ->
                        "${com.example.ui.components.PersianFormatters.formatWeight(totalGram)} گرم"
                }
            }
            val isLegacyStdCoin = (goldType == "COIN" || goldType.contains("سکه")) &&
                netWeight <= 0.0001 &&
                !itemTitle.contains("پارسیان")
            return if (isLegacyStdCoin) {
                val c = grossWeight.toInt().coerceAtLeast(1)
                "${com.example.ui.components.PersianFormatters.toPersianDigits(c.toString())} عدد سکه"
            } else {
                "${com.example.ui.components.PersianFormatters.formatWeight(netWeight)} گرم"
            }
        }

        fun fromJson(json: JSONObject, strict: Boolean = false): InvoiceGoldItem {
            val goldTypeName = json.optString("goldType", "GOLD_18K")
            val gt = parseGoldType(goldTypeName, json.optString("title", ""))
            val rawBarcode = json.optString("barcode", "")
            val parsedSerials: List<String> = when {
                json.has("serialBarcodes") -> {
                    val arr = json.optJSONArray("serialBarcodes")
                    if (arr != null) {
                        (0 until arr.length())
                            .mapNotNull { idx -> arr.optString(idx)?.let { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) } }
                            .filter { it.isNotBlank() }
                            .distinct()
                    } else {
                        com.example.data.util.GoldBarcodeUtil.parseSerialList(json.optString("serialBarcodes", ""))
                    }
                }
                else -> com.example.data.util.GoldBarcodeUtil.parseSerialList(rawBarcode)
            }
            val grossW = MoneyMath.jsonToFiniteDouble(json, "grossWeight", 0.0, strict = strict)
            val stoneW = MoneyMath.jsonToFiniteDouble(json, "stoneDeduction", 0.0, strict = strict)
            val netW = MoneyMath.jsonToFiniteDouble(json, "netWeight", 0.0, strict = strict)
            val wagePct = MoneyMath.jsonToFiniteDouble(json, "wagePercent", 0.0, strict = strict)
            val profitPct = MoneyMath.jsonToFiniteDouble(json, "profitPercent", 0.0, strict = strict)
            val taxPct = MoneyMath.jsonToFiniteDouble(json, "taxPercent", 0.0, strict = strict)
            val pricePerG = MoneyMath.jsonToToman(json, "pricePerGram", 0L, strict = strict)
            val mesghalP = MoneyMath.jsonToToman(json, "mesghalPrice", 0L, strict = strict)
            val wageAmt = MoneyMath.jsonToToman(json, "wageAmount", 0L, strict = strict)
            val profitAmt = MoneyMath.jsonToToman(json, "profitAmount", 0L, strict = strict)
            val taxAmt = MoneyMath.jsonToToman(json, "taxAmount", 0L, strict = strict)
            val accPrice = MoneyMath.jsonToToman(json, "accessoriesPrice", 0L, strict = strict)
            val discAmt = MoneyMath.jsonToToman(json, "discountAmount", 0L, strict = strict)
            val finPrice = MoneyMath.jsonToToman(json, "finalPrice", 0L, strict = strict, required = strict)
            val countVal = json.optInt("count", 1)
            if (strict) {
                if (grossW < -0.01 || stoneW < -0.01 || netW < -0.01) {
                    throw IllegalArgumentException("وزن قلم طلا در JSON فاکتور نمی‌تواند منفی باشد.")
                }
                if (pricePerG < 0L || mesghalP < 0L || wageAmt < 0L || profitAmt < 0L || taxAmt < 0L || accPrice < 0L || discAmt < 0L || finPrice < 0L || countVal < 0) {
                    throw IllegalArgumentException("مبلغ یا تعداد نامعتبر یا منفی در اقلام JSON فاکتور.")
                }
            }
            return InvoiceGoldItem(
                id = json.optString("id", java.util.UUID.randomUUID().toString()),
                rowIndex = json.optInt("rowIndex", -1),
                title = json.optString("title", "طلا"),
                barcode = rawBarcode,
                goldType = gt,
                carat = json.optInt("carat", 750),
                grossWeight = grossW,
                stoneDeduction = stoneW,
                netWeight = netW,
                pricePerGram = pricePerG,
                mesghalPrice = mesghalP,
                wagePercent = wagePct,
                wageAmount = wageAmt,
                profitPercent = profitPct,
                profitAmount = profitAmt,
                taxPercent = taxPct,
                taxAmount = taxAmt,
                accessoriesPrice = accPrice,
                discountAmount = discAmt,
                finalPrice = finPrice,
                count = countVal,
                imageUri = json.optString("imageUri", ""),
                description = json.optString("description", ""),
                assayNumber = json.optString("assayNumber", ""),
                serialBarcodes = parsedSerials,
                coinTypeKey = json.optString("coinTypeKey", "")
            )
        }

        fun listToJson(list: List<InvoiceGoldItem>): String {
            val array = JSONArray()
            list.forEach { array.put(it.toJson()) }
            return array.toString()
        }

        fun listFromJson(jsonStr: String): List<InvoiceGoldItem> {
            if (jsonStr.isBlank()) return emptyList()
            return try {
                val array = JSONArray(jsonStr)
                val list = mutableListOf<InvoiceGoldItem>()
                for (i in 0 until array.length()) {
                    list.add(fromJson(array.getJSONObject(i), strict = false))
                }
                list
            } catch (_: Exception) {
                emptyList()
            }
        }

        /**
         * پردازش سخت‌گیرانه JSON اقلام فاکتور و مرجوعی برای عملیات حسابداری، مرجوعی، انبار و بکاپ.
         */
        fun listFromJsonStrict(jsonStr: String): List<InvoiceGoldItem> {
            if (jsonStr.isBlank()) return emptyList()
            val array = try {
                JSONArray(jsonStr)
            } catch (e: Exception) {
                throw IllegalArgumentException("ساختار JSON اقلام طلا خراب است.", e)
            }
            val list = mutableListOf<InvoiceGoldItem>()
            for (i in 0 until array.length()) {
                val obj = try {
                    array.getJSONObject(i)
                } catch (e: Exception) {
                    throw IllegalArgumentException("ردیف شماره ${i + 1} در JSON اقلام طلا نامعتبر است.", e)
                }
                list.add(fromJson(obj, strict = true))
            }
            return list
        }

        /**
         * محاسبه دقیق اندیس ردیف‌های مرجوع‌شده در فاکتور فروش.
         * این تابع با در نظر گرفتن شماره ردیف (rowIndex) و تطابق یک‌به‌یک (1-to-1 matching)،
         * مانع از علامت‌گذاری اشتباه ردیف‌های تکراری با بارکد یا مشخصات مشابه می‌شود.
         */
        fun computeReturnedRowIndices(
            allInvoiceItems: List<InvoiceGoldItem>,
            returnedItems: List<InvoiceGoldItem>
        ): Set<Int> {
            if (returnedItems.isEmpty()) {
                return allInvoiceItems.indices.toSet()
            }

            val returnedIndices = mutableSetOf<Int>()
            val unmatchedReturned = returnedItems.toMutableList()

            // گام ۱: اولویت اول، تطابق قطعی با شماره ردیف سطر (rowIndex)
            val it1 = unmatchedReturned.iterator()
            while (it1.hasNext()) {
                val ret = it1.next()
                if (ret.rowIndex in allInvoiceItems.indices && ret.rowIndex !in returnedIndices) {
                    returnedIndices.add(ret.rowIndex)
                    it1.remove()
                }
            }

            // گام ۲: تطابق با شناسه یکتا (id) در صورتی که در اقلام فاکتور کاملاً منحصر به فرد باشد
            val it2 = unmatchedReturned.iterator()
            while (it2.hasNext()) {
                val ret = it2.next()
                if (ret.id.isNotBlank()) {
                    val matchingIndices = allInvoiceItems.indices.filter { idx ->
                        idx !in returnedIndices && allInvoiceItems[idx].id == ret.id
                    }
                    if (matchingIndices.size == 1) {
                        returnedIndices.add(matchingIndices.first())
                        it2.remove()
                    }
                }
            }

            // گام ۳: تطابق ۱ به ۱ برای اقلام مرجوعی باقی‌مانده (بر اساس بارکد یا عنوان و وزن)
            for (ret in unmatchedReturned) {
                val matchedIdx = allInvoiceItems.indices.firstOrNull { idx ->
                    idx !in returnedIndices && (
                        (ret.id.isNotBlank() && allInvoiceItems[idx].id == ret.id) ||
                        (ret.barcode.isNotBlank() && allInvoiceItems[idx].barcode == ret.barcode) ||
                        (ret.title.trim() == allInvoiceItems[idx].title.trim() &&
                         kotlin.math.abs(ret.grossWeight - allInvoiceItems[idx].grossWeight) < 0.005)
                    )
                }
                if (matchedIdx != null) {
                    returnedIndices.add(matchedIdx)
                }
            }

            return returnedIndices
        }

        /**
         * ادغام اقلام بسته‌بندی‌شده سریالی (سکه پارسیان، سکه بانکی، شمش) در صورت هم‌دسته، هم‌وزن و هم‌نرخ بودن
         * با حفظ کامل لیست سریال‌های اسکن‌شده روی همان ردیف
         */
        fun mergeOrAppendPackagedItem(
            currentList: List<InvoiceGoldItem>,
            newItem: InvoiceGoldItem,
            isPackagedSerial: Boolean,
            isBuyMode: Boolean
        ): List<InvoiceGoldItem> {
            val newSerials = newItem.resolvedSerialList()
            if (isBuyMode || !isPackagedSerial || newSerials.isEmpty()) {
                return currentList + newItem
            }

            val newCount = newItem.count.coerceAtLeast(1)
            val newUnitGross = if (newItem.isStandardCoinItem()) 1.0 else MoneyMath.prorateWeight(newItem.grossWeight, 1, newCount, MoneyMath.WEIGHT_750_SCALE)
            val newUnitNet = if (newItem.isStandardCoinItem()) 0.0 else MoneyMath.prorateWeight(newItem.netWeight, 1, newCount, MoneyMath.WEIGHT_750_SCALE)

            val matchIndex = currentList.indexOfFirst { existing ->
                val existingSerials = existing.resolvedSerialList()
                if (existingSerials.isEmpty()) return@indexOfFirst false
                val existingCount = existing.count.coerceAtLeast(1)
                val existingUnitGross = if (existing.isStandardCoinItem()) 1.0 else MoneyMath.prorateWeight(existing.grossWeight, 1, existingCount, MoneyMath.WEIGHT_750_SCALE)
                val existingUnitNet = if (existing.isStandardCoinItem()) 0.0 else MoneyMath.prorateWeight(existing.netWeight, 1, existingCount, MoneyMath.WEIGHT_750_SCALE)

                existing.goldType == newItem.goldType &&
                    existing.isStandardCoinItem() == newItem.isStandardCoinItem() &&
                    existing.title.trim() == newItem.title.trim() &&
                    existing.carat == newItem.carat &&
                    kotlin.math.abs(existingUnitGross - newUnitGross) < 0.0005 &&
                    kotlin.math.abs(existingUnitNet - newUnitNet) < 0.0005 &&
                    existing.pricePerGram == newItem.pricePerGram &&
                    kotlin.math.abs(existing.wagePercent - newItem.wagePercent) < 0.001 &&
                    kotlin.math.abs(existing.profitPercent - newItem.profitPercent) < 0.001 &&
                    kotlin.math.abs(existing.taxPercent - newItem.taxPercent) < 0.001 &&
                    existing.description.trim() == newItem.description.trim() &&
                    existing.assayNumber.trim() == newItem.assayNumber.trim()
            }

            if (matchIndex < 0) {
                val normalizedItem = newItem.copy(
                    barcode = newSerials.firstOrNull() ?: newItem.barcode,
                    serialBarcodes = newSerials
                )
                return currentList + normalizedItem
            }

            val existing = currentList[matchIndex]
            val combinedSerials = (existing.resolvedSerialList() + newSerials)
                .map { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
                .filter { it.isNotBlank() }
                .distinct()
            val mergedCount = existing.count.coerceAtLeast(1) + newCount
            val mergedGross = if (existing.isStandardCoinItem()) {
                mergedCount.toDouble()
            } else {
                MoneyMath.addWeights(existing.grossWeight, newItem.grossWeight)
            }
            val mergedNet = if (existing.isStandardCoinItem()) {
                0.0
            } else {
                MoneyMath.addWeights(existing.netWeight, newItem.netWeight)
            }
            val mergedItem = existing.copy(
                barcode = combinedSerials.firstOrNull() ?: existing.barcode,
                serialBarcodes = combinedSerials,
                count = mergedCount,
                grossWeight = mergedGross,
                stoneDeduction = MoneyMath.addWeights(existing.stoneDeduction, newItem.stoneDeduction),
                netWeight = mergedNet,
                wageAmount = existing.wageAmount + newItem.wageAmount,
                profitAmount = existing.profitAmount + newItem.profitAmount,
                taxAmount = existing.taxAmount + newItem.taxAmount,
                accessoriesPrice = existing.accessoriesPrice + newItem.accessoriesPrice,
                discountAmount = existing.discountAmount + newItem.discountAmount,
                finalPrice = existing.finalPrice + newItem.finalPrice
            )

            return currentList.toMutableList().apply {
                this[matchIndex] = mergedItem
            }
        }

        /**
         * ساخت ردیف مرجوعی جزئی برای حالتی که یک ردیف چندسریالی (مثل ۳ عدد پارسیان) دارد
         * و فقط بخشی از سریال‌های آن (مثلاً ۱-۱) مرجوع می‌شود
         */
        fun buildPartialSerialReturnItem(
            item: InvoiceGoldItem,
            selectedSerials: List<String>
        ): InvoiceGoldItem {
            val allSerials = item.resolvedSerialList()
            val totalCount = item.count.coerceAtLeast(1)
            val cleanSelected = selectedSerials
                .map { com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it) }
                .filter { it.isNotBlank() }
                .distinct()
            if (cleanSelected.isEmpty() || totalCount <= 1 || cleanSelected.size >= totalCount) {
                return if (allSerials.isNotEmpty()) {
                    item.copy(
                        barcode = allSerials.first(),
                        serialBarcodes = allSerials
                    )
                } else {
                    item
                }
            }
            val partialCount = cleanSelected.size
            val partialGross = if (item.isStandardCoinItem()) partialCount.toDouble() else MoneyMath.prorateWeight(item.grossWeight, partialCount, totalCount)
            val partialNet = if (item.isStandardCoinItem()) 0.0 else MoneyMath.prorateWeight(item.netWeight, partialCount, totalCount)
            return item.copy(
                barcode = cleanSelected.first(),
                serialBarcodes = cleanSelected,
                count = partialCount,
                grossWeight = partialGross,
                stoneDeduction = MoneyMath.prorateWeight(item.stoneDeduction, partialCount, totalCount),
                netWeight = partialNet,
                wageAmount = MoneyMath.prorateToman(item.wageAmount, partialCount, totalCount),
                profitAmount = MoneyMath.prorateToman(item.profitAmount, partialCount, totalCount),
                taxAmount = MoneyMath.prorateToman(item.taxAmount, partialCount, totalCount),
                accessoriesPrice = MoneyMath.prorateToman(item.accessoriesPrice, partialCount, totalCount),
                discountAmount = MoneyMath.prorateToman(item.discountAmount, partialCount, totalCount),
                finalPrice = MoneyMath.prorateToman(item.finalPrice, partialCount, totalCount)
            )
        }

        /**
         * استخراج اقلام باقی‌مانده نزد مشتری پس از مرجوعی (با پشتیبانی از مرجوعی جزئی سریال‌های یک ردیف)
         */
        fun computeRemainingItemsAfterReturn(
            allInvoiceItems: List<InvoiceGoldItem>,
            returnedItems: List<InvoiceGoldItem>
        ): List<InvoiceGoldItem> {
            if (allInvoiceItems.isEmpty() || returnedItems.isEmpty()) return emptyList()
            val returnedIndices = computeReturnedRowIndices(allInvoiceItems, returnedItems)
            val returnedByRow = mutableMapOf<Int, InvoiceGoldItem>()
            for (ret in returnedItems) {
                if (ret.rowIndex in allInvoiceItems.indices) {
                    returnedByRow[ret.rowIndex] = ret
                }
            }

            val remaining = mutableListOf<InvoiceGoldItem>()
            allInvoiceItems.forEachIndexed { idx, original ->
                if (idx !in returnedIndices) {
                    remaining.add(original)
                } else {
                    val matchedReturn = returnedByRow[idx]
                        ?: returnedItems.firstOrNull {
                            it.id == original.id ||
                                (it.barcode.isNotBlank() && original.resolvedSerialList().contains(
                                    com.example.data.util.GoldBarcodeUtil.normalizeBarcodeToken(it.barcode)
                                ))
                        }
                    if (matchedReturn != null && original.count > matchedReturn.count.coerceAtLeast(1)) {
                        val origSerials = original.resolvedSerialList()
                        val retSerialSet = matchedReturn.resolvedSerialList().toSet()
                        val keptSerials = origSerials.filterNot { retSerialSet.contains(it) }
                        val origCount = original.count.coerceAtLeast(1)
                        val keptCount = if (keptSerials.isNotEmpty()) keptSerials.size else (original.count - matchedReturn.count).coerceAtLeast(1)
                        remaining.add(
                            original.copy(
                                barcode = keptSerials.firstOrNull() ?: original.barcode,
                                serialBarcodes = keptSerials,
                                count = keptCount,
                                grossWeight = if (original.isStandardCoinItem()) keptCount.toDouble() else MoneyMath.subtractWeights(original.grossWeight, matchedReturn.grossWeight),
                                stoneDeduction = MoneyMath.subtractWeights(original.stoneDeduction, matchedReturn.stoneDeduction),
                                netWeight = if (original.isStandardCoinItem()) 0.0 else MoneyMath.subtractWeights(original.netWeight, matchedReturn.netWeight),
                                wageAmount = (original.wageAmount - matchedReturn.wageAmount).coerceAtLeast(0L),
                                profitAmount = (original.profitAmount - matchedReturn.profitAmount).coerceAtLeast(0L),
                                taxAmount = (original.taxAmount - matchedReturn.taxAmount).coerceAtLeast(0L),
                                accessoriesPrice = (original.accessoriesPrice - matchedReturn.accessoriesPrice).coerceAtLeast(0L),
                                discountAmount = (original.discountAmount - matchedReturn.discountAmount).coerceAtLeast(0L),
                                finalPrice = (original.finalPrice - matchedReturn.finalPrice).coerceAtLeast(0L).let {
                                    if (it > 0L) it else MoneyMath.prorateToman(original.finalPrice, keptCount, origCount)
                                }
                            )
                        )
                    }
                }
            }
            return remaining
        }
    }
}

data class UnbarcodedReportItem(
    val invoiceNumber: String,
    val dateShamsi: String,
    val customerName: String,
    val title: String,
    val description: String,
    val goldType: GoldType,
    val carat: Int,
    val netWeight: Double,
    val count: Int,
    val isStandardCoin: Boolean,
    val rawGoldValue: Long,
    val wageAmount: Long,
    val profitAmount: Long,
    val taxAmount: Long,
    val finalPrice: Long,
    val isVoided: Boolean = false
)
