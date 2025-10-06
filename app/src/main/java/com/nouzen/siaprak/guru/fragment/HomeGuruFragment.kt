package com.nouzen.siaprak.guru.fragment

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.nouzen.siaprak.R
import com.nouzen.siaprak.databinding.FragmentHomeGuruBinding
import com.nouzen.siaprak.databinding.LayoutEmptyStateBinding
import com.nouzen.siaprak.guru.fragment.home.PengumumanGuru
import com.nouzen.siaprak.guru.fragment.home.PengumumanGuruAdapter
import com.nouzen.siaprak.guru.fragment.home.RecentActivity
import com.nouzen.siaprak.guru.fragment.home.RecentActivityAdapter
import com.nouzen.siaprak.landing.LoginActivity
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.ArrayList
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.nouzen.siaprak.guru.fragment.chat.GuruGroupChatActivity


class HomeGuruFragment : Fragment() {

    private var _binding: FragmentHomeGuruBinding? = null
    private val binding get() = _binding!!

    private lateinit var recentActivityAdapter: RecentActivityAdapter
    private val recentActivities = mutableListOf<RecentActivity>()
    private lateinit var db: FirebaseFirestore
    private var userId: String = ""

    // Listener registrations for real-time updates
    private var reportsListener: ListenerRegistration? = null
    private var announcementsListener: ListenerRegistration? = null

    // Map to store student information for quick lookup
    private val studentNamesMap = mutableMapOf<String, String>()
    private val studentIds = mutableListOf<String>()

    // Set to keep track of reports that have already notified the user
    private val notifiedReportIds = mutableSetOf<String>()

    private lateinit var rvPengumuman: RecyclerView
    private lateinit var tvNoPengumuman: TextView

    private lateinit var pengumumanAdapter: PengumumanGuruAdapter
    private val pengumumanList = mutableListOf<PengumumanGuru>()

    private lateinit var fabChatGroup: FloatingActionButton

    // Maksimum aktivitas yang ditampilkan
    private val MAX_ACTIVITIES = 10

    companion object {
        private const val TAG = "HomeGuruFragment"
        private const val PREFS_NOTIFIED_REPORTS = "NotifiedReports"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeGuruBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize Firestore
        db = FirebaseFirestore.getInstance()

        // Initialize the announcement views
        rvPengumuman = binding.rvPengumuman
        tvNoPengumuman = binding.tvNoPengumuman

        fabChatGroup = binding.fabChatGroup


        // Get user data from SharedPreferences
        loadUserData()

        // Load previously notified report IDs
        loadNotifiedReportIds()

        // Setup RecyclerViews
        setupRecyclerView()
        setupPengumumanRecyclerView()
        setupFabClickListener()

        // Setup Logout Button
        setupLogoutButton()

        // Load real data from Firestore
        loadTeacherData()
        loadStudentCount()
        loadStudentInformation() // Load student data first
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Clean up listeners to prevent memory leaks
        reportsListener?.remove()
        announcementsListener?.remove()
        _binding = null
    }

