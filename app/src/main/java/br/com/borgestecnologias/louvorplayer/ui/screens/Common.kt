package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface2
import coil.compose.AsyncImage

/** Barrinhas de "tocando agora": sobem e descem enquanto toca; paradas quando pausado. */
@Composable
fun EqualizerBars(playing: Boolean, color: androidx.compose.ui.graphics.Color = Gold, height: Dp = 18.dp, modifier: Modifier = Modifier) {
    val anim = androidx.compose.animation.core.rememberInfiniteTransition(label = "eq")
    val specs = listOf(520, 380, 610, 450)
    val levels = specs.mapIndexed { i, ms ->
        if (playing) anim.animateFloat(
            initialValue = 0.25f, targetValue = 1f, label = "bar$i",
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(ms, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                androidx.compose.animation.core.RepeatMode.Reverse,
                initialStartOffset = androidx.compose.animation.core.StartOffset(i * 130),
            ),
        ).value else listOf(0.45f, 0.8f, 0.55f, 0.35f)[i]
    }
    Row(modifier.height(height), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        levels.forEach { l -> Box(Modifier.width(3.dp).fillMaxHeight(l).clip(RoundedCornerShape(2.dp)).background(color)) }
    }
}

@Composable
fun Cover(url: String?, size: Dp, radius: Dp = 8.dp) {
    AsyncImage(
        model = br.com.borgestecnologias.louvorplayer.data.OfflineStore.current?.localCover(url) ?: url, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(size).clip(RoundedCornerShape(radius)).background(Surface2),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(t: Track, current: Boolean, playing: Boolean, saved: Boolean, onClick: () -> Unit, onFavorite: () -> Unit, onMenu: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onMenu).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(t.artwork, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.titulo, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                color = if (current) Gold else MaterialTheme.colorScheme.onSurface)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (saved) Icon(Icons.Rounded.DownloadDone, "Salva no aparelho", Modifier.size(14.dp).padding(end = 2.dp), tint = Gold)
                Text(listOfNotNull(t.artista.ifBlank { null }, duration(t.duracao)).joinToString(" • "),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (current) EqualizerBars(playing, modifier = Modifier.padding(horizontal = 8.dp))
        IconButton(onFavorite) {
            Icon(if (t.favorita) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (t.favorita) "Remover das favoritas" else "Favoritar",
                tint = if (t.favorita) Gold else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onMenu) { Icon(Icons.Rounded.MoreVert, "Mais opções", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

fun duration(sec: Double): String? {
    if (sec <= 0) return null
    val s = sec.toInt()
    return "%d:%02d".format(s / 60, s % 60)
}

fun msToClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun EmptyText(text: String) {
    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
