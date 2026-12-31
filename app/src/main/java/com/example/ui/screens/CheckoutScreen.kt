package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Money
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.Categories
import com.example.data.model.Transaction
import com.example.ui.LakuKasirViewModel
import com.example.ui.components.PaymentProofDialog
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldGreenDark
import com.example.ui.theme.EmeraldGreenPrimary
import com.example.ui.theme.StatusDebt
import com.example.util.FormatUtils
import com.example.util.HistoryDateFilter
import com.example.util.ImageUtils
import com.example.util.LakuStrings
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CheckoutScreen(
    viewModel: LakuKasirViewModel,
    lang: String,
    onBack: () -> Unit,
    onSuccess: (Transaction) -> Unit
) {
    val context = LocalContext.current
    val cart by viewModel.cart.collectAsState()
    val discountMode by viewModel.discountMode.collectAsState()
    val manualDiscount by viewModel.manualDiscount.collectAsState()
    val isPpnAuto by viewModel.isPpnAuto.collectAsState()
    val ppnRate by viewModel.ppnRate.collectAsState()
    val manualPpnAmountText by viewModel.manualPpnAmount.collectAsState()
    val selectedPaymentMethod by viewModel.selectedPaymentMethod.collectAsState()
    val cashReceivedText by viewModel.cashReceivedInput.collectAsState()
    val paymentProofUri by viewModel.paymentProofUri.collectAsState()
    val customTxDateUtcMillis by viewModel.customTransactionDateUtcMillis.collectAsState()

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showProofPreviewDialog by remember { mutableStateOf(false) }
    var showTxDatePicker by remember { mutableStateOf(false) }
    var showManualPpnInput by remember(manualPpnAmountText) { mutableStateOf(manualPpnAmountText.isNotBlank()) }

    val isBackdated = remember(customTxDateUtcMillis) {
        !HistoryDateFilter.isSameLocalDayAsNow(customTxDateUtcMillis)
    }
    val txDateDisplayLabel = remember(customTxDateUtcMillis, lang) {
        if (isBackdated && customTxDateUtcMillis != null) {
            HistoryDateFilter.formatLocalDayLabel(customTxDateUtcMillis!!, lang)
        } else {
            "${LakuStrings.get("tx_date_today_prefix", lang)} • ${HistoryDateFilter.formatLocalTimestampDayLabel(System.currentTimeMillis(), lang)}"
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        val tempFile = pendingCameraFile
        if (success && uri != null) {
            val savedPath = ImageUtils.saveImageToInternalStorage(context, uri, "proof", quality = 80)
            if (savedPath != null) {
                ImageUtils.deleteInternalImage(viewModel.paymentProofUri.value)
                viewModel.paymentProofUri.value = savedPath
            }
        }
        try {
            tempFile?.delete()
        } catch (_: Exception) {}
        pendingCameraUri = null
        pendingCameraFile = null
    }

    val launchCameraCapture = {
        val tempPair = ImageUtils.createTempCameraImageUri(context, "proof")
        if (tempPair != null) {
            pendingCameraUri = tempPair.first
            pendingCameraFile = tempPair.second
            takePictureLauncher.launch(tempPair.first)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            Toast.makeText(context, LakuStrings.get("camera_permission_needed", lang), Toast.LENGTH_LONG).show()
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val savedPath = ImageUtils.saveImageToInternalStorage(context, uri, "proof", quality = 80)
            if (savedPath != null) {
                ImageUtils.deleteInternalImage(viewModel.paymentProofUri.value)
                viewModel.paymentProofUri.value = savedPath
            }
        }
    }

    val cartSubtotal = remember(cart) { cart.sumOf { it.subtotal } }
    val discountVal = remember(cartSubtotal, discountMode, manualDiscount) {
        viewModel.calculateDiscountAmount(cartSubtotal, discountMode, manualDiscount)
    }
    val manualPpnVal = remember(manualPpnAmountText) { FormatUtils.parseNumberFromDotted(manualPpnAmountText) }
    val ppnVal = remember(isPpnAuto, ppnRate, manualPpnVal, cartSubtotal, discountVal) {
        when {
            isPpnAuto -> {
                val afterDiscount = maxOf(0.0, cartSubtotal - discountVal)
                afterDiscount * (ppnRate / 100.0)
            }
            manualPpnAmountText.isNotBlank() -> manualPpnVal
            else -> 0.0
        }
    }
    val totalPayable = remember(cartSubtotal, discountVal, ppnVal) {
        maxOf(0.0, (cartSubtotal - discountVal) + ppnVal)
    }

    val cashReceived = remember(cashReceivedText) {
        FormatUtils.parseNumberFromDotted(cashReceivedText)
    }

    val changeAmount = remember(selectedPaymentMethod, cashReceived, totalPayable) {
        if (selectedPaymentMethod == "Tunai" && cashReceived > totalPayable) {
            cashReceived - totalPayable
        } else {
            0.0
        }
    }
    val isCashShort = selectedPaymentMethod == "Tunai" && cashReceived > 0.0 && cashReceived < totalPayable

    val quickAddOptions = remember(FormatUtils.currentCurrencyCode) {
        if (FormatUtils.currentCurrencyCode == "IDR" || FormatUtils.currentCurrencyCode == "VND" || FormatUtils.currentCurrencyCode == "KRW") {
            listOf(10000.0, 20000.0, 50000.0, 100000.0)
        } else if (FormatUtils.currentCurrencyCode == "JPY") {
            listOf(500.0, 1000.0, 5000.0, 10000.0)
        } else {
            listOf(5.0, 10.0, 20.0, 50.0)
        }
    }

    val bg = MaterialTheme.colorScheme.background
    Scaffold(
        containerColor = bg,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0),
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(50.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("checkout_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = LakuStrings.get("back", lang),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = LakuStrings.get("payment", lang),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.processCheckout { savedTx ->
                                onSuccess(savedTx)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("confirm_checkout_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = LakuStrings.get("confirm_view_receipt", lang),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact 1-Row Total Tagihan Banner
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldGreenDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = LakuStrings.get("total_bill", lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.88f),
                            letterSpacing = 0.6.sp
                        )
                        if (discountVal > 0) {
                            Text(
                                text = "${LakuStrings.get("saved_discount", lang)} ${FormatUtils.formatRupiah(discountVal)}",
                                fontSize = 11.sp,
                                color = Color(0xFFFFD54F),
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = FormatUtils.formatRupiah(totalPayable),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            // Compact Transaction Date Selector (for entering missed past-day sales)
            Surface(
                onClick = { showTxDatePicker = true },
                shape = RoundedCornerShape(12.dp),
                color = if (isBackdated) {
                    EmeraldGreenPrimary.copy(alpha = 0.12f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isBackdated) {
                        EmeraldGreenPrimary.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("checkout_tx_date_selector")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = if (isBackdated) 2.dp else 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = LakuStrings.get("tx_date_label", lang),
                            tint = if (isBackdated) EmeraldGreenDark else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = LakuStrings.get("tx_date_label", lang),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isBackdated) EmeraldGreenDark else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isBackdated) {
                                Text(
                                    text = LakuStrings.get("tx_date_backdated_hint", lang),
                                    fontSize = 10.sp,
                                    color = EmeraldGreenDark.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isBackdated) EmeraldGreenPrimary else MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = txDateDisplayLabel,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isBackdated) Color.White else EmeraldGreenDark,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        if (isBackdated) {
                            IconButton(
                                onClick = { viewModel.customTransactionDateUtcMillis.value = null },
                                modifier = Modifier.testTag("checkout_tx_date_reset")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = LakuStrings.get("tx_date_reset_today", lang),
                                    tint = EmeraldGreenDark,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Compact 3 + 2 Payment Methods Grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = LakuStrings.get("payment_method", lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp
                )

                val firstRow = Categories.PAYMENT_METHODS.take(3)
                val secondRow = Categories.PAYMENT_METHODS.drop(3)
                listOf(firstRow, secondRow).forEach { rowMethods ->
                    if (rowMethods.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            rowMethods.forEach { method ->
                                val isSelected = selectedPaymentMethod == method
                                val icon: ImageVector = when (method) {
                                    "Tunai" -> Icons.Default.Money
                                    "Transfer" -> Icons.Default.AccountBalance
                                    "QRIS" -> Icons.Default.QrCode
                                    "Debit/Kredit" -> Icons.Default.CreditCard
                                    "Kasbon" -> Icons.Default.PendingActions
                                    else -> Icons.Default.Money
                                }

                                Surface(
                                    onClick = {
                                        viewModel.selectedPaymentMethod.value = method
                                        if (method == "Tunai" && cashReceivedText.isBlank()) {
                                            viewModel.setExactCash()
                                        }
                                    },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (isSelected) {
                                        if (method == "Kasbon") StatusDebt else EmeraldGreenPrimary
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    tonalElevation = if (isSelected) 3.dp else 1.dp,
                                    shadowElevation = if (isSelected) 2.dp else 0.dp,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) {
                                            if (method == "Kasbon") StatusDebt else EmeraldGreenDark
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .testTag("payment_method_$method")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = LakuStrings.translatePaymentMethod(method, lang),
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact Cash Payment Section (2-column Uang Diterima + Kembalian)
            if (selectedPaymentMethod == "Tunai") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = LakuStrings.get("cash_payment_title", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = EmeraldGreenDark
                            )
                            Surface(
                                onClick = { viewModel.setExactCash() },
                                shape = RoundedCornerShape(9.dp),
                                color = EmeraldGreenPrimary,
                                modifier = Modifier
                                    .heightIn(min = 38.dp)
                                    .testTag("exact_cash_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = LakuStrings.get("exact_cash", lang),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Side-by-side Uang Diterima & Kembalian
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = TextFieldValue(cashReceivedText, TextRange(cashReceivedText.length)),
                                onValueChange = { viewModel.cashReceivedInput.value = FormatUtils.formatInputDotted(it.text) },
                                label = {
                                    Text(
                                        text = LakuStrings.get("cash_received", lang),
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                placeholder = {
                                    Text(
                                        text = FormatUtils.formatNumberWithDots(totalPayable),
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                },
                                prefix = { Text("${FormatUtils.currencySymbol} ", fontWeight = FontWeight.Bold, fontSize = 13.sp) },
                                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1.15f)
                                    .testTag("cash_received_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp)
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isCashShort -> DangerRed.copy(alpha = 0.12f)
                                    changeAmount > 0.0 -> EmeraldGreenPrimary.copy(alpha = 0.14f)
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isCashShort -> DangerRed.copy(alpha = 0.45f)
                                        changeAmount > 0.0 -> EmeraldGreenPrimary.copy(alpha = 0.45f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .weight(0.85f)
                                    .padding(top = 5.dp)
                                    .heightIn(min = 54.dp)
                                    .testTag("change_info_row")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = if (isCashShort) LakuStrings.get("underpaid_warning", lang) else LakuStrings.get("change", lang),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        color = if (isCashShort) DangerRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (isCashShort) {
                                            FormatUtils.formatRupiah(totalPayable - cashReceived)
                                        } else {
                                            FormatUtils.formatRupiah(changeAmount)
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.5.sp,
                                        lineHeight = 18.sp,
                                        color = when {
                                            isCashShort -> DangerRed
                                            changeAmount > 0.0 -> EmeraldGreenDark
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = LakuStrings.get("quick_add", lang),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickAddOptions.forEach { amount ->
                                    val btnText = if (amount >= 1000) "+${(amount / 1000).toInt()}k" else "+${amount.toInt()}"
                                    OutlinedButton(
                                        onClick = { viewModel.addQuickCash(amount) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                        shape = RoundedCornerShape(9.dp)
                                    ) {
                                        Text(
                                            text = btnText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedPaymentMethod == "Transfer" || selectedPaymentMethod == "QRIS") {
                // Compact Payment Proof Card for Transfer / QRIS
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = EmeraldGreenPrimary.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Receipt,
                                    contentDescription = null,
                                    tint = EmeraldGreenPrimary,
                                    modifier = Modifier.padding(7.dp).size(16.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = LakuStrings.get("payment_proof_title", lang),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = EmeraldGreenDark
                                )
                                Text(
                                    text = LakuStrings.get("payment_proof_desc", lang),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!paymentProofUri.isNullOrBlank()) {
                            val proofFile = File(paymentProofUri!!)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(124.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .clickable { showProofPreviewDialog = true }
                                    .testTag("payment_proof_thumbnail")
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(if (proofFile.exists()) proofFile else paymentProofUri)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = LakuStrings.get("payment_proof_dialog_title", lang),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.Black.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ZoomIn,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = LakuStrings.get("view_payment_proof", lang),
                                            color = Color.White,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        launchCameraCapture()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, EmeraldGreenPrimary),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("take_proof_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = EmeraldGreenDark,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = LakuStrings.get("take_photo", lang),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldGreenDark,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Button(
                                onClick = {
                                    galleryPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .testTag("pick_proof_gallery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = LakuStrings.get("pick_gallery", lang),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            if (!paymentProofUri.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        ImageUtils.deleteInternalImage(viewModel.paymentProofUri.value)
                                        viewModel.paymentProofUri.value = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .testTag("remove_proof_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = LakuStrings.get("remove_photo", lang),
                                        tint = DangerRed,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (selectedPaymentMethod == "Kasbon") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusDebt.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(11.dp)) {
                        Text(
                            text = LakuStrings.get("debt_note_title", lang),
                            fontWeight = FontWeight.Bold,
                            color = StatusDebt,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = LakuStrings.get("debt_note_desc", lang),
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Compact PPN Card (1 thin row by default; hides Nominal PPN Manual until expanded/enabled)
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            Text(
                                text = LakuStrings.get("ppn_label", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            if (!isPpnAuto) {
                                Surface(
                                    onClick = { showManualPpnInput = !showManualPpnInput },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (showManualPpnInput || manualPpnVal > 0.0) {
                                        EmeraldGreenPrimary.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (showManualPpnInput || manualPpnVal > 0.0) {
                                            EmeraldGreenPrimary.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier.testTag("toggle_manual_ppn_button")
                                ) {
                                    Text(
                                        text = if (manualPpnVal > 0.0) {
                                            "+ ${FormatUtils.formatRupiah(manualPpnVal)}"
                                        } else {
                                            LakuStrings.get("ppn_mode_manual", lang)
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (showManualPpnInput || manualPpnVal > 0.0) {
                                            EmeraldGreenDark
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            } else {
                                val rateLabel = if (ppnRate % 1.0 == 0.0) "${ppnRate.toInt()}%" else "$ppnRate%"
                                Text(
                                    text = "$rateLabel (+${FormatUtils.formatRupiah(ppnVal)})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EmeraldGreenDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Switch(
                            checked = isPpnAuto,
                            onCheckedChange = { viewModel.isPpnAuto.value = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldGreenPrimary
                            ),
                            modifier = Modifier.testTag("ppn_auto_switch")
                        )
                    }

                    AnimatedVisibility(visible = !isPpnAuto && (showManualPpnInput || manualPpnAmountText.isNotBlank())) {
                        OutlinedTextField(
                            value = TextFieldValue(manualPpnAmountText, TextRange(manualPpnAmountText.length)),
                            onValueChange = { viewModel.manualPpnAmount.value = FormatUtils.formatInputDotted(it.text) },
                            label = { Text(LakuStrings.get("manual_ppn_label", lang), fontSize = 11.5.sp) },
                            prefix = { Text("${FormatUtils.currencySymbol} ", fontSize = 13.sp) },
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.5.sp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            placeholder = { Text("0") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp)
                                .testTag("manual_ppn_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTxDatePicker) {
        val todayUtcMidnight = remember { HistoryDateFilter.localDayToUtcDatePickerMillis() }
        val maxSelectableUtcMillis = remember(todayUtcMidnight) { todayUtcMidnight + 86_399_999L }
        val selectableDates = remember(maxSelectableUtcMillis) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis <= maxSelectableUtcMillis
                }
            }
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = customTxDateUtcMillis ?: todayUtcMidnight,
            selectableDates = selectableDates
        )
        DatePickerDialog(
            onDismissRequest = { showTxDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtc = datePickerState.selectedDateMillis
                        viewModel.customTransactionDateUtcMillis.value =
                            if (pickedUtc == null || HistoryDateFilter.isSameLocalDayAsNow(pickedUtc)) {
                                null
                            } else {
                                pickedUtc
                            }
                        showTxDatePicker = false
                    },
                    modifier = Modifier.testTag("checkout_tx_date_confirm")
                ) {
                    Text(
                        text = LakuStrings.get("tx_date_pick_action", lang),
                        fontWeight = FontWeight.Bold,
                        color = EmeraldGreenDark
                    )
                }
            },
            dismissButton = {
                Row {
                    if (isBackdated) {
                        TextButton(
                            onClick = {
                                viewModel.customTransactionDateUtcMillis.value = null
                                showTxDatePicker = false
                            },
                            modifier = Modifier.testTag("checkout_tx_date_dialog_today")
                        ) {
                            Text(
                                text = LakuStrings.get("tx_date_today_prefix", lang),
                                color = EmeraldGreenPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    TextButton(
                        onClick = { showTxDatePicker = false },
                        modifier = Modifier.testTag("checkout_tx_date_cancel")
                    ) {
                        Text(LakuStrings.get("cancel", lang))
                    }
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    selectedDayContainerColor = EmeraldGreenPrimary,
                    todayDateBorderColor = EmeraldGreenPrimary,
                    todayContentColor = EmeraldGreenDark
                )
            )
        }
    }

    if (showProofPreviewDialog && !paymentProofUri.isNullOrBlank()) {
        PaymentProofDialog(
            proofUri = paymentProofUri!!,
            transactionCode = null,
            paymentMethod = selectedPaymentMethod,
            amountTotal = totalPayable,
            lang = lang,
            onDismiss = { showProofPreviewDialog = false }
        )
    }
}
