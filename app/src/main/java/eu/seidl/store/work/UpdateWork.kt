package eu.seidl.store.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.seidl.store.appContainer
import java.util.concurrent.TimeUnit

/** One background check: fetch the catalogue, then install or announce what is new. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repository = applicationContext.appContainer.repository
        val ok = repository.backgroundCheck()
        return if (ok || runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
    }

    private companion object {
        const val MAX_ATTEMPTS = 3
    }
}

/** About every six hours, on a network; nothing when the setting is off. */
object UpdateScheduler {
    private const val NAME = "update_check"
    private const val HOURS = 6L

    fun apply(context: Context, on: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (!on) {
            manager.cancelUniqueWork(NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(HOURS, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build(),
            )
            .build()
        manager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
