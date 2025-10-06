package com.nouzen.siaprak.siswa.fragment

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R
import com.nouzen.siaprak.siswa.beranda.NilaiDetailActivity
import com.nouzen.siaprak.siswa.beranda.Pengumuman
import com.nouzen.siaprak.siswa.beranda.PengumumanAdapter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import android.app.DatePickerDialog
import android.content.Intent
import android.widget.DatePicker
import android.widget.ImageButton
import androidx.core.content.ContextCompat
import com.google.firebase.Timestamp
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.siswa.chat.GroupChatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.nouzen.siaprak.notifikasi.LocalNotificationManager



class BerandaFragment : Fragment() {

    private lateinit var tvNamaSiswa: TextView
    private lateinit var tvKelas: TextView
    private lateinit var tvTempatPKL: TextView
    private lateinit var tvHariKe: TextView
    private lateinit var tvSisaHari: TextView
    private lateinit var tvTotalHari: TextView
    private lateinit var tvStartDate: TextView
    private lateinit var tvEndDate: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvNilaiTeknis: TextView
    private lateinit var tvNilaiNonTeknis: TextView
    private lateinit var tvNilaiTeknisBuruf: TextView
    private lateinit var tvNilaiNonTeknisBuruf: TextView
    private lateinit var btnLihatDetail: Button
    private lateinit var rvPengumuman: RecyclerView
    private lateinit var tvNoPengumuman: TextView
    private lateinit var btnEditStartDate: ImageButton
    private lateinit var btnEditEndDate: ImageButton
    private lateinit var tvStatusPKL: TextView
    private lateinit var fabChatGroup: FloatingActionButton
    private lateinit var localNotificationManager: LocalNotificationManager

    // Firebase Firestore
    private val db = FirebaseFirestore.getInstance()
    private val TAG = "BerandaFragment"

    // User data
    private var userId = ""
    private var userEmail = ""

    private var hasShownScoreToast = false

