package ca.gamegrid.games

import ca.gamegrid.games.core.Catalog
import ca.gamegrid.games.core.DraftException
import ca.gamegrid.games.core.EventDraft
import ca.gamegrid.games.core.EventRequest
import ca.gamegrid.games.core.EventType
import ca.gamegrid.games.core.FinishDraft
import ca.gamegrid.games.core.FinishRequest
import ca.gamegrid.games.core.GameApi
import ca.gamegrid.games.core.GameEvent
import ca.gamegrid.games.core.GameSheet
import ca.gamegrid.games.core.GameText
import ca.gamegrid.games.core.Half
import ca.gamegrid.games.core.HalfInning
import ca.gamegrid.games.core.Language
import ca.gamegrid.games.core.ManagedGame
import ca.gamegrid.games.core.PlayResult
import ca.gamegrid.games.core.RosterChoice
import ca.gamegrid.games.core.RosterDraft
import ca.gamegrid.games.core.RosterRequest
import ca.gamegrid.games.core.UmpireChoice
import ca.gamegrid.games.core.UmpireDraft
import ca.gamegrid.games.core.UmpireRole
import ca.gamegrid.games.core.UmpiresRequest
import ca.gamegrid.games.core.gameDays
import ca.gamegrid.games.core.tr
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class CoreTest {
    @Test
    fun timesDaysAndStages() {
        assertEquals("7:00 PM", GameText.time("19:00:00"))
        assertEquals("12:15 AM", GameText.time("00:15:00"))
        assertEquals("TBD", GameText.time(null))
        assertEquals("Saturday, January 16", GameText.day("2027-01-16"))
        assertEquals("Top 3 · 2 outs", GameText.stage(live(3, Half.Top, 2)))
        assertEquals("Bottom 1 · 1 out", GameText.stage(live(1, Half.Bottom, 1)))
        assertEquals("Final/8", GameText.stage(live(8, Half.Bottom, 3).copy(status = ManagedGame.Status.Final, extraInnings = true)))
        assertEquals("Final/EX", GameText.stage(game(ManagedGame.Status.Final).copy(extraInnings = true)))
        assertEquals("Final", GameText.stage(live(7, Half.Top, 3).copy(status = ManagedGame.Status.Final)))
    }

    private val files = File("src/main/assets/i18n").listFiles()!!.associate { it.name.removeSuffix(".json") to it.readText() }

    @Test
    fun french() {
        Language.load(files, listOf("de", "fr"))
        try {
            assertEquals("fr", Language.current.code)
            assertEquals("19\u00a0h\u00a000", GameText.time("19:00:00"))
            assertEquals("samedi 16 janvier", GameText.day("2027-01-16"))
            assertEquals("Fin de la 3e · 1 retrait", GameText.stage(live(3, Half.Bottom, 1)))
            assertEquals("Début de la 1re · 0 retrait", GameText.stage(live(1, Half.Top, 0)))
            assertEquals("AC", GameText.position("SS"))
            assertEquals("Retrait au bâton", PlayResult.Strikeout.label)
            assertEquals("Le reste", tr("Le reste"))
            assertEquals("1 point", tr("{n} runs", "n" to 1))
            assertEquals("2 points", tr("{n} runs", "n" to 2))
            assertEquals("A et B", Language.current.list(listOf("A", "B")))
        } finally {
            Language.choose("en")
        }
        assertEquals("1 run", tr("{n} runs", "n" to 1))
        assertEquals("SS", GameText.position("SS"))
    }

    /** A new text in the code needs a line in every language; this finds the ones without, and lines that nothing uses any more. */
    @Test
    fun everyTextIsTranslated() {
        val texts = File("src/main/java").walk().filter { it.extension == "kt" }.flatMap { Regex("""\btr\("((?:[^"\\$]|\\.)+)"""").findAll(it.readText()) }
            .map { it.groupValues[1].replace("\\n", "\n") }.toSet() +
            PlayResult.entries.map { it.english } + UmpireRole.entries.flatMap { listOf(it.english, it.shortEnglish) } + GameText.positions.map { "$it|position" }
        val names = Regex("""\{\w+}""")
        for ((code, json) in files - "en") {
            val catalog = Catalog.parse(code, json)
            assertEquals("missing in $code.json", emptySet<String>(), texts - catalog.keys)
            assertEquals("not used in $code.json", emptySet<String>(), catalog.keys - texts)
            for (text in catalog.keys) assertEquals(text, names.findAll(text).map { it.value }.toSet(), names.findAll(catalog.text(text, emptyMap())).map { it.value }.toSet())
        }
    }

    @Test
    fun aPasswordNeverGoesOverTheInternetUnencrypted() {
        assertEquals("https://gamegrid.ca", GameApi.server("gamegrid.ca"))
        assertEquals("https://gamegrid.ca", GameApi.server(" https://gamegrid.ca/ "))
        assertEquals("http://localhost:9090", GameApi.server("localhost:9090"))
        assertEquals("http://192.168.1.20:9090", GameApi.server("192.168.1.20:9090"))
        assertEquals("http://10.0.2.2:9090", GameApi.server("http://10.0.2.2:9090"))
        for (typed in listOf("http://gamegrid.ca", "http://10.evil.com", "http://172.32.0.1", "ftp://gamegrid.ca", "", "https://", "https://a b")) assertNull(typed, GameApi.server(typed))
    }

    // ---- plays

    private fun player(id: String, position: String? = null, order: Int? = null) = GameSheet.Player(id, name = "Player $id", jerseyNumber = 7, position = position, battingOrder = order)
    private val home = listOf(player("h1", "P", 1), player("h2", "C", 2), player("h3"))
    private val away = listOf(player("a1", "P", 1), player("a2", "C", 2), player("a3", "P"))
    private val sheet = GameSheet(live(2, Half.Top, 1), home, away, emptyList(), upNext = away[1], pitcher = home[0])
    private fun play(id: String, home: Boolean, pitcher: GameSheet.Player, result: PlayResult = PlayResult.Single, player: GameSheet.Player? = null, runs: List<GameEvent.Run> = emptyList(), rbi: Int = 0) =
        GameEvent(id, EventType.AtBat, home, 1, player, pitcher, result, result.outs, rbi, runs)

    @Test
    fun aPlayStartsWithTheBatterAndThePitcher() {
        val atBat = EventDraft.new(EventType.AtBat, sheet)
        assertEquals(listOf(false, 2, "a2", "h1"), listOf(atBat.home, atBat.inning, atBat.playerId, atBat.pitcherId))
        assertFalse(atBat.isReady)
        assertTrue(atBat.choose(PlayResult.Single).isReady)
        assertFalse(atBat.copy(playerId = null).choose(PlayResult.Single).isReady)
        assertFalse(atBat.copy(pitcherId = null).choose(PlayResult.Single).isReady)
        // on the bases the runner is only needed when the play is about one
        val runner = EventDraft.new(EventType.Runner, sheet)
        assertNull(runner.playerId)
        assertTrue(runner.choose(PlayResult.WildPitch).isReady)
        assertFalse(runner.choose(PlayResult.StolenBase).isReady)
        assertTrue(runner.choose(PlayResult.StolenBase).copy(playerId = "a1").isReady)
    }

    @Test
    fun usualOutsRunsBattedInAndEarned() {
        fun made(result: PlayResult) = EventDraft.new(EventType.AtBat, sheet).tap("a1").choose(result).let { listOf(it.outs, it.rbi, it.earned) }
        assertEquals(listOf(0, 1, true), made(PlayResult.Single))
        assertEquals(listOf(1, 1, true), made(PlayResult.FieldersChoice))
        assertEquals(listOf(1, 1, true), made(PlayResult.SacrificeFly))
        assertEquals(listOf(1, 0, true), made(PlayResult.Strikeout))
        assertEquals(listOf(2, 0, true), made(PlayResult.DoublePlay))
        assertEquals(listOf(0, 0, false), made(PlayResult.ReachedOnError))
        val passed = EventDraft.new(EventType.Runner, sheet).tap("a1").choose(PlayResult.PassedBall)
        assertFalse(passed.earned)
        assertNull("nothing is batted in on the bases", passed.request().rbi)

        val changed = EventDraft.new(EventType.AtBat, sheet).choose(PlayResult.Single).tap("a1").copy(changedOuts = 1, changedRbi = 0, changedEarned = false)
        val request = changed.request()
        assertEquals(EventRequest(changed.clientId, EventType.AtBat, false, 2, "a2", "h1", PlayResult.Single, 1, 0, listOf(EventRequest.Run("a1", false))), request)
        assertEquals("another result: its usual values again", listOf(0, 1, true), changed.choose(PlayResult.Double).let { listOf(it.outs, it.rbi, it.earned) })
        assertEquals("never more batted in than scored", 0, changed.copy(changedRbi = 1).tap("a1").rbi)
        assertEquals("the same however often it is sent", request.clientId, changed.request().clientId)
    }

    @Test
    fun theBatterOfAHomeRunScores() {
        val homer = EventDraft.new(EventType.AtBat, sheet).tap("a1").choose(PlayResult.HomeRun)
        assertEquals(listOf("a1", "a2"), homer.runs)
        assertEquals(2, homer.rbi)
        assertEquals("can't be taken back", homer.runs, homer.tap("a2").runs)
        assertEquals(listOf("a1"), homer.choose(PlayResult.Triple).runs)
        val stored = play("e", false, home[0], PlayResult.HomeRun, away[1], listOf(GameEvent.Run(away[1], true)), 1)
        assertEquals("another batter takes the run along", listOf("a1"), EventDraft.of(stored).copy(playerId = "a1").runs)
    }

    @Test
    fun atMostFourScore() {
        val four = listOf("1", "2", "3", "4").fold(EventDraft.new(EventType.AtBat, sheet).choose(PlayResult.Double)) { draft, id -> draft.tap(id) }
        assertFalse(four.canTap("5"))
        assertEquals(four, four.tap("5"))
        assertEquals(3, four.tap("4").runs.size)
    }

    @Test
    fun aForgottenPlay() {
        val draft = EventDraft.new(EventType.AtBat, sheet).choose(PlayResult.Single).tap("a1")
        assertEquals(listOf("Top 2", "Bottom 1", "Top 1"), GameText.halves(sheet.game).map { GameText.half(it) })
        val earlier = draft.moveTo(HalfInning(1, Half.Top))
        assertEquals(draft.copy(inning = 1), earlier)
        val others = draft.moveTo(HalfInning(1, Half.Bottom))
        assertTrue(others.home && others.playerId == null && others.pitcherId == null && others.runs.isEmpty())
        assertEquals(PlayResult.Single, others.result)
    }

    @Test
    fun changesAStoredPlay() {
        val event = play("e", true, away[0], PlayResult.Double, home[1], listOf(GameEvent.Run(home[0], false)), 1)
        val draft = EventDraft.of(event)
        assertEquals("e", draft.eventId)
        assertEquals(EventRequest(draft.clientId, EventType.AtBat, true, 1, "h2", "a1", PlayResult.Double, 0, 1, listOf(EventRequest.Run("h1", false))), draft.request())
        assertEquals("1 run", GameText.outcome(event))
        assertEquals("Scored: #7 Player h1 · 1 RBI · unearned · off #7 Player a1", GameText.details(event))
        assertEquals("Safe", GameText.outcome(play("e", true, away[0])))
        assertEquals("2 outs", GameText.outcome(play("e", true, away[0], PlayResult.DoublePlay)))
    }

    @Test
    fun halfInnings() {
        assertEquals(HalfInning(1, Half.Bottom), HalfInning(1, Half.Top).next)
        assertEquals(HalfInning(2, Half.Top), HalfInning(1, Half.Bottom).next)
        assertEquals(HalfInning(1, Half.Bottom), HalfInning(2, Half.Top).before)
        assertNull(HalfInning(1, Half.Top).before)
        assertEquals("Start bottom 2", GameText.start(HalfInning(2, Half.Bottom)))
        assertEquals("Back to top 2", GameText.backTo(HalfInning(2, Half.Top)))
    }

    @Test
    fun pitchersOfTheDecision() {
        fun score(home: Int, away: Int) = sheet.game.copy(home = sheet.game.home.copy(score = home), away = sheet.game.away.copy(score = away))
        // the visitors won with two pitchers; the home team had one
        val plays = listOf(play("1", true, away[0]), play("2", true, away[2]), play("3", true, away[0]), play("4", false, home[0]))
        val draft = FinishDraft.of(sheet.copy(game = score(1, 2), events = plays))
        assertEquals(listOf("a1", "a3"), draft.winners.map { it.id })
        assertEquals(FinishRequest(null, "h1", null), draft.request())
        val saved = draft.win("a1").copy(saveId = "a3")
        assertEquals(listOf("a3"), saved.savers.map { it.id })
        assertEquals("not the win and the save", FinishRequest("a3", "h1", null), saved.win("a3").request())
        // reopened, and now the home team is ahead
        val turned = FinishDraft.of(sheet.copy(game = score(3, 2), events = plays, win = away[0], loss = home[0]))
        assertEquals(FinishRequest("h1", null, null), turned.request())
        assertEquals(FinishRequest(), FinishDraft.of(sheet.copy(game = score(2, 2), events = plays, win = away[0])).request())
        assertEquals("before any play: everybody", 3, FinishDraft.of(sheet.copy(game = score(1, 0))).winners.size)
    }

    @Test
    fun readsTheApi() {
        val json = Json { ignoreUnknownKeys = true }
        val read = json.decodeFromString<GameSheet>("""
            {"game":{"id":"g","date":"2027-06-12","time":"19:00:00","venue":null,"league":"L","division":"D","status":"IN_PROGRESS","inning":3,"half":"BOTTOM","outs":2,"innings":7,
              "extraInnings":false,"home":{"teamId":"t1","name":"Herons","abbreviation":"HER","score":1,"players":9},"away":{"teamId":"t2","name":"Tides","score":0,"players":9},
              "umpires":[{"id":"u","name":"Ann Early","role":"BASE"}],
              "may":{"assignScorekeeper":false,"editHomeRoster":true,"editAwayRoster":true,"score":true,"reopen":false,"assignUmpires":false}},
             "homeRoster":[{"id":"h","playerId":"p","name":"Star Hitter","jerseyNumber":11,"position":"1B","battingOrder":1}],"awayRoster":[],
             "events":[{"id":"e","type":"AT_BAT","home":true,"inning":3,"player":{"id":"h","name":"Star Hitter"},"pitcher":{"id":"a","name":"Ace"},"result":"HOME_RUN","outs":0,"rbi":1,
               "runs":[{"player":{"id":"h","name":"Star Hitter"},"earned":true}],"later":"ignored"}],
             "line":{"innings":[{"inning":1,"away":0,"home":0},{"inning":2,"away":0,"home":null}],"away":{"runs":0,"hits":2,"errors":1},"home":{"runs":1,"hits":1,"errors":0}},
             "upNext":{"id":"h","name":"Star Hitter","battingOrder":1},"pitcher":null}""")
        assertEquals(HalfInning(3, Half.Bottom), read.game.now)
        assertEquals("Base umpire: Ann Early", GameText.umpires(read.game))
        assertEquals(PlayResult.HomeRun, read.events.single().result)
        assertTrue(read.events.single().runs.single().earned)
        assertNull(read.line!!.innings[1].home)
        assertEquals(1, read.line.totals(isHome = false).errors)
        assertEquals("h", read.upNext?.id)
        assertNull(read.pitcher)
    }

    // ---- lineups

    private val roster = RosterDraft.of(listOf(RosterChoice("1", "Star Hitter", 11, "SS", true, 1), RosterChoice("2", "Star Helper", null, "C", false), RosterChoice("3", "Star Catcher", 9, "C", true, 2)))
    private fun order(draft: RosterDraft) = draft.request().players.map { it.playerId to it.battingOrder }

    @Test
    fun sendsOnlyTheLineup() {
        val changed = roster.change("1") { it.copy(number = "88", position = "P") }
        assertEquals(listOf(RosterRequest.Entry("1", 88, position = "P", battingOrder = 1), RosterRequest.Entry("3", 9, position = "C", battingOrder = 2)), changed.request().players)
        assertEquals(listOf("1" to 1, "3" to 2, "2" to 3), order(roster.dressAll(true)))
        assertTrue(roster.dressAll(false).request().players.isEmpty())
    }

    @Test
    fun battingOrder() {
        val all = roster.dress("2", true)
        assertEquals("ticked last, bats last", listOf("1" to 1, "3" to 2, "2" to 3), order(all))
        assertEquals("the others move up", listOf("3" to 1, "2" to 2), order(all.dress("1", false)))
        assertEquals("they change places", listOf("2" to 1, "3" to 2, "1" to 3), order(all.place("2", 1)))
        val bench = all.place("3", null)
        assertEquals(listOf("1" to 1, "2" to 3, "3" to null), order(bench))
        assertEquals(1..3, bench.places)
        assertEquals("in from the bench, for somebody else", listOf("3" to 1, "2" to 3, "1" to null), order(bench.place("3", 1)))
        assertEquals("somebody of the bench goes: nobody moves", listOf("1" to 1, "2" to 3), order(bench.dress("3", false)))
    }

    @Test
    fun addsANewPlayer() {
        assertThrows(DraftException::class.java) { roster.copy(newFirst = "Nina").request() }
        val typed = roster.copy(newFirst = "Nina", newLast = "Newcomer", newNumber = "55", newPosition = "LF")
        assertEquals(RosterRequest.Entry(jerseyNumber = 55, firstName = "Nina", lastName = "Newcomer", position = "LF", battingOrder = 3), typed.request().players.last())
        val added = typed.addNew()
        assertEquals(3, added.dressed)
        assertEquals("", added.newFirst)
        assertThrows(DraftException::class.java) { added.copy(newFirst = "star", newLast = "hitter", newNumber = "9").addNew() }
        assertThrows(DraftException::class.java) { added.change("new Nina Newcomer") { it.copy(number = "") }.request() }
    }

    private val umpires = UmpireDraft.of(listOf(UmpireChoice("1", "Ann Early", false), UmpireChoice("2", "Bob Whistle", true)))

    @Test
    fun plateThenBaseThenTheOthers() {
        fun order(draft: UmpireDraft) = draft.ordered.map { it.key }
        assertEquals(listOf("2", "1"), order(umpires))
        assertEquals(listOf("1", "2"), order(umpires.assign("1", true)))
        val both = umpires.assign("1", true).setRole("1", UmpireRole.Base)
        assertEquals(listOf("2", "1"), order(both))
        assertEquals(listOf(UmpiresRequest.Entry("2"), UmpiresRequest.Entry("1", role = UmpireRole.Base)), both.request().umpires)
        assertEquals(1, both.assign("2", false).request().umpires.size)
    }

    @Test
    fun addsANewUmpire() {
        assertThrows(DraftException::class.java) { umpires.copy(newFirst = "Cara").request() }
        assertEquals(UmpiresRequest.Entry(firstName = "Cara", lastName = "Stripes"), umpires.copy(newFirst = "Cara", newLast = "Stripes").request().umpires.first())
        assertThrows(DraftException::class.java) { umpires.copy(newFirst = "ann", newLast = "early").addNew() }
    }

    @Test
    fun liveGamesComeFirstAndPastGamesNewestFirst() {
        val today = LocalDate.of(2027, 1, 16)
        val games = listOf(game(date = "2027-01-10", id = "old"), game(ManagedGame.Status.Final, date = "2027-01-15", id = "done"),
            game(ManagedGame.Status.InProgress, "2027-01-16", "live"), game(id = "today"), game(date = "2027-01-18", id = "later"))
        val upcoming = gameDays(games, past = false, search = "", unassignedOnly = false, today)
        assertEquals(listOf("Live now", "Today", "Monday, January 18"), upcoming.map { it.title })
        assertEquals(listOf("done", "old"), gameDays(games, past = true, search = "", unassignedOnly = true, today).flatMap { it.games }.map { it.id })
        assertTrue(gameDays(games, past = false, search = "nothing", unassignedOnly = false, today).isEmpty())
    }

    private fun game(status: ManagedGame.Status = ManagedGame.Status.NotStarted, date: String = "2027-01-16", id: String = "g"): ManagedGame {
        val side = ManagedGame.Side("t", "Team", players = 0)
        return ManagedGame(id, date, league = "L", division = "D", status = status, innings = 7, extraInnings = false, home = side, away = side,
            may = ManagedGame.Rights(false, false, false, false, false))
    }

    private fun live(inning: Int, half: Half, outs: Int) = game(ManagedGame.Status.InProgress).copy(inning = inning, half = half, outs = outs)
}
