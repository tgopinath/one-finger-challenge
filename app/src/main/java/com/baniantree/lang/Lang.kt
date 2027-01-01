package com.baniantree.lang

import android.app.LocaleManager
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * App language. The code keeps its English text; [tr] swaps it for the chosen language using assets/lang/<code>.json.
 * First run follows the phone's language; the choice made in the app is kept (Android 13+: the system's per-app language).
 */
object Lang {
    val all = listOf(
        "en" to "English", "zh" to "中文", "ja" to "日本語", "es" to "Español", "fr" to "Français", "de" to "Deutsch", "pt" to "Português",
        "ru" to "Русский", "ar" to "العربية", "hi" to "हिन्दी", "ta" to "தமிழ்", "id" to "Bahasa Indonesia", "ko" to "한국어",
    )

    /** Code of the language on screen. Reading it in a composable redraws that text when the language changes. */
    var current by mutableStateOf("en")
        private set
    val currentName: String get() = all.first { it.first == current }.second

    @Volatile private var dict: Dictionary? = null
    private var app: Context? = null

    fun init(context: Context) {
        if (app != null) return
        val a = context.applicationContext ?: context
        app = a
        load(resolve(a))
        a.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) = load(resolve(a))
            @Deprecated("Deprecated in Java") override fun onLowMemory() = Unit
        })
    }

    fun set(context: Context, code: String) {
        if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList(locale(code))
        else prefs(context).edit().putString("code", code).apply()
        load(code)
    }

    fun tr(text: String): String {
        current // subscribes the calling composable
        return dict?.translate(text) ?: text
    }

    private fun resolve(c: Context): String {
        val chosen = if (Build.VERSION.SDK_INT >= 33) c.getSystemService(LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)?.language
        else prefs(c).getString("code", null)
        return known(chosen) ?: known(Resources.getSystem().configuration.locales[0].language) ?: "en"
    }

    private fun known(code: String?): String? = (if (code == "in") "id" else code)?.takeIf { c -> all.any { it.first == c } }

    private fun prefs(c: Context) = c.getSharedPreferences("bt_lang", Context.MODE_PRIVATE)

    /** Keeps the phone's country (used for formats) and Western digits, so numbers read back from text still parse. */
    private fun locale(code: String): Locale {
        val b = Locale.Builder().setLanguage(code)
        if (code == "zh") b.setScript("Hans")
        val country = Resources.getSystem().configuration.locales[0].country
        if (country.length == 2) b.setRegion(country)
        if (code == "ar") b.setUnicodeLocaleKeyword("nu", "latn")
        return b.build()
    }

    @Synchronized private fun load(code: String) {
        val a = app ?: return
        if (Build.VERSION.SDK_INT < 33 && known(Locale.getDefault().language) != code) Locale.setDefault(locale(code))
        if (code == current && (dict != null || code == "en")) return
        dict = if (code == "en") null else runCatching {
            a.assets.open("lang/$code.json").use { s -> JSONObject(s.bufferedReader().readText()) }.let { j -> Dictionary(j.keys().asSequence().associateWith { j.getString(it) }) }
        }.getOrNull()
        current = code
    }
}

fun tr(text: String): String = Lang.tr(text)
@JvmName("trOrNull") fun tr(text: String?): String? = text?.let { Lang.tr(it) }
