package com.nouzen.siaprak.guru.fragment.chat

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

class GuruGroupChatActivity : AppCompatActivity() {

    private lateinit var rvMessages: RecyclerView
    private lateinit var etMessage: EditText
    private lateinit var btnSend: ImageButton
    private lateinit var tvChatTitle: TextView
    private lateinit var tvChatMembers: TextView
    private lateinit var progressBar: ProgressBar

    private val db = FirebaseFirestore.getInstance()
    private val TAG = "GuruGroupChatActivity"

    private lateinit var messagesAdapter: GuruMessagesAdapter
    private val messagesList = mutableListOf<ChatMessage>()

    // User data
    private var userId = ""
    private var userEmail = ""
    private var userName = ""
    private var userRole = "guru"
    private var chatGroupId = ""

    // Flag untuk track apakah pertama kali load
    private var isFirstLoad = true
    private var lastSeenTimestamp: Timestamp? = null
    private var hasSubscribedToNotifications = false // PERBAIKAN: Flag untuk prevent multiple subscribe

    // Notification managers
    private lateinit var notificationManager: ChatNotificationManager
    private lateinit var localNotificationManager: LocalNotificationManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_chat)

        Log.d(TAG, "=== GuruGroupChatActivity onCreate START ===")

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
            Log.d(TAG, "=== GuruGroupChatActivity initialization completed ===")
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
            GuruChatUtils.markMessagesAsRead(chatGroupId, userId)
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
            GuruChatUtils.updateLastSeen(chatGroupId, userId)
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
                // ✅ PERBAIKAN: Mulai global message listening untuk GURU
                notificationManager.startGlobalMessageListening(userId, this)
                Log.d(TAG, "✅ Notification managers dan global listening berhasil diinisialisasi untuk user: $userId")
            } else {
                Log.w(TAG, "Tidak dapat menginisialisasi notification managers: userId kosong")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saat menginisialisasi notification managers", e)
        }

        Log.d(TAG, "=== initNotificationManagers END ===")
    }

    private fun getUserData() {
        val sharedPref = getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        userId = sharedPref.getString("userId", "") ?: ""
        userEmail = sharedPref.getString("userEmail", "") ?: ""
        userName = sharedPref.getString("userName", "") ?: ""

        if (userId.isEmpty()) {
            Toast.makeText(this, "Data user tidak ditemukan. Silakan login kembali.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        Log.d(TAG, "Data teacher berhasil dimuat: $userId, $userEmail, $userName")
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
            Log.d(TAG, "Dibuka dari notifikasi untuk chat group: $chatGroupId")

            isFirstLoad = false
            notificationManager.updateCurrentChatContext(chatGroupId, this)
        }
    }

    private fun setupRecyclerView() {
        messagesAdapter = GuruMessagesAdapter(messagesList, userId)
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

        db.collection("teachers").document(userId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    userName = document.getString("name") ?: userName
                    getAssignedDudiForTeacher()
                } else {
                    showError("Data teacher tidak ditemukan")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error saat mendapatkan data teacher", e)
                showError("Gagal memuat data teacher: ${e.message}")
            }
    }

    private fun getAssignedDudiForTeacher() {
        db.collection("students")
            .whereEqualTo("teacherId", userId)
            .limit(1)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val studentDoc = documents.documents[0]
                    val dudiId = studentDoc.getString("dudiId") ?: ""
                    val dudiName = studentDoc.getString("dudiName") ?: "DUDI"

                    if (dudiId.isEmpty()) {
                        showError("Tidak ada DUDI yang ditugaskan untuk siswa di bawah guru ini")
                        return@addOnSuccessListener
                    }

                    if (chatGroupId.isEmpty()) {
                        chatGroupId = "chat_${userId}_${dudiId}"
                    }

                    Log.d(TAG, "Chat group ID yang dihasilkan: $chatGroupId")

                    lastSeenTimestamp = getLastSeenFromPrefs()
                    Log.d(TAG, "Last seen timestamp: $lastSeenTimestamp")

                    notificationManager.updateCurrentChatContext(chatGroupId, this)

                    getStudentsForDisplay(dudiId, dudiName)
                } else {
                    showError("Tidak ada siswa yang ditugaskan untuk guru ini")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error saat mendapatkan siswa untuk teacher", e)
                showError("Gagal memuat data siswa: ${e.message}")
            }
    }

    private fun getStudentsForDisplay(dudiId: String, dudiName: String) {
        db.collection("students")
            .whereEqualTo("teacherId", userId)
            .whereEqualTo("dudiId", dudiId)
            .get()
            .addOnSuccessListener { documents ->
                val studentNames = documents.documents.mapNotNull {
                    it.getString("name")
                }.joinToString(", ")

                tvChatTitle.text = "Group PKL Chat"
                tvChatMembers.text = "$studentNames, $userName, $dudiName"

                checkAndCreateChatGroup(dudiId, dudiName)
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error saat mendapatkan siswa untuk display", e)
                tvChatTitle.text = "Group PKL Chat"
                tvChatMembers.text = "$userName, $dudiName"
                checkAndCreateChatGroup(dudiId, dudiName)
            }
    }

    private fun checkAndCreateChatGroup(dudiId: String, dudiName: String) {
        db.collection("chatGroups").document(chatGroupId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    Log.d(TAG, "Chat group sudah ada")
                    addTeacherToExistingGroup()
                    loadMessages()
                } else {
                    Log.d(TAG, "Membuat chat group baru")
                    createNewChatGroup(dudiId, dudiName)
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error saat mengecek chat group", e)
                showError("Gagal mengecek chat group: ${e.message}")
            }
    }

    private fun addTeacherToExistingGroup() {
        db.collection("chatGroups").document(chatGroupId)
            .get()
            .addOnSuccessListener { document ->
                val members = document.get("members") as? List<Map<String, Any>> ?: emptyList()
                val isTeacherMember = members.any { (it["id"] as String) == userId }

                if (!isTeacherMember) {
                    val newTeacherMember = mapOf(
                        "id" to userId,
                        "name" to userName,
                        "role" to "guru",
                        "email" to userEmail
                    )

                    val updatedMembers = members.toMutableList()
                    val teacherIndex = updatedMembers.indexOfFirst { (it["role"] as String) == "guru" }
                    if (teacherIndex != -1) {
                        updatedMembers[teacherIndex] = newTeacherMember
                    } else {
                        updatedMembers.add(newTeacherMember)
                    }

                    val memberIds = updatedMembers.map { it["id"] as String }

                    val updates = mapOf(
                        "members" to updatedMembers,
                        "memberIds" to memberIds
                    )

                    db.collection("chatGroups").document(chatGroupId)
                        .update(updates)
                        .addOnSuccessListener {
                            Log.d(TAG, "Teacher berhasil ditambahkan/diupdate dalam chat group dengan memberIds")
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Error saat menambahkan teacher ke group", e)
                        }
                } else {
                    val memberIds = document.get("memberIds") as? List<String>
                    if (memberIds == null) {
                        Log.d(TAG, "Menambahkan memberIds ke chat group yang sudah ada")
                        val extractedMemberIds = members.map { it["id"] as String }
                        db.collection("chatGroups").document(chatGroupId)
                            .update("memberIds", extractedMemberIds)
                            .addOnSuccessListener {
                                Log.d(TAG, "MemberIds berhasil ditambahkan ke chat group yang sudah ada")
                            }
                            .addOnFailureListener { e ->
                                Log.e(TAG, "Error saat menambahkan memberIds", e)
                            }
                    }
                    Log.d(TAG, "Teacher sudah menjadi member dari group ini")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error saat mengecek group members", e)
            }
    }

    private fun createNewChatGroup(dudiId: String, dudiName: String) {
        val members = listOf(
            mapOf(
                "id" to userId,
                "name" to userName,
                "role" to "guru",
                "email" to userEmail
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
            "teacherId" to userId,
            "dudiId" to dudiId,
            "memberIds" to listOf(userId, dudiId)
        )

        db.collection("chatGroups").document(chatGroupId)
            .set(chatGroupData)
            .addOnSuccessListener {
                Log.d(TAG, "Chat group berhasil dibuat oleh teacher")
                updateLastSeenInPrefs()
                loadMessages()
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error saat membuat chat group", e)
                showError("Gagal membuat chat group: ${e.message}")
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
                    Log.w(TAG, "Listen gagal.", e)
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

                Log.d(TAG, "Berhasil memuat ${messagesList.size} pesan")

                // ✅ PERBAIKAN: Subscribe to notifications hanya sekali
                if (!hasSubscribedToNotifications && chatGroupId.isNotEmpty()) {
                    if (!isFirstLoad) {
                        notificationManager.subscribeToChatGroup(chatGroupId)
                        hasSubscribedToNotifications = true
                        Log.d(TAG, "Subscribed to notifications for: $chatGroupId")
                    } else {
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            if (!hasSubscribedToNotifications) {
                                notificationManager.subscribeToChatGroup(chatGroupId)
                                hasSubscribedToNotifications = true
                                updateLastSeenInPrefs()
                                isFirstLoad = false
                                Log.d(TAG, "Delayed subscription to notifications for: $chatGroupId")
                            }
                        }, 1000)
                    }
                }
            }
    }

    private fun sendMessage() {
        val messageText = etMessage.text.toString().trim()
        if (!GuruChatUtils.isValidMessage(messageText)) {
            if (messageText.isEmpty()) {
                return
            } else {
                Toast.makeText(this, "Pesan terlalu panjang (maksimal 1000 karakter)", Toast.LENGTH_SHORT).show()
                return
            }
        }

        val cleanedMessage = GuruChatUtils.cleanMessage(messageText)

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
                Log.d(TAG, "Pesan berhasil dikirim oleh teacher")
                etMessage.setText("")

                updateLastMessage(cleanedMessage)

                notificationManager.sendChatNotification(
                    chatGroupId, userId, userName, userRole, cleanedMessage
                )

                btnSend.isEnabled = true
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error saat mengirim pesan", e)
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
                Log.d(TAG, "Last message berhasil diupdate oleh teacher")
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error saat mengupdate last message", e)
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