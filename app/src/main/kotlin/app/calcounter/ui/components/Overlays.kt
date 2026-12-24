package app.calcounter.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calcounter.ui.theme.LocalLook

@Composable
fun Menu(open: Boolean, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = DropdownMenu(
    open, onClose, shape = RoundedCornerShape(20.dp), content = content, shadowElevation = 12.dp, tonalElevation = 0.dp,
    containerColor = if (LocalLook.current.isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
)

@Composable
fun MenuItem(text: String, onClick: () -> Unit, @DrawableRes icon: Int? = null) = DropdownMenuItem(
    { Text(text, style = MaterialTheme.typography.bodyLarge) }, onClick, leadingIcon = icon?.let { { AppIcon(it, null, tint = MaterialTheme.colorScheme.primary) } },
)

@Composable
fun AppDialog(
    title: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, enabled: Boolean = true, dismiss: String = "Cancel", onDismissAction: () -> Unit = onDismiss,
    content: @Composable ColumnScope.() -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss, shape = MaterialTheme.shapes.extraLarge, tonalElevation = 0.dp,
    containerColor = if (LocalLook.current.isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = { Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp), content = content) },
    confirmButton = { TextAction(confirm, onConfirm, enabled = enabled) },
    dismissButton = { TextAction(dismiss, onDismissAction, colour = MaterialTheme.colorScheme.onSurfaceVariant) },
)

/** @param scrolls false for a sheet with a part that scrolls by itself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheet(onDismiss: () -> Unit, scrolls: Boolean = true, content: @Composable ColumnScope.() -> Unit) = ModalBottomSheet(
    onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), tonalElevation = 0.dp,
    containerColor = if (LocalLook.current.isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
    dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(40.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.outlineVariant)) },
) { Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(bottom = 12.dp), content = content) }

@Composable
fun Notice(message: SnackbarVisuals, onAction: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).widthIn(max = 560.dp).fillMaxWidth().softShadow(shape, 2.4f).clip(shape).background(colours.inverseSurface)
            .heightIn(min = 54.dp).padding(start = 18.dp, end = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message.message, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = colours.inverseOnSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
        message.actionLabel?.let { TextAction(it, onAction, colour = colours.inversePrimary) }
    }
}
