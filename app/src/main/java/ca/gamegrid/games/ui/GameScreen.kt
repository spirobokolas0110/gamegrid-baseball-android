package ca.gamegrid.games.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import ca.gamegrid.games.core.EventDraft
import ca.gamegrid.games.core.EventType
import ca.gamegrid.games.core.GameApi
import ca.gamegrid.games.core.GameEvent
import ca.gamegrid.games.core.GameSheet
import ca.gamegrid.games.core.GameText
import ca.gamegrid.games.core.Half
import ca.gamegrid.games.core.HalfInning
import ca.gamegrid.games.core.Language
import ca.gamegrid.games.core.LineScore
import ca.gamegrid.games.core.ManagedGame
import ca.gamegrid.games.core.tr
import java.time.LocalDate
import kotlinx.coroutines.delay

private const val REFRESH = 10_000L     // ms; others may be changing the same game

/** Something to confirm first. */
private class Question(val title: String, val button: String, val action: suspend (GameApi) -> GameSheet)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(model: GameViewModel, onBack: () -> Unit) {
    val sheet = model.sheet
    var question by remember { mutableStateOf<Question?>(null) }

    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(model, lifecycle, Language.current) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (model.isQuiet) model.load(quietly = model.sheet != null)
            while (true) {
                delay(REFRESH)
                if (model.isQuiet) model.load(quietly = true)
            }
        }
    }
    // unlocking a phone takes too long when something happens on the field
    val view = LocalView.current
    val scoring = sheet?.game?.let { it.isLive && it.may.score } ?: false
    DisposableEffect(view, scoring) {
        view.keepScreenOn = scoring
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(topBar = {
        BrandBar({
            BarTitle(sheet?.game?.let { "${it.away.abbreviation ?: it.away.name} @ ${it.home.abbreviation ?: it.home.name}" } ?: tr("Games"))
        }, { BarButton(tr("‹ Games"), onBack) }, { LanguageSwitch(Modifier.padding(end = 12.dp)) })
    }) { padding ->
        if (sheet == null) {
            Box(Modifier.padding(padding).fillMaxSize().padding(24.dp), Alignment.Center) {
                model.error?.let { ErrorText(it) } ?: CircularProgressIndicator()
            }
            return@Scaffold
        }
        val game = sheet.game
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { ScoreBoard(game) }
            model.error?.let { item { ErrorText(it) } }
            sheet.line?.let { item { LineScoreTable(it, game) } }
            if (game.may.score || game.may.reopen) {
                item { Controls(sheet, !model.busy, { model.openEvent(it) }, model::openFinish, { question = it }, { model.run(it) }) }
            }
            if (model.isChief) item { Umpires(game, model::openUmpires) }
            if (game.hasScore && !model.isChief) {
                item {
                    Events(sheet, enabled = !model.busy, onEdit = { model.openEvent(EventDraft.of(it)) }, onRemove = { event ->
                        question = Question(tr("Remove this play?"), tr("Remove")) { it.remove(game.id, event.id) }
                    })
                }
            }
            // before the game this comes first for whoever assigns it
            val assignsFirst = game.status == ManagedGame.Status.NotStarted && game.may.assignScorekeeper
            if (assignsFirst) item { ScorekeeperSection(model, game) }
            if (!model.isChief) {
                item { Roster(sheet, false, game.may.editAwayRoster, false in model.unfolded, { model.fold(false) }) { model.openRoster(game.away) } }
                item { Roster(sheet, true, game.may.editHomeRoster, true in model.unfolded, { model.fold(true) }) { model.openRoster(game.home) } }
            }
            if (!assignsFirst) item { ScorekeeperSection(model, game) }
            if (!model.isChief) item { Umpires(game, model::openUmpires) }
        }
    }

    question?.let { q -> Confirm(q.title, q.button, { question = null }) { model.run(q.action) } }
    model.rosterTeam?.let { RosterDialog(model, it) }
    if (model.choosesUmpires) UmpiresDialog(model)
    model.finish?.let { draft -> sheet?.let { FinishDialog(model, it.game, draft) } }
    model.event?.let { draft -> sheet?.let { EventDialog(model, it, draft) } }
}

