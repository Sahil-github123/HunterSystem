package app.huntersystem.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.huntersystem.AppContainer
import app.huntersystem.HunterApp

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as HunterApp).container

/** Creates a ViewModel that receives the app's repositories. */
@Composable
inline fun <reified VM : ViewModel> hunterViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = appContainer()
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}
