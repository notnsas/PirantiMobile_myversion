package com.nouzen.siaprak.siswa.absensi

import android.content.Context
import android.graphics.Bitmap
import androidx.camera.core.impl.utils.ContextUtil.getApplicationContext
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.nouzen.siaprak.MainActivity
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.Tensor
import org.pytorch.torchvision.TensorImageUtils
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.sqrt
import org.pytorch.LiteModuleLoader
import java.io.IOException


class FaceRecognitionManager(private val context: Context, private val db: FirebaseFirestore) {

    // --- KONFIGURASI DETEKTOR ---
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.15f)
            .enableTracking()
            .build()
    )

    // --- VARIABEL MODEL ---
    private var module: Module? = null // Pakai Module standard (bukan Lite)
    private val inputSize = 112
    private val threshold = 0.73f

    // --- NORMALISASI (SAMA PERSIS DENGAN PYTHON) ---
    // TensorImageUtils akan otomatis:
    // 1. Convert Bitmap (0-255) menjadi Float (0.0 - 1.0)
    // 2. Kurangi Mean
    // 3. Bagi Std
    // Ini COCOK dengan transforms.Normalize(mean=[0.485...], std=[0.229...]) di Python.
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    init {
        try {
            // Load model .pt (Standard)
//            module = loadModel("mobilefacenet_pure.pt")
//            module = loadModel("mobilefacenet_mobile.ptl")
            module = LiteModuleLoader.load(assetFilePath(context, "mobilefacenet_mobile.ptl"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    @Throws(IOException::class)
    fun assetFilePath(context: Context, assetName: String): String {
        val file = File(context.filesDir, assetName)

        // If file already exists, return its path
        if (file.exists() && file.length() > 0) {
            return file.absolutePath
        }

        // Copy from assets to internal storage
        context.assets.open(assetName).use { inputStream ->
            FileOutputStream(file).use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }

        return file.absolutePath
    }
    // Fungsi Load Model Standard (Module.load)
    private fun loadModel(modelName: String): Module {
        val file = File(context.filesDir, modelName)
        if (!file.exists()) {
            context.assets.open(modelName).use { inputStream ->
                FileOutputStream(file).use { outputStream ->
                    val buffer = ByteArray(4 * 1024)
                    var read: Int
                    while (inputStream.read(buffer).also { read = it } != -1) {
                        outputStream.write(buffer, 0, read)
                    }
                    outputStream.flush()
                }
            }
        }
        // PENTING: Gunakan Module.load (bukan LiteModuleLoader)
        return Module.load(file.absolutePath)
    }

    suspend fun detectFace(bitmap: Bitmap): Face? = suspendCoroutine { continuation ->
        val image = InputImage.fromBitmap(bitmap, 0)
        detector.process(image)
            .addOnSuccessListener { faces -> continuation.resume(faces.firstOrNull()) }
            .addOnFailureListener { continuation.resume(null) }
    }

    fun checkLiveness(face: Face): LivenessResult {
        val leftEye = face.leftEyeOpenProbability ?: 0f
        val rightEye = face.rightEyeOpenProbability ?: 0f
        val rotY = face.headEulerAngleY
        val rotZ = face.headEulerAngleZ

        val isOpen = leftEye > 0.5f && rightEye > 0.5f
        val isStraight = Math.abs(rotY) < 20 && Math.abs(rotZ) < 20
        val conf = (leftEye + rightEye) / 2f

        return when {
            !isOpen -> LivenessResult(false, conf, "Buka kedua mata")
            !isStraight -> LivenessResult(false, conf, "Hadapkan wajah ke depan")
            conf < 0.6f -> LivenessResult(false, conf, "Wajah kurang jelas")
            else -> LivenessResult(true, conf, "Wajah terdeteksi")
        }
    }

    // --- FUNGSI DEBUG (Opsional) ---
    private fun saveTensorToFile(tensor: Tensor, fileName: String) {
        try {
            val floatArray = tensor.dataAsFloatArray
            val dataString = floatArray.joinToString(",")
            val file = File(context.externalCacheDir, fileName)
            file.writeText(dataString)
            android.util.Log.d("FaceDebug", "Tensor saved: ${file.absolutePath}")
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun saveFloatArrayToFile(data: FloatArray, fileName: String) {
        try {
            val dataString = data.joinToString(",")
            val file = File(context.externalCacheDir, fileName)
            file.writeText(dataString)
            android.util.Log.d("FaceDebug", "Array saved: ${file.absolutePath}")
        } catch (e: Exception) { e.printStackTrace() }
    }

    // =========================================================================
    // 1. EXTRACT FEATURES (Mengembalikan Array Angka Murni)
    // =========================================================================
    fun extractFaceFeatures(face: Face, bitmap: Bitmap): FloatArray {
        android.util.Log.d("FaceRecognition", "sebelum load")
        if (module == null) throw Exception("Model error")

        // A. Crop Wajah
        val faceBitmap = cropFace(bitmap, face.boundingBox)

        // B. Resize ke 112x112
        val resizedBitmap = Bitmap.createScaledBitmap(faceBitmap, inputSize, inputSize, true)

        // C. Pastikan ARGB_8888 (Mencegah input hitam pada beberapa device)
        val finalBitmap = resizedBitmap.copy(Bitmap.Config.ARGB_8888, true)
        android.util.Log.d("FaceRecognition", "sebelum input tensor")

        // D. Input Tensor (Preprocessing ImageNet)
        // Fungsi ini otomatis melakukan: (Pixel[0-255] / 255.0 - Mean) / Std
        val inputTensor = TensorImageUtils.bitmapToFloat32Tensor(
            finalBitmap,
            MEAN,
            STD
        )
        android.util.Log.d("FaceRecognition", "Ssebelum model")
        // Debug: Simpan input tensor untuk dicek di Python (harus sama persis)
        saveTensorToFile(inputTensor, "DEBUG_0_InputTensor.txt")

        // E. Inference (.pt Standard)
        val outputTensor = module!!.forward(IValue.from(inputTensor)).toTensor()
        android.util.Log.d("FaceRecognition", "udh model")
        // Debug: Simpan output tensor
        saveTensorToFile(outputTensor, "DEBUG_1_OutputTensor.txt")

        // F. Get Embedding Float Array
        val embedding = outputTensor.dataAsFloatArray

        // G. Normalize L2 (Penting!)
        val normalizedEmbedding = normalizeEmbedding(embedding)

        // Debug: Simpan hasil akhir (ini yang masuk DB)
        saveFloatArrayToFile(normalizedEmbedding, "DEBUG_3_Normalized.txt")

        // KEMBALIKAN ARRAY ANGKA (JANGAN DIUBAH KE STRING BASE64)
        return normalizedEmbedding
    }

    private fun cropFace(bitmap: Bitmap, box: android.graphics.Rect): Bitmap {
        val pad = 0.0f
        val w = box.width(); val h = box.height()
        val px = (w * pad).toInt(); val py = (h * pad).toInt()
        val l = (box.left - px).coerceAtLeast(0)
        val t = (box.top - py).coerceAtLeast(0)
        val r = (box.right + px).coerceAtMost(bitmap.width)
        val b = (box.bottom + py).coerceAtMost(bitmap.height)
        return Bitmap.createBitmap(bitmap, l, t, r - l, b - t)
    }

    private fun normalizeEmbedding(v: FloatArray): FloatArray {
        var sum = 0.0
        for (x in v) sum += (x * x)
        val norm = Math.sqrt(sum).toFloat()
        // Cegah pembagian nol
        val safeNorm = if (norm > 0) norm else 1.0f
        return FloatArray(v.size) { v[it] / safeNorm }
    }

    // =========================================================================
    // 2. REGISTER (Simpan List<Float> ke Firebase)
    // =========================================================================
    suspend fun registerFace(studentId: String, faceFeatures: FloatArray): Boolean =
        suspendCoroutine { continuation ->
            // Ubah ke List agar Firebase menyimpannya sebagai Array [0.1, 0.2...]
            val featuresList = faceFeatures.toList()

            val faceData = hashMapOf(
                "studentId" to studentId,
                "faceEmbedding" to featuresList,
                "lastUpdated" to System.currentTimeMillis(),
                "isRegistered" to true
            )

            db.collection("faceData").document(studentId).set(faceData)
                .addOnSuccessListener { continuation.resume(true) }
                .addOnFailureListener { continuation.resume(false) }
        }

    // =========================================================================
    // 3. VERIFY (Ambil List<Float> & Hitung Cosine)
    // =========================================================================
    suspend fun verifyFace(studentId: String, currentFeatures: FloatArray): Boolean =
        suspendCoroutine { continuation ->
            db.collection("faceData").document(studentId).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        try {
                            // Ambil data sebagai List Number dari Firebase
                            val storedList = doc.get("faceEmbedding") as? List<Number>

                            if (storedList != null && storedList.isNotEmpty()) {
                                // Convert balik ke FloatArray
                                val storedFeatures = FloatArray(storedList.size) { storedList[it].toFloat() }

                                // Hitung Similarity
                                val similarity = calculateCosineSimilarity(currentFeatures, storedFeatures)

                                android.util.Log.d("FaceRecognition", "Similarity: $similarity")

                                // Debug: Print 5 angka pertama untuk memastikan data benar
                                android.util.Log.d("FaceDebug", "Input: ${currentFeatures.take(5)}")
                                android.util.Log.d("FaceDebug", "Stored: ${storedFeatures.take(5)}")

                                continuation.resume(similarity > threshold)
                            } else {
                                continuation.resume(false)
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("FaceRec", "Error parsing: ${e.message}")
                            continuation.resume(false)
                        }
                    } else {
                        continuation.resume(false)
                    }
                }
                .addOnFailureListener { continuation.resume(false) }
        }

    // =========================================================================
    // 4. MATH: Cosine Similarity (High Precision)
    // =========================================================================
    private fun calculateCosineSimilarity(v1: FloatArray, v2: FloatArray): Float {
        if (v1.size != v2.size) return 0f

        var dot = 0.0
        var n1 = 0.0
        var n2 = 0.0

        for (i in v1.indices) {
            val val1 = v1[i].toDouble()
            val val2 = v2[i].toDouble()
            dot += val1 * val2
            n1 += val1 * val1
            n2 += val2 * val2
        }

        if (n1 <= 0.0 || n2 <= 0.0) return 0f

        val similarity = dot / (Math.sqrt(n1) * Math.sqrt(n2))
        return similarity.toFloat().coerceIn(-1.0f, 1.0f)
    }

    suspend fun isFaceRegistered(id: String): Boolean = suspendCoroutine { cont ->
        db.collection("faceData").document(id).get()
            .addOnSuccessListener { cont.resume(it.exists() && it.getBoolean("isRegistered") == true) }
            .addOnFailureListener { cont.resume(false) }
    }

    fun release() {
        module = null
        detector.close()
    }
}