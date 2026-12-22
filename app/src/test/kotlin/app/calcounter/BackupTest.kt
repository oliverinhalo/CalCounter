package app.calcounter

import android.net.Uri
import androidx.core.net.toUri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.calcounter.data.AutoBackup
import app.calcounter.data.Backup
import app.calcounter.data.db.DiaryDatabase
import app.calcounter.data.db.WeighInEntity
import app.calcounter.data.settings.Settings
import app.calcounter.data.settings.SettingsStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class BackupTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private val database = DiaryDatabase.create(context, fileOrNullForMemory = null)
    private val settings by lazy { settingsIn("test") }
    private val backup by lazy { Backup(database, settings, context.contentResolver) }
    private val auto by lazy { AutoBackup(context, backup, settings) }

    private val drive = "content://com.google.android.apps.docs.storage/document/1".toUri()
    private val phone = "content://com.android.externalstorage.documents/document/2".toUri()

    @AfterTest
    fun close() = database.close()

    private fun settingsIn(name: String) = SettingsStore(PreferenceDataStoreFactory.create { File(folder.root, "$name.preferences_pb") })

    private fun saved(): Settings = runBlocking { settings.current() }

    private fun opens(file: Uri, stream: () -> OutputStream) = shadowOf(context.contentResolver).registerOutputStreamSupplier(file, stream)

    private fun keptFiles() = context.contentResolver.persistedUriPermissions.map { it.uri }

    @Test
    fun `the chosen file is saved at once and again every time`() = runBlocking {
        val written = mutableListOf<ByteArrayOutputStream>()
        opens(drive) { ByteArrayOutputStream().also { written += it } }
        assertTrue(auto.startWith(drive))
        assertEquals("$drive", saved().backupFile)
        assertEquals(listOf(drive), keptFiles())
        database.body().saveWeights(listOf(WeighInEntity(1, 78.4, 0)))
        assertTrue(auto.saveIfOn())
        assertEquals(2, written.size)
        assertFalse("78.4" in written.first().toString())
        assertTrue("78.4" in written.last().toString())
    }

    @Test
    fun `a file that stops working is noticed, and what is known about the last good one stays`() = runBlocking {
        opens(drive) { ByteArrayOutputStream() }
        auto.startWith(drive)
        val last = saved().lastBackup
        for (failure in listOf(IOException("offline"), SecurityException("taken back"), IllegalStateException("crashed"))) {
            opens(drive) { throw failure }
            assertFalse(auto.saveIfOn())
            assertEquals(true to last, saved().backupFailed to saved().lastBackup)
        }
        opens(drive) { ByteArrayOutputStream() }
        assertTrue(auto.saveIfOn())
        assertFalse(saved().backupFailed)
    }

    @Test
    fun `a new file that doesn't work leaves the old one in place`() = runBlocking {
        opens(drive) { ByteArrayOutputStream() }
        auto.startWith(drive)
        opens(phone) { throw IOException("full") }
        assertFalse(auto.startWith(phone))
        assertEquals("$drive", saved().backupFile)
        opens(phone) { ByteArrayOutputStream() }
        assertTrue(auto.startWith(phone))
        assertEquals("$phone", saved().backupFile)
        assertEquals(listOf(phone), keptFiles())
    }

    @Test
    fun `nothing is written once it's turned off`() = runBlocking {
        opens(drive) { ByteArrayOutputStream() }
        auto.startWith(drive)
        auto.stop()
        opens(drive) { error("Not to be opened") }
        assertTrue(auto.saveIfOn())
        assertNull(saved().backupFile)
        assertEquals(emptyList(), keptFiles())
    }

    @Test
    fun `a backup from another phone doesn't bring that phone's file and permissions`() = runBlocking {
        opens(drive) { ByteArrayOutputStream() }
        auto.startWith(drive)
        settings.update { it.copy(goalKcal = 1850, installUpdates = true, healthSync = true) }
        val fromOldPhone = backup.export()
        val newPhone = settingsIn("new")
        Backup(database, newPhone, context.contentResolver).import(fromOldPhone)
        val restored = newPhone.current()
        assertEquals(1850, restored.goalKcal)
        assertEquals(listOf(null, false, false, 0L), listOf(restored.backupFile, restored.installUpdates, restored.healthSync, restored.lastBackup))
    }
}
