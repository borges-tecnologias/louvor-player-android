package br.com.borgestecnologias.louvorplayer.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold

/** Menu de uma música: tocar a seguir, fila, favoritar, offline e baixar o MP3. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackMenu(vm: AppViewModel, track: Track, playlistKey: String? = null, onDismiss: () -> Unit) {
    val lib by vm.library.collectAsState()
    val t = remember(lib, track.id) { vm.repo.track(track.id) ?: track }
    val saved by vm.offline.saved.collectAsState()
    val context = LocalContext.current
    var picker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (picker) { PlaylistPicker(vm, listOf(t.id)) { picker = false; onDismiss() }; return }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false; onDismiss() },
            title = { Text("Excluir música?") },
            text = { Text("\"${t.titulo}\" será apagada do servidor para todos os usuários. Isso não pode ser desfeito.") },
            confirmButton = { TextButton({ vm.deleteSong(t); confirmDelete = false; onDismiss() }) { Text("Excluir", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ confirmDelete = false; onDismiss() }) { Text("Cancelar") } },
        )
        return
    }
    // Android 8 e 9 precisam de permissão para gravar na pasta Downloads.
    val askStorage = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.downloadMp3(t) else vm.message.value = "Sem permissão para salvar em Downloads."
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(t.artwork, 56.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(t.titulo, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(t.artista, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        MenuItem(Icons.AutoMirrored.Rounded.QueueMusic, "Tocar a seguir") { vm.player.playNext(t); vm.message.value = "Toca a seguir: ${t.titulo}"; onDismiss() }
        MenuItem(Icons.AutoMirrored.Rounded.PlaylistAdd, "Adicionar à fila") { vm.player.addToQueue(t); vm.message.value = "Adicionada à fila."; onDismiss() }
        MenuItem(Icons.Rounded.LibraryAdd, "Adicionar a uma playlist") { picker = true }
        if (playlistKey != null && playlistKey.toIntOrNull() != null) MenuItem(Icons.Rounded.PlaylistRemove, "Remover desta playlist") {
            vm.removeFromPlaylist(playlistKey, listOf(t.id)); onDismiss()
        }
        MenuItem(if (t.favorita) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            if (t.favorita) "Remover das favoritas" else "Adicionar às favoritas", tint = if (t.favorita) Gold else null) { vm.toggleFavorite(t); onDismiss() }
        when {
            t.id in saved -> MenuItem(Icons.Rounded.DownloadDone, "Remover do offline", "Está salva no aparelho", tint = Gold) { vm.removeOffline(t); onDismiss() }
            vm.offline.isPending(t.id) -> MenuItem(Icons.Rounded.Downloading, "Baixando para o offline…", enabled = false) {}
            else -> MenuItem(Icons.Rounded.OfflinePin, "Manter offline", "Toca sem internet, dentro do app") { vm.saveOffline(listOf(t), "Esta música"); onDismiss() }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        MenuItem(Icons.Rounded.Lyrics, if (t.tem_letra) "Modo Culto (letra em tela cheia)" else "Modo Culto") { vm.openWorship(t); onDismiss() }
        if (t.tem_letra) MenuItem(Icons.Rounded.Share, "Compartilhar trecho da letra", "Imagem para WhatsApp, Instagram…") {
            vm.shareFor.value = t; onDismiss()
        }
        MenuItem(Icons.Rounded.Download, "Baixar MP3", "Salva o arquivo na pasta Downloads do celular") {
            val needs = Build.VERSION.SDK_INT < 29 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            if (needs) askStorage.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) else { vm.downloadMp3(t); onDismiss() }
        }
        MenuItem(Icons.Rounded.Edit, if (t.pode_editar || vm.isAdmin) "Editar informações, letra e capa" else "Playlists desta música") {
            vm.editFor.value = t; onDismiss()
        }
        if (vm.isAdmin) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            MenuItem(Icons.Rounded.Delete, "Excluir música", tint = MaterialTheme.colorScheme.error) { confirmDelete = true }
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
}

@Composable
private fun MenuItem(icon: ImageVector, title: String, sub: String? = null, tint: androidx.compose.ui.graphics.Color? = null,
                     enabled: Boolean = true, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = sub?.let { { Text(it) } },
        leadingContent = { Icon(icon, null, tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = Modifier.then(if (enabled) Modifier.clickableNoIndication(onClick) else Modifier),
        colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
    )
}

private fun Modifier.clickableNoIndication(onClick: () -> Unit) = this.clickable(onClick = onClick)
