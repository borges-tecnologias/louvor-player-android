package br.com.borgestecnologias.louvorplayer.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import br.com.borgestecnologias.louvorplayer.LouvorApp
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.MainActivity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/**
 * Serviço de reprodução (Media3). Toca em segundo plano e com a tela desligada; a sessão de mídia
 * leva os controles à notificação, tela de bloqueio, fones/Bluetooth, central do carro e Android Auto.
 * Comandos: tocar/pausar, ANTERIOR/PRÓXIMA e arrastar a barra (sem "±10 s", que confunde os carros).
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private val app get() = application as LouvorApp
    private val handler = Handler(Looper.getMainLooper())
    private var counted: String? = null // mediaId cuja reprodução já foi contada

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("LouvorPlayer-Android")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        // O token é lido a cada requisição (pode mudar ao entrar com outra conta).
        val authed = ResolvingDataSource.Factory(http) { spec ->
            val token = app.prefs.token
            if (token != null) spec.withAdditionalHeaders(mapOf("Authorization" to "Bearer $token")) else spec
        }
        val cached = CacheDataSource.Factory()
            .setCache(app.mediaCache)
            .setUpstreamDataSourceFactory(authed)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(RoutingDataSource.Factory(cached)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true) // pausa ao desconectar o fone
            .setWakeMode(C.WAKE_MODE_NETWORK)  // mantém Wi-Fi/CPU ativos com a tela desligada
            .build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                trackFade = if (app.prefs.crossfade > 0) 0.05f else 1f
                applyGain(mediaItem)
                mediaItem?.mediaId?.let(Ids::trackId)?.let { app.prefs.pushRecent(it) }
                app.log("Música: ${mediaItem?.mediaMetadata?.title ?: "—"}")
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) = schedulePlayCount()
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                val why = when (reason) {
                    Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "pelo usuário"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "outro app usou o áudio (ligação, vídeo…)"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "fone desconectado"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "pelo controle remoto/carro"
                    Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "fim da música"
                    else -> "motivo $reason"
                }
                app.log((if (playWhenReady) "Tocar" else "Pausar") + " ($why)")
            }
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> app.log("Carregando…")
                    Player.STATE_ENDED -> app.log("Fim da lista")
                    else -> {}
                }
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                app.log("Erro: ${error.errorCodeName} — ${error.message ?: ""}")
            }
        })

        // Equalizador do Android (e apps de equalizador) passam a enxergar o áudio do Louvor Player.
        app.audioSessionId = player.audioSessionId
        sendBroadcast(Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC))

        scope.launch { fadeLoop() }

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(open)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // App fechado pela lista de recentes: continua tocando se estiver tocando; senão, encerra.
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        sendBroadcast(Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName))
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }

    /** Multiplicadores de volume: fim do tempo de oração e transição suave (1 = normal). */
    private var fade = 1f
    private var trackFade = 1f

    /** Volume igualado por música (normalização LUFS), se ativado em Opções. */
    private fun applyGain(item: MediaItem? = player.currentMediaItem) {
        val loud = item?.mediaMetadata?.extras?.takeIf { it.containsKey(EXTRA_LOUDNESS) }?.getDouble(EXTRA_LOUDNESS)
        player.volume = ((if (app.prefs.normalize) gainFor(loud) else 1f) * fade * trackFade).coerceIn(0f, 1f)
    }

    /**
     * A cada 1/4 de segundo: desconta o tempo de oração enquanto toca (com fade-out no fim)
     * e aplica a transição suave (o volume sobe no início e desce no fim de cada música).
     */
    private suspend fun fadeLoop() {
        var last = System.currentTimeMillis()
        while (true) {
            delay(250)
            val now = System.currentTimeMillis()
            val dt = (now - last) / 1000f
            last = now
            val prayer = app.prayer
            var newFade = 1f
            if (prayer.active && player.isPlaying) {
                if (prayer.tick(dt)) {
                    app.log("Pausada: fim do tempo de oração")
                    player.pause()
                    prayer.finish()
                    fade = 0f; applyGain()
                    delay(400)
                } else {
                    val left = prayer.remaining.value ?: 0f
                    val pf = app.prefs.prayerFade
                    if (pf > 0 && left < pf) newFade = (left / pf).coerceAtLeast(0.02f)
                }
            }
            val cf = app.prefs.crossfade * 1000L
            val pos = player.currentPosition
            val dur = player.duration
            val newTrackFade = if (cf > 0 && player.isPlaying && dur > 0) {
                minOf(1f, (pos.toFloat() / cf).coerceAtLeast(0.05f), ((dur - pos).toFloat() / cf).coerceAtLeast(0f))
            } else 1f
            if (newFade != fade || newTrackFade != trackFade) { fade = newFade; trackFade = newTrackFade; applyGain() }
        }
    }

    /** Conta a reprodução depois de ~30 s tocando (como no site). */
    private fun schedulePlayCount() {
        handler.removeCallbacksAndMessages(null)
        if (!player.isPlaying) return
        handler.postDelayed(object : Runnable {
            override fun run() {
                val item = player.currentMediaItem ?: return
                if (item.mediaId != counted && player.currentPosition >= 30_000) {
                    counted = item.mediaId
                    Ids.trackId(item.mediaId)?.let { id -> scope.launch { app.api.incrementPlayCount(id) } }
                }
                if (player.isPlaying) handler.postDelayed(this, 5_000)
            }
        }, 5_000)
    }

    /* ------------------------------------------------------------------ */
    /* Biblioteca para o Android Auto e resolução dos itens enviados       */
    /* ------------------------------------------------------------------ */

    private fun items(parent: String, list: List<Track>): ImmutableList<MediaItem> =
        ImmutableList.copyOf(list.map { it.toMediaItem(parent, app.prefs, app.offline.file(it.id)) })

    /** Lista de onde a música veio (para tocar a lista inteira a partir dela). */
    private suspend fun listFor(parent: String): List<Track> {
        val repo = app.repo
        repo.ensureLoaded()
        return when {
            parent == Ids.ALL -> repo.allSorted()
            parent == Ids.FAVORITES -> repo.favorites()
            parent == Ids.OFFLINE -> repo.allSorted().filter { app.offline.isSaved(it.id) }
            parent.startsWith(Ids.CATEGORIES + ":") -> repo.byCategory(parent.substringAfter(':').toIntOrNull() ?: -1)
            parent.startsWith(Ids.PLAYLISTS + ":") -> runCatching { repo.playlistTracks(parent.substringAfter(':')) }.getOrDefault(emptyList())
            parent.startsWith(Ids.SEARCH + ":") -> repo.search(parent.substringAfter(':'))
            else -> emptyList()
        }
    }

    /** Reconstrói os itens (o endereço do áudio não atravessa a conexão com o app/carro). */
    private suspend fun resolve(mediaItems: List<MediaItem>): MutableList<MediaItem> {
        app.repo.ensureLoaded()
        val out = mutableListOf<MediaItem>()
        for (item in mediaItems) {
            val query = item.requestMetadata.searchQuery
            if (!query.isNullOrBlank() && Ids.trackId(item.mediaId) == null) {
                out += items("${Ids.SEARCH}:$query", app.repo.search(query))
                continue
            }
            val t = Ids.trackId(item.mediaId)?.let { app.repo.track(it) } ?: continue
            out += t.toMediaItem(Ids.parentOf(item.mediaId).ifEmpty { Ids.APP }, app.prefs, app.offline.file(t.id))
        }
        return out
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            scope.future { LibraryResult.ofItem(folder(Ids.ROOT, "Louvor Player"), params) }

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
            page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val repo = app.repo
            val lib = repo.ensureLoaded()
                ?: return@future LibraryResult.ofError(LibraryResult.RESULT_ERROR_SESSION_AUTHENTICATION_EXPIRED)
            val children: List<MediaItem> = when {
                parentId == Ids.ROOT -> listOf(
                    folder(Ids.FAVORITES, "Favoritas"),
                    folder(Ids.PLAYLISTS, "Playlists"),
                    folder(Ids.ALL, "Todas as músicas", "${lib.tracks.size} músicas"),
                    folder(Ids.OFFLINE, "Baixadas (offline)", "${app.offline.saved.value.size} músicas"),
                    folder(Ids.CATEGORIES, "Categorias"),
                )
                parentId == Ids.PLAYLISTS -> lib.playlists.map { folder("${Ids.PLAYLISTS}:${it.key}", it.name, "${it.track_count} músicas") }
                parentId == Ids.CATEGORIES -> lib.categories.filter { it.track_count > 0 }
                    .map { folder("${Ids.CATEGORIES}:${it.id}", it.name, "${it.track_count} músicas") }
                else -> items(parentId, listFor(parentId))
            }
            val from = (page * pageSize).coerceAtMost(children.size)
            val to = (from + pageSize).coerceAtMost(children.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(if (pageSize > 0) children.subList(from, to) else children), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            app.repo.ensureLoaded()
            val t = Ids.trackId(mediaId)?.let { app.repo.track(it) }
            if (t != null) LibraryResult.ofItem(t.toMediaItem(Ids.parentOf(mediaId), app.prefs, app.offline.file(t.id)), null)
            else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = scope.future {
            app.repo.ensureLoaded()
            session.notifySearchResultChanged(browser, query, app.repo.search(query).size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String,
            page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            app.repo.ensureLoaded()
            LibraryResult.ofItemList(items("${Ids.SEARCH}:$query", app.repo.search(query)), params)
        }

        /**
         * Itens enviados pelo app, pelo Android Auto ou pelo Google Assistente chegam sem o endereço do áudio:
         * aqui eles são reconstruídos pela biblioteca. Um pedido de voz ("tocar ...") vira uma busca.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future { resolve(mediaItems) }

        /** Tocar uma música de uma lista no Android Auto toca a lista inteira, a partir dela. */
        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
            startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val single = mediaItems.singleOrNull()
            val parent = single?.let { Ids.parentOf(it.mediaId) }.orEmpty()
            if (single != null && parent.isNotEmpty() && parent != Ids.APP) {
                val list = listFor(parent)
                val id = Ids.trackId(single.mediaId)
                val index = list.indexOfFirst { it.id == id }
                if (index >= 0) {
                    return@future MediaSession.MediaItemsWithStartPosition(items(parent, list), index, startPositionMs)
                }
            }
            val resolved = resolve(mediaItems)
            MediaSession.MediaItemsWithStartPosition(resolved, startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0)), startPositionMs)
        }
    }
}
