package br.com.borgestecnologias.louvorplayer.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.borgestecnologias.louvorplayer.data.ApiException
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.APP_THEMES
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import br.com.borgestecnologias.louvorplayer.ui.theme.accentFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Escolha simples entre opções (rádio). */
@Composable
fun ChoiceDialog(title: String, options: List<Pair<Int, String>>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
        Column {
            options.forEach { (v, label) ->
                Row(Modifier.fillMaxWidth().clickable { onPick(v) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(v == selected, { onPick(v) }); Text(label)
                }
            }
        }
    },
    confirmButton = { TextButton(onDismiss) { Text("Fechar") } },
)

@Composable
fun ThemeDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val cur by vm.theme.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tema de cor") },
        text = {
            Column {
                APP_THEMES.forEach { (key, label, hue) ->
                    Row(Modifier.fillMaxWidth().clickable { vm.setTheme(key) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(cur == key, { vm.setTheme(key) })
                        Box(Modifier.size(22.dp).clip(CircleShape).then(
                            if (hue != null) Modifier.background(accentFor(hue))
                            else Modifier.background(androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color(0xFFE57373), Color(0xFFFFD54F), Color(0xFF81C784), Color(0xFF64B5F6), Color(0xFFBA68C8), Color(0xFFE57373))))
                        ))
                        Spacer(Modifier.width(10.dp))
                        Text(label)
                    }
                }
                Text("Vale também no site, na sua conta.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Pronto") } },
    )
}

