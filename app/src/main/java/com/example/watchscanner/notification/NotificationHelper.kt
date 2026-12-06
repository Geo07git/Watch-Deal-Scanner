package com.example.watchscanner.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.watchscanner.data.local.entity.WatchListingEntity
import com.example.watchscanner.domain.model.NotificationType

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_DEALS = "deals_high_priority"
        const val CHANNEL_AUCTIONS = "auctions_ending_soon"
        const val CHANNEL_SCANNER = "scanner_status"
        const val FGS_NOTIFICATION_ID = 9001
        const val EXTRA_LISTING_ID = "extra_listing_id"
    }

    fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return

            val dealsChannel = NotificationChannel(
                CHANNEL_DEALS,
                context.getString(R.string.channel_deals_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_deals_desc)
            }

            val auctionsChannel = NotificationChannel(
                CHANNEL_AUCTIONS,
                context.getString(R.string.channel_auctions_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_auctions_desc)
            }

            val scannerChannel = NotificationChannel(
                CHANNEL_SCANNER,
                context.getString(R.string.channel_scanner_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_scanner_desc)
                setShowBadge(false)
            }

            manager.createNotificationChannels(listOf(dealsChannel, auctionsChannel, scannerChannel))
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildForegroundScanNotification(statusText: String, completed: Int, total: Int): Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_SCANNER)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(statusText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), completed.coerceAtLeast(0), total <= 0)
            .build()
    }

    fun notifyDeal(
        listing: WatchListingEntity,
        title: String,
        message: String,
        type: NotificationType
    ) {
        if (!hasNotificationPermission()) return

        val channel = if (type == NotificationType.ENDING_SOON) CHANNEL_AUCTIONS else CHANNEL_DEALS
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_LISTING_ID, listing.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            listing.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(listing.id.hashCode(), notification)
        }
    }
}
