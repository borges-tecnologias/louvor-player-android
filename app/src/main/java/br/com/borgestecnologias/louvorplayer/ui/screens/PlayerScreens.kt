package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Bg
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface2
import kotlinx.coroutines.delay

/** Posição atual, atualizada a cada meio segundo enquanto a tela está visível. */
@Composable
private fun rememberProgress(vm: AppViewModel): Pair<Long, Long> {
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) { pos = vm.player.position; dur = vm.player.duration; delay(500) }
    }
    return pos to dur
}

@Composable
fun MiniPlayer(vm: AppViewModel, onOpen: () -> Unit) {
    val now by vm.player.state.collectAsState()
    if (now.trackId == null) return
    val (pos, dur) = rememberProgress(vm)
    Column(Modifier.background(Surface1).clickable(onClick = onOpen)) {
        LinearProgressIndicator(
            progress = { if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().height(2.dp), color = Gold, trackColor = Surface2,
        )
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(now.artwork, 44.dp, 6.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(now.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Text(now.error ?: now.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    color = if (now.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton({ vm.player.previous() }) { Icon(Icons.Rounded.SkipPrevious, "Anterior") }
            PlayButton(now.isPlaying, now.buffering, 44) { vm.player.toggle() }
            IconButton({ vm.player.next() }, enabled = now.hasNext) { Icon(Icons.Rounded.SkipNext, "Próxima") }
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, buffering: Boolean, size: Int, onClick: () -> Unit) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Gold).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (buffering && !playing) CircularProgressIndicator(Modifier.size((size / 2).dp), strokeWidth = 2.dp, color = Bg)
        else Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pausar" else "Tocar",
            tint = Bg, modifier = Modifier.size((size * 0.6).dp))
    }
}

/** Tela cheia do player, com letra. */
@Composable
fun FullPlayer(vm: AppViewModel, onClose: () -> Unit) {
    val now by vm.player.state.collectAsState()
    val lib by vm.library.collectAsState()
    val track = remember(now.trackId, lib) { now.trackId?.let { vm.repo.track(it) } }
    val (pos, dur) = rememberProgress(vm)
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var lyrics by remember(now.trackId) { mutableStateOf<String?>(null) }
    LaunchedEffect(now.trackId, showLyrics) {
        val id = now.trackId
        if (showLyrics && id != null && lyrics == null) lyrics = runCatching { vm.lyrics(id) }.getOrElse { "Não foi possível carregar a letra." }
    }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var menu by remember { mutableStateOf(false) }
    if (menu && track != null) TrackMenu(vm, track) { menu = false }
    var queueOpen by remember { mutableStateOf(false) }
    if (queueOpen) QueueSheet(vm) { queueOpen = false }

    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Surface2, Bg))).systemBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Fechar", Modifier.size(32.dp)) }
            Text("Tocando agora", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            IconButton({ showLyrics = !showLyrics }, enabled = track?.tem_letra != false) {
                Icon(Icons.Rounded.Lyrics, if (showLyrics) "Mostrar capa" else "Mostrar letra", tint = if (showLyrics) Gold else MaterialTheme.colorScheme.onSurface)
            }
            if (showLyrics && track?.tem_letra == true) IconButton({ vm.shareFor.value = track }) { Icon(Icons.Rounded.Share, "Compartilhar trecho da letra") }
            IconButton({ menu = true }, enabled = track != null) { Icon(Icons.Rounded.MoreVert, "Mais opções") }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (showLyrics) {
                Text(
                    lyrics ?: "Carregando a letra…",
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                    fontSize = 20.sp, lineHeight = 30.sp, textAlign = TextAlign.Center,
                )
            } else {
                BoxWithConstraints(contentAlignment = Alignment.Center) {
                    Cover(now.artwork, minOf(maxWidth, maxHeight), 16.dp)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(now.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(now.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            track?.let { t ->
                IconButton({ vm.toggleFavorite(t) }) {
                    Icon(if (t.favorita) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (t.favorita) "Remover das favoritas" else "Favoritar",
                        tint = if (t.favorita) Gold else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        now.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Slider(
            value = dragging ?: if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f,
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { vm.player.seekTo((it * dur).toLong()) }; dragging = null },
            enabled = dur > 0,
            colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold),
        )
        Row(Modifier.fillMaxWidth()) {
            Text(msToClock(dragging?.let { (it * dur).toLong() } ?: pos), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Text(msToClock(dur), style = MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ vm.player.toggleShuffle() }) {
                Icon(Icons.Rounded.Shuffle, "Aleatório", tint = if (now.shuffle) Gold else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton({ vm.player.previous() }, Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Anterior", Modifier.size(40.dp)) }
            PlayButton(now.isPlaying, now.buffering, 72) { vm.player.toggle() }
            IconButton({ vm.player.next() }, Modifier.size(56.dp), enabled = now.hasNext) { Icon(Icons.Rounded.SkipNext, "Próxima", Modifier.size(40.dp)) }
            IconButton({ vm.player.cycleRepeat() }) {
                Icon(if (now.repeat == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    when (now.repeat) { Player.REPEAT_MODE_ALL -> "Repetir todas"; Player.REPEAT_MODE_ONE -> "Repetir uma"; else -> "Repetir desligado" },
                    tint = if (now.repeat != Player.REPEAT_MODE_OFF) Gold else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton({ queueOpen = true }) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null); Spacer(Modifier.width(6.dp)); Text("Fila") }
            TextButton({ track?.let { vm.openWorship(it) } }, enabled = track != null) { Icon(Icons.Rounded.Fullscreen, null); Spacer(Modifier.width(6.dp)); Text("Modo Culto") }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** Fila de reprodução: toque para pular para a música, ✕ para tirar da fila. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(vm: AppViewModel, onDismiss: () -> Unit) {
    val now by vm.player.state.collectAsState()
    val q = remember(now) { vm.player.queue() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text("Fila de reprodução", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(if (q.size <= 1) "Nada depois desta música." else "${q.size - 1} a seguir" + if (now.shuffle) " • aleatório" else "",
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
            items(q.size) { n ->
                val (index, item) = q[n]
                val current = n == 0
                Row(Modifier.fillMaxWidth().clickable(enabled = !current) { vm.player.jumpTo(index) }.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Cover(item.mediaMetadata.artworkUri?.toString(), 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.mediaMetadata.title?.toString().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.SemiBold, color = if (current) Gold else MaterialTheme.colorScheme.onSurface)
                        Text(if (current) "Tocando agora" else item.mediaMetadata.artist?.toString().orEmpty(), maxLines = 1,
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (current) EqualizerBars(now.isPlaying, modifier = Modifier.padding(horizontal = 10.dp))
                    else IconButton({ vm.player.removeAt(index) }) { Icon(Icons.Rounded.Close, "Tirar da fila") }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(12.dp))
    }
}