@Composable
fun Confirm(title: String, button: String, onClose: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onClose, confirmButton = { TextButton({ onClose(); onConfirm() }) { Text(button) } },
        dismissButton = { TextButton(onClose) { Text(tr("Cancel")) } }, text = { Text(title, style = MaterialTheme.typography.titleMedium) })
}

@Composable
private fun ScoreBoard(game: ManagedGame) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).ballpark(landscape = true).padding(horizontal = 14.dp, vertical = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Row {
            Team(game.away, false, Modifier.weight(1f))
            if (game.hasScore) {
                val (away, home) = (game.away.score ?: 0) to (game.home.score ?: 0)
                Row(Modifier.clearAndSetSemantics { contentDescription = tr("{away} to {home}", "away" to away, "home" to home) }, Arrangement.spacedBy(7.dp)) { LedNumber(away); LedNumber(home) }
            } else Text(tr("vs").uppercase(), Modifier.padding(top = 8.dp), color = SkyBlue, style = MaterialTheme.typography.headlineLarge)
            Team(game.home, true, Modifier.weight(1f))
        }
        Pill(GameText.stage(game), if (game.isLive) SeamRed else Color(0x33FFFFFF), Color.White)
        Text("${GameText.day(game.date)} · ${GameText.time(game.time)}\n${game.venue ?: tr("Venue TBD")} · ${game.division}",
            color = Color(0xFFC9D6EA), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Team(side: ManagedGame.Side, home: Boolean, modifier: Modifier) {
    Column(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Crest(side, home, 50.dp)
        BoardText(side.name, Color.White, 20.sp)
        BoardText(if (home) tr("Home") else tr("Away"), SkyBlue, 14.sp)
    }
}

/** What the scorekeeper taps during the game. */
@Composable
private fun Controls(sheet: GameSheet, enabled: Boolean, add: (EventDraft) -> Unit, finish: () -> Unit, ask: (Question) -> Unit, run: (suspend (GameApi) -> GameSheet) -> Unit) = Section(null) {
    val wide = Modifier.fillMaxWidth()
    val game = sheet.game
    if (game.may.reopen) {
        BigButton(tr("Reopen to correct"), { ask(Question(tr("Reopen this game? It counts in the standings again when you end it."), tr("Reopen")) { it.reopen(game.id) }) }, wide, enabled)
        return@Section
    }
    if (game.status == ManagedGame.Status.NotStarted) {
        val missing = listOf(game.away, game.home).filter { it.players == 0 }.map { it.name }
        BigButton(tr("Start game"), {
            if (game.date == LocalDate.now().toString()) run { it.start(game.id) }
            else ask(Question(tr("This game is planned for {date}, not today. Start it anyway?", "date" to GameText.day(game.date)), tr("Start")) { it.start(game.id) })
        }, wide, enabled && missing.isEmpty(), Kind.Primary)
        if (missing.isNotEmpty()) Muted(tr("First enter the lineup of {missing}.", "missing" to Language.current.list(missing)))
        return@Section
    }

    val now = game.now
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Now(GameText.half(now), game.side(now.half.isHome).name, Modifier.weight(1f))
        Outs(game.outs)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Now(tr("Up next"), sheet.upNext?.let(GameText::numbered) ?: "–", Modifier.weight(1f))
        Now(tr("Pitching"), sheet.pitcher?.let(GameText::numbered) ?: "–", Modifier.weight(1f))
    }
    val over = game.outs >= 3
    BigButton(tr("+ At bat"), { add(EventDraft.new(EventType.AtBat, sheet)) }, wide, enabled, if (over) Kind.Quiet else Kind.Primary)
    BigButton(tr("+ On the bases"), { add(EventDraft.new(EventType.Runner, sheet)) }, wide, enabled)
    HorizontalDivider()
    val go = @Composable { to: HalfInning, text: String, kind: Kind -> BigButton(text, { run { it.startHalf(game.id, to) } }, wide, enabled, kind) }
    go(now.next, GameText.start(now.next), if (over) Kind.Primary else Kind.Quiet)
    val before = now.before
    if (before != null && sheet.events.none { it.inning == now.inning && it.home == now.half.isHome }) go(before, GameText.backTo(before), Kind.Quiet)
    BigButton(tr("End game"), finish, wide, enabled, Kind.Danger)
}

/** A small label with what it is now under it. */
@Composable
private fun Now(label: String, value: String, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Muted(label)
    Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Three lamps, one lit for every out. */
@Composable
private fun Outs(outs: Int) = Column(Modifier.clearAndSetSemantics { contentDescription = GameText.outs(outs) }, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        for (n in 1..3) Box(Modifier.size(20.dp).background(if (n <= outs) SeamRed else Color.Transparent, CircleShape).border(2.dp, SeamRed, CircleShape))
    }
    Muted(GameText.outs(outs))
}

private val INNING = 30.dp

/** Runs per inning, which scroll sideways, then runs, hits and errors. */
@Composable
private fun LineScoreTable(line: LineScore, game: ManagedGame) = Section(null) {
    val sides = listOf(false, true)
    val innings = (1..maxOf(game.innings, line.innings.size)).map { n -> line.innings.firstOrNull { it.inning == n } ?: LineScore.Inning(n) }
    val scroll = rememberScrollState()
    val cell = with(LocalDensity.current) { INNING.roundToPx() }
    LaunchedEffect(line.innings.size) { scroll.animateScrollTo((line.innings.size - 3).coerceAtLeast(0) * cell) }      // the current inning in sight
    val spoken = sides.joinToString(". ") { home ->
        val totals = line.totals(home)
        "${game.side(home).name}: ${tr("Runs")} ${totals.runs}, ${tr("Hits")} ${totals.hits}, ${tr("Errors")} ${totals.errors}"
    }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) {
        Column {
            Cell("", head = true)
            sides.forEach { home -> Cell(game.side(home).let { it.abbreviation ?: it.name.take(4) }, Modifier.padding(end = 8.dp), strong = true) }
        }
        Row(Modifier.weight(1f).horizontalScroll(scroll)) {
            innings.forEach { one ->
                Column(Modifier.width(INNING), horizontalAlignment = Alignment.CenterHorizontally) {
                    Cell("${one.inning}", head = true)
                    sides.forEach { home -> Cell((if (home) one.home else one.away)?.toString() ?: "") }
                }
            }
        }
        listOf<Pair<String, (LineScore.Totals) -> Int>>(tr("R") to { it.runs }, tr("H") to { it.hits }, tr("E") to { it.errors }).forEachIndexed { i, (name, value) ->
            Column(Modifier.width(INNING), horizontalAlignment = Alignment.CenterHorizontally) {
                Cell(name, head = true)
                sides.forEach { home -> Cell("${value(line.totals(home))}", strong = i == 0) }
            }
        }
    }
}

