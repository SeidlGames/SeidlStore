package eu.seidl.store.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import eu.seidl.store.BuildConfig

/** What the phone has: versions, icons and launch intents of the catalogue's packages. */
class InstalledApps(private val context: Context) {
    private val pm: PackageManager get() = context.packageManager

    data class Installed(
        val versionName: String,
        val versionCode: Long,
        /** The installer of record (null: unknown, or the system). */
        val installer: String?,
    )

    /** The installed version of [packageName], or null when it is not installed. */
    fun lookup(packageName: String): Installed? {
        val info = try {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } catch (_: PackageManager.NameNotFoundException) {
            return null
        }
        val installer = runCatching { pm.getInstallSourceInfo(packageName).installingPackageName }.getOrNull()
        return Installed(info.versionName ?: "", info.longVersionCode, installer)
    }

    fun icon(packageName: String): Drawable? =
        runCatching { pm.getApplicationIcon(packageName) }.getOrNull()

    fun launchIntent(packageName: String): Intent? = pm.getLaunchIntentForPackage(packageName)

    /** The store may install: the user has allowed "Install unknown apps" for it. */
    fun canInstall(): Boolean = pm.canRequestPackageInstalls()

    companion object {
        /** The catalogue's package of the store itself (the debug build drops its suffix). */
        val STORE_PACKAGE: String = BuildConfig.APPLICATION_ID.removeSuffix(".debug")

        /** True for the catalogue entry that is this very app. */
        fun isSelf(packageName: String): Boolean = packageName == STORE_PACKAGE
    }
}
