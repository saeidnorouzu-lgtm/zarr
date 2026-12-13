package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

data class SellerProfile(
    val storeName: String = "",
    val phone: String = "",
    val address: String = "",
    val logoPath: String? = null,
    val isEnabled: Boolean = true
) {
    val hasData: Boolean
        get() = storeName.isNotBlank() || phone.isNotBlank() || address.isNotBlank() || !logoPath.isNullOrBlank()
}

data class SellerBankAccount(
    val id: String = java.util.UUID.randomUUID().toString(),
    val bankName: String = "",
    val accountOwner: String = "",
    val accountNumber: String = "",
    val cardNumber: String = "",
    val shabaNumber: String = "",
    val isDefault: Boolean = false,
    val entryType: String = ""
) {
    companion object {
        const val TYPE_ACCOUNT = "ACCOUNT"
        const val TYPE_SHABA = "SHABA"
        const val TYPE_CARD = "CARD"
    }

    val bankAndOwnerTitle: String
        get() {
            val parts = mutableListOf<String>()
            if (bankName.isNotBlank()) parts.add(bankName)
            if (accountOwner.isNotBlank()) parts.add(accountOwner)
            return if (parts.isNotEmpty()) parts.joinToString(" - ") else "حساب بانکی"
        }

    val effectiveAccountNumber: String
        get() {
            return when (entryType) {
                TYPE_ACCOUNT -> accountNumber.trim()
                TYPE_SHABA, TYPE_CARD -> ""
                else -> {
                    val raw = accountNumber.trim()
                    if (raw.isEmpty()) return ""
                    val cleanUpper = raw.uppercase()
                    val digits = raw.filter { it.isDigit() }
                    when {
                        cleanUpper.startsWith("IR") && shabaNumber.isBlank() -> ""
                        digits.length == 16 && cardNumber.isBlank() -> ""
                        else -> raw
                    }
                }
            }
        }

    val effectiveShabaNumber: String
        get() {
            return when (entryType) {
                TYPE_ACCOUNT -> shabaNumber.trim()
                TYPE_SHABA -> shabaNumber.trim().ifBlank { accountNumber.trim() }
                TYPE_CARD -> shabaNumber.trim()
                else -> {
                    if (shabaNumber.isNotBlank()) return shabaNumber.trim()
                    val raw = accountNumber.trim()
                    if (raw.uppercase().startsWith("IR")) raw else ""
                }
            }
        }

    val effectiveCardNumber: String
        get() {
            return when (entryType) {
                TYPE_ACCOUNT -> cardNumber.trim()
                TYPE_CARD -> cardNumber.trim().ifBlank { accountNumber.trim() }
                TYPE_SHABA -> cardNumber.trim()
                else -> {
                    if (cardNumber.isNotBlank()) return cardNumber.trim()
                    val raw = accountNumber.trim()
                    val digits = raw.filter { it.isDigit() }
                    if (digits.length == 16 && !raw.uppercase().startsWith("IR")) raw else ""
                }
            }
        }

    val primaryNumberLabelAndValue: Pair<String, String>?
        get() = when {
            effectiveAccountNumber.isNotBlank() -> "شماره حساب" to effectiveAccountNumber
            effectiveShabaNumber.isNotBlank() -> "شبا" to effectiveShabaNumber
            effectiveCardNumber.isNotBlank() -> "شماره کارت" to effectiveCardNumber
            accountNumber.isNotBlank() && entryType.isBlank() -> "شماره حساب" to accountNumber.trim()
            else -> null
        }

    val displayTitle: String
        get() {
            val parts = mutableListOf<String>()
            if (bankName.isNotBlank()) parts.add(bankName)
            if (accountOwner.isNotBlank()) parts.add(accountOwner)
            val mainNum = effectiveAccountNumber
                .ifBlank { effectiveShabaNumber }
                .ifBlank { effectiveCardNumber }
                .ifBlank { if (entryType.isBlank()) accountNumber else "" }
            if (mainNum.isNotBlank()) parts.add(mainNum)
            return if (parts.isNotEmpty()) parts.joinToString(" - ") else "حساب بانکی"
        }

    val cardDisplayTitle: String
        get() {
            val card = effectiveCardNumber.ifBlank { if (entryType.isBlank()) accountNumber.trim() else "" }
            val parts = mutableListOf<String>()
            if (bankName.isNotBlank()) parts.add(bankName)
            if (accountOwner.isNotBlank()) parts.add(accountOwner)
            if (card.isNotBlank()) parts.add(card)
            return if (parts.isNotEmpty()) parts.joinToString(" - ") else "کارت بانکی"
        }

    val shabaDisplayTitle: String
        get() {
            val shaba = effectiveShabaNumber.ifBlank { if (entryType.isBlank()) accountNumber.trim() else "" }
            val parts = mutableListOf<String>()
            if (bankName.isNotBlank()) parts.add(bankName)
            if (accountOwner.isNotBlank()) parts.add(accountOwner)
            if (shaba.isNotBlank()) parts.add(shaba)
            return if (parts.isNotEmpty()) parts.joinToString(" - ") else "شماره شبا"
        }
}

