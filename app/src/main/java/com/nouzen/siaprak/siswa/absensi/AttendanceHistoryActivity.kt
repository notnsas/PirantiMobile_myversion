package com.nouzen.siaprak.siswa.attendance

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.R
import java.text.SimpleDateFormat
import java.util.*

class AttendanceHistoryActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: AttendanceAdapter
    private val attendanceList = mutableListOf<AttendanceItem>()

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_attendance_history)

        // Set up toolbar
        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = "Riwayat Kehadiran"

        toolbar.setNavigationOnClickListener {
            onBackPressed()
        }

        // Set up recycler view
        recyclerView = findViewById(R.id.rv_attendance_history)
        recyclerView.layoutManager = LinearLayoutManager(this)

        adapter = AttendanceAdapter(attendanceList)
        recyclerView.adapter = adapter

        // Load attendance data
        loadAttendanceHistory()
    }

    private fun loadAttendanceHistory() {
        val currentUser = auth.currentUser ?: return

        db.collection("attendance")
            .whereEqualTo("studentId", currentUser.uid)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                attendanceList.clear()

                for (document in documents) {
                    val timestamp = document.getTimestamp("timestamp")
                    val dudiName = document.getString("dudiName") ?: "Unknown"
                    val status = document.getString("status") ?: "hadir"

                    if (timestamp != null) {
                        attendanceList.add(
                            AttendanceItem(
                                timestamp = timestamp,
                                location = dudiName,
                                status = status
                            )
                        )
                    }
                }

                adapter.notifyDataSetChanged()

                // Show empty message if no attendance records
                findViewById<TextView>(R.id.tv_empty_history).visibility =
                    if (attendanceList.isEmpty()) View.VISIBLE else View.GONE
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Gagal memuat riwayat: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    // Attendance item data class
    data class AttendanceItem(
        val timestamp: Timestamp,
        val location: String,
        val status: String
    )

    // Adapter for attendance history
    inner class AttendanceAdapter(private val items: List<AttendanceItem>) :
        RecyclerView.Adapter<AttendanceAdapter.ViewHolder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_attendance_history, parent, false)
            return ViewHolder(view)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            holder.bind(item)
        }

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvDate: TextView = itemView.findViewById(R.id.tv_attendance_date)
            private val tvMonth: TextView = itemView.findViewById(R.id.tv_attendance_month)
            private val tvLocation: TextView = itemView.findViewById(R.id.tv_attendance_location)
            private val tvTime: TextView = itemView.findViewById(R.id.tv_attendance_time)
            private val tvStatus: TextView = itemView.findViewById(R.id.tv_attendance_status)

            fun bind(item: AttendanceItem) {
                // Format date for the calendar display
                val dateFormat = SimpleDateFormat("dd", Locale("id", "ID"))
                val monthFormat = SimpleDateFormat("MMM", Locale("id", "ID"))
                val timeFormat = SimpleDateFormat("HH:mm", Locale("id", "ID"))

                val date = item.timestamp.toDate()

                tvDate.text = dateFormat.format(date)
                tvMonth.text = monthFormat.format(date).uppercase()
                tvLocation.text = item.location
                tvTime.text = timeFormat.format(date)

                // Set status with appropriate styling
                tvStatus.text = when (item.status.lowercase()) {
                    "hadir" -> "Hadir"
                    "izin" -> "Izin"
                    else -> "Tidak Hadir"
                }

                val statusColor = when (item.status.lowercase()) {
                    "hadir" -> R.color.attendance_present
                    "izin" -> R.color.attendance_excused
                    else -> R.color.attendance_sick
                }

                tvStatus.setTextColor(itemView.context.getColor(statusColor))
            }
        }
    }
}