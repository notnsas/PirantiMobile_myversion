package com.nouzen.siaprak.dudi.fragment.Home

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Report(
    var id: String = "",
    val title: String = "",
    val description: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val teacherId: String = "",
    val teacherName: String = "",
    val dudiId: String = "",
    val uploadDate: Date = Date(),
    val fileName: String = "",
    val fileUrl: String = "",
    val fileContent: String = "", // Base64 encoded file content
    val fileSize: Long = 0,
    val status: String = "PENDING" // PENDING, APPROVED, REJECTED
) {
    // No-arg constructor required for Firestore
    constructor() : this(
        id = "",
        title = "",
        description = "",
        studentId = "",
        studentName = "",
        teacherId = "",
        teacherName = "",
        dudiId = "",
        uploadDate = Date(),
        fileName = "",
        fileUrl = "",
        fileContent = "",
        fileSize = 0,
        status = "PENDING"
    )

    fun getFormattedDate(): String {
        val dateFormat = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale("id", "ID"))
        return dateFormat.format(uploadDate)
    }
}