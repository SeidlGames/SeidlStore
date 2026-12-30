package eu.seidl.store.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the store remembers: two settings, the last catalogue and when it was checked. */
class StorePrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("store", Context.MODE_PRIVATE)

    /**
     * What is true of this phone only, left out of the backup (data_extraction_rules.xml): on a
     * new phone the permission has to be asked for again, and nothing has blocked an install yet.
     */
    private val device: SharedPreferences = context.getSharedPreferences("store_device", Context.MODE_PRIVATE)

    init {
        // Up to 0.1.2 both lay with the settings.
        if (prefs.contains(KEY_NOTIFICATIONS_ASKED) || prefs.contains(KEY_INSTALL_BLOCKED_AT)) {
            device.edit(commit = true) {
                putBoolean(KEY_NOTIFICATIONS_ASKED, prefs.getBoolean(KEY_NOTIFICATIONS_ASKED, false))
                putLong(KEY_INSTALL_BLOCKED_AT, prefs.getLong(KEY_INSTALL_BLOCKED_AT, 0L))
            }
            prefs.edit { remove(KEY_NOTIFICATIONS_ASKED).remove(KEY_INSTALL_BLOCKED_AT) }
        }
    }

    data class Settings(
        /** Look for updates in the background (WorkManager, about every six hours). */
        val backgroundCheck: Boolean,
        /** Install found updates without asking (for apps Seidl Store installed); else notify. */
        val autoInstall: Boolean,
    )

    private val _settings = MutableStateFlow(
        Settings(
            backgroundCheck = prefs.getBoolean(KEY_BACKGROUND_CHECK, true),
            autoInstall = prefs.getBoolean(KEY_AUTO_INSTALL, true),
        ),
    )
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun setBackgroundCheck(on: Boolean) {
        prefs.edit { putBoolean(KEY_BACKGROUND_CHECK, on) }
        _settings.value = _settings.value.copy(backgroundCheck = on)
    }

    fun setAutoInstall(on: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_INSTALL, on) }
        _settings.value = _settings.value.copy(autoInstall = on)
    }

    /** The last catalogue text that parsed, or null. */
    val catalogJson: String? get() = prefs.getString(KEY_CATALOG, null)

    /** When the catalogue was last fetched (epoch millis), 0 = never. */
    val lastCheck: Long get() = prefs.getLong(KEY_LAST_CHECK, 0L)

    fun saveCatalog(json: String) {
        prefs.edit {
            putString(KEY_CATALOG, json)
            putLong(KEY_LAST_CHECK, System.currentTimeMillis())
        }
    }

    /** Debug builds only: another catalogue URL (a local server) for testing; null = the real one. */
    var debugCatalogUrl: String?
        get() = prefs.getString(KEY_DEBUG_URL, null)
        set(value) = prefs.edit { if (value == null) remove(KEY_DEBUG_URL) else putString(KEY_DEBUG_URL, value) }

    /** The notification permission was asked for once (Android asks at most twice anyway). */
    var notificationsAsked: Boolean
        get() = device.getBoolean(KEY_NOTIFICATIONS_ASKED, false)
        set(value) = device.edit { putBoolean(KEY_NOTIFICATIONS_ASKED, value) }

    /**
     * When the phone itself last refused an install (Samsung's Automatische Sperre, a policy),
     * epoch millis; 0 = not since the last install that worked. While set, the background check
     * announces updates instead of trying to install them.
     */
    var installBlockedAt: Long
        get() = device.getLong(KEY_INSTALL_BLOCKED_AT, 0L)
        set(value) = device.edit { putLong(KEY_INSTALL_BLOCKED_AT, value) }

    /** Debug builds only: pretend to be a Samsung phone (the Automatische Sperre texts and buttons). */
    var debugSamsung: Boolean
        get() = prefs.getBoolean(KEY_DEBUG_SAMSUNG, false)
        set(value) = prefs.edit { putBoolean(KEY_DEBUG_SAMSUNG, value) }

    private companion object {
        const val KEY_BACKGROUND_CHECK = "background_check"
        const val KEY_AUTO_INSTALL = "auto_install"
        const val KEY_CATALOG = "catalog_json"
        const val KEY_LAST_CHECK = "last_check"
        const val KEY_NOTIFICATIONS_ASKED = "notifications_asked"
        const val KEY_INSTALL_BLOCKED_AT = "install_blocked_at"
        const val KEY_DEBUG_URL = "debug_catalog_url"
        const val KEY_DEBUG_SAMSUNG = "debug_samsung"
    }
}
