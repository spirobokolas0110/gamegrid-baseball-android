package ca.gamegrid.games.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps the sign-in and the server's address between launches. */
interface SessionStorage {
    var session: Session?
    var server: String?
}

/** Who is signed in, and at which server. */
class SessionStore(private val storage: SessionStorage, defaultServer: String) {
    /** @param notice why the user is back at the sign-in screen */
    data class State(val session: Session?, val notice: String? = null)

    private val current = MutableStateFlow(State(storage.session))
    val state: StateFlow<State> = current.asStateFlow()
    var server: String = storage.server ?: defaultServer
        private set

    suspend fun signIn(typedServer: String, username: String, password: String) {
        val address = GameApi.server(typedServer)
            ?: throw ApiException(0, tr("Enter the address of GameGrid, such as https://gamegrid.example. It has to start with https."))
        val session = GameApi(address).signIn(username.trim(), password)
        server = address
        storage.server = address
        storage.session = session
        current.value = State(session)
    }

    fun signOut(notice: String? = null) {
        storage.session = null
        current.value = State(null, notice)
    }

    /** Runs a call to the API. A token that no longer works leads back to the sign-in screen. */
    suspend fun <T> call(block: suspend (GameApi) -> T): T {
        val session = current.value.session ?: throw ApiException(401, tr("Sign in first."))
        try {
            return block(GameApi(server, session.token))
        } catch (e: ApiException) {
            if (e.status == 401) signOut(tr("You were signed out. Sign in again to go on."))
            throw e
        }
    }
}
