package com.example.watchscanner.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.WatchScannerApplication
import com.example.watchscanner.data.preferences.ScannerSettings
import com.example.watchscanner.notification.NotificationHelper
import java.util.concurrent.TimeUnit

class WatchScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? WatchScannerApplication ?: return Result.failure()
        val container = app.container

        runCatching {
            val notification = container.notificationHelper.buildForegroundScanNotification(
                statusText = "Scanare periodică în desfășurare...",
                completed = 0,
                total = 7
            )
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(
                    NotificationHelper.FGS_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                ForegroundInfo(NotificationHelper.FGS_NOTIFICATION_ID, notification)
            }
            setForeground(info)
        }

        val siteId = inputData.getString(KEY_ONLY_SITE_ID)
        val outcome = runCatching {
            container.scanEngine.runFullScan(onlySiteId = siteId)
        }
        return if (outcome.isSuccess) Result.success() else Result.retry()
    }

    companion object {
        const val PERIODIC_WORK_NAME = "watch_deal_periodic_scan"
        const val IMMEDIATE_WORK_NAME = "watch_deal_immediate_scan"
        const val KEY_ONLY_SITE_ID = "only_site_id"
    }
}

object ScanScheduler {

    fun syncSchedule(context: Context, settings: ScannerSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.backgroundScanEnabled) {
            wm.cancelUniqueWork(WatchScanWorker.PERIODIC_WORK_NAME)
            return
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (settings.wifiOnlyScan) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresBatteryNotLow(settings.requireBatteryNotLow)
            .build()

        val intervalMin = settings.scanIntervalMinutes.coerceAtLeast(15).toLong()
        val request = PeriodicWorkRequestBuilder<WatchScanWorker>(intervalMin, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        wm.enqueueUniquePeriodicWork(
            WatchScanWorker.PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateWorkManagerScan(context: Context, wifiOnly: Boolean) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<WatchScanWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            WatchScanWorker.IMMEDIATE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
