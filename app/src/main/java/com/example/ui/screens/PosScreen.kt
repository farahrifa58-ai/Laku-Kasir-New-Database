package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.Categories
import com.example.data.model.Product
import com.example.data.model.StoreProfile
import com.example.ui.CartItem
import com.example.ui.LakuKasirViewModel
import com.example.ui.Screen
import com.example.ui.components.AppBottomBar
import com.example.ui.components.AppTopBar
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.CompactSearchBar
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldGreenDark
import com.example.ui.theme.EmeraldGreenPrimary
import com.example.ui.theme.WarningYellow
import com.example.util.FormatUtils
import com.example.util.ImageUtils
import com.example.util.LakuStrings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    viewModel: LakuKasirViewModel,
    storeProfile: StoreProfile,
    onNavigate: (Screen) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCheckout: () -> Unit
) {
    val context = LocalContext.current
    val lang = storeProfile.language
    val products by viewModel.filteredPosProducts.collectAsState()
    val allProductsCount by viewModel.allProducts.collectAsState()
    val customCategories by viewModel.customCategories.collectAsState()
    val cart by viewModel.cart.collectAsState()
    val searchQuery by viewModel.posSearchQuery.collectAsState()
    val selectedCategory by viewModel.posSelectedCategory.collectAsState()

    val isProLicense by viewModel.isProLicense.collectAsState()
    val allTransactions by viewModel.allTransactions.collectAsState()
    val trialLimitDialogMessage by viewModel.trialLimitDialogMessage.collectAsState()
    val showActivationDialog by viewModel.showActivationDialog.collectAsState()

    var showCartSheet by remember { mutableStateOf(false) }
    var productForKgDialog by remember { mutableStateOf<Product?>(null) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var isReorderMode by remember { mutableStateOf(false) }

    val categoriesList = remember(customCategories, allProductsCount) {
        listOf("Semua") + Categories.mergeWithCustomCategories(
            customCategories + allProductsCount.map { it.category }
        )
    }

    val isOwnerMode = storeProfile.userMode != "kasir"
    val canManageProducts = isOwnerMode || storeProfile.kasirShowProducts

    val bg = MaterialTheme.colorScheme.background
    Scaffold(
        containerColor = bg,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            AppTopBar(
                title = LakuStrings.get("app_title", lang),
                storeProfile = storeProfile,
                onSettingsClick = onOpenSettings,
                onLicenseBadgeClick = { viewModel.openActivationDialog() }
            )
        },
        bottomBar = {
            AppBottomBar(
                currentScreen = Screen.POS,
                cartItemCount = cart.size,
                lang = lang,
                onNavigate = onNavigate,
                showProducts = canManageProducts,
                showExpenses = isOwnerMode || storeProfile.kasirShowExpenses,
                showDashboard = isOwnerMode || storeProfile.kasirShowDashboard
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(innerPadding)
                .background(bg)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bg)
                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 0.dp)
            ) {

                // Search Bar with Barcode Scanner & Reorder Toggle Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactSearchBar(
                        value = searchQuery,
                        onValueChange = { viewModel.posSearchQuery.value = it },
                        placeholder = LakuStrings.get("search_product_barcode", lang),
                        searchContentDescription = LakuStrings.get("search", lang),
                        clearContentDescription = LakuStrings.get("clear", lang),
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("pos_search_input")
                    )

                    Surface(
                        onClick = { showBarcodeScanner = true },
                        shape = RoundedCornerShape(11.dp),
                        color = EmeraldGreenPrimary,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("pos_scan_barcode_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = LakuStrings.get("scan_barcode_title", lang),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (isOwnerMode && products.size > 1) {
                        Surface(
                            onClick = { isReorderMode = !isReorderMode },
                            shape = RoundedCornerShape(11.dp),
                            color = if (isReorderMode) EmeraldGreenDark else EmeraldGreenPrimary.copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                if (isReorderMode) EmeraldGreenDark else EmeraldGreenPrimary.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("pos_reorder_toggle_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isReorderMode) Icons.Default.Check else Icons.Default.SwapVert,
                                    contentDescription = LakuStrings.get("reorder_products_btn", lang),
                                    tint = if (isReorderMode) Color.White else EmeraldGreenDark,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                // Compact Category Filter Pills (exact 30.dp height avoids M3 48.dp vertical padding bloat)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 0.dp)
                ) {
                    items(categoriesList) { cat ->
                        val isSelected = cat.equals(selectedCategory, ignoreCase = true)
                        val displayCat = LakuStrings.translateCategory(cat, lang)
                        Surface(
                            onClick = { viewModel.posSelectedCategory.value = cat },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) EmeraldGreenPrimary else MaterialTheme.colorScheme.surface,
                            border = if (isSelected) null else BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = displayCat,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (isReorderMode && isOwnerMode && products.size > 1) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldGreenPrimary.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = LakuStrings.get("reorder_banner_hint", lang),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EmeraldGreenDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Surface(
                                onClick = { isReorderMode = false },
                                shape = RoundedCornerShape(8.dp),
                                color = EmeraldGreenPrimary,
                                modifier = Modifier.testTag("pos_reorder_done_button")
                            ) {
                                Text(
                                    text = LakuStrings.get("reorder_done_btn", lang),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                // Product Catalog List or Empty State
                if (allProductsCount.isEmpty()) {
                    // Empty Catalog State: User requested new users add products manually
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldGreenPrimary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Inventory,
                                        contentDescription = null,
                                        tint = EmeraldGreenPrimary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = LakuStrings.get("no_products", lang),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = EmeraldGreenDark
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = LakuStrings.get("no_products_desc", lang),
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (canManageProducts) {
                                    Spacer(modifier = Modifier.height(20.dp))
                                    Button(
                                        onClick = {
                                            viewModel.productToEdit.value = null
                                            onNavigate(Screen.ADD_EDIT_PRODUCT)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pos_empty_add_product_button")
                                    ) {
                                        Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(LakuStrings.get("add_product_btn", lang), fontWeight = FontWeight.Bold, color = Color.White)
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.loadDemoSampleProducts { added ->
                                                val msg = if (added > 0) {
                                                    LakuStrings.get("cafe_samples_loaded_toast", lang)
                                                } else {
                                                    LakuStrings.get("cafe_samples_already_loaded", lang)
                                                }
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldGreenDark),
                                        border = BorderStroke(1.dp, EmeraldGreenPrimary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pos_load_demo_products_button")
                                    ) {
                                        Icon(Icons.Default.Stars, contentDescription = null, tint = Color(0xFFF57C00), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(LakuStrings.get("load_demo_products", lang), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else if (products.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = LakuStrings.get("no_matching_products", lang),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = if (cart.isNotEmpty() && !isReorderMode) 72.dp else 8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(bg)
                    ) {
                        gridItemsIndexed(products, key = { _, it -> it.id }) { index, product ->
                            PosProductCard(
                                product = product,
                                positionNumber = index + 1,
                                totalCount = products.size,
                                isReorderMode = isReorderMode && isOwnerMode,
                                cartQuantity = cart.firstOrNull { it.product.id == product.id }?.quantity ?: 0.0,
                                lang = lang,
                                onMoveEarlier = {
                                    viewModel.moveProductPosition(product, products, -1)
                                },
                                onMoveLater = {
                                    viewModel.moveProductPosition(product, products, 1)
                                },
                                onAddClick = {
                                    if (!product.isUnlimitedStock && product.stock <= 0.0) {
                                        Toast.makeText(context, LakuStrings.get("stock_limit_reached", lang), Toast.LENGTH_SHORT).show()
                                    } else if (product.unit.equals("kg", ignoreCase = true)) {
                                        productForKgDialog = product
                                    } else {
                                        val added = viewModel.addToCart(product, 1.0)
                                        if (!added) {
                                            Toast.makeText(context, LakuStrings.get("stock_limit_reached", lang), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                onIncrement = {
                                    val added = viewModel.addToCart(product, 1.0)
                                    if (!added) {
                                        Toast.makeText(context, LakuStrings.get("stock_limit_reached", lang), Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onDecrement = {
                                    val currentQty = cart.firstOrNull { it.product.id == product.id }?.quantity ?: 0.0
                                    viewModel.updateCartQuantity(product.id, currentQty - 1.0)
                                }
                            )
                        }
                    }
                }
            }

            // Bottom Floating Cart Bar
            if (cart.isNotEmpty() && !isReorderMode) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    color = EmeraldGreenDark
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCartSheet = true }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("floating_cart_bar"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Badge(
                                containerColor = Color.White,
                                contentColor = EmeraldGreenDark
                            ) {
                                Text(
                                    text = "${cart.size}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "${cart.size} ${LakuStrings.get("items_in_cart", lang)}",
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                                Text(
                                    text = FormatUtils.formatRupiah(viewModel.cartSubtotal),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp,
                                    color = Color.White
                                )
                            }
                        }

                        Button(
                            onClick = { showCartSheet = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingCart,
                                contentDescription = null,
                                tint = EmeraldGreenDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = LakuStrings.get("cart_btn", lang),
                                fontWeight = FontWeight.Bold,
                                color = EmeraldGreenDark,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // Kg / Fractional Weight Selector Dialog
    if (productForKgDialog != null) {
        val kgProduct = productForKgDialog!!
        val existingKgQty = cart.firstOrNull { it.product.id == kgProduct.id }?.quantity ?: 0.0
        KgWeightDialog(
            product = kgProduct,
            alreadyInCartQty = existingKgQty,
            lang = lang,
            onDismiss = { productForKgDialog = null },
            onConfirm = { selectedWeight ->
                val added = viewModel.addToCart(kgProduct, selectedWeight)
                if (added) {
                    productForKgDialog = null
                } else {
                    Toast.makeText(context, LakuStrings.get("stock_limit_reached", lang), Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // Cart Bottom Sheet
    if (showCartSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCartSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            CartSheetContent(
                viewModel = viewModel,
                lang = lang,
                onClose = { showCartSheet = false },
                onCheckout = {
                    showCartSheet = false
                    onOpenCheckout()
                }
            )
        }
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            lang = lang,
            onDismiss = { showBarcodeScanner = false },
            onBarcodeScanned = { scannedCode ->
                showBarcodeScanner = false
                val allProductsList = allProductsCount
                val matched = allProductsList.find { it.barcode.equals(scannedCode.trim(), ignoreCase = true) }
                if (matched != null) {
                    val added = viewModel.addToCart(matched, 1.0)
                    if (added) {
                        Toast.makeText(context, "${LakuStrings.get("added_to_cart_toast", lang)} ${matched.name}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, LakuStrings.get("stock_limit_reached", lang), Toast.LENGTH_SHORT).show()
                    }
                } else {
                    viewModel.posSearchQuery.value = scannedCode.trim()
                    Toast.makeText(context, "$scannedCode (${LakuStrings.get("barcode_not_found_toast", lang)})", Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

@Composable
fun PosProductCard(
    product: Product,
    positionNumber: Int = 1,
    totalCount: Int = 1,
    isReorderMode: Boolean = false,
    cartQuantity: Double,
    lang: String,
    onMoveEarlier: () -> Unit = {},
    onMoveLater: () -> Unit = {},
    onAddClick: () -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit
) {
    val context = LocalContext.current
    val isOutOfStock = !product.isUnlimitedStock && product.stock <= 0.0
    val isAtStockLimit = !product.isUnlimitedStock && cartQuantity + 1.0 > product.stock + 0.0001
    val canMoveEarlier = positionNumber > 1
    val canMoveLater = positionNumber < totalCount

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (isReorderMode) {
            BorderStroke(1.2.dp, EmeraldGreenPrimary.copy(alpha = 0.55f))
        } else {
            BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("product_card_${product.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ImageUtils.PRODUCT_CARD_ASPECT_RATIO)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                val resolvedImage = remember(product.imageUri) {
                    ImageUtils.resolveImageModel(product.imageUri)
                }
                if (resolvedImage != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(resolvedImage)
                            .crossfade(true)
                            .build(),
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Inventory,
                        contentDescription = null,
                        tint = EmeraldGreenPrimary,
                        modifier = Modifier.size(34.dp)
                    )
                }

                if (isReorderMode) {
                    Surface(
                        color = EmeraldGreenDark,
                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                        modifier = Modifier.align(Alignment.TopStart)
                    ) {
                        Text(
                            text = "#$positionNumber",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (isOutOfStock) {
                    Surface(
                        color = DangerRed,
                        shape = RoundedCornerShape(bottomStart = 10.dp),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Text(
                            text = LakuStrings.get("out_of_stock", lang),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (product.isLowStock) {
                    Surface(
                        color = WarningYellow,
                        shape = RoundedCornerShape(bottomStart = 10.dp),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color(0xFF78350F),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = FormatUtils.formatQty(product.stock, product.unit),
                                color = Color(0xFF78350F),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = product.name,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = if (product.isUnlimitedStock) {
                    LakuStrings.get("stock_unlimited_short", lang)
                } else {
                    "${LakuStrings.get("stock_prefix", lang)} ${FormatUtils.formatQty(product.stock, product.unit)}"
                },
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = if (product.isLowStock && !product.isUnlimitedStock) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    product.isUnlimitedStock -> EmeraldGreenPrimary
                    product.isLowStock -> DangerRed
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(5.dp))

            if (isReorderMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .background(EmeraldGreenPrimary.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 4.dp)
                ) {
                    IconButton(
                        onClick = onMoveEarlier,
                        enabled = canMoveEarlier,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("move_product_earlier_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = LakuStrings.get("move_earlier", lang),
                            tint = if (canMoveEarlier) EmeraldGreenDark else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Text(
                        text = "#$positionNumber",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        color = EmeraldGreenDark
                    )

                    IconButton(
                        onClick = onMoveLater,
                        enabled = canMoveLater,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("move_product_later_${product.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = LakuStrings.get("move_later", lang),
                            tint = if (canMoveLater) EmeraldGreenDark else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else if (cartQuantity > 0.0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = FormatUtils.formatRupiah(product.sellingPrice),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        color = EmeraldGreenDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldGreenPrimary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 26.dp, height = 32.dp)
                                    .clickable { onDecrement() }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = LakuStrings.get("delete", lang),
                                    tint = EmeraldGreenDark,
                                    modifier = Modifier.size(14.dp)
                                )
                            }

                            Text(
                                text = if (cartQuantity % 1.0 == 0.0) "${cartQuantity.toInt()}" else String.format(java.util.Locale.US, "%.1f", cartQuantity),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.5.sp,
                                color = EmeraldGreenDark,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 26.dp, height = 32.dp)
                                    .clickable { onIncrement() }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = LakuStrings.get("add_btn", lang),
                                    tint = if (isAtStockLimit) MaterialTheme.colorScheme.outline else EmeraldGreenDark,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = FormatUtils.formatRupiah(product.sellingPrice),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.5.sp,
                            lineHeight = 15.sp,
                            color = EmeraldGreenDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = "/${LakuStrings.translateUnit(product.unit, lang)}",
                            fontSize = 9.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    if (isOutOfStock) {
                        Surface(
                            onClick = onAddClick,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("add_to_cart_${product.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Text(
                                    text = LakuStrings.get("out_of_stock", lang),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    } else if (product.unit.equals("kg", ignoreCase = true)) {
                        Surface(
                            onClick = onAddClick,
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldGreenPrimary,
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("add_to_cart_${product.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = LakuStrings.get("choose_kg_btn", lang),
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "Kg",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Surface(
                            onClick = onAddClick,
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldGreenPrimary,
                            modifier = Modifier
                                .size(34.dp)
                                .testTag("add_to_cart_${product.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = LakuStrings.get("add_btn", lang),
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KgWeightDialog(
    product: Product,
    alreadyInCartQty: Double = 0.0,
    lang: String,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    val quickOptions = listOf(0.25, 0.50, 1.0, 2.0, 3.0, 5.0)
    var customWeightText by remember { mutableStateOf("1.0") }
    val remainingStock = if (product.isUnlimitedStock) Double.MAX_VALUE else maxOf(0.0, product.stock - alreadyInCartQty)
    val parsedWeight = customWeightText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val exceedsStock = !product.isUnlimitedStock && parsedWeight > remainingStock + 0.0001

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(text = LakuStrings.get("kg_dialog_title", lang), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    text = product.name,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                if (!product.isUnlimitedStock) {
                    Text(
                        text = "${LakuStrings.get("remaining_stock_prefix", lang)} ${FormatUtils.formatQty(remainingStock, product.unit)}",
                        fontSize = 11.sp,
                        color = if (remainingStock <= 0.0) DangerRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = LakuStrings.get("kg_quick_options", lang),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickOptions.take(4).forEach { weight ->
                        OutlinedButton(
                            onClick = { customWeightText = weight.toString() },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = if (customWeightText == weight.toString()) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = EmeraldGreenPrimary,
                                    contentColor = Color.White
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            }
                        ) {
                            Text(
                                text = "$weight kg",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickOptions.drop(4).forEach { weight ->
                        OutlinedButton(
                            onClick = { customWeightText = weight.toString() },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = if (customWeightText == weight.toString()) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = EmeraldGreenPrimary,
                                    contentColor = Color.White
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            }
                        ) {
                            Text(
                                text = "$weight kg",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = customWeightText,
                    onValueChange = { customWeightText = it },
                    label = { Text(LakuStrings.get("kg_custom_label", lang)) },
                    suffix = { Text("kg") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                val weightVal = customWeightText.replace(",", ".").toDoubleOrNull() ?: 0.0
                val totalEst = weightVal * product.sellingPrice
                Text(
                    text = "${LakuStrings.get("estimated_price", lang)} ${FormatUtils.formatRupiah(totalEst)}",
                    fontWeight = FontWeight.Bold,
                    color = EmeraldGreenDark,
                    fontSize = 14.sp
                )
                if (exceedsStock) {
                    Text(
                        text = LakuStrings.get("stock_limit_reached", lang),
                        color = DangerRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedWeight > 0.0 && !exceedsStock) {
                        onConfirm(parsedWeight)
                    }
                },
                enabled = parsedWeight > 0.0 && !exceedsStock,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary)
            ) {
                Text(LakuStrings.get("add_confirm", lang), fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(LakuStrings.get("cancel", lang))
            }
        }
    )
}

@Composable
fun CartSheetContent(
    viewModel: LakuKasirViewModel,
    lang: String,
    onClose: () -> Unit,
    onCheckout: () -> Unit
) {
    val context = LocalContext.current
    val cart by viewModel.cart.collectAsState()
    val customerName by viewModel.customerName.collectAsState()
    val customerPhone by viewModel.customerPhone.collectAsState()
    val discountMode by viewModel.discountMode.collectAsState()
    val discountText by viewModel.manualDiscount.collectAsState()
    val cartSubtotal = remember(cart) { cart.sumOf { it.subtotal } }
    val computedDiscount = remember(cartSubtotal, discountMode, discountText) {
        viewModel.calculateDiscountAmount(cartSubtotal, discountMode, discountText)
    }
    val cartTotalAfterDiscount = remember(cartSubtotal, computedDiscount) {
        maxOf(0.0, cartSubtotal - computedDiscount)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        // Header (single-line safe so "Kosongkan" never wraps)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ShoppingCart,
                    contentDescription = null,
                    tint = EmeraldGreenPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = LakuStrings.get("cart", lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldGreenPrimary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${cart.size}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = EmeraldGreenDark,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            TextButton(
                onClick = { viewModel.clearCart() },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = LakuStrings.get("clear_cart", lang),
                    color = DangerRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))

        // Scrollable body containing cart items AND discount/customer form
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .background(MaterialTheme.colorScheme.surface),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(cart, key = { it.product.id }) { item ->
                val delta = if (item.product.unit.equals("kg", ignoreCase = true)) 0.25 else 1.0
                val canIncrement = item.product.isUnlimitedStock || (item.quantity + delta <= item.product.stock + 0.0001)

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                Text(
                                    text = item.product.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${LakuStrings.get("unit_price_short", lang)} ${FormatUtils.formatRupiah(item.product.sellingPrice)} / ${LakuStrings.translateUnit(item.product.unit, lang)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                onClick = { viewModel.removeFromCart(item.product.id) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = LakuStrings.get("delete", lang),
                                    tint = DangerRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = FormatUtils.formatRupiah(item.subtotal),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    color = EmeraldGreenDark
                                )
                                if (!item.product.isUnlimitedStock) {
                                    Text(
                                        text = "${LakuStrings.get("remaining_stock_prefix", lang)} ${FormatUtils.formatQty(item.product.stock, item.product.unit)}",
                                        fontSize = 11.sp,
                                        color = if (!canIncrement) DangerRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (!canIncrement) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            }

                            // Quantity controls >= 34.dp (36.dp buttons)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    onClick = {
                                        viewModel.updateCartQuantity(item.product.id, item.quantity - delta)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("cart_dec_${item.product.id}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Remove,
                                            contentDescription = LakuStrings.get("delete", lang),
                                            tint = EmeraldGreenDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = if (item.quantity % 1.0 == 0.0) "${item.quantity.toInt()}" else String.format(java.util.Locale.US, "%.2f", item.quantity),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )

                                Surface(
                                    onClick = {
                                        val ok = viewModel.updateCartQuantity(item.product.id, item.quantity + delta)
                                        if (!ok) {
                                            Toast.makeText(
                                                context,
                                                LakuStrings.get("stock_limit_reached", lang),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (canIncrement) EmeraldGreenPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("cart_inc_${item.product.id}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = LakuStrings.get("add_btn", lang),
                                            tint = if (canIncrement) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Discount (Manual / Percent), Customer Name, and WhatsApp inside scroll area
            item(key = "cart_extras") {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = discountMode == "manual",
                                onClick = {
                                    if (discountMode != "manual") {
                                        viewModel.discountMode.value = "manual"
                                        viewModel.manualDiscount.value = ""
                                    }
                                },
                                label = {
                                    Text(
                                        LakuStrings.get("discount_mode_manual", lang),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldGreenPrimary,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = discountMode == "percent",
                                onClick = {
                                    if (discountMode != "percent") {
                                        viewModel.discountMode.value = "percent"
                                        viewModel.manualDiscount.value = ""
                                    }
                                },
                                label = {
                                    Text(
                                        LakuStrings.get("discount_mode_percent", lang),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = EmeraldGreenPrimary,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = discountText,
                            onValueChange = { input ->
                                viewModel.manualDiscount.value = if (discountMode == "percent") {
                                    input.filter { it.isDigit() || it == '.' || it == ',' }.take(5)
                                } else {
                                    FormatUtils.formatInputDotted(input)
                                }
                            },
                            label = {
                                Text(
                                    text = if (discountMode == "percent") LakuStrings.get("discount_percent_label", lang)
                                    else LakuStrings.get("discount_amount_label", lang),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(imageVector = Icons.Default.Percent, contentDescription = null, tint = EmeraldGreenPrimary) },
                            prefix = if (discountMode == "manual") {
                                { Text("${FormatUtils.currencySymbol} ") }
                            } else null,
                            suffix = if (discountMode == "percent") {
                                { Text("%", fontWeight = FontWeight.Bold) }
                            } else null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (discountMode == "percent") KeyboardType.Decimal else KeyboardType.Number
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )

                        OutlinedTextField(
                            value = customerName,
                            onValueChange = { viewModel.customerName.value = it },
                            label = {
                                Text(
                                    text = LakuStrings.get("customer_name_optional", lang),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(imageVector = Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp), tint = EmeraldGreenPrimary) },
                            placeholder = { Text(LakuStrings.get("customer_name_placeholder", lang)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )

                        OutlinedTextField(
                            value = customerPhone,
                            onValueChange = { viewModel.customerPhone.value = it },
                            label = {
                                Text(
                                    text = LakuStrings.get("customer_phone_optional", lang),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            leadingIcon = { Icon(imageVector = Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(18.dp), tint = EmeraldGreenPrimary) },
                            placeholder = { Text(LakuStrings.get("whatsapp_no_placeholder", lang)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }
        }

        // Sticky high-contrast bottom summary + "Lanjut ke Pembayaran" CTA
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(LakuStrings.get("subtotal", lang), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(FormatUtils.formatRupiah(cartSubtotal), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }

                if (computedDiscount > 0) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (discountMode == "percent" && discountText.isNotBlank()) "${LakuStrings.get("discount", lang)} ($discountText%)"
                            else LakuStrings.get("discount", lang),
                            fontSize = 13.sp,
                            color = DangerRed
                        )
                        Text("- ${FormatUtils.formatRupiah(computedDiscount)}", fontSize = 13.sp, color = DangerRed, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(LakuStrings.get("total_payment", lang), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        FormatUtils.formatRupiah(cartTotalAfterDiscount),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = EmeraldGreenDark
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onCheckout,
                    enabled = cart.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldGreenDark,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("proceed_to_checkout_button")
                ) {
                    Text(
                        text = LakuStrings.get("checkout", lang),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}
