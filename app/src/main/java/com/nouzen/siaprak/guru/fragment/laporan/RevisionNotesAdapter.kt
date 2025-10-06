package com.nouzen.siaprak.guru.fragment.laporan

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import java.text.SimpleDateFormat
import java.util.Locale

class RevisionNotesAdapter(private val notes: List<RevisionNote>) : RecyclerView.Adapter<RevisionNotesAdapter.ViewHolder>() {
    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvNoteText: TextView = view.findViewById(R.id.tvNoteText)
        val tvPageNumber: TextView = view.findViewById(R.id.tvPageNumber)
        val tvReviewerName: TextView = view.findViewById(R.id.tvReviewerName)
        val tvTimestamp: TextView = view.findViewById(R.id.tvTimestamp)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_revision_note, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val note = notes[position]
        holder.tvNoteText.text = note.text
        holder.tvPageNumber.text = "Hal ${note.pageNumber}"
        holder.tvReviewerName.text = note.reviewerName
        // Format timestamp
        val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
        holder.tvTimestamp.text = dateFormat.format(note.timestamp.toDate())
    }

    override fun getItemCount() = notes.size
}