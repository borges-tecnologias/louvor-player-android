package br.com.borgestecnologias.louvorplayer.data

import android.content.Context

/** Preferências do app: servidor, sessão e opções de reprodução. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("louvor", Context.MODE_PRIVATE)

    /** Endereço base do servidor, ex.: https://play.israelborges.com.br (sem barra final). */
    var server: String?
        get() = sp.getString("server", null)
        set(v) = sp.edit().putString("server", v).apply()

    var token: String?
        get() = sp.getString("token", null)
        set(v) = sp.edit().putString("token", v).apply()

    /** Iguala o volume entre as músicas (LUFS medido no servidor). */
    var normalize: Boolean
        get() = sp.getBoolean("normalize", true)
        set(v) = sp.edit().putBoolean("normalize", v).apply()

    /** Pula o silêncio do início e do fim das músicas. */
    var skipSilence: Boolean
        get() = sp.getBoolean("skip_silence", true)
        set(v) = sp.edit().putBoolean("skip_silence", v).apply()

    var theme: String
        get() = sp.getString("theme", "default") ?: "default"
        set(v) = sp.edit().putString("theme", v).apply()

    /** Transição suave: segundos de fade no fim e no começo das músicas (0 = desligado). */
    var crossfade: Int
        get() = sp.getInt("crossfade", 0)
        set(v) = sp.edit().putInt("crossfade", v).apply()

    /** Segundos de fade-out ao fim do tempo de oração. */
    var prayerFade: Int
        get() = sp.getInt("prayer_fade", 15)
        set(v) = sp.edit().putInt("prayer_fade", v).apply()

    /** Meta diária de oração (minutos). */
    var prayerGoal: Int
        get() = sp.getInt("prayer_goal", 60)
        set(v) = sp.edit().putInt("prayer_goal", v).apply()

    /** Tamanho da letra no Modo Culto. */
    var worshipSize: Int
        get() = sp.getInt("worship_size", 34)
        set(v) = sp.edit().putInt("worship_size", v).apply()

    /** Músicas ouvidas recentemente (ids, mais recente primeiro). */
    var recents: List<Int>
        get() = sp.getString("recents", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        set(v) = sp.edit().putString("recents", v.take(30).joinToString(",")).apply()

    fun pushRecent(id: Int) { recents = listOf(id) + recents.filter { it != id } }

    /** Sala "Orar juntos" em que o usuário está (para voltar a ela ao reabrir o app). */
    var roomCode: String?
        get() = sp.getString("room", null)
        set(v) = sp.edit().putString("room", v).apply()

    /** Minutos de oração ainda não enviados ao servidor, por dia ("2026-12-12=15;..."). */
    var pendingPrayer: Map<String, Int>
        get() = sp.getString("prayer_pending", "").orEmpty().split(';').mapNotNull {
            val (d, m) = it.split('=').takeIf { p -> p.size == 2 } ?: return@mapNotNull null
            m.toIntOrNull()?.let { n -> d to n }
        }.toMap()
        set(v) = sp.edit().putString("prayer_pending", v.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()

    companion object {
        const val DEFAULT_SERVER = "play.israelborges.com.br"
    }
}
