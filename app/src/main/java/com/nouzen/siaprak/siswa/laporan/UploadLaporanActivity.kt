package com.nouzen.siaprak.siswa.laporan

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Base64
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.databinding.ActivityUploadLaporanBinding
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Date
import java.util.UUID

class UploadLaporanActivity : AppCompatActivity() {

    private lateinit var binding: ActivityUploadLaporanBinding
    private val db = FirebaseFirestore.getInstance()
    private var selectedPdfUri: Uri? = null
    private var encodedPdf: String? = null
    private var fileName: String = ""
    private var fileSize: Long = 0

    companion object {
        private const val PDF_PICK_CODE = 100
        private const val MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024 // 5MB
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUploadLaporanBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressed() }

        // Set up file picker
        binding.filePickerLayout.setOnClickListener {
            openFilePicker()
        }

        binding.btnChangeFile.setOnClickListener {
            openFilePicker()
        }

        binding.btnUpload.setOnClickListener {
            uploadLaporan()
        }
    }

    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
        }
        startActivityForResult(intent, PDF_PICK_CODE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PDF_PICK_CODE && resultCode == Activity.RESULT_OK) {
            data?.data?.let { uri ->
                // Check file size first
                val fileSize = getFileSize(uri)
                if (fileSize > MAX_FILE_SIZE_BYTES) {
                    Toast.makeText(this, "File terlalu besar! Maksimal 1MB", Toast.LENGTH_LONG).show()
                    return
                }

                selectedPdfUri = uri
                this.fileSize = fileSize
                fileName = getFileName(uri)

                // Show file preview
                binding.filePickerLayout.visibility = View.GONE
                binding.filePreviewLayout.visibility = View.VISIBLE
                binding.tvFileName.text = "Nama File: $fileName"
                binding.tvFileSize.text = "Ukuran: ${formatFileSize(fileSize)}"

                // Encode the PDF to Base64
                try {
                    encodedPdf = encodeFileToBase64(uri)
                } catch (e: IOException) {
                    Toast.makeText(this, "Gagal membaca file: ${e.message}", Toast.LENGTH_LONG).show()
                    e.printStackTrace()
                }
            }
        }
    }

    private fun getFileName(uri: Uri): String {
        var result: String? = null
        if (uri.scheme == "content") {
            val cursor = contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val columnIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (columnIndex != -1) {
                        result = it.getString(columnIndex)
                    }
                }
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/')
            if (cut != -1) {
                result = result?.substring(cut!! + 1)
            }
        }
        return result ?: "laporan.pdf"
    }

    private fun getFileSize(uri: Uri): Long {
        val cursor = contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            val sizeIndex = it.getColumnIndex(OpenableColumns.SIZE)
            if (it.moveToFirst() && sizeIndex != -1) {
                return it.getLong(sizeIndex)
            }
        }
        return 0
    }

    private fun formatFileSize(size: Long): String {
        val kb = size / 1024.0
        if (kb < 1024) {
            return String.format("%.2f KB", kb)
        }
        val mb = kb / 1024.0
        return String.format("%.2f MB", mb)
    }

    private fun encodeFileToBase64(uri: Uri): String {
        val inputStream = contentResolver.openInputStream(uri)
        val buffer = ByteArrayOutputStream()

        inputStream?.use { input ->
            buffer.use { output ->
                val data = ByteArray(4096)
                var n: Int
                while (input.read(data).also { n = it } != -1) {
                    output.write(data, 0, n)
                }
            }
        }

        return Base64.encodeToString(buffer.toByteArray(), Base64.DEFAULT)
    }

    private fun uploadLaporan() {
        val title = binding.etTitle.text.toString().trim()
        val description = binding.etDescription.text.toString().trim()

        if (title.isEmpty()) {
            binding.etTitle.error = "Judul laporan harus diisi"
            return
        }

        if (selectedPdfUri == null || encodedPdf == null) {
            Toast.makeText(this, "Pilih file PDF laporan terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        // Show progress
        binding.progressBar.visibility = View.VISIBLE
        binding.btnUpload.isEnabled = false

        // Get current user ID from SharedPreferences instead of Firebase Auth
        val sharedPref = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)
        val userId = sharedPref.getString("userId", "")
        val userRole = sharedPref.getString("userRole", "")

        if (!isLoggedIn || userId.isNullOrEmpty()) {
            binding.progressBar.visibility = View.GONE
            binding.btnUpload.isEnabled = true
            Toast.makeText(this, "Silahkan login terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        // Check if user role is "Siswa"
        if (userRole != "Siswa") {
            binding.progressBar.visibility = View.GONE
            binding.btnUpload.isEnabled = true
            Toast.makeText(this, "Hanya siswa yang dapat mengunggah laporan", Toast.LENGTH_SHORT).show()
            return
        }

        // Get student information
        db.collection("students")
            .document(userId)
            .get()
            .addOnSuccessListener { document ->
                if (document != null && document.exists()) {
                    val studentName = document.getString("name") ?: ""
                    val teacherId = document.getString("teacherId") ?: ""
                    val dudiId = document.getString("dudiId") ?: ""

                    if (dudiId.isEmpty()) {
                        binding.progressBar.visibility = View.GONE
                        binding.btnUpload.isEnabled = true
                        Toast.makeText(this, "Anda belum memiliki DUDI", Toast.LENGTH_SHORT).show()
                        return@addOnSuccessListener
                    }

                    if (teacherId.isEmpty()) {
                        binding.progressBar.visibility = View.GONE
                        binding.btnUpload.isEnabled = true
                        Toast.makeText(this, "Anda belum memiliki guru pembimbing", Toast.LENGTH_SHORT).show()
                        return@addOnSuccessListener
                    }

                    // Get both DUDI and Teacher information in parallel
                    var dudiName = ""
                    var teacherName = ""
                    var completedRequests = 0

                    fun checkAndCreateLaporan() {
                        completedRequests++
                        if (completedRequests == 2) {
                            // Both requests completed, create laporan
                            val laporanId = UUID.randomUUID().toString()
                            val laporan = LaporanPKL(
                                id = laporanId,
                                studentId = userId,
                                title = title,
                                description = description,
                                fileContent = encodedPdf!!,
                                fileName = fileName,
                                fileSize = fileSize,
                                teacherId = teacherId,
                                teacherName = teacherName, // This will now be properly set
                                studentName = studentName,
                                uploadDate = Date(),
                                status = "PENDING",
                                dudiId = dudiId,
                                dudiName = dudiName
                            )

                            // Save to Firestore
                            db.collection("laporan")
                                .document(laporanId)
                                .set(laporan)
                                .addOnSuccessListener {
                                    binding.progressBar.visibility = View.GONE
                                    Toast.makeText(this, "Laporan berhasil diunggah!", Toast.LENGTH_LONG).show()
                                    finish()
                                }
                                .addOnFailureListener { e ->
                                    binding.progressBar.visibility = View.GONE
                                    binding.btnUpload.isEnabled = true
                                    Toast.makeText(this, "Gagal mengunggah: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                        }
                    }

                    // Get DUDI information
                    db.collection("dudi")
                        .document(dudiId)
                        .get()
                        .addOnSuccessListener { dudiDoc ->
                            if (dudiDoc != null && dudiDoc.exists()) {
                                dudiName = dudiDoc.getString("company") ?: ""
                            }
                            checkAndCreateLaporan()
                        }
                        .addOnFailureListener { e ->
                            binding.progressBar.visibility = View.GONE
                            binding.btnUpload.isEnabled = true
                            Toast.makeText(this, "Gagal mendapatkan data DUDI: ${e.message}", Toast.LENGTH_LONG).show()
                        }

                    // Get Teacher information
                    db.collection("teachers")
                        .document(teacherId)
                        .get()
                        .addOnSuccessListener { teacherDoc ->
                            if (teacherDoc != null && teacherDoc.exists()) {
                                // Try multiple possible field names for teacher name
                                teacherName = teacherDoc.getString("teacherName")
                                    ?: teacherDoc.getString("name")
                                            ?: teacherDoc.getString("teacherFullName")
                                            ?: ""
                            }
                            checkAndCreateLaporan()
                        }
                        .addOnFailureListener { e ->
                            binding.progressBar.visibility = View.GONE
                            binding.btnUpload.isEnabled = true
                            Toast.makeText(this, "Gagal mendapatkan data guru: ${e.message}", Toast.LENGTH_LONG).show()
                        }

                } else {
                    binding.progressBar.visibility = View.GONE
                    binding.btnUpload.isEnabled = true
                    Toast.makeText(this, "Data siswa tidak ditemukan", Toast.LENGTH_LONG).show()
                }
            }
            .addOnFailureListener { e ->
                binding.progressBar.visibility = View.GONE
                binding.btnUpload.isEnabled = true
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}