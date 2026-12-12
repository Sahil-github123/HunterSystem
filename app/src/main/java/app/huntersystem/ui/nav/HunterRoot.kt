package app.huntersystem.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.huntersystem.AppContainer
import app.huntersystem.ui.calendar.CalendarScreen
import app.huntersystem.ui.calendar.DayScreen
import app.huntersystem.ui.onboarding.OnboardingScreen
import app.huntersystem.ui.profile.ProfileScreen
import app.huntersystem.ui.progress.ExerciseProgressScreen
import app.huntersystem.ui.progress.ProgressScreen
import app.huntersystem.ui.rank.RankScreen
import app.huntersystem.ui.about.AboutScreen
import app.huntersystem.ui.recap.RecapScreen
import app.huntersystem.ui.reminders.RemindersScreen
import app.huntersystem.ui.today.TodayScreen
import app.huntersystem.ui.trackers.FoodScreen
import app.huntersystem.ui.train.ExercisePickerScreen
import app.huntersystem.ui.train.SessionScreen
import app.huntersystem.ui.train.SummaryScreen
import app.huntersystem.ui.train.TrainScreen
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

object Routes {
    const val ONBOARDING = "onboarding"
    const val TODAY = "today"
    const val TRAIN = "train"
    const val PROFILE = "profile"
    const val RANK = "rank"
    const val ABOUT = "about"
    const val RECAP = "recap"
    const val SESSION = "session"
    const val EDIT = "edit/{id}"
    const val PICKER = "picker/{add}/{sid}"
    const val SUMMARY = "summary/{id}/{fresh}"
    const val CALENDAR = "calendar"
    const val DAY = "day/{day}"
    const val FOOD = "food/{day}"
    const val PROGRESS = "progress"
    const val REMINDERS = "reminders"
    const val EXERCISE_PROGRESS = "progress/{id}"

    /** [sessionId] -1 = the live workout. */
    fun picker(add: Boolean, sessionId: Long = -1) = "picker/$add/$sessionId"
    fun summary(id: Long, fresh: Boolean) = "summary/$id/$fresh"
    fun edit(id: Long) = "edit/$id"
    fun day(epochDay: Long) = "day/$epochDay"
    fun food(epochDay: Long) = "food/$epochDay"
    fun exerciseProgress(exerciseId: String) = "progress/$exerciseId"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, "Today", Icons.Filled.Home),
    Tab(Routes.TRAIN, "Train", Icons.Filled.PlayArrow),
    Tab(Routes.RANK, "Rank", Icons.Filled.Star),
    Tab(Routes.PROFILE, "Profile", Icons.Filled.Person),
)

