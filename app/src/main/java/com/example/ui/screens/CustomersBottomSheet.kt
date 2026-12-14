package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.AccountBalanceWallet
import com.example.ui.components.CardNumberVisualTransformation
import com.example.ui.components.AccountNumberVisualTransformation
import com.example.ui.components.ShabaNumberVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.CustomerEntity
import com.example.data.util.CustomerCreditCalculator
import com.example.data.util.CustomerFinancialDossier
import com.example.ui.components.CustomerCreditDossierDialog
import com.example.ui.components.GoldInputField
import com.example.ui.components.PersianFormatters
import com.example.ui.components.UnifiedBackupRestoreModalDialog
import androidx.compose.material.icons.filled.SettingsBackupRestore
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LocalAppColors
import com.example.ui.theme.RubyRed
import com.example.ui.theme.glassBorderBrush
import com.example.ui.viewmodel.GoldCalculatorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersBottomSheet(
    viewModel: GoldCalculatorViewModel,
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit
) {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveBottomInset = if (systemBottomInset > 0.dp) systemBottomInset else if (navBottom > 0.dp) navBottom else 60.dp
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val allCustomers by viewModel.customersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allInvoices by viewModel.salesInvoicesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val allCredits by viewModel.customerCreditsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var searchQuery by remember { mutableStateOf("") }
    var customerFilter by remember { mutableStateOf("ALL") } // "ALL", "ACTIVE_CREDIT", "DEBTOR"

    var showAddCustomerDialog by remember { mutableStateOf(false) }
    var customerToEdit by remember { mutableStateOf<CustomerEntity?>(null) }
    var customerToDelete by remember { mutableStateOf<CustomerEntity?>(null) }
    var customerForDossier by remember { mutableStateOf<CustomerEntity?>(null) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }

    val live18kFallbackPrice = remember(uiState.marketItems, uiState.goldPriceInput, uiState.goldType) {
        CustomerCreditCalculator.resolveToday18kPrice(
            marketItems = uiState.marketItems,
            calculatorGoldPriceInput = uiState.goldPriceInput,
            isCalculatorCoinMode = uiState.goldType == com.example.data.model.GoldType.COIN
        )
    }

    var dossierByCustomerId by remember { mutableStateOf<Map<Long, CustomerFinancialDossier>>(emptyMap()) }
    LaunchedEffect(allCustomers, allCredits, allInvoices, uiState.marketItems, live18kFallbackPrice) {
        dossierByCustomerId = CustomerCreditCalculator.buildAllCustomerDossiersAsync(
            allCustomers = allCustomers,
            allCredits = allCredits,
            allInvoices = allInvoices,
            marketItems = uiState.marketItems,
            fallback18kPrice = live18kFallbackPrice
        )
    }

    val activeCreditCustomerCount = remember(dossierByCustomerId) {
        dossierByCustomerId.values.count { it.activeCreditCount > 0 }
    }
    val debtorCustomerCount = remember(dossierByCustomerId) {
        dossierByCustomerId.values.count { it.totalCustomerDebtRemaining > 0L }
    }

    val filteredCustomers = remember(searchQuery, customerFilter, allCustomers, dossierByCustomerId) {
        allCustomers.filter { cust ->
            val matchesQuery = searchQuery.isBlank() ||
                cust.name.contains(searchQuery, ignoreCase = true) ||
                cust.phone.contains(searchQuery)
            val dossier = dossierByCustomerId[cust.id]
            val matchesFilter = when (customerFilter) {
                "ACTIVE_CREDIT" -> (dossier?.activeCreditCount ?: 0) > 0
                "DEBTOR" -> (dossier?.totalCustomerDebtRemaining ?: 0L) > 0L
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { onDismiss() }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onDismiss() }
                    .statusBarsPadding()
                    .padding(bottom = effectiveBottomInset),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.92f)
                        .border(
                            width = if (colors.isGlass) 1.2.dp else 1.dp,
                            brush = if (colors.isGlass) colors.glassBorderBrush() else SolidColor(colors.cardBorder),
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb clicks */ },
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = colors.cardElevated,
                    tonalElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                            .padding(bottom = 8.dp)
                    ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.cardBackground)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "بستن",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // دکمه پشتیبان‌گیری و بازیابی مشترک فاکتورها و مشتریان
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (colors.isDark) CyanAccent.copy(alpha = 0.22f) else Color(0xFF0284C7).copy(alpha = 0.18f))
                            .border(1.2.dp, CyanAccent.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                            .clickable { showBackupRestoreDialog = true }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SettingsBackupRestore,
                            contentDescription = "پشتیبان‌گیری و بازیابی",
                            tint = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "پشتیبان‌گیری",
                            color = if (colors.isDark) CyanAccent else Color(0xFF0284C7),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "دفترچه مشتریان (${PersianFormatters.toPersianDigits(allCustomers.size.toString())})",
                        color = colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(GoldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

            // Search Bar & Add Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { showAddCustomerDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(GoldPrimary)
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = "افزودن مشتری جدید",
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "جستجوی نام یا شماره همراه مشتری...",
                            color = colors.textSecondary,
                            fontSize = 12.5.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.cardBackground,
                        unfocusedContainerColor = colors.cardBackground,
                        focusedIndicatorColor = GoldPrimary,
                        unfocusedIndicatorColor = colors.cardBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            // Filter Chips for Quick Access to Active Credits & Debtors
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CustomerFilterChip(
                    label = "همه (${PersianFormatters.toPersianDigits(allCustomers.size.toString())})",
                    selected = customerFilter == "ALL",
                    accentColor = GoldPrimary,
                    onClick = { customerFilter = "ALL" },
                    modifier = Modifier.weight(1f)
                )
                CustomerFilterChip(
                    label = "اعتبار فعال (${PersianFormatters.toPersianDigits(activeCreditCustomerCount.toString())})",
                    selected = customerFilter == "ACTIVE_CREDIT",
                    accentColor = CyanAccent,
                    onClick = { customerFilter = "ACTIVE_CREDIT" },
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("customers_filter_active_credit")
                )
                CustomerFilterChip(
                    label = "بدهکار (${PersianFormatters.toPersianDigits(debtorCustomerCount.toString())})",
                    selected = customerFilter == "DEBTOR",
                    accentColor = RubyRed,
                    onClick = { customerFilter = "DEBTOR" },
                    modifier = Modifier.weight(1f)
                )
            }

            // Customer List
            if (filteredCustomers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = colors.textSecondary.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (searchQuery.isNotBlank() || customerFilter != "ALL") {
                                "مشتری با این مشخصات یافت نشد"
                            } else {
                                "هنوز مشتری ثبت نکرده‌اید"
                            },
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "مشتریان هنگام صدور فاکتور یا با دکمه + به صورت خودکار در این لیست ذخیره می‌شوند.",
                            color = colors.textSecondary.copy(alpha = 0.8f),
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 48.dp)
                ) {
                    items(filteredCustomers, key = { it.id }) { customer ->
                        CustomerCardItem(
                            customer = customer,
                            dossier = dossierByCustomerId[customer.id],
                            onCall = {
                                if (customer.phone.isNotBlank()) {
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${customer.phone}"))
                                    context.startActivity(intent)
                                }
                            },
                            onEdit = { customerToEdit = customer },
                            onDelete = { customerToDelete = customer },
                            onOpenDossier = { customerForDossier = customer }
                        )
                    }
                }
            }
        }
    }
}
}
}

    // Add or Edit Customer Dialog
    if (showAddCustomerDialog || customerToEdit != null) {
        val isEditing = customerToEdit != null
        var nameInput by remember { mutableStateOf(customerToEdit?.name ?: "") }
        var phoneInput by remember { mutableStateOf(customerToEdit?.phone ?: "") }
        var phoneError by remember(customerToEdit, showAddCustomerDialog) { mutableStateOf<String?>(null) }

        val existingAccounts = remember(customerToEdit) {
            com.example.data.model.CustomerBankAccount.parseList(customerToEdit?.bankAccountsJson).toMutableList()
        }
        var bankAccounts by remember(customerToEdit) { mutableStateOf(existingAccounts) }

        // Form state for adding/editing a bank account
        var editingAccountIndex by remember { mutableStateOf<Int?>(null) }
        var newBank by remember { mutableStateOf("") }
        var newCard by remember { mutableStateOf("") }
        var newAccountNum by remember { mutableStateOf("") }
        var newShaba by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = {
                showAddCustomerDialog = false
                customerToEdit = null
            },
            title = {
                Text(
                    text = if (isEditing) "ویرایش مشخصات مشتری" else "افزودن مشتری جدید",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 580.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GoldInputField(
                        label = "نام و نام خانوادگی",
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        trailingIcon = Icons.Default.Person,
                        iconTint = GoldLight,
                        visualTransformation = VisualTransformation.None,
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                        modifier = Modifier.fillMaxWidth()
                    )

                    GoldInputField(
                        label = "شماره همراه *",
                        value = phoneInput,
                        onValueChange = {
                            phoneInput = it
                            phoneError = null
                        },
                        trailingIcon = Icons.Default.Call,
                        iconTint = CyanAccent,
                        visualTransformation = VisualTransformation.None,
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone,
                        isError = phoneError != null,
                        errorMessage = phoneError,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "حساب‌های بانکی مشتری (${PersianFormatters.toPersianDigits(bankAccounts.size.toString())}):",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = colors.textPrimary
                        )
                    }

                    if (bankAccounts.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            bankAccounts.forEachIndexed { index, account ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (editingAccountIndex == index) CyanAccent.copy(alpha = 0.12f) else colors.cardBackground)
                                        .border(
                                            width = if (editingAccountIndex == index) 1.5.dp else 1.dp,
                                            color = if (editingAccountIndex == index) CyanAccent else colors.cardBorder,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(account.bankName.ifBlank { "حساب بانکی" }, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = colors.textPrimary)
                                        if (account.cardNumber.isNotBlank()) {
                                            Text("کارت: ${PersianFormatters.toPersianDigits(account.cardNumber)}", fontSize = 11.sp, color = colors.textSecondary)
                                        }
                                        if (account.accountNumber.isNotBlank()) {
                                            Text("حساب: ${PersianFormatters.toPersianDigits(account.accountNumber)}", fontSize = 11.sp, color = colors.textSecondary)
                                        }
                                        if (account.shabaNumber.isNotBlank()) {
                                            Text("شبا: ${PersianFormatters.toPersianDigits(account.shabaNumber)}", fontSize = 11.sp, color = colors.textSecondary)
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                editingAccountIndex = index
                                                newBank = account.bankName
                                                newCard = account.cardNumber
                                                newAccountNum = account.accountNumber
                                                newShaba = account.shabaNumber
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "ویرایش حساب", tint = CyanAccent, modifier = Modifier.size(16.dp))
                                        }

                                        IconButton(
                                            onClick = {
                                                bankAccounts = bankAccounts.toMutableList().apply { removeAt(index) }
                                                if (editingAccountIndex == index) {
                                                    editingAccountIndex = null
                                                    newBank = ""
                                                    newCard = ""
                                                    newAccountNum = ""
                                                    newShaba = ""
                                                }
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "حذف حساب", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // کارت ورود مشخصات حساب / کارت جدید یا ویرایشی
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.inputBackground)
                            .border(1.dp, if (editingAccountIndex != null) CyanAccent else colors.cardBorder, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (editingAccountIndex != null) "ویرایش اطلاعات حساب انتخاب‌شده:" else "افزودن حساب / کارت جدید:",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (editingAccountIndex != null) CyanAccent else colors.textPrimary
                            )
                            if (editingAccountIndex != null) {
                                TextButton(
                                    onClick = {
                                        editingAccountIndex = null
                                        newBank = ""
                                        newCard = ""
                                        newAccountNum = ""
                                        newShaba = ""
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text("انصراف از ویرایش", fontSize = 10.5.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        GoldInputField(
                            label = "نام بانک",
                            value = newBank,
                            onValueChange = { newBank = it },
                            trailingIcon = Icons.Default.AccountBalance,
                            visualTransformation = VisualTransformation.None,
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GoldInputField(
                            label = "شماره کارت (۱۶ رقمی)",
                            value = newCard,
                            onValueChange = { newCard = it },
                            trailingIcon = Icons.Default.CreditCard,
                            visualTransformation = CardNumberVisualTransformation("-"),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GoldInputField(
                            label = "شماره حساب",
                            value = newAccountNum,
                            onValueChange = { newAccountNum = it },
                            trailingIcon = Icons.Default.Tag,
                            visualTransformation = AccountNumberVisualTransformation("-"),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GoldInputField(
                            label = "شماره شبا (IR...)",
                            value = newShaba,
                            onValueChange = { newShaba = it },
                            trailingIcon = Icons.Default.AccountBalanceWallet,
                            visualTransformation = ShabaNumberVisualTransformation("-"),
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // دکمه «افزودن حساب به لیست» / «بروزرسانی اطلاعات حساب» به درخواست کاربر خارج از کارت فعلی و بالای دکمه ذخیره قرار گرفت
                    Button(
                        onClick = {
                            val newAcc = com.example.data.model.CustomerBankAccount(
                                bankName = newBank.trim(),
                                cardNumber = newCard.trim(),
                                accountNumber = newAccountNum.trim(),
                                shabaNumber = newShaba.trim()
                            )
                            if (newAcc.cardNumber.isNotBlank() || newAcc.accountNumber.isNotBlank() || newAcc.shabaNumber.isNotBlank() || newAcc.bankName.isNotBlank()) {
                                bankAccounts = bankAccounts.toMutableList().apply {
                                    if (editingAccountIndex != null && editingAccountIndex!! in indices) {
                                        this[editingAccountIndex!!] = newAcc
                                    } else {
                                        add(newAcc)
                                    }
                                }
                                editingAccountIndex = null
                                newBank = ""
                                newCard = ""
                                newAccountNum = ""
                                newShaba = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (editingAccountIndex != null) EmeraldGlow else CyanAccent,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                    ) {
                        Icon(
                            imageVector = if (editingAccountIndex != null) Icons.Default.Edit else Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (editingAccountIndex != null) "بروزرسانی اطلاعات حساب" else "افزودن حساب به لیست",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanPhone = PersianFormatters.normalizeToEnglishDigits(phoneInput).trim()
                        if (cleanPhone.isBlank() || cleanPhone.none { it.isDigit() }) {
                            phoneError = "وارد کردن شماره موبایل مشتری الزامی است"
                            return@Button
                        }
                        val duplicateExists = allCustomers.any { existing ->
                            existing.id != (customerToEdit?.id ?: -1L) &&
                                PersianFormatters.normalizeToEnglishDigits(existing.phone).trim() == cleanPhone
                        }
                        if (duplicateExists) {
                            phoneError = "مشتری دیگری با این شماره همراه قبلاً ثبت شده است"
                            return@Button
                        }

                        val updatedBankAccountsJson = com.example.data.model.CustomerBankAccount.toJsonArray(bankAccounts)

                        if (isEditing) {
                            val curr = customerToEdit!!
                            viewModel.updateCustomer(
                                curr.copy(
                                    name = nameInput.trim().ifBlank { curr.name },
                                    phone = cleanPhone,
                                    bankAccountsJson = updatedBankAccountsJson
                                )
                            )
                        } else {
                            viewModel.insertCustomer(
                                CustomerEntity(
                                    name = nameInput.trim().ifBlank { "مشتری محترم" },
                                    phone = cleanPhone,
                                    bankAccountsJson = updatedBankAccountsJson
                                )
                            )
                        }
                        showAddCustomerDialog = false
                        customerToEdit = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("ذخیره مشخصات", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddCustomerDialog = false
                        customerToEdit = null
                    }
                ) {
                    Text("انصراف", color = colors.textSecondary)
                }
            },
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(18.dp)
        )
    }

    // Delete Confirmation Dialog
    if (customerToDelete != null) {
        val cust = customerToDelete!!
        val unsettledInvoices = remember(cust, allInvoices) {
            allInvoices.filter {
                !it.isVoided &&
                    !it.isSettled &&
                    it.remainingAmount > 0L &&
                    CustomerCreditCalculator.invoiceBelongsToCustomer(it, cust)
            }
        }
        val activeCreditsCount = remember(cust, allCredits) {
            allCredits.count {
                CustomerCreditCalculator.isCreditCurrentlyActive(it) &&
                    CustomerCreditCalculator.creditBelongsToCustomer(it, cust)
            }
        }
        val isDeletionBlocked = unsettledInvoices.isNotEmpty() || activeCreditsCount > 0

        AlertDialog(
            onDismissRequest = { customerToDelete = null },
            title = {
                Text(
                    text = if (isDeletionBlocked) "امکان حذف مشتری وجود ندارد" else "حذف مشتری",
                    fontWeight = FontWeight.Bold,
                    color = if (isDeletionBlocked) Color(0xFFEF4444) else colors.textPrimary
                )
            },
            text = {
                if (isDeletionBlocked) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (unsettledInvoices.isNotEmpty()) {
                            val sampleNumbers = unsettledInvoices
                                .take(3)
                                .joinToString("، ") { PersianFormatters.toPersianDigits(it.invoiceNumber) }
                            Text(
                                text = "• مشتری «${cust.name}» دارای ${PersianFormatters.toPersianDigits(unsettledInvoices.size.toString())} فاکتور تسویه‌نشده (شماره $sampleNumbers) است و ابتدا باید تسویه یا ابطال شوند.",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp
                            )
                        }
                        if (activeCreditsCount > 0) {
                            Text(
                                text = "• این مشتری دارای ${PersianFormatters.toPersianDigits(activeCreditsCount.toString())} اعتبار خرید یا بیعانه فعال است. ابتدا وارد «پرونده مالی و اعتبار» ایشان شوید و اعتبارهای فعال را در فاکتور جدید مصرف یا با گزینه «تسویه و بستن اعتبار» تعیین تکلیف کنید.",
                                color = colors.textSecondary,
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                } else {
                    Text(
                        text = "آیا از حذف مشتری «${cust.name}» اطمینان دارید؟ سوابق فاکتورهای قبلی حفظ خواهد شد.",
                        color = colors.textSecondary,
                        fontSize = 13.5.sp
                    )
                }
            },
            confirmButton = {
                if (isDeletionBlocked) {
                    TextButton(
                        onClick = { customerToDelete = null },
                        modifier = Modifier.testTag("customer_delete_blocked_ok_btn")
                    ) {
                        Text("متوجه شدم", color = GoldPrimary, fontWeight = FontWeight.Bold)
                    }
                } else {
                    TextButton(
                        onClick = {
                            viewModel.deleteCustomer(cust)
                            customerToDelete = null
                        },
                        modifier = Modifier.testTag("customer_delete_confirm_btn")
                    ) {
                        Text("حذف", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = if (isDeletionBlocked) {
                if (activeCreditsCount > 0) {
                    {
                        TextButton(
                            onClick = {
                                customerToDelete = null
                                customerForDossier = cust
                            },
                            modifier = Modifier.testTag("customer_delete_blocked_open_dossier_btn")
                        ) {
                            Text("باز کردن پرونده مالی", color = Color(0xFF06B6D4), fontWeight = FontWeight.Bold)
                        }
                    }
                } else null
            } else {
                {
                    TextButton(onClick = { customerToDelete = null }) {
                        Text("انصراف", color = colors.textSecondary)
                    }
                }
            },
            containerColor = colors.cardElevated,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // دیالوگ پشتیبان‌گیری و بازیابی یکپارچه (فاکتورها و مشتریان در یک فایل مشترک)
    if (showBackupRestoreDialog) {
        UnifiedBackupRestoreModalDialog(
            viewModel = viewModel,
            allInvoices = allInvoices,
            allCustomers = allCustomers,
            onDismiss = { showBackupRestoreDialog = false }
        )
    }

    // پرونده اختصاصی اعتبار خرید، دریافتی‌ها و پرداختی‌های مشتری
    if (customerForDossier != null) {
        val selectedCustomer = customerForDossier!!
        CustomerCreditDossierDialog(
            customer = selectedCustomer,
            allCredits = allCredits,
            allInvoices = allInvoices,
            marketItems = uiState.marketItems,
            fallback18kPrice = live18kFallbackPrice,
            categories = uiState.inventoryCategories,
            systemBottomInset = systemBottomInset,
            isBuyInvoiceMode = uiState.invoiceMode == com.example.ui.viewmodel.InvoiceMode.BUY,
            currentInvoiceItemsCount = uiState.invoiceGoldItems.size,
            onUpdateCreditNotes = { creditId, newNotes ->
                viewModel.updateCustomerCreditNotes(creditId, newNotes)
            },
            onUseCreditInNewInvoice = { name, phone ->
                viewModel.prepareCustomerForNextInvoice(name, phone)
            },
            onSwitchToSellAndUseCredit = { name, phone ->
                viewModel.switchToSellModeAndPrepareCustomerForNextInvoice(name, phone)
            },
            onAddManualGoldCredit = { originType, itemTitle, goldType, carat, grossWeight, stoneDeduction, wagePercent, profitPercent, taxPercent, accessoriesPrice, discountAmount, base18kPrice, notes, count, coinTypeKey ->
                viewModel.addManualCustomerCredit(
                    customer = selectedCustomer,
                    creditKind = com.example.data.db.CustomerCreditEntity.KIND_GOLD_WEIGHT,
                    originType = originType,
                    itemTitle = itemTitle,
                    goldType = goldType,
                    carat = carat,
                    grossWeight = grossWeight,
                    stoneDeduction = stoneDeduction,
                    wagePercent = wagePercent,
                    profitPercent = profitPercent,
                    taxPercent = taxPercent,
                    accessoriesPrice = accessoriesPrice,
                    discountAmount = discountAmount,
                    base18kPrice = base18kPrice,
                    notes = notes,
                    count = count,
                    coinTypeKey = coinTypeKey
                )
            },
            onAddManualFixedTomanCredit = { originType, fixedAmount, paymentMethod, receiptDateShamsi, paymentTargetInfo, trackingCode, notes ->
                viewModel.addManualCustomerCredit(
                    customer = selectedCustomer,
                    creditKind = com.example.data.db.CustomerCreditEntity.KIND_FIXED_TOMAN,
                    originType = originType,
                    fixedTomanAmount = fixedAmount,
                    manualPaymentMethod = paymentMethod,
                    receiptDateShamsi = receiptDateShamsi,
                    paymentTargetInfo = paymentTargetInfo,
                    trackingCode = trackingCode,
                    notes = notes
                )
            },
            onCancelManualCredit = { creditId ->
                viewModel.cancelManualCustomerCredit(creditId)
            },
            onSettleAndCloseCredit = { creditId, method, notes ->
                viewModel.settleAndCloseCustomerCredit(creditId, method, notes)
            },
            onDismiss = { customerForDossier = null }
        )
    }
}

@Composable
private fun CustomerFilterChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accentColor.copy(alpha = 0.16f) else colors.cardBackground)
            .border(
                width = if (selected) 1.2.dp else 0.8.dp,
                color = if (selected) accentColor else colors.cardBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) accentColor else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun CustomerCardItem(
    customer: CustomerEntity,
    dossier: CustomerFinancialDossier? = null,
    onCall: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenDossier: () -> Unit
) {
    val colors = LocalAppColors.current
    val activeCreditCount = dossier?.activeCreditCount ?: 0
    val hasActiveCredit = activeCreditCount > 0
    val consumedCount = dossier?.consumedCredits?.size ?: 0
    val debtRemaining = dossier?.totalCustomerDebtRemaining ?: 0L

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.cardBackground)
            .border(
                width = if (hasActiveCredit) 1.2.dp else 1.dp,
                color = if (hasActiveCredit) (if (colors.isDark && colors.isGlass) GoldLight.copy(alpha = 0.65f) else CyanAccent.copy(alpha = 0.6f)) else colors.cardBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: Name and Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(GoldPrimary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column {
                        Text(
                            text = customer.name,
                            color = colors.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (customer.phone.isNotBlank()) {
                            Text(
                                text = PersianFormatters.toPersianDigits(customer.phone),
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (customer.phone.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(CyanAccent.copy(alpha = 0.14f))
                                .border(0.8.dp, CyanAccent.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .clickable(onClick = onCall),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "تماس با مشتری",
                                tint = CyanAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(GoldPrimary.copy(alpha = 0.14f))
                            .border(0.8.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onEdit),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "ویرایش",
                            tint = GoldPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.14f))
                            .border(0.8.dp, Color(0xFFEF4444).copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .clickable(onClick = onDelete),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "حذف",
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Active credit / debt highlight strip
            if (hasActiveCredit || consumedCount > 0 || debtRemaining > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (hasActiveCredit && dossier != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CyanAccent.copy(alpha = 0.12f))
                                .border(0.8.dp, CyanAccent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    tint = CyanAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = when {
                                        dossier.activeCreditTotalNetWeight > 0.0001 && dossier.activeFixedTomanTotal > 0L ->
                                            "اعتبار فعال: ${PersianFormatters.formatWeight(dossier.activeCreditTotalNetWeight)} گرم + ثابت"
                                        dossier.activeCreditTotalNetWeight > 0.0001 ->
                                            "اعتبار خرید فعال: ${PersianFormatters.formatWeight(dossier.activeCreditTotalNetWeight)} گرم (${PersianFormatters.toPersianDigits(activeCreditCount.toString())} مورد)"
                                        else ->
                                            "اعتبار ثابت تومانی فعال (${PersianFormatters.toPersianDigits(activeCreditCount.toString())} مورد)"
                                    },
                                    color = CyanAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "≈ ${PersianFormatters.formatCurrency(dossier.activeCreditRevaluedTotal)} ت",
                                color = EmeraldGlow,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    } else if (consumedCount > 0) {
                        Text(
                            text = "سابقه اعتبار خرید تسویه‌شده: ${PersianFormatters.toPersianDigits(consumedCount.toString())} مورد (مانده فعلی: ۰)",
                            color = EmeraldGlow,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (debtRemaining > 0L) {
                        Text(
                            text = "مانده بدهی اقساط: ${PersianFormatters.formatCurrency(debtRemaining)} تومان",
                            color = RubyRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f), thickness = 0.8.dp)

            // Purchase stats & Dedicated Customer Credit & Ledger Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sellCount = dossier?.activeSellInvoicesCount ?: customer.totalPurchasesCount
                val sellAmount = dossier?.totalActiveSalesAmount ?: customer.totalPurchasesAmount
                val buyCount = dossier?.storeBuyInvoicesCount ?: 0
                val buyAmount = dossier?.totalStoreBuyPaid ?: 0L

                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (sellAmount > 0L) {
                            "فروش به مشتری: ${PersianFormatters.toPersianDigits(sellCount.toString())} (${PersianFormatters.formatCurrency(sellAmount)} ت)"
                        } else {
                            "فروش به مشتری: ${PersianFormatters.toPersianDigits(sellCount.toString())} فاکتور"
                        },
                        color = if (sellCount > 0) GoldPrimary else colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (sellCount > 0) FontWeight.Bold else FontWeight.Normal
                    )
                    if (buyCount > 0) {
                        Text(
                            text = "خرید طلا از مشتری: ${PersianFormatters.toPersianDigits(buyCount.toString())} (${PersianFormatters.formatCurrency(buyAmount)} ت)",
                            color = EmeraldGlow,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (hasActiveCredit) CyanAccent.copy(alpha = 0.2f)
                            else GoldPrimary.copy(alpha = 0.14f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (hasActiveCredit) CyanAccent.copy(alpha = 0.7f) else GoldPrimary.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable(onClick = onOpenDossier)
                        .testTag("customer_credit_dossier_btn_${customer.id}")
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "پرونده اعتبار و مالی مشتری",
                        tint = if (hasActiveCredit) CyanAccent else GoldPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "پرونده اعتبار و مالی",
                        color = if (hasActiveCredit) CyanAccent else GoldPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
