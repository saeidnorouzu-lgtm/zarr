package com.example.data.backup

import androidx.room.withTransaction
import com.example.data.db.AppDatabase
import com.example.data.db.ChequeEntity
import com.example.data.db.CustomerCreditEntity
import com.example.data.db.CustomerEntity
import com.example.data.db.GoldItemEntity
import com.example.data.db.InventoryPartEventEntity
import com.example.data.db.MeltBatchEntity
import com.example.data.db.PriceAlertEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.util.GoldBarcodeUtil
import com.example.data.util.InventoryHistoryUtil
import com.example.data.util.ProductImageStorage
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File

/**
 * موتور بازیابی جریانی و دسته‌ای (Batched Streaming Restore) درون تراکنش اتمی Room.
 *
 * ویژگی‌ها:
 * - خواندن فایل `backup.json` از روی دیسک staging در دسته‌های ۵۰۰ تایی با `JsonReader` (یا مصرف
 *   دسته‌ای از `BackupPayload` برای مسیر سازگاری قدیمی) بدون نگه داشتن لیست‌های ۵۰ هزارتایی در RAM.
 * - حفظ کامل رفتار Replace و Merge، نگاشت دقیق شناسه‌های رابطه‌ای (`customerId`, `parentId`,
 *   `invoiceId`, `creditId`, `abshodehFamilyId`, `sourceItemIdsCsv`, `appliedCreditDetailsJson`).
 * - بررسی نهایی یکپارچگی ارجاعات پیش از SQLite COMMIT با کوئری‌های مستقیم SQL به جای بارگذاری مجدد کل جداول در RAM.
 */
internal object StreamingBackupRestoreEngine {

    private const val RESTORE_BATCH_SIZE = 500

    data class CommitSummary(
        val restoredCustomersCount: Int,
        val restoredInvoicesCount: Int,
        val restoredInventoryCount: Int,
        val restoredCreditsCount: Int,
        val restoredMeltBatchesCount: Int,
        val restoredChequesCount: Int,
        val restoredAlertsCount: Int,
        val invoiceIdsToCancelAlarms: List<Long>,
        val chequeIdsToCancelAlarms: List<Long>,
        val chequesToSchedule: List<ChequeEntity>,
        val hasActiveAlerts: Boolean,
        val activeUnsettledInvoices: List<SalesInvoiceEntity>,
        val restoredInventoryPartEventsCount: Int = 0
    )

    private fun normalizePhone(raw: String): String =
        PersianFormatters.normalizeToEnglishDigits(raw.trim())

    private fun remapAppliedCreditDetailsJson(
        rawJson: String,
        creditIdMap: Map<Long, Long>,
        invoiceIdMap: Map<Long, Long>,
        invoiceNumberToId: Map<String, Long>,
        invoiceLabel: String
    ): String {
        if (rawJson.isBlank()) return rawJson
        val obj = try {
            JSONObject(rawJson)
        } catch (e: Exception) {
            throw IllegalArgumentException("ساختار JSON جزئیات اعتبار فاکتور $invoiceLabel خراب است.", e)
        }
        val oldCreditId = obj.optLong("creditId", 0L)
        if (oldCreditId > 0L) {
            val mappedCreditId = creditIdMap[oldCreditId]
                ?: throw IllegalArgumentException("ارجاع اعتبار خرید (شناسه $oldCreditId) در جزئیات فاکتور $invoiceLabel پس از نگاشت یافت نشد.")
            obj.put("creditId", mappedCreditId)
        }
        val oldSourceInvId = obj.optLong("sourceInvoiceId", 0L)
        if (oldSourceInvId > 0L) {
            val srcNum = obj.optString("sourceInvoiceNumber", "").trim()
            val mappedSourceInvId = invoiceIdMap[oldSourceInvId]
                ?: srcNum.takeIf { it.isNotBlank() }?.let { invoiceNumberToId[it] }
                ?: throw IllegalArgumentException("ارجاع فاکتور مبدا (شناسه $oldSourceInvId) در جزئیات اعتبار فاکتور $invoiceLabel پس از نگاشت یافت نشد.")
            obj.put("sourceInvoiceId", mappedSourceInvId)
        }
        val goldArr = obj.optJSONArray("goldCreditsApplied")
        if (goldArr != null) {
            for (i in 0 until goldArr.length()) {
                val itemObj = try {
                    goldArr.getJSONObject(i)
                } catch (e: Exception) {
                    throw IllegalArgumentException("ردیف نامعتبر در آرایه اعتبارات طلایی فاکتور $invoiceLabel.", e)
                }
                val gCreditId = itemObj.optLong("creditId", 0L)
                if (gCreditId > 0L) {
                    val mappedGCreditId = creditIdMap[gCreditId]
                        ?: throw IllegalArgumentException("ارجاع اعتبار طلایی (شناسه $gCreditId) در جزئیات فاکتور $invoiceLabel پس از نگاشت یافت نشد.")
                    itemObj.put("creditId", mappedGCreditId)
                }
            }
        }
        return obj.toString()
    }

