package com.nouzen.siprak.guru.fragment.laporan

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import androidx.core.content.ContextCompat
import com.nouzen.siaprak.guru.fragment.ReviewJurnalFragment

class LaporanSiswaAdapter(
    private val daftarLaporan: List<LaporanSiswa>,
    private val onItemClick: (LaporanSiswa) -> Unit  // Tambahkan listener untuk klik item
) : RecyclerView.Adapter<LaporanSiswaAdapter.LaporanViewHolder>() {

    inner class LaporanViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val namaSiswa: TextView = itemView.findViewById(R.id.tvNamaSiswa)
        val jurusan: TextView = itemView.findViewById(R.id.tvJurusan)
        val tempatPKL: TextView = itemView.findViewById(R.id.tvTempatPKL)
        val status: TextView = itemView.findViewById(R.id.tvStatus)
        val fileName: TextView = itemView.findViewById(R.id.tvFileName)
        val uploadDate: TextView = itemView.findViewById(R.id.tvUploadDate)

        // Inisialisasi dengan menambahkan listener klik untuk setiap item
        init {
            itemView.setOnClickListener {
                val position = adapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onItemClick(daftarLaporan[position])
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LaporanViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_laporan_siswa, parent, false)
        return LaporanViewHolder(view)
    }

    override fun onBindViewHolder(holder: LaporanViewHolder, position: Int) {
        val laporan = daftarLaporan[position]

        holder.namaSiswa.text = laporan.nama
        holder.jurusan.text = laporan.jurusan
        holder.tempatPKL.text = laporan.tempatPKL
        holder.fileName.text = laporan.fileName
        holder.uploadDate.text = laporan.uploadDate

        // Set status dan warna background sesuai status
        when (laporan.statusReview.uppercase()) {
            "REVIEWED", "DIREVIEW", "APPROVED" -> {
                holder.status.text = "Disetujui"
                holder.status.background = ContextCompat.getDrawable(holder.itemView.context, R.drawable.status_reviewed_background)
                // Tambahkan padding untuk tampilan yang lebih baik
                holder.status.setPadding(16, 8, 16, 8)
                holder.status.setTextColor(Color.WHITE)
            }
            "PENDING", "BELUM" -> {
                holder.status.text = "Belum Direview"
                holder.status.background = ContextCompat.getDrawable(holder.itemView.context, R.drawable.status_pending_background)
                holder.status.setPadding(16, 8, 16, 8)
                holder.status.setTextColor(Color.WHITE)
            }
            "REJECTED", "DITOLAK", "REVISION_NEEDED" -> {
                holder.status.text = "Perlu Revisi"
                holder.status.background = ContextCompat.getDrawable(holder.itemView.context, R.drawable.status_rejected_background)
                holder.status.setPadding(16, 8, 16, 8)
                holder.status.setTextColor(Color.WHITE)
            }
            else -> {
                holder.status.text = laporan.statusReview
                holder.status.background = ContextCompat.getDrawable(holder.itemView.context, R.drawable.status_default_background)
                holder.status.setPadding(16, 8, 16, 8)
                holder.status.setTextColor(Color.WHITE)
            }
        }
    }

    override fun getItemCount(): Int = daftarLaporan.size
}