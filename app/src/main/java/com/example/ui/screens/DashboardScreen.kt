package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.CashDrawerCalculator
import com.example.data.model.CashDrawerDayRecord
import com.example.data.model.CashDrawerSummary
import com.example.data.model.Expense
import com.example.data.model.StoreProfile
import com.example.data.model.Transaction
import com.example.ui.LakuKasirViewModel
import com.example.ui.Screen
import com.example.ui.components.AppBottomBar
import com.example.ui.components.AppTopBar
import com.example.ui.components.OpeningCashDrawerDialog
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldGreenDark
import com.example.ui.theme.EmeraldGreenPrimary
import com.example.util.DailyReportHelper
import com.example.util.FormatUtils
import com.example.util.LakuStrings
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: LakuKasirViewModel,
    storeProfile: StoreProfile,
    onNavigate: (Screen) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lang = storeProfile.language
    val products by viewModel.allProducts.collectAsState()
    val transactions by viewModel.allTransactions.collectAsState()
    val expenses by viewModel.allExpenses.collectAsState()
    val todayCashDrawer by viewModel.todayCashDrawer.collectAsState()
    val cart by viewModel.cart.collectAsState()
    val selectedPeriod by viewModel.dashboardPeriod.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.refreshTodayCashDrawerIfDateChanged()
    }

    var showCashDrawerDialog by remember { mutableStateOf(false) }
    var showDailyReportDialog by remember { mutableStateOf(false) }

    // Filter transactions and expenses based on selected period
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

    val todayTransactions = remember(transactions, startOfToday, endOfToday) {
        transactions.filter { it.timestamp in startOfToday..endOfToday }
    }
    val todayExpenses = remember(expenses, startOfToday, endOfToday) {
        expenses.filter { it.timestamp in startOfToday..endOfToday }
    }
    val todayDrawerSummary = remember(todayCashDrawer.activeAmount, todayTransactions, todayExpenses, startOfToday, endOfToday) {
        CashDrawerCalculator.computeSummary(
            openingBalance = todayCashDrawer.activeAmount,
            transactions = todayTransactions,
            expenses = todayExpenses,
            startMillis = startOfToday,
            endMillis = endOfToday
        )
    }

    val filteredTransactions = transactions.filter {
        when (selectedPeriod) {
            "today" -> it.timestamp >= startOfToday
            "week" -> it.timestamp >= startOfWeek
            "month" -> it.timestamp >= startOfMonth
            else -> true
        }
    }

    val filteredExpenses = expenses.filter {
        when (selectedPeriod) {
            "today" -> it.timestamp >= startOfToday
            "week" -> it.timestamp >= startOfWeek
            "month" -> it.timestamp >= startOfMonth
            else -> true
        }
    }

    // 1. Omzet Penjualan
    val omzetPenjualan = filteredTransactions.sumOf { it.total }

    // 2. Modal Terjual (HPP)
    val modalTerjual = filteredTransactions.sumOf { tx ->
        tx.items.sumOf { item -> item.costPrice * item.quantity }
    }

    // 3. Laba Kotor = Omzet - Modal Terjual
    val labaKotor = maxOf(0.0, omzetPenjualan - modalTerjual)

    // 4. Biaya Pengeluaran Toko
    val biayaPengeluaran = filteredExpenses.sumOf { it.amount }

    // 5. Estimasi Laba Bersih = Laba Kotor - Pengeluaran Toko
    val estimasiLabaBersih = labaKotor - biayaPengeluaran

    // 6. Nilai Aset Stok = Total Modal * Stok yang masih ada di gudang/toko
    val nilaiAsetStok = products.filter { !it.isUnlimitedStock }.sumOf { it.costPrice * it.stock }

    val bg = MaterialTheme.colorScheme.background
    Scaffold(
        containerColor = bg,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            AppTopBar(
                title = LakuStrings.get("nav_dashboard", lang),
                storeProfile = storeProfile,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            val isOwnerMode = storeProfile.userMode != "kasir"
            AppBottomBar(
                currentScreen = Screen.DASHBOARD,
                cartItemCount = cart.size,
                lang = lang,
                onNavigate = onNavigate,
                showProducts = isOwnerMode || storeProfile.kasirShowProducts,
                showExpenses = isOwnerMode || storeProfile.kasirShowExpenses,
                showDashboard = isOwnerMode || storeProfile.kasirShowDashboard
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(bg)
                .padding(innerPadding)
                .background(bg)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 10.dp, bottom = 80.dp)
        ) {
            // Filter Periode Tabs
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
                            onClick = { viewModel.dashboardPeriod.value = key },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) EmeraldGreenPrimary else MaterialTheme.colorScheme.surface,
                            border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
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

            // 6 Metric Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Row 1: Omzet & Laba Bersih
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = LakuStrings.get("revenue", lang),
                            value = FormatUtils.formatRupiah(omzetPenjualan),
                            subtitle = "${filteredTransactions.size} ${LakuStrings.get("transactions_suffix", lang)}",
                            icon = Icons.Default.Payments,
                            cardColor = EmeraldGreenPrimary,
                            textColor = Color.White,
                            modifier = Modifier.weight(1f)
                        )

                        MetricCard(
                            title = LakuStrings.get("net_profit", lang),
                            value = FormatUtils.formatRupiah(estimasiLabaBersih),
                            subtitle = if (estimasiLabaBersih >= 0) LakuStrings.get("surplus_clean", lang) else LakuStrings.get("deficit", lang),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            cardColor = if (estimasiLabaBersih >= 0) EmeraldGreenDark else DangerRed,
                            textColor = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 2: Modal Terjual & Laba Kotor
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = LakuStrings.get("cost_sold", lang),
                            value = FormatUtils.formatRupiah(modalTerjual),
                            subtitle = LakuStrings.get("cost_sold_subtitle", lang),
                            icon = Icons.Default.ArrowDownward,
                            cardColor = MaterialTheme.colorScheme.surface,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )

                        MetricCard(
                            title = LakuStrings.get("gross_profit", lang),
                            value = FormatUtils.formatRupiah(labaKotor),
                            subtitle = LakuStrings.get("gross_profit_subtitle", lang),
                            icon = Icons.Default.ArrowUpward,
                            cardColor = MaterialTheme.colorScheme.surface,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 3: Biaya Pengeluaran Toko & Nilai Aset Stok
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = LakuStrings.get("store_expense", lang),
                            value = FormatUtils.formatRupiah(biayaPengeluaran),
                            subtitle = "${filteredExpenses.size} ${LakuStrings.get("records_tap_manage", lang)}",
                            icon = Icons.Default.MoneyOff,
                            cardColor = MaterialTheme.colorScheme.surface,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onNavigate(Screen.EXPENSES) }
                        )

                        MetricCard(
                            title = LakuStrings.get("stock_asset", lang),
                            value = FormatUtils.formatRupiah(nilaiAsetStok),
                            subtitle = LakuStrings.get("total_warehouse_value", lang),
                            icon = Icons.Default.Inventory2,
                            cardColor = MaterialTheme.colorScheme.surface,
                            textColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Ringkasan Kas Laci (Hari Ini) + Rekap Laporan Harian
            item {
                CashDrawerDashboardCard(
                    summary = todayDrawerSummary,
                    drawerRecord = todayCashDrawer,
                    lang = lang,
                    onEditModal = { showCashDrawerDialog = true },
                    onExportReport = { showDailyReportDialog = true }
                )
            }

            // Sales Trend Chart
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ShowChart, contentDescription = null, tint = EmeraldGreenPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = LakuStrings.get("sales_trend_chart", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        Text(
                            text = LakuStrings.get("daily_income_summary", lang),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Render Canvas Line Chart for last 7 days
                        SalesLineChart(transactions = transactions, lang = lang)
                    }
                }
            }

            // Top Selling Category breakdown
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = LakuStrings.get("sales_by_category", lang),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        val allSoldItems = transactions.flatMap { it.items }
                        val categoryTotals = allSoldItems.groupBy { it.category }
                            .mapValues { entry -> entry.value.sumOf { it.subtotal } }
                            .toList()
                            .sortedByDescending { it.second }

                        if (categoryTotals.isEmpty()) {
                            Text(
                                text = LakuStrings.get("no_category_data", lang),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val maxCat = categoryTotals.firstOrNull()?.second ?: 1.0
                            categoryTotals.take(5).forEach { (cat, total) ->
                                val progress = (total / maxCat).toFloat().coerceIn(0.05f, 1f)
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = LakuStrings.translateCategory(cat, lang), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text(text = FormatUtils.formatRupiah(total), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldGreenDark)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(EmeraldGreenPrimary.copy(alpha = 0.15f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progress)
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(EmeraldGreenPrimary)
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

    if (showDailyReportDialog) {
        DailyReportExportDialog(
            storeProfile = storeProfile,
            dateTimestamp = nowMillis,
            dayTransactions = todayTransactions,
            dayExpenses = todayExpenses,
            drawerRecord = todayCashDrawer,
            drawerSummary = todayDrawerSummary,
            onDismiss = { showDailyReportDialog = false }
        )
    }
}

@Composable
private fun CashDrawerDashboardCard(
    summary: CashDrawerSummary,
    drawerRecord: CashDrawerDayRecord,
    lang: String,
    onEditModal: () -> Unit,
    onExportReport: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_cash_drawer_card")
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
                            text = LakuStrings.get("cash_drawer_dashboard_title", lang),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = LakuStrings.get("cash_drawer_formula_hint", lang),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Surface(
                    onClick = onEditModal,
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldGreenPrimary.copy(alpha = 0.12f),
                    modifier = Modifier.testTag("dashboard_edit_drawer_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = EmeraldGreenDark,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = LakuStrings.get("edit", lang),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldGreenDark
                        )
                    }
                }
            }

            // Highlighted Estimasi Uang Fisik di Laci
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = EmeraldGreenPrimary.copy(alpha = 0.09f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = LakuStrings.get("cash_drawer_expected_label", lang),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldGreenDark
                        )
                        if (drawerRecord.note.isNotBlank()) {
                            Text(
                                text = drawerRecord.note,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = FormatUtils.formatRupiah(summary.expectedDrawerCash),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (summary.expectedDrawerCash >= 0) EmeraldGreenDark else DangerRed
                    )
                }
            }

            // 3-column breakdown: Saldo Awal, Penjualan Tunai, Pengeluaran Tunai
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DashboardDrawerStatChip(
                    label = LakuStrings.get("cash_drawer_opening_short", lang),
                    value = FormatUtils.formatRupiah(summary.openingBalance),
                    valueColor = EmeraldGreenDark,
                    modifier = Modifier.weight(1f)
                )
                DashboardDrawerStatChip(
                    label = "+ ${LakuStrings.get("cash_drawer_cash_sales", lang)} (${summary.cashTxCount}x)",
                    value = FormatUtils.formatRupiah(summary.cashSalesTotal),
                    valueColor = EmeraldGreenPrimary,
                    modifier = Modifier.weight(1f)
                )
                DashboardDrawerStatChip(
                    label = "- ${LakuStrings.get("cash_drawer_cash_expenses", lang)}",
                    value = FormatUtils.formatRupiah(summary.cashExpensesTotal),
                    valueColor = DangerRed,
                    modifier = Modifier.weight(1f)
                )
            }

            // Non-cash sales separated clearly
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = LakuStrings.get("cash_drawer_non_cash_separate", lang),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = FormatUtils.formatRupiah(summary.nonCashSalesTotal),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "QRIS: ${FormatUtils.formatRupiah(summary.qrisTotal)} • Transfer: ${FormatUtils.formatRupiah(summary.transferTotal)} • Debit: ${FormatUtils.formatRupiah(summary.debitCreditTotal)} • Kasbon: ${FormatUtils.formatRupiah(summary.kasbonTotal)}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 14.sp
                    )
                }
            }

            // Daily report summary / export action button
            OutlinedButton(
                onClick = onExportReport,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EmeraldGreenPrimary.copy(alpha = 0.6f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .testTag("export_daily_report_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = EmeraldGreenDark,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = LakuStrings.get("daily_report_export_btn", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = EmeraldGreenDark
                )
            }
        }
    }
}

