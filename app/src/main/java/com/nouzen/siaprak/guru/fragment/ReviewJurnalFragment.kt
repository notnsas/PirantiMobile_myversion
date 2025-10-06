package com.nouzen.siaprak.guru.fragment

import android.Manifest
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.R
import com.nouzen.siaprak.guru.fragment.laporan.RevisionNote
import com.nouzen.siaprak.guru.fragment.laporan.RevisionNotesAdapter
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*

class ReviewJurnalFragment : Fragment() {

    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    private lateinit var adapter: RevisionNotesAdapter
    private val revisionNotes = mutableListOf<RevisionNote>()

    // View references
    private lateinit var tvStudentName: TextView
    private lateinit var tvJournalTitle: TextView
    private lateinit var tvSubmissionDate: TextView
    private lateinit var tvStatus: TextView
    private lateinit var rvNotes: RecyclerView
    private lateinit var etNewNote: EditText
    private lateinit var etPageNumber: EditText
    private lateinit var btnAddNote: Button
    private lateinit var btnReject: Button
    private lateinit var btnApprove: Button
    private lateinit var btnDownloadPdf: Button

    // Report data
    private var laporanId: String = ""
    private var studentName: String = ""
    private var fileName: String = ""
    private var status: String = "PENDING"
    private var uploadDate: String = ""
    private var fileUrl: String = ""
    private var fileContent: String = "" // Base64 content
    private var teacherId: String = ""
    private var teacherName: String = ""

    // Download tracking
    private var lastDownloadedFile: File? = null
    private var lastDownloadId: Long = -1

