package app.huntersystem.ui.today

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.huntersystem.domain.ChallengeStatus
import app.huntersystem.domain.Challenges
import app.huntersystem.ui.components.InfoDialog
import app.huntersystem.ui.components.SystemPanel
import app.huntersystem.ui.theme.HunterColors

/** Today's daily challenge and this week's weekly challenge, each with progress and its XP reward. */
@Composable
fun ChallengesPanel(daily: ChallengeStatus, weekly: ChallengeStatus, weekDaysLeft: Int) {
    var info by remember { mutableStateOf(false) }
    SystemPanel(title = "System challenges", accent = HunterColors.Warning) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                ChallengeRow("Daily", daily, "resets at midnight")
                Spacer(Modifier.height(12.dp))
                ChallengeRow("Weekly", weekly, if (weekDaysLeft <= 1) "last day" else "$weekDaysLeft days left")
            }
            IconButton(onClick = { info = true }) {
                Icon(Icons.Filled.Info, contentDescription = "How challenges work", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (info) InfoDialog("System challenges", Challenges.methodText()) { info = false }
}

@Composable
private fun ChallengeRow(label: String, s: ChallengeStatus, timeLeft: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(
            if (s.done) "+${s.challenge.xp} XP ✓" else "+${s.challenge.xp} XP",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (s.done) HunterColors.Success else HunterColors.Warning,
        )
    }
    Text(s.challenge.title, style = MaterialTheme.typography.titleMedium)
    LinearProgressIndicator(
        progress = { s.fraction },
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(6.dp),
        color = if (s.done) HunterColors.Success else HunterColors.Warning,
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    )
    Text(
        if (s.done) "Cleared" else "${s.progressText} · $timeLeft",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
