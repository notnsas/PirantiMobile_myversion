package com.nouzen.siprak.guru.fragment

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R
import com.nouzen.siaprak.guru.fragment.ReviewJurnalFragment
import com.nouzen.siprak.guru.fragment.laporan.LaporanSiswaAdapter
import com.nouzen.siprak.guru.fragment.laporan.LaporanSiswa
import java.text.SimpleDateFormat
import java.util.*

class LaporanSiswaFragment : Fragment() {

    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    private lateinit var adapter: LaporanSiswaAdapter
    private val daftarLaporan = mutableListOf<LaporanSiswa>()

    // View references
    private lateinit var rvLaporanSiswa: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var tvEmptyView: TextView

    // User information
    private var teacherId: String = ""

    companion object {
        private const val TAG = "LaporanSiswaFragment"

        @JvmStatic
        fun newInstance() = LaporanSiswaFragment()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        return inflater.inflate(R.layout.fragment_laporan_siswa, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Initialize views
        rvLaporanSiswa = view.findViewById(R.id.rvLaporanSiswa)
        progressBar = view.findViewById(R.id.progressBar)
        tvEmptyView = view.findViewById(R.id.tvEmptyView)

        // Get teacher ID from SharedPreferences
        getUserSession()

        setupRecyclerView()
        loadData()
    }

    private fun getUserSession() {
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", Context.MODE_PRIVATE)
        teacherId = sharedPref.getString("userId", "") ?: ""

        Log.d(TAG, "Teacher ID from session: $teacherId")

        if (teacherId.isEmpty()) {
            tvEmptyView.visibility = View.VISIBLE
            tvEmptyView.text = "Sesi tidak valid. Silakan login kembali."
        }
    }

    private fun setupRecyclerView() {
        // Tambahkan fungsi lambda untuk menangani klik item
        adapter = LaporanSiswaAdapter(daftarLaporan) { laporan ->
            navigateToReviewJurnal(laporan)
        }
        rvLaporanSiswa.layoutManager = LinearLayoutManager(requireContext())
        rvLaporanSiswa.adapter = adapter
    }

    // Fungsi baru untuk navigasi ke ReviewJurnalFragment
    private fun navigateToReviewJurnal(laporan: LaporanSiswa) {
        // Buat instance fragment ReviewJurnalFragment dengan data laporan
        val reviewFragment = ReviewJurnalFragment.newInstance(
            laporanId = laporan.id,
            studentName = laporan.nama,
            fileName = laporan.fileName,
            status = laporan.statusReview,
            uploadDate = laporan.uploadDate
        )

        // Ganti fragment saat ini dengan fragment review
        requireActivity().supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, reviewFragment)  // Sesuaikan dengan ID container fragment Anda
            .addToBackStack(null)
            .commit()

        Log.d(TAG, "Navigating to ReviewJurnalFragment for report ID: ${laporan.id}")
    }

