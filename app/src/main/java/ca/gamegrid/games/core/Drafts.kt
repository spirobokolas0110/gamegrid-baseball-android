package ca.gamegrid.games.core

import java.time.LocalDate
import java.util.UUID

class DraftException(override val message: String) : Exception(message)

/** The lineup while it is being edited: who is there, in which order they bat, and their position and number in this game. */
data class RosterDraft(
    val lines: List<Line>,
    val newFirst: String = "",
    val newLast: String = "",
    val newNumber: String = "",
    val newPosition: String? = null,
) {
    /**
     * @param playerId null for a player who is added here
     * @param order the place in the batting order; null on the bench or not in the lineup
     */
    data class Line(
        val key: String,
        val playerId: String?,
        val name: String,
        val position: String?,
        val number: String,
        val dressed: Boolean,
        val order: Int? = null,
        val firstName: String = "",
        val lastName: String = "",
    )

    val dressed get() = lines.count { it.dressed }
    private val last get() = lines.mapNotNull { it.order }.maxOrNull() ?: 0

    /** The places to choose from. */
    val places get() = 1..maxOf(dressed, last)

    /** The batting order, then the bench, then everybody else. */
    val ordered get() = lines.sortedWith(compareBy({ it.order ?: Int.MAX_VALUE }, { !it.dressed }))

    fun change(key: String, change: (Line) -> Line) = copy(lines = lines.map { if (it.key == key) change(it) else it })

    /** In, at the end of the batting order, or out. The others move up, so the order stays 1, 2, 3, … */
    fun dress(key: String, on: Boolean): RosterDraft {
        val gone = lines.first { it.key == key }.order
        return copy(lines = lines.map {
            when {
                it.key == key -> it.copy(dressed = on, order = if (on) last + 1 else null)
                !on && gone != null && it.order != null && it.order > gone -> it.copy(order = it.order - 1)
                else -> it
            }
        })
    }

    /** Another place in the order, or null for the bench: whoever had it takes this player's old one. */
    fun place(key: String, wanted: Int?): RosterDraft {
        val old = lines.first { it.key == key }.order
        return copy(lines = lines.map {
            when {
                it.key == key -> it.copy(order = wanted)
                wanted != null && it.order == wanted -> it.copy(order = old)
                else -> it
            }
        })
    }

    /** Everybody bats, in the order they are shown, or nobody. */
    fun dressAll(on: Boolean) = copy(lines = ordered.mapIndexed { i, line -> line.copy(dressed = on, order = if (on) i + 1 else null) })

    fun addNew(): RosterDraft {
        val first = newFirst.trim()
        val family = newLast.trim()
        val number = newNumber.toIntOrNull()
        if (first.isEmpty() || family.isEmpty() || number == null || number !in 0..99) {
            throw DraftException(tr("A new player needs a first name, a last name and a number."))
        }
        val name = "$first $family"
        if (lines.any { it.name.equals(name, ignoreCase = true) }) throw DraftException(tr("{name} is already in the list. Tick the name instead.", "name" to name))
        return RosterDraft(lines + Line("new $name", null, name, newPosition, number.toString(), true, last + 1, first, family))
    }

    /** Includes a player who was typed but not added yet: they surely meant to. */
    fun request(): RosterRequest {
        val draft = if ((newFirst + newLast + newNumber).isBlank()) this else addNew()
        return RosterRequest(draft.ordered.filter { it.dressed }.map { line ->
            val number = line.number.toIntOrNull()
            if (if (line.number.isEmpty()) line.playerId == null else number == null || number !in 0..99) {
                throw DraftException(tr("{name} needs a number from 0 to 99.", "name" to line.name))
            }
            if (line.playerId != null) RosterRequest.Entry(line.playerId, number, position = line.position, battingOrder = line.order)
            else RosterRequest.Entry(jerseyNumber = number, firstName = line.firstName, lastName = line.lastName, position = line.position, battingOrder = line.order)
        })
    }

    companion object {
        fun of(choices: List<RosterChoice>) =
            RosterDraft(choices.map { Line(it.playerId, it.playerId, it.name, it.position, it.jerseyNumber?.toString() ?: "", it.dressed, it.battingOrder) })
    }
}

