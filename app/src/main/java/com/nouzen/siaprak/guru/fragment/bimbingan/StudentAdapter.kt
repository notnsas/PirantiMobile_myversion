package com.nouzen.siaprak.guru.fragment.bimbingan

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R

class StudentAdapter(
    private val students: List<Student>
) : RecyclerView.Adapter<StudentAdapter.StudentViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StudentViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student, parent, false)
        return StudentViewHolder(view)
    }

    override fun onBindViewHolder(holder: StudentViewHolder, position: Int) {
        val student = students[position]
        holder.bind(student)
    }

    override fun getItemCount(): Int = students.size

    inner class StudentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val nameTextView: TextView = itemView.findViewById(R.id.tvStudentName)
        private val emailTextView: TextView = itemView.findViewById(R.id.tvStudentPKL)
        private val classTextView: TextView = itemView.findViewById(R.id.tvStudentClass)
        private val majorTextView: TextView = itemView.findViewById(R.id.tvStudentJurusan)

        fun bind(student: Student) {
            // Set data ke view
            nameTextView.text = student.name
            emailTextView.text = student.dudiName
            classTextView.text = student.className
            majorTextView.text = student.major

            // Tambahkan info DU/DI jika ada
            if (student.dudiName.isNotEmpty()) {
                emailTextView.text = student.dudiName
            } else {
                emailTextView.text = "Belum ada DU/DI"
            }

            // Set click listener untuk navigasi ke StudentDetailActivity
            itemView.setOnClickListener {
                val intent = Intent(itemView.context, StudentDetailActivity::class.java)
                // Pastikan student.id tidak null atau kosong
                intent.putExtra("STUDENT_ID", student.id)
                intent.putExtra("STUDENT_NAME", student.name)
                intent.putExtra("STUDENT_CLASS", student.className)
                intent.putExtra("STUDENT_MAJOR", student.major)
                intent.putExtra("STUDENT_DUDI", student.dudiName)

                // Log untuk debugging
                println("Sending student ID to detail: ${student.id}")

                // Memulai activity
                itemView.context.startActivity(intent)
            }
        }
    }
}