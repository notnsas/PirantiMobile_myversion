package com.nouzen.siaprak.siswa.fragment

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.cardview.widget.CardView
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.zxing.integration.android.IntentIntegrator
import com.nouzen.siaprak.R
import com.nouzen.siaprak.siswa.absensi.FaceRecognitionActivity
import com.nouzen.siaprak.siswa.absensi.PortraitCaptureActivity
import java.text.SimpleDateFormat
import java.util.*

class AbsensiFragment : Fragment() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var userId: String
    private lateinit var userName: String
    private lateinit var userEmail: String

    private lateinit var btnFaceRecognition: MaterialButton
    private lateinit var btnScanQr: MaterialButton
    private lateinit var tvLastAttendanceTime: TextView
    private lateinit var tvLastAttendanceLocation: TextView
    private lateinit var statsContainer: LinearLayout

    private var isLoadingStats = false
    private var isProcessingAttendance = false
    private var hasProcessedYesterday = false

    // Variable untuk mencegah spam checking
    private var isCheckingAttendance = false
    private var lastAttendanceCheckTime = 0L
    private val ATTENDANCE_CHECK_COOLDOWN = 2000L // 2 detik cooldown

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_absensi, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        userId = sharedPref.getString("userId", "") ?: ""
        userName = sharedPref.getString("userName", "") ?: ""
        userEmail = sharedPref.getString("userEmail", "") ?: ""

        if (userId.isEmpty()) {
            Toast.makeText(context, "Sesi login tidak valid. Silakan login kembali.", Toast.LENGTH_SHORT).show()
            return
        }

        btnFaceRecognition = view.findViewById(R.id.btn_face_recognition)
        btnScanQr = view.findViewById(R.id.btn_scan_qr)
        tvLastAttendanceTime = view.findViewById(R.id.tv_last_attendance_time)
        tvLastAttendanceLocation = view.findViewById(R.id.tv_last_attendance_location)
        statsContainer = view.findViewById(R.id.stats_container)

        btnFaceRecognition.setOnClickListener {
            checkTodayAttendanceBeforeAction(true)
        }

        btnScanQr.setOnClickListener {
            checkTodayAttendanceBeforeAction(false)
        }

        loadInitialData()
    }

    private fun loadInitialData() {
        loadLastAttendance()
        loadAttendanceStats()
        // Hanya process yesterday attendance setelah ada minimal 1 hari absensi
        checkIfShouldProcessYesterday()
    }

    private fun checkIfShouldProcessYesterday() {
        if (!isAdded || hasProcessedYesterday) return

        // Cek apakah user sudah pernah absen sebelumnya
        db.collection("attendance")
            .whereEqualTo("studentId", userId)
            .whereEqualTo("status", "hadir")
            .limit(1)
            .get()
            .addOnSuccessListener { documents ->
                if (!isAdded) return@addOnSuccessListener

                // Hanya process yesterday jika sudah pernah ada absensi sebelumnya
                if (!documents.isEmpty) {
                    processYesterdayAttendance()
                }
                hasProcessedYesterday = true
            }
    }

    private fun checkTodayAttendanceBeforeAction(useFaceRecognition: Boolean) {
        if (!isAdded) return

        // Cek apakah sedang dalam proses checking
        if (isCheckingAttendance) {
            return
        }

        // Cek cooldown untuk mencegah spam
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastAttendanceCheckTime < ATTENDANCE_CHECK_COOLDOWN) {
            return
        }

        // Set flag dan waktu terakhir check
        isCheckingAttendance = true
        lastAttendanceCheckTime = currentTime

        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = Timestamp(calendar.time)

        calendar.set(Calendar.HOUR_OF_DAY, 23)
        calendar.set(Calendar.MINUTE, 59)
        calendar.set(Calendar.SECOND, 59)
        val endOfDay = Timestamp(calendar.time)

        db.collection("attendance")
            .whereEqualTo("studentId", userId)
            .whereEqualTo("status", "hadir")
            .whereGreaterThanOrEqualTo("timestamp", startOfDay)
            .whereLessThanOrEqualTo("timestamp", endOfDay)
            .get()
            .addOnSuccessListener { documents ->
                if (!isAdded) {
                    isCheckingAttendance = false
                    return@addOnSuccessListener
                }

                if (!documents.isEmpty) {
                    Toast.makeText(context, "Anda sudah melakukan absensi hari ini!", Toast.LENGTH_LONG).show()
                } else {
                    if (useFaceRecognition) {
                        startFaceRecognition()
                    } else {
                        showAttendanceMethodDialog()
                    }
                }
            }
            .addOnFailureListener { e ->
                if (!isAdded) {
                    isCheckingAttendance = false
                    return@addOnFailureListener
                }
                Toast.makeText(context, "Gagal memeriksa status absensi: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            .addOnCompleteListener {
                // Reset flag setelah selesai
                isCheckingAttendance = false
            }
    }

    private fun showAttendanceMethodDialog() {
        if (!isAdded) return

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Pilih Metode Absensi")
            .setMessage("Silakan pilih cara untuk melakukan absensi:")
            .setPositiveButton("Face Recognition") { dialog, _ ->
                dialog.dismiss()
                startFaceRecognition()
            }
            .setNegativeButton("Scan QR") { dialog, _ ->
                dialog.dismiss()
                startQRScanner()
            }
            .setNeutralButton("Batal", null)
            .show()
    }

    private fun startFaceRecognition() {
        if (!isAdded) return

        val intent = Intent(requireContext(), FaceRecognitionActivity::class.java)
        startActivity(intent)
    }

    private fun startQRScanner() {
        if (!isAdded) return

        val integrator = IntentIntegrator.forSupportFragment(this)
        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
        integrator.setPrompt(getString(R.string.scan_qr_prompt))
        integrator.setCameraId(0)
        integrator.setBeepEnabled(true)
        integrator.setBarcodeImageEnabled(false)
        integrator.setOrientationLocked(true)
        integrator.setCaptureActivity(PortraitCaptureActivity::class.java)
        integrator.initiateScan()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            if (result.contents == null) {
                if (isAdded) {
                    Toast.makeText(context, "Pemindaian dibatalkan", Toast.LENGTH_SHORT).show()
                }
            } else {
                processQRContent(result.contents)
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data)
        }
    }

    private fun processQRContent(qrContent: String) {
        if (!isAdded) return

        val qrParts = qrContent.split("|")
        if (qrParts.size < 3) {
            Toast.makeText(context, "Format QR tidak valid", Toast.LENGTH_SHORT).show()
            return
        }

        val dudiId = qrParts[0]
        val company = qrParts[1]
        val location = qrParts[2]

        db.collection("studentAssignments")
            .whereEqualTo("studentId", userId)
            .whereEqualTo("dudiId", dudiId)
            .get()
            .addOnSuccessListener { documents ->
                if (!isAdded) return@addOnSuccessListener

                if (documents.isEmpty) {
                    Toast.makeText(context, "Anda tidak terdaftar di tempat magang ini", Toast.LENGTH_LONG).show()
                } else {
                    recordAttendance(userId, dudiId, company, location)
                }
            }
            .addOnFailureListener { e ->
                if (!isAdded) return@addOnFailureListener
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun recordAttendance(studentId: String, dudiId: String, company: String, location: String) {
        if (isProcessingAttendance || !isAdded) return
        isProcessingAttendance = true

        val timestamp = Timestamp.now()
        val attendanceData = hashMapOf(
            "studentId" to studentId,
            "dudiId" to dudiId,
            "dudiName" to company,
            "company" to company,
            "location" to location,
            "timestamp" to timestamp,
            "type" to "qr_scan",
            "status" to "hadir"
        )

        db.collection("attendance")
            .add(attendanceData)
            .addOnSuccessListener {
                if (!isAdded) return@addOnSuccessListener
                Toast.makeText(context, "Absensi berhasil dicatat!", Toast.LENGTH_SHORT).show()
                refreshAttendanceData()
            }
            .addOnFailureListener { e ->
                if (!isAdded) return@addOnFailureListener
                Toast.makeText(context, "Gagal mencatat absensi: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            .addOnCompleteListener {
                isProcessingAttendance = false
            }
    }

    private fun loadLastAttendance() {
        if (!isAdded) return

        db.collection("attendance")
            .whereEqualTo("studentId", userId)
            .whereEqualTo("status", "hadir")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(1)
            .get()
            .addOnSuccessListener { documents ->
                if (!isAdded) return@addOnSuccessListener

                if (!documents.isEmpty) {
                    val document = documents.documents[0]
                    val timestamp = document.getTimestamp("timestamp")
                    val company = document.getString("company") ?:
                    document.getString("dudiName") ?: "Tidak diketahui"

                    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
                    val dateString = if (timestamp != null) dateFormat.format(timestamp.toDate()) else "-- --- ----, --:--"

                    tvLastAttendanceTime.text = dateString
                    tvLastAttendanceLocation.text = company
                } else {
                    tvLastAttendanceTime.text = "Belum ada absensi"
                    tvLastAttendanceLocation.text = "-"
                }
            }
    }

    private fun processYesterdayAttendance() {
        if (!isAdded) return

        val todayCalendar = Calendar.getInstance()
        todayCalendar.set(Calendar.HOUR_OF_DAY, 0)
        todayCalendar.set(Calendar.MINUTE, 0)
        todayCalendar.set(Calendar.SECOND, 0)
        todayCalendar.set(Calendar.MILLISECOND, 0)
        val todayStart = Timestamp(todayCalendar.time)

        val yesterdayCalendar = Calendar.getInstance()
        yesterdayCalendar.add(Calendar.DAY_OF_MONTH, -1)
        yesterdayCalendar.set(Calendar.HOUR_OF_DAY, 0)
        yesterdayCalendar.set(Calendar.MINUTE, 0)
        yesterdayCalendar.set(Calendar.SECOND, 0)
        yesterdayCalendar.set(Calendar.MILLISECOND, 0)
        val yesterdayStart = Timestamp(yesterdayCalendar.time)

        db.collection("attendance")
            .whereEqualTo("studentId", userId)
            .whereGreaterThanOrEqualTo("timestamp", yesterdayStart)
            .whereLessThan("timestamp", todayStart)
            .get()
            .addOnSuccessListener { documents ->
                if (!isAdded) return@addOnSuccessListener

                var hasValidAttendance = false
                var hasAbsentRecord = false

                for (doc in documents) {
                    val status = doc.getString("status") ?: ""
                    when (status) {
                        "hadir", "izin" -> hasValidAttendance = true
                        "tidak hadir" -> hasAbsentRecord = true
                    }
                }

                if (documents.isEmpty || (!hasValidAttendance && !hasAbsentRecord)) {
                    markAsAbsent(yesterdayStart)
                }
            }
    }

    private fun markAsAbsent(timestamp: Timestamp) {
        if (isProcessingAttendance || !isAdded) return

        db.collection("studentAssignments")
            .whereEqualTo("studentId", userId)
            .limit(1)
            .get()
            .addOnSuccessListener { assignments ->
                if (!isAdded) return@addOnSuccessListener

                if (!assignments.isEmpty) {
                    val assignment = assignments.documents[0]
                    val dudiId = assignment.getString("dudiId") ?: return@addOnSuccessListener

                    db.collection("dudi").document(dudiId).get()
                        .addOnSuccessListener { dudiDoc ->
                            if (!isAdded) return@addOnSuccessListener

                            if (dudiDoc.exists()) {
                                val company = dudiDoc.getString("company") ?: "Tidak diketahui"
                                val location = dudiDoc.getString("location") ?: ""

                                val attendanceData = hashMapOf(
                                    "studentId" to userId,
                                    "dudiId" to dudiId,
                                    "dudiName" to company,
                                    "company" to company,
                                    "location" to location,
                                    "timestamp" to timestamp,
                                    "type" to "auto_record",
                                    "status" to "tidak hadir"
                                )

                                db.collection("attendance").add(attendanceData)
                                    .addOnSuccessListener {
                                        if (!isAdded) return@addOnSuccessListener
                                        loadAttendanceStats()
                                    }
                            }
                        }
                }
            }
    }

    private fun loadAttendanceStats() {
        if (isLoadingStats || !isAdded) return
        isLoadingStats = true

        statsContainer.removeAllViews()

        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)

        calendar.set(currentYear, currentMonth, 1, 0, 0, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startDate = Timestamp(calendar.time)

        calendar.set(Calendar.DAY_OF_MONTH, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
        calendar.set(Calendar.HOUR_OF_DAY, 23)
        calendar.set(Calendar.MINUTE, 59)
        calendar.set(Calendar.SECOND, 59)
        calendar.set(Calendar.MILLISECOND, 999)
        val endDate = Timestamp(calendar.time)

        db.collection("attendance")
            .whereEqualTo("studentId", userId)
            .whereGreaterThanOrEqualTo("timestamp", startDate)
            .whereLessThanOrEqualTo("timestamp", endDate)
            .get()
            .addOnSuccessListener { documents ->
                if (!isAdded) return@addOnSuccessListener

                val processedDates = mutableSetOf<String>()
                var hadirCount = 0
                var tidakHadirCount = 0

                val sortedDocs = documents.sortedByDescending {
                    it.getTimestamp("timestamp")?.toDate()?.time ?: 0L
                }

                for (doc in sortedDocs) {
                    val timestamp = doc.getTimestamp("timestamp")
                    if (timestamp != null) {
                        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        val dateKey = dateFormat.format(timestamp.toDate())

                        if (!processedDates.contains(dateKey)) {
                            processedDates.add(dateKey)

                            val status = doc.getString("status") ?: ""
                            when (status) {
                                "hadir" -> hadirCount++
                                "tidak hadir" -> tidakHadirCount++
                                "izin" -> hadirCount++
                            }
                        }
                    }
                }

                createStatCard("Hadir", hadirCount, R.color.accent)
                createStatCard("Tidak Hadir", tidakHadirCount, android.R.color.holo_red_light)
            }
            .addOnFailureListener { e ->
                if (!isAdded) return@addOnFailureListener
                Toast.makeText(context, "Gagal memuat statistik: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            .addOnCompleteListener {
                isLoadingStats = false
            }
    }

    private fun createStatCard(label: String, count: Int, colorResId: Int) {
        if (!isAdded || !isVisible) return

        try {
            val inflater = LayoutInflater.from(requireContext())
            val cardView = inflater.inflate(R.layout.item_attendance_stat, statsContainer, false) as CardView

            val tvStatLabel = cardView.findViewById<TextView>(R.id.tv_stat_label)
            val tvStatCount = cardView.findViewById<TextView>(R.id.tv_stat_count)
            val statIndicator = cardView.findViewById<View>(R.id.stat_indicator)

            tvStatLabel.text = label
            tvStatCount.text = count.toString()
            statIndicator.setBackgroundColor(resources.getColor(colorResId, null))

            val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
            params.marginEnd = if (statsContainer.childCount == 0) {
                resources.getDimensionPixelSize(R.dimen.spacing_small)
            } else {
                0
            }
            cardView.layoutParams = params

            statsContainer.addView(cardView)
        } catch (e: IllegalStateException) {
            // Fragment detached
        }
    }

    private fun refreshAttendanceData() {
        if (!isAdded) return
        loadLastAttendance()
        loadAttendanceStats()
    }

    override fun onResume() {
        super.onResume()
        refreshAttendanceData()
        // Reset flag saat fragment resume
        isCheckingAttendance = false
    }
}