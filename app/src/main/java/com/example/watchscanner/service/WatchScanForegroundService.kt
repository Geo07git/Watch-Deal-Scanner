package com.example.watchscanner.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.WatchScannerApplication
import com.example.watchscanner.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class WatchScanForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var scanJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as WatchScannerApplication
        if (intent?.action == ACTION_STOP) {
            app.container.scanEngine.cancelScan()
            scanJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val onlySiteId = intent?.getStringExtra(EXTRA_SITE_ID)
        val ignoreCooldown = intent?.getBooleanExtra(EXTRA_IGNORE_COOLDOWN, false) ?: false
        val forceRestart = intent?.getBooleanExtra(EXTRA_FORCE_RESTART, false) ?: false
        val notificationHelper = app.container.notificationHelper
        val initialNotification = notificationHelper.buildForegroundScanNotification(
            statusText = "Inițializare scanare autonomă...",
            completed = 0,
            total = 7
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.FGS_NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NotificationHelper.FGS_NOTIFICATION_ID, initialNotification)
        }

        if (scanJob?.isActive == true) {
            if (!forceRestart) {
                return START_NOT_STICKY
            }
            scanJob?.cancel()
            app.container.scanEngine.cancelScan()
            app.container.scanEngine.markScanPending("Relansare scanare...")
        }

        val previousJob = scanJob
        acquireWakeLock()

        val progressMonitorJob = serviceScope.launch {
            val nm = getSystemService(NotificationManager::class.java)
            app.container.scanEngine.progress.collectLatest { state ->
                if (state.isScanning) {
                    val updated = notificationHelper.buildForegroundScanNotification(
                        statusText = "Scanează: ${state.currentSiteName} (${state.completedSites}/${state.totalSites})",
                        completed = state.completedSites,
                        total = state.totalSites
                    )
                    nm?.notify(NotificationHelper.FGS_NOTIFICATION_ID, updated)
                }
            }
        }

        scanJob = serviceScope.launch {
            try {
                previousJob?.join()
                app.container.scanEngine.runFullScan(
                    onlySiteId = onlySiteId,
                    ignoreCooldown = ignoreCooldown
                )
            } finally {
                progressMonitorJob.cancel()
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "WatchDealScanner::ScanWakeLock"
            )?.apply {
                setReferenceCounted(false)
                acquire(3 * 60 * 1000L) // Max 3 minutes safeguard
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.watchscanner.ACTION_START_SCAN"
        const val ACTION_STOP = "com.example.watchscanner.ACTION_STOP_SCAN"
        const val EXTRA_SITE_ID = "extra_site_id"
        const val EXTRA_IGNORE_COOLDOWN = "extra_ignore_cooldown"
        const val EXTRA_FORCE_RESTART = "extra_force_restart"

        fun startScan(
            context: Context,
            onlySiteId: String? = null,
            ignoreCooldown: Boolean = false,
            forceRestart: Boolean = false
        ) {
            val intent = Intent(context, WatchScanForegroundService::class.java).apply {
                action = ACTION_START
                if (onlySiteId != null) putExtra(EXTRA_SITE_ID, onlySiteId)
                putExtra(EXTRA_IGNORE_COOLDOWN, ignoreCooldown)
                putExtra(EXTRA_FORCE_RESTART, forceRestart)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopScan(context: Context) {
            val intent = Intent(context, WatchScanForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
