package com.nouzen.siaprak.dudi.fragment

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R
import com.nouzen.siaprak.dudi.adapter.HistoryAdapter
import com.nouzen.siaprak.dudi.adapter.ScoreHistory
import java.util.Date
import com.google.firebase.Timestamp

class InputNilaiFragment : Fragment() {
    private val TAG = "InputNilaiFragment"

    // Firebase instance
    private val db = FirebaseFirestore.getInstance()

    // Student information fields
    private lateinit var etStudentName: TextInputEditText
    private lateinit var tvStudentId: TextView
    private lateinit var tvStudentClass: TextView
    private lateinit var btnSearchStudent: Button

    // Technical and non-technical containers
    private lateinit var containerNilaiTeknis: LinearLayout
    private lateinit var containerNilaiNonTeknis: LinearLayout
    private lateinit var btnAddTechnicalSubject: Button

    // Summary fields
    private lateinit var tvNilaiAverage: TextView
    private lateinit var tvNilaiGrade: TextView
    private lateinit var btnSubmitNilai: Button

    // Dynamic storage for subject inputs
    private val technicalSubjects = mutableMapOf<String, MutableMap<String, View>>()
    private val nonTechnicalSubjects = mutableMapOf<String, MutableMap<String, View>>()

    // Fixed non-technical criteria
    private val nonTechnicalCriteria = listOf(
        "Tanggung Jawab",
        "Disiplin",
        "Kreativitas",
        "Motivasi Kerja",
        "Kemampuan Komunikasi"
    )

    // User session data
    private var currentDudiId: String = ""
    private var currentDudiName: String = ""
    private var currentDudiEmail: String = ""

    // Current student data
    private var currentStudentId: String = ""
    private var currentStudentName: String = ""
    private var currentStudentClass: String = ""

    // Tambahkan di bagian variabel instance
    private var currentEditCount = 0
    private val MAX_EDIT_COUNT = 2 // Maksimal edit yang diizinkan


    // Untuk history view
    private lateinit var cardHistory: com.google.android.material.card.MaterialCardView
    private lateinit var rvHistoryNilai: androidx.recyclerview.widget.RecyclerView
    private lateinit var tvEditCount: TextView
    private val historyList = mutableListOf<ScoreHistory>()
    private lateinit var historyAdapter: HistoryAdapter

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_input_nilai, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize views
        initializeViews(view)

        // Set up listeners
        setupListeners()

        // Get user session data
        getUserSessionData()

        // Add initial empty subject rows
        addInitialEmptySubjectRows()
    }

    private fun initializeViews(view: View) {
        // Student information
        etStudentName = view.findViewById(R.id.etStudentName)
        tvStudentId = view.findViewById(R.id.tvStudentId)
        tvStudentClass = view.findViewById(R.id.tvStudentClass)
        btnSearchStudent = view.findViewById(R.id.btnSearchStudent)

        // Technical and non-technical containers
        containerNilaiTeknis = view.findViewById(R.id.containerNilaiTeknis)
        containerNilaiNonTeknis = view.findViewById(R.id.containerNilaiNonTeknis)
        btnAddTechnicalSubject = view.findViewById(R.id.btnAddTechnicalSubject)

        // Summary fields
        tvNilaiAverage = view.findViewById(R.id.tvNilaiAverage)
        tvNilaiGrade = view.findViewById(R.id.tvNilaiGrade)
        btnSubmitNilai = view.findViewById(R.id.btnSubmitNilai)

        // History views
        cardHistory = view.findViewById(R.id.cardHistory)
        rvHistoryNilai = view.findViewById(R.id.rvHistoryNilai)
        tvEditCount = view.findViewById(R.id.tvEditCount)

        rvHistoryNilai.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        historyAdapter = HistoryAdapter(historyList)
        rvHistoryNilai.adapter = historyAdapter
    }

    private fun setupListeners() {
        // Search student button
        btnSearchStudent.setOnClickListener {
            val studentName = etStudentName.text.toString().trim()
            if (studentName.isNotEmpty()) {
                searchStudentByName(studentName)
            } else {
                Toast.makeText(requireContext(), "Masukkan Nama Siswa terlebih dahulu", Toast.LENGTH_SHORT).show()
            }
        }

        // Submit nilai button
        btnSubmitNilai.setOnClickListener {
            if (validateInputs()) {
                saveNilaiToFirestore()
            }
        }

        // Add technical subject button
        btnAddTechnicalSubject.setOnClickListener {
            addTechnicalSubjectRow(containerNilaiTeknis, technicalSubjects)
        }
    }

    private fun addInitialEmptySubjectRows() {
        // Add one empty technical subject row
        addTechnicalSubjectRow(containerNilaiTeknis, technicalSubjects)

        // Add fixed non-technical criteria rows
        addFixedNonTechnicalRows()
    }

    // Replace the current addTechnicalSubjectRow method with this fixed version
