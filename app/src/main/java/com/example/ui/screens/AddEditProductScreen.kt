package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.rounded.Add
import com.example.ui.components.BarcodeScannerDialog
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.Categories
import com.example.data.model.CurrencyCatalog
import com.example.data.model.Product
import com.example.ui.components.CurrencySelectionDialog
import com.example.ui.theme.EmeraldGreenDark
import com.example.ui.theme.EmeraldGreenPrimary
import com.example.util.FormatUtils
import com.example.util.LakuStrings
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditProductScreen(
    productToEdit: Product?,
    lang: String,
    customCategories: List<String> = emptyList(),
    customUnits: List<String> = emptyList(),
    showSupplierSection: Boolean = true,
    onAddCustomCategory: (String) -> String = { it.trim() },
    onAddCustomUnit: (String) -> String = { it.trim() },
    onToggleSupplierSection: ((Boolean) -> Unit)? = null,
    onBack: () -> Unit,
    onCurrencyChanged: ((String) -> Unit)? = null,
    onSave: (
        id: Long,
        name: String,
        category: String,
        unit: String,
        barcode: String,
        costPrice: Double,
        sellingPrice: Double,
        stock: Double,
        isUnlimitedStock: Boolean,
        minStockAlert: Double,
        supplierName: String,
        supplierPhone: String,
        imageUri: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val isEdit = productToEdit != null

    var name by remember { mutableStateOf(productToEdit?.name ?: "") }
    var category by remember { mutableStateOf(productToEdit?.category ?: Categories.ALL_CATEGORIES.first()) }
    var unit by remember { mutableStateOf(productToEdit?.unit ?: "pcs") }
    var barcode by remember { mutableStateOf(productToEdit?.barcode ?: "") }
    val initialCostFormatted = remember(productToEdit) {
        if (productToEdit != null && productToEdit.costPrice > 0) FormatUtils.formatNumberWithDots(productToEdit.costPrice) else ""
    }
    val initialSellFormatted = remember(productToEdit) {
        if (productToEdit != null && productToEdit.sellingPrice > 0) FormatUtils.formatNumberWithDots(productToEdit.sellingPrice) else ""
    }
    var costPriceField by remember {
        mutableStateOf(TextFieldValue(initialCostFormatted, TextRange(initialCostFormatted.length)))
    }
    var sellingPriceField by remember {
        mutableStateOf(TextFieldValue(initialSellFormatted, TextRange(initialSellFormatted.length)))
    }
    var stockText by remember { mutableStateOf(if (productToEdit != null) (if (productToEdit.stock % 1.0 == 0.0) productToEdit.stock.toInt().toString() else productToEdit.stock.toString()) else "10") }
    var isUnlimitedStock by remember { mutableStateOf(productToEdit?.isUnlimitedStock ?: false) }
    var minStockAlertText by remember { mutableStateOf(if (productToEdit != null) productToEdit.minStockAlert.toInt().toString() else "5") }
    var supplierName by remember { mutableStateOf(productToEdit?.supplierName ?: "") }
    var supplierPhone by remember { mutableStateOf(productToEdit?.supplierPhone ?: "") }
    var imageUri by remember { mutableStateOf(productToEdit?.imageUri) }

    var categoryDropdownExpanded by remember { mutableStateOf(false) }
    var unitDropdownExpanded by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var showAddUnitDialog by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var localShowSupplierSection by remember(showSupplierSection) { mutableStateOf(showSupplierSection) }

    val availableCategories = remember(customCategories, category) {
        Categories.mergeWithCustomCategories(customCategories, category)
    }
    val availableUnits = remember(customUnits, unit) {
        Categories.mergeWithCustomUnits(customUnits, unit)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val permanentPath = com.example.util.ImageUtils.saveImageToInternalStorage(context, uri, "prod")
            if (permanentPath != null) {
                imageUri = permanentPath
            }
        }
    }

    val onPerformSave = {
        if (name.isBlank()) {
            errorMessage = LakuStrings.get("product_name_required", lang)
        } else {
            val sellingPrice = FormatUtils.parseNumberFromDotted(sellingPriceField.text)
            val costPrice = FormatUtils.parseNumberFromDotted(costPriceField.text)
            val stock = stockText.toDoubleOrNull() ?: 0.0
            val minAlert = minStockAlertText.toDoubleOrNull() ?: 5.0

            onSave(
                productToEdit?.id ?: 0L,
                name,
                category,
                unit,
                barcode,
                costPrice,
                sellingPrice,
                stock,
                isUnlimitedStock,
                minAlert,
                supplierName,
                supplierPhone,
                imageUri
            )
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
                        text = if (isEdit) LakuStrings.get("edit_product", lang) else LakuStrings.get("add_product", lang),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("add_product_back_button")) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = LakuStrings.get("back", lang))
                    }
                },
                actions = {
                    Button(
                        onClick = onPerformSave,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("save_product_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = LakuStrings.get("save", lang),
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 14.sp
                        )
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
                .background(bg)
                .verticalScroll(rememberScrollState())
                .background(bg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Upload Foto Produk Section
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val resolvedImage = remember(imageUri) {
                        com.example.util.ImageUtils.resolveImageModel(imageUri)
                    }
                    if (resolvedImage != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(resolvedImage)
                                .crossfade(true)
                                .build(),
                            contentDescription = LakuStrings.get("upload_product_photo", lang),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp),
                            shape = CircleShape,
                            color = EmeraldGreenPrimary
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = LakuStrings.get("upload_product_photo", lang),
                                tint = Color.White,
                                modifier = Modifier.padding(8.dp).size(20.dp)
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = LakuStrings.get("upload_product_photo", lang),
                                tint = EmeraldGreenPrimary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = LakuStrings.get("upload_product_photo", lang),
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldGreenDark,
                                fontSize = 14.sp
                            )
                            Text(
                                text = LakuStrings.get("tap_choose_gallery", lang),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Nama Produk
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; errorMessage = null },
                label = { Text(LakuStrings.get("product_name", lang)) },
                placeholder = { Text(LakuStrings.get("product_name_placeholder", lang)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("product_name_input"),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            // Kategori dan Satuan (Berdampingan)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Kategori Dropdown
                ExposedDropdownMenuBox(
                    expanded = categoryDropdownExpanded,
                    onExpandedChange = { categoryDropdownExpanded = !categoryDropdownExpanded },
                    modifier = Modifier.weight(1.35f)
                ) {
                    OutlinedTextField(
                        value = LakuStrings.translateCategory(category, lang),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        maxLines = 1,
                        textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                        label = {
                            Text(
                                text = LakuStrings.get("category", lang),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("category_dropdown"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = categoryDropdownExpanded,
                        onDismissRequest = { categoryDropdownExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 0.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.heightIn(max = 260.dp)
                    ) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = EmeraldGreenPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = LakuStrings.get("add_custom_category_option", lang),
                                    color = EmeraldGreenDark,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                categoryDropdownExpanded = false
                                showAddCategoryDialog = true
                            },
                            modifier = Modifier.testTag("add_custom_category_option")
                        )
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        availableCategories.forEach { cat ->
                            DropdownMenuItem(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                text = {
                                    Text(
                                        text = LakuStrings.translateCategory(cat, lang),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (cat == category) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    category = cat
                                    categoryDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Satuan Dropdown (Di samping Kategori)
                ExposedDropdownMenuBox(
                    expanded = unitDropdownExpanded,
                    onExpandedChange = { unitDropdownExpanded = !unitDropdownExpanded },
                    modifier = Modifier.weight(0.85f)
                ) {
                    OutlinedTextField(
                        value = LakuStrings.translateUnit(unit, lang),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        maxLines = 1,
                        textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                        label = {
                            Text(
                                text = LakuStrings.get("unit", lang),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitDropdownExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("unit_dropdown"),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = unitDropdownExpanded,
                        onDismissRequest = { unitDropdownExpanded = false },
                        matchTextFieldWidth = false,
                        containerColor = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 0.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .widthIn(min = 196.dp)
                            .heightIn(max = 260.dp)
                    ) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = EmeraldGreenPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            text = {
                                Text(
                                    text = LakuStrings.get("add_custom_unit_option", lang),
                                    color = EmeraldGreenDark,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            onClick = {
                                unitDropdownExpanded = false
                                showAddUnitDialog = true
                            },
                            modifier = Modifier.testTag("add_custom_unit_option")
                        )
                        HorizontalDivider(
                            thickness = 0.8.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        availableUnits.forEach { u ->
                            DropdownMenuItem(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                text = {
                                    Text(
                                        text = LakuStrings.translateUnit(u, lang),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (u == unit) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    unit = u
                                    unitDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Kode / Barcode Produk dengan Tombol Scan Kamera & Buat Otomatis
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text(LakuStrings.get("barcode", lang)) },
                    placeholder = { Text("899123456789 / KODE-01") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("barcode_input"),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                // Tombol Scan Barcode Pakai Kamera
                Surface(
                    onClick = { showBarcodeScanner = true },
                    shape = RoundedCornerShape(12.dp),
                    color = EmeraldGreenPrimary,
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("add_product_scan_barcode_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = LakuStrings.get("scan_barcode_title", lang),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Tombol Buat Barcode Otomatis
                IconButton(
                    onClick = {
                        val randomCode = "BRC-" + (100000..999999).random().toString()
                        barcode = randomCode
                    },
                    modifier = Modifier
                        .size(54.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = LakuStrings.get("generate_barcode", lang),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Pilihan Mata Uang untuk Harga Modal / HPP & Harga Jual
            val activeCurrency = remember(FormatUtils.currentCurrencyCode) {
                CurrencyCatalog.getCurrency(FormatUtils.currentCurrencyCode)
            }

            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Text(
                                text = activeCurrency.flag,
                                fontSize = 22.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${activeCurrency.name} (${activeCurrency.symbol})",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldGreenDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = { showCurrencyDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Language,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = LakuStrings.get("change_country", lang),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Quick Currency Selection Chips (Asia Tenggara, Asia, Dolar, Eropa, Rusia, Afrika)
                    val quickCurrencies = listOf(
                        "IDR" to "🇮🇩 IDR (Rp)",
                        "MYR" to "🇲🇾 MYR (RM)",
                        "SGD" to "🇸🇬 SGD (S$)",
                        "THB" to "🇹🇭 THB (฿)",
                        "PHP" to "🇵🇭 PHP (₱)",
                        "VND" to "🇻🇳 VND (₫)",
                        "USD" to "🇺🇸 USD ($)",
                        "JPY" to "🇯🇵 JPY (¥)",
                        "KRW" to "🇰🇷 KRW (₩)",
                        "CNY" to "🇨🇳 CNY (¥)",
                        "SAR" to "🇸🇦 SAR",
                        "AED" to "🇦🇪 AED",
                        "EUR" to "🇪🇺 EUR (€)",
                        "GBP" to "🇬🇧 GBP (£)",
                        "RUB" to "🇷🇺 RUB (₽)",
                        "ZAR" to "🇿🇦 ZAR (R)",
                        "EGP" to "🇪🇬 EGP (E£)",
                        "NGN" to "🇳🇬 NGN (₦)"
                    )

                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(quickCurrencies) { (code, label) ->
                            val isSelected = FormatUtils.currentCurrencyCode.equals(code, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    FormatUtils.currentCurrencyCode = code
                                    onCurrencyChanged?.invoke(code)
                                    val curr = CurrencyCatalog.getCurrency(code)
                                    Toast.makeText(context, "${LakuStrings.get("currency_changed_toast", lang)} ${curr.name} (${curr.symbol})", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text(label, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldGreenPrimary,
                                    selectedLabelColor = Color.White
                                ),
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }
            }

            // Harga Modal / HPP & Harga Jual (Berdampingan)
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactWidth = maxWidth < 400.dp
                val costLabel = if (isCompactWidth && (lang == "id" || lang == "en")) {
                    LakuStrings.get("cost_price_short", lang)
                } else {
                    LakuStrings.get("cost_price", lang)
                }
                val priceLabelFontSize = if (isCompactWidth) 12.sp else 13.sp

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = costPriceField,
                        onValueChange = { newVal ->
                            val formatted = FormatUtils.formatInputDotted(newVal.text)
                            costPriceField = TextFieldValue(formatted, TextRange(formatted.length))
                        },
                        label = {
                            Text(
                                text = costLabel,
                                fontSize = priceLabelFontSize,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        prefix = { Text("${FormatUtils.currencySymbol} ", fontWeight = FontWeight.SemiBold) },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cost_price_input"),
                        singleLine = true,
                        maxLines = 1,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = sellingPriceField,
                        onValueChange = { newVal ->
                            val formatted = FormatUtils.formatInputDotted(newVal.text)
                            sellingPriceField = TextFieldValue(formatted, TextRange(formatted.length))
                        },
                        label = {
                            Text(
                                text = LakuStrings.get("selling_price", lang),
                                fontSize = priceLabelFontSize,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        prefix = { Text("${FormatUtils.currencySymbol} ", fontWeight = FontWeight.SemiBold) },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("selling_price_input"),
                        singleLine = true,
                        maxLines = 1,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            // Indikator Keuntungan / Margin Laba Otomatis dengan Mata Uang Terpilih
            val costVal = FormatUtils.parseNumberFromDotted(costPriceField.text)
            val sellVal = FormatUtils.parseNumberFromDotted(sellingPriceField.text)
            val profitVal = sellVal - costVal
            val profitPercent = if (costVal > 0.0) ((profitVal / costVal) * 100.0) else 0.0

            if (sellVal > 0.0 || costVal > 0.0) {
                val isProfit = profitVal >= 0
                val accentColor = if (isProfit) EmeraldGreenDark else Color(0xFFDC2626)
                val badgeBg = if (isProfit) EmeraldGreenPrimary.copy(alpha = 0.16f) else Color(0xFFDC2626).copy(alpha = 0.15f)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isProfit) EmeraldGreenPrimary.copy(alpha = 0.1f) else Color(0xFFDC2626).copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, (if (isProfit) EmeraldGreenPrimary else Color(0xFFDC2626)).copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = (if (isProfit) LakuStrings.get("est_profit_margin", lang) else LakuStrings.get("loss_warning", lang)).trimEnd(':'),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = FormatUtils.formatCurrency(profitVal),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = accentColor,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = "${if (isProfit) "+" else ""}${String.format(java.util.Locale.US, "%.1f", profitPercent)}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Stok Barang (Pilihan Ketik & Unlimited) & Batas Peringatan Stok Menipis
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = LakuStrings.get("stock_unlimited", lang),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = LakuStrings.get("stock_unlimited_desc", lang),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isUnlimitedStock,
                            onCheckedChange = { isUnlimitedStock = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldGreenPrimary
                            ),
                            modifier = Modifier.testTag("unlimited_stock_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = if (isUnlimitedStock) "∞" else stockText,
                            onValueChange = { stockText = it },
                            enabled = !isUnlimitedStock,
                            label = { Text(LakuStrings.get("stock", lang)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stock_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        OutlinedTextField(
                            value = minStockAlertText,
                            onValueChange = { minStockAlertText = it.filter { ch -> ch.isDigit() } },
                            enabled = !isUnlimitedStock,
                            label = { Text(LakuStrings.get("min_stock_alert", lang)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("min_stock_alert_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            // Info Supplier (Nama Supplier & Nomor WhatsApp yang bisa langsung dihubungi)
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Text(
                                text = LakuStrings.get("supplier_info_title", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = EmeraldGreenDark
                            )
                            if (!localShowSupplierSection) {
                                Text(
                                    text = LakuStrings.get("supplier_section_hidden_hint", lang),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = localShowSupplierSection,
                            onCheckedChange = { checked ->
                                localShowSupplierSection = checked
                                onToggleSupplierSection?.invoke(checked)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldGreenPrimary
                            ),
                            modifier = Modifier.testTag("toggle_supplier_section_switch")
                        )
                    }

                    AnimatedVisibility(visible = localShowSupplierSection) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = supplierName,
                                onValueChange = { supplierName = it },
                                label = { Text(LakuStrings.get("supplier_name", lang)) },
                                placeholder = { Text(LakuStrings.get("supplier_name_placeholder", lang)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("supplier_name_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = supplierPhone,
                                onValueChange = { supplierPhone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == '-' || ch == ' ' } },
                                label = { Text(LakuStrings.get("supplier_phone", lang)) },
                                placeholder = { Text("081234567890") },
                                supportingText = {
                                    Text(
                                        text = LakuStrings.get("whatsapp_auto_format_hint", lang),
                                        fontSize = 11.sp
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                trailingIcon = {
                                    if (supplierPhone.isNotBlank()) {
                                        IconButton(
                                            onClick = {
                                                val normalized = FormatUtils.normalizeWhatsAppPhone(supplierPhone)
                                                if (normalized.length < 7) {
                                                    Toast.makeText(
                                                        context,
                                                        LakuStrings.get("whatsapp_invalid", lang),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                } else {
                                                    supplierPhone = normalized
                                                    FormatUtils.openWhatsApp(
                                                        context,
                                                        normalized,
                                                        "Halo ${supplierName.ifBlank { "Supplier" }}, kami dari toko ingin menanyakan pesanan stok barang."
                                                    )
                                                }
                                            },
                                            modifier = Modifier.testTag("test_supplier_whatsapp_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Call,
                                                contentDescription = LakuStrings.get("open_whatsapp", lang),
                                                tint = Color(0xFF25D366)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("supplier_phone_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )

                            if (supplierPhone.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        val normalized = FormatUtils.normalizeWhatsAppPhone(supplierPhone)
                                        if (normalized.length < 7) {
                                            Toast.makeText(
                                                context,
                                                LakuStrings.get("whatsapp_invalid", lang),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            supplierPhone = normalized
                                            FormatUtils.openWhatsApp(
                                                context,
                                                normalized,
                                                "Halo ${supplierName.ifBlank { "Supplier" }}, kami dari toko ingin menanyakan pesanan stok barang."
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Call,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = LakuStrings.get("open_whatsapp", lang),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Simpan Button
            Button(
                onClick = onPerformSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_product_button"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isEdit) LakuStrings.get("save_changes", lang) else LakuStrings.get("add_to_catalog", lang),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showCurrencyDialog) {
        CurrencySelectionDialog(
            activeCode = FormatUtils.currentCurrencyCode,
            lang = lang,
            onSelect = { curr ->
                FormatUtils.currentCurrencyCode = curr.code
                onCurrencyChanged?.invoke(curr.code)
                showCurrencyDialog = false
                Toast.makeText(context, "${LakuStrings.get("currency_changed_toast", lang)} ${curr.name} (${curr.symbol})", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showCurrencyDialog = false }
        )
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            lang = lang,
            onDismiss = { showBarcodeScanner = false },
            onBarcodeScanned = { scannedCode ->
                barcode = scannedCode.trim()
                showBarcodeScanner = false
                Toast.makeText(context, "${LakuStrings.get("barcode_scanned_toast", lang)} $scannedCode", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAddCategoryDialog) {
        CustomOptionInputDialog(
            title = LakuStrings.get("add_custom_category_title", lang),
            label = LakuStrings.get("add_custom_category_label", lang),
            placeholder = LakuStrings.get("add_custom_category_placeholder", lang),
            emptyError = LakuStrings.get("custom_value_empty_error", lang),
            saveLabel = LakuStrings.get("save", lang),
            cancelLabel = LakuStrings.get("cancel", lang),
            inputTag = "custom_category_dialog_input",
            saveTag = "custom_category_dialog_save",
            cancelTag = "custom_category_dialog_cancel",
            onDismiss = { showAddCategoryDialog = false },
            onSave = { rawName ->
                val savedCategory = onAddCustomCategory(rawName)
                category = savedCategory
                showAddCategoryDialog = false
                Toast.makeText(
                    context,
                    "${LakuStrings.get("custom_category_saved_toast", lang)} $savedCategory",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showAddUnitDialog) {
        CustomOptionInputDialog(
            title = LakuStrings.get("add_custom_unit_title", lang),
            label = LakuStrings.get("add_custom_unit_label", lang),
            placeholder = LakuStrings.get("add_custom_unit_placeholder", lang),
            emptyError = LakuStrings.get("custom_value_empty_error", lang),
            saveLabel = LakuStrings.get("save", lang),
            cancelLabel = LakuStrings.get("cancel", lang),
            inputTag = "custom_unit_dialog_input",
            saveTag = "custom_unit_dialog_save",
            cancelTag = "custom_unit_dialog_cancel",
            onDismiss = { showAddUnitDialog = false },
            onSave = { rawName ->
                val savedUnit = onAddCustomUnit(rawName)
                unit = savedUnit
                showAddUnitDialog = false
                Toast.makeText(
                    context,
                    "${LakuStrings.get("custom_unit_saved_toast", lang)} $savedUnit",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }
}

@Composable
private fun CustomOptionInputDialog(
    title: String,
    label: String,
    placeholder: String,
    emptyError: String,
    saveLabel: String,
    cancelLabel: String,
    inputTag: String,
    saveTag: String,
    cancelTag: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var inputValue by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = {
                        inputValue = it
                        inputError = null
                    },
                    label = { Text(label) },
                    placeholder = { Text(placeholder) },
                    isError = inputError != null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(inputTag)
                )
                if (inputError != null) {
                    Text(
                        text = inputError!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = inputValue.trim()
                    if (trimmed.isEmpty()) {
                        inputError = emptyError
                    } else {
                        onSave(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                modifier = Modifier.testTag(saveTag)
            ) {
                Text(saveLabel, color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(cancelTag)
            ) {
                Text(cancelLabel)
            }
        }
    )
}
