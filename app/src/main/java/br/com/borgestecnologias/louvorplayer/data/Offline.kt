package br.com.borgestecnologias.louvorplayer.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Andamento dos downloads offline. */
data class OfflineProgress(val done: Int, val total: Int, val current: String, val failed: Int)

/**
 * Músicas guardadas no aparelho (pasta privada do app). Tocam sem internet e não somem
 * com a limpeza do cache. Os downloads rodam um de cada vez, em segundo plano.
 */
class OfflineStore(context: Context, private val api: Api, private val scope: CoroutineScope) {
    private val dir = File(context.filesDir, "offline").apply { mkdirs() }
    /** Capas e letras guardadas para funcionar sem internet (Modo Culto, cartão da letra, tela de bloqueio). */
    private val coverDir = File(dir, "capas").apply { mkdirs() }
    private val lyricsDir = File(dir, "letras").apply { mkdirs() }
    private val coverNames: MutableSet<String> = java.util.Collections.synchronizedSet(coverDir.list().orEmpty().toMutableSet())

    init { current = this }
    private val _saved = MutableStateFlow(scan())
    val saved: StateFlow<Set<Int>> = _saved
    private val _progress = MutableStateFlow<OfflineProgress?>(null)
    val progress: StateFlow<OfflineProgress?> = _progress

    private val queue = Channel<Track>(Channel.UNLIMITED)
    private val pending = mutableSetOf<Int>()
    private var done = 0
    private var total = 0
    private var failed = 0

    init {
        scope.launch(Dispatchers.IO) {
            for (t in queue) {
                _progress.value = OfflineProgress(done, total, t.titulo, failed)
                val ok = runCatching { api.downloadTo(t.url_stream, fileFor(t.id)) }.isSuccess
                if (ok) saveExtras(t)
                synchronized(pending) { pending.remove(t.id) }
                done++
                if (ok) _saved.value = _saved.value + t.id else failed++
                val empty = synchronized(pending) { pending.isEmpty() }
                _progress.value = if (empty) null else OfflineProgress(done, total, t.titulo, failed)
                if (empty) { lastResult = if (failed > 0) "$failed música(s) não baixaram. Tente de novo com internet." else null; done = 0; total = 0; failed = 0 }
            }
        }
    }

    /** Mensagem do último lote (erros), lida pela interface. */
    @Volatile var lastResult: String? = null

    private fun scan(): Set<Int> =
        dir.listFiles().orEmpty().mapNotNull { f -> f.name.removeSuffix(".mp3").toIntOrNull()?.takeIf { f.name.endsWith(".mp3") } }.toSet()

    private fun fileFor(id: Int) = File(dir, "$id.mp3")

    /** Arquivo local da música, se ela estiver salva. */
    fun file(id: Int): File? = fileFor(id).takeIf { id in _saved.value && it.exists() }

    fun isSaved(id: Int) = id in _saved.value
    fun isPending(id: Int) = synchronized(pending) { id in pending }

    /** Coloca na fila as músicas que ainda não estão salvas. Devolve quantas entraram. */
    fun save(tracks: List<Track>): Int {
        var n = 0
        for (t in tracks) {
            if (isSaved(t.id)) continue
            val added = synchronized(pending) { pending.add(t.id) }
            if (added) { total++; n++; queue.trySend(t) }
        }
        if (n > 0 && _progress.value == null) _progress.value = OfflineProgress(done, total, "", failed)
        return n
    }

    /* --- Capas e letras ---------------------------------------------------------- */

    private fun coverName(url: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) } + ".img"

    /** Capa guardada no aparelho para este endereço (ou null). */
    fun localCover(url: String?): File? {
        if (url.isNullOrBlank()) return null
        val name = coverName(url)
        return if (name in coverNames) File(coverDir, name) else null
    }

    fun lyrics(id: Int): String? = File(lyricsDir, "$id.txt").takeIf { it.exists() }?.readText()

    fun putLyrics(id: Int, text: String) { runCatching { File(lyricsDir, "$id.txt").writeText(text) } }

    /** Baixa capa e letra de uma música (sem avisar erro: são extras). */
    private suspend fun saveExtras(t: Track) {
        t.artwork?.let { url ->
            if (localCover(url) == null) runCatching {
                val name = coverName(url)
                api.downloadTo(url, File(coverDir, name)); coverNames += name
            }
        }
        if (t.tem_letra && lyrics(t.id) == null) runCatching { putLyrics(t.id, api.lyrics(t.id)) }
    }

    /** Músicas salvas antes desta versão: busca as capas e letras que faltam (quando há internet). */
    fun fillMissing(tracks: List<Track>) {
        val need = tracks.filter { isSaved(it.id) && (localCover(it.artwork) == null || (it.tem_letra && lyrics(it.id) == null)) }
        if (need.isEmpty() || filling) return
        filling = true
        scope.launch(Dispatchers.IO) { try { need.forEach { saveExtras(it) } } finally { filling = false } }
    }
    @Volatile private var filling = false

    fun remove(id: Int) {
        fileFor(id).delete()
        _saved.value = _saved.value - id
    }

    fun removeAll() {
        dir.listFiles()?.forEach { if (it.isFile) it.delete() }
        _saved.value = emptySet()
    }

    fun sizeBytes(): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    companion object {
        /** Acesso para a interface (capas) e o player (tela de bloqueio). */
        @Volatile var current: OfflineStore? = null
    }
}
