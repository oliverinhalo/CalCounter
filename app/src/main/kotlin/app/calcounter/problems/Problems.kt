package app.calcounter.problems

import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import app.calcounter.BuildConfig
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class Problem(val at: Long, val kind: Kind, val report: String) {
    enum class Kind(val words: String) {
        Closed("CalCounter closed by itself"),
        Froze("CalCounter stopped responding"),
        Failed("Something didn't work"),
    }
}

/** Writes down what went wrong and what came before it. The reports stay on this phone until somebody shares them. */
class Problems(private val context: Context) {
    private val folder = File(context.noBackupFilesDir, "problems")
    private val lastSeen = Moment(File(folder, "seen"))
    private val lastAskedAndroid = Moment(File(folder, "asked"))
    private val activityManager = context.getSystemService(ActivityManager::class.java)
    private val steps = ArrayDeque<Step>()
    private val alreadyRecorded = mutableSetOf<String>()

    val isShown = MutableStateFlow(false)

    /** Several of a kind in a row, such as the letters of a search, count as one step. */
    @Synchronized
    fun note(what: String, detail: String = "") {
        if (steps.lastOrNull()?.what == what) steps.removeLast()
        steps += Step(System.currentTimeMillis(), what, detail)
        if (steps.size > STEPS_KEPT) steps.removeFirst()
    }

    /** Android remembers the screen too, for when the app ends without a chance to write anything. */
    suspend fun noteScreen(name: String, detail: String = "") {
        note(name, detail)
        withContext(Dispatchers.Default) { activityManager.setProcessStateSummary(name.toByteArray().take(MOST_BYTES_ANDROID_REMEMBERS).toByteArray()) }
    }

    fun recordCrashes() {
        val endingTheApp = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(error, Problem.Kind.Closed)
            endingTheApp?.uncaughtException(thread, error)
        }
    }

    /** The same failure is written down once, however often it's repeated. */
    @Synchronized
    fun record(error: Throwable, kind: Problem.Kind = Problem.Kind.Failed) {
        try {
            val trace = error.stackTraceToString().replace(claudeKey, "[key]").replace("\t", "  ")
            if (alreadyRecorded.add(trace) || kind == Problem.Kind.Closed) save(System.currentTimeMillis(), kind, trace)
        } catch (_: Throwable) {
            // The phone may be out of memory or storage. A second failure here would hide the first one.
        }
    }

    /** @return why the app ended the last time, unless that was seen before. */
    suspend fun unseen(): Problem? = withContext(Dispatchers.IO) {
        try {
            askAndroid()
            readAll().firstOrNull { it.kind != Problem.Kind.Failed }?.takeIf { it.at > lastSeen.read() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // The app waits for this answer before it shows anything.
        }
    }

    suspend fun setSeen(problem: Problem) = withContext(Dispatchers.IO) { lastSeen.write(problem.at) }

    /** Newest first. */
    suspend fun all(): List<Problem> = withContext(Dispatchers.IO) { readAll() }

    private fun readAll(): List<Problem> = files().mapNotNull { file ->
        val at = file.name.substringBefore('-').toLongOrNull() ?: return@mapNotNull null
        val kind = Problem.Kind.entries.find { file.nameWithoutExtension.endsWith("-${it.name}") } ?: return@mapNotNull null
        Problem(at, kind, file.readText())
    }

    private fun files(): List<File> = folder.listFiles { file -> file.extension == "txt" }.orEmpty().sortedByDescending { it.name }

    private fun save(at: Long, kind: Problem.Kind, details: String, steps: List<Step> = this.steps) {
        val report = listOf(
            "${kind.words}, ${time(at, "EEE d MMM yyyy HH:mm:ss")}\nCalCounter ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}",
            steps.joinToString("\n", "What came before:\n") { "${time(it.at, "HH:mm:ss")} ${it.what}" + if (it.detail.isEmpty()) "" else ": ${it.detail}" },
            shortened(details.trim()),
        ).joinToString("\n\n")
        folder.mkdirs()
        File(folder, "$at-${kind.name}.txt").writeText(report)
        files().drop(REPORTS_KEPT).forEach { it.delete() }
    }

    /** Finds the times that the app ended without this class being told: frozen, out of memory, or a crash outside Kotlin. */
    private fun askAndroid() {
        val asked = lastAskedAndroid.read()
        lastAskedAndroid.write(System.currentTimeMillis())
        val isFirstTime = asked == 0L
        if (isFirstTime) return
        val recorded = readAll().any { it.kind == Problem.Kind.Closed && it.at >= asked }
        activityManager.getHistoricalProcessExitReasons(null, 0, REPORTS_KEPT).filter { it.timestamp > asked }.forEach { end ->
            val kind = end.kindOfProblem() ?: return@forEach
            if (end.reason == ApplicationExitInfo.REASON_CRASH && recorded) return@forEach
            val screen = end.processStateSummary?.let { listOf(Step(end.timestamp, String(it))) }.orEmpty()
            save(end.timestamp, kind, listOfNotNull("Android says: ${end.description ?: "reason ${end.reason}"}", end.mainThread()).joinToString("\n\n"), screen)
        }
    }

    private fun ApplicationExitInfo.kindOfProblem(): Problem.Kind? = when (reason) {
        ApplicationExitInfo.REASON_ANR -> Problem.Kind.Froze
        ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> Problem.Kind.Closed
        // Android does this all the time to apps that nobody is looking at.
        ApplicationExitInfo.REASON_LOW_MEMORY, ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> Problem.Kind.Closed.takeIf { importance <= IMPORTANCE_FOREGROUND }
        else -> null
    }

    /** What the app was busy with when it froze. The trace has every thread, with an empty line after each. */
    private fun ApplicationExitInfo.mainThread(): String? {
        if (reason != ApplicationExitInfo.REASON_ANR) return null
        return traceInputStream?.bufferedReader()?.useLines { lines ->
            lines.dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.joinToString("\n")
        }
    }

    private class Step(val at: Long, val what: String, val detail: String = "")

    /** A point in time in a file of its own, because settings can't be read as early and as simply as this. */
    private class Moment(private val file: File) {
        fun read(): Long = if (file.exists()) file.readText().toLongOrNull() ?: 0 else 0

        fun write(at: Long) {
            file.parentFile?.mkdirs()
            file.writeText(at.toString())
        }
    }

    private companion object {
        const val STEPS_KEPT = 20
        const val REPORTS_KEPT = 10
        const val MOST_BYTES_ANDROID_REMEMBERS = 128
        const val LONGEST_START = 12_000
        const val LONGEST_END = 4_000

        /** An error about a header has the whole header in it, and reports are shared. */
        val claudeKey = Regex("sk-ant-\\S+")

        fun time(at: Long, pattern: String): String = DateTimeFormatter.ofPattern(pattern, Locale.UK).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

        /** The first cause is at the end, and endless recursion fills thousands of lines in between. */
        fun shortened(details: String): String =
            if (details.length <= LONGEST_START + LONGEST_END) details else "${details.take(LONGEST_START)}\n[…]\n${details.takeLast(LONGEST_END)}"
    }
}
