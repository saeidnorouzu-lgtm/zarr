package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.util.ProductImageStorage
import com.example.ui.theme.GoldPrimary

/**
 * نمایشگر استاندارد تصویر بندانگشتی (Thumbnail ۱۹۲px) با استفاده از Resolver مرکزی و Coil (PERF-11):
 * - هیچ عملیات دیسک (`exists`, `length`, `lastModified`, `canonicalPath`) روی Main Thread انجام نمی‌شود.
 * - برای تصاویر قدیمی فاقد Thumbnail، تولید تنبل هم‌گراشده (Coalesced) روی Dispatchers.IO انجام می‌شود.
 * - اندازه دکود تصویر در Coil برای بندانگشتی‌ها محدود می‌ماند و با تغییر آیتم در اسکرول سریع لغو می‌شود.
 */
@Composable
fun ProductThumbnailImage(
    imageRef: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    preferThumbnail: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var resolvedModel by remember(imageRef, preferThumbnail) {
        mutableStateOf(ProductImageStorage.peekCachedDisplayModel(imageRef, preferThumbnail))
    }

    LaunchedEffect(imageRef, preferThumbnail) {
        if (imageRef.isBlank()) {
            resolvedModel = null
            return@LaunchedEffect
        }
        val fresh = ProductImageStorage.resolveOrGenerateDisplayModelAsync(
            context = context,
            rawRef = imageRef,
            preferThumbnail = preferThumbnail
        )
        if (fresh != resolvedModel) {
            resolvedModel = fresh
        }
    }

    val clickableModifier = if (onClick != null) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }

    val model = resolvedModel
    if (model == null) {
        Box(modifier = clickableModifier)
        return
    }

    val cacheKey = model.cacheKey
    val request = remember(cacheKey, preferThumbnail) {
        ImageRequest.Builder(context)
            .data(model.file)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .apply {
                if (preferThumbnail) {
                    size(256, 256)
                    precision(Precision.INEXACT)
                } else {
                    size(1024, 1024)
                    precision(Precision.INEXACT)
                }
            }
            .crossfade(true)
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = clickableModifier
    )
}

/**
 * نمایشگر تمام‌صفحه تصویر اصلی کالا (۱۰۲۴px WebP) با قابلیت بزرگ‌نمایی (Pinch-to-Zoom)،
 * دو بار ضربه برای زوم، جابه‌جایی روان تصویر (Pan) و دکمه بازگشت/بستن.
 * تمامی عملیات خواندن فایل و متادیتا خارج از Main Thread (روی Dispatchers.IO) انجام می‌شود.
 */
@Composable
fun ProductImageViewerDialog(
    imageRef: String,
    title: String,
    subtitle: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var resolvedOriginal by remember(imageRef) {
        mutableStateOf(ProductImageStorage.peekCachedDisplayModel(imageRef, preferThumbnail = false))
    }
    var isResolving by remember(imageRef) {
        mutableStateOf(resolvedOriginal == null && imageRef.isNotBlank())
    }

    LaunchedEffect(imageRef) {
        if (imageRef.isBlank()) {
            resolvedOriginal = null
            isResolving = false
            return@LaunchedEffect
        }
        isResolving = resolvedOriginal == null
        val fresh = ProductImageStorage.resolveOriginalModelAsync(context, imageRef)
        resolvedOriginal = fresh
        isResolving = false
    }

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampOffset(rawOffset: Offset, currentScale: Float): Offset {
        if (currentScale <= 1f || containerSize.width == 0 || containerSize.height == 0) {
            return Offset.Zero
        }
        val maxX = (containerSize.width * (currentScale - 1f)) / 2f
        val maxY = (containerSize.height * (currentScale - 1f)) / 2f
        return Offset(
            x = rawOffset.x.coerceIn(-maxX, maxX),
            y = rawOffset.y.coerceIn(-maxY, maxY)
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
                .testTag("product_image_viewer_dialog")
        ) {
            // بخش مرکزی نمایش تصویر با Zoom و Pan
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.2f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 5f)
                            scale = newScale
                            offset = if (newScale > 1f) {
                                clampOffset(offset + pan, newScale)
                            } else {
                                Offset.Zero
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val originalModel = resolvedOriginal
                if (originalModel != null) {
                    val cacheKey = originalModel.cacheKey
                    val request = remember(cacheKey) {
                        ImageRequest.Builder(context)
                            .data(originalModel.file)
                            .memoryCacheKey(cacheKey)
                            .diskCacheKey(cacheKey)
                            .size(1280, 1280)
                            .precision(Precision.INEXACT)
                            .crossfade(true)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = title.ifBlank { "تصویر اصلی کالا" },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 72.dp)
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                            .testTag("product_image_viewer_image")
                    )
                } else if (isResolving) {
                    CircularProgressIndicator(color = GoldPrimary)
                } else {
                    Text(
                        text = "فایل تصویر اصلی این کالا در حافظه دستگاه موجود نیست.",
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // نوار بالا: دکمه بستن، ریست زوم و عنوان کالا
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .testTag("product_image_viewer_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن پیش‌نمایش تصویر",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    if (scale > 1.05f) {
                        IconButton(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(GoldPrimary.copy(alpha = 0.22f))
                                .testTag("product_image_viewer_reset")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "بازنشانی بزرگ‌نمایی",
                                tint = GoldPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    if (title.isNotBlank()) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = GoldPrimary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // نوار راهنمای پایین
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ZoomIn,
                    contentDescription = null,
                    tint = GoldPrimary,
                    modifier = Modifier.size(16.dp)
                )
                val zoomPercent = PersianFormatters.toPersianDigits("${(scale * 100).toInt()}٪")
                Text(
                    text = "بزرگ‌نمایی: $zoomPercent  •  با دو انگشت یا دو بار ضربه زوم کنید",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp
                )
            }
        }
    }
}
