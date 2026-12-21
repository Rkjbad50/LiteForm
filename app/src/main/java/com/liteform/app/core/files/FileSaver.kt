package com.liteform.app.core.files

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.coroutines.coroutineContext

object FileSaver {

    const val OUTPUT_FOLDER_NAME = "LiteForm"
    const val OUTPUT_FOLDER_DISPLAY = "Downloads/LiteForm"

    suspend fun saveToDownloads(
        context: Context,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        onPartialUriCreated: (Uri) -> Unit = {}
    ): Uri = ByteArrayInputStream(bytes).use { stream ->
        saveToDownloads(
            context = context,
            inputStream = stream,
            fileName = fileName,
            mimeType = mimeType,
            onPartialUriCreated = onPartialUriCreated
        )
    }

    suspend fun saveToDownloads(
        context: Context,
        inputStream: InputStream,
        fileName: String,
        mimeType: String,
        onPartialUriCreated: (Uri) -> Unit = {}
    ): Uri = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileName(fileName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(context, inputStream, safeName, mimeType, onPartialUriCreated)
        } else {
            saveLegacy(context, inputStream, safeName, onPartialUriCreated)
        }
    }

    fun deleteOutput(context: Context, uri: Uri) {
        try {
            if (uri.scheme == "content") {
                context.contentResolver.delete(uri, null, null)
            } else if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).delete()
            }
        } catch (_: Exception) {
            // Best-effort cleanup on cancellation or failure.
        }
    }

    private suspend fun saveViaMediaStore(
        context: Context,
        inputStream: InputStream,
        fileName: String,
        mimeType: String,
        onPartialUriCreated: (Uri) -> Unit
    ): Uri {
        val resolver = context.contentResolver
        val uniqueName = resolveUniqueDownloadName(context, fileName)
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$OUTPUT_FOLDER_NAME")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create file in Downloads.")
        onPartialUriCreated(uri)

        try {
            resolver.openOutputStream(uri)?.use { out ->
                copyWithCancellation(inputStream, out)
            } ?: throw IllegalStateException("Could not open output stream for Downloads.")

            val doneValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, doneValues, null, null)
            return uri
        } catch (t: Throwable) {
            deleteOutput(context, uri)
            throw t
        }
    }

    private suspend fun saveLegacy(
        context: Context,
        inputStream: InputStream,
        fileName: String,
        onPartialUriCreated: (Uri) -> Unit
    ): Uri {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }

        val target = resolveUniqueLegacyFile(baseDir, fileName)
        val authority = "${context.packageName}.fileprovider"
        val shareUri = FileProvider.getUriForFile(context, authority, target)
        onPartialUriCreated(shareUri)

        try {
            FileOutputStream(target).use { out ->
                copyWithCancellation(inputStream, out)
            }
            return shareUri
        } catch (t: Throwable) {
            target.delete()
            throw t
        }
    }

    private suspend fun copyWithCancellation(
        input: InputStream,
        output: java.io.OutputStream
    ) {
        val buffer = ByteArray(16 * 1024)
        while (true) {
            coroutineContext.ensureActive()
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
        }
        output.flush()
    }

    private fun resolveUniqueDownloadName(context: Context, requestedName: String): String {
        val (base, ext) = splitNameAndExtension(requestedName)
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        var candidate = requestedName
        var index = 1
        while (true) {
            val exists = try {
                resolver.query(
                    collection,
                    arrayOf(MediaStore.Downloads._ID),
                    "${MediaStore.Downloads.DISPLAY_NAME} = ?",
                    arrayOf(candidate),
                    null
                )?.use { cursor ->
                    cursor.moveToFirst()
                } ?: false
            } catch (_: Exception) {
                false
            }
            if (!exists) return candidate
            candidate = "$base ($index)$ext"
            index++
        }
    }

    private fun resolveUniqueLegacyFile(dir: File, requestedName: String): File {
        val (base, ext) = splitNameAndExtension(requestedName)
        var candidate = File(dir, requestedName)
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($index)$ext")
            index++
        }
        return candidate
    }

    private fun sanitizeFileName(name: String): String {
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
        return cleaned.ifEmpty { "output_file" }
    }

    private fun splitNameAndExtension(fileName: String): Pair<String, String> {
        val dot = fileName.lastIndexOf('.')
        return if (dot > 0 && dot < fileName.length - 1) {
            fileName.substring(0, dot) to fileName.substring(dot)
        } else {
            fileName to ""
        }
    }
}

fun openOutputFile(context: Context, uri: Uri, mimeType: String) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Open with"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app found to open this file.", Toast.LENGTH_SHORT).show()
    }
}

fun shareOutputFile(context: Context, uri: Uri, mimeType: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "Share file"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app found to share this file.", Toast.LENGTH_SHORT).show()
    }
}