@Composable
private fun Cell(text: String, modifier: Modifier = Modifier, head: Boolean = false, strong: Boolean = false) =
    Text(text, modifier.padding(vertical = 3.dp), color = if (head) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer, fontFamily = Condensed,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp, maxLines = 1)

@Composable
private fun Events(sheet: GameSheet, enabled: Boolean, onEdit: (GameEvent) -> Unit, onRemove: (GameEvent) -> Unit) = Section(tr("Play by play")) {
    if (sheet.events.isEmpty()) Muted(tr("Nothing recorded yet."))
    // the latest half inning first, so the last play is at hand while scoring
    sheet.events.groupBy { HalfInning(it.inning, Half.of(it.home)) }.entries.reversed().forEach { (at, events) ->
        Text("${GameText.half(at)} · ${sheet.game.side(at.half.isHome).name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        events.forEach { event ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(event.player?.let(GameText::numbered) ?: tr("Runners"), fontWeight = FontWeight.SemiBold)
                    Text(event.result.label, style = MaterialTheme.typography.bodyMedium)
                    Muted(GameText.details(event))
                    if (sheet.game.may.score) {
                        Row {
                            TextButton({ onEdit(event) }, enabled = enabled, contentPadding = PaddingValues(end = 16.dp)) { Text(tr("Edit")) }
                            TextButton({ onRemove(event) }, enabled = enabled) { Text(tr("Remove")) }
                        }
                    }
                }
                val color = if (event.runs.isNotEmpty()) good() else if (event.outs > 0) warning() else MaterialTheme.colorScheme.onSecondaryContainer
                Pill(GameText.outcome(event), color.copy(alpha = 0.14f), color)
            }
        }
    }
}