/** The umpires of a game while they are being chosen. */
data class UmpireDraft(val lines: List<Line>, val newFirst: String = "", val newLast: String = "") {
    /** @param umpireId null for somebody who is added here */
    data class Line(
        val key: String,
        val umpireId: String?,
        val name: String,
        val assigned: Boolean,
        val firstName: String = "",
        val lastName: String = "",
        val conflict: String? = null,
        val role: UmpireRole = UmpireRole.Plate,
    )

    val assigned get() = lines.count { it.assigned }

    /** Who works this game first: the plate umpires, then the base umpires, then everybody else. */
    val ordered get() = lines.sortedBy { if (it.assigned) it.role.ordinal else UmpireRole.entries.size }

    fun assign(key: String, on: Boolean) = copy(lines = lines.map { if (it.key == key) it.copy(assigned = on) else it })
    fun setRole(key: String, role: UmpireRole) = copy(lines = lines.map { if (it.key == key) it.copy(role = role) else it })

    fun addNew(): UmpireDraft {
        val first = newFirst.trim()
        val last = newLast.trim()
        if (first.isEmpty() || last.isEmpty()) throw DraftException(tr("A new umpire needs a first name and a last name."))
        val name = "$first $last"
        if (lines.any { it.name.equals(name, ignoreCase = true) }) throw DraftException(tr("{name} is already in the list. Tick the name instead.", "name" to name))
        return UmpireDraft(listOf(Line("new $name", null, name, true, first, last)) + lines)
    }

    /** Includes a name that was typed but not added yet: they surely meant to. */
    fun request(): UmpiresRequest {
        val draft = if ((newFirst + newLast).isBlank()) this else addNew()
        return UmpiresRequest(draft.ordered.filter { it.assigned }.map {
            if (it.umpireId != null) UmpiresRequest.Entry(it.umpireId, role = it.role)
            else UmpiresRequest.Entry(firstName = it.firstName, lastName = it.lastName, role = it.role)
        })
    }

    companion object {
        fun of(choices: List<UmpireChoice>) = UmpireDraft(choices.map { Line(it.id, it.id, it.name, it.assigned, conflict = it.conflict, role = it.role ?: UmpireRole.Plate) })
    }
}

/**
 * A play while it is being entered. Outs, runs batted in and earned follow from the result until somebody changes them.
 * The client id stays the same however often saving is tried.
 *
 * @param home true when the home team is at bat
 * @param scored who came home, as tapped; the batter of a home run doesn't have to be
 * @param changedOuts null: what the result usually makes. The same goes for changedRbi and changedEarned
 */
data class EventDraft(
    val type: EventType,
    val home: Boolean,
    val inning: Int,
    val playerId: String? = null,
    val pitcherId: String? = null,
    val result: PlayResult? = null,
    val scored: List<String> = emptyList(),
    val changedOuts: Int? = null,
    val changedRbi: Int? = null,
    val changedEarned: Boolean? = null,
    val eventId: String? = null,
    val clientId: String = UUID.randomUUID().toString(),
) {
    val isAtBat get() = type == EventType.AtBat
    val at get() = HalfInning(inning, Half.of(home))

    /** The batter always scores on a home run. */
    private val batterScores get() = result == PlayResult.HomeRun && playerId != null
    val runs get() = if (batterScores && playerId !in scored) scored + playerId!! else scored
    val outs get() = changedOuts ?: result?.outs ?: 0
    val rbi get() = minOf(changedRbi ?: if (isAtBat && result?.drivesIn == true) runs.size else 0, runs.size)
    val earned get() = changedEarned ?: result?.earned ?: true
    val isReady get() = result != null && pitcherId != null && (playerId != null || (!isAtBat && !result.needsRunner))

    /** Another result: its usual outs, runs batted in and earned again. */
    fun choose(result: PlayResult) = copy(result = result, changedOuts = null, changedRbi = null, changedEarned = null)

    fun canTap(player: String) = player in runs || runs.size < MOST_RUNS

    fun tap(player: String) = when {
        batterScores && player == playerId -> this
        player in scored -> copy(scored = scored - player)
        canTap(player) -> copy(scored = scored + player)
        else -> this
    }

    /** A play that was forgotten, in an earlier half inning. The other team has other players. */
    fun moveTo(at: HalfInning) = if (at.half.isHome == home) copy(inning = at.inning)
    else copy(inning = at.inning, home = at.half.isHome, playerId = null, pitcherId = null, scored = emptyList())

    /** Only for a play that is ready. */
    fun request() = EventRequest(clientId, type, home, inning, playerId, pitcherId!!, result!!, outs, rbi.takeIf { isAtBat }, runs.map { EventRequest.Run(it, earned) })

    companion object {
        const val MOST_RUNS = 4

        /** A new play for the team at bat, with the batter whose turn it is and the pitcher filled in. */
        fun new(type: EventType, sheet: GameSheet) =
            EventDraft(type, sheet.game.now.half.isHome, sheet.game.now.inning, sheet.upNext?.id.takeIf { type == EventType.AtBat }, sheet.pitcher?.id)

        fun of(event: GameEvent) = EventDraft(
            event.type, event.home, event.inning, event.player?.id, event.pitcher.id, event.result,
            // not the batter of a home run, who may turn out to be somebody else
            event.runs.map { it.player.id }.filter { event.result != PlayResult.HomeRun || it != event.player?.id },
            event.outs, event.rbi, if (event.runs.isEmpty()) null else event.runs.all { it.earned }, event.id,
        )
    }
}

