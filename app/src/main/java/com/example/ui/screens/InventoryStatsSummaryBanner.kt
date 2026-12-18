package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.util.InventoryValuationResult
import com.example.data.util.InventoryValuationStatus
import com.example.data.util.InventoryValuationUtil
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.AppColors
import com.example.ui.theme.LocalAppColors
import java.util.TimeZone

private val BannerGoldPrimary = Color(0xFFD4AF37)
private val BannerEmeraldGlow = Color(0xFF10B981)
private val BannerAmberWarn = Color(0xFFF59E0B)

/**
 * روبان فشرده آمار کلیدی موجودی انبار و نمایش شفاف وضعیت ارزش‌گذاری تخمینی (INV-02).
 *
 * - ردیف اول: تعداد موجود و وزن خالص (با فضای کافی در تمام عرض‌های موبایل).
 * - ردیف دوم تمام‌عرض: عنوان و مبلغ ارزش‌گذاری (از بریدگی یا فشردگی مبالغ میلیاردی و عنوان «ارزش اقلام قیمت‌گذاری‌شده»
 *   در عرض‌های باریک موبایل کاملاً جلوگیری می‌کند).
 * - در حالت آفلاین/قدیمی (STALE)، تاریخ و ساعت واقعی آخرین قیمت ذخیره‌شده نمایش داده می‌شود.
 * - در حالت ناقص (PARTIAL)، پیام دقیق تعداد اقلام/واحدهای بدون قیمت نمایش داده می‌شود.
 * - در حالت نبود قیمت معتبر برای انبار غیرخالی (UNAVAILABLE)، هرگز عدد ۰ به‌عنوان ارزش واقعی نمایش داده نمی‌شود.
 */
@Composable
fun InventoryStatsSummaryBanner(
    availableCount: Int,
    availableWeight: Double,
    valuation: InventoryValuationResult,
    colors: AppColors = LocalAppColors.current,
    timeZone: TimeZone = TimeZone.getDefault()
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("inventory_stats_summary_card"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // ردیف ۱: تعداد موجود و وزن خالص
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("موجود:", fontSize = 10.5.sp, color = colors.textSecondary)
                Text(
                    "${PersianFormatters.toPersianDigits(availableCount.toString())} عدد",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = BannerEmeraldGlow
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(colors.cardBorder)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("وزن خالص:", fontSize = 10.5.sp, color = colors.textSecondary)
                Text(
                    "${PersianFormatters.formatWeight(availableWeight)}g",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = BannerGoldPrimary
                )
            }
        }

        HorizontalDivider(
            thickness = 0.6.dp,
            color = colors.cardBorder.copy(alpha = 0.7f)
        )

        // ردیف ۲ تمام‌عرض: عنوان با weight(1f) و مبلغ بدون weight (اولویت اندازه‌گیری با مبلغ تا در موبایل باریک هرگز بریده نشود)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inventory_valuation_value_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (valuation.status) {
                InventoryValuationStatus.LOADING -> {
                    Text(
                        InventoryValuationUtil.LABEL_ESTIMATED_VALUE,
                        fontSize = 10.5.sp,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_valuation_label_text")
                    )
                    Text(
                        InventoryValuationUtil.MESSAGE_LOADING,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("inventory_valuation_value_text")
                    )
                }
                InventoryValuationStatus.EMPTY_INVENTORY -> {
                    Text(
                        InventoryValuationUtil.LABEL_ESTIMATED_VALUE,
                        fontSize = 10.5.sp,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_valuation_label_text")
                    )
                    Text(
                        "${PersianFormatters.formatCurrency(0L)} ت",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("inventory_valuation_value_text")
                    )
                }
                InventoryValuationStatus.COMPLETE -> {
                    Text(
                        InventoryValuationUtil.LABEL_ESTIMATED_VALUE,
                        fontSize = 10.5.sp,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_valuation_label_text")
                    )
                    Text(
                        "${PersianFormatters.formatCurrency(valuation.totalValueToman ?: 0L)} ت",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("inventory_valuation_value_text")
                    )
                }
                InventoryValuationStatus.PARTIAL -> {
                    Text(
                        InventoryValuationUtil.LABEL_PARTIAL_VALUE,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = BannerAmberWarn,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_valuation_label_text")
                    )
                    Text(
                        "${PersianFormatters.formatCurrency(valuation.totalValueToman ?: 0L)} ت",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("inventory_valuation_value_text")
                    )
                }
                InventoryValuationStatus.UNAVAILABLE -> {
                    Text(
                        InventoryValuationUtil.LABEL_ESTIMATED_VALUE,
                        fontSize = 10.5.sp,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inventory_valuation_label_text")
                    )
                    Text(
                        "نامشخص",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BannerAmberWarn,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("inventory_valuation_value_text")
                    )
                }
            }
        }

        if (valuation.status == InventoryValuationStatus.UNAVAILABLE) {
            Text(
                text = InventoryValuationUtil.MESSAGE_UNAVAILABLE,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = BannerAmberWarn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inventory_valuation_unavailable_notice")
            )
        }

        if (valuation.status == InventoryValuationStatus.PARTIAL) {
            val partialWarning = remember(valuation) {
                InventoryValuationUtil.formatPartialValuationWarning(valuation)
            }
            Text(
                text = partialWarning,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = BannerAmberWarn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inventory_valuation_partial_notice")
            )
        }

        if (valuation.usesStalePrice && valuation.hasPricedValue) {
            val staleNotice = remember(valuation, timeZone) {
                InventoryValuationUtil.formatStaleNotice(valuation, timeZone)
            }
            Text(
                text = staleNotice,
                fontSize = 9.5.sp,
                color = colors.textSecondary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inventory_valuation_stale_notice")
            )
        }
    }
}
