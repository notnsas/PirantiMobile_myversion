package com.nouzen.siaprak.siswa.fragment

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.nouzen.siaprak.databinding.FragmentLogbookBinding
import com.nouzen.siaprak.siswa.logbook.LogbookAdapter
import com.nouzen.siaprak.siswa.logbook.LogbookDetailDialogFragment
import com.nouzen.siaprak.siswa.logbook.LogbookDetailFragment
import com.nouzen.siaprak.siswa.logbook.LogbookItem
import java.text.SimpleDateFormat
import java.util.*

class LogbookFragment : Fragment() {

    private var _binding: FragmentLogbookBinding? = null
    private val binding get() = _binding!!

    private lateinit var db: FirebaseFirestore
    private lateinit var adapter: LogbookAdapter
    private val logbookList = mutableListOf<LogbookItem>()

    private var logbookListener: ListenerRegistration? = null
    private var currentStudentId: String? = null

    companion object {
        private const val TAG = "LogbookFragment"
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLogbookBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        db = FirebaseFirestore.getInstance()

        setupRecyclerView()
        setupListeners()

        // Periksa status login dari SharedPreferences yang sudah ada
        checkLoginStatusAndLoadData()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // Berhenti mendengarkan perubahan pada Firestore ketika fragment dihancurkan
        logbookListener?.remove()
        _binding = null
    }

    private fun setupRecyclerView() {
        adapter = LogbookAdapter(logbookList) { logbookItem ->
            // Ketika item diklik, buka detail dialog
            showLogbookDetail(logbookItem)
        }
        binding.rvLogbook.layoutManager = LinearLayoutManager(context)
        binding.rvLogbook.adapter = adapter
    }

