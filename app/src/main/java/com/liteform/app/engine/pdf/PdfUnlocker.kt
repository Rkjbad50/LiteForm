package com.liteform.app.engine.pdf

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

enum class PdfSecurityAction(val label: String) {
    UNLOCK("Unlock"),
    PROTECT("Add password")
}

data class PdfSecurityResult(
    val bytes: ByteArray,
    val originalSizeBytes: Long,
    val pageCount: Int,
    val action: PdfSecurityAction,
    val encryptionNote: String
)

class PdfUnlocker {

    fun unlock(
        context: Context,
        inputUri: Uri,
        password: String
    ): PdfSecurityResult {
        if (password.isEmpty()) {
            throw IOException("Enter the password to unlock this PDF.")
        }
        PdfBoxInit.ensureInitialized(context)

        val tempInput = copyToTempFile(context, inputUri)
        try {
            val originalSize = tempInput.length()
            if (originalSize <= 0L) throw IOException("The selected PDF is empty.")

            val out = ByteArrayOutputStream()
            var pageCount = 0

            try {
                PDDocument.load(tempInput, password, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    pageCount = doc.numberOfPages
                    if (!doc.isEncrypted) {
                        return PdfSecurityResult(
                            bytes = tempInput.readBytes(),
                            originalSizeBytes = originalSize,
                            pageCount = pageCount,
                            action = PdfSecurityAction.UNLOCK,
                            encryptionNote = "This PDF was not password protected."
                        )
                    }
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(out)
                }
            } catch (_: InvalidPasswordException) {
                throw IOException("That password is incorrect. Check it and try again.")
            } catch (e: IOException) {
                throw e
            } catch (_: Exception) {
                throw IOException("Could not open this PDF. It may be corrupted.")
            }

            return PdfSecurityResult(
                bytes = out.toByteArray(),
                originalSizeBytes = originalSize,
                pageCount = pageCount,
                action = PdfSecurityAction.UNLOCK,
                encryptionNote = "Password removed"
            )
        } finally {
            tempInput.delete()
        }
    }

    fun protect(
        context: Context,
        inputUri: Uri,
        password: String
    ): PdfSecurityResult {
        if (password.isEmpty()) {
            throw IOException("Enter a password to protect this PDF.")
        }
        PdfBoxInit.ensureInitialized(context)

        val tempInput = copyToTempFile(context, inputUri)
        try {
            val originalSize = tempInput.length()
            if (originalSize <= 0L) throw IOException("The selected PDF is empty.")

            val out = ByteArrayOutputStream()
            var pageCount = 0
            var encryptionLabel = "AES-256"

            try {
                PDDocument.load(tempInput, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    if (doc.isEncrypted) {
                        throw IOException("This PDF is already password protected. Unlock it first.")
                    }
                    pageCount = doc.numberOfPages
                    val permissions = AccessPermission()
                    val policy = StandardProtectionPolicy(password, password, permissions).apply {
                        encryptionKeyLength = 256
                        isPreferAES = true
                    }
                    try {
                        doc.protect(policy)
                    } catch (_: Exception) {
                        encryptionLabel = "AES-128"
                        val fallback = StandardProtectionPolicy(password, password, permissions).apply {
                            encryptionKeyLength = 128
                            isPreferAES = true
                        }
                        doc.protect(fallback)
                    }
                    doc.save(out)
                }
            } catch (_: InvalidPasswordException) {
                throw IOException("This PDF is already password protected. Unlock it first.")
            } catch (e: IOException) {
                throw e
            } catch (_: Exception) {
                throw IOException("Could not protect this PDF. It may be corrupted.")
            }

            return PdfSecurityResult(
                bytes = out.toByteArray(),
                originalSizeBytes = originalSize,
                pageCount = pageCount,
                action = PdfSecurityAction.PROTECT,
                encryptionNote = "Protected with $encryptionLabel"
            )
        } finally {
            tempInput.delete()
        }
    }

    private fun copyToTempFile(context: Context, uri: Uri): File {
        val temp = File.createTempFile("pdf_sec_", ".pdf", context.cacheDir)
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected PDF.")
        stream.use { input ->
            FileOutputStream(temp).use { out ->
                input.copyTo(out, bufferSize = 32 * 1024)
            }
        }
        return temp
    }
}
