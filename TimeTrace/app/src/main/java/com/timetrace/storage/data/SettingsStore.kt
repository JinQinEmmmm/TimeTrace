package com.timetrace.storage.data

import android.content.Context

/** 轻量设置存储：目前只有缩略图开关 */
object SettingsStore {

    private const val PREFS_NAME = "timetrace_settings"
    private const val KEY_SHOW_THUMBNAILS = "show_thumbnails"

    fun isThumbnailsEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHOW_THUMBNAILS, true)

    fun setThumbnailsEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_SHOW_THUMBNAILS, enabled)
            .apply()
    }
}
