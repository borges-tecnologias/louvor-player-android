package br.com.borgestecnologias.louvorplayer.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

/**
 * Tempo de Oração (igual ao site): conta enquanto a música toca; no fim, o volume desce aos poucos e pausa.
 * O tempo orado vai para o servidor (prayer_log, sequência e estatísticas) e o restante sincroniza entre aparelhos.
 */
class PrayerTimer(private val api: Api, private val prefs: Prefs, private val scope: CoroutineScope) {
    private val _remaining = MutableStateFlow<Float?>(null)
    /** Segundos restantes (null = desligado). */
    val remaining: StateFlow<Float?> = _remaining
    private val _total = MutableStateFlow(0)
    val total: StateFlow<Int> = _total
    private var logged = 0
    private var lastSynced: Int? = null

    /** Aviso para a interface ("terminou", "registrado"...). */
    val events = MutableStateFlow<String?>(null)
    /** Muda quando há minutos novos registrados (a tela de Oração recarrega as estatísticas). */
    val loggedTick = MutableStateFlow(0)

    val active get() = (_remaining.value ?: 0f) > 0f

    init {
        scope.launch {
            while (true) {
                delay(60_000)
                val r = _remaining.value?.toInt()
                if (active && r != lastSynced) { save(); logElapsed() }
                flushPending()
            }
        }
    }

    fun start(minutes: Int) {
        logElapsed()
        if (minutes <= 0) return cancel()
        _total.value = minutes * 60
        _remaining.value = minutes * 60f
        logged = 0
        save()
    }

    fun addMinutes(m: Int) {
        if (!active) return start(m)
        _total.value += m * 60
        _remaining.value = (_remaining.value ?: 0f) + m * 60
        save()
    }

    fun cancel() {
        logElapsed()
        clear()
        save()
    }

    private fun clear() { _total.value = 0; _remaining.value = null; logged = 0 }

    /** Chamado pelo serviço a cada segundo de música tocando. Devolve true quando terminou. */
    fun tick(seconds: Float): Boolean {
        val r = _remaining.value ?: return false
        val left = (r - seconds).coerceAtLeast(0f)
        _remaining.value = left
        return left <= 0f
    }

    /** Fim do tempo: registra, limpa e avisa. */
    fun finish() {
        val minutes = (_total.value / 60f).toInt()
        logElapsed(final = true)
        clear()
        save()
        events.value = "Seu tempo de oração terminou ($minutes min). Deus abençoe! 🙏"
    }

    /** Restaura o tempo salvo no servidor (outro aparelho) sem começar a tocar. */
    fun restore(remainingSeconds: Int?) {
        if (active || remainingSeconds == null || remainingSeconds <= 0) return
        _total.value = remainingSeconds; _remaining.value = remainingSeconds.toFloat(); logged = 0
    }

    private fun today() = LocalDate.now().toString()

    private fun logElapsed(final: Boolean = false) {
        val total = _total.value
        if (total <= 0) return
        val elapsed = ((total - (_remaining.value ?: 0f)) / 60f + if (final) 0.5f else 0f).toInt()
        val delta = elapsed - logged
        if (delta < 1) return
        logged += delta
        val date = today()
        scope.launch {
            try {
                api.post("prayer_log", buildJsonObject { put("minutes", delta); put("date", date) })
                loggedTick.value++
            } catch (e: ApiException) {
                if (e.status == 422) return@launch
                prefs.pendingPrayer = prefs.pendingPrayer.toMutableMap().apply { put(date, (get(date) ?: 0) + delta) }
            }
        }
    }

    /** Minutos orados sem internet: envia quando a conexão volta. */
    suspend fun flushPending() {
        val pend = prefs.pendingPrayer.toMutableMap()
        if (pend.isEmpty()) return
        var changed = false
        for ((date, minutes) in pend.toMap()) {
            try {
                api.post("prayer_log", buildJsonObject { put("minutes", minutes); put("date", date) })
                pend.remove(date); changed = true
            } catch (e: ApiException) {
                if (e.status == 422) { pend.remove(date); changed = true } else break
            }
        }
        prefs.pendingPrayer = pend
        if (changed) loggedTick.value++
    }

    private fun save() {
        val r = _remaining.value?.toInt()
        lastSynced = r
        val hours = if (active) maxOf(1, (_total.value + 3599) / 3600) else 0
        scope.launch {
            runCatching {
                api.post("save_prayer_timer", buildJsonObject {
                    put("hours", hours)
                    if (r != null && r > 0) put("remaining_seconds", r) else put("remaining_seconds", kotlinx.serialization.json.JsonNull)
                })
            }
        }
    }

    /** Texto do tempo restante: "12:34" ou "1:02:03". */
    fun label(): String {
        val s = (_remaining.value ?: 0f).toLong()
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}
