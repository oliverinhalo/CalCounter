package app.calcounter

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_CACHED
import android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
import android.app.ApplicationExitInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import app.calcounter.problems.Problem
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder

class ProblemsTest : AppTest() {
    override val problemsAreExpected = true

    private fun problems() = runBlocking { app.problems.all() }

    private fun unseen() = runBlocking { app.problems.unseen() }

    private fun crash(error: Throwable) = Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(Thread.currentThread(), error)

    private fun androidSays(reason: Int, importance: Int = IMPORTANCE_FOREGROUND, screen: String = "Add", trace: String? = null) =
        shadowOf(app.context.getSystemService(ActivityManager::class.java)).addApplicationExitInfo(
            ApplicationExitInfoBuilder.newBuilder().setReason(reason).setImportance(importance).setTimestamp(System.currentTimeMillis() + 1).setDescription("why")
                .setProcessStateSummary(screen.toByteArray()).apply { if (trace != null) setTraceInputStream(trace.byteInputStream()) }.build(),
        )

    @Test
    fun `after a crash the next start shows what happened, once`() {
        skipSetup()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Add food")
            see(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("water")
            see(hasText("Water", substring = true))
        }
        crash(IllegalArgumentException("Cannot round NaN value."))
        ActivityScenario.launch(MainActivity::class.java).use {
            see("CalCounter closed by itself")
            tap(hasText("What the report says"))
            see(hasText("Search: water", substring = true) and hasText("Cannot round NaN value.", substring = true) and hasText("ProblemsTest.kt", substring = true))
            tap("Carry on")
            see("Add food")
        }
        await("the problem to be seen") { unseen() == null }
        ActivityScenario.launch(MainActivity::class.java).use { see("Add food") }
        assertEquals(listOf(Problem.Kind.Closed), problems().map { it.kind })
    }

    @Test
    fun `the app starts even when the reports can't be read`() {
        skipSetup()
        val folder = File(app.context.noBackupFilesDir, "problems").apply { mkdirs() }
        File(folder, "asked").mkdir()
        File(folder, "odd.txt").writeText("not a report")
        ActivityScenario.launch(MainActivity::class.java).use { see("Add food") }
        assertEquals(emptyList(), problems())
    }

    @Test
    fun `work that fails in the background says so and closes nothing`() {
        skipSetup()
        ActivityScenario.launch(MainActivity::class.java).use {
            see("Add food")
            repeat(2) { app.scope.launch { failToSave() } }
            tap("Details")
            see("Problem reports")
            tap(hasText(" at ", substring = true))
            see(hasText("disk is full", substring = true))
        }
        assertEquals(listOf(Problem.Kind.Failed), problems().map { it.kind }, "the same failure is written down once")
        assertNull(unseen())
    }

    private fun failToSave(): Unit = throw IOException("disk is full")

    @Test
    fun `endings that only Android saw are written down too`() {
        unseen()
        androidSays(ApplicationExitInfo.REASON_LOW_MEMORY, IMPORTANCE_CACHED)
        androidSays(ApplicationExitInfo.REASON_USER_REQUESTED)
        assertNull(unseen())
        androidSays(ApplicationExitInfo.REASON_ANR, screen = "Scan", trace = "----- pid 7\n\n\"other\" prio=5\n  at a.b\n\n\"main\" prio=5\n  at app.calcounter.Slow.work\n\n\"last\" prio=5\n  at c.d")
        val froze = unseen()!!
        assertEquals(Problem.Kind.Froze, froze.kind)
        listOf("Scan", "why", "app.calcounter.Slow.work").forEach { assertContains(froze.report, it) }
        assertFalse("a.b" in froze.report || "c.d" in froze.report)
        assertEquals(1, problems().size)
    }

    @Test
    fun `a crash that was written down is not added again from what Android saw`() {
        unseen()
        crash(IllegalStateException("first"))
        androidSays(ApplicationExitInfo.REASON_CRASH)
        File(app.context.noBackupFilesDir, "problems/asked").writeText("${problems().single().at}")
        assertContains(unseen()!!.report, "first")
        assertEquals(1, problems().size)
    }

    @Test
    fun `reports hold no key, stay short enough to share, and don't pile up`() {
        crash(IllegalArgumentException("Unexpected char in x-api-key value: sk-ant-api03-SECRET", IllegalStateException("the cause ".repeat(10_000))))
        val report = problems().single().report
        assertFalse("SECRET" in report)
        assertContains(report, "x-api-key")
        assert(report.length < 20_000)
        repeat(12) {
            Thread.sleep(2)
            crash(IllegalStateException("number $it"))
        }
        assertEquals(10, problems().size)
        assertContains(problems().first().report, "number 11")
    }
}
