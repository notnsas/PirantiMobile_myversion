package com.nouzen.siaprak.dudi.fragment.Home

import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class ReportListActivity : AppCompatActivity(), ReportAdapter.OnReportClickListener {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: ReportAdapter
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmptyState: TextView
    private lateinit var toolbar: Toolbar

    private lateinit var firestore: FirebaseFirestore
    private val reportsList = mutableListOf<Report>()

    private var dudiId: String = ""
    private var userId: String = ""
    private var userRole: String = ""
    private lateinit var sharedPref: android.content.SharedPreferences

    companion object {
        private const val TAG = "ReportListActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_report_list)

        // Initialize Firestore
        firestore = FirebaseFirestore.getInstance()

        // Get user info from SharedPreferences
        sharedPref = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        dudiId = sharedPref.getString("dudiId", "") ?: ""
        userId = sharedPref.getString("userId", "") ?: ""
        userRole = sharedPref.getString("userRole", "") ?: ""

        // Debug log to check what role is being retrieved
        Log.d(TAG, "Retrieved userRole: '$userRole', dudiId: '$dudiId', userId: '$userId'")

        // Initialize views
        initViews()

        // Set up RecyclerView
        setupRecyclerView()

        // Load reports
        loadReports()
    }

    private fun initViews() {
        toolbar = findViewById(R.id.toolbar)
        recyclerView = findViewById(R.id.rvReports)
        progressBar = findViewById(R.id.progressBar)
        tvEmptyState = findViewById(R.id.tvEmptyState)

        // Setup toolbar
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Daftar Laporan"
    }

    private fun setupRecyclerView() {
        adapter = ReportAdapter(reportsList, this)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter
    }

    private fun loadReports() {
        showLoading(true)

        // Normalize role string for consistent checking
        val normalizedRole = userRole.lowercase().trim()

        Log.d(TAG, "Loading reports for role: '$normalizedRole'")

        // Query based on role and ID
        when (normalizedRole) {
            "dudi", "du/di" -> {
                loadReportsForDudi()
            }
            "teacher", "teachers", "guru" -> {
                loadReportsForTeacher()
            }
            "student", "students", "siswa" -> {
                loadReportsForStudent()
            }
            else -> {
                // For unknown roles, show empty state
                Log.w(TAG, "Unknown role: '$userRole' (normalized: '$normalizedRole')")
                showLoading(false)
                showEmptyState(true)
                Toast.makeText(this, "Role tidak dikenali: $userRole", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadReportsForDudi() {
        // For DUDI role, use userId as dudiId if dudiId is empty
        val targetDudiId = if (dudiId.isNotEmpty()) dudiId else userId

        if (targetDudiId.isEmpty()) {
            Log.e(TAG, "DUDI ID is empty")
            showLoading(false)
            showEmptyState(true)
            Toast.makeText(this, "ID DU/DI tidak ditemukan", Toast.LENGTH_LONG).show()
            return
        }

        Log.d(TAG, "Loading reports for DUDI ID: $targetDudiId")

        // Query reports where dudiId matches
        firestore.collection("laporan")
            .whereEqualTo("dudiId", targetDudiId)
            .orderBy("uploadDate", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                Log.d(TAG, "Found ${documents.size()} reports for DUDI: $targetDudiId")
                processReportsResult(documents)
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Error getting reports for DUDI", exception)
                // Fallback: try to get reports from students assigned to this DUDI
                loadReportsFromStudentsAssignedToDudi(targetDudiId)
            }
    }

    private fun loadReportsFromStudentsAssignedToDudi(targetDudiId: String) {
        Log.d(TAG, "Fallback: Loading students assigned to DUDI: $targetDudiId")

        // Get all students who are assigned to this DUDI
        firestore.collection("users")
            .whereEqualTo("role", "student")
            .whereEqualTo("dudiId", targetDudiId)
            .get()
            .addOnSuccessListener { studentDocuments ->
                val studentIds = mutableListOf<String>()

                for (document in studentDocuments) {
                    val studentId = document.id
                    studentIds.add(studentId)
                    Log.d(TAG, "Found student: $studentId assigned to DUDI: $targetDudiId")
                }

                Log.d(TAG, "Found ${studentIds.size} students for DUDI: $targetDudiId")

                if (studentIds.isEmpty()) {
                    // Try alternative: check if students have dudiId field instead of being in users collection
                    loadReportsWithStudentDudiMatch(targetDudiId)
                    return@addOnSuccessListener
                }

                // Now get reports from these students
                loadReportsFromStudentsList(studentIds)
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Error getting students for DUDI", exception)
                // Final fallback: check reports by studentId who might have dudiId in their profile
                loadReportsWithStudentDudiMatch(targetDudiId)
            }
    }

    private fun loadReportsWithStudentDudiMatch(targetDudiId: String) {
        Log.d(TAG, "Final fallback: Loading reports with student-dudi match for: $targetDudiId")

        // This is a broader search - get all reports and filter by checking student's dudiId
        firestore.collection("laporan")
            .orderBy("uploadDate", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                val filteredReports = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()
                var processedCount = 0
                val totalCount = documents.size()

                if (totalCount == 0) {
                    processReportsFromDocuments(filteredReports)
                    return@addOnSuccessListener
                }

                // For each report, check if the student belongs to this DUDI
                for (document in documents) {
                    val report = document.toObject(Report::class.java)
                    val studentId = report.studentId

                    if (studentId.isNotEmpty()) {
                        // Check if this student belongs to the DUDI
                        firestore.collection("users")
                            .document(studentId)
                            .get()
                            .addOnSuccessListener { studentDoc ->
                                processedCount++
                                if (studentDoc.exists()) {
                                    val studentDudiId = studentDoc.getString("dudiId") ?: ""
                                    if (studentDudiId == targetDudiId) {
                                        filteredReports.add(document)
                                        Log.d(TAG, "Added report from student $studentId belonging to DUDI $targetDudiId")
                                    }
                                }

                                if (processedCount == totalCount) {
                                    processReportsFromDocuments(filteredReports)
                                }
                            }
                            .addOnFailureListener {
                                processedCount++
                                if (processedCount == totalCount) {
                                    processReportsFromDocuments(filteredReports)
                                }
                            }
                    } else {
                        processedCount++
                        if (processedCount == totalCount) {
                            processReportsFromDocuments(filteredReports)
                        }
                    }
                }
            }
            .addOnFailureListener { exception ->
                handleLoadError(exception)
            }
    }

    private fun loadReportsFromStudentsList(studentIds: List<String>) {
        if (studentIds.isEmpty()) {
            showLoading(false)
            showEmptyState(true)
            return
        }

        // Firestore 'in' query has a limit of 10 items
        // If we have more than 10 students, we need to batch the queries
        val batches = studentIds.chunked(10)
        var completedBatches = 0
        val allReports = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()

        for (batch in batches) {
            firestore.collection("laporan")
                .whereIn("studentId", batch)
                .orderBy("uploadDate", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener { documents ->
                    allReports.addAll(documents.documents)
                    completedBatches++

                    if (completedBatches == batches.size) {
                        // All batches completed, process the combined results
                        processReportsFromDocuments(allReports)
                    }
                }
                .addOnFailureListener { exception ->
                    Log.e(TAG, "Error getting reports from batch", exception)
                    completedBatches++

                    if (completedBatches == batches.size) {
                        // All batches completed (including failed ones), process what we have
                        processReportsFromDocuments(allReports)
                    }
                }
        }
    }

    private fun loadReportsForTeacher() {
        if (userId.isEmpty()) {
            Log.e(TAG, "Teacher ID is empty")
            showLoading(false)
            showEmptyState(true)
            Toast.makeText(this, "ID Guru tidak ditemukan", Toast.LENGTH_LONG).show()
            return
        }

        firestore.collection("laporan")
            .whereEqualTo("teacherId", userId)
            .orderBy("uploadDate", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                processReportsResult(documents)
            }
            .addOnFailureListener { exception ->
                handleLoadError(exception)
            }
    }

    private fun loadReportsForStudent() {
        if (userId.isEmpty()) {
            Log.e(TAG, "Student ID is empty")
            showLoading(false)
            showEmptyState(true)
            Toast.makeText(this, "ID Siswa tidak ditemukan", Toast.LENGTH_LONG).show()
            return
        }

        firestore.collection("laporan")
            .whereEqualTo("studentId", userId)
            .orderBy("uploadDate", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                processReportsResult(documents)
            }
            .addOnFailureListener { exception ->
                handleLoadError(exception)
            }
    }

    private fun processReportsFromDocuments(documents: List<com.google.firebase.firestore.DocumentSnapshot>) {
        reportsList.clear()

        if (documents.isEmpty()) {
            showEmptyState(true)
        } else {
            // Sort documents by uploadDate in descending order
            val sortedDocuments = documents.sortedByDescending { document ->
                document.getDate("uploadDate") ?: java.util.Date(0)
            }

            for (document in sortedDocuments) {
                val report = document.toObject(Report::class.java)?.apply {
                    // Ensure the ID is set properly from the Firestore document
                    id = document.id
                }

                if (report != null) {
                    reportsList.add(report)
                }
            }

            showEmptyState(reportsList.isEmpty())
        }

        adapter.notifyDataSetChanged()
        showLoading(false)

        Log.d(TAG, "Loaded ${reportsList.size} reports")
    }

    private fun processReportsResult(documents: com.google.firebase.firestore.QuerySnapshot) {
        reportsList.clear()

        if (documents.isEmpty) {
            showEmptyState(true)
        } else {
            val normalizedRole = userRole.lowercase().trim()

            for (document in documents) {
                val report = document.toObject(Report::class.java).apply {
                    // Ensure the ID is set properly from the Firestore document
                    id = document.id
                }

                // Additional filtering for extra security
                when (normalizedRole) {
                    "dudi", "du/di" -> {
                        // For DUDI, accept all reports from the query (already filtered)
                        reportsList.add(report)
                    }
                    "teacher", "teachers", "guru" -> {
                        if (report.teacherId == userId) {
                            reportsList.add(report)
                        }
                    }
                    "student", "students", "siswa" -> {
                        if (report.studentId == userId) {
                            reportsList.add(report)
                        }
                    }
                    else -> {
                        Log.w(TAG, "Skipping report due to unknown role: $normalizedRole")
                    }
                }
            }
            showEmptyState(reportsList.isEmpty())
        }

        adapter.notifyDataSetChanged()
        showLoading(false)
    }

    private fun handleLoadError(exception: Exception) {
        Log.e(TAG, "Error getting reports", exception)
        Toast.makeText(
            this,
            "Terjadi kesalahan: ${exception.message}",
            Toast.LENGTH_SHORT
        ).show()
        showLoading(false)
        showEmptyState(true)
    }

    private fun showLoading(isLoading: Boolean) {
        progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
    }

    private fun showEmptyState(isEmpty: Boolean) {
        tvEmptyState.visibility = if (isEmpty) View.VISIBLE else View.GONE
        recyclerView.visibility = if (isEmpty) View.GONE else View.VISIBLE
    }

    override fun onReportClick(report: Report) {
        Toast.makeText(this, "Laporan dipilih: ${report.title}", Toast.LENGTH_SHORT).show()
    }

    override fun onViewReportClick(report: Report) {
        onDownloadReportClick(report)
    }

    override fun onDownloadReportClick(report: Report) {
        val normalizedRole = userRole.lowercase().trim()

        // Verify user has permission to download this report
        val canDownload = when (normalizedRole) {
            "dudi", "du/di" -> {
                // For DUDI, check if this report belongs to their students
                verifyDudiPermission(report)
            }
            "teacher", "teachers", "guru" -> report.teacherId == userId
            "student", "students", "siswa" -> report.studentId == userId
            else -> false
        }

        if (!canDownload) {
            Toast.makeText(this, "Anda tidak memiliki izin untuk mengunduh laporan ini", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(this, "Mendownload laporan: ${report.title}", Toast.LENGTH_SHORT).show()
        showLoading(true)

        try {
            if (!report.fileContent.isNullOrEmpty()) {
                processAndOpenPdf(report)
                return
            }

            firestore.collection("laporan")
                .document(report.id)
                .get()
                .addOnSuccessListener { document ->
                    if (document != null && document.exists()) {
                        val fullReport = document.toObject(Report::class.java)?.apply {
                            id = document.id
                        }

                        if (fullReport != null && !fullReport.fileContent.isNullOrEmpty()) {
                            processAndOpenPdf(fullReport)
                        } else {
                            showLoading(false)
                            Toast.makeText(this, "Konten file tidak ditemukan", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        showLoading(false)
                        Toast.makeText(this, "Laporan tidak ditemukan", Toast.LENGTH_SHORT).show()
                    }
                }
                .addOnFailureListener { e ->
                    showLoading(false)
                    Log.e(TAG, "Error fetching report: ${e.message}", e)
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            showLoading(false)
            Log.e(TAG, "Error in onDownloadReportClick: ${e.message}", e)
            Toast.makeText(this, "Terjadi kesalahan: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun verifyDudiPermission(report: Report): Boolean {
        val targetDudiId = if (dudiId.isNotEmpty()) dudiId else userId

        // Check if report has dudiId directly assigned
        if (report.dudiId == targetDudiId) {
            return true
        }

        // Allow if report is already in the list (means it passed our filtering)
        return reportsList.contains(report)
    }

    private fun processAndOpenPdf(report: Report) {
        try {
            val fileName = if (!report.fileName.isNullOrEmpty()) {
                ensurePdfExtension(report.fileName)
            } else {
                "report_${report.id}.pdf"
            }

            val pdfBytes = Base64.decode(report.fileContent, Base64.DEFAULT)
            val dir = File(filesDir, "pdf")
            if (!dir.exists()) dir.mkdirs()

            val pdfFile = File(dir, fileName)

            FileOutputStream(pdfFile).use { fos ->
                fos.write(pdfBytes)
                fos.flush()
            }

            showLoading(false)

            val uri = FileProvider.getUriForFile(
                this,
                "${applicationContext.packageName}.provider",
                pdfFile
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            }

            if (intent.resolveActivity(packageManager) != null) {
                startActivity(Intent.createChooser(intent, "Buka PDF dengan"))
                Toast.makeText(this, "Berhasil mendownload laporan", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    this,
                    "Laporan berhasil didownload ke folder aplikasi. Silakan install PDF viewer.",
                    Toast.LENGTH_LONG
                ).show()
                Log.i(TAG, "PDF saved at: ${pdfFile.absolutePath}")
            }
        } catch (e: IllegalArgumentException) {
            showLoading(false)
            Log.e(TAG, "Invalid Base64 encoding: ${e.message}", e)
            Toast.makeText(this, "Format file tidak valid", Toast.LENGTH_SHORT).show()
        } catch (e: IOException) {
            showLoading(false)
            Log.e(TAG, "Error writing file: ${e.message}", e)
            Toast.makeText(this, "Gagal menyimpan file: ${e.message}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            showLoading(false)
            Log.e(TAG, "Error processing PDF: ${e.message}", e)
            Toast.makeText(this, "Gagal memproses file: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun ensurePdfExtension(fileName: String): String {
        return if (fileName.lowercase().endsWith(".pdf")) {
            fileName
        } else {
            "$fileName.pdf"
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }
}