package br.com.borgestecnologias.louvorplayer.share

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import br.com.borgestecnologias.louvorplayer.data.Track
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface1
import br.com.borgestecnologias.louvorplayer.ui.theme.Surface2
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val prefsJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

private fun loadOpts(ctx: Context): CardOpts = runCatching {
    prefsJson.decodeFromString<CardOpts>(ctx.getSharedPreferences("louvor", Context.MODE_PRIVATE).getString("share_card", null)!!)
}.getOrDefault(CardOpts())

private fun saveOpts(ctx: Context, o: CardOpts) =
    ctx.getSharedPreferences("louvor", Context.MODE_PRIVATE).edit().putString("share_card", prefsJson.encodeToString(o)).apply()

/** Cores para "Cores próprias" (o Android não tem seletor de cor padrão). */
private val CUSTOM_COLORS = listOf(
    "#3b1d6e", "#0b0912", "#1b2370", "#0a4d68", "#1f4d2e", "#6a1329", "#d9467a", "#ff8a5c",
    "#f9a03f", "#e9c77b", "#3a3a3c", "#000000", "#ffffff", "#f6e7d8", "#cfe6ff", "#e6fbd0",
)

private fun parse(hex: String) = Color(android.graphics.Color.parseColor(hex))
private fun grad(colors: List<Int>) = Brush.linearGradient(colors.map { Color(it) })

