package com.nouzen.siaprak.landing

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.databinding.ActivityForgotPassBinding

class ForgotPassActivity : AppCompatActivity() {
    private lateinit var binding: ActivityForgotPassBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var firestore: FirebaseFirestore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityForgotPassBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        firestore = FirebaseFirestore.getInstance()

        setupClickListeners()
    }

    private fun setupClickListeners() {
        binding.btnResetPassword.setOnClickListener {
            resetPassword()
        }

        binding.btnBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    private fun resetPassword() {
        val email = binding.etEmail.text.toString().trim()

        if (email.isEmpty()) {
            binding.tilEmail.error = "Email tidak boleh kosong"
            return
        } else {
            binding.tilEmail.error = null
        }

        showLoading(true)

        // Check if the email exists in the Firestore database
        checkEmailExistsInFirestore(email) { exists ->
            if (exists) {
                // If email exists, send password reset email
                sendPasswordResetEmail(email)
            } else {
                // If email doesn't exist, show an error message
                showLoading(false)
                Toast.makeText(
                    this,
                    "Email tidak terdaftar dalam sistem",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun checkEmailExistsInFirestore(email: String, callback: (Boolean) -> Unit) {
        val collections = listOf("students", "teachers")
        var checkCount = 0
        var foundEmail = false

        for (collection in collections) {
            firestore.collection(collection)
                .whereEqualTo("email", email)
                .get()
                .addOnSuccessListener { documents ->
                    if (!documents.isEmpty) {
                        foundEmail = true
                    }

                    checkCount++
                    if (checkCount == collections.size) {
                        // All collections have been checked
                        callback(foundEmail)
                    }
                }
                .addOnFailureListener { e ->
                    checkCount++
                    if (checkCount == collections.size) {
                        // All collections have been checked
                        callback(foundEmail)
                    }
                }
        }
    }

    private fun sendPasswordResetEmail(email: String) {
        auth.sendPasswordResetEmail(email)
            .addOnCompleteListener { task ->
                showLoading(false)
                if (task.isSuccessful) {
                    Toast.makeText(
                        this,
                        "Email reset password telah dikirim ke $email",
                        Toast.LENGTH_LONG
                    ).show()
                    finish()
                } else {
                    Toast.makeText(
                        this,
                        "Gagal mengirim email reset password: ${task.exception?.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
    }

    private fun showLoading(isLoading: Boolean) {
        binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        binding.btnResetPassword.isEnabled = !isLoading
    }
}