package app.huntersystem.ui.recap

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.domain.RecapData
import app.huntersystem.domain.RecapPeriod
import app.huntersystem.domain.TopItem
import app.huntersystem.ui.components.AnimatedNumber
import app.huntersystem.ui.components.Fmt
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import app.huntersystem.ui.theme.SystemLabelStyle
import kotlinx.coroutines.launch

class RecapViewModel(private val c: AppContainer) : ViewModel() {
    var period by mutableStateOf(RecapPeriod.LAST_6_MONTHS)
        private set
    var data by mutableStateOf<RecapData?>(null)
        private set
    var loading by mutableStateOf(true)
        private set

    init {
        load(period)
    }

    fun load(p: RecapPeriod) {
        period = p
        loading = true
        viewModelScope.launch {
            data = c.recaps.build(p)
            loading = false
        }
    }
}

private val slideColors = listOf(
    HunterColors.MonarchViolet, HunterColors.SystemBlue, HunterColors.Warning,
    HunterColors.Success, Color(0xFFEC4899), HunterColors.Water, Color(0xFFF97316),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecapScreen(onBack: () -> Unit) {
    val vm = hunterViewModel { RecapViewModel(it) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recap") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RecapPeriod.entries.forEach { p ->
                    FilterChip(selected = vm.period == p, onClick = { vm.load(p) }, label = { Text(p.label) })
                }
            }
            val d = vm.data
            when {
                vm.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                d == null || d.isEmpty -> Slide(0) {
                    Big("Nothing here yet")
                    Body("No workouts or tracker goals in ${vm.period.label.lowercase()}. Come back after a few quests.")
                }
                else -> Slides(d)
            }
        }
    }
}

@Composable
private fun Slides(d: RecapData) {
    val pages = buildList<@Composable () -> Unit> {
        add {
            Label("[SYSTEM] RECAP")
            Big(d.title)
            Body(d.rangeText)
            Spacer(Modifier.height(24.dp))
            Body("Swipe to see what you built →")
        }
        add {
            Label("QUESTS CLEARED")
            Number(d.workouts, "workouts")
            Body("on ${d.activeDays} days, about ${d.minutes / 60} h ${d.minutes % 60} min of training.")
        }
        add {
            Label("ENERGY SPENT")
            Number(d.kcal.toInt(), "kcal (est.)")
            Body("About ${d.samosas} samosas' worth.")
            if (d.volumeKg > 0) {
                Spacer(Modifier.height(16.dp))
                Number(d.volumeKg.toInt(), "kg lifted")
                Body("That's ${"%.1f".format(d.cars)} small cars.")
            }
            if (d.distanceKm > 0) Body("Plus ${Fmt.km(d.distanceKm)} km covered.")
        }
        if (d.topExercises.isNotEmpty()) add {
            Label("YOUR SIGNATURE MOVES")
            d.topExercises.forEachIndexed { i, t -> Ranked(i + 1, t, "workouts") }
            if (d.topMuscles.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Body("Most trained: " + d.topMuscles.joinToString(", ") { it.name.lowercase() } + ".")
            }
        }
        add {
            Label("YOUR RHYTHM")
            Number(d.longestStreak, "day longest streak")
            d.favouriteWeekday?.let { Body("Favourite training day: $it.") }
            Body("Active in ${d.activeWeeks} of ${d.totalWeeks} weeks; weekly target met ${d.targetWeeks} times.")
            if (d.bestWeekWorkouts > 0) Body("Best week: ${d.bestWeekWorkouts} workouts.")
        }
        if (d.sportsPlayed.isNotEmpty() || d.proteinGoalDays != null || d.waterGoalDays != null || d.avgSleepMin != null) add {
            if (d.sportsPlayed.isNotEmpty()) {
                Label("GAME DAYS")
                d.sportsPlayed.take(3).forEachIndexed { i, t -> Ranked(i + 1, t, "times") }
                Spacer(Modifier.height(16.dp))
            }
            if (d.proteinGoalDays != null || d.waterGoalDays != null || d.avgSleepMin != null) {
                Label("RECOVERY")
                d.proteinGoalDays?.let { Body("Protein target hit on $it days.") }
                d.waterGoalDays?.let { Body("Water target hit on $it days.") }
                d.avgSleepMin?.takeIf { it > 0 }?.let { Body("Average sleep ${it / 60} h ${it % 60} min, ${d.goodNights ?: 0} nights rated good.") }
            }
        }
        add {
            Label("HUNTER CLASS")
            Big(d.hunterClass)
            Body(d.classLine)
            Spacer(Modifier.height(16.dp))
            Number(d.xp, "XP earned")
        }
    }
    val state = rememberPagerState { pages.size }
    Column(Modifier.fillMaxSize()) {
        HorizontalPager(state = state, modifier = Modifier.weight(1f)) { page ->
            Slide(page) { pages[page]() }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(
                    Modifier.padding(3.dp).size(if (i == state.currentPage) 10.dp else 6.dp).clip(CircleShape)
                        .background(if (i == state.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                )
            }
        }
    }
}

@Composable
private fun Slide(index: Int, content: @Composable () -> Unit) {
    val accent = slideColors[index % slideColors.size]
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    Box(
        Modifier.fillMaxSize().padding(16.dp).clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.55f), Color(0xFF0B0E14)))),
        contentAlignment = Alignment.CenterStart,
    ) {
        AnimatedVisibility(shown, enter = fadeIn() + slideInVertically { it / 6 }) {
            Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
}

@Composable private fun Label(t: String) = Text(t, style = SystemLabelStyle, color = Color.White.copy(alpha = 0.8f))

@Composable private fun Big(t: String) = Text(t, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, color = Color.White)

@Composable private fun Body(t: String) = Text(t, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.9f))

@Composable
private fun Number(value: Int, unit: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        AnimatedNumber(value, MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black), Color.White)
        Spacer(Modifier.size(8.dp))
        Text(unit, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(bottom = 8.dp))
    }
}

@Composable
private fun Ranked(pos: Int, t: TopItem, unit: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$pos", fontSize = 28.sp, fontWeight = FontWeight.Black, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(width = 36.dp, height = 40.dp), textAlign = TextAlign.Start)
        Column {
            Text(t.name, style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text("${t.count} $unit", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
        }
    }
}
