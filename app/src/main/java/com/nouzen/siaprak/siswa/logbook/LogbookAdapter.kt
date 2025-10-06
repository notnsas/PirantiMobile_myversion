package com.nouzen.siaprak.siswa.logbook

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R

class LogbookAdapter(
    private val logbookList: List<LogbookItem>,
    private val onItemClick: (LogbookItem) -> Unit
) : RecyclerView.Adapter<LogbookAdapter.LogbookViewHolder>() {

    class LogbookViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvTanggal: TextView = itemView.findViewById(R.id.tv_tanggal)
        val tvDeskripsi: TextView = itemView.findViewById(R.id.tv_deskripsi)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LogbookViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.logbook_item, parent, false)
        return LogbookViewHolder(view)
    }

    override fun onBindViewHolder(holder: LogbookViewHolder, position: Int) {
        val currentItem = logbookList[position]
        holder.tvTanggal.text = currentItem.tanggal

        // Membatasi deskripsi hanya 50 karakter
        val shortDesc = if (currentItem.deskripsi.length > 50) {
            "${currentItem.deskripsi.substring(0, 50)}..."
        } else {
            currentItem.deskripsi
        }
        holder.tvDeskripsi.text = shortDesc

        // Menambahkan listener untuk melihat detail
        holder.itemView.setOnClickListener {
            onItemClick(currentItem)
        }
    }

    override fun getItemCount(): Int {
        return logbookList.size
    }
}