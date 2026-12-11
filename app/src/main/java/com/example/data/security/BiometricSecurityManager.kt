package com.example.data.security

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

object BiometricSecurityManager {

    private const val PREFS_NAME = "zarringar_security_prefs"
    private const val KEY_WALLET_BIOMETRIC_ENABLED = "wallet_biometric_enabled"
    private const val KEY_WALLET_PIN_HASH = "wallet_pin_hash" // Legacy pre-PBKDF2 key
    private const val KEY_WALLET_PIN_SECRET = "wallet_pin_secret_v2"
    private const val KEY_WALLET_LOCKOUT_STATE = "wallet_pin_lockout_v1"
    private const val KEY_LOCK_TIMEOUT_MODE = "lock_timeout_mode" // 0: هر بار (آنی), 1: ۵ دقیقه (پیش‌فرض), 2: تا بستن برنامه

    private const val ANDROID_KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "zarringar_wallet_pin_master_key"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128

    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val DERIVED_KEY_BITS = 256
    private const val SESSION_TIMEOUT_FIVE_MINUTES_MS = 5L * 60L * 1000L

    const val MAX_FAILED_PIN_ATTEMPTS = 5

    sealed interface PinVerificationResult {
        data object Success : PinVerificationResult
        data class InvalidPin(
            val remainingAttempts: Int,
            val failedAttempts: Int
        ) : PinVerificationResult
        data class LockedOut(
            val remainingSeconds: Long,
            val failedAttempts: Int
        ) : PinVerificationResult
        data object NotConfigured : PinVerificationResult
    }

    private data class LockoutState(
        val failedAttempts: Int = 0,
        val lockoutUntilElapsedMs: Long = 0L,
        val lastSeenElapsedMs: Long = 0L,
        val lockoutUntilWallMs: Long = 0L,
        val lockoutDurationMs: Long = 0L
    )

    private val lock = Any()
    private val secureRandom = SecureRandom()

    @Volatile
    private var robolectricTestSecretKey: SecretKey? = null

    // نگهداری زمان آخرین احراز هویت موفق بر اساس ساعت monotonic سیستم
    @Volatile
    private var lastUnlockElapsedMs: Long = 0L

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun isRobolectricEnvironment(): Boolean {
        return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    }

    private fun getOrCreateMasterKey(): SecretKey {
        synchronized(lock) {
            return try {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE_PROVIDER).apply { load(null) }
                val existing = (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
                if (existing != null) {
                    existing
                } else {
                    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE_PROVIDER)
                    val spec = KeyGenParameterSpec.Builder(
                        KEYSTORE_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                    keyGenerator.init(spec)
                    keyGenerator.generateKey()
                }
            } catch (e: Exception) {
                if (isRobolectricEnvironment()) {
                    robolectricTestSecretKey ?: KeyGenerator.getInstance("AES").apply {
                        init(256, secureRandom)
                    }.generateKey().also { robolectricTestSecretKey = it }
                } else {
                    throw SecurityException("خطا در دسترسی به کلید امنیتی Android Keystore", e)
                }
            }
        }
    }

    private fun encryptWithKeystore(plainText: String): String {
        val secretKey = getOrCreateMasterKey()
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "ks1|$ivB64|$cipherB64"
    }

