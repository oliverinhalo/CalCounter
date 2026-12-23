package app.calcounter.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

class Messages {
    class Message(override val message: String, override val actionLabel: String?, private val action: suspend () -> Unit) : SnackbarVisuals {
        override val duration = SnackbarDuration.Short
        override val withDismissAction = false
        private val wasTapped = AtomicBoolean()

        suspend fun act() {
            if (!wasTapped.getAndSet(true)) action()
        }
    }

    private val channel = Channel<Message>(Channel.BUFFERED)
    val flow = channel.receiveAsFlow()

    fun show(text: String, actionLabel: String? = null, action: suspend () -> Unit = {}) {
        channel.trySend(Message(text, actionLabel, action))
    }
}