    private fun loadData() {
        progressBar.visibility = View.VISIBLE

        // Validasi teacherId
        if (teacherId.isEmpty()) {
            progressBar.visibility = View.GONE
            tvEmptyView.visibility = View.VISIBLE
            tvEmptyView.text = "ID guru tidak ditemukan. Silakan login kembali."
            return
        }

        // Query Firestore untuk mendapatkan daftar laporan siswa bimbingan untuk guru ini
        firestore.collection("laporan")
            .whereEqualTo("teacherId", teacherId)
            .get()
            .addOnSuccessListener { documents ->
                progressBar.visibility = View.GONE
                daftarLaporan.clear()

                if (documents.isEmpty) {
                    tvEmptyView.visibility = View.VISIBLE
                    tvEmptyView.text = "Belum ada laporan siswa untuk direview"
                    return@addOnSuccessListener
                }

                Log.d(TAG, "Jumlah dokumen laporan: ${documents.size()}")

                for (document in documents) {
                    // Dapatkan data langsung dari dokumen laporan
                    val studentId = document.getString("studentId") ?: continue
                    val status = document.getString("status") ?: "PENDING"
                    val fileName = document.getString("fileName") ?: ""
                    val fileSize = document.getLong("fileSize")?.toString() ?: "0"

                    // FIX: Handle uploadDate as a Timestamp instead of String
                    val uploadDateString = try {
                        val timestamp = document.getTimestamp("uploadDate")
                        if (timestamp != null) {
                            val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                            dateFormat.format(timestamp.toDate())
                        } else {
                            ""
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Error converting uploadDate: ${e.message}")
                        // Fallback: Try to get as other types if Timestamp fails
                        try {
                            val date = document.getDate("uploadDate")
                            if (date != null) {
                                val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                                dateFormat.format(date)
                            } else {
                                ""
                            }
                        } catch (e2: Exception) {
                            try {
                                // Last resort: try as a Long
                                val longDate = document.getLong("uploadDate")
                                if (longDate != null) {
                                    val date = Date(longDate)
                                    val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                                    dateFormat.format(date)
                                } else {
                                    ""
                                }
                            } catch (e3: Exception) {
                                Log.e(TAG, "Failed to convert uploadDate in any format: ${e3.message}")
                                ""
                            }
                        }
                    }

                    Log.d(TAG, "Processing laporan for studentId: $studentId")

                    // PERBAIKAN: ambil data tempat PKL dari collection terpisah jika diperlukan
                    // Query tambahan untuk mendapatkan data siswa
                    firestore.collection("students")
                        .document(studentId)
                        .get()
                        .addOnSuccessListener { studentDoc ->
                            if (studentDoc.exists()) {
                                val studentName = studentDoc.getString("name") ?:
                                studentDoc.getString("studentName") ?: ""

                                // FIX 1: Log semua field di dokumen siswa untuk debugging
                                Log.d(TAG, "Student document fields: ${studentDoc.data}")

                                // FIX 2: Coba berbagai kemungkinan nama field untuk tempatPKL
                                var tempatPKL = studentDoc.getString("tempatPKL")

                                // FIX 3: Jika tidak ditemukan, coba berbagai kemungkinan nama field lainnya
                                if (tempatPKL.isNullOrEmpty()) {
                                    tempatPKL = studentDoc.getString("dudiName") ?:
                                            studentDoc.getString("tempat_pkl") ?:
                                            studentDoc.getString("dudi") ?:
                                            studentDoc.getString("tempatPrakerin") ?:
                                            studentDoc.getString("dudiId") ?:
                                            ""

                                    Log.d(TAG, "Tried alternative tempat PKL field names, got: $tempatPKL")
                                }

                                // FIX 4: Jika masih kosong, cek apakah ada referensi ke dokumen DUDI terpisah
                                if (tempatPKL.isNullOrEmpty()) {
                                    val dudiId = studentDoc.getString("dudiId")
                                    if (!dudiId.isNullOrEmpty()) {
                                        // Jika ada dudiId, ambil nama dudi dari collection dudi
                                        firestore.collection("dudi")
                                            .document(dudiId)
                                            .get()
                                            .addOnSuccessListener { dudiDoc ->
                                                val dudiName = dudiDoc.getString("name") ?:
                                                dudiDoc.getString("dudiName") ?: ""

                                                addLaporanToList(
                                                    document.id,
                                                    studentName,
                                                    studentDoc.getString("jurusan") ?: "",
                                                    dudiName,
                                                    status,
                                                    fileName,
                                                    fileSize,
                                                    uploadDateString
                                                )
                                            }
                                            .addOnFailureListener { e ->
                                                Log.e(TAG, "Error getting DUDI data", e)
                                                // Tetap tambahkan laporan meski tanpa nama DUDI
                                                addLaporanToList(
                                                    document.id,
                                                    studentName,
                                                    studentDoc.getString("jurusan") ?: "",
                                                    "Tidak tersedia",
                                                    status,
                                                    fileName,
                                                    fileSize,
                                                    uploadDateString
                                                )
                                            }
                                    } else {
                                        // Tidak ada dudiId, tambahkan laporan dengan tempat PKL kosong
                                        addLaporanToList(
                                            document.id,
                                            studentName,
                                            studentDoc.getString("jurusan") ?: "",
                                            "Tidak tersedia",
                                            status,
                                            fileName,
                                            fileSize,
                                            uploadDateString
                                        )
                                    }
                                } else {
                                    // Ada tempat PKL, langsung tambahkan ke list
                                    addLaporanToList(
                                        document.id,
                                        studentName,
                                        studentDoc.getString("jurusan") ?: "",
                                        tempatPKL,
                                        status,
                                        fileName,
                                        fileSize,
                                        uploadDateString
                                    )
                                }
                            } else {
                                Log.d(TAG, "Student document doesn't exist for ID: $studentId")
                                // Tambahkan laporan meski data siswa tidak ditemukan
                                addLaporanToList(
                                    document.id,
                                    "Siswa ID: $studentId",
                                    "",
                                    "Data tidak tersedia",
                                    status,
                                    fileName,
                                    fileSize,
                                    uploadDateString
                                )
                            }
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Error getting student data", e)
                            // Tambahkan laporan meski gagal mendapatkan data siswa
                            addLaporanToList(
                                document.id,
                                "Siswa ID: $studentId",
                                "",
                                "Error: ${e.message}",
                                status,
                                fileName,
                                fileSize,
                                uploadDateString
                            )
                        }
                }
            }
            .addOnFailureListener { e ->
                progressBar.visibility = View.GONE
                tvEmptyView.visibility = View.VISIBLE
                tvEmptyView.text = "Gagal memuat data: ${e.message}"
                Log.e(TAG, "Error loading laporan data", e)
            }
    }

    // FIX 5: Metode baru untuk menambahkan laporan ke list dan update adapter
    private fun addLaporanToList(
        id: String,
        nama: String,
        jurusan: String,
        tempatPKL: String,
        status: String,
        fileName: String,
        fileSize: String,
        uploadDate: String
    ) {
        val siswa = LaporanSiswa(
            id = id,
            nama = nama,
            jurusan = jurusan,
            tempatPKL = tempatPKL,
            statusReview = status,
            fileName = fileName,
            fileSize = fileSize,
            uploadDate = uploadDate
        )

        Log.d(TAG, "Added laporan for student: $nama with tempat PKL: $tempatPKL")

        // Tambahkan ke list dan update RecyclerView
        daftarLaporan.add(siswa)

        // Sortir berdasarkan nama untuk konsistensi
        daftarLaporan.sortBy { it.nama }

        adapter.notifyDataSetChanged()

        if (daftarLaporan.isNotEmpty()) {
            tvEmptyView.visibility = View.GONE
        }
    }
}