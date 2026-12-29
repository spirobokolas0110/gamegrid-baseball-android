package ca.gamegrid.games.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.gamegrid.games.core.GameText
import ca.gamegrid.games.core.ManagedGame

/** Primary: the one thing to do here. */
enum class Kind { Primary, Quiet, Danger }

/** Large buttons, to tap at the ballpark without looking twice. */
@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, kind: Kind = Kind.Quiet) {
    val scheme = MaterialTheme.colorScheme
    val (fill, content) = when (kind) {
        Kind.Primary -> SeamRed to Color.White
        Kind.Quiet -> scheme.secondaryContainer to scheme.onSecondaryContainer
        Kind.Danger -> scheme.primary.copy(alpha = 0.12f) to scheme.primary
    }
    Button(onClick, modifier.heightIn(min = 54.dp), enabled, RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        colors = ButtonDefaults.buttonColors(fill, content, fill.copy(alpha = fill.alpha * 0.45f), content.copy(alpha = 0.6f)),
        elevation = if (kind == Kind.Primary) ButtonDefaults.buttonElevation(defaultElevation = 3.dp, pressedElevation = 1.dp) else null) {
        Text(text, fontFamily = Condensed, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 0.3.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun warning() = if (isSystemInDarkTheme()) Color(0xFFFFC46B) else Color(0xFF8A5A00)

@Composable
fun good() = if (isSystemInDarkTheme()) Color(0xFF7FDDB0) else Color(0xFF0D6B45)

/** A white card on the grey page. */
@Composable
fun cardColors() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)

@Composable
fun cardElevation() = CardDefaults.cardElevation(defaultElevation = if (isSystemInDarkTheme()) 0.dp else 1.5.dp)

@Composable
fun Pill(text: String, fill: Color, color: Color, modifier: Modifier = Modifier) =
    Text(text, modifier.background(fill, RoundedCornerShape(50)).padding(horizontal = 11.dp, vertical = 3.dp), color = color, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)

@Composable
fun Section(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), colors = cardColors(), elevation = cardElevation()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            title?.let { Heading(it) }
            content()
        }
    }
}

@Composable
fun ErrorText(message: String, modifier: Modifier = Modifier) {
    Text(message, modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(10.dp)).padding(12.dp)
        .semantics { liveRegion = LiveRegionMode.Assertive }, color = MaterialTheme.colorScheme.onErrorContainer)
}

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

@Composable
fun StageBadge(game: ManagedGame) {
    val scheme = MaterialTheme.colorScheme
    when {
        game.isLive -> Pill(GameText.stage(game), SeamRed, Color.White)
        game.status == ManagedGame.Status.Final -> Pill(GameText.stage(game), good().copy(alpha = 0.14f), good())
        else -> Pill(GameText.stage(game), scheme.secondaryContainer, scheme.onSecondaryContainer)
    }
}

@Composable
fun Conflict(text: String) =
    Text("⚠ $text", color = warning(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)

/** A list to choose one value from. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(label: String, value: T, options: List<Pair<T, String>>, onChange: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { if (enabled) open = it }, modifier) {
        OutlinedTextField(options.firstOrNull { it.first == value }?.second ?: "", {}, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
            enabled = enabled, readOnly = true, singleLine = true, label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) })
        ExposedDropdownMenu(open, { open = false }) {
            options.forEach { (option, text) ->
                DropdownMenuItem({ Text(text) }, {
                    open = false
                    if (option != value) onChange(option)
                })
            }
        }
    }
}
