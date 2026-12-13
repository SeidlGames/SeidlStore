package eu.seidl.store.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import eu.seidl.store.BuildConfig
import eu.seidl.store.data.Downloader.Companion.toHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.MessageDigest

/**
 * Installs a verified APK through [PackageInstaller]. Android 12+ updates an app without a
 * dialog when the store installed it (USER_ACTION_NOT_REQUIRED, the store holds
 * UPDATE_PACKAGES_WITHOUT_USER_ACTION); the first install, and anything else the system wants
 * confirmed, comes back as [Outcome.WaitingForUser] and is finished through the confirmation
 * intent (started at once in the foreground, else offered in a notification by [InstallEvents]).
 */
class Installer(private val context: Context) {

    sealed interface Outcome {
        data object Success : Outcome
        data object WaitingForUser : Outcome
        data class Failure(val status: Int, val message: String?) : Outcome
    }

    class RefusedException(message: String) : Exception(message)

    /** Hex SHA-256 of this app's own signing certificate (the Seidl key). */
    val ownSigner: String? by lazy {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
        )
        info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()?.let { sha256(it) }
    }

    /**
     * Checks the APK (package name, signer) and commits it. [catalogSigner] is the catalogue's
     * expected certificate (null: not given). [waitForUser]: how long to wait for the user's
     * confirmation before returning [Outcome.WaitingForUser]; the install goes on regardless.
     * [name] is shown when the user has to be asked to finish it (a first install has no label yet).
     */
    suspend fun install(
        packageName: String,
        apk: File,
        catalogSigner: String?,
        waitForUser: Long = FOREGROUND_WAIT_MS,
        name: String = packageName,
    ): Outcome = withContext(Dispatchers.IO) {
        verify(packageName, apk, catalogSigner)
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(packageName)
            setSize(apk.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            setPackageSource(PackageInstaller.PACKAGE_SOURCE_STORE)
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT >= 34) setRequestUpdateOwnership(true)
        }
        val sessionId = installer.createSession(params)
        val result = InstallEvents.expect(sessionId, packageName, name)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val intent = Intent(context, InstallReceiver::class.java)
                    .setAction(InstallReceiver.ACTION)
                    .putExtra(InstallReceiver.EXTRA_PACKAGE, packageName)
                val pending = PendingIntent.getBroadcast(
                    context, sessionId, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            InstallEvents.forget(sessionId)
            try {
                installer.abandonSession(sessionId)
            } catch (_: Exception) {
                // The session may be gone already; the first exception is the one that matters.
            }
            throw e
        }
        withTimeoutOrNull(waitForUser) { result.await() } ?: Outcome.WaitingForUser
    }

    /** The APK must be the named package and carry the Seidl certificate. */
    private fun verify(packageName: String, apk: File, catalogSigner: String?) {
        val info = context.packageManager.getPackageArchiveInfo(
            apk.path,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
        ) ?: throw RefusedException("Not a readable APK")
        if (info.packageName != packageName) {
            throw RefusedException("The APK is ${info.packageName}, not $packageName")
        }
        val signers = info.signingInfo?.apkContentsSigners?.map { sha256(it.toByteArray()) }.orEmpty()
        if (signers.isEmpty()) throw RefusedException("The APK is not signed")
        val expected = buildSet {
            // The release store trusts only its own certificate; the debug build is signed with
            // the debug key, so it goes by the catalogue's value alone.
            if (!BuildConfig.DEBUG) ownSigner?.let { add(it) }
            catalogSigner?.let { add(it) }
        }
        if (expected.isNotEmpty() && signers.none { it in expected }) {
            throw RefusedException("Not signed with the Seidl key")
        }
    }

    companion object {
        /** In the foreground the dialog is on screen; waiting longer than this means the user left. */
        const val FOREGROUND_WAIT_MS = 10 * 60 * 1000L

        /** In the background nobody confirms; hand the rest to the notification quickly. */
        const val BACKGROUND_WAIT_MS = 60 * 1000L

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
    }
}
