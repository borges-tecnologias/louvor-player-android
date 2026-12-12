package br.com.borgestecnologias.louvorplayer.ui.screens

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.data.ApiException
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface2
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/* ---- Modelos ---------------------------------------------------------------- */

@Serializable data class AdminTotals(val users: Int = 0, val songs: Int = 0, val pending: Int = 0, val private: Int = 0)
@Serializable data class TopTrack(val id: Int = 0, val titulo: String = "", val artista: String = "", val play_count: Int = 0)
@Serializable data class WeekCount(val week: String = "", val label: String = "", val count: Int = 0)
@Serializable data class AdminInsights(
    val library_hours: Double = 0.0, val total_plays: Int = 0, val new_last_30_days: Int = 0, val storage_mb: Double = 0.0,
    val prayer_minutes_30d: Int = 0, val prayer_people_30d: Int = 0, val top_tracks: List<TopTrack> = emptyList(),
)
@Serializable data class AdminUser(
    val user_id: Int, val username: String, val nome: String? = null, val email: String? = null, val is_admin: Boolean = false,
    val avatar: String? = null, val song_count: Int = 0, val plays: Int = 0, val created_at: String? = null,
)
@Serializable data class PendingSong(
    val id: Int, val titulo: String = "", val artista: String = "", val duracao: Double = 0.0, val visibility_status: Int = 0,
    val username: String? = null, val uploader_name: String? = null, val url_stream: String? = null, val artwork_seed: Int? = null,
    val artwork: String? = null, val uploaded_at: String? = null,
)
@Serializable data class AdminDash(
    val totals: AdminTotals = AdminTotals(), val insights: AdminInsights = AdminInsights(),
    val users: List<AdminUser> = emptyList(), val pending_songs: List<PendingSong> = emptyList(),
)
@Serializable data class DupTrack(val id: Int, val titulo: String = "", val artista: String = "", val duracao: Double = 0.0,
    val size_bytes: Long? = null, val missing: Boolean = false, val uploader: String? = null, val uploaded_at: String? = null,
    val play_count: Int = 0, val artwork: String? = null)
@Serializable data class DupGroup(val key: String, val reason: String = "", val title: String? = null, val artist: String? = null, val tracks: List<DupTrack> = emptyList())
@Serializable data class Backup(
    val id: String, val status: String = "", val percent: Int = 0, val step: String? = null, val note: String = "", val created_at: String = "",
    val created_by: String? = null, val size: Long = 0, val songs: Int = 0, val error: String? = null, val auto: Boolean = false,
    val version: String? = null, val version_cmp: Int? = null, val filename: String = "backup.zip", val origin: String? = null,
)
@Serializable data class BackupList(val backups: List<Backup> = emptyList(), val running: Backup? = null, val limit: Int = 0,
    val disk_free: Long = 0, val used: Long = 0, val restore: JsonObject? = null, val chunk_size: Int = 4 * 1048576)
@Serializable data class AppSetting(val key: String, val value: JsonElement? = null, val group: String = "", val label: String = "", val help: String = "", val type: String = "bool")

private val ADMIN_TABS = listOf("Painel", "Aprovações", "Usuários", "Capas e letras", "Duplicadas", "Backup", "Atualizar", "Ajustes")

