package com.nouzen.siaprak.dudi.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScoreHistory(
    val technical: Map<String, Int>,
    val nonTechnical: Map<String, Int>,
    val average: Double,
    val grade: String,
    val timestamp: Date
)

class HistoryAdapter(private val histories: List<ScoreHistory>) :
    RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    class HistoryViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvDate: TextView = itemView.findViewById(R.id.tvHistoryDate)
        val tvAverage: TextView = itemView.findViewById(R.id.tvHistoryAverage)
        val tvGrade: TextView = itemView.findViewById(R.id.tvHistoryGrade)
        val tvTechnicalScores: TextView = itemView.findViewById(R.id.tvHistoryTechnical)
        val tvNonTechnicalScores: TextView = itemView.findViewById(R.id.tvHistoryNonTechnical)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_history_nilai, parent, false)
        return HistoryViewHolder(view)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        val history = histories[position]
        val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

        // Set date
        val formattedDate = if (history.timestamp != null) {
            dateFormat.format(history.timestamp)
        } else {
            "Data tidak tersedia"
        }
        holder.tvDate.text = formattedDate

        // Set average and grade
        holder.tvAverage.text = "Rata-rata: %.1f".format(history.average)
        holder.tvGrade.text = "Predikat: ${history.grade}"

        // Format technical scores
        val technicalText = StringBuilder()
        history.technical.forEach { (subject, score) ->
            technicalText.append("• $subject: $score\n")
        }
        holder.tvTechnicalScores.text = technicalText.toString().trim()

        // Format non-technical scores
        val nonTechnicalText = StringBuilder()
        history.nonTechnical.forEach { (criteria, score) ->
            nonTechnicalText.append("• $criteria: $score\n")
        }
        holder.tvNonTechnicalScores.text = nonTechnicalText.toString().trim()
    }

    override fun getItemCount(): Int = histories.size
}