    private fun decryptWithKeystore(payload: String): String? {
        return try {
            val parts = payload.split("|")
            if (parts.size != 3 || parts[0] != "ks1") return null
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
            val secretKey = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun preferredPbkdf2Algorithm(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            "PBKDF2WithHmacSHA256"
        } else {
            "PBKDF2WithHmacSHA1"
        }
    }

    private fun derivePbkdf2(
        pin: String,
        salt: ByteArray,
        iterations: Int,
        algorithm: String
    ): ByteArray {
        val chars = pin.toCharArray()
        return try {
            val spec = PBEKeySpec(chars, salt, iterations, DERIVED_KEY_BITS)
            try {
                SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        } finally {
            chars.fill('\u0000')
        }
    }

    private fun encodePbkdf2Record(pin: String): String {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val algorithm = preferredPbkdf2Algorithm()
        val digest = derivePbkdf2(pin, salt, PBKDF2_ITERATIONS, algorithm)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val digestB64 = Base64.encodeToString(digest, Base64.NO_WRAP)
        digest.fill(0)
        return "v2|$algorithm|$PBKDF2_ITERATIONS|$saltB64|$digestB64"
    }

    private fun verifyPbkdf2Record(pin: String, record: String): Boolean {
        val parts = record.split("|")
        if (parts.size != 5 || parts[0] != "v2") return false
        val algorithm = parts[1]
        val iterations = parts[2].toIntOrNull() ?: return false
        if (iterations < 10_000) return false
        val salt = try {
            Base64.decode(parts[3], Base64.NO_WRAP)
        } catch (_: Exception) {
            return false
        }
        val expectedHash = try {
            Base64.decode(parts[4], Base64.NO_WRAP)
        } catch (_: Exception) {
            return false
        }
        val candidateHash = derivePbkdf2(pin, salt, iterations, algorithm)
        return try {
            MessageDigest.isEqual(candidateHash, expectedHash)
        } finally {
            candidateHash.fill(0)
            expectedHash.fill(0)
        }
    }

    private fun verifyLegacySha256(pin: String, savedHexHash: String): Boolean {
        val candidateBytes = MessageDigest.getInstance("SHA-256")
            .digest(pin.toByteArray(StandardCharsets.UTF_8))
        val candidateHex = candidateBytes.joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(
            candidateHex.toByteArray(StandardCharsets.UTF_8),
            savedHexHash.toByteArray(StandardCharsets.UTF_8)
        )
    }

    private fun storeEncryptedPinRecord(context: Context, pin: String) {
        val pbkdf2Record = encodePbkdf2Record(pin)
        val encrypted = encryptWithKeystore(pbkdf2Record)
        getPrefs(context).edit()
            .putString(KEY_WALLET_PIN_SECRET, encrypted)
            .remove(KEY_WALLET_PIN_HASH)
            .apply()
    }

    private fun loadLockoutState(context: Context): LockoutState {
        val rawEncrypted = getPrefs(context).getString(KEY_WALLET_LOCKOUT_STATE, null) ?: return LockoutState()
        val decrypted = decryptWithKeystore(rawEncrypted) ?: return LockoutState()
        val parts = decrypted.split("|")
        if (parts.size != 5) return LockoutState()
        return LockoutState(
            failedAttempts = parts[0].toIntOrNull()?.coerceAtLeast(0) ?: 0,
            lockoutUntilElapsedMs = parts[1].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            lastSeenElapsedMs = parts[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            lockoutUntilWallMs = parts[3].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
            lockoutDurationMs = parts[4].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        )
    }

    private fun saveLockoutState(context: Context, state: LockoutState) {
        if (state.failedAttempts <= 0 && state.lockoutUntilElapsedMs <= 0L) {
            getPrefs(context).edit().remove(KEY_WALLET_LOCKOUT_STATE).apply()
            return
        }
        val plain = "${state.failedAttempts}|${state.lockoutUntilElapsedMs}|${state.lastSeenElapsedMs}|${state.lockoutUntilWallMs}|${state.lockoutDurationMs}"
        val encrypted = encryptWithKeystore(plain)
        getPrefs(context).edit().putString(KEY_WALLET_LOCKOUT_STATE, encrypted).apply()
    }

    private fun computeLockoutDurationMs(failedAttempts: Int): Long {
        return when {
            failedAttempts < MAX_FAILED_PIN_ATTEMPTS -> 0L
            failedAttempts == MAX_FAILED_PIN_ATTEMPTS -> 30_000L
            failedAttempts == MAX_FAILED_PIN_ATTEMPTS + 1 -> 60_000L
            failedAttempts <= MAX_FAILED_PIN_ATTEMPTS + 3 -> 5L * 60_000L
            else -> 15L * 60_000L
        }
    }

    private fun resolveRemainingLockoutMsLocked(context: Context, state: LockoutState): Long {
        if (state.lockoutUntilElapsedMs <= 0L || state.lockoutDurationMs <= 0L) return 0L
        val nowElapsed = SystemClock.elapsedRealtime()
        // اگر دستگاه ریبوت شده باشد (ساعت monotonic ریست شده) زمان باقی‌مانده مجدداً به monotonic متصل می‌شود
        if (state.lastSeenElapsedMs > 0L && nowElapsed < state.lastSeenElapsedMs) {
            val wallRemaining = (state.lockoutUntilWallMs - System.currentTimeMillis())
                .coerceIn(0L, state.lockoutDurationMs)
            if (wallRemaining <= 0L) {
                saveLockoutState(
                    context,
                    state.copy(
                        lockoutUntilElapsedMs = 0L,
                        lastSeenElapsedMs = nowElapsed,
                        lockoutUntilWallMs = 0L,
                        lockoutDurationMs = 0L
                    )
                )
                return 0L
            }
            val reanchored = state.copy(
                lockoutUntilElapsedMs = nowElapsed + wallRemaining,
                lastSeenElapsedMs = nowElapsed
            )
            saveLockoutState(context, reanchored)
            return wallRemaining
        }
        val remaining = (state.lockoutUntilElapsedMs - nowElapsed).coerceAtLeast(0L)
        if (remaining <= 0L && state.lockoutUntilElapsedMs > 0L) {
            saveLockoutState(
                context,
                state.copy(
                    lockoutUntilElapsedMs = 0L,
                    lastSeenElapsedMs = nowElapsed,
                    lockoutUntilWallMs = 0L,
                    lockoutDurationMs = 0L
                )
            )
        }
        return remaining
    }

    /**
     * ثبت زمان موفقیت‌آمیز بودن احراز هویت با ساعت monotonic
     */
    fun recordUnlockSuccess() {
        lastUnlockElapsedMs = SystemClock.elapsedRealtime().coerceAtLeast(1L)
    }

    fun recordUnlockSuccess(context: Context) {
        synchronized(lock) {
            lastUnlockElapsedMs = SystemClock.elapsedRealtime().coerceAtLeast(1L)
            saveLockoutState(context, LockoutState())
        }
    }

    /**
     * بررسی اینکه آیا نشست فعلی هنوز در حالت بازگشایی و معتبر است
     */
    fun isSessionUnlocked(context: Context): Boolean {
        if (!isWalletLockEnabled(context)) return true
        val unlockTime = lastUnlockElapsedMs
        if (unlockTime <= 0L) return false

        val mode = getLockTimeoutMode(context)
        val nowElapsed = SystemClock.elapsedRealtime()
        val elapsed = nowElapsed - unlockTime
        if (elapsed < 0L) {
            lastUnlockElapsedMs = 0L
            return false
        }
        return when (mode) {
            0 -> false // قفل آنی در هر بار ورود/بازگشت
            1 -> elapsed < SESSION_TIMEOUT_FIVE_MINUTES_MS // مهلت ۵ دقیقه‌ای با ساعت monotonic
            2 -> true // تا زمان بسته شدن برنامه
            else -> elapsed < SESSION_TIMEOUT_FIVE_MINUTES_MS
        }
    }

    /**
     * بازنشانی قفل نشست (مثلاً هنگام خروج یا تغییر تنظیمات امنیتی)
     */
    fun resetSessionLock() {
        lastUnlockElapsedMs = 0L
    }

    fun getLockTimeoutMode(context: Context): Int {
        return getPrefs(context).getInt(KEY_LOCK_TIMEOUT_MODE, 1) // پیش‌فرض: ۵ دقیقه
    }

    fun setLockTimeoutMode(context: Context, mode: Int) {
        getPrefs(context).edit().putInt(KEY_LOCK_TIMEOUT_MODE, mode).apply()
        if (mode == 0) {
            resetSessionLock()
        }
    }

    /**
     * Checks if biometric lock for wallet/assets is enabled by the user in settings
     */
    fun isWalletLockEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_WALLET_BIOMETRIC_ENABLED, false)
    }

    /**
     * Updates user's choice for biometric lock
     */
    fun setWalletLockEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_WALLET_BIOMETRIC_ENABLED, enabled).apply()
        if (!enabled) {
            resetSessionLock()
            resetPinAttempts(context)
        } else {
            resetSessionLock()
        }
    }

    /**
     * Checks if a custom backup PIN is configured
     */
    fun hasWalletBackupPin(context: Context): Boolean {
        synchronized(lock) {
            val prefs = getPrefs(context)
            return !prefs.getString(KEY_WALLET_PIN_SECRET, null).isNullOrEmpty() ||
                !prefs.getString(KEY_WALLET_PIN_HASH, null).isNullOrEmpty()
        }
    }

    /**
     * Sets or removes the custom backup PIN (PBKDF2 + Random Salt + Android Keystore AES-GCM)
     */
    fun setWalletBackupPin(context: Context, pin: String?) {
        synchronized(lock) {
            val clean = pin?.trim()
            if (clean.isNullOrBlank()) {
                getPrefs(context).edit()
                    .remove(KEY_WALLET_PIN_SECRET)
                    .remove(KEY_WALLET_PIN_HASH)
                    .apply()
                saveLockoutState(context, LockoutState())
            } else {
                storeEncryptedPinRecord(context, clean)
                saveLockoutState(context, LockoutState())
            }
        }
    }

    fun getRemainingLockoutSeconds(context: Context): Long {
        synchronized(lock) {
            val state = loadLockoutState(context)
            val remainingMs = resolveRemainingLockoutMsLocked(context, state)
            return if (remainingMs > 0L) ((remainingMs + 999L) / 1000L).coerceAtLeast(1L) else 0L
        }
    }

    fun getFailedAttemptCount(context: Context): Int {
        synchronized(lock) {
            return loadLockoutState(context).failedAttempts
        }
    }

    fun resetPinAttempts(context: Context) {
        synchronized(lock) {
            saveLockoutState(context, LockoutState())
        }
    }

    /**
     * Verifies entered PIN with lockout / rate-limiting, Android Keystore decryption, and constant-time PBKDF2 check
     */
    fun verifyWalletBackupPinDetailed(context: Context, pin: String): PinVerificationResult {
        synchronized(lock) {
            val prefs = getPrefs(context)
            val encryptedSecret = prefs.getString(KEY_WALLET_PIN_SECRET, null)
            val legacyHash = prefs.getString(KEY_WALLET_PIN_HASH, null)
            if (encryptedSecret.isNullOrEmpty() && legacyHash.isNullOrEmpty()) {
                return PinVerificationResult.NotConfigured
            }

            val currentState = loadLockoutState(context)
            val remainingLockMs = resolveRemainingLockoutMsLocked(context, currentState)
            if (remainingLockMs > 0L) {
                val seconds = ((remainingLockMs + 999L) / 1000L).coerceAtLeast(1L)
                return PinVerificationResult.LockedOut(
                    remainingSeconds = seconds,
                    failedAttempts = currentState.failedAttempts
                )
            }

            val cleanPin = pin.trim()
            val isMatch = if (!encryptedSecret.isNullOrEmpty()) {
                val decryptedRecord = decryptWithKeystore(encryptedSecret)
                decryptedRecord != null && verifyPbkdf2Record(cleanPin, decryptedRecord)
            } else if (!legacyHash.isNullOrEmpty()) {
                verifyLegacySha256(cleanPin, legacyHash).also { matched ->
                    if (matched) {
                        // ارتقای خودکار هش قدیمی به PBKDF2 + Android Keystore
                        storeEncryptedPinRecord(context, cleanPin)
                    }
                }
            } else {
                false
            }

            if (isMatch) {
                saveLockoutState(context, LockoutState())
                return PinVerificationResult.Success
            }

            val nextFailures = currentState.failedAttempts + 1
            val lockoutDurationMs = computeLockoutDurationMs(nextFailures)
            val nowElapsed = SystemClock.elapsedRealtime()
            val nowWall = System.currentTimeMillis()
            val updatedState = if (lockoutDurationMs > 0L) {
                LockoutState(
                    failedAttempts = nextFailures,
                    lockoutUntilElapsedMs = nowElapsed + lockoutDurationMs,
                    lastSeenElapsedMs = nowElapsed,
                    lockoutUntilWallMs = nowWall + lockoutDurationMs,
                    lockoutDurationMs = lockoutDurationMs
                )
            } else {
                LockoutState(
                    failedAttempts = nextFailures,
                    lockoutUntilElapsedMs = 0L,
                    lastSeenElapsedMs = nowElapsed,
                    lockoutUntilWallMs = 0L,
                    lockoutDurationMs = 0L
                )
            }
            saveLockoutState(context, updatedState)

            return if (lockoutDurationMs > 0L) {
                PinVerificationResult.LockedOut(
                    remainingSeconds = (lockoutDurationMs / 1000L).coerceAtLeast(1L),
                    failedAttempts = nextFailures
                )
            } else {
                PinVerificationResult.InvalidPin(
                    remainingAttempts = (MAX_FAILED_PIN_ATTEMPTS - nextFailures).coerceAtLeast(0),
                    failedAttempts = nextFailures
                )
            }
        }
    }

    /**
     * Verifies entered PIN against saved Keystore-encrypted PBKDF2 record
     */
    fun verifyWalletBackupPin(context: Context, pin: String): Boolean {
        return verifyWalletBackupPinDetailed(context, pin) is PinVerificationResult.Success
    }

    /**
     * Checks whether the user has actually enrolled biometric or PIN/pattern credentials
     */
    fun canAuthenticate(context: Context): Pair<Boolean, String> {
        val biometricManager = BiometricManager.from(context)
        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

        return when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Pair(true, "حسگر بیومتریک و رمز دستگاه فعال است")
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                if (hasWalletBackupPin(context)) {
                    Pair(true, "رمز عبور پشتیبان برنامه فعال است")
                } else {
                    Pair(false, "اثر انگشت یا قفل صفحه‌ای روی دستگاه ثبت نشده است.")
                }
            }
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                if (hasWalletBackupPin(context)) {
                    Pair(true, "رمز عبور پشتیبان برنامه فعال است")
                } else {
                    Pair(false, "دستگاه فاقد حسگر اثر انگشت است.")
                }
            }
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                if (hasWalletBackupPin(context)) {
                    Pair(true, "رمز عبور پشتیبان برنامه فعال است")
                } else {
                    Pair(false, "حسگر در حال حاضر در دسترس نیست.")
                }
            }
            else -> {
                if (hasWalletBackupPin(context)) {
                    Pair(true, "رمز عبور پشتیبان برنامه فعال است")
                } else {
                    Pair(false, "احراز هویت بیومتریک در دسترس نیست.")
                }
            }
        }
    }

    /**
     * Shows system biometric prompt with Persian localized messages and PIN / device credential support
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "تأیید هویت بیومتریک",
        subtitle: String = "جهت ورود، اثر انگشت یا رمز دستگاه را تأیید کنید",
        onSuccess: () -> Unit,
        onError: (errorCode: Int, errString: CharSequence) -> Unit = { _, _ -> },
        onFailed: () -> Unit = {}
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                recordUnlockSuccess(activity)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                onError(errorCode, errString)
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onFailed()
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                promptInfoBuilder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                promptInfoBuilder.setDeviceCredentialAllowed(true)
            }
            prompt.authenticate(promptInfoBuilder.build())
        } catch (e: Exception) {
            // Fallback if device credential configuration throws on certain OEM builds
            try {
                val fallbackBuilder = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setNegativeButtonText("ورود با رمز عبور")
                prompt.authenticate(fallbackBuilder.build())
            } catch (ex: Exception) {
                onError(-1, ex.localizedMessage ?: "خطا در احراز هویت")
            }
        }
    }
}
