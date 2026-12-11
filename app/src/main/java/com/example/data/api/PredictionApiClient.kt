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
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class PredictionType(val key: String, val title: String) {
    BULLISH("bullish", "صعودی"),
    NEUTRAL("neutral", "خنثی"),
    BEARISH("bearish", "نزولی");

    companion object {
        fun fromKey(key: String?): PredictionType {
            return when (key?.lowercase()?.trim()) {
                "bullish", "صعودی", "صعود", "up" -> BULLISH
                "bearish", "نزولی", "نزول", "down" -> BEARISH
                else -> NEUTRAL
            }
        }
    }
}

data class PredictionSubmitRequest(
    val email: String? = null,
    val mobile: String? = null,
    val bazaarAccountId: String,
    val symbol: String,
    val prediction: PredictionType,
    val percentage: Double
)

data class UserVoteInfo(
    val prediction: PredictionType,
    val percentage: Double,
    val title: String,
    val email: String? = null,
    val mobile: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

data class PredictionSubmitResponse(
    val success: Boolean,
    val action: String? = null, // "created", "updated", "unchanged"
    val weekTitle: String? = null,
    val symbolTitle: String? = null,
    val userVote: UserVoteInfo? = null,
    val message: String? = null,
    val errorMessage: String? = null
)

data class PredictionActualResult(
    val actual: PredictionType? = null,
    val startPrice: Double? = null,
    val endPrice: Double? = null,
    val changePercent: Double? = null,
    val isSettled: Boolean = false
)

data class PredictionWeekInfo(
    val id: Int = 0,
    val year: Int = 0,
    val weekNumber: Int = 0,
    val title: String = "",
    val startAt: String? = null,
    val endAt: String? = null,
    val status: String = "open", // "open", "closed"
    val period: String = "current", // "current", "final"
    val displayTitle: String = "نتیجه نظرسنجی هفته جاری"
) {
    val isClosed: Boolean get() = status.equals("closed", ignoreCase = true) || period.equals("final", ignoreCase = true)
}

data class PredictionStatistics(
    val totalPredictions: Int = 0,
    val correct: Int = 0,
    val wrong: Int = 0,
    val pending: Int = 0,
    val accuracy: Double = 0.0,
    val accuracyText: String = "0%"
)

data class PredictionHistoryWeek(
    val number: Int = 0,
    val year: Int = 0,
    val title: String = "",
    val startPrice: Double? = null
)

data class PredictionHistoryUserPrediction(
    val value: PredictionType = PredictionType.NEUTRAL,
    val title: String = "",
    val percentage: Double = 0.0
)

data class PredictionHistoryResult(
    val actual: PredictionType? = null,
    val actualTitle: String? = null,
    val startPrice: Double? = null,
    val endPrice: Double? = null,
    val changePercent: Double? = null,
    val status: String = "pending", // "correct", "wrong", "pending"
    val statusTitle: String = "⏳ در انتظار تسویه",
    val isSettled: Boolean = false
) {
    val isCorrect: Boolean get() = status.equals("correct", ignoreCase = true)
    val isWrong: Boolean get() = status.equals("wrong", ignoreCase = true)
    val isPending: Boolean get() = !isSettled || status.equals("pending", ignoreCase = true)
}

data class PredictionHistorySymbolInfo(
    val id: String = "",
    val title: String = ""
)

data class PredictionHistoryItem(
    val week: PredictionHistoryWeek? = null,
    val symbol: PredictionHistorySymbolInfo? = null,
    val prediction: PredictionHistoryUserPrediction? = null,
    val result: PredictionHistoryResult? = null,
    val createdAt: String? = null
)

data class PredictionHistoryData(
    val success: Boolean,
    val userMobile: String = "",
    val symbol: String = "",
    val statistics: PredictionStatistics? = null,
    val history: List<PredictionHistoryItem> = emptyList(),
    val errorMessage: String? = null
)

data class PredictionResultData(
    val success: Boolean,
    val week: PredictionWeekInfo? = null,
    val weekTitle: String = "نظرسنجی هفتگی",
    val weekNumber: Int = 0,
    val symbolId: String = "bitcoin",
    val symbolTitle: String = "بیت کوین",
    val participants: Int = 0,
    val bullishVotes: Int = 0,
    val neutralVotes: Int = 0,
    val bearishVotes: Int = 0,
    val bullishPercent: Double = 0.0,
    val neutralPercent: Double = 0.0,
    val bearishPercent: Double = 0.0,
    val averageBullish: Double = 0.0,
    val averageBearish: Double = 0.0,
    val currentUserVote: UserVoteInfo? = null,
    val actualResult: PredictionActualResult? = null,
    val errorMessage: String? = null
) {
    val isFridayOrClosed: Boolean get() = week?.isClosed == true
}

/**
 * مدیریت رمزنگاری AES-256-CBC برای ارتباط امن با API پیش‌بینی‌ها
 */
object PredictionCryptoHelper {
    private const val TAG = "PredictionCrypto"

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

    /**
     * رمزنگاری رشته ورودی با الگوریتم AES-256-CBC و تبدیل به Base64
     */
    fun encrypt(plainText: String): String {
        return try {
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val ivSpec = IvParameterSpec(ivBytes)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivSpec)
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(TAG, "AES Encryption failed: ${e.message}", e)
            ""
        }
    }

    /**
     * رمزگشایی رشته Base64 دریافت شده از سرور با الگوریتم AES-256-CBC
     */
    fun decrypt(cipherTextBase64: String): String {
        return try {
            val cleanBase64 = cipherTextBase64.trim().replace("\n", "").replace("\r", "")
            val cipherBytes = Base64.decode(cleanBase64, Base64.DEFAULT)
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val ivSpec = IvParameterSpec(ivBytes)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec)
            val decryptedBytes = cipher.doFinal(cipherBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "AES Decryption failed: ${e.message}", e)
            ""
        }
    }
}

