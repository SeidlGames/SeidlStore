package eu.seidl.store.install

import android.content.pm.PackageInstaller

/** Reading a failed [PackageInstaller] session. */
object InstallFailure {
    /**
     * True when the phone itself refused, not the APK: a package verifier such as Samsung's
     * Automatische Sperre (Auto Blocker), a user restriction, a work policy. Android reports those
     * as [PackageInstaller.STATUS_FAILURE_BLOCKED]; some builds keep a generic status and only
     * say so in the message ("INSTALL_FAILED_VERIFICATION_FAILURE", "blocked", "restricted").
     * Such a failure repeats until the person changes a setting, so the store stops trying by
     * itself and says what to do instead.
     */
    fun isBlocked(status: Int, message: String?): Boolean {
        if (status == PackageInstaller.STATUS_FAILURE_BLOCKED) return true
        val text = message?.lowercase() ?: return false
        return WORDS.any { it in text }
    }

    private val WORDS = listOf("verification", "blocked", "restrict")
}
