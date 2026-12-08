package app.huntersystem.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.huntersystem.AppContainer
import app.huntersystem.data.DayMark
import app.huntersystem.data.WorkoutRepository
import app.huntersystem.ui.nav.hunterViewModel
import app.huntersystem.ui.theme.HunterColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class CalendarViewModel(c: AppContainer) : ViewModel() {
    val marks: StateFlow<Map<Long, DayMark>> = c.dayMarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
}

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(onBack: () -> Unit, onOpenDay: (Long) -> Unit) {
    val vm = hunterViewModel { CalendarViewModel(it) }
    val marks by vm.marks.collectAsStateWithLifecycle()
    val today = WorkoutRepository.today()
    val thisMonth = YearMonth.now()
    var monthIndex by rememberSaveable { mutableStateOf(0) } // 0 = this month, -1 = last month, ...
    val month = thisMonth.plusMonths(monthIndex.toLong())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calendar") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthIndex-- }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Text(month.format(monthTitle), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { monthIndex++ }, enabled = monthIndex < 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach { d ->
                    Text(
                        d.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            MonthGrid(month, today, marks, onOpenDay)
            Spacer(Modifier.height(16.dp))
            val first = month.atDay(1).toEpochDay()
            val last = month.atEndOfMonth().toEpochDay()
            val workoutDays = marks.count { (day, m) -> day in first..last && m.workout }
            Text("$workoutDays workout day(s) this month", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Legend()
            Spacer(Modifier.height(8.dp))
            Text(
                "Tap any past day to see or add workouts and tracker entries for that day.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: Long, marks: Map<Long, DayMark>, onOpenDay: (Long) -> Unit) {
    val firstDay = month.atDay(1)
    val leadingBlanks = firstDay.dayOfWeek.value - 1 // Monday-first weeks
    val days = month.lengthOfMonth()
    val cells = leadingBlanks + days
    val rows = (cells + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 0 until 7) {
                    val index = r * 7 + c
                    val dayNum = index - leadingBlanks + 1
                    Box(Modifier.weight(1f).aspectRatio(0.85f)) {
                        if (dayNum in 1..days) {
                            val epochDay = firstDay.plusDays((dayNum - 1).toLong()).toEpochDay()
                            DayCell(dayNum, epochDay == today, epochDay > today, marks[epochDay]) { onOpenDay(epochDay) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: Int, isToday: Boolean, future: Boolean, mark: DayMark?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val workout = mark?.workout == true
    Column(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(if (workout) HunterColors.SystemBlue.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer)
            .border(if (isToday) 2.dp else 0.dp, if (isToday) HunterColors.SystemBlue else Color.Transparent, shape)
            .clickable(enabled = !future, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            day.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (future) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (workout) Dot(HunterColors.SystemBlue)
            if (mark?.protein == true) Dot(HunterColors.Success)
            if (mark?.water == true) Dot(HunterColors.Water)
            if (mark?.sleep == true) Dot(HunterColors.MonarchViolet)
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(5.dp).clip(CircleShape).background(color))
}

@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem(HunterColors.SystemBlue, "Workout")
        LegendItem(HunterColors.Success, "Protein")
        LegendItem(HunterColors.Water, "Water")
        LegendItem(HunterColors.MonarchViolet, "Sleep")
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color)
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "Tuesday, 8 December 2026" */
fun longDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault()))
