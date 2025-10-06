package com.nouzen.siaprak.guru.fragment

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R
import com.nouzen.siaprak.guru.fragment.bimbingan.Student
import com.nouzen.siaprak.guru.fragment.bimbingan.StudentAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


class SiswaBimbinganFragment : Fragment() {

    private val TAG = "SiswaBimbinganFragment"

    private lateinit var recyclerView: RecyclerView
    private lateinit var searchEditText: EditText
    private lateinit var emptyStateView: LinearLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var titleTextView: TextView

    private lateinit var studentAdapter: StudentAdapter
    private var studentList = mutableListOf<Student>()
    private var filteredStudentList = mutableListOf<Student>()

    // Add search debounce functionality
    private var searchJob: Job? = null
    private val searchDebounceTime = 300L // milliseconds

    private val db = FirebaseFirestore.getInstance()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_siswa_bimbingan, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize views
        recyclerView = view.findViewById(R.id.rv_students)
        searchEditText = view.findViewById(R.id.et_search_student)
        emptyStateView = view.findViewById(R.id.empty_state)
        progressBar = view.findViewById(R.id.progress_bar)
        titleTextView = view.findViewById(R.id.tv_guidance_title)

        // Setup RecyclerView and adapter
        studentAdapter = StudentAdapter(filteredStudentList)
        recyclerView.adapter = studentAdapter

        // Setup search functionality
        setupSearch()

        // Fetch students data
        fetchStudents()
    }

    private fun setupSearch() {
        searchEditText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                // Not needed
            }

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                // Cancel previous search job if exists
                searchJob?.cancel()

                // Create new search job with debounce
                searchJob = CoroutineScope(Dispatchers.Main).launch {
                    delay(searchDebounceTime) // Debounce typing
                    filterStudents(s.toString())
                }
            }

            override fun afterTextChanged(s: Editable?) {
                // Not needed
            }
        })
    }

    private fun filterStudents(query: String) {
        filteredStudentList.clear()

        if (query.isEmpty()) {
            filteredStudentList.addAll(studentList)
        } else {
            val searchQuery = query.lowercase()
            filteredStudentList.addAll(studentList.filter { student ->
                student.name.lowercase().contains(searchQuery) ||
                        student.email.lowercase().contains(searchQuery) ||
                        student.className.lowercase().contains(searchQuery) ||
                        student.major.lowercase().contains(searchQuery) ||
                        student.dudiName.lowercase().contains(searchQuery)
            })
        }

        updateUI()
    }

    private fun fetchStudents() {
        showLoading(true)

        // Get user session from SharedPreferences instead of Firebase Auth
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)
        val userRole = sharedPref.getString("userRole", "")
        val teacherId = sharedPref.getString("userId", "")

        // Check if user is logged in and is a teacher
        if (!isLoggedIn || userRole != "Guru" || teacherId.isNullOrEmpty()) {
            Log.e(TAG, "User not logged in as teacher or session invalid")
            Toast.makeText(context, "Anda harus login sebagai guru terlebih dahulu", Toast.LENGTH_SHORT).show()
            showLoading(false)
            return
        }

        Log.d(TAG, "Fetching students for teacherId: $teacherId")

        // Verify teacher exists in teachers collection first
        db.collection("teachers")
            .document(teacherId)
            .get()
            .addOnSuccessListener { teacherDoc ->
                if (teacherDoc.exists()) {
                    val teacherName = teacherDoc.getString("name") ?: "Unknown Teacher"
                    Log.d(TAG, "Teacher verified: $teacherName")

                    // Proceed to fetch students for this teacher
                    fetchStudentsForTeacher(teacherId)
                } else {
                    Log.e(TAG, "Teacher document not found for ID: $teacherId")
                    Toast.makeText(context, "Data guru tidak ditemukan", Toast.LENGTH_SHORT).show()
                    showLoading(false)
                }
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Error verifying teacher: ${exception.message}")
                Toast.makeText(context, "Gagal memverifikasi data guru", Toast.LENGTH_SHORT).show()
                showLoading(false)
            }
    }

    private fun fetchStudentsForTeacher(teacherId: String) {
        // Query students collection where teacherId matches current logged in teacher
        db.collection("students")
            .whereEqualTo("teacherId", teacherId)
            .get()
            .addOnSuccessListener { documents ->
                studentList.clear()

                Log.d(TAG, "Total students found for teacher $teacherId: ${documents.size()}")

                for (document in documents) {
                    try {
                        val student = Student(
                            id = document.id,
                            name = document.getString("name") ?: "",
                            email = document.getString("email") ?: "",
                            className = document.getString("class") ?: "",
                            major = document.getString("jurusan") ?: "",
                            teacherId = document.getString("teacherId") ?: "",
                            teacherName = document.getString("teacherName") ?: "",
                            dudiId = document.getString("dudiId") ?: "",
                            dudiName = document.getString("dudiName") ?: "",
                            password = document.getString("password") ?: ""
                        )
                        studentList.add(student)
                        Log.d(TAG, "Added student: ${student.name}, Class: ${student.className}, Major: ${student.major}")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing student data for document ${document.id}: ${e.message}")
                    }
                }

                // Update filtered list with all students
                filteredStudentList.clear()
                filteredStudentList.addAll(studentList)

                // Update UI
                updateUI()
                showLoading(false)

                Log.d(TAG, "Successfully loaded ${studentList.size} students")

                // Show appropriate message if no students found
                if (studentList.isEmpty()) {
                    Toast.makeText(context, "Tidak ada siswa bimbingan ditemukan", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { exception ->
                Log.e(TAG, "Error fetching students: ${exception.message}")
                Toast.makeText(context, "Gagal memuat data siswa: ${exception.message}", Toast.LENGTH_SHORT).show()
                showLoading(false)
            }
    }

    private fun updateUI() {
        studentAdapter.notifyDataSetChanged()

        if (filteredStudentList.isEmpty()) {
            recyclerView.visibility = View.GONE
            emptyStateView.visibility = View.VISIBLE
        } else {
            recyclerView.visibility = View.VISIBLE
            emptyStateView.visibility = View.GONE
        }

        // Update title with count
        titleTextView.text = "Siswa Bimbingan (${filteredStudentList.size})"
    }

    private fun showLoading(isLoading: Boolean) {
        if (isLoading) {
            progressBar.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
            emptyStateView.visibility = View.GONE
        } else {
            progressBar.visibility = View.GONE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Cancel any pending search job to prevent memory leaks
        searchJob?.cancel()
    }
}