@Composable
private fun DashboardDrawerStatChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(
                text = label,
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DailyReportExportDialog(
    storeProfile: StoreProfile,
    dateTimestamp: Long,
    dayTransactions: List<Transaction>,
    dayExpenses: List<Expense>,
    drawerRecord: CashDrawerDayRecord,
    drawerSummary: CashDrawerSummary,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = storeProfile.language
    val dateLabel = remember(dateTimestamp, lang) {
        SimpleDateFormat("dd MMM yyyy", LakuStrings.localeFor(lang)).format(Date(dateTimestamp))
    }
    val dayRevenue = remember(dayTransactions) { dayTransactions.sumOf { it.total } }
    val dayCost = remember(dayTransactions) {
        dayTransactions.sumOf { tx -> tx.items.sumOf { it.costPrice * it.quantity } }
    }
    val dayExpensesTotal = remember(dayExpenses) { dayExpenses.sumOf { it.amount } }
    val dayNetProfit = remember(dayRevenue, dayCost, dayExpensesTotal) {
        maxOf(0.0, dayRevenue - dayCost) - dayExpensesTotal
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(EmeraldGreenPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Description,
                            contentDescription = null,
                            tint = EmeraldGreenPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = LakuStrings.get("daily_report_dialog_title", lang),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "${storeProfile.storeName} • $dateLabel",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Preview box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ReportRow(LakuStrings.get("revenue", lang), FormatUtils.formatRupiah(dayRevenue))
                        ReportRow(LakuStrings.get("store_expense", lang), FormatUtils.formatRupiah(dayExpensesTotal), DangerRed)
                        ReportRow(LakuStrings.get("net_profit", lang), FormatUtils.formatRupiah(dayNetProfit), EmeraldGreenDark, isBold = true)
                        HorizontalDivider(thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        ReportRow(LakuStrings.get("cash_drawer_opening_short", lang), FormatUtils.formatRupiah(drawerSummary.openingBalance))
                        ReportRow("+ ${LakuStrings.get("cash_drawer_cash_sales", lang)}", FormatUtils.formatRupiah(drawerSummary.cashSalesTotal), EmeraldGreenPrimary)
                        ReportRow("- ${LakuStrings.get("cash_drawer_cash_expenses", lang)}", FormatUtils.formatRupiah(drawerSummary.cashExpensesTotal), DangerRed)
                        ReportRow(
                            "= ${LakuStrings.get("cash_drawer_expected_label", lang)}",
                            FormatUtils.formatRupiah(drawerSummary.expectedDrawerCash),
                            if (drawerSummary.expectedDrawerCash >= 0) EmeraldGreenDark else DangerRed,
                            isBold = true
                        )
                        HorizontalDivider(thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        ReportRow("Total Non-Tunai", FormatUtils.formatRupiah(drawerSummary.nonCashSalesTotal))
                    }
                }

                // Export Actions
                Button(
                    onClick = {
                        DailyReportHelper.downloadDailyReportPdf(
                            context = context,
                            storeProfile = storeProfile,
                            dateTimestamp = dateTimestamp,
                            dayTransactions = dayTransactions,
                            dayExpenses = dayExpenses,
                            drawerRecord = drawerRecord,
                            drawerSummary = drawerSummary
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreenPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("download_daily_report_pdf_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(LakuStrings.get("daily_report_download_pdf", lang), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        DailyReportHelper.shareDailyReportPdf(
                            context = context,
                            storeProfile = storeProfile,
                            dateTimestamp = dateTimestamp,
                            dayTransactions = dayTransactions,
                            dayExpenses = dayExpenses,
                            drawerRecord = drawerRecord,
                            drawerSummary = drawerSummary
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EmeraldGreenPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = EmeraldGreenDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(LakuStrings.get("daily_report_share_pdf", lang), color = EmeraldGreenDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        val text = DailyReportHelper.buildDailyReportText(
                            storeProfile = storeProfile,
                            dateTimestamp = dateTimestamp,
                            dayTransactions = dayTransactions,
                            dayExpenses = dayExpenses,
                            drawerRecord = drawerRecord,
                            drawerSummary = drawerSummary
                        )
                        FormatUtils.shareText(
                            context = context,
                            title = LakuStrings.get("daily_report_dialog_title", lang),
                            text = text
                        )
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(LakuStrings.get("daily_report_share_wa", lang), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Text(LakuStrings.get("close", lang), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ReportRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    isBold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = if (isBold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    cardColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor.copy(alpha = 0.8f),
                    maxLines = 1
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.9f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = value,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = textColor
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = textColor.copy(alpha = 0.7f),
                maxLines = 1
            )
        }
    }
}

@Composable
fun SalesLineChart(transactions: List<Transaction>, lang: String = "id") {
    // Group sales by the last 7 days
    val locale = LakuStrings.localeFor(lang)
    val sdfDay = remember(locale) { SimpleDateFormat("dd/MM", locale) }
    val sdfKey = remember { SimpleDateFormat("yyyyMMdd", Locale.US) }

    val daysList = (6 downTo 0).map { dayOffset ->
        val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -dayOffset) }
        val key = sdfKey.format(c.time)
        val label = sdfDay.format(c.time)
        key to label
    }

    val dailyTotals = remember(transactions) {
        transactions.groupBy {
            sdfKey.format(Date(it.timestamp))
        }.mapValues { entry ->
            entry.value.sumOf { it.total }
        }
    }

    val values = daysList.map { dailyTotals[it.first] ?: 0.0 }
    val peakVal = values.maxOrNull() ?: 0.0
    val scaleMax = maxOf(1.0, peakVal)

    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val mutedDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val lineColor = EmeraldGreenPrimary

    Column(modifier = Modifier.fillMaxWidth()) {
        // Compact scale header showing baseline and peak
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = FormatUtils.formatRupiah(0.0),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (peakVal > 0.0) {
                Text(
                    text = "${LakuStrings.get("chart_peak_label", lang)}: ${FormatUtils.formatRupiah(peakVal)}",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldGreenDark
                )
            }
        }

        // Line chart canvas (isolated from date labels so labels never clip)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
        ) {
            val count = values.size
            if (count == 0) return@Canvas

            val topPadding = 14.dp.toPx()
            val bottomPadding = 10.dp.toPx()
            val usableHeight = (size.height - topPadding - bottomPadding).coerceAtLeast(1f)
            val baseY = topPadding + usableHeight

            // Horizontal dashed reference lines (100%, 50%) and solid baseline (0%)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            drawLine(
                color = gridLineColor,
                start = Offset(0f, topPadding),
                end = Offset(size.width, topPadding),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
            drawLine(
                color = gridLineColor,
                start = Offset(0f, topPadding + usableHeight * 0.5f),
                end = Offset(size.width, topPadding + usableHeight * 0.5f),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
            drawLine(
                color = gridLineColor,
                start = Offset(0f, baseY),
                end = Offset(size.width, baseY),
                strokeWidth = 1.dp.toPx()
            )

            // Plot points centered over each equal-width date label column
            val points = values.mapIndexed { index, total ->
                val x = size.width * ((index + 0.5f) / count)
                val normalized = (total / scaleMax).toFloat().coerceIn(0f, 1f)
                val y = baseY - (normalized * usableHeight)
                Offset(x, y)
            }

            if (points.size >= 2) {
                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        lineTo(points[i].x, points[i].y)
                    }
                }

                // Soft vertical gradient fill underneath line
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, baseY)
                    lineTo(points.first().x, baseY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.24f),
                            lineColor.copy(alpha = 0.02f),
                            Color.Transparent
                        ),
                        startY = topPadding,
                        endY = baseY
                    )
                )

                // Crisp green polyline connecting daily values
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Data point markers
            points.forEachIndexed { index, point ->
                val total = values[index]
                if (total > 0.0) {
                    val isPeak = total == peakVal
                    if (isPeak) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.22f),
                            radius = 9.dp.toPx(),
                            center = point
                        )
                    }
                    drawCircle(
                        color = lineColor,
                        radius = if (isPeak) 5.dp.toPx() else 4.dp.toPx(),
                        center = point
                    )
                    drawCircle(
                        color = surfaceColor,
                        radius = if (isPeak) 2.2.dp.toPx() else 1.8.dp.toPx(),
                        center = point
                    )
                } else {
                    drawCircle(
                        color = mutedDotColor,
                        radius = 2.5.dp.toPx(),
                        center = point
                    )
                }
            }
        }

        // Separate date label row below the Canvas (aligned with X positions, never clipped)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            daysList.forEachIndexed { index, (_, label) ->
                val total = values[index]
                val isPeak = peakVal > 0.0 && total == peakVal
                Text(
                    text = label,
                    fontSize = 10.5.sp,
                    fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                    color = if (isPeak) EmeraldGreenDark else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
