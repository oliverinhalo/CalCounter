package app.calcounter

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.calcounter.voice.VoiceActivity

abstract class AppTile : TileService() {
    protected abstract fun screen(): Intent

    override fun onStartListening() {
        // Without this the system may draw it as switched on.
        qsTile?.apply { state = Tile.STATE_INACTIVE }?.updateTile()
    }

    override fun onClick() {
        val open = PendingIntent.getActivity(this, 0, screen().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        if (isLocked) unlockAndRun { startActivityAndCollapse(open) } else startActivityAndCollapse(open)
    }
}

class ScanTile : AppTile() {
    override fun screen(): Intent = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_SCAN)
}

class VoiceTile : AppTile() {
    override fun screen() = Intent(this, VoiceActivity::class.java)
}

/** Names and icons have to be those in the manifest. */
enum class QuickTile(private val service: Class<out AppTile>, @StringRes private val label: Int, @DrawableRes private val icon: Int) {
    Scan(ScanTile::class.java, R.string.tile_scan, R.drawable.ic_barcode_scanner),
    Voice(VoiceTile::class.java, R.string.voice_name, R.drawable.ic_mic);

    fun askToAdd(context: Context, onAlreadyThere: () -> Unit) {
        context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(context, service), context.getString(label), Icon.createWithResource(context, icon), context.mainExecutor,
        ) { result -> if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) onAlreadyThere() }
    }
}