// Make sure you only have one implementation of this method
    private fun addTechnicalSubjectRow(
        container: LinearLayout,
        subjectsMap: MutableMap<String, MutableMap<String, View>>,
        initialSubjectName: String = "",
        initialScore: String = ""
    ) {
        val rowId = System.currentTimeMillis().toString()
        val viewMap = mutableMapOf<String, View>()

        // Inflate layout
        val inflater = LayoutInflater.from(requireContext())
        val subjectView = inflater.inflate(R.layout.item_subject_nilai, container, false)

        // Get references to components
        val layoutSubjectName = subjectView.findViewById<TextInputLayout>(R.id.layoutSubjectName)
        val etSubjectName = subjectView.findViewById<TextInputEditText>(R.id.etSubjectName)
        val etScore = subjectView.findViewById<TextInputEditText>(R.id.etSubjectValue)
        val tvError = subjectView.findViewById<TextView>(R.id.tvSubjectError)

        // Set initial values if provided
        etSubjectName.setText(initialSubjectName)
        etScore.setText(initialScore)

        // Store component references in viewMap
        viewMap["subjectName"] = etSubjectName
        viewMap["score"] = etScore
        viewMap["error"] = tvError

        // Add text watcher for score validation
        etScore.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val scoreText = s.toString().trim()
                if (scoreText.isNotEmpty()) {
                    val score = scoreText.toIntOrNull()
                    if (score == null || score < 0 || score > 100) {
                        tvError.visibility = View.VISIBLE
                    } else {
                        tvError.visibility = View.GONE
                        calculateAverageScore()
                    }
                } else {
                    tvError.visibility = View.GONE
                }
            }
        })

        // Add delete button programmatically
        val btnDelete = ImageButton(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.CENTER_VERTICAL
                marginStart = resources.getDimensionPixelSize(R.dimen.spacing_small)
            }
            setImageDrawable(ContextCompat.getDrawable(requireContext(), android.R.drawable.ic_menu_delete))
            background = null
            contentDescription = "Hapus"

            setOnClickListener {
                subjectsMap.remove(rowId)
                container.removeView(subjectView)
                calculateAverageScore()
            }
        }

        // Add delete button to layout
        val horizontalLayout = subjectView.findViewById<LinearLayout>(R.id.layoutSubjectRow)
        horizontalLayout.addView(btnDelete)

        viewMap["deleteButton"] = btnDelete

        // Add view to container
        container.addView(subjectView)

        // Store view in subjectsMap
        subjectsMap[rowId] = viewMap
    }

    // Remove any duplicate or conflicting addNonTechnicalRow methods and use this one
    private fun addNonTechnicalRow(
        criteriaName: String,
        initialScore: String = ""
    ) {
        val rowId = criteriaName
        val viewMap = mutableMapOf<String, View>()

        // Create layout for a subject row
        val rowLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = resources.getDimensionPixelSize(R.dimen.spacing_medium)
            }
        }

        // Create horizontal layout for subject name and score
        val subjectRow = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Create fixed criteria text view
        val tvCriteria = TextView(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginEnd = resources.getDimensionPixelSize(R.dimen.spacing_small)
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            text = criteriaName
            textSize = 16f
        }

        viewMap["subjectName"] = tvCriteria

        // Create score input
        val scoreLayout = TextInputLayout(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                resources.getDimensionPixelSize(R.dimen.score_input_width),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            hint = "Nilai"
        }

        val etScore = TextInputEditText(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            maxEms = 3
            setText(initialScore)

            // Add text watcher to recalculate average when score changes
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    calculateAverageScore()
                }
            })
        }

        scoreLayout.addView(etScore)
        viewMap["score"] = etScore

        // Add views to the row
        subjectRow.addView(tvCriteria)
        subjectRow.addView(scoreLayout)

        // Add the row to the container
        rowLayout.addView(subjectRow)
        containerNilaiNonTeknis.addView(rowLayout)

        // Add divider
        val divider = View(requireContext()).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                resources.getDimensionPixelSize(R.dimen.divider_height)
            ).apply {
                topMargin = resources.getDimensionPixelSize(R.dimen.spacing_small)
                bottomMargin = resources.getDimensionPixelSize(R.dimen.spacing_small)
            }
            setBackgroundColor(ContextCompat.getColor(requireContext(), android.R.color.darker_gray))
        }
        rowLayout.addView(divider)

        // Store the views
        nonTechnicalSubjects[rowId] = viewMap
    }

    // Simplified addFixedNonTechnicalRows function
