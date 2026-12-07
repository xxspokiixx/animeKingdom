package com.example.data.offline

import android.Manifest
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
import com.example.model.NotificationCategory

object NotificationHelper {
    const val CHANNEL_EPISODES = "kuro_episode_releases"
    const val CHANNEL_ACCOUNT = "kuro_account_activity"
    const val CHANNEL_OFFLINE = "kuro_offline_status"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channels = listOf(
                NotificationChannel(
                    CHANNEL_EPISODES,
                    "New Episode & Chapter Releases",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Automated alerts when tracked anime or manhwa releases a new chapter."
                },
                NotificationChannel(
                    CHANNEL_ACCOUNT,
                    "Account & Security Activity",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Real-time notifications for device sign-ins, biometric lock, and parental controls."
                },
                NotificationChannel(
                    CHANNEL_OFFLINE,
                    "Offline Status & Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Download progress, completion, and network offline mode updates."
                },
            )
            manager.createNotificationChannels(channels)
        }
    }

    fun showLocalNotification(
        context: Context,
        category: NotificationCategory,
        title: String,
        message: String,
        notificationId: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
    ) {
        ensureChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val channelId = when (category) {
            NotificationCategory.NEW_EPISODE -> CHANNEL_EPISODES
            NotificationCategory.ACCOUNT_ACTIVITY -> CHANNEL_ACCOUNT
            NotificationCategory.OFFLINE_STATUS -> CHANNEL_OFFLINE
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }
}
