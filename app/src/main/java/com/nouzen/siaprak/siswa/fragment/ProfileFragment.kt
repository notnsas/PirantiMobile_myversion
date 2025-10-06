package com.nouzen.siaprak.siswa.fragment

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R
import com.nouzen.siaprak.landing.LoginActivity
import de.hdodenhof.circleimageview.CircleImageView
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

class ProfileFragment : Fragment() {

    private lateinit var tvNama: TextView
    private lateinit var tvEmail: TextView
    private lateinit var tvJurusan: TextView
    private lateinit var tvKelas: TextView
    private lateinit var tvGuru: TextView
    private lateinit var tvTempatPKL: TextView
    private lateinit var tvStatus: TextView
    private lateinit var ivFoto: CircleImageView
    private lateinit var btnEditFoto: Button
    private lateinit var btnLogout: Button
    private lateinit var progressBar: ProgressBar

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private var encodedImage: String = ""
    private var isDataLoaded = false

    // Tag untuk logging
    private val TAG = "ProfileFragment"

    // Date formatter untuk menghitung status PKL
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    // Image picker launcher
    private val getImage = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (it.resultCode == android.app.Activity.RESULT_OK) {
            val imgUri = it.data?.data
            imgUri?.let { uri ->
                try {
                    val bitmap = MediaStore.Images.Media.getBitmap(requireActivity().contentResolver, uri)
                    ivFoto.setImageBitmap(bitmap)
                    encodedImage = encodeImage(bitmap)

                    // Save image to SharedPreferences
                    saveImageToPrefs(encodedImage)

                    // Update profile image to Firestore
                    updateProfileImageToFirestore(encodedImage)
                } catch (e: Exception) {
                    Log.e(TAG, "Error loading image", e)
                    if (isAdded && context != null) {
                        Toast.makeText(context, "Gagal memuat gambar: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_profile, container, false)

        initViews(view)

        // Pastikan Firebase sudah diinisialisasi dengan benar
        try {
            FirebaseApp.initializeApp(requireContext())
        } catch (e: Exception) {
            Log.e(TAG, "Firebase initialization failed", e)
        }

        btnEditFoto.setOnClickListener {
            openGallery()
        }

        // Add logout button click listener
        btnLogout.setOnClickListener {
            showLogoutConfirmation()
        }

        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Check if we've already loaded data before
        if (!isDataLoaded) {
            // First load data from SharedPreferences to show immediately
            loadSavedImage()
            // Then load profile data from Firestore
            loadProfileData()
        }
    }

    override fun onResume() {
        super.onResume()
        // Always load the image when fragment resumes to prevent disappearing issue
        loadSavedImage()
        // Also refresh the PKL status when fragment resumes
        refreshPKLStatus()
    }

    private fun initViews(view: View) {
        tvNama = view.findViewById(R.id.tv_nama)
        tvEmail = view.findViewById(R.id.tv_email)
        tvJurusan = view.findViewById(R.id.tv_jurusan)
        tvKelas = view.findViewById(R.id.tv_kelas)
        tvGuru = view.findViewById(R.id.tv_guru)
        tvTempatPKL = view.findViewById(R.id.tv_tempat_pkl)
        tvStatus = view.findViewById(R.id.tv_status)
        ivFoto = view.findViewById(R.id.iv_foto)
        btnEditFoto = view.findViewById(R.id.btn_edit_foto)
        btnLogout = view.findViewById(R.id.btn_logout)
        progressBar = view.findViewById(R.id.progress_bar)
    }

    private fun loadProfileData() {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        // Get userEmail from SharedPreferences instead of directly using FirebaseAuth
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", android.content.Context.MODE_PRIVATE)
        val userEmail = sharedPref.getString("userEmail", null)
        val userId = sharedPref.getString("userId", null)

        if (userEmail != null) {
            // Show loading state
            showLoading(true)

            // Coba dengan userId jika tersedia, jika tidak gunakan email
            if (userId != null) {
                // Coba dapatkan data dengan userId terlebih dahulu
                db.collection("students")
                    .document(userId)
                    .get()
                    .addOnSuccessListener { document ->
                        // Check if fragment is still attached before processing
                        if (isAdded && context != null) {
                            if (document.exists()) {
                                // Proses data dari dokumen
                                processStudentData(document.id, document.data)
                            } else {
                                // Jika tidak ada dokumen dengan ID tersebut, coba dengan email
                                queryByEmail(userEmail)
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.e(TAG, "Error fetching student data by ID", e)
                        // Check if fragment is still attached before processing
                        if (isAdded && context != null) {
                            // Fallback ke query dengan email
                            queryByEmail(userEmail)
                        }
                    }
            } else {
                // Jika tidak ada userId, langsung query dengan email
                queryByEmail(userEmail)
            }
        } else {
            // User not logged in
            if (isAdded && context != null) {
                Toast.makeText(context, "Silakan login terlebih dahulu", Toast.LENGTH_SHORT).show()
                showLoading(false)
            }
        }
    }

    private fun queryByEmail(userEmail: String) {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        db.collection("students")
            .whereEqualTo("email", userEmail)
            .get()
            .addOnSuccessListener { documents ->
                // Check if fragment is still attached before processing
                if (isAdded && context != null) {
                    if (!documents.isEmpty) {
                        val document = documents.documents[0]
                        processStudentData(document.id, document.data)
                    } else {
                        Toast.makeText(context, "Data siswa tidak ditemukan", Toast.LENGTH_SHORT).show()
                        showLoading(false)
                    }
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Error fetching student data by email", e)
                // Check if fragment is still attached before processing
                if (isAdded && context != null) {
                    Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    showLoading(false)
                }
            }
    }

    private fun processStudentData(studentId: String, data: Map<String, Any>?) {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        if (data != null) {
            // Ambil data dari document
            val nama = data["name"] as? String ?: "-"
            val email = data["email"] as? String ?: "-"
            val jurusan = data["jurusan"] as? String ?: "-"
            val kelas = data["class"] as? String ?: "-"

            // Get dudiName and teacherName directly from student document
            val dudiName = data["dudiName"] as? String ?: "-"
            val teacherName = data["teacherName"] as? String ?: "-"

            // Get status from document, but we'll calculate PKL status based on dates
            val status = data["status"] as? String ?: "Aktif"
            val profileImage = data["profileImage"] as? String

            // Get PKL dates to calculate actual status
            val startDateStr = data["pkl_start_date"] as? String
            val endDateStr = data["pkl_end_date"] as? String

            // Update UI with retrieved data
            tvNama.text = nama
            tvEmail.text = email
            tvJurusan.text = jurusan
            tvKelas.text = kelas

            // Set dudiName and teacherName directly
            tvTempatPKL.text = dudiName
            tvGuru.text = teacherName

            // Calculate and set PKL status based on dates
            if (startDateStr != null && endDateStr != null) {
                calculateAndSetPKLStatus(startDateStr, endDateStr, studentId)
            } else {
                // If no dates available, use the status from document or default
                setPKLStatus(status)
            }

            // If profile image exists in Firestore, update the SharedPreferences
            if (!profileImage.isNullOrEmpty()) {
                encodedImage = profileImage
                saveImageToPrefs(profileImage)
                val bitmap = decodeImage(profileImage)
                bitmap?.let {
                    ivFoto.setImageBitmap(it)
                }
            }

            // Mark data as loaded
            isDataLoaded = true
        }

        // Hide loading after data is loaded
        showLoading(false)
    }

    // Menambahkan method untuk menghitung dan mengatur status PKL
    private fun calculateAndSetPKLStatus(startDateStr: String, endDateStr: String, studentId: String) {
        try {
            val startDate = dateFormat.parse(startDateStr)
            val endDate = dateFormat.parse(endDateStr)
            val today = Calendar.getInstance().time

            if (startDate != null && endDate != null) {
                val status = when {
                    today.before(startDate) -> "Belum Dimulai"
                    today.after(endDate) -> "Selesai"
                    else -> "Aktif"
                }

                // Set status in UI
                setPKLStatus(status)

                // Update status in database if different from current
                updatePKLStatusInDatabase(studentId, status)
            } else {
                setPKLStatus("Aktif") // Default status
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing PKL dates", e)
            setPKLStatus("Aktif") // Default status on error
        }
    }

    // Method untuk mengatur tampilan status PKL
    private fun setPKLStatus(status: String) {
        // Check if fragment is still attached and views are initialized
        if (!isAdded || context == null || !::tvStatus.isInitialized) {
            return
        }

        tvStatus.text = status

        // Set background and text color based on status
        when (status.toLowerCase(Locale.getDefault())) {
            "selesai" -> {
                tvStatus.setBackgroundResource(R.drawable.badge_completed)
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
            }
            "aktif" -> {
                tvStatus.setBackgroundResource(R.drawable.badge_active)
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
            }
            else -> {
                // Default appearance
                tvStatus.setBackgroundResource(R.drawable.badge_active)
                tvStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.white))
            }
        }
    }

    // Method untuk memperbarui status PKL di database
    private fun updatePKLStatusInDatabase(studentId: String, status: String) {
        val statusUpdate = mapOf("status" to status, "pkl_status" to status)

        db.collection("students").document(studentId)
            .update(statusUpdate)
            .addOnSuccessListener {
                Log.d(TAG, "PKL status updated to: $status in profile")
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Error updating PKL status in profile", e)
                // Try updating in studentAssignments as fallback
                db.collection("studentAssignments")
                    .whereEqualTo("studentId", studentId)
                    .get()
                    .addOnSuccessListener { documents ->
                        if (!documents.isEmpty) {
                            val assignmentId = documents.documents[0].id
                            db.collection("studentAssignments").document(assignmentId)
                                .update(statusUpdate)
                                .addOnSuccessListener {
                                    Log.d(TAG, "PKL status updated in assignments: $status")
                                }
                                .addOnFailureListener { error ->
                                    Log.w(TAG, "Error updating PKL status in assignments", error)
                                }
                        }
                    }
            }
    }

    // Method untuk refresh status PKL ketika fragment di-resume
    private fun refreshPKLStatus() {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", android.content.Context.MODE_PRIVATE)
        val userId = sharedPref.getString("userId", null)

        if (userId != null) {
            db.collection("students").document(userId)
                .get()
                .addOnSuccessListener { document ->
                    // Check if fragment is still attached before processing
                    if (isAdded && context != null && document.exists()) {
                        val startDateStr = document.getString("pkl_start_date")
                        val endDateStr = document.getString("pkl_end_date")

                        if (startDateStr != null && endDateStr != null) {
                            calculateAndSetPKLStatus(startDateStr, endDateStr, userId)
                        }
                    }
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Error refreshing PKL status", e)
                }
        }
    }

    private fun openGallery() {
        try {
            val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            getImage.launch(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening gallery", e)
            if (isAdded && context != null) {
                Toast.makeText(context, "Gagal membuka galeri: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun encodeImage(bitmap: Bitmap): String {
        val baos = ByteArrayOutputStream()
        // Compress with better quality (80 instead of 70)
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos)
        val bytes = baos.toByteArray()
        return Base64.encodeToString(bytes, Base64.DEFAULT)
    }

    private fun decodeImage(encodedImage: String): Bitmap? {
        return try {
            val bytes = Base64.decode(encodedImage, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding image", e)
            null
        }
    }

    private fun saveImageToPrefs(encodedImage: String) {
        try {
            // Check if fragment is still attached
            if (!isAdded || context == null) {
                return
            }

            val prefs = requireActivity().getSharedPreferences("ProfilePrefs", android.content.Context.MODE_PRIVATE)
            val editor = prefs.edit()

            // Get userEmail from SharedPreferences instead of using FirebaseAuth
            val sharedPref = requireActivity().getSharedPreferences("UserPrefs", android.content.Context.MODE_PRIVATE)
            val userEmail = sharedPref.getString("userEmail", null)

            if (userEmail != null) {
                editor.putString("profile_image_$userEmail", encodedImage)
                editor.apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error saving image to preferences", e)
        }
    }

    private fun loadSavedImage() {
        try {
            // Check if fragment is still attached
            if (!isAdded || context == null) {
                return
            }

            // Get userEmail from SharedPreferences instead of using FirebaseAuth
            val sharedPref = requireActivity().getSharedPreferences("UserPrefs", android.content.Context.MODE_PRIVATE)
            val userEmail = sharedPref.getString("userEmail", null)

            if (userEmail != null) {
                val prefs = requireActivity().getSharedPreferences("ProfilePrefs", android.content.Context.MODE_PRIVATE)
                val savedImage = prefs.getString("profile_image_$userEmail", "")

                if (savedImage != null && savedImage.isNotEmpty()) {
                    val bitmap = decodeImage(savedImage)
                    bitmap?.let {
                        ivFoto.setImageBitmap(it)
                        encodedImage = savedImage
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading saved image", e)
        }
    }

    private fun updateProfileImageToFirestore(encodedImage: String) {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        showLoading(true)

        // Get userEmail and userId from SharedPreferences
        val sharedPref = requireActivity().getSharedPreferences("UserPrefs", android.content.Context.MODE_PRIVATE)
        val userEmail = sharedPref.getString("userEmail", null)
        val userId = sharedPref.getString("userId", null)

        // Metode 1: Jika kita memiliki userId langsung
        if (userId != null) {
            updateImageWithRetry(userId, encodedImage)
        }
        // Metode 2: Jika hanya memiliki email, cari userId terlebih dahulu
        else if (userEmail != null) {
            db.collection("students")
                .whereEqualTo("email", userEmail)
                .get()
                .addOnSuccessListener { documents ->
                    // Check if fragment is still attached before processing
                    if (isAdded && context != null) {
                        if (!documents.isEmpty) {
                            val document = documents.documents[0]
                            val studentId = document.id

                            // Simpan userId untuk penggunaan berikutnya
                            sharedPref.edit().putString("userId", studentId).apply()

                            // Update gambar dengan student ID yang ditemukan
                            updateImageWithRetry(studentId, encodedImage)
                        } else {
                            showLoading(false)
                            Toast.makeText(context, "Data siswa tidak ditemukan", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .addOnFailureListener { e ->
                    Log.e(TAG, "Error finding student by email", e)
                    // Check if fragment is still attached before processing
                    if (isAdded && context != null) {
                        showLoading(false)
                        Toast.makeText(context, "Gagal mencari data siswa: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
        } else {
            showLoading(false)
            if (isAdded && context != null) {
                Toast.makeText(context, "Tidak ada data pengguna yang tersimpan", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Menambahkan fungsi baru untuk mengupdate dengan logika retry
    private fun updateImageWithRetry(studentId: String, encodedImage: String) {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        // Pertama coba dengan akses langsung (optimis)
        db.collection("students").document(studentId)
            .update("profileImage", encodedImage)
            .addOnSuccessListener {
                // Check if fragment is still attached before showing toast
                if (isAdded && context != null) {
                    Toast.makeText(context, "Foto profil berhasil diperbarui", Toast.LENGTH_SHORT).show()
                    showLoading(false)
                }
            }
            .addOnFailureListener { e ->
                // Check if fragment is still attached before processing
                if (!isAdded || context == null) {
                    return@addOnFailureListener
                }

                // Jika error terjadi, coba pakai metode fallback
                if (e is com.google.firebase.firestore.FirebaseFirestoreException &&
                    e.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED) {

                    Log.w(TAG, "Permission denied with direct update, trying fallback method...")

                    // Fallback: Coba gunakan cloud function atau endpoint tambahan dengan token auth
                    // Untuk sementara, simpan hanya secara lokal
                    saveImageToPrefs(encodedImage)
                    Toast.makeText(context, "Foto tersimpan secara lokal. Sinkronisasi gagal: ${e.message}",
                        Toast.LENGTH_LONG).show()
                    showLoading(false)

                    // Tampilkan dialog petunjuk
                    showPermissionErrorDialog()
                } else {
                    Log.e(TAG, "Error updating profile image", e)
                    Toast.makeText(context, "Gagal memperbarui di server: ${e.message}", Toast.LENGTH_SHORT).show()
                    showLoading(false)
                }
            }
    }

    // Dialog untuk menampilkan petunjuk ketika error izin terjadi
    private fun showPermissionErrorDialog() {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        val builder = android.app.AlertDialog.Builder(requireContext())
        builder.setTitle("Tidak dapat mengupdate foto profil")
            .setMessage("Aplikasi tidak memiliki izin yang cukup untuk mengupdate foto profil. Silakan hubungi administrator sistem untuk mendapatkan bantuan.")
            .setPositiveButton("OK") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    // Show logout confirmation dialog
    private fun showLogoutConfirmation() {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        val builder = android.app.AlertDialog.Builder(requireContext())
        builder.setTitle("Konfirmasi Logout")
            .setMessage("Apakah Anda yakin ingin keluar dari aplikasi?")
            .setPositiveButton("Ya") { dialog, _ ->
                performLogout()
                dialog.dismiss()
            }
            .setNegativeButton("Tidak") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    // Perform the actual logout
    private fun performLogout() {
        // Check if fragment is still attached
        if (!isAdded || context == null) {
            return
        }

        showLoading(true)

        try {
            // Sign out from Firebase Auth
            auth.signOut()

            // Clear SharedPreferences data
            clearUserData()

            // Navigate to Login Activity
            val intent = Intent(requireActivity(), LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            requireActivity().finish()

            Toast.makeText(context, "Berhasil logout", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e(TAG, "Error during logout", e)
            if (isAdded && context != null) {
                Toast.makeText(context, "Gagal logout: ${e.message}", Toast.LENGTH_SHORT).show()
                showLoading(false)
            }
        }
    }

    // Clear all user data from SharedPreferences
    private fun clearUserData() {
        try {
            // Check if fragment is still attached
            if (!isAdded || context == null) {
                return
            }

            // Clear UserPrefs
            val userPrefs = requireActivity().getSharedPreferences("UserPrefs", android.content.Context.MODE_PRIVATE)
            userPrefs.edit().clear().apply()

            // Clear ProfilePrefs
            val profilePrefs = requireActivity().getSharedPreferences("ProfilePrefs", android.content.Context.MODE_PRIVATE)
            profilePrefs.edit().clear().apply()

            // You can add any other SharedPreferences that need to be cleared
        } catch (e: Exception) {
            Log.e(TAG, "Error clearing user data", e)
        }
    }

    private fun showLoading(isLoading: Boolean) {
        if (::progressBar.isInitialized && isAdded && context != null) {
            progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        }
    }
}