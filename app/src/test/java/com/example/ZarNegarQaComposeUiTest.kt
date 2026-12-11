package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.db.CustomerEntity
import com.example.data.db.SalesInvoiceEntity
import com.example.data.model.GoldType
import com.example.data.model.InvoiceGoldItem
import com.example.ui.components.AddManualCustomerCreditDialog
import com.example.ui.components.DatabaseDowngradeGuardScreen
import com.example.ui.components.GlowCalculateButton
import com.example.ui.components.InvoiceReturnAndRefundDialog
import com.example.ui.components.ReturnDispositionScenario
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Automated QA Suite (Part 3):
 * Real Jetpack Compose UI Tests running via ComposeTestRule + Robolectric.
 * Verifies interactive UI flows for calculation button, manual customer credit registration,
 * invoice return disposition dialog, and database downgrade safety guard.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZarNegarQaComposeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun composeUi_databaseDowngradeGuard_displaysVersionsAndInvokesExit() {
        val exited = AtomicBoolean(false)
        composeTestRule.setContent {
            MyApplicationTheme {
                DatabaseDowngradeGuardScreen(
                    onDiskVersion = 38,
                    appVersion = 34,
                    onExitClick = { exited.set(true) }
                )
            }
        }

        composeTestRule.onNodeWithTag("db_downgrade_guard_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("db_downgrade_exit_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertTrue("Clicking exit on DatabaseDowngradeGuardScreen must invoke onExitClick", exited.get())
    }

    @Test
    fun composeUi_glowCalculateButton_isVisibleAndTriggersCallback() {
        val clicked = AtomicBoolean(false)
        composeTestRule.setContent {
            MyApplicationTheme {
                GlowCalculateButton(
                    text = "محاسبه قیمت طلا",
                    onClick = { clicked.set(true) }
                )
            }
        }

        composeTestRule.onNodeWithTag("calculate_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertTrue(clicked.get())
    }

    @Test
    fun composeUi_addManualCustomerCreditDialog_fixedTomanFlowSubmitsExactAmount() {
        val submittedAmount = AtomicLong(0L)
        val submittedMethod = AtomicReference<String>("")
        val customer = CustomerEntity(id = 7L, name = "زهرا تهرانی", phone = "09123456789")

        composeTestRule.setContent {
            MyApplicationTheme {
                AddManualCustomerCreditDialog(
                    customer = customer,
                    default18kPrice = 6_000_000L,
                    onSubmitGoldCredit = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSubmitFixedTomanCredit = { _, amount, method, _, _, _, _ ->
                        submittedAmount.set(amount)
                        submittedMethod.set(method)
                    },
                    onDismiss = {}
                )
            }
        }

        // Switch from default GOLD_WEIGHT tab to FIXED_TOMAN tab
        composeTestRule.onNodeWithTag("manual_credit_mode_toman").performClick()
        composeTestRule.waitForIdle()

        // Enter 2,500,000 Toman and select cash method
        composeTestRule.onNodeWithTag("manual_credit_toman_amount_input")
            .performScrollTo()
            .performTextInput("2500000")
        composeTestRule.onNodeWithTag("manual_credit_method_cash")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        // Submit the manual credit dialog
        composeTestRule.onNodeWithTag("manual_credit_submit_btn").performClick()
        composeTestRule.waitForIdle()

        assertEquals(2_500_000L, submittedAmount.get())
        assertEquals("CASH", submittedMethod.get())
    }

    @Test
    fun composeUi_invoiceReturnAndRefundDialog_selectStoreCreditAndConfirm() {
        val chosenScenario = AtomicReference<ReturnDispositionScenario?>(null)
        val confirmedItemsCount = AtomicLong(0L)

        val items = listOf(
            InvoiceGoldItem(
                id = "ui-item-1",
                barcode = "UI-BC-1",
                title = "گردنبند ظریف",
                goldType = GoldType.GOLD_18K,
                carat = 750,
                grossWeight = 3.0,
                netWeight = 3.0,
                pricePerGram = 6_000_000L,
                finalPrice = 18_000_000L,
                count = 1
            )
        )
        val invoice = SalesInvoiceEntity(
            id = 42L,
            invoiceNumber = "INV-UI-42",
            dateShamsi = "1405/08/15",
            timestamp = 1_700_000_000_000L,
            customerName = "مهدی رضایی",
            customerPhone = "09120009988",
            itemTitle = "گردنبند ظریف",
            goldType = GoldType.GOLD_18K.name,
            carat = 750,
            grossWeight = 3.0,
            stoneDeductionWeight = 0.0,
            netGoldWeight = 3.0,
            pricePerGram = 6_000_000L,
            mesghalPrice = 25_990_000L,
            wagePercent = 0.0,
            wageAmount = 0L,
            profitPercent = 0.0,
            profitAmount = 0L,
            taxPercent = 0.0,
            taxAmount = 0L,
            accessoriesPrice = 0L,
            discountAmount = 0L,
            finalPrice = 18_000_000L,
            paymentMethod = "CASH",
            paidAmount = 18_000_000L,
            remainingAmount = 0L,
            isSettled = true,
            itemsJson = InvoiceGoldItem.listToJson(items),
            invoiceType = "SELL"
        )

        composeTestRule.setContent {
            MyApplicationTheme {
                InvoiceReturnAndRefundDialog(
                    invoice = invoice,
                    onDismiss = {},
                    onConfirm = { returned, _, scenario, _, _ ->
                        chosenScenario.set(scenario)
                        confirmedItemsCount.set(returned.size.toLong())
                    }
                )
            }
        }

        // Select REGISTER_STORE_CREDIT disposition scenario and confirm return
        composeTestRule.onNodeWithTag("scenario_store_credit")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("confirm_return_button")
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(ReturnDispositionScenario.REGISTER_STORE_CREDIT, chosenScenario.get())
        assertEquals(1L, confirmedItemsCount.get())
    }
}
