package app.huntersystem.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.huntersystem.R
import app.huntersystem.data.MetaEntity
import app.huntersystem.data.PlanRepository
import app.huntersystem.data.ProfileRepository
import app.huntersystem.data.ProgressDao
import app.huntersystem.data.RankDao
import app.huntersystem.data.TrackerRepository
import app.huntersystem.data.WorkoutRepository
import app.huntersystem.domain.DayStatus
import app.huntersystem.domain.ReminderKind
import app.huntersystem.domain.ReminderSchedule
import app.huntersystem.domain.ReminderSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime
import java.time.ZoneId

/** What a reminder says. */
data class ReminderMessage(val title: String, val text: String)

/**
 * Reminders: settings (kept in the `meta` table, so backups carry them), alarm scheduling, and the
 * notification itself. Each reminder checks right before it shows, so it stays quiet when you've
 * already done the thing (trained, drunk enough, logged sleep...).
 */
class Reminders(
    context: Context,
    private val rankDao: RankDao,
    private val profiles: ProfileRepository,
    private val plans: PlanRepository,
    private val workouts: WorkoutRepository,
    private val trackers: TrackerRepository,
    private val progressDao: ProgressDao,
) {
    private val app = context.applicationContext

    val settings: Flow<ReminderSettings> = rankDao.observeMeta()
        .map { list -> ReminderSettings.decode(list.firstOrNull { it.key == KEY }?.value) }
        .distinctUntilChanged()

    suspend fun save(s: ReminderSettings) = rankDao.putMeta(listOf(MetaEntity(KEY, s.encode())))

    /** Android 13+ needs the user's permission to show notifications; older versions just need them switched on. */
    fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return app.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: false
    }

    fun createChannel() {
        val channel = NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Workout, water, protein, sleep and weigh-in reminders"
        }
        app.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    /** Sets (or clears) the alarm for every reminder. Safe to call any time; it replaces earlier alarms. */
    fun scheduleAll(s: ReminderSettings) = ReminderKind.entries.forEach { schedule(it, s) }

    private fun schedule(k: ReminderKind, s: ReminderSettings) {
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(k)
        am.cancel(pi)
        val next = ReminderSchedule.next(k, s, LocalDateTime.now()) ?: return
        val millis = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Inexact on purpose: no special alarm permission needed, and Android may batch it by a few minutes to save battery.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
    }

    private fun pending(k: ReminderKind): PendingIntent = PendingIntent.getBroadcast(
        app,
        k.ordinal,
        Intent(app, ReminderReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_KIND, k.name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Called by the alarm: show the reminder if it's still useful, then book the next one. */
    suspend fun fire(k: ReminderKind) {
        val s = settings.first()
        if (s.isOn(k)) message(k)?.let { show(k, it) }
        schedule(k, s)
    }

    /** Shows one sample right away, so you can check notifications reach you. */
    fun test() = show(null, ReminderMessage("[System] Reminders are on", "This is how your reminders will look."))

    private suspend fun message(k: ReminderKind): ReminderMessage? {
        val p = profiles.profile.first() ?: return null
        val today = WorkoutRepository.today()
        return when (k) {
            ReminderKind.WORKOUT -> {
                if (workouts.activeSession.first() != null) return null
                val plan = plans.today.first() ?: return null
                if (plan.today.status != DayStatus.TRAIN && plan.today.status != DayStatus.SPORT) return null
                ReminderMessage(
                    "[System] Daily quest: ${plan.session.title}",
                    "${plan.session.focus} · about ${plan.session.minutes} min. Clear it to earn XP.",
                )
            }
            ReminderKind.WATER -> {
                if (!p.trackWater) return null
                val w = trackers.water(today).first()
                if (w.targetMl <= 0 || w.totalMl >= w.targetMl) return null
                ReminderMessage("[System] Hydration check", "${litres(w.totalMl)} of ${litres(w.targetMl)} L today. Time for a glass of water.")
            }
            ReminderKind.PROTEIN -> {
                if (!p.trackProtein) return null
                val pr = trackers.protein(today).first()
                if (pr.targetG <= 0 || pr.totalG >= pr.targetG) return null
                ReminderMessage(
                    "[System] Protein check",
                    "${pr.totalG.toInt()} of ${pr.targetG} g today. ${(pr.targetG - pr.totalG).toInt()} g to go.",
                )
            }
            ReminderKind.SLEEP -> {
                if (!p.trackSleep) return null
                if (trackers.sleep(today).first().entry != null) return null
                ReminderMessage("[System] Log last night's sleep", "Bedtime and wake-up time. Takes ten seconds.")
            }
            ReminderKind.WEIGH_IN -> {
                if (progressDao.observeWeights().first().any { it.epochDay == today }) return null
                ReminderMessage("[System] Weekly weigh-in", "Weigh yourself after waking, before eating, and log it in Train → Progress.")
            }
        }
    }

    private fun show(k: ReminderKind?, m: ReminderMessage) {
        if (!canNotify()) return
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = launch?.let { PendingIntent.getActivity(app, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        val n = Notification.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_hunter)
            .setColor(0xFF8B5CF6.toInt())
            .setContentTitle(m.title)
            .setContentText(m.text)
            .setStyle(Notification.BigTextStyle().bigText(m.text))
            .setAutoCancel(true)
            .apply { if (open != null) setContentIntent(open) }
            .build()
        runCatching { app.getSystemService(NotificationManager::class.java)?.notify(NOTIFY_BASE + (k?.ordinal ?: 99), n) }
    }

    private fun litres(ml: Int) = "%.1f".format(ml / 1000.0)

    companion object {
        const val KEY = "reminders"
        const val CHANNEL = "reminders"
        const val ACTION_FIRE = "app.huntersystem.REMINDER"
        const val EXTRA_KIND = "kind"
        private const val NOTIFY_BASE = 1000
    }
}
