package com.nouzen.siaprak.notifikasi

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.nouzen.siaprak.R
import com.nouzen.siaprak.siswa.chat.GroupChatActivity
import com.nouzen.siaprak.utils.AppLifecycleTracker
import kotlin.random.Random

class ChatNotificationService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "ChatNotificationService"
        private const val CHANNEL_ID = "chat_notifications"
        private const val CHANNEL_NAME = "Chat Messages"
        private const val CHANNEL_DESCRIPTION = "Notifications for new chat messages"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        Log.d(TAG, "From: ${remoteMessage.from}")

        // Check if message contains a data payload
        if (remoteMessage.data.isNotEmpty()) {
            Log.d(TAG, "Message data payload: ${remoteMessage.data}")
            handleDataMessage(remoteMessage.data)
        }

        // Check if message contains a notification payload
        remoteMessage.notification?.let {
            Log.d(TAG, "Message Notification Body: ${it.body}")

            // Only show notification if app is in background or different chat is open
            if (shouldShowNotification()) {
                showNotification(it.title ?: "New Message", it.body ?: "You have a new message")
            }
        }
    }

    override fun onNewToken(token: String) {
        Log.d(TAG, "Refreshed token: $token")
        sendRegistrationToServer(token)
    }

    private fun handleDataMessage(data: Map<String, String>) {
        val messageType = data["type"]
        val senderName = data["senderName"] ?: "Unknown"
        val senderRole = data["senderRole"] ?: ""
        val message = data["message"] ?: ""
        val chatGroupId = data["chatGroupId"] ?: ""
        val senderId = data["senderId"] ?: ""

        Log.d(TAG, "Handling data message - Type: $messageType, ChatGroup: $chatGroupId")

        when (messageType) {
            "chat_message" -> {
                // Check if we should show notification
                if (shouldShowChatNotification(chatGroupId, senderId)) {
                    val title = "$senderName ${getRoleDisplay(senderRole)}"
                    showChatNotification(title, message, chatGroupId)
                    Log.d(TAG, "FCM notification shown for chat message")
                } else {
                    Log.d(TAG, "FCM notification skipped - chat is currently open or user is sender")
                }
            }
            "announcement" -> {
                if (shouldShowNotification()) {
                    showNotification("Pengumuman Baru", message)
                }
            }
        }
    }

    /**
     * Check if should show notification based on app state
     */
    private fun shouldShowNotification(): Boolean {
        val sharedPref = getSharedPreferences("AppState", Context.MODE_PRIVATE)
        return !sharedPref.getBoolean("isAppInForeground", false)
    }

    /**
     * Check if should show chat notification based on chat context
     */
    private fun shouldShowChatNotification(chatGroupId: String, senderId: String): Boolean {
        val sharedPref = getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val appStatePref = getSharedPreferences("AppState", Context.MODE_PRIVATE)
        val currentUserId = sharedPref.getString("userId", "") ?: ""

        // Don't show notification if user is the sender
        if (senderId == currentUserId) {
            return false
        }

        // Show notification if:
        // 1. App is in background, OR
        // 2. App is in foreground but different chat is open
        val isAppInForeground = appStatePref.getBoolean("isAppInForeground", false)
        val currentChatId = appStatePref.getString("currentChatId", "") ?: ""

        return !isAppInForeground || currentChatId != chatGroupId
    }

    private fun getRoleDisplay(role: String): String {
        return when (role.lowercase()) {
            "siswa" -> "(Siswa)"
            "guru" -> "(Guru)"
            "dudi" -> "(DUDI)"
            else -> ""
        }
    }

    private fun showChatNotification(title: String, message: String, chatGroupId: String) {
        // Create intent to open GroupChatActivity
        val intent = Intent(this, GroupChatActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("chatGroupId", chatGroupId)
            putExtra("fromNotification", true)
        }

        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification) // Gunakan icon yang ada
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setGroup("CHAT_GROUP")
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(Random.nextInt(), notification)
    }

    private fun showNotification(title: String, message: String) {
        // Only show if app is in background
        if (!shouldShowNotification()) {
            return
        }

        // Create intent to main activity
        val packageName = packageName
        val intent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val pendingIntent = if (intent != null) {
            PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .apply {
                if (pendingIntent != null) {
                    setContentIntent(pendingIntent)
                }
            }
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(Random.nextInt(), notification)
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

            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun sendRegistrationToServer(token: String) {
        // Save FCM token to SharedPreferences and Firestore
        val sharedPref = getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        sharedPref.edit().putString("fcmToken", token).apply()

        val userId = sharedPref.getString("userId", "")
        if (!userId.isNullOrEmpty()) {
            // Update FCM token in Firestore
            ChatNotificationManager.updateFCMToken(userId, token)
            Log.d(TAG, "FCM token updated for user: $userId")
        }
    }
}