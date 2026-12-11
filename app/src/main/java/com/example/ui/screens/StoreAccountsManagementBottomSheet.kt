package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.rememberAdaptiveFieldFontSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.preferences.SellerBankAccount
import com.example.data.preferences.SellerPosDevice
import com.example.data.preferences.SellerProfilePreferences
import com.example.ui.components.PersianFormatters
import com.example.ui.theme.LocalAppColors

private enum class StoreAccountSectionFilter(
    val label: String,
    val tag: String,
    val icon: ImageVector
) {
    ACCOUNT("شماره حساب", "store_accounts_filter_account", Icons.Default.AccountBalance),
    SHABA("شماره شبا", "store_accounts_filter_shaba", Icons.Default.VerifiedUser),
    CARD("شماره کارت", "store_accounts_filter_card", Icons.Default.CreditCard),
    POS("کارتخوان", "store_accounts_filter_pos", Icons.Default.PointOfSale)
}

@Composable
fun StoreAccountsManagementBottomSheet(
    systemBottomInset: Dp = 0.dp,
    onDismiss: () -> Unit,
    onDataChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val effectiveNavBottom = maxOf(systemBottomInset, navBottom, 60.dp)
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val isKeyboardOpen = imeBottom > 0.dp
    val safeBottomPadding = if (isKeyboardOpen) 8.dp else effectiveNavBottom + 12.dp

    var bankAccounts by remember { mutableStateOf(SellerProfilePreferences.getBankAccounts(context)) }
    var posDevices by remember { mutableStateOf(SellerProfilePreferences.getPosDevices(context)) }
    var selectedFilter by remember { mutableStateOf(StoreAccountSectionFilter.ACCOUNT) }

    val accountEntries = remember(bankAccounts) {
        bankAccounts.filter { it.effectiveAccountNumber.isNotBlank() }
    }
    val shabaEntries = remember(bankAccounts) {
        bankAccounts.filter { it.effectiveShabaNumber.isNotBlank() }
    }
    val cardEntries = remember(bankAccounts) {
        bankAccounts.filter { it.effectiveCardNumber.isNotBlank() }
    }

    // Add form states - شماره حساب
    var isAddingAccount by remember { mutableStateOf(false) }
    var accBankName by remember { mutableStateOf("") }
    var accOwner by remember { mutableStateOf("") }
    var accNumber by remember { mutableStateOf("") }

    // Add form states - شماره شبا
    var isAddingShaba by remember { mutableStateOf(false) }
    var shabaBankName by remember { mutableStateOf("") }
    var shabaOwner by remember { mutableStateOf("") }
    var shabaNumber by remember { mutableStateOf("") }

    // Add form states - شماره کارت
    var isAddingCard by remember { mutableStateOf(false) }
    var cardBankName by remember { mutableStateOf("") }
    var cardOwner by remember { mutableStateOf("") }
    var cardNumber by remember { mutableStateOf("") }

    // Add form states - دستگاه کارتخوان
    var isAddingPos by remember { mutableStateOf(false) }
    var posName by remember { mutableStateOf("") }
    var posTerminal by remember { mutableStateOf("") }

    val refreshAccounts = {
        bankAccounts = SellerProfilePreferences.getBankAccounts(context)
        posDevices = SellerProfilePreferences.getPosDevices(context)
        onDataChanged()
    }

    val handleClose: () -> Unit = {
        if (isKeyboardOpen) {
            focusManager.clearFocus()
            keyboardController?.hide()
            Unit
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = handleClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler { handleClose() }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { handleClose() }
                    .statusBarsPadding()
                    .imePadding(),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = safeBottomPadding)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {},
                    shape = RoundedCornerShape(24.dp),
                    color = colors.cardBackground,
                    tonalElevation = 8.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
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
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.primaryAccent.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalance,
                                        contentDescription = null,
                                        tint = colors.primaryAccent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Text(
                                    text = "مدیریت حساب‌ها و کارتخوان‌های فروشگاه",
                                    color = colors.textPrimary,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("close_store_accounts_sheet_btn")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colors.cardBorder.copy(alpha = 0.25f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "بستن پنجره مدیریت حساب‌ها",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = colors.cardBorder, thickness = 1.dp)

                        // Tabs Row (با آیکون اختصاصی برای هر تب)
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(StoreAccountSectionFilter.entries) { filter ->
                                val count = when (filter) {
                                    StoreAccountSectionFilter.ACCOUNT -> accountEntries.size
                                    StoreAccountSectionFilter.SHABA -> shabaEntries.size
                                    StoreAccountSectionFilter.CARD -> cardEntries.size
                                    StoreAccountSectionFilter.POS -> posDevices.size
                                }
                                val sectionAccent = when (filter) {
                                    StoreAccountSectionFilter.ACCOUNT -> colors.primaryAccent
                                    StoreAccountSectionFilter.SHABA -> Color(0xFF0EA5E9)
                                    StoreAccountSectionFilter.CARD -> colors.goldAccent
                                    StoreAccountSectionFilter.POS -> Color(0xFF10B981)
                                }
                                val isSelected = selectedFilter == filter
                                val chipBg = if (isSelected) colors.primaryAccent else colors.cardElevated
                                val chipBorder = if (isSelected) colors.primaryAccent else colors.cardBorder
                                val chipText = if (isSelected) Color.White else colors.textPrimary
                                val iconTint = if (isSelected) Color.White else sectionAccent

                                Surface(
                                    onClick = { selectedFilter = filter },
                                    shape = RoundedCornerShape(14.dp),
                                    color = chipBg,
                                    border = BorderStroke(1.dp, chipBorder),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag(filter.tag)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = filter.icon,
                                            contentDescription = null,
                                            tint = iconTint,
                                            modifier = Modifier.size(17.dp)
                                        )
                                        Text(
                                            text = filter.label,
                                            color = chipText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isSelected) Color.White.copy(alpha = 0.25f)
                                                    else sectionAccent.copy(alpha = 0.14f)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = PersianFormatters.toPersianDigits(count.toString()),
                                                color = if (isSelected) Color.White else sectionAccent,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Body Sections
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // 1. لیست شماره حساب‌های فروشگاه
                            if (selectedFilter == StoreAccountSectionFilter.ACCOUNT) {
                                StoreAccountCategoryCard(
                                    title = "شماره حساب‌های فروشگاه",
                                    subtitle = "مورد استفاده در واریز به حساب و صدور فاکتور رسمی",
                                    icon = Icons.Default.AccountBalance,
                                    accentColor = colors.primaryAccent,
                                    count = accountEntries.size,
                                    addButtonLabel = "افزودن حساب",
                                    isAdding = isAddingAccount,
                                    onToggleAdding = { isAddingAccount = !isAddingAccount },
                                    addButtonTag = "toggle_add_account_btn",
                                    emptyMessage = "هیچ شماره حسابی ثبت نشده است.",
                                    items = accountEntries,
                                    formContent = {
                                        StoreInputField(
                                            value = accBankName,
                                            onValueChange = { accBankName = it },
                                            label = "نام بانک* (مثال: بانک ملت)",
                                            testTag = "add_account_bank_input"
                                        )
                                        StoreInputField(
                                            value = accOwner,
                                            onValueChange = { accOwner = it },
                                            label = "نام صاحب حساب (اختیاری)",
                                            testTag = "add_account_owner_input"
                                        )
                                        StoreInputField(
                                            value = accNumber,
                                            onValueChange = { raw ->
                                                accNumber = PersianFormatters.normalizeToEnglishDigits(raw)
                                                    .filter { it.isDigit() }
                                            },
                                            label = "شماره حساب*",
                                            placeholder = "مثال: ۰۱۰۵-۷۸۴۲-۱۰۰۰",
                                            isLtr = true,
                                            keyboardType = KeyboardType.Number,
                                            visualTransformation = Grouped4VisualTransformation(),
                                            testTag = "add_account_number_input"
                                        )
                                        Button(
                                            onClick = {
                                                val cleanDigits = PersianFormatters.normalizeToEnglishDigits(accNumber)
                                                    .filter { it.isDigit() }
                                                if (accBankName.isNotBlank() && cleanDigits.isNotBlank()) {
                                                    SellerProfilePreferences.addBankAccount(
                                                        context,
                                                        SellerBankAccount(
                                                            bankName = accBankName.trim(),
                                                            accountOwner = accOwner.trim(),
                                                            accountNumber = formatEvery4Groups(cleanDigits),
                                                            entryType = SellerBankAccount.TYPE_ACCOUNT
                                                        )
                                                    )
                                                    accBankName = ""
                                                    accOwner = ""
                                                    accNumber = ""
                                                    isAddingAccount = false
                                                    refreshAccounts()
                                                }
                                            },
                                            enabled = accBankName.isNotBlank() && accNumber.isNotBlank(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("submit_add_account_btn"),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent)
                                        ) {
                                            Text(
                                                text = "ذخیره شماره حساب",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    },
                                    itemContent = { acc ->
                                        StoreEntryRow(
                                            icon = Icons.Default.AccountBalance,
                                            accentColor = colors.primaryAccent,
                                            title = acc.bankAndOwnerTitle,
                                            valueText = PersianFormatters.toPersianDigits(
                                                formatEvery4Groups(acc.effectiveAccountNumber)
                                            ),
                                            isValueLtr = true,
                                            deleteDescription = "حذف شماره حساب",
                                            onDelete = {
                                                SellerProfilePreferences.removeAccountNumberFromBank(context, acc.id)
                                                refreshAccounts()
                                            }
                                        )
                                    }
                                )
                            }

                            // 2. لیست شماره‌های شبا (IBAN) فروشگاه
                            if (selectedFilter == StoreAccountSectionFilter.SHABA) {
                                StoreAccountCategoryCard(
                                    title = "شماره‌های شبا (IBAN) فروشگاه",
                                    subtitle = "برای حواله پایا، ساتنا و نمایش در فاکتور رسمی",
                                    icon = Icons.Default.VerifiedUser,
                                    accentColor = Color(0xFF0EA5E9),
                                    count = shabaEntries.size,
                                    addButtonLabel = "افزودن شبا",
                                    isAdding = isAddingShaba,
                                    onToggleAdding = { isAddingShaba = !isAddingShaba },
                                    addButtonTag = "toggle_add_shaba_btn",
                                    emptyMessage = "هیچ شماره شبایی ثبت نشده است.",
                                    items = shabaEntries,
                                    formContent = {
                                        StoreInputField(
                                            value = shabaBankName,
                                            onValueChange = { shabaBankName = it },
                                            label = "نام بانک* (مثال: بانک سامان)",
                                            testTag = "add_shaba_bank_input"
                                        )
                                        StoreInputField(
                                            value = shabaOwner,
                                            onValueChange = { shabaOwner = it },
                                            label = "نام صاحب حساب (اختیاری)",
                                            testTag = "add_shaba_owner_input"
                                        )
                                        StoreInputField(
                                            value = shabaNumber,
                                            onValueChange = { raw ->
                                                shabaNumber = PersianFormatters.normalizeToEnglishDigits(raw)
                                                    .uppercase()
                                                    .filter { it.isDigit() || it == 'I' || it == 'R' }
                                                    .take(26)
                                            },
                                            label = "شماره شبا (IR...)*",
                                            placeholder = "مثال: IR12-0120-0000-0000-1234-5678-90",
                                            isLtr = true,
                                            visualTransformation = Grouped4VisualTransformation(),
                                            testTag = "add_shaba_number_input"
                                        )
                                        Button(
                                            onClick = {
                                                val raw = PersianFormatters.normalizeToEnglishDigits(shabaNumber)
                                                    .replace(" ", "")
                                                    .replace("-", "")
                                                    .uppercase()
                                                if (shabaBankName.isNotBlank() && raw.isNotBlank()) {
                                                    val normalizedShaba = if (raw.startsWith("IR")) raw else "IR$raw"
                                                    SellerProfilePreferences.addBankAccount(
                                                        context,
                                                        SellerBankAccount(
                                                            bankName = shabaBankName.trim(),
                                                            accountOwner = shabaOwner.trim(),
                                                            shabaNumber = normalizedShaba,
                                                            entryType = SellerBankAccount.TYPE_SHABA
                                                        )
                                                    )
                                                    shabaBankName = ""
                                                    shabaOwner = ""
                                                    shabaNumber = ""
                                                    isAddingShaba = false
                                                    refreshAccounts()
                                                }
                                            },
                                            enabled = shabaBankName.isNotBlank() && shabaNumber.isNotBlank(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("submit_add_shaba_btn"),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                                        ) {
                                            Text(
                                                text = "ذخیره شماره شبا",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    },
                                    itemContent = { acc ->
                                        StoreEntryRow(
                                            icon = Icons.Default.Numbers,
                                            accentColor = Color(0xFF0EA5E9),
                                            title = acc.bankAndOwnerTitle,
                                            valueText = formatEvery4Groups(acc.effectiveShabaNumber.uppercase()),
                                            isValueLtr = true,
                                            deleteDescription = "حذف شماره شبا",
                                            onDelete = {
                                                SellerProfilePreferences.removeShabaNumberFromBank(context, acc.id)
                                                refreshAccounts()
                                            }
                                        )
                                    }
                                )
                            }

                            // 3. لیست شماره‌های کارت فروشگاه
                            if (selectedFilter == StoreAccountSectionFilter.CARD) {
                                StoreAccountCategoryCard(
                                    title = "شماره‌های کارت فروشگاه",
                                    subtitle = "نمایش خودکار در پرداخت «کارت به کارت» فاکتور و بیعانه",
                                    icon = Icons.Default.CreditCard,
                                    accentColor = colors.goldAccent,
                                    count = cardEntries.size,
                                    addButtonLabel = "افزودن کارت",
                                    isAdding = isAddingCard,
                                    onToggleAdding = { isAddingCard = !isAddingCard },
                                    addButtonTag = "toggle_add_card_btn",
                                    emptyMessage = "هیچ شماره کارتی ثبت نشده است.",
                                    items = cardEntries,
                                    formContent = {
                                        StoreInputField(
                                            value = cardBankName,
                                            onValueChange = { cardBankName = it },
                                            label = "نام بانک* (مثال: بانک ملی)",
                                            testTag = "add_card_bank_input"
                                        )
                                        StoreInputField(
                                            value = cardOwner,
                                            onValueChange = { cardOwner = it },
                                            label = "نام صاحب کارت (اختیاری)",
                                            testTag = "add_card_owner_input"
                                        )
                                        StoreInputField(
                                            value = cardNumber,
                                            onValueChange = { raw ->
                                                cardNumber = PersianFormatters.normalizeToEnglishDigits(raw)
                                                    .filter { it.isDigit() }
                                                    .take(16)
                                            },
                                            label = "شماره کارت ۱۶ رقمی*",
                                            placeholder = "مثال: ۶۱۰۴-۳۳۷۸-۰۰۰۰-۰۰۰۰",
                                            isLtr = true,
                                            keyboardType = KeyboardType.Number,
                                            visualTransformation = Grouped4VisualTransformation(),
                                            testTag = "add_card_number_input"
                                        )
                                        Button(
                                            onClick = {
                                                val cleanDigits = PersianFormatters.normalizeToEnglishDigits(cardNumber)
                                                    .filter { it.isDigit() }
                                                    .take(16)
                                                if (cardBankName.isNotBlank() && cleanDigits.isNotBlank()) {
                                                    SellerProfilePreferences.addBankAccount(
                                                        context,
                                                        SellerBankAccount(
                                                            bankName = cardBankName.trim(),
                                                            accountOwner = cardOwner.trim(),
                                                            cardNumber = formatEvery4Groups(cleanDigits),
                                                            entryType = SellerBankAccount.TYPE_CARD
                                                        )
                                                    )
                                                    cardBankName = ""
                                                    cardOwner = ""
                                                    cardNumber = ""
                                                    isAddingCard = false
                                                    refreshAccounts()
                                                }
                                            },
                                            enabled = cardBankName.isNotBlank() && cardNumber.isNotBlank(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("submit_add_card_btn"),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = colors.goldAccent)
                                        ) {
                                            Text(
                                                text = "ذخیره شماره کارت",
                                                color = Color.Black,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    },
                                    itemContent = { acc ->
                                        StoreEntryRow(
                                            icon = Icons.Default.CreditCard,
                                            accentColor = colors.goldAccent,
                                            title = acc.bankAndOwnerTitle,
                                            valueText = PersianFormatters.toPersianDigits(
                                                formatEvery4Groups(acc.effectiveCardNumber)
                                            ),
                                            isValueLtr = true,
                                            deleteDescription = "حذف شماره کارت",
                                            onDelete = {
                                                SellerProfilePreferences.removeCardNumberFromBank(context, acc.id)
                                                refreshAccounts()
                                            }
                                        )
                                    }
                                )
                            }

                            // 4. لیست دستگاه‌های کارتخوان (POS) فروشگاه
                            if (selectedFilter == StoreAccountSectionFilter.POS) {
                                StoreAccountCategoryCard(
                                    title = "دستگاه‌های کارتخوان (POS) فروشگاه",
                                    subtitle = "نمایش خودکار در پرداخت «کارتخوان» فاکتور رسمی و بیعانه",
                                    icon = Icons.Default.PointOfSale,
                                    accentColor = Color(0xFF10B981),
                                    count = posDevices.size,
                                    addButtonLabel = "افزودن کارتخوان",
                                    isAdding = isAddingPos,
                                    onToggleAdding = { isAddingPos = !isAddingPos },
                                    addButtonTag = "toggle_add_pos_btn",
                                    emptyMessage = "هیچ دستگاه کارتخوانی ثبت نشده است.",
                                    items = posDevices,
                                    formContent = {
                                        StoreInputField(
                                            value = posName,
                                            onValueChange = { posName = it },
                                            label = "نام دستگاه کارتخوان* (مثال: کارتخوان بانک ملت)",
                                            testTag = "add_pos_name_input"
                                        )
                                        StoreInputField(
                                            value = posTerminal,
                                            onValueChange = { posTerminal = it },
                                            label = "شماره ترمینال یا سریال (اختیاری)",
                                            placeholder = "مثال: 12345678",
                                            isLtr = true,
                                            keyboardType = KeyboardType.Number,
                                            testTag = "add_pos_terminal_input"
                                        )
                                        Button(
                                            onClick = {
                                                if (posName.isNotBlank()) {
                                                    SellerProfilePreferences.addPosDevice(
                                                        context,
                                                        SellerPosDevice(
                                                            name = posName.trim(),
                                                            terminalNumber = posTerminal.trim()
                                                        )
                                                    )
                                                    posName = ""
                                                    posTerminal = ""
                                                    isAddingPos = false
                                                    refreshAccounts()
                                                }
                                            },
                                            enabled = posName.isNotBlank(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("submit_add_pos_btn"),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                                        ) {
                                            Text(
                                                text = "ذخیره دستگاه کارتخوان",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    },
                                    itemContent = { dev ->
                                        StoreEntryRow(
                                            icon = Icons.Default.PointOfSale,
                                            accentColor = Color(0xFF10B981),
                                            title = dev.name.ifBlank { "دستگاه کارتخوان" },
                                            valueText = if (dev.terminalNumber.isNotBlank()) {
                                                "ترمینال: ${PersianFormatters.toPersianDigits(dev.terminalNumber)}"
                                            } else {
                                                "بدون شماره ترمینال"
                                            },
                                            isValueLtr = false,
                                            deleteDescription = "حذف دستگاه کارتخوان",
                                            onDelete = {
                                                SellerProfilePreferences.removePosDevice(context, dev.id)
                                                refreshAccounts()
                                            }
                                        )
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> StoreAccountCategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    count: Int,
    addButtonLabel: String,
    isAdding: Boolean,
    onToggleAdding: () -> Unit,
    addButtonTag: String,
    emptyMessage: String,
    items: List<T>,
    formContent: @Composable () -> Unit,
    itemContent: @Composable (T) -> Unit
) {
    val colors = LocalAppColors.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.cardElevated),
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = title,
                                color = colors.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accentColor.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = PersianFormatters.toPersianDigits(count.toString()),
                                    color = accentColor,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = subtitle,
                            color = colors.textSecondary,
                            fontSize = 10.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                TextButton(
                    onClick = onToggleAdding,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(addButtonTag)
                ) {
                    Icon(
                        imageVector = if (isAdding) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = accentColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isAdding) "بستن" else addButtonLabel,
                        fontSize = 11.5.sp,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            AnimatedVisibility(visible = isAdding) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.inputBackground)
                        .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    formContent()
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = emptyMessage,
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items.forEach { item ->
                        itemContent(item)
                    }
                }
            }
        }
    }
}

@Composable
private fun StoreEntryRow(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    valueText: String,
    isValueLtr: Boolean,
    deleteDescription: String,
    onDelete: () -> Unit
) {
    val colors = LocalAppColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.inputBackground)
            .border(1.dp, colors.cardBorder, RoundedCornerShape(12.dp))
            .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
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
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = valueText,
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    style = TextStyle(
                        textDirection = if (isValueLtr) TextDirection.Ltr else TextDirection.Rtl
                    )
                )
            }
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = deleteDescription,
                tint = Color(0xFFEF4444).copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun StoreInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    isLtr: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    testTag: String
) {
    val colors = LocalAppColors.current
    val useLtrNow = isLtr && value.isNotEmpty()
    val baseStoreTextStyle = TextStyle(
        color = colors.textPrimary,
        fontSize = 14.sp,
        textDirection = if (useLtrNow) TextDirection.Ltr else TextDirection.Rtl,
        textAlign = if (useLtrNow) TextAlign.Left else TextAlign.Right
    )
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val innerWidthDp = (maxWidth - 32.dp).coerceAtLeast(0.dp)
        val dynamicFontSize = rememberAdaptiveFieldFontSize(
            rawText = value,
            availableWidthDp = innerWidthDp,
            baseStyle = baseStoreTextStyle,
            baseFontSize = 14.sp,
            minFontSize = 9.5.sp,
            fillThresholdFraction = 0.95f,
            visualTransformation = visualTransformation
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            label = {
                Text(
                    text = label,
                    fontSize = 11.5.sp,
                    style = TextStyle(textDirection = TextDirection.Rtl)
                )
            },
            placeholder = if (placeholder.isNotBlank()) {
                {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = placeholder,
                            fontSize = 11.5.sp,
                            modifier = Modifier.fillMaxWidth(),
                            style = TextStyle(
                                textDirection = TextDirection.Rtl,
                                textAlign = TextAlign.Right
                            )
                        )
                    }
                }
            } else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = visualTransformation,
            textStyle = baseStoreTextStyle.copy(fontSize = dynamicFontSize),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primaryAccent,
                unfocusedBorderColor = colors.cardBorder,
                focusedContainerColor = colors.cardBackground,
                unfocusedContainerColor = colors.cardBackground
            ),
            shape = RoundedCornerShape(10.dp)
        )
    }
}

private class Grouped4VisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val sb = StringBuilder()
        for (i in raw.indices) {
            sb.append(raw[i])
            if ((i + 1) % 4 == 0 && i != raw.lastIndex) {
                sb.append('-')
            }
        }
        val transformed = sb.toString()
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped == 0) return 0
                val hyphensBefore = (clamped - 1) / 4
                return (clamped + hyphensBefore).coerceAtMost(transformed.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, transformed.length)
                val fullGroups = clamped / 5
                val rem = (clamped % 5).coerceAtMost(4)
                return (fullGroups * 4 + rem).coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(transformed), offsetMapping)
    }
}

private fun formatEvery4Groups(raw: String): String {
    val clean = raw.trim().replace("-", "").replace(" ", "")
    if (clean.isEmpty()) return ""
    return clean.chunked(4).joinToString("-")
}

