package app.calcounter.update

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkRequest
import androidx.work.WorkerParameters
import app.calcounter.CalCounterApp
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.withTimeoutOrNull

class UpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        val finished = withTimeoutOrNull(LESS_THAN_ANDROID_ALLOWS) { (applicationContext as CalCounterApp).container.updater.installWhileNotInUse() }
        if (finished == null) Result.retry() else Result.success()
    } catch (_: IOException) {
        Result.retry()
    }

    companion object {
        private const val REGULARLY = "update"
        private const val SOON = "update_soon"
        private const val HOURS_BETWEEN = 6L
        private val LESS_THAN_ANDROID_ALLOWS = 9.minutes

        /** Updates what an earlier version has scheduled. */
        fun schedule(context: Context) {
            val regularly = PeriodicWorkRequestBuilder<UpdateWorker>(HOURS_BETWEEN, TimeUnit.HOURS).onWiFi().build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(REGULARLY, ExistingPeriodicWorkPolicy.UPDATE, regularly)
        }

        /** For a version that was just found while the app is open. */
        fun installSoon(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(SOON, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<UpdateWorker>().onWiFi().build())
        }

        fun cancel(context: Context) {
            listOf(REGULARLY, SOON).forEach(WorkManager.getInstance(context)::cancelUniqueWork)
        }

        private fun <B : WorkRequest.Builder<B, *>> B.onWiFi(): B =
            setConstraints(Constraints(requiredNetworkType = NetworkType.UNMETERED, requiresBatteryNotLow = true)).setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.MINUTES)
    }
}