    suspend fun executeRestoreTransaction(
        db: AppDatabase,
        replaceExisting: Boolean,
        stagedBackupJsonFile: File?,
        payloadFallback: DataBackupManager.BackupPayload?,
        expectedTotalRecords: Int,
        restoreCoroutineJob: Job?,
        expectedJsonSize: Long? = null,
        expectedJsonSha256: String? = null,
        onJustBeforeCommit: (suspend () -> Unit)? = null,
        onProgress: (ZipBackupManager.BackupProgress) -> Unit = {}
    ): CommitSummary {
        val customerDao = db.customerDao()
        val inventoryDao = db.inventoryDao()
        val salesInvoiceDao = db.salesInvoiceDao()
        val customerCreditDao = db.customerCreditDao()
        val meltBatchDao = db.meltBatchDao()
        val chequeDao = db.chequeDao()
        val priceAlertDao = db.priceAlertDao()
        val inventoryPartEventDao = db.inventoryPartEventDao()

        return db.withTransaction {
            restoreCoroutineJob?.ensureActive()

            val invoiceIdsToCancelAlarms = ArrayList<Long>()
            val chequeIdsToCancelAlarms = ArrayList<Long>()
            val chequesToSchedule = ArrayList<ChequeEntity>()

            if (replaceExisting) {
                invoiceIdsToCancelAlarms.addAll(salesInvoiceDao.getUnsettledInvoiceIds())
                chequeIdsToCancelAlarms.addAll(chequeDao.getAllChequeIds())

                salesInvoiceDao.deleteAllInvoices()
                customerDao.deleteAllCustomers()
                inventoryDao.deleteAllInventory()
                customerCreditDao.deleteAllCredits()
                meltBatchDao.deleteAll()
                chequeDao.deleteAllCheques()
                priceAlertDao.deleteAllAlerts()
                inventoryPartEventDao.deleteAllEvents()
            }

            // وضعیت فشرده نگاشت شناسه‌ها میان بخش‌ها (بدون نگهداری کل لیست موجودیت‌ها در RAM)
            val customerIdMap = HashMap<Long, Long>()
            val phoneToCustomerId = HashMap<String, Long>()
            val seenReplaceCustomerPhones = HashSet<String>()
            var mergeCustomersLoaded = false
            val mergeExistingCustomersByPhone = HashMap<String, CustomerEntity>()
            val mergeExistingLegacyByName = HashMap<String, CustomerEntity>()

            val invIdMap = HashMap<Long, Long>()
            val liveInvItemIdMap = HashMap<Long, Long>()
            val parentIdByNewInvId = HashMap<Long, Long>()
            val tokenToInvId = HashMap<String, Long>()
            val childParentLinks = ArrayList<Pair<Long, Long>>() // (oldParentId, newId)
            val finalFamilyRootByNewId = HashMap<Long, Long>()
            val orphanEventItemIdMap = HashMap<Long, Long>()
            val orphanEventFamilyIdMap = HashMap<Long, Long>()
            var syntheticDeletedIdInitialized = false
            var nextSyntheticDeletedId = -1L
            var mergeInventoryLoaded = false

            val invoiceIdMap = HashMap<Long, Long>()
            val invoiceNumberToId = HashMap<String, Long>()
            val invoicesNeedingCreditRemapIds = ArrayList<Long>()
            var mergeInvoicesLoaded = false
            val mergeExistingInvByNumber = HashMap<String, Pair<Long, Long>>() // number -> (id, customerId)

            val creditIdMap = HashMap<Long, Long>()
            var mergeCreditsLoaded = false
            val mergeExistingCreditsByKey = HashMap<String, Long>()

            var mergeMeltLoaded = false
            val mergeExistingMeltBarcodes = HashSet<String>()
            val mergeExistingMeltFamilyKeys = HashSet<String>()

            var mergeChequesLoaded = false
            val mergeExistingChequeKeys = HashSet<String>()

            var mergeAlertsLoaded = false
            val mergeExistingAlertKeys = HashSet<String>()

            var mergePartEventsLoaded = false
            val mergeExistingPartEventKeys = HashSet<String>()

            var restoredCustomersCount = 0
            var restoredInventoryCount = 0
            var restoredInvoicesCount = 0
            var restoredCreditsCount = 0
            var restoredMeltBatchesCount = 0
            var restoredChequesCount = 0
            var restoredAlertsCount = 0
            var restoredInventoryPartEventsCount = 0

            var customersDone = false
            var inventoryDone = false
            var invoicesDone = false
            var creditsDone = false

            var processedRecords = 0
            val totalForProgress = expectedTotalRecords.coerceAtLeast(1)
            fun reportBatchProgress(added: Int, label: String) {
                processedRecords += added
                val pct = 55 + ((processedRecords.toLong() * 20L) / totalForProgress.toLong()).toInt().coerceIn(0, 20)
                onProgress(ZipBackupManager.BackupProgress(label, pct, processedRecords, totalForProgress))
            }

            // -----------------------------------------------------------------
            // ۱. پردازش دسته‌ای مشتریان
            // -----------------------------------------------------------------
            suspend fun ensureMergeCustomersLoaded() {
                if (replaceExisting || mergeCustomersLoaded) return
                mergeCustomersLoaded = true
                var lastId = 0L
                while (true) {
                    val page = customerDao.getCustomersPage(lastId, RESTORE_BATCH_SIZE)
                    if (page.isEmpty()) break
                    for (ex in page) {
                        val normP = normalizePhone(ex.phone)
                        if (normP.isNotBlank() && normP.any { it.isDigit() }) {
                            mergeExistingCustomersByPhone[normP] = ex
                            phoneToCustomerId[normP] = ex.id
                        } else if (ex.name.isNotBlank()) {
                            mergeExistingLegacyByName.putIfAbsent(ex.name.trim().lowercase(), ex)
                        }
                    }
                    lastId = page.last().id
                    if (page.size < RESTORE_BATCH_SIZE) break
                }
            }

            suspend fun handleCustomersBatch(batch: List<CustomerEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return
                if (replaceExisting) {
                    val cleanToInsert = ArrayList<CustomerEntity>(batch.size)
                    val insertedMeta = ArrayList<Pair<Long, String>>(batch.size)
                    val duplicateOldIdPhones = ArrayList<Pair<Long, String>>()

                    for (c in batch) {
                        val normP = normalizePhone(c.phone)
                        if (normP.isBlank() || !normP.any { it.isDigit() }) continue
                        if (seenReplaceCustomerPhones.add(normP)) {
                            cleanToInsert.add(
                                c.copy(
                                    id = 0L,
                                    name = c.name.trim().ifBlank { "مشتری محترم" },
                                    phone = normP
                                )
                            )
                            insertedMeta.add(c.id to normP)
                        } else if (c.id > 0L) {
                            duplicateOldIdPhones.add(c.id to normP)
                        }
                    }
                    if (cleanToInsert.isNotEmpty()) {
                        val ids = customerDao.insertCustomers(cleanToInsert)
                        for (idx in insertedMeta.indices) {
                            val newId = ids.getOrNull(idx) ?: 0L
                            val (oldId, normP) = insertedMeta[idx]
                            if (newId > 0L) {
                                phoneToCustomerId[normP] = newId
                                if (oldId > 0L) customerIdMap[oldId] = newId
                            }
                        }
                        restoredCustomersCount += cleanToInsert.size
                    }
                    for ((oldId, normP) in duplicateOldIdPhones) {
                        val mapped = phoneToCustomerId[normP]
                        if (mapped != null) customerIdMap[oldId] = mapped
                    }
                } else {
                    ensureMergeCustomersLoaded()
                    val pendingInserts = ArrayList<CustomerEntity>()
                    val pendingOldIds = ArrayList<Long>()
                    val pendingPhonesInBatch = HashSet<String>()

                    suspend fun flushPendingCustomerInserts() {
                        if (pendingInserts.isEmpty()) return
                        val ids = customerDao.insertCustomers(pendingInserts)
                        for (i in pendingInserts.indices) {
                            val newId = ids.getOrNull(i) ?: 0L
                            val entity = pendingInserts[i]
                            val oldId = pendingOldIds[i]
                            if (newId > 0L) {
                                if (oldId > 0L) customerIdMap[oldId] = newId
                                mergeExistingCustomersByPhone[entity.phone] = entity.copy(id = newId)
                                phoneToCustomerId[entity.phone] = newId
                                restoredCustomersCount++
                            }
                        }
                        pendingInserts.clear()
                        pendingOldIds.clear()
                        pendingPhonesInBatch.clear()
                    }

                    for (c in batch) {
                        val normP = normalizePhone(c.phone)
                        val hasValidPhone = normP.isNotBlank() && normP.any { it.isDigit() }
                        if (!hasValidPhone) {
                            val legacyMatch = mergeExistingLegacyByName[c.name.trim().lowercase()]
                            if (legacyMatch != null && c.id > 0L) {
                                customerIdMap[c.id] = legacyMatch.id
                            }
                            continue
                        }
                        if (normP in pendingPhonesInBatch) {
                            flushPendingCustomerInserts()
                        }
                        val match = mergeExistingCustomersByPhone[normP]
                        if (match != null) {
                            val merged = match.copy(
                                name = if (match.name.isBlank()) c.name else match.name,
                                totalPurchasesCount = maxOf(match.totalPurchasesCount, c.totalPurchasesCount),
                                totalPurchasesAmount = maxOf(match.totalPurchasesAmount, c.totalPurchasesAmount),
                                bankAccountsJson = match.bankAccountsJson.ifBlank { c.bankAccountsJson }
                            )
                            customerDao.updateCustomer(merged)
                            mergeExistingCustomersByPhone[normP] = merged
                            if (c.id > 0L) customerIdMap[c.id] = match.id
                        } else {
                            val entityToInsert = c.copy(
                                id = 0L,
                                name = c.name.trim().ifBlank { "مشتری محترم" },
                                phone = normP
                            )
                            pendingInserts.add(entityToInsert)
                            pendingOldIds.add(c.id)
                            pendingPhonesInBatch.add(normP)
                        }
                    }
                    flushPendingCustomerInserts()
                }
                reportBatchProgress(batch.size, "ثبت دسته‌ای مشتریان...")
            }

            fun finishCustomersSection() {
                customersDone = true
                mergeExistingCustomersByPhone.clear()
                mergeExistingLegacyByName.clear()
                seenReplaceCustomerPhones.clear()
            }

            // -----------------------------------------------------------------
            // ۲. پردازش دسته‌ای موجودی انبار و بازسازی parentId
            // -----------------------------------------------------------------
            suspend fun ensureMergeInventoryLoaded() {
                if (replaceExisting || mergeInventoryLoaded) return
                mergeInventoryLoaded = true
                val refs = inventoryDao.getInventoryMergeRefs()
                for (ex in refs) {
                    parentIdByNewInvId[ex.id] = ex.parentId
                    val tokens = resolveBatchBarcodesFromRef(ex.barcode, ex.serialBarcodes, ex.soldSerialBarcodes)
                    for (t in tokens) {
                        tokenToInvId.putIfAbsent(t, ex.id)
                    }
                }
            }

            suspend fun handleInventoryBatch(batch: List<GoldItemEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return
                if (!replaceExisting) ensureMergeInventoryLoaded()

                val toInsert = ArrayList<GoldItemEntity>(batch.size)
                val oldMeta = ArrayList<Triple<Long, Long, Set<String>>>(batch.size) // (oldId, oldParentId, tokens)
                val pendingTokensInBatch = HashSet<String>()

                suspend fun flushInventoryInserts() {
                    if (toInsert.isEmpty()) return
                    val ids = inventoryDao.insertItemsReturningIds(toInsert)
                    for (i in toInsert.indices) {
                        val newId = ids.getOrNull(i) ?: 0L
                        val (oldId, oldParentId, tokens) = oldMeta[i]
                        if (newId > 0L) {
                            if (oldId > 0L) {
                                invIdMap[oldId] = newId
                                liveInvItemIdMap[oldId] = newId
                            }
                            parentIdByNewInvId[newId] = 0L
                            for (t in tokens) {
                                tokenToInvId.putIfAbsent(t, newId)
                            }
                            if (oldParentId > 0L) {
                                childParentLinks.add(oldParentId to newId)
                            } else {
                                finalFamilyRootByNewId[newId] = newId
                            }
                            restoredInventoryCount++
                        }
                    }
                    toInsert.clear()
                    oldMeta.clear()
                    pendingTokensInBatch.clear()
                }

                for (item in batch) {
                    val normPrimary = GoldBarcodeUtil.normalizeBarcodeToken(item.barcode)
                    if (normPrimary.isBlank()) continue
                    val candidateTokens = GoldBarcodeUtil.resolveAllBatchBarcodes(item)

                    if (!replaceExisting) {
                        if (candidateTokens.any { it in pendingTokensInBatch }) {
                            flushInventoryInserts()
                        }
                        val conflictToken = candidateTokens.firstOrNull { tokenToInvId.containsKey(it) }
                        if (conflictToken != null) {
                            val matchedExistingId = tokenToInvId[conflictToken]
                            if (matchedExistingId != null && item.id > 0L) {
                                invIdMap[item.id] = matchedExistingId
                                liveInvItemIdMap[item.id] = matchedExistingId
                            }
                            continue
                        }
                    }

                    toInsert.add(item.copy(id = 0L, parentId = 0L))
                    oldMeta.add(Triple(item.id, item.parentId, candidateTokens))
                    pendingTokensInBatch.addAll(candidateTokens)
                }
                flushInventoryInserts()
                reportBatchProgress(batch.size, "ثبت دسته‌ای انبار طلا...")
            }

            suspend fun finishInventorySection() {
                // بازسازی دقیق parentId برای زیرپارت‌ها (و ارتقای گروه بدون سرپرست در صورت نیاز)
                val orphanGroupRoots = HashMap<Long, Long>()
                for ((oldParentId, newId) in childParentLinks) {
                    val mappedParentNewId = invIdMap[oldParentId]
                    if (mappedParentNewId != null) {
                        val targetParentParent = parentIdByNewInvId[mappedParentNewId] ?: 0L
                        val trueRootId = if (targetParentParent > 0L) targetParentParent else mappedParentNewId
                        if (trueRootId > 0L && trueRootId != newId) {
                            inventoryDao.updateParentId(newId, trueRootId)
                            parentIdByNewInvId[newId] = trueRootId
                            finalFamilyRootByNewId[newId] = trueRootId
                        } else {
                            finalFamilyRootByNewId[newId] = newId
                        }
                    }
                }
                for ((oldParentId, newId) in childParentLinks) {
                    if (invIdMap[oldParentId] == null) {
                        val promotedRootId = orphanGroupRoots[oldParentId]
                        if (promotedRootId == null) {
                            orphanGroupRoots[oldParentId] = newId
                            invIdMap[oldParentId] = newId
                            finalFamilyRootByNewId[newId] = newId
                        } else if (promotedRootId != newId) {
                            inventoryDao.updateParentId(newId, promotedRootId)
                            parentIdByNewInvId[newId] = promotedRootId
                            finalFamilyRootByNewId[newId] = promotedRootId
                        }
                    }
                }
                childParentLinks.clear()
                parentIdByNewInvId.clear()
                inventoryDone = true
            }

            // -----------------------------------------------------------------
            // ۳. پردازش دسته‌ای فاکتورها
            // -----------------------------------------------------------------
            suspend fun ensureMergeInvoicesLoaded() {
                if (replaceExisting || mergeInvoicesLoaded) return
                mergeInvoicesLoaded = true
                val refs = salesInvoiceDao.getInvoiceMergeRefs()
                for (ex in refs) {
                    val num = ex.invoiceNumber.trim()
                    if (num.isNotBlank()) {
                        mergeExistingInvByNumber[num] = ex.id to ex.customerId
                        invoiceNumberToId[num] = ex.id
                    }
                }
            }

            suspend fun handleInvoicesBatch(batch: List<SalesInvoiceEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return

                if (replaceExisting) {
                    val cleanBatch = ArrayList<SalesInvoiceEntity>(batch.size)
                    for (inv in batch) {
                        val mappedCustomerId = if (inv.customerId > 0L) {
                            customerIdMap[inv.customerId]
                                ?: phoneToCustomerId[normalizePhone(inv.customerPhone)]
                                ?: throw IllegalArgumentException(
                                    "ارجاع مشتری (شناسه ${inv.customerId}) در فاکتور ${inv.invoiceNumber} پس از نگاشت یافت نشد."
                                )
                        } else {
                            phoneToCustomerId[normalizePhone(inv.customerPhone)] ?: 0L
                        }
                        cleanBatch.add(inv.copy(id = 0L, customerId = mappedCustomerId))
                    }
                    val insertedIds = salesInvoiceDao.insertInvoices(cleanBatch)
                    for (i in batch.indices) {
                        val oldInv = batch[i]
                        val newId = insertedIds.getOrNull(i) ?: 0L
                        if (newId > 0L) {
                            if (oldInv.id > 0L) invoiceIdMap[oldInv.id] = newId
                            val num = oldInv.invoiceNumber.trim()
                            if (num.isNotBlank()) invoiceNumberToId[num] = newId
                            if (oldInv.appliedCreditId > 0L || oldInv.appliedCreditDetailsJson.isNotBlank()) {
                                invoicesNeedingCreditRemapIds.add(newId)
                            }
                        }
                    }
                    restoredInvoicesCount += cleanBatch.size
                } else {
                    ensureMergeInvoicesLoaded()
                    val pendingInserts = ArrayList<SalesInvoiceEntity>()
                    val pendingOldIds = ArrayList<Long>()
                    val pendingNumbersInBatch = HashSet<String>()

                    suspend fun flushPendingInvoiceInserts() {
                        if (pendingInserts.isEmpty()) return
                        val ids = salesInvoiceDao.insertInvoices(pendingInserts)
                        for (i in pendingInserts.indices) {
                            val newId = ids.getOrNull(i) ?: 0L
                            val inv = pendingInserts[i]
                            val oldId = pendingOldIds[i]
                            if (newId > 0L) {
                                if (oldId > 0L) invoiceIdMap[oldId] = newId
                                val trimmed = inv.invoiceNumber.trim()
                                if (trimmed.isNotBlank()) {
                                    mergeExistingInvByNumber[trimmed] = newId to inv.customerId
                                    invoiceNumberToId[trimmed] = newId
                                }
                                if (inv.appliedCreditId > 0L || inv.appliedCreditDetailsJson.isNotBlank()) {
                                    invoicesNeedingCreditRemapIds.add(newId)
                                }
                                restoredInvoicesCount++
                            }
                        }
                        pendingInserts.clear()
                        pendingOldIds.clear()
                        pendingNumbersInBatch.clear()
                    }

                    for (inv in batch) {
                        val trimmedNum = inv.invoiceNumber.trim()
                        if (trimmedNum.isNotBlank() && trimmedNum in pendingNumbersInBatch) {
                            flushPendingInvoiceInserts()
                        }
                        val match = if (trimmedNum.isNotBlank()) mergeExistingInvByNumber[trimmedNum] else null
                        val matchId = match?.first
                        val matchCustomerId = match?.second ?: 0L

                        val mappedCustomerId = if (inv.customerId > 0L) {
                            customerIdMap[inv.customerId]
                                ?: phoneToCustomerId[normalizePhone(inv.customerPhone)]
                                ?: matchCustomerId.takeIf { it > 0L }
                                ?: throw IllegalArgumentException(
                                    "ارجاع مشتری (شناسه ${inv.customerId}) در فاکتور ${inv.invoiceNumber} در حالت ادغام یافت نشد."
                                )
                        } else {
                            phoneToCustomerId[normalizePhone(inv.customerPhone)]
                                ?: matchCustomerId.takeIf { it > 0L }
                                ?: 0L
                        }

                        if (matchId != null) {
                            val updated = inv.copy(id = matchId, customerId = mappedCustomerId)
                            salesInvoiceDao.updateInvoice(updated)
                            mergeExistingInvByNumber[trimmedNum] = matchId to mappedCustomerId
                            if (updated.isVoided || updated.isSettled || !updated.hasDueReminder) {
                                invoiceIdsToCancelAlarms.add(matchId)
                            }
                            if (inv.id > 0L) invoiceIdMap[inv.id] = matchId
                            invoiceNumberToId[trimmedNum] = matchId
                            if (updated.appliedCreditId > 0L || updated.appliedCreditDetailsJson.isNotBlank()) {
                                invoicesNeedingCreditRemapIds.add(matchId)
                            }
                        } else {
                            pendingInserts.add(inv.copy(id = 0L, customerId = mappedCustomerId))
                            pendingOldIds.add(inv.id)
                            if (trimmedNum.isNotBlank()) pendingNumbersInBatch.add(trimmedNum)
                        }
                    }
                    flushPendingInvoiceInserts()
                }
                reportBatchProgress(batch.size, "ثبت دسته‌ای فاکتورها...")
            }

            fun finishInvoicesSection() {
                invoicesDone = true
                mergeExistingInvByNumber.clear()
            }

            // -----------------------------------------------------------------
            // ۴. پردازش دسته‌ای اعتبارات خرید مشتریان
            // -----------------------------------------------------------------
            suspend fun ensureMergeCreditsLoaded() {
                if (replaceExisting || mergeCreditsLoaded) return
                mergeCreditsLoaded = true
                val refs = customerCreditDao.getCreditMergeRefs()
                for (ex in refs) {
                    val key = "${ex.sourceInvoiceNumber.trim()}|${normalizePhone(ex.customerPhone)}|${ex.originType}|${ex.createdAt}|${ex.originalAmount}"
                    mergeExistingCreditsByKey[key] = ex.id
                }
            }

            suspend fun handleCreditsBatch(batch: List<CustomerCreditEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return
                if (!replaceExisting) ensureMergeCreditsLoaded()

                val toInsert = ArrayList<CustomerCreditEntity>(batch.size)
                val oldMeta = ArrayList<Pair<Long, String>>(batch.size)
                val pendingKeysInBatch = HashSet<String>()

                suspend fun flushCreditInserts() {
                    if (toInsert.isEmpty()) return
                    val ids = customerCreditDao.insertCredits(toInsert)
                    for (i in toInsert.indices) {
                        val newId = ids.getOrNull(i) ?: 0L
                        val (oldId, dedupKey) = oldMeta[i]
                        if (newId > 0L) {
                            if (oldId > 0L) creditIdMap[oldId] = newId
                            if (!replaceExisting) mergeExistingCreditsByKey[dedupKey] = newId
                            restoredCreditsCount++
                        }
                    }
                    toInsert.clear()
                    oldMeta.clear()
                    pendingKeysInBatch.clear()
                }

                for (cr in batch) {
                    val dedupKey = "${cr.sourceInvoiceNumber.trim()}|${normalizePhone(cr.customerPhone)}|${cr.originType}|${cr.createdAt}|${cr.originalAmount}"
                    if (!replaceExisting) {
                        if (dedupKey in pendingKeysInBatch) flushCreditInserts()
                        val existingId = mergeExistingCreditsByKey[dedupKey]
                        if (existingId != null) {
                            if (cr.id > 0L) creditIdMap[cr.id] = existingId
                            continue
                        }
                    }
                    val mappedCustomerId = if (cr.customerId > 0L) {
                        customerIdMap[cr.customerId]
                            ?: phoneToCustomerId[normalizePhone(cr.customerPhone)]
                            ?: throw IllegalArgumentException(
                                "ارجاع مشتری (شناسه ${cr.customerId}) در اعتبار خرید شماره ${cr.id} پس از نگاشت یافت نشد."
                            )
                    } else {
                        phoneToCustomerId[normalizePhone(cr.customerPhone)] ?: 0L
                    }
                    val mappedSourceInvId = if (cr.sourceInvoiceId > 0L) {
                        invoiceIdMap[cr.sourceInvoiceId]
                            ?: cr.sourceInvoiceNumber.trim().takeIf { it.isNotBlank() }?.let { invoiceNumberToId[it] }
                            ?: throw IllegalArgumentException(
                                "ارجاع فاکتور مبدا (شناسه ${cr.sourceInvoiceId}) در اعتبار خرید پس از نگاشت یافت نشد."
                            )
                    } else 0L
                    val mappedConsumedInvId = if (cr.consumedInvoiceId > 0L) {
                        invoiceIdMap[cr.consumedInvoiceId]
                            ?: cr.consumedInvoiceNumber.trim().takeIf { it.isNotBlank() }?.let { invoiceNumberToId[it] }
                            ?: throw IllegalArgumentException(
                                "ارجاع فاکتور مصرف‌کننده (شناسه ${cr.consumedInvoiceId}) در اعتبار خرید پس از نگاشت یافت نشد."
                            )
                    } else 0L

                    toInsert.add(
                        cr.copy(
                            id = 0L,
                            customerId = mappedCustomerId,
                            sourceInvoiceId = mappedSourceInvId,
                            consumedInvoiceId = mappedConsumedInvId
                        )
                    )
                    oldMeta.add(cr.id to dedupKey)
                    pendingKeysInBatch.add(dedupKey)
                }
                flushCreditInserts()
                reportBatchProgress(batch.size, "ثبت دسته‌ای اعتبارات مشتریان...")
            }

            fun finishCreditsSection() {
                creditsDone = true
                mergeExistingCreditsByKey.clear()
            }

            // -----------------------------------------------------------------
            // ۵. پردازش دسته‌ای اسناد بوته‌های ذوب
            // -----------------------------------------------------------------
            suspend fun ensureMergeMeltLoaded() {
                if (replaceExisting || mergeMeltLoaded) return
                mergeMeltLoaded = true
                val refs = meltBatchDao.getMeltMergeRefs()
                for (ex in refs) {
                    val b = GoldBarcodeUtil.normalizeBarcodeToken(ex.abshodehBarcode)
                    if (b.isNotBlank()) mergeExistingMeltBarcodes.add(b)
                    mergeExistingMeltFamilyKeys.add("${ex.abshodehFamilyId}|${ex.sentAt}")
                }
            }

            suspend fun handleMeltBatchesBatch(batch: List<MeltBatchEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return
                if (!replaceExisting) ensureMergeMeltLoaded()

                val toInsert = ArrayList<MeltBatchEntity>(batch.size)
                for (mb in batch) {
                    val normBarcode = GoldBarcodeUtil.normalizeBarcodeToken(mb.abshodehBarcode)
                    val mappedRawFamily = if (mb.abshodehFamilyId > 0L) {
                        invIdMap[mb.abshodehFamilyId]
                            ?: normBarcode.takeIf { it.isNotBlank() }?.let { tokenToInvId[it] }
                            ?: throw IllegalArgumentException(
                                "ارجاع خانواده آبشده (شناسه ${mb.abshodehFamilyId}) در سند ذوب «${mb.title}» پس از نگاشت یافت نشد."
                            )
                    } else 0L
                    val mappedFamilyId = finalFamilyRootByNewId[mappedRawFamily] ?: mappedRawFamily
                    val familyKey = "$mappedFamilyId|${mb.sentAt}"

                    if (!replaceExisting &&
                        ((normBarcode.isNotBlank() && mergeExistingMeltBarcodes.contains(normBarcode)) ||
                            mergeExistingMeltFamilyKeys.contains(familyKey))
                    ) {
                        continue
                    }

                    val remappedSourceIds = ArrayList<Long>()
                    if (mb.sourceItemIdsCsv.isNotBlank()) {
                        for (rawTok in mb.sourceItemIdsCsv.split(",")) {
                            val tok = rawTok.trim()
                            if (tok.isEmpty()) continue
                            val oldSrcId = tok.toLongOrNull()
                                ?: throw IllegalArgumentException(
                                    "شناسه نامعتبر ($tok) در فهرست اقلام مبدا سند ذوب «${mb.title}»."
                                )
                            if (oldSrcId <= 0L) {
                                throw IllegalArgumentException(
                                    "شناسه غیرمثبت ($oldSrcId) در فهرست اقلام مبدا سند ذوب «${mb.title}»."
                                )
                            }
                            val mappedSrcId = invIdMap[oldSrcId]
                                ?: throw IllegalArgumentException(
                                    "ارجاع قلم مبدا انبار (شناسه $oldSrcId) در سند ذوب «${mb.title}» پس از نگاشت یافت نشد."
                                )
                            remappedSourceIds.add(mappedSrcId)
                        }
                    }
                    val remappedSourceCsv = remappedSourceIds.distinct().joinToString(",")
                    toInsert.add(
                        mb.copy(
                            id = 0L,
                            abshodehFamilyId = mappedFamilyId,
                            sourceItemIdsCsv = remappedSourceCsv
                        )
                    )
                    if (normBarcode.isNotBlank()) mergeExistingMeltBarcodes.add(normBarcode)
                    mergeExistingMeltFamilyKeys.add(familyKey)
                }
                if (toInsert.isNotEmpty()) {
                    meltBatchDao.insertMeltBatchesReturningIds(toInsert)
                    restoredMeltBatchesCount += toInsert.size
                }
                reportBatchProgress(batch.size, "ثبت دسته‌ای اسناد ذوب...")
            }

            fun finishMeltBatchesSection() {
                mergeExistingMeltBarcodes.clear()
                mergeExistingMeltFamilyKeys.clear()
            }

            // -----------------------------------------------------------------
            // ۶. پردازش دسته‌ای چک‌ها
            // -----------------------------------------------------------------
            suspend fun ensureMergeChequesLoaded() {
                if (replaceExisting || mergeChequesLoaded) return
                mergeChequesLoaded = true
                val refs = chequeDao.getChequeMergeRefs()
                for (ch in refs) {
                    val key = "${ch.type.trim()}|${PersianFormatters.normalizeToEnglishDigits(ch.chequeNumber.trim())}|${PersianFormatters.normalizeToEnglishDigits(ch.dueDateShamsi.trim())}|${ch.amount}"
                    mergeExistingChequeKeys.add(key)
                }
            }

            suspend fun handleChequesBatch(batch: List<ChequeEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return
                if (!replaceExisting) ensureMergeChequesLoaded()

                val toInsert = ArrayList<ChequeEntity>(batch.size)
                for (ch in batch) {
                    val key = "${ch.type.trim()}|${PersianFormatters.normalizeToEnglishDigits(ch.chequeNumber.trim())}|${PersianFormatters.normalizeToEnglishDigits(ch.dueDateShamsi.trim())}|${ch.amount}"
                    if (!replaceExisting && mergeExistingChequeKeys.contains(key)) continue
                    toInsert.add(ch.copy(id = 0L))
                    mergeExistingChequeKeys.add(key)
                }
                if (toInsert.isNotEmpty()) {
                    val ids = chequeDao.insertCheques(toInsert)
                    for (i in toInsert.indices) {
                        val newId = ids.getOrNull(i) ?: 0L
                        val inserted = toInsert[i].copy(id = newId)
                        if (newId > 0L && inserted.hasAlarm && inserted.status == ChequeEntity.STATUS_IN_PROGRESS) {
                            chequesToSchedule.add(inserted)
                        }
                    }
                    restoredChequesCount += toInsert.size
                }
                reportBatchProgress(batch.size, "ثبت دسته‌ای چک‌ها...")
            }

            fun finishChequesSection() {
                mergeExistingChequeKeys.clear()
            }

            // -----------------------------------------------------------------
            // ۷. پردازش دسته‌ای هشدارهای قیمت
            // -----------------------------------------------------------------
            suspend fun ensureMergeAlertsLoaded() {
                if (replaceExisting || mergeAlertsLoaded) return
                mergeAlertsLoaded = true
                val refs = priceAlertDao.getAlertMergeRefs()
                for (al in refs) {
                    val key = "${al.symbolKey.trim()}|${al.conditionType}|${al.targetPrice.toLong()}|${al.createdAt}"
                    mergeExistingAlertKeys.add(key)
                }
            }

            suspend fun handleAlertsBatch(batch: List<PriceAlertEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return
                if (!replaceExisting) ensureMergeAlertsLoaded()

                val toInsert = ArrayList<PriceAlertEntity>(batch.size)
                for (al in batch) {
                    val key = "${al.symbolKey.trim()}|${al.conditionType}|${al.targetPrice.toLong()}|${al.createdAt}"
                    if (!replaceExisting && mergeExistingAlertKeys.contains(key)) continue
                    toInsert.add(al.copy(id = 0L))
                    mergeExistingAlertKeys.add(key)
                }
                if (toInsert.isNotEmpty()) {
                    priceAlertDao.insertAlerts(toInsert)
                    restoredAlertsCount += toInsert.size
                }
                reportBatchProgress(batch.size, "ثبت دسته‌ای هشدارهای قیمت...")
            }

            fun finishAlertsSection() {
                mergeExistingAlertKeys.clear()
            }

            // -----------------------------------------------------------------
            // ۷-ب. پردازش دسته‌ای تاریخچه رویدادهای پارت‌های انبار
            // -----------------------------------------------------------------
            suspend fun ensureMergePartEventsLoaded() {
                if (replaceExisting || mergePartEventsLoaded) return
                mergePartEventsLoaded = true
                val refs = inventoryPartEventDao.getEventMergeRefs()
                for (ex in refs) {
                    mergeExistingPartEventKeys.add(
                        InventoryHistoryUtil.buildMergeKey(
                            itemId = ex.itemId,
                            barcode = ex.barcode,
                            eventType = ex.eventType,
                            timestamp = ex.timestamp,
                            invoiceNumber = ex.invoiceNumber,
                            fromLocation = ex.fromLocation,
                            toLocation = ex.toLocation,
                            affectedSerials = ex.affectedSerials,
                            changeSummary = ex.changeSummary
                        )
                    )
                }
            }

            suspend fun ensureSyntheticDeletedIdCursor() {
                if (syntheticDeletedIdInitialized) return
                syntheticDeletedIdInitialized = true
                val minExisting = inventoryPartEventDao.getMinItemId() ?: 0L
                nextSyntheticDeletedId = minOf(0L, minExisting) - 1L
            }

            suspend fun handleInventoryPartEventsBatch(batch: List<InventoryPartEventEntity>) {
                restoreCoroutineJob?.ensureActive()
                if (batch.isEmpty()) return
                if (!replaceExisting) ensureMergePartEventsLoaded()
                ensureSyntheticDeletedIdCursor()

                val toInsert = ArrayList<InventoryPartEventEntity>(batch.size)
                for (ev in batch) {
                    // اگر پارت زنده است (در بخش inventory فایل پشتیبان وجود داشته)، به شناسه زنده جدید نگاشت می‌شود.
                    // اگر پارت حذف‌شده است (در liveInvItemIdMap نیست)، هرگز به بارکد یا شناسه مثبت کالاهای زنده متصل نمی‌شود
                    // و یک شناسه منفیِ یکتای بدون تداخل می‌گیرد تا تاریخچه آن فقط در تاریخچه کل حفظ شود.
                    val liveMappedItemId = liveInvItemIdMap[ev.itemId]
                    val mappedItemId: Long
                    val mappedFamilyId: Long
                    if (liveMappedItemId != null) {
                        mappedItemId = liveMappedItemId
                        mappedFamilyId = finalFamilyRootByNewId[liveMappedItemId]
                            ?: invIdMap[ev.familyId]?.let { finalFamilyRootByNewId[it] ?: it }
                            ?: liveMappedItemId
                    } else {
                        mappedItemId = orphanEventItemIdMap.getOrPut(ev.itemId) {
                            val assigned = nextSyntheticDeletedId
                            nextSyntheticDeletedId -= 1L
                            assigned
                        }
                        mappedFamilyId = invIdMap[ev.familyId]?.let { finalFamilyRootByNewId[it] ?: it }
                            ?: if (ev.familyId == ev.itemId) {
                                mappedItemId
                            } else {
                                orphanEventFamilyIdMap.getOrPut(ev.familyId) {
                                    val assigned = nextSyntheticDeletedId
                                    nextSyntheticDeletedId -= 1L
                                    assigned
                                }
                            }
                    }

                    val mergeKey = InventoryHistoryUtil.buildMergeKey(
                        itemId = mappedItemId,
                        barcode = ev.barcode,
                        eventType = ev.eventType,
                        timestamp = ev.timestamp,
                        invoiceNumber = ev.invoiceNumber,
                        fromLocation = ev.fromLocation,
                        toLocation = ev.toLocation,
                        affectedSerials = ev.affectedSerials,
                        changeSummary = ev.changeSummary
                    )
                    if (!replaceExisting && mergeExistingPartEventKeys.contains(mergeKey)) continue
                    toInsert.add(
                        ev.copy(
                            id = 0L,
                            itemId = mappedItemId,
                            familyId = mappedFamilyId
                        )
                    )
                    mergeExistingPartEventKeys.add(mergeKey)
                }
                if (toInsert.isNotEmpty()) {
                    inventoryPartEventDao.insertEvents(toInsert)
                    restoredInventoryPartEventsCount += toInsert.size
                }
                reportBatchProgress(batch.size, "ثبت دسته‌ای تاریخچه انبار...")
            }

            fun finishInventoryPartEventsSection() {
                mergeExistingPartEventKeys.clear()
                orphanEventItemIdMap.clear()
                orphanEventFamilyIdMap.clear()
            }

            // =================================================================
            // اجرای جریانی (از فایل staging دیسک یا fallback از BackupPayload)
            // =================================================================
            if (stagedBackupJsonFile != null) {
                val deferred = BackupJsonStreamReader.streamForRestoreSinglePass(
                    jsonFile = stagedBackupJsonFile,
                    batchSize = RESTORE_BATCH_SIZE,
                    normalizeImageRefs = true,
                    expectedSize = expectedJsonSize,
                    expectedSha256 = expectedJsonSha256,
                    canConsumeSection = { sec ->
                        when (sec) {
                            "customers", "inventory", "cheques", "priceAlerts" -> true
                            "invoices" -> customersDone
                            "customerCredits" -> customersDone && invoicesDone
                            "meltBatches", "inventoryPartEvents" -> inventoryDone
                            else -> false
                        }
                    },
                    onCustomersBatch = { handleCustomersBatch(it) },
                    onCustomersSectionEnd = { finishCustomersSection() },
                    onInventoryBatch = { handleInventoryBatch(it) },
                    onInventorySectionEnd = { finishInventorySection() },
                    onInvoicesBatch = { handleInvoicesBatch(it) },
                    onInvoicesSectionEnd = { finishInvoicesSection() },
                    onCustomerCreditsBatch = { handleCreditsBatch(it) },
                    onCustomerCreditsSectionEnd = { finishCreditsSection() },
                    onMeltBatchesBatch = { handleMeltBatchesBatch(it) },
                    onMeltBatchesSectionEnd = { finishMeltBatchesSection() },
                    onChequesBatch = { handleChequesBatch(it) },
                    onChequesSectionEnd = { finishChequesSection() },
                    onPriceAlertsBatch = { handleAlertsBatch(it) },
                    onPriceAlertsSectionEnd = { finishAlertsSection() },
                    onInventoryPartEventsBatch = { handleInventoryPartEventsBatch(it) },
                    onInventoryPartEventsSectionEnd = { finishInventoryPartEventsSection() }
                )

                // اگر فایل قدیمی/دستی ترتیب استاندارد کلیدها را نداشت، بخش‌های معوق به ترتیب توپولوژیک خوانده می‌شوند
                if (deferred.isNotEmpty()) {
                    val topoOrder = listOf(
                        "customers",
                        "inventory",
                        "invoices",
                        "customerCredits",
                        "meltBatches",
                        "cheques",
                        "priceAlerts",
                        "inventoryPartEvents"
                    )
                    for (sec in topoOrder) {
                        if (sec !in deferred) continue
                        when (sec) {
                            "customers" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "customers",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readCustomer(it) },
                                    onBatch = { handleCustomersBatch(it) }
                                )
                                finishCustomersSection()
                            }
                            "inventory" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "inventory",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readInventoryItem(it, normalizeImageRefs = true) },
                                    filter = { it.barcode.isNotBlank() },
                                    onBatch = { handleInventoryBatch(it) }
                                )
                                finishInventorySection()
                            }
                            "invoices" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "invoices",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readInvoice(it, normalizeImageRefs = true) },
                                    onBatch = { handleInvoicesBatch(it) }
                                )
                                finishInvoicesSection()
                            }
                            "customerCredits" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "customerCredits",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readCustomerCredit(it, normalizeImageRefs = true) },
                                    onBatch = { handleCreditsBatch(it) }
                                )
                                finishCreditsSection()
                            }
                            "meltBatches" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "meltBatches",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readMeltBatch(it) },
                                    onBatch = { handleMeltBatchesBatch(it) }
                                )
                                finishMeltBatchesSection()
                            }
                            "cheques" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "cheques",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readCheque(it) },
                                    onBatch = { handleChequesBatch(it) }
                                )
                                finishChequesSection()
                            }
                            "priceAlerts" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "priceAlerts",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readPriceAlert(it) },
                                    onBatch = { handleAlertsBatch(it) }
                                )
                                finishAlertsSection()
                            }
                            "inventoryPartEvents" -> {
                                BackupJsonStreamReader.streamSingleSectionFromFile(
                                    jsonFile = stagedBackupJsonFile,
                                    sectionName = "inventoryPartEvents",
                                    batchSize = RESTORE_BATCH_SIZE,
                                    expectedSize = expectedJsonSize,
                                    expectedSha256 = expectedJsonSha256,
                                    itemReader = { BackupJsonStreamReader.readInventoryPartEvent(it) },
                                    onBatch = { handleInventoryPartEventsBatch(it) }
                                )
                                finishInventoryPartEventsSection()
                            }
                        }
                    }
                }
            } else {
                val p = payloadFallback
                    ?: throw IllegalStateException("منبع داده‌ای برای بازیابی وجود ندارد.")
                for (chunk in p.customers.chunked(RESTORE_BATCH_SIZE)) handleCustomersBatch(chunk)
                finishCustomersSection()

                val normInventory = p.inventory.map { item ->
                    if (item.imageUri.isBlank()) item
                    else item.copy(imageUri = ProductImageStorage.normalizeToCanonicalRef(item.imageUri) ?: "")
                }
                for (chunk in normInventory.chunked(RESTORE_BATCH_SIZE)) handleInventoryBatch(chunk)
                finishInventorySection()

                val normInvoices = p.invoices.map { inv ->
                    val newItems = ProductImageStorage.rewriteGoldItemsJsonImageRefs(inv.itemsJson) { raw ->
                        ProductImageStorage.normalizeToCanonicalRef(raw) ?: ""
                    }
                    val newReturned = ProductImageStorage.rewriteGoldItemsJsonImageRefs(inv.returnedItemsJson) { raw ->
                        ProductImageStorage.normalizeToCanonicalRef(raw) ?: ""
                    }
                    if (newItems == inv.itemsJson && newReturned == inv.returnedItemsJson) inv
                    else inv.copy(itemsJson = newItems, returnedItemsJson = newReturned)
                }
                for (chunk in normInvoices.chunked(RESTORE_BATCH_SIZE)) handleInvoicesBatch(chunk)
                finishInvoicesSection()

                val normCredits = p.customerCredits.map { cr ->
                    val newReturned = ProductImageStorage.rewriteGoldItemsJsonImageRefs(cr.returnedItemsJson) { raw ->
                        ProductImageStorage.normalizeToCanonicalRef(raw) ?: ""
                    }
                    if (newReturned == cr.returnedItemsJson) cr else cr.copy(returnedItemsJson = newReturned)
                }
                for (chunk in normCredits.chunked(RESTORE_BATCH_SIZE)) handleCreditsBatch(chunk)
                finishCreditsSection()

                for (chunk in p.meltBatches.chunked(RESTORE_BATCH_SIZE)) handleMeltBatchesBatch(chunk)
                finishMeltBatchesSection()

                for (chunk in p.cheques.chunked(RESTORE_BATCH_SIZE)) handleChequesBatch(chunk)
                finishChequesSection()

                for (chunk in p.priceAlerts.chunked(RESTORE_BATCH_SIZE)) handleAlertsBatch(chunk)
                finishAlertsSection()

                for (chunk in p.inventoryPartEvents.chunked(RESTORE_BATCH_SIZE)) handleInventoryPartEventsBatch(chunk)
                finishInventoryPartEventsSection()
            }

            // ۴-ب. به‌روزرسانی ارجاعات اعتبار خرید داخل فاکتورهایی که از اعتبار استفاده کرده‌اند
            if (invoicesNeedingCreditRemapIds.isNotEmpty()) {
                for (invId in invoicesNeedingCreditRemapIds.distinct()) {
                    restoreCoroutineJob?.ensureActive()
                    val inv = salesInvoiceDao.getInvoiceById(invId)
                        ?: throw IllegalArgumentException("فاکتور بازیابی‌شده (شناسه $invId) برای نگاشت اعتبار یافت نشد.")
                    val newAppliedId = if (inv.appliedCreditId > 0L) {
                        creditIdMap[inv.appliedCreditId]
                            ?: throw IllegalArgumentException(
                                "ارجاع اعتبار خرید (شناسه ${inv.appliedCreditId}) برای فاکتور ${inv.invoiceNumber} پس از نگاشت یافت نشد."
                            )
                    } else 0L
                    val newDetailsJson = remapAppliedCreditDetailsJson(
                        rawJson = inv.appliedCreditDetailsJson,
                        creditIdMap = creditIdMap,
                        invoiceIdMap = invoiceIdMap,
                        invoiceNumberToId = invoiceNumberToId,
                        invoiceLabel = inv.invoiceNumber
                    )
                    if (newAppliedId != inv.appliedCreditId || newDetailsJson != inv.appliedCreditDetailsJson) {
                        salesInvoiceDao.updateInvoice(
                            inv.copy(
                                appliedCreditId = newAppliedId,
                                appliedCreditDetailsJson = newDetailsJson
                            )
                        )
                    }
                }
            }

            // آزادسازی نقشه‌های موقت پیش از بررسی نهایی SQL
            customerIdMap.clear()
            phoneToCustomerId.clear()
            invIdMap.clear()
            liveInvItemIdMap.clear()
            orphanEventItemIdMap.clear()
            orphanEventFamilyIdMap.clear()
            tokenToInvId.clear()
            finalFamilyRootByNewId.clear()
            invoiceIdMap.clear()
            invoiceNumberToId.clear()
            creditIdMap.clear()
            invoicesNeedingCreditRemapIds.clear()

            // ۸. اعتبارسنجی نهایی یکپارچگی ارجاعات پیش از SQLite COMMIT با کوئری‌های سبک SQL (صفر بارگذاری جدول کامل!)
            restoreCoroutineJob?.ensureActive()
            if (salesInvoiceDao.countBrokenCustomerReferences() > 0) {
                throw IllegalArgumentException("ارجاع مشتری در یکی از فاکتورهای بازیابی‌شده در بررسی نهایی نامعتبر است.")
            }
            if (salesInvoiceDao.countBrokenAppliedCreditReferences() > 0) {
                throw IllegalArgumentException("ارجاع اعتبار خرید در یکی از فاکتورهای بازیابی‌شده در بررسی نهایی نامعتبر است.")
            }
            if (customerCreditDao.countBrokenCustomerReferences() > 0) {
                throw IllegalArgumentException("ارجاع مشتری در یکی از اعتبارات خرید بازیابی‌شده در بررسی نهایی نامعتبر است.")
            }
            if (customerCreditDao.countBrokenSourceInvoiceReferences() > 0) {
                throw IllegalArgumentException("ارجاع فاکتور مبدا در یکی از اعتبارات خرید بازیابی‌شده در بررسی نهایی نامعتبر است.")
            }
            if (customerCreditDao.countBrokenConsumedInvoiceReferences() > 0) {
                throw IllegalArgumentException("ارجاع فاکتور مصرف‌کننده در یکی از اعتبارات خرید بازیابی‌شده در بررسی نهایی نامعتبر است.")
            }
            if (inventoryDao.countBrokenParentReferences() > 0) {
                throw IllegalArgumentException("ارجاع سرگروه انبار (parentId) در بررسی نهایی نامعتبر است.")
            }
            if (meltBatchDao.countBrokenFamilyReferences() > 0) {
                throw IllegalArgumentException("ارجاع خانواده آبشده در یکی از اسناد ذوب بازیابی‌شده در بررسی نهایی نامعتبر است.")
            }

            // بررسی دقیق مالکیت اعتبارات و ارجاعات داخلی appliedCreditDetailsJson فقط برای فاکتورهای دارای اعتبار
            val creditLinkedInvoices = salesInvoiceDao.getInvoicesWithAppliedCredits()
            if (creditLinkedInvoices.isNotEmpty()) {
                val creditOwnerMap = HashMap<Long, Long>()
                for (row in customerCreditDao.getAllCreditOwners()) {
                    creditOwnerMap[row.id] = row.customerId
                }
                val allInvoiceIds = BackupRecordValidator.PrimitiveLongSet(256)
                for (id in salesInvoiceDao.getAllInvoiceIds()) allInvoiceIds.add(id)

                for (row in creditLinkedInvoices) {
                    if (row.appliedCreditId > 0L) {
                        val ownerCustId = creditOwnerMap[row.appliedCreditId]
                            ?: throw IllegalArgumentException("ارجاع اعتبار خرید (شناسه ${row.appliedCreditId}) در فاکتور ${row.invoiceNumber} در بررسی نهایی نامعتبر است.")
                        if (row.customerId > 0L && ownerCustId > 0L && ownerCustId != row.customerId) {
                            throw IllegalArgumentException("تعارض مالکیت مشتری بین فاکتور ${row.invoiceNumber} و اعتبار خرید متصل به آن.")
                        }
                    }
                    if (row.appliedCreditDetailsJson.isNotBlank()) {
                        val detailsObj = JSONObject(row.appliedCreditDetailsJson)
                        val detailCreditId = detailsObj.optLong("creditId", 0L)
                        if (detailCreditId > 0L) {
                            val ownerCustId = creditOwnerMap[detailCreditId]
                                ?: throw IllegalArgumentException("ارجاع اعتبار ($detailCreditId) در جزئیات فاکتور ${row.invoiceNumber} در بررسی نهایی نامعتبر است.")
                            if (row.customerId > 0L && ownerCustId > 0L && ownerCustId != row.customerId) {
                                throw IllegalArgumentException("تعارض مالکیت مشتری در جزئیات اعتبار فاکتور ${row.invoiceNumber}.")
                            }
                        }
                        val detailSourceInvId = detailsObj.optLong("sourceInvoiceId", 0L)
                        if (detailSourceInvId > 0L && detailSourceInvId !in allInvoiceIds) {
                            throw IllegalArgumentException("ارجاع فاکتور مبدا ($detailSourceInvId) در جزئیات فاکتور ${row.invoiceNumber} در بررسی نهایی نامعتبر است.")
                        }
                        val goldArr = detailsObj.optJSONArray("goldCreditsApplied")
                        if (goldArr != null) {
                            for (gIdx in 0 until goldArr.length()) {
                                val gObj = goldArr.getJSONObject(gIdx)
                                val gCreditId = gObj.optLong("creditId", 0L)
                                if (gCreditId > 0L) {
                                    val ownerCustId = creditOwnerMap[gCreditId]
                                        ?: throw IllegalArgumentException("ارجاع اعتبار طلایی ($gCreditId) در فاکتور ${row.invoiceNumber} در بررسی نهایی نامعتبر است.")
                                    if (row.customerId > 0L && ownerCustId > 0L && ownerCustId != row.customerId) {
                                        throw IllegalArgumentException("تعارض مالکیت مشتری در آرایه اعتبار طلایی فاکتور ${row.invoiceNumber}.")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // بررسی دقیق sourceItemIdsCsv فقط برای اسناد ذوب دارای اقلام مبدا
            val meltSources = meltBatchDao.getMeltBatchesWithSources()
            if (meltSources.isNotEmpty()) {
                val allInvIds = BackupRecordValidator.PrimitiveLongSet(256)
                for (id in inventoryDao.getAllInventoryIds()) allInvIds.add(id)
                for (mb in meltSources) {
                    for (rawTok in mb.sourceItemIdsCsv.split(",")) {
                        val tok = rawTok.trim()
                        if (tok.isEmpty()) continue
                        val srcId = tok.toLongOrNull()
                        if (srcId == null || srcId !in allInvIds) {
                            throw IllegalArgumentException("ارجاع قلم مبدا انبار ($tok) در سند ذوب «${mb.title}» در بررسی نهایی نامعتبر است.")
                        }
                    }
                }
            }

            val hasActiveAlerts = priceAlertDao.hasActiveAlerts()
            val activeDueReminderInvoices = salesInvoiceDao.getActiveDueReminderInvoicesSync()

            // بررسی قطعی وضعیت لغو دقیقاً در مرز نهایی پیش از SQLite COMMIT
            onJustBeforeCommit?.invoke()
            restoreCoroutineJob?.ensureActive()

            CommitSummary(
                restoredCustomersCount = restoredCustomersCount,
                restoredInvoicesCount = restoredInvoicesCount,
                restoredInventoryCount = restoredInventoryCount,
                restoredCreditsCount = restoredCreditsCount,
                restoredMeltBatchesCount = restoredMeltBatchesCount,
                restoredChequesCount = restoredChequesCount,
                restoredAlertsCount = restoredAlertsCount,
                invoiceIdsToCancelAlarms = invoiceIdsToCancelAlarms.distinct(),
                chequeIdsToCancelAlarms = chequeIdsToCancelAlarms.distinct(),
                chequesToSchedule = chequesToSchedule,
                hasActiveAlerts = hasActiveAlerts,
                activeUnsettledInvoices = activeDueReminderInvoices,
                restoredInventoryPartEventsCount = restoredInventoryPartEventsCount
            )
        }
    }

    private fun resolveBatchBarcodesFromRef(
        barcode: String,
        serialBarcodes: String,
        soldSerialBarcodes: String
    ): Set<String> {
        val result = LinkedHashSet<String>()
        val normPrimary = GoldBarcodeUtil.normalizeBarcodeToken(barcode)
        if (normPrimary.isNotBlank()) result.add(normPrimary)
        if (serialBarcodes.isNotBlank()) {
            for (tok in serialBarcodes.split(",", "\n", " ", ";", "|")) {
                val n = GoldBarcodeUtil.normalizeBarcodeToken(tok)
                if (n.isNotBlank()) result.add(n)
            }
        }
        if (soldSerialBarcodes.isNotBlank()) {
            for (tok in soldSerialBarcodes.split(",", "\n", " ", ";", "|")) {
                val n = GoldBarcodeUtil.normalizeBarcodeToken(tok)
                if (n.isNotBlank()) result.add(n)
            }
        }
        return result
    }
}
