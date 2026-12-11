package com.example.data.api

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.db.CalculationEntity
import com.example.data.util.MoneyMath
import com.example.ui.components.PersianFormatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class ZarAfzarUser(
    val mobile: String,
    val bazaarAccountId: String = "",
    val name: String = "",
    val email: String = ""
)

data class ZarAfzarRemoteAsset(
    val id: Long,
    val assetType: String,
    val symbol: String,
    val amount: Double,
    val purity: Double?,
    val buyPrice: Double,
    val makingFee: Double,
    val sellerProfit: Double,
    val buyDate: String,
    val createdAt: String
)

data class ZarAfzarBackupResult(
    val isSuccess: Boolean,
    val backedUpCount: Int = 0,
    val errorMessage: String? = null
)

data class ZarAfzarRestoreResult(
    val isSuccess: Boolean,
    val assets: List<ZarAfzarRemoteAsset> = emptyList(),
    val errorMessage: String? = null
)

/**
 * کلاینت ارتباط امن با سرور زرافزار برای پشتیبان‌گیری و بازیابی ابری دارایی‌ها
 * الگوریتم رمزنگاری: AES-256-CBC
 */
object ZarAfzarAssetsApiClient {

    private const val TAG = "ZarAfzarAssetsApi"
    private const val API_URL = "https://ntrading.ir/gold/ap/assets_api.php"

    // Obfuscated key and IV material using XOR masking to prevent plain text extraction
    private val MASK = byteArrayOf(0x6D, 0xA5.toByte(), 0x3F, 0x92.toByte(), 0x1B, 0xE4.toByte(), 0x88.toByte(), 0x4C)
    private val M_KEY = byteArrayOf(
        0x46, 0xDB.toByte(), 0x2A, 0x84.toByte(), 0x33, 0x4A, 0x5A, 0xEA.toByte(),
        0xC6.toByte(), 0x52, 0x2A, 0x1A, 0x12, 0x2B, 0xC7.toByte(), 0x70,
        0xE7.toByte(), 0xBE.toByte(), 0x13, 0xAF.toByte(), 0x55, 0xBB.toByte(), 0xE8.toByte(), 0x3D,
        0xEF.toByte(), 0x36, 0x9B.toByte(), 0x27, 0xDD.toByte(), 0x33, 0x60, 0xB5.toByte()
    )
    private val M_IV = byteArrayOf(
        0x57, 0x72, 0x44, 0x26, 0x16, 0x9E.toByte(), 0xBE.toByte(), 0x2C,
        0xC5.toByte(), 0x3B, 0xF5.toByte(), 0x61, 0x3F, 0x82.toByte(), 0x67, 0xDB.toByte()
    )

    private fun unmask(masked: ByteArray, mask: ByteArray): ByteArray {
        val res = ByteArray(masked.size)
        for (i in masked.indices) {
            res[i] = (masked[i].toInt() xor mask[i % mask.size].toInt()).toByte()
        }
        return res
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val secretKeySpec by lazy {
        SecretKeySpec(unmask(M_KEY, MASK), "AES")
    }

    private val ivParameterSpec by lazy {
        IvParameterSpec(unmask(M_IV, MASK))
    }

    /**
     * رمزنگاری داده‌های JSON با الگوریتم AES-256-CBC و تبدیل به Base64
     */
    fun encryptPayload(jsonString: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKeySpec, ivParameterSpec)
        val encryptedBytes = cipher.doFinal(jsonString.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
    }

    /**
     * رمزگشایی رشته Base64 دریافتی از سرور با الگوریتم AES-256-CBC
     */
    fun decryptPayload(base64Ciphertext: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, secretKeySpec, ivParameterSpec)
        val decodedBytes = Base64.decode(base64Ciphertext.trim(), Base64.DEFAULT)
        val decryptedBytes = cipher.doFinal(decodedBytes)
        return String(decryptedBytes, Charsets.UTF_8)
    }

    /**
     * نتیجه اجرای فراخوانی API همراه با متن پیام خطا
     */
    data class ApiCallResult(
        val success: Boolean,
        val data: JSONObject? = null,
        val errorMessage: String? = null
    )

