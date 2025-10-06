package com.nouzen.siaprak.guru.fragment.chat

import com.google.firebase.Timestamp

// Data class for chat group
data class ChatGroup(
    val id: String = "",
    val members: List<ChatMember> = emptyList(),
    val createdAt: Timestamp = Timestamp.now(),
    val createdBy: String = "",
    val lastMessage: String = "",
    val lastMessageAt: Timestamp = Timestamp.now(),
    val studentId: String = "",
    val teacherId: String = "",
    val dudiId: String = ""
)

// Data class for chat group members
data class ChatMember(
    val id: String = "",
    val name: String = "",
    val role: String = "", // siswa, guru, dudi
    val email: String = "",
    val isOnline: Boolean = false,
    val lastSeen: Timestamp? = null
)

// Data class for chat messages (moved from GroupChatActivity)
data class ChatMessage(
    val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "",
    val message: String = "",
    val timestamp: Timestamp = Timestamp.now(),
    val messageType: String = "text" // text, image, file
)

// Data class for message status
data class MessageStatus(
    val messageId: String = "",
    val userId: String = "",
    val isDelivered: Boolean = false,
    val isRead: Boolean = false,
    val deliveredAt: Timestamp? = null,
    val readAt: Timestamp? = null
)