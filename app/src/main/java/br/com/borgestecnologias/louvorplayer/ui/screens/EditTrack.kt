package br.com.borgestecnologias.louvorplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.data.ApiException
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** Editar informações, letra, capa e playlists de uma música (como no site). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditTrackScreen(vm: AppViewModel, track: Track, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lib by vm.library.collectAsState()
    val t = remember(lib) { vm.repo.track(track.id) ?: track }
    val canEdit = t.pode_editar || vm.isAdmin
    var title by remember { mutableStateOf(t.titulo) }
    var artist by remember { mutableStateOf(t.artista) }
    var album by remember { mutableStateOf(t.album?.takeIf { it != "Álbum Desconhecido" && it != "Single" } ?: "") }
    var catId by remember { mutableStateOf(t.categoria_id) }
    var lyrics by remember { mutableStateOf<String?>(null) }
    var inPl by remember { mutableStateOf<Set<Int>?>(null) }
    var saving by remember { mutableStateOf(false) }
    var catOpen by remember { mutableStateOf(false) }
    var cover by remember { mutableStateOf(t.cover_art) }
    var coverBusy by remember { mutableStateOf(false) }
    var albumScope by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<JsonObject>?>(null) }

    LaunchedEffect(t.id) {
        try {
            lyrics = if (t.tem_letra) vm.lyrics(t.id) else ""
            inPl = vm.api.get("get_song_playlists", mapOf("id" to t.id.toString())).jsonArray.mapNotNull { it.jsonPrimitive.intOrNull }.toSet()
        } catch (e: ApiException) { vm.message.value = e.message; lyrics = lyrics ?: ""; inPl = inPl ?: emptySet() }
    }

    fun coverForm(build: MultipartBody.Builder.() -> Unit) {
        coverBusy = true
        scope.launch {
            try {
                val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                    .addFormDataPart("song_id", t.id.toString())
                    .addFormDataPart("scope", if (albumScope) "album" else "song")
                    .apply(build).build()
                val r = vm.api.postForm("track_cover", form)
                cover = (r as? JsonObject)?.get("cover_art")?.jsonPrimitive?.contentOrNull
                    ?: (r as? JsonObject)?.get("track")?.jsonObject?.get("cover_art")?.jsonPrimitive?.contentOrNull
                vm.message.value = if (cover == null) "Capa removida." else "Capa atualizada."
                vm.refresh(); results = null
            } catch (e: ApiException) { vm.message.value = e.message }
            coverBusy = false
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) coverForm { addFormDataPart("cover", "capa.jpg", bytes.toRequestBody((ctx.contentResolver.getType(uri) ?: "image/jpeg").toMediaType())) }
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar") }
            Text(if (canEdit) "Editar música" else "Playlists desta música", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (canEdit) {
                // Capa
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        Cover(cover ?: t.artwork, 96.dp, 12.dp)
                        if (coverBusy) CircularProgressIndicator(Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton({ pickImage.launch("image/*") }, enabled = !coverBusy) { Text("Escolher imagem") }
                            OutlinedButton({
                                scope.launch {
                                    try {
                                        val r = vm.api.get("cover_search", mapOf("artist" to artist, "title" to title, "album" to album))
                                        results = r.jsonObject["results"]?.jsonArray?.map { it.jsonObject }.orEmpty()
                                        if (results!!.isEmpty()) vm.message.value = "Nenhuma capa encontrada."
                                    } catch (e: ApiException) { vm.message.value = e.message }
                                }
                            }, enabled = !coverBusy) { Text("Buscar capa") }
                            if (cover != null) TextButton({ coverForm { addFormDataPart("remove", "1") } }, enabled = !coverBusy) { Text("Remover") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(albumScope, { albumScope = it })
                            Text("Usar no álbum inteiro", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                results?.takeIf { it.isNotEmpty() }?.let { list ->
                    Text("Toque na capa certa:", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        list.forEach { r ->
                            val thumb = r["thumb"]?.jsonPrimitive?.contentOrNull ?: r["url"]?.jsonPrimitive?.contentOrNull
                            val url = r["url"]?.jsonPrimitive?.contentOrNull
                            Column(Modifier.width(96.dp).clickable(enabled = url != null && !coverBusy) { coverForm { addFormDataPart("cover_url", url!!) } }) {
                                AsyncImage(thumb, null, Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, Gold.copy(alpha = .3f), RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop)
                                Text(r["album"]?.jsonPrimitive?.contentOrNull ?: "", style = MaterialTheme.typography.labelSmall, maxLines = 2)
                            }
                        }
                    }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(artist, { artist = it }, label = { Text("Artista") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(album, { album = it }, label = { Text("Álbum") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Box {
                    val cats = lib?.categories.orEmpty()
                    OutlinedButton({ catOpen = true }, Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Category, null); Spacer(Modifier.width(8.dp))
                        Text("Categoria: " + (cats.firstOrNull { it.id == catId }?.name ?: t.categoria ?: "Indefinida"), Modifier.weight(1f))
                    }
                    DropdownMenu(catOpen, { catOpen = false }) {
                        cats.forEach { c -> DropdownMenuItem({ Text(c.name) }, { catId = c.id; catOpen = false }) }
                    }
                }
                OutlinedTextField(lyrics ?: "", { lyrics = it }, label = { Text("Letra") }, enabled = lyrics != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 400.dp), placeholder = { Text("Cole a letra aqui (deixe uma linha em branco entre as estrofes).") })
                OutlinedButton({
                    val q = Uri.encode("$title $artist letra")
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")))
                }) { Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(6.dp)); Text("Procurar a letra no Google") }
            } else {
                Text("Apenas quem enviou a música ou um administrador pode alterar título, artista e letra. Aqui você escolhe em quais das suas playlists ela fica.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val own = lib?.playlists.orEmpty().filter { !it.is_smart }
            if (own.isNotEmpty()) {
                Text("Suas playlists", fontWeight = FontWeight.Bold)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(Modifier)) {
                    own.forEach { p ->
                        val id = p.key.toIntOrNull() ?: return@forEach
                        val on = inPl?.contains(id) == true
                        Row(Modifier.fillMaxWidth().clickable(enabled = inPl != null) { inPl = if (on) inPl!! - id else inPl!! + id }
                            .padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(on, null, enabled = inPl != null)
                            Text(p.name, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClose, Modifier.weight(1f).height(50.dp)) { Text("Cancelar") }
            Button({
                saving = true
                scope.launch {
                    try {
                        vm.api.post("track_update", buildJsonObject {
                            put("song_id", t.id)
                            if (canEdit) {
                                put("title", title.trim()); put("artist", artist.trim()); put("album", album.trim())
                                catId?.let { put("category_id", it) }
                                lyrics?.let { put("lyrics", it) }
                            }
                            inPl?.let { set -> put("playlists", JsonArray(set.map { JsonPrimitive(it) })) }
                        })
                        vm.message.value = "Música atualizada."
                        vm.refresh(); vm.playlistVersion.value++
                        onClose()
                    } catch (e: ApiException) { vm.message.value = e.message }
                    saving = false
                }
            }, Modifier.weight(1.4f).height(50.dp), enabled = !saving && title.isNotBlank()) {
                if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Salvar")
            }
        }
    }
}
