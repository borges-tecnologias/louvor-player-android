package br.com.borgestecnologias.louvorplayer.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.Normalizer

/** Música, no formato do objeto Track da API (docs/API.md). */
@Serializable
data class Track(
    val id: Int,
    val titulo: String,
    val artista: String = "",
    val album: String? = null,
    val categoria: String? = null,
    val categoria_id: Int? = null,
    val duracao: Double = 0.0,
    val play_count: Int = 0,
    val favorita: Boolean = false,
    val tem_letra: Boolean = false,
    val cover_art: String? = null,
    val artwork: String? = null,
    val artwork_seed: String? = null,
    val loudness: Double? = null,
    val intro_end: Double? = null,
    val outro_start: Double? = null,
    val visibilidade: Int = 1,
    val owner_id: Int? = null,
    val pode_editar: Boolean = false,
    val url_stream: String,
    val url_download: String? = null,
    val uploaded_at: String? = null,
) {
    /** Texto sem acentos e em minúsculas, para a busca. */
    val searchKey: String by lazy { normalize("$titulo $artista ${album.orEmpty()}") }
}

/** Playlist do usuário (id numérico) ou inteligente (id "recently_added" / "most_played"). */
@Serializable
data class Playlist(
    val id: JsonPrimitive,
    val name: String,
    val track_count: Int = 0,
    val is_smart: Boolean = false,
    val total_duration: Double = 0.0,
    val preview_ids: List<Int> = emptyList(),
) {
    val key: String get() = id.contentOrNull ?: id.toString()
}

@Serializable
data class Category(val id: Int, val name: String, val track_count: Int = 0)

@Serializable
data class User(
    val id: Int,
    val username: String,
    val nome: String = "",
    val email: String? = null,
    val avatar: String? = null,
    val full_name: String = "",
    val is_admin: Boolean = false,
    val theme: String? = null,
    val impersonated_by: Int? = null,
    val is_impersonating: Boolean = false,
)

@Serializable
data class PrayerTimerState(val hours: Int = 0, val remaining_seconds: Int? = null)

@Serializable
data class Bootstrap(
    val user: User,
    val is_real_admin: Boolean = false,
    val prayer_timer: PrayerTimerState? = null,
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val categories: List<Category> = emptyList(),
    val version: String? = null,
)

@Serializable
data class AuthResult(val token: String, val user: User)

fun normalize(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