data class SellerPosDevice(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String = "",
    val terminalNumber: String = "",
    val isDefault: Boolean = false
) {
    val displayTitle: String
        get() = if (terminalNumber.isNotBlank()) "$name (ترمینال: $terminalNumber)" else name.ifBlank { "دستگاه کارتخوان" }
}

object SellerProfilePreferences {
    private const val PREFS_NAME = "seller_profile_prefs"
    private const val KEY_STORE_NAME = "seller_store_name"
    private const val KEY_PHONE = "seller_phone"
    private const val KEY_ADDRESS = "seller_address"
    private const val KEY_LOGO_PATH = "seller_logo_path"
    private const val KEY_IS_ENABLED = "seller_is_enabled"
    private const val KEY_IS_SELLER_MODE = "seller_is_mode_active"
    private const val KEY_BANK_ACCOUNTS = "seller_bank_accounts_json"
    private const val KEY_POS_DEVICES = "seller_pos_devices_json"
    private const val KEY_DISCOUNT_PRESETS = "seller_discount_presets_json"
    private const val LOGO_FILE_NAME = "seller_invoice_logo.png"

    val DEFAULT_DISCOUNT_PRESETS = listOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0)

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getPosDevices(context: Context): List<SellerPosDevice> {
        val prefs = getPrefs(context)
        if (!prefs.contains(KEY_POS_DEVICES)) {
            return defaultPosDevices()
        }
        val jsonStr = prefs.getString(KEY_POS_DEVICES, null) ?: return defaultPosDevices()
        if (jsonStr.isBlank()) {
            return emptyList()
        }
        return try {
            val array = org.json.JSONArray(jsonStr)
            val list = mutableListOf<SellerPosDevice>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    SellerPosDevice(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        name = obj.optString("name", ""),
                        terminalNumber = obj.optString("terminalNumber", ""),
                        isDefault = obj.optBoolean("isDefault", false)
                    )
                )
            }
            list
        } catch (_: Exception) {
            defaultPosDevices()
        }
    }

    private fun defaultPosDevices(): List<SellerPosDevice> {
        return listOf(
            SellerPosDevice(
                id = "default_pos_1",
                name = "کارتخوان بانک ملت",
                isDefault = true
            ),
            SellerPosDevice(
                id = "default_pos_2",
                name = "کارتخوان بانک سامان",
                isDefault = false
            )
        )
    }

    fun savePosDevices(context: Context, devices: List<SellerPosDevice>) {
        val array = org.json.JSONArray()
        devices.forEach { dev ->
            val obj = org.json.JSONObject().apply {
                put("id", dev.id)
                put("name", dev.name)
                put("terminalNumber", dev.terminalNumber)
                put("isDefault", dev.isDefault)
            }
            array.put(obj)
        }
        getPrefs(context).edit().putString(KEY_POS_DEVICES, array.toString()).apply()
    }

    fun addPosDevice(context: Context, device: SellerPosDevice) {
        val current = getPosDevices(context).toMutableList()
        current.add(device)
        savePosDevices(context, current)
    }

    fun removePosDevice(context: Context, deviceId: String) {
        val current = getPosDevices(context).filter { it.id != deviceId }
        savePosDevices(context, current)
    }

    fun getBankAccounts(context: Context): List<SellerBankAccount> {
        val prefs = getPrefs(context)
        if (!prefs.contains(KEY_BANK_ACCOUNTS)) {
            return defaultBankAccounts()
        }
        val jsonStr = prefs.getString(KEY_BANK_ACCOUNTS, null) ?: return defaultBankAccounts()
        if (jsonStr.isBlank()) {
            return emptyList()
        }
        return try {
            val array = org.json.JSONArray(jsonStr)
            val list = mutableListOf<SellerBankAccount>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    SellerBankAccount(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        bankName = obj.optString("bankName", ""),
                        accountOwner = obj.optString("accountOwner", ""),
                        accountNumber = obj.optString("accountNumber", ""),
                        cardNumber = obj.optString("cardNumber", ""),
                        shabaNumber = obj.optString("shabaNumber", ""),
                        isDefault = obj.optBoolean("isDefault", false),
                        entryType = obj.optString("entryType", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            defaultBankAccounts()
        }
    }

    private fun defaultBankAccounts(): List<SellerBankAccount> {
        return listOf(
            SellerBankAccount(
                id = "default_bank_1",
                bankName = "بانک ملت",
                accountOwner = "حساب فروشگاه",
                accountNumber = "۱۲۳۴۵۶۷۸۹۰",
                cardNumber = "۶۱۰۴-۳۳۷۸-۰۰۰۰-۰۰۰۰",
                shabaNumber = "",
                isDefault = true
            )
        )
    }

    fun saveBankAccounts(context: Context, accounts: List<SellerBankAccount>) {
        val array = org.json.JSONArray()
        accounts.forEach { acc ->
            val obj = org.json.JSONObject().apply {
                put("id", acc.id)
                put("bankName", acc.bankName)
                put("accountOwner", acc.accountOwner)
                put("accountNumber", acc.accountNumber)
                put("cardNumber", acc.cardNumber)
                put("shabaNumber", acc.shabaNumber)
                put("isDefault", acc.isDefault)
                put("entryType", acc.entryType)
            }
            array.put(obj)
        }
        getPrefs(context).edit().putString(KEY_BANK_ACCOUNTS, array.toString()).apply()
    }

    fun addBankAccount(context: Context, account: SellerBankAccount) {
        val current = getBankAccounts(context).toMutableList()
        current.add(account)
        saveBankAccounts(context, current)
    }

    fun removeBankAccount(context: Context, accountId: String) {
        val current = getBankAccounts(context).filter { it.id != accountId }
        saveBankAccounts(context, current)
    }

    fun removeAccountNumberFromBank(context: Context, accountId: String) {
        val updated = getBankAccounts(context).mapNotNull { acc ->
            if (acc.id != accountId) acc
            else {
                val preservedCard = acc.effectiveCardNumber
                val preservedShaba = acc.effectiveShabaNumber
                val next = acc.copy(
                    accountNumber = "",
                    cardNumber = preservedCard,
                    shabaNumber = preservedShaba,
                    entryType = when {
                        preservedCard.isNotBlank() && preservedShaba.isBlank() -> SellerBankAccount.TYPE_CARD
                        preservedShaba.isNotBlank() && preservedCard.isBlank() -> SellerBankAccount.TYPE_SHABA
                        acc.entryType == SellerBankAccount.TYPE_ACCOUNT -> ""
                        else -> acc.entryType
                    }
                )
                if (next.effectiveAccountNumber.isBlank() && next.effectiveCardNumber.isBlank() && next.effectiveShabaNumber.isBlank()) null else next
            }
        }
        saveBankAccounts(context, updated)
    }

    fun removeCardNumberFromBank(context: Context, accountId: String) {
        val updated = getBankAccounts(context).mapNotNull { acc ->
            if (acc.id != accountId) acc
            else {
                val clearedAccount = if (acc.effectiveAccountNumber.isBlank() && acc.effectiveShabaNumber.isBlank()) "" else acc.accountNumber
                val next = acc.copy(
                    accountNumber = clearedAccount,
                    cardNumber = "",
                    entryType = if (acc.entryType == SellerBankAccount.TYPE_CARD) "" else acc.entryType
                )
                if (next.effectiveAccountNumber.isBlank() && next.effectiveCardNumber.isBlank() && next.effectiveShabaNumber.isBlank()) null else next
            }
        }
        saveBankAccounts(context, updated)
    }

    fun removeShabaNumberFromBank(context: Context, accountId: String) {
        val updated = getBankAccounts(context).mapNotNull { acc ->
            if (acc.id != accountId) acc
            else {
                val clearedAccount = if (acc.entryType == SellerBankAccount.TYPE_SHABA || acc.accountNumber.trim().uppercase().startsWith("IR")) "" else acc.accountNumber
                val next = acc.copy(
                    accountNumber = clearedAccount,
                    shabaNumber = "",
                    entryType = if (acc.entryType == SellerBankAccount.TYPE_SHABA) "" else acc.entryType
                )
                if (next.effectiveAccountNumber.isBlank() && next.effectiveCardNumber.isBlank() && next.effectiveShabaNumber.isBlank()) null else next
            }
        }
        saveBankAccounts(context, updated)
    }

    fun isSellerMode(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_IS_SELLER_MODE, false)
    }

    fun setSellerMode(context: Context, isEnabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_IS_SELLER_MODE, isEnabled).apply()
    }

    fun getProfile(context: Context): SellerProfile {
        val prefs = getPrefs(context)
        val logoFile = File(context.filesDir, LOGO_FILE_NAME)
        val logoPath = if (logoFile.exists()) logoFile.absolutePath else prefs.getString(KEY_LOGO_PATH, null)
        return SellerProfile(
            storeName = prefs.getString(KEY_STORE_NAME, "") ?: "",
            phone = prefs.getString(KEY_PHONE, "") ?: "",
            address = prefs.getString(KEY_ADDRESS, "") ?: "",
            logoPath = logoPath,
            isEnabled = prefs.getBoolean(KEY_IS_ENABLED, true)
        )
    }

    fun saveProfile(
        context: Context,
        storeName: String,
        phone: String,
        address: String,
        isEnabled: Boolean = true
    ) {
        getPrefs(context).edit()
            .putString(KEY_STORE_NAME, storeName.trim())
            .putString(KEY_PHONE, phone.trim())
            .putString(KEY_ADDRESS, address.trim())
            .putBoolean(KEY_IS_ENABLED, isEnabled)
            .apply()
    }

    fun saveLogoFromUri(context: Context, sourceUri: Uri): String? {
        return try {
            val inputStream = context.contentResolver.openInputStream(sourceUri) ?: return null
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (bitmap != null) {
                try {
                    val destFile = File(context.filesDir, LOGO_FILE_NAME)
                    FileOutputStream(destFile).use { outStream ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, outStream)
                        outStream.flush()
                    }
                    getPrefs(context).edit().putString(KEY_LOGO_PATH, destFile.absolutePath).apply()
                    destFile.absolutePath
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun removeLogo(context: Context) {
        try {
            val file = File(context.filesDir, LOGO_FILE_NAME)
            if (file.exists()) {
                file.delete()
            }
            getPrefs(context).edit().remove(KEY_LOGO_PATH).apply()
        } catch (_: Exception) {}
    }

    suspend fun resolveLogoFileAsync(context: Context): Pair<File, Long>? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val file = File(context.filesDir, LOGO_FILE_NAME)
                val target = when {
                    file.exists() && file.isFile && file.length() > 0L -> file
                    else -> {
                        val path = getPrefs(context).getString(KEY_LOGO_PATH, null)
                        if (!path.isNullOrBlank()) File(path).takeIf { it.exists() && it.isFile && it.length() > 0L } else null
                    }
                } ?: return@withContext null
                target to target.lastModified()
            } catch (_: Exception) {
                null
            }
        }

    fun getLogoBitmap(context: Context, maxSidePx: Int = 512): Bitmap? {
        return try {
            val file = File(context.filesDir, LOGO_FILE_NAME)
            val targetPath = when {
                file.exists() && file.isFile && file.length() > 0L -> file.absolutePath
                else -> {
                    val path = getPrefs(context).getString(KEY_LOGO_PATH, null)
                    if (!path.isNullOrBlank() && File(path).let { it.exists() && it.isFile && it.length() > 0L }) {
                        path
                    } else null
                }
            } ?: return null

            if (maxSidePx <= 0) {
                return BitmapFactory.decodeFile(targetPath)
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(targetPath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / (sampleSize * 2)) >= maxSidePx &&
                (bounds.outHeight / (sampleSize * 2)) >= maxSidePx
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
            }
            BitmapFactory.decodeFile(targetPath, decodeOpts)
        } catch (_: Exception) {
            null
        }
    }

    fun getLogoBase64(context: Context): String {
        return try {
            val file = File(context.filesDir, LOGO_FILE_NAME)
            val target = when {
                file.exists() -> file
                else -> {
                    val path = getPrefs(context).getString(KEY_LOGO_PATH, null)
                    if (!path.isNullOrBlank()) File(path).takeIf { it.exists() } else null
                }
            } ?: return ""
            val bytes = target.readBytes()
            if (bytes.isEmpty() || bytes.size > 2 * 1024 * 1024) return ""
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    fun saveLogoFromBase64(context: Context, base64Str: String): String? {
        if (base64Str.isBlank()) return null
        return try {
            val bytes = android.util.Base64.decode(base64Str, android.util.Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            try {
                val destFile = File(context.filesDir, LOGO_FILE_NAME)
                FileOutputStream(destFile).use { outStream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, outStream)
                    outStream.flush()
                }
                getPrefs(context).edit().putString(KEY_LOGO_PATH, destFile.absolutePath).apply()
                destFile.absolutePath
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getDiscountPresets(context: Context): List<Double> {
        val jsonStr = getPrefs(context).getString(KEY_DISCOUNT_PRESETS, null)
        if (jsonStr.isNullOrBlank()) {
            return DEFAULT_DISCOUNT_PRESETS
        }
        return try {
            val array = org.json.JSONArray(jsonStr)
            val list = mutableListOf<Double>()
            for (i in 0 until array.length()) {
                val value = array.getDouble(i)
                if (value > 0.0) {
                    list.add(value)
                }
            }
            if (list.isEmpty()) DEFAULT_DISCOUNT_PRESETS else list.distinct().sorted()
        } catch (_: Exception) {
            DEFAULT_DISCOUNT_PRESETS
        }
    }

    fun saveDiscountPresets(context: Context, presets: List<Double>) {
        val array = org.json.JSONArray()
        val sortedList = presets.filter { it > 0.0 }.distinct().sorted()
        sortedList.forEach { array.put(it) }
        getPrefs(context).edit().putString(KEY_DISCOUNT_PRESETS, array.toString()).apply()
    }

    fun addDiscountPreset(context: Context, preset: Double): Boolean {
        if (preset <= 0.0 || preset > 100.0) return false
        val current = getDiscountPresets(context).toMutableList()
        if (current.none { kotlin.math.abs(it - preset) < 0.001 }) {
            current.add(preset)
            saveDiscountPresets(context, current)
            return true
        }
        return false
    }

    fun removeDiscountPreset(context: Context, preset: Double) {
        val current = getDiscountPresets(context).filter { kotlin.math.abs(it - preset) >= 0.001 }
        saveDiscountPresets(context, current)
    }

    fun updateDiscountPreset(context: Context, oldPreset: Double, newPreset: Double): Boolean {
        if (newPreset <= 0.0 || newPreset > 100.0) return false
        val current = getDiscountPresets(context).filter { kotlin.math.abs(it - oldPreset) >= 0.001 }.toMutableList()
        current.add(newPreset)
        saveDiscountPresets(context, current)
        return true
    }

    fun resetDiscountPresets(context: Context) {
        saveDiscountPresets(context, DEFAULT_DISCOUNT_PRESETS)
    }
}