    // Broadcast receiver for download complete
    private val downloadCompleteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) ?: -1
            if (id == lastDownloadId && id != -1L) {
                // Find the downloaded file
                val downloadManager = context?.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                val query = DownloadManager.Query().setFilterById(id)
                val cursor = downloadManager?.query(query)

                if (cursor != null && cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    if (columnIndex != -1 && cursor.getInt(columnIndex) == DownloadManager.STATUS_SUCCESSFUL) {
                        val uriColumnIndex = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                        if (uriColumnIndex != -1) {
                            val uriString = cursor.getString(uriColumnIndex)
                            val fileUri = Uri.parse(uriString)
                            openPdf(fileUri)
                        }
                    }
                }
                cursor?.close()
            }
        }
    }

    // Permission request
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.entries.all { it.value }) {
            // All permissions granted, proceed with download
            downloadPdf()
        } else {
            Toast.makeText(context, "Izin penyimpanan diperlukan untuk mengunduh PDF", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TAG = "ReviewJurnalFragment"

        fun newInstance(
            laporanId: String,
            studentName: String,
            fileName: String,
            status: String,
            uploadDate: String
        ): ReviewJurnalFragment {
            val fragment = ReviewJurnalFragment()
            val args = Bundle()
            args.putString("laporanId", laporanId)
            args.putString("studentName", studentName)
            args.putString("fileName", fileName)
            args.putString("status", status)
            args.putString("uploadDate", uploadDate)
            fragment.arguments = args
            return fragment
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            laporanId = it.getString("laporanId", "")
            studentName = it.getString("studentName", "")
            fileName = it.getString("fileName", "")
            status = it.getString("status", "PENDING")
            uploadDate = it.getString("uploadDate", "")
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_review_jurnal, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize views
        tvStudentName = view.findViewById(R.id.tvStudentName)
        tvJournalTitle = view.findViewById(R.id.tvJournalTitle)
        tvSubmissionDate = view.findViewById(R.id.tvSubmissionDate)
        tvStatus = view.findViewById(R.id.tvStatus)
        rvNotes = view.findViewById(R.id.rvNotes)
        etNewNote = view.findViewById(R.id.etNewNote)
        etPageNumber = view.findViewById(R.id.etPageNumber)
        btnAddNote = view.findViewById(R.id.btnAddNote)
        btnReject = view.findViewById(R.id.btnReject)
        btnApprove = view.findViewById(R.id.btnApprove)
        btnDownloadPdf = view.findViewById(R.id.btnDownloadPdf)

        // Get teacher ID from SharedPreferences
        getUserSession()

        // Setup RecyclerView for revision notes
        setupRecyclerView()

        // Setup click listeners
        setupClickListeners()

        // Load report details
        loadReportDetails()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireActivity().registerReceiver(
                downloadCompleteReceiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            requireActivity().registerReceiver(
                downloadCompleteReceiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Unregister download complete receiver
        try {
            requireActivity().unregisterReceiver(downloadCompleteReceiver)
        } catch (e: IllegalArgumentException) {
            // Receiver not registered
            Log.w(TAG, "Receiver not registered: ${e.message}")
        }
    }

    private fun getUserSession() {
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        teacherId = sharedPref.getString("userId", "") ?: ""
        teacherName = sharedPref.getString("userName", "") ?: ""

        Log.d(TAG, "Teacher ID from session: $teacherId")
        Log.d(TAG, "Teacher Name from session: $teacherName")
    }

    private fun setupRecyclerView() {
        adapter = RevisionNotesAdapter(revisionNotes)
        rvNotes.layoutManager = LinearLayoutManager(requireContext())
        rvNotes.adapter = adapter
    }

    private fun setupClickListeners() {
        // Download PDF button
        btnDownloadPdf.setOnClickListener {
            checkAndRequestPermissions()
        }

        // Add note button
        btnAddNote.setOnClickListener {
            addRevisionNote()
        }

        // Approve button
        btnApprove.setOnClickListener {
            updateReportStatus("APPROVED")
        }

        // Reject button
        btnReject.setOnClickListener {
            updateReportStatus("REVISION_NEEDED")
        }
    }

    private fun checkAndRequestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // For Android 10+ we don't need storage permission for downloads
            downloadPdf()
        } else {
            // For older Android versions
            val writePermission = Manifest.permission.WRITE_EXTERNAL_STORAGE
            val readPermission = Manifest.permission.READ_EXTERNAL_STORAGE

            val hasWritePermission = ContextCompat.checkSelfPermission(
                requireContext(), writePermission) == PackageManager.PERMISSION_GRANTED
            val hasReadPermission = ContextCompat.checkSelfPermission(
                requireContext(), readPermission) == PackageManager.PERMISSION_GRANTED

            if (hasWritePermission && hasReadPermission) {
                downloadPdf()
            } else {
                requestPermissionLauncher.launch(arrayOf(writePermission, readPermission))
            }
        }
    }

    private fun loadReportDetails() {
        if (laporanId.isEmpty()) {
            Toast.makeText(context, "ID laporan tidak valid", Toast.LENGTH_SHORT).show()
            return
        }

        // Load report details from Firestore
        firestore.collection("laporan")
            .document(laporanId)
            .get()
            .addOnSuccessListener { document ->
                if (document.exists()) {
                    // Set basic report details
                    tvStudentName.text = "Siswa: $studentName"
                    tvJournalTitle.text = document.getString("title") ?: fileName
                    tvSubmissionDate.text = uploadDate

                    // Update status display
                    val currentStatus = document.getString("status") ?: status
                    tvStatus.text = when (currentStatus) {
                        "PENDING" -> "Menunggu Ulasan"
                        "APPROVED" -> "Disetujui"
                        "REVISION_NEEDED" -> "Perlu Revisi"
                        else -> currentStatus
                    }

                    // Set status text color
                    tvStatus.setTextColor(
                        resources.getColor(
                            when (currentStatus) {
                                "PENDING" -> android.R.color.holo_orange_dark
                                "APPROVED" -> android.R.color.holo_green_dark
                                "REVISION_NEEDED" -> android.R.color.holo_red_dark
                                else -> android.R.color.holo_orange_dark
                            }, null
                        )
                    )

                    // Get both fileUrl and fileContent (base64)
                    fileUrl = document.getString("fileUrl") ?: ""
                    fileContent = document.getString("fileContent") ?: ""

                    Log.d(TAG, "fileContent length: ${fileContent.length}")
                    Log.d(TAG, "fileUrl: ${if (fileUrl.isNotEmpty()) "Available" else "Not available"}")

                    // Load revision notes
                    loadRevisionNotes()
                } else {
                    Toast.makeText(context, "Data laporan tidak ditemukan", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "Gagal memuat data: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Error loading report details", e)
            }
    }

    private fun loadRevisionNotes() {
        // Clear existing notes
        revisionNotes.clear()

        // Query revision notes from Firestore
        firestore.collection("laporan")
            .document(laporanId)
            .collection("notes")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .get()
            .addOnSuccessListener { documents ->
                for (document in documents) {
                    val note = RevisionNote(
                        id = document.id,
                        text = document.getString("text") ?: "",
                        pageNumber = document.getLong("pageNumber")?.toInt() ?: 0,
                        reviewerName = document.getString("reviewerName") ?: "",
                        timestamp = document.getTimestamp("timestamp") ?: Timestamp.now()
                    )
                    revisionNotes.add(note)
                }

                adapter.notifyDataSetChanged()
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "Gagal memuat catatan revisi: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Error loading revision notes", e)
            }
    }

    private fun addRevisionNote() {
        val noteText = etNewNote.text.toString().trim()
        val pageNumberStr = etPageNumber.text.toString().trim()

        // Validate input
        if (noteText.isEmpty()) {
            Toast.makeText(context, "Catatan tidak boleh kosong", Toast.LENGTH_SHORT).show()
            return
        }

        val pageNumber = if (pageNumberStr.isEmpty()) 0 else pageNumberStr.toInt()

        // Create note data
        val note = hashMapOf(
            "text" to noteText,
            "pageNumber" to pageNumber,
            "reviewerName" to teacherName,
            "reviewerId" to teacherId,
            "timestamp" to Timestamp.now()
        )

        // Save to Firestore
        firestore.collection("laporan")
            .document(laporanId)
            .collection("notes")
            .add(note)
            .addOnSuccessListener { documentReference ->
                Toast.makeText(context, "Catatan berhasil ditambahkan", Toast.LENGTH_SHORT).show()

                // Clear input fields
                etNewNote.text.clear()
                etPageNumber.text.clear()

                // Reload notes
                loadRevisionNotes()
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "Gagal menambahkan catatan: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Error adding revision note", e)
            }
    }

    private fun updateReportStatus(newStatus: String) {
        val dialogMessage = when (newStatus) {
            "APPROVED" -> "Apakah Anda yakin ingin menyetujui laporan ini?"
            "REVISION_NEEDED" -> "Apakah Anda yakin laporan ini memerlukan revisi?"
            else -> "Apakah Anda yakin ingin mengubah status laporan?"
        }

        // Show confirmation dialog
        AlertDialog.Builder(requireContext())
            .setTitle("Konfirmasi")
            .setMessage(dialogMessage)
            .setPositiveButton("Ya") { _, _ ->
                // Update status in Firestore
                firestore.collection("laporan")
                    .document(laporanId)
                    .update("status", newStatus)
                    .addOnSuccessListener {
                        Toast.makeText(context, "Status laporan berhasil diperbarui", Toast.LENGTH_SHORT).show()

                        // Update UI
                        tvStatus.text = when (newStatus) {
                            "APPROVED" -> "Disetujui"
                            "REVISION_NEEDED" -> "Perlu Revisi"
                            else -> newStatus
                        }

                        // Set status text color
                        tvStatus.setTextColor(
                            resources.getColor(
                                when (newStatus) {
                                    "APPROVED" -> android.R.color.holo_green_dark
                                    "REVISION_NEEDED" -> android.R.color.holo_red_dark
                                    else -> android.R.color.holo_orange_dark
                                }, null
                            )
                        )
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(context, "Gagal memperbarui status: ${e.message}", Toast.LENGTH_SHORT).show()
                        Log.e(TAG, "Error updating report status", e)
                    }
            }
            .setNegativeButton("Tidak", null)
            .show()
    }

    private fun downloadPdf() {
        try {
            // Tampilkan Loading Progress
            Toast.makeText(context, "Mempersiapkan unduhan, harap tunggu...", Toast.LENGTH_SHORT).show()

            // Try to download from base64 data first if available
            if (fileContent.isNotEmpty()) {
                downloadFromBase64()
            }
            // Fall back to URL if base64 not available
            else if (fileUrl.isNotEmpty()) {
                downloadFromUrl()
            } else {
                Toast.makeText(context, "Tidak ada konten PDF yang tersedia untuk diunduh", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal mengunduh PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Error downloading PDF", e)
        }
    }

    private fun downloadFromBase64() {
        try {
            // Create a filename
            val downloadFileName = if (fileName.isNotEmpty()) {
                if (!fileName.lowercase().endsWith(".pdf")) "$fileName.pdf" else fileName
            } else {
                "Laporan_${studentName}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.pdf"
            }

            // Ensure base64 string is clean
            var cleanBase64 = fileContent
            if (cleanBase64.contains(",")) {
                cleanBase64 = cleanBase64.split(",")[1]
            }

            // Decode base64 to byte array
            val pdfBytes = try {
                Base64.decode(cleanBase64, Base64.DEFAULT)
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "Base64 decoding failed", e)
                Toast.makeText(context, "Format data PDF tidak valid", Toast.LENGTH_SHORT).show()
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // For Android 10+ use MediaStore API
                saveToMediaStoreQ(downloadFileName, pdfBytes)
            } else {
                // For older Android versions use direct file access
                saveToExternalStorage(downloadFileName, pdfBytes)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal menyimpan PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Error saving PDF from base64", e)
        }
    }

    private fun saveToMediaStoreQ(fileName: String, pdfBytes: ByteArray) {
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }

        val resolver = requireContext().contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)

        uri?.let { pdfUri ->
            try {
                resolver.openOutputStream(pdfUri).use { outputStream ->
                    outputStream?.write(pdfBytes)
                    Toast.makeText(context, "PDF berhasil disimpan di folder Download: $fileName", Toast.LENGTH_LONG).show()

                    // Open the PDF after saving
                    openPdf(pdfUri)
                }
            } catch (e: IOException) {
                resolver.delete(pdfUri, null, null)
                Toast.makeText(context, "Gagal menyimpan PDF: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Failed to write to MediaStore", e)
            }
        } ?: run {
            Toast.makeText(context, "Gagal membuat file PDF", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Failed to create MediaStore entry")
        }
    }

    private fun saveToExternalStorage(fileName: String, pdfBytes: ByteArray) {
        // Get download directory
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadDir.exists()) {
            downloadDir.mkdirs()
        }

        // Create file
        val file = File(downloadDir, fileName)
        lastDownloadedFile = file

        try {
            FileOutputStream(file).use { outputStream ->
                outputStream.write(pdfBytes)
                outputStream.flush()
            }

            // Add to downloads database so it shows up in Downloads app
            val downloadManager = requireActivity().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            downloadManager.addCompletedDownload(
                fileName,
                "Laporan Siswa: $studentName",
                true,
                "application/pdf",
                file.absolutePath,
                file.length(),
                true
            )

            Toast.makeText(context, "PDF berhasil disimpan di folder Download: $fileName", Toast.LENGTH_LONG).show()

            // Open the PDF after saving
            val fileUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                FileProvider.getUriForFile(
                    requireContext(),
                    "${requireContext().packageName}.provider",
                    file
                )
            } else {
                Uri.fromFile(file)
            }
            openPdf(fileUri)
        } catch (e: IOException) {
            Toast.makeText(context, "Gagal menyimpan file: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Error writing to file", e)
        }
    }

    private fun downloadFromUrl() {
        try {
            val downloadManager = requireActivity().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val uri = Uri.parse(fileUrl)

            val downloadFileName = if (fileName.isNotEmpty()) {
                if (!fileName.lowercase().endsWith(".pdf")) "$fileName.pdf" else fileName
            } else {
                "Laporan_${studentName}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}.pdf"
            }

            val request = DownloadManager.Request(uri).apply {
                setTitle(downloadFileName)
                setDescription("Mengunduh laporan siswa: $studentName")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, downloadFileName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    setRequiresCharging(false)
                    setRequiresDeviceIdle(false)
                }
            }

            lastDownloadId = downloadManager.enqueue(request)
            Toast.makeText(context, "Mengunduh laporan...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal mengunduh PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Error downloading PDF from URL", e)
        }
    }

    private fun openPdf(fileUri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(fileUri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
            }

            // Check if there's an app that can handle this intent
            if (intent.resolveActivity(requireActivity().packageManager) != null) {
                startActivity(intent)
            } else {
                Toast.makeText(
                    context,
                    "Tidak ada aplikasi PDF viewer yang terinstall",
                    Toast.LENGTH_LONG
                ).show()

                // Offer to open Play Store to download a PDF viewer
                AlertDialog.Builder(requireContext())
                    .setTitle("Aplikasi PDF Viewer Diperlukan")
                    .setMessage("Anda memerlukan aplikasi PDF viewer untuk membuka file ini. Apakah Anda ingin menginstal Adobe Acrobat Reader?")
                    .setPositiveButton("Ya") { _, _ ->
                        val playStoreIntent = Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("market://details?id=com.adobe.reader")
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(playStoreIntent)
                    }
                    .setNegativeButton("Tidak", null)
                    .show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal membuka PDF: ${e.message}", Toast.LENGTH_SHORT).show()
            Log.e(TAG, "Error opening PDF", e)
        }
    }
}