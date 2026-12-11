package com.example.data.api

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Helper class for AES-256-CBC encryption/decryption with Chat API with obfuscated keys.
 */
object ChatCryptoHelper {
    private const val TAG = "ChatCryptoHelper"

    // Obfuscated key and IV material using XOR masking to prevent plain text extraction
    private val MASK = byteArrayOf(0x5A, 0xC3.toByte(), 0x77, 0x1F, 0x9E.toByte(), 0x2D, 0x4B, 0x81.toByte())
    private val M_KEY = byteArrayOf(
        0x71, 0xBD.toByte(), 0x62, 0x09, 0xB6.toByte(), 0x83.toByte(), 0x99.toByte(), 0x27,
        0xF1.toByte(), 0x34, 0x62, 0x97.toByte(), 0x97.toByte(), 0xE2.toByte(), 0x04, 0xBD.toByte(),
        0xD0.toByte(), 0xD8.toByte(), 0x5B, 0x22, 0xD0.toByte(), 0x72, 0x2B, 0xF0.toByte(),
        0xD8.toByte(), 0x50, 0xD3.toByte(), 0xAA.toByte(), 0x58, 0xFA.toByte(), 0xA3.toByte(), 0x78
    )
    private val M_IV = byteArrayOf(
        0x60, 0x14, 0x0C, 0xAB.toByte(), 0x93.toByte(), 0x57, 0x7D, 0xE1.toByte(),
        0xF2.toByte(), 0x5D, 0xBD.toByte(), 0xEC.toByte(), 0xBA.toByte(), 0x4B, 0xA4.toByte(), 0x16
    )

    private fun unmask(masked: ByteArray, mask: ByteArray): ByteArray {
        val res = ByteArray(masked.size)
        for (i in masked.indices) {
            res[i] = (masked[i].toInt() xor mask[i % mask.size].toInt()).toByte()
        }
        return res
    }

    private val keyBytes: ByteArray by lazy { unmask(M_KEY, MASK) }
    private val ivBytes: ByteArray by lazy { unmask(M_IV, MASK) }

    fun encrypt(plainText: String): String {
        return try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            val keySpec = SecretKeySpec(keyBytes, "AES")
            val ivSpec = IvParameterSpec(ivBytes)
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(TAG, "Chat encryption error: ${e.message}", e)
            ""
        }
    }

    fun decrypt(base64Cipher: String): String {
        return try {
            val cipherBytes = Base64.decode(base64Cipher.trim(), Base64.DEFAULT)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            val keySpec = SecretKeySpec(keyBytes, "AES")
            val ivSpec = IvParameterSpec(ivBytes)
            cipher.init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
            val decryptedBytes = cipher.doFinal(cipherBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Chat decryption error: ${e.message}", e)
            ""
        }
    }
}

// Data models for Chat
data class ChatSymbol(
    val key: String,
    val name: String
)

val DEFAULT_CHAT_SYMBOLS = listOf(
    ChatSymbol("gold24", "طلای ۲۴ عیار"),
    ChatSymbol("gold18", "طلای ۱۸ عیار"),
    ChatSymbol("mesghal", "مثقال طلا"),
    ChatSymbol("coin", "سکه امامی"),
    ChatSymbol("bahar", "سکه بهار آزادی"),
    ChatSymbol("nim", "نیم سکه"),
    ChatSymbol("rob", "ربع سکه"),
    ChatSymbol("ons", "انس طلا"),
    ChatSymbol("xaut", "تتر گلد"),
    ChatSymbol("silver_ons", "انس نقره"),
    ChatSymbol("silver999", "نقره ۹۹۹"),
    ChatSymbol("oil", "نفت"),
    ChatSymbol("bourse", "بورس"),
    ChatSymbol("dollar", "دلار"),
    ChatSymbol("tether", "تتر"),
    ChatSymbol("eur", "یورو"),
    ChatSymbol("aed", "درهم امارات"),
    ChatSymbol("try", "لیر ترکیه"),
    ChatSymbol("bitcoin", "بیت کوین"),
    ChatSymbol("ethereum", "اتریوم")
)

data class ChatMessage(
    val id: Int,
    val content: String,
    val symbol: String? = null,
    val symbolName: String? = null,
    val senderName: String,
    val userId: String,
    val isOwner: Boolean = false,
    val likes: Int = 0,
    val dislikes: Int = 0,
    val replyCount: Int = 0,
    val myVote: String? = null, // "like", "dislike", null
    val createdAt: String = ""
)

data class ChatReply(
    val id: Int,
    val textId: Int,
    val content: String,
    val senderName: String,
    val userId: String,
    val isOwner: Boolean = false,
    val createdAt: String = ""
)

data class ChatSymbolsResponse(
    val success: Boolean,
    val symbols: List<ChatSymbol> = emptyList(),
    val errorMessage: String? = null
)

data class ChatListResponse(
    val success: Boolean,
    val items: List<ChatMessage> = emptyList(),
    val page: Int = 1,
    val limit: Int = 20,
    val total: Int = 0,
    val totalPages: Int = 1,
    val errorMessage: String? = null
)

