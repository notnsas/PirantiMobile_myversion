package com.nouzen.siaprak.siswa.beranda

import android.content.Context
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

class NilaiDetailActivity : AppCompatActivity() {

    private lateinit var rvNilaiTeknis: RecyclerView
    private lateinit var rvNilaiNonTeknis: RecyclerView
    private lateinit var tvTempatPKLDetail: TextView
    private lateinit var tvNilaiRataRata: TextView
    private lateinit var tvPredikat: TextView
    private lateinit var progressBar: ProgressBar

    // Add Firestore instance
    private val db = FirebaseFirestore.getInstance()

    companion object {
        private const val TAG = "NilaiDetailActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_nilai_detail)

        // Setup ActionBar
        supportActionBar?.apply {
            title = "Detail Penilaian"
            setDisplayHomeAsUpEnabled(true)
            setDisplayShowHomeEnabled(true)
        }

        initViews()

        // Get currently logged in student's ID from SharedPreferences
        val sharedPref = getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val userId = sharedPref.getString("userId", "")

        if (userId.isNullOrEmpty()) {
            Toast.makeText(this, "Sesi tidak ditemukan, silakan login kembali", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "User ID not found in SharedPreferences")
            finish()
            return
        }

        Log.d(TAG, "Loading data for student ID: $userId")

        // Load data from Firestore for the current user
        fetchDudiNameFromFirestore(userId)
        loadNilaiDataFromFirestore(userId)
    }

    private fun initViews() {
        rvNilaiTeknis = findViewById(R.id.rvNilaiTeknis)
        rvNilaiNonTeknis = findViewById(R.id.rvNilaiNonTeknis)
        tvTempatPKLDetail = findViewById(R.id.tvTempatPKLDetail)
        tvNilaiRataRata = findViewById(R.id.tvNilaiRataRata)
        tvPredikat = findViewById(R.id.tvPredikat)
        progressBar = findViewById(R.id.progressBar)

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
                        if (technicalScores != null) {
                            val nilaiTeknisList = technicalScores.map { (key, value) ->
                                val score = (value as? Number)?.toInt() ?: 0
                                val letterGrade = getLetterGrade(score)
                                NilaiItem(key, score, letterGrade)
                            }
                            rvNilaiTeknis.adapter = NilaiAdapter(nilaiTeknisList)
                            Log.d(TAG, "Technical scores loaded: ${nilaiTeknisList.size} items")
                        }

                        // Get non-technical scores
                        val nonTechnicalScores = document.get("nonTechnical") as? Map<String, Any>
                        if (nonTechnicalScores != null) {
                            val nilaiNonTeknisList = nonTechnicalScores.map { (key, value) ->
                                val score = (value as? Number)?.toInt() ?: 0
                                val letterGrade = getLetterGrade(score)
                                NilaiItem(key, score, letterGrade)
                            }
                            rvNilaiNonTeknis.adapter = NilaiAdapter(nilaiNonTeknisList)
                            Log.d(TAG, "Non-technical scores loaded: ${nilaiNonTeknisList.size} items")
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
        rvNilaiTeknis.adapter = NilaiAdapter(emptyList())
        rvNilaiNonTeknis.adapter = NilaiAdapter(emptyList())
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