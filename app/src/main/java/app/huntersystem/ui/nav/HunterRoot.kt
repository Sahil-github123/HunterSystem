package app.huntersystem.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import app.huntersystem.ui.onboarding.OnboardingScreen
import app.huntersystem.ui.profile.ProfileScreen
import app.huntersystem.ui.today.TodayScreen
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
    const val SESSION = "session"
    const val PICKER = "picker/{add}"
    const val SUMMARY = "summary/{id}/{fresh}"

    fun picker(add: Boolean) = "picker/$add"
    fun summary(id: Long, fresh: Boolean) = "summary/$id/$fresh"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, "Today", Icons.Filled.Home),
    Tab(Routes.TRAIN, "Train", Icons.Filled.PlayArrow),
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
    val showBar = tabs.any { it.route == current }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = current == tab.route,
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
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onFinished = {
                    nav.navigate(Routes.TODAY) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.TODAY) {
                TodayScreen(
                    onStartWorkout = { nav.navigate(Routes.SESSION) { launchSingleTop = true } },
                    onOpenSession = { nav.navigate(Routes.summary(it, false)) },
                )
            }
            composable(Routes.TRAIN) {
                TrainScreen(
                    onStartWorkout = { nav.navigate(Routes.SESSION) { launchSingleTop = true } },
                    onBrowseLibrary = { nav.navigate(Routes.picker(false)) },
                    onOpenSession = { nav.navigate(Routes.summary(it, false)) },
                )
            }
            composable(Routes.PROFILE) { ProfileScreen() }
            composable(Routes.SESSION) {
                SessionScreen(
                    onBack = { nav.popBackStack() },
                    onAddExercise = { nav.navigate(Routes.picker(true)) },
                    onFinished = { id ->
                        nav.navigate(Routes.summary(id, true)) { popUpTo(Routes.SESSION) { inclusive = true } }
                    },
                    onDiscarded = { nav.popBackStack() },
                )
            }
            composable(
                Routes.PICKER,
                arguments = listOf(navArgument("add") { type = NavType.BoolType }),
            ) { entry ->
                val add = entry.arguments?.getBoolean("add") ?: false
                ExercisePickerScreen(addMode = add, onBack = { nav.popBackStack() }, onAdded = { nav.popBackStack() })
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
                SummaryScreen(sessionId = id, justFinished = fresh, onClose = { nav.popBackStack() })
            }
        }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        // Today is always the root once onboarding is done, so tabs never pile up on the back stack.
        popUpTo(Routes.TODAY) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
