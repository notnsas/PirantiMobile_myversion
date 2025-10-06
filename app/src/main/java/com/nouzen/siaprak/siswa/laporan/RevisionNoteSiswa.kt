package com.nouzen.siaprak.siswa.laporan

import java.util.Date

data class RevisionNoteSiswa(
    val id: String = "",
    val text: String = "",
    val pageNumber: Int = 0,
    val reviewerName: String = "",
    val timestamp: Date = Date(),
    val laporanId: String = ""
)