    /**
     * ارسال امن درخواست به سرور زرافزار
     */
    private suspend fun executeApiCall(
        action: String,
        user: ZarAfzarUser,
        dataObj: JSONObject = JSONObject()
    ): ApiCallResult = withContext(Dispatchers.IO) {
        try {
            val userJson = JSONObject().apply {
                if (user.bazaarAccountId.isNotBlank()) put("bazaar_account_id", user.bazaarAccountId.trim())
                if (user.mobile.isNotBlank()) put("mobile", user.mobile.trim())
                if (user.name.isNotBlank()) put("name", user.name.trim())
                if (user.email.isNotBlank()) put("email", user.email.trim())
            }

            val requestPayload = JSONObject().apply {
                put("action", action)
                put("user", userJson)
                put("data", dataObj)
            }

            val encryptedBody = encryptPayload(requestPayload.toString())
            val mediaType = "text/plain; charset=utf-8".toMediaType()
            val requestBody = encryptedBody.toRequestBody(mediaType)

            val request = Request.Builder()
                .url(API_URL)
                .post(requestBody)
                .addHeader("User-Agent", "ZarAfzar-Android/2.0")
                .build()

            val response = httpClient.newCall(request).execute()
            val responseBodyString = response.body?.string()?.trim()

            if (responseBodyString.isNullOrBlank()) {
                Log.e(TAG, "API empty response, HTTP code: ${response.code}")
                val friendlyError = when (response.code) {
                    500, 502, 503 -> "سرور زرافزار در حال حاضر پاسخگو نیست (کد ${response.code})."
                    401, 403 -> "دسترسی احراز هویت تایید نشد. لطفاً شماره موبایل خود را بررسی فرمایید."
                    404 -> "سرویس پشتیبان‌گیری سرور در دسترس نیست."
                    else -> "خطای ارتباط با سرور زرافزار (کد ${response.code})."
                }
                return@withContext ApiCallResult(false, null, friendlyError)
            }

            // ابتدا تلاش برای رمزگشایی پاسخ سرور (چون سرور زرافزار حتی در کدهای خطا هم پاسخ را با AES رمزنگاری می‌کند)
            val decryptedJsonString = try {
                decryptPayload(responseBodyString)
            } catch (e: Exception) {
                null
            }

            if (decryptedJsonString != null) {
                try {
                    val responseJson = JSONObject(decryptedJsonString)
                    val success = responseJson.optBoolean("success", false)
                    val data = responseJson.optJSONObject("data")
                    val errorMsg = responseJson.optString("error", "").ifBlank {
                        responseJson.optString("message", "")
                    }

                    if (success) {
                        return@withContext ApiCallResult(
                            success = true,
                            data = data,
                            errorMessage = null
                        )
                    } else {
                        val finalError = when {
                            errorMsg.contains("Server error", ignoreCase = true) ->
                                "خطای داخلی سرور در بازیابی دارایی‌ها (نیاز به اصلاح تابع getAssets در سرور). لطفاً فایل پشتیبان را بررسی یا تنظیمات سرور را اصلاح فرمایید."
                            errorMsg.contains("User identifier missing", ignoreCase = true) ->
                                "شناسه کاربری (شماره موبایل یا شناسه بازار) ارسال نشده است."
                            errorMsg.isNotBlank() -> errorMsg
                            else -> "سرور درخواست را پردازش نکرد (کد خطا: ${response.code})."
                        }
                        return@withContext ApiCallResult(
                            success = false,
                            data = data,
                            errorMessage = finalError
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to parse decrypted JSON: $decryptedJsonString", e)
                }
            }

            // در صورتی که پاسخ رمزگشایی نشد
            if (!response.isSuccessful) {
                Log.e(TAG, "API HTTP error: code ${response.code}, raw body: $responseBodyString")
                val friendlyError = when {
                    responseBodyString.contains("AES_CONFIG_ERROR") -> "خطای پیکربندی کلید رمزنگاری در سرور (aes_config.php)."
                    responseBodyString.contains("AES_KEY_ERROR") -> "طول یا فرمت کلید AES در سرور نامعتبر است."
                    responseBodyString.contains("AES_IV_ERROR") -> "طول یا فرمت IV در سرور نامعتبر است."
                    response.code in listOf(500, 502, 503) -> "سرور زرافزار در حال به‌روزرسانی یا مواجه با خطای داخلی است (کد ${response.code})."
                    response.code in listOf(401, 403) -> "احراز هویت انجام نشد. لطفاً شماره موبایل را کنترل فرمایید."
                    else -> "خطای ارتباط با سرور زرافزار (کد ${response.code}): $responseBodyString"
                }
                return@withContext ApiCallResult(false, null, friendlyError)
            }

            return@withContext ApiCallResult(
                false,
                null,
                "پاسخ دریافتی از سرور معتبر نیست. لطفاً دقایقی دیگر تلاش کنید یا از پشتیبان فایلی استفاده نمایید."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "API call exception for action $action: ${e::class.java.simpleName}")
            ApiCallResult(
                success = false,
                data = null,
                errorMessage = "خطا در برقراری ارتباط با شبکه: ${e.localizedMessage ?: "عدم اتصال به اینترنت"}"
            )
        }
    }

    /**
     * دریافت لیست تمام دارایی‌های ذخیره شده در سرور برای این کاربر
     */
    suspend fun getAssets(user: ZarAfzarUser): Result<List<ZarAfzarRemoteAsset>> = withContext(Dispatchers.IO) {
        if (user.mobile.isBlank() && user.bazaarAccountId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("شماره موبایل یا شناسه حساب کاربری مشخص نشده است."))
        }

        val result = executeApiCall("get_assets", user, JSONObject())
        if (!result.success || result.data == null) {
            return@withContext Result.failure(
                Exception(result.errorMessage ?: "خطا در دریافت لیست دارایی‌ها از سرور زرافزار.")
            )
        }

        val data = result.data

        val assetsArray = data.optJSONArray("assets") ?: JSONArray()
        val list = mutableListOf<ZarAfzarRemoteAsset>()

        for (i in 0 until assetsArray.length()) {
            val item = assetsArray.optJSONObject(i) ?: continue
            val id = item.optLong("id")
            val assetType = item.optString("asset_type")
            val symbol = item.optString("symbol")
            val amount = item.optDouble("amount", 0.0)
            val purity = if (item.has("purity") && !item.isNull("purity")) item.optDouble("purity") else null
            val buyPrice = item.optDouble("buy_price", 0.0)
            val makingFee = item.optDouble("making_fee", 0.0)
            val sellerProfit = item.optDouble("seller_profit", 0.0)
            val buyDate = item.optString("buy_date")
            val createdAt = item.optString("created_at")

            list.add(
                ZarAfzarRemoteAsset(
                    id = id,
                    assetType = assetType,
                    symbol = symbol,
                    amount = amount,
                    purity = purity,
                    buyPrice = buyPrice,
                    makingFee = makingFee,
                    sellerProfit = sellerProfit,
                    buyDate = buyDate,
                    createdAt = createdAt
                )
            )
        }

        Result.success(list)
    }

    /**
     * افزودن یک قلم دارایی به سرور
     */
    suspend fun addAsset(user: ZarAfzarUser, entity: CalculationEntity): Result<Long> = withContext(Dispatchers.IO) {
        val assetType = entity.goldTypeKey.ifBlank {
            when {
                entity.goldType.contains("سکه") -> "COIN"
                entity.goldType.contains("دلار") || entity.goldType.contains("یورو") || entity.goldType.contains("تتر") -> "CURRENCY"
                entity.goldType.contains("نقره") -> "SILVER"
                else -> "GOLD_18K"
            }
        }

        val amountVal = if (entity.weight > 0) entity.weight else 1.0
        val purityVal = if (entity.carat in 1..999) entity.carat.toDouble() else null
        val buyPriceVal: Long = if (entity.goldPricePerGram >= 0L) {
            entity.goldPricePerGram
        } else {
            MoneyMath.averagePricePerGram(entity.finalSellPrice, amountVal)
        }
        val makingFeeVal: Long = entity.wageAmount.coerceAtLeast(0L)
        val sellerProfitVal: Long = entity.profitAmount.coerceAtLeast(0L)
        
        val buyDateStr = PersianFormatters.formatPersianDate(entity.timestamp).take(20)

        val assetData = JSONObject().apply {
            put("asset_type", assetType)
            put("symbol", entity.goldType.take(50))
            put("amount", amountVal)
            if (purityVal != null) put("purity", purityVal)
            put("buy_price", buyPriceVal)
            put("making_fee", makingFeeVal)
            put("seller_profit", sellerProfitVal)
            put("buy_date", buyDateStr)
        }

        val result = executeApiCall("add_asset", user, assetData)
        if (result.success && result.data != null) {
            val assetId = result.data.optLong("asset_id", 0L)
            Result.success(assetId)
        } else {
            Result.failure(Exception(result.errorMessage ?: "خطا در ثبت دارایی در سرور."))
        }
    }

    /**
     * حذف یک قلم دارایی از سرور بر اساس ID
     */
    suspend fun deleteAsset(user: ZarAfzarUser, assetId: Long): Result<Boolean> = withContext(Dispatchers.IO) {
        val assetData = JSONObject().apply {
            put("id", assetId)
        }
        val result = executeApiCall("delete_asset", user, assetData)
        if (result.success) {
            Result.success(true)
        } else {
            Result.failure(Exception(result.errorMessage ?: "خطا در حذف دارایی از سرور."))
        }
    }

    /**
     * پشتیبان‌گیری کامل از لیست محلی به سرور زرافزار:
     * ابتدا دارایی‌های قبلی در سرور را همگام و پاک‌سازی کرده و اقلام فعلی را ثبت می‌کند.
     */
    suspend fun backupAllAssets(
        user: ZarAfzarUser,
        localAssets: List<CalculationEntity>
    ): ZarAfzarBackupResult = withContext(Dispatchers.IO) {
        if (user.mobile.isBlank() && user.bazaarAccountId.isBlank()) {
            return@withContext ZarAfzarBackupResult(
                isSuccess = false,
                errorMessage = "لطفاً ابتدا شماره موبایل یا حساب  را وارد نمایید."
            )
        }

        if (localAssets.isEmpty()) {
            return@withContext ZarAfzarBackupResult(
                isSuccess = false,
                errorMessage = "کیف پول شما خالی است و موردی برای پشتیبان‌گیری وجود ندارد."
            )
        }

        try {
            // ۱. دریافت دارایی‌های موجود در سرور برای پاک‌سازی نسخه قبلی و ثبت نسخه جدید
            val existingResult = getAssets(user)
            if (existingResult.isSuccess) {
                val existingAssets = existingResult.getOrNull() ?: emptyList()
                for (oldAsset in existingAssets) {
                    deleteAsset(user, oldAsset.id)
                }
            }

            // ۲. ثبت اقلام محلی جدید در سرور
            var successCount = 0
            var lastError: String? = null
            for (item in localAssets) {
                val addRes = addAsset(user, item)
                if (addRes.isSuccess) {
                    successCount++
                } else {
                    lastError = addRes.exceptionOrNull()?.message
                }
            }

            if (successCount > 0) {
                ZarAfzarBackupResult(
                    isSuccess = true,
                    backedUpCount = successCount
                )
            } else {
                ZarAfzarBackupResult(
                    isSuccess = false,
                    errorMessage = lastError ?: "سرور زرافزار در حال حاضر در دسترس نیست. لطفاً از «پشتیبان‌گیری فایلی» استفاده کنید."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error in backupAllAssets: ${e::class.java.simpleName}")
            ZarAfzarBackupResult(
                isSuccess = false,
                errorMessage = e.message ?: "خطای ناشناخته در اتصال به سرور."
            )
        }
    }

    /**
     * تبدیل دارایی‌های دریافتی از سرور به نهادهای محلی CalculationEntity
     */
    fun convertRemoteToEntity(remote: ZarAfzarRemoteAsset): CalculationEntity {
        if (!remote.amount.isFinite() || remote.amount < 0.0) {
            throw IllegalArgumentException("مقدار یا وزن دارایی ابری نامعتبر است")
        }
        if (remote.purity != null && (!remote.purity.isFinite() || remote.purity < 0.0)) {
            throw IllegalArgumentException("عیار دارایی ابری نامعتبر است")
        }
        val caratVal = (remote.purity ?: 750.0).toInt().coerceIn(0, 1000)
        val safeAmount = if (remote.amount > 0.0) remote.amount else 1.0
        val buyPriceToman = MoneyMath.validateFiniteNonNegativeToman(remote.buyPrice, "قیمت خرید دارایی ابری")
        val makingFeeToman = MoneyMath.validateFiniteNonNegativeToman(remote.makingFee, "اجرت دارایی ابری")
        val sellerProfitToman = MoneyMath.validateFiniteNonNegativeToman(remote.sellerProfit, "سود دارایی ابری")
        val rawGoldToman = MoneyMath.multiplyQtyByUnitPrice(safeAmount, buyPriceToman)
        val calculatedPrice = if (buyPriceToman > 0L) {
            rawGoldToman + makingFeeToman + sellerProfitToman
        } else {
            makingFeeToman + sellerProfitToman
        }
        val fallbackPrice = MoneyMath.multiplyQtyByUnitPrice(safeAmount, 23_000_000L)
        val finalPriceToman = if (calculatedPrice > 0L) calculatedPrice else fallbackPrice

        return CalculationEntity(
            goldType = remote.symbol.ifBlank {
                when (remote.assetType) {
                    "COIN" -> "سکه تمام بهار آزادی"
                    "CURRENCY" -> "دلار آمریکا"
                    "SILVER" -> "نقره ۹۹۹"
                    "GOLD_24K" -> "شمش طلای ۲۴ عیار"
                    else -> "طلا ۱۸ عیار"
                }
            },
            goldPricePerGram = buyPriceToman,
            weight = safeAmount,
            carat = if (caratVal > 0) caratVal else 750,
            wagePercent = 0.0,
            profitPercent = 0.0,
            taxPercent = 0.0,
            finalSellPrice = finalPriceToman,
            finalBuyPrice = finalPriceToman,
            profitAmount = sellerProfitToman,
            wageAmount = makingFeeToman,
            rawGoldValue = rawGoldToman,
            taxAmount = 0L,
            timestamp = System.currentTimeMillis(),
            note = "بازیابی شده از سرور زرافزار (${remote.buyDate.ifBlank { remote.createdAt }})",
            wageFixed = makingFeeToman,
            goldTypeKey = remote.assetType,
            coinTypeKey = if (remote.symbol.contains("سکه") || remote.assetType == "COIN") remote.symbol else ""
        )
    }
}
