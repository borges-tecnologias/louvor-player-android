package br.com.borgestecnologias.louvorplayer

import android.app.Application
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import br.com.borgestecnologias.louvorplayer.data.Api
import br.com.borgestecnologias.louvorplayer.data.OfflineStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import br.com.borgestecnologias.louvorplayer.data.Prefs
import br.com.borgestecnologias.louvorplayer.data.Repository
import java.io.File

/** Objetos únicos do app, compartilhados pela interface e pelo serviço de reprodução. */
@OptIn(UnstableApi::class)
class LouvorApp : Application() {
    lateinit var prefs: Prefs
    lateinit var api: Api
    lateinit var repo: Repository
    lateinit var offline: OfflineStore
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    lateinit var prayer: br.com.borgestecnologias.louvorplayer.data.PrayerTimer

    /** Diagnóstico de reprodução: últimos eventos do player (Opções → Diagnóstico). */
    val diag = MutableStateFlow<List<Pair<Long, String>>>(emptyList())
    fun log(event: String) { diag.value = (listOf(System.currentTimeMillis() to event) + diag.value).take(80) }

    /** Sessão de áudio do player (para abrir o equalizador do Android). */
    @Volatile var audioSessionId: Int = 0

    /** Cache das músicas tocadas (até 1 GB): troca rápida de faixa e menos dados móveis. */
    val mediaCache: SimpleCache by lazy {
        SimpleCache(File(cacheDir, "media"), LeastRecentlyUsedCacheEvictor(1024L * 1024 * 1024), StandaloneDatabaseProvider(this))
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        api = Api(prefs)
        repo = Repository(this, api)
        offline = OfflineStore(this, api, scope)
        prayer = br.com.borgestecnologias.louvorplayer.data.PrayerTimer(api, prefs, scope)
    }
}
