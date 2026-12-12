package br.com.borgestecnologias.louvorplayer.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.BuildConfig
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import kotlinx.coroutines.delay

/** Opções do usuário (o nome "Ajustes" é só da aba da Administração). */
@Composable
fun OptionsScreen(vm: AppViewModel) {
    var page by rememberSaveable { mutableStateOf("") }
    when (page) {
        "upload" -> { BackHandler { page = "" }; UploadScreen(vm) { page = "" }; return }
        "diag" -> { DiagnosticsScreen(vm) { page = "" }; return }
        "car" -> { CarModeScreen(vm) { page = "" }; return }
        "youtube" -> { YouTubeScreen(vm) { page = "" }; return }
        "categories" -> { CategoriesScreen(vm) { page = "" }; return }
        "admin" -> { AdminScreen(vm) { page = "" }; return }
    }

    val context = LocalContext.current
    val lib by vm.library.collectAsState()
    val saved by vm.offline.saved.collectAsState()
    val progress by vm.offline.progress.collectAsState()
    val sleep by vm.prayer.remaining.collectAsState()
    var normalize by remember { mutableStateOf(vm.prefs.normalize) }
    var skip by remember { mutableStateOf(vm.prefs.skipSilence) }
    var dialog by remember { mutableStateOf("") }
    var crossfade by remember { mutableIntStateOf(vm.prefs.crossfade) }
    var prayerFade by remember { mutableIntStateOf(vm.prefs.prayerFade) }
    val theme by vm.theme.collectAsState()
    val user = lib?.user
    val realAdmin = lib?.is_real_admin == true || user?.is_admin == true
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(sleep, progress) { while (true) { delay(1000); tick++ } }
    val offlineSize = remember(saved, tick / 5) { vm.offline.sizeBytes() }
    val cacheSize = remember(tick / 5, dialog) { vm.cacheBytes() }
    fun size(b: Long) = Formatter.formatShortFileSize(context, b)
    val favCount = lib?.tracks?.count { it.favorita } ?: 0

    Column {
        PageHeader("Opções")
        LazyColumn(Modifier.fillMaxSize()) {
            if (user?.impersonated_by != null) item {
                Card(Modifier.padding(16.dp), colors = CardDefaults.cardColors(containerColor = Gold.copy(alpha = .18f))) {
                    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SupervisorAccount, null, tint = Gold)
                        Spacer(Modifier.width(10.dp))
                        Text("Você está vendo como ${user.nome.ifBlank { user.username }}.", Modifier.weight(1f))
                        TextButton({ vm.impersonate(user.impersonated_by) }) { Text("Voltar") }
                    }
                }
            }
            item {
                ListItem(
                    modifier = Modifier.clickable { dialog = "profile" },
                    trailingContent = { Icon(Icons.Rounded.Edit, "Editar perfil", tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    headlineContent = { Text(lib?.user?.nome ?: "", fontWeight = FontWeight.Bold) },
                    supportingContent = { Text("@${lib?.user?.username ?: ""}" + (if (lib?.user?.is_admin == true) " • administrador" else "") +
                        "\n" + vm.prefs.server?.removePrefix("https://")) },
                    leadingContent = { Cover(lib?.user?.avatar, 52.dp, 26.dp) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                )
            }

            item { SectionTitle("Aparência") }
            item {
                Row(Icons.Rounded.Palette, "Tema de cor", br.com.borgestecnologias.louvorplayer.ui.theme.APP_THEMES.firstOrNull { it.first == theme }?.second ?: "Ametista",
                    tint = MaterialTheme.colorScheme.primary) { dialog = "theme" }
            }

            item { SectionTitle("Reprodução") }
            item { SwitchRow(Icons.Rounded.VolumeUp, "Igualar volume", "Deixa todas as músicas no mesmo volume.", normalize) { normalize = it; vm.prefs.normalize = it } }
            item {
                SwitchRow(Icons.Rounded.ContentCut, "Pular silêncio", "Corta o silêncio do início e do fim (vale a partir da próxima música).", skip) {
                    skip = it; vm.prefs.skipSilence = it
                }
            }
            item {
                val left = sleep?.toLong()
                Row(Icons.Rounded.SelfImprovement, "Tempo de oração",
                    if (left != null) "Faltam ${msToClock(left * 1000)} de música (o volume desce aos poucos no fim)" else "Conta enquanto a música toca e pausa no fim. Desligado.",
                    tint = if (sleep != null) Gold else null) { dialog = "sleep" }
            }
            item {
                Row(Icons.Rounded.Tonality, "Transição suave", if (crossfade > 0) "$crossfade segundos • abaixa o final e sobe o início" else "Desligada") { dialog = "crossfade" }
            }
            item {
                Row(Icons.Rounded.Gradient, "Fim do tempo de oração", if (prayerFade > 0) "O volume desce em $prayerFade s antes de pausar" else "Pausa sem diminuir o volume") { dialog = "prayerFade" }
            }
            item {
                Row(Icons.Rounded.Tune, "Equalizador", "Abre o equalizador do Android para o Louvor Player.") {
                    val i = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, vm.audioSessionId)
                        .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    try { context.startActivity(i) } catch (e: ActivityNotFoundException) {
                        vm.message.value = "Este celular não tem equalizador do sistema."
                    }
                }
            }

            item { Row(Icons.Rounded.MonitorHeart, "Diagnóstico de reprodução", "Mostra por que a música parou (tela apagada, rede, erros).") { page = "diag" } }
            item { Row(Icons.Rounded.DirectionsCar, "Modo Carro", "Botões grandes e tela sempre acesa.") { page = "car" } }

            item { SectionTitle("Músicas offline") }
            item {
                ListItem(
                    headlineContent = { Text("${saved.size} música(s) salvas • ${size(offlineSize)}", fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        val p = progress
                        if (p != null) Column {
                            Text("Baixando ${p.done + 1} de ${p.total}: ${p.current}")
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { if (p.total > 0) p.done.toFloat() / p.total else 0f }, Modifier.fillMaxWidth(), color = Gold)
                        } else Text("Tocam sem internet, dentro do app.")
                    },
                    leadingContent = { Icon(Icons.Rounded.OfflinePin, null, tint = Gold) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
            item { Row(Icons.Rounded.Favorite, "Salvar favoritas offline", "$favCount música(s)") { vm.saveOffline(vm.repo.favorites(), "As favoritas") } }
            item { Row(Icons.Rounded.CloudDownload, "Salvar toda a biblioteca", "${lib?.tracks?.size ?: 0} músicas • ideal para viagens") { dialog = "all" } }
            item { Row(Icons.Rounded.DeleteSweep, "Remover músicas offline", "Libera ${size(offlineSize)} no aparelho") { dialog = "clear" } }
            item { Row(Icons.Rounded.CleaningServices, "Limpar cache temporário", "${size(cacheSize)} de músicas tocadas recentemente. Não apaga as offline.") { vm.clearCache(); dialog = "" } }

            item { SectionTitle("Biblioteca") }
            item { Row(Icons.Rounded.CloudUpload, "Enviar músicas", "Do celular para o Louvor Player.") { page = "upload" } }
            item { Row(Icons.Rounded.SmartDisplay, "Importar do YouTube", "Com capa, título e artista automáticos.") { page = "youtube" } }
            if (realAdmin) item { Row(Icons.Rounded.Sell, "Categorias", "Criar, renomear e excluir.") { page = "categories" } }
            item { Row(Icons.Rounded.Refresh, "Atualizar biblioteca", "Busca músicas e playlists novas no servidor.") { vm.refresh(); vm.message.value = "Atualizando a biblioteca…" } }

            item { SectionTitle("Conta") }
            item { Row(Icons.Rounded.Key, "Alterar senha", "Outros aparelhos conectados serão desconectados.") { vm.error.value = null; dialog = "password" } }
            if (realAdmin) item { Row(Icons.Rounded.AdminPanelSettings, "Painel administrativo", "Usuários, aprovações, capas, backup e ajustes.", tint = Gold) { page = "admin" } }
            item { Row(Icons.Rounded.Dns, "Trocar servidor", vm.prefs.server?.removePrefix("https://") ?: "") { dialog = "server" } }
            item { Row(Icons.AutoMirrored.Rounded.Logout, "Sair da conta", null, tint = MaterialTheme.colorScheme.error) { dialog = "logout" } }

            item {
                Text("Louvor Player para Android ${BuildConfig.VERSION_NAME}" + (lib?.version?.let { " • servidor $it" } ?: "") +
                    "\n${lib?.tracks?.size ?: 0} músicas na biblioteca • Borges Tecnologias",
                    Modifier.fillMaxWidth().padding(24.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }

    when (dialog) {
        "sleep" -> PrayerDialog(vm) { dialog = "" }
        "all" -> Confirm("Salvar toda a biblioteca?", "Serão baixadas ${lib?.tracks?.size ?: 0} músicas. Use o Wi-Fi para não gastar seus dados móveis.", "Baixar",
            { dialog = "" }) { vm.saveOffline(vm.repo.allSorted(), "A biblioteca"); dialog = "" }
        "clear" -> Confirm("Remover músicas offline?", "As ${saved.size} músicas salvas serão apagadas do aparelho (continuam no servidor).", "Remover",
            { dialog = "" }) { vm.removeAllOffline(); dialog = "" }
        "server" -> Confirm("Trocar servidor?", "Você sairá da conta neste aparelho.", "Trocar", { dialog = "" }) { dialog = ""; vm.changeServer() }
        "logout" -> Confirm("Sair da conta?", "A música atual vai parar. As músicas offline continuam no aparelho.", "Sair", { dialog = "" }) { dialog = ""; vm.logout() }
        "password" -> PasswordDialog(vm) { dialog = "" }
        "profile" -> ProfileDialog(vm) { dialog = "" }
        "theme" -> ThemeDialog(vm) { dialog = "" }
        "crossfade" -> ChoiceDialog("Transição suave", listOf(0 to "Desligada", 3 to "3 segundos", 5 to "5 segundos", 8 to "8 segundos"), crossfade, { dialog = "" }) {
            crossfade = it; vm.prefs.crossfade = it; dialog = ""
        }
        "prayerFade" -> ChoiceDialog("Fim do tempo de oração", listOf(0 to "Pausar direto", 10 to "Diminuir em 10 s", 15 to "Diminuir em 15 s", 30 to "Diminuir em 30 s", 60 to "Diminuir em 1 minuto"),
            prayerFade, { dialog = "" }) { prayerFade = it; vm.prefs.prayerFade = it; dialog = "" }
    }
}

@Composable
private fun Confirm(title: String, text: String, ok: String, onDismiss: () -> Unit, onOk: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton(onOk) { Text(ok) } }, dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
)

@Composable
private fun PasswordDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var cur by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var conf by remember { mutableStateOf("") }
    val busy by vm.busy.collectAsState()
    val err by vm.error.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alterar senha") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PasswordField(cur, { cur = it }, "Senha atual")
                PasswordField(new, { new = it }, "Nova senha (mínimo 6)")
                PasswordField(conf, { conf = it }, "Confirmar nova senha")
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ vm.changePassword(cur, new, conf, onDismiss) }, enabled = !busy) { Text("Salvar") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun Row(icon: ImageVector, title: String, sub: String?, tint: androidx.compose.ui.graphics.Color? = null, onClick: () -> Unit) = ListItem(
    headlineContent = { Text(title) },
    supportingContent = sub?.let { { Text(it) } },
    leadingContent = { Icon(icon, null, tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant) },
    trailingContent = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    modifier = Modifier.clickable(onClick = onClick),
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
)

@Composable
private fun SwitchRow(icon: ImageVector, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) = ListItem(
    headlineContent = { Text(title) }, supportingContent = { Text(sub) },
    leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    trailingContent = { Switch(checked, onChange) },
    modifier = Modifier.clickable { onChange(!checked) },
    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
)
