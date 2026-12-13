package eu.seidl.store.install

import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.ConcurrentHashMap

/**
 * Connects [Installer] (which commits a session and waits) with [InstallReceiver] (which gets the
 * system's answer, possibly after the process was restarted). One entry per open session.
 */
object InstallEvents {
    /** Told about every finished install, whoever started it (the repository refreshes its state). */
    fun interface Listener {
        fun onFinished(packageName: String?, outcome: Installer.Outcome)
    }

    /**
     * Shows the confirmation when the app is in the background (a notification). [name] is the
     * app's name from the catalogue when this process started the session, else null.
     */
    fun interface UserActionHandler {
        fun onUserActionNeeded(context: Context, packageName: String?, name: String?, confirm: Intent)
    }

    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Installer.Outcome>>()
    private val packages = ConcurrentHashMap<Int, String>()
    private val names = ConcurrentHashMap<Int, String>()

    @Volatile
    var listener: Listener? = null

    @Volatile
    var userActionHandler: UserActionHandler? = null

    fun expect(sessionId: Int, packageName: String, name: String = packageName): CompletableDeferred<Installer.Outcome> {
        packages[sessionId] = packageName
        names[sessionId] = name
        return CompletableDeferred<Installer.Outcome>().also { pending[sessionId] = it }
    }

    fun forget(sessionId: Int) {
        pending.remove(sessionId)
        packages.remove(sessionId)
        names.remove(sessionId)
    }

    fun userActionNeeded(context: Context, sessionId: Int, packageName: String?, confirm: Intent) {
        val pkg = packageName ?: packages[sessionId]
        val name = names[sessionId]
        if (AppVisibility.inForeground) {
            try {
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                Log.w("SeidlStore", "Could not open the install confirmation; notifying instead", e)
                userActionHandler?.onUserActionNeeded(context, pkg, name, confirm)
            }
        } else {
            userActionHandler?.onUserActionNeeded(context, pkg, name, confirm)
        }
    }

    fun finished(sessionId: Int, packageName: String?, outcome: Installer.Outcome) {
        val pkg = packageName ?: packages[sessionId]
        pending.remove(sessionId)?.complete(outcome)
        packages.remove(sessionId)
        names.remove(sessionId)
        listener?.onFinished(pkg, outcome)
    }
}

/** Whether an activity of the store is on screen (set by MainActivity). */
object AppVisibility {
    @Volatile
    var inForeground: Boolean = false
}
