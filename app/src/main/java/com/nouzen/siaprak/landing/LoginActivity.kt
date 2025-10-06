package com.nouzen.siaprak.landing

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R
import com.nouzen.siaprak.databinding.ActivityLoginBinding
import com.nouzen.siaprak.dudi.DudiMainActivity
import com.nouzen.siaprak.guru.GuruMainActivity
import com.nouzen.siaprak.siswa.SiswaMainActivity

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var db: FirebaseFirestore

    companion object {
        private const val TAG = "LoginActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Inisialisasi Firestore
        db = FirebaseFirestore.getInstance()

        // Check if user is already logged in
        checkUserSession()

        setupRoleDropdown()
        setupClickListeners()
    }

    private fun checkUserSession() {
        val sharedPref = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        val isLoggedIn = sharedPref.getBoolean("isLoggedIn", false)

        if (isLoggedIn) {
            val role = sharedPref.getString("userRole", "")
            navigateBasedOnRole(role ?: "")
        }
    }

    private fun setupRoleDropdown() {
        val roles = arrayOf("Siswa", "Guru", "DUDI")
        val adapter = ArrayAdapter(this, R.layout.item_dropdown_role, roles)
        binding.dropdownRole.setAdapter(adapter)
    }

    private fun setupClickListeners() {
        binding.btnLogin.setOnClickListener {
            validateAndLogin()
        }

        binding.tvForgotPassword.setOnClickListener {
            // Navigasi ke halaman lupa password
            startActivity(Intent(this, ForgotPassActivity::class.java))
        }
    }

    private fun validateAndLogin() {
        val selectedRole = binding.dropdownRole.text.toString()
        val email = binding.etEmail.text.toString()
        val password = binding.etPassword.text.toString()

        // Validasi input
        if (selectedRole.isEmpty()) {
            binding.tilRole.error = "Pilih role terlebih dahulu"
            return
        } else {
            binding.tilRole.error = null
        }

        if (email.isEmpty()) {
            binding.tilEmail.error = "Email tidak boleh kosong"
            return
        } else {
            binding.tilEmail.error = null
        }

        if (password.isEmpty()) {
            binding.tilPassword.error = "Password tidak boleh kosong"
            return
        } else {
            binding.tilPassword.error = null
        }

        // Tampilkan loading
        showLoading(true)

        // Konversi role ke nama collection yang sesuai di Firestore
        val collectionName = when (selectedRole) {
            "Siswa" -> "students"
            "Guru" -> "teachers"
            "DUDI" -> "dudi"
            else -> ""
        }

        // Login menggunakan Firestore dengan penanganan kesalahan yang lebih baik
        db.collection(collectionName)
            .whereEqualTo("email", email)
            .get()
            .addOnSuccessListener { documents ->
                if (documents.isEmpty) {
                    // Email tidak ditemukan
                    showLoading(false)
                    binding.tilEmail.error = "Email tidak terdaftar sebagai $selectedRole"
                } else {
                    // Verifikasi password
                    val user = documents.documents[0]
                    val storedPassword = user.getString("password")

                    if (storedPassword == password) {
                        // Password cocok, login berhasil
                        Log.d(TAG, "Login berhasil: ${user.id}")

                        // Simpan userId dan data lain untuk keperluan session
                        val userId = user.id
                        val userName = user.getString("name") ?: ""
                        saveUserSession(userId, selectedRole, email, userName)

                        // Navigasi ke halaman sesuai role
                        showLoading(false)
                        Toast.makeText(this, "Login berhasil", Toast.LENGTH_SHORT).show()
                        navigateBasedOnRole(selectedRole)
                    } else {
                        // Password tidak cocok
                        showLoading(false)
                        binding.tilPassword.error = "Password tidak valid"
                    }
                }
            }
            .addOnFailureListener { e ->
                showLoading(false)
                Toast.makeText(
                    this,
                    "Gagal login: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
                Log.e(TAG, "Error logging in", e)
            }
    }

    private fun saveUserSession(userId: String, role: String, email: String, name: String) {
        // Simpan data user ke SharedPreferences untuk session management yang lebih lengkap
        val sharedPref = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        with(sharedPref.edit()) {
            putString("userId", userId)
            putString("userRole", role)
            putString("userEmail", email)
            putString("userName", name)
            putBoolean("isLoggedIn", true)
            apply()
        }
    }

    private fun navigateBasedOnRole(role: String) {
        val intent = when (role) {
            "Siswa" -> Intent(this, SiswaMainActivity::class.java)
            "Guru" -> Intent(this, GuruMainActivity::class.java)
            "DUDI" -> Intent(this, DudiMainActivity::class.java)
            else -> null
        }

        if (intent != null) {
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        } else {
            Toast.makeText(this, "Role tidak valid", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showLoading(isLoading: Boolean) {
        binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !isLoading
    }
}