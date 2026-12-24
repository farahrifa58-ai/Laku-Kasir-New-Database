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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Receipt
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
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CashDrawerCalculator
import com.example.data.model.Categories
import com.example.data.model.Expense
import com.example.data.model.StoreProfile
import com.example.ui.LakuKasirViewModel
import com.example.ui.Screen
import com.example.ui.components.AppBottomBar
import com.example.ui.components.AppTopBar
import com.example.ui.components.CompactSearchBar
import com.example.ui.components.OpeningCashDrawerDialog
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldGreenDark
import com.example.ui.theme.EmeraldGreenPrimary
import com.example.util.FormatUtils
import com.example.util.LakuStrings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseScreen(
    viewModel: LakuKasirViewModel,
    storeProfile: StoreProfile,
    onNavigate: (Screen) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lang = storeProfile.language
    val expenses by viewModel.allExpenses.collectAsState()
    val customExpenseCategories by viewModel.customExpenseCategories.collectAsState()
    val transactions by viewModel.allTransactions.collectAsState()
    val todayCashDrawer by viewModel.todayCashDrawer.collectAsState()
    val cart by viewModel.cart.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshTodayCashDrawerIfDateChanged()
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedPeriod by remember { mutableStateOf("all") } // "today", "week", "month", "all"
    var selectedCategoryFilter by remember { mutableStateOf("Semua") }

    // Dialog state
    var showExpenseDialog by remember { mutableStateOf(false) }
    var expenseToEdit by remember { mutableStateOf<Expense?>(null) }
    var expenseToDelete by remember { mutableStateOf<Expense?>(null) }
    var showCashDrawerDialog by remember { mutableStateOf(false) }

    // Filter calculations
    val nowMillis = System.currentTimeMillis()
    val startOfToday = CashDrawerCalculator.startOfDayMillis(nowMillis)
    val endOfToday = CashDrawerCalculator.endOfDayMillis(nowMillis)

    val startOfWeek = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -7)
    }.timeInMillis

    val startOfMonth = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val todayDrawerSummary = remember(todayCashDrawer.activeAmount, transactions, expenses, startOfToday, endOfToday) {
        CashDrawerCalculator.computeSummary(
            openingBalance = todayCashDrawer.activeAmount,
            transactions = transactions,
            expenses = expenses,
            startMillis = startOfToday,
            endMillis = endOfToday
        )
    }
    val todayDateFormatted = remember(nowMillis, lang) {
        SimpleDateFormat("dd MMM yyyy", LakuStrings.localeFor(lang)).format(Date(nowMillis))
    }

    val filteredExpenses = expenses.filter { expense ->
        val matchesPeriod = when (selectedPeriod) {
            "today" -> expense.timestamp >= startOfToday
            "week" -> expense.timestamp >= startOfWeek
            "month" -> expense.timestamp >= startOfMonth
            else -> true
        }
        val matchesCategory = selectedCategoryFilter == "Semua" || expense.category == selectedCategoryFilter
        val matchesSearch = searchQuery.isBlank() ||
                expense.title.contains(searchQuery, ignoreCase = true) ||
                expense.note.contains(searchQuery, ignoreCase = true) ||
                expense.category.contains(searchQuery, ignoreCase = true)

        matchesPeriod && matchesCategory && matchesSearch
    }

    val totalExpenseAmount = filteredExpenses.sumOf { it.amount }

    val bg = MaterialTheme.colorScheme.background
    Scaffold(
        containerColor = bg,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            AppTopBar(
                title = LakuStrings.get("expenses_title", lang),
                storeProfile = storeProfile,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            val isOwnerMode = storeProfile.userMode != "kasir"
            AppBottomBar(
                currentScreen = Screen.EXPENSES,
                cartItemCount = cart.size,
                lang = lang,
                onNavigate = onNavigate,
                showProducts = isOwnerMode || storeProfile.kasirShowProducts,
                showExpenses = isOwnerMode || storeProfile.kasirShowExpenses,
                showDashboard = isOwnerMode || storeProfile.kasirShowDashboard
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    expenseToEdit = null
                    showExpenseDialog = true
                },
                containerColor = EmeraldGreenPrimary,
                contentColor = Color.White,
                shape = CircleShape,
                modifier = Modifier.testTag("add_expense_fab")
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = LakuStrings.get("add_expense_title", lang))
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(innerPadding)
                .background(bg),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Compact Card: Saldo Awal Laci (Uang Kembalian) - separated from operational expenses
            item {
                val isDark = bg == com.example.ui.theme.DarkBackground
                val cardBg = if (isDark) Color(0xFF0F2419) else Color.White
                val badgeBg = if (isDark) Color(0xFF143D26) else Color(0xFFECFDF5)
                val badgeBorder = EmeraldGreenPrimary.copy(alpha = 0.3f)

                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.28f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("opening_cash_drawer_card")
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(EmeraldGreenPrimary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = null,
                                        tint = EmeraldGreenPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = LakuStrings.get("cash_drawer_card_title", lang),
                                        fontSize = 13.sp,
                                        letterSpacing = (-0.15).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val shiftSuffix = if (todayCashDrawer.note.isNotBlank()) " • ${todayCashDrawer.note}" else ""
                                    Text(
                                        text = "${LakuStrings.get("cash_drawer_shift_date_prefix", lang)} $todayDateFormatted$shiftSuffix",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            Button(
                                onClick = { showCashDrawerDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(35.dp)
                                    .testTag("edit_opening_cash_drawer_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = LakuStrings.get("cash_drawer_edit_btn", lang),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // Active Balance + Revision pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = FormatUtils.formatRupiah(todayCashDrawer.activeAmount),
                                fontSize = 21.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = EmeraldGreenDark
                            )

                            if (todayCashDrawer.history.isNotEmpty()) {
                                Surface(
                                    onClick = { showCashDrawerDialog = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = EmeraldGreenPrimary.copy(alpha = 0.1f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = null,
                                            tint = EmeraldGreenDark,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "${todayCashDrawer.history.size}${LakuStrings.get("cash_drawer_changes_suffix", lang)}",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = EmeraldGreenDark
                                        )
                                    }
                                }
                            }
                        }

                        // Clear distinction notice: Not an operational expense
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = badgeBg,
                            border = BorderStroke(0.8.dp, badgeBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = EmeraldGreenDark,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = LakuStrings.get("cash_drawer_not_expense_badge", lang),
                                    fontSize = 11.sp,
                                    letterSpacing = (-0.2).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EmeraldGreenDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        HorizontalDivider(thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant)

                        // Compact 3-column live drawer cash formula strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DrawerMiniMetric(
                                label = LakuStrings.get("cash_drawer_mini_in", lang),
                                value = FormatUtils.formatRupiah(todayDrawerSummary.cashSalesTotal),
                                valueColor = EmeraldGreenDark,
                                modifier = Modifier.weight(1f)
                            )
                            DrawerMiniMetric(
                                label = LakuStrings.get("cash_drawer_mini_out", lang),
                                value = FormatUtils.formatRupiah(todayDrawerSummary.cashExpensesTotal),
                                valueColor = DangerRed,
                                modifier = Modifier.weight(1f)
                            )
                            DrawerMiniMetric(
                                label = LakuStrings.get("cash_drawer_mini_drawer", lang),
                                value = FormatUtils.formatRupiah(todayDrawerSummary.expectedDrawerCash),
                                valueColor = if (todayDrawerSummary.expectedDrawerCash >= 0) EmeraldGreenPrimary else DangerRed,
                                isHighlighted = true,
                                modifier = Modifier.weight(1.06f)
                            )
                        }
                    }
                }
            }

            // Period selector tabs
            item {
                val periods = listOf(
                    "today" to LakuStrings.get("period_today", lang),
                    "week" to LakuStrings.get("period_week", lang),
                    "month" to LakuStrings.get("period_month", lang),
                    "all" to LakuStrings.get("period_all", lang)
                )

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(periods) { (key, label) ->
                        val isSelected = selectedPeriod == key
                        Surface(
                            onClick = { selectedPeriod = key },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) EmeraldGreenPrimary else MaterialTheme.colorScheme.surface,
                            border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 13.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Operational Expense Summary Card (Strictly excludes Saldo Awal Laci)
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)), // Soft rose red
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(DangerRed.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoneyOff,
                                        contentDescription = null,
                                        tint = DangerRed,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = LakuStrings.get("total_expenses", lang),
                                    fontSize = 12.sp,
                                    letterSpacing = (-0.15).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF991B1B),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = DangerRed.copy(alpha = 0.12f)
                                ) {
                                    Text(
                                        text = LakuStrings.get("expense_operational_badge", lang),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF991B1B),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = FormatUtils.formatRupiah(totalExpenseAmount),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DangerRed
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "• ${filteredExpenses.size} ${LakuStrings.get("expense_records_count", lang)}",
                                    fontSize = 11.sp,
                                    color = Color(0xFFB91C1C),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                expenseToEdit = null
                                showExpenseDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("record_expense_button")
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = LakuStrings.get("add_short", lang),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Search and Category Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactSearchBar(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = LakuStrings.get("search_expense_placeholder", lang),
                        searchContentDescription = LakuStrings.get("search", lang),
                        clearContentDescription = LakuStrings.get("clear", lang),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expense_search_input")
                    )

                    // Category horizontal list (built-in + custom + used categories)
                    val allCats = remember(customExpenseCategories, expenses) {
                        listOf("Semua") + Categories.mergeWithCustomExpenseCategories(
                            customExpenseCategories = customExpenseCategories + expenses.map { it.category }
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        items(allCats) { cat ->
                            val isSelected = selectedCategoryFilter == cat
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCategoryFilter = cat },
                                label = { Text(LakuStrings.translateExpenseCategory(cat, lang), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                ),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }
                    }
                }
            }

            // Section Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = LakuStrings.get("expense_records_title", lang),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "${filteredExpenses.size} ${LakuStrings.get("data_suffix", lang)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Empty state
            if (filteredExpenses.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Receipt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = LakuStrings.get("no_expenses_title", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = LakuStrings.get("no_expenses_desc", lang),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    expenseToEdit = null
                                    showExpenseDialog = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(LakuStrings.get("record_first_expense", lang))
                            }
                        }
                    }
                }
            } else {
                items(filteredExpenses, key = { it.id }) { expense ->
                    ExpenseItemCard(
                        expense = expense,
                        lang = lang,
                        onEdit = {
                            expenseToEdit = expense
                            showExpenseDialog = true
                        },
                        onDelete = {
                            expenseToDelete = expense
                        }
                    )
                }
            }
        }
    }

    // Add / Edit Expense Dialog
    if (showExpenseDialog) {
        AddEditExpenseDialog(
            initialExpense = expenseToEdit,
            customExpenseCategories = customExpenseCategories,
            lang = lang,
            onAddCustomCategory = { raw -> viewModel.addCustomExpenseCategory(raw) },
            onDismiss = {
                showExpenseDialog = false
                expenseToEdit = null
            },
            onSave = { id, title, category, amount, note, timestamp ->
                if (id == 0L) {
                    viewModel.addExpense(title, category, amount, note)
                } else {
                    viewModel.updateExpense(id, title, category, amount, note, timestamp)
                }
                showExpenseDialog = false
                expenseToEdit = null
            }
        )
    }

    // Opening Cash Drawer Modal Dialog
    if (showCashDrawerDialog) {
        OpeningCashDrawerDialog(
            currentRecord = todayCashDrawer,
            todayCashSales = todayDrawerSummary.cashSalesTotal,
            todayCashExpenses = todayDrawerSummary.cashExpensesTotal,
            lang = lang,
            onDismiss = { showCashDrawerDialog = false },
            onSave = { amount, note ->
                viewModel.saveOpeningCashDrawer(amount, note)
                showCashDrawerDialog = false
                Toast.makeText(
                    context,
                    LakuStrings.get("cash_drawer_saved_toast", lang),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // Delete Confirmation Dialog
    if (expenseToDelete != null) {
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            title = {
                Text(
                    text = LakuStrings.get("delete_expense_title", lang),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "${LakuStrings.get("delete_expense_confirm", lang)} '${expenseToDelete?.title}' (${FormatUtils.formatRupiah(expenseToDelete?.amount ?: 0.0)})"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        expenseToDelete?.let { viewModel.deleteExpense(it) }
                        expenseToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(LakuStrings.get("delete", lang), color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { expenseToDelete = null }) {
                    Text(LakuStrings.get("cancel", lang))
                }
            }
        )
    }
}

@Composable
private fun DrawerMiniMetric(
    label: String,
    value: String,
    valueColor: Color,
    isHighlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isHighlighted) EmeraldGreenPrimary.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                letterSpacing = (-0.15).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ExpenseItemCard(
    expense: Expense,
    lang: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val formattedDate = remember(expense.timestamp, lang) {
        FormatUtils.formatDateTime(expense.timestamp, lang)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DangerRed.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = null,
                        tint = DangerRed,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = expense.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Text(
                            text = "- ${FormatUtils.formatRupiah(expense.amount)}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.5.sp,
                            color = DangerRed,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formattedDate,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (expense.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${LakuStrings.get("note_prefix", lang)} ${expense.note}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Category pill + Action Buttons: Edit and Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = LakuStrings.translateExpenseCategory(expense.category, lang),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = onEdit,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = LakuStrings.get("edit", lang),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = LakuStrings.get("edit", lang),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = LakuStrings.get("delete", lang),
                            tint = DangerRed.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditExpenseDialog(
    initialExpense: Expense?,
    customExpenseCategories: List<String> = emptyList(),
    lang: String,
    onAddCustomCategory: (String) -> String = { it.trim() },
    onDismiss: () -> Unit,
    onSave: (id: Long, title: String, category: String, amount: Double, note: String, timestamp: Long) -> Unit
) {
    val context = LocalContext.current
    val isEdit = initialExpense != null
    var title by remember { mutableStateOf(initialExpense?.title ?: "") }
    var category by remember { mutableStateOf(initialExpense?.category ?: Categories.EXPENSE_CATEGORIES.first()) }
    var amountText by remember { mutableStateOf(initialExpense?.let { FormatUtils.formatNumberWithDots(it.amount) } ?: "") }
    var note by remember { mutableStateOf(initialExpense?.note ?: "") }
    var categoryExpanded by remember { mutableStateOf(false) }
    var isAddingCustomCategory by remember { mutableStateOf(false) }
    var customCategoryInput by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }

    val availableCategories = remember(customExpenseCategories, initialExpense?.category, category) {
        Categories.mergeWithCustomExpenseCategories(
            customExpenseCategories = customExpenseCategories + listOfNotNull(category.takeIf { it.isNotBlank() }),
            extraSelected = initialExpense?.category
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (isEdit) Color(0xFFE0F2FE) else Color(0xFFFEF2F2)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isEdit) Icons.Default.Edit else Icons.Default.Add,
                        contentDescription = null,
                        tint = if (isEdit) Color(0xFF0284C7) else DangerRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isEdit) LakuStrings.get("edit_expense_title", lang) else LakuStrings.get("add_expense_title", lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (errorText.isNotBlank()) {
                    Text(
                        text = errorText,
                        color = DangerRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Nama / Keterangan Pengeluaran
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorText = ""
                    },
                    label = { Text(LakuStrings.get("expense_name_label", lang), fontSize = 12.sp) },
                    placeholder = { Text(LakuStrings.get("expense_name_placeholder", lang), fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                // Category selector dropdown (with manual add option)
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = if (isAddingCustomCategory) {
                            customCategoryInput.ifBlank { LakuStrings.get("add_custom_category_option", lang) }
                        } else {
                            LakuStrings.translateExpenseCategory(category, lang)
                        },
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(LakuStrings.get("expense_category_label", lang), fontSize = 12.sp) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded)
                        },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("expense_category_dropdown"),
                        shape = RoundedCornerShape(10.dp)
                    )

                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.heightIn(max = 260.dp)
                    ) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Add,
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
                                categoryExpanded = false
                                isAddingCustomCategory = true
                                errorText = ""
                            },
                            modifier = Modifier.testTag("add_custom_expense_category_option")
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
                                        text = LakuStrings.translateExpenseCategory(cat, lang),
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    category = cat
                                    isAddingCustomCategory = false
                                    customCategoryInput = ""
                                    categoryExpanded = false
                                    errorText = ""
                                }
                            )
                        }
                    }
                }

                // Inline manual custom category input
                if (isAddingCustomCategory) {
                    OutlinedTextField(
                        value = customCategoryInput,
                        onValueChange = {
                            customCategoryInput = it
                            errorText = ""
                        },
                        label = { Text(LakuStrings.get("add_custom_category_label", lang), fontSize = 12.sp) },
                        placeholder = { Text(LakuStrings.get("add_custom_expense_category_placeholder", lang), fontSize = 12.sp) },
                        singleLine = true,
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (customCategoryInput.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            val saved = onAddCustomCategory(customCategoryInput.trim())
                                            if (saved.isNotBlank()) {
                                                category = saved
                                                isAddingCustomCategory = false
                                                customCategoryInput = ""
                                                errorText = ""
                                                Toast.makeText(
                                                    context,
                                                    "${LakuStrings.get("custom_category_saved_toast", lang)} $saved",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = LakuStrings.get("save", lang),
                                            tint = EmeraldGreenPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        isAddingCustomCategory = false
                                        customCategoryInput = ""
                                        errorText = ""
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = LakuStrings.get("cancel", lang),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_expense_category_input"),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Jumlah Pengeluaran
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = FormatUtils.formatInputDotted(it)
                        errorText = ""
                    },
                    label = { Text("${LakuStrings.get("expense_amount_label", lang)} (${FormatUtils.currencySymbol}) *", fontSize = 12.sp) },
                    placeholder = { Text("${LakuStrings.get("example_prefix", lang)} 50.000", fontSize = 12.sp) },
                    prefix = { Text("${FormatUtils.currencySymbol} ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                // Catatan tambahan (opsional)
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(LakuStrings.get("expense_note_label", lang), fontSize = 12.sp) },
                    placeholder = { Text(LakuStrings.get("expense_note_placeholder", lang), fontSize = 12.sp) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = FormatUtils.parseNumberFromDotted(amountText)
                    if (title.isBlank()) {
                        errorText = LakuStrings.get("expense_name_error", lang)
                    } else if (isAddingCustomCategory && customCategoryInput.trim().isEmpty()) {
                        errorText = LakuStrings.get("custom_value_empty_error", lang)
                    } else if (amount <= 0.0) {
                        errorText = LakuStrings.get("expense_amount_error", lang)
                    } else {
                        val resolvedCategory = if (isAddingCustomCategory) {
                            onAddCustomCategory(customCategoryInput.trim())
                        } else {
                            category.trim()
                        }
                        onSave(
                            initialExpense?.id ?: 0L,
                            title.trim(),
                            resolvedCategory,
                            amount,
                            note.trim(),
                            initialExpense?.timestamp ?: System.currentTimeMillis()
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(LakuStrings.get("save", lang), color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(LakuStrings.get("cancel", lang))
            }
        }
    )
}
