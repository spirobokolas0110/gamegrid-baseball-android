package ca.gamegrid.games

import ca.gamegrid.games.core.ApiException
import ca.gamegrid.games.core.EventDraft
import ca.gamegrid.games.core.EventType
import ca.gamegrid.games.core.FinishDraft
import ca.gamegrid.games.core.FinishRequest
import ca.gamegrid.games.core.GameApi
import ca.gamegrid.games.core.GameSheet
import ca.gamegrid.games.core.Half
import ca.gamegrid.games.core.HalfInning
import ca.gamegrid.games.core.ManagedGame
import ca.gamegrid.games.core.PlayResult
import ca.gamegrid.games.core.UmpireDraft
import ca.gamegrid.games.core.UmpireRole
import ca.gamegrid.games.core.UmpiresRequest
import ca.gamegrid.games.core.Role
import ca.gamegrid.games.core.RosterDraft
import ca.gamegrid.games.core.Session
import ca.gamegrid.games.core.SessionStorage
import ca.gamegrid.games.core.SessionStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

/**
 * Plays a whole game against a running GameGrid, so only with a test database. See "Tests" in the README.
 * GAMEGRID_LIVE_URL, and GAMEGRID_LIVE_TEAM, _ADMIN, _SCOREKEEPER and _CHIEF as user:password. The team needs a home game that hasn't started.
 */
class LiveTest {
    private val url: String? = System.getenv("GAMEGRID_LIVE_URL")

    private class Memory(override var session: Session? = null, override var server: String? = null) : SessionStorage

    @Before
    fun onlyWithAServer() = assumeTrue(url != null)

    private suspend fun signIn(who: String): SessionStore {
        val (user, password) = System.getenv("GAMEGRID_LIVE_$who")!!.split(":")
        return SessionStore(Memory(), "").apply { signIn(url!!, user, password) }
    }

    @Test
    fun wrongPasswordAndEndedSession() = runBlocking {
        val store = SessionStore(Memory(), "")
        assertEquals(401, runCatching { store.signIn(url!!, "nobody", "wrong-one") }.exceptionOrNull().let { it as ApiException }.status)
        val old = SessionStore(Memory(Session("not.a.token", "Old", Role.Scorekeeper), url), "")
        assertEquals(401, runCatching { old.call { it.games("2027-01-01", "2027-01-02") } }.exceptionOrNull().let { it as ApiException }.status)
        assertNull(old.state.value.session)
        assertNotNull(old.state.value.notice)
    }