/** Editar nome e foto do perfil. */
@Composable
fun ProfileDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lib by vm.library.collectAsState()
    val user = lib?.user
    var name by remember { mutableStateOf(user?.nome.orEmpty()) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photo = it ?: photo }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Perfil") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.clickable { pick.launch("image/*") }) {
                    if (photo != null) coil.compose.AsyncImage(photo, null, Modifier.size(96.dp).clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    else Cover(user?.avatar, 96.dp, 48.dp)
                    Box(Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PhotoCamera, "Trocar foto", Modifier.size(18.dp), tint = Color.White)
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("@${user?.username}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton({
                busy = true
                scope.launch {
                    try {
                        val form = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("full_name", name.trim())
                        photo?.let { u ->
                            val bytes = ctx.contentResolver.openInputStream(u)?.use { it.readBytes() }
                            if (bytes != null) form.addFormDataPart("avatar", "foto.jpg", bytes.toRequestBody((ctx.contentResolver.getType(u) ?: "image/jpeg").toMediaType()))
                        }
                        vm.api.postForm("update_profile", form.build())
                        vm.message.value = "Perfil atualizado."
                        vm.refresh(); onDismiss()
                    } catch (e: ApiException) { vm.message.value = e.message }
                    busy = false
                }
            }, enabled = !busy && name.isNotBlank()) { Text("Salvar") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

/** Diagnóstico de reprodução: mostra o que aconteceu com o player (pausas, erros, rede). */
@Composable
fun DiagnosticsScreen(vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val ctx = LocalContext.current
    val log by vm.diag.collectAsState()
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale("pt", "BR")) }
    Column {
        PageHeader("Diagnóstico", onBack = onBack) {
            IconButton({
                val text = log.joinToString("\n") { "${fmt.format(Date(it.first))}  ${it.second}" }
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Diagnóstico", text))
                vm.message.value = "Registro copiado."
            }) { Icon(Icons.Rounded.ContentCopy, "Copiar") }
            IconButton({ vm.diag.value = emptyList() }) { Icon(Icons.Rounded.DeleteSweep, "Limpar") }
        }
        Text("Mostra por que a música parou: outro app usou o áudio, fone desconectado, falha de rede, fim do tempo de oração…",
            Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        val ignoring = pm.isIgnoringBatteryOptimizations(ctx.packageName)
        Card(Modifier.padding(16.dp), colors = CardDefaults.cardColors(containerColor = Surface1)) {
            Column(Modifier.padding(14.dp)) {
                Text(if (ignoring) "✓ Economia de bateria liberada para o app" else "⚠ O Android pode pausar o app para economizar bateria",
                    fontWeight = FontWeight.SemiBold, color = if (ignoring) Gold else MaterialTheme.colorScheme.error)
                if (!ignoring) {
                    Text("Se a música para com a tela desligada, libere o Louvor Player da economia de bateria.", style = MaterialTheme.typography.bodySmall)
                    TextButton({
                        runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    }) { Text("Abrir configuração de bateria") }
                }
            }
        }
        if (log.isEmpty()) EmptyText("Nada registrado ainda. Toque uma música e volte aqui se ela parar sozinha.")
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            items(log) { (time, ev) ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(fmt.format(Date(time)), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(ev, fontSize = 13.sp, color = if (ev.startsWith("Erro")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** Modo Carro: botões grandes, tela sempre acesa. */
@Composable
fun CarModeScreen(vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val now by vm.player.state.collectAsState()
    val lib by vm.library.collectAsState()
    val t = remember(now.trackId, lib) { now.trackId?.let { vm.repo.track(it) } }
    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Modo Carro", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = Gold, fontWeight = FontWeight.Bold)
            FilledTonalButton(onBack, Modifier.height(56.dp)) { Icon(Icons.Rounded.Close, null); Spacer(Modifier.width(6.dp)); Text("Sair", fontSize = 18.sp) }
        }
        Spacer(Modifier.weight(1f))
        Cover(t?.artwork, 200.dp, 16.dp)
        Spacer(Modifier.height(16.dp))
        Text(t?.titulo ?: "Nada tocando", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(t?.artista ?: "", fontSize = 20.sp, color = Color.White.copy(alpha = .7f), textAlign = TextAlign.Center, maxLines = 1)
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            BigBtn(Icons.Rounded.SkipPrevious, "Anterior", 96.dp) { vm.player.previous() }
            BigBtn(if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.isPlaying) "Pausar" else "Tocar", 130.dp, Gold) {
                if (now.trackId == null) vm.shuffleAll() else vm.player.toggle()
            }
            BigBtn(Icons.Rounded.SkipNext, "Próxima", 96.dp) { vm.player.next() }
        }
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button({ vm.shuffleAll() }, Modifier.weight(1f).height(72.dp)) { Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(8.dp)); Text("Aleatório", fontSize = 18.sp) }
            Button({ val f = vm.repo.favorites(); if (f.isNotEmpty()) vm.play(f, 0, "fav", shuffle = true) }, Modifier.weight(1f).height(72.dp)) {
                Icon(Icons.Rounded.Favorite, null); Spacer(Modifier.width(8.dp)); Text("Favoritas", fontSize = 18.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Dica: no Android Auto, o Louvor Player aparece na lista de apps de música.", color = Color.White.copy(alpha = .5f), style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center)
    }
}

@Composable
private fun BigBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, size: androidx.compose.ui.unit.Dp, bg: Color = Color(0xFF2A2236), onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(size * 0.55f), tint = if (bg == Gold) Color.Black else Color.White)
    }
}

@Serializable
data class YtJob(val job_id: String, val url: String = "", val status: String = "", val percent: Int = 0, val title: String? = null,
                 val artist: String? = null, val track_id: Int? = null, val error: String? = null, val stale: Boolean = false)

/** Importar do YouTube: cola os links, o servidor baixa com capa, título e artista. */
@Composable
fun YouTubeScreen(vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    val lib by vm.library.collectAsState()
    var text by remember { mutableStateOf("") }
    var catId by remember { mutableStateOf<Int?>(null) }
    var plId by remember { mutableStateOf<String?>(null) }
    var jobs by remember { mutableStateOf<List<YtJob>>(emptyList()) }
    var sending by remember { mutableStateOf(false) }
    var catOpen by remember { mutableStateOf(false) }
    var plOpen by remember { mutableStateOf(false) }
    val active = setOf("queued", "downloading", "converting")
    LaunchedEffect(Unit) {
        var hadActive = false
        while (true) {
            runCatching { jobs = vm.api.decode(vm.api.get("youtube_jobs")) }
            val isActive = jobs.any { it.status in active && !it.stale }
            if (hadActive && !isActive) vm.refresh()
            hadActive = isActive
            delay(if (isActive) 2500 else 8000)
        }
    }
    val urls = text.split(Regex("\\s+")).filter { it.contains("youtu") }
    Column {
        PageHeader("Importar do YouTube", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Cole um ou mais links (até 20). O servidor baixa o áudio com capa, título e artista automáticos.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 110.dp), label = { Text("Links do YouTube") },
                    placeholder = { Text("https://youtu.be/…\nhttps://www.youtube.com/watch?v=…") })
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton({ catOpen = true }, Modifier.fillMaxWidth()) {
                            Text("Categoria: " + (lib?.categories?.firstOrNull { it.id == catId }?.name ?: "Automática"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(catOpen, { catOpen = false }) {
                            DropdownMenuItem({ Text("Automática") }, { catId = null; catOpen = false })
                            lib?.categories.orEmpty().forEach { c -> DropdownMenuItem({ Text(c.name) }, { catId = c.id; catOpen = false }) }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton({ plOpen = true }, Modifier.fillMaxWidth()) {
                            Text("Playlist: " + (lib?.playlists?.firstOrNull { it.key == plId }?.name ?: "Nenhuma"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        DropdownMenu(plOpen, { plOpen = false }) {
                            DropdownMenuItem({ Text("Nenhuma") }, { plId = null; plOpen = false })
                            lib?.playlists.orEmpty().filter { !it.is_smart }.forEach { p -> DropdownMenuItem({ Text(p.name) }, { plId = p.key; plOpen = false }) }
                        }
                    }
                }
            }
            item {
                Button({
                    sending = true
                    scope.launch {
                        try {
                            vm.api.post("youtube_import", buildJsonObject {
                                put("urls", JsonArray(urls.take(20).map { JsonPrimitive(it) }))
                                catId?.let { put("category_id", it) }
                                plId?.toIntOrNull()?.let { put("playlist_id", it) }
                            })
                            vm.message.value = if (urls.size > 1) "${urls.size} importações iniciadas." else "Importação iniciada."
                            text = ""
                            jobs = vm.api.decode(vm.api.get("youtube_jobs"))
                        } catch (e: ApiException) { vm.message.value = e.message }
                        sending = false
                    }
                }, Modifier.fillMaxWidth().height(50.dp), enabled = urls.isNotEmpty() && !sending) {
                    Icon(Icons.Rounded.CloudDownload, null); Spacer(Modifier.width(8.dp))
                    Text(if (urls.size > 1) "Importar ${urls.size} links" else "Importar")
                }
            }
            if (jobs.isNotEmpty()) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Importações", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    TextButton({ vm.act { vm.api.post("youtube_jobs_clear"); jobs = vm.api.decode(vm.api.get("youtube_jobs")) } }) { Text("Limpar histórico") }
                }
            }
            items(jobs, key = { it.job_id }) { j ->
                Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val (ic, tint) = when {
                                j.status == "complete" -> Icons.Rounded.CheckCircle to Gold
                                j.status == "error" || j.stale -> Icons.Rounded.Error to MaterialTheme.colorScheme.error
                                else -> Icons.Rounded.CloudDownload to MaterialTheme.colorScheme.primary
                            }
                            Icon(ic, null, tint = tint)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(j.title ?: j.url, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                Text(when {
                                    j.status == "complete" -> "Pronta" + (j.artist?.let { " • $it" } ?: "")
                                    j.status == "error" -> j.error ?: "Falhou"
                                    j.stale -> "Parou de responder"
                                    j.status == "queued" -> "Na fila…"
                                    j.status == "converting" -> "Convertendo…"
                                    else -> "Baixando ${j.percent}%"
                                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                            if (j.status == "complete" && j.track_id != null) IconButton({
                                vm.repo.track(j.track_id)?.let { vm.play(listOf(it), 0, "app") }
                            }) { Icon(Icons.Rounded.PlayArrow, "Tocar") }
                            if (j.status !in active || j.stale) IconButton({
                                vm.act { vm.api.post("youtube_job_delete", buildJsonObject { put("job_id", j.job_id) }); jobs = jobs - j }
                            }) { Icon(Icons.Rounded.Close, "Remover do histórico") }
                        }
                        if (j.status in active && !j.stale) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(progress = { j.percent / 100f }, Modifier.fillMaxWidth(), color = Gold)
                        }
                    }
                }
            }
        }
    }
}

