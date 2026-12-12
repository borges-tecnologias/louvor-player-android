package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import kotlinx.coroutines.delay

/**
 * Modo Culto: letra em tela cheia para projetar/cantar junto. Rolagem automática pelo progresso da música
 * (descontando introdução e final silenciosos), tela sempre acesa e controles discretos.
 */
@Composable
fun WorshipScreen(vm: AppViewModel, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val now by vm.player.state.collectAsState()
    val lib by vm.library.collectAsState()
    val t = remember(now.trackId, lib) { now.trackId?.let { vm.repo.track(it) } }
    var lyrics by remember(t?.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(t?.id) {
        val id = t?.id ?: return@LaunchedEffect
        lyrics = if (t.tem_letra) runCatching { vm.lyrics(id) }.getOrElse { "Não foi possível carregar a letra." } else ""
    }
    var size by remember { mutableIntStateOf(vm.prefs.worshipSize) }
    var auto by remember { mutableStateOf(true) }
    var userUntil by remember { mutableLongStateOf(0L) }
    var showUi by remember { mutableStateOf(true) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scroll = rememberScrollState()
    var progress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(scroll.isScrollInProgress) { if (scroll.isScrollInProgress) userUntil = System.currentTimeMillis() + 6000 }
    LaunchedEffect(t?.id) { scroll.scrollTo(0) }
    // Acompanha a música
    LaunchedEffect(t?.id, auto) {
        while (true) {
            delay(200)
            val tr = t ?: continue
            val dur = tr.duracao.takeIf { it > 0 } ?: (vm.player.duration / 1000.0)
            if (dur <= 0) continue
            val offset = if (vm.prefs.skipSilence && (tr.intro_end ?: 0.0) in 0.5..30.0) tr.intro_end!! else 0.0
            val time = vm.player.position / 1000.0 + offset
            progress = (time / dur).toFloat().coerceIn(0f, 1f)
            if (showUi && System.currentTimeMillis() - lastTouch > 3500) showUi = false
            if (!auto || System.currentTimeMillis() < userUntil || scroll.maxValue <= 0) continue
            val start = (tr.intro_end ?: 0.0) + minOf(12.0, dur * 0.06)
            val outro = tr.outro_start
            val end = (if (outro != null && outro > dur * 0.5) outro else dur) - minOf(10.0, dur * 0.05)
            val pct = ((time - start) / maxOf(1.0, end - start)).coerceIn(0.0, 1.0)
            val target = (pct * scroll.maxValue).toInt()
            val delta = target - scroll.value
            if (kotlin.math.abs(delta) > 2) scroll.scrollTo(scroll.value + (delta * 0.25f).toInt())
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
        detectTapGestures { showUi = true; lastTouch = System.currentTimeMillis() }
    }) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 90.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val text = lyrics
            when {
                text == null -> CircularProgressIndicator(Modifier.padding(40.dp))
                text.isBlank() -> {
                    Text("Esta música ainda não tem letra cadastrada.", color = Color.White.copy(alpha = .6f), fontSize = (size * 0.6).sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Text(t?.titulo ?: "", color = Color.White, fontSize = size.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                }
                else -> text.replace("\r", "").split(Regex("\n{2,}")).forEach { stanza ->
                    Text(stanza.trim(), color = Color.White, fontSize = size.sp, lineHeight = (size * 1.35).sp, textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = (size * 0.9).dp))
                }
            }
            Spacer(Modifier.height(240.dp))
        }
        // Barra de progresso fina no rodapé
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(progress).height(3.dp).background(Gold))

        if (showUi) {
            Row(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = .92f)).statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Rounded.Close, "Fechar", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(t?.titulo ?: "", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${t?.artista ?: ""} • Modo Culto", color = Color.White.copy(alpha = .6f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                IconButton({ size = (size - 4).coerceAtLeast(18); vm.prefs.worshipSize = size; lastTouch = System.currentTimeMillis() }) {
                    Icon(Icons.Rounded.TextDecrease, "Diminuir letra", tint = Color.White)
                }
                IconButton({ size = (size + 4).coerceAtMost(80); vm.prefs.worshipSize = size; lastTouch = System.currentTimeMillis() }) {
                    Icon(Icons.Rounded.TextIncrease, "Aumentar letra", tint = Color.White)
                }
                if (t?.tem_letra == true) IconButton({ vm.shareFor.value = t }) { Icon(Icons.Rounded.Share, "Compartilhar trecho", tint = Color.White) }
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .92f)).navigationBarsPadding().padding(10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                FilterChip(auto, { auto = !auto; userUntil = 0; lastTouch = System.currentTimeMillis() }, { Text("Rolagem automática") },
                    leadingIcon = { Icon(Icons.Rounded.SwapVert, null, Modifier.size(18.dp)) })
                IconButton({ vm.player.previous(); lastTouch = System.currentTimeMillis() }) { Icon(Icons.Rounded.SkipPrevious, "Anterior", tint = Color.White, modifier = Modifier.size(34.dp)) }
                FilledIconButton({ vm.player.toggle(); lastTouch = System.currentTimeMillis() }, Modifier.size(54.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Gold)) {
                    Icon(if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.isPlaying) "Pausar" else "Tocar", tint = Color.Black, modifier = Modifier.size(32.dp))
                }
                IconButton({ vm.player.next(); lastTouch = System.currentTimeMillis() }) { Icon(Icons.Rounded.SkipNext, "Próxima", tint = Color.White, modifier = Modifier.size(34.dp)) }
            }
        }
    }
}
