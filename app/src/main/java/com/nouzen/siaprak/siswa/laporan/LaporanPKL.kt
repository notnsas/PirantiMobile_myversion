package com.nouzen.siaprak.siswa.laporan

import com.google.firebase.Timestamp
import java.util.*

data class LaporanPKL(
    // Tambahkan ID sebagai field terpisah, ini penting!
    var id: String = "",
    val title: String = "",
    val description: String = "",
    val fileName: String = "",
    val fileContent: String = "",
    val fileSize: Long = 0,
    val status: String = "PENDING",
    val uploadDate: Date? = null,
    val studentId: String = "",
    val studentName: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val feedback: String = "",
    val dudiId : String = "",
    val dudiName : String = ""
)