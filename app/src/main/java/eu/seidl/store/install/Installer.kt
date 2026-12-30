package eu.seidl.store.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import eu.seidl.store.BuildConfig
import eu.seidl.store.data.Downloader
import eu.seidl.store.data.Downloader.Companion.toHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.DigestOutputStream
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
     * Checks the APK (package name, version, signer, and [sha256] over the very bytes handed to
     * the system) and commits it. [catalogSigner] is the catalogue's certificate (null: not
     * given); only a debug build goes by it. [wait]: how long to wait for the system's answer
     * before returning [Outcome.WaitingForUser]; the install goes on regardless.
     * [name] is shown when the user has to be asked to finish it (a first install has no label yet).
     */
    suspend fun install(
        packageName: String,
        apk: File,
        versionCode: Long,
        sha256: String,
        catalogSigner: String?,
        wait: Long = FOREGROUND_WAIT_MS,
        name: String = packageName,
    ): Outcome = withContext(Dispatchers.IO) {
        verify(packageName, apk, versionCode, catalogSigner)
        val installer = context.packageManager.packageInstaller
        // An earlier attempt nobody confirmed, or one cut off by the process ending, still holds
        // a copy of its APK in the system.
        installer.mySessions.filter { it.appPackageName == packageName }.forEach {
            InstallEvents.supersede(it.sessionId)
            try {
                installer.abandonSession(it.sessionId)
            } catch (_: Exception) {
                // It ended by itself in the meantime.
            }
        }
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
                    val digest = MessageDigest.getInstance("SHA-256")
                    apk.inputStream().use { it.copyTo(DigestOutputStream(out, digest)) }
                    session.fsync(out)
                    if (digest.digest().toHex() != sha256) throw Downloader.ChecksumMismatch()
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
        withTimeoutOrNull(wait) { result.await() } ?: Outcome.WaitingForUser
    }

    /** The APK must be the named package in the announced version and carry the Seidl certificate. */
    private fun verify(packageName: String, apk: File, versionCode: Long, catalogSigner: String?) {
        val info = context.packageManager.getPackageArchiveInfo(
            apk.path,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
        ) ?: throw RefusedException("Not a readable APK")
        if (info.packageName != packageName) {
            throw RefusedException("The APK is ${info.packageName}, not $packageName")
        }
        if (info.longVersionCode != versionCode) {
            throw RefusedException("The APK is version ${info.longVersionCode}, not $versionCode")
        }
        val signers = info.signingInfo?.apkContentsSigners?.map { sha256(it.toByteArray()) }.orEmpty()
        if (signers.isEmpty()) throw RefusedException("The APK is not signed")
        if (!trusted(signers, BuildConfig.DEBUG, ownSigner, catalogSigner)) {
            throw RefusedException("Not signed with the Seidl key")
        }
    }

    companion object {
        /**
         * The release store trusts its own certificate and nothing else, whatever the catalogue
         * says. The debug build is signed with the debug key, so it goes by the catalogue's value
         * (none given: the checksum alone).
         */
        fun trusted(signers: List<String>, debug: Boolean, own: String?, catalog: String?): Boolean =
            if (debug) signers.isNotEmpty() && (catalog == null || catalog in signers)
            else own != null && own in signers

        /** In the foreground: longer than Android needs for any of the apps. */
        const val FOREGROUND_WAIT_MS = 10 * 60 * 1000L

        /** In the background the worker goes on with the next app sooner. */
        const val BACKGROUND_WAIT_MS = 60 * 1000L

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
    }
}
