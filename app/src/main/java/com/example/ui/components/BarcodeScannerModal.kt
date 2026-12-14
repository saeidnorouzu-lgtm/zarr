package com.example.ui.components

import android.app.Activity
import android.content.ContextWrapper
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.platform.LocalDensity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.hardware.camera2.CameraManager
import android.util.Size
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

import androidx.compose.ui.text.style.TextOverflow

/**
 * مدل داده‌ای برای کارت بازخورد زنده روی تصویر دوربین در اسکن پیوسته
 */
data class ScanOverlayInfo(
    val barcode: String,
    val title: String,
    val statusText: String,
    val statusColor: Color
)

/**
 * خاموش‌سازی قطعی نور چراغ‌قوه در سطح سخت‌افزار دوربین و قطع ارتباط سرویس‌های دوربین
 */
private fun turnOffTorchHardware(
    context: Context,
    cameraControl: CameraControl?,
    cameraProvider: ProcessCameraProvider?
) {
    try {
        cameraControl?.enableTorch(false)
    } catch (_: Exception) {}
    try {
        cameraProvider?.unbindAll()
    } catch (_: Exception) {}
    try {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        cameraManager?.cameraIdList?.forEach { id ->
            try {
                cameraManager.setTorchMode(id, false)
            } catch (_: Exception) {}
        }
    } catch (_: Exception) {}
}

/**
 * مودال پیشرفته و بهینه‌سازی‌شده اسکن بارکد قطعات طلا با دوربین به کمک Google ML Kit و CameraX
 * شامل فوکوس لمسی، بزرگ‌نمایی اپتیکال/دیجیتال مخصوص مصنوعات ریز، کنترل چراغ‌قوه و رزولوشن HD
 */