    @Test
    fun aWholeGame() = runBlocking {
        // the team: only its own games and roster
        val team = signIn("TEAM")
        assertEquals(Role.TeamAdmin, team.state.value.session?.role)
        val today = LocalDate.now()
        val mine = team.call { it.games(today.toString(), today.plusDays(90).toString()) }.first { it.status == ManagedGame.Status.NotStarted && it.may.editHomeRoster }
        assertFalse(mine.may.editAwayRoster || mine.may.score)

        // the scorekeeper admin assigns the scorekeeper
        val admin = signIn("ADMIN")
        val keeper = signIn("SCOREKEEPER")
        val person = admin.call { it.scorekeepers(mine.id) }.first { it.name == keeper.state.value.session?.name }
        assertNull(admin.call { it.assignScorekeeper(mine.id, null) }.game.scorekeeperId)
        val refused = runCatching { admin.call { it.start(mine.id) } }.exceptionOrNull() as ApiException
        assertTrue("only the assigned scorekeeper starts a game", refused.status == 403 && refused.message.contains("assigned"))
        // ... who can be the admin
        val me = admin.call { it.scorekeepers(mine.id) }.single { it.me }
        assertEquals(admin.state.value.session?.name, me.name)
        admin.call { it.assignScorekeeper(mine.id, me.id) }.game.may.let { assertTrue(it.score && it.editAwayRoster && it.assignScorekeeper) }
        val assigned = admin.call { it.assignScorekeeper(mine.id, person.id) }.game
        assertEquals(person.name, assigned.scorekeeper)
        assertFalse(assigned.may.score)

        // the umpire in chief assigns umpires, and gets no players
        val chief = signIn("CHIEF")
        val name = "Whistle ${UUID.randomUUID().toString().take(6)}"
        val request = UmpireDraft.of(chief.call { it.umpireChoices(mine.id) }).copy(newFirst = "Android", newLast = name).addNew()
            .let { it.setRole(it.lines[0].key, UmpireRole.Base) }.request()
        val umpired = chief.call { it.saveUmpires(mine.id, request) }
        assertTrue(umpired.game.umpires.any { it.name == "Android $name" && it.role == UmpireRole.Base })
        assertTrue(umpired.game.may.assignUmpires && !umpired.game.may.assignScorekeeper && !umpired.game.may.score)
        assertTrue(umpired.homeRoster == null && umpired.awayRoster == null)
        assertEquals(403, (runCatching { chief.call { it.start(mine.id) } }.exceptionOrNull() as ApiException).status)

        // the same umpire in the next game, which starts within two hours: a warning, not a refusal
        fun minutes(time: String) = time.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
        chief.call { it.games(mine.date, mine.date) }.firstOrNull { g ->
            g.id != mine.id && g.status == ManagedGame.Status.NotStarted && g.time != null && mine.time != null && kotlin.math.abs(minutes(g.time!!) - minutes(mine.time!!)) < 120
        }?.let { next ->
            val person = umpired.game.umpires.first()
            assertTrue(chief.call { it.umpireChoices(next.id) }.first { it.id == person.id }.conflict!!.startsWith("Double booked: "))
            assertTrue(chief.call { it.saveUmpires(next.id, UmpiresRequest(listOf(UmpiresRequest.Entry(person.id)))) }.game.isDoubleBooked)
            chief.call { it.saveUmpires(next.id, UmpiresRequest(emptyList())) }
        }

        // the team puts everybody in the lineup, somebody on the bench, and adds a player
        val choices = team.call { it.rosterChoices(mine.id, mine.home.teamId) }
        val newcomer = "Newcomer ${UUID.randomUUID().toString().take(6)}"           // the test can run again on the same data
        val number = (0..99).first { n -> choices.none { it.jerseyNumber == n } }
        val lineup = RosterDraft.of(choices).dressAll(true).let { all -> all.change(all.ordered[0].key) { it.copy(position = "P") }.place(all.ordered[2].key, 1) }
        val home = lineup.place(lineup.ordered.last().key, null).copy(newFirst = "Android", newLast = newcomer, newNumber = "$number", newPosition = "UT").request()
        var sheet: GameSheet = team.call { it.saveRoster(mine.id, mine.home.teamId, home) }
        assertTrue(sheet.homeRoster!!.any { it.name == "Android $newcomer" && it.jerseyNumber == number && it.position == "UT" })
        assertEquals("in batting order, the bench last", home.players.map { it.battingOrder }, sheet.homeRoster!!.map { it.battingOrder })
        assertEquals(home.players.mapNotNull { it.playerId }.first(), sheet.homeRoster[0].playerId)
        assertNull("the other team's roster is secret before the game", sheet.awayRoster)

        // the scorekeeper enters the other roster and scores
        suspend fun score(block: suspend (GameApi) -> GameSheet) { sheet = keeper.call(block) }
        assertTrue(runCatching { keeper.call { it.start(mine.id) } }.exceptionOrNull()!!.message!!.contains("lineup"))
        val away = RosterDraft.of(keeper.call { it.rosterChoices(mine.id, mine.away.teamId) }).dressAll(true).request()
        score { it.saveRoster(mine.id, mine.away.teamId, away) }
        score { it.start(mine.id) }

        assertEquals(HalfInning(1, Half.Top), sheet.game.now)
        assertEquals(sheet.awayRoster!![0], sheet.upNext)

        // the visitors bat: a single, sent twice after a lost connection, and a home run
        fun new(type: EventType) = EventDraft.new(type, sheet).let { it.copy(pitcherId = it.pitcherId ?: sheet.roster(!it.home)!![0].id) }
        val single = new(EventType.AtBat).choose(PlayResult.Single).request()
        repeat(2) { score { it.save(mine.id, null, single) } }
        assertEquals(1, sheet.events.size)
        assertEquals(sheet.awayRoster!![1], sheet.upNext)
        assertEquals(single.pitcherId, sheet.pitcher?.id)
        val homer = new(EventType.AtBat).tap(single.playerId!!).choose(PlayResult.HomeRun).request()
        score { it.save(mine.id, null, homer) }
        assertEquals(2, sheet.game.away.score)
        assertEquals(2, sheet.events.last().rbi)
        assertEquals(listOf(2, 2, 0), sheet.line!!.away.let { listOf(it.runs, it.hits, it.errors) })

        // on the bases, without a runner; changed and taken back
        score { it.save(mine.id, null, new(EventType.Runner).choose(PlayResult.WildPitch).request()) }
        val stored = sheet.events.last()
        assertNull(stored.player)
        score { it.save(mine.id, stored.id, EventDraft.of(stored).choose(PlayResult.PickedOff).copy(playerId = single.playerId).request()) }
        assertEquals(1, sheet.game.outs)
        score { it.remove(mine.id, stored.id) }
        assertEquals(0, sheet.game.outs)

        score { it.save(mine.id, null, new(EventType.AtBat).choose(PlayResult.DoublePlay).request()) }
        assertEquals(2, sheet.game.outs)
        val tooMany = runCatching { keeper.call { it.save(mine.id, null, new(EventType.AtBat).choose(PlayResult.DoublePlay).request()) } }.exceptionOrNull() as ApiException
        assertTrue(tooMany.message.contains("three outs"))
        score { it.save(mine.id, null, new(EventType.AtBat).choose(PlayResult.Strikeout).request()) }
        assertEquals(3, sheet.game.outs)

        // the bottom, back while nothing has happened in it, and on again
        score { it.startHalf(mine.id, sheet.game.now.next) }
        assertEquals(HalfInning(1, Half.Bottom), sheet.game.now)
        score { it.startHalf(mine.id, sheet.game.now.before!!) }
        assertEquals(3, sheet.game.outs)
        score { it.startHalf(mine.id, sheet.game.now.next) }
        assertTrue(new(EventType.AtBat).home && sheet.upNext == sheet.homeRoster!![0])
        score { it.save(mine.id, null, new(EventType.AtBat).choose(PlayResult.ReachedOnError).request()) }
        assertEquals(1, sheet.line!!.away.errors)
        // a play that was forgotten in the top
        val forgotten = new(EventType.AtBat).moveTo(HalfInning(1, Half.Top)).copy(playerId = single.playerId, pitcherId = single.pitcherId).choose(PlayResult.Walk)
        score { it.save(mine.id, null, forgotten.request()) }
        assertEquals(1, sheet.events.last { !it.home }.inning)

        // the visitors won, each team with one pitcher
        val end = FinishDraft.of(sheet).request()
        assertEquals(FinishRequest(sheet.events.first { it.home }.pitcher.id, single.pitcherId), end)
        score { it.finish(mine.id, end) }
        assertTrue(sheet.game.status == ManagedGame.Status.Final && sheet.game.may.reopen)
        assertEquals(end.winId, sheet.win?.id)
        assertEquals(end.lossId, sheet.loss?.id)
        score { it.reopen(mine.id) }
        assertEquals("a reopened game knows its pitchers", end, FinishDraft.of(sheet).request())
        score { it.finish(mine.id, FinishRequest()) }
        assertNull(sheet.win)
        val after = team.call { it.sheet(mine.id) }
        assertTrue(after.awayRoster!!.isNotEmpty() && !after.game.may.editHomeRoster)
    }
}
