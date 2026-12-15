package vn.trolyxem.app

import android.content.Context

/** Lưu cài đặt nhỏ của người dùng trong SharedPreferences (chỉ trên máy). */
object Prefs {
    private const val FILE = "settings"
    private const val KEY_KEYWORDS = "keywords"
    private const val KEY_AUTO_PAUSE = "auto_pause_screen_off"

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun keywords(context: Context): List<String> {
        val raw = sp(context).getString(KEY_KEYWORDS, null)
            ?: return Config.DEFAULT_KEYWORDS
        val list = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return list.ifEmpty { Config.DEFAULT_KEYWORDS }
    }

    fun saveKeywords(context: Context, text: String) {
        sp(context).edit().putString(KEY_KEYWORDS, text).apply()
    }

    fun resetKeywords(context: Context) {
        sp(context).edit().remove(KEY_KEYWORDS).apply()
    }

    fun autoPauseOnScreenOff(context: Context): Boolean =
        sp(context).getBoolean(KEY_AUTO_PAUSE, true)

    fun setAutoPauseOnScreenOff(context: Context, value: Boolean) {
        sp(context).edit().putBoolean(KEY_AUTO_PAUSE, value).apply()
    }
}
