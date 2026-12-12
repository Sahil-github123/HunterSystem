package app.huntersystem

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import app.huntersystem.domain.RestRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A running rest period. [endsAt] is wall-clock millis; [totalSec] is the full length, for the progress bar. */
data class RestState(val exerciseName: String, val endsAt: Long, val totalSec: Int)

/**
 * The rest countdown between sets. It lives for the whole app (not one screen), so it keeps running
 * if you open the exercise picker or leave the workout screen, and it vibrates the phone when rest is over.
 */
class RestTimer(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val _state = MutableStateFlow<RestState?>(null)
    val state: StateFlow<RestState?> = _state.asStateFlow()

    fun start(exerciseName: String, seconds: Int) {
        run(RestState(exerciseName, System.currentTimeMillis() + seconds * 1000L, seconds))
    }

    /** Adds (or with a negative value removes) time. Going to zero or below ends the rest without a buzz. */
    fun adjust(deltaSec: Int) {
        val s = _state.value ?: return
        val endsAt = s.endsAt + deltaSec * 1000L
        if (endsAt <= System.currentTimeMillis()) return skip()
        run(s.copy(endsAt = endsAt, totalSec = (s.totalSec + deltaSec).coerceAtLeast(RestRules.STEP_SEC)))
    }

    fun skip() {
        job?.cancel()
        _state.value = null
    }

    private fun run(s: RestState) {
        job?.cancel()
        _state.value = s
        job = scope.launch {
            delay((s.endsAt - System.currentTimeMillis()).coerceAtLeast(0L))
            _state.value = null
            buzz()
        }
    }

    private fun buzz() {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        // Three firm pulses, easy to feel in a pocket.
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 350, 200, 350, 200, 350), -1)
        runCatching {
            if (Build.VERSION.SDK_INT >= 33) {
                // Alarm usage so the buzz isn't dropped while the phone is on silent or the app is in the background.
                vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            } else {
                vibrator.vibrate(effect)
            }
        }
    }
}
