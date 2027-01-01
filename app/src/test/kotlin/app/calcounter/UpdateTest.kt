package app.calcounter

import android.content.Intent
import android.content.pm.PackageInfo
import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import app.calcounter.data.AutoBackup
import app.calcounter.data.Backup
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.remote.Updates
import app.calcounter.data.settings.SettingsStore
import app.calcounter.ui.settings.inShort
import app.calcounter.ui.settings.withBold
import app.calcounter.update.AppUpdater
import app.calcounter.update.UpdateStep
import java.io.File
import java.io.IOException
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.ByteString.Companion.encodeUtf8
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkInfo

@RunWith(RobolectricTestRunner::class)
class UpdateTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val packages = shadowOf(context.packageManager)
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val settings by lazy { SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "test.preferences_pb") }) }
    private val scope = CoroutineScope(Dispatchers.Default)

    private var file = "the new app"
    private var release = release()
    private var downloads = 0
    private val gitHub = OkHttpClient.Builder().addInterceptor { chain ->
        val isApk = chain.request().url.encodedPath.endsWith(".apk")
        if (isApk) downloads++
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (release.isEmpty()) 404 else 200).message("").body((if (isApk) file else release).toResponseBody()).build()
    }.build()
    private val updates = Updates(gitHub, "https://github.test/latest")
    private val updater by lazy { AppUpdater(context, updates, settings, AutoBackup(context, Backup(database, settings, context.contentResolver), settings)) }

    private fun release(tag: String = "v99.0.0", apk: String = "CalCounter-99.0.0.apk", size: Int = 11, digest: String? = "\"sha256:${"the new app".encodeUtf8().sha256().hex()}\"") =
        """{"tag_name": "$tag", "html_url": "https://github.test/page", "body": "\nBetter.\n\n- **One.** More\n\n**Install:** download it",
            "assets": [{"name": "$apk", "browser_download_url": "https://github.test/$apk", "size": $size, "digest": $digest}]}"""

    /** Android reads this out of the file, which isn't a real app here. */
    private fun downloadIs(versionCode: Long, name: String = context.packageName) = packages.setPackageArchiveInfo(
        File(context.cacheDir, "updates/unfinished").path, PackageInfo().apply { packageName = name; longVersionCode = versionCode },
    )

    @AfterTest
    fun close() {
        scope.cancel()
        database.close()
    }

    @Test
    fun `a newer release is offered with what's new in it`() = runBlocking {
        val update = assertNotNull(updates.newerVersion())
        assertEquals("99.0.0", update.version)
        assertEquals("Better.\n\n- **One.** More", update.notes)
        assertEquals("One. More", withBold("**One.** More").text)
        assertEquals(listOf("- One", "- Two", "Summary."), listOf("- **One.** More", "- **Two,** and more", "Summary.").map(::inShort))
        for (nothing in listOf("", release(tag = "v0.9"), release(tag = "v99/../../etc"), release(tag = "signing-key"), release(apk = "notes.txt"))) {
            release = nothing
            assertNull(updates.newerVersion(), nothing)
        }
        release = "<html>"
        assertFailsWith<IOException> { updates.newerVersion() }
        Unit
    }

    @Test
    fun `an update is downloaded once and handed to Android, also after a failed try`() = runBlocking {
        downloadIs(BuildConfig.VERSION_CODE + 1L)
        release = release(size = 12)
        updater.look()
        updater.installAskingFirst()
        assertEquals(UpdateStep.Failed, updater.step.value)
        release = release()
        downloads = 0
        updater.look()
        repeat(2) {
            updater.installAskingFirst()
            assertEquals(UpdateStep.HandedToAndroid, updater.step.value)
            val asked = shadowOf(context).nextStartedActivity
            assertEquals("application/vnd.android.package-archive", asked.type)
            assertTrue(asked.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals(file, context.contentResolver.openInputStream(asked.data!!)!!.use { it.readBytes().decodeToString() })
        }
        assertEquals(1, downloads)
        updater.removeDownloads()
        updater.installAskingFirst()
        assertEquals(2, downloads)
    }

    @Test
    fun `a file that is damaged, cut short, older or another app is never installed`() = runBlocking {
        suspend fun fails(why: String) {
            updater.look()
            updater.installAskingFirst()
            assertEquals(UpdateStep.Failed, updater.step.value, why)
            assertNull(shadowOf(context).nextStartedActivity, why)
        }
        downloadIs(BuildConfig.VERSION_CODE + 1L)
        release = release(size = 12)
        fails("cut short")
        release = release(digest = "\"sha256:00\"")
        fails("damaged")
        release = release()
        downloadIs(BuildConfig.VERSION_CODE.toLong())
        fails("not newer")
        downloadIs(BuildConfig.VERSION_CODE + 1L, name = "com.example")
        fails("another app")
    }

    @Test
    fun `by itself it only installs when that is on and allowed, and nobody is using the app`() {
        downloadIs(BuildConfig.VERSION_CODE + 1L)
        val installer = context.packageManager.packageInstaller
        packages.setCanRequestPackageInstalls(false)
        runBlocking { updater.installWhileNotInUse() }
        packages.setCanRequestPackageInstalls(true)
        runBlocking { settings.update { it.copy(installUpdates = false) } }
        runBlocking { updater.installWhileNotInUse() }
        assertEquals(0, downloads)
        runBlocking { settings.update { it.copy(installUpdates = true) } }
        val installing = scope.async { updater.installWhileNotInUse() }
        val deadline = System.currentTimeMillis() + 10_000
        while (downloads == 0 && System.currentTimeMillis() < deadline) Thread.sleep(20)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(30))
        assertTrue(installer.mySessions.isEmpty(), "it still waits")
        while (!installing.isCompleted && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5))
            Thread.sleep(20)
        }
        assertTrue(installing.isCompleted)
        assertEquals(context.packageName, installer.mySessions.single().appPackageName)
        assertEquals("99.0.0", runBlocking { settings.current() }.triedToInstall)
        assertEquals(0, runBlocking { settings.current() }.lastUpdateCheck, "the app still looks when it's opened, in case Android said no")
    }

    @Suppress("DEPRECATION")
    @Test
    fun `an update is only promised when nothing stands in its way`() = runBlocking {
        fun isOn(type: Int) = shadowOf(context.getSystemService(ConnectivityManager::class.java)).setActiveNetworkInfo(ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, type, 0, true, NetworkInfo.State.CONNECTED))
        isOn(ConnectivityManager.TYPE_WIFI)
        packages.setCanRequestPackageInstalls(false)
        val update = assertNotNull(updater.look())
        assertFalse(updater.willInstallByItself(update), "Android hasn't allowed it")
        packages.setCanRequestPackageInstalls(true)
        assertTrue(updater.willInstallByItself(update))
        isOn(ConnectivityManager.TYPE_MOBILE)
        assertFalse(updater.willInstallByItself(update), "on mobile data")
        isOn(ConnectivityManager.TYPE_WIFI)
        settings.update { it.copy(triedToInstall = "99.0.0") }
        assertFalse(updater.willInstallByItself(update), "it didn't work before")
        settings.update { it.copy(triedToInstall = "98.0.0") }
        assertTrue(updater.willInstallByItself(update))
        settings.update { it.copy(checkUpdates = false) }
        assertFalse(updater.willInstallByItself(update), "turned off")
    }

    @Test
    fun `updates install by themselves where that was off only because nobody had turned it on`() = runBlocking {
        val store = PreferenceDataStoreFactory.create { File(folder.root, "old.preferences_pb") }
        store.edit { it[booleanPreferencesKey("install_updates")] = false }
        assertTrue(SettingsStore(store).current().installsUpdates)
        store.edit { it[booleanPreferencesKey("check_updates")] = false }
        assertFalse(SettingsStore(store).current().installsUpdates)
    }
}