    private fun setupPengumumanRecyclerView() {
        pengumumanAdapter = PengumumanGuruAdapter(pengumumanList)
        binding.rvPengumuman.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = pengumumanAdapter
            setHasFixedSize(true)
        }
    }

    private fun loadUserData() {
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        userId = sharedPref.getString("userId", "") ?: ""
        val userName = sharedPref.getString("userName", "") ?: ""

        if (userId.isEmpty()) {
            Log.e(TAG, "User ID is empty! This will cause Firestore queries to fail.")
            showToast("Error: User ID tidak ditemukan")
        }

        binding.tvGuruName.text = userName
    }

    // Load the set of report IDs that have already been notified
    private fun loadNotifiedReportIds() {
        val sharedPref = requireActivity().getSharedPreferences(PREFS_NOTIFIED_REPORTS, Context.MODE_PRIVATE)
        val notifiedIdsSet = sharedPref.getStringSet("${userId}_notified_reports", setOf()) ?: setOf()
        notifiedReportIds.clear()
        notifiedReportIds.addAll(notifiedIdsSet)
        Log.d(TAG, "Loaded ${notifiedReportIds.size} previously notified report IDs")
    }

    // Save the set of report IDs that have been notified
    private fun saveNotifiedReportIds() {
        val sharedPref = requireActivity().getSharedPreferences(PREFS_NOTIFIED_REPORTS, Context.MODE_PRIVATE)
        with(sharedPref.edit()) {
            putStringSet("${userId}_notified_reports", notifiedReportIds)
            apply()
        }
        Log.d(TAG, "Saved ${notifiedReportIds.size} notified report IDs")
    }

    private fun setupLogoutButton() {
        binding.btnLogout.setOnClickListener {
            logout()
        }
    }

    private fun logout() {
        // Clear session data from SharedPreferences
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        with(sharedPref.edit()) {
            clear()
            apply()
        }

        // Navigate to login screen
        val intent = Intent(requireActivity(), LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        requireActivity().finish()
    }

    private fun setupRecyclerView() {
        recentActivityAdapter = RecentActivityAdapter(recentActivities) { activity ->
            // Handle click on activity item to show details
            showActivityDetails(activity)
        }

        binding.rvRecentActivities.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = recentActivityAdapter
            setHasFixedSize(true)
        }
    }

    private fun showToast(message: String) {
        try {
            if (context != null) {
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing toast: $message", e)
        }
    }

    private fun loadTeacherData() {
        if (userId.isEmpty()) {
            Log.e(TAG, "Cannot load teacher data: userId is empty")
            return
        }

        db.collection("teachers").document(userId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    val teacherName = document.getString("name") ?: "Guru"
                    binding.tvGuruName.text = teacherName
                } else {
                    Log.w(TAG, "Teacher document does not exist for ID: $userId")
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting teacher data", e)
            }
    }

    private fun loadStudentCount() {
        if (userId.isEmpty()) {
            Log.e(TAG, "Cannot load student count: userId is empty")
            return
        }

        db.collection("students")
            .whereEqualTo("teacherId", userId)
            .get()
            .addOnSuccessListener { documents ->
                binding.tvStudentCount.text = documents.size().toString()
                Log.d(TAG, "Successfully loaded ${documents.size()} students")
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error getting student count", e)
                binding.tvStudentCount.text = "0"
            }
    }

    // New method to preload student information first
    private fun loadStudentInformation() {
        if (userId.isEmpty()) {
            Log.e(TAG, "Cannot load students: userId is empty")
            showEmptyState("Error: User ID tidak ditemukan")
            return
        }

        // Show loading state
        showLoadingActivities()

        // Get all the teacher's students
        db.collection("students")
            .whereEqualTo("teacherId", userId)
            .get()
            .addOnSuccessListener { studentDocuments ->
                if (studentDocuments.isEmpty) {
                    Log.d(TAG, "No students found for teacher: $userId")
                    showEmptyState("Tidak ada siswa bimbingan")
                    return@addOnSuccessListener
                }

                // Clear and populate student information
                studentIds.clear()
                studentNamesMap.clear()

                for (doc in studentDocuments) {
                    val id = doc.id
                    val name = doc.getString("name") ?: "Siswa"
                    studentIds.add(id)
                    studentNamesMap[id] = name
                }

                Log.d(TAG, "Found ${studentIds.size} students for teacher: $userId")

                // Now that we have student information, set up real-time listeners
                setupRealtimeListeners()

                // Load announcements separately
                loadPengumuman()
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error loading students", e)
                showEmptyState("Gagal memuat data siswa")
            }
    }

    private fun setupRealtimeListeners() {
        if (studentIds.isEmpty()) {
            showEmptyState("Tidak ada siswa bimbingan")
            return
        }

        // Set up real-time listeners for reports only
        setupReportsListener()
    }

    private fun setupReportsListener() {
        reportsListener?.remove()
        reportsListener = db.collection("laporan")
            .whereIn("studentId", studentIds)
            .orderBy("uploadDate", Query.Direction.DESCENDING)
            .limit(MAX_ACTIVITIES.toLong())
            .addSnapshotListener { snapshot, e ->
                if (e != null) {
                    Log.e(TAG, "Listen failed for laporan.", e)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    processNewReports(snapshot)
                }
            }
    }

    private fun processNewReports(snapshot: QuerySnapshot) {
        try {
            val reportActivities = processReportSnapshot(snapshot, studentNamesMap)
            Log.d(TAG, "Received ${reportActivities.size} reports from real-time update")

            // Update activities with new data
            updateActivitiesWithNew(reportActivities)
        } catch (e: Exception) {
            Log.e(TAG, "Error processing report updates", e)
        }
    }

    private fun updateActivitiesWithNew(newActivities: List<RecentActivity>) {
        if (newActivities.isEmpty()) return

        val combinedList = ArrayList<RecentActivity>()

        // Add existing activities
        synchronized(recentActivities) {
            combinedList.addAll(recentActivities)

            // Add new activities (avoid duplicates by ID)
            val existingIds = recentActivities.map { it.id }.toSet()
            for (activity in newActivities) {
                if (!existingIds.contains(activity.id)) {
                    combinedList.add(activity)
                }
            }
        }

        // Sort and limit to display
        displaySortedActivities(combinedList)
    }

    private fun showActivityDetails(activity: RecentActivity) {
        // Implement dialog or navigate to a detail screen based on activity type
        val message = when (activity.type) {
            "report" -> "Laporan dari ${activity.studentName}: ${activity.title ?: ""}"
            else -> "Aktivitas: ${activity.description}"
        }

        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    private fun processReportSnapshot(
        documents: QuerySnapshot,
        studentNamesMap: Map<String, String>
    ): List<RecentActivity> {
        val activities = mutableListOf<RecentActivity>()
        val newReports = mutableListOf<Triple<String, String, String>>() // studentId, name, title

        for (doc in documents) {
            try {
                val docId = doc.id
                val studentId = doc.getString("studentId") ?: continue
                val studentName = studentNamesMap[studentId] ?: "Siswa"
                // ambil tanggal dari field uploadDate
                val timestamp = doc.getTimestamp("uploadDate")?.toDate() ?: Date()
                val title = doc.getString("title") ?: "Laporan"

                // Only consider as new report if we haven't seen this ID before
                // This is the key fix - we check against our persistent tracking set
                if (!notifiedReportIds.contains(docId)) {
                    newReports.add(Triple(studentId, studentName, title))
                    // Add to the set of notified reports
                    notifiedReportIds.add(docId)
                }

                activities.add(
                    RecentActivity(
                        id = docId,
                        studentId = studentId,
                        studentName = studentName,
                        description = "Telah mengumpulkan laporan akhir: $title",
                        timestamp = timestamp,
                        status = "",
                        type = "report",
                        title = title
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing laporan: ${doc.id}", e)
            }
        }

        // Show toast for new reports
        for ((_, sname, ttl) in newReports) {
            showToast("Laporan baru diterima dari $sname")
        }

        // Save our updated set of notified reports
        if (newReports.isNotEmpty()) {
            saveNotifiedReportIds()
        }

        return activities
    }

    private fun displaySortedActivities(activities: List<RecentActivity>) {
        try {
            // Sort by timestamp (newest first) and take only the number we want to display
            val sortedActivities = activities.sortedByDescending { it.timestamp }.take(MAX_ACTIVITIES)

            // Update UI with the results
            if (sortedActivities.isEmpty()) {
                showEmptyState("Tidak ada aktivitas terbaru")
                Log.d(TAG, "No activities to display")
            } else {
                if (isAdded && !isDetached) {
                    requireActivity().runOnUiThread {
                        try {
                            recentActivities.clear()
                            recentActivities.addAll(sortedActivities)

                            // Set visibility
                            binding.emptyStateActivities.visibility = View.GONE
                            binding.rvRecentActivities.visibility = View.VISIBLE

                            // Notify adapter
                            recentActivityAdapter.notifyDataSetChanged()

                            Log.d(TAG, "Successfully displayed ${recentActivities.size} recent activities")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error updating UI with activities", e)
                            showEmptyState("Terjadi kesalahan saat menampilkan aktivitas")
                        }
                    }
                } else {
                    Log.e(TAG, "Fragment not attached to Activity. Cannot update UI.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error processing activities for display", e)
            showEmptyState("Terjadi kesalahan saat memproses aktivitas")
        }
    }

    private fun showLoadingActivities() {
        try {
            binding.emptyStateActivities.visibility = View.VISIBLE
            binding.rvRecentActivities.visibility = View.GONE

            // Create loading view if needed
            if (binding.emptyStateActivities.childCount == 0) {
                val emptyStateView = LayoutEmptyStateBinding.inflate(
                    LayoutInflater.from(requireContext()),
                    binding.emptyStateActivities,
                    false
                )
                emptyStateView.tvEmptyMessage.text = "Memuat aktivitas terbaru..."
                binding.emptyStateActivities.addView(emptyStateView.root)
            } else {
                // Update existing view
                val tvMessage = binding.emptyStateActivities.findViewById<TextView>(R.id.tvEmptyMessage)
                tvMessage?.text = "Memuat aktivitas terbaru..."
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing loading state", e)
        }
    }

    private fun showEmptyState(message: String) {
        try {
            if (isAdded && !isDetached) {
                requireActivity().runOnUiThread {
                    try {
                        binding.emptyStateActivities.visibility = View.VISIBLE
                        binding.rvRecentActivities.visibility = View.GONE

                        // Create or update empty state view
                        if (binding.emptyStateActivities.childCount == 0) {
                            val emptyStateView = LayoutEmptyStateBinding.inflate(
                                LayoutInflater.from(requireContext()),
                                binding.emptyStateActivities,
                                false
                            )
                            emptyStateView.tvEmptyMessage.text = message
                            binding.emptyStateActivities.addView(emptyStateView.root)
                        } else {
                            // Update existing view
                            val tvMessage = binding.emptyStateActivities.findViewById<TextView>(R.id.tvEmptyMessage)
                            tvMessage?.text = message
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error updating empty state view", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error showing empty state", e)
        }
    }

    private fun loadPengumuman() {
        // Show loading state
        binding.tvNoPengumuman.visibility = View.VISIBLE
        binding.tvNoPengumuman.text = "Memuat pengumuman..."
        binding.rvPengumuman.visibility = View.GONE

        // Clear current list
        pengumumanList.clear()

        // Clean up previous listener
        announcementsListener?.remove()

        // Use a real-time listener for announcements
        announcementsListener = db.collection("announcements")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { documents, e ->
                if (e != null) {
                    Log.e(TAG, "Listen failed for announcements.", e)
                    binding.tvNoPengumuman.visibility = View.VISIBLE
                    binding.tvNoPengumuman.text = "Gagal memuat pengumuman"
                    binding.rvPengumuman.visibility = View.GONE
                    return@addSnapshotListener
                }

                if (documents == null || documents.isEmpty) {
                    binding.tvNoPengumuman.visibility = View.VISIBLE
                    binding.tvNoPengumuman.text = "Tidak ada pengumuman saat ini"
                    binding.rvPengumuman.visibility = View.GONE
                    return@addSnapshotListener
                }

                // Process documents
                pengumumanList.clear()
                for (document in documents) {
                    try {
                        val id = document.id
                        val title = document.getString("title") ?: "Info"
                        val content = document.getString("content") ?: ""

                        // Get timestamp and convert to format for adapter
                        val timestamp = document.getTimestamp("createdAt")
                        val createdAt = if (timestamp != null) {
                            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
                                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                                .format(timestamp.toDate())
                        } else {
                            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
                                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                                .format(Date())
                        }

                        // Get author information
                        val createdBy = document.getString("createdBy") ?: ""
                        val createdByName = document.getString("createdByName") ?: "Admin"

                        // Add to list
                        pengumumanList.add(
                            PengumumanGuru(
                                id = id,
                                title = title,
                                content = content,
                                createdAt = createdAt,
                                createdBy = createdBy,
                                createdByName = createdByName
                            )
                        )
                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing announcement document: ${document.id}", e)
                    }
                }

                // Update UI based on results
                updatePengumumanUI()
            }
    }

    private fun updatePengumumanUI() {
        if (pengumumanList.isEmpty()) {
            binding.tvNoPengumuman.visibility = View.VISIBLE
            binding.tvNoPengumuman.text = "Tidak ada pengumuman saat ini"
            binding.rvPengumuman.visibility = View.GONE
        } else {
            binding.tvNoPengumuman.visibility = View.GONE
            binding.rvPengumuman.visibility = View.VISIBLE
            pengumumanAdapter.notifyDataSetChanged()
        }
    }

    private fun setupFabClickListener() {
        fabChatGroup.setOnClickListener {
            openGroupChat()
        }
    }

    private fun openGroupChat() {
        // Check if user data is available
        if (userId.isEmpty()) {
            Toast.makeText(context, "Data pengguna tidak ditemukan. Silahkan login kembali.", Toast.LENGTH_SHORT).show()
            return
        }

        // Save user name to SharedPreferences if not already saved
        saveUserNameToPreferences()

        // Navigate to GuruGroupChatActivity
        val intent = Intent(context, GuruGroupChatActivity::class.java)
        startActivity(intent)
    }

    private fun saveUserNameToPreferences() {
        val currentName = binding.tvGuruName.text.toString()
        if (currentName != "Loading..." && currentName != "Guru" && currentName != "Error Loading Data" && currentName.isNotEmpty()) {
            val sharedPref = activity?.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
            sharedPref?.edit()?.putString("userName", currentName)?.apply()
            Log.d(TAG, "Saved user name to preferences: $currentName")
        }
    }
}