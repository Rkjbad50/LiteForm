package com.liteform.app.core.update

import android.content.Context

const val UPDATE_CHECK_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

/**
 * Pure throttle rule for the silent background update check:
 * due only when never checked, or at least [UPDATE_CHECK_INTERVAL_MS] has
 * elapsed since the last successful check. A backwards-moving clock
 * (now earlier than the last check) is treated as "not due" to avoid spam.
 */
fun isUpdateCheckDue(lastCheckAtMillis: Long, nowMillis: Long): Boolean {
    if (lastCheckAtMillis <= 0L) return true
    if (nowMillis < lastCheckAtMillis) return false
    return nowMillis - lastCheckAtMillis >= UPDATE_CHECK_INTERVAL_MS
}

/**
 * Persists the last successful silent check time and the last known available
 * update, so:
 *  - the network check runs at most once per 24 hours (in the background), and
 *  - navigating back to Home can re-show the passive "Update" pill from cache
 *    without re-checking or popping anything up.
 */
class UpdateCheckCache(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var lastCheckAtMillis: Long
        get() = prefs.getLong(KEY_LAST_CHECK_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CHECK_AT, value).apply()

    fun saveChecked(info: UpdateInfo?, nowMillis: Long) {
        val editor = prefs.edit().putLong(KEY_LAST_CHECK_AT, nowMillis)
        if (info == null) {
            editor.remove(KEY_LATEST_VERSION)
        } else {
            editor
                .putString(KEY_LATEST_VERSION, info.latestVersion)
                .putString(KEY_RELEASE_NAME, info.releaseName)
                .putString(KEY_NOTES, info.notes)
                .putString(KEY_HTML_URL, info.htmlUrl)
                .putString(KEY_ASSET_NAME, info.asset.name)
                .putString(KEY_ASSET_URL, info.asset.downloadUrl)
                .putLong(KEY_ASSET_SIZE, info.asset.sizeBytes)
        }
        editor.apply()
    }

    fun loadInfo(): UpdateInfo? {
        val latest = prefs.getString(KEY_LATEST_VERSION, null) ?: return null
        return UpdateInfo(
            latestVersion = latest,
            releaseName = prefs.getString(KEY_RELEASE_NAME, "").orEmpty(),
            notes = prefs.getString(KEY_NOTES, "").orEmpty(),
            htmlUrl = prefs.getString(KEY_HTML_URL, "").orEmpty(),
            asset = ReleaseAsset(
                name = prefs.getString(KEY_ASSET_NAME, "").orEmpty(),
                downloadUrl = prefs.getString(KEY_ASSET_URL, "").orEmpty(),
                sizeBytes = prefs.getLong(KEY_ASSET_SIZE, 0L)
            )
        )
    }

    private companion object {
        const val PREFS_NAME = "liteform_update_check"
        const val KEY_LAST_CHECK_AT = "last_check_at_ms"
        const val KEY_LATEST_VERSION = "latest_version"
        const val KEY_RELEASE_NAME = "release_name"
        const val KEY_NOTES = "notes"
        const val KEY_HTML_URL = "html_url"
        const val KEY_ASSET_NAME = "asset_name"
        const val KEY_ASSET_URL = "asset_url"
        const val KEY_ASSET_SIZE = "asset_size_bytes"
    }
}
