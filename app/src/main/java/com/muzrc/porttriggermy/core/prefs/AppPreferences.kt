package com.muzrc.porttriggermy.core.prefs

import android.content.Context
import android.content.SharedPreferences

/**
 * Menyimpan tetapan ringkas aplikasi (mod auto-tembak, port sasaran, dan pilihan bahasa).
 */
class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "porttriggermy_prefs"
        private const val KEY_AUTO_TRIGGER = "auto_trigger"
        private const val KEY_TARGET_PORT = "target_port"
        private const val KEY_LANGUAGE = "app_language"

        const val DEFAULT_PORT = 5555
        const val MIN_PORT = 1024
        const val MAX_PORT = 65535

        const val LANG_SYSTEM = "system"
        const val LANG_MS = "ms"
        const val LANG_EN = "en"
    }

    var autoTrigger: Boolean
        get() = prefs.getBoolean(KEY_AUTO_TRIGGER, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_TRIGGER, value).apply()

    var targetPort: Int
        get() = prefs.getInt(KEY_TARGET_PORT, DEFAULT_PORT).coerceIn(MIN_PORT, MAX_PORT)
        set(value) = prefs.edit().putInt(KEY_TARGET_PORT, value.coerceIn(MIN_PORT, MAX_PORT)).apply()

    var languageCode: String
        get() = prefs.getString(KEY_LANGUAGE, LANG_SYSTEM) ?: LANG_SYSTEM
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()
}
