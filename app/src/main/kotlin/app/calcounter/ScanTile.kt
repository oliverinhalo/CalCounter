package app.calcounter

import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Opens the barcode scanner from Quick Settings, wherever somebody is. */
class ScanTile : TileService() {
    override fun onStartListening() {
        // Without this the system may draw it as switched on.
        qsTile?.apply { state = Tile.STATE_INACTIVE }?.updateTile()
    }

    override fun onClick() {
        val scan = Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_SCAN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(this, 0, scan, PendingIntent.FLAG_IMMUTABLE)
        if (isLocked) unlockAndRun { startActivityAndCollapse(open) } else startActivityAndCollapse(open)
    }

    companion object {
        /** Has the system ask whether to add the tile. @param onAlreadyThere is called when there is nothing left to ask. */
        fun offer(context: Context, onAlreadyThere: () -> Unit) {
            context.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(context, ScanTile::class.java), context.getString(R.string.tile_scan), Icon.createWithResource(context, R.drawable.ic_barcode_scanner), context.mainExecutor,
            ) { result -> if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) onAlreadyThere() }
        }
    }
}
