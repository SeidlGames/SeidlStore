package eu.seidl.store.data

import android.content.Context
import android.util.Log
import eu.seidl.store.BuildConfig
import eu.seidl.store.install.InstallEvents
import eu.seidl.store.install.InstallFailure
import eu.seidl.store.install.Installer
import eu.seidl.store.install.Phone
import eu.seidl.store.work.UpdateNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** What is going on with one app right now. */
sealed interface Progress {
    data class Downloading(val fraction: Float) : Progress
    data object Installing : Progress
    data object WaitingForUser : Progress
}

enum class Status { NOT_INSTALLED, UPDATE, UP_TO_DATE, THIS_BUILD }

/** One line of the store: the catalogue's app, what the phone has, and what is happening. */
data class AppRow(
    val app: CatalogApp,
    val installed: InstalledApps.Installed?,
    val progress: Progress? = null,
    val error: StoreError? = null,
) {
    val isSelf: Boolean get() = InstalledApps.isSelf(app.packageName)

    val status: Status
        get() = when {
            isSelf && BuildConfig.DEBUG -> Status.THIS_BUILD
            installed == null -> Status.NOT_INSTALLED
            app.versionCode > installed.versionCode -> Status.UPDATE
            else -> Status.UP_TO_DATE
        }

    val busy: Boolean get() = progress != null
}

/** [BLOCKED]: the phone itself refused (Samsung's Automatische Sperre, a policy), see [InstallFailure]. */
enum class StoreError { NETWORK, DOWNLOAD, CHECKSUM, SIGNER, INSTALL, BLOCKED, NOT_ALLOWED, CATALOG }

data class StoreState(
    val rows: List<AppRow> = emptyList(),
    val refreshing: Boolean = false,
    /** The last refresh failed (the rows are the cached catalogue, if any). */
    val catalogError: StoreError? = null,
    val lastCheck: Long = 0L,
    val loadedOnce: Boolean = false,
    /** Since when the phone blocks installs (epoch millis), 0 = it does not; see [StorePrefs.installBlockedAt]. */
    val blockedSince: Long = 0L,
) {
    val updates: List<AppRow> get() = rows.filter { it.status == Status.UPDATE }
}

/**
 * The one place that knows the store's state: the catalogue, the installed versions and the
 * running downloads and installs. The UI and the background worker both go through it.
 */
