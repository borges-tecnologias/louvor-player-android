package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.R
import br.com.borgestecnologias.louvorplayer.data.Prefs
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel

@Composable
private fun AuthFrame(subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Image(painterResource(R.drawable.ic_launcher_fg), null, Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)))
        Spacer(Modifier.height(16.dp))
        Text("Louvor Player", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        content()
        Spacer(Modifier.height(24.dp))
        Text("Borges Tecnologias", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ErrorText(vm: AppViewModel) {
    val err by vm.error.collectAsState()
    err?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center) }
    Spacer(Modifier.height(20.dp))
}

@Composable
internal fun PasswordField(value: String, onChange: (String) -> Unit, label: String, done: (() -> Unit)? = null) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (done != null) ImeAction.Done else ImeAction.Next),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { done?.invoke() }),
        trailingIcon = {
            IconButton({ show = !show }) { Icon(if (show) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (show) "Ocultar senha" else "Mostrar senha") }
        },
    )
}

@Composable
fun ServerScreen(vm: AppViewModel) {
    var server by remember { mutableStateOf(vm.prefs.server?.removePrefix("https://") ?: Prefs.DEFAULT_SERVER) }
    val busy by vm.busy.collectAsState()
    AuthFrame("Informe o endereço do servidor do Louvor Player") {
        OutlinedTextField(
            server, { server = it }, label = { Text("Endereço do servidor") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { vm.setServer(server) }),
            supportingText = { Text("Ex.: ${Prefs.DEFAULT_SERVER}") },
        )
        ErrorText(vm)
        Button({ vm.setServer(server) }, enabled = !busy && server.isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Continuar")
        }
    }
}

@Composable
fun LoginScreen(vm: AppViewModel) {
    var register by remember { mutableStateOf(false) }
    val busy by vm.busy.collectAsState()
    val signup by vm.signupOpen.collectAsState()
    val msg by vm.message.collectAsState()
    val server = vm.prefs.server.orEmpty().removePrefix("https://")

    if (register) {
        var name by remember { mutableStateOf("") }
        var user by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        AuthFrame("Criar conta em $server") {
            OutlinedTextField(name, { name = it }, label = { Text("Nome completo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(user, { user = it }, label = { Text("Usuário") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("Letras, números, ponto, traço ou _ (mínimo 3)") })
            OutlinedTextField(email, { email = it }, label = { Text("E-mail (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            PasswordField(pass, { pass = it }, "Senha (mínimo 6)")
            PasswordField(confirm, { confirm = it }, "Confirmar senha") { vm.register(name, user, email, pass, confirm) }
            ErrorText(vm)
            Button({ vm.register(name, user, email, pass, confirm) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Criar conta e entrar")
            }
            TextButton({ vm.error.value = null; register = false }) { Text("Já tenho conta: entrar") }
        }
        return
    }

    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    AuthFrame("Entrar em $server") {
        msg?.let { Text(it, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(bottom = 8.dp), textAlign = TextAlign.Center) }
        OutlinedTextField(user, { user = it }, label = { Text("Usuário") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
        Spacer(Modifier.height(12.dp))
        PasswordField(pass, { pass = it }, "Senha") { vm.login(user, pass) }
        ErrorText(vm)
        Button({ vm.message.value = null; vm.login(user, pass) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Entrar")
        }
        if (signup) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton({ vm.error.value = null; register = true }, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Novo usuário") }
        }
        TextButton({ vm.error.value = null; vm.changeServer() }) { Text("Trocar servidor") }
    }
}
