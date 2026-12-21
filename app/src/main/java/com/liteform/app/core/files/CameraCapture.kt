package com.liteform.app.core.files

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun createCameraCaptureUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply {
        if (!exists()) mkdirs()
    }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val file = File.createTempFile("scan_${stamp}_", ".jpg", dir)
    val authority = "${context.packageName}.fileprovider"
    return FileProvider.getUriForFile(context, authority, file)
}
