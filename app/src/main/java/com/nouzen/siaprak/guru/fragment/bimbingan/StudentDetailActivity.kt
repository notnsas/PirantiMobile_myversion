package com.nouzen.siaprak.guru.fragment.bimbingan

import android.os.Bundle
import android.util.Log
import android.view.MenuItem
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R

class StudentDetailActivity : AppCompatActivity() {

    private lateinit var rvNilaiTeknis: RecyclerView
    private lateinit var rvNilaiNonTeknis: RecyclerView
    private lateinit var tvTempatPKLDetail: TextView
    private lateinit var tvNilaiRataRata: TextView
    private lateinit var tvPredikat: TextView
    private lateinit var progressBar: ProgressBar

    // Tambahkan TextView untuk statistik kehadiran
    private lateinit var tvTotalKehadiran: TextView
    private lateinit var tvJumlahHadir: TextView
    private lateinit var tvJumlahTidakHadir: TextView
    private lateinit var tvPersentaseKehadiran: TextView

    // Add Firestore instance
    private val db = FirebaseFirestore.getInstance()

    companion object {
        private const val TAG = "StudentDetailActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_student_detail)

        // Setup ActionBar
        supportActionBar?.apply {
            title = "Detail Penilaian"
            setDisplayHomeAsUpEnabled(true)
            setDisplayShowHomeEnabled(true)
        }

        initViews()

        // Get student ID from intent extras instead of SharedPreferences
        val studentId = intent.getStringExtra("STUDENT_ID")
        val studentName = intent.getStringExtra("STUDENT_NAME")
        val studentDudi = intent.getStringExtra("STUDENT_DUDI")

        if (studentId.isNullOrEmpty()) {
            Toast.makeText(this, "Data siswa tidak ditemukan", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Student ID not found in Intent extras")
            finish()
            return
        }

        // Update action bar title with student name
        if (!studentName.isNullOrEmpty()) {
            supportActionBar?.title = "Penilaian: $studentName"
        }

        Log.d(TAG, "Loading data for student ID: $studentId")

        // Set DU/DI name directly from intent if available
        if (!studentDudi.isNullOrEmpty()) {
            tvTempatPKLDetail.text = studentDudi
        } else {
            // Fallback to fetch from Firestore
            fetchDudiNameFromFirestore(studentId)
        }

        // Load score data from Firestore
        loadNilaiDataFromFirestore(studentId)

        // Tambahkan: Load data kehadiran dari Firestore
        loadAttendanceDataFromFirestore(studentId)
    }

    private fun initViews() {
        rvNilaiTeknis = findViewById(R.id.rvNilaiTeknis)
        rvNilaiNonTeknis = findViewById(R.id.rvNilaiNonTeknis)
        tvTempatPKLDetail = findViewById(R.id.tvTempatPKLDetail)
        tvNilaiRataRata = findViewById(R.id.tvNilaiRataRata)
        tvPredikat = findViewById(R.id.tvPredikat)
        progressBar = findViewById(R.id.progressBar)

        // Inisialisasi TextView untuk statistik kehadiran
        tvTotalKehadiran = findViewById(R.id.tvTotalKehadiran)
        tvJumlahHadir = findViewById(R.id.tvJumlahHadir)
        tvJumlahTidakHadir = findViewById(R.id.tvJumlahTidakHadir)
        tvPersentaseKehadiran = findViewById(R.id.tvPersentaseKehadiran)

        rvNilaiTeknis.layoutManager = LinearLayoutManager(this)
        rvNilaiNonTeknis.layoutManager = LinearLayoutManager(this)
    }

    private fun fetchDudiNameFromFirestore(studentId: String) {
        // Reference to the student document
        val studentRef = db.collection("students").document(studentId)

        studentRef.get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    // Get the dudiName field from the document
                    val dudiName = document.getString("dudiName") ?: "Data tidak tersedia"

                    // Update the TextView with the company name
                    tvTempatPKLDetail.text = dudiName

                    // For debugging
                    Log.d(TAG, "DudiName successfully loaded: $dudiName")
                } else {
                    // Handle the case where the document doesn't exist
                    tvTempatPKLDetail.text = "Data tidak tersedia"
                    Log.w(TAG, "No data found for student ID: $studentId")
                }
            }
            .addOnFailureListener { e ->
                // Handle any errors
                tvTempatPKLDetail.text = "Error: Gagal memuat data"
                Log.e(TAG, "Error fetching document for student ID: $studentId", e)
                Toast.makeText(this, "Gagal memuat data perusahaan", Toast.LENGTH_SHORT).show()
            }
    }

    // Fungsi baru untuk memuat data kehadiran siswa
    private fun loadAttendanceDataFromFirestore(studentId: String) {
        showLoading(true)

        // Reference ke koleksi attendance untuk siswa tertentu
        val attendanceRef = db.collection("attendance")
            .whereEqualTo("studentId", studentId)

        attendanceRef.get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    // Hitung total kehadiran
                    val totalAttendance = documents.size()
                    var presentCount = 0
                    var absentCount = 0

                    // Hitung jumlah hadir dan tidak hadir
                    for (document in documents) {
                        val status = document.getString("status")
                        if (status == "hadir") {
                            presentCount++
                        } else {
                            absentCount++
                        }
                    }

                    // Hitung persentase kehadiran
                    val attendancePercentage = if (totalAttendance > 0) {
                        (presentCount.toFloat() / totalAttendance.toFloat() * 100).toInt()
                    } else {
                        0
                    }

                    // Update UI dengan data kehadiran
                    tvTotalKehadiran.text = "$totalAttendance hari"
                    tvJumlahHadir.text = "$presentCount hari"
                    tvJumlahTidakHadir.text = "$absentCount hari"
                    tvPersentaseKehadiran.text = "$attendancePercentage%"

                    Log.d(TAG, "Attendance data loaded successfully: Total=$totalAttendance, Present=$presentCount, Absent=$absentCount")
                } else {
                    // Tidak ada data kehadiran
                    tvTotalKehadiran.text = "0 hari"
                    tvJumlahHadir.text = "0 hari"
                    tvJumlahTidakHadir.text = "0 hari"
                    tvPersentaseKehadiran.text = "0%"

                    Log.w(TAG, "No attendance data found for student ID: $studentId")
                }

                showLoading(false)
            }
            .addOnFailureListener { e ->
                // Handle errors
                tvTotalKehadiran.text = "Error"
                tvJumlahHadir.text = "Error"
                tvJumlahTidakHadir.text = "Error"
                tvPersentaseKehadiran.text = "Error"

                Log.e(TAG, "Error loading attendance data", e)
                Toast.makeText(this, "Gagal memuat data kehadiran: ${e.message}", Toast.LENGTH_SHORT).show()

                showLoading(false)
            }
    }

    private fun loadNilaiDataFromFirestore(studentId: String) {
        showLoading(true)

        // Reference to the scores document
        val scoresRef = db.collection("scores").document(studentId)

        scoresRef.get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    try {
                        // Get average score and grade - check both naming conventions
                        var averageScore = document.getDouble("averageScore")
                        if (averageScore == null) {
                            averageScore = document.getDouble("average") // Try alternative field name
                        }

                        val grade = document.getString("grade")

                        if (averageScore != null && grade != null) {
                            tvNilaiRataRata.text = "%.1f".format(averageScore)
                            tvPredikat.text = grade

                            // For debugging
                            Log.d(TAG, "Average score: $averageScore, Grade: $grade")
                        } else {
                            Log.w(TAG, "Average score or grade not found in document")
                            // Calculate from available scores if not present
                            calculateAverageFromScores(document)
                        }

                        // Get technical scores
                        val technicalScores = document.get("technical") as? Map<String, Any>
                        if (technicalScores != null && technicalScores.isNotEmpty()) {
                            val nilaiTeknisList = technicalScores.map { (key, value) ->
                                val score = (value as? Number)?.toInt() ?: 0
                                val letterGrade = getLetterGrade(score)
                                NilaiItemGuru(key, score, letterGrade)
                            }
                            rvNilaiTeknis.adapter = NilaiAdapterGuru(nilaiTeknisList)
                            Log.d(TAG, "Technical scores loaded: ${nilaiTeknisList.size} items")
                        } else {
                            // Handle empty technical scores
                            Log.w(TAG, "No technical scores found")
                            rvNilaiTeknis.adapter = NilaiAdapterGuru(emptyList())
                        }

                        // Get non-technical scores
                        val nonTechnicalScores = document.get("nonTechnical") as? Map<String, Any>
                        if (nonTechnicalScores != null && nonTechnicalScores.isNotEmpty()) {
                            val nilaiNonTeknisList = nonTechnicalScores.map { (key, value) ->
                                val score = (value as? Number)?.toInt() ?: 0
                                val letterGrade = getLetterGrade(score)
                                NilaiItemGuru(key, score, letterGrade)
                            }
                            rvNilaiNonTeknis.adapter = NilaiAdapterGuru(nilaiNonTeknisList)
                            Log.d(TAG, "Non-technical scores loaded: ${nilaiNonTeknisList.size} items")
                        } else {
                            // Handle empty non-technical scores
                            Log.w(TAG, "No non-technical scores found")
                            rvNilaiNonTeknis.adapter = NilaiAdapterGuru(emptyList())
                        }

                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing scores document", e)
                        Toast.makeText(this, "Terjadi kesalahan saat memproses data nilai", Toast.LENGTH_SHORT).show()
                        loadDefaultValues() // Load default values as fallback
                    }
                } else {
                    // No scores document exists yet
                    Log.w(TAG, "No scores found for student ID: $studentId")
                    Toast.makeText(this, "Belum ada data nilai tersedia", Toast.LENGTH_SHORT).show()
                    loadDefaultValues() // Load default values as fallback
                }
                showLoading(false)
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error fetching scores", e)
                Toast.makeText(this, "Gagal memuat data nilai: ${e.message}", Toast.LENGTH_SHORT).show()
                loadDefaultValues() // Load default values as fallback
                showLoading(false)
            }
    }

    private fun calculateAverageFromScores(document: com.google.firebase.firestore.DocumentSnapshot) {
        try {
            // Get technical scores
            val allScores = mutableListOf<Int>()

            val technicalScores = document.get("technical") as? Map<String, Any>
            if (technicalScores != null) {
                technicalScores.values.forEach { value ->
                    val score = (value as? Number)?.toInt() ?: 0
                    allScores.add(score)
                }
            }

            // Get non-technical scores
            val nonTechnicalScores = document.get("nonTechnical") as? Map<String, Any>
            if (nonTechnicalScores != null) {
                nonTechnicalScores.values.forEach { value ->
                    val score = (value as? Number)?.toInt() ?: 0
                    allScores.add(score)
                }
            }

            // Calculate average if we have any scores
            if (allScores.isNotEmpty()) {
                val avgScore = allScores.average()
                val grade = getLetterGrade(avgScore.toInt())

                tvNilaiRataRata.text = "%.1f".format(avgScore)
                tvPredikat.text = grade

                Log.d(TAG, "Calculated average score: $avgScore, Grade: $grade")
            } else {
                Log.w(TAG, "No scores available to calculate average")
                loadDefaultValues()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating average from scores", e)
            loadDefaultValues()
        }
    }

    private fun loadDefaultValues() {
        // Calculate and display the average score
        val avgScore = 0.0
        tvNilaiRataRata.text = avgScore.toString()
        tvPredikat.text = "N/A"

        // Load empty lists
        rvNilaiTeknis.adapter = NilaiAdapterGuru(emptyList())
        rvNilaiNonTeknis.adapter = NilaiAdapterGuru(emptyList())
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

    private fun showLoading(isLoading: Boolean) {
        progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