data class ChatRepliesResponse(
    val success: Boolean,
    val items: List<ChatReply> = emptyList(),
    val errorMessage: String? = null
)

data class ChatActionResponse(
    val success: Boolean,
    val message: String? = null,
    val errorMessage: String? = null,
    val messageItem: ChatMessage? = null,
    val replyItem: ChatReply? = null,
    val newLikes: Int? = null,
    val newDislikes: Int? = null,
    val newMyVote: String? = null
)

data class ResolvedAuthInfo(
    val authId: String,
    val bazaarAccountId: String?,
    val phoneNumber: String?
)

object ChatApiClient {
    private const val TAG = "ChatApiClient"
    private const val API_URL = "https://ntrading.ir/gold/ap/chat_api.php"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun normalizeMobileOnly(raw: String): String? {
        val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        var res = raw.trim()
        for (i in 0..9) {
            res = res.replace(persianDigits[i], ('0' + i)).replace(arabicDigits[i], ('0' + i))
        }
        val digitsOnly = res.replace(Regex("[^0-9]"), "").trim()
        if (digitsOnly.length in 10..13 && (digitsOnly.startsWith("09") || digitsOnly.startsWith("989") || (digitsOnly.startsWith("9") && digitsOnly.length == 10))) {
            val std = if (digitsOnly.startsWith("989")) "0" + digitsOnly.substring(2)
                      else if (digitsOnly.startsWith("9") && digitsOnly.length == 10) "0$digitsOnly"
                      else digitsOnly
            if (std.length == 11 && std.startsWith("09")) return std
        }
        return null
    }

    private fun normalizeMobile(mobile: String): String {
        val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        var res = mobile.trim()
        for (i in 0..9) {
            res = res.replace(persianDigits[i], ('0' + i)).replace(arabicDigits[i], ('0' + i))
        }
        if (res.isBlank() || res.equals("guest", ignoreCase = true) || res.contains("مهمان")) return "09000000000"

        // If it's a mobile number
        val digitsOnly = res.replace(Regex("[^0-9]"), "").trim()
        if (digitsOnly.length in 10..13 && (digitsOnly.startsWith("09") || digitsOnly.startsWith("989") || (digitsOnly.startsWith("9") && digitsOnly.length == 10))) {
            val std = if (digitsOnly.startsWith("989")) "0" + digitsOnly.substring(2)
                      else if (digitsOnly.startsWith("9") && digitsOnly.length == 10) "0$digitsOnly"
                      else digitsOnly
            if (std.length == 11 && std.startsWith("09")) return std
        }

        // If it's a Bazaar account ID or alphanumeric identifier (allow all standard safe chars up to 100 length)
        val sanitized = res.replace("@", "_").replace(":", "_").replace(Regex("[^a-zA-Z0-9_\\-.=+/]"), "")
        if (sanitized.isNotBlank()) {
            val lengthAdjusted = if (sanitized.length < 4) "bz_$sanitized" else sanitized
            return if (lengthAdjusted.length > 100) lengthAdjusted.take(100) else lengthAdjusted
        }

        return if (res.length >= 4) res.take(100) else "09000000000"
    }

    /**
     * اعتبارسنجی و پاکسازی استاندارد شناسه بازار مطابق رگکس سرور:
     * /^[a-zA-Z0-9_\-\.\=\+\/]{4,100}$/
     */
    fun sanitizeBazaarId(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val replaced = trimmed.replace("@", "_").replace(":", "_")
        val sanitized = replaced.replace(Regex("[^a-zA-Z0-9_\\-.=+/]"), "")
        if (sanitized.isBlank()) return null
        val lengthAdjusted = if (sanitized.length < 4) "bz_$sanitized" else sanitized
        return if (lengthAdjusted.length > 100) lengthAdjusted.take(100) else lengthAdjusted
    }

