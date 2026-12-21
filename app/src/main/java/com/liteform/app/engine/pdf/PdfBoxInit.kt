package com.liteform.app.engine.pdf

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

object PdfBoxInit {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }
}