object PredictionApiClient {

    private const val TAG = "PredictionApiClient"
    private const val SUBMIT_URL = "https://ntrading.ir/gold/ap/prediction_submit.php"
    private const val RESULT_URL = "https://ntrading.ir/gold/ap/prediction_result.php"
    private const val HISTORY_URL = "https://ntrading.ir/gold/ap/prediction_history.php"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * بررسی و رمزگشایی بدنه پاسخ سرور در صورت رمزنگاری بودن (encrypted payload)
     */
    private fun parseApiResponse(bodyStr: String): JSONObject {
        if (bodyStr.isBlank()) return JSONObject()
        return try {
            val outerJson = JSONObject(bodyStr)
            val isEncrypted = outerJson.optBoolean("encrypted", false)
            val hasPayload = outerJson.has("payload")
            val hasData = outerJson.has("data")
            
            if ((isEncrypted || hasPayload) && !hasData) {
                val payloadBase64 = outerJson.optString("payload", "")
                if (payloadBase64.isNotBlank()) {
                    val decryptedStr = PredictionCryptoHelper.decrypt(payloadBase64)
                    Log.d(TAG, "Decrypted API JSON response: $decryptedStr")
                    if (decryptedStr.isNotBlank()) {
                        return JSONObject(decryptedStr)
                    }
                }
            }
            outerJson
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing API response: ${e.message}", e)
            try {
                JSONObject(bodyStr)
            } catch (_: Exception) {
                JSONObject()
            }
        }
    }

    fun normalizeBazaarAccountId(rawId: String?): String {
        val trimmed = rawId?.trim() ?: ""
        if (trimmed.isBlank()) return "bazaar_guest"
        // حذف کاراکترهای غیرمجاز احتمالی طبق Regex سرور: /^[A-Za-z0-9_\-\.]{1,255}$/
        val sanitized = trimmed.replace(Regex("[^A-Za-z0-9_\\-\\.]"), "_")
        return sanitized.ifBlank { "bazaar_guest" }.take(255)
    }

    fun normalizeMobile(mobile: String?): String {
        if (mobile.isNullOrBlank()) return "09000000000"
        val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        var norm = mobile.trim()
        for (i in 0..9) {
            norm = norm.replace(persianDigits[i], ('0' + i)).replace(arabicDigits[i], ('0' + i))
        }
        norm = norm.replace(Regex("[^0-9]"), "").trim()
        return if (norm.length == 11 && norm.startsWith("09")) norm else if (norm.length == 10 && norm.startsWith("9")) "0$norm" else "09000000000"
    }

