package app.calcounter.ui

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** Short notices shown at the bottom of whichever screen is open. */
class Messages {
    class Message(val text: String, val actionLabel: String?, val action: suspend () -> Unit)

    private val channel = Channel<Message>(Channel.BUFFERED)
    val flow = channel.receiveAsFlow()

    fun show(text: String, actionLabel: String? = null, action: suspend () -> Unit = {}) {
        channel.trySend(Message(text, actionLabel, action))
    }
}
