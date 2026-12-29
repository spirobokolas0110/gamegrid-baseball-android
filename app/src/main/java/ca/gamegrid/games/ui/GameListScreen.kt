package ca.gamegrid.games.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import ca.gamegrid.games.core.GameText
import ca.gamegrid.games.core.Language
import ca.gamegrid.games.core.ManagedGame
import ca.gamegrid.games.core.Role
import ca.gamegrid.games.core.Session
import ca.gamegrid.games.core.gameDays
import ca.gamegrid.games.core.tr
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameListScreen(model: GameListViewModel, session: Session, onOpen: (String) -> Unit, onSignOut: () -> Unit) {
    val isChief = session.role == Role.UmpireInChief
    val isAdmin = isChief || session.role == Role.ScorekeeperAdmin
    var asksSignOut by remember { mutableStateOf(false) }
    // also when coming back from a game or another app
    LifecycleResumeEffect(model, Language.current) {
        model.load()
        onPauseOrDispose {}
    }
    val days = remember(model.games, model.past, model.search, model.unassignedOnly, Language.current) {
        gameDays(model.games, model.past, model.search, model.unassignedOnly, LocalDate.now(), needsUmpires = isChief)
    }

    Scaffold(topBar = {
        BrandBar({ BrandLogo() }, actions = {
            LanguageSwitch()
            BarButton(tr("Sign out"), { asksSignOut = true })
        })
    }) { padding ->
        PullToRefreshBox(model.loading, model::load, Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column {
                            Text(tr("Games"), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Muted(session.name)
                        }
                        Segments(listOf(false to tr("Live and upcoming"), true to tr("Past")), model.past, model::show)
                        OutlinedTextField(model.search, { model.search = it }, Modifier.fillMaxWidth(), placeholder = { Text(tr("Team, league or ballpark")) }, singleLine = true)
                        if (isAdmin && !model.past) {
                            Row(Modifier.fillMaxWidth().toggleable(model.unassignedOnly, role = SemanticsRole.Checkbox) { model.unassignedOnly = it }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(model.unassignedOnly, null, Modifier.padding(12.dp))
                                Text(if (isChief) tr("Only without umpires") else tr("Only without a scorekeeper"))
                            }
                        }
                        model.error?.let { ErrorText(it) }
                    }
                }
                if (model.loaded && days.isEmpty() && model.error == null) {
                    item {
                        Muted(when {
                            model.search.isNotBlank() || model.unassignedOnly -> tr("Nothing matches.")
                            session.role == Role.Scorekeeper && !model.past -> tr("You have no games yet. The scorekeeper admin, a league admin or the home team assigns you to games.")
                            else -> tr("There are no games to show.")
                        }, Modifier.padding(vertical = 24.dp))
                    }
                }
                days.forEach { day ->
                    item(day.title) { Heading(day.title, Modifier.padding(top = 8.dp)) }
                    items(day.games, { it.id }) { GameCard(it, isAdmin, isChief) { onOpen(it.id) } }
                }
            }
        }
    }
    if (asksSignOut) Confirm(tr("Sign out of GameGrid?"), tr("Sign out"), { asksSignOut = false }, onSignOut)
}

@Composable
private fun GameCard(game: ManagedGame, showsLeague: Boolean, forChief: Boolean, onClick: () -> Unit) {
    Card(onClick, Modifier.fillMaxWidth(), colors = cardColors(), elevation = cardElevation()) {
        // a live game has a red edge
        Column(Modifier.fillMaxWidth().drawBehind { if (game.isLive) drawRect(SeamRed, size = Size(5.dp.toPx(), size.height)) }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(GameText.time(game.time), Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp), color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(game.venue ?: tr("Venue TBD"), Modifier.alignByBaseline(), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (showsLeague) Muted(game.league)
            for (home in listOf(false, true)) {
                val side = game.side(home)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Crest(side, home)
                    Text(side.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (game.hasScore) Text("${side.score ?: 0}", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    else if (!forChief) Text(if (side.players > 0) tr("{n} in the lineup", "n" to side.players) else tr("No roster"), style = MaterialTheme.typography.bodySmall,
                        color = if (side.players > 0) good() else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (game.isDoubleBooked) Conflict(tr("Umpire double booked"))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                StageBadge(game)
                Muted(if (forChief) GameText.umpires(game) else game.scorekeeper?.let { tr("Scorekeeper: {scorekeeper}", "scorekeeper" to it) } ?: tr("No scorekeeper"))
            }
        }
    }
}
