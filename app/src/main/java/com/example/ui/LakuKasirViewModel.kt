package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.ExpenseDao
import com.example.data.local.PreferencesManager
import com.example.data.local.ProductDao
import com.example.data.local.TransactionDao
import com.example.data.model.Expense
import com.example.data.model.Product
import com.example.data.model.StoreProfile
import com.example.data.model.Transaction
import com.example.data.model.TransactionItem
import com.example.data.remote.CloudExpense
import com.example.data.remote.CloudProduct
import com.example.data.remote.CloudStoreSettings
import com.example.data.remote.CloudTransaction
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.remote.SyncState
import com.example.util.FormatUtils
import com.example.util.ImageUtils
import com.example.util.LicenseManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class CartItem(
    val product: Product,
    val quantity: Double
) {
    val subtotal: Double
        get() = product.sellingPrice * quantity

    val costSubtotal: Double
        get() = product.costPrice * quantity
}

enum class Screen {
    SPLASH,
    POS,
    CHECKOUT,
    PRODUCTS,
    HISTORY,
    DASHBOARD,
    SETTINGS,
    ADD_EDIT_PRODUCT,
    RECEIPT_VIEW,
    EXPENSES
}

class LakuKasirViewModel(
    private val currentUserId: String,
    val connectedEmail: String,
    private val productDao: ProductDao,
    private val transactionDao: TransactionDao,
    private val expenseDao: ExpenseDao,
    private val prefsManager: PreferencesManager,
    private val syncRepository: FirestoreSyncRepository
) : ViewModel() {

    val storeProfile: StateFlow<StoreProfile> = prefsManager.storeProfile
    val customCategories: StateFlow<List<String>> = prefsManager.customCategories
    val customUnits: StateFlow<List<String>> = prefsManager.customUnits

    val isProLicense: StateFlow<Boolean> = LicenseManager.isProFlow

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _lastCloudSyncTimestamp = MutableStateFlow(prefsManager.getLastCloudSyncTimestamp())
    val lastCloudSyncTimestamp: StateFlow<Long> = _lastCloudSyncTimestamp.asStateFlow()

    // Trial Limit & Activation Dialog States
    val trialLimitDialogMessage = MutableStateFlow<String?>(null)
    val showActivationDialog = MutableStateFlow(false)

    // Navigation state
    private val _currentScreen = MutableStateFlow(Screen.SPLASH)
    val currentScreen: StateFlow<Screen> = _currentScreen.asStateFlow()

    // Splash display helper
    private val _splashFinished = MutableStateFlow(false)
    val splashFinished: StateFlow<Boolean> = _splashFinished.asStateFlow()

    // Products Flow
    val allProducts: StateFlow<List<Product>> = productDao.getAllProducts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Transactions Flow
    val allTransactions: StateFlow<List<Transaction>> = transactionDao.getAllTransactions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Expenses Flow
    val allExpenses: StateFlow<List<Expense>> = expenseDao.getAllExpenses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Product search and filter in POS
    val posSearchQuery = MutableStateFlow("")
    val posSelectedCategory = MutableStateFlow("Semua")

    // Filtered Products for POS
    val filteredPosProducts = combine(
        allProducts,
        posSearchQuery,
        posSelectedCategory
    ) { products, query, cat ->
        products.filter { p ->
            val matchQuery = query.isBlank() ||
                p.name.contains(query, ignoreCase = true) ||
                p.barcode.contains(query, ignoreCase = true)
            val matchCategory = cat == "Semua" || p.category.equals(cat, ignoreCase = true)
            matchQuery && matchCategory
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Cart State
    private val _cart = MutableStateFlow<List<CartItem>>(emptyList())
    val cart: StateFlow<List<CartItem>> = _cart.asStateFlow()

    // Checkout Details
    val customerName = MutableStateFlow("")
    val customerPhone = MutableStateFlow("")
    val discountMode = MutableStateFlow(storeProfile.value.discountMode) // "manual" or "percent"
    val manualDiscount = MutableStateFlow(formatDefaultDiscount(storeProfile.value))
    val isPpnAuto = MutableStateFlow(storeProfile.value.ppnMode == "auto")
    val ppnRate = MutableStateFlow(storeProfile.value.defaultPpnRate)
    val manualPpnAmount = MutableStateFlow("")
    val selectedPaymentMethod = MutableStateFlow("Tunai")
    val cashReceivedInput = MutableStateFlow("")
    val paymentProofUri = MutableStateFlow<String?>(null)

    // Active product for edit
    val productToEdit = MutableStateFlow<Product?>(null)

    // Last completed transaction for Receipt view
    val activeReceiptTransaction = MutableStateFlow<Transaction?>(null)

    // Period filter for Dashboard: "today", "week", "month", "all"
    val dashboardPeriod = MutableStateFlow("today")

    private var syncJobsStarted = false
    private val syncJobs = mutableListOf<Job>()

    init {
        viewModelScope.launch {
            backfillMissingSyncIds()
            bootstrapAndStartCloudSync()
        }
    }

    private suspend fun backfillMissingSyncIds() {
        productDao.getAllProductsOnce().forEach { p ->
            if (p.syncId.isBlank()) {
                val deterministicId = deterministicCafeSyncId(p.barcode) ?: UUID.randomUUID().toString()
                productDao.update(p.copy(syncId = deterministicId, isSynced = false))
            }
        }
        transactionDao.getAllTransactionsOnce().forEach { tx ->
            if (tx.syncId.isBlank()) {
                transactionDao.update(tx.copy(syncId = UUID.randomUUID().toString(), isSynced = false))
            }
        }
        expenseDao.getAllExpensesOnce().forEach { exp ->
            if (exp.syncId.isBlank()) {
                expenseDao.update(exp.copy(syncId = UUID.randomUUID().toString(), isSynced = false))
            }
        }
    }

    private fun deterministicCafeSyncId(barcode: String): String? = when (barcode.trim().uppercase()) {
        "CAFE-01" -> "cafe_01"
        "CAFE-02" -> "cafe_02"
        "CAFE-03" -> "cafe_03"
        "CAFE-04" -> "cafe_04"
        else -> null
    }

    private suspend fun bootstrapAndStartCloudSync() {
        if (currentUserId.isBlank()) return
        _syncState.value = SyncState.Syncing

        val cloudSettingsResult = syncRepository.getStoreSettingsOnce()
        cloudSettingsResult.fold(
            onSuccess = { cloudSettings ->
                if (cloudSettings == null) {
                    // First device for this Google account: seed 4 cafe products if DB empty, then upload local state
                    if (!prefsManager.hasSeededCafeSamples() && productDao.getProductCount() == 0) {
                        cafeSampleProducts().forEach { productDao.insert(it) }
                        prefsManager.markCafeSamplesSeeded()
                    }
                    syncRepository.upsertStoreSettings(
                        profile = storeProfile.value,
                        catalogSeeded = prefsManager.hasSeededCafeSamples()
                    )
                    pushAllUnsyncedToCloud()
                } else {
                    // Secondary or returning device: adopt cloud store settings (preserving local device userMode & local logo)
                    if (!prefsManager.hasMigratedCloudKasirDefaultsV2() &&
                        storeProfile.value.userMode != "kasir" &&
                        !prefsManager.hasExplicitKasirTabCustomization() &&
                        (cloudSettings.kasirShowDashboard || cloudSettings.kasirShowExpenses)
                    ) {
                        val migratedCloud = cloudSettings.copy(
                            kasirShowDashboard = false,
                            kasirShowExpenses = false
                        )
                        applyCloudSettingsToLocal(migratedCloud)
                        prefsManager.saveStoreProfile(
                            storeProfile.value.copy(
                                kasirShowProducts = false,
                                kasirShowDashboard = false,
                                kasirShowExpenses = false
                            )
                        )
                        syncRepository.upsertStoreSettings(
                            profile = storeProfile.value,
                            catalogSeeded = cloudSettings.catalogSeeded || prefsManager.hasSeededCafeSamples()
                        )
                    } else {
                        applyCloudSettingsToLocal(cloudSettings)
                    }
                    prefsManager.markCloudKasirDefaultsV2Migrated()
                    if (cloudSettings.catalogSeeded) {
                        prefsManager.markCafeSamplesSeeded()
                    } else if (!prefsManager.hasSeededCafeSamples() && productDao.getProductCount() == 0) {
                        cafeSampleProducts().forEach { productDao.insert(it) }
                        prefsManager.markCafeSamplesSeeded()
                    }
                    pushAllUnsyncedToCloud()
                }
                markSyncedNow()
            },
            onFailure = { error ->
                // Offline fallback: still seed 4 cafe samples locally if brand new install
                if (!prefsManager.hasSeededCafeSamples() && productDao.getProductCount() == 0) {
                    cafeSampleProducts().forEach { productDao.insert(it) }
                    prefsManager.markCafeSamplesSeeded()
                }
                _syncState.value = SyncState.OfflineOrError(error.localizedMessage ?: "Offline")
            }
        )

        startRealtimeListeners()
    }

    private fun startRealtimeListeners() {
        if (syncJobsStarted || currentUserId.isBlank()) return
        syncJobsStarted = true

        // 1. Settings listener
        syncJobs += viewModelScope.launch {
            syncRepository.observeStoreSettings(currentUserId)
                .catch { error ->
                    handleFlowSyncError("settings", error)
                }
                .collect { result ->
                    if (result != null && !result.hasPendingWrites) {
                        result.items.firstOrNull()?.let { cloudSettings ->
                            applyCloudSettingsToLocal(cloudSettings)
                            if (!result.isFromCache) markSyncedNow()
                        }
                    }
                }
        }

        // 2. Products listener
        syncJobs += viewModelScope.launch {
            syncRepository.observeProducts(currentUserId)
                .catch { error ->
                    handleFlowSyncError("products", error)
                }
                .collect { result ->
                    if (!result.hasPendingWrites) {
                        mergeCloudProducts(result.items, isFromServer = !result.isFromCache)
                        if (!result.isFromCache) markSyncedNow()
                    }
                }
        }

        // 3. Transactions listener
        syncJobs += viewModelScope.launch {
            syncRepository.observeTransactions(currentUserId)
                .catch { error ->
                    handleFlowSyncError("transactions", error)
                }
                .collect { result ->
                    if (!result.hasPendingWrites) {
                        mergeCloudTransactions(result.items, isFromServer = !result.isFromCache)
                        if (!result.isFromCache) markSyncedNow()
                    }
                }
        }

        // 4. Expenses listener
        syncJobs += viewModelScope.launch {
            syncRepository.observeExpenses(currentUserId)
                .catch { error ->
                    handleFlowSyncError("expenses", error)
                }
                .collect { result ->
                    if (!result.hasPendingWrites) {
                        mergeCloudExpenses(result.items, isFromServer = !result.isFromCache)
                        if (!result.isFromCache) markSyncedNow()
                    }
                }
        }
    }

    private fun handleFlowSyncError(tag: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w("LakuKasirSync", "Realtime listener ($tag) error: ${rootError.message}")
        _syncState.value = SyncState.OfflineOrError(rootError.localizedMessage ?: "Sync error")
    }

    private fun applyCloudSettingsToLocal(cloud: CloudStoreSettings) {
        val current = storeProfile.value
        val merged = current.copy(
            storeName = cloud.storeName.ifBlank { current.storeName },
            ownerName = cloud.ownerName,
            address = cloud.address,
            phone = cloud.phone,
            operatingHours = cloud.operatingHours,
            receiptNotes = cloud.receiptNotes,
            storeIconKey = cloud.storeIconKey.ifBlank { current.storeIconKey },
            storeIconBgColor = cloud.storeIconBgColor,
            showStoreNameOnReceipt = cloud.showStoreNameOnReceipt,
            showStoreLogoOnReceipt = cloud.showStoreLogoOnReceipt,
            showCashierNameOnReceipt = cloud.showCashierNameOnReceipt,
            showStoreAddressOnReceipt = cloud.showStoreAddressOnReceipt,
            showStorePhoneOnReceipt = cloud.showStorePhoneOnReceipt,
            showCustomerNameOnReceipt = cloud.showCustomerNameOnReceipt,
            showOperatingHoursOnReceipt = cloud.showOperatingHoursOnReceipt,
            receiptPrefix = cloud.receiptPrefix.ifBlank { current.receiptPrefix },
            ppnMode = cloud.ppnMode,
            defaultPpnRate = cloud.defaultPpnRate,
            discountMode = cloud.discountMode,
            defaultDiscountValue = cloud.defaultDiscountValue,
            paperSize = cloud.paperSize,
            themeMode = cloud.themeMode,
            language = cloud.language.ifBlank { current.language },
            currencyCode = cloud.currencyCode.ifBlank { current.currencyCode },
            ownerPinHash = cloud.ownerPinHash,
            kasirShowDashboard = cloud.kasirShowDashboard,
            kasirShowExpenses = cloud.kasirShowExpenses
        )
        if (prefsManager.hasMigratedCloudKasirDefaultsV2() &&
            (cloud.kasirShowDashboard || cloud.kasirShowExpenses)
        ) {
            prefsManager.markExplicitKasirTabCustomization()
        }
        if (merged != current) {
            prefsManager.saveStoreProfile(merged)
            isPpnAuto.value = merged.ppnMode == "auto"
            ppnRate.value = merged.defaultPpnRate
            discountMode.value = merged.discountMode
            manualDiscount.value = formatDefaultDiscount(merged)
        }
    }

    private suspend fun mergeCloudProducts(cloudItems: List<CloudProduct>, isFromServer: Boolean) {
        val localList = productDao.getAllProductsOnce()
        val localBySyncId = localList.associateBy { it.syncId }.toMutableMap()
        val cloudIds = HashSet<String>()

        for (cp in cloudItems) {
            cloudIds.add(cp.syncId)
            if (cp.category.isNotBlank()) prefsManager.addCustomCategory(cp.category)
            if (cp.unit.isNotBlank()) prefsManager.addCustomUnit(cp.unit)
            val existing = localBySyncId[cp.syncId]
                ?: localList.firstOrNull {
                    cp.barcode.isNotBlank() &&
                        it.barcode.equals(cp.barcode, ignoreCase = true) &&
                        cp.syncId.startsWith("cafe_")
                }

            val cloudUpdatedAt = cp.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            val resolvedCloudImage = cp.imageKey.takeIf { it.isNotBlank() }

            if (existing == null) {
                val newProd = Product(
                    name = cp.name,
                    category = cp.category,
                    unit = cp.unit,
                    barcode = cp.barcode,
                    costPrice = cp.costPrice,
                    sellingPrice = cp.sellingPrice,
                    stock = cp.stock,
                    isUnlimitedStock = cp.unlimitedStock,
                    minStockAlert = cp.minStockAlert,
                    supplierName = cp.supplierName,
                    supplierPhone = cp.supplierPhone,
                    imageUri = resolvedCloudImage,
                    createdAt = cp.clientCreatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    syncId = cp.syncId,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true
                )
                productDao.insert(newProd)
            } else if (!existing.isSynced && isFromServer) {
                // Local offline change pending upload: push local version up
                val toPush = if (existing.syncId == cp.syncId) existing else existing.copy(syncId = cp.syncId)
                if (syncRepository.upsertProduct(toPush).isSuccess) {
                    productDao.update(toPush.copy(isSynced = true))
                }
            } else {
                val preservedImage = when {
                    resolvedCloudImage != null -> resolvedCloudImage
                    existing.imageUri?.startsWith("/") == true -> existing.imageUri
                    else -> null
                }
                val updated = existing.copy(
                    syncId = cp.syncId,
                    name = cp.name,
                    category = cp.category,
                    unit = cp.unit,
                    barcode = cp.barcode,
                    costPrice = cp.costPrice,
                    sellingPrice = cp.sellingPrice,
                    stock = cp.stock,
                    isUnlimitedStock = cp.unlimitedStock,
                    minStockAlert = cp.minStockAlert,
                    supplierName = cp.supplierName,
                    supplierPhone = cp.supplierPhone,
                    imageUri = preservedImage,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true
                )
                if (updated != existing) {
                    productDao.update(updated)
                }
            }
        }

        if (isFromServer) {
            localList.forEach { localProd ->
                if (localProd.isSynced && localProd.syncId.isNotBlank() && localProd.syncId !in cloudIds) {
                    productDao.delete(localProd)
                }
            }
        }
    }

    private suspend fun mergeCloudTransactions(cloudItems: List<CloudTransaction>, isFromServer: Boolean) {
        val localList = transactionDao.getAllTransactionsOnce()
        val localBySyncId = localList.associateBy { it.syncId }
        val cloudIds = HashSet<String>()

        for (ct in cloudItems) {
            cloudIds.add(ct.syncId)
            val existing = localBySyncId[ct.syncId]
            val cloudUpdatedAt = ct.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            val itemsJson = FirestoreSyncRepository.itemsMapsToJsonString(ct.items)

            if (existing == null) {
                val newTx = Transaction(
                    transactionCode = ct.transactionCode,
                    timestamp = ct.txTimestamp,
                    subtotal = ct.subtotal,
                    discount = ct.discount,
                    discountNote = ct.discountNote,
                    ppnRate = ct.ppnRate,
                    ppnAmount = ct.ppnAmount,
                    total = ct.total,
                    paymentMethod = ct.paymentMethod,
                    cashReceived = ct.cashReceived,
                    changeAmount = ct.changeAmount,
                    customerName = ct.customerName,
                    customerPhone = ct.customerPhone,
                    isPaid = ct.paid,
                    itemsJson = itemsJson,
                    paymentProofUri = null,
                    syncId = ct.syncId,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true
                )
                transactionDao.insert(newTx)
            } else if (!existing.isSynced && isFromServer) {
                if (syncRepository.markTransactionPaid(existing.syncId, existing.isPaid).isSuccess) {
                    transactionDao.markSynced(existing.id)
                }
            } else {
                val updated = existing.copy(
                    transactionCode = ct.transactionCode,
                    timestamp = ct.txTimestamp,
                    subtotal = ct.subtotal,
                    discount = ct.discount,
                    discountNote = ct.discountNote,
                    ppnRate = ct.ppnRate,
                    ppnAmount = ct.ppnAmount,
                    total = ct.total,
                    paymentMethod = ct.paymentMethod,
                    cashReceived = ct.cashReceived,
                    changeAmount = ct.changeAmount,
                    customerName = ct.customerName,
                    customerPhone = ct.customerPhone,
                    isPaid = ct.paid,
                    itemsJson = itemsJson,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true
                )
                if (updated != existing) {
                    transactionDao.update(updated)
                }
            }
        }

        if (isFromServer) {
            localList.forEach { localTx ->
                if (localTx.isSynced && localTx.syncId.isNotBlank() && localTx.syncId !in cloudIds) {
                    ImageUtils.deleteInternalImage(localTx.paymentProofUri)
                    transactionDao.delete(localTx)
                }
            }
        }
    }

    private suspend fun mergeCloudExpenses(cloudItems: List<CloudExpense>, isFromServer: Boolean) {
        val localList = expenseDao.getAllExpensesOnce()
        val localBySyncId = localList.associateBy { it.syncId }
        val cloudIds = HashSet<String>()

        for (ce in cloudItems) {
            cloudIds.add(ce.syncId)
            val existing = localBySyncId[ce.syncId]
            val cloudUpdatedAt = ce.updatedAt?.toDate()?.time ?: System.currentTimeMillis()

            if (existing == null) {
                val newExp = Expense(
                    title = ce.title,
                    category = ce.category,
                    amount = ce.amount,
                    timestamp = ce.expenseTimestamp,
                    note = ce.note,
                    syncId = ce.syncId,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true
                )
                expenseDao.insert(newExp)
            } else if (!existing.isSynced && isFromServer) {
                if (syncRepository.upsertExpense(existing).isSuccess) {
                    expenseDao.markSynced(existing.id)
                }
            } else {
                val updated = existing.copy(
                    title = ce.title,
                    category = ce.category,
                    amount = ce.amount,
                    timestamp = ce.expenseTimestamp,
                    note = ce.note,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true
                )
                if (updated != existing) {
                    expenseDao.update(updated)
                }
            }
        }

        if (isFromServer) {
            localList.forEach { localExp ->
                if (localExp.isSynced && localExp.syncId.isNotBlank() && localExp.syncId !in cloudIds) {
                    expenseDao.delete(localExp)
                }
            }
        }
    }

    private suspend fun pushAllUnsyncedToCloud() {
        productDao.getAllProductsOnce().filter { !it.isSynced }.forEach { product ->
            if (syncRepository.upsertProduct(product).isSuccess) {
                productDao.markSynced(product.id)
            }
        }
        transactionDao.getAllTransactionsOnce().filter { !it.isSynced && it.items.isNotEmpty() }.forEach { tx ->
            if (syncRepository.createTransaction(tx).isSuccess) {
                transactionDao.markSynced(tx.id)
            }
        }
        expenseDao.getAllExpensesOnce().filter { !it.isSynced }.forEach { expense ->
            if (syncRepository.upsertExpense(expense).isSuccess) {
                expenseDao.markSynced(expense.id)
            }
        }
    }

    private fun markSyncedNow() {
        val now = System.currentTimeMillis()
        prefsManager.setLastCloudSyncTimestamp(now)
        _lastCloudSyncTimestamp.value = now
        _syncState.value = SyncState.Synced(now)
    }

    fun triggerManualSync(onCompleted: (() -> Unit)? = null) {
        viewModelScope.launch {
            _syncState.value = SyncState.Syncing
            val settingsResult = syncRepository.upsertStoreSettings(
                profile = storeProfile.value,
                catalogSeeded = prefsManager.hasSeededCafeSamples()
            )
            pushAllUnsyncedToCloud()
            if (settingsResult.isSuccess) {
                markSyncedNow()
            } else {
                _syncState.value = SyncState.OfflineOrError(
                    settingsResult.exceptionOrNull()?.localizedMessage ?: "Sync error"
                )
            }
            onCompleted?.invoke()
        }
    }

    override fun onCleared() {
        super.onCleared()
        syncJobs.forEach { it.cancel() }
    }

    private fun cafeSampleProducts(): List<Product> = listOf(
        Product(
            name = "Es Kopi Susu Gula Aren",
            category = "Makanan & Minuman",
            unit = "pcs",
            barcode = "CAFE-01",
            costPrice = 7500.0,
            sellingPrice = 18000.0,
            stock = 45.0,
            isUnlimitedStock = false,
            minStockAlert = 8.0,
            supplierName = "PT Kopi Nusantara Roastery",
            supplierPhone = "081234567801",
            imageUri = "res:img_cafe_kopi_susu",
            syncId = "cafe_01",
            isSynced = false
        ),
        Product(
            name = "Matcha Iced Latte",
            category = "Makanan & Minuman",
            unit = "pcs",
            barcode = "CAFE-02",
            costPrice = 9500.0,
            sellingPrice = 24000.0,
            stock = 35.0,
            isUnlimitedStock = false,
            minStockAlert = 6.0,
            supplierName = "CV Uji Matcha Jakarta",
            supplierPhone = "081298765402",
            imageUri = "res:img_cafe_matcha_latte",
            syncId = "cafe_02",
            isSynced = false
        ),
        Product(
            name = "Butter Croissant Original",
            category = "Makanan & Minuman",
            unit = "pcs",
            barcode = "CAFE-03",
            costPrice = 11000.0,
            sellingPrice = 25000.0,
            stock = 24.0,
            isUnlimitedStock = false,
            minStockAlert = 5.0,
            supplierName = "Artisan Bakery Indo",
            supplierPhone = "081345678903",
            imageUri = "res:img_cafe_croissant",
            syncId = "cafe_03",
            isSynced = false
        ),
        Product(
            name = "Spaghetti Carbonara Creamy",
            category = "Makanan & Minuman",
            unit = "pcs",
            barcode = "CAFE-04",
            costPrice = 16000.0,
            sellingPrice = 35000.0,
            stock = 20.0,
            isUnlimitedStock = false,
            minStockAlert = 4.0,
            supplierName = "Supplier Bahan Bistro Jaya",
            supplierPhone = "081567890104",
            imageUri = "res:img_cafe_carbonara",
            syncId = "cafe_04",
            isSynced = false
        )
    )

    private fun formatDefaultDiscount(profile: StoreProfile): String {
        if (profile.defaultDiscountValue <= 0.0) return ""
        return if (profile.discountMode == "percent") {
            if (profile.defaultDiscountValue % 1.0 == 0.0) {
                profile.defaultDiscountValue.toInt().toString()
            } else {
                profile.defaultDiscountValue.toString()
            }
        } else {
            FormatUtils.formatNumberWithDots(profile.defaultDiscountValue)
        }
    }

    fun openActivationDialog() {
        showActivationDialog.value = true
    }

    fun closeActivationDialog() {
        showActivationDialog.value = false
    }

    fun clearTrialLimitDialog() {
        trialLimitDialogMessage.value = null
    }

    fun activateLicense(key: String): Boolean {
        return LicenseManager.activateWithKey(key)
    }

    fun resetToTrial() {
        LicenseManager.resetToTrial()
    }

    fun navigateTo(screen: Screen) {
        _currentScreen.value = screen
    }

    fun finishSplash() {
        _splashFinished.value = true
        _currentScreen.value = Screen.POS
    }

    // User Mode & PIN Management
    fun verifyOwnerPin(rawPin: String): Boolean {
        return PreferencesManager.verifyPin(currentUserId, rawPin, storeProfile.value.ownerPinHash)
    }

    fun setOwnerPin(rawPin: String) {
        val hash = PreferencesManager.hashPin(currentUserId, rawPin)
        updateStoreProfile(storeProfile.value.copy(ownerPinHash = hash))
    }

    fun addCustomCategory(rawName: String): String {
        return prefsManager.addCustomCategory(rawName)
    }

    fun addCustomUnit(rawName: String): String {
        return prefsManager.addCustomUnit(rawName)
    }

    fun setShowSupplierSection(visible: Boolean) {
        prefsManager.saveStoreProfile(
            storeProfile.value.copy(showSupplierSectionInProductForm = visible)
        )
    }

    fun switchUserMode(mode: String) {
        val targetMode = if (mode == "kasir") "kasir" else "owner"
        if (targetMode == "kasir" && !prefsManager.hasExplicitKasirTabCustomization()) {
            val resetProfile = storeProfile.value.copy(
                userMode = "kasir",
                kasirShowProducts = false,
                kasirShowDashboard = false,
                kasirShowExpenses = false
            )
            prefsManager.saveStoreProfile(resetProfile)
            viewModelScope.launch {
                if (syncRepository.upsertStoreSettings(resetProfile, prefsManager.hasSeededCafeSamples()).isSuccess) {
                    markSyncedNow()
                }
            }
        } else {
            prefsManager.setUserMode(targetMode)
        }
        if (targetMode == "kasir") {
            val profile = storeProfile.value
            val current = _currentScreen.value
            if (((current == Screen.PRODUCTS || current == Screen.ADD_EDIT_PRODUCT) && !profile.kasirShowProducts) ||
                (current == Screen.DASHBOARD && !profile.kasirShowDashboard) ||
                (current == Screen.EXPENSES && !profile.kasirShowExpenses)
            ) {
                _currentScreen.value = Screen.POS
            }
        }
    }

    fun updateKasirPermissions(
        showProducts: Boolean,
        showDashboard: Boolean,
        showExpenses: Boolean
    ) {
        prefsManager.markExplicitKasirTabCustomization()
        updateStoreProfile(
            storeProfile.value.copy(
                kasirShowProducts = showProducts,
                kasirShowDashboard = showDashboard,
                kasirShowExpenses = showExpenses
            )
        )
    }

    // Cart operations
    fun addToCart(product: Product, quantity: Double = 1.0): Boolean {
        if (quantity <= 0.0) return false
        val currentList = _cart.value.toMutableList()
        val index = currentList.indexOfFirst { it.product.id == product.id }
        val existingQty = if (index >= 0) currentList[index].quantity else 0.0
        val newQty = existingQty + quantity
        if (!product.isUnlimitedStock && newQty > product.stock + 0.0001) {
            return false
        }
        if (index >= 0) {
            currentList[index] = currentList[index].copy(quantity = newQty)
        } else {
            currentList.add(CartItem(product, quantity))
        }
        _cart.value = currentList
        return true
    }

    fun updateCartQuantity(productId: Long, newQuantity: Double): Boolean {
        val currentList = _cart.value.toMutableList()
        val index = currentList.indexOfFirst { it.product.id == productId }
        if (index < 0) return false
        val existing = currentList[index]
        if (newQuantity <= 0.0) {
            currentList.removeAt(index)
            _cart.value = currentList
            return true
        }
        if (!existing.product.isUnlimitedStock && newQuantity > existing.product.stock + 0.0001) {
            return false
        }
        currentList[index] = existing.copy(quantity = newQuantity)
        _cart.value = currentList
        return true
    }

    fun removeFromCart(productId: Long) {
        _cart.value = _cart.value.filterNot { it.product.id == productId }
    }

    fun clearCart() {
        val profile = storeProfile.value
        _cart.value = emptyList()
        customerName.value = ""
        customerPhone.value = ""
        discountMode.value = profile.discountMode
        manualDiscount.value = formatDefaultDiscount(profile)
        manualPpnAmount.value = ""
        isPpnAuto.value = profile.ppnMode == "auto"
        ppnRate.value = profile.defaultPpnRate
        cashReceivedInput.value = ""
        selectedPaymentMethod.value = "Tunai"
        paymentProofUri.value = null
    }

    // Calculations for Cart & Checkout
    val cartSubtotal: Double
        get() = _cart.value.sumOf { it.subtotal }

    fun calculateDiscountAmount(subtotal: Double, mode: String, input: String): Double {
        if (input.isBlank()) return 0.0
        return if (mode == "percent") {
            val pct = input.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
            subtotal * (pct / 100.0)
        } else {
            FormatUtils.parseNumberFromDotted(input).coerceAtMost(subtotal)
        }
    }

    val discountAmount: Double
        get() = calculateDiscountAmount(cartSubtotal, discountMode.value, manualDiscount.value)

    val calculatedPpnAmount: Double
        get() = when {
            isPpnAuto.value -> {
                val afterDiscount = maxOf(0.0, cartSubtotal - discountAmount)
                (afterDiscount * (ppnRate.value / 100.0))
            }
            manualPpnAmount.value.isNotBlank() -> FormatUtils.parseNumberFromDotted(manualPpnAmount.value)
            else -> 0.0
        }

    val totalPayable: Double
        get() = maxOf(0.0, (cartSubtotal - discountAmount) + calculatedPpnAmount)

    val cashReceivedAmount: Double
        get() = FormatUtils.parseNumberFromDotted(cashReceivedInput.value)

    val changeAmount: Double
        get() = if (selectedPaymentMethod.value == "Tunai") {
            maxOf(0.0, cashReceivedAmount - totalPayable)
        } else {
            0.0
        }

    fun setExactCash() {
        cashReceivedInput.value = FormatUtils.formatInputDotted(totalPayable.toInt().toString())
    }

    fun addQuickCash(amount: Double) {
        val current = FormatUtils.parseNumberFromDotted(cashReceivedInput.value)
        cashReceivedInput.value = FormatUtils.formatInputDotted((current + amount).toInt().toString())
    }

    // Checkout process
    fun processCheckout(onSuccess: (Transaction) -> Unit) {
        val items = _cart.value
        if (items.isEmpty()) return
        if (!LicenseManager.isProActivated()) {
            val currentTxCount = allTransactions.value.size
            if (currentTxCount >= LicenseManager.MAX_TRIAL_TRANSACTIONS) {
                trialLimitDialogMessage.value =
                    "Batas Uji Coba Tercapai!\nVersi Trial dibatasi maksimal ${LicenseManager.MAX_TRIAL_TRANSACTIONS} kali transaksi. Silakan aktivasi lisensi PRO untuk melanjutkan transaksi kasir tanpa batas."
                showActivationDialog.value = true
                return
            }
        }

        val now = System.currentTimeMillis()
        val prefix = storeProfile.value.receiptPrefix.trim().ifBlank { "LK" }.uppercase()
        val codePrefix = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(now))
        val randomSuffix = (100..999).random()
        val code = "$prefix-$codePrefix-$randomSuffix"

        val transactionItems = items.map {
            TransactionItem(
                productId = it.product.id,
                productName = it.product.name,
                category = it.product.category,
                unit = it.product.unit,
                costPrice = it.product.costPrice,
                sellingPrice = it.product.sellingPrice,
                quantity = it.quantity,
                subtotal = it.subtotal
            )
        }

        val effectiveCashReceived = if (selectedPaymentMethod.value == "Tunai") {
            if (cashReceivedAmount > 0) cashReceivedAmount else totalPayable
        } else {
            totalPayable
        }

        val effectiveChange = if (selectedPaymentMethod.value == "Tunai" && effectiveCashReceived > totalPayable) {
            effectiveCashReceived - totalPayable
        } else {
            0.0
        }

        val isPaid = selectedPaymentMethod.value != "Kasbon"

        val discountNoteText = when {
            discountAmount <= 0.0 -> ""
            discountMode.value == "percent" -> "Diskon ${manualDiscount.value}%"
            else -> "Diskon Langsung"
        }

        val attachedProof = if (selectedPaymentMethod.value == "Transfer" || selectedPaymentMethod.value == "QRIS") {
            paymentProofUri.value
        } else {
            null
        }

        val transaction = Transaction(
            transactionCode = code,
            timestamp = now,
            subtotal = cartSubtotal,
            discount = discountAmount,
            discountNote = discountNoteText,
            ppnRate = if (isPpnAuto.value) ppnRate.value else 0.0,
            ppnAmount = calculatedPpnAmount,
            total = totalPayable,
            paymentMethod = selectedPaymentMethod.value,
            cashReceived = effectiveCashReceived,
            changeAmount = effectiveChange,
            customerName = customerName.value.trim(),
            customerPhone = customerPhone.value.trim(),
            isPaid = isPaid,
            itemsJson = TransactionItem.listToJsonString(transactionItems),
            paymentProofUri = attachedProof,
            syncId = UUID.randomUUID().toString(),
            updatedAt = now,
            isSynced = false
        )

        viewModelScope.launch {
            val id = transactionDao.insert(transaction)
            val savedTx = transaction.copy(id = id)

            items.forEach { item ->
                if (!item.product.isUnlimitedStock) {
                    val updatedStock = maxOf(0.0, item.product.stock - item.quantity)
                    productDao.updateStock(item.product.id, updatedStock, now, isSynced = false)
                }
            }

            clearCart()

            activeReceiptTransaction.value = savedTx
            _currentScreen.value = Screen.RECEIPT_VIEW
            onSuccess(savedTx)

            // Sync transaction & atomic stock decrements in background
            launch {
                if (syncRepository.createTransaction(savedTx).isSuccess) {
                    transactionDao.markSynced(savedTx.id)
                }
                items.forEach { item ->
                    if (!item.product.isUnlimitedStock && item.product.syncId.isNotBlank()) {
                        if (syncRepository.decrementProductStock(item.product.syncId, item.quantity).isSuccess) {
                            productDao.markSynced(item.product.id)
                        }
                    }
                }
                markSyncedNow()
            }
        }
    }

    // Product CRUD
    fun saveProduct(
        id: Long = 0,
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
    ) {
        if (id == 0L && !LicenseManager.isProActivated()) {
            val currentProductCount = allProducts.value.size
            if (currentProductCount >= LicenseManager.MAX_TRIAL_PRODUCTS) {
                trialLimitDialogMessage.value =
                    "Batas Produk Uji Coba Tercapai!\nVersi Trial dibatasi maksimal ${LicenseManager.MAX_TRIAL_PRODUCTS} produk. Silakan aktivasi lisensi PRO untuk menambahkan produk tanpa batas."
                showActivationDialog.value = true
                return
            }
        }

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = if (id != 0L) productDao.getProductById(id) else null
            val resolvedSyncId = existing?.syncId?.takeIf { it.isNotBlank() }
                ?: deterministicCafeSyncId(barcode)
                ?: UUID.randomUUID().toString()
            val resolvedCreatedAt = existing?.createdAt ?: now

            val product = Product(
                id = id,
                name = name.trim(),
                category = category.trim(),
                unit = unit.trim(),
                barcode = barcode.trim(),
                costPrice = costPrice,
                sellingPrice = sellingPrice,
                stock = if (isUnlimitedStock) 0.0 else stock,
                isUnlimitedStock = isUnlimitedStock,
                minStockAlert = minStockAlert,
                supplierName = supplierName.trim(),
                supplierPhone = supplierPhone.trim(),
                imageUri = imageUri,
                createdAt = resolvedCreatedAt,
                syncId = resolvedSyncId,
                updatedAt = now,
                isSynced = false
            )
            val finalId = if (id == 0L) {
                productDao.insert(product)
            } else {
                productDao.update(product)
                id
            }
            val savedProduct = product.copy(id = finalId)
            productToEdit.value = null
            _currentScreen.value = Screen.PRODUCTS

            launch {
                if (syncRepository.upsertProduct(savedProduct).isSuccess) {
                    productDao.markSynced(savedProduct.id)
                    markSyncedNow()
                }
            }
        }
    }

    fun loadDemoSampleProducts(onCompleted: ((Int) -> Unit)? = null) {
        viewModelScope.launch {
            var insertedCount = 0
            val insertedProducts = mutableListOf<Product>()
            cafeSampleProducts().forEach { item ->
                val existing = productDao.getProductByBarcode(item.barcode)
                    ?: productDao.getProductBySyncId(item.syncId)
                if (existing == null) {
                    val newId = productDao.insert(item)
                    insertedProducts += item.copy(id = newId)
                    insertedCount++
                }
            }
            prefsManager.markCafeSamplesSeeded()
            onCompleted?.invoke(insertedCount)

            if (insertedProducts.isNotEmpty()) {
                launch {
                    insertedProducts.forEach { prod ->
                        if (syncRepository.upsertProduct(prod).isSuccess) {
                            productDao.markSynced(prod.id)
                        }
                    }
                    syncRepository.upsertStoreSettings(storeProfile.value, catalogSeeded = true)
                    markSyncedNow()
                }
            }
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            productDao.delete(product)
            if (product.syncId.isNotBlank()) {
                launch {
                    if (syncRepository.deleteProduct(product.syncId).isSuccess) {
                        markSyncedNow()
                    }
                }
            }
        }
    }

    fun quickUpdateStock(product: Product, delta: Double) {
        if (product.isUnlimitedStock) return
        val newStock = maxOf(0.0, product.stock + delta)
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            productDao.updateStock(product.id, newStock, now, isSynced = false)
            val updatedProduct = product.copy(stock = newStock, updatedAt = now, isSynced = false)
            if (updatedProduct.syncId.isNotBlank()) {
                launch {
                    if (syncRepository.upsertProduct(updatedProduct).isSuccess) {
                        productDao.markSynced(updatedProduct.id)
                        markSyncedNow()
                    }
                }
            }
        }
    }

    // Expense
    fun addExpense(title: String, category: String, amount: Double, note: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val expense = Expense(
                title = title.trim(),
                category = category.trim(),
                amount = amount,
                timestamp = now,
                note = note.trim(),
                syncId = UUID.randomUUID().toString(),
                updatedAt = now,
                isSynced = false
            )
            val id = expenseDao.insert(expense)
            val savedExpense = expense.copy(id = id)
            launch {
                if (syncRepository.upsertExpense(savedExpense).isSuccess) {
                    expenseDao.markSynced(savedExpense.id)
                    markSyncedNow()
                }
            }
        }
    }

    fun updateExpense(
        id: Long,
        title: String,
        category: String,
        amount: Double,
        note: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = expenseDao.getAllExpensesOnce().firstOrNull { it.id == id }
            val resolvedSyncId = existing?.syncId?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
            val expense = Expense(
                id = id,
                title = title.trim(),
                category = category.trim(),
                amount = amount,
                timestamp = timestamp,
                note = note.trim(),
                syncId = resolvedSyncId,
                updatedAt = now,
                isSynced = false
            )
            expenseDao.update(expense)
            launch {
                if (syncRepository.upsertExpense(expense).isSuccess) {
                    expenseDao.markSynced(expense.id)
                    markSyncedNow()
                }
            }
        }
    }

    fun deleteExpense(expense: Expense) {
        viewModelScope.launch {
            expenseDao.delete(expense)
            if (expense.syncId.isNotBlank()) {
                launch {
                    if (syncRepository.deleteExpense(expense.syncId).isSuccess) {
                        markSyncedNow()
                    }
                }
            }
        }
    }

    // Mark Kasbon as Paid
    fun markTransactionAsPaid(transaction: Transaction) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            transactionDao.updatePaymentStatus(transaction.id, true, now, isSynced = false)
            if (activeReceiptTransaction.value?.id == transaction.id) {
                activeReceiptTransaction.value = transaction.copy(isPaid = true, updatedAt = now)
            }
            if (transaction.syncId.isNotBlank()) {
                launch {
                    if (syncRepository.markTransactionPaid(transaction.syncId, true).isSuccess) {
                        transactionDao.markSynced(transaction.id)
                        markSyncedNow()
                    }
                }
            }
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            ImageUtils.deleteInternalImage(transaction.paymentProofUri)
            transactionDao.delete(transaction)
            if (activeReceiptTransaction.value?.id == transaction.id) {
                activeReceiptTransaction.value = null
                _currentScreen.value = Screen.HISTORY
            }
            if (transaction.syncId.isNotBlank()) {
                launch {
                    if (syncRepository.deleteTransaction(transaction.syncId).isSuccess) {
                        markSyncedNow()
                    }
                }
            }
        }
    }

    // Settings
    fun updateStoreProfile(profile: StoreProfile) {
        val old = storeProfile.value
        prefsManager.saveStoreProfile(profile)
        // Sync active checkout defaults when tax/discount settings change
        if (old.ppnMode != profile.ppnMode || old.defaultPpnRate != profile.defaultPpnRate) {
            isPpnAuto.value = profile.ppnMode == "auto"
            ppnRate.value = profile.defaultPpnRate
        }
        if (old.discountMode != profile.discountMode || old.defaultDiscountValue != profile.defaultDiscountValue) {
            discountMode.value = profile.discountMode
            manualDiscount.value = formatDefaultDiscount(profile)
        }
        viewModelScope.launch {
            if (syncRepository.upsertStoreSettings(profile, prefsManager.hasSeededCafeSamples()).isSuccess) {
                markSyncedNow()
            }
        }
    }

    fun setThemeMode(mode: String) {
        updateStoreProfile(storeProfile.value.copy(themeMode = mode))
    }

    fun setLanguage(lang: String) {
        updateStoreProfile(storeProfile.value.copy(language = lang))
    }

    fun setCurrency(code: String) {
        updateStoreProfile(storeProfile.value.copy(currencyCode = code))
    }

    fun updateLastBackupTimestamp(timestamp: Long = System.currentTimeMillis()) {
        prefsManager.updateLastBackupTimestamp(timestamp)
    }

    companion object {
        fun factory(
            context: Context,
            currentUserId: String,
            connectedEmail: String
        ): ViewModelProvider.Factory {
            val appContext = context.applicationContext
            return viewModelFactory {
                initializer {
                    val db = AppDatabase.getDatabase(appContext)
                    val firestoreDb = FirebaseFirestore.getInstance(
                        appContext.getString(R.string.firestore_database_id)
                    )
                    LakuKasirViewModel(
                        currentUserId = currentUserId,
                        connectedEmail = connectedEmail,
                        productDao = db.productDao(),
                        transactionDao = db.transactionDao(),
                        expenseDao = db.expenseDao(),
                        prefsManager = PreferencesManager(appContext),
                        syncRepository = FirestoreSyncRepository(firestoreDb)
                    )
                }
            }
        }
    }
}
