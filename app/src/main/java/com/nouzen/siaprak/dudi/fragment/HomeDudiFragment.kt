package com.nouzen.siaprak.dudi.fragment

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.cardview.widget.CardView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.R
import com.nouzen.siaprak.dudi.fragment.Home.PengumumanDudi
import com.nouzen.siaprak.dudi.fragment.Home.PengumumanDudiAdapter
import com.nouzen.siaprak.dudi.fragment.Home.ReportListActivity
import com.nouzen.siaprak.dudi.fragment.Home.StudentListActivity
import com.nouzen.siaprak.landing.LoginActivity
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.nouzen.siaprak.dudi.chat.DudiGroupChatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton

class HomeDudiFragment : Fragment() {

    private lateinit var tvDudiName: TextView
    private lateinit var tvCompanyName: TextView
    private lateinit var tvStudentCount: TextView
    private lateinit var cardStudentList: CardView
    private lateinit var cardReport: CardView
    private lateinit var btnLogout: ImageButton
    private lateinit var rvPengumuman: RecyclerView
    private lateinit var tvNoPengumuman: TextView
    private lateinit var fabChatGroup: FloatingActionButton

    private lateinit var firestore: FirebaseFirestore
    private var dudiId: String = ""
    private var dudiName: String = ""

    // Listener registrations untuk cleanup
    private var announcementListener: ListenerRegistration? = null
    private var studentCountListener: ListenerRegistration? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home_dudi, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize Firebase
        firestore = FirebaseFirestore.getInstance()

        // Check user session from SharedPreferences
        if (!checkUserSession()) {
            return // Early return jika session tidak valid
        }

        // Initialize views
        initViews(view)

        // Set click listeners hanya jika views berhasil diinisialisasi
        if (::cardStudentList.isInitialized && ::cardReport.isInitialized && ::btnLogout.isInitialized) {
            setupClickListeners()
        } else {
            Log.e(TAG, "Some views are not properly initialized")
            return
        }

