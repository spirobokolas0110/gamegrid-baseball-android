package ca.gamegrid.games.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.gamegrid.games.core.EventDraft
import ca.gamegrid.games.core.FinishDraft
import ca.gamegrid.games.core.GameSheet
import ca.gamegrid.games.core.GameText
import ca.gamegrid.games.core.ManagedGame
import ca.gamegrid.games.core.UmpireRole
import ca.gamegrid.games.core.tr

private val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.Number)

/** Covers the game screen, with Cancel and Save on top where the keyboard can't hide them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreen(title: String, saving: Boolean, canSave: Boolean, onCancel: () -> Unit, onSave: () -> Unit, save: String = tr("Save"), content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onCancel)
    Scaffold(topBar = {
        BrandBar({ BarTitle(title) }, { BarButton(tr("Cancel"), onCancel) }, { BarButton(if (saving) tr("Saving…") else save, onSave, canSave && !saving, strong = true) })
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp), content = content)
    }
}

/** Who is in the lineup, in which order they bat, their position and number in this game, and players the team doesn't have yet. */
@Composable
fun RosterDialog(model: GameViewModel, team: ManagedGame.Side) {
    val draft = model.roster
    FullScreen(team.name, model.busy, draft != null, model::close, model::saveRoster) {
        model.dialogError?.let { ErrorText(it) }
        if (draft == null) {
            if (model.dialogError == null) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            return@FullScreen
        }
        val names = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false)
        Section(tr("Add a player")) {
            OutlinedTextField(draft.newFirst, { model.roster = draft.copy(newFirst = it.take(100)) }, Modifier.fillMaxWidth(), label = { Text(tr("First name")) }, singleLine = true, keyboardOptions = names)
            OutlinedTextField(draft.newLast, { model.roster = draft.copy(newLast = it.take(100)) }, Modifier.fillMaxWidth(), label = { Text(tr("Last name")) }, singleLine = true, keyboardOptions = names)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(draft.newNumber, { model.roster = draft.copy(newNumber = number(it)) }, Modifier.width(110.dp), label = { Text(tr("Number")) }, singleLine = true, keyboardOptions = numberKeyboard)
                Choice<String?>(tr("Position"), draft.newPosition, listOf(null to tr("Not set")) + positions(), { model.roster = draft.copy(newPosition = it) }, Modifier.weight(1f))
            }
            BigButton(tr("Add player"), { model.addPlayer() }, Modifier.fillMaxWidth())
            Muted(tr("Also added to the team's roster, so their statistics count."))
        }
        Section(tr("{n} in the lineup", "n" to draft.dressed)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(tr("Everybody"), { model.roster = draft.dressAll(true) }, Modifier.weight(1f))
                BigButton(tr("Nobody"), { model.roster = draft.dressAll(false) }, Modifier.weight(1f))
            }
            Muted(if (draft.lines.isEmpty()) tr("This team has no players yet.") else tr("Tick the players in batting order. Clear the place in the order for somebody on the bench."))
            draft.ordered.forEach { line ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 52.dp).toggleable(line.dressed, role = Role.Checkbox) { model.roster = draft.dress(line.key, it) },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(line.dressed, null, Modifier.padding(end = 12.dp))
                        Column {
                            Text(line.name)
                            listOfNotNull(GameText.position(line.position).takeIf { !line.dressed }, tr("New").takeIf { line.playerId == null }).takeIf { it.isNotEmpty() }?.let { Muted(it.joinToString(" · ")) }
                        }
                    }
                    OutlinedTextField(line.number, { typed -> model.roster = draft.change(line.key) { it.copy(number = number(typed)) } },
                        Modifier.width(74.dp).semantics { contentDescription = tr("Number of {name}", "name" to line.name) }, enabled = line.dressed, singleLine = true,
                        textStyle = TextStyle(textAlign = TextAlign.Center, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 20.sp), keyboardOptions = numberKeyboard)
                }
                if (line.dressed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Choice<Int?>(tr("Batting order"), line.order, listOf(null to tr("Bench")) + draft.places.map { it to "$it" }, { model.roster = draft.place(line.key, it) },
                            Modifier.weight(1f).semantics { contentDescription = tr("Batting order of {name}", "name" to line.name) })
                        Choice<String?>(tr("Position"), line.position, listOf(null to "–") + positions(), { chosen -> model.roster = draft.change(line.key) { it.copy(position = chosen) } },
                            Modifier.weight(1f).semantics { contentDescription = tr("Position of {name}", "name" to line.name) })
                    }
                }
            }
        }
    }
}

