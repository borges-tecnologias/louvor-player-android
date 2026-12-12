package br.com.borgestecnologias.louvorplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File

/**
 * Biblioteca em memória (músicas, playlists, categorias), carregada pelo "bootstrap" da API.
 * A última resposta fica salva no aparelho: o app abre na hora, mesmo sem internet, e depois atualiza.
 */
class Repository(context: Context, private val api: Api) {
    private val cacheFile = File(context.filesDir, "bootstrap.json")
    /** Músicas de cada playlist (ids na ordem), para abrir as playlists sem internet. */
    private val playlistsFile = File(context.filesDir, "playlists.json")
    private val playlistCache: MutableMap<String, List<Int>> by lazy {
        runCatching {
            api.json.decodeFromString<Map<String, List<Int>>>(playlistsFile.readText()).toMutableMap()
        }.getOrElse { mutableMapOf() }
    }
    private val mutex = Mutex()

    private val _library = MutableStateFlow<Bootstrap?>(null)
    val library: StateFlow<Bootstrap?> = _library

    val tracks: List<Track> get() = _library.value?.tracks.orEmpty()
    private var indexOf: Bootstrap? = null
    private var index: Map<Int, Track> = emptyMap()
    fun track(id: Int): Track? {
        val lib = _library.value ?: return null
        if (indexOf !== lib) { index = lib.tracks.associateBy { it.id }; indexOf = lib }
        return index[id]
    }

    /** Carrega do cache local (instantâneo). */
    fun loadCached(): Boolean {
        if (_library.value != null) return true
        return runCatching {
            val e = api.json.parseToJsonElement(cacheFile.readText())
            _library.value = api.decodeBootstrap(e)
        }.isSuccess
    }

    /** Atualiza pelo servidor e salva no cache. */
    suspend fun refresh(): Bootstrap = mutex.withLock {
        val raw: JsonElement = api.bootstrapRaw()
        val b = api.decodeBootstrap(raw)
        _library.value = b
        runCatching { cacheFile.writeText(raw.toString()) }
        b
    }

    /** Garante a biblioteca carregada (cache ou servidor) — usado pelo Android Auto. */
    suspend fun ensureLoaded(): Bootstrap? {
        if (loadCached()) return _library.value
        return runCatching { refresh() }.getOrNull()
    }

    fun clear() {
        _library.value = null
        cacheFile.delete()
        playlistsFile.delete()
        synchronized(playlistCache) { playlistCache.clear() }
    }

    fun favorites(): List<Track> = tracks.filter { it.favorita }.sortedWith(byTitle)
    fun allSorted(): List<Track> = tracks.sortedWith(byTitle)
    fun byCategory(id: Int): List<Track> = tracks.filter { it.categoria_id == id }.sortedWith(byTitle)

    fun search(query: String, limit: Int = 200): List<Track> {
        val words = normalize(query).split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return tracks.filter { t -> words.all { t.searchKey.contains(it) } }.sortedWith(byTitle).take(limit)
    }

    /** Músicas de uma playlist (pelo servidor, na ordem definida pelo usuário). Sem internet, usa a última cópia. */
    suspend fun playlistTracks(key: String): List<Track> {
        val byId = tracks.associateBy { it.id }
        val fresh = try {
            api.tracks(mapOf("playlist_id" to key))
        } catch (e: ApiException) {
            if (e.status in 1..499) throw e
            val ids = synchronized(playlistCache) { playlistCache[key] } ?: throw e
            return ids.mapNotNull { byId[it] }
        }
        synchronized(playlistCache) {
            playlistCache[key] = fresh.map { it.id }
            runCatching { playlistsFile.writeText(api.json.encodeToString(playlistCache.toMap())) }
        }
        return fresh.map { byId[it.id] ?: it }
    }

    /** Guarda o conteúdo de todas as playlists (roda depois de atualizar a biblioteca, com internet). */
    suspend fun cacheAllPlaylists() {
        for (p in _library.value?.playlists.orEmpty()) runCatching { playlistTracks(p.key) }
    }

    fun setFavorite(id: Int, fav: Boolean) {
        val b = _library.value ?: return
        _library.value = b.copy(tracks = b.tracks.map { if (it.id == id) it.copy(favorita = fav) else it })
    }

    companion object {
        val byTitle = compareBy<Track>({ normalize(it.titulo) }, { normalize(it.artista) })
    }
}
