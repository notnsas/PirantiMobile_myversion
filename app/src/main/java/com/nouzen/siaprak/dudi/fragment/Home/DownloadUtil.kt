package com.nouzen.siaprak.dudi.fragment.Home

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

object DownloadUtil {

    /**
     * Download file from URL or decode from Base64
     */
    fun downloadFile(context: Context, filePathOrContent: String, fileName: String) {
        try {
            // Check if it's a URL or Base64 content
            if (filePathOrContent.startsWith("http")) {
                // Handle URL - open browser or download manager
                val intent = Intent(Intent.ACTION_VIEW)
                intent.data = Uri.parse(filePathOrContent)
                context.startActivity(intent)
            } else {
                // Handle Base64 content - decode and save to file
                saveBase64ToFile(context, filePathOrContent, fileName)
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal mengunduh file: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    /**
     * Decode Base64 content and save to a file
     */
    private fun saveBase64ToFile(context: Context, base64Content: String, fileName: String) {
        try {
            // Create directory if it doesn't exist
            val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "SiaPrak")
            if (!directory.exists()) {
                directory.mkdirs()
            }

            // Create file
            val file = File(directory, fileName)

            // Decode Base64 and write to file
            val fileBytes = Base64.decode(base64Content, Base64.DEFAULT)
            val fos = FileOutputStream(file)
            fos.write(fileBytes)
            fos.close()

            // Create content URI
            val fileUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            // Create intent to view the file
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(fileUri, getMimeType(fileName))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            // Check if there's an app that can handle this file type
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                Toast.makeText(
                    context,
                    "Tidak ada aplikasi untuk membuka file ini",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal menyimpan file: ${e.message}", Toast.LENGTH_SHORT).show()
            e.printStackTrace()
        }
    }

    /**
     * Get MIME type based on file extension
     */
    private fun getMimeType(fileName: String): String {
        return when {
            fileName.endsWith(".pdf", true) -> "application/pdf"
            fileName.endsWith(".doc", true) -> "application/msword"
            fileName.endsWith(".docx", true) -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            fileName.endsWith(".xls", true) -> "application/vnd.ms-excel"
            fileName.endsWith(".xlsx", true) -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            fileName.endsWith(".ppt", true) -> "application/vnd.ms-powerpoint"
            fileName.endsWith(".pptx", true) -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            fileName.endsWith(".txt", true) -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}