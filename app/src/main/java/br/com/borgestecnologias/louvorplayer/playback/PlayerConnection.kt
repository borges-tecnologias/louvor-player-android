package br.com.borgestecnologias.louvorplayer.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import br.com.borgestecnologias.louvorplayer.data.Prefs
import br.com.borgestecnologias.louvorplayer.data.Track
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Estado do player para a interface. */
data class NowPlaying(
    val trackId: Int? = null,
    /** Lista de onde a música atual veio (ex.: "all", "fav", "pl:12"). */
    val parent: String? = null,
    val title: String = "",
    val artist: String = "",
    val artwork: String? = null,
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val error: String? = null,
)

/** Liga a interface ao serviço de reprodução (MediaController). */
class PlayerConnection(private val context: Context, private val prefs: Prefs) {
    private var controller: MediaController? = null
    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state

    val position: Long get() = controller?.currentPosition ?: 0
    val duration: Long get() = controller?.duration?.takeIf { it > 0 } ?: 0

    fun connect() {
        if (controller != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            controller = runCatching { future.get() }.getOrNull()?.also { c ->
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) = publish()
                })
                publish()
            }
        }, MoreExecutors.directExecutor())
    }

    fun release() {
        controller?.release()
        controller = null
    }

    private fun publish() {
        val c = controller ?: return
        val m = c.mediaMetadata
        _state.value = NowPlaying(
            trackId = c.currentMediaItem?.mediaId?.let(Ids::trackId),
            parent = c.currentMediaItem?.mediaId?.let(Ids::parentOf),
            title = m.title?.toString().orEmpty(),
            artist = m.artist?.toString().orEmpty(),
            artwork = m.artworkUri?.toString(),
            isPlaying = c.isPlaying,
            buffering = c.playbackState == Player.STATE_BUFFERING,
            hasPrevious = c.hasPreviousMediaItem(),
            hasNext = c.hasNextMediaItem(),
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            error = c.playerError?.let { "Não foi possível tocar esta música. Verifique a conexão." },
        )
    }

    /** Toca a lista a partir da música escolhida. */
    fun playList(list: List<Track>, start: Int, parent: String, shuffle: Boolean = false) {
        val c = controller ?: return
        if (list.isEmpty()) return
        c.setMediaItems(list.map { it.toMediaItem(parent, prefs) }, start.coerceIn(0, list.size - 1), 0)
        c.shuffleModeEnabled = shuffle
        c.prepare()
        c.play()
    }

    /** Toca logo depois da atual (ou já começa, se nada estiver tocando). */
    fun playNext(t: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playList(listOf(t), 0, Ids.APP)
        c.addMediaItem(c.currentMediaItemIndex + 1, t.toMediaItem(Ids.APP, prefs))
    }

    /** Coloca no fim da fila. */
    fun addToQueue(t: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playList(listOf(t), 0, Ids.APP)
        c.addMediaItem(t.toMediaItem(Ids.APP, prefs))
    }

    /** Fila na ordem em que vai tocar (respeita o aleatório): índice no player + item. A primeira é a atual. */
    fun queue(): List<Pair<Int, MediaItem>> {
        val c = controller ?: return emptyList()
        val tl = c.currentTimeline
        if (tl.isEmpty) return emptyList()
        val out = mutableListOf<Pair<Int, MediaItem>>()
        var i = c.currentMediaItemIndex
        val seen = HashSet<Int>()
        while (i != androidx.media3.common.C.INDEX_UNSET && seen.add(i) && out.size < 300) {
            out += i to c.getMediaItemAt(i)
            i = tl.getNextWindowIndex(i, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
        }
        return out
    }

    fun jumpTo(index: Int) = controller?.run { seekToDefaultPosition(index); play() }
    fun removeAt(index: Int) = controller?.removeMediaItem(index)

    fun toggle() = controller?.run { if (isPlaying) pause() else { if (playbackState == Player.STATE_IDLE) prepare(); play() } }
    fun next() = controller?.seekToNextMediaItem()
    fun previous() = controller?.run { if (currentPosition > 5_000) seekTo(0) else seekToPreviousMediaItem() }
    fun seekTo(ms: Long) = controller?.seekTo(ms)
    fun toggleShuffle() = controller?.run { shuffleModeEnabled = !shuffleModeEnabled }
    fun cycleRepeat() = controller?.run {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    fun stop() = controller?.run { stop(); clearMediaItems() }
    val currentItem: MediaItem? get() = controller?.currentMediaItem
}
