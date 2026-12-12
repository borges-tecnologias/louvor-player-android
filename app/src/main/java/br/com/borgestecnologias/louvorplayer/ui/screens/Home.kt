package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.data.Category
import br.com.borgestecnologias.louvorplayer.data.Playlist
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.LocalTime

private val VERSES = listOf(
    "Cantai ao Senhor um cântico novo, porque ele tem feito maravilhas." to "Salmos 98:1",
    "Tudo quanto tem fôlego louve ao Senhor. Aleluia!" to "Salmos 150:6",
    "Orai sem cessar." to "1 Tessalonicenses 5:17",
    "Aquietai-vos e sabei que eu sou Deus." to "Salmos 46:10",
    "O Senhor é o meu pastor; nada me faltará." to "Salmos 23:1",
    "Entrai pelas portas dele com gratidão, e em seus átrios com louvor." to "Salmos 100:4",
    "Clama a mim, e responder-te-ei." to "Jeremias 33:3",
    "Louvarei ao Senhor em todo o tempo; o seu louvor estará continuamente na minha boca." to "Salmos 34:1",
    "Não andeis ansiosos de coisa alguma; em tudo, porém, sejam conhecidas diante de Deus as vossas petições." to "Filipenses 4:6",
    "Falando entre vós em salmos, e hinos, e cânticos espirituais, cantando e salmodiando ao Senhor no vosso coração." to "Efésios 5:19",
    "Deus é o nosso refúgio e fortaleza, socorro bem presente na angústia." to "Salmos 46:1",
    "Os que esperam no Senhor renovarão as suas forças." to "Isaías 40:31",
    "Achegue-se a Deus, e ele se achegará a vós." to "Tiago 4:8",
    "Tu és o meu Deus; de madrugada te buscarei." to "Salmos 63:1",
)

fun verseOfDay(): Pair<String, String> = VERSES[LocalDate.now().dayOfYear % VERSES.size]

fun greeting(): String { val h = LocalTime.now().hour; return if (h < 5) "Boa madrugada" else if (h < 12) "Bom dia" else if (h < 18) "Boa tarde" else "Boa noite" }

private val CAT_HUES = listOf(295f, 25f, 158f, 255f, 78f, 350f, 200f, 120f, 45f, 320f)
fun catHue(name: String) = CAT_HUES[name.sumOf { it.code } % CAT_HUES.size]
private fun catIcon(name: String): ImageVector = when (name) {
    "Harpa Cristã" -> Icons.Rounded.Album; "Instrumental" -> Icons.Rounded.GraphicEq; "Corinhos" -> Icons.Rounded.Groups
    "Play-back" -> Icons.Rounded.Mic; "Internacional" -> Icons.Rounded.Public; "Modernas" -> Icons.Rounded.AutoAwesome
    "Antigas" -> Icons.Rounded.History; else -> Icons.Rounded.MusicNote
}

/** Lista aberta a partir do Início. */
private sealed class HomePage {
    data object Fav : HomePage()
    data object Offline : HomePage()
    data class Smart(val key: String, val name: String) : HomePage()
    data class Pl(val p: Playlist) : HomePage()
    data class Cat(val c: Category) : HomePage()
}

