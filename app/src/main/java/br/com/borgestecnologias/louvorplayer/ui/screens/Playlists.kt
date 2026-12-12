package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel

/** Escolher a playlist para adicionar músicas (ou criar uma nova com elas). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPicker(vm: AppViewModel, trackIds: List<Int>, onDismiss: () -> Unit) {
    val lib by vm.library.collectAsState()
    val own = lib?.playlists.orEmpty().filter { !it.is_smart }
    var creating by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text("Adicionar a uma playlist", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(if (trackIds.size == 1) "1 música selecionada" else "${trackIds.size} músicas selecionadas",
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        ListItem(
            headlineContent = { Text("Nova playlist", fontWeight = FontWeight.SemiBold) },
            leadingContent = { Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary) },
            modifier = Modifier.clickable { creating = true },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
        )
        own.forEach { p ->
            ListItem(
                headlineContent = { Text(p.name) },
                supportingContent = { Text("${p.track_count} músicas") },
                leadingContent = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                modifier = Modifier.clickable { vm.addToPlaylist(p.key, p.name, trackIds); onDismiss() },
                colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
    if (creating) NameDialog("Nova playlist", "", "Criar", onDismiss = { creating = false }) { name ->
        vm.createPlaylist(name, trackIds) { onDismiss() }; creating = false
    }
}

/** Pede um nome (nova playlist, renomear, nova categoria…). */
@Composable
fun NameDialog(title: String, initial: String, ok: String, label: String = "Nome", placeholder: String = "Ex.: Culto de domingo",
               onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text(label) }, placeholder = { Text(placeholder) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton({ onOk(name.trim()) }, enabled = name.isNotBlank()) { Text(ok) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}

/** Organizar a ordem das músicas de uma playlist (setas para subir e descer). */
@Composable
fun ReorderList(vm: AppViewModel, tracks: List<Track>, onDone: (List<Track>) -> Unit, onCancel: () -> Unit) {
    val items = remember(tracks) { tracks.toMutableStateList() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Use as setas para mudar a ordem.", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onCancel) { Text("Cancelar") }
            Button({ onDone(items.toList()) }) { Text("Salvar") }
        }
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(items, key = { _, t -> t.id }) { i, t ->
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", Modifier.width(28.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Cover(t.artwork, 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(t.artista, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton({ if (i > 0) { items.removeAt(i); items.add(i - 1, t) } }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Subir") }
                    IconButton({ if (i < items.size - 1) { items.removeAt(i); items.add(i + 1, t) } }, enabled = i < items.size - 1) {
                        Icon(Icons.Rounded.KeyboardArrowDown, "Descer")
                    }
                }
            }
        }
    }
}
