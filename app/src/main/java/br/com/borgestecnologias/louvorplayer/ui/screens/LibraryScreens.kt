package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.BuildConfig
import br.com.borgestecnologias.louvorplayer.data.Category
import br.com.borgestecnologias.louvorplayer.data.Playlist
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold

/** Lista de músicas com botões Tocar e Aleatório no topo. */
@Composable
fun TrackList(vm: AppViewModel, tracks: List<Track>, parent: String, empty: String, header: (@Composable () -> Unit)? = null) {
    val playlistKey = parent.removePrefix("pl:").takeIf { parent.startsWith("pl:") }
    val now by vm.player.state.collectAsState()
    val saved by vm.offline.saved.collectAsState()
    var menuFor by remember { mutableStateOf<Track?>(null) }
    menuFor?.let { t -> TrackMenu(vm, t, playlistKey) { menuFor = null } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        header?.let { h -> item { h() } }
        if (tracks.isEmpty()) item { EmptyText(empty) } else item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val mine = now.trackId != null && now.parent == parent
                when {
                    mine && (now.isPlaying || now.buffering) -> Button({ vm.player.toggle() }) {
                        EqualizerBars(true, androidx.compose.ui.graphics.Color.White, 16.dp); Spacer(Modifier.width(8.dp)); Text("Tocando")
                    }
                    mine -> Button({ vm.player.toggle() }) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Continuar") }
                    else -> Button({ vm.play(tracks, 0, parent) }) { Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Tocar") }
                }
                OutlinedButton({ vm.play(tracks, tracks.indices.random(), parent, shuffle = true) }) {
                    Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(4.dp)); Text("Aleatório")
                }
                Spacer(Modifier.weight(1f))
                Text("${tracks.size} músicas", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
            TrackRow(t, now.trackId == t.id, now.isPlaying, t.id in saved, onClick = { vm.play(tracks, i, parent) },
                onFavorite = { vm.toggleFavorite(t) }, onMenu = { menuFor = t })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold) },
        navigationIcon = { onBack?.let { IconButton(it) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar") } } },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
fun SearchScreen(vm: AppViewModel) {
    var q by rememberSaveable { mutableStateOf("") }
    val lib by vm.library.collectAsState()
    val local = remember(q, lib) { vm.repo.search(q) }
    // Também procura dentro das letras (no servidor), como no site.
    var byLyrics by remember { mutableStateOf<List<Track>>(emptyList()) }
    LaunchedEffect(q) {
        byLyrics = emptyList()
        if (q.trim().length < 3) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        runCatching {
            val ids = local.map { it.id }.toSet()
            byLyrics = vm.api.tracks(mapOf("search" to q.trim())).filter { it.id !in ids }.map { vm.repo.track(it.id) ?: it }
        }
    }
    val results = local + byLyrics
    Column {
        PageHeader("Buscar")
        OutlinedTextField(
            q, { q = it }, singleLine = true, placeholder = { Text("Música, artista, álbum ou trecho da letra") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (q.isNotEmpty()) IconButton({ q = "" }) { Icon(Icons.Rounded.Close, "Limpar") } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        if (q.isBlank()) EmptyText("Digite para buscar nas ${lib?.tracks?.size ?: 0} músicas.")
        else TrackList(vm, results, "search:$q", "Nada encontrado para \"$q\".")
    }
}

/** Biblioteca: Favoritas, Playlists e Categorias (com tela de detalhe). */
@Composable
fun LibraryScreen(vm: AppViewModel) {
    val lib by vm.library.collectAsState()
    var openPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var openCategory by remember { mutableStateOf<Category?>(null) }
    var openFav by rememberSaveable { mutableStateOf(false) }
    var openOffline by rememberSaveable { mutableStateOf(false) }
    var openAll by rememberSaveable { mutableStateOf(false) }
    var newPlaylist by remember { mutableStateOf(false) }
    if (newPlaylist) NameDialog("Nova playlist", "", "Criar", onDismiss = { newPlaylist = false }) { vm.createPlaylist(it); newPlaylist = false }
    val saved by vm.offline.saved.collectAsState()

    openPlaylist?.let { p ->
        val version by vm.playlistVersion.collectAsState()
        var tracks by remember(p.key) { mutableStateOf<List<Track>?>(null) }
        var err by remember(p.key) { mutableStateOf<String?>(null) }
        var menu by remember { mutableStateOf(false) }
        var dialog by remember { mutableStateOf("") }
        var reorder by remember { mutableStateOf(false) }
        val current = lib?.playlists?.firstOrNull { it.key == p.key } ?: p
        LaunchedEffect(p.key, version) { runCatching { tracks = vm.playlistTracks(p) }.onFailure { err = it.message } }
        androidx.activity.compose.BackHandler { if (reorder) reorder = false else openPlaylist = null }
        Column {
            PageHeader(current.name, onBack = { openPlaylist = null }) {
                if (!p.is_smart) Box {
                    IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, "Opções da playlist") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("Renomear") }, { menu = false; dialog = "rename" }, leadingIcon = { Icon(Icons.Rounded.Edit, null) })
                        DropdownMenuItem({ Text("Organizar a ordem") }, { menu = false; reorder = true }, leadingIcon = { Icon(Icons.Rounded.SwapVert, null) })
                        DropdownMenuItem({ Text("Excluir playlist") }, { menu = false; dialog = "delete" }, leadingIcon = { Icon(Icons.Rounded.Delete, null) })
                    }
                }
            }
            when {
                err != null -> EmptyText(err!!)
                tracks == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                reorder -> ReorderList(vm, tracks!!, onDone = { list -> tracks = list; vm.reorderPlaylist(p.key, list.map { it.id }); reorder = false }, onCancel = { reorder = false })
                else -> TrackList(vm, tracks!!, "pl:${p.key}", "Playlist vazia. Use o menu ⋮ de uma música → Adicionar a uma playlist.")
            }
        }
        when (dialog) {
            "rename" -> NameDialog("Renomear playlist", current.name, "Salvar", onDismiss = { dialog = "" }) { vm.renamePlaylist(p.key, it); dialog = "" }
            "delete" -> AlertDialog(
                onDismissRequest = { dialog = "" },
                title = { Text("Excluir playlist?") },
                text = { Text("A playlist \"${current.name}\" será excluída. As músicas continuam na biblioteca.") },
                confirmButton = { TextButton({ dialog = ""; vm.deletePlaylist(p.key) { openPlaylist = null } }) { Text("Excluir", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton({ dialog = "" }) { Text("Cancelar") } },
            )
        }
        return
    }
    openCategory?.let { c ->
        androidx.activity.compose.BackHandler { openCategory = null }
        Column {
            PageHeader(c.name, onBack = { openCategory = null })
            TrackList(vm, remember(lib, c.id) { vm.repo.byCategory(c.id) }, "cat:${c.id}", "Nenhuma música nesta categoria.")
        }
        return
    }
    if (openFav) {
        androidx.activity.compose.BackHandler { openFav = false }
        Column {
            PageHeader("Favoritas", onBack = { openFav = false })
            TrackList(vm, remember(lib) { vm.repo.favorites() }, "fav", "Toque no coração de uma música para favoritar.")
        }
        return
    }

    if (openAll) {
        androidx.activity.compose.BackHandler { openAll = false }
        Column {
            PageHeader("Todas as músicas", onBack = { openAll = false })
            TrackList(vm, remember(lib) { vm.repo.allSorted() }, "all", "Nenhuma música na biblioteca.")
        }
        return
    }
    if (openOffline) {
        androidx.activity.compose.BackHandler { openOffline = false }
        Column {
            PageHeader("Baixadas (offline)", onBack = { openOffline = false })
            TrackList(vm, remember(lib, saved) { vm.repo.allSorted().filter { it.id in saved } }, "offline",
                "Nenhuma música salva. Use o menu ⋮ de uma música ou Opções → Músicas offline.")
        }
        return
    }

    Column {
        PageHeader("Biblioteca")
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                ListRow(Icons.Rounded.LibraryMusic, "Todas as músicas", "${lib?.tracks?.size ?: 0} músicas") { openAll = true }
            }
            item {
                ListRow(Icons.Rounded.Favorite, "Favoritas", "${lib?.tracks?.count { it.favorita } ?: 0} músicas", Gold) { openFav = true }
            }
            item {
                ListRow(Icons.Rounded.DownloadDone, "Baixadas (offline)", "${saved.size} músicas no aparelho", Gold) { openOffline = true }
            }
            item { SectionTitle("Playlists") }
            item { ListRow(Icons.Rounded.Add, "Nova playlist", "Crie e organize suas músicas") { newPlaylist = true } }
            val pls = lib?.playlists.orEmpty()
            if (pls.isEmpty()) item { EmptyText("Nenhuma playlist.") }
            items(pls, key = { "p" + it.key }) { p ->
                ListRow(if (p.is_smart) Icons.Rounded.AutoAwesome else Icons.AutoMirrored.Rounded.QueueMusic, p.name, "${p.track_count} músicas") { openPlaylist = p }
            }
            item { SectionTitle("Categorias") }
            items(lib?.categories.orEmpty().filter { it.track_count > 0 }, key = { "c" + it.id }) { c ->
                ListRow(Icons.Rounded.Category, c.name, "${c.track_count} músicas") { openCategory = c }
            }
        }
    }
}

@Composable
internal fun SectionTitle(text: String) =
    Text(text, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
internal fun ListRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String,
                    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.SemiBold) },
        supportingContent = { Text(sub) },
        leadingContent = { Icon(icon, null, tint = tint) },
        trailingContent = { Icon(Icons.Rounded.ChevronRight, null) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
    )
}

