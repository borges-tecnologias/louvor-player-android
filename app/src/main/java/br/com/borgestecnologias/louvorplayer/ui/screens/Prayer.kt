package br.com.borgestecnologias.louvorplayer.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.borgestecnologias.louvorplayer.data.Playlist
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface2
import coil.compose.AsyncImage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate

@Serializable data class DayMinutes(val date: String, val label: String = "", val minutes: Int = 0)
@Serializable data class PrayerStats(
    val today_minutes: Int = 0, val daily_goal_minutes: Int = 60, val streak_days: Int = 0, val week_total_minutes: Int = 0,
    val weekly_days: List<DayMinutes> = emptyList(), val heatmap: List<DayMinutes> = emptyList(),
    val total_minutes: Int = 0, val total_days: Int = 0, val best_day_minutes: Int = 0,
)

private val PRAYER_RE = Regex("ora[cç][aã]o|adora|culto|instrument", RegexOption.IGNORE_CASE)

/** Aba Oração (igual ao site): tempo de oração, metas, sequência, histórico e Orar juntos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val lib by vm.library.collectAsState()
    val remaining by vm.prayer.remaining.collectAsState()
    val total by vm.prayer.total.collectAsState()
    val now by vm.player.state.collectAsState()
    val logged by vm.prayer.loggedTick.collectAsState()
    val room by vm.room.state.collectAsState()
    val joining by vm.room.joining.collectAsState()
    var goal by remember { mutableIntStateOf(vm.prefs.prayerGoal) }
    var stats by remember { mutableStateOf<PrayerStats?>(null) }
    var dialog by remember { mutableStateOf(false) }
    var goalMenu by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(logged, goal, reload) {
        runCatching { stats = vm.api.decode(vm.api.get("prayer_stats", mapOf("goal" to goal.toString()))) }
    }
    fun manual(min: Int) = vm.act("+$min min registrados hoje. 🙏") {
        vm.api.post("prayer_log", buildJsonObject { put("minutes", min); put("date", LocalDate.now().toString()) }); reload++
    }
    val forPrayer: List<Playlist> = remember(lib) { lib?.playlists.orEmpty().filter { PRAYER_RE.containsMatchIn(it.name) && it.track_count > 0 } }
    val instrumental = remember(lib) { lib?.categories.orEmpty().firstOrNull { PRAYER_RE.containsMatchIn(it.name) && it.track_count > 0 } }

    Column {
        PageHeader("Oração")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Tempo de oração
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        val r = remaining
                        if (r != null && r > 0) {
                            val pct = if (total > 0) 1f - r / total else 0f
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(progress = { pct }, Modifier.size(180.dp), color = Gold, strokeWidth = 8.dp, trackColor = Surface2)
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(vm.prayer.label(), fontSize = 40.sp, fontWeight = FontWeight.Bold)
                                    Text(if (now.isPlaying) "orando…" else "pausado", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("O tempo conta enquanto a música toca. No fim, o volume desce devagar e a música pausa.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(12.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton({ vm.addPrayer(15) }) { Text("+15 min") }
                                OutlinedButton({ vm.addPrayer(30) }) { Text("+30 min") }
                                Button({ vm.player.toggle() }) { Text(if (now.isPlaying) "Pausar" else "Continuar") }
                                TextButton({ vm.setSleep(0) }) { Text("Encerrar") }
                            }
                        } else {
                            Icon(Icons.Rounded.SelfImprovement, null, Modifier.size(56.dp), tint = Gold)
                            Text("Tempo de oração", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Escolha quanto tempo quer orar. A música toca e, no fim, o volume desce devagar até pausar.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(10.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                                listOf(15, 30, 60).forEach { m -> OutlinedButton({ vm.setSleep(m) }) { Text(minutesLabel(m)) } }
                                Button({ dialog = true }) { Text("Outro tempo") }
                            }
                        }
                    }
                }
            }
            // Para orar
            if (forPrayer.isNotEmpty() || instrumental != null) item {
                Column {
                    Text("Para orar", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        forPrayer.forEach { p ->
                            AssistChip({ vm.act { val l = vm.repo.playlistTracks(p.key); if (l.isNotEmpty()) vm.play(l, 0, "pl:${p.key}", shuffle = true) } },
                                { Text(p.name) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(18.dp)) })
                        }
                        instrumental?.let { c ->
                            AssistChip({ val l = vm.repo.byCategory(c.id); if (l.isNotEmpty()) vm.play(l, 0, "cat:${c.id}", shuffle = true) },
                                { Text(c.name) }, leadingIcon = { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(18.dp)) })
                        }
                    }
                }
            }
            // Estatísticas
            item {
                val s = stats
                Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Sua jornada", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Box {
                                TextButton({ goalMenu = true }) { Text("Meta: ${minutesLabel(goal)}/dia") }
                                DropdownMenu(goalMenu, { goalMenu = false }) {
                                    listOf(10, 15, 30, 45, 60, 90, 120, 180).forEach { g ->
                                        DropdownMenuItem({ Text(minutesLabel(g)) }, { goal = g; vm.prefs.prayerGoal = g; goalMenu = false })
                                    }
                                }
                            }
                        }
                        if (s == null) { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Column }
                        Text("Hoje: ${s.today_minutes} de ${s.daily_goal_minutes} min", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { (s.today_minutes.toFloat() / maxOf(1, s.daily_goal_minutes)).coerceAtMost(1f) },
                            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Gold, trackColor = Surface2)
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            Stat(if (s.streak_days > 0) "🔥 ${s.streak_days}" else "0", if (s.streak_days == 1) "dia seguido" else "dias seguidos")
                            Stat("${s.week_total_minutes}", "min na semana")
                            Stat("${s.total_minutes / 60}h${"%02d".format(s.total_minutes % 60)}", "no total")
                        }
                        Spacer(Modifier.height(14.dp))
                        // Últimos 7 dias
                        val max = maxOf(1, s.weekly_days.maxOfOrNull { it.minutes } ?: 1, s.daily_goal_minutes)
                        Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                            s.weekly_days.forEach { d ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (d.minutes > 0) Text("${d.minutes}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Box(Modifier.width(18.dp).height((70f * d.minutes / max).coerceAtLeast(3f).dp).clip(RoundedCornerShape(4.dp))
                                        .background(if (d.minutes >= s.daily_goal_minutes) Gold else MaterialTheme.colorScheme.primary.copy(alpha = if (d.minutes > 0) 1f else .25f)))
                                    Text(d.label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Últimas 12 semanas", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(6.dp))
                        // Heatmap: 12 colunas (semanas) × 7 linhas (dias)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            s.heatmap.chunked(7).forEach { week ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    week.forEach { d ->
                                        val lvl = if (d.minutes <= 0) 0f else (d.minutes.toFloat() / maxOf(1, s.daily_goal_minutes)).coerceIn(0.25f, 1f)
                                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(3.dp))
                                            .background(if (lvl == 0f) Surface2 else Gold.copy(alpha = lvl)))
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("${s.total_days} ${if (s.total_days == 1) "dia" else "dias"} de oração • melhor dia: ${s.best_day_minutes} min",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Text("Orou sem o app? Registre:", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(15, 30, 60).forEach { m -> OutlinedButton({ manual(m) }) { Text("+$m min") } }
                        }
                    }
                }
            }
            // Orar juntos
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Groups, null, tint = Gold)
                            Spacer(Modifier.width(8.dp))
                            Text("Orar juntos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        val r = room
                        if (r == null) {
                            Text("Ouça as mesmas músicas, no mesmo momento, com outras pessoas — cada uma no seu celular.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            Button({ vm.room.create() }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Criar sala") }
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(code, { code = it.uppercase() }, Modifier.weight(1f), singleLine = true,
                                    placeholder = { Text("Código (ex.: ORAR-123)") })
                                Spacer(Modifier.width(8.dp))
                                FilledTonalButton({ vm.room.join(code) }, enabled = code.isNotBlank() && !joining) { Text("Entrar") }
                            }
                        } else {
                            Text(r.code, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Gold)
                            Text(if (r.is_host) "Você é o anfitrião: a música que você tocar, todos ouvem." else "A música acompanha o anfitrião.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            r.current_track?.let { t ->
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Cover(t.artwork, 44.dp); Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(t.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(t.artista, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    }
                                    EqualizerBars(r.is_playing)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("${r.members_count} ${if (r.members_count == 1) "pessoa" else "pessoas"} na sala", style = MaterialTheme.typography.labelLarge)
                            r.members.forEach { m ->
                                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (m.avatar != null) AsyncImage(m.avatar, null, Modifier.size(30.dp).clip(CircleShape))
                                    else Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                                        Text(m.nome.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(m.nome + if (m.is_host) " (anfitrião)" else "")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button({
                                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_TEXT, vm.room.inviteText()), "Convidar para orar"))
                                }) { Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(6.dp)); Text("Convidar") }
                                OutlinedButton({ vm.room.leave() }) { Text(if (r.is_host) "Encerrar sala" else "Sair da sala") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (dialog) PrayerDialog(vm) { dialog = false }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
