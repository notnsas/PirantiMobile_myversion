package com.nouzen.siaprak.notifikasi

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.messaging.FirebaseMessaging
import com.nouzen.siaprak.siswa.chat.ChatMessage
import com.nouzen.siaprak.siswa.chat.ChatUtils
import com.nouzen.siaprak.utils.AppLifecycleTracker

class ChatNotificationManager private constructor() {

    companion object {
        private const val TAG = "ChatNotificationManager"
        private val db = FirebaseFirestore.getInstance()
        private var instance: ChatNotificationManager? = null
        private var messageListener: ListenerRegistration? = null
        private var currentUserId: String = ""
        private var currentChatGroupId: String = ""

        fun getInstance(): ChatNotificationManager {
            if (instance == null) {
                instance = ChatNotificationManager()
            }
            return instance!!
        }

        /**
         * Update FCM token in Firestore - PERBAIKAN: Cek role terlebih dahulu
         */
        fun updateFCMToken(userId: String, token: String) {
            // Validate userId before proceeding
            if (userId.isBlank() || token.isBlank()) {
                Log.w(TAG, "Invalid userId or token. userId: '$userId', token: '$token'")
                return
            }

            val tokenData = mapOf(
                "fcmToken" to token,
                "lastUpdated" to com.google.firebase.Timestamp.now()
            )

            // PERBAIKAN: Tentukan role dari userId terlebih dahulu
            determineUserRole(userId) { role ->
                val collection = when (role) {
                    "siswa" -> "students"
                    "guru" -> "teachers"
                    "dudi" -> "dudi"
                    else -> {
                        Log.w(TAG, "Unknown role for user: $userId")
                        return@determineUserRole
                    }
                }

                db.collection(collection).document(userId)
                    .update(tokenData)
                    .addOnSuccessListener {
                        Log.d(TAG, "FCM token updated successfully for $role: $userId")
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Error updating FCM token for $role: $userId", e)
                    }
            }
        }

        /**
         * PERBAIKAN: Method untuk menentukan role user
         */
        private fun determineUserRole(userId: String, callback: (String) -> Unit) {
            // Check in students first
            db.collection("students").document(userId)
                .get()
                .addOnSuccessListener { document ->
                    if (document.exists()) {
                        callback("siswa")
                    } else {
                        // Check in teachers
                        db.collection("teachers").document(userId)
                            .get()
                            .addOnSuccessListener { teacherDoc ->
                                if (teacherDoc.exists()) {
                                    callback("guru")
                                } else {
                                    // Check in dudi
                                    db.collection("dudi").document(userId)
                                        .get()
                                        .addOnSuccessListener { dudiDoc ->
                                            if (dudiDoc.exists()) {
                                                callback("dudi")
                                            } else {
                                                Log.w(TAG, "User not found in any collection: $userId")
                                                callback("unknown")
                                            }
                                        }
                                        .addOnFailureListener { e ->
                                            Log.e(TAG, "Error checking DUDI collection", e)
                                            callback("unknown")
                                        }
                                }
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Error checking teachers collection", e)
                                callback("unknown")
                            }
                    }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Error checking students collection", e)
                    callback("unknown")
                }
        }
    }