class RootViewModel(c: AppContainer) : ViewModel() {
    /** null while loading, then whether onboarding has been completed. */
    val onboarded: StateFlow<Boolean?> = c.profiles.profile.map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

@Composable
fun HunterRoot() {
    val root = hunterViewModel { RootViewModel(it) }
    val onboarded by root.onboarded.collectAsStateWithLifecycle()
    val ready = onboarded ?: run {
        Box(Modifier.fillMaxSize())
        return
    }
    // Decide the first screen once; later profile changes must not rebuild the navigation graph.
    val start = remember { if (ready) Routes.TODAY else Routes.ONBOARDING }
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    // The tab bar stays on every screen except onboarding and the workout editor (which has its own action bar).
    val showBar = current != null && current !in setOf(Routes.ONBOARDING, Routes.SESSION, Routes.EDIT)
    // On inner screens (calendar, a day, a summary...), keep highlighting the tab you came from.
    var lastTab by rememberSaveable { mutableStateOf(Routes.TODAY) }
    if (tabs.any { it.route == current } && current != lastTab) lastTab = current!!

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = lastTab == tab.route,
                            onClick = { nav.switchTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = start,
            // Inner screens shouldn't add the system navigation-bar space again under the tab bar.
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onFinished = {
                    nav.navigate(Routes.TODAY) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.TODAY) {
                TodayScreen(
                    onStartWorkout = { nav.navigate(Routes.SESSION) { launchSingleTop = true } },
                    onOpenCalendar = { nav.navigate(Routes.CALENDAR) { launchSingleTop = true } },
                    onOpenFoods = { nav.navigate(Routes.food(it)) },
                    onOpenRank = { nav.switchTab(Routes.RANK) },
                )
            }
            composable(Routes.TRAIN) {
                TrainScreen(
                    onStartWorkout = { nav.navigate(Routes.SESSION) { launchSingleTop = true } },
                    onBrowseLibrary = { nav.navigate(Routes.picker(false)) },
                    onOpenSession = { nav.navigate(Routes.summary(it, false)) },
                    onOpenProgress = { nav.navigate(Routes.PROGRESS) { launchSingleTop = true } },
                )
            }
            composable(Routes.PROGRESS) {
                ProgressScreen(onBack = { nav.popBackStack() }, onOpenExercise = { nav.navigate(Routes.exerciseProgress(it)) })
            }
            composable(Routes.EXERCISE_PROGRESS, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                ExerciseProgressScreen(exerciseId = id, onBack = { nav.popBackStack() })
            }
            composable(Routes.RANK) { RankScreen(onOpenRecap = { nav.navigate(Routes.RECAP) { launchSingleTop = true } }) }
            composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.RECAP) { RecapScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.REMINDERS) { RemindersScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PROFILE) {
                ProfileScreen(
                    onOpenAbout = { nav.navigate(Routes.ABOUT) { launchSingleTop = true } },
                    onOpenRecap = { nav.navigate(Routes.RECAP) { launchSingleTop = true } },
                    onOpenReminders = { nav.navigate(Routes.REMINDERS) { launchSingleTop = true } },
                    onDataReset = { hasProfile ->
                        // Start over from a clean back stack so no screen keeps showing replaced data.
                        nav.navigate(if (hasProfile) Routes.TODAY else Routes.ONBOARDING) {
                            popUpTo(nav.graph.id) { inclusive = true }
                        }
                    },
                )
            }
            composable(Routes.SESSION) {
                SessionScreen(
                    editId = null,
                    onBack = { nav.popBackStack() },
                    onAddExercise = { nav.navigate(Routes.picker(true)) },
                    onFinished = { id ->
                        nav.navigate(Routes.summary(id, true)) { popUpTo(Routes.SESSION) { inclusive = true } }
                    },
                    onDiscarded = { nav.popBackStack() },
                )
            }
            composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                SessionScreen(
                    editId = id,
                    onBack = { nav.popBackStack() },
                    onAddExercise = { sid -> nav.navigate(Routes.picker(true, sid)) },
                    onFinished = { nav.popBackStack() },
                    onDiscarded = { nav.popBackStack() },
                )
            }
            composable(
                Routes.PICKER,
                arguments = listOf(
                    navArgument("add") { type = NavType.BoolType },
                    navArgument("sid") { type = NavType.LongType },
                ),
            ) { entry ->
                val add = entry.arguments?.getBoolean("add") ?: false
                val sid = entry.arguments?.getLong("sid") ?: -1L
                ExercisePickerScreen(addMode = add, targetSessionId = sid, onBack = { nav.popBackStack() }, onAdded = { nav.popBackStack() })
            }
            composable(Routes.CALENDAR) {
                CalendarScreen(onBack = { nav.popBackStack() }, onOpenDay = { nav.navigate(Routes.day(it)) })
            }
            composable(Routes.DAY, arguments = listOf(navArgument("day") { type = NavType.LongType })) { entry ->
                val day = entry.arguments?.getLong("day") ?: 0L
                DayScreen(
                    epochDay = day,
                    onBack = { nav.popBackStack() },
                    onOpenWorkout = { nav.navigate(Routes.summary(it, false)) },
                    onEditWorkout = { nav.navigate(Routes.edit(it)) },
                    onOpenFoods = { nav.navigate(Routes.food(it)) },
                )
            }
            composable(Routes.FOOD, arguments = listOf(navArgument("day") { type = NavType.LongType })) { entry ->
                val day = entry.arguments?.getLong("day") ?: 0L
                FoodScreen(day = day, onBack = { nav.popBackStack() })
            }
            composable(
                Routes.SUMMARY,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType },
                    navArgument("fresh") { type = NavType.BoolType },
                ),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                val fresh = entry.arguments?.getBoolean("fresh") ?: false
                SummaryScreen(
                    sessionId = id,
                    justFinished = fresh,
                    onClose = { nav.popBackStack() },
                    onEdit = { nav.navigate(Routes.edit(it)) },
                )
            }
        }
    }
}

/**
 * Tapping a tab always lands on that tab's main page: any inner screens (Progress, Calendar, a summary...)
 * are closed first. Today stays the root, so tabs never pile up on the back stack.
 */
private fun NavHostController.switchTab(route: String) {
    if (route == Routes.TODAY) {
        if (!popBackStack(Routes.TODAY, inclusive = false)) navigate(Routes.TODAY) { launchSingleTop = true }
        return
    }
    navigate(route) {
        popUpTo(Routes.TODAY)
        launchSingleTop = true
    }
}
