package ca.gamegrid.games.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

/** Words and small rules, the same as on the GameGrid website. */
object GameText {
    /** The places in the field, and the designated hitter, infielder, outfielder and utility player. */
    val positions = listOf("P", "C", "1B", "2B", "3B", "SS", "LF", "CF", "RF", "DH", "IF", "OF", "UT")

    /** The results to choose from, under their headings. */
    fun results(type: EventType): List<Pair<String, List<PlayResult>>> = when (type) {
        EventType.AtBat -> listOf(
            tr("On base") to listOf(PlayResult.Single, PlayResult.Double, PlayResult.Triple, PlayResult.HomeRun, PlayResult.Walk, PlayResult.HitByPitch,
                PlayResult.ReachedOnError, PlayResult.FieldersChoice),
            tr("Out") to listOf(PlayResult.Strikeout, PlayResult.GroundOut, PlayResult.FlyOut, PlayResult.DoublePlay, PlayResult.SacrificeFly, PlayResult.SacrificeBunt),
        )
        EventType.Runner -> listOf(
            tr("On the bases") to listOf(PlayResult.StolenBase, PlayResult.WildPitch, PlayResult.PassedBall, PlayResult.Balk, PlayResult.FieldingError),
            tr("Out") to listOf(PlayResult.CaughtStealing, PlayResult.PickedOff, PlayResult.OutOnBases),
        )
    }

    // Whole texts: how a half inning is said, also with a verb, differs per language.
    /** A half inning in short: "Top 3". */
    fun half(at: HalfInning) = if (at.half == Half.Top) tr("Top {n}", "n" to at.inning) else tr("Bottom {n}", "n" to at.inning)
    fun start(at: HalfInning) = if (at.half == Half.Top) tr("Start top {n}", "n" to at.inning) else tr("Start bottom {n}", "n" to at.inning)
    fun backTo(at: HalfInning) = if (at.half == Half.Top) tr("Back to top {n}", "n" to at.inning) else tr("Back to bottom {n}", "n" to at.inning)

    fun outs(number: Int) = tr("{n} outs", "n" to number)

    /** Every half inning that was started, the latest first. */
    fun halves(game: ManagedGame): List<HalfInning> = generateSequence(game.now) { it.before }.toList()

    /** The short name of a position: SS, in French AC. */
    fun position(code: String?) = code?.let { tr("$it|position") }

    /** Where the game stands, e.g. "Top 3 · 2 outs", or "Final/8" after extra innings. */
    fun stage(game: ManagedGame): String = when (game.status) {
        ManagedGame.Status.NotStarted -> tr("Not started")
        ManagedGame.Status.Final -> if (game.extraInnings) tr("Final/{n}", "n" to (game.inning ?: tr("EX"))) else tr("Final")
        ManagedGame.Status.Postponed -> tr("Postponed")
        ManagedGame.Status.Cancelled -> tr("Cancelled")
        ManagedGame.Status.InProgress -> if (game.inning == null) tr("In progress") else "${half(game.now)} · ${outs(game.outs)}"
    }

    fun numbered(player: GameSheet.Player) = if (player.jerseyNumber == null) player.name else "#${player.jerseyNumber} ${player.name}"

    /** What a play made, in a word or two. */
    fun outcome(event: GameEvent) = when {
        event.runs.isNotEmpty() -> tr("{n} runs", "n" to event.runs.size)
        event.outs > 0 -> outs(event.outs)
        else -> tr("Safe")
    }

    /** Who scored, the runs batted in and the pitcher. */
    fun details(event: GameEvent) = listOfNotNull(
        tr("Scored: {names}", "names" to event.runs.joinToString { numbered(it.player) }).takeIf { event.runs.isNotEmpty() },
        tr("{n} RBI", "n" to event.rbi).takeIf { event.rbi > 0 },
        tr("unearned").takeIf { event.runs.any { !it.earned } },
        tr("off {name}", "name" to numbered(event.pitcher)),
    ).joinToString(" · ")

    /** "Plate umpire: A · Base umpires: B, C" */
    fun umpires(game: ManagedGame): String = UmpireRole.entries.mapNotNull { role ->
        val names = game.umpires.filter { it.role == role }.map { it.name }
        val values = arrayOf("names" to names.joinToString(), "n" to names.size)
        if (names.isEmpty()) null else if (role == UmpireRole.Plate) tr("Plate umpires: {names}", *values) else tr("Base umpires: {names}", *values)
    }.joinToString(" · ").ifEmpty { tr("No umpires") }

    fun day(iso: String): String = try {
        Language.current.day(LocalDate.parse(iso))
    } catch (_: DateTimeParseException) {
        iso
    }

    fun time(time: String?): String {
        val parts = time?.split(":")?.mapNotNull { it.toIntOrNull() } ?: return tr("TBD")
        if (parts.size < 2) return tr("TBD")
        return Language.current.time(LocalTime.of(parts[0], parts[1]))
    }
}
