package com.nouzen.siaprak.notifikasi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nouzen.siaprak.R
import com.nouzen.siaprak.siswa.chat.GroupChatActivity
import kotlin.random.Random

class LocalNotificationManager(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "local_chat_notifications"
        private const val CHANNEL_NAME = "Local Chat Notifications"
        private const val CHANNEL_DESCRIPTION = "Real-time notifications for new chat messages"
    }

    private val notificationManager = NotificationManagerCompat.from(context)

    init {
        createNotificationChannel()
    }

    /**
     * Show notification for new chat message
     */
    fun showChatMessageNotification(
        senderName: String,
        senderRole: String,
        message: String,
        chatGroupId: String
    ) {
        // Don't show notification if app is in foreground and chat is open
        if (isAppInForeground() && isChatOpen(chatGroupId)) {
            return
        }

        val title = "$senderName (${getRoleDisplay(senderRole)})"
        val truncatedMessage = if (message.length > 100) {
            message.substring(0, 97) + "..."
        } else {
            message
        }

        val intent = Intent(context, GroupChatActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("chatGroupId", chatGroupId)
            putExtra("fromNotification", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            Random.nextInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification) // Gunakan icon yang sudah ada
            .setContentTitle(title)
            .setContentText(truncatedMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setGroup("CHAT_GROUP")
            .build()

        notificationManager.notify(Random.nextInt(), notification)
    }

    /**
     * Show notification for announcement
     */
    fun showAnnouncementNotification(title: String, content: String) {
        if (isAppInForeground()) {
            return
        }

        // Create intent to main activity using package manager
        val packageName = context.packageName
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = if (intent != null) {
            PendingIntent.getActivity(
                context,
                Random.nextInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Pengumuman Baru")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .apply {
                if (pendingIntent != null) {
                    setContentIntent(pendingIntent)
                }
            }
            .build()

        notificationManager.notify(Random.nextInt(), notification)
    }

    /**
     * Cancel all chat notifications
     */
    fun cancelAllChatNotifications() {
        notificationManager.cancelAll()
    }

    /**
     * Cancel notifications for specific chat group
     */
    fun cancelChatGroupNotifications(chatGroupId: String) {
        // This would require tracking notification IDs by chat group
        // For simplicity, we'll cancel all for now
        notificationManager.cancelAll()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESCRIPTION
                enableVibration(true)
                enableLights(true)
                setShowBadge(true)
            }

            val systemNotificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            systemNotificationManager.createNotificationChannel(channel)
        }
    }

    private fun getRoleDisplay(role: String): String {
        return when (role.lowercase()) {
            "siswa" -> "Siswa"
            "guru" -> "Guru"
            "dudi" -> "DUDI"
            else -> role
        }
    }

    private fun isAppInForeground(): Boolean {
        // Get app state from SharedPreferences or use ActivityLifecycleCallbacks
        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        return sharedPref.getBoolean("isAppInForeground", false)
    }

    private fun isChatOpen(chatGroupId: String): Boolean {
        // Check if specific chat is currently open
        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        val currentChatId = sharedPref.getString("currentChatId", "")
        return currentChatId == chatGroupId
    }
}