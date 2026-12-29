package ca.gamegrid.games.core

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// What the Game Management API sends and receives. The names are the API's.

@Serializable
enum class Role {
    @SerialName("TEAM_ADMIN") TeamAdmin,
    @SerialName("SCOREKEEPER_ADMIN") ScorekeeperAdmin,
    @SerialName("SCOREKEEPER") Scorekeeper,
    @SerialName("UMPIRE_IN_CHIEF") UmpireInChief,
}

/** The answer to signing in. */
@Serializable
data class Session(val token: String, val name: String, val role: Role)

/** What an umpire does in one game. */
@Serializable
enum class UmpireRole(val english: String, val shortEnglish: String) {
    @SerialName("PLATE") Plate("Plate umpire", "Plate"),
    @SerialName("BASE") Base("Base umpire", "Base");

    val label get() = tr(english)
    val short get() = tr(shortEnglish)
}

/** The visitors bat in the top of an inning, the home team in the bottom. */
@Serializable
enum class Half {
    @SerialName("TOP") Top,
    @SerialName("BOTTOM") Bottom;

    val isHome get() = this == Bottom

    companion object {
        fun of(home: Boolean) = if (home) Bottom else Top
    }
}

data class HalfInning(val inning: Int, val half: Half) {
    val next get() = if (half == Half.Top) HalfInning(inning, Half.Bottom) else HalfInning(inning + 1, Half.Top)

    /** Null at the start of the game. */
    val before get() = if (half == Half.Bottom) HalfInning(inning, Half.Top) else if (inning > 1) HalfInning(inning - 1, Half.Bottom) else null
}

@Serializable
data class ManagedGame(
    val id: String,
    val date: String,               // yyyy-MM-dd, at the ballpark
    val time: String? = null,       // HH:mm:ss
    val venue: String? = null,
    val league: String,
    val division: String,
    val status: Status,
    val inning: Int? = null,        // the current one, or the last one played
    val half: Half? = null,
    val outs: Int = 0,              // in this half inning
    val innings: Int,               // how many a full game has
    val extraInnings: Boolean,
    val home: Side,
    val away: Side,
    val scorekeeperId: String? = null,
    val scorekeeper: String? = null,
    val umpires: List<Official> = emptyList(),
    val may: Rights,
) {
    @Serializable
    enum class Status {
        @SerialName("NOT_STARTED") NotStarted,
        @SerialName("IN_PROGRESS") InProgress,
        @SerialName("FINAL") Final,
        @SerialName("POSTPONED") Postponed,
        @SerialName("CANCELLED") Cancelled,
    }

    /** @param conflict a warning about another game at the same time */
    @Serializable
    data class Official(val id: String, val name: String, val role: UmpireRole = UmpireRole.Plate, val conflict: String? = null)

    /** @param players how many players are in the lineup, the bench included */
    @Serializable
    data class Side(val teamId: String, val name: String, val abbreviation: String? = null, val score: Int? = null, val players: Int)

    /**
     * What the signed-in user can do now. The server decides; the app only shows or hides.
     *
     * @param score before the game: start it, which only its scorekeeper can; during the game: record plays
     */
    @Serializable
    data class Rights(
        val assignScorekeeper: Boolean,
        val editHomeRoster: Boolean,
        val editAwayRoster: Boolean,
        val score: Boolean,
        val reopen: Boolean,
        val assignUmpires: Boolean = false,
    )

    val isDoubleBooked get() = umpires.any { it.conflict != null }
    val isLive get() = status == Status.InProgress
    val hasScore get() = status == Status.InProgress || status == Status.Final
    /** The half inning that is being played. */
    val now get() = HalfInning(inning ?: 1, half ?: Half.Top)
    val isTied get() = (home.score ?: 0) == (away.score ?: 0)
    fun side(isHome: Boolean) = if (isHome) home else away
}

/**
 * A roster is null while it is still the other team's secret. The lineups are in batting order, the bench after it.
 *
 * @param line runs per inning, once the game has started
 * @param upNext the batter whose turn it is; null when it isn't known
 * @param pitcher who pitches to the team at bat
 */
@Serializable
data class GameSheet(
    val game: ManagedGame,
    val homeRoster: List<Player>? = null,
    val awayRoster: List<Player>? = null,
    val events: List<GameEvent>,
    val line: LineScore? = null,
    val upNext: Player? = null,
    val pitcher: Player? = null,
    val win: Player? = null,
    val loss: Player? = null,
    val save: Player? = null,
) {
    /**
     * @param id the player on this sheet: plays use it
     * @param battingOrder 1 bats first; null on the bench
     */
    @Serializable
    data class Player(
        val id: String,
        val playerId: String? = null,
        val name: String,
        val jerseyNumber: Int? = null,
        val position: String? = null,
        val battingOrder: Int? = null,
    )

    fun roster(home: Boolean) = if (home) homeRoster else awayRoster
}

@Serializable
data class LineScore(val innings: List<Inning>, val away: Totals, val home: Totals) {
    /** Runs in one inning; null for a side that hasn't batted in it. */
    @Serializable
    data class Inning(val inning: Int, val away: Int? = null, val home: Int? = null)

    @Serializable
    data class Totals(val runs: Int, val hits: Int, val errors: Int)

    fun totals(isHome: Boolean) = if (isHome) home else away
}

/** A plate appearance, or something that happened on the bases. */
@Serializable
enum class EventType {
    @SerialName("AT_BAT") AtBat,
    @SerialName("RUNNER") Runner,
}

