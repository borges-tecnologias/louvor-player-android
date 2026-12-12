package br.com.borgestecnologias.louvorplayer.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.data.ApiException
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import kotlinx.coroutines.launch

private enum class UpState { WAITING, SENDING, DONE, PENDING_APPROVAL, ERROR }

private class UpItem(val uri: Uri, val name: String, val size: Long, title: String, artist: String) {
    var title by mutableStateOf(title)
    var artist by mutableStateOf(artist)
    var state by mutableStateOf(UpState.WAITING)
    var progress by mutableFloatStateOf(0f)
    var message by mutableStateOf<String?>(null)
}

/** Enviar músicas do celular (upload_track). Título e artista vêm do nome "Artista - Título.mp3". */
@Composable
fun UploadScreen(vm: AppViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lib by vm.library.collectAsState()
    val items = remember { mutableStateListOf<UpItem>() }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var sending by remember { mutableStateOf(false) }
    var catOpen by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        for (uri in uris) {
            if (items.any { it.uri == uri }) continue
            var name = "musica.mp3"; var size = -1L
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) { name = c.getString(0) ?: name; size = if (c.isNull(1)) -1 else c.getLong(1) }
            }
            val base = name.substringBeforeLast('.')
            val (artist, title) = if (" - " in base) base.substringBefore(" - ").trim() to base.substringAfter(" - ").trim() else "" to base
            items += UpItem(uri, name, size, title, artist)
        }
    }

    Column {
        PageHeader("Enviar músicas", onBack = if (sending) null else onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Escolha arquivos de áudio do celular (MP3, M4A, WAV…). Dica: arquivos com nome \"Artista - Título\" já vêm preenchidos." +
                    if (lib?.user?.is_admin == true) "" else " As músicas enviadas ficam visíveis para todos depois da aprovação do administrador.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton({ pick.launch("audio/*") }, enabled = !sending) {
                        Icon(Icons.Rounded.LibraryAdd, null); Spacer(Modifier.width(6.dp)); Text("Escolher músicas")
                    }
                    Box {
                        val cats = lib?.categories.orEmpty()
                        TextButton({ catOpen = true }, enabled = !sending) {
                            Icon(Icons.Rounded.Category, null); Spacer(Modifier.width(6.dp))
                            Text(cats.firstOrNull { it.id == categoryId }?.name ?: "Sem categoria")
                        }
                        DropdownMenu(catOpen, { catOpen = false }) {
                            DropdownMenuItem({ Text("Sem categoria") }, { categoryId = null; catOpen = false })
                            cats.forEach { c -> DropdownMenuItem({ Text(c.name) }, { categoryId = c.id; catOpen = false }) }
                        }
                    }
                }
            }
            if (items.isEmpty()) item { EmptyText("Nenhuma música escolhida.") }
            itemsIndexed(items, key = { _, it -> it.uri.toString() }) { _, it ->
                Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(when (it.state) {
                                UpState.DONE, UpState.PENDING_APPROVAL -> Icons.Rounded.CheckCircle
                                UpState.ERROR -> Icons.Rounded.Error
                                else -> Icons.Rounded.AudioFile
                            }, null, tint = when (it.state) {
                                UpState.DONE, UpState.PENDING_APPROVAL -> Gold
                                UpState.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            })
                            Spacer(Modifier.width(8.dp))
                            Text(it.name + if (it.size > 0) " • " + Formatter.formatShortFileSize(context, it.size) else "",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (it.state == UpState.WAITING && !sending) IconButton({ items.remove(it) }) { Icon(Icons.Rounded.Close, "Tirar da lista") }
                        }
                        val editable = !sending && (it.state == UpState.WAITING || it.state == UpState.ERROR)
                        OutlinedTextField(it.title, { v -> it.title = v }, label = { Text("Título") }, singleLine = true, enabled = editable, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(it.artist, { v -> it.artist = v }, label = { Text("Artista") }, singleLine = true, enabled = editable, modifier = Modifier.fillMaxWidth())
                        when (it.state) {
                            UpState.SENDING -> {
                                LinearProgressIndicator(progress = { it.progress }, Modifier.fillMaxWidth(), color = Gold)
                                Text(if (it.progress >= 1f) "Processando no servidor…" else "Enviando ${(it.progress * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                            }
                            UpState.DONE -> Text("Enviada!", color = Gold, fontWeight = FontWeight.SemiBold)
                            UpState.PENDING_APPROVAL -> Text("Enviada! Aguardando aprovação do administrador.", color = Gold)
                            UpState.ERROR -> Text(it.message ?: "Falha no envio.", color = MaterialTheme.colorScheme.error)
                            UpState.WAITING -> {}
                        }
                    }
                }
            }
        }
        val todo = items.count { it.state == UpState.WAITING || it.state == UpState.ERROR }
        Button(
            onClick = {
                sending = true
                scope.launch {
                    var ok = 0
                    for (it in items.filter { x -> x.state == UpState.WAITING || x.state == UpState.ERROR }) {
                        it.state = UpState.SENDING; it.progress = 0f; it.message = null
                        try {
                            val t = vm.upload(it.uri, it.name, it.size, it.title, it.artist, categoryId) { p -> it.progress = p }
                            it.state = if (t.visibilidade == 1) UpState.DONE else UpState.PENDING_APPROVAL
                            ok++
                        } catch (e: ApiException) {
                            it.state = UpState.ERROR; it.message = e.message
                        } catch (e: Exception) {
                            it.state = UpState.ERROR; it.message = "Falha no envio: ${e.message}"
                        }
                    }
                    sending = false
                    if (ok > 0) { vm.refresh(); vm.message.value = "$ok música(s) enviada(s)." }
                }
            },
            enabled = !sending && todo > 0,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(50.dp),
        ) {
            if (sending) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Enviando… não feche o app") }
            else Text(if (todo > 0) "Enviar $todo música(s)" else "Escolha as músicas")
        }
    }
}
