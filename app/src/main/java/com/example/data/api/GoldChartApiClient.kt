package com.example.data.api

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class PricePointItem(
    val timestamp: Long,
    val price: Double,
    val change: Double = 0.0,
    val status: String = "neutral"
)

data class ChartResponseData(
    val symbol: String,
    val period: String,
    val points: List<Float>,
    val latestPrice: Double,
    val openPrice: Double,
    val minPrice: Double,
    val maxPrice: Double,
    val changePercent: Double,
    val isSuccess: Boolean = true,
    val errorMessage: String? = null,
    val symbolTitle: String? = null,
    val pointTimestamps: List<Long> = emptyList(),
    val latestQuoteTimestamp: Long? = null,
    val fromTimestamp: Long? = null,
    val toTimestamp: Long? = null
)

data class HistoricalPriceResult(
    val symbol: String,
    val date: String,
    val price: Double,
    val highestPrice: Double? = null,
    val lowestPrice: Double? = null,
    val openPrice: Double? = null,
    val isSuccess: Boolean = true,
    val errorMessage: String? = null
)

object GoldChartApiClient {

    private const val TAG = "GoldChartApiClient"
    private const val DEFAULT_BASE_URL = "https://ntrading.ir/gold/chart/ap.php"
    private const val RATE_LIMIT_BUCKET = "gold_chart"

    @Volatile
    internal var baseUrlOverride: String? = null

    private fun resolvedBaseUrl(): String = baseUrlOverride ?: DEFAULT_BASE_URL

    private val client: OkHttpClient
        get() = NetworkClientProvider.http1MarketClient

    private val fastClient: OkHttpClient
        get() = NetworkClientProvider.fastHttp1MarketClient

    internal val chartSingleFlight = SingleFlightGroup<String, ChartResponseData>()

    suspend fun fetchChartData(
        symbol: String,
        period: String,
        fallbackBasePrice: Double = 0.0,
        fast: Boolean = false
    ): ChartResponseData = withContext(Dispatchers.IO) {
        val normalizedSymbol = symbol.trim()
        val normalizedPeriod = period.trim()
        // تفکیک fast=true از fast=false تا درخواست سریع (با Timeout کوتاه ویجت) پشت درخواست طولانی معطل نماند
        val flightKey = "$normalizedSymbol|$normalizedPeriod|fast=$fast"

        val result = chartSingleFlight.execute(flightKey) {
            // مقدار fallbackBasePrice=0.0 به flight مشترک ارسال می‌شود تا پاسخ Fallback یک تماس‌گیرنده هرگز به دیگری نشت نکند
            fetchChartDataNetwork(
                symbol = normalizedSymbol,
                period = normalizedPeriod,
                fallbackBasePrice = 0.0,
                fast = fast
            )
        }
        if (!result.isSuccess) {
            createFallbackData(
                symbol = normalizedSymbol,
                period = normalizedPeriod,
                basePrice = fallbackBasePrice,
                error = result.errorMessage ?: "خطای دریافت داده"
            )
        } else {
            result
        }
    }

