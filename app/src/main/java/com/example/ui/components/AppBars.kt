package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.StoreProfile
import com.example.ui.Screen
import com.example.ui.theme.DarkBackground
import com.example.util.LakuStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    storeProfile: StoreProfile,
    onSettingsClick: () -> Unit,
    navigationIcon: (@Composable () -> Unit)? = null,
    onLicenseBadgeClick: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.background == DarkBackground
    val topBarBg = if (isDark) Color(0xFF0D2818) else Color(0xFFE8F8EE)
    val topBarTitleColor = if (isDark) Color(0xFFDCFCE7) else Color(0xFF14532D)
    val topBarStoreColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
    val topBarActionColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D)

    val isKasir = storeProfile.userMode == "kasir"
    val roleLabel = if (isKasir) {
        LakuStrings.get("role_kasir_short", storeProfile.language)
    } else {
        LakuStrings.get("role_owner_short", storeProfile.language)
    }

    Surface(
        shadowElevation = 2.dp,
        color = topBarBg
    ) {
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    StoreAvatar(
                        storeProfile = storeProfile,
                        size = 38.dp,
                        shape = RoundedCornerShape(8.dp),
                        contentDescription = LakuStrings.get("store_profile", storeProfile.language)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            ),
                            color = topBarTitleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = storeProfile.storeName,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = topBarStoreColor,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                navigationIcon?.invoke()
            },
            actions = {
                Surface(
                    onClick = onSettingsClick,
                    shape = RoundedCornerShape(10.dp),
                    color = if (isKasir) Color(0xFFFEF3C7) else topBarActionColor.copy(alpha = 0.14f),
                    border = BorderStroke(
                        1.dp,
                        if (isKasir) Color(0xFFD97706).copy(alpha = 0.4f) else topBarActionColor.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .padding(end = 2.dp)
                        .testTag("top_bar_role_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (isKasir) Icons.Default.PointOfSale else Icons.Default.AdminPanelSettings,
                            contentDescription = null,
                            tint = if (isKasir) Color(0xFFB45309) else topBarActionColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = roleLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isKasir) Color(0xFF92400E) else topBarActionColor
                        )
                    }
                }

                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("top_bar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = LakuStrings.get("settings", storeProfile.language),
                        tint = topBarActionColor
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = topBarBg,
                titleContentColor = topBarTitleColor,
                actionIconContentColor = topBarActionColor,
                navigationIconContentColor = topBarActionColor
            )
        )
    }
}

@Composable
fun AppBottomBar(
    currentScreen: Screen,
    cartItemCount: Int,
    lang: String,
    onNavigate: (Screen) -> Unit,
    showProducts: Boolean = true,
    showExpenses: Boolean = true,
    showDashboard: Boolean = true
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp
    ) {
        // POS / Kasir
        NavigationBarItem(
            selected = currentScreen == Screen.POS,
            onClick = { onNavigate(Screen.POS) },
            icon = {
                BadgedBox(
                    badge = {
                        if (cartItemCount > 0) {
                            Badge(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = Color.White
                            ) {
                                Text("$cartItemCount")
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ShoppingCart,
                        contentDescription = LakuStrings.get("nav_pos", lang)
                    )
                }
            },
            label = { Text(LakuStrings.get("nav_pos", lang), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary
            )
        )

        // Produk (Hidden in Kasir mode by default unless Owner turned it on)
        if (showProducts) {
            NavigationBarItem(
                selected = currentScreen == Screen.PRODUCTS,
                onClick = { onNavigate(Screen.PRODUCTS) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Inventory,
                        contentDescription = LakuStrings.get("nav_products", lang)
                    )
                },
                label = { Text(LakuStrings.get("nav_products", lang), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary
                )
            )
        }

        // Riwayat
        NavigationBarItem(
            selected = currentScreen == Screen.HISTORY,
            onClick = { onNavigate(Screen.HISTORY) },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                    contentDescription = LakuStrings.get("nav_history", lang)
                )
            },
            label = { Text(LakuStrings.get("nav_history", lang), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
            colors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.primary,
                selectedTextColor = MaterialTheme.colorScheme.primary
            )
        )

        // Pengeluaran (Hidden in Kasir mode if Owner turned it off)
        if (showExpenses) {
            NavigationBarItem(
                selected = currentScreen == Screen.EXPENSES,
                onClick = { onNavigate(Screen.EXPENSES) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = LakuStrings.get("nav_expenses", lang)
                    )
                },
                label = { Text(LakuStrings.get("nav_expenses", lang), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary
                )
            )
        }

        // Dasbor (Hidden in Kasir mode if Owner turned it off)
        if (showDashboard) {
            NavigationBarItem(
                selected = currentScreen == Screen.DASHBOARD,
                onClick = { onNavigate(Screen.DASHBOARD) },
                icon = {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = LakuStrings.get("nav_dashboard", lang)
                    )
                },
                label = { Text(LakuStrings.get("nav_dashboard", lang), fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary
                )
            )
        }
    }
}