/** Compartilhar trecho da letra como imagem (WhatsApp, Instagram, Facebook…). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShareCardScreen(vm: AppViewModel, track: Track, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var o by remember { mutableStateOf(loadOpts(ctx)) }
    fun set(n: CardOpts) { o = n; saveOpts(ctx, n) }

    var lyrics by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picked = remember { mutableStateListOf<Int>() }
    var cover by remember { mutableStateOf<Bitmap?>(null) }
    var image by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(track.id) {
        try {
            val text = vm.lyrics(track.id).replace("\r", "")
            val lines = text.split("\n")
            lyrics = lines
            if (text.isBlank()) error = "Esta música não tem letra cadastrada."
            // Pré-seleciona a primeira estrofe (até o limite).
            for ((i, l) in lines.withIndex()) { if (l.isBlank()) { if (picked.isNotEmpty()) break else continue }; if (picked.size < MAX_LINES) picked += i }
        } catch (e: Exception) { error = e.message ?: "Não foi possível carregar a letra." }
        track.cover_art?.let { url ->
            val local = br.com.borgestecnologias.louvorplayer.data.OfflineStore.current?.localCover(url)
            val r = ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(local ?: url).allowHardware(false).size(600).build())
            cover = (r as? SuccessResult)?.drawable?.toBitmap()
            if (cover == null && o.bg == "cover") o = o.copy(bg = "art")
        }
    }
    val chosen = picked.sorted().mapNotNull { lyrics?.getOrNull(it)?.trim()?.takeIf { s -> s.isNotEmpty() } }
    LaunchedEffect(o, chosen, cover) {
        delay(60)
        image = withContext(Dispatchers.Default) { renderCard(track, chosen, o, cover) }
    }

    fun fileName() = track.titulo.replace(Regex("[^\\p{L}\\p{N} -]"), "").trim().ifEmpty { "letra" }
    fun share() {
        val bmp = image ?: return
        scope.launch {
            val f = withContext(Dispatchers.IO) {
                File(ctx.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }.let { dir ->
                    File(dir, "${fileName()}.png").also { out -> out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                }
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
            val send = Intent(Intent.ACTION_SEND).setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_TEXT, "${track.titulo} — ${track.artista}")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, "Compartilhar trecho"))
        }
    }
    fun saveToGallery() {
        val bmp = image ?: return
        if (Build.VERSION.SDK_INT < 29) { vm.message.value = "Neste Android, use Compartilhar e escolha a Galeria."; return }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "${fileName()}.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Louvor Player")
                    }
                    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                    ctx.contentResolver.openOutputStream(uri)!!.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }.isSuccess
            }
            vm.message.value = if (ok) "Imagem salva na galeria (Imagens/Louvor Player)." else "Não foi possível salvar a imagem."
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Voltar") }
            Text("Compartilhar trecho", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton({ set(CardOpts()) }) { Text("Restaurar") }
        }
        // Prévia
        Box(Modifier.fillMaxWidth().height(300.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            image?.let { Image(it.asImageBitmap(), "Prévia do cartão", Modifier.fillMaxHeight().clip(RoundedCornerShape(10.dp))) }
                ?: CircularProgressIndicator()
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Group("Trecho da letra • toque nas linhas (até $MAX_LINES)") {
                Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(12.dp)).background(Surface1)
                    .verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                    lyrics?.forEachIndexed { i, line ->
                        if (line.isBlank()) Spacer(Modifier.height(10.dp)) else {
                            val on = i in picked
                            Text(line, Modifier.fillMaxWidth().clickable {
                                if (on) picked.remove(i) else if (picked.size >= MAX_LINES) vm.message.value = "Máximo de $MAX_LINES linhas." else picked += i
                            }.background(if (on) Gold.copy(alpha = 0.22f) else Color.Transparent).padding(horizontal = 12.dp, vertical = 5.dp),
                                color = if (on) Gold else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            Group("Formato") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FORMATS.forEach { f -> FilterChip(o.format == f.key, { set(o.copy(format = f.key)) }, { Text("${f.label} ${f.hint}") }) }
                }
            }
            Group("Fundo") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (cover != null) Swatch(o.bg == "cover", "Capa da música", Brush.linearGradient(listOf(Surface2, Surface2)), cover) { set(o.copy(bg = "cover")) }
                    val p = palette(track)
                    Swatch(o.bg == "art", "Cores da capa", Brush.linearGradient(listOf(Color(hsl(p.h1, .78f, .58f)), Color(hsl(p.h2, .82f, .32f))))) { set(o.copy(bg = "art")) }
                    THEMES.forEach { th -> Swatch(o.bg == th.key, th.label, grad(th.bg)) { set(o.copy(bg = th.key)) } }
                    Swatch(o.bg == "custom", "Cores próprias", Brush.linearGradient(listOf(parse(o.c1), parse(o.c2))), icon = Icons.Rounded.Palette) { set(o.copy(bg = "custom")) }
                }
                if (o.bg == "custom") {
                    listOf("Cor 1" to o.c1, "Cor 2" to o.c2).forEachIndexed { idx, (label, value) ->
                        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CUSTOM_COLORS.forEach { hex ->
                                Box(Modifier.size(32.dp).clip(CircleShape).background(parse(hex))
                                    .border(if (hex == value) 3.dp else 1.dp, if (hex == value) Gold else Color.White.copy(alpha = .3f), CircleShape)
                                    .clickable { set(if (idx == 0) o.copy(c1 = hex) else o.copy(c2 = hex)) })
                            }
                        }
                    }
                }
            }
            Group("Efeitos") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EFFECTS.forEach { (k, label) ->
                        val on = k in o.effects
                        FilterChip(on, { set(o.copy(effects = if (on) o.effects - k else o.effects + k)) }, { Text(label) })
                    }
                }
            }
            Group("Texto") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FONTS.forEach { (k, label) -> FilterChip(o.font == k, { set(o.copy(font = k)) }, { Text(label) }) }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(o.align == "left", { set(o.copy(align = "left")) }, { Text("Esquerda") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.FormatAlignLeft, null, Modifier.size(18.dp)) })
                    FilterChip(o.align == "center", { set(o.copy(align = "center")) }, { Text("Centro") },
                        leadingIcon = { Icon(Icons.Rounded.FormatAlignCenter, null, Modifier.size(18.dp)) })
                    FilterChip(o.quotes, { set(o.copy(quotes = !o.quotes)) }, { Text("Aspas") })
                    if (cover != null) FilterChip(o.cover, { set(o.copy(cover = !o.cover)) }, { Text("Capa no rodapé") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tamanho do texto", style = MaterialTheme.typography.bodyMedium)
                    Slider(o.scale.toFloat(), { set(o.copy(scale = (it / 5).toInt() * 5)) }, Modifier.weight(1f).padding(horizontal = 8.dp),
                        valueRange = 70f..140f, colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold))
                    Text("${o.scale}%")
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(::saveToGallery, Modifier.weight(1f).height(50.dp), enabled = image != null && chosen.isNotEmpty()) {
                Icon(Icons.Rounded.Download, null); Spacer(Modifier.width(6.dp)); Text("Salvar")
            }
            Button(::share, Modifier.weight(1.4f).height(50.dp), enabled = image != null && chosen.isNotEmpty()) {
                Icon(Icons.Rounded.Share, null); Spacer(Modifier.width(6.dp)); Text("Compartilhar")
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
    content()
}

@Composable
private fun Swatch(active: Boolean, label: String, brush: Brush, image: Bitmap? = null,
                   icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(brush)
            .border(if (active) 3.dp else 1.dp, if (active) Gold else Color.White.copy(alpha = .25f), CircleShape)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        image?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
        icon?.let { Icon(it, label, tint = Color.White) }
    }
}
