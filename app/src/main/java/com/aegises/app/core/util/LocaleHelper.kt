package com.aegises.app.core.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object LocaleHelper {
    const val LANG_ENGLISH = "en"
    const val LANG_HINDI = "hi"

    fun applyLanguage(languageTag: String) {
        val tag = if (languageTag == LANG_HINDI) LANG_HINDI else LANG_ENGLISH
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }
}
