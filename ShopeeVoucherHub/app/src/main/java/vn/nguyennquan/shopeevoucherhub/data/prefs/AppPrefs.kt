package vn.nguyennquan.shopeevoucherhub.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import vn.nguyennquan.shopeevoucherhub.domain.NoticeGroup
import vn.nguyennquan.shopeevoucherhub.domain.NoticePrefs
import java.io.IOException

enum class ThemeMode(val label: String) { SYSTEM("Theo máy"), LIGHT("Sáng"), DARK("Tối") }

data class AppSettings(val theme: ThemeMode = ThemeMode.SYSTEM, val notices: NoticePrefs = NoticePrefs())

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("app_prefs")

class AppPrefs(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.dataStore)

    val settings: Flow<AppSettings> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            val defaults = NoticePrefs()
            AppSettings(
                theme = ThemeMode.entries.firstOrNull { it.name == prefs[THEME] } ?: ThemeMode.SYSTEM,
                notices = NoticePrefs(
                    // Lưu nhóm bị TẮT, để nhóm thông báo thêm ở bản sau mặc định được bật.
                    enabled = NoticeGroup.entries.filter { it.name !in prefs[DISABLED].orEmpty() }.toSet(),
                    expiringLeadHours = prefs[LEAD_HOURS] ?: defaults.expiringLeadHours,
                    bigDiscountFrom = prefs[BIG_FROM] ?: defaults.bigDiscountFrom,
                ),
            )
        }

    suspend fun setTheme(mode: ThemeMode) {
        store.edit { it[THEME] = mode.name }
    }

    suspend fun setGroup(group: NoticeGroup, enabled: Boolean) {
        store.edit { prefs ->
            val disabled = prefs[DISABLED].orEmpty()
            prefs[DISABLED] = if (enabled) disabled - group.name else disabled + group.name
        }
    }

    suspend fun setExpiringLeadHours(hours: Int) {
        store.edit { it[LEAD_HOURS] = hours }
    }

    suspend fun setBigDiscountFrom(amount: Long) {
        store.edit { it[BIG_FROM] = amount }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val DISABLED = stringSetPreferencesKey("disabled_notice_groups")
        val LEAD_HOURS = intPreferencesKey("expiring_lead_hours")
        val BIG_FROM = longPreferencesKey("big_discount_from")
    }
}
