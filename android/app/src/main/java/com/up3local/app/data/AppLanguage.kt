package com.up3local.app.data

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM("system"), EN("en"), ZH("zh");

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: SYSTEM
    }
}

fun resolveLocale(language: AppLanguage, systemLocale: Locale = Locale.getDefault()): Locale =
    when (language) {
        AppLanguage.EN -> Locale.ENGLISH
        AppLanguage.ZH -> Locale.SIMPLIFIED_CHINESE
        AppLanguage.SYSTEM -> if (systemLocale.language.equals("zh", ignoreCase = true)) {
            Locale.SIMPLIFIED_CHINESE
        } else {
            Locale.ENGLISH
        }
    }

fun Context.withAppLanguage(language: AppLanguage): Context {
    val config = Configuration(resources.configuration)
    config.setLocale(resolveLocale(language))
    return createConfigurationContext(config)
}

class LanguageStore(context: Context) {
    private val prefs = context.getSharedPreferences("up3_settings", Context.MODE_PRIVATE)

    fun load(): AppLanguage = AppLanguage.fromTag(prefs.getString(KEY_LANGUAGE, null))

    fun save(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.tag).apply()
    }

    private companion object {
        const val KEY_LANGUAGE = "app_language"
    }
}
