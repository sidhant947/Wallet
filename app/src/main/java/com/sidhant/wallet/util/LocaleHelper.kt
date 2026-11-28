package com.sidhant.wallet.util

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

data class AppLanguage(
    val code: String,
    val nativeName: String
)

object LocaleHelper {
    const val SYSTEM_DEFAULT = "system"

    val supportedLanguages = listOf(
        AppLanguage("en", "English"),
        AppLanguage("zh-CN", "中文 (简体)"),
        AppLanguage("es", "Español"),
        AppLanguage("hi", "हिन्दी"),
        AppLanguage("ar", "العربية"),
        AppLanguage("fr", "Français"),
        AppLanguage("bn", "বাংলা"),
        AppLanguage("pt", "Português"),
        AppLanguage("ru", "Русский"),
        AppLanguage("ur", "اردو"),
        AppLanguage("id", "Bahasa Indonesia"),
        AppLanguage("de", "Deutsch"),
        AppLanguage("ja", "日本語"),
        AppLanguage("tr", "Türkçe"),
        AppLanguage("vi", "Tiếng Việt"),
        AppLanguage("ko", "한국어"),
        AppLanguage("it", "Italiano"),
        AppLanguage("ta", "தமிழ்"),
        AppLanguage("te", "తెలుగు"),
        AppLanguage("mr", "मराठी"),
        AppLanguage("pl", "Polski")
    )

    private val supportedBaseCodes = supportedLanguages.map { it.code.substringBefore("-") }.toSet()

    fun resolveLocale(code: String): Locale {
        if (code == SYSTEM_DEFAULT) {
            val sysLocale = Resources.getSystem().configuration.locales[0]
            return if (sysLocale.language in supportedBaseCodes) sysLocale else Locale.ENGLISH
        }
        return when (code) {
            "zh-CN" -> Locale.SIMPLIFIED_CHINESE
            else -> Locale.forLanguageTag(code)
        }
    }

    fun applyLocale(base: Context): Context {
        val prefs = base.getSharedPreferences("wallet_settings", Context.MODE_PRIVATE)
        val saved = prefs.getString("app_language", SYSTEM_DEFAULT) ?: SYSTEM_DEFAULT
        val locale = resolveLocale(saved)
        Locale.setDefault(locale)
        if (saved == SYSTEM_DEFAULT && base.resources.configuration.locales[0].language in supportedBaseCodes) {
            return base
        }
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun displayNameFor(code: String): String? {
        return supportedLanguages.firstOrNull { it.code == code }?.nativeName
    }
}
