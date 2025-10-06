package com.nouzen.siaprak.dudi.fragment.Home

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R

class StudentAdapter(private val studentList: List<Student>) :
    RecyclerView.Adapter<StudentAdapter.StudentViewHolder>() {

    class StudentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvName: TextView = itemView.findViewById(R.id.tvStudentName)
        val tvEmail: TextView = itemView.findViewById(R.id.tvStudentPKL)
        val tvClass: TextView = itemView.findViewById(R.id.tvStudentClass)
        val tvJurusan: TextView = itemView.findViewById(R.id.tvStudentJurusan)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StudentViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student, parent, false)
        return StudentViewHolder(view)
    }

    override fun onBindViewHolder(holder: StudentViewHolder, position: Int) {
        val student = studentList[position]

        holder.tvName.text = student.name
        holder.tvEmail.text = student.email
        holder.tvClass.text = student.class_
        holder.tvJurusan.text = student.jurusan

        // You can add click listeners or more UI logic here
        holder.itemView.setOnClickListener {
            // Navigate to student detail or other actions
            // This will be implemented in future updates
        }
    }

    override fun getItemCount(): Int = studentList.size
}