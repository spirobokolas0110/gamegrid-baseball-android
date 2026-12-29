package ca.gamegrid.games.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ca.gamegrid.games.BuildConfig
import ca.gamegrid.games.core.ApiException
import ca.gamegrid.games.core.DraftException
import ca.gamegrid.games.core.EventDraft
import ca.gamegrid.games.core.FinishDraft
import ca.gamegrid.games.core.GameApi
import ca.gamegrid.games.core.GameSheet
import ca.gamegrid.games.core.KeystoreStorage
import ca.gamegrid.games.core.ManagedGame
import ca.gamegrid.games.core.UmpireDraft
import ca.gamegrid.games.core.Role
import ca.gamegrid.games.core.RosterDraft
import ca.gamegrid.games.core.Scorekeeper
import ca.gamegrid.games.core.SessionStore
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

inline fun <reified T : ViewModel> factory(crossinline create: () -> T): ViewModelProvider.Factory = viewModelFactory { initializer { create() } }

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val store = SessionStore(KeystoreStorage(application), BuildConfig.SERVER)
}

class GameListViewModel(private val store: SessionStore) : ViewModel() {
    var past by mutableStateOf(false)
        private set
    var search by mutableStateOf("")
    var unassignedOnly by mutableStateOf(false)
    var games by mutableStateOf<List<ManagedGame>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var loaded by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null

    fun show(past: Boolean) {
        if (past == this.past) return
        this.past = past
        games = emptyList()
        loaded = false
        load()
    }

    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            loading = true
            try {
                val today = LocalDate.now()
                games = store.call { it.games(today.minusDays(if (past) 90 else 1).toString(), today.plusDays(if (past) 0 else 90).toString()) }
                error = null
            } catch (e: ApiException) {
                error = e.message
            }
            loaded = true
            loading = false
        }
    }
}

/** One game: its sheet, everything that changes it, and what is open on top of it. Kept when the phone is turned. */
class GameViewModel(val id: String, private val store: SessionStore) : ViewModel() {
    var sheet by mutableStateOf<GameSheet?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** The umpire in chief gets the game without its players. */
    val isChief = store.state.value.session?.role == Role.UmpireInChief

    // the open list of umpires
    var choosesUmpires by mutableStateOf(false)
        private set
    var umpires by mutableStateOf<UmpireDraft?>(null)

    // the open lineup
    var rosterTeam by mutableStateOf<ManagedGame.Side?>(null)
        private set
    var roster by mutableStateOf<RosterDraft?>(null)

    /** The teams whose players are unfolded on the game screen: true for home. */
    var unfolded by mutableStateOf(emptySet<Boolean>())
        private set

    fun fold(home: Boolean) {
        unfolded = if (home in unfolded) unfolded - home else unfolded + home
    }

    /** The open play. */
    var event by mutableStateOf<EventDraft?>(null)

    /** The open end of the game. */
    var finish by mutableStateOf<FinishDraft?>(null)

    /** The message inside whatever is open. */
    var dialogError by mutableStateOf<String?>(null)
        private set

    var scorekeepers by mutableStateOf<List<Scorekeeper>?>(null)
        private set
    private var changes by mutableIntStateOf(0)

    /** @param quietly for refreshing in the background, where a lost connection isn't worth a message */
    suspend fun load(quietly: Boolean) {
        val before = changes
        try {
            val fresh = store.call { it.sheet(id) }
            if (before == changes) sheet = fresh            // not when something was saved in the meantime
            if (!quietly) error = null
        } catch (e: ApiException) {
            if (!quietly) error = e.message
        }
    }

    /** For the refresh every few seconds: not while something is being entered or saved. */
    val isQuiet get() = !busy && event == null && finish == null && rosterTeam == null && !choosesUmpires

    private suspend fun change(block: suspend (GameApi) -> GameSheet) {
        changes++
        busy = true
        try {
            sheet = store.call(block)
            error = null
        } finally {
            busy = false
            changes++
        }
    }

    fun run(block: suspend (GameApi) -> GameSheet) {
        if (busy) return
        viewModelScope.launch {
            try {
                change(block)
            } catch (e: ApiException) {
                error = e.message
            }
        }
    }

    fun loadScorekeepers() {
        viewModelScope.launch {
            try {
                scorekeepers = store.call { it.scorekeepers(id) }
            } catch (e: ApiException) {
                error = e.message
            }
        }
    }

    // ---- the umpires

    fun openUmpires() {
        choosesUmpires = true
        umpires = null
        dialogError = null
        viewModelScope.launch {
            try {
                umpires = UmpireDraft.of(store.call { it.umpireChoices(id) })
            } catch (e: ApiException) {
                dialogError = e.message
            }
        }
    }

    fun addUmpire() = try {
        umpires = umpires?.addNew()
        dialogError = null
    } catch (e: DraftException) {
        dialogError = e.message
    }

    fun saveUmpires() = save { val request = umpires!!.request(); { api -> api.saveUmpires(id, request) } }

    // ---- the lineup

    fun openRoster(team: ManagedGame.Side) {
        rosterTeam = team
        roster = null
        dialogError = null
        viewModelScope.launch {
            try {
                roster = RosterDraft.of(store.call { it.rosterChoices(id, team.teamId) })
            } catch (e: ApiException) {
                dialogError = e.message
            }
        }
    }

    fun addPlayer() = try {
        roster = roster?.addNew()
        dialogError = null
    } catch (e: DraftException) {
        dialogError = e.message
    }

    fun saveRoster() {
        val team = rosterTeam ?: return
        save { val request = roster!!.request(); { api -> api.saveRoster(id, team.teamId, request) } }
    }

    // ---- a play

    fun openEvent(draft: EventDraft) {
        dialogError = null
        event = draft
    }

    fun saveEvent() {
        val draft = event ?: return
        save { { api -> api.save(id, draft.eventId, draft.request()) } }
    }

    // ---- the end of the game

    fun openFinish() {
        dialogError = null
        finish = sheet?.let { FinishDraft.of(it) }
    }

    fun saveFinish() {
        val draft = finish ?: return
        save { { api -> api.finish(id, draft.request()) } }
    }

    /** Closes the dialog when it worked; otherwise everything stays filled in, to try again. */
    private fun save(prepare: () -> suspend (GameApi) -> GameSheet) {
        if (busy) return
        dialogError = null
        viewModelScope.launch {
            try {
                change(prepare())
                close()
            } catch (e: ApiException) {
                dialogError = e.message
            } catch (e: DraftException) {
                dialogError = e.message
            }
        }
    }

    fun close() {
        event = null
        finish = null
        rosterTeam = null
        roster = null
        choosesUmpires = false
        umpires = null
        dialogError = null
    }
}
