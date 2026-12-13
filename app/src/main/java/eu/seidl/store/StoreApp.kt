package eu.seidl.store

import android.app.Application
import eu.seidl.store.work.UpdateScheduler

class StoreApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.ensureChannel()
        UpdateScheduler.apply(this, container.prefs.settings.value.backgroundCheck)
    }
}
