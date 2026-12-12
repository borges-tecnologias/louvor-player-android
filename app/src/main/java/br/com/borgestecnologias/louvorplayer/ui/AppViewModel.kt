package br.com.borgestecnologias.louvorplayer.ui

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import br.com.borgestecnologias.louvorplayer.LouvorApp
import br.com.borgestecnologias.louvorplayer.data.ApiException
import br.com.borgestecnologias.louvorplayer.data.Playlist
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.playback.PlayerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.serialization.json.put

enum class Stage { SERVER, LOGIN, MAIN }

@OptIn(UnstableApi::class)
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as LouvorApp
    val prefs = app.prefs
    val api = app.api
    val repo = app.repo
    val player = PlayerConnection(application, prefs)

    val library = repo.library
    val offline = app.offline
    /** Orar juntos. */
    val room by lazy { PrayerRoom(this, viewModelScope) }
    val prayer = app.prayer
    val diag = app.diag
    val audioSessionId get() = app.audioSessionId

    private val _stage = MutableStateFlow(
        when {
            prefs.server == null -> Stage.SERVER
            prefs.token == null -> Stage.LOGIN
            else -> Stage.MAIN
        }
    )
    val stage: StateFlow<Stage> = _stage

    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val message = MutableStateFlow<String?>(null)
    val signupOpen = MutableStateFlow(false)
    val refreshing = MutableStateFlow(false)

    /** Música aberta no cartão de compartilhar trecho da letra. */
    val shareFor = MutableStateFlow<Track?>(null)

    init {
        api.onUnauthorized = {
            viewModelScope.launch(Dispatchers.Main) {
                if (prefs.token != null) {
                    prefs.token = null
                    repo.clear()
                    player.stop()
                    message.value = "Sua sessão expirou. Entre novamente."
                    _stage.value = Stage.LOGIN
                }
            }
        }
        player.connect()
        if (_stage.value == Stage.MAIN) { openLibrary(); room.resume() }
        viewModelScope.launch {
            player.state.map { it.trackId to it.isPlaying }.distinctUntilChanged().drop(1).collect { room.hostEvent() }
        }
        viewModelScope.launch { prayer.events.collect { it?.let { m -> message.value = m; prayer.events.value = null } } }
        if (_stage.value == Stage.LOGIN) prefs.server?.let { s -> viewModelScope.launch { runCatching { signupOpen.value = api.checkServer(s) } } }
    }

    override fun onCleared() {
        player.release()
        super.onCleared()
    }

    private fun task(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy.value = true
            error.value = null
            try { block() } catch (e: ApiException) { error.value = e.message } catch (e: Exception) { error.value = "Erro inesperado: ${e.message}" }
            busy.value = false
        }
    }

    fun setServer(input: String) = task {
        val s = api.normalizeServer(input)
        signupOpen.value = api.checkServer(s)
        prefs.server = s
        _stage.value = Stage.LOGIN
    }

    fun changeServer() {
        logout()
        _stage.value = Stage.SERVER
    }

    fun login(user: String, pass: String) = task {
        if (user.isBlank() || pass.isBlank()) throw ApiException(422, "Informe usuário e senha.")
        val r = api.login(user.trim(), pass)
        prefs.token = r.token
        repo.clear()
        _stage.value = Stage.MAIN
        openLibrary()
    }

    fun register(name: String, user: String, email: String, pass: String, confirm: String) = task {
        if (pass != confirm) throw ApiException(422, "As senhas não conferem.")
        val r = api.register(name.trim(), user.trim(), email.trim(), pass, confirm)
        prefs.token = r.token
        repo.clear()
        _stage.value = Stage.MAIN
        openLibrary()
    }

    fun logout() {
        val old = prefs.token
        prefs.token = null
        player.stop()
        if (old != null) viewModelScope.launch { api.logout(old) }
        repo.clear()
        if (_stage.value == Stage.MAIN) _stage.value = Stage.LOGIN
    }

    private fun openLibrary() {
        repo.loadCached()
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            refreshing.value = true
            try {
                val b = repo.refresh(); prayer.restore(b.prayer_timer?.remaining_seconds)
                b.user.theme?.let { if (it != theme.value) { theme.value = it; prefs.theme = it } }
                // Deixa pronto para usar sem internet: conteúdo das playlists, capas e letras das músicas baixadas.
                launch { repo.cacheAllPlaylists(); offline.fillMissing(b.tracks) }
            } catch (e: ApiException) {
                if (repo.library.value == null) error.value = e.message else message.value = "Sem conexão: mostrando a biblioteca salva."
            }
            refreshing.value = false
        }
    }

    fun play(list: List<Track>, index: Int, parent: String, shuffle: Boolean = false) =
        player.playList(list, index, parent, shuffle)

    fun shuffleAll() {
        val all = repo.allSorted()
        if (all.isNotEmpty()) player.playList(all, (all.indices).random(), "all", shuffle = true)
    }

    fun toggleFavorite(t: Track) {
        val want = !t.favorita
        repo.setFavorite(t.id, want)
        viewModelScope.launch {
            try { repo.setFavorite(t.id, api.favoriteToggle(t.id, want)) } catch (e: ApiException) {
                repo.setFavorite(t.id, !want); message.value = e.message
            }
        }
    }

    suspend fun playlistTracks(p: Playlist): List<Track> = repo.playlistTracks(p.key)

    /** Letra pelo servidor; sem internet, a cópia guardada no aparelho. */
    suspend fun lyrics(id: Int): String = try {
        api.lyrics(id).also { offline.putLyrics(id, it) }
    } catch (e: ApiException) {
        if (e.status in 1..499) throw e
        offline.lyrics(id) ?: throw ApiException(0, "Sem internet, e a letra desta música ainda não foi guardada no aparelho.")
    }

    /* --- Offline ---------------------------------------------------------- */

    fun saveOffline(list: List<Track>, what: String) {
        val n = offline.save(list)
        message.value = if (n == 0) "$what já está salvo no aparelho." else "Baixando $n música(s) para ouvir sem internet…"
    }

    fun removeOffline(t: Track) { offline.remove(t.id); message.value = "\"${t.titulo}\" removida do aparelho." }

    fun removeAllOffline() { offline.removeAll(); message.value = "Músicas offline removidas." }

    @OptIn(UnstableApi::class)
    fun cacheBytes(): Long = runCatching { app.mediaCache.cacheSpace }.getOrDefault(0)

    @OptIn(UnstableApi::class)
    fun clearCache() {
        runCatching { app.mediaCache.keys.toList().forEach { app.mediaCache.removeResource(it) } }
        message.value = "Cache temporário limpo. As músicas offline foram mantidas."
    }

    /* --- Baixar MP3 para a pasta Downloads --------------------------------- */

    fun downloadMp3(t: Track) {
        offline.file(t.id)?.let { copyToDownloads(t, it); return }
        val url = t.url_download ?: t.url_stream
        val name = listOf(t.artista, t.titulo).filter { it.isNotBlank() }.joinToString(" - ")
            .replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120) + ".mp3"
        try {
            val req = DownloadManager.Request(Uri.parse(url))
                .setTitle(t.titulo)
                .setDescription("Louvor Player")
                .setMimeType("audio/mpeg")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Louvor Player/$name")
            prefs.token?.let { req.addRequestHeader("Authorization", "Bearer $it") }
            (getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
            message.value = "Baixando \"${t.titulo}\" para a pasta Downloads/Louvor Player."
        } catch (e: Exception) {
            message.value = "Não foi possível baixar: ${e.message}"
        }
    }

    /** Música já baixada no app: só copia o arquivo para Downloads/Louvor Player (funciona sem internet). */
    private fun copyToDownloads(t: Track, src: java.io.File) {
        val name = listOf(t.artista, t.titulo).filter { it.isNotBlank() }.joinToString(" - ")
            .replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120) + ".mp3"
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ctx = getApplication<Application>()
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    val values = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name)
                        put(android.provider.MediaStore.Downloads.MIME_TYPE, "audio/mpeg")
                        put(android.provider.MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Louvor Player")
                        put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val cr = ctx.contentResolver
                    val uri = cr.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw java.io.IOException("sem acesso à pasta")
                    cr.openOutputStream(uri)!!.use { out -> src.inputStream().use { it.copyTo(out) } }
                    values.clear(); values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                    cr.update(uri, values, null, null)
                } else {
                    @Suppress("DEPRECATION")
                    val dir = java.io.File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Louvor Player").apply { mkdirs() }
                    src.copyTo(java.io.File(dir, name), overwrite = true)
                }
                message.value = "\"${t.titulo}\" salva em Downloads/Louvor Player."
            } catch (e: Exception) {
                message.value = "Não foi possível salvar: ${e.message}"
            }
        }
    }

    /* --- Tempo de oração ---------------------------------------------------- */

    /** Inicia (ou desliga, com 0) o tempo de oração; começa a tocar se nada estiver tocando. */
    fun setSleep(minutes: Int) {
        prayer.start(minutes)
        if (minutes <= 0) { message.value = "Tempo de oração desativado."; return }
        message.value = "Tempo de oração: ${br.com.borgestecnologias.louvorplayer.ui.screens.minutesLabel(minutes)}. Conta enquanto a música toca."
        val st = player.state.value
        if (!st.isPlaying) { if (st.trackId != null) player.toggle() else shuffleAll() }
    }

    fun addPrayer(minutes: Int) { prayer.addMinutes(minutes); message.value = "+$minutes min no tempo de oração." }

    /** Executa uma chamada à API mostrando a mensagem de erro (ou de sucesso) na tela. */
    fun act(ok: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block(); ok?.let { message.value = it } } catch (e: ApiException) { message.value = e.message } catch (e: Exception) { message.value = "Erro: ${e.message}" }
        }
    }

    /** Tema de cor (sincronizado com o site). */
    val theme = MutableStateFlow(prefs.theme)

    fun setTheme(t: String) {
        theme.value = t; prefs.theme = t
        act { api.post("save_user_theme", kotlinx.serialization.json.buildJsonObject { put("theme", t) }) }
    }

    /* --- Playlists ------------------------------------------------------------ */

    private fun ids(list: List<Int>) = kotlinx.serialization.json.JsonArray(list.map { kotlinx.serialization.json.JsonPrimitive(it) })

    fun createPlaylist(name: String, trackIds: List<Int> = emptyList(), done: () -> Unit = {}) = act("Playlist \"$name\" criada.") {
        api.post("playlist_create", kotlinx.serialization.json.buildJsonObject { put("name", name.trim()); put("track_ids", ids(trackIds)) })
        repo.refresh(); done()
    }

    fun renamePlaylist(id: String, name: String) = act("Playlist renomeada.") {
        api.post("rename_playlist", kotlinx.serialization.json.buildJsonObject { put("playlist_id", id.toInt()); put("new_name", name.trim()) })
        repo.refresh()
    }

    fun deletePlaylist(id: String, done: () -> Unit) = act("Playlist excluída.") {
        api.post("delete_playlist", kotlinx.serialization.json.buildJsonObject { put("playlist_id", id.toInt()) })
        repo.refresh(); done()
    }

    fun addToPlaylist(id: String, name: String, trackIds: List<Int>) = act("Adicionada à playlist \"$name\".") {
        api.post("playlist_add_tracks", kotlinx.serialization.json.buildJsonObject { put("playlist_id", id.toInt()); put("track_ids", ids(trackIds)) })
        repo.refresh(); playlistVersion.value++
    }

    fun removeFromPlaylist(id: String, trackIds: List<Int>) = act("Removida da playlist.") {
        api.post("playlist_remove_track", kotlinx.serialization.json.buildJsonObject { put("playlist_id", id.toInt()); put("track_ids", ids(trackIds)) })
        repo.refresh(); playlistVersion.value++
    }

    fun reorderPlaylist(id: String, songIds: List<Int>) = act("Ordem salva.") {
        api.post("playlist_reorder", kotlinx.serialization.json.buildJsonObject { put("playlist_id", id.toInt()); put("song_ids", ids(songIds)) })
        playlistVersion.value++
    }

    /** Muda quando uma playlist é alterada (a tela aberta recarrega). */
    val playlistVersion = MutableStateFlow(0)

    /* --- Músicas ---------------------------------------------------------------- */

    /** Música aberta no editor (informações, letra, capa e playlists). */
    val editFor = MutableStateFlow<Track?>(null)
    /** Música aberta no Modo Culto. */
    val worshipFor = MutableStateFlow<Track?>(null)

    fun deleteSong(t: Track) = act("Música excluída.") {
        api.post("delete_song", kotlinx.serialization.json.buildJsonObject { put("song_id", t.id) })
        offline.remove(t.id)
        repo.refresh()
    }

    fun openWorship(t: Track) {
        if (player.state.value.trackId != t.id) {
            val list = repo.allSorted(); val i = list.indexOfFirst { it.id == t.id }
            if (i >= 0) play(list, i, "all")
        }
        worshipFor.value = t
    }

    /** Ver como outro usuário (admin) ou voltar para a própria conta (userId = id do admin). */
    fun impersonate(userId: Int, done: () -> Unit = {}) = act {
        val r = api.post("impersonate", kotlinx.serialization.json.buildJsonObject { put("user_id", userId) }).jsonObject
        val token = r["token"]?.jsonPrimitive?.content ?: throw ApiException(0, "Resposta inesperada do servidor.")
        player.stop()
        prefs.token = token
        repo.clear()
        val b = repo.refresh()
        message.value = if (b.user.impersonated_by != null) "Agora você está vendo como ${b.user.nome.ifBlank { b.user.username }}." else "Você voltou para o seu usuário."
        done()
    }

    val isAdmin: Boolean get() = library.value?.user?.is_admin == true || library.value?.is_real_admin == true

    /* --- Conta ---------------------------------------------------------------- */

    fun changePassword(current: String, new: String, confirm: String, onDone: () -> Unit) = task {
        if (new.length < 6) throw ApiException(422, "A nova senha precisa ter pelo menos 6 caracteres.")
        if (new != confirm) throw ApiException(422, "As senhas não conferem.")
        api.changePassword(current, new, confirm)
        message.value = "Senha alterada. Os outros aparelhos foram desconectados."
        onDone()
    }

    /* --- Enviar músicas -------------------------------------------------------- */

    suspend fun upload(uri: Uri, name: String, size: Long, title: String, artist: String, categoryId: Int?, onProgress: (Float) -> Unit): Track =
        api.uploadTrack(getApplication<Application>().contentResolver, uri, name, size, title, artist, categoryId, onProgress)
}
