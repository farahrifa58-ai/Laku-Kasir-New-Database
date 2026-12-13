package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesManager
import com.example.data.model.Transaction
import com.example.data.remote.FirestoreSyncRepository
import com.example.ui.LakuKasirViewModel
import com.example.util.TransactionAlertCoordinator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Foreground DataSync service that keeps the Firestore transaction listener active
 * when the phone is locked, screen is off, or app is in standby/background so
 * real-time cash register alerts & sounds arrive reliably for both Owner and Kasir.
 */
class TransactionMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var activeUid: String? = null

    @Volatile
    private var hasCompletedInitialServerSync = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefsManager = PreferencesManager(applicationContext)
        val profile = prefsManager.storeProfile.value

        try {
            ServiceCompat.startForeground(
                this,
                TransactionAlertCoordinator.MONITOR_NOTIFICATION_ID,
                TransactionAlertCoordinator.buildMonitorNotification(applicationContext, profile.language),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
            )
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        val currentUid = Firebase.auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || !profile.transactionSoundEnabled) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        if (activeUid != currentUid || monitorJob?.isActive != true) {
            startObservingTransactions(currentUid)
        }

        return START_STICKY
    }

    private fun startObservingTransactions(uid: String) {
        monitorJob?.cancel()
        activeUid = uid
        hasCompletedInitialServerSync = false

        val appCtx = applicationContext
        val prefsManager = PreferencesManager(appCtx)
        val txDao = AppDatabase.getDatabase(appCtx).transactionDao()
        val syncRepo = FirestoreSyncRepository(appCtx)

        monitorJob = serviceScope.launch {
            syncRepo.observeTransactions(uid)
                .catch {
                    // Errors are handled gracefully; Firestore SDK auto-retries when network returns
                }
                .collect { result ->
                    if (result.hasPendingWrites) return@collect

                    val liveProfile = prefsManager.storeProfile.value
                    if (!liveProfile.transactionSoundEnabled || Firebase.auth.currentUser?.uid != uid) {
                        stopForegroundAndSelf()
                        return@collect
                    }

                    val nowMs = System.currentTimeMillis()
                    val newlyIncoming = mutableListOf<Transaction>()

                    for (ct in result.items) {
                        if (prefsManager.isPendingDelete("tx", ct.syncId)) continue
                        val existing = txDao.getTransactionBySyncId(ct.syncId)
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
                                itemsJson = FirestoreSyncRepository.itemsMapsToJsonString(ct.items),
                                paymentProofUri = null,
                                syncId = ct.syncId,
                                updatedAt = ct.updatedAt?.toDate()?.time ?: nowMs,
                                isSynced = true
                            )
                            val insertedId = txDao.insert(newTx)
                            val savedTx = newTx.copy(id = insertedId)

                            if (LakuKasirViewModel.shouldNotifyIncomingTransaction(
                                    hasCompletedInitialSync = hasCompletedInitialServerSync,
                                    existingExists = false,
                                    isPendingDelete = false,
                                    txTimestamp = ct.txTimestamp,
                                    nowMillis = nowMs
                                ) && TransactionAlertCoordinator.tryClaimTransactionAlert(ct.syncId)
                            ) {
                                newlyIncoming += savedTx
                            }
                        }
                    }

                    if (!result.isFromCache && !hasCompletedInitialServerSync) {
                        hasCompletedInitialServerSync = true
                    }

                    if (newlyIncoming.isNotEmpty()) {
                        val latest = newlyIncoming.maxByOrNull { it.timestamp } ?: newlyIncoming.first()
                        TransactionAlertCoordinator.dispatchIncomingTransactionAlert(
                            context = appCtx,
                            tx = latest,
                            soundEnabled = liveProfile.transactionSoundEnabled,
                            presetKey = liveProfile.transactionSoundPreset,
                            lang = liveProfile.language
                        )
                    }
                }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForegroundAndSelf()
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            val appCtx = context.applicationContext
            val user = Firebase.auth.currentUser ?: return
            if (user.uid.isBlank()) return
            val profile = PreferencesManager(appCtx).storeProfile.value
            if (!profile.transactionSoundEnabled) return

            try {
                ContextCompat.startForegroundService(
                    appCtx,
                    Intent(appCtx, TransactionMonitorService::class.java)
                )
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            try {
                appCtx.stopService(Intent(appCtx, TransactionMonitorService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
