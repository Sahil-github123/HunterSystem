package app.huntersystem.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import app.huntersystem.AppContainer
import app.huntersystem.HunterApp
import app.huntersystem.R
import app.huntersystem.data.WorkoutRepository
import app.huntersystem.domain.DayStatus
import app.huntersystem.domain.Targets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** Everything the widget shows, worked out from the app's data. */
data class WidgetState(
    val rank: String,
    val xpLine: String,
    val rankProgress: Int,
    val quest: String,
    val challenge: String,
    val challengeProgress: Int,
    val kcal: String,
    val protein: String?,
    val water: String?,
)

/**
 * Home-screen widget: rank and XP, today's quest, the daily challenge, and today's kcal, protein and water,
 * with a "+ glass" button that logs water without opening the app. Tap anywhere else to open Hunter.
 * Refreshes every 30 minutes, when you leave the app, and after the button is used.
 */
class HunterWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val done = goAsync()
        scope.launch {
            try {
                render(context, manager, ids)
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Re-draws every Hunter widget on the home screen (does nothing if there are none). */
        fun requestUpdate(context: Context) {
            val app = context.applicationContext
            scope.launch { runCatching { render(app, AppWidgetManager.getInstance(app), null) } }
        }

        internal suspend fun render(context: Context, manager: AppWidgetManager, given: IntArray?) {
            val ids = given ?: manager.getAppWidgetIds(ComponentName(context, HunterWidget::class.java))
            if (ids.isEmpty()) return
            val container = (context.applicationContext as HunterApp).container
            val state = withTimeoutOrNull(10_000) { load(container) }
            val views = views(context, state)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private suspend fun load(c: AppContainer): WidgetState? {
            val rank = c.ranks.state.first() ?: return null
            val today = WorkoutRepository.today()
            val plan = c.plans.today.first()
            val p = rank.profile
            val quest = when {
                plan == null -> ""
                plan.today.status == DayStatus.DONE -> {
                    val q = plan.quests[today]
                    if (q == null || q.cleared) "Quest complete ✓" else "Quest incomplete · ${q.done}/${q.planned} sets"
                }
                plan.today.status == DayStatus.REST -> "Rest day · next: ${plan.session.title}"
                else -> "Quest: ${plan.session.title} · ~${plan.session.minutes} min"
            }
            val d = rank.daily
            val kcal = c.workouts.finishedOnDay(today).first().sumOf { it.kcal }
            val protein = if (p.trackProtein) c.trackers.protein(today).first().let { "${it.totalG.roundToInt()}/${it.targetG} g" } else null
            val water = if (p.trackWater) c.trackers.water(today).first().let { "%.1f/%.1f L".format(it.totalMl / 1000.0, it.targetMl / 1000.0) } else null
            val me = rank.me
            return WidgetState(
                rank = me.label,
                xpLine = "${"%,d".format(me.xp)} XP · ${me.tier.title}",
                rankProgress = (me.progress * 100).roundToInt(),
                quest = quest,
                challenge = if (d.done) "Daily ✓ ${d.challenge.title}" else "Daily · ${d.challenge.title} (${d.progressText})",
                challengeProgress = (d.fraction * 100).roundToInt(),
                kcal = "${kcal.roundToInt()} kcal",
                protein = protein,
                water = water,
            )
        }

        private fun views(context: Context, s: WidgetState?): RemoteViews {
            val v = RemoteViews(context.packageName, R.layout.widget_hunter)
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (launch != null) {
                v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 1, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            if (s == null) {
                v.setTextViewText(R.id.widget_rank, "—")
                v.setTextViewText(R.id.widget_xp, "Open Hunter to set up your profile")
                return v
            }
            v.setTextViewText(R.id.widget_rank, s.rank)
            v.setTextViewText(R.id.widget_xp, s.xpLine)
            v.setProgressBar(R.id.widget_rank_bar, 100, s.rankProgress, false)
            v.setTextViewText(R.id.widget_quest, s.quest)
            v.setTextViewText(R.id.widget_challenge, s.challenge)
            v.setProgressBar(R.id.widget_challenge_bar, 100, s.challengeProgress, false)
            v.setTextViewText(R.id.widget_kcal, s.kcal)
            v.setTextViewText(R.id.widget_protein, s.protein ?: "")
            v.setViewVisibility(R.id.widget_protein, if (s.protein != null) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.widget_water, s.water ?: "")
            v.setViewVisibility(R.id.widget_water, if (s.water != null) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.widget_add_water, if (s.water != null) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.widget_add_water, "+ ${Targets.GLASS_ML} ml")
            val add = Intent(context, WidgetActionReceiver::class.java).setAction(WidgetActionReceiver.ACTION_ADD_WATER)
            v.setOnClickPendingIntent(
                R.id.widget_add_water,
                PendingIntent.getBroadcast(context, 2, add, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            return v
        }
    }
}

/** The widget's "+ glass" button. Not exported: only the widget (this app) can send it. */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_ADD_WATER) return
        val container = (context.applicationContext as HunterApp).container
        val done = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                container.trackers.logWater(WorkoutRepository.today(), Targets.GLASS_ML)
                HunterWidget.render(context.applicationContext, AppWidgetManager.getInstance(context), null)
            } finally {
                done.finish()
            }
        }
    }

    companion object {
        const val ACTION_ADD_WATER = "app.huntersystem.widget.ADD_WATER"
    }
}
