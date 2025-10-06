package com.nouzen.siaprak.siswa.absensi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.sqrt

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

    private var interpreter: Interpreter? = null
    private val inputSize = 112 // MobileFaceNet input size
    private val embeddingSize = 192 // MobileFaceNet output embedding size
    private val threshold = 0.6f // Similarity threshold (lower = stricter)

    init {
        try {
            // Load TFLite model
            val model = loadModelFile("mobile_face_net.tflite")
            interpreter = Interpreter(model, Interpreter.Options().apply {
                setNumThreads(4)
            })
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun loadModelFile(modelPath: String): MappedByteBuffer {
        val assetFileDescriptor = context.assets.openFd(modelPath)
        val inputStream = FileInputStream(assetFileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = assetFileDescriptor.startOffset
        val declaredLength = assetFileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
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

        // Check if head is relatively straight (not too tilted)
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
     * Extract face embedding using TFLite FaceNet model
     */
    fun extractFaceFeatures(face: Face, bitmap: Bitmap): String {
        if (interpreter == null) {
            throw Exception("Model TFLite tidak tersedia")
        }

        // Crop face from bitmap
        val faceBitmap = cropFace(bitmap, face.boundingBox)

        // Preprocess image for FaceNet
        val inputBuffer = preprocessImage(faceBitmap)

        // Run inference
        val outputBuffer = Array(1) { FloatArray(embeddingSize) }
        interpreter?.run(inputBuffer, outputBuffer)

        // Get embedding
        val embedding = outputBuffer[0]

        // Normalize embedding (L2 normalization)
        val normalizedEmbedding = normalizeEmbedding(embedding)

        // Convert to Base64 for storage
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

    private fun preprocessImage(bitmap: Bitmap): ByteBuffer {
        val imageProcessor = ImageProcessor.Builder()
            .add(ResizeOp(inputSize, inputSize, ResizeOp.ResizeMethod.BILINEAR))
            .add(NormalizeOp(127.5f, 127.5f)) // Normalize to [-1, 1]
            .build()

        var tensorImage = TensorImage.fromBitmap(bitmap)
        tensorImage = imageProcessor.process(tensorImage)

        return tensorImage.buffer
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

                        // Log similarity for debugging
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
        interpreter?.close()
        detector.close()
    }
}