package com.nouzen.siaprak.guru.fragment.laporan

import com.google.firebase.Timestamp

data class RevisionNote(
    val id: String,               // ID dokumen catatan di Firestore
    val text: String,             // Teks catatan
    val pageNumber: Int,          // Nomor halaman yang perlu direvisi
    val reviewerName: String,     // Nama reviewer (guru)
    val timestamp: Timestamp      // Waktu pembuatan catatan
)