package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var showProofPreviewDialog by remember { mutableStateOf(false) }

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
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = LakuStrings.get("payment", lang),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("checkout_back_button")) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = LakuStrings.get("back", lang))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .background(bg)
                .verticalScroll(rememberScrollState())
                .background(bg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Total Card Highlight
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = EmeraldGreenDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = LakuStrings.get("total_bill", lang),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.85f),
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = FormatUtils.formatRupiah(totalPayable),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    if (discountVal > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${LakuStrings.get("saved_discount", lang)} ${FormatUtils.formatRupiah(discountVal)}",
                            fontSize = 12.sp,
                            color = Color(0xFFFFD54F),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Payment Methods
            Text(
                text = LakuStrings.get("payment_method", lang),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Categories.PAYMENT_METHODS.chunked(2).forEach { rowMethods ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    if (method == "Kasbon") StatusDebt else EmeraldGreenPrimary
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                tonalElevation = if (isSelected) 4.dp else 1.dp,
                                shadowElevation = if (isSelected) 3.dp else 0.dp,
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
                                    .height(50.dp)
                                    .testTag("payment_method_$method")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = LakuStrings.translatePaymentMethod(method, lang),
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp,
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

            // Cash Payment Section
            if (selectedPaymentMethod == "Tunai") {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = LakuStrings.get("cash_payment_title", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = EmeraldGreenDark
                            )
                            Surface(
                                onClick = { viewModel.setExactCash() },
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldGreenPrimary,
                                modifier = Modifier.testTag("exact_cash_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(LakuStrings.get("exact_cash", lang), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = TextFieldValue(cashReceivedText, TextRange(cashReceivedText.length)),
                            onValueChange = { viewModel.cashReceivedInput.value = FormatUtils.formatInputDotted(it.text) },
                            label = { Text(LakuStrings.get("cash_received", lang)) },
                            placeholder = { Text("${LakuStrings.get("example_prefix", lang)} ${FormatUtils.formatNumberWithDots(totalPayable)}") },
                            prefix = { Text("${FormatUtils.currencySymbol} ", fontWeight = FontWeight.Bold) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cash_received_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        Text(
                            text = LakuStrings.get("quick_add", lang),
                            fontSize = 11.sp,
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
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = btnText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = when {
                                isCashShort -> DangerRed.copy(alpha = 0.12f)
                                changeAmount > 0.0 -> EmeraldGreenPrimary.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isCashShort -> DangerRed.copy(alpha = 0.4f)
                                    changeAmount > 0.0 -> EmeraldGreenPrimary.copy(alpha = 0.4f)
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("change_info_row")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = if (isCashShort) LakuStrings.get("underpaid_warning", lang) else LakuStrings.get("change", lang),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = if (isCashShort) DangerRed else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = if (isCashShort) {
                                        FormatUtils.formatRupiah(totalPayable - cashReceived)
                                    } else {
                                        FormatUtils.formatRupiah(changeAmount)
                                    },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 22.sp,
                                    color = when {
                                        isCashShort -> DangerRed
                                        changeAmount > 0.0 -> EmeraldGreenDark
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (selectedPaymentMethod == "Transfer" || selectedPaymentMethod == "QRIS") {
                // Payment Proof Card for Transfer / QRIS
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = EmeraldGreenPrimary.copy(alpha = 0.14f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Receipt,
                                    contentDescription = null,
                                    tint = EmeraldGreenPrimary,
                                    modifier = Modifier.padding(8.dp).size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = LakuStrings.get("payment_proof_title", lang),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = EmeraldGreenDark
                                )
                                Text(
                                    text = LakuStrings.get("payment_proof_desc", lang),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 15.sp
                                )
                            }
                        }

                        if (!paymentProofUri.isNullOrBlank()) {
                            val proofFile = File(paymentProofUri!!)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(175.dp)
                                    .clip(RoundedCornerShape(12.dp))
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
                                        .padding(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ZoomIn,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = LakuStrings.get("view_payment_proof", lang),
                                            color = Color.White,
                                            fontSize = 11.sp,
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
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("take_proof_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = EmeraldGreenDark,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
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
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("pick_proof_gallery_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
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
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .height(42.dp)
                                        .testTag("remove_proof_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = LakuStrings.get("remove_photo", lang),
                                        tint = DangerRed,
                                        modifier = Modifier.size(18.dp)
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
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = LakuStrings.get("debt_note_title", lang),
                            fontWeight = FontWeight.Bold,
                            color = StatusDebt,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = LakuStrings.get("debt_note_desc", lang),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Tax / PPN Section
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = LakuStrings.get("ppn_full_title", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = LakuStrings.get("ppn_full_desc", lang),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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

                    if (isPpnAuto) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val rateLabel = if (ppnRate % 1.0 == 0.0) "${ppnRate.toInt()}%" else "$ppnRate%"
                            Text(
                                text = "${LakuStrings.get("ppn_rate_prefix", lang)} $rateLabel",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "+ ${FormatUtils.formatRupiah(ppnVal)}",
                                fontWeight = FontWeight.Bold,
                                color = EmeraldGreenDark,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = TextFieldValue(manualPpnAmountText, TextRange(manualPpnAmountText.length)),
                            onValueChange = { viewModel.manualPpnAmount.value = FormatUtils.formatInputDotted(it.text) },
                            label = { Text(LakuStrings.get("manual_ppn_label", lang)) },
                            prefix = { Text("${FormatUtils.currencySymbol} ") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            placeholder = { Text("0") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }

            // Confirm Checkout Button
            Button(
                onClick = {
                    viewModel.processCheckout { savedTx ->
                        onSuccess(savedTx)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_checkout_button")
            ) {
                Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = LakuStrings.get("confirm_view_receipt", lang),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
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