/** Categorias (administrador): criar, renomear e excluir. */
@Composable
fun CategoriesScreen(vm: AppViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val lib by vm.library.collectAsState()
    var dialog by remember { mutableStateOf<Pair<String, br.com.borgestecnologias.louvorplayer.data.Category?>?>(null) }
    fun manage(op: String, id: Int?, name: String?, ok: String) = vm.act(ok) {
        vm.api.post("categories_manage", buildJsonObject { put("op", op); id?.let { put("category_id", it) }; name?.let { put("name", it) } })
        vm.repo.refresh()
    }
    Column {
        PageHeader("Categorias", onBack = onBack) { IconButton({ dialog = "create" to null }) { Icon(Icons.Rounded.Add, "Nova categoria") } }
        LazyColumn(Modifier.fillMaxSize()) {
            items(lib?.categories.orEmpty(), key = { it.id }) { c ->
                ListItem(
                    headlineContent = { Text(c.name) },
                    supportingContent = { Text("${c.track_count} músicas") },
                    trailingContent = {
                        Row {
                            IconButton({ dialog = "rename" to c }) { Icon(Icons.Rounded.Edit, "Renomear") }
                            if (c.name != "Indefinida") IconButton({ dialog = "delete" to c }) { Icon(Icons.Rounded.Delete, "Excluir") }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
        }
    }
    when (dialog?.first) {
        "create" -> NameDialog("Nova categoria", "", "Criar", placeholder = "Ex.: Hinos", onDismiss = { dialog = null }) { manage("create", null, it, "Categoria criada."); dialog = null }
        "rename" -> dialog?.second?.let { c -> NameDialog("Renomear categoria", c.name, "Salvar", onDismiss = { dialog = null }) { manage("rename", c.id, it, "Categoria renomeada."); dialog = null } }
        "delete" -> dialog?.second?.let { c ->
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Excluir \"${c.name}\"?") },
                text = { Text("As ${c.track_count} músicas dela vão para \"Indefinida\".") },
                confirmButton = { TextButton({ manage("delete", c.id, null, "Categoria excluída."); dialog = null }) { Text("Excluir", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton({ dialog = null }) { Text("Cancelar") } })
        }
    }
}
