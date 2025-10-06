package com.nouzen.siaprak.siswa.laporan

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import com.nouzen.siaprak.databinding.ItemLaporanBinding
import java.text.SimpleDateFormat
import java.util.Locale

class LaporanAdapter(
    private val laporanList: List<LaporanPKL>,
    private val onItemClick: (LaporanPKL) -> Unit
) : RecyclerView.Adapter<LaporanAdapter.LaporanViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LaporanViewHolder {
        val binding = ItemLaporanBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return LaporanViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LaporanViewHolder, position: Int) {
        holder.bind(laporanList[position])
    }

    override fun getItemCount(): Int = laporanList.size

    inner class LaporanViewHolder(private val binding: ItemLaporanBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(laporan: LaporanPKL) {
            binding.apply {
                tvTitle.text = laporan.title
                tvFileName.text = laporan.fileName

                // Format date
                laporan.uploadDate?.let {
                    val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
                    tvUploadDate.text = dateFormat.format(it)
                }

                // Update status chip based on status
                updateStatusChip(laporan.status)

                // Click listener
                root.setOnClickListener {
                    onItemClick(laporan)
                }
            }
        }

        private fun updateStatusChip(status: String) {
            val context = binding.root.context

            // Default values (for unknown status)
            var statusText = "Status Tidak Diketahui"
            var textColorResId = android.R.color.black
            var backgroundColorResId = android.R.color.white

            when (status.uppercase()) {
                "PENDING" -> {
                    statusText = "Menunggu Review"
                    textColorResId = R.color.primary_dark
                    backgroundColorResId = R.color.primary_light
                }
                "APPROVED" -> {
                    statusText = "Disetujui"
                    textColorResId = R.color.success_text
                    backgroundColorResId = R.color.success_bg
                }
                "REJECTED" -> {
                    statusText = "Ditolak"
                    textColorResId = R.color.error_text
                    backgroundColorResId = R.color.error_bg
                }
                "REVISION_NEEDED" -> {
                    statusText = "Perlu Revisi"
                    textColorResId = R.color.warning_text
                    backgroundColorResId = R.color.warning_bg
                }
            }

            // Set status text
            binding.tvStatus.text = statusText

            // Set text color
            binding.tvStatus.setTextColor(ContextCompat.getColor(context, textColorResId))

            // Set background color
            binding.tvStatus.chipBackgroundColor = ColorStateList.valueOf(
                ContextCompat.getColor(context, backgroundColorResId)
            )
        }
    }
}