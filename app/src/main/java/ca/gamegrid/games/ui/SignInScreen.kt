package ca.gamegrid.games.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.gamegrid.games.core.ApiException
import ca.gamegrid.games.core.SessionStore
import ca.gamegrid.games.core.tr
import kotlinx.coroutines.launch

@Composable
fun SignInScreen(store: SessionStore, notice: String?) {
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var server by rememberSaveable { mutableStateOf(store.server) }
    var editsServer by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun signIn() {
        if (busy || username.isBlank() || password.isEmpty()) return
        busy = true
        error = null
        scope.launch {
            try {
                store.signIn(server, username, password)
            } catch (e: ApiException) {
                error = e.message
                password = ""
            }
            busy = false
        }
    }

    val white = Color.White
    Scaffold(Modifier.ballpark(), containerColor = Color.Transparent) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth()) {
                Spacer(Modifier.height(20.dp))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    BrandLogo(size = 42.dp)
                    LanguageSwitch()
                }
                Spacer(Modifier.height(34.dp))
                Text(tr("Baseball league management").uppercase(), color = SkyBlue, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, letterSpacing = 1.8.sp)
                Spacer(Modifier.height(8.dp))
                Text(tr("Game rosters and live scoring").uppercase(), color = white, style = MaterialTheme.typography.displaySmall, fontSize = 42.sp, lineHeight = 43.sp)
                Spacer(Modifier.height(26.dp))
            }
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().shadow(18.dp, RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp)).padding(20.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                (error ?: notice)?.let { ErrorText(it) }
                OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth().semantics { contentType = ContentType.Username }, label = { Text(tr("User ID")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Next))
                OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth().semantics { contentType = ContentType.Password }, label = { Text(tr("Password")) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { signIn() }))
                if (editsServer) {
                    OutlinedTextField(server, { server = it }, Modifier.fillMaxWidth(), label = { Text(tr("Server address")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
                }
                BigButton(if (busy) tr("Signing in…") else tr("Sign in"), ::signIn, Modifier.fillMaxWidth(), enabled = !busy && username.isNotBlank() && password.isNotEmpty(), kind = Kind.Primary)
                TextButton({ editsServer = !editsServer }) { Muted(if (editsServer) tr("Hide server address") else tr("Server: {server}", "server" to server)) }
            }
            Text(tr("For team admins, scorekeepers and umpires in chief."), Modifier.padding(top = 20.dp), color = white.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}
