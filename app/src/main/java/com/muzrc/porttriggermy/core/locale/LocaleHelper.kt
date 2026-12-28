package com.muzrc.porttriggermy.core.locale

import android.content.Context
import android.content.res.Configuration
import com.muzrc.porttriggermy.core.prefs.AppPreferences
import java.util.Locale

/**
 * Pembantu penukaran bahasa dalam aplikasi (Ikut Sistem / Bahasa Melayu / English).
 */
object LocaleHelper {

    fun wrapContext(base: Context): Context {
        val langCode = AppPreferences(base).languageCode
        return applyLocale(base, langCode)
    }

    fun applyLocale(base: Context, langCode: String): Context {
        if (langCode == AppPreferences.LANG_SYSTEM) {
            return base
        }

        val locale = Locale(langCode)
        Locale.setDefault(locale)

        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
