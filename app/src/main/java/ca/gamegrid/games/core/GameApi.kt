package ca.gamegrid.games.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** @param status the HTTP status, or 0 without an answer. The message is meant for the user. */
class ApiException(val status: Int, override val message: String) : Exception(message)

/** Calls the Game Management API and nothing else of GameGrid. Every change answers with the new game sheet. */
class GameApi(private val server: String, private val token: String? = null) {

    // ---- signing in

    suspend fun signIn(username: String, password: String): Session = send("POST", "login", SignInRequest(username, password))

    // ---- games

    suspend fun games(from: String, to: String): List<ManagedGame> =
        send("GET", "games?from=${URLEncoder.encode(from, "UTF-8")}&to=${URLEncoder.encode(to, "UTF-8")}")

    suspend fun sheet(game: String): GameSheet = send("GET", "games/$game")

    // ---- before the game

    suspend fun scorekeepers(game: String): List<Scorekeeper> = send("GET", "games/$game/scorekeepers")
    suspend fun assignScorekeeper(game: String, user: String?): GameSheet = send("PUT", "games/$game/scorekeeper", ScorekeeperRequest(user))
    suspend fun rosterChoices(game: String, team: String): List<RosterChoice> = send("GET", "games/$game/rosters/$team")
    suspend fun saveRoster(game: String, team: String, roster: RosterRequest): GameSheet = send("PUT", "games/$game/rosters/$team", roster)

    suspend fun umpireChoices(game: String): List<UmpireChoice> = send("GET", "games/$game/umpires")
    suspend fun saveUmpires(game: String, umpires: UmpiresRequest): GameSheet = send("PUT", "games/$game/umpires", umpires)

    // ---- during the game

    suspend fun start(game: String): GameSheet = send("POST", "games/$game/start")

    /** The next half inning, or the one before while nothing has happened in this one. */
    suspend fun startHalf(game: String, at: HalfInning): GameSheet =
        send("POST", "games/$game/innings/${at.inning}/${if (at.half.isHome) "BOTTOM" else "TOP"}/start")

    suspend fun finish(game: String, pitchers: FinishRequest): GameSheet = send("POST", "games/$game/finish", pitchers)
    suspend fun reopen(game: String): GameSheet = send("POST", "games/$game/reopen")

    /** Adds the play, or changes the one with this id. */
    suspend fun save(game: String, eventId: String?, event: EventRequest): GameSheet =
        if (eventId == null) send("POST", "games/$game/events", event) else send("PUT", "games/$game/events/$eventId", event)

    suspend fun remove(game: String, eventId: String): GameSheet = send("DELETE", "games/$game/events/$eventId")

    // ---- sending

    @Serializable
    private data class Problem(val detail: String? = null, val title: String? = null, val fields: Map<String, String>? = null)

    private suspend inline fun <reified Answer> send(method: String, path: String): Answer = read(exchange(method, path, null))

    private suspend inline fun <reified Body, reified Answer> send(method: String, path: String, body: Body): Answer =
        read(exchange(method, path, json.encodeToString(body)))

    private inline fun <reified Answer> read(text: String): Answer = try {
        json.decodeFromString(text)
    } catch (_: SerializationException) {
        throw ApiException(200, tr("This server's answer can't be read. Is the address right, and is the app up to date?"))
    } catch (_: IllegalArgumentException) {
        throw ApiException(200, tr("This server's answer can't be read. Is the address right, and is the app up to date?"))
    }

    private suspend fun exchange(method: String, path: String, body: String?): String = withContext(Dispatchers.IO) {
        val (status, text) = try {
            val connection = URL("$server/api/game-management/v1/$path").openConnection() as HttpURLConnection
            try {
                connection.requestMethod = method
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.useCaches = false
                connection.instanceFollowRedirects = false          // the token must not follow to another address
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Accept-Language", Language.current.code)
                token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = connection.responseCode
                code to ((if (code in 200..299) connection.inputStream else connection.errorStream)?.use { it.readBytes().decodeToString() } ?: "")
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            throw ApiException(0, tr("No connection to GameGrid. Check the network and try again."))
        }
        if (status !in 200..299) {
            val problem = try {
                json.decodeFromString<Problem>(text)
            } catch (_: IllegalArgumentException) {
                Problem()
            }
            throw ApiException(status, problem.fields?.entries?.sortedBy { it.key }?.joinToString { "${it.key} ${it.value}" }
                ?: problem.detail ?: problem.title ?: tr("GameGrid answered with error {status}.", "status" to status))
        }
        text
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true        // a newer server may send more
            explicitNulls = false
        }

        /** Accepts "gamegrid.ca" as well as a whole address. Without encryption only for a server on the own network. */
        fun server(typed: String): String? {
            val text = typed.trim().trimEnd('/')
            if (text.isEmpty() || text.endsWith(":")) return null
            val address = if ("://" in text) text else (if (isLocal(host("http://$text") ?: "")) "http://" else "https://") + text
            val host = host(address) ?: return null
            return address.takeIf { it.startsWith("https://") || (it.startsWith("http://") && isLocal(host)) }
        }

        private fun host(address: String) = try {
            URI(address).host?.takeIf { it.isNotEmpty() }
        } catch (_: URISyntaxException) {
            null
        }

        fun isLocal(host: String): Boolean {
            if (host == "localhost" || host.endsWith(".local")) return true
            val parts = host.split(".").map { it.toIntOrNull() ?: return false }
            return parts.size == 4 && (parts[0] == 127 || parts[0] == 10 || (parts[0] == 192 && parts[1] == 168) || (parts[0] == 172 && parts[1] in 16..31))
        }
    }
}
