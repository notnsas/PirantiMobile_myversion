package com.nouzen.siprak.guru.fragment.laporan

data class LaporanSiswa(
    val id: String,                // ID dokumen laporan di Firestore
    val nama: String,              // Nama siswa
    val jurusan: String,           // Jurusan siswa
    val tempatPKL: String,         // Nama tempat PKL/DUDI
    val statusReview: String,      // Status review (PENDING, APPROVED, REVISION_NEEDED)
    val fileName: String,          // Nama file laporan
    val fileSize: String,          // Ukuran file dalam string
    val uploadDate: String         // Tanggal upload dalam format string
)