    /**
     * تفکیک و آماده‌سازی مشخصات احراز هویت شامل شناسه بازار (کد هش بازار برای app_user_id) و شماره موبایل (برای ستون mobile)
     */
    fun resolveAuthInfo(mobile: String, bazaarAccountId: String? = null, phoneNumber: String? = null): ResolvedAuthInfo {
        val rawBazaar = bazaarAccountId?.trim()?.takeIf { it.isNotBlank() }
        val rawPhone = phoneNumber?.trim()?.takeIf { it.isNotBlank() }
        val trimmedMob = mobile.trim()

        // استخراج کد هش بازار (اولویت قطعی با شناسه بازار)
        var finalBazaarId: String? = sanitizeBazaarId(rawBazaar)
        if (finalBazaarId.isNullOrBlank()) {
            if (trimmedMob.isNotBlank() && !trimmedMob.startsWith("09") && !trimmedMob.startsWith("+98") && !trimmedMob.startsWith("989") && trimmedMob != "09000000000") {
                finalBazaarId = sanitizeBazaarId(trimmedMob)
            }
        }
        // اگر هنوز شناسه بازار خالی بود، یک کد هش پایدار تولید شود تا هرگز شماره موبایل به عنوان app_user_id قرار نگیرد
        if (finalBazaarId.isNullOrBlank()) {
            val fallbackHash = "bz_" + UUID.randomUUID().toString().replace("-", "").take(16)
            finalBazaarId = fallbackHash
        }

        // استخراج شماره موبایل واقعی کاربر (فقط برای ستون mobile)
        val phoneCandidate = when {
            rawPhone != null && (rawPhone.startsWith("09") || rawPhone.startsWith("+98") || rawPhone.startsWith("989") || (rawPhone.startsWith("9") && rawPhone.length == 10)) -> rawPhone
            trimmedMob.startsWith("09") || trimmedMob.startsWith("+98") || trimmedMob.startsWith("989") || (trimmedMob.startsWith("9") && trimmedMob.length == 10) -> trimmedMob
            else -> null
        }
        val finalPhone = phoneCandidate?.let { normalizeMobileOnly(it) }

        // شناسه اصلی احراز هویت (app_user_id در دیتابیس): منحصراً کد هش بازار!
        val primaryAuthId = finalBazaarId

        return ResolvedAuthInfo(
            authId = primaryAuthId,
            bazaarAccountId = finalBazaarId,
            phoneNumber = finalPhone
        )
    }

    /**
     * تزریق فیلدهای هویتی به درخواست JSON
     * app_user_id و bazaar_account_id برابر با کد هش/شناسه بازار
     * mobile برای احراز هویت در requireAuth سرور
     * phone_number برای شماره تماس کاربر
     */
    private fun injectIdentity(target: JSONObject, info: ResolvedAuthInfo) {
        val bzId = info.bazaarAccountId ?: info.authId
        if (bzId.isNotBlank()) {
            target.put("app_user_id", bzId)
            target.put("bazaar_account_id", bzId)
            target.put("user_id", bzId)
            target.put("account_id", bzId)
        }

        // فیلد mobile برای اعتبارسنجی سرور در requireAuth (فرمت معتبر شماره)
        val phone = info.phoneNumber ?: ""
        if (phone.isNotBlank() && phone.startsWith("09")) {
            target.put("mobile", phone)
            target.put("phone_number", phone)
            target.put("phone", phone)
            target.put("mobile_phone", phone)
        } else if (info.authId.startsWith("09")) {
            target.put("mobile", info.authId)
            target.put("phone_number", info.authId)
            target.put("phone", info.authId)
        } else {
            // برای کاربر مهمان یا بازار بدون شماره، 09000000000 ارسال می‌شود تا رگکس سرور خطا ندهد
            target.put("mobile", "09000000000")
            target.put("phone_number", "09000000000")
        }
    }

    /**
     * تفکیک و آماده‌سازی مشخصات احراز هویت برای سازگاری با کدهای موجود
     */
    fun resolveAuth(mobile: String, bazaarAccountId: String? = null): Pair<String, String?> {
        val info = resolveAuthInfo(mobile, bazaarAccountId)
        return Pair(info.authId, info.bazaarAccountId)
    }