/** Administração (só administradores): as mesmas abas do site. */
@Composable
fun AdminScreen(vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    var tab by remember { mutableIntStateOf(0) }
    var dash by remember { mutableStateOf<AdminDash?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        try { dash = vm.api.decode(vm.api.get("admin_dashboard")) } catch (e: ApiException) { vm.message.value = e.message }
    }
    Column {
        PageHeader("Administração", onBack = onBack) { IconButton({ reload++ }) { Icon(Icons.Rounded.Refresh, "Atualizar") } }
        ScrollableTabRow(tab, edgePadding = 12.dp, containerColor = MaterialTheme.colorScheme.background) {
            ADMIN_TABS.forEachIndexed { i, t ->
                Tab(tab == i, { tab = i }, text = {
                    Text(if (i == 1 && (dash?.totals?.pending ?: 0) > 0) "$t (${dash!!.totals.pending})" else t)
                })
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> AdminPanel(dash)
                1 -> AdminApprovals(vm, dash) { reload++ }
                2 -> AdminUsers(vm, dash) { reload++ }
                3 -> AdminMedia(vm)
                4 -> AdminDuplicates(vm)
                5 -> AdminBackup(vm)
                6 -> AdminUpdate(vm)
                7 -> AdminSettings(vm)
            }
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Surface1).padding(14.dp)) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Gold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AdminPanel(dash: AdminDash?) {
    if (dash == null) return Loading()
    val t = dash.totals; val i = dash.insights
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("${t.songs}", "músicas", Modifier.weight(1f)); StatCard("${t.users}", "usuários", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("${t.pending}", "aguardando aprovação", Modifier.weight(1f)); StatCard("${t.private}", "privadas", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("%.0f h".format(i.library_hours), "de músicas", Modifier.weight(1f)); StatCard("${i.total_plays}", "reproduções", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("${i.new_last_30_days}", "novas em 30 dias", Modifier.weight(1f))
                StatCard(if (i.storage_mb >= 1024) "%.1f GB".format(i.storage_mb / 1024) else "%.0f MB".format(i.storage_mb), "de armazenamento", Modifier.weight(1f))
            }
        }
        item {
            StatCard("${i.prayer_minutes_30d / 60}h${"%02d".format(i.prayer_minutes_30d % 60)}", "de oração em 30 dias, por ${i.prayer_people_30d} ${if (i.prayer_people_30d == 1) "pessoa" else "pessoas"}", Modifier.fillMaxWidth())
        }
        if (i.top_tracks.isNotEmpty()) {
            item { Text("Mais tocadas", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
            items(i.top_tracks.take(10)) { tt ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tt.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(tt.artista, maxLines = 1, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${tt.play_count}×", color = Gold)
                }
            }
        }
    }
}

@Composable
private fun AdminApprovals(vm: AppViewModel, dash: AdminDash?, reload: () -> Unit) {
    if (dash == null) return Loading()
    val list = dash.pending_songs
    if (list.isEmpty()) return EmptyText("Nenhuma música aguardando aprovação. 🎉")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }) { s ->
            Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({
                            vm.act {
                                val t: Track = vm.api.decode(buildJsonObject {
                                    put("id", s.id); put("titulo", s.titulo); put("artista", s.artista); put("duracao", s.duracao)
                                    s.url_stream?.let { put("url_stream", it) }; s.artwork?.let { put("artwork", it) }
                                })
                                vm.play(listOf(t), 0, "app")
                            }
                        }) { Icon(Icons.Rounded.PlayCircle, "Ouvir", tint = Gold, modifier = Modifier.size(36.dp)) }
                        Column(Modifier.weight(1f)) {
                            Text(s.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${s.artista} • ${duration(s.duracao) ?: ""}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            Text("Enviada por ${s.uploader_name ?: s.username ?: "?"}" + if (s.visibility_status == 2) " • privada" else " • pendente",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ vm.act("Música aprovada e publicada!") { vm.api.post("update_song_visibility", buildJsonObject { put("song_id", s.id); put("status", 1) }); reload(); vm.refresh() } }) {
                            Icon(Icons.Rounded.Check, null); Spacer(Modifier.width(4.dp)); Text("Aprovar")
                        }
                        if (s.visibility_status != 2) OutlinedButton({
                            vm.act("Música marcada como privada.") { vm.api.post("update_song_visibility", buildJsonObject { put("song_id", s.id); put("status", 2) }); reload() }
                        }) { Text("Privada") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUsers(vm: AppViewModel, dash: AdminDash?, reload: () -> Unit) {
    if (dash == null) return Loading()
    var edit by remember { mutableStateOf<AdminUser?>(null) }
    var creating by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf<AdminUser?>(null) }
    val me = vm.library.value?.user?.id
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        item {
            Button({ creating = true }, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { Icon(Icons.Rounded.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text("Novo usuário") }
        }
        items(dash.users, key = { it.user_id }) { u ->
            ListItem(
                headlineContent = { Text((u.nome?.ifBlank { null } ?: u.username) + if (u.is_admin) "  • admin" else "", fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("@${u.username} • ${u.song_count} músicas • ${u.plays} reproduções") },
                leadingContent = { Cover(u.avatar, 40.dp, 20.dp) },
                trailingContent = {
                    Row {
                        if (u.user_id != me) IconButton({ vm.impersonate(u.user_id) }) { Icon(Icons.Rounded.Visibility, "Ver como") }
                        IconButton({ edit = u }) { Icon(Icons.Rounded.Edit, "Editar") }
                        if (u.user_id != me) IconButton({ del = u }) { Icon(Icons.Rounded.Delete, "Excluir") }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
            )
        }
    }
    if (creating || edit != null) UserDialog(vm, edit, { creating = false; edit = null }) { creating = false; edit = null; reload() }
    del?.let { u ->
        AlertDialog(onDismissRequest = { del = null }, title = { Text("Excluir ${u.nome ?: u.username}?") },
            text = { Text("A conta será apagada. As músicas enviadas por ela continuam na biblioteca.") },
            confirmButton = { TextButton({ vm.act("Usuário excluído.") { vm.api.post("delete_user", buildJsonObject { put("user_id", u.user_id) }); reload() }; del = null }) {
                Text("Excluir", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ del = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun UserDialog(vm: AppViewModel, u: AdminUser?, onDismiss: () -> Unit, onSaved: () -> Unit) {
    var username by remember { mutableStateOf(u?.username.orEmpty()) }
    var name by remember { mutableStateOf(u?.nome.orEmpty()) }
    var email by remember { mutableStateOf(u?.email.orEmpty()) }
    var pass by remember { mutableStateOf("") }
    var admin by remember { mutableStateOf(u?.is_admin == true) }
    val scope = rememberCoroutineScope()
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (u == null) "Novo usuário" else "Editar usuário") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(username, { username = it.trim() }, label = { Text("Usuário") }, singleLine = true)
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
                OutlinedTextField(email, { email = it.trim() }, label = { Text("E-mail") }, singleLine = true)
                PasswordField(pass, { pass = it }, if (u == null) "Senha (mínimo 6)" else "Nova senha (deixe vazio para manter)")
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(admin, { admin = it }); Text("Administrador") }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton({
                scope.launch {
                    try {
                        vm.api.post(if (u == null) "create_user" else "update_user", buildJsonObject {
                            u?.let { put("user_id", it.user_id) }
                            put("username", username); put("full_name", name.trim()); put("email", email); put("is_admin", admin)
                            if (pass.isNotEmpty()) put("password", pass)
                        })
                        vm.message.value = if (u == null) "Usuário criado." else "Usuário atualizado."
                        onSaved()
                    } catch (e: ApiException) { err = e.message }
                }
            }, enabled = username.isNotBlank()) { Text("Salvar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminMedia(vm: AppViewModel) {
    var tracks by remember { mutableStateOf<List<Track>?>(null) }
    var filter by remember { mutableStateOf("no_cover") }
    var q by remember { mutableStateOf("") }
    val editing by vm.editFor.collectAsState()
    LaunchedEffect(editing == null) {
        if (editing == null) runCatching { tracks = vm.api.decode<JsonObject>(vm.api.get("admin_media_list"))["tracks"]?.let { vm.api.decode<List<Track>>(it) } }
    }
    val all = tracks ?: return Loading()
    val noCover = all.count { it.cover_art == null }
    val noLyrics = all.count { !it.tem_letra }
    val shown = all.filter {
        (filter == "all" || (filter == "no_cover" && it.cover_art == null) || (filter == "no_lyrics" && !it.tem_letra)) &&
            (q.isBlank() || it.searchKey.contains(br.com.borgestecnologias.louvorplayer.data.normalize(q)))
    }
    Column {
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == "no_cover", { filter = "no_cover" }, { Text("Sem capa ($noCover)") })
            FilterChip(filter == "no_lyrics", { filter = "no_lyrics" }, { Text("Sem letra ($noLyrics)") })
            FilterChip(filter == "all", { filter = "all" }, { Text("Todas (${all.size})") })
        }
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), singleLine = true,
            placeholder = { Text("Filtrar por título ou artista") }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
        Text("Toque numa música para trocar a capa ou editar a letra.", Modifier.padding(16.dp, 8.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.id }) { t ->
                ListItem(
                    headlineContent = { Text(t.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(t.artista + (if (t.cover_art == null) " • sem capa" else "") + (if (!t.tem_letra) " • sem letra" else ""), maxLines = 1) },
                    leadingContent = { Cover(t.artwork, 44.dp) },
                    trailingContent = { Icon(Icons.Rounded.Edit, null) },
                    modifier = Modifier.clickable { vm.editFor.value = t },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
        }
    }
}

@Composable
private fun AdminDuplicates(vm: AppViewModel) {
    var mode by remember { mutableStateOf("artist") }
    var groups by remember { mutableStateOf<List<DupGroup>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var del by remember { mutableStateOf<DupTrack?>(null) }
    LaunchedEffect(mode, reload) {
        groups = null
        runCatching { groups = vm.api.decode<JsonObject>(vm.api.get("admin_duplicates", mapOf("mode" to mode)))["groups"]?.let { vm.api.decode<List<DupGroup>>(it) } ?: emptyList() }
            .onFailure { vm.message.value = it.message; groups = emptyList() }
    }
    Column {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(mode == "artist", { mode = "artist" }, { Text("Mesmo título e artista") })
            FilterChip(mode == "title", { mode = "title" }, { Text("Só mesmo título") })
        }
        val g = groups ?: return@Column Loading()
        if (g.isEmpty()) return@Column EmptyText("Nenhuma música duplicada encontrada. 👍")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("${g.size} grupo(s). Ouça e exclua as cópias que não quer manter.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(g, key = { it.key }) { grp ->
                Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(grp.title ?: "", fontWeight = FontWeight.Bold)
                        Text(grp.reason, style = MaterialTheme.typography.bodySmall, color = Gold)
                        grp.tracks.forEach { d ->
                            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton({ vm.repo.track(d.id)?.let { vm.play(listOf(it), 0, "app") } }) { Icon(Icons.Rounded.PlayArrow, "Ouvir") }
                                Column(Modifier.weight(1f)) {
                                    Text("${d.artista} • ${duration(d.duracao) ?: ""}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOfNotNull(d.size_bytes?.let { "%.1f MB".format(it / 1048576.0) }, d.uploader, if (d.missing) "arquivo ausente" else null, "${d.play_count}×")
                                        .joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton({ del = d }) { Icon(Icons.Rounded.Delete, "Excluir", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }
    del?.let { d ->
        AlertDialog(onDismissRequest = { del = null }, title = { Text("Excluir esta cópia?") },
            text = { Text("\"${d.titulo}\" (${d.artista}) será apagada do servidor.") },
            confirmButton = { TextButton({ vm.act("Música excluída.") { vm.api.post("delete_song", buildJsonObject { put("song_id", d.id) }); reload++; vm.refresh() }; del = null }) {
                Text("Excluir", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ del = null }) { Text("Cancelar") } })
    }
}

private fun fileName(ctx: Context, uri: Uri): Pair<String, Long> {
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (c.moveToFirst()) return (c.getString(0) ?: "arquivo.zip") to c.getLong(1)
    }
    return "arquivo.zip" to 0L
}

private fun fmtSize(b: Long) = when { b >= 1L shl 30 -> "%.1f GB".format(b / 1073741824.0); b >= 1L shl 20 -> "%.0f MB".format(b / 1048576.0); else -> "${b / 1024} KB" }

@Composable
private fun AdminBackup(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<BackupList?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<Pair<String, Backup?>?>(null) }
    var upload by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(reload) {
        while (true) {
            runCatching { info = vm.api.decode(vm.api.get("backup_list")) }.onFailure { vm.message.value = it.message }
            val restoring = info?.restore?.get("status")?.jsonPrimitive?.contentOrNull == "running"
            if (info?.running == null && !restoring) break
            delay(2000)
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val (name, size) = fileName(ctx, uri)
            upload = 0f
            try {
                vm.api.uploadChunks("backup_upload", ctx.contentResolver, uri, name, size, info?.chunk_size ?: (4 * 1048576)) { upload = it }
                vm.message.value = "Backup enviado. Agora você pode restaurá-lo."
                reload++
            } catch (e: ApiException) { vm.message.value = e.message }
            upload = null
        }
    }
    val i = info ?: return Loading()
    val restore = i.restore
    val rStatus = restore?.get("status")?.jsonPrimitive?.contentOrNull
    val busy = i.running != null || rStatus == "running" || upload != null
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Cópia completa: banco de dados, músicas, capas e fotos. Guarde uma cópia fora do servidor de vez em quando.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${i.backups.size} de ${i.limit} • ocupando ${fmtSize(i.used)} • livre no servidor: ${fmtSize(i.disk_free)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ dialog = "create" to null }, enabled = !busy) { Icon(Icons.Rounded.Backup, null); Spacer(Modifier.width(6.dp)); Text("Fazer backup") }
                OutlinedButton({ pick.launch(arrayOf("application/zip", "application/octet-stream")) }, enabled = !busy) { Text("Enviar backup") }
            }
        }
        upload?.let { p -> item { Text("Enviando ${(p * 100).toInt()}%"); LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth(), color = Gold) } }
        if (rStatus != null && rStatus != "done") item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                Column(Modifier.padding(12.dp)) {
                    Text(if (rStatus == "running") "Restaurando… ${restore["percent"]?.jsonPrimitive?.intOrNull ?: 0}%" else "A restauração falhou", fontWeight = FontWeight.Bold)
                    Text(restore["step"]?.jsonPrimitive?.contentOrNull ?: restore["error"]?.jsonPrimitive?.contentOrNull ?: "", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        items(i.backups, key = { it.id }) { b ->
            Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(b.created_at.replace('T', ' ').take(16) + if (b.auto) " • automático" else "", fontWeight = FontWeight.SemiBold)
                    Text(listOfNotNull(b.note.ifBlank { null }, b.version?.let { "versão $it" }, if (b.size > 0) fmtSize(b.size) else null, if (b.songs > 0) "${b.songs} músicas" else null,
                        b.created_by).joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when (b.status) {
                        "running" -> { Text(b.step ?: "Fazendo backup…", style = MaterialTheme.typography.bodySmall); LinearProgressIndicator(progress = { b.percent / 100f }, Modifier.fillMaxWidth(), color = Gold) }
                        "error" -> Text(b.error ?: "Falhou", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        else -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton({
                                val url = "${vm.prefs.server}/api.php?action=backup_download&id=${Uri.encode(b.id)}"
                                val req = DownloadManager.Request(Uri.parse(url))
                                    .addRequestHeader("Authorization", "Bearer ${vm.prefs.token}")
                                    .setTitle(b.filename)
                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Louvor Player/${b.filename}")
                                (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                                vm.message.value = "Baixando o backup para Downloads/Louvor Player."
                            }) { Text("Baixar") }
                            TextButton({ dialog = "restore" to b }, enabled = !busy) { Text("Restaurar") }
                            TextButton({ dialog = "delete" to b }, enabled = !busy) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
    when (dialog?.first) {
        "create" -> NameDialog("Fazer backup", "", "Iniciar", label = "Observação (opcional)", placeholder = "Ex.: antes de atualizar", onDismiss = { dialog = null }) { note ->
            dialog = null; vm.act("Backup iniciado. Você pode continuar usando o app.") { vm.api.post("backup_create", buildJsonObject { put("note", note) }); reload++ }
        }
        "delete" -> dialog?.second?.let { b ->
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Excluir este backup?") }, text = { Text(b.created_at.replace('T', ' ').take(16)) },
                confirmButton = { TextButton({ dialog = null; vm.act("Backup excluído.") { vm.api.post("backup_delete", buildJsonObject { put("id", b.id) }); reload++ } }) {
                    Text("Excluir", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton({ dialog = null }) { Text("Cancelar") } })
        }
        "restore" -> dialog?.second?.let { b ->
            var confirm by remember { mutableStateOf("") }
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Restaurar este backup?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Todo o site volta a como estava em ${b.created_at.replace('T', ' ').take(16)}. Músicas, usuários e playlists criados depois serão perdidos. " +
                            "Antes, um backup automático do estado atual é feito.")
                        Text("Para confirmar, digite RESTAURAR:", fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(confirm, { confirm = it.uppercase() }, singleLine = true)
                    }
                },
                confirmButton = {
                    TextButton({ dialog = null; vm.act("Restauração iniciada.") { vm.api.post("backup_restore", buildJsonObject { put("id", b.id); put("confirm", "RESTAURAR") }); reload++ } },
                        enabled = confirm == "RESTAURAR") { Text("Restaurar", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton({ dialog = null }) { Text("Cancelar") } })
        }
    }
}

@Composable
private fun AdminUpdate(vm: AppViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<JsonObject?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var upload by remember { mutableStateOf<Float?>(null) }
    var withBackup by remember { mutableStateOf(true) }
    LaunchedEffect(reload) {
        while (true) {
            runCatching { info = vm.api.get("update_info").jsonObject }.onFailure { vm.message.value = it.message }
            if (info?.get("state")?.jsonObjectOrNull()?.get("status")?.jsonPrimitive?.contentOrNull != "running") break
            delay(1500)
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val (name, size) = fileName(ctx, uri)
            upload = 0f
            try {
                vm.api.uploadChunks("update_upload", ctx.contentResolver, uri, name, size, info?.get("chunk_size")?.jsonPrimitive?.intOrNull ?: (4 * 1048576)) { upload = it }
                vm.message.value = "Pacote recebido. Confira as informações e toque em Atualizar agora."
                reload++
            } catch (e: ApiException) { vm.message.value = e.message }
            upload = null
        }
    }
    val i = info ?: return Loading()
    val st = i["state"]?.jsonObjectOrNull()
    val status = st?.get("status")?.jsonPrimitive?.contentOrNull
    fun s(o: JsonObject?, k: String) = o?.get(k)?.jsonPrimitive?.contentOrNull
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("Versão instalada: ${s(i, "current")}", fontWeight = FontWeight.Bold)
                    Text("PHP ${s(i, "php")} • ${s(i, "db")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("Envie o arquivo louvor-player-x.x.x.zip. Um backup é feito antes de atualizar.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (status == null || status == "done" || status == "error") item {
            Button({ pick.launch(arrayOf("application/zip", "application/octet-stream")) }, enabled = upload == null) {
                Icon(Icons.Rounded.Upload, null); Spacer(Modifier.width(6.dp)); Text("Enviar pacote de atualização")
            }
        }
        upload?.let { p -> item { Text("Enviando ${(p * 100).toInt()}%"); LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth(), color = Gold) } }
        if (st != null) item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface2)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (status) {
                        "ready" -> {
                            val cmp = st["version_cmp"]?.jsonPrimitive?.intOrNull ?: 0
                            Text("Pacote da versão ${s(st, "version")}" + when { cmp > 0 -> " (mais nova)"; cmp < 0 -> " (mais antiga!)"; else -> " (mesma versão)" }, fontWeight = FontWeight.Bold)
                            Text("${s(st, "name")} • ${st["files_count"]?.jsonPrimitive?.intOrNull ?: 0} arquivos", style = MaterialTheme.typography.bodySmall)
                            s(st, "changelog")?.let { Text(it.take(1500), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            st["command"]?.jsonPrimitive?.contentOrNull?.let { Text("Sem permissão para gravar. Rode no servidor:\n$it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(withBackup, { withBackup = it }); Text("Fazer backup antes") }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button({ vm.act("Atualização iniciada.") { vm.api.post("update_apply", buildJsonObject { put("backup", withBackup) }); reload++ } }) { Text("Atualizar agora") }
                                OutlinedButton({ vm.act("Pacote descartado.") { vm.api.post("update_cancel"); reload++ } }) { Text("Descartar") }
                            }
                        }
                        "running" -> {
                            Text("Atualizando… ${st["percent"]?.jsonPrimitive?.intOrNull ?: 0}%", fontWeight = FontWeight.Bold)
                            Text(s(st, "step") ?: "", style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(progress = { (st["percent"]?.jsonPrimitive?.intOrNull ?: 0) / 100f }, Modifier.fillMaxWidth(), color = Gold)
                        }
                        "done" -> Text("✓ Atualizado para a versão ${s(st, "version")}.", fontWeight = FontWeight.Bold, color = Gold)
                        "error" -> Text("A atualização falhou: ${s(st, "error") ?: ""}", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

private fun JsonElement.jsonObjectOrNull(): JsonObject? = this as? JsonObject

@Composable
private fun AdminSettings(vm: AppViewModel) {
    var list by remember { mutableStateOf<List<AppSetting>?>(null) }
    LaunchedEffect(Unit) {
        runCatching { list = vm.api.decode<JsonObject>(vm.api.get("settings_get"))["settings"]?.let { vm.api.decode<List<AppSetting>>(it) } ?: emptyList() }
            .onFailure { vm.message.value = it.message; list = emptyList() }
    }
    val l = list ?: return Loading()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
        l.groupBy { it.group }.forEach { (group, items) ->
            item { SectionTitle(group) }
            items(items, key = { it.key }) { s ->
                val on = s.value?.jsonPrimitive?.booleanOrNull ?: (s.value?.jsonPrimitive?.intOrNull == 1)
                ListItem(
                    headlineContent = { Text(s.label) },
                    supportingContent = { Text(s.help) },
                    trailingContent = {
                        if (s.type == "bool") Switch(on, { v ->
                            vm.act(s.label + if (v) ": ativado." else ": desativado.") {
                                vm.api.post("settings_save", buildJsonObject { put("key", s.key); put("value", v) })
                                list = list?.map { if (it.key == s.key) it.copy(value = JsonPrimitive(v)) else it }
                            }
                        })
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
        }
    }
}
