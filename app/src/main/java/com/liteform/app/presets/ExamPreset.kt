package com.liteform.app.presets

data class ExamPresetItem(
    val id: String,
    val label: String,
    val type: String, // "image" or "pdf"
    val maxKb: Int,
    val minKb: Int? = null,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val allowedFormats: List<String> = listOf("JPEG"),
    val notes: String = ""
)

data class ExamPreset(
    val id: String,
    val name: String,
    val notes: String = "",
    val items: List<ExamPresetItem> = emptyList(),
    val isUserCreated: Boolean = false
)
