package com.nouzen.siaprak.siswa.absensi

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import com.nouzen.siaprak.R
import kotlinx.coroutines.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import kotlinx.coroutines.tasks.await

class FaceRecognitionActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var tvInstruction: TextView
    private lateinit var tvLivenessStatus: TextView
    private lateinit var btnCapture: MaterialButton
    private lateinit var btnRetry: MaterialButton
    private lateinit var progressBar: ProgressBar

    private val db = FirebaseFirestore.getInstance()
    private lateinit var faceRecognitionManager: FaceRecognitionManager
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var studentId: String

    private var imageCapture: ImageCapture? = null
    private var isProcessing = false
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    companion object {
        private const val REQUEST_CODE_PERMISSIONS = 10
        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
        private const val TAG = "FaceRecognition"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_face_recognition)

        // Get student ID from SharedPreferences
        val sharedPref = getSharedPreferences("UserPrefs", MODE_PRIVATE)
        studentId = sharedPref.getString("userId", "") ?: ""

        if (studentId.isEmpty()) {
            Toast.makeText(this, "Session invalid", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        initializeViews()
        // Pass context to FaceRecognitionManager
        faceRecognitionManager = FaceRecognitionManager(this, db)
        cameraExecutor = Executors.newSingleThreadExecutor()

        if (allPermissionsGranted()) {
            checkFaceRegistration()
        } else {
            ActivityCompat.requestPermissions(
                this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS
            )
        }

        btnCapture.setOnClickListener {
            if (!isProcessing) {
                captureAndProcessFace()
            }
        }

        btnRetry.setOnClickListener {
            resetUI()
            startCamera()
        }
    }

    private fun initializeViews() {
        previewView = findViewById(R.id.preview_view)
        tvInstruction = findViewById(R.id.tv_instruction)
        tvLivenessStatus = findViewById(R.id.tv_liveness_status)
        btnCapture = findViewById(R.id.btn_capture)
        btnRetry = findViewById(R.id.btn_retry)
        progressBar = findViewById(R.id.progress_bar)

        btnRetry.visibility = View.GONE
    }

    private fun checkFaceRegistration() {
        scope.launch {
            try {
                val isRegistered = withContext(Dispatchers.IO) {
                    faceRecognitionManager.isFaceRegistered(studentId)
                }

                if (isRegistered) {
                    tvInstruction.text = "Arahkan wajah ke kamera untuk verifikasi"
                    btnCapture.text = "Verifikasi Wajah"
                } else {
                    tvInstruction.text = "Daftarkan wajah Anda terlebih dahulu"
                    btnCapture.text = "Daftarkan Wajah"
                }

                startCamera()
            } catch (e: Exception) {
                Toast.makeText(this@FaceRecognitionActivity,
                    "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                Log.e(TAG, "Error checking face registration", e)
            }
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                // Try front camera first, fall back to back camera if not available
                val cameraSelector = if (hasCamera(cameraProvider, CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    Log.w(TAG, "Front camera not available, using back camera")
                    Toast.makeText(this, "Kamera depan tidak tersedia, menggunakan kamera belakang", Toast.LENGTH_SHORT).show()
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                // Unbind all use cases before rebinding
                cameraProvider.unbindAll()

                // Bind use cases to camera
                cameraProvider.bindToLifecycle(
                    this, cameraSelector, preview, imageCapture
                )

            } catch (e: Exception) {
                Log.e(TAG, "Use case binding failed", e)
                runOnUiThread {
                    Toast.makeText(
                        this,
                        "Gagal membuka kamera: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()

                    // Show error in UI
                    tvLivenessStatus.visibility = View.VISIBLE
                    tvLivenessStatus.text = "Kamera tidak tersedia"
                    tvLivenessStatus.setTextColor(getColor(android.R.color.holo_red_light))
                    btnCapture.isEnabled = false
                }
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun hasCamera(cameraProvider: ProcessCameraProvider, cameraSelector: CameraSelector): Boolean {
        return try {
            cameraProvider.hasCamera(cameraSelector)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking camera availability", e)
            false
        }
    }

    private fun captureAndProcessFace() {
        val imageCapture = imageCapture ?: return

        isProcessing = true
        showLoading(true)
        tvLivenessStatus.visibility = View.VISIBLE
        tvLivenessStatus.text = "Memproses..."

        imageCapture.takePicture(
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(imageProxy: ImageProxy) {
                    val bitmap = imageProxyToBitmap(imageProxy)
                    imageProxy.close()

                    if (bitmap != null) {
                        processFace(bitmap)
                    } else {
                        showError("Gagal mengambil gambar")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    showError("Error: ${exception.message}")
                }
            }
        )
    }

    private fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        val bitmap = imageProxy.toBitmap()
        val matrix = Matrix()
        matrix.postRotate(imageProxy.imageInfo.rotationDegrees.toFloat())

        // Mirror the image for front camera
        matrix.postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)

        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun processFace(bitmap: Bitmap) {
        scope.launch {
            try {
                tvLivenessStatus.text = "Mendeteksi wajah..."

                // Detect face
                val face = withContext(Dispatchers.IO) {
                    faceRecognitionManager.detectFace(bitmap)
                }

                if (face == null) {
                    showError("Wajah tidak terdeteksi. Pastikan wajah Anda terlihat jelas.")
                    return@launch
                }

                tvLivenessStatus.text = "Memeriksa liveness..."

                // Check liveness
                val livenessResult = faceRecognitionManager.checkLiveness(face)
                tvLivenessStatus.text = livenessResult.message

                if (!livenessResult.isLive) {
                    showError(livenessResult.message)
                    return@launch
                }

                tvLivenessStatus.text = "Mengekstrak fitur wajah..."

                // Extract face features using TFLite model
                val faceFeatures = withContext(Dispatchers.IO) {
                    faceRecognitionManager.extractFaceFeatures(face, bitmap)
                }

                // Check if this is registration or verification
                val isRegistered = withContext(Dispatchers.IO) {
                    faceRecognitionManager.isFaceRegistered(studentId)
                }

                if (isRegistered) {
                    tvLivenessStatus.text = "Memverifikasi wajah..."

                    // Verify face
                    val isVerified = withContext(Dispatchers.IO) {
                        faceRecognitionManager.verifyFace(studentId, faceFeatures)
                    }

                    if (isVerified) {
                        tvLivenessStatus.text = "✓ Verifikasi berhasil!"
                        tvLivenessStatus.setTextColor(getColor(R.color.attendance_present))
//                        recordAttendance()
                    } else {
                        showError("Wajah tidak cocok. Silakan coba lagi atau daftar ulang.")
                    }
                } else {
                    tvLivenessStatus.text = "Mendaftarkan wajah..."

                    // Register face
                    val success = withContext(Dispatchers.IO) {
                        faceRecognitionManager.registerFace(studentId, faceFeatures)
                    }

                    if (success) {
                        tvLivenessStatus.text = "✓ Wajah berhasil didaftarkan!"
                        tvLivenessStatus.setTextColor(getColor(R.color.attendance_present))
                        Toast.makeText(this@FaceRecognitionActivity,
                            "Wajah berhasil didaftarkan. Silakan verifikasi untuk absen.",
                            Toast.LENGTH_LONG).show()

                        // Update UI for verification
                        delay(2000)
                        tvInstruction.text = "Arahkan wajah ke kamera untuk verifikasi"
                        btnCapture.text = "Verifikasi Wajah"
                        resetUI()
                        startCamera()
                    } else {
                        showError("Gagal mendaftarkan wajah. Silakan coba lagi.")
                    }
                }

            } catch (e: Exception) {
                Log.e(TAG, "Error processing face", e)
                showError("Error: ${e.message}")
            }
        }
    }

    private fun recordAttendance() {
        scope.launch {
            try {
                // Get student's DUDI assignment
                val assignments = withContext(Dispatchers.IO) {
                    db.collection("studentAssignments")
                        .whereEqualTo("studentId", studentId)
                        .get()
                        .await()
                }

                if (assignments.isEmpty) {
                    showError("Anda belum terdaftar di tempat magang")
                    return@launch
                }

                val assignment = assignments.documents[0]
                val dudiId = assignment.getString("dudiId") ?: return@launch

                // Get DUDI information
                val dudiDoc = withContext(Dispatchers.IO) {
                    db.collection("dudi").document(dudiId).get().await()
                }

                if (!dudiDoc.exists()) {
                    showError("Data tempat magang tidak ditemukan")
                    return@launch
                }

                val company = dudiDoc.getString("company") ?: "Tidak diketahui"
                val location = dudiDoc.getString("location") ?: ""

                // Record attendance
                val timestamp = Timestamp.now()
                val attendanceData = hashMapOf(
                    "studentId" to studentId,
                    "dudiId" to dudiId,
                    "dudiName" to company,
                    "company" to company,
                    "location" to location,
                    "timestamp" to timestamp,
                    "type" to "face_recognition",
                    "status" to "hadir"
                )

                withContext(Dispatchers.IO) {
                    db.collection("attendance").add(attendanceData).await()
                }

                Toast.makeText(this@FaceRecognitionActivity,
                    "Absensi berhasil dicatat!", Toast.LENGTH_SHORT).show()

                delay(1500)
                finish()

            } catch (e: Exception) {
                Log.e(TAG, "Error recording attendance", e)
                showError("Gagal mencatat absensi: ${e.message}")
            }
        }
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
        btnCapture.isEnabled = !show
    }

    private fun showError(message: String) {
        isProcessing = false
        showLoading(false)
        tvLivenessStatus.text = message
        tvLivenessStatus.setTextColor(getColor(android.R.color.holo_red_light))
        btnRetry.visibility = View.VISIBLE
        btnCapture.visibility = View.GONE
    }

    private fun resetUI() {
        isProcessing = false
        showLoading(false)
        tvLivenessStatus.visibility = View.GONE
        btnRetry.visibility = View.GONE
        btnCapture.visibility = View.VISIBLE
        btnCapture.isEnabled = true
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (allPermissionsGranted()) {
                checkFaceRegistration()
            } else {
                Toast.makeText(this, "Izin kamera diperlukan", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        faceRecognitionManager.release() // Release TFLite interpreter
        scope.cancel()
    }
}


// Extension function untuk convert ImageProxy ke Bitmap
fun ImageProxy.toBitmap(): Bitmap {
    val buffer: ByteBuffer = planes[0].buffer
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}