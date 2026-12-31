package com.example.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import com.example.data.model.CashDrawerDayRecord
import com.example.data.model.DeletedTransaction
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
import com.example.util.CashSoundNotifier
import com.example.util.FormatUtils
import com.example.util.HistoryDateFilter
import com.example.util.ImageUtils
import com.example.util.LicenseManager
import com.example.util.TransactionAlertCoordinator
import com.example.service.TransactionMonitorService
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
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
    private val syncRepository: FirestoreSyncRepository,
    private val appContext: Context? = null
) : ViewModel() {

    val storeProfile: StateFlow<StoreProfile> = prefsManager.storeProfile
    val customCategories: StateFlow<List<String>> = prefsManager.customCategories
    val customUnits: StateFlow<List<String>> = prefsManager.customUnits
    val customExpenseCategories: StateFlow<List<String>> = prefsManager.customExpenseCategories
    val todayCashDrawer: StateFlow<CashDrawerDayRecord> = prefsManager.todayCashDrawer

    val isProLicense: StateFlow<Boolean> = LicenseManager.isProFlow

    private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _lastCloudSyncTimestamp = MutableStateFlow(prefsManager.getLastCloudSyncTimestamp())
    val lastCloudSyncTimestamp: StateFlow<Long> = _lastCloudSyncTimestamp.asStateFlow()

    private val _pendingBackupCount = MutableStateFlow(0)
    val pendingBackupCount: StateFlow<Int> = _pendingBackupCount.asStateFlow()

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

    // Deleted Transactions Archive Flow (for restoring accidentally deleted transactions)
    val deletedTransactions: StateFlow<List<DeletedTransaction>> = prefsManager.deletedTransactions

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
    val customTransactionDateUtcMillis = MutableStateFlow<Long?>(null)

    // Active product for edit
    val productToEdit = MutableStateFlow<Product?>(null)

    // Last completed transaction for Receipt view
    val activeReceiptTransaction = MutableStateFlow<Transaction?>(null)

    // Period filter for Dashboard: "today", "week", "month", "all"
    val dashboardPeriod = MutableStateFlow("today")

    // Real-time incoming transaction alert banner stream (shared across ViewModel & TransactionMonitorService)
    val incomingTransactionAlerts: SharedFlow<Transaction> = TransactionAlertCoordinator.incomingEvents

    private var syncJobsStarted = false
    private val syncJobs = mutableListOf<Job>()
    private val syncFlushMutex = Mutex()
    private val reorderMutex = Mutex()
    private var pendingOrderSyncJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var hasCompletedInitialTxServerSync = false
    private var hasBackfilledProductMetadata = false
    private val notifiedTxSyncIds = HashSet<String>()

    init {
        registerConnectivityObserver()
        viewModelScope.launch {
            backfillMissingSyncIds()
            refreshPendingBackupCount()
            bootstrapAndStartCloudSync()
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val ctx = appContext ?: return true
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    private fun registerConnectivityObserver() {
        val ctx = appContext ?: return
        try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    viewModelScope.launch {
                        if (currentUserId.isNotBlank() && hasPendingLocalChanges()) {
                            flushUnsyncedQueue(forceSettingsPush = false)
                        }
                    }
                }
            }
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
        } catch (_: Exception) {
            // Safe fallback if system service or callback registration is unavailable
        }
    }

    private suspend fun hasPendingLocalChanges(): Boolean {
        refreshPendingBackupCount()
        return _pendingBackupCount.value > 0
    }

    private suspend fun refreshPendingBackupCount() {
        val unsyncedProducts = productDao.getAllProductsOnce().count { !it.isSynced }
        val unsyncedTransactions = transactionDao.getAllTransactionsOnce().count { !it.isSynced && it.items.isNotEmpty() }
        val unsyncedExpenses = expenseDao.getAllExpensesOnce().count { !it.isSynced }
        val pendingDeletes = prefsManager.getPendingDeletes().size
        val pendingSettings = if (prefsManager.hasPendingSettingsSync()) 1 else 0
        _pendingBackupCount.value = unsyncedProducts + unsyncedTransactions + unsyncedExpenses + pendingDeletes + pendingSettings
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
                    val settingsRes = syncRepository.upsertStoreSettings(
                        profile = storeProfile.value,
                        catalogSeeded = prefsManager.hasSeededCafeSamples()
                    )
                    if (settingsRes.isFailure) {
                        prefsManager.setPendingSettingsSync(true)
                    } else {
                        prefsManager.setPendingSettingsSync(false)
                    }
                    val allFlushed = flushUnsyncedQueue(forceSettingsPush = false)
                    if (settingsRes.isSuccess && allFlushed) {
                        markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError("Sebagian data menunggu koneksi")
                    }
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
                    if (prefsManager.hasPendingSettingsSync()) {
                        syncRepository.upsertStoreSettings(
                            profile = storeProfile.value,
                            catalogSeeded = cloudSettings.catalogSeeded || prefsManager.hasSeededCafeSamples()
                        ).onSuccess {
                            prefsManager.setPendingSettingsSync(false)
                        }
                    }
                    val allFlushed = flushUnsyncedQueue(forceSettingsPush = false)
                    if (allFlushed) {
                        markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError("Sebagian data menunggu koneksi")
                    }
                }
            },
            onFailure = { error ->
                // Offline fallback: still seed 4 cafe samples locally if brand new install
                if (!prefsManager.hasSeededCafeSamples() && productDao.getProductCount() == 0) {
                    cafeSampleProducts().forEach { productDao.insert(it) }
                    prefsManager.markCafeSamplesSeeded()
                }
                refreshPendingBackupCount()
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
                        if (prefsManager.hasPendingSettingsSync()) {
                            if (!result.isFromCache) {
                                launch { flushUnsyncedQueue(forceSettingsPush = true) }
                            }
                        } else {
                            result.items.firstOrNull()?.let { cloudSettings ->
                                applyCloudSettingsToLocal(cloudSettings)
                                if (!result.isFromCache && !hasPendingLocalChanges()) {
                                    markSyncedNow()
                                }
                            }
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
                        if (!result.isFromCache) {
                            if (hasPendingLocalChanges()) {
                                launch { flushUnsyncedQueue(forceSettingsPush = false) }
                            } else {
                                markSyncedNow()
                            }
                        } else {
                            refreshPendingBackupCount()
                        }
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
                        if (!result.isFromCache) {
                            if (hasPendingLocalChanges()) {
                                launch { flushUnsyncedQueue(forceSettingsPush = false) }
                            } else {
                                markSyncedNow()
                            }
                        } else {
                            refreshPendingBackupCount()
                        }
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
                        if (!result.isFromCache) {
                            if (hasPendingLocalChanges()) {
                                launch { flushUnsyncedQueue(forceSettingsPush = false) }
                            } else {
                                markSyncedNow()
                            }
                        } else {
                            refreshPendingBackupCount()
                        }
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
        var nextNewDisplayOrder = (localList.minOfOrNull { it.displayOrder } ?: 0) - 1
        val isOwnerDevice = storeProfile.value.userMode != "kasir"
        val backfillQueue = mutableListOf<Product>()

        for (cp in cloudItems) {
            cloudIds.add(cp.syncId)
            if (prefsManager.isPendingDelete("product", cp.syncId)) continue
            if (cp.category.isNotBlank()) prefsManager.addCustomCategory(cp.category)
            if (cp.unit.isNotBlank()) prefsManager.addCustomUnit(cp.unit)
            val existing = localBySyncId[cp.syncId]
                ?: localList.firstOrNull {
                    cp.barcode.isNotBlank() &&
                        it.barcode.equals(cp.barcode, ignoreCase = true) &&
                        cp.syncId.startsWith("cafe_")
                }

            val cloudUpdatedAt = cp.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
            val materializedImage = ImageUtils.materializeCloudImageIfNeeded(
                context = appContext,
                syncId = cp.syncId,
                imageKey = cp.imageKey,
                existingImageUri = existing?.imageUri,
                existingUpdatedAt = existing?.updatedAt ?: 0L,
                cloudUpdatedAt = cloudUpdatedAt
            )

            if (existing == null) {
                val resolvedOrder = cp.displayOrder ?: nextNewDisplayOrder--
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
                    imageUri = materializedImage,
                    createdAt = cp.clientCreatedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    syncId = cp.syncId,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true,
                    displayOrder = resolvedOrder
                )
                productDao.insert(newProd)
            } else if (!existing.isSynced && isFromServer) {
                // Local offline change pending upload: push local version up
                val toPush = if (existing.syncId == cp.syncId) existing else existing.copy(syncId = cp.syncId)
                if (syncRepository.upsertProduct(toPush).isSuccess) {
                    productDao.update(toPush.copy(isSynced = true))
                }
            } else {
                val resolvedOrder = cp.displayOrder ?: existing.displayOrder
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
                    imageUri = materializedImage,
                    updatedAt = cloudUpdatedAt,
                    isSynced = true,
                    displayOrder = resolvedOrder
                )
                if (updated != existing) {
                    productDao.update(updated)
                }

                if (isFromServer && existing.isSynced) {
                    val hasLocalUserPhoto = existing.imageUri?.startsWith("/") == true &&
                        !existing.imageUri.substringAfterLast('/').startsWith("cloud_") &&
                        File(existing.imageUri).exists()
                    val needsPhotoBackfill = cp.imageKey.isBlank() && hasLocalUserPhoto
                    val needsOrderBackfill = isOwnerDevice && cp.displayOrder == null
                    if (needsPhotoBackfill || needsOrderBackfill) {
                        backfillQueue += updated
                    }
                }
            }
        }

        if (isFromServer) {
            localList.forEach { localProd ->
                if (localProd.isSynced && localProd.syncId.isNotBlank() && localProd.syncId !in cloudIds) {
                    ImageUtils.deleteInternalImage(localProd.imageUri)
                    productDao.delete(localProd)
                }
            }

            if (isOwnerDevice && !hasBackfilledProductMetadata) {
                hasBackfilledProductMetadata = true
                val latestLocal = productDao.getAllProductsOnce()
                val hasDuplicateOrders = latestLocal.size > 1 &&
                    latestLocal.map { it.displayOrder }.toSet().size < latestLocal.size

                val toUpload = LinkedHashMap<String, Product>()
                backfillQueue.forEach { p ->
                    if (p.syncId.isNotBlank()) toUpload[p.syncId] = p
                }

                if (hasDuplicateOrders) {
                    val now = System.currentTimeMillis()
                    val normalized = latestLocal.mapIndexed { idx, prod ->
                        if (prod.displayOrder != idx) {
                            prod.copy(displayOrder = idx, updatedAt = now, isSynced = false).also { updated ->
                                if (updated.syncId.isNotBlank()) toUpload[updated.syncId] = updated
                            }
                        } else {
                            prod
                        }
                    }
                    if (toUpload.isNotEmpty()) {
                        productDao.updateAll(normalized)
                    }
                }

                if (toUpload.isNotEmpty() && isNetworkAvailable()) {
                    viewModelScope.launch {
                        toUpload.values.forEach { prod ->
                            if (syncRepository.upsertProduct(prod).isSuccess) {
                                productDao.markSynced(prod.id)
                            }
                        }
                        refreshPendingBackupCount()
                    }
                }
            }
        }
    }

    private suspend fun mergeCloudTransactions(cloudItems: List<CloudTransaction>, isFromServer: Boolean) {
        val localList = transactionDao.getAllTransactionsOnce()
        val localBySyncId = localList.associateBy { it.syncId }
        val cloudIds = HashSet<String>()
        val newlySyncedTransactions = mutableListOf<Transaction>()
        val nowMs = System.currentTimeMillis()

        for (ct in cloudItems) {
            cloudIds.add(ct.syncId)
            if (prefsManager.isPendingDelete("tx", ct.syncId)) continue
            val existing = localBySyncId[ct.syncId]
            val cloudUpdatedAt = ct.updatedAt?.toDate()?.time ?: nowMs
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
                val insertedId = transactionDao.insert(newTx)
                val savedNewTx = newTx.copy(id = insertedId)
                if (shouldNotifyIncomingTransaction(
                        hasCompletedInitialSync = hasCompletedInitialTxServerSync,
                        existingExists = false,
                        isPendingDelete = false,
                        txTimestamp = ct.txTimestamp,
                        nowMillis = nowMs
                    ) && notifiedTxSyncIds.add(ct.syncId) &&
                    TransactionAlertCoordinator.tryClaimTransactionAlert(ct.syncId)
                ) {
                    newlySyncedTransactions += savedNewTx
                } else {
                    TransactionAlertCoordinator.markHandled(ct.syncId)
                }
            } else {
                TransactionAlertCoordinator.markHandled(ct.syncId)
                if (!existing.isSynced && isFromServer) {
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
        }

        if (isFromServer) {
            localList.forEach { localTx ->
                if (localTx.isSynced && localTx.syncId.isNotBlank() && localTx.syncId !in cloudIds) {
                    ImageUtils.deleteInternalImage(localTx.paymentProofUri)
                    transactionDao.delete(localTx)
                }
            }
            if (!hasCompletedInitialTxServerSync) {
                hasCompletedInitialTxServerSync = true
            }
        }

        if (newlySyncedTransactions.isNotEmpty()) {
            val latestTx = newlySyncedTransactions.maxByOrNull { it.timestamp } ?: newlySyncedTransactions.first()
            val profile = storeProfile.value
            TransactionAlertCoordinator.dispatchIncomingTransactionAlert(
                context = appContext,
                tx = latestTx,
                soundEnabled = profile.transactionSoundEnabled,
                presetKey = profile.transactionSoundPreset,
                lang = profile.language
            )
        }
    }

    private suspend fun mergeCloudExpenses(cloudItems: List<CloudExpense>, isFromServer: Boolean) {
        val localList = expenseDao.getAllExpensesOnce()
        val localBySyncId = localList.associateBy { it.syncId }
        val cloudIds = HashSet<String>()

        for (ce in cloudItems) {
            cloudIds.add(ce.syncId)
            if (prefsManager.isPendingDelete("expense", ce.syncId)) continue
            if (ce.category.isNotBlank()) prefsManager.addCustomExpenseCategory(ce.category)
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

    private suspend fun flushUnsyncedQueue(forceSettingsPush: Boolean = false): Boolean = syncFlushMutex.withLock {
        if (currentUserId.isBlank()) return@withLock false
        if (!isNetworkAvailable()) {
            refreshPendingBackupCount()
            _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
            return@withLock false
        }

        _syncState.value = SyncState.Syncing
        var allSuccess = true
        var lastErrorMsg: String? = null

        // 1. Pending Deletes (so deleted offline records don't resurrect)
        prefsManager.getPendingDeletes().forEach { (type, syncId) ->
            val res = when (type) {
                "product" -> syncRepository.deleteProduct(syncId)
                "tx" -> syncRepository.deleteTransaction(syncId)
                "expense" -> syncRepository.deleteExpense(syncId)
                else -> Result.success(Unit)
            }
            if (res.isSuccess) {
                prefsManager.removePendingDelete(type, syncId)
            } else {
                allSuccess = false
                lastErrorMsg = res.exceptionOrNull()?.localizedMessage
            }
        }

        // 2. Pending Settings
        if (forceSettingsPush || prefsManager.hasPendingSettingsSync()) {
            val settingsResult = syncRepository.upsertStoreSettings(
                profile = storeProfile.value,
                catalogSeeded = prefsManager.hasSeededCafeSamples()
            )
            if (settingsResult.isSuccess) {
                prefsManager.setPendingSettingsSync(false)
            } else {
                prefsManager.setPendingSettingsSync(true)
                allSuccess = false
                lastErrorMsg = settingsResult.exceptionOrNull()?.localizedMessage
            }
        }

        // 3. Unsynced Products (new, edited, or stock changed)
        productDao.getAllProductsOnce().filter { !it.isSynced }.forEach { product ->
            val res = syncRepository.upsertProduct(product)
            if (res.isSuccess) {
                productDao.markSynced(product.id)
            } else {
                allSuccess = false
                lastErrorMsg = res.exceptionOrNull()?.localizedMessage
            }
        }

        // 4. Unsynced Transactions (new offline transactions or offline Kasbon payments)
        transactionDao.getAllTransactionsOnce().filter { !it.isSynced && it.items.isNotEmpty() }.forEach { tx ->
            val res = syncRepository.createTransaction(tx)
            if (res.isSuccess) {
                transactionDao.markSynced(tx.id)
            } else {
                allSuccess = false
                lastErrorMsg = res.exceptionOrNull()?.localizedMessage
            }
        }

        // 5. Unsynced Expenses
        expenseDao.getAllExpensesOnce().filter { !it.isSynced }.forEach { expense ->
            val res = syncRepository.upsertExpense(expense)
            if (res.isSuccess) {
                expenseDao.markSynced(expense.id)
            } else {
                allSuccess = false
                lastErrorMsg = res.exceptionOrNull()?.localizedMessage
            }
        }

        refreshPendingBackupCount()
        if (allSuccess && _pendingBackupCount.value == 0) {
            markSyncedNow()
            return@withLock true
        } else {
            _syncState.value = SyncState.OfflineOrError(lastErrorMsg ?: "Menunggu koneksi internet")
            return@withLock false
        }
    }

    private fun markSyncedNow() {
        val now = System.currentTimeMillis()
        prefsManager.setLastCloudSyncTimestamp(now)
        _lastCloudSyncTimestamp.value = now
        _syncState.value = SyncState.Synced(now)
    }

    fun triggerManualSync(onCompleted: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val success = flushUnsyncedQueue(forceSettingsPush = true)
            onCompleted?.invoke(success)
        }
    }

    override fun onCleared() {
        super.onCleared()
        syncJobs.forEach { it.cancel() }
        networkCallback?.let { cb ->
            try {
                val cm = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
            }
        }
        networkCallback = null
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
            isSynced = false,
            displayOrder = 0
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
            isSynced = false,
            displayOrder = 1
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
            isSynced = false,
            displayOrder = 2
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
            isSynced = false,
            displayOrder = 3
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

    fun addCustomExpenseCategory(rawName: String): String {
        return prefsManager.addCustomExpenseCategory(rawName)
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
            prefsManager.setPendingSettingsSync(true)
            viewModelScope.launch {
                refreshPendingBackupCount()
                if (!isNetworkAvailable()) {
                    _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                    return@launch
                }
                val res = syncRepository.upsertStoreSettings(resetProfile, prefsManager.hasSeededCafeSamples())
                if (res.isSuccess) {
                    prefsManager.setPendingSettingsSync(false)
                    refreshPendingBackupCount()
                    if (_pendingBackupCount.value == 0) markSyncedNow()
                } else {
                    _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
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
        customTransactionDateUtcMillis.value = null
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
        val txTimestamp = HistoryDateFilter.combineUtcDateWithCurrentTime(
            utcDateMillis = customTransactionDateUtcMillis.value,
            nowMillis = now
        )
        val prefix = storeProfile.value.receiptPrefix.trim().ifBlank { "LK" }.uppercase()
        val codePrefix = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(txTimestamp))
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
            timestamp = txTimestamp,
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
            notifiedTxSyncIds.add(transaction.syncId)
            TransactionAlertCoordinator.markHandled(transaction.syncId)
            val id = transactionDao.insert(transaction)
            val savedTx = transaction.copy(id = id)

            if (storeProfile.value.transactionSoundEnabled) {
                CashSoundNotifier.playCashRegisterSound(
                    context = appContext,
                    presetKey = storeProfile.value.transactionSoundPreset
                )
            }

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
            refreshPendingBackupCount()
            launch {
                if (!isNetworkAvailable()) {
                    _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                    return@launch
                }
                var allOk = true
                var errMsg: String? = null
                val txRes = syncRepository.createTransaction(savedTx)
                if (txRes.isSuccess) {
                    transactionDao.markSynced(savedTx.id)
                } else {
                    allOk = false
                    errMsg = txRes.exceptionOrNull()?.localizedMessage
                }
                items.forEach { item ->
                    if (!item.product.isUnlimitedStock && item.product.syncId.isNotBlank()) {
                        val stockRes = syncRepository.decrementProductStock(item.product.syncId, item.quantity)
                        if (stockRes.isSuccess) {
                            productDao.markSynced(item.product.id)
                        } else {
                            allOk = false
                            errMsg = stockRes.exceptionOrNull()?.localizedMessage
                        }
                    }
                }
                refreshPendingBackupCount()
                if (allOk && _pendingBackupCount.value == 0) {
                    markSyncedNow()
                } else if (!allOk) {
                    _syncState.value = SyncState.OfflineOrError(errMsg ?: "Menunggu koneksi internet")
                }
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
        imageUri: String?,
        desiredPosition1Based: Int? = null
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
            val resolvedDisplayOrder = existing?.displayOrder ?: ((productDao.getMinDisplayOrder() ?: 0) - 1)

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
                isSynced = false,
                displayOrder = resolvedDisplayOrder
            )
            val finalId = if (id == 0L) {
                productDao.insert(product)
            } else {
                productDao.update(product)
                id
            }
            val shiftedProducts = if (desiredPosition1Based != null) {
                reorderMutex.withLock {
                    applyProductPositionInternal(finalId, desiredPosition1Based)
                }
            } else {
                emptyList()
            }
            val savedProduct = (productDao.getProductById(finalId) ?: product.copy(id = finalId))
            productToEdit.value = null
            _currentScreen.value = Screen.PRODUCTS
            refreshPendingBackupCount()

            launch {
                if (!isNetworkAvailable()) {
                    _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                    return@launch
                }
                var allOk = true
                var lastErr: String? = null
                val res = syncRepository.upsertProduct(savedProduct)
                if (res.isSuccess) {
                    productDao.markSynced(savedProduct.id)
                } else {
                    allOk = false
                    lastErr = res.exceptionOrNull()?.localizedMessage
                }
                shiftedProducts.filter { it.id != savedProduct.id && it.syncId.isNotBlank() }.forEach { shifted ->
                    val orderRes = syncRepository.updateProductOrder(shifted.syncId, shifted.displayOrder)
                        .let { r -> if (r.isFailure) syncRepository.upsertProduct(shifted) else r }
                    if (orderRes.isSuccess) {
                        productDao.markSynced(shifted.id)
                    } else {
                        allOk = false
                        lastErr = orderRes.exceptionOrNull()?.localizedMessage
                    }
                }
                refreshPendingBackupCount()
                if (allOk && _pendingBackupCount.value == 0) {
                    markSyncedNow()
                } else if (!allOk) {
                    _syncState.value = SyncState.OfflineOrError(lastErr ?: "Offline")
                }
            }
        }
    }

    fun moveProductPosition(product: Product, visibleList: List<Product>, delta: Int) {
        val visibleIdx = visibleList.indexOfFirst { it.id == product.id }
        if (visibleIdx < 0) return
        val targetVisibleIdx = visibleIdx + delta
        if (targetVisibleIdx !in visibleList.indices) return
        val neighbor = visibleList[targetVisibleIdx]

        viewModelScope.launch {
            val changed = reorderMutex.withLock {
                val fullList = productDao.getAllProductsOnce().toMutableList()
                val idxA = fullList.indexOfFirst { it.id == product.id }
                val idxB = fullList.indexOfFirst { it.id == neighbor.id }
                if (idxA < 0 || idxB < 0) return@withLock emptyList()
                val itemA = fullList[idxA]
                fullList[idxA] = fullList[idxB]
                fullList[idxB] = itemA
                val now = System.currentTimeMillis()
                val modified = mutableListOf<Product>()
                val reindexed = fullList.mapIndexed { index, item ->
                    if (item.displayOrder != index) {
                        item.copy(displayOrder = index, updatedAt = now, isSynced = false).also { modified += it }
                    } else {
                        item
                    }
                }
                if (modified.isNotEmpty()) {
                    productDao.updateAll(reindexed)
                }
                modified
            }
            if (changed.isEmpty()) return@launch
            refreshPendingBackupCount()
            scheduleProductOrderCloudSync()
        }
    }

    private fun scheduleProductOrderCloudSync() {
        pendingOrderSyncJob?.cancel()
        pendingOrderSyncJob = viewModelScope.launch {
            delay(250L)
            if (!isNetworkAvailable()) {
                _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                return@launch
            }
            val unsynced = productDao.getAllProductsOnce().filter { !it.isSynced && it.syncId.isNotBlank() }
            if (unsynced.isEmpty()) return@launch
            var allOk = true
            var lastErr: String? = null
            unsynced.forEach { prod ->
                val res = syncRepository.updateProductOrder(prod.syncId, prod.displayOrder)
                    .let { r -> if (r.isFailure) syncRepository.upsertProduct(prod) else r }
                if (res.isSuccess) {
                    productDao.markSynced(prod.id)
                } else {
                    allOk = false
                    lastErr = res.exceptionOrNull()?.localizedMessage
                }
            }
            refreshPendingBackupCount()
            if (allOk && _pendingBackupCount.value == 0) {
                markSyncedNow()
            } else if (!allOk) {
                _syncState.value = SyncState.OfflineOrError(lastErr ?: "Offline")
            }
        }
    }

    private suspend fun applyProductPositionInternal(productId: Long, targetPosition1Based: Int): List<Product> {
        val fullList = productDao.getAllProductsOnce().toMutableList()
        val currentIndex = fullList.indexOfFirst { it.id == productId }
        if (currentIndex < 0 || fullList.size <= 1) return emptyList()
        val targetIndex = (targetPosition1Based - 1).coerceIn(0, fullList.lastIndex)
        if (currentIndex != targetIndex) {
            val item = fullList.removeAt(currentIndex)
            fullList.add(targetIndex, item)
        }
        val now = System.currentTimeMillis()
        val changed = mutableListOf<Product>()
        val reindexed = fullList.mapIndexed { index, prod ->
            if (prod.displayOrder != index) {
                prod.copy(displayOrder = index, updatedAt = now, isSynced = false).also { changed += it }
            } else {
                prod
            }
        }
        if (changed.isNotEmpty()) {
            productDao.updateAll(reindexed)
        }
        return changed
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
                refreshPendingBackupCount()
                launch {
                    if (!isNetworkAvailable()) {
                        _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                        return@launch
                    }
                    var allOk = true
                    insertedProducts.forEach { prod ->
                        if (syncRepository.upsertProduct(prod).isSuccess) {
                            productDao.markSynced(prod.id)
                        } else {
                            allOk = false
                        }
                    }
                    if (syncRepository.upsertStoreSettings(storeProfile.value, catalogSeeded = true).isFailure) {
                        allOk = false
                    }
                    refreshPendingBackupCount()
                    if (allOk && _pendingBackupCount.value == 0) {
                        markSyncedNow()
                    } else if (!allOk) {
                        _syncState.value = SyncState.OfflineOrError("Sebagian data menunggu koneksi")
                    }
                }
            }
        }
    }

    fun deleteProduct(product: Product) {
        viewModelScope.launch {
            if (product.syncId.isNotBlank()) {
                prefsManager.addPendingDelete("product", product.syncId)
            }
            productDao.delete(product)
            refreshPendingBackupCount()
            if (product.syncId.isNotBlank()) {
                launch {
                    if (!isNetworkAvailable()) {
                        _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                        return@launch
                    }
                    val res = syncRepository.deleteProduct(product.syncId)
                    if (res.isSuccess) {
                        prefsManager.removePendingDelete("product", product.syncId)
                        refreshPendingBackupCount()
                        if (_pendingBackupCount.value == 0) markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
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
            refreshPendingBackupCount()
            val updatedProduct = product.copy(stock = newStock, updatedAt = now, isSynced = false)
            if (updatedProduct.syncId.isNotBlank()) {
                launch {
                    if (!isNetworkAvailable()) {
                        _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                        return@launch
                    }
                    val res = syncRepository.upsertProduct(updatedProduct)
                    if (res.isSuccess) {
                        productDao.markSynced(updatedProduct.id)
                        refreshPendingBackupCount()
                        if (_pendingBackupCount.value == 0) markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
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
            refreshPendingBackupCount()
            launch {
                if (!isNetworkAvailable()) {
                    _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                    return@launch
                }
                val res = syncRepository.upsertExpense(savedExpense)
                if (res.isSuccess) {
                    expenseDao.markSynced(savedExpense.id)
                    refreshPendingBackupCount()
                    if (_pendingBackupCount.value == 0) markSyncedNow()
                } else {
                    _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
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
            refreshPendingBackupCount()
            launch {
                if (!isNetworkAvailable()) {
                    _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                    return@launch
                }
                val res = syncRepository.upsertExpense(expense)
                if (res.isSuccess) {
                    expenseDao.markSynced(expense.id)
                    refreshPendingBackupCount()
                    if (_pendingBackupCount.value == 0) markSyncedNow()
                } else {
                    _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
                }
            }
        }
    }

    fun deleteExpense(expense: Expense) {
        viewModelScope.launch {
            if (expense.syncId.isNotBlank()) {
                prefsManager.addPendingDelete("expense", expense.syncId)
            }
            expenseDao.delete(expense)
            refreshPendingBackupCount()
            if (expense.syncId.isNotBlank()) {
                launch {
                    if (!isNetworkAvailable()) {
                        _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                        return@launch
                    }
                    val res = syncRepository.deleteExpense(expense.syncId)
                    if (res.isSuccess) {
                        prefsManager.removePendingDelete("expense", expense.syncId)
                        refreshPendingBackupCount()
                        if (_pendingBackupCount.value == 0) markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
                    }
                }
            }
        }
    }

    // Opening Cash Drawer (Modal Kembalian Laci - separated from Operational Expenses)
    fun refreshTodayCashDrawerIfDateChanged() {
        prefsManager.refreshTodayCashDrawerIfNeeded()
    }

    fun saveOpeningCashDrawer(amount: Double, note: String) {
        prefsManager.saveTodayCashDrawer(amount, note)
    }

    fun getAllCashDrawerRecords(): List<CashDrawerDayRecord> {
        return prefsManager.getAllCashDrawerRecords()
    }

    fun mergeRestoredCashDrawerRecords(records: List<CashDrawerDayRecord>) {
        prefsManager.mergeRestoredCashDrawerRecords(records)
    }

    // Mark Kasbon as Paid
    fun markTransactionAsPaid(transaction: Transaction) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            transactionDao.updatePaymentStatus(transaction.id, true, now, isSynced = false)
            if (activeReceiptTransaction.value?.id == transaction.id) {
                activeReceiptTransaction.value = transaction.copy(isPaid = true, updatedAt = now)
            }
            refreshPendingBackupCount()
            if (transaction.syncId.isNotBlank()) {
                launch {
                    if (!isNetworkAvailable()) {
                        _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                        return@launch
                    }
                    val res = syncRepository.markTransactionPaid(transaction.syncId, true)
                    if (res.isSuccess) {
                        transactionDao.markSynced(transaction.id)
                        refreshPendingBackupCount()
                        if (_pendingBackupCount.value == 0) markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
                    }
                }
            }
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        viewModelScope.launch {
            val evicted = prefsManager.archiveDeletedTransaction(transaction)
            evicted.forEach { ImageUtils.deleteInternalImage(it.transaction.paymentProofUri) }
            if (transaction.syncId.isNotBlank()) {
                prefsManager.addPendingDelete("tx", transaction.syncId)
            }
            transactionDao.delete(transaction)
            if (activeReceiptTransaction.value?.id == transaction.id) {
                activeReceiptTransaction.value = null
                _currentScreen.value = Screen.HISTORY
            }
            refreshPendingBackupCount()
            if (transaction.syncId.isNotBlank()) {
                launch {
                    if (!isNetworkAvailable()) {
                        _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                        return@launch
                    }
                    val res = syncRepository.deleteTransaction(transaction.syncId)
                    if (res.isSuccess) {
                        prefsManager.removePendingDelete("tx", transaction.syncId)
                        refreshPendingBackupCount()
                        if (_pendingBackupCount.value == 0) markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
                    }
                }
            }
        }
    }

    fun restoreDeletedTransaction(record: DeletedTransaction) {
        val original = record.transaction
        viewModelScope.launch {
            prefsManager.removeDeletedTransaction(original.syncId)
            if (original.syncId.isNotBlank()) {
                prefsManager.removePendingDelete("tx", original.syncId)
                TransactionAlertCoordinator.markHandled(original.syncId)
            }
            val existing = if (original.syncId.isNotBlank()) {
                transactionDao.getTransactionBySyncId(original.syncId)
            } else null

            val restoredId = if (existing == null) {
                val restored = original.copy(
                    id = 0,
                    updatedAt = System.currentTimeMillis(),
                    isSynced = false
                )
                transactionDao.insert(restored)
            } else {
                existing.id
            }

            refreshPendingBackupCount()

            if (original.syncId.isNotBlank()) {
                val txForCloud = original.copy(
                    id = restoredId,
                    updatedAt = System.currentTimeMillis(),
                    isSynced = false
                )
                launch {
                    if (!isNetworkAvailable()) {
                        _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                        return@launch
                    }
                    val res = syncRepository.createTransaction(txForCloud)
                    if (res.isSuccess) {
                        transactionDao.markSynced(restoredId)
                        refreshPendingBackupCount()
                        if (_pendingBackupCount.value == 0) markSyncedNow()
                    } else {
                        _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
                    }
                }
            }
        }
    }

    fun permanentlyDeleteArchivedTransaction(record: DeletedTransaction) {
        viewModelScope.launch {
            prefsManager.removeDeletedTransaction(record.transaction.syncId)
            ImageUtils.deleteInternalImage(record.transaction.paymentProofUri)
        }
    }

    fun clearDeletedTransactions() {
        viewModelScope.launch {
            val cleared = prefsManager.clearDeletedTransactions()
            cleared.forEach { ImageUtils.deleteInternalImage(it.transaction.paymentProofUri) }
        }
    }

    // Settings
    fun updateStoreProfile(profile: StoreProfile) {
        val old = storeProfile.value
        prefsManager.saveStoreProfile(profile)
        prefsManager.setPendingSettingsSync(true)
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
            refreshPendingBackupCount()
            if (!isNetworkAvailable()) {
                _syncState.value = SyncState.OfflineOrError("Menunggu koneksi internet")
                return@launch
            }
            val res = syncRepository.upsertStoreSettings(profile, prefsManager.hasSeededCafeSamples())
            if (res.isSuccess) {
                prefsManager.setPendingSettingsSync(false)
                refreshPendingBackupCount()
                if (_pendingBackupCount.value == 0) markSyncedNow()
            } else {
                _syncState.value = SyncState.OfflineOrError(res.exceptionOrNull()?.localizedMessage ?: "Offline")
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

    fun setTransactionSoundEnabled(enabled: Boolean) {
        prefsManager.setTransactionSoundEnabled(enabled)
        appContext?.let { ctx ->
            if (enabled) TransactionMonitorService.start(ctx)
            else TransactionMonitorService.stop(ctx)
        }
    }

    fun setTransactionSoundPreset(presetKey: String) {
        prefsManager.setTransactionSoundPreset(presetKey)
    }

    fun testTransactionSound(presetKey: String = storeProfile.value.transactionSoundPreset) {
        CashSoundNotifier.playCashRegisterSound(
            context = appContext,
            presetKey = presetKey,
            bypassCooldown = true
        )
    }

    fun updateLastBackupTimestamp(timestamp: Long = System.currentTimeMillis()) {
        prefsManager.updateLastBackupTimestamp(timestamp)
    }

    companion object {
        private const val INCOMING_TX_MAX_AGE_MS = 15 * 60 * 1000L

        fun shouldNotifyIncomingTransaction(
            hasCompletedInitialSync: Boolean,
            existingExists: Boolean,
            isPendingDelete: Boolean,
            txTimestamp: Long,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            if (!hasCompletedInitialSync || existingExists || isPendingDelete) return false
            if (txTimestamp <= 0L) return false
            val ageMs = nowMillis - txTimestamp
            return ageMs in -60_000L..INCOMING_TX_MAX_AGE_MS
        }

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
                        syncRepository = FirestoreSyncRepository(firestoreDb),
                        appContext = appContext
                    )
                }
            }
        }
    }
}
