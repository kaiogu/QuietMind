package app.stillbell.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.stillbell.graph
import kotlinx.coroutines.launch

/**
 * Woken by the app's own alarms, and by the system when they need setting again: after a reboot, an update or a
 * change of the clock. Waking up is half the job, because [app.stillbell.StillbellApp] tidies up on every start.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val graph = context.graph
        val pending = goAsync()
        graph.scope.launch {
            try {
                when (intent.action) {
                    REMIND, REMIND_IN_DEEP_SLEEP -> graph.reminder.ring()
                    TIDY_UP -> Unit
                    else -> graph.reminder.schedule()
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val REMIND = "app.stillbell.REMIND"
        const val REMIND_IN_DEEP_SLEEP = "app.stillbell.REMIND_IN_DEEP_SLEEP"
        const val TIDY_UP = "app.stillbell.TIDY_UP"

        fun intent(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            context, 0, Intent(context, AlarmReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
