package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.DeletedTransaction
import com.example.data.model.StoreProfile
import com.example.data.model.Transaction
import kotlinx.coroutines.launch
import com.example.ui.LakuKasirViewModel
import com.example.ui.Screen
import com.example.ui.components.AppBottomBar
import com.example.ui.components.AppTopBar
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.PaymentProofDialog
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldGreenDark
import com.example.ui.theme.EmeraldGreenPrimary
import com.example.ui.theme.StatusDebt
import com.example.ui.theme.StatusPaid
import com.example.util.FormatUtils
import com.example.util.HistoryDateFilter
import com.example.util.HistoryDatePreset
import com.example.util.LakuStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: LakuKasirViewModel,
    storeProfile: StoreProfile,
    onNavigate: (Screen) -> Unit,
    onOpenSettings: () -> Unit,
    onSelectTransaction: (Transaction) -> Unit
) {
    val context = LocalContext.current
    val lang = storeProfile.language
    val transactions by viewModel.allTransactions.collectAsState()
    val deletedTransactions by viewModel.deletedTransactions.collectAsState()
    val cart by viewModel.cart.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("all") } // all, paid, debt
    var selectedDatePreset by remember { mutableStateOf(HistoryDatePreset.ALL) }
    var customUtcDateMillis by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var transactionToDelete by remember { mutableStateOf<Transaction?>(null) }
    var proofTransaction by remember { mutableStateOf<Transaction?>(null) }
    var showDeletedDialog by remember { mutableStateOf(false) }

    val activeDateRange = remember(selectedDatePreset, customUtcDateMillis, transactions.size) {
        HistoryDateFilter.dateRangeForPreset(
            preset = selectedDatePreset,
            customUtcDateMillis = customUtcDateMillis
        )
    }

    val dateFilteredTransactions = remember(transactions, activeDateRange) {
        transactions.filter { tx ->
            HistoryDateFilter.matchesDateRange(tx.timestamp, activeDateRange)
        }
    }

    val filtered = remember(dateFilteredTransactions, searchQuery, selectedFilter) {
        dateFilteredTransactions.filter { tx ->
            val matchesQuery = searchQuery.isBlank() ||
                    tx.transactionCode.contains(searchQuery, ignoreCase = true) ||
                    tx.customerName.contains(searchQuery, ignoreCase = true) ||
                    tx.customerPhone.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (selectedFilter) {
                "paid" -> tx.isPaid
                "debt" -> !tx.isPaid
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    val isKasirMode = storeProfile.userMode == "kasir"
    val bg = MaterialTheme.colorScheme.background

    Scaffold(
        containerColor = bg,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            AppTopBar(
                title = LakuStrings.get("nav_history", lang),
                storeProfile = storeProfile,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            AppBottomBar(
                currentScreen = Screen.HISTORY,
                cartItemCount = cart.size,
                lang = lang,
                onNavigate = onNavigate,
                showProducts = !isKasirMode || storeProfile.kasirShowProducts,
                showExpenses = !isKasirMode || storeProfile.kasirShowExpenses,
                showDashboard = !isKasirMode || storeProfile.kasirShowDashboard
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(innerPadding)
                .background(bg)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            // Search Bar (+ Deleted History Restore button for Owner Mode)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactSearchBar(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = LakuStrings.get("search_history", lang),
                    searchContentDescription = LakuStrings.get("search", lang),
                    clearContentDescription = LakuStrings.get("clear", lang),
                    modifier = Modifier.weight(1f)
                )

                if (!isKasirMode) {
                    val hasDeleted = deletedTransactions.isNotEmpty()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasDeleted) EmeraldGreenPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (hasDeleted) EmeraldGreenPrimary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            IconButton(
                                onClick = { showDeletedDialog = true },
                                modifier = Modifier.testTag("history_deleted_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestoreFromTrash,
                                    contentDescription = LakuStrings.get("deleted_tx_history_title", lang),
                                    tint = if (hasDeleted) EmeraldGreenDark else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (hasDeleted) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 4.dp, end = 4.dp)
                                        .clip(CircleShape)
                                        .background(DangerRed)
                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (deletedTransactions.size > 99) "99+" else deletedTransactions.size.toString(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Date Filter Chips (Semua Tanggal, Hari Ini, Kemarin, 7 Hari, Pilih Tanggal)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedDatePreset == HistoryDatePreset.ALL,
                        onClick = { selectedDatePreset = HistoryDatePreset.ALL },
                        label = { Text(LakuStrings.get("history_date_all", lang), fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldGreenDark,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("history_date_all")
                    )
                }
                item {
                    FilterChip(
                        selected = selectedDatePreset == HistoryDatePreset.TODAY,
                        onClick = { selectedDatePreset = HistoryDatePreset.TODAY },
                        label = { Text(LakuStrings.get("history_date_today", lang), fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldGreenDark,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("history_date_today")
                    )
                }
                item {
                    FilterChip(
                        selected = selectedDatePreset == HistoryDatePreset.YESTERDAY,
                        onClick = { selectedDatePreset = HistoryDatePreset.YESTERDAY },
                        label = { Text(LakuStrings.get("history_date_yesterday", lang), fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldGreenDark,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("history_date_yesterday")
                    )
                }
                item {
                    FilterChip(
                        selected = selectedDatePreset == HistoryDatePreset.LAST_7_DAYS,
                        onClick = { selectedDatePreset = HistoryDatePreset.LAST_7_DAYS },
                        label = { Text(LakuStrings.get("history_date_week", lang), fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldGreenDark,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("history_date_week")
                    )
                }
                item {
                    val isCustomSelected = selectedDatePreset == HistoryDatePreset.CUSTOM && customUtcDateMillis != null
                    val customLabel = if (isCustomSelected) {
                        HistoryDateFilter.formatLocalDayLabel(customUtcDateMillis!!, lang)
                    } else {
                        LakuStrings.get("history_date_pick", lang)
                    }
                    FilterChip(
                        selected = isCustomSelected,
                        onClick = { showDatePicker = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = LakuStrings.get("history_date_pick", lang),
                                tint = if (isCustomSelected) Color.White else EmeraldGreenDark,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        trailingIcon = if (isCustomSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = LakuStrings.get("history_date_clear", lang),
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            customUtcDateMillis = null
                                            selectedDatePreset = HistoryDatePreset.ALL
                                        }
                                )
                            }
                        } else null,
                        label = { Text(customLabel, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldGreenDark,
                            selectedLabelColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("history_date_pick")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Filter Chips (Semua, Lunas, Kasbon)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = selectedFilter == "all",
                    onClick = { selectedFilter = "all" },
                    label = { Text("${LakuStrings.get("filter_all", lang)} (${dateFilteredTransactions.size})", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EmeraldGreenPrimary,
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                FilterChip(
                    selected = selectedFilter == "paid",
                    onClick = { selectedFilter = "paid" },
                    label = { Text("${LakuStrings.get("filter_paid", lang)} (${dateFilteredTransactions.count { it.isPaid }})", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StatusPaid,
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                )

                FilterChip(
                    selected = selectedFilter == "debt",
                    onClick = { selectedFilter = "debt" },
                    label = { Text("${LakuStrings.get("filter_debt", lang)} (${dateFilteredTransactions.count { !it.isPaid }})", fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StatusDebt,
                        selectedLabelColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            if (selectedDatePreset != HistoryDatePreset.ALL && filtered.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                val dateCaption = when (selectedDatePreset) {
                    HistoryDatePreset.TODAY -> LakuStrings.get("history_date_today", lang)
                    HistoryDatePreset.YESTERDAY -> LakuStrings.get("history_date_yesterday", lang)
                    HistoryDatePreset.LAST_7_DAYS -> LakuStrings.get("history_date_week", lang)
                    HistoryDatePreset.CUSTOM -> customUtcDateMillis?.let {
                        HistoryDateFilter.formatLocalDayLabel(it, lang)
                    } ?: ""
                    HistoryDatePreset.ALL -> ""
                }
                val filteredTotal = filtered.sumOf { it.total }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldGreenPrimary.copy(alpha = 0.09f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$dateCaption • ${filtered.size} ${LakuStrings.get("history_date_summary_count", lang)}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldGreenDark
                        )
                        Text(
                            text = FormatUtils.formatRupiah(filteredTotal),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = EmeraldGreenDark
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // List of Transactions
            if (transactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                tint = EmeraldGreenPrimary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = LakuStrings.get("no_transactions_title", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = LakuStrings.get("no_transactions_desc", lang),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { onNavigate(Screen.POS) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(LakuStrings.get("open_cashier_menu", lang), fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = LakuStrings.get("no_matching_transactions", lang),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (selectedDatePreset != HistoryDatePreset.ALL) {
                            OutlinedButton(
                                onClick = {
                                    selectedDatePreset = HistoryDatePreset.ALL
                                    customUtcDateMillis = null
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("history_reset_date_button")
                            ) {
                                Text(LakuStrings.get("history_date_reset_btn", lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(filtered, key = { it.id }) { tx ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTransaction(tx) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = tx.transactionCode,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = FormatUtils.formatDateTime(tx.timestamp, lang),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    // Status Badge (Lunas / Kasbon)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (tx.isPaid) StatusPaid.copy(alpha = 0.12f) else StatusDebt.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = if (tx.isPaid) LakuStrings.get("paid_badge", lang) else LakuStrings.get("debt_badge", lang),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (tx.isPaid) StatusPaid else StatusDebt,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Items summary
                                Text(
                                    text = "${tx.items.size} item: " + tx.items.take(3).joinToString(", ") { "${it.productName} (${it.quantity.toInt()}x)" } +
                                            if (tx.items.size > 3) "..." else "",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )

                                if (tx.customerName.isNotBlank() || tx.customerPhone.isNotBlank()) {
                                    Text(
                                        text = "${LakuStrings.get("customer_prefix", lang)} ${tx.customerName.ifBlank { "-" }}${if (tx.customerPhone.isNotBlank()) " • ${tx.customerPhone}" else ""}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${LakuStrings.get("method_prefix", lang)} ${LakuStrings.translatePaymentMethod(tx.paymentMethod, lang)}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = FormatUtils.formatRupiah(tx.total),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp,
                                            color = EmeraldGreenDark
                                        )
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        // If Kasbon, provide direct "Tandai Lunas" button for Owner only
                                        if (!isKasirMode && !tx.isPaid) {
                                            Button(
                                                onClick = { viewModel.markTransactionAsPaid(tx) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier
                                                    .height(32.dp)
                                                    .testTag("history_mark_paid_${tx.id}")
                                            ) {
                                                Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(LakuStrings.get("mark_paid_btn", lang), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }

                                        // WhatsApp shortcut
                                        if (tx.customerPhone.isNotBlank()) {
                                            IconButton(
                                                onClick = {
                                                    FormatUtils.openWhatsApp(
                                                        context,
                                                        tx.customerPhone,
                                                        "Halo ${tx.customerName.ifBlank { "Pelanggan" }}, kami dari ${storeProfile.storeName} terkait transaksi ${tx.transactionCode} sejumlah ${FormatUtils.formatRupiah(tx.total)}."
                                                    )
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(imageVector = Icons.Default.Call, contentDescription = "WhatsApp", tint = Color(0xFF25D366))
                                            }
                                        }

                                        // View Receipt Icon
                                        IconButton(
                                            onClick = { onSelectTransaction(tx) },
                                            modifier = Modifier
                                                .size(32.dp)
                                                .testTag("history_view_receipt_${tx.id}")
                                        ) {
                                            Icon(imageVector = Icons.Default.ReceiptLong, contentDescription = LakuStrings.get("view_receipt", lang), tint = EmeraldGreenPrimary)
                                        }

                                        // Delete transaction (Owner Mode only)
                                        if (!isKasirMode) {
                                            IconButton(
                                                onClick = { transactionToDelete = tx },
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .testTag("history_delete_tx_${tx.id}")
                                            ) {
                                                Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = LakuStrings.get("delete", lang), tint = DangerRed)
                                            }
                                        }
                                    }
                                }

                                if (!tx.paymentProofUri.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { proofTransaction = tx },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(34.dp)
                                            .testTag("history_view_proof_${tx.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Image,
                                            contentDescription = null,
                                            tint = EmeraldGreenDark,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = LakuStrings.get("view_payment_proof", lang),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = EmeraldGreenDark
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Delete Dialog (Owner Mode only)
    if (!isKasirMode && transactionToDelete != null) {
        val tx = transactionToDelete!!
        AlertDialog(
            onDismissRequest = { transactionToDelete = null },
            title = { Text(LakuStrings.get("delete_tx_title", lang), fontWeight = FontWeight.Bold) },
            text = { Text("${LakuStrings.get("delete_tx_confirm", lang)} ${tx.transactionCode}?") },
            confirmButton = {
                Button(
                    onClick = {
                        val archivedSnapshot = DeletedTransaction(
                            transaction = tx,
                            deletedAt = System.currentTimeMillis()
                        )
                        viewModel.deleteTransaction(tx)
                        transactionToDelete = null
                        scope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            val result = snackbarHostState.showSnackbar(
                                message = "${LakuStrings.get("tx_deleted_snackbar", lang)} ${tx.transactionCode}",
                                actionLabel = LakuStrings.get("restore_btn", lang),
                                duration = SnackbarDuration.Long
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.restoreDeletedTransaction(archivedSnapshot)
                                Toast.makeText(
                                    context,
                                    "${LakuStrings.get("tx_restored_toast", lang)} ${tx.transactionCode}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(LakuStrings.get("delete", lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { transactionToDelete = null }) {
                    Text(LakuStrings.get("cancel", lang))
                }
            }
        )
    }

    // Deleted Transactions Restore Dialog (Owner Mode only)
    if (!isKasirMode && showDeletedDialog) {
        DeletedTransactionsDialog(
            deletedTransactions = deletedTransactions,
            lang = lang,
            onDismiss = { showDeletedDialog = false },
            onRestore = { record ->
                viewModel.restoreDeletedTransaction(record)
                Toast.makeText(
                    context,
                    "${LakuStrings.get("tx_restored_toast", lang)} ${record.transaction.transactionCode}",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onPermanentDelete = { record ->
                viewModel.permanentlyDeleteArchivedTransaction(record)
            },
            onEmptyAll = {
                viewModel.clearDeletedTransactions()
            }
        )
    }

    if (proofTransaction != null && !proofTransaction!!.paymentProofUri.isNullOrBlank()) {
        val pTx = proofTransaction!!
        PaymentProofDialog(
            proofUri = pTx.paymentProofUri!!,
            transactionCode = pTx.transactionCode,
            paymentMethod = pTx.paymentMethod,
            amountTotal = pTx.total,
            lang = lang,
            onDismiss = { proofTransaction = null }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = customUtcDateMillis ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedUtc ->
                            customUtcDateMillis = pickedUtc
                            selectedDatePreset = HistoryDatePreset.CUSTOM
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("history_date_picker_confirm")
                ) {
                    Text(LakuStrings.get("done", lang), fontWeight = FontWeight.Bold, color = EmeraldGreenDark)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.testTag("history_date_picker_cancel")
                ) {
                    Text(LakuStrings.get("cancel", lang))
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
}

@Composable
private fun DeletedTransactionsDialog(
    deletedTransactions: List<DeletedTransaction>,
    lang: String,
    onDismiss: () -> Unit,
    onRestore: (DeletedTransaction) -> Unit,
    onPermanentDelete: (DeletedTransaction) -> Unit,
    onEmptyAll: () -> Unit
) {
    var recordToPermanentDelete by remember { mutableStateOf<DeletedTransaction?>(null) }
    var showEmptyConfirm by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 580.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(EmeraldGreenPrimary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestoreFromTrash,
                                contentDescription = null,
                                tint = EmeraldGreenDark,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = LakuStrings.get("deleted_tx_history_title", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = LakuStrings.get("deleted_tx_history_desc", lang),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = LakuStrings.get("close", lang),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))

                if (deletedTransactions.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestoreFromTrash,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = LakuStrings.get("deleted_tx_empty_title", lang),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = LakuStrings.get("deleted_tx_empty_desc", lang),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = deletedTransactions,
                            key = { "${it.transaction.syncId}_${it.deletedAt}" }
                        ) { record ->
                            val tx = record.transaction
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                ),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = tx.transactionCode,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = FormatUtils.formatDateTime(tx.timestamp, lang),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "${LakuStrings.get("deleted_at_prefix", lang)} ${FormatUtils.formatDateTime(record.deletedAt, lang)}",
                                                fontSize = 10.5.sp,
                                                color = DangerRed
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (tx.isPaid) StatusPaid.copy(alpha = 0.12f) else StatusDebt.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                text = if (tx.isPaid) LakuStrings.get("paid_badge", lang) else LakuStrings.get("debt_badge", lang),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.5.sp,
                                                color = if (tx.isPaid) StatusPaid else StatusDebt,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    val itemsText = tx.items.take(3).joinToString(", ") {
                                        "${it.productName} (${it.quantity.toInt()}x)"
                                    } + if (tx.items.size > 3) "..." else ""
                                    Text(
                                        text = "${tx.items.size} item: $itemsText",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (tx.customerName.isNotBlank()) {
                                        Text(
                                            text = "${LakuStrings.get("customer_prefix", lang)} ${tx.customerName}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = LakuStrings.translatePaymentMethod(tx.paymentMethod, lang),
                                                fontSize = 10.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = FormatUtils.formatRupiah(tx.total),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 14.5.sp,
                                                color = EmeraldGreenDark
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { recordToPermanentDelete = record },
                                                modifier = Modifier.testTag("deleted_tx_permanent_delete_${tx.syncId}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteForever,
                                                    contentDescription = LakuStrings.get("delete_permanent_btn", lang),
                                                    tint = DangerRed,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Button(
                                                onClick = { onRestore(record) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                                modifier = Modifier
                                                    .height(40.dp)
                                                    .testTag("deleted_tx_restore_${tx.syncId}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Restore,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = LakuStrings.get("restore_btn", lang),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (deletedTransactions.isNotEmpty()) {
                        TextButton(
                            onClick = { showEmptyConfirm = true },
                            modifier = Modifier.testTag("deleted_tx_empty_all")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = null,
                                tint = DangerRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = LakuStrings.get("empty_trash_btn", lang),
                                color = DangerRed,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(LakuStrings.get("close", lang), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (recordToPermanentDelete != null) {
        val target = recordToPermanentDelete!!
        AlertDialog(
            onDismissRequest = { recordToPermanentDelete = null },
            title = { Text(LakuStrings.get("delete_permanent_title", lang), fontWeight = FontWeight.Bold) },
            text = {
                Text("${LakuStrings.get("delete_permanent_confirm", lang)} ${target.transaction.transactionCode}")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPermanentDelete(target)
                        recordToPermanentDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(LakuStrings.get("delete_permanent_btn", lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToPermanentDelete = null }) {
                    Text(LakuStrings.get("cancel", lang))
                }
            }
        )
    }

    if (showEmptyConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyConfirm = false },
            title = { Text(LakuStrings.get("empty_trash_title", lang), fontWeight = FontWeight.Bold) },
            text = { Text(LakuStrings.get("empty_trash_confirm", lang)) },
            confirmButton = {
                Button(
                    onClick = {
                        onEmptyAll()
                        showEmptyConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(LakuStrings.get("empty_trash_btn", lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyConfirm = false }) {
                    Text(LakuStrings.get("cancel", lang))
                }
            }
        )
    }
}
