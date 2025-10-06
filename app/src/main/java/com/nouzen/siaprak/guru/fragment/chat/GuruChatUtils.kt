package com.nouzen.siaprak.guru.fragment.chat

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

object GuruChatUtils {
    private const val TAG = "ChatUtils"
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    private val db = FirebaseFirestore.getInstance()

    /**
     * Generate chat group ID based on student, teacher, and DUDI IDs
     */
    fun generateChatGroupId(studentId: String, teacherId: String, dudiId: String): String {
        return "chat_${studentId}_${teacherId}_${dudiId}"
    }

    /**
     * Format timestamp for message display
     */
    fun formatMessageTime(timestamp: Timestamp): String {
        val now = Calendar.getInstance()
        val messageTime = Calendar.getInstance().apply {
            time = timestamp.toDate()
        }

        return when {
            isSameDay(now, messageTime) -> timeFormat.format(timestamp.toDate())
            isYesterday(now, messageTime) -> "Kemarin ${timeFormat.format(timestamp.toDate())}"
            else -> "${dateFormat.format(timestamp.toDate())} ${timeFormat.format(timestamp.toDate())}"
        }
    }

    /**
     * Check if two calendar instances represent the same day
     */
    private fun isSameDay(cal1: Calendar, cal2: Calendar): Boolean {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
                cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * Check if message time was yesterday
     */
    private fun isYesterday(now: Calendar, messageTime: Calendar): Boolean {
        val yesterday = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return isSameDay(yesterday, messageTime)
    }

    /**
     * Get role display name
     */
    fun getRoleDisplayName(role: String): String {
        return when (role.lowercase()) {
            "siswa" -> "Siswa"
            "guru" -> "Guru"
            "dudi" -> "DUDI"
            else -> role
        }
    }

    /**
     * Get role color resource ID
     */
    fun getRoleColorRes(role: String): Int {
        return when (role.lowercase()) {
            "siswa" -> android.R.color.holo_blue_dark
            "guru" -> android.R.color.holo_green_dark
            "dudi" -> android.R.color.holo_orange_dark
            else -> android.R.color.darker_gray
        }
    }

    /**
     * Update user's last seen timestamp
     */
    fun updateLastSeen(chatGroupId: String, userId: String) {
        if (chatGroupId.isEmpty() || userId.isEmpty()) return

        val updates = mapOf("members.$userId.lastSeen" to Timestamp.now())

        db.collection("chatGroups").document(chatGroupId)
            .update(updates)
            .addOnSuccessListener {
                Log.d(TAG, "Last seen updated for user: $userId")
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error updating last seen", e)
            }
    }

    /**
     * Mark messages as read
     */
    fun markMessagesAsRead(chatGroupId: String, userId: String) {
        if (chatGroupId.isEmpty() || userId.isEmpty()) return

        // This would typically update message read status in a separate collection
        // For now, we'll just update the last seen time
        updateLastSeen(chatGroupId, userId)
    }

    /**
     * Validate message content
     */
    fun isValidMessage(message: String): Boolean {
        return message.trim().isNotEmpty() && message.trim().length <= 1000
    }

    /**
     * Clean message content
     */
    fun cleanMessage(message: String): String {
        return message.trim().take(1000)
    }

    /**
     * Generate notification for new message
     */
    fun createMessageNotification(senderName: String, message: String): String {
        return "$senderName: ${if (message.length > 50) message.take(47) + "..." else message}"
    }

    /**
     * Check if user is authorized for chat group
     */
    fun isUserAuthorizedForGroup(chatGroup: ChatGroup, userId: String): Boolean {
        return chatGroup.studentId == userId ||
                chatGroup.teacherId == userId ||
                chatGroup.dudiId == userId
    }
}