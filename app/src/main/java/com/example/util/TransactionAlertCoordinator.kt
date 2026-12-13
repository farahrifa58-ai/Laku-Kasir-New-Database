package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.Transaction
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.ConcurrentHashMap

object TransactionAlertCoordinator {

    const val MONITOR_NOTIFICATION_ID = 4101
    const val CHANNEL_MONITOR = "laku_kasir_monitor"
    const val CHANNEL_TX_ALERTS = "laku_kasir_tx_alerts"

    @Volatile
    var isAppForeground: Boolean = false

    private val claimedTxSyncIds = ConcurrentHashMap.newKeySet<String>()

    private val _incomingEvents = MutableSharedFlow<Transaction>(extraBufferCapacity = 16)
    val incomingEvents: SharedFlow<Transaction> = _incomingEvents.asSharedFlow()

    fun markHandled(syncId: String) {
        if (syncId.isNotBlank()) {
            claimedTxSyncIds.add(syncId)
        }
    }

    fun tryClaimTransactionAlert(syncId: String): Boolean {
        if (syncId.isBlank()) return false
        return claimedTxSyncIds.add(syncId)
    }

    fun clearSessionClaims() {
        claimedTxSyncIds.clear()
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannels(context: Context, lang: String = FormatUtils.currentLanguageCode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            LakuStrings.get("tx_monitor_service_title", lang),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = LakuStrings.get("tx_monitor_service_desc", lang)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_TX_ALERTS,
            LakuStrings.get("tx_sound_title", lang),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = LakuStrings.get("tx_sound_desc_on", lang)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(true)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 180L, 90L, 180L)
            // Custom chime audio is played directly by CashSoundNotifier without overlapping OS tones
            setSound(null, null)
        }

        nm.createNotificationChannel(monitorChannel)
        nm.createNotificationChannel(alertChannel)
    }

    fun buildMonitorNotification(context: Context, lang: String): Notification {
        ensureChannels(context, lang)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_stat_kasir)
            .setContentTitle(LakuStrings.get("tx_monitor_service_title", lang))
            .setContentText(LakuStrings.get("tx_monitor_service_desc", lang))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pendingIntent)
            .build()
    }

    @SuppressLint("MissingPermission")
    fun showIncomingTransactionNotification(
        context: Context,
        tx: Transaction,
        lang: String
    ) {
        ensureChannels(context, lang)
        if (!hasNotificationPermission(context)) return
        val nmCompat = NotificationManagerCompat.from(context)
        if (!nmCompat.areNotificationsEnabled()) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val amountFormatted = FormatUtils.formatRupiah(tx.total)
        val methodLabel = LakuStrings.translatePaymentMethod(tx.paymentMethod, lang)
        val title = "${LakuStrings.get("incoming_tx_alert_title", lang)}: +$amountFormatted"
        val body = if (tx.customerName.isNotBlank()) {
            "$methodLabel • ${tx.transactionCode} • ${tx.customerName}"
        } else {
            "$methodLabel • ${tx.transactionCode}"
        }

        val notifId = 5000 + (tx.syncId.hashCode() and 0x0FFFFFFF)
        val notification = NotificationCompat.Builder(context, CHANNEL_TX_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_kasir)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setSilent(true)
            .setVibrate(longArrayOf(0L, 180L, 90L, 180L))
            .setContentIntent(pendingIntent)
            .build()

        try {
            nmCompat.notify(notifId, notification)
        } catch (_: SecurityException) {
        }
    }

    fun dispatchIncomingTransactionAlert(
        context: Context?,
        tx: Transaction,
        soundEnabled: Boolean,
        presetKey: String,
        lang: String
    ) {
        _incomingEvents.tryEmit(tx)

        if (!soundEnabled) return

        val appCtx = context?.applicationContext
        if (appCtx != null && !isAppForeground) {
            acquireBriefWakeLock(appCtx)
        }

        CashSoundNotifier.playCashRegisterSound(
            context = appCtx,
            presetKey = presetKey
        )

        if (appCtx != null && !isAppForeground) {
            showIncomingTransactionNotification(
                context = appCtx,
                tx = tx,
                lang = lang
            )
        }
    }

    private fun acquireBriefWakeLock(context: Context) {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            @Suppress("DEPRECATION")
            val wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "LakuKasirPro:IncomingTransactionAlert"
            )
            wakeLock.setReferenceCounted(false)
            wakeLock.acquire(4_000L)
        } catch (_: Throwable) {
        }
    }
}
