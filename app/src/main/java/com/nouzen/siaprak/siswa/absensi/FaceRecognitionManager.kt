package com.nouzen.siaprak.siswa.absensi

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.Tensor
import org.pytorch.torchvision.TensorImageUtils
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.sqrt
import org.pytorch.LiteModuleLoader

class FaceRecognitionManager(private val context: Context, private val db: FirebaseFirestore) {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.15f)
            .enableTracking()
            .build()
    )

    private var module: Module? = null
    private val inputSize = 112 // MobileFaceNet input size
    private val embeddingSize = 512 // MobileFaceNet output embedding size (biasanya 512)
    private val threshold = 0.9f // Similarity threshold (lower = stricter)

    // Normalization values untuk MobileFaceNet (biasanya ImageNet stats)
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

    object FileUtil {
        fun assetFilePath(context: Context, assetName: String): String {
            val file = File(context.filesDir, assetName)
            if (!file.exists()) {
                context.assets.open(assetName).use { input ->
                    FileOutputStream(file).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            return file.absolutePath
        }
    }

    init {
        try {
            // Load PyTorch model
//            module = loadModel("mobilefacenet_pure.pt")
            module = LiteModuleLoader.load(FileUtil.assetFilePath(context, "mobilefacenet_mobile.ptl"));
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadModel(modelName: String): Module {
        // Copy model dari assets ke internal storage (diperlukan oleh PyTorch)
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
        return Module.load(file.absolutePath)
    }

    suspend fun detectFace(bitmap: Bitmap): Face? = suspendCoroutine { continuation ->
        val image = InputImage.fromBitmap(bitmap, 0)
        detector.process(image)
            .addOnSuccessListener { faces ->
                continuation.resume(faces.firstOrNull())
            }
            .addOnFailureListener {
                continuation.resume(null)
            }
    }

    fun checkLiveness(face: Face): LivenessResult {
        val leftEyeOpen = face.leftEyeOpenProbability ?: 0f
        val rightEyeOpen = face.rightEyeOpenProbability ?: 0f
        val headEulerY = face.headEulerAngleY
        val headEulerZ = face.headEulerAngleZ

        // Check if eyes are open
        val eyesOpen = leftEyeOpen > 0.5f && rightEyeOpen > 0.5f

        // Check if head is relatively straight
        val headStraight = Math.abs(headEulerY) < 20 && Math.abs(headEulerZ) < 20

        // Calculate confidence score
        val confidence = (leftEyeOpen + rightEyeOpen) / 2f

        return when {
            !eyesOpen -> LivenessResult(
                isLive = false,
                confidence = confidence,
                message = "Pastikan kedua mata terbuka"
            )
            !headStraight -> LivenessResult(
                isLive = false,
                confidence = confidence,
                message = "Posisikan wajah menghadap kamera"
            )
            confidence < 0.6f -> LivenessResult(
                isLive = false,
                confidence = confidence,
                message = "Wajah tidak terdeteksi dengan jelas"
            )
            else -> LivenessResult(
                isLive = true,
                confidence = confidence,
                message = "Wajah terdeteksi"
            )
        }
    }

    /**
     * Extract face embedding menggunakan PyTorch MobileFaceNet model
     */
    fun extractFaceFeatures(face: Face, bitmap: Bitmap): String {
        if (module == null) {
            throw Exception("Model PyTorch tidak tersedia")
        }

        // Crop face dari bitmap
        val faceBitmap = cropFace(bitmap, face.boundingBox)

        // Resize ke input size
        val resizedBitmap = Bitmap.createScaledBitmap(faceBitmap, inputSize, inputSize, true)

        // Convert bitmap ke tensor dengan normalization
        val inputTensor = TensorImageUtils.bitmapToFloat32Tensor(
            resizedBitmap,
            MEAN,
            STD
        )

        // Run inference
        val outputTensor = module!!.forward(IValue.from(inputTensor)).toTensor()

        // Get embedding
        val embedding = outputTensor.dataAsFloatArray

        // Normalize embedding (L2 normalization)
        val normalizedEmbedding = normalizeEmbedding(embedding)
        val stringEmb = floatArrayToBase64(normalizedEmbedding)
        android.util.Log.d("FaceRecognition", "String Emb: $stringEmb")
        // Convert ke Base64 untuk storage
        return floatArrayToBase64(normalizedEmbedding)
    }

    private fun cropFace(bitmap: Bitmap, boundingBox: android.graphics.Rect): Bitmap {
        // Add padding around face
        val padding = 0.2f
        val width = boundingBox.width()
        val height = boundingBox.height()
        val paddingX = (width * padding).toInt()
        val paddingY = (height * padding).toInt()

        val left = (boundingBox.left - paddingX).coerceAtLeast(0)
        val top = (boundingBox.top - paddingY).coerceAtLeast(0)
        val right = (boundingBox.right + paddingX).coerceAtMost(bitmap.width)
        val bottom = (boundingBox.bottom + paddingY).coerceAtMost(bitmap.height)

        val cropWidth = right - left
        val cropHeight = bottom - top

        return Bitmap.createBitmap(bitmap, left, top, cropWidth, cropHeight)
    }

    private fun normalizeEmbedding(embedding: FloatArray): FloatArray {
        var sum = 0f
        for (value in embedding) {
            sum += value * value
        }
        val norm = sqrt(sum)
        return FloatArray(embedding.size) { i ->
            embedding[i] / norm
        }
    }

    private fun floatArrayToBase64(array: FloatArray): String {
        val buffer = ByteBuffer.allocate(array.size * 4)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        array.forEach { buffer.putFloat(it) }
        return Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
    }

    private fun base64ToFloatArray(base64: String): FloatArray {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        val buffer = ByteBuffer.wrap(bytes)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        val array = FloatArray(bytes.size / 4)
        for (i in array.indices) {
            array[i] = buffer.getFloat()
        }
        return array
    }

    suspend fun registerFace(studentId: String, faceFeatures: String): Boolean =
        suspendCoroutine { continuation ->
            val faceData = hashMapOf(
                "studentId" to studentId,
                "faceEmbedding" to faceFeatures,
                "lastUpdated" to System.currentTimeMillis(),
                "isRegistered" to true
            )

            db.collection("faceData")
                .document(studentId)
                .set(faceData)
                .addOnSuccessListener { continuation.resume(true) }
                .addOnFailureListener { continuation.resume(false) }
        }

    suspend fun verifyFace(studentId: String, faceFeatures: String): Boolean =
        suspendCoroutine { continuation ->
            db.collection("faceData")
                .document(studentId)
                .get()
                .addOnSuccessListener { document ->
                    if (document.exists()) {
                        val storedFeatures = document.getString("faceEmbedding") ?: ""
                        val similarity = calculateCosineSimilarity(faceFeatures, storedFeatures)

                        // Log similarity untuk debugging
                        android.util.Log.d("FaceRecognition", "Similarity: $similarity")

                        continuation.resume(similarity > threshold)
                    } else {
                        continuation.resume(false)
                    }
                }
                .addOnFailureListener { continuation.resume(false) }
        }

    /**
     * Calculate cosine similarity between two embeddings
     * Returns value between -1 and 1 (higher = more similar)
     */
    private fun calculateCosineSimilarity(features1: String, features2: String): Float {
        try {
            val embedding1 = base64ToFloatArray(features1)
            val embedding2 = base64ToFloatArray(features2)

            if (embedding1.size != embedding2.size) return 0f

            var dotProduct = 0f
            var norm1 = 0f
            var norm2 = 0f

            for (i in embedding1.indices) {
                dotProduct += embedding1[i] * embedding2[i]
                norm1 += embedding1[i] * embedding1[i]
                norm2 += embedding2[i] * embedding2[i]
            }

            val magnitude = sqrt(norm1) * sqrt(norm2)
            return if (magnitude > 0) dotProduct / magnitude else 0f
        } catch (e: Exception) {
            e.printStackTrace()
            return 0f
        }
    }

    /**
     * Calculate Euclidean distance between two embeddings
     * Returns distance (lower = more similar)
     */
    private fun calculateEuclideanDistance(features1: String, features2: String): Float {
        try {
            val embedding1 = base64ToFloatArray(features1)
            val embedding2 = base64ToFloatArray(features2)

            if (embedding1.size != embedding2.size) return Float.MAX_VALUE

            var sum = 0f
            for (i in embedding1.indices) {
                val diff = embedding1[i] - embedding2[i]
                sum += diff * diff
            }

            return sqrt(sum)
        } catch (e: Exception) {
            e.printStackTrace()
            return Float.MAX_VALUE
        }
    }

    suspend fun isFaceRegistered(studentId: String): Boolean =
        suspendCoroutine { continuation ->
            db.collection("faceData")
                .document(studentId)
                .get()
                .addOnSuccessListener { document ->
                    continuation.resume(document.exists() &&
                            document.getBoolean("isRegistered") == true)
                }
                .addOnFailureListener { continuation.resume(false) }
        }

    fun release() {
        module = null
        detector.close()
    }
}