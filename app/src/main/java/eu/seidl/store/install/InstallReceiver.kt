package eu.seidl.store.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller

/** The system's answer to a committed install session (see [Installer]). */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val packageName = intent.getStringExtra(EXTRA_PACKAGE)
            ?: intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                InstallEvents.userActionNeeded(context, sessionId, packageName, confirm)
            }
            PackageInstaller.STATUS_SUCCESS ->
                InstallEvents.finished(sessionId, packageName, Installer.Outcome.Success)
            else -> InstallEvents.finished(
                sessionId, packageName,
                Installer.Outcome.Failure(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)),
            )
        }
    }

    companion object {
        const val ACTION = "eu.seidl.store.INSTALL_STATUS"
        const val EXTRA_PACKAGE = "eu.seidl.store.PACKAGE"
    }
}
