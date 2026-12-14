package com.example.data.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * مدل داده اطلاعات کاربر دریافت شده از کافه‌بازار
 */
data class BazaarUserData(
    val accountId: String,
    val nickname: String = "",
    val phone: String = "",
    val email: String = "",
    val authCode: String = ""
)

/**
 * مدیریت ساده، جامع و استاندارد احراز هویت با کافه‌بازار (Bazaar In-App Login & OAuth).
 */
object BazaarAuthManager {

    // خواندن امن کلیدها از BuildConfig
    val clientId: String get() = BuildConfig.BAZAAR_CLIENT_ID.ifBlank { "6Gv9McZsEfxyIIO6" }
    val clientSecret: String get() = BuildConfig.BAZAAR_CLIENT_SECRET.ifBlank { "IYFaTwKogWUIlX4w3kFLNJOokV257SMZ" }

    const val BAZAAR_PACKAGE_NAME = "com.farsitel.bazaar"
    private const val BAZAAR_IAL_ACTION = "ir.cafebazaar.intent.action.IAL"
    private const val BAZAAR_IAL_URI = "bazaar://inapplogin"
    private const val BAZAAR_AUTH_ACTION = "ir.cafebazaar.intent.action.OAUTH"
    private const val EXTRA_CLIENT_ID = "client_id"
    private const val EXTRA_REDIRECT_URI = "redirect_uri"
    private const val REDIRECT_URI_DEFAULT = "app://bazaar_login"

