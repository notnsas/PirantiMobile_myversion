package com.nouzen.siaprak.siswa.laporan

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import java.text.SimpleDateFormat
import java.util.Locale

class RevisionNoteSiswaAdapter(private val notes: List<RevisionNoteSiswa>) :
    RecyclerView.Adapter<RevisionNoteSiswaAdapter.ViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_revision_note, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val note = notes[position]
        holder.bind(note)
    }

    override fun getItemCount(): Int = notes.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvNoteText: TextView = itemView.findViewById(R.id.tvNoteText)
        private val tvPageNumber: TextView = itemView.findViewById(R.id.tvPageNumber)
        private val tvReviewerName: TextView = itemView.findViewById(R.id.tvReviewerName)
        private val tvTimestamp: TextView = itemView.findViewById(R.id.tvTimestamp)

        fun bind(note: RevisionNoteSiswa) {
            tvNoteText.text = note.text
            tvPageNumber.text = if (note.pageNumber > 0) "Hal ${note.pageNumber}" else ""
            tvPageNumber.visibility = if (note.pageNumber > 0) View.VISIBLE else View.GONE
            tvReviewerName.text = note.reviewerName
            val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
            tvTimestamp.text = dateFormat.format(note.timestamp)
        }
    }
}