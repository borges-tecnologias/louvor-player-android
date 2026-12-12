package br.com.borgestecnologias.louvorplayer.ui

import br.com.borgestecnologias.louvorplayer.data.ApiException
import br.com.borgestecnologias.louvorplayer.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

@Serializable
data class RoomMember(val id: Int, val username: String = "", val nome: String = "", val avatar: String? = null, val is_host: Boolean = false)

@Serializable
data class RoomState(
    val code: String,
    val host_user_id: Int = 0,
    val is_host: Boolean = false,
    val current_track: Track? = null,
    val position_seconds: Double = 0.0,
    val is_playing: Boolean = false,
    val timer_remaining_seconds: Int? = null,
    val members_count: Int = 0,
    val members: List<RoomMember> = emptyList(),
)

/**
 * Orar juntos (igual ao site): o anfitrião controla a música; quem entra com o código ouve a mesma música,
 * no mesmo ponto, ao mesmo tempo. Anfitrião envia o estado a cada 5 s; participantes leem a cada 3 s.
 */
class PrayerRoom(private val vm: AppViewModel, private val scope: CoroutineScope) {
    val state = MutableStateFlow<RoomState?>(null)
    val joining = MutableStateFlow(false)
    private var job: Job? = null
    private val api get() = vm.api
    private val player get() = vm.player

    val code get() = state.value?.code
    val isHost get() = state.value?.is_host == true

    fun create(playlistId: String? = null) = launchSafe {
        val cur = player.state.value.trackId
        val r = api.post("prayer_room_create", buildJsonObject {
            playlistId?.toIntOrNull()?.let { put("playlist_id", it) }
            cur?.let { put("current_song_id", it) }
            vm.prayer.remaining.value?.let { put("timer_remaining_seconds", it.toInt()) }
        }).jsonObject
        val code = r["code"]!!.jsonPrimitive.content
        vm.prefs.roomCode = code
        state.value = RoomState(code = code, is_host = true, members_count = 1)
        vm.message.value = "Sala $code criada. Toque em Convidar para chamar outras pessoas."
        start(code, true)
    }

    fun join(input: String) = launchSafe {
        var code = input.trim().uppercase().replace(" ", "")
        if (code.isEmpty()) return@launchSafe
        if (!code.startsWith("ORAR-")) code = "ORAR-$code"
        joining.value = true
        try {
            val s = fetch(code)
            vm.prefs.roomCode = code
            state.value = s
            if (!s.is_host) apply(s, force = true)
            vm.message.value = if (s.is_host) "Você voltou para a sua sala." else "Você entrou na sala $code. A música acompanha o anfitrião."
            start(code, s.is_host)
        } finally { joining.value = false }
    }

    fun leave() {
        val c = code ?: return
        job?.cancel(); job = null
        state.value = null
        vm.prefs.roomCode = null
        scope.launch { runCatching { api.post("prayer_room_leave", buildJsonObject { put("code", c) }) } }
        vm.message.value = "Você saiu da sala."
    }

    /** Ao abrir o app: volta para a sala em que estava. */
    fun resume() {
        val c = vm.prefs.roomCode ?: return
        scope.launch {
            try { val s = fetch(c); state.value = s; start(c, s.is_host) } catch (_: Exception) { vm.prefs.roomCode = null }
        }
    }

    private suspend fun fetch(code: String): RoomState = api.decode(api.get("prayer_room_sync", mapOf("code" to code)))

    /** O anfitrião avisa logo quando muda de música ou pausa. */
    fun hostEvent() { if (isHost) scope.launch { runCatching { push() } } }

    private suspend fun push() {
        val c = code ?: return
        val st = player.state.value
        val r = api.post("prayer_room_sync", buildJsonObject {
            put("code", c)
            st.trackId?.let { put("current_song_id", it) }
            put("position_seconds", player.position / 1000.0)
            put("is_playing", st.isPlaying)
            vm.prayer.remaining.value?.let { put("timer_remaining_seconds", it.toInt()) }
        })
        runCatching { state.value = api.decode<RoomState>(r) }
    }

    private fun start(code: String, host: Boolean) {
        job?.cancel()
        job = scope.launch {
            var fails = 0
            while (state.value?.code == code) {
                try {
                    if (host) push() else { val s = fetch(code); state.value = s; apply(s) }
                    fails = 0
                } catch (e: ApiException) {
                    if (e.status == 404) { state.value = null; vm.prefs.roomCode = null; vm.message.value = "A sala foi encerrada pelo anfitrião."; break }
                    if (++fails == 5) vm.message.value = "Sem conexão com a sala; tentando de novo…"
                } catch (_: Exception) {}
                delay(if (host) 5000 else 3000)
            }
        }
    }

    /** Participante: segue a música, a posição e o play/pausa do anfitrião. */
    private fun apply(s: RoomState, force: Boolean = false) {
        val t = s.current_track ?: return
        val local = vm.repo.track(t.id) ?: t
        val st = player.state.value
        if (st.trackId != t.id) {
            vm.play(listOf(local), 0, "app")
            player.seekTo((s.position_seconds * 1000).toLong())
            if (!s.is_playing) scope.launch { delay(600); if (player.state.value.isPlaying) player.toggle() }
            return
        }
        val drift = kotlin.math.abs(player.position / 1000.0 - s.position_seconds)
        if (force || drift > 2.5) player.seekTo((s.position_seconds * 1000).toLong())
        if (s.is_playing != st.isPlaying) player.toggle()
    }

    private fun launchSafe(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: ApiException) { vm.message.value = e.message } catch (e: Exception) { vm.message.value = "Erro: ${e.message}" }
    }

    fun inviteText(): String {
        val c = code ?: return ""
        return "Vamos orar juntos! Entre na sala $c: ${vm.prefs.server}/?room=$c\n(No app Louvor Player: aba Oração → Orar juntos → digite o código.)"
    }
}
