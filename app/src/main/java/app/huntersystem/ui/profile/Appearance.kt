package app.huntersystem.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import app.huntersystem.AppContainer
import app.huntersystem.ThemeMode
import app.huntersystem.ui.nav.hunterViewModel
import kotlinx.coroutines.flow.StateFlow

class AppearanceViewModel(private val c: AppContainer) : ViewModel() {
    val theme: StateFlow<ThemeMode> = c.settings.theme
    fun set(mode: ThemeMode) = c.settings.setTheme(mode)
}

/** Dark (the original look), Light, or follow the phone's dark-mode setting. */
@Composable
fun AppearanceRow() {
    val vm = hunterViewModel { AppearanceViewModel(it) }
    val mode by vm.theme.collectAsStateWithLifecycle()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { m ->
            FilterChip(selected = mode == m, onClick = { vm.set(m) }, label = { Text(m.label) })
        }
    }
}
