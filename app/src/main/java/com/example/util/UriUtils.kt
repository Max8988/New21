package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

object UriUtils {
    private const val TAG = "UriUtils"

    /**
     * Copies content from a Uri into app internal files storage and returns the local file Uri string.
     * If the uri is already a local file path or file:// scheme, returns it directly.
     */
    fun copyUriToInternalFile(context: Context, uri: Uri, prefix: String): String {
        val uriString = uri.toString()
        if (uri.scheme == "file" || uri.scheme == null) {
            return uriString
        }

        return try {
            var extension = ""
            var displayName = "${prefix}_${System.currentTimeMillis()}"
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        val name = cursor.getString(nameIndex)
                        if (!name.isNullOrBlank()) {
                            displayName = name
                            val lastDot = name.lastIndexOf('.')
                            if (lastDot != -1 && lastDot < name.length - 1) {
                                extension = name.substring(lastDot)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not query display name for $uriString", e)
            }

            val mediaDir = File(context.filesDir, "media_copies").apply { mkdirs() }
            val cleanName = displayName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
            val safeFileName = "${prefix}_${System.currentTimeMillis()}_$cleanName"
            val destFile = File(mediaDir, if (extension.isNotEmpty() && !safeFileName.endsWith(extension)) safeFileName + extension else safeFileName)

            val inputStream: InputStream? = try {
                context.contentResolver.openInputStream(uri)
            } catch (e: Exception) {
                Log.e(TAG, "Error opening InputStream for $uriString", e)
                null
            }

            if (inputStream == null) {
                Log.e(TAG, "InputStream was null for $uriString")
                return uriString
            }

            inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }

            Log.d(TAG, "Successfully copied $uriString to ${destFile.absolutePath}")
            Uri.fromFile(destFile).toString()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy URI $uriString to internal storage", e)
            uriString
        }
    }

    /**
     * Resolves a Uri string (file:// or content://) to a readable InputStream.
     */
    fun getInputStream(context: Context, uriString: String): InputStream? {
        val uri = Uri.parse(uriString)
        if (uri.scheme == "file" || uri.scheme == null) {
            val path = uri.path ?: uriString
            val file = File(path)
            if (file.exists()) {
                return file.inputStream()
            }
        }
        return try {
            context.contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            Log.e(TAG, "Error opening InputStream for $uriString", e)
            // Fallback: try copying and returning input stream of copy
            try {
                val copyStr = copyUriToInternalFile(context, uri, "fallback")
                val copyUri = Uri.parse(copyStr)
                if (copyUri.scheme == "file" || copyUri.scheme == null) {
                    val file = File(copyUri.path ?: copyStr)
                    if (file.exists()) file.inputStream() else null
                } else null
            } catch (ex: Exception) {
                null
            }
        }
    }
}
