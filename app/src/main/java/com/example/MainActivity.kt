package com.example

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.PreferencesManager
import com.example.data.remote.authStateFlow
import com.example.ui.LakuKasirViewModel
import com.example.ui.Screen
import com.example.ui.components.LicenseActivationDialog
import com.example.ui.screens.AddEditProductScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CheckoutScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpenseScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.ProductListScreen
import com.example.ui.screens.ReceiptScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.LakuKasirTheme
import com.example.util.LicenseManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {

    // Lock system Configuration fontScale to 1.0f so device font size settings never resize app fonts
    override fun attachBaseContext(newBase: Context) {
        val config = Configuration(newBase.resources.configuration)
        if (config.fontScale != 1.0f) {
            config.fontScale = 1.0f
        }
        val lockedContext = newBase.createConfigurationContext(config)
        super.attachBaseContext(lockedContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LicenseManager.init(applicationContext)
        enableEdgeToEdge()
        setContent {
            val localPrefs = remember { PreferencesManager(applicationContext) }
            val localProfile by localPrefs.storeProfile.collectAsStateWithLifecycle()
            val currentUser by Firebase.auth.authStateFlow()
                .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            if (currentUser == null) {
                LakuKasirTheme(themeSetting = localProfile.themeMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AuthScreen(
                            lang = localProfile.language,
                            onAuthSuccess = { /* authStateFlow updates automatically */ }
                        )
                    }
                }
            } else {
                val uid = currentUser!!.uid
                val email = currentUser!!.email ?: ""
                key(uid) {
                    val viewModel: LakuKasirViewModel = viewModel(
                        key = uid,
                        factory = LakuKasirViewModel.factory(
                            context = applicationContext,
                            currentUserId = uid,
                            connectedEmail = email
                        )
                    )
                    val storeProfile by viewModel.storeProfile.collectAsStateWithLifecycle()
                    val customCategories by viewModel.customCategories.collectAsStateWithLifecycle()
                    val customUnits by viewModel.customUnits.collectAsStateWithLifecycle()
                    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
                    val productToEdit by viewModel.productToEdit.collectAsStateWithLifecycle()
                    val activeReceipt by viewModel.activeReceiptTransaction.collectAsStateWithLifecycle()
                    val showActivationDialog by viewModel.showActivationDialog.collectAsStateWithLifecycle()
                    val trialLimitDialogMessage by viewModel.trialLimitDialogMessage.collectAsStateWithLifecycle()

                    LaunchedEffect(
                        currentScreen,
                        storeProfile.userMode,
                        storeProfile.kasirShowProducts,
                        storeProfile.kasirShowDashboard,
                        storeProfile.kasirShowExpenses
                    ) {
                        if (storeProfile.userMode == "kasir") {
                            if ((currentScreen == Screen.PRODUCTS || currentScreen == Screen.ADD_EDIT_PRODUCT) && !storeProfile.kasirShowProducts) {
                                viewModel.navigateTo(Screen.POS)
                            } else if (currentScreen == Screen.DASHBOARD && !storeProfile.kasirShowDashboard) {
                                viewModel.navigateTo(Screen.POS)
                            } else if (currentScreen == Screen.EXPENSES && !storeProfile.kasirShowExpenses) {
                                viewModel.navigateTo(Screen.POS)
                            }
                        }
                    }

                    LakuKasirTheme(themeSetting = if (currentScreen == Screen.SPLASH) "light" else storeProfile.themeMode) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = if (currentScreen == Screen.SPLASH) Color(0xFFEBF5EC) else MaterialTheme.colorScheme.background
                        ) {
                            BackHandler(enabled = currentScreen != Screen.POS && currentScreen != Screen.SPLASH) {
                                val canAccessProducts = storeProfile.userMode != "kasir" || storeProfile.kasirShowProducts
                                when (currentScreen) {
                                    Screen.ADD_EDIT_PRODUCT -> viewModel.navigateTo(if (canAccessProducts) Screen.PRODUCTS else Screen.POS)
                                    Screen.SETTINGS -> viewModel.navigateTo(Screen.POS)
                                    Screen.RECEIPT_VIEW -> viewModel.navigateTo(Screen.POS)
                                    else -> viewModel.navigateTo(Screen.POS)
                                }
                            }

                            when (currentScreen) {
                                Screen.SPLASH -> {
                                    SplashScreen(
                                        lang = storeProfile.language,
                                        onContinue = { viewModel.finishSplash() }
                                    )
                                }

                                Screen.POS -> {
                                    PosScreen(
                                        viewModel = viewModel,
                                        storeProfile = storeProfile,
                                        onNavigate = { viewModel.navigateTo(it) },
                                        onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) },
                                        onOpenCheckout = {
                                            viewModel.navigateTo(Screen.CHECKOUT)
                                        }
                                    )
                                }

                                Screen.CHECKOUT -> {
                                    CheckoutScreen(
                                        viewModel = viewModel,
                                        lang = storeProfile.language,
                                        onBack = { viewModel.navigateTo(Screen.POS) },
                                        onSuccess = { savedTx ->
                                            viewModel.activeReceiptTransaction.value = savedTx
                                            viewModel.navigateTo(Screen.RECEIPT_VIEW)
                                        }
                                    )
                                }

                                Screen.PRODUCTS -> {
                                    if (storeProfile.userMode == "kasir" && !storeProfile.kasirShowProducts) {
                                        PosScreen(
                                            viewModel = viewModel,
                                            storeProfile = storeProfile,
                                            onNavigate = { viewModel.navigateTo(it) },
                                            onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) },
                                            onOpenCheckout = { viewModel.navigateTo(Screen.CHECKOUT) }
                                        )
                                    } else {
                                        ProductListScreen(
                                            viewModel = viewModel,
                                            storeProfile = storeProfile,
                                            onNavigate = { viewModel.navigateTo(it) },
                                            onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) }
                                        )
                                    }
                                }

                                Screen.ADD_EDIT_PRODUCT -> {
                                    if (storeProfile.userMode == "kasir" && !storeProfile.kasirShowProducts) {
                                        PosScreen(
                                            viewModel = viewModel,
                                            storeProfile = storeProfile,
                                            onNavigate = { viewModel.navigateTo(it) },
                                            onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) },
                                            onOpenCheckout = { viewModel.navigateTo(Screen.CHECKOUT) }
                                        )
                                    } else {
                                        val allProductsList by viewModel.allProducts.collectAsStateWithLifecycle()
                                        val totalEditCount = (allProductsList.size + if (productToEdit == null) 1 else 0).coerceAtLeast(1)
                                        val currentEditPos = remember(productToEdit, allProductsList) {
                                            if (productToEdit == null) 1
                                            else (allProductsList.indexOfFirst { it.id == productToEdit?.id } + 1).coerceAtLeast(1)
                                        }
                                        AddEditProductScreen(
                                            productToEdit = productToEdit,
                                            lang = storeProfile.language,
                                            customCategories = customCategories,
                                            customUnits = customUnits,
                                            showSupplierSection = storeProfile.showSupplierSectionInProductForm,
                                            initialPosition1Based = currentEditPos,
                                            totalProductsCount = totalEditCount,
                                            onAddCustomCategory = { name -> viewModel.addCustomCategory(name) },
                                            onAddCustomUnit = { name -> viewModel.addCustomUnit(name) },
                                            onToggleSupplierSection = { visible -> viewModel.setShowSupplierSection(visible) },
                                            onBack = { viewModel.navigateTo(Screen.PRODUCTS) },
                                            onCurrencyChanged = { newCurrency ->
                                                viewModel.setCurrency(newCurrency)
                                            },
                                            onSave = { id, name, category, unit, barcode, costPrice, sellingPrice, stock, isUnlimited, minAlert, supplierName, supplierPhone, imageUri, desiredPosition1Based ->
                                                viewModel.saveProduct(
                                                    id = id,
                                                    name = name,
                                                    category = category,
                                                    unit = unit,
                                                    barcode = barcode,
                                                    costPrice = costPrice,
                                                    sellingPrice = sellingPrice,
                                                    stock = stock,
                                                    isUnlimitedStock = isUnlimited,
                                                    minStockAlert = minAlert,
                                                    supplierName = supplierName,
                                                    supplierPhone = supplierPhone,
                                                    imageUri = imageUri,
                                                    desiredPosition1Based = desiredPosition1Based
                                                )
                                            }
                                        )
                                    }
                                }

                                Screen.HISTORY -> {
                                    HistoryScreen(
                                        viewModel = viewModel,
                                        storeProfile = storeProfile,
                                        onNavigate = { viewModel.navigateTo(it) },
                                        onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) },
                                        onSelectTransaction = { tx ->
                                            viewModel.activeReceiptTransaction.value = tx
                                            viewModel.navigateTo(Screen.RECEIPT_VIEW)
                                        }
                                    )
                                }

                                Screen.DASHBOARD -> {
                                    if (storeProfile.userMode == "kasir" && !storeProfile.kasirShowDashboard) {
                                        PosScreen(
                                            viewModel = viewModel,
                                            storeProfile = storeProfile,
                                            onNavigate = { viewModel.navigateTo(it) },
                                            onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) },
                                            onOpenCheckout = { viewModel.navigateTo(Screen.CHECKOUT) }
                                        )
                                    } else {
                                        DashboardScreen(
                                            viewModel = viewModel,
                                            storeProfile = storeProfile,
                                            onNavigate = { viewModel.navigateTo(it) },
                                            onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) }
                                        )
                                    }
                                }

                                Screen.EXPENSES -> {
                                    if (storeProfile.userMode == "kasir" && !storeProfile.kasirShowExpenses) {
                                        PosScreen(
                                            viewModel = viewModel,
                                            storeProfile = storeProfile,
                                            onNavigate = { viewModel.navigateTo(it) },
                                            onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) },
                                            onOpenCheckout = { viewModel.navigateTo(Screen.CHECKOUT) }
                                        )
                                    } else {
                                        ExpenseScreen(
                                            viewModel = viewModel,
                                            storeProfile = storeProfile,
                                            onNavigate = { viewModel.navigateTo(it) },
                                            onOpenSettings = { viewModel.navigateTo(Screen.SETTINGS) }
                                        )
                                    }
                                }

                                Screen.SETTINGS -> {
                                    SettingsScreen(
                                        viewModel = viewModel,
                                        onBack = { viewModel.navigateTo(Screen.POS) }
                                    )
                                }

                                Screen.RECEIPT_VIEW -> {
                                    if (activeReceipt != null) {
                                        ReceiptScreen(
                                            transaction = activeReceipt!!,
                                            storeProfile = storeProfile,
                                            lang = storeProfile.language,
                                            onBack = { viewModel.navigateTo(Screen.POS) },
                                            onNewTransaction = {
                                                viewModel.clearCart()
                                                viewModel.activeReceiptTransaction.value = null
                                                viewModel.navigateTo(Screen.POS)
                                            }
                                        )
                                    } else {
                                        viewModel.navigateTo(Screen.POS)
                                    }
                                }
                            }

                            if (showActivationDialog) {
                                LicenseActivationDialog(
                                    onDismiss = {
                                        viewModel.closeActivationDialog()
                                        viewModel.clearTrialLimitDialog()
                                    },
                                    onActivated = {
                                        viewModel.closeActivationDialog()
                                        viewModel.clearTrialLimitDialog()
                                    },
                                    sellerPhone = storeProfile.phone.ifBlank { LicenseManager.SELLER_WHATSAPP },
                                    customMessage = trialLimitDialogMessage
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
