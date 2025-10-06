package com.nouzen.siaprak.dudi.chat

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
import java.text.SimpleDateFormat
import java.util.*

class DudiGroupChatActivity : AppCompatActivity() {

    private lateinit var rvMessages: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var tvChatTitle: TextView
    private lateinit var tvChatMembers: TextView
    private lateinit var progressBar: ProgressBar

    private val db = FirebaseFirestore.getInstance()
    private val TAG = "DudiGroupChatActivity"

    private lateinit var messagesAdapter: DudiMessagesAdapter
    private val messagesList = mutableListOf<ChatMessage>()

    // User data
    private var userId = ""
    private var userEmail = ""
    private var userName = ""
    private var userRole = "dudi"
    private var chatGroupId = ""

    // Flag untuk track apakah pertama kali load
    private var isFirstLoad = true
    private var lastSeenTimestamp: Timestamp? = null

    // Notification managers
    private lateinit var notificationManager: ChatNotificationManager
    private lateinit var localNotificationManager: LocalNotificationManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_chat)

        Log.d(TAG, "=== DudiGroupChatActivity onCreate START ===")

        initViews()
        getUserDataAndInitialize()
    }

    private fun getUserDataAndInitialize() {
        getUserData()
        if (userId.isNotEmpty()) {
            initNotificationManagers()
            setupRecyclerView()
            setupListeners()
            handleNotificationIntent()
            createOrJoinChatGroup()
            Log.d(TAG, "=== DudiGroupChatActivity initialization completed ===")
        }
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "=== onResume START ===")

        setAppForegroundState(true)
        setChatOpenState(chatGroupId, true)

        if (chatGroupId.isNotEmpty()) {
            notificationManager.updateCurrentChatContext(chatGroupId, this)
            Log.d(TAG, "Updated chat context: $chatGroupId")
        }

        // Mark messages as read when activity is visible
        if (chatGroupId.isNotEmpty()) {
            DudiChatUtils.markMessagesAsRead(chatGroupId, userId)
            notificationManager.onAppVisible(chatGroupId, userId)
            // Cancel notifications for this chat
            localNotificationManager.cancelChatGroupNotifications(chatGroupId)
            Log.d(TAG, "Marked messages as read and canceled notifications")
        }

        Log.d(TAG, "=== onResume END ===")
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "=== onPause START ===")

        setAppForegroundState(false)
        setChatOpenState("", false)

        notificationManager.clearCurrentChatContext(this)

        // Update last seen when leaving the chat
        if (chatGroupId.isNotEmpty()) {
            DudiChatUtils.updateLastSeen(chatGroupId, userId)
            notificationManager.onAppBackground(chatGroupId, userId)
            updateLastSeenInPrefs()
            Log.d(TAG, "Updated last seen and set app to background")
        }

        Log.d(TAG, "=== onPause END ===")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "=== onDestroy START ===")

        notificationManager.clearCurrentChatContext(this)
        notificationManager.cleanup()

        Log.d(TAG, "=== onDestroy END ===")
    }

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

        btnSend.isEnabled = false
    }

    private fun initNotificationManagers() {
        Log.d(TAG, "=== initNotificationManagers START ===")

        try {
            notificationManager = ChatNotificationManager.getInstance()
            localNotificationManager = LocalNotificationManager(this)

            if (userId.isNotEmpty()) {
                notificationManager.initializeForUser(this, userId)
                // ✅ PERBAIKAN: Mulai global message listening untuk DUDI
                notificationManager.startGlobalMessageListening(userId, this)
                Log.d(TAG, "Notification managers and global listening initialized for user: $userId")
            } else {
                Log.w(TAG, "Cannot initialize notification managers: userId is empty")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing notification managers", e)
        }

        Log.d(TAG, "=== initNotificationManagers END ===")
    }

    private fun getUserData() {
        val sharedPref = getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        userId = sharedPref.getString("userId", "") ?: ""
        userEmail = sharedPref.getString("userEmail", "") ?: ""
        userName = sharedPref.getString("userName", "") ?: ""

        if (userId.isEmpty()) {
            Toast.makeText(this, "User data not found. Please login again.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        Log.d(TAG, "DUDI data loaded: $userId, $userEmail, $userName")
    }

    private fun getLastSeenFromPrefs(): Timestamp? {
        val sharedPref = getSharedPreferences("ChatPrefs", Context.MODE_PRIVATE)
        val lastSeenLong = sharedPref.getLong("lastSeen_$chatGroupId", 0L)
        return if (lastSeenLong > 0) {
            Timestamp(lastSeenLong / 1000, ((lastSeenLong % 1000) * 1000000).toInt())
        } else null
    }

    private fun updateLastSeenInPrefs() {
        val sharedPref = getSharedPreferences("ChatPrefs", Context.MODE_PRIVATE)
        val currentTime = System.currentTimeMillis()
        sharedPref.edit().putLong("lastSeen_$chatGroupId", currentTime).apply()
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

            isFirstLoad = false
            notificationManager.updateCurrentChatContext(chatGroupId, this)
        }
    }

    private fun setupRecyclerView() {
        messagesAdapter = DudiMessagesAdapter(messagesList, userId)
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

        db.collection("dudi").document(userId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    userName = document.getString("name") ?: userName
                    getAssignedTeacherForDudi()
                } else {
                    showError("DUDI data not found")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting DUDI data", e)
                showError("Failed to load DUDI data: ${e.message}")
            }
    }

    private fun getAssignedTeacherForDudi() {
        db.collection("students")
            .whereEqualTo("dudiId", userId)
            .limit(1)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val studentDoc = documents.documents[0]
                    val teacherId = studentDoc.getString("teacherId") ?: ""
                    val teacherName = studentDoc.getString("teacherName") ?: "Guru Pembimbing"

                    if (teacherId.isEmpty()) {
                        showError("No teacher assigned to students under this DUDI")
                        return@addOnSuccessListener
                    }

                    if (chatGroupId.isEmpty()) {
                        chatGroupId = "chat_${teacherId}_${userId}"
                    }

                    Log.d(TAG, "Generated chat group ID: $chatGroupId")

                    lastSeenTimestamp = getLastSeenFromPrefs()
                    Log.d(TAG, "Last seen timestamp: $lastSeenTimestamp")

                    notificationManager.updateCurrentChatContext(chatGroupId, this)

                    getStudentsForDisplay(teacherId, teacherName)
                } else {
                    showError("No students assigned to this DUDI")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting students for DUDI", e)
                showError("Failed to load students data: ${e.message}")
            }
    }

    private fun getStudentsForDisplay(teacherId: String, teacherName: String) {
        db.collection("students")
            .whereEqualTo("teacherId", teacherId)
            .whereEqualTo("dudiId", userId)
            .get()
            .addOnSuccessListener { documents ->
                val studentNames = documents.documents.mapNotNull {
                    it.getString("name")
                }.joinToString(", ")

                tvChatTitle.text = "Group PKL Chat"
                tvChatMembers.text = "$studentNames, $teacherName, $userName"

                checkAndCreateChatGroup(teacherId, teacherName)
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting students for display", e)
                tvChatTitle.text = "Group PKL Chat"
                tvChatMembers.text = "$teacherName, $userName"
                checkAndCreateChatGroup(teacherId, teacherName)
            }
    }

    private fun checkAndCreateChatGroup(teacherId: String, teacherName: String) {
        db.collection("chatGroups").document(chatGroupId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    Log.d(TAG, "Chat group already exists")
                    addDudiToExistingGroup()
                    loadMessages()
                } else {
                    Log.d(TAG, "Creating new chat group")
                    createNewChatGroup(teacherId, teacherName)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error checking chat group", e)
                showError("Failed to check chat group: ${e.message}")
            }
    }

    private fun addDudiToExistingGroup() {
        db.collection("chatGroups").document(chatGroupId)
            .get()
            .addOnSuccessListener { document ->
                val members = document.get("members") as? List<Map<String, Any>> ?: emptyList()
                val isDudiMember = members.any { (it["id"] as String) == userId }

                if (!isDudiMember) {
                    val newDudiMember = mapOf(
                        "id" to userId,
                        "name" to userName,
                        "role" to "dudi",
                        "email" to userEmail
                    )

                    val updatedMembers = members.toMutableList()
                    val dudiIndex = updatedMembers.indexOfFirst { (it["role"] as String) == "dudi" }
                    if (dudiIndex != -1) {
                        updatedMembers[dudiIndex] = newDudiMember
                    } else {
                        updatedMembers.add(newDudiMember)
                    }

                    val memberIds = updatedMembers.map { it["id"] as String }

                    val updates = mapOf(
                        "members" to updatedMembers,
                        "memberIds" to memberIds
                    )

                    db.collection("chatGroups").document(chatGroupId)
                        .update(updates)
                        .addOnSuccessListener {
                            Log.d(TAG, "DUDI added/updated in existing chat group with memberIds")
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Error adding DUDI to group", e)
                        }
                } else {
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
                    Log.d(TAG, "DUDI is already a member of this group")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error checking group members", e)
            }
    }

    private fun createNewChatGroup(teacherId: String, teacherName: String) {
        val members = listOf(
            mapOf(
                "id" to teacherId,
                "name" to teacherName,
                "role" to "guru",
                "email" to ""
            ),
            mapOf(
                "id" to userId,
                "name" to userName,
                "role" to "dudi",
                "email" to userEmail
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
            "dudiId" to userId,
            "memberIds" to listOf(teacherId, userId)
        )

        db.collection("chatGroups").document(chatGroupId)
            .set(chatGroupData)
            .addOnSuccessListener {
                Log.d(TAG, "Chat group created successfully by DUDI")
                updateLastSeenInPrefs()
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

                // ✅ PERBAIKAN: Subscribe to notifications setelah pesan dimuat
                if (!isFirstLoad) {
                    notificationManager.subscribeToChatGroup(chatGroupId)
                } else {
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        notificationManager.subscribeToChatGroup(chatGroupId)
                        updateLastSeenInPrefs()
                        isFirstLoad = false
                    }, 1000)
                }
            }
    }

    private fun sendMessage() {
        val messageText = etMessage.text.toString().trim()
        if (!DudiChatUtils.isValidMessage(messageText)) {
            if (messageText.isEmpty()) {
                return
            } else {
                Toast.makeText(this, "Pesan terlalu panjang (maksimal 1000 karakter)", Toast.LENGTH_SHORT).show()
                return
            }
        }

        val cleanedMessage = DudiChatUtils.cleanMessage(messageText)

        val message = mapOf(
            "senderId" to userId,
            "senderName" to userName,
            "senderRole" to userRole,
            "message" to cleanedMessage,
            "timestamp" to Timestamp.now(),
            "messageType" to "text"
        )

        btnSend.isEnabled = false

        db.collection("chatGroups").document(chatGroupId)
            .collection("messages")
            .add(message)
            .addOnSuccessListener {
                Log.d(TAG, "Message sent successfully by DUDI")
                etMessage.setText("")

                updateLastMessage(cleanedMessage)

                notificationManager.sendChatNotification(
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
                Log.d(TAG, "Last message updated by DUDI")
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