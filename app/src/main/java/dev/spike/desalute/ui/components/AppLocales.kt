package dev.spike.desalute.ui.components

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import dev.spike.desalute.data.AppLanguage

/** Per-app language through the platform LocaleManager (Android 13+); the system persists it. */
object AppLocales {
    private fun tags(language: AppLanguage) = when (language) {
        AppLanguage.SYSTEM -> ""
        AppLanguage.ENGLISH -> "en"
        AppLanguage.ITALIAN -> "it"
        AppLanguage.LATIN -> "la"
    }

    fun apply(context: Context, language: AppLanguage) {
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager.applicationLocales.toLanguageTags() != tags(language)) {
            manager.applicationLocales = LocaleList.forLanguageTags(tags(language))
        }
    }

    /** What is in effect now, which the user may also have changed in the system settings. */
    fun current(context: Context): AppLanguage {
        val tag = context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
        return when {
            tag.startsWith("it") -> AppLanguage.ITALIAN
            tag.startsWith("la") -> AppLanguage.LATIN
            tag.startsWith("en") -> AppLanguage.ENGLISH
            else -> AppLanguage.SYSTEM
        }
    }
}
