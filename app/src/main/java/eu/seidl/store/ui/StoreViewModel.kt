package eu.seidl.store.ui

import android.app.Application
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.seidl.store.AppContainer
import eu.seidl.store.data.StorePrefs
import eu.seidl.store.data.StoreState
import eu.seidl.store.install.Phone
import eu.seidl.store.work.UpdateScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the phone allows the store right now (read again whenever the activity resumes). */
data class Permissions(val canInstall: Boolean, val notifications: Boolean)

class StoreViewModel(private val app: Application, private val container: AppContainer) : ViewModel() {
    private val repository = container.repository

    val state: StateFlow<StoreState> = repository.state
    val settings: StateFlow<StorePrefs.Settings> = container.prefs.settings

    private val _permissions = MutableStateFlow(readPermissions())
    val permissions: StateFlow<Permissions> = _permissions.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch { repository.refresh() }
    }

    /** The activity is in front again: installs may have finished, settings may have changed. */
    fun onResume() {
        _permissions.value = readPermissions()
        repository.refreshInstalled()
        container.notifier.clearUpdates()
    }

    fun install(packageName: String) = repository.install(packageName)

    fun updateAll() = repository.updateAll()

    fun clearError(packageName: String) = repository.clearError(packageName)

    /** A Samsung phone: its Automatische Sperre blocks every installer but Samsung's and Google's. */
    val samsung: Boolean = Phone.isSamsung(container.prefs)

    /** One UI's "Security and privacy" page, where the Automatische Sperre is. */
    fun securityIntent(): Intent = Phone.securityIntent()

    /** After the person changed the setting: forget the block and install what is pending. */
    fun retryAfterBlock() = repository.retryAfterBlock()

    fun icon(packageName: String): Drawable? = container.installed.icon(packageName)

    fun launchIntent(packageName: String): Intent? = container.installed.launchIntent(packageName)

    fun setBackgroundCheck(on: Boolean) {
        container.prefs.setBackgroundCheck(on)
        UpdateScheduler.apply(app, on)
    }

    fun setAutoInstall(on: Boolean) = container.prefs.setAutoInstall(on)

    /** Android's "Install unknown apps" page for the store. */
    fun unknownSourcesIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))

    fun notificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)

    var notificationsAsked: Boolean
        get() = container.prefs.notificationsAsked
        set(value) {
            container.prefs.notificationsAsked = value
        }

    private fun readPermissions() = Permissions(
        canInstall = container.installed.canInstall(),
        notifications = container.notifier.allowed(),
    )
}
