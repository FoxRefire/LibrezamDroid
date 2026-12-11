package dev.librezam.droid.ui

import android.content.Context
import android.content.res.Configuration
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

fun applyAppLanguage(tag: String) {
    val desired = if (tag.isBlank() || tag == "auto") "" else tag.replace('_', '-')
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    if (current == desired) return
    val locales = if (desired.isEmpty()) {
        LocaleListCompat.getEmptyLocaleList()
    } else {
        LocaleListCompat.forLanguageTags(desired)
    }
    AppCompatDelegate.setApplicationLocales(locales)
}

fun Context.withAppLanguage(): Context {
    val locale = AppCompatDelegate.getApplicationLocales().get(0) ?: return this
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(locale)
    return createConfigurationContext(configuration)
}
