package com.example.data.api

import android.util.Log
import com.example.data.model.AdvertiseItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AdvertiseApiClient {
    private const val TAG = "AdvertiseApiClient"
    private const val DEFAULT_ADVERTISE_API_URL = "https://ntrading.ir/gold/ap/advertise_api.php"

    @Volatile
    internal var baseUrlOverride: String? = null

    private fun resolvedUrl(): String = baseUrlOverride ?: DEFAULT_ADVERTISE_API_URL

    private val httpClient: OkHttpClient
        get() = NetworkClientProvider.shortTimeoutClient

    /**
     * استعلام تبلیغ فعال از سرور
     */
    suspend fun fetchAdvertise(): AdvertiseItem? = withContext(Dispatchers.IO) {
        try {
            val url = "${resolvedUrl()}?action=get_advertise"
            val request = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android) GoldApp/1.0")
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .build()

            val body = NetworkClientProvider.executeCancellable(httpClient, request) { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "fetchAdvertise response not successful: ${response.code}")
                    null
                } else {
                    response.body?.string()
                }
            } ?: return@withContext null

            val rootJson = JSONObject(body)
            val success = rootJson.optBoolean("success", false)
            if (!success) {
                val error = rootJson.optString("error", "Unknown error")
                Log.d(TAG, "No ad available or error: $error")
                return@withContext null
            }

            val dataObj = rootJson.optJSONObject("data") ?: return@withContext null
            if (dataObj.isNull("advertise")) {
                Log.d(TAG, "Advertise object is null")
                return@withContext null
            }

            val adObj = dataObj.optJSONObject("advertise") ?: return@withContext null
            val id = adObj.optInt("id", 0)
            if (id <= 0) return@withContext null

            val title = adObj.optString("title", "").trim()
            val imageUrl = adObj.optString("image_url", "").trim()
            val targetUrl = adObj.optString("target_url", "").trim()
            val currentViews = adObj.optInt("current_views", 0)
            val maxViews = adObj.optInt("max_views", 0)
            val viewToken = adObj.optString("view_token", "").trim()

            AdvertiseItem(
                id = id,
                title = title,
                imageUrl = imageUrl,
                targetUrl = targetUrl,
                currentViews = currentViews,
                maxViews = maxViews,
                viewToken = viewToken
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch advertisement: ${e::class.java.simpleName}")
            null
        }
    }

    /**
     * ثبت بازدید تبلیغ در سرور (افزایش شمارنده و باطل شدن توکن یک‌بارمصرف)
     */
    suspend fun registerView(advertiseId: Int, viewToken: String): Boolean = withContext(Dispatchers.IO) {
        if (advertiseId <= 0 || viewToken.isBlank()) return@withContext false
        try {
            val jsonPayload = JSONObject().apply {
                put("action", "view_advertise")
                put("advertise_id", advertiseId)
                put("view_token", viewToken)
            }

            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = jsonPayload.toString().toRequestBody(mediaType)

            val request = Request.Builder()
                .url(resolvedUrl())
                .post(requestBody)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android) GoldApp/1.0")
                .header("Accept", "application/json")
                .build()

            val body = NetworkClientProvider.executeCancellable(httpClient, request) { response ->
                response.body?.string()
            } ?: return@withContext false

            val rootJson = JSONObject(body)
            val success = rootJson.optBoolean("success", false)
            val dataObj = rootJson.optJSONObject("data")
            val viewRegistered = dataObj?.optBoolean("view_registered", false) ?: false

            Log.d(TAG, "Register view result for ad $advertiseId: success=$success, registered=$viewRegistered")
            success
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register advertisement view: ${e::class.java.simpleName}")
            false
        }
    }
}
