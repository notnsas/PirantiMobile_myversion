package com.nouzen.siaprak.siswa.absensi

data class FaceData(
    val studentId: String = "",
    val faceEmbedding: String = "", // Base64 encoded face features
    val lastUpdated: Long = System.currentTimeMillis(),
    val isRegistered: Boolean = false
)

data class LivenessResult(
    val isLive: Boolean,
    val confidence: Float,
    val message: String
)