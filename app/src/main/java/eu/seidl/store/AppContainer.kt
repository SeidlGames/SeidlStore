package eu.seidl.store

import android.content.Context
import eu.seidl.store.data.CatalogSource
import eu.seidl.store.data.Downloader
import eu.seidl.store.data.InstalledApps
import eu.seidl.store.data.StorePrefs
import eu.seidl.store.data.StoreRepository
import eu.seidl.store.install.Installer
import eu.seidl.store.work.UpdateNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Hand-wired dependencies (no DI framework), one per process. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = StorePrefs(context)
    val installed = InstalledApps(context)
    val notifier = UpdateNotifier(context)
    val repository = StoreRepository(
        context = context,
        prefs = prefs,
        source = CatalogSource(prefs),
        installed = installed,
        downloader = Downloader(File(context.cacheDir, "apk")),
        installer = Installer(context),
        notifier = notifier,
        scope = appScope,
    )
}

val Context.appContainer: AppContainer get() = (applicationContext as StoreApp).container