    private fun showLogbookDetail(logbookItem: LogbookItem) {
        try {
            // Gunakan dialog fragment untuk menampilkan detail
            val dialogFragment = LogbookDetailDialogFragment.newInstance(
                logbookItem.id,
                logbookItem.tanggal,
                logbookItem.deskripsi
            )
            dialogFragment.show(parentFragmentManager, "detailDialog")
        } catch (e: Exception) {
            Log.e(TAG, "Error showing logbook detail", e)
            Toast.makeText(context, "Gagal membuka detail: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupListeners() {
        binding.btnSimpanLogbook.setOnClickListener {
            saveLogbook()
        }
    }

    private fun checkLoginStatusAndLoadData() {
        // Ambil status login dari UserPrefs yang sudah dibuat di LoginActivity
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", 0)
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)
        val userId = sharedPref.getString("userId", null)
        val userRole = sharedPref.getString("userRole", null)

        Log.d(TAG, "Login status: $isLoggedIn, userId: $userId, role: $userRole")

        if (!isLoggedIn || userId == null) {
            Toast.makeText(context, "Anda belum login", Toast.LENGTH_SHORT).show()
            updateEmptyState(true)
            return
        }

        // Periksa apakah user adalah siswa
        if (userRole != "Siswa") {
            Toast.makeText(context, "Fitur ini hanya untuk siswa", Toast.LENGTH_SHORT).show()
            updateEmptyState(true)
            return
        }

        // Simpan ID siswa dan langsung muat data logbook
        currentStudentId = userId
        setupRealtimeUpdates()
    }

    private fun saveLogbook() {
        val deskripsi = binding.etDeskripsiKegiatan.text.toString().trim()
        if (deskripsi.isEmpty()) {
            Toast.makeText(context, "Deskripsi tidak boleh kosong", Toast.LENGTH_SHORT).show()
            return
        }

        val studentId = currentStudentId
        if (studentId == null) {
            Toast.makeText(context, "Data siswa belum terverifikasi", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnSimpanLogbook.isEnabled = false

        val tanggal = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        // Ambil data siswa terlebih dahulu dari collection "students"
        db.collection("students")
            .document(studentId)
            .get()
            .addOnSuccessListener { studentDoc ->
                if (studentDoc != null && studentDoc.exists()) {
                    // Ambil data nama siswa
                    val studentName = studentDoc.getString("name") ?: ""
                    // Ambil data ID guru
                    val teacherId = studentDoc.getString("teacherId") ?: ""

                    // Jika ada teacherId, ambil data nama guru dari collection "teachers"
                    if (teacherId.isNotEmpty()) {
                        db.collection("teachers")
                            .document(teacherId)
                            .get()
                            .addOnSuccessListener { teacherDoc ->
                                val teacherName = if (teacherDoc != null && teacherDoc.exists()) {
                                    teacherDoc.getString("teacherName") ?: ""
                                } else {
                                    ""
                                }

                                // Simpan logbook dengan semua data yang diperlukan
                                saveLogbookWithAllData(studentId, studentName, teacherId, teacherName, deskripsi, tanggal)
                            }
                            .addOnFailureListener { e ->
                                // Jika gagal mengambil data guru, simpan dengan data yang tersedia
                                saveLogbookWithAllData(studentId, studentName, teacherId, "", deskripsi, tanggal)
                                Log.e(TAG, "Gagal mengambil data guru", e)
                            }
                    } else {
                        // Jika tidak ada teacherId, simpan tanpa data guru
                        saveLogbookWithAllData(studentId, studentName, "", "", deskripsi, tanggal)
                    }
                } else {
                    // Jika data siswa tidak ditemukan, simpan dengan data minimal
                    saveLogbookWithAllData(studentId, "", "", "", deskripsi, tanggal)
                    Log.e(TAG, "Data siswa tidak ditemukan")
                }
            }
            .addOnFailureListener { e ->
                binding.btnSimpanLogbook.isEnabled = true
                Toast.makeText(context, "Gagal menyimpan: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Gagal mengambil data siswa", e)
            }
    }

    // Fungsi pembantu untuk menyimpan logbook dengan semua data
    private fun saveLogbookWithAllData(
        studentId: String,
        studentName: String,
        teacherId: String,
        teacherName: String,
        deskripsi: String,
        tanggal: String
    ) {
        val data = hashMapOf(
            "studentId" to studentId,
            "studentName" to studentName,
            "teacherId" to teacherId,
            "teacherName" to teacherName,
            "deskripsi" to deskripsi,
            "tanggal" to tanggal,
            "timestamp" to com.google.firebase.Timestamp.now() // Tambahkan timestamp untuk pengurutan yang lebih baik
        )

        db.collection("logbook")
            .add(data)
            .addOnSuccessListener {
                Toast.makeText(context, "Logbook tersimpan", Toast.LENGTH_SHORT).show()
                binding.etDeskripsiKegiatan.text.clear()
                binding.btnSimpanLogbook.isEnabled = true
                // Data akan otomatis diperbarui melalui listener
            }
            .addOnFailureListener { e ->
                binding.btnSimpanLogbook.isEnabled = true
                Toast.makeText(context, "Gagal menyimpan: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Gagal menyimpan logbook", e)
            }
    }

    // Setup realtime listener untuk Firestore
    private fun setupRealtimeUpdates() {
        val studentId = currentStudentId ?: return

        // Hapus listener sebelumnya jika ada
        logbookListener?.remove()

        // Buat listener baru
        logbookListener = db.collection("logbook")
            .whereEqualTo("studentId", studentId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Listen failed.", error)
                    Toast.makeText(context, "Gagal memuat data: ${error.message}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                if (snapshot == null || snapshot.isEmpty) {
                    logbookList.clear()
                    adapter.notifyDataSetChanged()
                    updateEmptyState(true)
                    return@addSnapshotListener
                }

                logbookList.clear()
                for (doc in snapshot.documents) {
                    val id = doc.id
                    val tanggal = doc.getString("tanggal") ?: ""
                    val deskripsi = doc.getString("deskripsi") ?: ""
                    logbookList.add(LogbookItem(id, tanggal, deskripsi))
                }

                // Urutkan di sisi klien
                logbookList.sortByDescending { it.tanggal }
                adapter.notifyDataSetChanged()
                updateEmptyState(false)

                Log.d(TAG, "Logbook data updated in real-time: ${logbookList.size} items")
            }
    }

    // Metode ini disimpan untuk kompatibilitas tetapi tidak lagi diperlukan
    // karena kita menggunakan listener realtime
    fun loadLogbookData() {
        // Hanya memanggil setupRealtimeUpdates untuk memperbarui data
        setupRealtimeUpdates()
    }

    private fun updateEmptyState(isEmpty: Boolean) {
        binding.tvNoData.visibility = if (isEmpty) View.VISIBLE else View.GONE
    }
}