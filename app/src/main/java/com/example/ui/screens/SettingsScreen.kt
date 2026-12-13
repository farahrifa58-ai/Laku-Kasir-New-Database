package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LanguageCatalog
import com.example.ui.LakuKasirViewModel
import com.example.ui.components.StoreAvatar
import com.example.ui.screens.settings.*
import com.example.ui.theme.PrimaryGreen
import com.example.util.LakuStrings
import com.example.util.TransactionAlertCoordinator

private enum class SettingsSection {
    HUB,
    STORE_PROFILE,
    USER_MODE_SYNC,
    RECEIPT_CUSTOMIZATION,
    TAX_DISCOUNT,
    PRINTER,
    THEME_LANGUAGE,
    TUTORIAL,
    BACKUP_RESTORE,
    ABOUT
}

@Composable
fun SettingsScreen(
    viewModel: LakuKasirViewModel,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val storeProfile by viewModel.storeProfile.collectAsStateWithLifecycle()
    val lang = storeProfile.language
    var currentSection by remember { mutableStateOf(SettingsSection.HUB) }

    BackHandler(enabled = currentSection != SettingsSection.HUB) {
        currentSection = SettingsSection.HUB
    }

    val bg = MaterialTheme.colorScheme.background
    val isDark = bg == com.example.ui.theme.DarkBackground
    val headerBg = if (isDark) Color(0xFF0D2818) else Color(0xFFE8F8EE)
    val titleColor = if (isDark) Color(0xFFDCFCE7) else Color(0xFF14532D)
    val subtitleColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF334155)
    val iconColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .systemBarsPadding()
    ) {
        when (currentSection) {
            SettingsSection.HUB -> {
                val activeLangObj = remember(lang) { LanguageCatalog.getLanguage(lang) }
                val themeLabel = when (storeProfile.themeMode) {
                    "dark" -> LakuStrings.get("theme_dark", lang)
                    "system" -> LakuStrings.get("theme_system", lang)
                    else -> LakuStrings.get("theme_light", lang)
                }
                val ppnSummary = if (storeProfile.ppnMode == "auto") {
                    val r = if (storeProfile.defaultPpnRate % 1.0 == 0.0) storeProfile.defaultPpnRate.toInt().toString() else storeProfile.defaultPpnRate.toString()
                    "${LakuStrings.get("ppn_label", lang)}: $r%"
                } else {
                    "${LakuStrings.get("ppn_label", lang)}: ${LakuStrings.get("ppn_mode_manual", lang)}"
                }
                val discountSummary = if (storeProfile.discountMode == "percent") {
                    "${LakuStrings.get("discount", lang)}: %"
                } else {
                    "${LakuStrings.get("discount", lang)}: ${LakuStrings.get("discount_mode_manual", lang)}"
                }
                val printerSummary = if (storeProfile.printerName.isNotBlank()) {
                    "${storeProfile.printerName} • ${storeProfile.paperSize}"
                } else {
                    "${storeProfile.paperSize} • ${LakuStrings.get("paper_size_title", lang)}"
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bg)
                        .verticalScroll(rememberScrollState())
                        .background(bg)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header with Back button
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = headerBg,
                        shadowElevation = 1.dp,
                        border = BorderStroke(1.dp, iconColor.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("settings_hub_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = LakuStrings.get("back", lang),
                                    tint = iconColor
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = LakuStrings.get("settings", lang),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = titleColor
                                )
                                Text(
                                    text = LakuStrings.get("settings_subtitle", lang),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = subtitleColor
                                )
                            }
                        }
                    }

                // 1. Store Profile Card (Featured Hero Card)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { currentSection = SettingsSection.STORE_PROFILE }
                        .testTag("settings_card_store_profile"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    border = BorderStroke(1.dp, PrimaryGreen.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StoreAvatar(
                            storeProfile = storeProfile,
                            size = 58.dp,
                            shape = RoundedCornerShape(14.dp),
                            contentDescription = LakuStrings.get("store_profile", lang)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = LakuStrings.get("store_profile", lang),
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = storeProfile.storeName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (storeProfile.operatingHours.isNotBlank()) {
                                    "${LakuStrings.get("hours_label", lang)}: ${storeProfile.operatingHours}"
                                } else {
                                    LakuStrings.get("store_profile_card_desc", lang)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = PrimaryGreen
                        )
                    }
                }

                // 1b. User Mode & Multi-Phone Cloud Sync Card
                val modeBadge = if (storeProfile.userMode == "kasir") {
                    LakuStrings.get("role_kasir_short", lang)
                } else {
                    LakuStrings.get("role_owner_short", lang)
                }
                val syncEmailSummary = viewModel.connectedEmail.ifBlank { LakuStrings.get("user_mode_sync_desc", lang) }
                SettingsMenuCard(
                    title = LakuStrings.get("user_mode_sync_title", lang),
                    subtitle = syncEmailSummary,
                    badgeText = modeBadge,
                    icon = Icons.Default.ManageAccounts,
                    accentColor = Color(0xFF059669),
                    onClick = { currentSection = SettingsSection.USER_MODE_SYNC },
                    tag = "settings_card_user_mode_sync"
                )

                // 1c. Real-Time Cash Register Sound Alert Toggle Card (per-device ON/OFF + Sound Choice)
                var hasNotifPermission by remember {
                    mutableStateOf(TransactionAlertCoordinator.hasNotificationPermission(context))
                }
                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    hasNotifPermission = granted
                }

                TransactionSoundToggleCard(
                    enabled = storeProfile.transactionSoundEnabled,
                    selectedPresetKey = storeProfile.transactionSoundPreset,
                    needsNotificationPermission = storeProfile.transactionSoundEnabled &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        !hasNotifPermission,
                    lang = lang,
                    onToggle = { newValue ->
                        viewModel.setTransactionSoundEnabled(newValue)
                        if (newValue) {
                            viewModel.testTransactionSound(storeProfile.transactionSoundPreset)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !TransactionAlertCoordinator.hasNotificationPermission(context)
                            ) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        Toast.makeText(
                            context,
                            LakuStrings.get(if (newValue) "tx_sound_enabled_toast" else "tx_sound_disabled_toast", lang),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onSelectPreset = { presetKey ->
                        viewModel.setTransactionSoundPreset(presetKey)
                        viewModel.testTransactionSound(presetKey)
                    },
                    onTestSound = {
                        viewModel.testTransactionSound(storeProfile.transactionSoundPreset)
                    },
                    onGrantNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )

                // 2. Receipt Customization Card
                SettingsMenuCard(
                    title = LakuStrings.get("receipt_customization", lang),
                    subtitle = LakuStrings.get("receipt_customization_desc", lang),
                    badgeText = "${storeProfile.receiptPrefix.ifBlank { "LK" }}-•••",
                    icon = Icons.Default.ReceiptLong,
                    accentColor = Color(0xFF0284C7),
                    onClick = { currentSection = SettingsSection.RECEIPT_CUSTOMIZATION },
                    tag = "settings_card_receipt"
                )

                // 3. PPN & Discount Card
                SettingsMenuCard(
                    title = LakuStrings.get("ppn_discount_title", lang),
                    subtitle = "$ppnSummary • $discountSummary",
                    icon = Icons.Default.Percent,
                    accentColor = Color(0xFFD97706),
                    onClick = { currentSection = SettingsSection.TAX_DISCOUNT },
                    tag = "settings_card_tax_discount"
                )

                // 4. Printer & Paper Size Card
                SettingsMenuCard(
                    title = LakuStrings.get("printer_settings", lang),
                    subtitle = printerSummary,
                    badgeText = storeProfile.paperSize,
                    icon = Icons.Default.Print,
                    accentColor = Color(0xFF0D9488),
                    onClick = { currentSection = SettingsSection.PRINTER },
                    tag = "settings_card_printer"
                )

                // 5. Theme & Language Card
                SettingsMenuCard(
                    title = LakuStrings.get("theme_language_title", lang),
                    subtitle = "$themeLabel • ${activeLangObj.flag} ${activeLangObj.nativeName}",
                    icon = Icons.Default.Translate,
                    accentColor = Color(0xFF7C3AED),
                    onClick = { currentSection = SettingsSection.THEME_LANGUAGE },
                    tag = "settings_card_theme_language"
                )

                // 6. Tutorial Card
                SettingsMenuCard(
                    title = LakuStrings.get("tutorial_title", lang),
                    subtitle = LakuStrings.get("tutorial_desc", lang),
                    icon = Icons.Default.MenuBook,
                    accentColor = Color(0xFFDB2777),
                    onClick = { currentSection = SettingsSection.TUTORIAL },
                    tag = "settings_card_tutorial"
                )

                // 7. Backup & Restore Card
                SettingsMenuCard(
                    title = LakuStrings.get("backup_restore", lang),
                    subtitle = LakuStrings.get("backup_restore_card_desc", lang),
                    icon = Icons.Default.CloudSync,
                    accentColor = Color(0xFF4F46E5),
                    onClick = { currentSection = SettingsSection.BACKUP_RESTORE },
                    tag = "settings_card_backup"
                )

                // 8. About App Card
                SettingsMenuCard(
                    title = LakuStrings.get("about_app", lang),
                    subtitle = LakuStrings.get("about_app_subtitle", lang),
                    badgeText = "v1.1",
                    icon = Icons.Default.Info,
                    accentColor = PrimaryGreen,
                    onClick = { currentSection = SettingsSection.ABOUT },
                    tag = "settings_card_about"
                )

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        SettingsSection.STORE_PROFILE -> StoreProfileSettingsScreen(
            viewModel = viewModel,
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.USER_MODE_SYNC -> UserModeSyncSettingsScreen(
            viewModel = viewModel,
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.RECEIPT_CUSTOMIZATION -> ReceiptCustomizationScreen(
            viewModel = viewModel,
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.TAX_DISCOUNT -> TaxDiscountSettingsScreen(
            viewModel = viewModel,
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.PRINTER -> PrinterSettingsScreen(
            viewModel = viewModel,
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.THEME_LANGUAGE -> ThemeLanguageSettingsScreen(
            viewModel = viewModel,
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.TUTORIAL -> TutorialSettingsScreen(
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.BACKUP_RESTORE -> BackupRestoreSettingsScreen(
            viewModel = viewModel,
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )

        SettingsSection.ABOUT -> AboutAppSettingsScreen(
            storeProfile = storeProfile,
            onBack = { currentSection = SettingsSection.HUB }
        )
        }
    }
}

@Composable
private fun SettingsMenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    tag: String,
    badgeText: String? = null
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!badgeText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = accentColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = accentColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TransactionSoundToggleCard(
    enabled: Boolean,
    selectedPresetKey: String,
    needsNotificationPermission: Boolean,
    lang: String,
    onToggle: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onTestSound: () -> Unit,
    onGrantNotificationPermission: () -> Unit
) {
    val accent = if (enabled) PrimaryGreen else MaterialTheme.colorScheme.onSurfaceVariant
    val soundOptions = remember(lang) {
        listOf(
            "nada_uang" to LakuStrings.get("tx_sound_preset_uang", lang),
            "mesin_kasir" to LakuStrings.get("tx_sound_preset_kasir", lang),
            "bunyi_uang" to LakuStrings.get("tx_sound_preset_bunyi_uang", lang)
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_card_transaction_sound"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (enabled) BorderStroke(1.dp, PrimaryGreen.copy(alpha = 0.25f)) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(!enabled) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (enabled) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = LakuStrings.get("tx_sound_title", lang),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = LakuStrings.get(if (enabled) "tx_sound_desc_on" else "tx_sound_desc_off", lang),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = LakuStrings.get(if (enabled) "tx_sound_on_badge" else "tx_sound_off_badge", lang),
                            color = accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PrimaryGreen
                        ),
                        modifier = Modifier.testTag("toggle_transaction_sound")
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = LakuStrings.get("tx_sound_type_label", lang),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = onTestSound,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier
                        .height(32.dp)
                        .testTag("test_transaction_sound_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = null,
                        tint = PrimaryGreen,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = LakuStrings.get("tx_sound_test_btn", lang),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryGreen,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                soundOptions.forEach { (presetKey, label) ->
                    val isSelected = selectedPresetKey == presetKey
                    Surface(
                        onClick = { onSelectPreset(presetKey) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) PrimaryGreen else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) PrimaryGreen else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .testTag("sound_preset_$presetKey")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (needsNotificationPermission) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = LakuStrings.get("tx_notif_permission_needed", lang),
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = Color(0xFF92400E),
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = onGrantNotificationPermission,
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFD97706),
                            modifier = Modifier.testTag("grant_tx_notification_permission_btn")
                        ) {
                            Text(
                                text = LakuStrings.get("tx_notif_permission_grant", lang),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