/** The end of the game, with the pitchers who get the decision. Those can be left out; a tied game has none. */
data class FinishDraft(
    val isTied: Boolean,
    val winners: List<GameSheet.Player>,
    val losers: List<GameSheet.Player>,
    val winId: String? = null,
    val lossId: String? = null,
    val saveId: String? = null,
) {
    /** The win and the save go to different pitchers. */
    val savers get() = winners.filter { it.id != winId }

    fun win(id: String?) = copy(winId = id, saveId = saveId.takeIf { it != id })

    fun request() = if (isTied) FinishRequest() else FinishRequest(winId, lossId, saveId)

    companion object {
        fun of(sheet: GameSheet): FinishDraft {
            // who pitched, in order; before any play the whole team
            fun pitched(home: Boolean): List<GameSheet.Player> {
                val roster = sheet.roster(home) ?: emptyList()
                val ids = sheet.events.filter { it.home != home }.map { it.pitcher.id }.distinct()
                return if (ids.isEmpty()) roster else ids.mapNotNull { id -> roster.firstOrNull { it.id == id } }
            }
            val homeWon = (sheet.game.home.score ?: 0) > (sheet.game.away.score ?: 0)
            val winners = pitched(homeWon)
            val losers = pitched(!homeWon)
            // a reopened game still knows its pitchers, but the other team can be ahead now
            fun choice(before: GameSheet.Player?, from: List<GameSheet.Player>) = from.firstOrNull { it.id == before?.id }?.id
            val win = choice(sheet.win, winners) ?: winners.singleOrNull()?.id
            return FinishDraft(sheet.game.isTied, winners, losers, win, choice(sheet.loss, losers) ?: losers.singleOrNull()?.id, choice(sheet.save, winners).takeIf { it != win })
        }
    }
}

/** A heading with games under it. */
data class GameDay(val title: String, val games: List<ManagedGame>)

/**
 * Live games first, then day by day; past games newest first.
 *
 * @param unassignedOnly only games that still need a scorekeeper, or with needsUmpires: umpires
 */
fun gameDays(games: List<ManagedGame>, past: Boolean, search: String, unassignedOnly: Boolean, today: LocalDate, needsUmpires: Boolean = false): List<GameDay> {
    val now = today.toString()
    val text = search.trim()
    val list = games.filter { (it.isLive || (it.date >= now && it.status != ManagedGame.Status.Final)) != past }
        .filter { past || !unassignedOnly || (if (needsUmpires) it.umpires.isEmpty() else it.scorekeeper == null) }
        .filter { g -> text.isEmpty() || listOfNotNull(g.home.name, g.away.name, g.league, g.division, g.venue).any { it.contains(text, ignoreCase = true) } }
        .let { if (past) it.reversed() else it }
    val (live, others) = list.partition { it.isLive }
    return listOfNotNull(GameDay(tr("Live now"), live).takeIf { live.isNotEmpty() }) +
        others.groupBy { it.date }.map { (date, onDay) -> GameDay(if (date == now) tr("Today") else GameText.day(date), onDay) }
}
