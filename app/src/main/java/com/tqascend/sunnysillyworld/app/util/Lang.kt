package com.tqascend.sunnysillyworld.app.util

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** Ngôn ngữ của app (giống ST002). Mặc định theo máy: có trong danh sách thì dùng, không thì "en". */
object Lang {
    // Giống ST001: English, Hindi, Español, Français, Português, Indonesia, Deutsch (+ Tiếng Việt)
    val supported = listOf(
        "vi" to "🇻🇳  Tiếng Việt", "en" to "🇬🇧  English", "hi" to "🇮🇳  हिन्दी", "es" to "🇪🇸  Español",
        "fr" to "🇫🇷  Français", "pt" to "🇧🇷  Português", "in" to "🇮🇩  Indonesia", "de" to "🇩🇪  Deutsch"
    )
    private const val KEY = "lang"
    var code: String by mutableStateOf("vi")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("app", Context.MODE_PRIVATE)

    fun current(ctx: Context): String =
        prefs(ctx).getString(KEY, null) ?: Locale.getDefault().language.let { l -> if (supported.any { it.first == l }) l else "en" }

    fun set(ctx: Context, c: String) {
        prefs(ctx).edit().putString(KEY, c).apply()
        code = c
        Str.reset()
    }

    fun wrap(base: Context): Context {
        val locale = Locale(current(base))
        Locale.setDefault(locale)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale)
        return base.createConfigurationContext(cfg)
    }
}

/** Lấy chuỗi ngoài Compose. */
object Str {
    lateinit var app: Context
    private val cache = HashMap<String, Context>()
    fun get(@StringRes id: Int, vararg args: Any): String {
        val ctx = cache.getOrPut(Lang.current(app)) { Lang.wrap(app) }
        return ctx.getString(id, *args)
    }
    fun reset() = cache.clear()
}