@Composable
private fun Roster(sheet: GameSheet, home: Boolean, may: Boolean, open: Boolean, onFold: () -> Unit, onEdit: () -> Unit) {
    val side = sheet.game.side(home)
    Section(side.name) {
        if (may) BigButton(if (side.players > 0) tr("Change lineup") else tr("Enter lineup"), onEdit, Modifier.fillMaxWidth(), kind = if (side.players == 0) Kind.Primary else Kind.Quiet)
        val players = sheet.roster(home)
        when {
            players == null && side.players > 0 -> Muted(tr("{n} players in the lineup. You see who when the game starts.", "n" to side.players))
            players.isNullOrEmpty() -> Muted(tr("No lineup yet."))
            else -> {
                // folded: two full lineups are a lot of lines to scroll past
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = if (open) tr("Hide players") else tr("Show players"), role = Role.Button) { onFold() }
                    .semantics { stateDescription = if (open) tr("Open") else tr("Folded") }, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("{n} in the lineup", "n" to players.size), Modifier.weight(1f))
                    Text("›", Modifier.rotate(if (open) 90f else 0f).clearAndSetSemantics {}, color = MaterialTheme.colorScheme.primary, fontSize = 26.sp)
                }
                if (open) players.forEach { p ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Muted(p.battingOrder?.toString() ?: "", Modifier.width(18.dp).clearAndSetSemantics { contentDescription = p.battingOrder?.let { "${tr("Batting order")} $it" } ?: tr("Bench") })
                        Text(p.jerseyNumber?.toString() ?: "–", Modifier.width(30.dp), style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onSecondaryContainer, textAlign = TextAlign.End)
                        Text(p.name, Modifier.weight(1f))
                        Muted(listOfNotNull(GameText.position(p.position), tr("Bench").takeIf { p.battingOrder == null }).joinToString(" · "))
                    }
                }
            }
        }
    }
}

@Composable
private fun Umpires(game: ManagedGame, onEdit: () -> Unit) = Section(tr("Umpires")) {
    val some = game.umpires.isNotEmpty()
    if (game.may.assignUmpires) BigButton(if (some) tr("Change umpires") else tr("Assign umpires"), onEdit, Modifier.fillMaxWidth(), kind = if (some) Kind.Quiet else Kind.Primary)
    if (some) game.umpires.forEach { umpire ->
        Column {
            Row {
                Text(umpire.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Muted(umpire.role.label)
            }
            umpire.conflict?.let { Conflict(it) }
        }
    } else Muted(tr("Nobody assigned yet."))
}

@Composable
private fun ScorekeeperSection(model: GameViewModel, game: ManagedGame) = Section(tr("Scorekeeper")) {
    if (!game.may.assignScorekeeper) {
        Text(game.scorekeeper ?: tr("Nobody assigned"))
        return@Section
    }
    LaunchedEffect(model) { model.loadScorekeepers() }
    val people = model.scorekeepers ?: emptyList()
    // somebody who was assigned but can't be chosen any more still has to show
    val gone = game.scorekeeperId?.takeIf { id -> people.none { it.id == id } }?.let { it to (game.scorekeeper ?: "") }
    Choice<String?>(tr("Scorekeeper"), game.scorekeeperId, listOf(null to tr("Nobody")) + listOfNotNull(gone) + people.map { it.id to if (it.me) "${it.name} " + tr("(me)") else it.name },
        { user -> model.run { it.assignScorekeeper(game.id, user) } }, Modifier.fillMaxWidth(), !model.busy)
    people.firstOrNull { it.me && it.id != game.scorekeeperId }?.let { me ->
        BigButton(tr("Keep score myself"), { model.run { it.assignScorekeeper(game.id, me.id) } }, Modifier.fillMaxWidth(), !model.busy)
    }
    if (game.status == ManagedGame.Status.NotStarted && !game.may.score) Muted(tr("Only the scorekeeper who is assigned here can start the game."))
    if (model.scorekeepers?.isEmpty() == true) Muted(tr("This league has no scorekeepers yet. A league administrator adds them on the GameGrid website."))
}