/** Who umpires the game and in which role, and names the list doesn't have yet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UmpiresDialog(model: GameViewModel) {
    val draft = model.umpires
    var search by rememberSaveable { mutableStateOf("") }
    FullScreen(tr("Umpires"), model.busy, draft != null, model::close, model::saveUmpires) {
        model.dialogError?.let { ErrorText(it) }
        if (draft == null) {
            if (model.dialogError == null) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            return@FullScreen
        }
        val names = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false)
        Section(tr("Add a new umpire")) {
            OutlinedTextField(draft.newFirst, { model.umpires = draft.copy(newFirst = it.take(100)) }, Modifier.fillMaxWidth(), label = { Text(tr("First name")) }, singleLine = true, keyboardOptions = names)
            OutlinedTextField(draft.newLast, { model.umpires = draft.copy(newLast = it.take(100)) }, Modifier.fillMaxWidth(), label = { Text(tr("Last name")) }, singleLine = true, keyboardOptions = names)
            BigButton(tr("Add umpire"), { search = ""; model.addUmpire() }, Modifier.fillMaxWidth())
            Muted(tr("Also added to the list, for other games."))
        }
        Section(tr("{n} chosen", "n" to draft.assigned)) {
            if (draft.lines.size > 8) OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), placeholder = { Text(tr("Find an umpire…")) }, singleLine = true)
            val lines = draft.ordered.filter { it.name.contains(search.trim(), ignoreCase = true) }
            lines.forEach { line ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(line.assigned, role = Role.Checkbox) { model.umpires = draft.assign(line.key, it) },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(line.assigned, null, Modifier.padding(end = 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(line.name)
                        line.conflict?.let { Conflict(it) }
                    }
                    if (line.umpireId == null) Muted(tr("New"))
                }
                if (line.assigned) {
                    Segments(UmpireRole.entries.map { it to it.short }, line.role, { model.umpires = draft.setRole(line.key, it) }, Modifier.semantics { contentDescription = tr("Role of {name}", "name" to line.name) })
                }
            }
            if (lines.isEmpty()) Muted(if (search.isBlank()) tr("The list is empty. Add the first umpire above.") else tr("Nobody matches."))
        }
    }
}

private fun number(typed: String) = typed.filter { it in '0'..'9' }.take(2)
private fun positions() = GameText.positions.map { it to (GameText.position(it) ?: it) }
private fun people(players: List<GameSheet.Player>) = players.map { p -> p.id to GameText.numbered(p) + (GameText.position(p.position)?.let { " ($it)" } ?: "") }

/** One play: a plate appearance, or something that happened on the bases. */
@Composable
fun EventDialog(model: GameViewModel, sheet: GameSheet, draft: EventDraft) {
    val title = if (draft.eventId != null) tr("Change play") else if (draft.isAtBat) tr("At bat") else tr("On the bases")
    val batters = sheet.roster(draft.home) ?: emptyList()
    FullScreen(title, model.busy, draft.isReady, model::close, model::saveEvent) {
        model.dialogError?.let { ErrorText(it) }
        Section(sheet.game.side(draft.home).name) {
            val nobody = listOf(null to tr("Choose…"))
            Choice(if (draft.isAtBat) tr("Batter") else tr("Runner"), draft.playerId, nobody + people(batters), { model.event = draft.copy(playerId = it) }, Modifier.fillMaxWidth())
            Choice(tr("Pitcher"), draft.pitcherId, nobody + people(sheet.roster(!draft.home) ?: emptyList()), { model.event = draft.copy(pitcherId = it) }, Modifier.fillMaxWidth())
        }
        GameText.results(draft.type).forEach { (group, results) ->
            Section(group) {
                Cells {
                    results.forEach { result -> TapCell(result == draft.result, { model.event = draft.choose(result) }) { color -> Text(result.label, Modifier.padding(horizontal = 8.dp), color = color, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) } }
                }
            }
        }
        Section(tr("Who scored?")) {
            Cells {
                batters.forEach { player ->
                    val on = player.id in draft.runs
                    TapCell(on, { model.event = draft.tap(player.id) }, Modifier.width(78.dp).semantics { contentDescription = "${GameText.numbered(player)} ${tr("scored")}" }, draft.canTap(player.id)) { color ->
                        Text(player.jerseyNumber?.toString() ?: "–", color = color, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 26.sp, maxLines = 1)
                        Text(player.name.substringAfter(' '), color = color, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Section(null) {
            Counted(tr("Outs on the play"), 3, draft.outs) { model.event = draft.copy(changedOuts = it) }
            val runs = draft.runs.size
            if (draft.isAtBat && runs > 0) Counted(tr("Runs batted in"), runs, draft.rbi) { model.event = draft.copy(changedRbi = it) }
            if (runs > 0) {
                Text(tr("Runs"), style = MaterialTheme.typography.labelLarge)
                Segments(listOf(true to tr("Earned"), false to tr("Unearned")), draft.earned, { model.event = draft.copy(changedEarned = it) })
            }
            Choice(tr("Inning"), draft.at, GameText.halves(sheet.game).map { it to GameText.half(it) }, { model.event = draft.moveTo(it) }, Modifier.fillMaxWidth())
        }
    }
}

/** A number from 0 to the most there can be. */
@Composable
private fun Counted(label: String, most: Int, value: Int, onChange: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    Segments((0..most).map { it to "$it" }, value, onChange, Modifier.semantics { contentDescription = label })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cells(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** Something to tap on or off: a result, or the number of a player who scored. */
@Composable
private fun TapCell(on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable ColumnScope.(Color) -> Unit) {
    val color = (if (on) Color.White else MaterialTheme.colorScheme.onSecondaryContainer).copy(alpha = if (enabled) 1f else 0.45f)
    Column(modifier.heightIn(min = 54.dp).background(if (on) BallparkBlue else MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(10.dp))
        .selectable(on, enabled, Role.Button, onClick = onClick).padding(4.dp), Arrangement.Center, Alignment.CenterHorizontally) { content(color) }
}

/** The end of the game: the result, and the pitchers who get the decision. */
@Composable
fun FinishDialog(model: GameViewModel, game: ManagedGame, draft: FinishDraft) {
    FullScreen(tr("End the game"), model.busy, true, model::close, model::saveFinish, tr("End game")) {
        model.dialogError?.let { ErrorText(it) }
        Section(null) {
            for (side in listOf(game.away, game.home)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Crest(side, side == game.home)
                    Text(side.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${side.score ?: 0}", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        }
        Section(null) {
            if (draft.isTied) {
                Muted(tr("The game ends tied. It counts as half a win for both teams."))
                return@Section
            }
            val nobody = listOf(null to tr("Nobody"))
            Choice(tr("Winning pitcher"), draft.winId, nobody + people(draft.winners), { model.finish = draft.win(it) }, Modifier.fillMaxWidth())
            Choice(tr("Losing pitcher"), draft.lossId, nobody + people(draft.losers), { model.finish = draft.copy(lossId = it) }, Modifier.fillMaxWidth())
            if (draft.winners.size > 1) Choice(tr("Save|pitcher"), draft.saveId, nobody + people(draft.savers), { model.finish = draft.copy(saveId = it) }, Modifier.fillMaxWidth())
        }
    }
}
