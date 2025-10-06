package com.nouzen.siaprak.notifikasi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.R
import com.nouzen.siaprak.siswa.chat.ChatMessage
import com.nouzen.siaprak.siswa.chat.GroupChatActivity
import com.nouzen.siaprak.utils.AppLifecycleTracker

class BackgroundChatService : Service() {

    companion object {
        private const val TAG = "BackgroundChatService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "background_chat_service"
        private const val CHANNEL_NAME = "Background Chat Service"
        private const val CHANNEL_DESCRIPTION = "Service untuk menerima notifikasi chat saat aplikasi tidak aktif"
        
        private var isServiceRunning = false
        private var messageListeners: MutableList<ListenerRegistration> = mutableListOf()
        private var currentUserId: String = ""
        
        fun startService(context: Context, userId: String) {
            if (!isServiceRunning) {
                currentUserId = userId
                val intent = Intent(context, BackgroundChatService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
        
        fun stopService(context: Context) {
            if (isServiceRunning) {
                val intent = Intent(context, BackgroundChatService::class.java)
                context.stopService(intent)
            }
        }
    }

    private val db = FirebaseFirestore.getInstance()
    private lateinit var localNotificationManager: LocalNotificationManager

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "BackgroundChatService created")
        localNotificationManager = LocalNotificationManager(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "BackgroundChatService started")
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createForegroundNotification())
        
        isServiceRunning = true
        
        // Start listening for messages
        startListeningForMessages()
        
        return START_STICKY // Restart service if killed
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "BackgroundChatService destroyed")
        
