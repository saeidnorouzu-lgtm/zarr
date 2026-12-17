package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.security.BiometricSecurityManager
import com.example.ui.theme.LocalAppColors
import kotlinx.coroutines.delay

enum class WalletPinDialogMode {
    UNLOCK,
    SETUP,
    CHANGE_PIN,
    VERIFY_TO_DISABLE
}

enum class ChangePinStep {
    VERIFY_OLD,
    ENTER_NEW
}

private fun formatPinLockoutSeconds(seconds: Long): String {
    val safe = seconds.coerceAtLeast(1L)
    val mins = safe / 60L
    val secs = safe % 60L
    return if (mins > 0L) {
        val mStr = PersianFormatters.toPersianDigits(mins.toString())
        val sStr = PersianFormatters.toPersianDigits(secs.toString().padStart(2, '0'))
        "$mStr دقیقه و $sStr ثانیه"
    } else {
        "${PersianFormatters.toPersianDigits(safe.toString())} ثانیه"
    }
}

@Composable
fun WalletPinDialog(
    mode: WalletPinDialogMode = WalletPinDialogMode.UNLOCK,
    onSuccess: () -> Unit,
    onBiometricRetry: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current

    var changePinStep by remember { mutableStateOf(ChangePinStep.VERIFY_OLD) }
    var currentPinInput by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isPinVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var lockoutRemainingSeconds by remember {
        mutableLongStateOf(BiometricSecurityManager.getRemainingLockoutSeconds(context))
    }

    val isVerificationStep = mode == WalletPinDialogMode.UNLOCK ||
        mode == WalletPinDialogMode.VERIFY_TO_DISABLE ||
        (mode == WalletPinDialogMode.CHANGE_PIN && changePinStep == ChangePinStep.VERIFY_OLD)
    val isLockedOut = isVerificationStep && lockoutRemainingSeconds > 0L

    LaunchedEffect(mode, changePinStep, lockoutRemainingSeconds) {
        if (lockoutRemainingSeconds > 0L) {
            errorMessage = "تعداد تلاش‌های ناموفق بیش از حد مجاز است. لطفاً ${formatPinLockoutSeconds(lockoutRemainingSeconds)} دیگر تلاش کنید."
            delay(1000L)
            val updated = BiometricSecurityManager.getRemainingLockoutSeconds(context)
            lockoutRemainingSeconds = updated
            if (updated == 0L) {
                errorMessage = null
            }
        }
    }

    fun validateAndSubmit() {
        if (isVerificationStep) {
            val activeLock = BiometricSecurityManager.getRemainingLockoutSeconds(context)
            if (activeLock > 0L) {
                lockoutRemainingSeconds = activeLock
                errorMessage = "تعداد تلاش‌های ناموفق بیش از حد مجاز است. لطفاً ${formatPinLockoutSeconds(activeLock)} دیگر تلاش کنید."
                return
            }
        }
        when (mode) {
            WalletPinDialogMode.SETUP -> {
                if (pin.length < 4) {
                    errorMessage = "رمز عبور باید حداقل ۴ رقم باشد"
                    return
                }
                if (pin != confirmPin) {
                    errorMessage = "تکرار رمز عبور مطابقت ندارد"
                    return
                }
                BiometricSecurityManager.setWalletBackupPin(context, pin)
                Toast.makeText(context, "رمز عبور پشتیبان با موفقیت ذخیره شد", Toast.LENGTH_SHORT).show()
                onSuccess()
            }
            WalletPinDialogMode.CHANGE_PIN -> {
                if (changePinStep == ChangePinStep.VERIFY_OLD) {
                    if (currentPinInput.isBlank()) {
                        errorMessage = "لطفاً رمز عبور فعلی را وارد کنید"
                        return
                    }
                    when (val result = BiometricSecurityManager.verifyWalletBackupPinDetailed(context, currentPinInput)) {
                        is BiometricSecurityManager.PinVerificationResult.Success -> {
                            errorMessage = null
                            lockoutRemainingSeconds = 0L
                            currentPinInput = ""
                            changePinStep = ChangePinStep.ENTER_NEW
                        }
                        is BiometricSecurityManager.PinVerificationResult.InvalidPin -> {
                            val remStr = PersianFormatters.toPersianDigits(result.remainingAttempts.toString())
                            errorMessage = "رمز عبور فعلی نادرست است ($remStr تلاش باقی‌مانده تا قفل موقت)"
                        }
                        is BiometricSecurityManager.PinVerificationResult.LockedOut -> {
                            lockoutRemainingSeconds = result.remainingSeconds
                            errorMessage = "تعداد تلاش‌های ناموفق بیش از حد مجاز است. لطفاً ${formatPinLockoutSeconds(result.remainingSeconds)} دیگر تلاش کنید."
                        }
                        is BiometricSecurityManager.PinVerificationResult.NotConfigured -> {
                            errorMessage = "رمز عبور پشتیبانی ثبت نشده است"
                        }
                    }
                } else {
                    if (pin.length < 4) {
                        errorMessage = "رمز جدید باید حداقل ۴ رقم باشد"
                        return
                    }
                    if (pin != confirmPin) {
                        errorMessage = "تکرار رمز جدید مطابقت ندارد"
                        return
                    }
                    BiometricSecurityManager.setWalletBackupPin(context, pin)
                    Toast.makeText(context, "رمز عبور پشتیبان با موفقیت تغییر یافت", Toast.LENGTH_SHORT).show()
                    onSuccess()
                }
            }
            WalletPinDialogMode.UNLOCK, WalletPinDialogMode.VERIFY_TO_DISABLE -> {
                if (pin.isBlank()) {
                    errorMessage = "لطفاً رمز عبور را وارد کنید"
                    return
                }
                when (val result = BiometricSecurityManager.verifyWalletBackupPinDetailed(context, pin)) {
                    is BiometricSecurityManager.PinVerificationResult.Success -> {
                        errorMessage = null
                        lockoutRemainingSeconds = 0L
                        BiometricSecurityManager.recordUnlockSuccess(context)
                        onSuccess()
                    }
                    is BiometricSecurityManager.PinVerificationResult.InvalidPin -> {
                        val remStr = PersianFormatters.toPersianDigits(result.remainingAttempts.toString())
                        errorMessage = "رمز عبور نادرست است ($remStr تلاش باقی‌مانده تا قفل موقت)"
                    }
                    is BiometricSecurityManager.PinVerificationResult.LockedOut -> {
                        lockoutRemainingSeconds = result.remainingSeconds
                        errorMessage = "تعداد تلاش‌های ناموفق بیش از حد مجاز است. لطفاً ${formatPinLockoutSeconds(result.remainingSeconds)} دیگر تلاش کنید."
                    }
                    is BiometricSecurityManager.PinVerificationResult.NotConfigured -> {
                        errorMessage = "رمز عبور پشتیبانی ثبت نشده است"
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        ExternalBarcodeDialogWindowHook(enabled = true)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f))
                    .clickable(onClick = onDismiss)
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(colors.cardBackground)
                        .border(1.2.dp, colors.goldAccent.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                        .clickable(enabled = false) {}
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Top Icon
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        colors.goldAccent.copy(alpha = 0.25f),
                                        colors.primaryAccent.copy(alpha = 0.15f)
                                    )
                                )
                            )
                            .border(1.5.dp, colors.goldAccent.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                mode == WalletPinDialogMode.CHANGE_PIN -> Icons.Default.LockReset
                                mode == WalletPinDialogMode.SETUP -> Icons.Default.Key
                                else -> Icons.Default.Lock
                            },
                            contentDescription = null,
                            tint = colors.goldAccent,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    // Title & Description
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when (mode) {
                                WalletPinDialogMode.SETUP -> "تعیین رمز عبور پشتیبان دارایی‌ها"
                                WalletPinDialogMode.CHANGE_PIN -> {
                                    if (changePinStep == ChangePinStep.VERIFY_OLD) "احراز هویت جهت تغییر رمز"
                                    else "تعیین رمز عبور جدید"
                                }
                                WalletPinDialogMode.VERIFY_TO_DISABLE -> "تأیید رمز جهت غیرفعال‌سازی قفل"
                                WalletPinDialogMode.UNLOCK -> "ورود با رمز عبور پشتیبان"
                            },
                            color = colors.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = when (mode) {
                                WalletPinDialogMode.SETUP -> "در صورت کار نکردن حسگر اثر انگشت، با این رمز می‌توانید وارد شوید."
                                WalletPinDialogMode.CHANGE_PIN -> {
                                    if (changePinStep == ChangePinStep.VERIFY_OLD) "ابتدا رمز عبور فعلی خود را جهت تأیید هویت وارد نمایید."
                                    else "رمز عبور جدید خود را وارد و تکرار نمایید (حداقل ۴ رقم)."
                                }
                                WalletPinDialogMode.VERIFY_TO_DISABLE -> "رمز عبور پشتیبان کیف پول را وارد کنید."
                                WalletPinDialogMode.UNLOCK -> "رمز عبور ۴ یا ۶ رقمی کیف پول خود را وارد نمایید."
                            },
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                    }

                    // Fields rendering based on Mode & Step
                    if (mode == WalletPinDialogMode.CHANGE_PIN && changePinStep == ChangePinStep.VERIFY_OLD) {
                        // Current PIN input
                        OutlinedTextField(
                            value = currentPinInput,
                            onValueChange = {
                                if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                                    currentPinInput = it
                                    errorMessage = null
                                }
                            },
                            label = { Text("رمز عبور فعلی", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { validateAndSubmit() }
                            ),
                            visualTransformation = if (isPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { isPinVisible = !isPinVisible }) {
                                    Icon(
                                        imageVector = if (isPinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "نمایش رمز",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.goldAccent,
                                unfocusedBorderColor = colors.cardBorder,
                                focusedContainerColor = colors.cardElevated,
                                unfocusedContainerColor = colors.cardElevated,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        // Regular input or New PIN
                        val isNewSetup = mode == WalletPinDialogMode.SETUP || (mode == WalletPinDialogMode.CHANGE_PIN && changePinStep == ChangePinStep.ENTER_NEW)

                        OutlinedTextField(
                            value = pin,
                            onValueChange = {
                                if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                                    pin = it
                                    errorMessage = null
                                }
                            },
                            label = { Text(if (isNewSetup) "رمز عبور جدید (فقط عدد)" else "رمز عبور پشتیبان", fontSize = 12.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = if (isNewSetup) ImeAction.Next else ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { validateAndSubmit() }
                            ),
                            visualTransformation = if (isPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { isPinVisible = !isPinVisible }) {
                                    Icon(
                                        imageVector = if (isPinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "نمایش رمز",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.goldAccent,
                                unfocusedBorderColor = colors.cardBorder,
                                focusedContainerColor = colors.cardElevated,
                                unfocusedContainerColor = colors.cardElevated,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (isNewSetup) {
                            OutlinedTextField(
                                value = confirmPin,
                                onValueChange = {
                                    if (it.length <= 8 && it.all { char -> char.isDigit() }) {
                                        confirmPin = it
                                        errorMessage = null
                                    }
                                },
                                label = { Text("تکرار رمز عبور جدید", fontSize = 12.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { validateAndSubmit() }
                                ),
                                visualTransformation = if (isPinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.goldAccent,
                                    unfocusedBorderColor = colors.cardBorder,
                                    focusedContainerColor = colors.cardElevated,
                                    unfocusedContainerColor = colors.cardElevated,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Error message
                    AnimatedVisibility(visible = errorMessage != null) {
                        Text(
                            text = errorMessage ?: "",
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("wallet_pin_error_text")
                        )
                    }

                    // Action Buttons
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { validateAndSubmit() },
                            enabled = !isLockedOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("wallet_pin_submit_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.goldAccent,
                                contentColor = Color.Black
                            )
                        ) {
                            Text(
                                text = if (isLockedOut) {
                                    "قفل موقت (${PersianFormatters.toPersianDigits(lockoutRemainingSeconds.toString())} ثانیه)"
                                } else {
                                    when (mode) {
                                        WalletPinDialogMode.SETUP -> "ذخیره رمز عبور"
                                        WalletPinDialogMode.CHANGE_PIN -> {
                                            if (changePinStep == ChangePinStep.VERIFY_OLD) "تأیید و ادامه"
                                            else "ذخیره رمز عبور جدید"
                                        }
                                        WalletPinDialogMode.VERIFY_TO_DISABLE -> "تأیید غیرفعال‌سازی"
                                        WalletPinDialogMode.UNLOCK -> "تأیید و ورود"
                                    }
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (onBiometricRetry != null) {
                            OutlinedButton(
                                onClick = onBiometricRetry,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = colors.primaryAccent
                                ),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.primaryAccent.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Fingerprint,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "تأیید با اثر انگشت",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.textSecondary
                            ),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Text("انصراف", fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }
}