    private suspend fun fetchChartDataNetwork(
        symbol: String,
        period: String,
        fallbackBasePrice: Double,
        fast: Boolean
    ): ChartResponseData {
        val remainingCooldownMs = NetworkClientProvider.getRemainingCooldownMs(RATE_LIMIT_BUCKET)
        if (remainingCooldownMs > 0L) {
            Log.w(TAG, "Skipping chart request for $symbol due to active cooldown (${remainingCooldownMs}ms)")
            return createFallbackData(
                symbol,
                period,
                fallbackBasePrice,
                "محدودیت نرخ درخواست سرور فعال است؛ لطفاً چند لحظه صبر کنید"
            )
        }

        val url = "${resolvedBaseUrl()}?symbol=$symbol&period=$period"
        val activeClient = if (fast) fastClient else client
        val maxAttempts = if (fast) 1 else 2

        for (attempt in 1..maxAttempts) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .addHeader("Accept", "application/json, text/plain, */*")
                    .build()

                val outcome = NetworkClientProvider.executeCancellable(activeClient, request) { response ->
                    val code = response.code
                    when {
                        code == 429 -> {
                            NetworkClientProvider.recordRateLimited(RATE_LIMIT_BUCKET, response.header("Retry-After"))
                            Pair(code, null as String?)
                        }
                        code in 500..599 -> {
                            NetworkClientProvider.recordServerError(RATE_LIMIT_BUCKET)
                            Pair(code, null as String?)
                        }
                        !response.isSuccessful -> {
                            Pair(code, null as String?)
                        }
                        else -> {
                            NetworkClientProvider.recordSuccess(RATE_LIMIT_BUCKET)
                            Pair(code, response.body?.string()?.trim() ?: "")
                        }
                    }
                }

                val code = outcome.first
                val bodyStr = outcome.second

                if (code == 429) {
                    Log.w(TAG, "HTTP 429 rate limited for $symbol ($period)")
                    return createFallbackData(symbol, period, fallbackBasePrice, "محدودیت نرخ درخواست سرور (کد 429)")
                }

                if (code in 500..599) {
                    Log.w(TAG, "HTTP $code server error (attempt $attempt/$maxAttempts) for $symbol ($period)")
                    if (attempt < maxAttempts) {
                        kotlinx.coroutines.delay(250L * attempt)
                        continue
                    }
                    return createFallbackData(symbol, period, fallbackBasePrice, "خطا در برقراری ارتباط: کد $code")
                }

                if (bodyStr == null) {
                    Log.w(TAG, "HTTP response error: $code for $url")
                    return createFallbackData(symbol, period, fallbackBasePrice, "خطا در برقراری ارتباط: کد $code")
                }

                if (bodyStr.isEmpty()) {
                    return createFallbackData(symbol, period, fallbackBasePrice, "پاسخ خالی از سرور")
                }

                val parsed = parseApiResponse(bodyStr, symbol, period, fallbackBasePrice)
                if (parsed != null) {
                    return parsed
                } else {
                    return createFallbackData(symbol, period, fallbackBasePrice, "فرمت داده نامعتبر است")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: java.net.UnknownHostException) {
                Log.d(TAG, "Host unreachable for $symbol ($period): ${e.message}")
                return createFallbackData(symbol, period, fallbackBasePrice, "دسترسی به اینترنت برقرار نیست (حالت آفلاین)")
            } catch (e: java.io.IOException) {
                Log.d(TAG, "Network IO issue for $symbol ($period): ${e.message}")
                return createFallbackData(symbol, period, fallbackBasePrice, "خطا در اتصال به سرور (حالت آفلاین)")
            } catch (e: Exception) {
                Log.w(TAG, "Fetch chart issue for $symbol ($period): ${e::class.java.simpleName}")
                val rawError = e.localizedMessage ?: e.message ?: "خطای دریافت داده"
                val sanitizedError = rawError.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                return createFallbackData(symbol, period, fallbackBasePrice, sanitizedError)
            }
        }
        return createFallbackData(symbol, period, fallbackBasePrice, "خطای دریافت داده")
    }

    private fun parseApiResponse(
        jsonString: String,
        symbol: String,
        period: String,
        fallbackBasePrice: Double
    ): ChartResponseData? {
        try {
            val root = JSONObject(jsonString)
            val success = root.optBoolean("success", true)
            if (!success && root.has("error") && !root.isNull("error")) {
                val err = root.optString("error")
                if (err.isNotEmpty()) {
                    return createFallbackData(symbol, period, fallbackBasePrice, err)
                }
            }

            // The data payload: could be root.optJSONObject("data") or root itself
            val dataObj = root.optJSONObject("data") ?: root

            // Stats object (new format: stats.highest_price, stats.lowest_price)
            val statsObj = dataObj.optJSONObject("stats") ?: root.optJSONObject("stats")

            // Meta object (timestamps)
            val metaObj = dataObj.optJSONObject("meta") ?: root.optJSONObject("meta")
            val fromTs = metaObj?.optLong("from", 0L)?.takeIf { it > 0 }
            val toTs = metaObj?.optLong("to", 0L)?.takeIf { it > 0 }

            // Symbol info
            val symbolObj = dataObj.optJSONObject("symbol")
            val symId = symbolObj?.optString("id")
                ?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            val symTitle = symbolObj?.optString("title")
            val effectiveResponseSymbol = symId ?: symbol

            // Latest price info
            val latestObj = dataObj.optJSONObject("latest")
            val latestPriceFromObj = latestObj?.optDouble("price", Double.NaN)?.takeIf { !it.isNaN() }
            val changeFromObj = latestObj?.optDouble("change", Double.NaN)?.takeIf { !it.isNaN() }

            // Points array
            val pointsArray = dataObj.optJSONArray("points")
                ?: dataObj.optJSONArray("data")
                ?: dataObj.optJSONArray("prices")

            // هر نقطهٔ نمودار باید جفت متناظر (قیمت و برچسب زمانی) داشته باشد تا طول points و pointTimestamps کاملاً برابر بماند
            data class RawQuote(val price: Double, val timestamp: Long)
            val rawQuotes = mutableListOf<RawQuote>()

            if (pointsArray != null) {
                for (i in 0 until pointsArray.length()) {
                    val item = pointsArray.get(i)
                    when (item) {
                        is JSONObject -> {
                            val price = item.optDouble("p", Double.NaN).takeIf { !it.isNaN() }
                                ?: item.optDouble("price", Double.NaN).takeIf { !it.isNaN() }
                                ?: item.optDouble("value", Double.NaN).takeIf { !it.isNaN() }
                                ?: item.optDouble("close", Double.NaN).takeIf { !it.isNaN() }

                            val rawT = item.optLong("t", 0L).takeIf { it > 0 }
                                ?: item.optLong("timestamp", 0L).takeIf { it > 0 }
                                ?: item.optLong("time", 0L).takeIf { it > 0 }
                                ?: 0L

                            val normT = if (rawT > 0L) {
                                if (rawT < 10_000_000_000L) rawT * 1000L else rawT
                            } else 0L

                            if (price != null && price.isFinite() && price > 0) {
                                rawQuotes.add(RawQuote(price, normT))
                            }
                        }
                        is Number -> {
                            val p = item.toDouble()
                            if (p.isFinite() && p > 0) {
                                rawQuotes.add(RawQuote(p, 0L))
                            }
                        }
                        is JSONArray -> {
                            if (item.length() >= 2) {
                                val rawT = item.optLong(0, 0L)
                                val p = item.optDouble(1, Double.NaN)
                                val normT = if (rawT > 0L) {
                                    if (rawT < 10_000_000_000L) rawT * 1000L else rawT
                                } else 0L
                                if (!p.isNaN() && p.isFinite() && p > 0) {
                                    rawQuotes.add(RawQuote(p, normT))
                                }
                            } else if (item.length() == 1) {
                                val p = item.optDouble(0, Double.NaN)
                                if (!p.isNaN() && p.isFinite() && p > 0) {
                                    rawQuotes.add(RawQuote(p, 0L))
                                }
                            }
                        }
                    }
                }
            }

            // مرتب‌سازی قطعی زمانی جهت استقلال کامل از ترتیب ارسال سرور
            val sortedQuotes = if (rawQuotes.any { it.timestamp > 0L }) {
                rawQuotes.sortedBy { it.timestamp }
            } else {
                rawQuotes
            }

            // اگر برای نقاط فاقد زمان سرور باشیم، بر اساس بازه fromTs تا toTs برچسب زمانی متناظر یک‌به‌یک تولید می‌شود
            // تا هیچ نقطه‌ای بدون زمان متناظر نباشد و طول هر دو لیست برابر ۱۰۰٪ باشد
            val totalCount = sortedQuotes.size
            val normalizedTimestamps = mutableListOf<Long>()
            for (idx in sortedQuotes.indices) {
                val qTs = sortedQuotes[idx].timestamp
                if (qTs > 0L) {
                    normalizedTimestamps.add(qTs)
                } else {
                    // محاسبه زمان متناظر بر مبنای موقعیت زمانی بازه
                    if (fromTs != null && toTs != null && toTs > fromTs && totalCount > 1) {
                        val frac = idx.toDouble() / (totalCount - 1)
                        val interpTs = fromTs + ((toTs - fromTs) * frac).toLong()
                        normalizedTimestamps.add(interpTs)
                    } else {
                        normalizedTimestamps.add(0L)
                    }
                }
            }

            val floatPoints = sortedQuotes.map { it.price.toFloat() }
            val pointTimestamps = normalizedTimestamps

            // استخراج اتمیک و قطعی: قیمت و برچسب زمانی باید دقیقاً از یک رکورد متناظر انتخاب شوند
            val latestObjT = latestObj?.optLong("t", 0L)?.takeIf { it > 0 }
                ?: latestObj?.optLong("timestamp", 0L)?.takeIf { it > 0 }
                ?: latestObj?.optLong("time", 0L)?.takeIf { it > 0 }
                ?: 0L
            val normalizedLatestObjT = if (latestObjT > 0L) {
                if (latestObjT < 10_000_000_000L) latestObjT * 1000L else latestObjT
            } else null

            val finalLatestPrice: Double
            val finalQuoteTs: Long?

            if (latestPriceFromObj != null && latestPriceFromObj > 0) {
                // منبع قیمت رکورد latest است؛ زمان نیز الزاماً از همان رکورد latest استخراج می‌شود
                finalLatestPrice = latestPriceFromObj
                finalQuoteTs = normalizedLatestObjT
            } else if (sortedQuotes.isNotEmpty()) {
                // منبع قیمت آخرین عنصر سری زمانی است؛ زمان نیز اتمیک و از همان عنصر برداشته می‌شود
                val lastQuote = sortedQuotes.last()
                finalLatestPrice = lastQuote.price
                finalQuoteTs = if (lastQuote.timestamp > 0L) lastQuote.timestamp else null
            } else {
                finalLatestPrice = if (fallbackBasePrice > 0) fallbackBasePrice else 0.0
                finalQuoteTs = null
            }

            if (floatPoints.isNotEmpty()) {
                val last = if (period != "24h" && floatPoints.isNotEmpty()) {
                    floatPoints.last().toDouble()
                } else {
                    finalLatestPrice
                }
                val first = floatPoints.first().toDouble()
                val pointsMin = floatPoints.min().toDouble()
                val pointsMax = floatPoints.max().toDouble()

                // Check stats object and other explicit min/max properties in the API JSON response
                val explicitMax = statsObj?.optDouble("highest_price", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: statsObj?.optDouble("highest", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: statsObj?.optDouble("max", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: statsObj?.optDouble("max_price", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("highest_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("max", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("high", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("highest", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("maxPrice", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("max_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: root.optDouble("max", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: latestObj?.optDouble("high", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }

                val explicitMin = statsObj?.optDouble("lowest_price", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: statsObj?.optDouble("lowest", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: statsObj?.optDouble("min", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: statsObj?.optDouble("min_price", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("lowest_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("min", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("low", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("lowest", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("minPrice", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: dataObj.optDouble("min_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: root.optDouble("min", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    ?: latestObj?.optDouble("low", Double.NaN)?.takeIf { !it.isNaN() && it > 0 }

                val periodMin = explicitMin ?: pointsMin
                val periodMax = explicitMax ?: pointsMax

                val change = if (period == "24h") {
                    changeFromObj ?: if (first > 0) ((last - first) / first) * 100.0 else 0.0
                } else {
                    if (first > 0) ((last - first) / first) * 100.0 else (changeFromObj ?: 0.0)
                }

                return ChartResponseData(
                    symbol = effectiveResponseSymbol,
                    period = period,
                    points = floatPoints,
                    latestPrice = last,
                    openPrice = first,
                    minPrice = periodMin,
                    maxPrice = periodMax,
                    changePercent = change,
                    isSuccess = true,
                    symbolTitle = symTitle,
                    pointTimestamps = pointTimestamps,
                    latestQuoteTimestamp = finalQuoteTs,
                    fromTimestamp = fromTs,
                    toTimestamp = toTs
                )
            } else if (latestPriceFromObj != null && latestPriceFromObj > 0) {
                val p = latestPriceFromObj
                val singlePoints = listOf(p.toFloat())
                val explicitMax = statsObj?.optDouble("highest_price", Double.NaN)?.takeIf { !it.isNaN() && it > 0 } ?: p
                val explicitMin = statsObj?.optDouble("lowest_price", Double.NaN)?.takeIf { !it.isNaN() && it > 0 } ?: p
                return ChartResponseData(
                    symbol = effectiveResponseSymbol,
                    period = period,
                    points = singlePoints,
                    latestPrice = p,
                    openPrice = p,
                    minPrice = explicitMin,
                    maxPrice = explicitMax,
                    changePercent = changeFromObj ?: 0.0,
                    isSuccess = true,
                    symbolTitle = symTitle,
                    pointTimestamps = if (normalizedLatestObjT != null) listOf(normalizedLatestObjT) else listOf(0L),
                    latestQuoteTimestamp = normalizedLatestObjT,
                    fromTimestamp = fromTs,
                    toTimestamp = toTs
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "Error parsing API JSON: ${e.message}")
        }
        return null
    }

    private fun createFallbackData(symbol: String, period: String, basePrice: Double, error: String): ChartResponseData {
        val p = if (basePrice > 0) basePrice else 100000.0
        val factor = when (period) {
            "24h" -> 0.008
            "7d" -> 0.02
            "1m" -> 0.05
            "1y" -> 0.15
            else -> 0.01
        }
        val points = listOf(
            (p * (1.0 - factor * 0.9)).toFloat(),
            (p * (1.0 - factor * 0.5)).toFloat(),
            (p * (1.0 + factor * 0.3)).toFloat(),
            (p * (1.0 - factor * 0.2)).toFloat(),
            (p * (1.0 + factor * 0.8)).toFloat(),
            p.toFloat()
        )
        val first = points.first().toDouble()
        val last = points.last().toDouble()
        val change = ((last - first) / first) * 100.0

        return ChartResponseData(
            symbol = symbol,
            period = period,
            points = points,
            latestPrice = last,
            openPrice = first,
            minPrice = points.min().toDouble(),
            maxPrice = points.max().toDouble(),
            changePercent = change,
            isSuccess = false,
            errorMessage = error
        )
    }

    /**
     * Fetches exact historical price for a given symbol and Shamsi date from NTRADING API:
     * e.g., https://ntrading.ir/gold/chart/ap.php?symbol=nim&date=14030601
     */
    suspend fun fetchHistoricalPrice(symbol: String, date: String): HistoricalPriceResult = withContext(Dispatchers.IO) {
        val cleanDate = date.replace("/", "").replace("-", "").trim()
        val url = "${resolvedBaseUrl()}?symbol=$symbol&date=$cleanDate"
        try {
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                .addHeader("Accept", "application/json, text/plain, */*")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "HTTP response error: ${response.code} for $url")
                    return@withContext HistoricalPriceResult(
                        symbol = symbol,
                        date = cleanDate,
                        price = 0.0,
                        isSuccess = false,
                        errorMessage = "خطا در اتصال به سرور (کد ${response.code})"
                    )
                }

                val bodyStr = response.body?.string()?.trim() ?: ""
                if (bodyStr.isEmpty()) {
                    return@withContext HistoricalPriceResult(
                        symbol = symbol,
                        date = cleanDate,
                        price = 0.0,
                        isSuccess = false,
                        errorMessage = "پاسخی از سرور دریافت نشد"
                    )
                }

                val root = JSONObject(bodyStr)
                val success = root.optBoolean("success", true)
                val errorMsg = root.optString("error", "").takeIf { it.isNotEmpty() && it != "null" }

                if (!success && errorMsg != null) {
                    val sanitizedError = errorMsg.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
                    return@withContext HistoricalPriceResult(
                        symbol = symbol,
                        date = cleanDate,
                        price = 0.0,
                        isSuccess = false,
                        errorMessage = sanitizedError
                    )
                }

                val dataObj = root.optJSONObject("data")
                if (dataObj != null) {
                    val highestPrice = dataObj.optDouble("highest_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    val lowestPrice = dataObj.optDouble("lowest_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    val directPrice = dataObj.optDouble("price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                        ?: dataObj.optDouble("close_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                        ?: dataObj.optDouble("close", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                    val openPrice = dataObj.optDouble("open_price", Double.NaN).takeIf { !it.isNaN() && it > 0 }
                        ?: dataObj.optDouble("open", Double.NaN).takeIf { !it.isNaN() && it > 0 }

                    val finalPrice = directPrice ?: highestPrice ?: lowestPrice ?: 0.0
                    if (finalPrice > 0) {
                        return@withContext HistoricalPriceResult(
                            symbol = symbol,
                            date = cleanDate,
                            price = finalPrice,
                            highestPrice = highestPrice,
                            lowestPrice = lowestPrice,
                            openPrice = openPrice,
                            isSuccess = true,
                            errorMessage = null
                        )
                    }
                }

                // If price not found
                return@withContext HistoricalPriceResult(
                    symbol = symbol,
                    date = cleanDate,
                    price = 0.0,
                    isSuccess = false,
                    errorMessage = "اطلاعات قیمتی برای این تاریخ ثبت نشده است"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Error fetching historical price: ${e::class.java.simpleName}")
            val rawError = e.localizedMessage ?: e.message ?: "خطا در برقراری ارتباط با سرور زرافزار"
            val sanitizedError = rawError.replace("ntrading.ir", "Zarafzar", ignoreCase = true)
            return@withContext HistoricalPriceResult(
                symbol = symbol,
                date = cleanDate,
                price = 0.0,
                isSuccess = false,
                errorMessage = sanitizedError
            )
        }
    }
}
