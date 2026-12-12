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

    fun remove(id: Int) {
        fileFor(id).delete()
        _saved.value = _saved.value - id
    }

    fun removeAll() {
        dir.listFiles()?.forEach { it.delete() }
        _saved.value = emptySet()
    }

    fun sizeBytes(): Long = dir.listFiles().orEmpty().sumOf { it.length() }
}