        // Load data menggunakan coroutines
        loadAllData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Cleanup listeners untuk mencegah memory leaks
        cleanupListeners()
    }

    private fun cleanupListeners() {
        announcementListener?.remove()
        studentCountListener?.remove()
        announcementListener = null
        studentCountListener = null
    }

    private fun checkUserSession(): Boolean {
        // Gunakan context yang aman
        val context = context ?: return false
        val sharedPref = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)
        val userRole = sharedPref.getString("userRole", "")

        if (!isLoggedIn || userRole != "DUDI") {
            Log.e(TAG, "User not logged in or not a DUDI user")
            redirectToLogin()
            return false
        }

        dudiId = sharedPref.getString("userId", "") ?: ""
        dudiName = sharedPref.getString("userName", "") ?: ""

        if (dudiId.isEmpty()) {
            Log.e(TAG, "No user ID found in session")
            redirectToLogin()
            return false
        }

        return true
    }

    private fun redirectToLogin() {
        // Cek apakah fragment masih terikat dengan activity
        val activity = activity ?: return

        val intent = Intent(activity, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        activity.finish()
    }

    private fun initViews(view: View) {
        try {
            tvDudiName = view.findViewById(R.id.tvDudiName) ?: throw Exception("tvDudiName not found")
            tvCompanyName = view.findViewById(R.id.tvCompanyName) ?: throw Exception("tvCompanyName not found")
            tvStudentCount = view.findViewById(R.id.tvStudentCount) ?: throw Exception("tvStudentCount not found")
            cardStudentList = view.findViewById(R.id.cardStudentList) ?: throw Exception("cardStudentList not found")
            cardReport = view.findViewById(R.id.cardReport) ?: throw Exception("cardReport not found")
            btnLogout = view.findViewById(R.id.btnLogout) ?: throw Exception("btnLogout not found")
            rvPengumuman = view.findViewById(R.id.rvPengumuman) ?: throw Exception("rvPengumuman not found")
            tvNoPengumuman = view.findViewById(R.id.tvNoPengumuman) ?: throw Exception("tvNoPengumuman not found")
            fabChatGroup = view.findViewById(R.id.fabChatGroup)

            Log.d(TAG, "All views initialized successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing views: ${e.message}")
        }
    }

    private fun setupClickListeners() {
        cardStudentList.setOnClickListener {
            // Cek context sebelum navigasi
            val context = context ?: return@setOnClickListener
            val intent = Intent(context, StudentListActivity::class.java)
            intent.putExtra("DUDI_ID", dudiId)
            startActivity(intent)
        }

        cardReport.setOnClickListener {
            val context = context ?: return@setOnClickListener
            val intent = Intent(context, ReportListActivity::class.java)
            startActivity(intent)
        }

        btnLogout.setOnClickListener {
            showLogoutConfirmationDialog()
        }

        fabChatGroup.setOnClickListener {
            openGroupChat()
        }
    }


    private fun showLogoutConfirmationDialog() {
        // Cek context sebelum menampilkan dialog
        val context = context ?: return

        AlertDialog.Builder(context)
            .setTitle("Logout")
            .setMessage("Apakah Anda yakin ingin keluar dari aplikasi?")
            .setPositiveButton("Ya") { _, _ ->
                performLogout()
            }
            .setNegativeButton("Tidak", null)
            .show()
    }

    private fun performLogout() {
        val context = context ?: return
        val activity = activity ?: return

        // Clear SharedPreferences
        val sharedPref = context.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val editor = sharedPref.edit()
        editor.clear()
        editor.apply()

        // Redirect to login screen
        val intent = Intent(activity, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        activity.finish()

        Log.d(TAG, "User logged out successfully")
    }

    private fun loadAllData() {
        // Gunakan lifecycleScope untuk menjalankan operasi asinkron
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                loadDudiData()
                loadStudentCountWithListener()
                loadPengumumanWithListener()
            } catch (e: Exception) {
                Log.e(TAG, "Error loading data: ${e.message}")
            }
        }
    }

    private suspend fun loadDudiData() {
        // Cek apakah fragment masih aktif
        if (!isAdded || context == null) return

        if (!::tvDudiName.isInitialized || !::tvCompanyName.isInitialized) {
            Log.e(TAG, "DUDI data views not initialized")
            return
        }

        // Set initial data from SharedPreferences
        if (dudiName.isNotEmpty()) {
            tvDudiName.text = "DUDI $dudiName"
        }

        try {
            val document = firestore.collection("dudi").document(dudiId).get().await()

            // Cek lagi apakah fragment masih aktif setelah operasi asinkron
            if (!isAdded || context == null) return

            if (document.exists()) {
                val dudiName = document.getString("name") ?: "Unknown"
                val companyName = document.getString("company") ?: "Unknown Company"

                tvDudiName.text = "Pak/Bu $dudiName"
                tvCompanyName.text = companyName

                Log.d(TAG, "DUDI data loaded successfully")
            } else {
                tvDudiName.text = "DUDI Not Found"
                tvCompanyName.text = "Company Not Found"
            }
        } catch (e: Exception) {
            // Cek apakah fragment masih aktif sebelum update UI
            if (!isAdded || context == null) return

            Log.w(TAG, "Error getting DUDI data", e)
            tvDudiName.text = "Error Loading Data"
            tvCompanyName.text = "Please try again later"
        }
    }

    private fun loadStudentCountWithListener() {
        if (!isAdded || context == null) return
        if (!::tvStudentCount.isInitialized) {
            Log.e(TAG, "Student count view not initialized")
            return
        }

        // Gunakan real-time listener dengan cleanup
        studentCountListener = firestore.collection("students")
            .whereEqualTo("dudiId", dudiId)
            .addSnapshotListener { documents, error ->
                // Cek apakah fragment masih aktif
                if (!isAdded || context == null) return@addSnapshotListener

                if (error != null) {
                    Log.w(TAG, "Error getting student count", error)
                    tvStudentCount.text = "0"
                    return@addSnapshotListener
                }

                if (documents != null) {
                    tvStudentCount.text = documents.size().toString()
                    Log.d(TAG, "Student count: ${documents.size()}")
                } else {
                    tvStudentCount.text = "0"
                }
            }
    }

    private fun loadPengumumanWithListener() {
        if (!isAdded || context == null) return
        if (!::rvPengumuman.isInitialized || !::tvNoPengumuman.isInitialized) {
            Log.e(TAG, "Announcement views are not properly initialized")
            return
        }

        tvNoPengumuman.visibility = View.VISIBLE
        tvNoPengumuman.text = "Memuat pengumuman..."
        rvPengumuman.visibility = View.GONE

        // Configure RecyclerView
        rvPengumuman.layoutManager = LinearLayoutManager(context)
        rvPengumuman.setHasFixedSize(true)

        // Gunakan real-time listener dengan cleanup
        announcementListener = firestore.collection("announcements")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { documents, error ->
                // Cek apakah fragment masih aktif
                if (!isAdded || context == null) return@addSnapshotListener

                if (error != null) {
                    Log.e(TAG, "Error loading announcements", error)
                    tvNoPengumuman.visibility = View.VISIBLE
                    tvNoPengumuman.text = "Gagal memuat pengumuman"
                    rvPengumuman.visibility = View.GONE
                    return@addSnapshotListener
                }

                val pengumumanList = ArrayList<PengumumanDudi>()

                documents?.let { docs ->
                    for (document in docs) {
                        val id = document.id
                        val title = document.getString("title") ?: "Info"
                        val content = document.getString("content") ?: ""

                        val timestamp = document.getTimestamp("createdAt")
                        val createdAt = if (timestamp != null) {
                            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
                                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                                .format(timestamp.toDate())
                        } else {
                            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
                                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                                .format(Date())
                        }

                        val createdBy = document.getString("createdBy") ?: ""
                        val createdByName = document.getString("createdByName") ?: "Admin"

                        pengumumanList.add(PengumumanDudi(id, title, content, createdAt, createdBy, createdByName))
                    }
                }

                // Update UI hanya jika fragment masih aktif
                if (isAdded && context != null) {
                    if (pengumumanList.isEmpty()) {
                        tvNoPengumuman.visibility = View.VISIBLE
                        tvNoPengumuman.text = "Tidak ada pengumuman saat ini"
                        rvPengumuman.visibility = View.GONE
                    } else {
                        tvNoPengumuman.visibility = View.GONE
                        rvPengumuman.visibility = View.VISIBLE

                        val adapter = PengumumanDudiAdapter(pengumumanList)
                        rvPengumuman.adapter = adapter

                        Log.d(TAG, "Loaded ${pengumumanList.size} announcements")
                    }
                }
            }
    }

    private fun openGroupChat() {
        // Check if user data is available (use dudiId instead of userId)
        if (dudiId.isEmpty()) {
            Toast.makeText(context, "Data pengguna tidak ditemukan. Silahkan login kembali.", Toast.LENGTH_SHORT).show()
            return
        }

        // Save user name to SharedPreferences if not already saved
        saveUserNameToPreferences()

        // Navigate to DudiGroupChatActivity (not GroupChatActivity)
        val intent = Intent(context, DudiGroupChatActivity::class.java)
        startActivity(intent)
    }

    private fun saveUserNameToPreferences() {
        // Use tvDudiName instead of tvNamaSiswa
        val currentName = tvDudiName.text.toString()
        if (currentName != "Loading..." && currentName != "DUDI Not Found" && currentName != "Error Loading Data" && currentName.isNotEmpty()) {
            val sharedPref = activity?.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
            // Extract just the name part if it contains "Pak/Bu " prefix
            val nameToSave = if (currentName.startsWith("Pak/Bu ")) {
                currentName.removePrefix("Pak/Bu ")
            } else if (currentName.startsWith("DUDI ")) {
                currentName.removePrefix("DUDI ")
            } else {
                currentName
            }
            sharedPref?.edit()?.putString("userName", nameToSave)?.apply()
            Log.d(TAG, "Saved user name to preferences: $nameToSave")
        }
    }

    companion object {
        private const val TAG = "HomeDudiFragment"

        @JvmStatic
        fun newInstance() = HomeDudiFragment()
    }
}