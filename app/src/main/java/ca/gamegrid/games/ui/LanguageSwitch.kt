package ca.gamegrid.games.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.gamegrid.games.core.Language
import ca.gamegrid.games.core.tr

/** EN | FR on navy; a menu when there are more than three languages. */
@Composable
fun LanguageSwitch(modifier: Modifier = Modifier) {
    val chosen = Language.current.code
    if (Language.all.size > 3) {
        var open by remember { mutableStateOf(false) }
        Box(modifier) {
            Code(chosen, true, Modifier.clickable(onClickLabel = tr("Language")) { open = true })
            DropdownMenu(open, { open = false }) {
                Language.all.forEach { DropdownMenuItem({ Text(it.name) }, { open = false; Language.choose(it.code) }) }
            }
        }
    } else if (Language.all.size > 1) {
        Row(modifier.background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(9.dp)).padding(2.dp).selectableGroup()) {
            Language.all.forEach { one ->
                Code(one.code, one.code == chosen, Modifier.selectable(one.code == chosen, role = Role.RadioButton) { Language.choose(one.code) }.semantics { contentDescription = one.name })
            }
        }
    }
}

@Composable
private fun Code(code: String, on: Boolean, modifier: Modifier) {
    Box(Modifier.clip(RoundedCornerShape(7.dp)).background(if (on) Color.White else Color.Transparent).then(modifier).size(34.dp, 32.dp), Alignment.Center) {
        Text(code.uppercase(), color = if (on) Navy else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