@Composable
fun BarcodeScannerModal(
    title: String = "اسکن بارکد قطعه طلا",
    subtitle: String = "بارکد قطعه را در کادر دوربین قرار دهید",
    overlayInfo: ScanOverlayInfo? = null,
    isDuplicateCode: ((String) -> Boolean)? = null,
    playDefaultFeedbackSounds: Boolean = true,
    onBarcodeScanned: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val prefs = remember { context.getSharedPreferences("barcode_scanner_prefs", Context.MODE_PRIVATE) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    // بازیابی وضعیت قبلی چراغ‌قوه از حافظه برنامه تا در بازگشت بعدی به همان حالت بماند
    var isTorchOn by remember {
        mutableStateOf(prefs.getBoolean("flash_enabled", false))
    }

    // تابع تغییر وضعیت چراغ‌قوه و ذخیره انتخاب کاربر در حافظه
    val toggleTorch: () -> Unit = {
        val next = !isTorchOn
        isTorchOn = next
        prefs.edit().putBoolean("flash_enabled", next).apply()
    }

    // خروج ایمن و خاموش کردن کامل نور چراغ‌قوه
    val safeDismiss: () -> Unit = {
        try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            cameraManager?.cameraIdList?.forEach { id ->
                try {
                    cameraManager.setTorchMode(id, false)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        onDismiss()
    }

    // اطمینان از خاموش شدن نور فلش هنگام خروج/دیس‌میس شدن کامپوننت
    DisposableEffect(Unit) {
        onDispose {
            try {
                val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                cameraManager?.cameraIdList?.forEach { id ->
                    try {
                        cameraManager.setTorchMode(id, false)
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {}
        }
    }

    var currentZoom by remember { mutableFloatStateOf(1.0f) }
    var showManualInputDialog by remember { mutableStateOf(false) }
    var manualBarcodeText by remember { mutableStateOf("") }
    var lastScannedSuccess by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val density = LocalDensity.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val realNavBarBottomDp = remember(density) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        val windowInsets = activity?.window?.decorView?.let { ViewCompat.getRootWindowInsets(it) }
        val bottomPx = windowInsets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
        if (bottomPx > 0) {
            with(density) { bottomPx.toDp() }
        } else {
            0.dp
        }
    }
    val effectiveNavBarInset = maxOf(navBottom, realNavBarBottomDp).let { if (it > 0.dp) it else 48.dp }

    Dialog(
        onDismissRequest = safeDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (hasCameraPermission) {
                CameraScannerView(
                    isTorchOn = isTorchOn,
                    zoomRatio = currentZoom,
                    onBarcodeDetected = { scannedCode ->
                        if (playDefaultFeedbackSounds) {
                            val isDup = isDuplicateCode?.invoke(scannedCode) ?: false
                            if (isDup) {
                                SoundFeedbackHelper.playDuplicateBeep()
                                HapticFeedbackHelper.triggerDuplicateHaptic(context, haptic)
                            } else {
                                SoundFeedbackHelper.playSuccessBeep()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        lastScannedSuccess = scannedCode
                        onBarcodeScanned(scannedCode)
                    }
                )
            } else {
                // پیام عدم دسترسی به دوربین
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = Color(0xFFFFD700),
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "دسترسی به دوربین نیاز است",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "برای اسکن آنی بارکد و الصاق به فاکتور طلا، لطفاً دسترسی دوربین را تأیید کنید یا از ورود دستی استفاده نمایید.",
                        color = Color.LightGray,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700))
                    ) {
                        Text("اعطای مجوز دوربین", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(
                        onClick = { showManualInputDialog = true }
                    ) {
                        Text("ورود دستی یا با بارکدخوان فیزیکی", color = Color(0xFFFFD700))
                    }
                }
            }

            // لایه سربرگ بالا: دکمه بستن و عنوان اسکنر
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // دکمه بستن
                IconButton(
                    onClick = safeDismiss,
                    modifier = Modifier
                        .background(Color(0x88000000), CircleShape)
                        .size(44.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "بستن", tint = Color.White)
                }

                // عنوان و راهنما در مرکز
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = Color(0xFFFFD700),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // ایجاد تعادل بصری متقارن با دکمه بستن
                Spacer(modifier = Modifier.size(44.dp))
            }

            // کادر اسکن و نشانگر فوکوس
            if (hasCameraPermission) {
                // کارت نمایش بلادرنگ مشخصات آخرین اسکن (در بالای کادر اسکن)
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(y = (-158).dp)
                        .widthIn(max = 330.dp)
                        .padding(horizontal = 16.dp)
                ) {
                    AnimatedVisibility(
                        visible = overlayInfo != null && overlayInfo.barcode.isNotBlank(),
                        enter = fadeIn(animationSpec = tween(180)),
                        exit = fadeOut(animationSpec = tween(150))
                    ) {
                        overlayInfo?.let { info ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xF2181818)),
                                border = BorderStroke(1.5.dp, info.statusColor),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = info.title,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "کد بارکد: ${info.barcode}",
                                            color = Color(0xFFFFD700),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(info.statusColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                            .border(1.dp, info.statusColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = info.statusText,
                                            color = info.statusColor,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(310.dp, 210.dp)
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x15000000))
                        .border(
                            BorderStroke(
                                2.5.dp,
                                if (lastScannedSuccess != null) Color(0xFF10B981) else Color(0xFFFFD700)
                            ),
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    val isLifecycleStarted = rememberIsLifecycleStarted()
                    val transition = if (lastScannedSuccess == null && isLifecycleStarted) rememberInfiniteTransition(label = "laser") else null
                    val laserOffset by (transition?.animateFloat(
                        initialValue = 0f,
                        targetValue = 200f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1400, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "laser_y"
                    ) ?: remember { androidx.compose.runtime.mutableFloatStateOf(100f) })

                    // خط لیزر متحرک اسکن
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .offset(y = laserOffset.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        Color(0xFFFF3333),
                                        Color(0xFFFFD700),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    // نشانگر مرکز
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        tint = Color(0xFFFFD700).copy(alpha = 0.35f),
                        modifier = Modifier
                            .size(36.dp)
                            .align(Alignment.Center)
                    )
                }

                // بخش پایین صفحه: دکمه‌های نور فلش و کیبورد (فقط آیکون بالای دکمه‌های زوم)، انتخاب زوم، و راهنما
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = effectiveNavBarInset + 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // ۱. دکمه‌های کنترل نور فلش و ورود با کیبورد (فقط آیکون، بالای دکمه‌های زوم)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // دکمه چراغ‌قوه (فلش) با نمایش وضعیت روشن/خاموش (فقط آیکون)
                        Surface(
                            onClick = toggleTorch,
                            modifier = Modifier.size(46.dp),
                            shape = CircleShape,
                            color = if (isTorchOn) Color(0xFFFFD700) else Color(0x99000000),
                            border = BorderStroke(
                                1.2.dp,
                                if (isTorchOn) Color(0xFFFFD700) else Color.White.copy(alpha = 0.25f)
                            )
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isTorchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = if (isTorchOn) "خاموش کردن فلش" else "روشن کردن فلش",
                                    tint = if (isTorchOn) Color.Black else Color(0xFFFFD700),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // دکمه ورود دستی بارکد با کیبورد (فقط آیکون)
                        Surface(
                            onClick = { showManualInputDialog = true },
                            modifier = Modifier.size(46.dp),
                            shape = CircleShape,
                            color = Color(0x99000000),
                            border = BorderStroke(1.2.dp, Color(0xFFFFD700).copy(alpha = 0.6f))
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Keyboard,
                                    contentDescription = "ورود دستی با کیبورد",
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // ۲. دکمه‌های انتخاب سریع زوم برای مصنوعات طلا و برچسب‌های ریز
                    Row(
                        modifier = Modifier
                            .background(Color(0x99000000), RoundedCornerShape(24.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.ZoomIn,
                            contentDescription = null,
                            tint = Color(0xFFFFD700),
                            modifier = Modifier.size(18.dp)
                        )

                        listOf(1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x", 2.8f to "3x").forEach { (zoom, label) ->
                            val isSelected = kotlin.math.abs(currentZoom - zoom) < 0.1f
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color(0xFFFFD700) else Color.Transparent)
                                    .clickable { currentZoom = zoom }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Color.Black else Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    // ۳. راهنمای اسکن و لمس صفحه برای فوکوس
                    Text(
                        text = "برای فوکوس ضربه بزنید • زوم ۲x برای برچسب‌های ریز",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .background(Color(0x77000000), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            // دیالوگ ورود دستی بارکد
            if (showManualInputDialog) {
                Dialog(onDismissRequest = { showManualInputDialog = false }) {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1E1E)),
                        border = BorderStroke(1.dp, Color(0xFFFFD700).copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "ورود دستی یا بارکدخوان فیزیکی",
                                color = Color(0xFFFFD700),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "کد بارکد قطعه طلا را تایپ کنید یا با بارکدخوان فیزیکی اسکن نمایید (حروف کوچک و بزرگ تفاوتی ندارد):",
                                color = Color.LightGray,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedTextField(
                                value = manualBarcodeText,
                                onValueChange = { manualBarcodeText = it },
                                label = { Text("کد بارکد (غیرحساس به حروف بزرگ و کوچک)", color = Color.Gray) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (manualBarcodeText.isNotBlank()) {
                                            onBarcodeScanned(manualBarcodeText.trim())
                                            showManualInputDialog = false
                                        }
                                    }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color(0xFFFFD700),
                                    unfocusedBorderColor = Color.DarkGray,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showManualInputDialog = false }) {
                                    Text("انصراف", color = Color.Gray)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        if (manualBarcodeText.isNotBlank()) {
                                            onBarcodeScanned(manualBarcodeText.trim())
                                            showManualInputDialog = false
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700))
                                ) {
                                    Text("ثبت و جستجو", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("UnsafeOptInUsageError", "ClickableViewAccessibility")
@Composable
private fun CameraScannerView(
    isTorchOn: Boolean,
    zoomRatio: Float,
    onBarcodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var pendingBarcode by remember { mutableStateOf("") }
    var pendingBarcodeCount by remember { mutableIntStateOf(0) }
    var lastConfirmedTimestamp by remember { mutableLongStateOf(0L) }
    var cameraControlRef by remember { mutableStateOf<CameraControl?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            turnOffTorchHardware(context, cameraControlRef, cameraProviderRef)
            try {
                cameraExecutor.shutdown()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(isTorchOn, cameraControlRef) {
        val control = cameraControlRef ?: return@LaunchedEffect
        try {
            control.enableTorch(isTorchOn)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    LaunchedEffect(zoomRatio) {
        cameraControlRef?.setZoomRatio(zoomRatio)
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                cameraProviderRef = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                // پیکربندی تخصصی اسکنر برای تمامی بارکدهای خطی و دوبعدی طلا
                val barcodeOptions = BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(
                        Barcode.FORMAT_ALL_FORMATS
                    )
                    .build()

                val barcodeScanner = BarcodeScanning.getClient(barcodeOptions)

                // تنظیم رزولوشن ۱۲۸۰x۷۲۰ (HD) جهت وضوح خطوط بارکدهای ریز روی برچسب طلا
                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(Size(1280, 720))
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    val mediaImage = imageProxy.image
                    if (mediaImage != null) {
                        val inputImage = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees
                        )

                        barcodeScanner.process(inputImage)
                            .addOnSuccessListener { barcodes ->
                                for (barcode in barcodes) {
                                    val rawValue = barcode.rawValue
                                    if (!rawValue.isNullOrBlank()) {
                                        val cleanCode = rawValue.trim()
                                        val now = System.currentTimeMillis()

                                        // ۱. مکث هوشمند ۱.۵ ثانیه‌ای پس از هر اسکن موفق برای تعویض قطعه
                                        if (now - lastConfirmedTimestamp < 1500L) {
                                            pendingBarcode = ""
                                            pendingBarcodeCount = 0
                                            break
                                        }

                                        // ۲. تایید ثبات فریم متوالی (حداقل ۳ فریم پشت‌سرهم برای حذف خطای انعکاس نور)
                                        if (cleanCode == pendingBarcode) {
                                            pendingBarcodeCount++
                                            if (pendingBarcodeCount >= 3) {
                                                lastConfirmedTimestamp = now
                                                pendingBarcode = ""
                                                pendingBarcodeCount = 0
                                                onBarcodeDetected(cleanCode)
                                            }
                                        } else {
                                            pendingBarcode = cleanCode
                                            pendingBarcodeCount = 1
                                        }
                                        break
                                    }
                                }
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                            }
                    } else {
                        imageProxy.close()
                    }
                }

                try {
                    cameraProvider.unbindAll()
                    val camera = cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis
                    )
                    cameraControlRef = camera.cameraControl

                    // اعمال اولیه وضعیت زوم و نور
                    camera.cameraControl.setZoomRatio(zoomRatio)
                    if (camera.cameraInfo.hasFlashUnit()) {
                        try {
                            camera.cameraControl.enableTorch(isTorchOn)
                        } catch (_: Exception) {}
                    }

                    // فوکوس اولیه در مرکز
                    previewView.post {
                        val factory = previewView.meteringPointFactory
                        val point = factory.createPoint(previewView.width / 2f, previewView.height / 2f)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                            .setAutoCancelDuration(4, TimeUnit.SECONDS)
                            .build()
                        camera.cameraControl.startFocusAndMetering(action)
                    }

                    // قابلیت فوکوس با لمس هر نقطه از تصویر
                    previewView.setOnTouchListener { _, event ->
                        if (event.action == MotionEvent.ACTION_UP) {
                            val factory = previewView.meteringPointFactory
                            val point = factory.createPoint(event.x, event.y)
                            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            camera.cameraControl.startFocusAndMetering(action)
                        }
                        true
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        },
        modifier = Modifier.fillMaxSize()
    )
}