@Composable
fun HomeScreen(vm: AppViewModel, openTab: (String) -> Unit) {
    val lib by vm.library.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val sleep by vm.prayer.remaining.collectAsState()
    val saved by vm.offline.saved.collectAsState()
    val progress by vm.offline.progress.collectAsState()
    val now by vm.player.state.collectAsState()
    var dialog by remember { mutableStateOf("") }
    var page by remember { mutableStateOf<HomePage?>(null) }
    val total = lib?.tracks?.size ?: 0

    page?.let { pg ->
        BackHandler { page = null }
        Column {
            when (pg) {
                HomePage.Fav -> { PageHeader("Favoritas", onBack = { page = null }); TrackList(vm, remember(lib) { vm.repo.favorites() }, "fav", "Nenhuma favorita ainda.") }
                HomePage.Offline -> { PageHeader("Baixadas (offline)", onBack = { page = null }); TrackList(vm, remember(lib, saved) { vm.repo.allSorted().filter { it.id in saved } }, "offline", "Nenhuma música salva.") }
                is HomePage.Cat -> { PageHeader(pg.c.name, onBack = { page = null }); TrackList(vm, remember(lib) { vm.repo.byCategory(pg.c.id) }, "cat:${pg.c.id}", "Nenhuma música.") }
                is HomePage.Smart, is HomePage.Pl -> {
                    val (key, name) = if (pg is HomePage.Smart) pg.key to pg.name else (pg as HomePage.Pl).p.key to pg.p.name
                    var list by remember(key) { mutableStateOf<List<Track>?>(null) }
                    LaunchedEffect(key) { list = runCatching { vm.repo.playlistTracks(key) }.getOrElse { vm.message.value = it.message; emptyList() } }
                    PageHeader(name, onBack = { page = null })
                    list?.let { TrackList(vm, it, "pl:$key", "Lista vazia.") } ?: Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
            }
        }
        return
    }

    val user = lib?.user
    val first = user?.nome?.substringBefore(' ').orEmpty()
    val (verse, ref) = remember { verseOfDay() }
    val recents = remember(lib, now.trackId) { vm.prefs.recents.mapNotNull { vm.repo.track(it) }.take(14) }
    val gems = remember(lib) {
        val day = LocalDate.now().toEpochDay()
        vm.repo.tracks.filter { it.play_count <= 3 }.sortedBy { ((it.id.toLong() * 2654435761L + day) % 1000) }.take(12)
    }
    val own = lib?.playlists.orEmpty().filter { !it.is_smart }
    val current = now.trackId?.let { vm.repo.track(it) }
    var stats by remember { mutableStateOf<Pair<Int, Int>?>(null) } // hoje, sequência
    val logged by vm.prayer.loggedTick.collectAsState()
    LaunchedEffect(logged, lib != null) {
        runCatching {
            val s = vm.api.get("prayer_stats", mapOf("goal" to vm.prefs.prayerGoal.toString())).jsonObject
            stats = s["today_minutes"]!!.jsonPrimitive.int to s["streak_days"]!!.jsonPrimitive.int
        }
    }

    Column {
        PageHeader("") {
            if (refreshing) CircularProgressIndicator(Modifier.size(20.dp).padding(end = 4.dp), strokeWidth = 2.dp)
            sleep?.let { Text(msToClock(it.toLong() * 1000), color = Gold, style = MaterialTheme.typography.labelLarge) }
            IconButton({ dialog = "prayer" }) {
                Icon(Icons.Rounded.SelfImprovement, "Tempo de oração", tint = if (sleep != null) Gold else MaterialTheme.colorScheme.onSurface)
            }
            IconButton({ dialog = if (saved.size >= total && total > 0) "alldone" else "offline" }) {
                val p = progress
                if (p != null) Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { if (p.total > 0) p.done.toFloat() / p.total else 0f }, Modifier.size(26.dp), color = Gold, strokeWidth = 3.dp)
                    Icon(Icons.Rounded.Download, "Baixando para o offline", Modifier.size(14.dp), tint = Gold)
                } else Icon(if (saved.size >= total && total > 0) Icons.Rounded.CloudDone else Icons.Rounded.CloudDownload, "Baixar todas para ouvir offline",
                    tint = if (saved.size >= total && total > 0) Gold else MaterialTheme.colorScheme.onSurface)
            }
            IconButton({ vm.refresh() }) { Icon(Icons.Rounded.Refresh, "Atualizar biblioteca") }
        }
        if (lib == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(greeting() + if (first.isNotEmpty()) ", $first" else "", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("“$verse”", style = MaterialTheme.typography.bodyLarge, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(ref, style = MaterialTheme.typography.labelMedium, color = Gold)
                }
            }
            // Atalhos
            item {
                val quick = buildList<Triple<ImageVector?, String, () -> Unit>> {
                    if (current != null) add(Triple(null, (if (now.isPlaying) "Tocando agora: " else "Continuar: ") + current.titulo) { if (!now.isPlaying) vm.player.toggle() })
                    add(Triple(Icons.Rounded.Favorite, "Favoritas • ${lib?.tracks?.count { it.favorita } ?: 0}") { page = HomePage.Fav })
                    add(Triple(Icons.Rounded.Shuffle, "Tocar tudo no aleatório") { vm.shuffleAll() })
                    add(Triple(Icons.Rounded.LocalFireDepartment, "Mais tocadas") { page = HomePage.Smart("most_played", "Mais Tocadas") })
                    add(Triple(Icons.Rounded.AutoAwesome, "Adicionadas recentemente") { page = HomePage.Smart("recently_added", "Adicionadas Recentemente") })
                    add(Triple(Icons.Rounded.SelfImprovement, if (sleep != null) "Tempo de oração: ${vm.prayer.label()}" else "Iniciar tempo de oração") { dialog = "prayer" })
                    if (saved.isNotEmpty()) add(Triple(Icons.Rounded.OfflinePin, "Offline • ${saved.size}") { page = HomePage.Offline })
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { (ic, label, onClick) ->
                                Row(Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(10.dp)).background(Surface1).clickable(onClick = onClick),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    if (ic == null) Cover(current?.artwork, 56.dp, 0.dp)
                                    else Box(Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = .25f)), contentAlignment = Alignment.Center) {
                                        Icon(ic, null, tint = if (ic == Icons.Rounded.Favorite) Gold else MaterialTheme.colorScheme.onSurface)
                                    }
                                    Text(label, Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            if (recents.isNotEmpty()) {
                item { Section("Ouvidas recentemente") }
                item { TileRow(recents) { i -> vm.play(recents, i, "app") } }
            }
            if (own.isNotEmpty()) {
                item { Section("Suas playlists", "Ver todas") { openTab("library") } }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(own, key = { it.key }) { p ->
                            Column(Modifier.width(130.dp).clickable { page = HomePage.Pl(p) }) {
                                Mosaic(p.preview_ids.mapNotNull { vm.repo.track(it) }, 130.dp)
                                Spacer(Modifier.height(6.dp))
                                Text(p.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${p.track_count} músicas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item { Section("Momento de oração", "Abrir") { openTab("prayer") } }
            item {
                Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface1).clickable { openTab("prayer") }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SelfImprovement, null, Modifier.size(40.dp), tint = Gold)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        val s = stats
                        Text(if (s != null) "Hoje: ${s.first} de ${vm.prefs.prayerGoal} min" else "Sua jornada de oração", fontWeight = FontWeight.Bold)
                        Text(if (s != null) (if (s.second > 0) "🔥 ${s.second} ${if (s.second == 1) "dia" else "dias seguidos"}" else "Comece hoje sua sequência") else "Tempo de oração, metas e Orar juntos",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton({ dialog = "prayer" }) { Text(if (sleep != null) vm.prayer.label() else "Orar") }
                }
            }
            if (gems.isNotEmpty()) {
                item { Section("Joias para redescobrir", "Tocar todas") { vm.play(gems, 0, "app") } }
                item { TileRow(gems) { i -> vm.play(gems, i, "app") } }
            }
            item { Section("Categorias") }
            item {
                val cats = lib?.categories.orEmpty().filter { it.track_count > 0 }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    cats.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { c ->
                                val h = catHue(c.name)
                                Box(Modifier.weight(1f).height(84.dp).clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(listOf(Color.hsl(h, .55f, .42f), Color.hsl((h + 30) % 360, .6f, .22f))))
                                    .clickable { page = HomePage.Cat(c) }.padding(12.dp)) {
                                    Column {
                                        Text(c.name, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text("${c.track_count} músicas", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = .8f))
                                    }
                                    Icon(catIcon(c.name), null, Modifier.align(Alignment.BottomEnd).size(34.dp), tint = Color.White.copy(alpha = .55f))
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    when (dialog) {
        "prayer" -> PrayerDialog(vm) { dialog = "" }
        "offline" -> {
            val p = progress
            AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Baixar todas para offline?") },
                text = {
                    Text(if (p != null) "Baixando ${p.done} de ${p.total}… Você pode continuar usando o app." else
                        "Serão baixadas ${total - saved.size} música(s) (${saved.size} já estão no aparelho). Elas tocarão sem internet. Use o Wi-Fi para não gastar seus dados móveis.")
                },
                confirmButton = {
                    if (p == null) TextButton({ vm.saveOffline(vm.repo.allSorted(), "A biblioteca"); dialog = "" }) { Text("Baixar todas") }
                    else TextButton({ dialog = "" }) { Text("OK") }
                },
                dismissButton = { if (p == null) TextButton({ dialog = "" }) { Text("Cancelar") } },
            )
        }
        "alldone" -> AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text("Tudo salvo") },
            text = { Text("As $total músicas já estão no aparelho e tocam sem internet.") },
            confirmButton = { TextButton({ dialog = "" }) { Text("OK") } },
        )
    }
}

@Composable
private fun Section(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        action?.let { TextButton(onAction) { Text(it) } }
    }
}

@Composable
private fun TileRow(list: List<Track>, onPlay: (Int) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(list.size) { i ->
            val t = list[i]
            Column(Modifier.width(130.dp).clickable { onPlay(i) }) {
                Box {
                    Cover(t.artwork, 130.dp, 10.dp)
                    Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(34.dp).clip(CircleShape).background(Gold), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, "Tocar", tint = Color.Black)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(t.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t.artista, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Mosaico de 4 capas (ou 1 quando a playlist tem menos de 4 músicas). */
@Composable
fun Mosaic(list: List<Track>, size: androidx.compose.ui.unit.Dp) {
    if (list.size < 4) { Cover(list.firstOrNull()?.artwork, size, 10.dp); return }
    Column(Modifier.size(size).clip(RoundedCornerShape(10.dp))) {
        list.take(4).chunked(2).forEach { row -> Row { row.forEach { Cover(it.artwork, size / 2, 0.dp) } } }
    }
}
