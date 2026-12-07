package com.example.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.StoreProfile
import com.example.data.remote.SyncState
import com.example.data.remote.signOutFromGoogle
import com.example.ui.LakuKasirViewModel
import com.example.ui.components.PinSetupDialog
import com.example.ui.components.PinVerifyDialog
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldGreenDark
import com.example.ui.theme.EmeraldGreenPrimary
import com.example.util.FormatUtils
import com.example.util.LakuStrings

@Composable
fun UserModeSyncSettingsScreen(
    viewModel: LakuKasirViewModel,
    storeProfile: StoreProfile,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val lang = storeProfile.language

    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val lastSyncTs by viewModel.lastCloudSyncTimestamp.collectAsStateWithLifecycle()
    val pendingCount by viewModel.pendingBackupCount.collectAsStateWithLifecycle()
    val connectedEmail = viewModel.connectedEmail

    val isOwnerMode = storeProfile.userMode != "kasir"
    val hasPinConfigured = storeProfile.ownerPinHash.isNotBlank()

    var showPinVerifyForOwnerSwitch by remember { mutableStateOf(false) }
    var showPinVerifyForPinChange by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var switchToKasirAfterPinSetup by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val scrollBg = MaterialTheme.colorScheme.background
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(scrollBg)
            .verticalScroll(rememberScrollState())
            .background(scrollBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SettingsSubHeader(
            title = LakuStrings.get("user_mode_sync_title", lang),
            subtitle = LakuStrings.get("user_mode_sync_desc", lang),
            lang = lang,
            onBack = onBack
        )

        // 1. Connected Google Account & Cloud Sync Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = EmeraldGreenPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = LakuStrings.get("cloud_account_section", lang),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                // Connected email box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(EmeraldGreenPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = EmeraldGreenDark,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = LakuStrings.get("connected_email_label", lang),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = connectedEmail.ifBlank { "-" },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Sync Status Row
                val (statusText, statusColor, statusIcon) = when (syncState) {
                    is SyncState.Syncing -> Triple(
                        LakuStrings.get("sync_status_syncing", lang),
                        EmeraldGreenPrimary,
                        Icons.Default.CloudSync
                    )
                    is SyncState.Synced -> if (pendingCount > 0) {
                        Triple(
                            "${LakuStrings.get("auto_cloud_pending_prefix", lang)} $pendingCount",
                            Color(0xFFD97706),
                            Icons.Default.CloudSync
                        )
                    } else {
                        Triple(
                            LakuStrings.get("sync_status_synced", lang),
                            EmeraldGreenDark,
                            Icons.Default.CloudDone
                        )
                    }
                    is SyncState.OfflineOrError -> Triple(
                        if (pendingCount > 0) {
                            "${LakuStrings.get("sync_status_offline", lang)} ($pendingCount)"
                        } else {
                            LakuStrings.get("sync_status_offline", lang)
                        },
                        Color(0xFFD97706),
                        Icons.Default.CloudOff
                    )
                    SyncState.Idle -> Triple(
                        LakuStrings.get("sync_status_idle", lang),
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        Icons.Default.CloudSync
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (syncState is SyncState.Syncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = EmeraldGreenPrimary
                            )
                        } else {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor
                        )
                    }

                    Text(
                        text = if (lastSyncTs > 0L) {
                            FormatUtils.formatDateTime(lastSyncTs, lang)
                        } else {
                            LakuStrings.get("never_synced", lang)
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            viewModel.triggerManualSync { success ->
                                val msgKey = if (success) "sync_now_success" else "sync_now_offline_queued"
                                Toast.makeText(context, LakuStrings.get(msgKey, lang), Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldGreenPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("sync_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = LakuStrings.get("sync_now_btn", lang),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = { showSignOutDialog = true },
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = DangerRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = LakuStrings.get("sign_out_btn", lang),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = DangerRed,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Device User Mode Selector (Mode Owner vs Mode Kasir)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = LakuStrings.get("user_mode_section", lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )

                // Owner Mode Card
                ModeOptionCard(
                    title = LakuStrings.get("mode_owner", lang),
                    description = LakuStrings.get("mode_owner_desc", lang),
                    icon = Icons.Default.AdminPanelSettings,
                    isSelected = isOwnerMode,
                    accentColor = EmeraldGreenPrimary,
                    activeBadgeText = LakuStrings.get("active_mode_badge", lang),
                    requiresLockBadge = !isOwnerMode && hasPinConfigured,
                    tag = "select_mode_owner",
                    onClick = {
                        if (!isOwnerMode) {
                            if (hasPinConfigured) {
                                showPinVerifyForOwnerSwitch = true
                            } else {
                                viewModel.switchUserMode("owner")
                                Toast.makeText(context, LakuStrings.get("switched_to_owner", lang), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )

                // Kasir Mode Card
                ModeOptionCard(
                    title = LakuStrings.get("mode_kasir", lang),
                    description = LakuStrings.get("mode_kasir_desc", lang),
                    icon = Icons.Default.PointOfSale,
                    isSelected = !isOwnerMode,
                    accentColor = Color(0xFF0D9488),
                    activeBadgeText = LakuStrings.get("active_mode_badge", lang),
                    requiresLockBadge = false,
                    tag = "select_mode_kasir",
                    onClick = {
                        if (isOwnerMode) {
                            if (!hasPinConfigured) {
                                switchToKasirAfterPinSetup = true
                                showPinSetupDialog = true
                            } else {
                                viewModel.switchUserMode("kasir")
                                Toast.makeText(context, LakuStrings.get("switched_to_kasir", lang), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }
        }

        // 3. Owner PIN Security Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = EmeraldGreenPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = LakuStrings.get("owner_pin_section", lang),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                Text(
                    text = if (hasPinConfigured) LakuStrings.get("pin_configured", lang) else LakuStrings.get("pin_not_configured", lang),
                    fontSize = 12.sp,
                    color = if (hasPinConfigured) EmeraldGreenDark else Color(0xFFD97706)
                )

                OutlinedButton(
                    onClick = {
                        if (hasPinConfigured && !isOwnerMode) {
                            showPinVerifyForPinChange = true
                        } else {
                            switchToKasirAfterPinSetup = false
                            showPinSetupDialog = true
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_owner_pin_button")
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasPinConfigured) LakuStrings.get("change_pin_btn", lang) else LakuStrings.get("set_pin_btn", lang),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4. Cashier Mode Display Customization (Owner Controls)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = EmeraldGreenPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = LakuStrings.get("kasir_customization_section", lang),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                Text(
                    text = LakuStrings.get("kasir_customization_desc", lang),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!isOwnerMode) {
                    Surface(
                        color = Color(0xFFFEF3C7),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = LakuStrings.get("owner_only_locked_hint", lang),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF92400E)
                            )
                        }
                    }
                }

                HorizontalDivider()

                // Toggle Products visibility in Cashier mode (default OFF)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = LakuStrings.get("kasir_show_products_label", lang),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = LakuStrings.get("kasir_show_products_desc", lang),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = storeProfile.kasirShowProducts,
                        enabled = isOwnerMode,
                        onCheckedChange = { checked ->
                            viewModel.updateKasirPermissions(
                                showProducts = checked,
                                showDashboard = storeProfile.kasirShowDashboard,
                                showExpenses = storeProfile.kasirShowExpenses
                            )
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldGreenPrimary),
                        modifier = Modifier.testTag("toggle_kasir_products")
                    )
                }

                HorizontalDivider()

                // Toggle Dashboard visibility in Cashier mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = LakuStrings.get("kasir_show_dashboard_label", lang),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = LakuStrings.get("kasir_show_dashboard_desc", lang),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = storeProfile.kasirShowDashboard,
                        enabled = isOwnerMode,
                        onCheckedChange = { checked ->
                            viewModel.updateKasirPermissions(
                                showProducts = storeProfile.kasirShowProducts,
                                showDashboard = checked,
                                showExpenses = storeProfile.kasirShowExpenses
                            )
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldGreenPrimary),
                        modifier = Modifier.testTag("toggle_kasir_dashboard")
                    )
                }

                HorizontalDivider()

                // Toggle Expenses visibility in Cashier mode
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = LakuStrings.get("kasir_show_expenses_label", lang),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = LakuStrings.get("kasir_show_expenses_desc", lang),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = storeProfile.kasirShowExpenses,
                        enabled = isOwnerMode,
                        onCheckedChange = { checked ->
                            viewModel.updateKasirPermissions(
                                showProducts = storeProfile.kasirShowProducts,
                                showDashboard = storeProfile.kasirShowDashboard,
                                showExpenses = checked
                            )
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldGreenPrimary),
                        modifier = Modifier.testTag("toggle_kasir_expenses")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showPinVerifyForOwnerSwitch) {
        PinVerifyDialog(
            lang = lang,
            onVerify = { pin -> viewModel.verifyOwnerPin(pin) },
            onSuccess = {
                showPinVerifyForOwnerSwitch = false
                viewModel.switchUserMode("owner")
                Toast.makeText(context, LakuStrings.get("switched_to_owner", lang), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showPinVerifyForOwnerSwitch = false }
        )
    }

    if (showPinVerifyForPinChange) {
        PinVerifyDialog(
            lang = lang,
            onVerify = { pin -> viewModel.verifyOwnerPin(pin) },
            onSuccess = {
                showPinVerifyForPinChange = false
                switchToKasirAfterPinSetup = false
                showPinSetupDialog = true
            },
            onDismiss = { showPinVerifyForPinChange = false }
        )
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            lang = lang,
            onSavePin = { newPin ->
                viewModel.setOwnerPin(newPin)
                showPinSetupDialog = false
                Toast.makeText(context, LakuStrings.get("pin_saved_toast", lang), Toast.LENGTH_SHORT).show()
                if (switchToKasirAfterPinSetup) {
                    switchToKasirAfterPinSetup = false
                    viewModel.switchUserMode("kasir")
                    Toast.makeText(context, LakuStrings.get("switched_to_kasir", lang), Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = {
                showPinSetupDialog = false
                switchToKasirAfterPinSetup = false
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(LakuStrings.get("sign_out_confirm_title", lang), fontWeight = FontWeight.Bold) },
            text = { Text(LakuStrings.get("sign_out_confirm_desc", lang)) },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        signOutFromGoogle(credentialManager, scope)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text(LakuStrings.get("sign_out_btn", lang), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(LakuStrings.get("cancel", lang))
                }
            }
        )
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isSelected: Boolean,
    accentColor: Color,
    activeBadgeText: String,
    requiresLockBadge: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    if (isSelected) {
                        Surface(
                            color = accentColor,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = activeBadgeText,
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (requiresLockBadge) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
