package com.lord.hoster.data

import android.content.Context
import android.content.SharedPreferences

/** Small key-value store for the few settings HOSTER keeps. */
class HosterPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("hoster", Context.MODE_PRIVATE)

    var rootUri: String?
        get() = prefs.getString(KEY_ROOT, null)
        set(value) {
            prefs.edit().putString(KEY_ROOT, value).apply()
        }

    var port: Int
        get() = prefs.getInt(KEY_PORT, DEFAULT_PORT)
        set(value) {
            prefs.edit().putInt(KEY_PORT, value).apply()
        }

    var refreshSeconds: Int
        get() = prefs.getInt(KEY_REFRESH, 5)
        set(value) {
            prefs.edit().putInt(KEY_REFRESH, value).apply()
        }

    var stopWhenAppClosed: Boolean
        get() = prefs.getBoolean(KEY_STOP_ON_EXIT, false)
        set(value) {
            prefs.edit().putBoolean(KEY_STOP_ON_EXIT, value).apply()
        }

    companion object {
        const val DEFAULT_PORT = 8080
        const val MIN_PORT = 1025
        const val MAX_PORT = 65535

        private const val KEY_ROOT = "root_uri"
        private const val KEY_PORT = "port"
        private const val KEY_REFRESH = "refresh_seconds"
        private const val KEY_STOP_ON_EXIT = "stop_when_closed"
    }
}