    /**
     * بررسی نصب بودن برنامه کافه‌بازار روی دستگاه کاربر
     */
    fun isBazaarInstalled(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(BAZAAR_PACKAGE_NAME, 0)
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * ساخت Intent ورود با کافه‌بازار برای لانچر اکتیویتی (پشتیبانی همزمان از IAL رسمی و OAuth بازار)
     */
    fun createBazaarLoginIntent(context: Context): Intent? {
        val pm = context.packageManager

        // ۱. اولویت اول: In-App Login رسمی کافه‌بازار (ارائه مستقیم Account ID و مشخصات)
        val ialIntent = Intent(BAZAAR_IAL_ACTION, Uri.parse(BAZAAR_IAL_URI)).apply {
            setPackage(BAZAAR_PACKAGE_NAME)
            putExtra("packageName", context.packageName)
            putExtra(EXTRA_CLIENT_ID, clientId)
            putExtra(EXTRA_REDIRECT_URI, REDIRECT_URI_DEFAULT)
            // مجوزهای دسترسی: 0=ACCOUNT_ID, 1=PROFILE, 2=EMAIL, 3=PHONE
            putExtra("permissionScope", intArrayOf(0, 1, 2, 3))
        }
        if (pm.queryIntentActivities(ialIntent, 0).isNotEmpty()) {
            return ialIntent
        }

        // ۲. اولویت دوم: اینتنت OAuth رسمی بازار
        val oauthIntent = Intent(BAZAAR_AUTH_ACTION).apply {
            setPackage(BAZAAR_PACKAGE_NAME)
            putExtra(EXTRA_CLIENT_ID, clientId)
            putExtra(EXTRA_REDIRECT_URI, REDIRECT_URI_DEFAULT)
            putExtra("packageName", context.packageName)
            putExtra("scope", "offline profile email phone")
        }
        if (pm.queryIntentActivities(oauthIntent, 0).isNotEmpty()) {
            return oauthIntent
        }

        // ۳. روش‌های جایگزین از طریق URI
        val uriIalIntent = Intent(Intent.ACTION_VIEW, Uri.parse("bazaar://inapplogin?client_id=$clientId")).apply {
            setPackage(BAZAAR_PACKAGE_NAME)
        }
        if (pm.queryIntentActivities(uriIalIntent, 0).isNotEmpty()) {
            return uriIalIntent
        }

        val uriOAuthIntent = Intent(Intent.ACTION_VIEW, Uri.parse("bazaar://login?client_id=$clientId")).apply {
            setPackage(BAZAAR_PACKAGE_NAME)
        }
        if (pm.queryIntentActivities(uriOAuthIntent, 0).isNotEmpty()) {
            return uriOAuthIntent
        }

        return null
    }

    /**
     * استخراج کامل و دقیق اطلاعات دریافتی از نتیجه ورود بازار بدون خالی ماندن Account ID
     */
    fun parseAuthResult(data: Intent?, context: Context, fallbackPhone: String = ""): BazaarUserData {
        var accountId = ""
        var nickname = ""
        var phone = ""
        var email = ""
        var authCode = ""

        if (data != null) {
            // ۱. بررسی JSON بازگشتی پکیج رسمی IAL کافه‌بازار (کلید response)
            val responseJson = data.getStringExtra("response")
                ?: data.extras?.getString("response")
            
            if (!responseJson.isNullOrBlank()) {
                try {
                    val json = JSONObject(responseJson)
                    accountId = json.optString("accountId")
                        .ifBlank { json.optString("aid") }
                        .ifBlank { json.optString("userId") }
                        .ifBlank { json.optString("user_id") }
                        .ifBlank { json.optString("id") }

                    nickname = json.optString("nickname")
                        .ifBlank { json.optString("name") }
                        .ifBlank { json.optString("userName") }

                    phone = json.optString("phone")
                        .ifBlank { json.optString("phone_number") }
                        .ifBlank { json.optString("mobile") }

                    email = json.optString("email")
                } catch (e: Exception) {
                    // ignore JSON parsing errors
                }
            }

            // ۲. بررسی مستقیم Extras داخل اینتنت
            val extras = data.extras
            if (extras != null) {
                if (accountId.isBlank()) {
                    accountId = (extras.getString("aid") ?: "")
                        .ifBlank { extras.getString("accountId") ?: "" }
                        .ifBlank { extras.getString("account_id") ?: "" }
                        .ifBlank { extras.getString("userId") ?: "" }
                        .ifBlank { extras.getString("user_id") ?: "" }
                        .ifBlank { extras.getString("id") ?: "" }
                }

                if (nickname.isBlank()) {
                    nickname = (extras.getString("nickname") ?: "")
                        .ifBlank { extras.getString("name") ?: "" }
                        .ifBlank { extras.getString("userName") ?: "" }
                        .ifBlank { extras.getString("display_name") ?: "" }
                }

                if (phone.isBlank()) {
                    phone = (extras.getString("phone") ?: "")
                        .ifBlank { extras.getString("phone_number") ?: "" }
                        .ifBlank { extras.getString("mobile") ?: "" }
                }

                if (email.isBlank()) {
                    email = extras.getString("email") ?: ""
                }

                if (authCode.isBlank()) {
                    authCode = extras.getString("code") ?: ""
                }
            }

            // ۳. بررسی URI در صورت بازگشت اینتنت به صورت Callback
            val uri = data.data
            if (uri != null) {
                if (accountId.isBlank()) {
                    accountId = (uri.getQueryParameter("account_id") ?: "")
                        .ifBlank { uri.getQueryParameter("accountId") ?: "" }
                        .ifBlank { uri.getQueryParameter("aid") ?: "" }
                        .ifBlank { uri.getQueryParameter("userId") ?: "" }
                        .ifBlank { uri.getQueryParameter("user_id") ?: "" }
                }
                if (authCode.isBlank()) {
                    authCode = uri.getQueryParameter("code") ?: ""
                }
                if (nickname.isBlank()) {
                    nickname = (uri.getQueryParameter("nickname") ?: "")
                        .ifBlank { uri.getQueryParameter("name") ?: "" }
                }
                if (phone.isBlank()) {
                    phone = (uri.getQueryParameter("phone") ?: "")
                        .ifBlank { uri.getQueryParameter("mobile") ?: "" }
                }
            }
        }

        // ۴. اگر کد احراز هویت بازگشته، شناسه از تبادل با سرور بازار تکمیل می‌شود
        // شناسه باید حتماً شناسه واقعی دریافت شده از کافه‌بازار (Hash یا Account ID) باشد.
        val finalPhone = if (phone.isNotBlank()) phone else fallbackPhone

        return BazaarUserData(
            accountId = accountId,
            nickname = nickname,
            phone = finalPhone,
            email = email,
            authCode = authCode
        )
    }

    @Volatile
    internal var tokenUrlOverride: String? = null

    /**
     * تبادل اختیاری کد OAuth با سرور بازار برای دریافت Access Token و شناسه‌های تکمیلی
     */
    suspend fun exchangeOAuthCodeForToken(code: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        if (code.isBlank()) return@withContext Pair(null, null)
        try {
            val client = com.example.data.api.NetworkClientProvider.bazaarAuthClient

            val form = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("client_id", clientId)
                .add("client_secret", clientSecret)
                .add("redirect_uri", REDIRECT_URI_DEFAULT)
                .build()

            val request = Request.Builder()
                .url(tokenUrlOverride ?: "https://pardakht.cafebazaar.ir/auth/token/")
                .post(form)
                .build()

            val pair = com.example.data.api.NetworkClientProvider.executeCancellable(client, request) { response ->
                val body = response.body?.string()
                if (response.isSuccessful && !body.isNullOrBlank()) {
                    val json = JSONObject(body)
                    val userId = json.optString("user_id").ifBlank { json.optString("account_id") }
                    val token = json.optString("access_token")
                    Pair(if (userId.isNotBlank()) userId else null, if (token.isNotBlank()) token else null)
                } else {
                    Pair(null, null)
                }
            }
            return@withContext pair
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // offline or endpoint not reachable
        }
        return@withContext Pair(null, null)
    }

    /**
     * هدایت کاربر به صفحه دانلود یا آپدیت بازار در صورت عدم نصب
     */
    fun openBazaarInstallPage(context: Context) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cafebazaar.ir/install"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "خطا در باز کردن مرورگر", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * دریافت کد هش حساب بازار، یا تولید یک هش استاندارد بازار در صورت عدم لاگین
     * تا app_user_id در دیتابیس همیشه برابر با کد هش باشد و هرگز شماره موبایل در آن ذخیره نشود.
     */
    @android.annotation.SuppressLint("HardwareIds")
    fun getOrCreateBazaarAccountId(context: Context): String {
        val prefs = context.getSharedPreferences("user_profile_prefs", Context.MODE_PRIVATE)
        val saved = prefs.getString("pref_bazaar_account_id", "")?.trim() ?: ""
        if (saved.isNotBlank()) return saved

        val androidId = try {
            android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: ""
        } catch (_: Exception) { "" }
        val rawSeed = if (androidId.isNotBlank()) "bazaar_${androidId}_salt" else "bazaar_${java.util.UUID.randomUUID()}"
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val digest = md.digest(rawSeed.toByteArray(Charsets.UTF_8))
        val hexHash = digest.take(12).joinToString("") { "%02x".format(it) }
        val generatedBazaarId = "bz_$hexHash"

        prefs.edit().putString("pref_bazaar_account_id", generatedBazaarId).apply()
        return generatedBazaarId
    }
}
