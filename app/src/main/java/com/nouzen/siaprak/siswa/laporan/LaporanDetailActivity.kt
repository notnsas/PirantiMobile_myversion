package com.nouzen.siaprak.siswa.laporan

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.databinding.ActivityLaporanDetailBinding
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

class LaporanDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLaporanDetailBinding
    private val db = FirebaseFirestore.getInstance()
    private var laporanId: String? = null
    private var laporan: LaporanPKL? = null
    private var pdfFile: File? = null
    private lateinit var revisionNotesAdapter: RevisionNoteSiswaAdapter
    private var reviewerName: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLaporanDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbar.setNavigationOnClickListener { onBackPressed() }

        // Get laporan ID from intent
        laporanId = intent.getStringExtra("LAPORAN_ID")
        if (laporanId == null || laporanId!!.isEmpty()) {
            Toast.makeText(this, "ID laporan tidak ditemukan", Toast.LENGTH_SHORT).show()
            Log.e("LaporanDetailActivity", "Laporan ID is null or empty")
            finish()
            return
        }

        // Setup RecyclerView for revision notes
        binding.recyclerRevisionNotes.layoutManager = LinearLayoutManager(this)
        revisionNotesAdapter = RevisionNoteSiswaAdapter(emptyList())
        binding.recyclerRevisionNotes.adapter = revisionNotesAdapter

        // Load laporan data
        loadLaporanDetail()

        // Setup view PDF button
        binding.btnViewPdf.setOnClickListener {
            viewPdf()
        }
    }

    private fun loadLaporanDetail() {
        binding.progressBar.visibility = View.VISIBLE

        try {
            // Pastikan ID valid sebelum query ke Firestore
            Log.d("LaporanDetailActivity", "Loading document with ID: $laporanId")

            // Gunakan referensi Firestore yang benar
            db.collection("laporan")
                .document(laporanId!!)
                .get()
                .addOnSuccessListener { document ->
                    if (document != null && document.exists()) {
                        laporan = document.toObject(LaporanPKL::class.java)?.apply {
                            // Pastikan ID diset ke objek model
                            id = document.id
                        }

                        laporan?.let {
                            updateUI(it)
                            // After loading the main document, load revision notes
                            loadRevisionNotes()
                        }
                    } else {
                        binding.progressBar.visibility = View.GONE
                        Toast.makeText(this, "Laporan tidak ditemukan", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                }
                .addOnFailureListener { e ->
                    binding.progressBar.visibility = View.GONE
                    Log.e("LaporanDetailActivity", "Error loading document: ${e.message}")
                    Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
        } catch (e: Exception) {
            binding.progressBar.visibility = View.GONE
            Log.e("LaporanDetailActivity", "Exception in loadLaporanDetail: ${e.message}")
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadRevisionNotes() {
        try {
            // Check if we have a valid laporan ID
            if (laporanId.isNullOrEmpty()) {
                binding.progressBar.visibility = View.GONE
                return
            }

            // Get the path to the notes subcollection
            val notesRef = db.collection("laporan")
                .document(laporanId!!)
                .collection("notes")

            notesRef.get()
                .addOnSuccessListener { querySnapshot ->
                    binding.progressBar.visibility = View.GONE

                    if (querySnapshot.isEmpty) {
                        // No revision notes found
                        binding.tvNoRevisions.visibility = View.VISIBLE
                        binding.recyclerRevisionNotes.visibility = View.GONE
                    } else {
                        // Parse revision notes
                        val revisionNotes = querySnapshot.documents.mapNotNull { doc ->
                            try {
                                // Get the reviewer name from the first note (if it exists and is not empty)
                                val noteReviewerName = doc.getString("reviewerName") ?: ""
                                if (noteReviewerName.isNotEmpty() && reviewerName.isEmpty()) {
                                    reviewerName = noteReviewerName
                                    // Update the teacher name in UI if the original was empty
                                    if (laporan?.teacherName.isNullOrEmpty()) {
                                        binding.tvTeacherName.text = reviewerName
                                    }
                                }

                                RevisionNoteSiswa(
                                    id = doc.id,
                                    text = doc.getString("text") ?: "",
                                    pageNumber = doc.getLong("pageNumber")?.toInt() ?: 0,
                                    reviewerName = doc.getString("reviewerName") ?: "",
                                    timestamp = doc.getTimestamp("timestamp")?.toDate() ?: java.util.Date(),
                                    laporanId = laporanId!!
                                )
                            } catch (e: Exception) {
                                Log.e("LaporanDetailActivity", "Error parsing note: ${e.message}")
                                null
                            }
                        }

                        if (revisionNotes.isNotEmpty()) {
                            binding.tvNoRevisions.visibility = View.GONE
                            binding.recyclerRevisionNotes.visibility = View.VISIBLE
                            binding.revisionNotesCard.visibility = View.VISIBLE
                            revisionNotesAdapter = RevisionNoteSiswaAdapter(revisionNotes)
                            binding.recyclerRevisionNotes.adapter = revisionNotesAdapter
                        } else {
                            binding.tvNoRevisions.visibility = View.VISIBLE
                            binding.recyclerRevisionNotes.visibility = View.GONE
                        }
                    }
                }
                .addOnFailureListener { e ->
                    binding.progressBar.visibility = View.GONE
                    Log.e("LaporanDetailActivity", "Error loading revision notes: ${e.message}")
                }
        } catch (e: Exception) {
            binding.progressBar.visibility = View.GONE
            Log.e("LaporanDetailActivity", "Exception in loadRevisionNotes: ${e.message}")
        }
    }

    private fun updateUI(laporan: LaporanPKL) {
        binding.apply {
            tvTitle.text = laporan.title
            tvDescription.text = laporan.description
            tvFileName.text = laporan.fileName
            tvFileSize.text = formatFileSize(laporan.fileSize)

// Tambahkan pak/bu didepan
            if (!laporan.teacherName.isNullOrEmpty()) {
                tvTeacherName.text = "Pak/Bu ${laporan.teacherName}"
            } else {
                // If reviewerName is already fetched from notes, use it
                if (reviewerName.isNotEmpty()) {
                    tvTeacherName.text = "Pak/Bu $reviewerName"
                } else {
                    tvTeacherName.text = "Menunggu data..." // Placeholder until notes are loaded
                }
            }

            // Format date
            laporan.uploadDate?.let {
                val dateFormat = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
                tvUploadDate.text = dateFormat.format(it)
            }

            // Set status color and text
            when (laporan.status) {
                "PENDING" -> {
                    tvStatus.text = "Menunggu Review"
                    tvStatus.setTextColor(getColor(android.R.color.holo_blue_dark))
                }
                "APPROVED" -> {
                    tvStatus.text = "Disetujui"
                    tvStatus.setTextColor(getColor(android.R.color.holo_green_dark))
                }
                "REJECTED" -> {
                    tvStatus.text = "Ditolak"
                    tvStatus.setTextColor(getColor(android.R.color.holo_red_dark))
                }
                "REVISION_NEEDED" -> {
                    tvStatus.text = "Perlu Revisi"
                    tvStatus.setTextColor(getColor(android.R.color.holo_orange_dark))
                }
            }

            // Show feedback card if available
            if (!laporan.feedback.isNullOrEmpty()) {
                feedbackCard.visibility = View.VISIBLE
                tvFeedback.text = laporan.feedback
            } else {
                feedbackCard.visibility = View.GONE
            }
        }
    }



    private fun formatFileSize(size: Long): String {
        val kb = size / 1024.0
        if (kb < 1024) {
            return String.format("%.2f KB", kb)
        }
        val mb = kb / 1024.0
        return String.format("%.2f MB", mb)
    }

    private fun viewPdf() {
        laporan?.let { laporan ->
            try {
                binding.progressBar.visibility = View.VISIBLE

                // Decode Base64 to file
                val pdfBytes = Base64.decode(laporan.fileContent, Base64.DEFAULT)

                // Create temporary file
                val fileName = laporan.fileName
                val dir = File(filesDir, "pdf")
                if (!dir.exists()) dir.mkdirs()

                pdfFile = File(dir, fileName)
                FileOutputStream(pdfFile).use { fos ->
                    fos.write(pdfBytes)
                }

                binding.progressBar.visibility = View.GONE

                // Create content URI using FileProvider
                val uri = FileProvider.getUriForFile(
                    this,
                    "${applicationContext.packageName}.provider",
                    pdfFile!!
                )

                // Cek apakah ada aplikasi yang bisa menangani PDF
                val intent = Intent(Intent.ACTION_VIEW)
                intent.setDataAndType(uri, "application/pdf")
                intent.flags = Intent.FLAG_GRANT_READ_URI_PERMISSION

                if (intent.resolveActivity(packageManager) != null) {
                    startActivity(Intent.createChooser(intent, "Buka PDF dengan"))
                } else {
                    Toast.makeText(this, "Tidak ada aplikasi PDF viewer terinstall", Toast.LENGTH_LONG).show()
                }

            } catch (e: Exception) {
                binding.progressBar.visibility = View.GONE
                Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                Log.e("LaporanDetailActivity", "Error viewing PDF: ${e.message}", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Clean up temp file
        pdfFile?.delete()
    }
}