    // Date formatter
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_beranda, container, false)

        // Hapus kode findViewById yang salah
        // Inisialisasi RecyclerView melalui view
        val rvPengumuman = view.findViewById<RecyclerView>(R.id.rvPengumuman)
        rvPengumuman.layoutManager = LinearLayoutManager(context)

        initViews(view)
        setupListeners()

        // Get logged-in user data from SharedPreferences
        getLoggedInUserData()

        // Load pengumuman data
        loadPengumuman()

        return view
    }

    private fun initViews(view: View) {
        tvNamaSiswa = view.findViewById(R.id.tvNamaSiswa)
        tvKelas = view.findViewById(R.id.tvKelas)
        tvTempatPKL = view.findViewById(R.id.tvTempatPKL)
        btnEditStartDate = view.findViewById(R.id.btnEditStartDate)
        btnEditEndDate = view.findViewById(R.id.btnEditEndDate)
        tvStartDate = view.findViewById(R.id.tvStartDate)
        tvEndDate = view.findViewById(R.id.tvEndDate)

        // Initialize these missing TextView elements
        tvHariKe = view.findViewById(R.id.tvHariKe)
        tvSisaHari = view.findViewById(R.id.tvSisaHari)
        tvTotalHari = view.findViewById(R.id.tvTotalHari)

        progressBar = view.findViewById(R.id.progressBar)
        tvNilaiTeknis = view.findViewById(R.id.tvNilaiTeknis)
        tvNilaiNonTeknis = view.findViewById(R.id.tvNilaiNonTeknis)
        tvNilaiTeknisBuruf = view.findViewById(R.id.tvNilaiTeknisBuruf)
        tvNilaiNonTeknisBuruf = view.findViewById(R.id.tvNilaiNonTeknisBuruf)
        btnLihatDetail = view.findViewById(R.id.btnLihatDetail)
        rvPengumuman = view.findViewById(R.id.rvPengumuman)
        tvNoPengumuman = view.findViewById(R.id.tvNoPengumuman)

        fabChatGroup = view.findViewById(R.id.fabChatGroup)

        // TAMBAHKAN INI - inisialisasi TextView status PKL
        tvStatusPKL = view.findViewById(R.id.tvStatusPKL) // pastikan ID ini sesuai dengan layout XML

        // Configure RecyclerView for announcements
        rvPengumuman.layoutManager = LinearLayoutManager(context)

        localNotificationManager = LocalNotificationManager(requireContext())
    }

    private fun setupListeners() {
        btnLihatDetail.setOnClickListener {
            // Navigate to NilaiDetailActivity to show detailed grade information
            startActivity(Intent(context, NilaiDetailActivity::class.java))
        }

        // Tambahkan listener untuk tombol edit tanggal mulai
        btnEditStartDate.setOnClickListener {
            showDatePickerDialog(true)
        }

        // Tambahkan listener untuk tombol edit tanggal selesai
        btnEditEndDate.setOnClickListener {
            showDatePickerDialog(false)
        }

        // TAMBAHKAN INI - listener untuk FAB chat group
        fabChatGroup.setOnClickListener {
            openGroupChat()
        }
    }

    private fun getLoggedInUserData() {
        // Set loading state
        tvNamaSiswa.text = "Loading..."
        tvKelas.text = "Loading..."
        tvTempatPKL.text = "Loading..."

        // Get user data from SharedPreferences (saved during login)
        val sharedPref = activity?.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        userId = sharedPref?.getString("userId", "") ?: ""
        userEmail = sharedPref?.getString("userEmail", "") ?: ""

        if (userId.isNotEmpty()) {
            // If userId is available, load data directly
            Log.d(TAG, "Loading data for user ID: $userId")
            loadStudentDataFromFirestore()
            loadProgressData()
            loadAverageNilaiData(userId)
            loadPengumuman()
        } else if (userEmail.isNotEmpty()) {
            // If only email is available, find user by email
            Log.d(TAG, "Finding user ID for email: $userEmail")
            findStudentByEmail(userEmail)
        } else {
            // No user data available
            Log.d(TAG, "No user data available in SharedPreferences")
            tvNamaSiswa.text = "Data Tidak Ditemukan"
            tvKelas.text = "Data Tidak Ditemukan"
            tvTempatPKL.text = "Tempat PKL: Tidak ada data"
            Toast.makeText(context, "Silahkan login kembali", Toast.LENGTH_SHORT).show()
        }
    }

    private fun findStudentByEmail(email: String) {
        db.collection("students")
            .whereEqualTo("email", email)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val document = documents.documents[0]
                    userId = document.id
                    Log.d(TAG, "Found student with ID: $userId for email: $email")

                    // Save this userId to SharedPreferences for future reference
                    val sharedPref = activity?.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
                    sharedPref?.edit()?.putString("userId", userId)?.apply()

                    // Now load all data with the found student ID
                    loadStudentDataFromFirestore()
                    loadProgressData()
                    loadAverageNilaiData(userId)
                    loadPengumuman()
                } else {
                    Log.d(TAG, "No student found for email: $email")
                    tvNamaSiswa.text = "Data Tidak Ditemukan"
                    tvKelas.text = "Data Tidak Ditemukan"
                    tvTempatPKL.text = "Tempat PKL: Tidak ada data"

                    Toast.makeText(context, "Data siswa tidak ditemukan untuk email: $email", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { exception ->
                Log.w(TAG, "Error finding student by email", exception)
                tvNamaSiswa.text = "Error Loading Data"
                tvKelas.text = "Error Loading Data"
                tvTempatPKL.text = "Error Loading Data"

                Toast.makeText(context, "Gagal memuat data: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadStudentDataFromFirestore() {
        // Reference to the student document in Firestore
        val studentRef = db.collection("students").document(userId)

        studentRef.get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    Log.d(TAG, "Student data retrieved successfully")

                    // Get student information from Firestore
                    val name = document.getString("name") ?: "Unknown Name"
                    val jurusan = document.getString("jurusan") ?: "Unknown Jurusan"
                    val kelas = document.getString("class") ?: "Unknown Class"

                    // Set data to views
                    tvNamaSiswa.text = name
                    tvKelas.text = "$kelas - $jurusan"

                    // Get PKL location from student document
                    loadTempatPKL()

                } else {
                    Log.d(TAG, "No such document")
                    tvNamaSiswa.text = "Data Tidak Ditemukan"
                    tvKelas.text = "Data Tidak Ditemukan"
                    tvTempatPKL.text = "Tempat PKL: Tidak ada data"

                    Toast.makeText(context, "Data siswa tidak ditemukan", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { exception ->
                Log.w(TAG, "Error getting student data", exception)
                tvNamaSiswa.text = "Error Loading Data"
                tvKelas.text = "Error Loading Data"
                tvTempatPKL.text = "Error Loading Data"

                Toast.makeText(context, "Gagal memuat data: ${exception.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadTempatPKL() {
        // First try to get dudiName directly from the student document
        db.collection("students").document(userId).get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    // Get dudiName field from the student document
                    val dudiName = document.getString("dudiName") ?: "Belum ditentukan"
                    tvTempatPKL.text = "Tempat PKL: $dudiName"
                } else {
                    // If student document doesn't exist or doesn't have dudiName field
                    // Try checking studentAssignments as fallback
                    checkStudentAssignments()
                }
            }
            .addOnFailureListener { exception ->
                Log.w(TAG, "Error getting dudiName", exception)
                tvTempatPKL.text = "Tempat PKL: Error"
            }
    }

    private fun checkStudentAssignments() {
        db.collection("studentAssignments")
            .whereEqualTo("studentId", userId)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val assignment = documents.documents[0]
                    val dudiName = assignment.getString("dudiName") ?: "Belum ditentukan"
                    tvTempatPKL.text = "Tempat PKL: $dudiName"
                } else {
                    tvTempatPKL.text = "Tempat PKL: Belum ditentukan"
                }
            }
            .addOnFailureListener { exception ->
                Log.w(TAG, "Error getting assignment data", exception)
                tvTempatPKL.text = "Tempat PKL: Error"
            }
    }

    private fun loadProgressData() {
        // Get student PKL period from Firestore
        db.collection("students").document(userId).get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    // Get PKL start and end dates from the student document
                    val startDateStr = document.getString("pkl_start_date")
                    val endDateStr = document.getString("pkl_end_date")

                    if (startDateStr != null && endDateStr != null) {
                        // Parse the dates
                        try {
                            val startDate = dateFormat.parse(startDateStr)
                            val endDate = dateFormat.parse(endDateStr)

                            if (startDate != null && endDate != null) {
                                // Set dates in the UI
                                tvStartDate.text = startDateStr
                                tvEndDate.text = endDateStr

                                // Calculate PKL progress
                                calculatePKLProgress(startDate, endDate)
                            } else {
                                setDefaultProgressData()
                                showDateFormatError()
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing dates", e)
                            setDefaultProgressData()
                            showDateFormatError()
                        }
                    } else {
                        // No PKL dates found, try to find them in assignments
                        checkPKLDatesInAssignments()
                    }
                } else {
                    setDefaultProgressData()
                }
            }
            .addOnFailureListener { exception ->
                Log.w(TAG, "Error getting student data for PKL dates", exception)
                setDefaultProgressData()
            }
    }

    private fun checkPKLDatesInAssignments() {
        db.collection("studentAssignments")
            .whereEqualTo("studentId", userId)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val assignment = documents.documents[0]
                    val startDateStr = assignment.getString("start_date")
                    val endDateStr = assignment.getString("end_date")

                    if (startDateStr != null && endDateStr != null) {
                        try {
                            val startDate = dateFormat.parse(startDateStr)
                            val endDate = dateFormat.parse(endDateStr)

                            if (startDate != null && endDate != null) {
                                // Set dates in the UI
                                tvStartDate.text = startDateStr
                                tvEndDate.text = endDateStr

                                // Calculate PKL progress
                                calculatePKLProgress(startDate, endDate)
                            } else {
                                setDefaultProgressData()
                                showDateFormatError()
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing dates from assignments", e)
                            setDefaultProgressData()
                            showDateFormatError()
                        }
                    } else {
                        // Count activities as fallback
                        countActivitiesForProgress()
                    }
                } else {
                    // No assignments found, count activities as fallback
                    countActivitiesForProgress()
                }
            }
            .addOnFailureListener { exception ->
                Log.w(TAG, "Error getting assignment data for PKL dates", exception)
                setDefaultProgressData()
            }
    }

    private fun calculatePKLProgress(startDate: Date, endDate: Date) {
        // Periksa apakah fragment masih terikat dengan context
        if (!isAdded || context == null) {
            Log.w(TAG, "Fragment not attached to context, skipping progress calculation")
            return
        }

        val today = Calendar.getInstance().time

        // Calculate total days of PKL
        val totalDays = TimeUnit.MILLISECONDS.toDays(endDate.time - startDate.time) + 1

        // Calculate days passed since start
        var daysPassed = 0L
        if (today.after(startDate)) {
            daysPassed = TimeUnit.MILLISECONDS.toDays(today.time - startDate.time) + 1
            // Ensure we don't exceed the total
            if (daysPassed > totalDays) daysPassed = totalDays
        }

        // Calculate days remaining
        val daysRemaining = totalDays - daysPassed

        // Calculate progress percentage
        val progressPercentage = if (totalDays > 0) {
            (daysPassed.toFloat() / totalDays.toFloat() * 100).toInt()
        } else {
            0
        }

        // Update UI
        tvHariKe.text = daysPassed.toString()
        tvSisaHari.text = daysRemaining.toString()
        tvTotalHari.text = totalDays.toString()
        progressBar.progress = progressPercentage

        // Update status PKL berdasarkan sisa hari dengan pengecekan context
        updatePKLStatus(daysRemaining.toInt())
    }

    private fun countActivitiesForProgress() {
        // Get progress data from Firestore by counting activities
        db.collection("activities")
            .whereEqualTo("studentId", userId)
            .get()
            .addOnSuccessListener { documents ->
                // Periksa apakah fragment masih terikat dengan context
                if (!isAdded || context == null) {
                    Log.w(TAG, "Fragment not attached to context, skipping activities progress update")
                    return@addOnSuccessListener
                }

                if (!documents.isEmpty) {
                    // Count how many days of PKL activities are logged
                    val hariKe = documents.size()

                    // In a real app, get total days from the student's PKL program settings
                    val totalHari = 60 // Default value
                    val sisaHari = Math.max(0, totalHari - hariKe)
                    val progressPercent = (hariKe.toFloat() / totalHari.toFloat() * 100).toInt()

                    tvHariKe.text = hariKe.toString()
                    tvSisaHari.text = sisaHari.toString()
                    tvTotalHari.text = totalHari.toString()
                    progressBar.progress = progressPercent

                    // Since we don't have actual start/end dates, show placeholders
                    tvStartDate.text = "Atur Tanggal"
                    tvEndDate.text = "Atur Tanggal"

                    // Update status PKL berdasarkan sisa hari dengan pengecekan context
                    updatePKLStatus(sisaHari)
                } else {
                    // No activities found, default to 0
                    setDefaultProgressData()
                }
            }
            .addOnFailureListener { exception ->
                Log.w(TAG, "Error getting activity data", exception)
                if (isAdded && context != null) {
                    setDefaultProgressData()
                }
            }
    }

    private fun setDefaultProgressData() {
        // Periksa apakah fragment masih terikat dengan context
        if (!isAdded || context == null) {
            Log.w(TAG, "Fragment not attached to context, skipping UI updates")
            return
        }

        tvHariKe.text = "0"
        tvSisaHari.text = "60"
        tvTotalHari.text = "60"
        progressBar.progress = 0
        tvStartDate.text = "Atur Tanggal"
        tvEndDate.text = "Atur Tanggal"

        // Set status default dengan pengecekan context
        updatePKLStatus(60)
    }

    // Ganti method updatePKLStatus dengan yang sudah diperbaiki
    private fun updatePKLStatus(sisaHari: Int) {
        // Periksa apakah fragment masih terikat dengan context
        if (!isAdded || context == null) {
            Log.w(TAG, "Fragment not attached to context, skipping status update")
            return
        }

        if (sisaHari <= 0) {
            // PKL Selesai
            tvStatusPKL.text = "Selesai"
            tvStatusPKL.setBackgroundResource(R.drawable.badge_completed)
            tvStatusPKL.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))

            // Optional: Update status di database
            updatePKLStatusInDatabase("selesai")
        } else {
            // PKL Aktif
            tvStatusPKL.text = "Aktif"
            tvStatusPKL.setBackgroundResource(R.drawable.badge_active)
            tvStatusPKL.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))

            // Optional: Update status di database
            updatePKLStatusInDatabase("aktif")
        }
    }

    // 7. TAMBAHKAN METHOD BARU - untuk mengupdate status di database (opsional)
    private fun updatePKLStatusInDatabase(status: String) {
        if (userId.isEmpty()) return

        val statusUpdate = mapOf("pkl_status" to status)

        db.collection("students").document(userId)
            .update(statusUpdate)
            .addOnSuccessListener {
                Log.d(TAG, "PKL status updated to: $status")
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error updating PKL status", e)
                // Jika gagal update di students, coba update di studentAssignments
                db.collection("studentAssignments")
                    .whereEqualTo("studentId", userId)
                    .get()
                    .addOnSuccessListener { documents ->
                        if (!documents.isEmpty) {
                            val assignmentId = documents.documents[0].id
                            db.collection("studentAssignments").document(assignmentId)
                                .update(statusUpdate)
                                .addOnSuccessListener {
                                    Log.d(TAG, "PKL status updated in assignments: $status")
                                }
                                .addOnFailureListener { error ->
                                    Log.w(TAG, "Error updating PKL status in assignments", error)
                                }
                        }
                    }
            }
    }

    private fun showDateFormatError() {
        Toast.makeText(context, "Format tanggal PKL tidak valid", Toast.LENGTH_SHORT).show()
    }

    // Perbaikan method loadAverageNilaiData untuk konteks Fragment
    // Ganti method loadAverageNilaiData dengan yang sudah diperbaiki
    private fun loadAverageNilaiData(userId: String) {
        // Referensi ke dokumen skor siswa
        val scoresRef = db.collection("scores").document(userId)

        scoresRef.get()
            .addOnSuccessListener { document ->
                // Periksa apakah fragment masih terikat dengan context
                if (!isAdded || context == null) {
                    Log.w(TAG, "Fragment not attached to context, skipping scores update")
                    return@addOnSuccessListener
                }

                if (document != null && document.exists()) {
                    try {
                        // Mengambil nilai teknis
                        val technicalScores = document.get("technical") as? Map<String, Any>
                        var avgTechnical = 0.0
                        if (technicalScores != null && technicalScores.isNotEmpty()) {
                            val totalTechnical = technicalScores.values.sumOf {
                                (it as? Number)?.toDouble() ?: 0.0
                            }
                            avgTechnical = totalTechnical / technicalScores.size
                        }

                        // Mengambil nilai non-teknis
                        val nonTechnicalScores = document.get("nonTechnical") as? Map<String, Any>
                        var avgNonTechnical = 0.0
                        if (nonTechnicalScores != null && nonTechnicalScores.isNotEmpty()) {
                            val totalNonTechnical = nonTechnicalScores.values.sumOf {
                                (it as? Number)?.toDouble() ?: 0.0
                            }
                            avgNonTechnical = totalNonTechnical / nonTechnicalScores.size
                        }

                        // Menampilkan nilai rata-rata teknis
                        tvNilaiTeknis.text = "%.1f".format(avgTechnical)
                        tvNilaiTeknisBuruf.text = getLetterGrade(avgTechnical.toInt())

                        // Menampilkan nilai rata-rata non-teknis
                        tvNilaiNonTeknis.text = "%.1f".format(avgNonTechnical)
                        tvNilaiNonTeknisBuruf.text = getLetterGrade(avgNonTechnical.toInt())

                        Log.d(TAG, "Average technical score: $avgTechnical, non-technical: $avgNonTechnical")

                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing scores document", e)
                        // Hanya tampilkan toast jika belum pernah ditampilkan dan fragment masih terikat
                        if (!hasShownScoreToast && isAdded && context != null) {
                            Toast.makeText(context, "Terjadi kesalahan saat memproses data nilai", Toast.LENGTH_SHORT).show()
                            hasShownScoreToast = true
                        }
                        setDefaultValues()
                    }
                } else {
                    // Dokumen skor tidak ada - hanya tampilkan toast sekali
                    Log.w(TAG, "No scores found for student ID: $userId")
                    if (!hasShownScoreToast && isAdded && context != null) {
                        Toast.makeText(context, "Belum ada data nilai tersedia", Toast.LENGTH_SHORT).show()
                        hasShownScoreToast = true
                    }
                    setDefaultValues()
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error fetching scores", e)
                // Hanya tampilkan toast jika belum pernah ditampilkan dan fragment masih terikat
                if (!hasShownScoreToast && isAdded && context != null) {
                    Toast.makeText(context, "Gagal memuat data nilai: ${e.message}", Toast.LENGTH_SHORT).show()
                    hasShownScoreToast = true
                }
                if (isAdded && context != null) {
                    setDefaultValues()
                }
            }
    }

    private fun setDefaultValues() {
        // Periksa apakah fragment masih terikat dengan context
        if (!isAdded || context == null) {
            Log.w(TAG, "Fragment not attached to context, skipping default values")
            return
        }

        // Mengatur nilai default jika terjadi kesalahan atau data tidak ditemukan
        tvNilaiTeknis.text = "0.0"
        tvNilaiNonTeknis.text = "0.0"
        tvNilaiTeknisBuruf.text = getLetterGrade(0)
        tvNilaiNonTeknisBuruf.text = getLetterGrade(0)
    }

    private fun getLetterGrade(score: Int): String {
        return when {
            score >= 90 -> "A"
            score >= 80 -> "B"
            score >= 70 -> "C"
            score >= 60 -> "D"
            else -> "E"
        }
    }

    private fun loadPengumuman() {
        // Periksa apakah fragment masih terikat dengan context
        if (!isAdded || context == null) {
            Log.w(TAG, "Fragment not attached to context, skipping pengumuman load")
            return
        }

        tvNoPengumuman.visibility = View.VISIBLE
        tvNoPengumuman.text = "Memuat pengumuman..."

        // Konfigurasi RecyclerView
        rvPengumuman.layoutManager = LinearLayoutManager(requireContext())
        rvPengumuman.setHasFixedSize(true)

        FirebaseFirestore.getInstance().collection("announcements")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                // Periksa apakah fragment masih terikat dengan context
                if (!isAdded || context == null) {
                    Log.w(TAG, "Fragment not attached to context, skipping pengumuman update")
                    return@addOnSuccessListener
                }

                val pengumumanList = ArrayList<Pengumuman>()

                for (document in documents) {
                    val id = document.id
                    val title = document.getString("title") ?: "Info"
                    val content = document.getString("content") ?: ""
                    val createdAt = document.get("createdAt")
                    val formattedDate = formatTimestamp(createdAt)
                    val createdBy = document.getString("createdBy") ?: ""
                    val createdByName = document.getString("createdByName") ?: "Admin"

                    // Hanya tambahkan pengumuman yang dibuat oleh admin
                    if (createdByName.contains("admin", ignoreCase = true)) {
                        pengumumanList.add(Pengumuman(id, title, content, formattedDate, createdBy, createdByName))
                    }
                }

                if (pengumumanList.isEmpty()) {
                    tvNoPengumuman.visibility = View.VISIBLE
                    tvNoPengumuman.text = "Tidak ada pengumuman saat ini"
                    rvPengumuman.visibility = View.GONE
                } else {
                    tvNoPengumuman.visibility = View.GONE
                    rvPengumuman.visibility = View.VISIBLE
                    rvPengumuman.adapter = PengumumanAdapter(pengumumanList)
                }
            }
            .addOnFailureListener { e ->
                // Menambahkan penanganan error dengan pengecekan context
                Log.e("BerandaFragment", "Error loading announcements", e)
                if (isAdded && context != null) {
                    tvNoPengumuman.visibility = View.VISIBLE
                    tvNoPengumuman.text = "Gagal memuat pengumuman"
                    rvPengumuman.visibility = View.GONE
                }
            }
    }

    // Fungsi untuk menangani format tanggal dari berbagai tipe data
    private fun formatTimestamp(timestamp: Any?): String {
        if (timestamp == null) return "Tanggal tidak tersedia"

        return try {
            when (timestamp) {
                is Timestamp -> {
                    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                    dateFormat.format(timestamp.toDate())
                }
                is Timestamp -> {
                    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                    dateFormat.format(timestamp.toDate())
                }
                is Date -> {
                    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                    dateFormat.format(timestamp)
                }
                is Long -> {
                    val date = Date(timestamp)
                    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                    dateFormat.format(date)
                }
                is String -> {
                    if (timestamp.contains("at")) {
                        // Format seperti "May 9, 2025 at 9:56:40PM UTC+7"
                        val inputFormat = SimpleDateFormat("MMM d, yyyy 'at' h:mm:ssa z", Locale.US)
                        val date = inputFormat.parse(timestamp)
                        val outputFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                        date?.let { outputFormat.format(it) } ?: timestamp
                    } else {
                        timestamp
                    }
                }
                else -> timestamp.toString()
            }
        } catch (e: Exception) {
            Log.e("Pengumuman", "Error formatting date: $e", e)
            "Tanggal tidak tersedia"
        }
    }

    // Tambahkan fungsi untuk menampilkan DatePickerDialog
    private fun showDatePickerDialog(isStartDate: Boolean) {
        // Dapatkan tanggal saat ini atau tanggal dari TextView
        val currentText = if (isStartDate) tvStartDate.text.toString() else tvEndDate.text.toString()
        val calendar = Calendar.getInstance()

        // Parse tanggal dari TextView jika formatnya valid
        try {
            if (currentText.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                val date = dateFormat.parse(currentText)
                if (date != null) {
                    calendar.time = date
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing date", e)
        }

        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        val datePickerDialog = DatePickerDialog(
            requireContext(),
            { _: DatePicker, selectedYear: Int, selectedMonth: Int, selectedDay: Int ->
                // Format tanggal yang dipilih
                calendar.set(selectedYear, selectedMonth, selectedDay)
                val formattedDate = dateFormat.format(calendar.time)

                // Update UI dan database
                if (isStartDate) {
                    tvStartDate.text = formattedDate
                    updateStartDateInFirestore(formattedDate)
                } else {
                    tvEndDate.text = formattedDate
                    updateEndDateInFirestore(formattedDate)
                }

                // Recalculate progress after date change
                try {
                    val startDate = dateFormat.parse(tvStartDate.text.toString())
                    val endDate = dateFormat.parse(tvEndDate.text.toString())
                    if (startDate != null && endDate != null) {
                        calculatePKLProgress(startDate, endDate)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error recalculating progress", e)
                }
            },
            year,
            month,
            day
        )

        datePickerDialog.show()
    }

    // Tambahkan fungsi untuk memperbarui tanggal mulai di Firestore
    private fun updateStartDateInFirestore(date: String) {
        if (userId.isEmpty()) {
            Toast.makeText(context, "User ID tidak valid", Toast.LENGTH_SHORT).show()
            return
        }

        // Update di Firestore (students collection)
        db.collection("students").document(userId)
            .update("pkl_start_date", date)
            .addOnSuccessListener {
                Log.d(TAG, "Start date updated successfully")
                Toast.makeText(context, "Tanggal mulai berhasil diperbarui", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error updating start date", e)
                Toast.makeText(context, "Gagal memperbarui tanggal mulai", Toast.LENGTH_SHORT).show()

                // Jika gagal update di students, coba update di studentAssignments
                updateStartDateInAssignments(date)
            }
    }

    // Tambahkan fungsi untuk memperbarui tanggal mulai di studentAssignments
    private fun updateStartDateInAssignments(date: String) {
        db.collection("studentAssignments")
            .whereEqualTo("studentId", userId)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val assignmentId = documents.documents[0].id
                    db.collection("studentAssignments").document(assignmentId)
                        .update("start_date", date)
                        .addOnSuccessListener {
                            Log.d(TAG, "Start date updated successfully in assignments")
                            Toast.makeText(context, "Tanggal mulai berhasil diperbarui", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "Error updating start date in assignments", e)
                            Toast.makeText(context, "Gagal memperbarui tanggal mulai", Toast.LENGTH_SHORT).show()
                        }
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error getting assignments", e)
            }
    }

    // Tambahkan fungsi untuk memperbarui tanggal selesai di Firestore
    private fun updateEndDateInFirestore(date: String) {
        if (userId.isEmpty()) {
            Toast.makeText(context, "User ID tidak valid", Toast.LENGTH_SHORT).show()
            return
        }

        // Update di Firestore (students collection)
        db.collection("students").document(userId)
            .update("pkl_end_date", date)
            .addOnSuccessListener {
                Log.d(TAG, "End date updated successfully")
                Toast.makeText(context, "Tanggal selesai berhasil diperbarui", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error updating end date", e)
                Toast.makeText(context, "Gagal memperbarui tanggal selesai", Toast.LENGTH_SHORT).show()

                // Jika gagal update di students, coba update di studentAssignments
                updateEndDateInAssignments(date)
            }
    }

    // Tambahkan fungsi untuk memperbarui tanggal selesai di studentAssignments
    private fun updateEndDateInAssignments(date: String) {
        db.collection("studentAssignments")
            .whereEqualTo("studentId", userId)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    val assignmentId = documents.documents[0].id
                    db.collection("studentAssignments").document(assignmentId)
                        .update("end_date", date)
                        .addOnSuccessListener {
                            Log.d(TAG, "End date updated successfully in assignments")
                            Toast.makeText(context, "Tanggal selesai berhasil diperbarui", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            Log.w(TAG, "Error updating end date in assignments", e)
                            Toast.makeText(context, "Gagal memperbarui tanggal selesai", Toast.LENGTH_SHORT).show()
                        }
                }
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error getting assignments", e)
            }
    }

    // Add this new method to BerandaFragment class
    private fun openGroupChat() {
        // Check if user data is available
        if (userId.isEmpty()) {
            Toast.makeText(context, "Data pengguna tidak ditemukan. Silahkan login kembali.", Toast.LENGTH_SHORT).show()
            return
        }

        // Save user name to SharedPreferences if not already saved
        saveUserNameToPreferences()

        // Navigate to GroupChatActivity
        val intent = Intent(context, GroupChatActivity::class.java)
        startActivity(intent)
    }

    private fun saveUserNameToPreferences() {
        val currentName = tvNamaSiswa.text.toString()
        if (currentName != "Loading..." && currentName != "Data Tidak Ditemukan" && currentName != "Error Loading Data") {
            val sharedPref = activity?.getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
            sharedPref?.edit()?.putString("userName", currentName)?.apply()
            Log.d(TAG, "Saved user name to preferences: $currentName")
        }
    }


}