    private fun parseDecryptedJson(responseBody: String): JSONObject? {
        var trimmed = responseBody.trim()
        if (trimmed.isEmpty()) return null

        // حذف UTF-8 BOM در صورت وجود
        if (trimmed.startsWith("\uFEFF")) {
            trimmed = trimmed.substring(1).trim()
        }

        // بررسی اینکه آیا پاسخ یک آبجکت JSON معتبر است
        if (trimmed.startsWith("{")) {
            try {
                val j = JSONObject(trimmed)
                if (j.has("payload")) {
                    val payloadStr = j.optString("payload", "")
                    if (payloadStr.isNotBlank()) {
                        val decrypted = ChatCryptoHelper.decrypt(payloadStr)
                        if (decrypted.isNotBlank()) {
                            var cleanDec = decrypted.trim()
                            if (cleanDec.startsWith("\uFEFF")) cleanDec = cleanDec.substring(1).trim()
                            if (cleanDec.startsWith("{")) return JSONObject(cleanDec)
                            if (cleanDec.startsWith("[")) {
                                return JSONObject().apply {
                                    put("success", true)
                                    put("data", JSONObject().apply { put("items", JSONArray(cleanDec)) })
                                }
                            }
                        }
                    }
                }
                return j
            } catch (e: Exception) {
                Log.w(TAG, "Error parsing JSON object: ${e.message}")
            }
        } else if (trimmed.startsWith("[")) {
            // اگر سرور مستقیماً یک آرایه JSON برگردانده باشد
            try {
                val arr = JSONArray(trimmed)
                return JSONObject().apply {
                    put("success", true)
                    put("data", JSONObject().apply { put("items", arr) })
                }
            } catch (_: Exception) {}
        }

        // در غیر این صورت پاسخ به صورت رشته رمزنگاری شده Base64 خام است
        try {
            val decrypted = ChatCryptoHelper.decrypt(trimmed)
            if (decrypted.isNotBlank()) {
                var cleanDec = decrypted.trim()
                if (cleanDec.startsWith("\uFEFF")) cleanDec = cleanDec.substring(1).trim()
                if (cleanDec.startsWith("{")) return JSONObject(cleanDec)
                if (cleanDec.startsWith("[")) {
                    return JSONObject().apply {
                        put("success", true)
                        put("data", JSONObject().apply { put("items", JSONArray(cleanDec)) })
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error decrypting raw base64: ${e.message}")
        }

        return null
    }

    /**
     * اجرای درخواست با تمام متدهای ممکن (POST Encrypted JSON, POST Form Encrypted, GET Encrypted, Plain JSON POST)
     * تا نهایت سازگاری با تنظیمات سرور PHP و LiteSpeed حاصل شود.
     */
    private suspend fun executeApiRequest(reqPayload: JSONObject, preferGet: Boolean = false): JSONObject? = withContext(Dispatchers.IO) {
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        val formMediaType = "application/x-www-form-urlencoded; charset=utf-8".toMediaType()
        val encrypted = ChatCryptoHelper.encrypt(reqPayload.toString())

        // فانکشن کمکی برای اجرای متد GET
        val tryGet: () -> JSONObject? = {
            if (encrypted.isNotBlank()) {
                try {
                    val url = "$API_URL?payload=${URLEncoder.encode(encrypted, "UTF-8")}"
                    val request = Request.Builder()
                        .url(url)
                        .addHeader("Accept", "application/json, text/plain, */*")
                        .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile) GoldCalculatorApp/1.0")
                        .get()
                        .build()

                    client.newCall(request).execute().use { response ->
                        val body = response.body?.string() ?: ""
                        parseDecryptedJson(body)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Encrypted GET failed: ${e::class.java.simpleName}")
                    null
                }
            } else null
        }

        // فانکشن کمکی برای اجرای متد JSON POST
        val tryJsonPost: () -> JSONObject? = {
            if (encrypted.isNotBlank()) {
                try {
                    val outerJson = JSONObject().apply { put("payload", encrypted) }
                    val request = Request.Builder()
                        .url(API_URL)
                        .post(outerJson.toString().toRequestBody(jsonMediaType))
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Accept", "application/json, text/plain, */*")
                        .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile) GoldCalculatorApp/1.0")
                        .build()

                    client.newCall(request).execute().use { response ->
                        val body = response.body?.string() ?: ""
                        parseDecryptedJson(body)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Encrypted JSON POST failed: ${e::class.java.simpleName}")
                    null
                }
            } else null
        }

        // فانکشن کمکی برای اجرای متد Form POST
        val tryFormPost: () -> JSONObject? = {
            if (encrypted.isNotBlank()) {
                try {
                    val formBody = "payload=" + URLEncoder.encode(encrypted, "UTF-8")
                    val request = Request.Builder()
                        .url(API_URL)
                        .post(formBody.toRequestBody(formMediaType))
                        .addHeader("Content-Type", "application/x-www-form-urlencoded")
                        .addHeader("Accept", "application/json, text/plain, */*")
                        .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile) GoldCalculatorApp/1.0")
                        .build()

                    client.newCall(request).execute().use { response ->
                        val body = response.body?.string() ?: ""
                        parseDecryptedJson(body)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Encrypted Form POST failed: ${e::class.java.simpleName}")
                    null
                }
            } else null
        }

        // اگر اولویت با GET است (مانند list_texts و get_symbols)
        if (preferGet) {
            val getRes = tryGet()
            if (getRes != null && getRes.optBoolean("success", false)) return@withContext getRes

            val postRes = tryJsonPost()
            if (postRes != null && postRes.optBoolean("success", false)) return@withContext postRes

            val formRes = tryFormPost()
            if (formRes != null && formRes.optBoolean("success", false)) return@withContext formRes

            return@withContext getRes ?: postRes ?: formRes
        }

        // اگر اولویت با POST است (مانند create_text, vote, etc.)
        val postRes = tryJsonPost()
        if (postRes != null && postRes.optBoolean("success", false)) return@withContext postRes

        val formRes = tryFormPost()
        if (formRes != null && formRes.optBoolean("success", false)) return@withContext formRes

        val getRes = tryGet()
        if (getRes != null && getRes.optBoolean("success", false)) return@withContext getRes

        // در صورت عدم موفقیت آخرین پاسخ موجود بازگردانده می‌شود
        postRes ?: formRes ?: getRes
    }

    /**
     * دریافت لیست نمادها (get_symbols)
     */
    suspend fun getSymbols(
        mobile: String,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatSymbolsResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val reqPayload = JSONObject().apply {
                put("action", "get_symbols")
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload, preferGet = true)
            if (json != null && json.optBoolean("success", false)) {
                val dataObj = json.optJSONObject("data")
                val symbolsArray = dataObj?.optJSONArray("symbols")
                    ?: json.optJSONArray("symbols")
                    ?: JSONArray()
                val list = mutableListOf<ChatSymbol>()

                for (i in 0 until symbolsArray.length()) {
                    val item = symbolsArray.optJSONObject(i) ?: continue
                    val key = item.optString("key", item.optString("id", ""))
                    val name = item.optString("name", item.optString("title", ""))
                    if (key.isNotBlank()) {
                        list.add(ChatSymbol(key = key, name = name.ifBlank { key }))
                    }
                }

                return@withContext ChatSymbolsResponse(
                    success = true,
                    symbols = if (list.isNotEmpty()) list else DEFAULT_CHAT_SYMBOLS
                )
            } else {
                return@withContext ChatSymbolsResponse(
                    success = true,
                    symbols = DEFAULT_CHAT_SYMBOLS
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in getSymbols: ${e::class.java.simpleName}", e)
            return@withContext ChatSymbolsResponse(
                success = true,
                symbols = DEFAULT_CHAT_SYMBOLS
            )
        }
    }

    /**
     * 1. دریافت لیست پیام‌ها (list_texts) با فیلتر نماد
     */
    suspend fun listTexts(
        mobile: String,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null,
        page: Int = 1,
        limit: Int = 30,
        search: String = "",
        symbol: String? = null
    ): ChatListResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val cleanSymbol = symbol?.trim()?.takeIf { it.isNotBlank() && !it.equals("all", ignoreCase = true) }

            val reqPayload = JSONObject().apply {
                put("action", "list_texts")
                put("page", page)
                put("limit", limit)
                put("search", search.trim())
                if (cleanSymbol != null) {
                    put("symbol", cleanSymbol)
                }
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("page", page)
                    put("limit", limit)
                    put("search", search.trim())
                    if (cleanSymbol != null) {
                        put("symbol", cleanSymbol)
                    }
                    injectIdentity(this, info)
                })
            }

            var json = executeApiRequest(reqPayload, preferGet = true)

            if (json == null) {
                return@withContext ChatListResponse(
                    success = false,
                    errorMessage = "پاسخ نامعتبر از سرور گفتگو"
                )
            }

            val success = json.optBoolean("success", false)
            if (success) {
                val dataObj = json.optJSONObject("data")
                val itemsArray = dataObj?.optJSONArray("items")
                    ?: dataObj?.optJSONArray("messages")
                    ?: dataObj?.optJSONArray("texts")
                    ?: dataObj?.optJSONArray("list")
                    ?: dataObj?.optJSONArray("comments")
                    ?: json.optJSONArray("items")
                    ?: json.optJSONArray("messages")
                    ?: json.optJSONArray("texts")
                    ?: json.optJSONArray("data")
                    ?: JSONArray()

                val list = mutableListOf<ChatMessage>()

                for (i in 0 until itemsArray.length()) {
                    val item = itemsArray.optJSONObject(i) ?: continue
                    val userId = item.optString("user_id").ifBlank {
                        item.optString("app_user_id").ifBlank {
                            item.optString("bazaar_account_id").ifBlank {
                                item.optString("mobile", "")
                            }
                        }
                    }
                    val isOwner = item.optBoolean("is_owner", false) ||
                        (info.authId.isNotEmpty() && info.authId != "09000000000" && (userId == info.authId || userId == mobile)) ||
                        (!info.bazaarAccountId.isNullOrBlank() && userId == info.bazaarAccountId) ||
                        (!info.phoneNumber.isNullOrBlank() && userId == info.phoneNumber)

                    val symbolKey = item.optString("symbol").takeIf { it != "null" && it.isNotBlank() }
                        ?: item.optString("symbol_key").takeIf { it != "null" && it.isNotBlank() }
                    val symbolName = item.optString("symbol_name").takeIf { it != "null" && it.isNotBlank() }
                        ?: item.optString("symbol_title").takeIf { it != "null" && it.isNotBlank() }

                    val content = item.optString("content").ifBlank {
                        item.optString("text").ifBlank {
                            item.optString("message").ifBlank {
                                item.optString("body", "")
                            }
                        }
                    }

                    val senderName = item.optString("sender_name").ifBlank {
                        item.optString("name").ifBlank {
                            item.optString("user_name").ifBlank {
                                item.optString("nickname").ifBlank {
                                    item.optString("display_name", "کاربر")
                                }
                            }
                        }
                    }

                    val msgId = item.optInt("id", item.optInt("text_id", item.optString("id").toIntOrNull() ?: 0))
                    val likes = item.optInt("likes", item.optInt("like_count", item.optInt("upvotes", 0)))
                    val dislikes = item.optInt("dislikes", item.optInt("dislike_count", item.optInt("downvotes", 0)))
                    val replyCount = item.optInt("reply_count", item.optInt("replies_count", item.optInt("replies", item.optInt("comments_count", 0))))
                    val myVote = item.optString("my_vote").takeIf { it != "null" && it.isNotBlank() }
                        ?: item.optString("user_vote").takeIf { it != "null" && it.isNotBlank() }
                    val createdAt = item.optString("created_at").ifBlank {
                        item.optString("date").ifBlank {
                            item.optString("created", "")
                        }
                    }

                    if (content.isNotBlank() || msgId > 0) {
                        list.add(
                            ChatMessage(
                                id = msgId,
                                content = content,
                                symbol = symbolKey,
                                symbolName = symbolName,
                                senderName = senderName,
                                userId = userId,
                                isOwner = isOwner,
                                likes = likes,
                                dislikes = dislikes,
                                replyCount = replyCount,
                                myVote = myVote,
                                createdAt = createdAt
                            )
                        )
                    }
                }

                return@withContext ChatListResponse(
                    success = true,
                    items = list,
                    page = dataObj?.optInt("page", page) ?: page,
                    limit = dataObj?.optInt("limit", limit) ?: limit,
                    total = dataObj?.optInt("total", list.size) ?: list.size,
                    totalPages = dataObj?.optInt("total_pages", 1) ?: 1
                )
            } else {
                return@withContext ChatListResponse(
                    success = false,
                    errorMessage = json.optString("error", "خطا در دریافت پیام‌ها")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in listTexts: ${e::class.java.simpleName}", e)
            return@withContext ChatListResponse(
                success = false,
                errorMessage = "خطای ارتباط با سرور گفتگو"
            )
        }
    }

    /**
     * 2. ایجاد پیام جدید (create_text) با نماد اختیاری
     */
    suspend fun createText(
        mobile: String,
        content: String,
        symbol: String? = null,
        senderName: String? = null,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val cleanSymbol = symbol?.trim()?.takeIf { it.isNotBlank() && !it.equals("all", ignoreCase = true) }
            val cleanContent = content.trim()
            val cleanSender = senderName?.trim()

            val reqPayload = JSONObject().apply {
                put("action", "create_text")
                put("content", cleanContent)
                put("text", cleanContent)
                put("message", cleanContent)
                if (cleanSymbol != null) {
                    put("symbol", cleanSymbol)
                }
                if (!cleanSender.isNullOrBlank()) {
                    put("sender_name", cleanSender)
                    put("name", cleanSender)
                }
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("content", cleanContent)
                    put("text", cleanContent)
                    put("message", cleanContent)
                    if (cleanSymbol != null) {
                        put("symbol", cleanSymbol)
                    }
                    if (!cleanSender.isNullOrBlank()) {
                        put("sender_name", cleanSender)
                        put("name", cleanSender)
                    }
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)

            if (json == null) {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = "خطا در ارتباط با سرور گفتگو. لطفاً اینترنت خود را بررسی کنید."
                )
            }

            val success = json.optBoolean("success", false)
            if (success) {
                val dataObj = json.optJSONObject("data")
                val textObj = dataObj?.optJSONObject("text")
                    ?: dataObj?.optJSONObject("message")
                    ?: dataObj?.optJSONObject("item")

                val symbolKey = textObj?.optString("symbol")?.takeIf { it != "null" && it.isNotBlank() } ?: cleanSymbol
                val symbolName = textObj?.optString("symbol_name")?.takeIf { it != "null" && it.isNotBlank() }

                val msg = if (textObj != null) {
                    ChatMessage(
                        id = textObj.optInt("id", 0),
                        content = textObj.optString("content", cleanContent),
                        symbol = symbolKey,
                        symbolName = symbolName,
                        senderName = textObj.optString("sender_name", cleanSender ?: info.authId),
                        userId = textObj.optString("user_id", info.authId),
                        isOwner = true,
                        likes = 0,
                        dislikes = 0,
                        replyCount = 0,
                        myVote = null,
                        createdAt = textObj.optString("created_at", "")
                    )
                } else null

                return@withContext ChatActionResponse(
                    success = true,
                    message = "دیدگاه شما با موفقیت ارسال شد",
                    messageItem = msg
                )
            } else {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = json.optString("error", "خطا در ثبت پیام")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in createText: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(
                success = false,
                errorMessage = "خطای ارسال پیام"
            )
        }
    }

    /**
     * 3. ویرایش پیام (edit_text) با نماد اختیاری
     */
    suspend fun editText(
        mobile: String,
        textId: Int,
        content: String,
        symbol: String? = null,
        senderName: String? = null,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val cleanContent = content.trim()
            val cleanSymbol = symbol?.trim()?.takeIf { it.isNotBlank() && !it.equals("all", ignoreCase = true) }

            val reqPayload = JSONObject().apply {
                put("action", "edit_text")
                put("text_id", textId)
                put("id", textId)
                put("content", cleanContent)
                put("text", cleanContent)
                if (cleanSymbol != null) {
                    put("symbol", cleanSymbol)
                }
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("text_id", textId)
                    put("id", textId)
                    put("content", cleanContent)
                    put("text", cleanContent)
                    if (cleanSymbol != null) {
                        put("symbol", cleanSymbol)
                    }
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)
            val success = json?.optBoolean("success", false) ?: false
            if (success) {
                return@withContext ChatActionResponse(success = true, message = "پیام با موفقیت ویرایش شد")
            }

            val errMsg = json?.optString("error", "") ?: ""
            return@withContext ChatActionResponse(
                success = false,
                errorMessage = if (errMsg.isNotBlank()) errMsg else "خطا در ویرایش پیام"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in editText: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(success = false, errorMessage = "خطای ویرایش پیام")
        }
    }

    /**
     * 4. حذف پیام (delete_text)
     */
    suspend fun deleteText(
        mobile: String,
        textId: Int,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val reqPayload = JSONObject().apply {
                put("action", "delete_text")
                put("text_id", textId)
                put("id", textId)
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("text_id", textId)
                    put("id", textId)
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)
            val success = json?.optBoolean("success", false) ?: false
            if (success) {
                return@withContext ChatActionResponse(success = true, message = "پیام با موفقیت حذف شد")
            } else {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = json?.optString("error", "خطا در حذف پیام") ?: "خطا در پاسخ سرور"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in deleteText: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(success = false, errorMessage = "خطای حذف پیام")
        }
    }

    /**
     * 5. دریافت پاسخ‌های یک پیام (get_replies)
     */
    suspend fun getReplies(
        mobile: String,
        textId: Int,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatRepliesResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val reqPayload = JSONObject().apply {
                put("action", "get_replies")
                put("text_id", textId)
                put("id", textId)
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("text_id", textId)
                    put("id", textId)
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload, preferGet = true)

            if (json == null) {
                return@withContext ChatRepliesResponse(success = false, errorMessage = "پاسخ نامعتبر از سرور")
            }

            val success = json.optBoolean("success", false)
            if (success) {
                val dataObj = json.optJSONObject("data")
                val itemsArray = dataObj?.optJSONArray("items")
                    ?: dataObj?.optJSONArray("replies")
                    ?: dataObj?.optJSONArray("list")
                    ?: json.optJSONArray("items")
                    ?: json.optJSONArray("replies")
                    ?: JSONArray()

                val list = mutableListOf<ChatReply>()

                for (i in 0 until itemsArray.length()) {
                    val item = itemsArray.optJSONObject(i) ?: continue
                    val userId = item.optString("user_id").ifBlank {
                        item.optString("app_user_id").ifBlank {
                            item.optString("bazaar_account_id").ifBlank {
                                item.optString("mobile", "")
                            }
                        }
                    }
                    val isOwner = item.optBoolean("is_owner", false) ||
                        (info.authId.isNotEmpty() && info.authId != "09000000000" && (userId == info.authId || userId == mobile)) ||
                        (!info.bazaarAccountId.isNullOrBlank() && userId == info.bazaarAccountId) ||
                        (!info.phoneNumber.isNullOrBlank() && userId == info.phoneNumber)

                    val replyContent = item.optString("content").ifBlank {
                        item.optString("text").ifBlank {
                            item.optString("message", "")
                        }
                    }

                    val senderName = item.optString("sender_name").ifBlank {
                        item.optString("name").ifBlank {
                            item.optString("user_name", "کاربر")
                        }
                    }

                    list.add(
                        ChatReply(
                            id = item.optInt("id", item.optInt("reply_id", 0)),
                            textId = item.optInt("text_id", textId),
                            content = replyContent,
                            senderName = senderName,
                            userId = userId,
                            isOwner = isOwner,
                            createdAt = item.optString("created_at").ifBlank { item.optString("date", "") }
                        )
                    )
                }

                return@withContext ChatRepliesResponse(success = true, items = list)
            } else {
                return@withContext ChatRepliesResponse(
                    success = false,
                    errorMessage = json.optString("error", "خطا در دریافت پاسخ‌ها")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in getReplies: ${e::class.java.simpleName}", e)
            return@withContext ChatRepliesResponse(success = false, errorMessage = "خطای ارتباط با سرور")
        }
    }

    /**
     * 6. ثبت پاسخ (create_reply)
     */
    suspend fun createReply(
        mobile: String,
        textId: Int,
        content: String,
        senderName: String? = null,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val cleanContent = content.trim()
            val cleanSender = senderName?.trim()

            val reqPayload = JSONObject().apply {
                put("action", "create_reply")
                put("text_id", textId)
                put("id", textId)
                put("content", cleanContent)
                put("text", cleanContent)
                if (!cleanSender.isNullOrBlank()) {
                    put("sender_name", cleanSender)
                    put("name", cleanSender)
                }
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("text_id", textId)
                    put("id", textId)
                    put("content", cleanContent)
                    put("text", cleanContent)
                    if (!cleanSender.isNullOrBlank()) {
                        put("sender_name", cleanSender)
                        put("name", cleanSender)
                    }
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)
            val success = json?.optBoolean("success", false) ?: false
            if (success) {
                val dataObj = json?.optJSONObject("data")
                val replyObj = dataObj?.optJSONObject("reply")
                    ?: dataObj?.optJSONObject("item")

                val rep = if (replyObj != null) {
                    ChatReply(
                        id = replyObj.optInt("id", 0),
                        textId = replyObj.optInt("text_id", textId),
                        content = replyObj.optString("content", cleanContent),
                        senderName = replyObj.optString("sender_name", cleanSender ?: info.authId),
                        userId = replyObj.optString("user_id", info.authId),
                        isOwner = true,
                        createdAt = replyObj.optString("created_at", "")
                    )
                } else null

                return@withContext ChatActionResponse(
                    success = true,
                    message = "پاسخ با موفقیت ارسال شد",
                    replyItem = rep
                )
            } else {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = json?.optString("error", "خطا در ارسال پاسخ") ?: "خطا در ارتباط"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in createReply: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(success = false, errorMessage = "خطای ارسال پاسخ")
        }
    }

    /**
     * 7. ویرایش پاسخ (edit_reply)
     */
    suspend fun editReply(
        mobile: String,
        replyId: Int,
        content: String,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val cleanContent = content.trim()

            val reqPayload = JSONObject().apply {
                put("action", "edit_reply")
                put("reply_id", replyId)
                put("id", replyId)
                put("content", cleanContent)
                put("text", cleanContent)
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("reply_id", replyId)
                    put("id", replyId)
                    put("content", cleanContent)
                    put("text", cleanContent)
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)
            val success = json?.optBoolean("success", false) ?: false
            if (success) {
                return@withContext ChatActionResponse(success = true, message = "پاسخ با موفقیت ویرایش شد")
            } else {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = json?.optString("error", "خطا در ویرایش پاسخ") ?: "خطا در ارتباط"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in editReply: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(success = false, errorMessage = "خطای ویرایش پاسخ")
        }
    }

    /**
     * 8. حذف پاسخ (delete_reply)
     */
    suspend fun deleteReply(
        mobile: String,
        replyId: Int,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val reqPayload = JSONObject().apply {
                put("action", "delete_reply")
                put("reply_id", replyId)
                put("id", replyId)
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("reply_id", replyId)
                    put("id", replyId)
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)
            val success = json?.optBoolean("success", false) ?: false
            if (success) {
                return@withContext ChatActionResponse(success = true, message = "پاسخ با موفقیت حذف شد")
            } else {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = json?.optString("error", "خطا در حذف پاسخ") ?: "خطا در ارتباط"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in deleteReply: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(success = false, errorMessage = "خطای حذف پاسخ")
        }
    }

    /**
     * 9. رأی دادن (vote)
     */
    suspend fun vote(
        mobile: String,
        textId: Int,
        type: String, // "like" or "dislike"
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val reqPayload = JSONObject().apply {
                put("action", "vote")
                put("text_id", textId)
                put("id", textId)
                put("type", type)
                put("vote", type)
                put("vote_type", type)
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("text_id", textId)
                    put("id", textId)
                    put("type", type)
                    put("vote", type)
                    put("vote_type", type)
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)
            val success = json?.optBoolean("success", false) ?: false
            if (success) {
                val dataObj = json?.optJSONObject("data")
                val likes = dataObj?.optInt("likes", dataObj.optInt("like_count", 0))
                val dislikes = dataObj?.optInt("dislikes", dataObj.optInt("dislike_count", 0))
                val myVote = dataObj?.optString("my_vote")?.takeIf { it != "null" && it.isNotBlank() }
                    ?: dataObj?.optString("user_vote")?.takeIf { it != "null" && it.isNotBlank() }

                return@withContext ChatActionResponse(
                    success = true,
                    newLikes = likes,
                    newDislikes = dislikes,
                    newMyVote = myVote
                )
            } else {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = json?.optString("error", "خطا در ثبت رأی") ?: "خطا در ارتباط"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in vote: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(success = false, errorMessage = "خطای ثبت رأی")
        }
    }

    /**
     * 10. گزارش تخلف (report)
     */
    suspend fun report(
        mobile: String,
        textId: Int,
        reason: String,
        bazaarAccountId: String? = null,
        phoneNumber: String? = null
    ): ChatActionResponse = withContext(Dispatchers.IO) {
        try {
            val info = resolveAuthInfo(mobile, bazaarAccountId, phoneNumber)
            val cleanReason = reason.trim()

            val reqPayload = JSONObject().apply {
                put("action", "report")
                put("text_id", textId)
                put("id", textId)
                put("reason", cleanReason)
                injectIdentity(this, info)
                put("data", JSONObject().apply {
                    put("text_id", textId)
                    put("id", textId)
                    put("reason", cleanReason)
                    injectIdentity(this, info)
                })
            }

            val json = executeApiRequest(reqPayload)
            val success = json?.optBoolean("success", false) ?: false
            if (success) {
                return@withContext ChatActionResponse(success = true, message = "گزارش شما با موفقیت ثبت و بررسی خواهد شد.")
            } else {
                return@withContext ChatActionResponse(
                    success = false,
                    errorMessage = json?.optString("error", "خطا در ثبت گزارش") ?: "خطا در ارتباط"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in report: ${e::class.java.simpleName}", e)
            return@withContext ChatActionResponse(success = false, errorMessage = "خطای ارسال گزارش")
        }
    }
}
