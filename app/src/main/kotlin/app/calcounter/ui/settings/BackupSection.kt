package app.calcounter.ui.settings

import android.database.SQLException
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.core.net.toUri
import app.calcounter.R
import app.calcounter.data.settings.Settings
import app.calcounter.ui.components.ActionRow
import app.calcounter.ui.components.Card
import app.calcounter.ui.components.RowLine
import app.calcounter.ui.components.SwitchRow
import app.calcounter.ui.labelInSentence
import java.io.IOException
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

internal const val BACKUP_NAME = "CalCounter backup.json"
internal val BACKUP_TYPES = arrayOf("application/json", "application/octet-stream")

@Composable
fun Backup(settings: Settings, actions: SettingsActions) {
    Card {
        SwitchRow("Back up every day", settings.backupFile != null, actions.backUpDaily, icon = R.drawable.ic_sync, body = "To Google Drive, or another place you choose.")
        if (settings.backupFile != null) {
            RowLine()
            val file = settings.backupFile.toUri()
            if (settings.backupFailed) {
                ActionRow(
                    "The last backup didn't work", actions.backUpNow, icon = R.drawable.ic_cloud_off,
                    body = "${place(file).replaceFirstChar { it.uppercase(Locale.UK) }} has the one from ${momentText(settings.lastBackup)}. Tap to try again.",
                )
                RowLine()
                ActionRow("Choose another file", { actions.backUpDaily(true) }, icon = R.drawable.ic_edit)
            } else {
                val warning = if (isOnThisPhone(file)) " It would be lost with the phone, so Google Drive is safer." else ""
                ActionRow("Saved ${momentText(settings.lastBackup)}", actions.backUpNow, icon = R.drawable.ic_check, body = "${if (isOnThisPhone(file)) "On" else "In"} ${place(file)}. Tap to save it again now.$warning")
            }
        }
    }
    Card {
        ActionRow("Save a copy now", actions.backup, icon = R.drawable.ic_upload, body = "Everything in one file.")
        RowLine()
        ActionRow("Restore a backup", actions.restore, icon = R.drawable.ic_download, body = "Replaces everything in the app.")
        RowLine()
        ActionRow("Export diary as a spreadsheet", actions.csv, icon = R.drawable.ic_ios_share, body = "For Excel or Google Sheets.")
    }
}

private fun isOnThisPhone(file: Uri) = file.authority.orEmpty().startsWith("com.android.")

private fun place(file: Uri): String {
    val keeper = file.authority.orEmpty()
    return when {
        isOnThisPhone(file) -> "this phone"
        "google.android.apps.docs" in keeper -> "Google Drive"
        "skydrive" in keeper -> "OneDrive"
        "dropbox" in keeper -> "Dropbox"
        else -> "the file you chose"
    }
}

internal fun momentText(millis: Long): String {
    val moment = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    return "${moment.toLocalDate().labelInSentence()} at ${clock(moment.toLocalTime())}"
}

internal fun clock(time: LocalTime) = "%02d:%02d".format(Locale.UK, time.hour, time.minute)

/** @return what to tell, or null when it worked. */
internal suspend fun problemWithFile(work: suspend () -> Unit): String? = try {
    work()
    null
} catch (_: IOException) {
    "That file couldn't be opened"
} catch (_: IllegalArgumentException) {
    "That isn't a CalCounter backup"
} catch (_: SQLException) {
    "That backup is damaged. Nothing was changed."
}
