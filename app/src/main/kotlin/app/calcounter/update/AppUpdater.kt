package app.calcounter.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller.SessionParams
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import app.calcounter.BuildConfig
import app.calcounter.data.AutoBackup
import app.calcounter.data.remote.AppUpdate
import app.calcounter.data.remote.Updates
import app.calcounter.data.settings.SettingsStore
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface UpdateStep {
    data object Offered : UpdateStep
    data class Downloading(val bytes: Long) : UpdateStep
    /** Android asks from here on. When it was turned down, the same button asks again. */
    data object HandedToAndroid : UpdateStep
    data object Failed : UpdateStep
}

/** Finds a newer version of the app, downloads it, and has Android install it over this one, which leaves all data as it is. */
class AppUpdater(private val context: Context, private val updates: Updates, private val settings: SettingsStore, private val autoBackup: AutoBackup) {
    private val packages: PackageManager get() = context.packageManager
    private val folder get() = File(context.cacheDir, "updates")
    private val turn = Mutex()
    private val installing = Mutex()

    private val found = MutableStateFlow<AppUpdate?>(null)
    val offer: StateFlow<AppUpdate?> = found

    private val progress = MutableStateFlow<UpdateStep>(UpdateStep.Offered)
    val step: StateFlow<UpdateStep> = progress

    val isShown = MutableStateFlow(false)

    val mayInstall: Boolean get() = packages.canRequestPackageInstalls()

    /** @throws IOException when offline. */
    suspend fun look(): AppUpdate? {
        found.value = updates.newerVersion()
        settings.update { it.copy(lastUpdateCheck = System.currentTimeMillis()) }
        return found.value
    }

    /** Otherwise somebody has to be asked: on mobile data, without Android's permission, or after it didn't work. */
    suspend fun willInstallByItself(update: AppUpdate): Boolean {
        val settings = settings.current()
        val isMetered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
        return settings.installsUpdates && mayInstall && !isMetered && settings.triedToInstall != update.version
    }

    suspend fun installAskingFirst() {
        val update = offer.value ?: return
        if (progress.value is UpdateStep.Downloading) return
        progress.value = UpdateStep.Downloading(0)
        progress.value = try {
            val apk = download(update)
            autoBackup.saveIfOn()
            context.startActivity(androidsInstaller(apk))
            UpdateStep.HandedToAndroid
        } catch (_: IOException) {
            UpdateStep.Failed
        }
    }

    private fun androidsInstaller(apk: File) = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.updates", apk), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Android allows this without a question, because it's the app's own update. It ends the app, so it waits until nobody is using it.
     * If Android wants to ask after all, nothing happens, and the app offers the update the next time it's opened. That is why this
     * doesn't count as having looked.
     */
    suspend fun installWhileNotInUse() {
        if (!settings.current().installsUpdates || !mayInstall || !installing.tryLock()) return
        try {
            val update = updates.newerVersion().also { found.value = it } ?: return
            val apk = download(update)
            autoBackup.saveIfOn()
            waitUntilNotInUse()
            settings.update { it.copy(triedToInstall = update.version) }
            installWithoutAsking(apk)
        } finally {
            installing.unlock()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun waitUntilNotInUse() = withContext(Dispatchers.Main) {
        ProcessLifecycleOwner.get().lifecycle.currentStateFlow.map { it.isAtLeast(Lifecycle.State.STARTED) }.distinctUntilChanged()
            .transformLatest { isInFront ->
                if (isInFront) return@transformLatest
                delay(LIKELY_GONE_AFTER)
                emit(Unit)
            }.first()
    }

    private suspend fun installWithoutAsking(apk: File) = withContext(Dispatchers.IO) {
        val installer = packages.packageInstaller
        installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        val params = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Android insists on somebody to tell. Nobody listens, because this app has ended by then.
            val outcome = Intent("${context.packageName}.UPDATED").setPackage(context.packageName)
            session.commit(PendingIntent.getBroadcast(context, id, outcome, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
        }
    }

    private suspend fun download(update: AppUpdate): File = turn.withLock {
        folder.mkdirs()
        val apk = File(folder, "CalCounter-${update.version}.apk")
        if (apk.exists()) return apk
        folder.listFiles()?.forEach { it.delete() }
        val unfinished = File(folder, "unfinished")
        updates.download(update, unfinished) { bytes -> if (progress.value is UpdateStep.Downloading) progress.value = UpdateStep.Downloading(bytes) }
        if (!isNewerThanThis(unfinished) || !unfinished.renameTo(apk)) throw IOException("The download isn't a newer CalCounter")
        return apk
    }

    suspend fun removeDownloads() = turn.withLock { withContext(Dispatchers.IO) { folder.deleteRecursively() } }

    private fun isNewerThanThis(apk: File): Boolean =
        packages.getPackageArchiveInfo(apk.path, 0)?.let { it.packageName == context.packageName && PackageInfoCompat.getLongVersionCode(it) > BuildConfig.VERSION_CODE } == true

    private companion object {
        val LIKELY_GONE_AFTER = 1.minutes
    }
}
