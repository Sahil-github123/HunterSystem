package app.huntersystem.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.huntersystem.HunterApp
import app.huntersystem.domain.ReminderKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** An alarm went off: check and show one reminder, then book its next time. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(Reminders.EXTRA_KIND)?.let { k -> ReminderKind.entries.firstOrNull { it.name == k } } ?: return
        val reminders = (context.applicationContext as HunterApp).container.reminders
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminders.fire(kind)
            } finally {
                done.finish()
            }
        }
    }
}

/** Alarms are wiped by a reboot, an app update or a clock change: book them all again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = (context.applicationContext as HunterApp).container.reminders
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminders.scheduleAll(reminders.settings.first())
            } finally {
                done.finish()
            }
        }
    }
}