/**
 * What can happen, and what it usually makes: the same rules as PlayResult on the server.
 *
 * @param outs the outs it usually makes
 * @param drivesIn whether runs on it are normally batted in
 * @param earned whether runs on it normally count against the pitcher
 * @param needsRunner these are about one runner; a wild pitch and such can move everybody up
 */
@Serializable
enum class PlayResult(val english: String, val outs: Int = 0, val drivesIn: Boolean = false, val earned: Boolean = true, val needsRunner: Boolean = false) {
    @SerialName("SINGLE") Single("Single", drivesIn = true),
    @SerialName("DOUBLE") Double("Double", drivesIn = true),
    @SerialName("TRIPLE") Triple("Triple", drivesIn = true),
    @SerialName("HOME_RUN") HomeRun("Home run", drivesIn = true),
    @SerialName("WALK") Walk("Walk", drivesIn = true),
    @SerialName("HIT_BY_PITCH") HitByPitch("Hit by pitch", drivesIn = true),
    @SerialName("REACHED_ON_ERROR") ReachedOnError("Reached on error", earned = false),
    @SerialName("FIELDERS_CHOICE") FieldersChoice("Fielder's choice", outs = 1, drivesIn = true),
    @SerialName("STRIKEOUT") Strikeout("Strikeout", outs = 1),
    @SerialName("GROUND_OUT") GroundOut("Ground out", outs = 1, drivesIn = true),
    @SerialName("FLY_OUT") FlyOut("Fly out", outs = 1, drivesIn = true),
    @SerialName("DOUBLE_PLAY") DoublePlay("Double play", outs = 2),
    @SerialName("SACRIFICE_FLY") SacrificeFly("Sacrifice fly", outs = 1, drivesIn = true),
    @SerialName("SACRIFICE_BUNT") SacrificeBunt("Sacrifice bunt", outs = 1, drivesIn = true),

    @SerialName("STOLEN_BASE") StolenBase("Stolen base", needsRunner = true),
    @SerialName("WILD_PITCH") WildPitch("Wild pitch"),
    @SerialName("PASSED_BALL") PassedBall("Passed ball", earned = false),
    @SerialName("BALK") Balk("Balk"),
    @SerialName("FIELDING_ERROR") FieldingError("Fielding error", earned = false),
    @SerialName("CAUGHT_STEALING") CaughtStealing("Caught stealing", outs = 1, needsRunner = true),
    @SerialName("PICKED_OFF") PickedOff("Picked off", outs = 1, needsRunner = true),
    @SerialName("OUT_ON_BASES") OutOnBases("Out on the bases", outs = 1, needsRunner = true);

    val label get() = tr(english)
}

/**
 * @param home true when the home team is at bat
 * @param player the batter or the runner; null when a play moved everybody up
 */
@Serializable
data class GameEvent(
    val id: String,
    val type: EventType,
    val home: Boolean,
    val inning: Int,
    val player: GameSheet.Player? = null,
    val pitcher: GameSheet.Player,
    val result: PlayResult,
    val outs: Int,
    val rbi: Int,
    val runs: List<Run> = emptyList(),
) {
    @Serializable
    data class Run(val player: GameSheet.Player, val earned: Boolean)
}

/** @param clientId made once per play: sending it again after a lost connection stores it only once */
@Serializable
data class EventRequest(
    val clientId: String,
    val type: EventType,
    val home: Boolean,
    val inning: Int,
    val playerId: String? = null,
    val pitcherId: String,
    val result: PlayResult,
    val outs: Int,
    val rbi: Int? = null,
    val runs: List<Run>,
) {
    @Serializable
    data class Run(val playerId: String, val earned: Boolean)
}

/** @param saveId the pitcher who saved the win. All of them can be left out */
@Serializable
data class FinishRequest(val winId: String? = null, val lossId: String? = null, val saveId: String? = null)

/**
 * A player of the team, and whether they are in the lineup of this game.
 *
 * @param battingOrder 1 bats first; null on the bench or not in the lineup
 */
@Serializable
data class RosterChoice(
    val playerId: String,
    val name: String,
    val jerseyNumber: Int? = null,
    val position: String? = null,
    val dressed: Boolean,
    val battingOrder: Int? = null,
)

@Serializable
data class RosterRequest(val players: List<Entry>) {
    /**
     * Somebody of the team by playerId, or a new player by name and number.
     *
     * @param battingOrder null: on the bench
     */
    @Serializable
    data class Entry(
        val playerId: String? = null,
        val jerseyNumber: Int? = null,
        val firstName: String? = null,
        val lastName: String? = null,
        val position: String? = null,
        val battingOrder: Int? = null,
    )
}

/**
 * An umpire of the list, and whether they work this game.
 *
 * @param conflict a warning about another game at the same time; they can still be assigned
 */
@Serializable
data class UmpireChoice(val id: String, val name: String, val assigned: Boolean, val role: UmpireRole? = null, val conflict: String? = null)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class UmpiresRequest(val umpires: List<Entry>) {
    /** Somebody of the list by umpireId, or a new name. */
    @Serializable
    data class Entry(
        val umpireId: String? = null,
        val firstName: String? = null,
        val lastName: String? = null,
        @EncodeDefault val role: UmpireRole = UmpireRole.Plate,
    )
}

/** @param me the signed-in user: a scorekeeper admin can keep score themselves */
@Serializable
data class Scorekeeper(val id: String, val name: String, val me: Boolean = false)

@Serializable
data class SignInRequest(val username: String, val password: String)

@Serializable
data class ScorekeeperRequest(val userId: String? = null)
