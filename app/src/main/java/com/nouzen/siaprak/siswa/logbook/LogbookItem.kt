package com.nouzen.siaprak.siswa.logbook

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogbookItem(
    val id: String,
    val tanggal: String,
    val deskripsi: String,
    val studentId: String = "",
    val studentName: String = "",
    val teacherId: String = "",
    val teacherName: String = ""
) {
    // Method untuk format tanggal
    fun getFormattedDate(): String {
        val inputFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val outputFormat = SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID"))

        return try {
            val date = inputFormat.parse(tanggal)
            date?.let { outputFormat.format(it) } ?: tanggal
        } catch (e: Exception) {
            tanggal
        }
    }
}