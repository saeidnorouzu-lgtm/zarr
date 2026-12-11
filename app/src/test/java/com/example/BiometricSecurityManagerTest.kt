package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.security.BiometricSecurityManager
import com.example.data.security.BiometricSecurityManager.PinVerificationResult
import com.example.ui.components.WalletPinDialog
import com.example.ui.components.WalletPinDialogMode
import com.example.ui.theme.MyApplicationTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BiometricSecurityManagerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("zarringar_security_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        BiometricSecurityManager.resetSessionLock()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10))
    }

    @After
    fun tearDown() {
        BiometricSecurityManager.resetSessionLock()
        BiometricSecurityManager.setWalletBackupPin(context, null)
        BiometricSecurityManager.setWalletLockEnabled(context, false)
    }

    @Test
    fun `saved pin uses keystore encrypted pbkdf2 format and unique random salt per save`() {
        BiometricSecurityManager.setWalletBackupPin(context, "1375")
        val prefs = context.getSharedPreferences("zarringar_security_prefs", Context.MODE_PRIVATE)

        val firstStored = prefs.getString("wallet_pin_secret_v2", null)!!
        assertTrue(firstStored.startsWith("ks1|"))
        assertNull(prefs.getString("wallet_pin_hash", null))

        // Unsalted SHA-256 of "1375" must never appear in preferences
        val legacySha = MessageDigest.getInstance("SHA-256")
            .digest("1375".toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertFalse(firstStored.contains(legacySha))

        BiometricSecurityManager.setWalletBackupPin(context, "1375")
        val secondStored = prefs.getString("wallet_pin_secret_v2", null)!!
        assertTrue(secondStored.startsWith("ks1|"))
        assertNotEquals(firstStored, secondStored)
        assertTrue(BiometricSecurityManager.verifyWalletBackupPin(context, "1375"))
    }

    @Test
    fun `pin verification enforces 5 attempt limit progressive lockout and recovers after timeout`() {
        BiometricSecurityManager.setWalletBackupPin(context, "9876")

        for (attempt in 1..4) {
            val res = BiometricSecurityManager.verifyWalletBackupPinDetailed(context, "0000")
            assertTrue(res is PinVerificationResult.InvalidPin)
            val invalid = res as PinVerificationResult.InvalidPin
            assertEquals(attempt, invalid.failedAttempts)
            assertEquals(BiometricSecurityManager.MAX_FAILED_PIN_ATTEMPTS - attempt, invalid.remainingAttempts)
        }

        val locked = BiometricSecurityManager.verifyWalletBackupPinDetailed(context, "0000")
        assertTrue(locked is PinVerificationResult.LockedOut)
        val lockedOut = locked as PinVerificationResult.LockedOut
        assertEquals(30L, lockedOut.remainingSeconds)
        assertEquals(5, lockedOut.failedAttempts)

        // Even the correct PIN must remain rejected while locked out
        val duringLockout = BiometricSecurityManager.verifyWalletBackupPinDetailed(context, "9876")
        assertTrue(duringLockout is PinVerificationResult.LockedOut)

        // Advance monotonic clock beyond 30-second cooldown
        ShadowSystemClock.advanceBy(Duration.ofSeconds(31))
        assertEquals(0L, BiometricSecurityManager.getRemainingLockoutSeconds(context))

        val unlocked = BiometricSecurityManager.verifyWalletBackupPinDetailed(context, "9876")
        assertEquals(PinVerificationResult.Success, unlocked)
        assertEquals(0, BiometricSecurityManager.getFailedAttemptCount(context))
    }

    @Test
    fun `legacy sha256 pin verifies once and migrates automatically to keystore pbkdf2`() {
        val prefs = context.getSharedPreferences("zarringar_security_prefs", Context.MODE_PRIVATE)
        val legacyHex = MessageDigest.getInstance("SHA-256")
            .digest("2468".toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        prefs.edit().putString("wallet_pin_hash", legacyHex).commit()

        assertTrue(BiometricSecurityManager.hasWalletBackupPin(context))
        val res = BiometricSecurityManager.verifyWalletBackupPinDetailed(context, "2468")
        assertEquals(PinVerificationResult.Success, res)

        assertNull(prefs.getString("wallet_pin_hash", null))
        val migrated = prefs.getString("wallet_pin_secret_v2", null)
        assertTrue(migrated != null && migrated.startsWith("ks1|"))
        assertTrue(BiometricSecurityManager.verifyWalletBackupPin(context, "2468"))
    }

    @Test
    fun `session unlock respects monotonic elapsed time and resetSessionLock`() {
        BiometricSecurityManager.setWalletLockEnabled(context, true)

        // Mode 1: 5-minute monotonic window
        BiometricSecurityManager.setLockTimeoutMode(context, 1)
        assertFalse(BiometricSecurityManager.isSessionUnlocked(context))

        BiometricSecurityManager.recordUnlockSuccess(context)
        assertTrue(BiometricSecurityManager.isSessionUnlocked(context))

        ShadowSystemClock.advanceBy(Duration.ofMinutes(4))
        assertTrue(BiometricSecurityManager.isSessionUnlocked(context))

        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        assertFalse(BiometricSecurityManager.isSessionUnlocked(context))

        // Mode 2: unlocked until process stop or explicit resetSessionLock
        BiometricSecurityManager.setLockTimeoutMode(context, 2)
        BiometricSecurityManager.recordUnlockSuccess(context)
        ShadowSystemClock.advanceBy(Duration.ofHours(2))
        assertTrue(BiometricSecurityManager.isSessionUnlocked(context))
        BiometricSecurityManager.resetSessionLock()
        assertFalse(BiometricSecurityManager.isSessionUnlocked(context))

        // Mode 0: always re-prompt immediately
        BiometricSecurityManager.setLockTimeoutMode(context, 0)
        BiometricSecurityManager.recordUnlockSuccess(context)
        assertFalse(BiometricSecurityManager.isSessionUnlocked(context))
    }

    @Test
    fun `walletPinDialog disables submit button when locked out`() {
        BiometricSecurityManager.setWalletBackupPin(context, "4321")
        repeat(BiometricSecurityManager.MAX_FAILED_PIN_ATTEMPTS) {
            BiometricSecurityManager.verifyWalletBackupPinDetailed(context, "1111")
        }

        composeTestRule.setContent {
            MyApplicationTheme {
                WalletPinDialog(
                    mode = WalletPinDialogMode.UNLOCK,
                    onSuccess = {},
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("wallet_pin_submit_button").assertIsNotEnabled()
    }
}