        // Stop all listeners
        stopListeningForMessages()
        isServiceRunning = false
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = CHANNEL_DESCRIPTION
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }

            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createForegroundNotification(): Notification {
        val intent = Intent(this, GroupChatActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SiaPrak Chat")
            .setContentText("Menerima notifikasi chat...")
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun startListeningForMessages() {
        if (currentUserId.isEmpty()) {
            Log.w(TAG, "Cannot start listening: userId is empty")
            return
        }

        Log.d(TAG, "Starting to listen for messages for user: $currentUserId")

        // Get all chat groups where user is a member
        getUserChatGroups(currentUserId) { chatGroupIds ->
            chatGroupIds.forEach { chatGroupId ->
                startListeningForMessagesInGroup(chatGroupId)
            }
        }
    }

    private fun getUserChatGroups(userId: String, callback: (List<String>) -> Unit) {
        Log.d(TAG, "Getting chat groups for user: $userId")

        // First try with memberIds array
        db.collection("chatGroups")
            .whereArrayContains("memberIds", userId)
            .get()
            .addOnSuccessListener { documents ->
                val chatGroupIds = documents.map { it.id }
                Log.d(TAG, "Found ${chatGroupIds.size} chat groups with memberIds for user: $userId")

                if (chatGroupIds.isNotEmpty()) {
                    callback(chatGroupIds)
                } else {
                    // Fallback: search by generated chat group pattern
                    searchByUserPattern(userId, callback)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting user chat groups with memberIds", e)
                // Fallback: search by generated chat group pattern
                searchByUserPattern(userId, callback)
            }
    }

    private fun searchByUserPattern(userId: String, callback: (List<String>) -> Unit) {
        Log.d(TAG, "Searching by user pattern for user: $userId")

        // Get user data first to find their chat group
        db.collection("students").document(userId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    val teacherId = document.getString("teacherId") ?: ""
                    val dudiId = document.getString("dudiId") ?: ""

                    if (teacherId.isNotEmpty() && dudiId.isNotEmpty()) {
                        val expectedChatGroupId = "chat_${teacherId}_${dudiId}"
                        Log.d(TAG, "Expected chat group ID: $expectedChatGroupId")

                        // Check if this chat group exists
                        db.collection("chatGroups").document(expectedChatGroupId)
                            .get()
                            .addOnSuccessListener { chatDoc ->
                                if (chatDoc.exists()) {
                                    Log.d(TAG, "Found chat group by pattern: $expectedChatGroupId")
                                    callback(listOf(expectedChatGroupId))
                                } else {
                                    Log.d(TAG, "Chat group not found by pattern")
                                    searchInMembersArray(userId, callback)
                                }
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Error checking chat group by pattern", e)
                                searchInMembersArray(userId, callback)
                            }
                    } else {
                        Log.w(TAG, "Teacher ID or DUDI ID is empty")
                        searchInMembersArray(userId, callback)
                    }
                } else {
                    Log.w(TAG, "Student document not found")
                    searchInMembersArray(userId, callback)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting student data", e)
                searchInMembersArray(userId, callback)
            }
    }

    private fun searchInMembersArray(userId: String, callback: (List<String>) -> Unit) {
        Log.d(TAG, "Searching in members array for user: $userId")

        db.collection("chatGroups")
            .get()
            .addOnSuccessListener { documents ->
                val chatGroupIds = documents.mapNotNull { document ->
                    val members = document.get("members") as? List<Map<String, Any>>
                    val isUserMember = members?.any { member ->
                        (member["id"] as? String) == userId
                    } ?: false

                    if (isUserMember) {
                        Log.d(TAG, "User found in chat group: ${document.id}")
                        document.id
                    } else {
                        null
                    }
                }

                Log.d(TAG, "Found ${chatGroupIds.size} chat groups with members array for user: $userId")
                callback(chatGroupIds)
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error searching in members array", e)
                callback(emptyList())
            }
    }

    private fun startListeningForMessagesInGroup(chatGroupId: String) {
        Log.d(TAG, "Starting to listen for messages in group: $chatGroupId")

        val listener = db.collection("chatGroups").document(chatGroupId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(1)
            .addSnapshotListener { snapshots, e ->
                if (e != null) {
                    Log.w(TAG, "Listen failed for messages in group: $chatGroupId", e)
                    return@addSnapshotListener
                }

                Log.d(TAG, "Received snapshot for group: $chatGroupId, documents: ${snapshots?.size()}")

                snapshots?.forEach { document ->
                    val message = ChatMessage(
                        id = document.id,
                        senderId = document.getString("senderId") ?: "",
                        senderName = document.getString("senderName") ?: "",
                        senderRole = document.getString("senderRole") ?: "",
                        message = document.getString("message") ?: "",
                        timestamp = document.getTimestamp("timestamp") ?: com.google.firebase.Timestamp.now()
                    )

                    Log.d(TAG, "Message received - ID: ${message.id}, Sender: ${message.senderId}, Current User: $currentUserId")

                    // Only notify if message is from another user
                    if (message.senderId != currentUserId) {
                        Log.d(TAG, "Message is from another user, handling notification")
                        handleNewMessage(message, chatGroupId)
                    } else {
                        Log.d(TAG, "Message is from current user, skipping notification")
                    }
                }
            }

        messageListeners.add(listener)
    }

    private fun handleNewMessage(message: ChatMessage, chatGroupId: String) {
        val sharedPref = getSharedPreferences("AppState", Context.MODE_PRIVATE)
        val isAppInForeground = sharedPref.getBoolean("isAppInForeground", false)
        val currentChatId = sharedPref.getString("currentChatId", "") ?: ""

        Log.d(TAG, "=== BACKGROUND NOTIFICATION DECISION ===")
        Log.d(TAG, "Message: ${message.message}")
        Log.d(TAG, "From: ${message.senderName} (${message.senderRole})")
        Log.d(TAG, "App in foreground: $isAppInForeground")
        Log.d(TAG, "Current chat ID: '$currentChatId'")
        Log.d(TAG, "Message chat ID: '$chatGroupId'")
        Log.d(TAG, "Chat IDs match: ${currentChatId == chatGroupId}")

        // Show notification if:
        // 1. App is in background, OR
        // 2. App is in foreground but different chat is open
        val shouldShowNotification = !isAppInForeground || currentChatId != chatGroupId

        Log.d(TAG, "Should show notification: $shouldShowNotification")

        if (shouldShowNotification) {
            Log.d(TAG, "Showing background notification...")
            localNotificationManager.showChatMessageNotification(
                message.senderName,
                message.senderRole,
                message.message,
                chatGroupId
            )
            Log.d(TAG, "Background notification sent for message from: ${message.senderName}")
        } else {
            Log.d(TAG, "Background notification skipped - chat is currently open")
        }
        Log.d(TAG, "=== END BACKGROUND NOTIFICATION DECISION ===")
    }

    private fun stopListeningForMessages() {
        Log.d(TAG, "Stopping all message listeners")
        messageListeners.forEach { listener ->
            listener.remove()
        }
        messageListeners.clear()
    }
}


