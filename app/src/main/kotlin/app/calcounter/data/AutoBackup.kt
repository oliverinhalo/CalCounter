package app.calcounter.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.calcounter.CalCounterApp
import app.calcounter.data.settings.SettingsStore
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Saves a backup every day in one file that was chosen once, in Google Drive for example. */
class AutoBackup(private val context: Context, private val backup: Backup, private val settings: SettingsStore) {
    private val turn = Mutex()

    /** @return whether the first backup worked. If it didn't, everything stays as it was. */
    suspend fun startWith(file: Uri): Boolean = turn.withLock {
        try {
            context.contentResolver.takePersistableUriPermission(file, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            backup.exportTo(file)
        } catch (_: SecurityException) {
            return false
        } catch (_: IOException) {
            return false
        }
        forget(settings.current().backupFile?.takeIf { it != file.toString() })
        settings.update { it.copy(backupFile = file.toString(), lastBackup = System.currentTimeMillis(), backupFailed = false) }
        return true
    }

    suspend fun stop() = turn.withLock {
        forget(settings.current().backupFile)
        settings.update { it.copy(backupFile = null, backupFailed = false) }
    }

    private fun forget(file: String?) {
        if (file == null) return
        try {
            context.contentResolver.releasePersistableUriPermission(file.toUri(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (_: SecurityException) {
            // It was already taken back, for example because the file is gone.
        }
    }

    /** @return false when a backup is due but couldn't be saved. */
    suspend fun saveIfOn(): Boolean = turn.withLock {
        val file = settings.current().backupFile?.toUri() ?: return true
        val worked = try {
            backup.exportTo(file)
            true
        } catch (_: IOException) {
            false
        }
        settings.update { it.copy(lastBackup = if (worked) System.currentTimeMillis() else it.lastBackup, backupFailed = !worked) }
        return worked
    }
}

class BackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        if ((applicationContext as CalCounterApp).container.autoBackup.saveIfOn()) Result.success() else Result.retry()

    companion object {
        private const val WORK = "backup"

        fun schedule(context: Context) {
            val daily = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS)
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, daily)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK)
        }
    }
}
