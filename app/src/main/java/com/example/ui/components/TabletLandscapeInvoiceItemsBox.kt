package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.frostedGlassCard

/**
 * Prevents a weighted child inside an IntrinsicSize.Min Row/Column from inflating
 * the parent's intrinsic height while still letting it fill the remaining height
 * allocated during the actual measure pass.
 */
fun Modifier.ignoreIntrinsicHeight(): Modifier = this.then(IgnoreIntrinsicHeightModifier)

private object IgnoreIntrinsicHeightModifier : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int
    ): Int = 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int
    ): Int = 0
}

/**
 * نمایش اقلام ثبت‌شده در فاکتور فروش/خرید داخل کارت «نتایج محاسبه»
 * صرفاً برای تبلت در حالت افقی (Landscape) بالای دکمه‌های جزئیات و صدور فاکتور،
 * بدون افزایش ارتفاع کارت نتایج محاسبه و بدون تغییر در دیتابیس.
 */
@Composable
fun TabletLandscapeInvoiceItemsBox(
    invoiceGoldItems: List<InvoiceGoldItem>,
    isBuyMode: Boolean,
    onRemoveItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val outerShape = remember { RoundedCornerShape(14.dp) }
    val itemShape = remember { RoundedCornerShape(10.dp) }
    val summaryShape = remember { RoundedCornerShape(8.dp) }
    val itemsScrollState = rememberScrollState()

    val accentColor = if (isBuyMode) {
        if (colors.isDark) EmeraldGlow else Color(0xFF059669)
    } else {
        GoldPrimary
    }
    val priceColor = if (colors.isDark) EmeraldGlow else Color(0xFF047857)
    val itemRowBg = if (colors.isGlass) {
        if (colors.isDark) Color(0x281E293B) else Color(0xB8FFFFFF)
    } else {
        colors.cardElevated
    }

    val netGoldWeight = remember(invoiceGoldItems) {
        invoiceGoldItems.sumOf { it.netWeight }
    }
    val totalFinalPrice = remember(invoiceGoldItems) {
        invoiceGoldItems.sumOf { it.finalPrice }
    }
    val multiStdCoinCount = remember(invoiceGoldItems) {
        invoiceGoldItems.filter {
            it.goldType == GoldType.COIN && it.netWeight <= 0.0001 && !it.title.contains("پارسیان")
        }.sumOf { it.count.coerceAtLeast(1) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tablet_landscape_invoice_items_box")
            .frostedGlassCard(
                colors = colors,
                shape = outerShape,
                borderWidth = 1.dp,
                isInnerCard = true
            )
            .clip(outerShape)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // هدر بخش اقلام فاکتور
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ShoppingCart,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isBuyMode) {
                            "اقلام فاکتور خرید (${PersianFormatters.toPersianDigits(invoiceGoldItems.size.toString())} قلم)"
                        } else {
                            "اقلام فاکتور فروش (${PersianFormatters.toPersianDigits(invoiceGoldItems.size.toString())} قلم)"
                        },
                        color = colors.textPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (invoiceGoldItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ShoppingCart,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.45f),
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isBuyMode) {
                                "هنوز قلمی در فاکتور خرید ثبت نشده است"
                            } else {
                                "هنوز قلمی در فاکتور فروش ثبت نشده است"
                            },
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // لیست اسکرول‌پذیر اقلام داخل ارتفاع ثابت کارت
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(itemsScrollState),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    invoiceGoldItems.forEachIndexed { index, item ->
                        val isItemStdCoin = item.isStandardCoinItem()
                        val itemSerials = item.resolvedSerialList()
                        val assaySuffix = if (item.assayNumber.isNotBlank()) {
                            " | شماره انگ: ${PersianFormatters.toPersianDigits(item.assayNumber)}"
                        } else ""
                        val countPrefix = if (!isItemStdCoin && item.count > 1) {
                            "تعداد: ${PersianFormatters.toPersianDigits(item.count.toString())} عدد | "
                        } else ""

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tablet_invoice_item_row_$index")
                                .clip(itemShape)
                                .background(itemRowBg)
                                .border(1.dp, colors.cardBorder, itemShape)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = PersianFormatters.toPersianDigits((index + 1).toString()),
                                        color = accentColor,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = item.title + if (item.barcode.isBlank() && itemSerials.isEmpty()) " (بدون بارکد)" else "",
                                        color = colors.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isItemStdCoin) {
                                            "تعداد: ${PersianFormatters.toPersianDigits(item.count.coerceAtLeast(1).toString())} عدد | عیار: ${PersianFormatters.toPersianDigits(item.carat.toString())}"
                                        } else {
                                            "${countPrefix}وزن: ${PersianFormatters.formatWeight(item.netWeight)} گرم | عیار: ${PersianFormatters.toPersianDigits(item.carat.toString())}$assaySuffix"
                                        },
                                        color = colors.textSecondary,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (itemSerials.isNotEmpty()) {
                                        val serialLabel = if (itemSerials.size > 1) {
                                            "سریال‌ها (${PersianFormatters.toPersianDigits(itemSerials.size.toString())}): ${itemSerials.joinToString("، ")}"
                                        } else {
                                            "بارکد/سریال: ${itemSerials.first()}"
                                        }
                                        Text(
                                            text = serialLabel,
                                            color = GoldPrimary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (item.description.isNotBlank()) {
                                        Text(
                                            text = "توضیح: ${item.description}",
                                            color = colors.textSecondary,
                                            fontSize = 9.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${PersianFormatters.formatCurrency(item.finalPrice)} ت",
                                    color = priceColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                                IconButton(
                                    onClick = { onRemoveItem(item.id) },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("tablet_invoice_item_delete_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "حذف این قلم طلا",
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // خلاصه سرجمع اقلام (دقیقاً مشابه صدور فاکتور رسمی)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(summaryShape)
                        .background(accentColor.copy(alpha = 0.11f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            netGoldWeight > 0.0001 && multiStdCoinCount > 0 ->
                                "وزن: ${PersianFormatters.formatWeight(netGoldWeight)} گ | ${PersianFormatters.toPersianDigits(multiStdCoinCount.toString())} سکه"
                            multiStdCoinCount > 0 ->
                                "مجموع تعداد: ${PersianFormatters.toPersianDigits(multiStdCoinCount.toString())} عدد سکه"
                            else ->
                                "مجموع وزن: ${PersianFormatters.formatWeight(netGoldWeight)} گرم"
                        },
                        color = colors.textPrimary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "جمع کل: ${PersianFormatters.formatCurrency(totalFinalPrice)} ت",
                        color = accentColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