class StoreRepository(
    private val context: Context,
    private val prefs: StorePrefs,
    private val source: CatalogSource,
    private val installed: InstalledApps,
    private val downloader: Downloader,
    private val installer: Installer,
    private val notifier: UpdateNotifier,
    private val scope: CoroutineScope,
) : InstallEvents.Listener {

    private val _state = MutableStateFlow(StoreState(lastCheck = prefs.lastCheck, blockedSince = prefs.installBlockedAt))
    val state: StateFlow<StoreState> = _state.asStateFlow()

    private var catalog: Catalog = Catalog.EMPTY
    private val jobs = HashMap<String, Job>()

    /** The store itself last: its update restarts the process. (Before `init`, which sorts.) */
    private val rowOrder = compareBy<AppRow>({ it.isSelf }, { it.app.name })

    init {
        source.cached()?.let { apply(it) }
        InstallEvents.listener = this
        InstallEvents.userActionHandler = notifier
    }

    /** Fetches the catalogue; false when that failed (the cached one stays). */
    suspend fun refresh(): Boolean {
        _state.update { it.copy(refreshing = true) }
        return try {
            val fetched = source.fetch()
            apply(fetched)
            downloader.cleanup(fetched)
            _state.update { it.copy(refreshing = false, catalogError = null, lastCheck = prefs.lastCheck, loadedOnce = true) }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Catalogue refresh failed", e)
            val error = if (e is IOException) StoreError.NETWORK else StoreError.CATALOG
            _state.update { it.copy(refreshing = false, catalogError = error, loadedOnce = true) }
            false
        }
    }

    /** Re-reads what is installed (after an install, or when the app comes to the front). */
    fun refreshInstalled() {
        _state.update { s -> s.copy(rows = s.rows.map { it.copy(installed = installed.lookup(it.app.packageName)) }) }
    }

    private fun apply(newCatalog: Catalog) {
        catalog = newCatalog
        _state.update { s ->
            val old = s.rows.associateBy { it.app.packageName }
            val rows = newCatalog.apps.map { app ->
                val before = old[app.packageName]
                AppRow(app, installed.lookup(app.packageName), before?.progress, before?.error)
            }
            s.copy(rows = rows.sortedWith(rowOrder))
        }
    }

    /** Starts installing or updating [packageName] (nothing while it is already running). */
    fun install(packageName: String) {
        if (jobs[packageName]?.isActive == true) return
        val row = _state.value.rows.firstOrNull { it.app.packageName == packageName } ?: return
        jobs[packageName] = scope.launch { installNow(row.app, Installer.FOREGROUND_WAIT_MS) }
    }

    fun updateAll() {
        _state.value.updates.forEach { install(it.app.packageName) }
    }

    /**
     * Downloads and installs one app, updating the row along the way. Returns the outcome, or null
     * when it failed before the system was asked (the row shows the error).
     */
    suspend fun installNow(app: CatalogApp, waitForUser: Long): Installer.Outcome? {
        val pkg = app.packageName
        if (!installed.canInstall()) {
            setRow(pkg, progress = null, error = StoreError.NOT_ALLOWED)
            return null
        }
        setRow(pkg, progress = Progress.Downloading(0f), error = null)
        return try {
            val apk = downloader.download(app) { fraction -> setRow(pkg, progress = Progress.Downloading(fraction)) }
            setRow(pkg, progress = Progress.Installing)
            val outcome = installer.install(pkg, apk, catalog.signer, waitForUser, name = app.name)
            when (outcome) {
                Installer.Outcome.Success -> {
                    setRow(pkg, progress = null, error = null)
                    clearBlock()
                    refreshInstalled()
                }
                Installer.Outcome.WaitingForUser -> setRow(pkg, progress = Progress.WaitingForUser)
                is Installer.Outcome.Failure -> setRow(pkg, progress = null, error = failure(pkg, outcome))
            }
            outcome
        } catch (e: Downloader.ChecksumMismatch) {
            setRow(pkg, progress = null, error = StoreError.CHECKSUM)
            null
        } catch (e: Installer.RefusedException) {
            Log.w(TAG, "Refused $pkg: ${e.message}")
            setRow(pkg, progress = null, error = StoreError.SIGNER)
            null
        } catch (e: Exception) {
            Log.w(TAG, "Download of $pkg failed", e)
            setRow(pkg, progress = null, error = StoreError.DOWNLOAD)
            null
        }
    }

    /** The background worker's run: refresh, then install (setting on) or announce the updates. */
    suspend fun backgroundCheck(): Boolean {
        if (!refresh()) return false
        val updates = _state.value.updates.filter { !it.busy }
        if (updates.isEmpty()) {
            notifier.clearUpdates()
            return true
        }
        if (!prefs.settings.value.autoInstall) {
            notifier.updatesAvailable(updates.map { it.app.name })
            return true
        }
        if (prefs.installBlockedAt != 0L) {
            // The phone refused the last install (Samsung's Automatische Sperre, a policy). Trying
            // again by itself would download and fail every six hours; the person has to change a
            // setting first, so say so and wait for an install that works (or "Try again").
            notifier.updatesBlocked(updates.map { it.app.name }, Phone.isSamsung(prefs))
            return true
        }
        val leftOver = ArrayList<String>()
        // Everything else first; the store itself last, because its update ends this process.
        val order = updates.sortedBy { it.isSelf }
        for ((i, row) in order.withIndex()) {
            val outcome = installNow(row.app, Installer.BACKGROUND_WAIT_MS)
            if (outcome !is Installer.Outcome.Success && outcome !is Installer.Outcome.WaitingForUser) leftOver += row.app.name
            if (prefs.installBlockedAt != 0L) {
                // Blocked: the rest would fail the same way, so they wait too.
                leftOver += order.drop(i + 1).map { it.app.name }
                break
            }
        }
        when {
            leftOver.isEmpty() -> notifier.clearUpdates()
            prefs.installBlockedAt != 0L -> notifier.updatesBlocked(leftOver, Phone.isSamsung(prefs))
            else -> notifier.updatesAvailable(leftOver)
        }
        return true
    }

    /** From [InstallEvents]: a session ended, maybe one started before the process was restarted. */
    override fun onFinished(packageName: String?, outcome: Installer.Outcome) {
        if (packageName != null) {
            when (outcome) {
                Installer.Outcome.Success -> {
                    setRow(packageName, progress = null, error = null)
                    clearBlock()
                }
                is Installer.Outcome.Failure -> setRow(packageName, progress = null, error = failure(packageName, outcome))
                Installer.Outcome.WaitingForUser -> Unit
            }
        }
        refreshInstalled()
    }

    fun clearError(packageName: String) = setRow(packageName, progress = null, error = null)

    /**
     * A failed session, sorted: blocked by the phone itself (Samsung's Automatische Sperre, a
     * policy; remembered, see [StorePrefs.installBlockedAt]) or an ordinary failure.
     */
    private fun failure(packageName: String, outcome: Installer.Outcome.Failure): StoreError {
        Log.w(TAG, "Install of $packageName failed: ${outcome.status} ${outcome.message}")
        if (!InstallFailure.isBlocked(outcome.status, outcome.message)) return StoreError.INSTALL
        val now = System.currentTimeMillis()
        prefs.installBlockedAt = now
        _state.update { it.copy(blockedSince = now) }
        return StoreError.BLOCKED
    }

    /** An install went through: the phone no longer blocks the store. */
    private fun clearBlock() {
        if (prefs.installBlockedAt == 0L) return
        prefs.installBlockedAt = 0L
        _state.update { it.copy(blockedSince = 0L) }
    }

    /** The person says the block is gone: forget it, drop its row errors, install what is pending. */
    fun retryAfterBlock() {
        clearBlock()
        _state.update { s -> s.copy(rows = s.rows.map { if (it.error == StoreError.BLOCKED) it.copy(error = null) else it }) }
        updateAll()
    }

    /** Debug builds only: show the blocked state for [packageName] without a Samsung phone. */
    fun debugSimulateBlock(packageName: String) {
        if (!BuildConfig.DEBUG) return
        setRow(packageName, progress = null, error = failure(packageName, Installer.Outcome.Failure(2, "simulated: INSTALL_FAILED_VERIFICATION_FAILURE")))
    }

    private fun setRow(packageName: String, progress: Progress?, error: StoreError? = _state.value.rows.firstOrNull { it.app.packageName == packageName }?.error) {
        _state.update { s ->
            s.copy(rows = s.rows.map { if (it.app.packageName == packageName) it.copy(progress = progress, error = error) else it })
        }
    }

    private companion object {
        const val TAG = "SeidlStore"
    }
}
