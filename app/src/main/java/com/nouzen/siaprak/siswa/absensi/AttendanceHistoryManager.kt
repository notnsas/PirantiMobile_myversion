package com.nouzen.siaprak.siswa.absensi

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.R
import java.text.SimpleDateFormat
import java.util.*

class AttendanceHistoryManager (private val context: Context) {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    fun getLastAttendance(callback: (String?, String?) -> Unit) {
        val currentUser = auth.currentUser ?: return

        db.collection("attendance")
            .whereEqualTo("studentId", currentUser.uid)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(1)
            .get()
            .addOnSuccessListener { documents ->
                if (documents.isEmpty) {
                    callback(null, null)
                    return@addOnSuccessListener
                }

                val lastAttendance = documents.documents[0]
                val timestamp = lastAttendance.getTimestamp("timestamp")
                val dudiName = lastAttendance.getString("dudiName")

                val dateFormat = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale("id", "ID"))
                val formattedDate = timestamp?.let { dateFormat.format(it.toDate()) }

                callback(formattedDate, dudiName)
            }
            .addOnFailureListener {
                callback(null, null)
            }
    }

    fun getAllAttendanceHistory(callback: (List<AttendanceRecord>) -> Unit) {
        val currentUser = auth.currentUser ?: return

        db.collection("attendance")
            .whereEqualTo("studentId", currentUser.uid)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                val attendanceList = mutableListOf<AttendanceRecord>()

                for (document in documents) {
                    val timestamp = document.getTimestamp("timestamp") ?: continue
                    val dudiName = document.getString("dudiName") ?: continue
                    val location = document.getString("location") ?: continue
                    val type = document.getString("type") ?: continue

                    attendanceList.add(
                        AttendanceRecord(
                            id = document.id,
                            timestamp = timestamp,
                            dudiName = dudiName,
                            location = location,
                            type = type
                        )
                    )
                }

                callback(attendanceList)
            }
            .addOnFailureListener {
                callback(emptyList())
            }
    }
}

data class AttendanceRecord(
    val id: String,
    val timestamp: Timestamp,
    val dudiName: String,
    val location: String,
    val type: String
)

class AttendanceAdapter(private val attendanceList: List<AttendanceRecord>) :
    RecyclerView.Adapter<AttendanceAdapter.AttendanceViewHolder>() {

    private val dateFormat = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale("id", "ID"))

    class AttendanceViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvDate: TextView = view.findViewById(R.id.tv_attendance_date)
        val tvLocation: TextView = view.findViewById(R.id.tv_attendance_location)
        val tvType: TextView = view.findViewById(R.id.tv_attendance_type)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AttendanceViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.absensi_item, parent, false)
        return AttendanceViewHolder(view)
    }

    override fun onBindViewHolder(holder: AttendanceViewHolder, position: Int) {
        val attendance = attendanceList[position]
        val formattedDate = dateFormat.format(attendance.timestamp.toDate())

        holder.tvDate.text = formattedDate
        holder.tvLocation.text = attendance.dudiName

        val typeText = when (attendance.type) {
            "check_in" -> "Masuk"
            "check_out" -> "Keluar"
            else -> attendance.type
        }
        holder.tvType.text = typeText
    }

    override fun getItemCount(): Int = attendanceList.size
}