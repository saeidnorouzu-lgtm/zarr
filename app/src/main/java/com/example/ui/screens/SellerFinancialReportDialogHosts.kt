package com.example.ui.screens

import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.GoldType
import com.example.data.util.CustomerCreditCalculator
import com.example.ui.components.GoldBalanceAndProfitModalDialog
import com.example.ui.viewmodel.GoldCalculatorViewModel
import java.util.concurrent.atomic.AtomicInteger

/**
 * شمارنده‌های سبک صرفاً جهت تست چرخه حیات (Lifecycle) و اطمینان از توقف کامل
 * Collectorهای دیالوگ‌های «ترازنامه» و «آمار فروش» پس از بستن دیالوگ.
 */
@VisibleForTesting
internal object SellerReportDialogTelemetry {
    val activeGoldBalanceHostCollectors = AtomicInteger(0)
    val goldBalanceHostStartCount = AtomicInteger(0)
    val activeSalesReportHostCollectors = AtomicInteger(0)
    val salesReportHostStartCount = AtomicInteger(0)

    fun reset() {
        activeGoldBalanceHostCollectors.set(0)
        goldBalanceHostStartCount.set(0)
        activeSalesReportHostCollectors.set(0)
        salesReportHostStartCount.set(0)
    }
}

/**
 * میزبان سبک و مشترک دیالوگ «آمار فروش» برای استفاده در هر دو مسیر:
 * ۱) باز کردن مستقیم از منوی عمودی Landscape فروشنده در HomeScreen
 * ۲) مسیر قبلی از داخل صفحه «فاکتورها» (SellerInvoicesBottomSheet)
 *
 * تنها Flowهای موردنیاز گزارش فروش (فاکتورها و اعتبار مشتریان) را در بازه باز بودن دیالوگ
 * collect می‌کند و هیچ کوئری Pagination یا TabCounts صفحه فاکتورها را اجرا نمی‌کند.
 */
@Composable
internal fun SalesReportDialogHost(
    viewModel: GoldCalculatorViewModel,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    DisposableEffect(Unit) {
        SellerReportDialogTelemetry.salesReportHostStartCount.incrementAndGet()
        SellerReportDialogTelemetry.activeSalesReportHostCollectors.incrementAndGet()
        onDispose {
            SellerReportDialogTelemetry.activeSalesReportHostCollectors.decrementAndGet()
        }
    }

    val reportAllInvoices by viewModel.salesInvoicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val reportAllCredits by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    SalesReportModalDialog(
        allInvoices = reportAllInvoices,
        allCustomerCredits = reportAllCredits,
        systemBottomInset = systemBottomInset,
        onDismiss = onDismiss
    )
}

/**
 * میزبان سبک و مشترک دیالوگ «ترازنامه و سود و زیان» برای استفاده در هر دو مسیر:
 * ۱) باز کردن مستقیم از منوی عمودی Landscape فروشنده در HomeScreen
 * ۲) مسیر قبلی از داخل صفحه «فاکتورها» (SellerInvoicesBottomSheet)
 *
 * تنها Flowهای موردنیاز ترازنامه را در زمان باز بودن دیالوگ collect می‌کند و نرخ مرجع
 * طلای ۱۸ عیار را دقیقاً با همان الگوریتم CustomerCreditCalculator.resolveToday18kPrice
 * محاسبه می‌نماید.
 */
@Composable
internal fun GoldBalanceDialogHost(
    viewModel: GoldCalculatorViewModel,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    DisposableEffect(Unit) {
        SellerReportDialogTelemetry.goldBalanceHostStartCount.incrementAndGet()
        SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.incrementAndGet()
        onDispose {
            SellerReportDialogTelemetry.activeGoldBalanceHostCollectors.decrementAndGet()
        }
    }

    val marketState by viewModel.marketDashboardUiState.collectAsStateWithLifecycle()
    val calcInputState by viewModel.calcInputUiState.collectAsStateWithLifecycle()
    val live18kMarketPrice = remember(
        marketState.marketItems,
        calcInputState.goldPriceInput,
        calcInputState.goldType
    ) {
        CustomerCreditCalculator.resolveToday18kPrice(
            marketItems = marketState.marketItems,
            calculatorGoldPriceInput = calcInputState.goldPriceInput,
            isCalculatorCoinMode = calcInputState.goldType == GoldType.COIN
        )
    }

    val balanceAllInvoices by viewModel.salesInvoicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val balanceAllMeltBatches by viewModel.meltBatchesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val balanceAllInventory by viewModel.inventoryFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val balanceAllCredits by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    GoldBalanceAndProfitModalDialog(
        allInvoices = balanceAllInvoices,
        allMeltBatches = balanceAllMeltBatches,
        allInventory = balanceAllInventory,
        allCustomerCredits = balanceAllCredits,
        fallback18kMarketPrice = live18kMarketPrice,
        systemBottomInset = systemBottomInset,
        onDismiss = onDismiss
    )
}
