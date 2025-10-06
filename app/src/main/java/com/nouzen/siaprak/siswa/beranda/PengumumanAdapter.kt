package com.nouzen.siaprak.siswa.beranda

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class PengumumanAdapter(private val pengumumanList: List<Pengumuman>) :
    RecyclerView.Adapter<PengumumanAdapter.PengumumanViewHolder>() {

    class PengumumanViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvJudulPengumuman: TextView = itemView.findViewById(R.id.tvJudulPengumuman)
        val tvDeskripsiPengumuman: TextView = itemView.findViewById(R.id.tvDeskripsiPengumuman)
        val tvTanggalPengumuman: TextView = itemView.findViewById(R.id.tvTanggalPengumuman)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PengumumanViewHolder {
        val itemView = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_pengumuman, parent, false)
        return PengumumanViewHolder(itemView)
    }

    override fun onBindViewHolder(holder: PengumumanViewHolder, position: Int) {
        val currentItem = pengumumanList[position]

        holder.tvJudulPengumuman.text = currentItem.title
        holder.tvDeskripsiPengumuman.text = currentItem.content

        // Format tanggal jika diperlukan
        val timestamp = if (currentItem.createdAt.isNotEmpty()) {
            try {
                val pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
                val inputFormat = SimpleDateFormat(pattern, Locale.getDefault())
                inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                val outputFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                val date = inputFormat.parse(currentItem.createdAt)
                date?.let { outputFormat.format(it) } ?: currentItem.createdAt
            } catch (e: Exception) {
                currentItem.createdAt
            }
        } else {
            "Tanggal tidak tersedia"
        }

        holder.tvTanggalPengumuman.text = timestamp
    }

    override fun getItemCount() = pengumumanList.size
}