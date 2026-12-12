package br.com.borgestecnologias.louvorplayer.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import br.com.borgestecnologias.louvorplayer.data.Prefs
import br.com.borgestecnologias.louvorplayer.data.Track

/**
 * Identificadores de mídia: "<pai>|<idDaMúsica>" para músicas (o pai diz de qual lista ela veio)
 * e nomes fixos/prefixados para as pastas do Android Auto.
 */
object Ids {
    const val ROOT = "root"
    const val ALL = "all"
    const val FAVORITES = "fav"
    const val PLAYLISTS = "pl"
    const val CATEGORIES = "cat"
    const val RECENT = "recently_added"
    const val APP = "app"
    const val SEARCH = "search"
    const val OFFLINE = "offline"

    fun song(parent: String, trackId: Int) = "$parent|$trackId"
    fun trackId(mediaId: String): Int? = mediaId.substringAfterLast('|', "").toIntOrNull()
    fun parentOf(mediaId: String): String = mediaId.substringBeforeLast('|', "")
}

const val EXTRA_LOUDNESS = "loudness"
const val EXTRA_TRACK_ID = "track_id"

/** Música → item tocável (com endereço do áudio, capa, ganho de volume e corte de silêncio). */
fun Track.toMediaItem(parent: String, prefs: Prefs, local: java.io.File? = null): MediaItem {
    val extras = Bundle().apply {
        putInt(EXTRA_TRACK_ID, id)
        loudness?.let { putDouble(EXTRA_LOUDNESS, it) }
    }
    val meta = MediaMetadata.Builder()
        .setTitle(titulo)
        .setArtist(artista)
        .setAlbumTitle(album?.takeIf { it != "Álbum Desconhecido" })
        .setArtworkUri(br.com.borgestecnologias.louvorplayer.data.OfflineStore.current?.localCover(artwork)?.let { Uri.fromFile(it) } ?: artwork?.let(Uri::parse))
        .setGenre(categoria)
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(extras)
        .build()
    val clipping = MediaItem.ClippingConfiguration.Builder().apply {
        if (prefs.skipSilence) {
            val start = intro_end ?: 0.0
            val end = outro_start ?: 0.0
            if (start in 0.5..30.0) setStartPositionMs((start * 1000).toLong())
            if (duracao > 0 && end > start + 10 && end < duracao - 0.5) setEndPositionMs((end * 1000).toLong())
        }
    }.build()
    return MediaItem.Builder()
        .setMediaId(Ids.song(parent, id))
        .setUri(local?.let { Uri.fromFile(it) } ?: Uri.parse(url_stream))
        .setMediaMetadata(meta)
        .setClippingConfiguration(clipping)
        .build()
}

/** Pasta navegável do Android Auto. */
fun folder(id: String, title: String, subtitle: String? = null): MediaItem =
    MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()

/** Ganho para igualar o volume (alvo -14 LUFS), como no player web. */
fun gainFor(loudness: Double?): Float {
    if (loudness == null) return 1f
    return Math.min(1.0, Math.pow(10.0, (-14.0 - loudness) / 20.0)).toFloat()
}
