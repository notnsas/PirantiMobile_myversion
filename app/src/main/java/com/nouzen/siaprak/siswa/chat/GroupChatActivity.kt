package com.nouzen.siaprak.siswa.chat

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.R
import com.nouzen.siaprak.notifikasi.ChatNotificationManager
import com.nouzen.siaprak.notifikasi.LocalNotificationManager

class GroupChatActivity : AppCompatActivity() {

    private lateinit var rvMessages: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var tvChatTitle: TextView
    private lateinit var tvChatMembers: TextView
    private lateinit var progressBar: ProgressBar

    private val db = FirebaseFirestore.getInstance()
    private val TAG = "GroupChatActivity"

    private lateinit var messagesAdapter: MessagesAdapter
    private val messagesList = mutableListOf<ChatMessage>()

    // User data
    private var userId = ""
    private var userEmail = ""
    private var userName = ""
    private var userRole = "siswa"
    private var chatGroupId = ""

    // Notification managers - make them nullable initially
    private var notificationManager: ChatNotificationManager? = null
    private var localNotificationManager: LocalNotificationManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_chat)

        Log.d(TAG, "=== GroupChatActivity onCreate START ===")

        initViews()

        // ✅ PERBAIKAN: Panggil semua initialization setelah getUserData berhasil
        getUserDataAndInitialize()
    }

    private fun getUserDataAndInitialize() {
        val sharedPref = getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        userId = sharedPref.getString("userId", "") ?: ""
        userEmail = sharedPref.getString("userEmail", "") ?: ""
        userName = sharedPref.getString("userName", "") ?: ""

        Log.d(TAG, "User data: userId='$userId', userName='$userName'")

        if (userId.isEmpty()) {
            Toast.makeText(this, "User data not found. Please login again.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        // ✅ PERBAIKAN: Initialize semua setelah userId tersedia
        initNotificationManagers()
        setupRecyclerView()
        setupListeners()
        handleNotificationIntent()
        createOrJoinChatGroup()

        Log.d(TAG, "=== GroupChatActivity initialization completed ===")
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "=== onResume START ===")

        setAppForegroundState(true)
        setChatOpenState(chatGroupId, true)

        Log.d(TAG, "App state - Foreground: true, ChatId: '$chatGroupId'")

        // Update current chat context di notification manager
        if (chatGroupId.isNotEmpty()) {
            notificationManager?.updateCurrentChatContext(chatGroupId, this)
            Log.d(TAG, "Updated chat context: $chatGroupId")
        }

        // Mark messages as read when activity is visible
        if (chatGroupId.isNotEmpty()) {
            ChatUtils.markMessagesAsRead(chatGroupId, userId)
            notificationManager?.onAppVisible(chatGroupId, userId)
            // Cancel notifications for this chat
            localNotificationManager?.cancelChatGroupNotifications(chatGroupId)
            Log.d(TAG, "Marked messages as read and canceled notifications")
        }

        Log.d(TAG, "=== onResume END ===")
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "=== onPause START ===")

        setAppForegroundState(false)
        setChatOpenState("", false)

        Log.d(TAG, "App state - Foreground: false, ChatId: cleared")

        // Clear current chat context di notification manager
        notificationManager?.clearCurrentChatContext(this)

        // Update last seen when leaving the chat
        if (chatGroupId.isNotEmpty()) {
            ChatUtils.updateLastSeen(chatGroupId, userId)
            notificationManager?.onAppBackground(chatGroupId, userId)
            Log.d(TAG, "Updated last seen and set app to background")
        }

        Log.d(TAG, "=== onPause END ===")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "=== onDestroy START ===")

        // Clear current chat context di notification manager
        notificationManager?.clearCurrentChatContext(this)
        notificationManager?.cleanup()

        Log.d(TAG, "=== onDestroy END ===")
    }

    // Handler untuk tombol back di XML
    fun onBackPressed(view: View) {
        finish()
    }

    private fun initViews() {
        rvMessages = findViewById(R.id.rvMessages)
        etMessage = findViewById(R.id.etMessage)
        btnSend = findViewById(R.id.btnSend)
        tvChatTitle = findViewById(R.id.tvChatTitle)
        tvChatMembers = findViewById(R.id.tvChatMembers)
        progressBar = findViewById(R.id.progressBar)

        // Initially disable send button
        btnSend.isEnabled = false
    }

    private fun initNotificationManagers() {
        Log.d(TAG, "=== initNotificationManagers START ===")

        try {
            notificationManager = ChatNotificationManager.getInstance()
            localNotificationManager = LocalNotificationManager(this)

            if (userId.isNotEmpty()) {
                // Initialize notification manager for this user
                notificationManager?.initializeForUser(this, userId)
                Log.d(TAG, "Notification managers initialized for user: $userId")
            } else {
                Log.w(TAG, "Cannot initialize notification managers: userId is empty")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing notification managers", e)
        }

        Log.d(TAG, "=== initNotificationManagers END ===")
    }

    private fun handleNotificationIntent() {
        val intentChatGroupId = intent.getStringExtra("chatGroupId")
        val fromNotification = intent.getBooleanExtra("fromNotification", false)

        Log.d(TAG, "=== handleNotificationIntent ===")
        Log.d(TAG, "intentChatGroupId: '$intentChatGroupId'")
        Log.d(TAG, "fromNotification: $fromNotification")

        if (fromNotification && !intentChatGroupId.isNullOrEmpty()) {
            chatGroupId = intentChatGroupId
            Log.d(TAG, "Opened from notification for chat group: $chatGroupId")

            // Update chat context jika dibuka dari notifikasi
            notificationManager?.updateCurrentChatContext(chatGroupId, this)
        }
    }

    private fun setupRecyclerView() {
        messagesAdapter = MessagesAdapter(messagesList, userId)
        rvMessages.layoutManager = LinearLayoutManager(this)
        rvMessages.adapter = messagesAdapter
    }

    private fun setupListeners() {
        btnSend.setOnClickListener {
            sendMessage()
        }

        etMessage.setOnEditorActionListener { _, _, _ ->
            sendMessage()
            true
        }
    }

    private fun createOrJoinChatGroup() {
        showLoading(true)

        Log.d(TAG, "=== createOrJoinChatGroup START ===")

        // Get student data to find teacher and DUDI
        db.collection("students").document(userId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    val teacherId = document.getString("teacherId") ?: ""
                    val dudiId = document.getString("dudiId") ?: ""
                    val teacherName = document.getString("teacherName") ?: "Guru Pembimbing"
                    val dudiName = document.getString("dudiName") ?: "Pembimbing DUDI"

                    Log.d(TAG, "Student data - teacherId: '$teacherId', dudiId: '$dudiId'")

                    if (teacherId.isEmpty() || dudiId.isEmpty()) {
                        showError("Student data incomplete. Missing teacher or DUDI assignment.")
                        return@addOnSuccessListener
                    }

                    // Generate chat group ID based ONLY on teacher and DUDI
                    if (chatGroupId.isEmpty()) {
                        chatGroupId = "chat_${teacherId}_${dudiId}"
                    }

                    Log.d(TAG, "Generated/Using chat group ID: $chatGroupId")

                    // Update chat context setelah mendapat chatGroupId
                    notificationManager?.updateCurrentChatContext(chatGroupId, this)

                    // Set chat title
                    tvChatTitle.text = "Group PKL Chat"
                    tvChatMembers.text = "Siswa, $teacherName, $dudiName"

                    // Subscribe to notifications for this chat group
                    notificationManager?.subscribeToChatGroup(chatGroupId)

                    // Check if chat group already exists
                    checkAndCreateChatGroup(teacherId, dudiId, teacherName, dudiName)
                } else {
                    showError("Student data not found")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting student data", e)
                showError("Failed to load student data: ${e.message}")
            }
    }

    private fun checkAndCreateChatGroup(teacherId: String, dudiId: String, teacherName: String, dudiName: String) {
        Log.d(TAG, "Checking chat group: $chatGroupId")

        db.collection("chatGroups").document(chatGroupId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    Log.d(TAG, "Chat group already exists")
                    addStudentToExistingGroup()
                    loadMessages()
                } else {
                    Log.d(TAG, "Creating new chat group")
                    createNewChatGroup(teacherId, dudiId, teacherName, dudiName)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error checking chat group", e)
                showError("Failed to check chat group: ${e.message}")
            }
    }

    private fun addStudentToExistingGroup() {
        db.collection("chatGroups").document(chatGroupId)
            .get()
            .addOnSuccessListener { document ->
                val members = document.get("members") as? List<Map<String, Any>> ?: emptyList()
                val isStudentMember = members.any { (it["id"] as String) == userId }

                Log.d(TAG, "Existing members count: ${members.size}, isStudentMember: $isStudentMember")

                if (!isStudentMember) {
                    val newStudentMember = mapOf(
                        "id" to userId,
                        "name" to userName,
                        "role" to "siswa",
                        "email" to userEmail
                    )

                    val updatedMembers = members.toMutableList()
                    updatedMembers.add(newStudentMember)

                    // Pastikan memberIds juga diupdate
                    val memberIds = updatedMembers.map { it["id"] as String }

                    val updates = mapOf(
                        "members" to updatedMembers,
                        "memberIds" to memberIds
                    )

                    db.collection("chatGroups").document(chatGroupId)
                        .update(updates)
                        .addOnSuccessListener {
                            Log.d(TAG, "Student added to existing chat group with memberIds")
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Error adding student to group", e)
                        }
                } else {
                    // Pastikan memberIds ada meskipun user sudah member
                    val memberIds = document.get("memberIds") as? List<String>
                    if (memberIds == null) {
                        Log.d(TAG, "Adding memberIds to existing chat group")
                        val extractedMemberIds = members.map { it["id"] as String }
                        db.collection("chatGroups").document(chatGroupId)
                            .update("memberIds", extractedMemberIds)
                            .addOnSuccessListener {
                                Log.d(TAG, "MemberIds added to existing chat group")
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Error adding memberIds", e)
                            }
                    }
                    Log.d(TAG, "Student is already a member of this group")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error checking group members", e)
            }
    }

    private fun createNewChatGroup(teacherId: String, dudiId: String, teacherName: String, dudiName: String) {
        val members = listOf(
            mapOf(
                "id" to userId,
                "name" to userName,
                "role" to "siswa",
                "email" to userEmail
            ),
            mapOf(
                "id" to teacherId,
                "name" to teacherName,
                "role" to "guru",
                "email" to ""
            ),
            mapOf(
                "id" to dudiId,
                "name" to dudiName,
                "role" to "dudi",
                "email" to ""
            )
        )

        val chatGroupData = mapOf(
            "id" to chatGroupId,
            "members" to members,
            "createdAt" to Timestamp.now(),
            "createdBy" to userId,
            "lastMessage" to "",
            "lastMessageAt" to Timestamp.now(),
            "teacherId" to teacherId,
            "dudiId" to dudiId,
            // Menambahkan memberIds untuk query yang lebih mudah
            "memberIds" to listOf(userId, teacherId, dudiId)
        )

        Log.d(TAG, "Creating new chat group with memberIds: ${chatGroupData["memberIds"]}")

        db.collection("chatGroups").document(chatGroupId)
            .set(chatGroupData)
            .addOnSuccessListener {
                Log.d(TAG, "Chat group created successfully")
                loadMessages()
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error creating chat group", e)
                showError("Failed to create chat group: ${e.message}")
            }
    }

    private fun loadMessages() {
        showLoading(false)
        btnSend.isEnabled = true

        Log.d(TAG, "=== loadMessages START ===")

        db.collection("chatGroups").document(chatGroupId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshots, e ->
                if (e != null) {
                    Log.w(TAG, "Listen failed.", e)
                    return@addSnapshotListener
                }

                messagesList.clear()
                snapshots?.forEach { document ->
                    val message = ChatMessage(
                        id = document.id,
                        senderId = document.getString("senderId") ?: "",
                        senderName = document.getString("senderName") ?: "",
                        senderRole = document.getString("senderRole") ?: "",
                        message = document.getString("message") ?: "",
                        timestamp = document.getTimestamp("timestamp") ?: Timestamp.now()
                    )
                    messagesList.add(message)
                }

                messagesAdapter.notifyDataSetChanged()

                if (messagesList.isNotEmpty()) {
                    rvMessages.scrollToPosition(messagesList.size - 1)
                }

                Log.d(TAG, "Loaded ${messagesList.size} messages")
            }
    }

    private fun sendMessage() {
        val messageText = etMessage.text.toString().trim()
        if (!ChatUtils.isValidMessage(messageText)) {
            if (messageText.isEmpty()) {
                return
            } else {
                Toast.makeText(this, "Pesan terlalu panjang (maksimal 1000 karakter)", Toast.LENGTH_SHORT).show()
                return
            }
        }

        val cleanedMessage = ChatUtils.cleanMessage(messageText)

        val message = mapOf(
            "senderId" to userId,
            "senderName" to userName,
            "senderRole" to userRole,
            "message" to cleanedMessage,
            "timestamp" to Timestamp.now(),
            "messageType" to "text"
        )

        btnSend.isEnabled = false

        Log.d(TAG, "Sending message: '$cleanedMessage' from user: $userId")

        db.collection("chatGroups").document(chatGroupId)
            .collection("messages")
            .add(message)
            .addOnSuccessListener {
                Log.d(TAG, "Message sent successfully")
                etMessage.setText("")

                updateLastMessage(cleanedMessage)

                // Send notification to other members
                notificationManager?.sendChatNotification(
                    chatGroupId, userId, userName, userRole, cleanedMessage
                )

                btnSend.isEnabled = true
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error sending message", e)
                Toast.makeText(this, "Gagal mengirim pesan: ${e.message}", Toast.LENGTH_SHORT).show()
                btnSend.isEnabled = true
            }
    }

    private fun updateLastMessage(messageText: String) {
        val updates = mapOf(
            "lastMessage" to messageText,
            "lastMessageAt" to Timestamp.now()
        )

        db.collection("chatGroups").document(chatGroupId)
            .update(updates)
            .addOnSuccessListener {
                Log.d(TAG, "Last message updated")
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error updating last message", e)
            }
    }

    private fun setAppForegroundState(isInForeground: Boolean) {
        val sharedPref = getSharedPreferences("AppState", Context.MODE_PRIVATE)
        sharedPref.edit().putBoolean("isAppInForeground", isInForeground).apply()
        Log.d(TAG, "Set app foreground state: $isInForeground")
    }

    private fun setChatOpenState(openChatId: String, isOpen: Boolean) {
        val sharedPref = getSharedPreferences("AppState", Context.MODE_PRIVATE)
        if (isOpen && openChatId.isNotEmpty()) {
            sharedPref.edit().putString("currentChatId", openChatId).apply()
            Log.d(TAG, "Set current chat ID: '$openChatId'")
        } else {
            sharedPref.edit().remove("currentChatId").apply()
            Log.d(TAG, "Cleared current chat ID")
        }
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
        rvMessages.visibility = if (show) View.GONE else View.VISIBLE
    }

    private fun showError(message: String) {
        showLoading(false)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        Log.e(TAG, message)
    }
}