// Updated addFixedNonTechnicalRows function to use item_subject_nilai.xml
    private fun addFixedNonTechnicalRows() {
        // Clear existing non-technical subjects
        containerNilaiNonTeknis.removeAllViews()
        nonTechnicalSubjects.clear()

        // Add each fixed non-technical criteria using the same layout as technical subjects
        for (criteria in nonTechnicalCriteria) {
            addNonTechnicalSubjectRow(criteria, "")
        }
    }

    // New method to add non-technical subjects using item_subject_nilai.xml
    private fun addNonTechnicalSubjectRow(
        criteriaName: String,
        initialScore: String = ""
    ) {
        val rowId = criteriaName
        val viewMap = mutableMapOf<String, View>()

        // Inflate layout - using the same layout as technical subjects
        val inflater = LayoutInflater.from(requireContext())
        val subjectView = inflater.inflate(R.layout.item_subject_nilai, containerNilaiNonTeknis, false)

        // Get references to components
        val layoutSubjectName = subjectView.findViewById<TextInputLayout>(R.id.layoutSubjectName)
        val etSubjectName = subjectView.findViewById<TextInputEditText>(R.id.etSubjectName)
        val etScore = subjectView.findViewById<TextInputEditText>(R.id.etSubjectValue)
        val tvError = subjectView.findViewById<TextView>(R.id.tvSubjectError)
        val horizontalLayout = subjectView.findViewById<LinearLayout>(R.id.layoutSubjectRow)

        // Set fixed criteria name and make it non-editable
        etSubjectName.setText(criteriaName)
        etSubjectName.isEnabled = false

        // Set initial score value if provided
        etScore.setText(initialScore)

        // Store component references in viewMap
        viewMap["subjectName"] = etSubjectName
        viewMap["score"] = etScore
        viewMap["error"] = tvError

        // Add text watcher for score validation
        etScore.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val scoreText = s.toString().trim()
                if (scoreText.isNotEmpty()) {
                    val score = scoreText.toIntOrNull()
                    if (score == null || score < 0 || score > 100) {
                        tvError.visibility = View.VISIBLE
                    } else {
                        tvError.visibility = View.GONE
                        calculateAverageScore()
                    }
                } else {
                    tvError.visibility = View.GONE
                }
            }
        })

        // We don't need delete button for non-technical criteria
        // Instead, let's remove it from the parent layout if it exists
        if (horizontalLayout.childCount > 2) {
            horizontalLayout.removeViewAt(2)
        }

        // Add view to container
        containerNilaiNonTeknis.addView(subjectView)

        // Store view in nonTechnicalSubjects map
        nonTechnicalSubjects[rowId] = viewMap
    }

    private fun getUserSessionData() {
        // Get user session data from SharedPreferences using the same approach as LoginActivity
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", 0)

        // Check if user is logged in
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)
        if (!isLoggedIn) {
            Log.e(TAG, "User is not logged in")
            Toast.makeText(requireContext(), "Sesi tidak ditemukan, silakan login kembali", Toast.LENGTH_SHORT).show()
            // Redirect to login screen could be implemented here
            return
        }

        // Check if user role is DUDI
        val userRole = sharedPref.getString("userRole", "")
        if (userRole != "DUDI") {
            Log.e(TAG, "User is not a DUDI, role: $userRole")
            Toast.makeText(requireContext(), "Akses ditolak: Hanya DUDI yang dapat mengakses fitur ini", Toast.LENGTH_SHORT).show()
            // Redirect to appropriate screen could be implemented here
            return
        }

        // Get DUDI information
        currentDudiId = sharedPref.getString("userId", "") ?: ""
        currentDudiName = sharedPref.getString("userName", "") ?: ""
        currentDudiEmail = sharedPref.getString("userEmail", "") ?: ""

        if (currentDudiId.isEmpty()) {
            Log.e(TAG, "DUDI ID not found in SharedPreferences")
            Toast.makeText(requireContext(), "Data DUDI tidak ditemukan, silakan login kembali", Toast.LENGTH_SHORT).show()
        }
    }

    private fun searchStudentByName(studentName: String) {
        // Show loading state
        showLoading(true)

        // Reference to the students collection
        db.collection("students")
            .whereEqualTo("name", studentName)
            .whereEqualTo("dudiId", currentDudiId)
            .get()
            .addOnSuccessListener { documents ->
                if (!documents.isEmpty) {
                    // Get the first matching student
                    val document = documents.documents[0]

                    // Get student information
                    currentStudentId = document.id
                    currentStudentName = document.getString("name") ?: "Unknown"
                    currentStudentClass = document.getString("class") ?: "Unknown"

                    // Update UI
                    tvStudentId.text = "ID Siswa: $currentStudentId"
                    tvStudentClass.text = "Kelas: $currentStudentClass"

                    // Check if student already has scores
                    checkExistingScores(currentStudentId)

                    // Load score history
                    loadScoreHistory(currentStudentId)

                    Toast.makeText(requireContext(), "Data siswa ditemukan", Toast.LENGTH_SHORT).show()
                } else {
                    // Student not found
                    resetStudentInfo()
                    Toast.makeText(requireContext(), "Siswa dengan nama tersebut tidak ditemukan di perusahaan Anda", Toast.LENGTH_SHORT).show()
                }
                showLoading(false)
            }
            .addOnFailureListener { e ->
                showLoading(false)
                resetStudentInfo()
                Log.e(TAG, "Error searching for student", e)
                Toast.makeText(requireContext(), "Gagal mencari siswa: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun checkExistingScores(studentId: String) {
        // Check if student already has scores in the "scores" collection
        db.collection("scores").document(studentId)
            .get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    // Get edit count
                    currentEditCount = (document.getLong("editCount") ?: 0).toInt()

                    // Student has existing scores, let's populate the form
                    populateExistingScores(document)

                    // Check if max edits reached
                    if (currentEditCount >= MAX_EDIT_COUNT) {
                        // Disable editing
                        disableEditing()
                        Toast.makeText(requireContext(), "Nilai sudah tidak dapat diedit lagi (batas maksimal $MAX_EDIT_COUNT kali)", Toast.LENGTH_LONG).show()
                    } else {
                        // Enable editing but show warning
                        val editsLeft = MAX_EDIT_COUNT - currentEditCount
                        Toast.makeText(requireContext(), "Anda masih dapat mengedit nilai ini $editsLeft kali lagi", Toast.LENGTH_LONG).show()
                    }
                } else {
                    // No existing scores, reset all inputs and enable editing
                    resetAllInputs()
                    enableEditing()
                    currentEditCount = 0
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error checking existing scores", e)
                resetAllInputs()
                enableEditing()
            }
    }

    private fun disableEditing() {
        // Disable add subject button
        btnAddTechnicalSubject.isEnabled = false

        // Disable all technical subject inputs
        for ((_, viewMap) in technicalSubjects) {
            val etSubjectName = viewMap["subjectName"] as? TextInputEditText
            val etScore = viewMap["score"] as? TextInputEditText
            val btnDelete = viewMap["deleteButton"] as? ImageButton

            etSubjectName?.isEnabled = false
            etScore?.isEnabled = false
            btnDelete?.isEnabled = false
        }

        // Disable all non-technical subject inputs
        for ((_, viewMap) in nonTechnicalSubjects) {
            val etScore = viewMap["score"] as? TextInputEditText
            etScore?.isEnabled = false
        }

        // Disable submit button
        btnSubmitNilai.isEnabled = false
    }

    private fun enableEditing() {
        // Enable add subject button
        btnAddTechnicalSubject.isEnabled = true

        // Enable all technical subject inputs
        for ((_, viewMap) in technicalSubjects) {
            val etSubjectName = viewMap["subjectName"] as? TextInputEditText
            val etScore = viewMap["score"] as? TextInputEditText
            val btnDelete = viewMap["deleteButton"] as? ImageButton

            etSubjectName?.isEnabled = true
            etScore?.isEnabled = true
            btnDelete?.isEnabled = true
        }

        // Enable all non-technical subject inputs
        for ((_, viewMap) in nonTechnicalSubjects) {
            val etScore = viewMap["score"] as? TextInputEditText
            etScore?.isEnabled = true
        }

        // Enable submit button
        btnSubmitNilai.isEnabled = true
    }

    private fun populateExistingScores(document: com.google.firebase.firestore.DocumentSnapshot) {
        try {
            // Clear existing inputs
            resetAllInputs()

            // Get technical scores
            val technicalScores = document.get("technical") as? Map<String, Any>
            if (technicalScores != null && technicalScores.isNotEmpty()) {
                // Add each technical subject
                for ((subject, score) in technicalScores) {
                    val scoreInt = (score as? Number)?.toInt() ?: 0
                    addTechnicalSubjectRow(containerNilaiTeknis, technicalSubjects, subject, scoreInt.toString())
                }
            }

            // Get non-technical scores
            val nonTechnicalScores = document.get("nonTechnical") as? Map<String, Any>
            if (nonTechnicalScores != null && nonTechnicalScores.isNotEmpty()) {
                // Populate the scores for existing fixed criteria
                for (criteria in nonTechnicalCriteria) {
                    val scoreValue = nonTechnicalScores[criteria]
                    val scoreInt = (scoreValue as? Number)?.toInt() ?: 0

                    // Find and update the score for this criteria
                    val viewMap = nonTechnicalSubjects[criteria]
                    if (viewMap != null) {
                        val etScore = viewMap["score"] as? TextInputEditText
                        etScore?.setText(scoreInt.toString())
                    }
                }
            }

            // Calculate average score
            calculateAverageScore()

            Toast.makeText(requireContext(), "Data nilai berhasil dimuat", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "Error populating existing scores", e)
            Toast.makeText(requireContext(), "Terjadi kesalahan saat memuat data nilai", Toast.LENGTH_SHORT).show()
            resetAllInputs()
        }
    }

    private fun resetStudentInfo() {
        currentStudentId = ""
        currentStudentName = ""
        currentStudentClass = ""
        currentEditCount = 0

        tvStudentId.text = "ID Siswa: -"
        tvStudentClass.text = "Kelas: -"
        tvEditCount.text = "Jumlah Edit: 0/$MAX_EDIT_COUNT"

        resetAllInputs()

        // Clear history
        historyList.clear()
        historyAdapter.notifyDataSetChanged()
        cardHistory.visibility = View.GONE
    }

    private fun resetAllInputs() {
        // Clear technical subjects
        containerNilaiTeknis.removeAllViews()
        technicalSubjects.clear()

        // Add initial empty technical row
        addTechnicalSubjectRow(containerNilaiTeknis, technicalSubjects)

        // Reset non-technical rows
        addFixedNonTechnicalRows()

        // Reset summary
        tvNilaiAverage.text = "Nilai Rata-rata: -"
        tvNilaiGrade.text = "Predikat: -"
    }

    private fun validateInputs(): Boolean {
        // Check if student is selected
        if (currentStudentId.isEmpty()) {
            Toast.makeText(requireContext(), "Pilih siswa terlebih dahulu", Toast.LENGTH_SHORT).show()
            return false
        }

        // Check if there are any technical subjects
        if (technicalSubjects.isEmpty()) {
            Toast.makeText(requireContext(), "Tambahkan setidaknya satu materi penilaian teknis", Toast.LENGTH_SHORT).show()
            return false
        }

        // Validate technical subjects
        for ((rowId, viewMap) in technicalSubjects) {
            val etSubjectName = viewMap["subjectName"] as? TextInputEditText
            val etScore = viewMap["score"] as? TextInputEditText
            val tvError = viewMap["error"] as? TextView

            val subjectName = etSubjectName?.text.toString().trim()
            val scoreText = etScore?.text.toString().trim()

            if (subjectName.isEmpty()) {
                Toast.makeText(requireContext(), "Nama materi teknis tidak boleh kosong", Toast.LENGTH_SHORT).show()
                return false
            }

            if (scoreText.isEmpty()) {
                Toast.makeText(requireContext(), "Nilai untuk '$subjectName' harus diisi", Toast.LENGTH_SHORT).show()
                return false
            }

            val score = scoreText.toIntOrNull()
            if (score == null || score < 0 || score > 100) {
                tvError?.visibility = View.VISIBLE
                Toast.makeText(requireContext(), "Nilai untuk '$subjectName' harus berupa angka antara 0-100", Toast.LENGTH_SHORT).show()
                return false
            }
        }

        // Validate non-technical subjects
        for ((rowId, viewMap) in nonTechnicalSubjects) {
            val etSubjectName = viewMap["subjectName"] as? TextInputEditText
            val etScore = viewMap["score"] as? TextInputEditText
            val tvError = viewMap["error"] as? TextView

            val subjectName = etSubjectName?.text.toString().trim()
            val scoreText = etScore?.text.toString().trim()

            if (scoreText.isEmpty()) {
                Toast.makeText(requireContext(), "Nilai untuk '$subjectName' harus diisi", Toast.LENGTH_SHORT).show()
                return false
            }

            val score = scoreText.toIntOrNull()
            if (score == null || score < 0 || score > 100) {
                tvError?.visibility = View.VISIBLE
                Toast.makeText(requireContext(), "Nilai untuk '$subjectName' harus berupa angka antara 0-100", Toast.LENGTH_SHORT).show()
                return false
            }
        }

        return true
    }

    private fun calculateAverageScore() {
        var totalScore = 0
        var validScoreCount = 0

        // Calculate sum of all technical scores
        for ((_, viewMap) in technicalSubjects) {
            val etScore = viewMap["score"] as? TextInputEditText
            val scoreText = etScore?.text.toString().trim()

            if (scoreText.isNotEmpty()) {
                val score = scoreText.toIntOrNull()
                if (score != null && score >= 0 && score <= 100) {
                    totalScore += score
                    validScoreCount++
                }
            }
        }

        // Calculate sum of all non-technical scores
        for ((_, viewMap) in nonTechnicalSubjects) {
            val etScore = viewMap["score"] as? TextInputEditText
            val scoreText = etScore?.text.toString().trim()

            if (scoreText.isNotEmpty()) {
                val score = scoreText.toIntOrNull()
                if (score != null && score >= 0 && score <= 100) {
                    totalScore += score
                    validScoreCount++
                }
            }
        }

        // Calculate average if there are valid scores
        if (validScoreCount > 0) {
            val avgScore = totalScore.toDouble() / validScoreCount

            // Update UI with average score
            tvNilaiAverage.text = "Nilai Rata-rata: %.1f".format(avgScore)

            // Set the grade based on the average score
            val predikat = when {
                avgScore >= 90 -> "A"
                avgScore >= 80 -> "B"
                avgScore >= 70 -> "C"
                avgScore >= 60 -> "D"
                else -> "E"
            }
            tvNilaiGrade.text = "Predikat: $predikat"
        } else {
            tvNilaiAverage.text = "Nilai Rata-rata: -"
            tvNilaiGrade.text = "Predikat: -"
        }
    }

    private fun saveNilaiToFirestore() {
        // Show loading state
        showLoading(true)

        try {
            // Create maps for technical and non-technical scores
            val technicalScoresMap = mutableMapOf<String, Int>()
            val nonTechnicalScoresMap = mutableMapOf<String, Int>()

            // Populate technical scores map
            for ((_, viewMap) in technicalSubjects) {
                val etSubjectName = viewMap["subjectName"] as? TextInputEditText
                val etScore = viewMap["score"] as? TextInputEditText

                val subjectName = etSubjectName?.text.toString().trim()
                val scoreText = etScore?.text.toString().trim()

                if (subjectName.isNotEmpty() && scoreText.isNotEmpty()) {
                    val score = scoreText.toIntOrNull() ?: 0
                    technicalScoresMap[subjectName] = score
                }
            }

            // Populate non-technical scores map
            for ((criteria, viewMap) in nonTechnicalSubjects) {
                val etScore = viewMap["score"] as? TextInputEditText
                val scoreText = etScore?.text.toString().trim()

                if (scoreText.isNotEmpty()) {
                    val score = scoreText.toIntOrNull() ?: 0
                    nonTechnicalScoresMap[criteria] = score
                }
            }

            // Calculate average score
            val allScores = technicalScoresMap.values + nonTechnicalScoresMap.values
            val avgScore = if (allScores.isNotEmpty()) allScores.average() else 0.0

            // Determine grade
            val predikat = when {
                avgScore >= 90 -> "A"
                avgScore >= 80 -> "B"
                avgScore >= 70 -> "C"
                avgScore >= 60 -> "D"
                else -> "E"
            }

            // Create history entry
            val historyEntry = mapOf(
                "technical" to technicalScoresMap,
                "nonTechnical" to nonTechnicalScoresMap,
                "average" to avgScore,
                "grade" to predikat,
                "timestamp" to Timestamp.now()
            )

            // Create document data
            val scoreData = hashMapOf(
                "technical" to technicalScoresMap,
                "nonTechnical" to nonTechnicalScoresMap,
                "average" to avgScore,
                "grade" to predikat,
                "dudiId" to currentDudiId,
                "dudiName" to currentDudiName,
                "updatedAt" to FieldValue.serverTimestamp(),
                "editCount" to FieldValue.increment(1), // Increment edit count
                "history" to FieldValue.arrayUnion(historyEntry) // Add to history array
            )

            // Save to Firestore
            db.collection("scores").document(currentStudentId)
                .set(scoreData, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener {
                    showLoading(false)

                    // Increment local edit count
                    currentEditCount++

                    // Update UI
                    tvEditCount.text = "Jumlah Edit: $currentEditCount/$MAX_EDIT_COUNT"

                    // Check if max edits reached
                    if (currentEditCount >= MAX_EDIT_COUNT) {
                        disableEditing()
                        Toast.makeText(requireContext(), "Nilai berhasil disimpan. Anda tidak dapat mengedit nilai lagi.", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(requireContext(), "Nilai berhasil disimpan", Toast.LENGTH_SHORT).show()
                    }

                    // Reload history
                    loadScoreHistory(currentStudentId)
                }
                .addOnFailureListener { e ->
                    showLoading(false)
                    Log.e(TAG, "Error saving scores", e)
                    Toast.makeText(requireContext(), "Gagal menyimpan nilai: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            showLoading(false)
            Log.e(TAG, "Error saving scores", e)
            Toast.makeText(requireContext(), "Terjadi kesalahan saat menyimpan nilai", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadScoreHistory(studentId: String) {
        // Clear existing history
        historyList.clear()

        db.collection("scores").document(studentId)
            .get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    // Get edit count
                    currentEditCount = (document.getLong("editCount") ?: 0).toInt()
                    tvEditCount.text = "Jumlah Edit: $currentEditCount/$MAX_EDIT_COUNT"

                    // Get history array
                    val historyData = document.get("history") as? List<Map<String, Any>> ?: emptyList()

                    if (historyData.isNotEmpty()) {
                        historyList.clear()

                        for (historyItem in historyData) {
                            try {
                                // Extract technical scores
                                val technical = historyItem["technical"] as? Map<String, Any> ?: emptyMap()
                                val technicalScores = technical.mapValues { (it.value as Number).toInt() }

                                // Extract non-technical scores
                                val nonTechnical = historyItem["nonTechnical"] as? Map<String, Any> ?: emptyMap()
                                val nonTechnicalScores = nonTechnical.mapValues { (it.value as Number).toInt() }

                                // Get average and grade
                                val average = (historyItem["average"] as? Number)?.toDouble() ?: 0.0
                                val grade = historyItem["grade"] as? String ?: "-"

                                // Get timestamp
                                val timestamp = (historyItem["timestamp"] as? com.google.firebase.Timestamp)?.toDate() ?: Date()

                                // Create history object
                                val scoreHistory = ScoreHistory(
                                    technical = technicalScores,
                                    nonTechnical = nonTechnicalScores,
                                    average = average,
                                    grade = grade,
                                    timestamp = timestamp
                                )

                                historyList.add(scoreHistory)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error parsing history item", e)
                            }
                        }

                        // Sort history by timestamp (newest first)
                        historyList.sortByDescending { it.timestamp }

                        // Update adapter
                        historyAdapter.notifyDataSetChanged()

                        // Show history card
                        cardHistory.visibility = View.VISIBLE
                    } else {
                        // Hide history card if no history
                        cardHistory.visibility = View.GONE
                    }
                } else {
                    // Hide history card if no document
                    cardHistory.visibility = View.GONE
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error loading score history", e)
                cardHistory.visibility = View.GONE
            }
    }


    private fun showLoading(isLoading: Boolean) {
        // Implement loading state
        // This could be a ProgressBar or some other loading indicator
        // For simplicity, we're just using Toast in this example
        if (isLoading) {
            Toast.makeText(requireContext(), "Memproses...", Toast.LENGTH_SHORT).show()
        }
    }

}