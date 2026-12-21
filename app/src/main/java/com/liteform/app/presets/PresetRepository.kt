package com.liteform.app.presets

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class PresetRepository(private val context: Context) {

    private val userFile: File
        get() = File(context.filesDir, USER_PRESETS_FILE)

    fun loadAll(): List<ExamPreset> {
        val sample = loadFromAssets()
        val user = loadUserPresets()
        return sample + user
    }

    fun loadFromAssets(): List<ExamPreset> {
        return try {
            val json = context.assets.open("presets.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseExams(json, isUserCreated = false)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadUserPresets(): List<ExamPreset> {
        if (!userFile.exists()) return emptyList()
        return try {
            val json = userFile.readText(Charsets.UTF_8)
            parseExams(json, isUserCreated = true)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveUserPreset(preset: ExamPreset) {
        val current = loadUserPresets().toMutableList()
        val existingIdx = current.indexOfFirst { it.id == preset.id }
        val normalized = preset.copy(isUserCreated = true)
        if (existingIdx >= 0) {
            current[existingIdx] = normalized
        } else {
            current.add(normalized)
        }
        persistUserPresets(current)
    }

    fun deleteUserPreset(id: String) {
        val updated = loadUserPresets().filterNot { it.id == id }
        persistUserPresets(updated)
    }

    private fun persistUserPresets(list: List<ExamPreset>) {
        val root = JSONObject()
        val arr = JSONArray()
        for (exam in list) {
            val obj = JSONObject().apply {
                put("id", exam.id)
                put("name", exam.name)
                put("notes", exam.notes)
                val itemsArr = JSONArray()
                for (item in exam.items) {
                    itemsArr.put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("label", item.label)
                            put("type", item.type)
                            put("maxKb", item.maxKb)
                            if (item.minKb != null) put("minKb", item.minKb) else put("minKb", JSONObject.NULL)
                            if (item.widthPx != null) put("widthPx", item.widthPx) else put("widthPx", JSONObject.NULL)
                            if (item.heightPx != null) put("heightPx", item.heightPx) else put("heightPx", JSONObject.NULL)
                            val fmtArr = JSONArray()
                            item.allowedFormats.forEach { fmtArr.put(it) }
                            put("allowedFormats", fmtArr)
                            put("notes", item.notes)
                        }
                    )
                }
                put("items", itemsArr)
            }
            arr.put(obj)
        }
        root.put("exams", arr)
        userFile.writeText(root.toString(2), Charsets.UTF_8)
    }

    private fun parseExams(jsonText: String, isUserCreated: Boolean): List<ExamPreset> {
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("exams") ?: return emptyList()
        val out = mutableListOf<ExamPreset>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val itemsArr = obj.optJSONArray("items") ?: JSONArray()
            val items = mutableListOf<ExamPresetItem>()
            for (j in 0 until itemsArr.length()) {
                val itObj = itemsArr.optJSONObject(j) ?: continue
                val fmtArr = itObj.optJSONArray("allowedFormats") ?: JSONArray()
                val formats = mutableListOf<String>()
                for (k in 0 until fmtArr.length()) {
                    val f = fmtArr.optString(k)
                    if (f.isNotBlank()) formats.add(f)
                }
                items.add(
                    ExamPresetItem(
                        id = itObj.optString("id", "item_${i}_$j"),
                        label = itObj.optString("label", "Item"),
                        type = itObj.optString("type", "image"),
                        maxKb = itObj.optInt("maxKb", 50).coerceAtLeast(1),
                        minKb = if (itObj.isNull("minKb")) null else itObj.optInt("minKb"),
                        widthPx = if (itObj.isNull("widthPx")) null else itObj.optInt("widthPx"),
                        heightPx = if (itObj.isNull("heightPx")) null else itObj.optInt("heightPx"),
                        allowedFormats = formats.ifEmpty { listOf("JPEG") },
                        notes = itObj.optString("notes", "")
                    )
                )
            }
            out.add(
                ExamPreset(
                    id = obj.optString("id", "exam_$i"),
                    name = obj.optString("name", "Exam"),
                    notes = obj.optString("notes", ""),
                    items = items,
                    isUserCreated = isUserCreated
                )
            )
        }
        return out
    }

    companion object {
        private const val USER_PRESETS_FILE = "user_presets.json"
    }
}