    /**
     * ثبت یا ویرایش پیش‌بینی کاربر در سرور
     * متد: POST
     * بدنه JSON رمزنگاری شده با AES-256-CBC:
     * {
     *     "payload": "BASE64_ENCRYPTED_DATA"
     * }
     * داده خام درون payload:
     * {
     *     "bazaar_account_id": "bazaar_user_hash_string",
     *     "mobile": "09000000000",
     *     "symbol": "bitcoin",
     *     "prediction": "bullish",
     *     "percentage": 75
     * }
     */
    suspend fun submitPrediction(request: PredictionSubmitRequest): PredictionSubmitResponse = withContext(Dispatchers.IO) {
        try {
            val cleanPercent = if (request.prediction == PredictionType.NEUTRAL) {
                0.0
            } else {
                request.percentage
            }
            val finalBazaarAccountId = normalizeBazaarAccountId(request.bazaarAccountId)
            val finalMobile = normalizeMobile(request.mobile)

            // 1. ایجاد داده خام JSON
            val rawJson = JSONObject().apply {
                put("bazaar_account_id", finalBazaarAccountId)
                put("mobile", finalMobile)
                put("symbol", request.symbol.trim().lowercase())
                put("prediction", request.prediction.key)
                put("percentage", cleanPercent)
            }

            // 2. رمزنگاری با AES-256-CBC
            val encryptedPayload = PredictionCryptoHelper.encrypt(rawJson.toString())
            Log.d(TAG, "Submit raw: $rawJson, Encrypted payload: $encryptedPayload")

            // 3. بدنه نهایی درخواست با فیلد payload
            val outerJson = JSONObject().apply {
                if (encryptedPayload.isNotEmpty()) {
                    put("payload", encryptedPayload)
                } else {
                    // Fallback اگر خطای غیرمنتظره در رمزنگاری رخ داد
                    put("bazaar_account_id", finalBazaarAccountId)
                    put("mobile", finalMobile)
                    put("symbol", request.symbol.trim().lowercase())
                    put("prediction", request.prediction.key)
                    put("percentage", cleanPercent)
                }
            }

            val requestBody = outerJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpRequest = Request.Builder()
                .url(SUBMIT_URL)
                .post(requestBody)
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json, text/plain, */*")
                .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile)")
                .build()

            client.newCall(httpRequest).execute().use { response ->
                val bodyStr = response.body?.string()?.trim() ?: ""
                Log.d(TAG, "Submit response code: ${response.code}, body: $bodyStr")

                if (bodyStr.isEmpty()) {
                    return@withContext PredictionSubmitResponse(
                        success = false,
                        errorMessage = "پاسخی از سرور دریافت نشد."
                    )
                }

                val json = parseApiResponse(bodyStr)
                val isSuccess = json.optBoolean("success", response.isSuccessful)

                if (isSuccess) {
                    val dataObj = json.optJSONObject("data")
                    val action = dataObj?.optString("action", "created") ?: "created"
                    val weekObj = dataObj?.optJSONObject("week")
                    val weekTitle = weekObj?.optString("title", "نظرسنجی هفتگی")
                    val symObj = dataObj?.optJSONObject("symbol")
                    val symbolTitle = symObj?.optString("title", request.symbol)

                    val predObj = dataObj?.optJSONObject("prediction")
                    val userVote = if (predObj != null) {
                        UserVoteInfo(
                            prediction = PredictionType.fromKey(predObj.optString("value", request.prediction.key)),
                            percentage = predObj.optDouble("percentage", cleanPercent),
                            title = predObj.optString("title", request.prediction.title),
                            email = request.email,
                            mobile = request.mobile
                        )
                    } else {
                        UserVoteInfo(
                            prediction = request.prediction,
                            percentage = cleanPercent,
                            title = request.prediction.title,
                            email = request.email,
                            mobile = request.mobile
                        )
                    }

                    val feedbackMessage = when (action) {
                        "updated" -> "رای شما با موفقیت ویرایش و بروزرسانی شد."
                        "unchanged" -> "رای شما قبلاً با همین مشخصات ثبت شده است."
                        else -> "رای شما با موفقیت در سامانه ثبت گردید."
                    }

                    return@withContext PredictionSubmitResponse(
                        success = true,
                        action = action,
                        weekTitle = weekTitle,
                        symbolTitle = symbolTitle,
                        userVote = userVote,
                        message = feedbackMessage
                    )
                } else {
                    val errorMsg = json.optString("error", "خطا در ثبت رای")
                    return@withContext PredictionSubmitResponse(
                        success = false,
                        errorMessage = errorMsg
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error submitting prediction: ${e::class.java.simpleName}")
            val rawError = e.localizedMessage ?: e.message ?: "خطا در برقراری ارتباط با سرور پیش‌بینی"
            val sanitizedError = rawError.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
            return@withContext PredictionSubmitResponse(
                success = false,
                errorMessage = sanitizedError
            )
        }
    }

    /**
     * استعلام آمار و گزارش پیش‌بینی نماد از سرور
     * متد: GET
     * داده درخواست به صورت رمزنگاری شده با AES-256-CBC:
     * prediction_result.php?data=BASE64_ENCRYPTED_DATA
     */
    suspend fun fetchPredictionResult(
        symbol: String,
        bazaarAccountId: String? = null,
        mobile: String? = null,
        email: String? = null
    ): PredictionResultData = withContext(Dispatchers.IO) {
        try {
            val finalMobile = normalizeMobile(mobile)
            val finalBazaarAccountId = normalizeBazaarAccountId(bazaarAccountId)

            // ساخت بدنه JSON برای رمزنگاری
            val payloadJson = JSONObject().apply {
                put("symbol", symbol.trim().lowercase())
                put("bazaar_account_id", finalBazaarAccountId)
                put("mobile", finalMobile)
            }

            // رمزنگاری با AES-256-CBC و Base64
            val encryptedBase64 = PredictionCryptoHelper.encrypt(payloadJson.toString())
            Log.d(TAG, "Plain payload: $payloadJson, Encrypted: $encryptedBase64")

            val urlWithEncryptedData = if (encryptedBase64.isNotEmpty()) {
                "$RESULT_URL?data=${URLEncoder.encode(encryptedBase64, "UTF-8")}"
            } else {
                // Fallback در صورت خطای رمزنگاری
                val fallbackBuilder = StringBuilder("$RESULT_URL?symbol=${URLEncoder.encode(symbol.trim(), "UTF-8")}")
                if (finalBazaarAccountId != null) {
                    fallbackBuilder.append("&bazaar_account_id=").append(URLEncoder.encode(finalBazaarAccountId, "UTF-8"))
                }
                fallbackBuilder.append("&mobile=").append(URLEncoder.encode(finalMobile, "UTF-8"))
                fallbackBuilder.toString()
            }

            val httpRequest = Request.Builder()
                .url(urlWithEncryptedData)
                .addHeader("Accept", "application/json, text/plain, */*")
                .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile)")
                .build()

            client.newCall(httpRequest).execute().use { response ->
                val bodyStr = response.body?.string()?.trim() ?: ""
                Log.d(TAG, "Result response code: ${response.code}, body: $bodyStr")

                if (bodyStr.isEmpty()) {
                    return@withContext PredictionResultData(
                        success = false,
                        symbolId = symbol,
                        errorMessage = "داده‌ای از سرور دریافت نشد."
                    )
                }

                val json = parseApiResponse(bodyStr)
                val isSuccess = json.optBoolean("success", response.isSuccessful)

                if (isSuccess) {
                    val dataObj = json.optJSONObject("data") ?: JSONObject()
                    val weekObj = dataObj.optJSONObject("week")
                    val weekInfo = if (weekObj != null) {
                        PredictionWeekInfo(
                            id = weekObj.optInt("id", 0),
                            year = weekObj.optInt("year", 0),
                            weekNumber = weekObj.optInt("week_number", 0),
                            title = weekObj.optString("title", ""),
                            startAt = weekObj.optString("start_at", null),
                            endAt = weekObj.optString("end_at", null),
                            status = weekObj.optString("status", "open"),
                            period = weekObj.optString("period", "current"),
                            displayTitle = weekObj.optString("display_title", "نتیجه نظرسنجی هفته جاری")
                        )
                    } else null

                    val weekTitle = weekInfo?.displayTitle?.ifBlank { weekInfo.title }
                        ?: weekObj?.optString("display_title", "")
                            ?.ifBlank { weekObj.optString("title", "نظرسنجی هفتگی") }
                        ?: "نظرسنجی هفتگی"
                    val weekNumber = weekInfo?.weekNumber?.takeIf { it > 0 }
                        ?: (weekObj?.optInt("week_number", 0)?.takeIf { it > 0 } ?: (weekObj?.optInt("id", 0) ?: 0))

                    val symObj = dataObj.optJSONObject("symbol")
                    val symId = symObj?.optString("id", symbol) ?: symbol
                    val symTitle = symObj?.optString("title", symbol) ?: symbol

                    val participants = dataObj.optInt("participants", 0)

                    val votesObj = dataObj.optJSONObject("votes")
                    val bullishVotes = votesObj?.optInt("bullish", 0) ?: 0
                    val neutralVotes = votesObj?.optInt("neutral", 0) ?: 0
                    val bearishVotes = votesObj?.optInt("bearish", 0) ?: 0

                    val percentagesObj = dataObj.optJSONObject("percentages")
                    val bullishPercent = percentagesObj?.optDouble("bullish", 0.0) ?: 0.0
                    val neutralPercent = percentagesObj?.optDouble("neutral", 0.0) ?: 0.0
                    val bearishPercent = percentagesObj?.optDouble("bearish", 0.0) ?: 0.0

                    val avgObj = dataObj.optJSONObject("average_prediction")
                    val avgBullish = avgObj?.optDouble("bullish", 0.0) ?: 0.0
                    val avgBearish = avgObj?.optDouble("bearish", 0.0) ?: 0.0

                    // بررسی پیش‌بینی ثبت شده کاربر در پاسخ سرور (my_prediction یا user_prediction یا prediction)
                    var currentUserVote: UserVoteInfo? = null
                    val userPredObj = dataObj.optJSONObject("my_prediction")
                        ?: dataObj.optJSONObject("user_prediction")
                        ?: dataObj.optJSONObject("prediction")

                    if (userPredObj != null) {
                        val vKey = userPredObj.optString("value", "")
                        if (vKey.isNotEmpty()) {
                            currentUserVote = UserVoteInfo(
                                prediction = PredictionType.fromKey(vKey),
                                percentage = userPredObj.optDouble("percentage", 0.0),
                                title = userPredObj.optString("title", PredictionType.fromKey(vKey).title),
                                mobile = mobile,
                                email = email,
                                createdAt = userPredObj.optString("created_at", null),
                                updatedAt = userPredObj.optString("updated_at", null)
                            )
                        }
                    }

                    // بررسی آبجکت نتیجه واقعی بازار (result)
                    val resultObj = dataObj.optJSONObject("result")
                    val actualResult = if (resultObj != null) {
                        val actualRaw = resultObj.optString("actual", "").trim()
                        val actualType = if (actualRaw.isNotEmpty() && actualRaw != "null") {
                            PredictionType.fromKey(actualRaw)
                        } else null

                        val startPrice = if (resultObj.has("start_price") && !resultObj.isNull("start_price")) {
                            resultObj.optDouble("start_price")
                        } else null

                        val endPrice = if (resultObj.has("end_price") && !resultObj.isNull("end_price")) {
                            resultObj.optDouble("end_price")
                        } else null

                        val changePercent = if (resultObj.has("change_percent") && !resultObj.isNull("change_percent")) {
                            resultObj.optDouble("change_percent")
                        } else null

                        val isSettled = resultObj.optBoolean("is_settled", false)

                        PredictionActualResult(
                            actual = actualType,
                            startPrice = startPrice,
                            endPrice = endPrice,
                            changePercent = changePercent,
                            isSettled = isSettled
                        )
                    } else null

                    return@withContext PredictionResultData(
                        success = true,
                        week = weekInfo,
                        weekTitle = weekTitle,
                        weekNumber = weekNumber,
                        symbolId = symId,
                        symbolTitle = symTitle,
                        participants = participants,
                        bullishVotes = bullishVotes,
                        neutralVotes = neutralVotes,
                        bearishVotes = bearishVotes,
                        bullishPercent = bullishPercent,
                        neutralPercent = neutralPercent,
                        bearishPercent = bearishPercent,
                        averageBullish = avgBullish,
                        averageBearish = avgBearish,
                        currentUserVote = currentUserVote,
                        actualResult = actualResult
                    )
                } else {
                    val errorMsg = json.optString("error", "خطا در دریافت نتایج")
                    return@withContext PredictionResultData(
                        success = false,
                        symbolId = symbol,
                        errorMessage = errorMsg
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching prediction result: ${e::class.java.simpleName}")
            val rawError = e.localizedMessage ?: e.message ?: "خطا در دریافت نتایج نظرسنجی"
            val sanitizedError = rawError.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
            return@withContext PredictionResultData(
                success = false,
                symbolId = symbol,
                errorMessage = sanitizedError
            )
        }
    }

    /**
     * استعلام تاریخچه پیش‌بینی‌های کاربر و کارنامه عملکرد (POST با رمزنگاری AES-256-CBC)
     * URL: prediction_history.php
     * Payload: { "bazaar_account_id": 12345678, "mobile": "09000000000", "symbol": "bitcoin" } (رمزگذاری شده درون "payload")
     */
    suspend fun fetchPredictionHistory(
        bazaarAccountId: String,
        mobile: String? = null,
        symbol: String? = null
    ): PredictionHistoryData = withContext(Dispatchers.IO) {
        val finalBazaarAccountId = normalizeBazaarAccountId(bazaarAccountId)
        val finalMobile = normalizeMobile(mobile)
        try {

            val rawJson = JSONObject().apply {
                put("bazaar_account_id", finalBazaarAccountId)
                put("mobile", finalMobile)
                if (!symbol.isNullOrBlank() && !symbol.equals("all", ignoreCase = true)) {
                    put("symbol", symbol.trim().lowercase())
                }
            }

            // رمزنگاری با AES-256-CBC
            val encryptedPayload = PredictionCryptoHelper.encrypt(rawJson.toString())
            Log.d(TAG, "History request plain: $rawJson, Encrypted: $encryptedPayload")

            val outerJson = JSONObject().apply {
                if (encryptedPayload.isNotEmpty()) {
                    put("payload", encryptedPayload)
                } else {
                    put("bazaar_account_id", finalBazaarAccountId)
                    put("mobile", finalMobile)
                    if (!symbol.isNullOrBlank() && !symbol.equals("all", ignoreCase = true)) {
                        put("symbol", symbol.trim().lowercase())
                    }
                }
            }

            val requestBody = outerJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            val httpRequest = Request.Builder()
                .url(HISTORY_URL)
                .post(requestBody)
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "application/json, text/plain, */*")
                .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile)")
                .build()

            client.newCall(httpRequest).execute().use { response ->
                val bodyStr = response.body?.string()?.trim() ?: ""
                Log.d(TAG, "History response code: ${response.code}, raw body: $bodyStr")

                if (bodyStr.isEmpty()) {
                    return@withContext PredictionHistoryData(
                        success = false,
                        userMobile = finalMobile,
                        errorMessage = "پاسخی از سرور دریافت نشد."
                    )
                }

                // رمزگشایی در صورت رمزنگاری بودن پاسخ
                val json = parseApiResponse(bodyStr)
                val isSuccess = json.optBoolean("success", response.isSuccessful)

                if (isSuccess) {
                    val dataObj = json.optJSONObject("data") ?: JSONObject()
                    val userObj = dataObj.optJSONObject("user")
                    val resMobile = userObj?.optString("mobile", finalMobile) ?: finalMobile
                    val sym = dataObj.optString("symbol", symbol ?: "all")

                    val statsObj = dataObj.optJSONObject("statistics")
                    val statistics = if (statsObj != null) {
                        PredictionStatistics(
                            totalPredictions = statsObj.optInt("total_predictions", 0),
                            correct = statsObj.optInt("correct", 0),
                            wrong = statsObj.optInt("wrong", 0),
                            pending = statsObj.optInt("pending", 0),
                            accuracy = statsObj.optDouble("accuracy", 0.0),
                            accuracyText = statsObj.optString("accuracy_text", "0%")
                        )
                    } else null

                    val historyList = mutableListOf<PredictionHistoryItem>()
                    val historyArr = dataObj.optJSONArray("history")
                    if (historyArr != null) {
                        for (i in 0 until historyArr.length()) {
                            val itemObj = historyArr.optJSONObject(i) ?: continue
                            val weekObj = itemObj.optJSONObject("week")
                            val week = if (weekObj != null) {
                                PredictionHistoryWeek(
                                    number = weekObj.optInt("number", 0),
                                    year = weekObj.optInt("year", 0),
                                    title = weekObj.optString("title", ""),
                                    startPrice = if (weekObj.has("start_price") && !weekObj.isNull("start_price")) weekObj.optDouble("start_price") else null
                                )
                            } else null

                            val symItemObj = itemObj.optJSONObject("symbol")
                            val symbolInfo = if (symItemObj != null) {
                                PredictionHistorySymbolInfo(
                                    id = symItemObj.optString("id", ""),
                                    title = symItemObj.optString("title", "")
                                )
                            } else null

                            val predObj = itemObj.optJSONObject("prediction")
                            val userPred = if (predObj != null) {
                                val vKey = predObj.optString("value", "neutral")
                                val pType = PredictionType.fromKey(vKey)
                                PredictionHistoryUserPrediction(
                                    value = pType,
                                    title = predObj.optString("title", pType.title),
                                    percentage = predObj.optDouble("percentage", 0.0)
                                )
                            } else null

                            val resObj = itemObj.optJSONObject("result")
                            val result = if (resObj != null) {
                                val actualRaw = resObj.optString("actual", "")
                                val actualType = if (actualRaw.isNotEmpty() && actualRaw != "null") PredictionType.fromKey(actualRaw) else null
                                PredictionHistoryResult(
                                    actual = actualType,
                                    actualTitle = resObj.optString("actual_title", null),
                                    startPrice = if (resObj.has("start_price") && !resObj.isNull("start_price")) resObj.optDouble("start_price") else null,
                                    endPrice = if (resObj.has("end_price") && !resObj.isNull("end_price")) resObj.optDouble("end_price") else null,
                                    changePercent = if (resObj.has("change_percent") && !resObj.isNull("change_percent")) resObj.optDouble("change_percent") else null,
                                    status = resObj.optString("status", "pending"),
                                    statusTitle = resObj.optString("status_title", "⏳ در انتظار تسویه"),
                                    isSettled = resObj.optBoolean("is_settled", false)
                                )
                            } else null

                            val createdAt = when {
                                itemObj.has("created_at") && !itemObj.isNull("created_at") -> itemObj.optString("created_at")
                                itemObj.has("createdAt") && !itemObj.isNull("createdAt") -> itemObj.optString("createdAt")
                                itemObj.has("date") && !itemObj.isNull("date") -> itemObj.optString("date")
                                itemObj.has("timestamp") && !itemObj.isNull("timestamp") -> itemObj.optString("timestamp")
                                else -> null
                            }

                            historyList.add(
                                PredictionHistoryItem(
                                    week = week,
                                    symbol = symbolInfo,
                                    prediction = userPred,
                                    result = result,
                                    createdAt = createdAt
                                )
                            )
                        }
                    }

                    // Sort newest items first (descending by createdAt, week year/number, or original reverse order)
                    val sortedHistory = historyList.sortedWith(
                        compareByDescending<PredictionHistoryItem> { it.createdAt ?: "" }
                            .thenByDescending { (it.week?.year ?: 0) * 100 + (it.week?.number ?: 0) }
                    )

                    return@withContext PredictionHistoryData(
                        success = true,
                        userMobile = resMobile,
                        symbol = sym,
                        statistics = statistics,
                        history = sortedHistory
                    )
                } else {
                    val errorMsg = json.optString("error", "خطا در دریافت تاریخچه")
                    val sanitizedError = errorMsg.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                    return@withContext PredictionHistoryData(
                        success = false,
                        userMobile = finalMobile,
                        symbol = symbol ?: "",
                        errorMessage = sanitizedError
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching prediction history: ${e::class.java.simpleName}")
            val rawError = e.localizedMessage ?: e.message ?: "خطا در دریافت تاریخچه نظرسنجی‌ها"
            val sanitizedError = rawError.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
            return@withContext PredictionHistoryData(
                success = false,
                userMobile = finalMobile,
                symbol = symbol ?: "",
                errorMessage = sanitizedError
            )
        }
    }
}

