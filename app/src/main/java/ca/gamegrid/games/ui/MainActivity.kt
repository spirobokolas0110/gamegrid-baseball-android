package ca.gamegrid.games.ui

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import ca.gamegrid.games.core.Language
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Language.load(this)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))        // every screen is navy at the top
        setContent { GameGridTheme { App() } }
    }
}

@Composable
private fun App(app: AppViewModel = viewModel()) {
    val state by app.store.state.collectAsStateWithLifecycle()
    val session = state.session
    if (session == null) {
        SignInScreen(app.store, state.notice)
        return
    }
    // the token as key: another account starts with empty screens
    val list: GameListViewModel = viewModel(key = "list ${session.token}", factory = factory { GameListViewModel(app.store) })
    var open by rememberSaveable(session.token) { mutableStateOf<String?>(null) }
    val id = open
    if (id == null) {
        GameListScreen(list, session, onOpen = { open = it }, onSignOut = { app.store.signOut() })
    } else {
        BackHandler { open = null }
        val game: GameViewModel = viewModel(key = "game $id ${session.token}", factory = factory { GameViewModel(id, app.store) })
        GameScreen(game, onBack = { open = null })
    }
}