    /**
     * Subscribe to chat group notifications
     */
    fun subscribeToChatGroup(chatGroupId: String) {
        if (chatGroupId.isNotEmpty()) {
            FirebaseMessaging.getInstance().subscribeToTopic("chat_$chatGroupId")
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        Log.d(TAG, "Subscribed to chat group: $chatGroupId")
                    } else {
                        Log.e(TAG, "Failed to subscribe to chat group: $chatGroupId", task.exception)
                    }
                }
        }
    }

    /**
     * Unsubscribe from chat group notifications
     */
    fun unsubscribeFromChatGroup(chatGroupId: String) {
        if (chatGroupId.isNotEmpty()) {
            FirebaseMessaging.getInstance().unsubscribeFromTopic("chat_$chatGroupId")
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        Log.d(TAG, "Unsubscribed from chat group: $chatGroupId")
                    } else {
                        Log.e(TAG, "Failed to unsubscribe from chat group: $chatGroupId", task.exception)
                    }
                }
        }
    }

    /**
     * Start global message listening - PERBAIKAN UTAMA
     */
    fun startGlobalMessageListening(userId: String, context: Context) {
        if (userId.isEmpty()) return

        currentUserId = userId

        // Stop existing listener
        stopListeningForMessages()

        Log.d(TAG, "Starting global message listening for user: $userId")

        // PERBAIKAN: Cari chat groups berdasarkan role user
        determineUserRoleAndFindChats(userId, context)
    }

    /**
     * PERBAIKAN: Method untuk menentukan role dan mencari chat groups
     */
    private fun determineUserRoleAndFindChats(userId: String, context: Context) {
        // Check user role first
        db.collection("students").document(userId)
            .get()
            .addOnSuccessListener { studentDoc ->
                if (studentDoc.exists()) {
                    // User is student
                    Log.d(TAG, "User is student: $userId")
                    val teacherId = studentDoc.getString("teacherId") ?: ""
                    val dudiId = studentDoc.getString("dudiId") ?: ""

                    if (teacherId.isNotEmpty() && dudiId.isNotEmpty()) {
                        val chatGroupId = "chat_${teacherId}_${dudiId}"
                        Log.d(TAG, "Student chat group: $chatGroupId")
                        startListeningForMessagesInGroup(chatGroupId, userId, context)
                    }
                } else {
                    // Check if user is teacher
                    db.collection("teachers").document(userId)
                        .get()
                        .addOnSuccessListener { teacherDoc ->
                            if (teacherDoc.exists()) {
                                // User is teacher
                                Log.d(TAG, "User is teacher: $userId")
                                findTeacherChatGroups(userId, context)
                            } else {
                                // Check if user is DUDI
                                db.collection("dudi").document(userId)
                                    .get()
                                    .addOnSuccessListener { dudiDoc ->
                                        if (dudiDoc.exists()) {
                                            // User is DUDI
                                            Log.d(TAG, "User is DUDI: $userId")
                                            findDudiChatGroups(userId, context)
                                        } else {
                                            Log.w(TAG, "User not found in any collection: $userId")
                                        }
                                    }
                                    .addOnFailureListener { e ->
                                        Log.e(TAG, "Error checking DUDI collection", e)
                                    }
                            }
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Error checking teachers collection", e)
                        }
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error checking students collection", e)
            }
    }

    /**
     * PERBAIHAN: Find chat groups untuk teacher
     */
    private fun findTeacherChatGroups(teacherId: String, context: Context) {
        // Find students under this teacher
        db.collection("students")
            .whereEqualTo("teacherId", teacherId)
            .get()
            .addOnSuccessListener { documents ->
                val chatGroupIds = mutableSetOf<String>()

                documents.forEach { studentDoc ->
                    val dudiId = studentDoc.getString("dudiId")
                    if (!dudiId.isNullOrEmpty()) {
                        val chatGroupId = "chat_${teacherId}_${dudiId}"
                        chatGroupIds.add(chatGroupId)
                    }
                }

                Log.d(TAG, "Found ${chatGroupIds.size} chat groups for teacher: $teacherId")
                Log.d(TAG, "Teacher chat groups: $chatGroupIds")

                chatGroupIds.forEach { chatGroupId ->
                    startListeningForMessagesInGroup(chatGroupId, teacherId, context)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error finding chat groups for teacher", e)
            }
    }

    /**
     * PERBAIKAN: Find chat groups untuk DUDI
     */
    private fun findDudiChatGroups(dudiId: String, context: Context) {
        // Find students under this DUDI
        db.collection("students")
            .whereEqualTo("dudiId", dudiId)
            .get()
            .addOnSuccessListener { documents ->
                val chatGroupIds = mutableSetOf<String>()

                documents.forEach { studentDoc ->
                    val teacherId = studentDoc.getString("teacherId")
                    if (!teacherId.isNullOrEmpty()) {
                        val chatGroupId = "chat_${teacherId}_${dudiId}"
                        chatGroupIds.add(chatGroupId)
                    }
                }

                Log.d(TAG, "Found ${chatGroupIds.size} chat groups for DUDI: $dudiId")
                Log.d(TAG, "DUDI chat groups: $chatGroupIds")

                chatGroupIds.forEach { chatGroupId ->
                    startListeningForMessagesInGroup(chatGroupId, dudiId, context)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error finding chat groups for DUDI", e)
            }
    }

    /**
     * Listen for messages in specific chat group
     */
    private fun startListeningForMessagesInGroup(chatGroupId: String, userId: String, context: Context) {
        Log.d(TAG, "Starting to listen for messages in group: $chatGroupId for user: $userId")

        db.collection("chatGroups").document(chatGroupId)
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

                    Log.d(TAG, "Message received - ID: ${message.id}, Sender: ${message.senderId}, Current User: $userId")

                    // Only notify if message is from another user
                    if (message.senderId != userId) {
                        Log.d(TAG, "Message is from another user, handling notification")
                        handleNewMessage(message, chatGroupId, context)
                    } else {
                        Log.d(TAG, "Message is from current user, skipping notification")
                    }
                }
            }
    }

    /**
     * Handle new message - decide whether to show notification
     */
    private fun handleNewMessage(message: ChatMessage, chatGroupId: String, context: Context) {
        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        val isAppInForeground = sharedPref.getBoolean("isAppInForeground", false)
        val currentChatId = sharedPref.getString("currentChatId", "") ?: ""

        Log.d(TAG, "=== NOTIFICATION DECISION ===")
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
            Log.d(TAG, "Showing local notification...")
            val localNotificationManager = LocalNotificationManager(context)
            localNotificationManager.showChatMessageNotification(
                message.senderName,
                message.senderRole,
                message.message,
                chatGroupId
            )
            Log.d(TAG, "Local notification request sent for message from: ${message.senderName}")
        } else {
            Log.d(TAG, "Notification skipped - chat is currently open")
        }
        Log.d(TAG, "=== END NOTIFICATION DECISION ===")
    }

    /**
     * Start listening for new messages in a chat group - UNTUK BACKWARD COMPATIBILITY
     */
    fun startListeningForMessages(chatGroupId: String, userId: String, onNewMessage: (ChatMessage) -> Unit) {
        if (chatGroupId.isEmpty()) return

        currentChatGroupId = chatGroupId
        currentUserId = userId

        // Remove existing listener if any
        stopListeningForMessages()

        messageListener = db.collection("chatGroups").document(chatGroupId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(1)
            .addSnapshotListener { snapshots, e ->
                if (e != null) {
                    Log.w(TAG, "Listen failed for messages", e)
                    return@addSnapshotListener
                }

                snapshots?.forEach { document ->
                    val message = ChatMessage(
                        id = document.id,
                        senderId = document.getString("senderId") ?: "",
                        senderName = document.getString("senderName") ?: "",
                        senderRole = document.getString("senderRole") ?: "",
                        message = document.getString("message") ?: "",
                        timestamp = document.getTimestamp("timestamp") ?: com.google.firebase.Timestamp.now()
                    )

                    // Only notify if message is from another user
                    if (message.senderId != userId) {
                        onNewMessage(message)
                    }
                }
            }
    }

    /**
     * Stop listening for messages
     */
    fun stopListeningForMessages() {
        messageListener?.remove()
        messageListener = null
    }

    /**
     * Send push notification to chat group members
     */
    fun sendChatNotification(chatGroupId: String, senderUserId: String, senderName: String, senderRole: String, message: String) {
        // Get chat group members to send notification
        db.collection("chatGroups").document(chatGroupId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    val members = document.get("members") as? List<Map<String, Any>> ?: return@addOnSuccessListener

                    members.forEach { member ->
                        val memberId = member["id"] as? String ?: return@forEach
                        val memberRole = member["role"] as? String ?: return@forEach

                        // Don't send notification to the sender
                        if (memberId != senderUserId) {
                            sendNotificationToUser(memberId, memberRole, senderName, senderRole, message, chatGroupId)
                        }
                    }
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting chat group members", e)
            }
    }

    /**
     * Send notification to specific user
     */
    private fun sendNotificationToUser(userId: String, userRole: String, senderName: String, senderRole: String, message: String, chatGroupId: String) {
        val collection = when (userRole.lowercase()) {
            "siswa" -> "students"
            "guru" -> "teachers"
            "dudi" -> "dudi"
            else -> return
        }

        db.collection(collection).document(userId)
            .get()
            .addOnSuccessListener { document ->
                val fcmToken = document.getString("fcmToken")
                if (!fcmToken.isNullOrEmpty()) {
                    // Send FCM message using HTTP API or Admin SDK
                    // This would typically be done through your backend server
                    Log.d(TAG, "Sending notification to user: $userId with token: $fcmToken")

                    // For now, we'll use topic messaging instead of direct token messaging
                    // The actual HTTP request to FCM would be implemented in your backend
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting user FCM token", e)
            }
    }

    /**
     * Initialize notification manager for a user
     */
    fun initializeForUser(context: Context, userId: String) {
        // Validate userId before proceeding
        if (userId.isBlank()) {
            Log.w(TAG, "Cannot initialize notifications: userId is empty or blank")
            return
        }

        Log.d(TAG, "Initializing notifications for user: $userId")

        // Start background service for notifications without FCM
        BackgroundChatService.startService(context, userId)

        // Also initialize FCM as backup (optional)
        FirebaseMessaging.getInstance().token
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result
                    if (!token.isNullOrBlank()) {
                        Log.d(TAG, "FCM registration token obtained: ${token.take(10)}...")

                        // Save token to SharedPreferences
                        val sharedPref = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
                        sharedPref.edit().putString("fcmToken", token).apply()

                        // Update token in Firestore
                        updateFCMToken(userId, token)
                    } else {
                        Log.w(TAG, "FCM token is null or empty")
                    }
                } else {
                    Log.w(TAG, "Fetching FCM registration token failed", task.exception)
                }
            }
    }

    /**
     * Handle app visibility changes
     */
    fun onAppVisible(chatGroupId: String, userId: String) {
        if (chatGroupId.isNotEmpty()) {
            // Mark messages as read when app becomes visible
            ChatUtils.markMessagesAsRead(chatGroupId, userId)
        }
    }

    fun onAppBackground(chatGroupId: String, userId: String) {
        if (chatGroupId.isNotEmpty()) {
            // Update last seen when app goes to background
            ChatUtils.updateLastSeen(chatGroupId, userId)
        }
    }

    /**
     * Clean up resources
     */
    fun cleanup() {
        stopListeningForMessages()
    }

    /**
     * Stop background service and cleanup
     */
    fun stopBackgroundService(context: Context) {
        BackgroundChatService.stopService(context)
        cleanup()
    }

    /**
     * Update current chat context - call this from GroupChatActivity
     */
    fun updateCurrentChatContext(chatGroupId: String, context: Context) {
        currentChatGroupId = chatGroupId

        // Update in SharedPreferences
        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        sharedPref.edit().putString("currentChatId", chatGroupId).apply()
        Log.d(TAG, "Updated current chat context: $chatGroupId")
    }

    /**
     * Clear current chat context - call this when leaving GroupChatActivity
     */
    fun clearCurrentChatContext(context: Context) {
        currentChatGroupId = ""

        // Update in SharedPreferences
        val sharedPref = context.getSharedPreferences("AppState", Context.MODE_PRIVATE)
        sharedPref.edit().remove("currentChatId").apply()
        Log.d(TAG, "Cleared current chat context")
    }
}