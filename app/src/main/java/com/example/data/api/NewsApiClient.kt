package com.example.data.api

import android.util.Log
import com.example.data.model.NewsApiResponse
import com.example.data.model.NewsItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object NewsApiClient {

    private const val TAG = "NewsApiClient"
    private const val DEFAULT_BASE_URL = "https://ntrading.ir/gold/adm/news_api.php"
    private const val RATE_LIMIT_BUCKET = "news_api"

    @Volatile
    internal var baseUrlOverride: String? = null

    private fun resolvedBaseUrl(): String = baseUrlOverride ?: DEFAULT_BASE_URL

    // Cache to provide seamless offline/fallback news if network drops or times out
    private val responseCache = ConcurrentHashMap<String, NewsApiResponse>()

    private val newsSingleFlight = SingleFlightGroup<String, NewsApiResponse>()

    private val client: OkHttpClient
        get() = NetworkClientProvider.newsClient

    internal fun clearCacheForTest() {
        responseCache.clear()
        newsSingleFlight.resetMetrics()
    }

    suspend fun fetchNews(
        category: String? = null,
        search: String? = null,
        sort: String = "newest",
        page: Int = 1,
        limit: Int = 20,
        xAccount: String? = null
    ): NewsApiResponse = withContext(Dispatchers.IO) {
        val queryParams = mutableListOf<String>()

        if (!category.isNullOrBlank() && category != "all") {
            queryParams.add("category=" + URLEncoder.encode(category.trim(), "UTF-8"))
        }
        if (!search.isNullOrBlank()) {
            queryParams.add("search=" + URLEncoder.encode(search.trim(), "UTF-8"))
        }
        if (sort.isNotBlank()) {
            queryParams.add("sort=" + URLEncoder.encode(sort.trim(), "UTF-8"))
        }
        queryParams.add("page=$page")
        queryParams.add("limit=$limit")

        if (!xAccount.isNullOrBlank()) {
            queryParams.add("x_account=" + URLEncoder.encode(xAccount.trim(), "UTF-8"))
        }

        val base = resolvedBaseUrl()
        val fullUrl = if (queryParams.isNotEmpty()) {
            "$base?${queryParams.joinToString("&")}"
        } else {
            base
        }

        val cacheKey = fullUrl
        newsSingleFlight.execute(cacheKey) {
            fetchNewsNetwork(
                fullUrl = fullUrl,
                cacheKey = cacheKey,
                category = category,
                search = search,
                page = page,
                limit = limit
            )
        }
    }

    private suspend fun fetchNewsNetwork(
        fullUrl: String,
        cacheKey: String,
        category: String?,
        search: String?,
        page: Int,
        limit: Int
    ): NewsApiResponse {
        var lastException: Exception? = null
        try {
            val res = NetworkClientProvider.executeConditionalGet(
                client = client,
                url = fullUrl,
                bucketKey = RATE_LIMIT_BUCKET,
                headers = mapOf(
                    "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) GoldCalculatorApp/1.0",
                    "Accept" to "application/json"
                ),
                respectCooldown = true,
                maxRetriesOn5xx = 1
            )

            if (!res.isSuccess) {
                val code = res.statusCode
                Log.w(TAG, "News API response error: $code")
                val cached = responseCache[cacheKey]
                if (cached != null) {
                    Log.i(TAG, "Serving cached news response after HTTP error $code")
                    return cached
                }
                return NewsApiResponse(
                    status = "error",
                    totalItems = 0,
                    page = page,
                    limit = limit,
                    totalPages = 0,
                    data = emptyList(),
                    errorMessage = if (code == 429) {
                        "محدودیت نرخ درخواست اخبار از سرور (کد 429)"
                    } else {
                        "خطا در دریافت اخبار از سرور (کد $code)"
                    }
                )
            }

            val bodyStr = res.body?.trim() ?: ""
            if (bodyStr.isEmpty()) {
                val cached = responseCache[cacheKey]
                if (cached != null) return cached
                return NewsApiResponse(
                    status = "error",
                    totalItems = 0,
                    page = page,
                    limit = limit,
                    totalPages = 0,
                    data = emptyList(),
                    errorMessage = "پاسخ خالی از سرور دریافت شد"
                )
            }

            val parsed = parseNewsResponse(bodyStr, page, limit)
            if (parsed.status == "success" && parsed.data.isNotEmpty()) {
                responseCache[cacheKey] = parsed
                if (page == 1 && search.isNullOrBlank() && (category == null || category == "all")) {
                    responseCache["default_feed"] = parsed
                }
            }
            return parsed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastException = e
            Log.w(TAG, "News fetch failed: ${e.javaClass.simpleName}")
        }

        // Fallback to cache if available
        val cached = responseCache[cacheKey] ?: responseCache["default_feed"]
        if (cached != null && cached.data.isNotEmpty()) {
            Log.i(TAG, "Returning cached news fallback after network failure")
            return cached
        }

        val e = lastException
        val friendlyError = when {
            e is SocketTimeoutException || e?.message?.contains("timeout", ignoreCase = true) == true ->
                "مهلت اتصال به سرور اخبار به پایان رسید. لطفاً وضعیت اینترنت را بررسی نموده و دوباره تلاش فرمایید."
            e is UnknownHostException ->
                "ارتباط با اینترنت برقرار نیست. لطفاً اتصال شبکه خود را بررسی کنید."
            e is IOException ->
                "خطا در برقراری ارتباط با سرور اخبار. لطفاً مجدداً تلاش نمایید."
            else ->
                (e?.localizedMessage ?: e?.message ?: "خطای ناشناخته در ارتباط با سرور اخبار")
                    .replace("ntrading.ir", "Zarafzar", ignoreCase = true)
        }

        return NewsApiResponse(
            status = "error",
            totalItems = 0,
            page = page,
            limit = limit,
            totalPages = 0,
            data = emptyList(),
            errorMessage = friendlyError
        )
    }

    private fun parseNewsResponse(jsonStr: String, reqPage: Int, reqLimit: Int): NewsApiResponse {
        return try {
            val root = JSONObject(jsonStr)
            val status = root.optString("status", "success")
            val totalItems = root.optInt("total_items", 0)
            val page = root.optInt("page", reqPage)
            val limit = root.optInt("limit", reqLimit)
            val totalPages = root.optInt("total_pages", 0)

            val dataArray = root.optJSONArray("data") ?: JSONArray()
            val newsList = mutableListOf<NewsItem>()

            for (i in 0 until dataArray.length()) {
                val itemObj = dataArray.optJSONObject(i) ?: continue

                val id = itemObj.optString("id", "").ifEmpty { "news_$i" }
                val title = itemObj.optString("title", "").trim()
                val content = itemObj.optString("content", "").trim()
                val aiTranslation = itemObj.optString("ai_translation", "").trim()
                val aiAnalysis = itemObj.optString("ai_analysis", "").trim()
                val category = itemObj.optString("category", "uncategorized").trim()
                val platform = itemObj.optString("platform", "web").trim()
                val source = itemObj.optString("source", "").trim()
                val timestamp = itemObj.optLong("timestamp", 0L)
                val date = itemObj.optString("date", "").trim()
                val url = itemObj.optString("url", "").trim()

                val aiScore = if (itemObj.has("ai_score") && !itemObj.isNull("ai_score")) {
                    itemObj.optDouble("ai_score")
                } else null

                // Parse keywords
                val keywords = mutableListOf<String>()
                val kwArray = itemObj.optJSONArray("keywords")
                if (kwArray != null) {
                    for (k in 0 until kwArray.length()) {
                        val kw = kwArray.optString(k, "").trim()
                        if (kw.isNotEmpty()) keywords.add(kw)
                    }
                }

                // Parse images
                val images = mutableListOf<String>()
                val imgArray = itemObj.optJSONArray("images")
                if (imgArray != null) {
                    for (m in 0 until imgArray.length()) {
                        val imgUrl = imgArray.optString(m, "").trim()
                        if (imgUrl.isNotEmpty() && (imgUrl.startsWith("http://") || imgUrl.startsWith("https://"))) {
                            images.add(imgUrl)
                        }
                    }
                }

                newsList.add(
                    NewsItem(
                        id = id,
                        title = title,
                        content = content,
                        aiTranslation = aiTranslation,
                        aiAnalysis = aiAnalysis,
                        keywords = keywords,
                        category = category,
                        platform = platform,
                        source = source,
                        timestamp = timestamp,
                        date = date,
                        url = url,
                        images = images,
                        aiScore = aiScore
                    )
                )
            }

            NewsApiResponse(
                status = status,
                totalItems = totalItems,
                page = page,
                limit = limit,
                totalPages = totalPages,
                data = newsList
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing news response JSON", e)
            NewsApiResponse(
                status = "error",
                totalItems = 0,
                page = reqPage,
                limit = reqLimit,
                totalPages = 0,
                data = emptyList(),
                errorMessage = "خطا در پردازش اطلاعات دریافتی اخبار"
            )
        }
    }
}
