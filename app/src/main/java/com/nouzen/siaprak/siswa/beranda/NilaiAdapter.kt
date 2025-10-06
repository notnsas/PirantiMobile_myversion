package com.nouzen.siaprak.siswa.beranda

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.nouzen.siaprak.R
import com.nouzen.siaprak.siswa.beranda.NilaiItem

class NilaiAdapter(private val nilaiList: List<NilaiItem>) :
    RecyclerView.Adapter<NilaiAdapter.NilaiViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NilaiViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_nilai, parent, false)
        return NilaiViewHolder(view)
    }

    override fun onBindViewHolder(holder: NilaiViewHolder, position: Int) {
        val nilai = nilaiList[position]
        holder.bind(nilai, position + 1)
    }

    override fun getItemCount(): Int = nilaiList.size

    class NilaiViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvNo: TextView = itemView.findViewById(R.id.tvNomorNilai)
        private val tvMateri: TextView = itemView.findViewById(R.id.tvMateriNilai)
        private val tvNilai: TextView = itemView.findViewById(R.id.tvNilaiAngka)
        private val tvHuruf: TextView = itemView.findViewById(R.id.tvNilaiHuruf)

        fun bind(nilai: NilaiItem, position: Int) {
            tvNo.text = position.toString()
            tvMateri.text = nilai.materiPraktik
            tvNilai.text = nilai.nilai.toString()
            tvHuruf.text = nilai.huruf
        }
    }
}