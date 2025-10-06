package com.nouzen.siaprak.dudi.fragment.Home

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R

class StudentListActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvNoStudents: TextView
    private lateinit var adapter: StudentAdapter
    private lateinit var studentList: ArrayList<Student>
    private lateinit var toolbar: Toolbar
    private lateinit var firestore: FirebaseFirestore
    private var dudiId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_student_list)

        // Get DUDI ID from intent
        dudiId = intent.getStringExtra("DUDI_ID") ?: ""
        if (dudiId.isEmpty()) {
            Log.e(TAG, "No DUDI ID provided")
            finish()
            return
        }

        // Initialize Firestore
        firestore = FirebaseFirestore.getInstance()

        // Initialize views
        initViews()

        // Setup RecyclerView
        setupRecyclerView()

        // Load students data
        loadStudents()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.recyclerViewStudents)
        progressBar = findViewById(R.id.progressBar)
        tvNoStudents = findViewById(R.id.tvNoStudents)
        toolbar = findViewById(R.id.toolbarStudent)

        // Setup action bar back button
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Daftar Siswa Prakerin"
    }

    private fun setupRecyclerView() {
        studentList = ArrayList()
        adapter = StudentAdapter(studentList)
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = adapter
    }

    private fun loadStudents() {
        progressBar.visibility = View.VISIBLE

        firestore.collection("students")
            .whereEqualTo("dudiId", dudiId)
            .get()
            .addOnSuccessListener { documents ->
                progressBar.visibility = View.GONE

                if (documents.isEmpty) {
                    tvNoStudents.visibility = View.VISIBLE
                    recyclerView.visibility = View.GONE
                    Log.d(TAG, "No students found for this DUDI")
                } else {
                    tvNoStudents.visibility = View.GONE
                    recyclerView.visibility = View.VISIBLE

                    studentList.clear()
                    for (document in documents) {
                        val student = Student(
                            id = document.id,
                            name = document.getString("name") ?: "Unknown",
                            email = document.getString("email") ?: "",
                            class_ = document.getString("class") ?: "",
                            jurusan = document.getString("jurusan") ?: "",
                            teacherName = document.getString("teacherName") ?: ""
                        )
                        studentList.add(student)
                    }

                    adapter.notifyDataSetChanged()
                    Log.d(TAG, "Loaded ${studentList.size} students")
                }
            }
            .addOnFailureListener { exception ->
                progressBar.visibility = View.GONE
                tvNoStudents.visibility = View.VISIBLE
                tvNoStudents.text = "Error: ${exception.message}"
                recyclerView.visibility = View.GONE
                Log.w(TAG, "Error getting student data", exception)
            }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressed()
        return true
    }

    companion object {
        private const val TAG = "StudentListActivity"
    }
}