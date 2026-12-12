package app.huntersystem

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.huntersystem.ui.nav.HunterRoot
import app.huntersystem.widget.HunterWidget
import app.huntersystem.ui.theme.HunterTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val settings = (application as HunterApp).container.settings
        applyBars(settings.theme.value == ThemeMode.LIGHT)
        super.onCreate(savedInstanceState)
        setContent {
            val mode by settings.theme.collectAsState()
            val light = when (mode) {
                ThemeMode.DARK -> false
                ThemeMode.LIGHT -> true
                ThemeMode.SYSTEM -> !isSystemInDarkTheme()
            }
            // Status- and navigation-bar icons: dark icons on the light theme, light icons on the dark one.
            LaunchedEffect(light) { applyBars(light) }
            HunterTheme(light = light) {
                HunterRoot()
            }
        }
    }

    private fun applyBars(light: Boolean) {
        val clear = android.graphics.Color.TRANSPARENT
        val style = if (light) SystemBarStyle.light(clear, clear) else SystemBarStyle.dark(clear)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onStop() {
        super.onStop()
        // You just left the app, probably after logging something: refresh the home-screen widget.
        HunterWidget.requestUpdate(this)
    }
}
