package br.com.borgestecnologias.louvorplayer.share

import android.graphics.*
import androidx.core.graphics.ColorUtils
import br.com.borgestecnologias.louvorplayer.data.Track
import kotlinx.serialization.Serializable
import kotlin.math.*

/*
 * Cartão de trecho da letra (mesmo desenho do site: assets/js/features/share-card.js).
 * Formatos, fundos (capa, cores da capa, 16 temas, cores próprias), efeitos e ajustes de texto.
 */

data class CardFormat(val key: String, val label: String, val hint: String, val w: Int, val h: Int)

val FORMATS = listOf(
    CardFormat("story", "Stories", "9:16", 1080, 1920),
    CardFormat("portrait", "Retrato", "4:5", 1080, 1350),
    CardFormat("square", "Quadrado", "1:1", 1080, 1080),
    CardFormat("wide", "Paisagem", "16:9", 1920, 1080),
)

data class CardTheme(val key: String, val label: String, val bg: List<Int>, val ink: Int, val accent: Int, val light: Boolean = false)

private fun c(hex: String) = Color.parseColor(hex)

val THEMES = listOf(
    CardTheme("night", "Noite", listOf(c("#0b0912"), c("#1d1530")), c("#f5efe6"), c("#e9c77b")),
    CardTheme("gold", "Dourado", listOf(c("#3a2808"), c("#1a1204"), c("#0e0a03")), c("#fff6df"), c("#f2cf7a")),
    CardTheme("royal", "Real", listOf(c("#1b2370"), c("#3a1c71"), c("#0b0b2b")), c("#f4f1ff"), c("#ffd56b")),
    CardTheme("ocean", "Oceano", listOf(c("#0a4d68"), c("#06263a"), c("#03121b")), c("#eaf7ff"), c("#6fdcf7")),
    CardTheme("forest", "Floresta", listOf(c("#1f4d2e"), c("#0c2417"), c("#06110b")), c("#eefbe9"), c("#b2e68f")),
    CardTheme("wine", "Vinho", listOf(c("#6a1329"), c("#2b0710"), c("#14030a")), c("#fff0f3"), c("#ffa3ba")),
    CardTheme("sunset", "Pôr do sol", listOf(c("#ff8a5c"), c("#d9467a"), c("#4b1d6b")), c("#ffffff"), c("#ffe7a3")),
    CardTheme("fire", "Fogo", listOf(c("#f9a03f"), c("#d63a1c"), c("#3b0b0b")), c("#fffaf0"), c("#ffe08a")),
    CardTheme("graphite", "Grafite", listOf(c("#3a3a3c"), c("#1c1c1e"), c("#0c0c0d")), c("#f2f2f7"), c("#ffd60a")),
    CardTheme("dawn", "Aurora", listOf(c("#f6e7d8"), c("#e7cfe0")), c("#2a1a2e"), c("#8a4fb3"), true),
    CardTheme("sky", "Céu", listOf(c("#f7fbff"), c("#cfe6ff"), c("#a9d2ff")), c("#11304d"), c("#2f7fd1"), true),
    CardTheme("lavender", "Lavanda", listOf(c("#fbfcdb"), c("#e9defa")), c("#3a2a5a"), c("#7b4fd1"), true),
    CardTheme("rose", "Rosa", listOf(c("#ffe4e8"), c("#f3a6b3")), c("#4a1626"), c("#b02a4f"), true),
    CardTheme("mint", "Menta", listOf(c("#e6fbd0"), c("#a8e6b8")), c("#173b2a"), c("#1f7a4c"), true),
    CardTheme("paper", "Papel", listOf(c("#fbf6ea"), c("#efe4cc")), c("#2b2418"), c("#a0782c"), true),
    CardTheme("white", "Branco", listOf(c("#ffffff"), c("#eef0f4")), c("#15171c"), c("#5b5bd6"), true),
)

val EFFECTS = listOf(
    "lights" to "Luzes", "rays" to "Raios de luz", "stars" to "Estrelas", "waves" to "Ondas",
    "glow" to "Brilho no texto", "grain" to "Granulado", "vignette" to "Vinheta", "frame" to "Moldura",
)

val FONTS = listOf("serif" to "Clássica", "italic" to "Itálica", "modern" to "Moderna", "light" to "Leve")

const val MAX_LINES = 8

@Serializable
data class CardOpts(
    val format: String = "portrait",
    val bg: String = "art",
    val c1: String = "#3b1d6e",
    val c2: String = "#0b0912",
    val effects: List<String> = listOf("lights", "vignette"),
    val font: String = "serif",
    val align: String = "left",
    val scale: Int = 100,
    val quotes: Boolean = true,
    val cover: Boolean = true,
)

/** Cores da capa generativa (igual ao site: util.js → palette). */
data class Palette(val h1: Float, val h2: Float, val x1: Float, val y1: Float, val x2: Float, val y2: Float)

fun palette(t: Track): Palette {
    val seed: Long = t.artwork_seed?.toLongOrNull(16) ?: fnv("${t.artista.trim().lowercase()}|${t.titulo.trim().lowercase()}")
    val h1 = seed % 360
    return Palette(
        h1.toFloat(), ((h1 + 35 + ((seed ushr 9) % 90)) % 360).toFloat(),
        (18 + ((seed ushr 3) % 40)).toFloat(), (16 + ((seed ushr 11) % 36)).toFloat(),
        (52 + ((seed ushr 15) % 36)).toFloat(), (54 + ((seed ushr 19) % 34)).toFloat(),
    )
}

private fun fnv(s: String): Long {
    var h = 0x811c9dc5L
    for (b in s.toByteArray(Charsets.UTF_8)) { h = h xor (b.toLong() and 0xff); h = (h * 0x01000193L) and 0xffffffffL }
    return h
}

fun hsl(h: Float, s: Float, l: Float, a: Float = 1f): Int =
    ColorUtils.setAlphaComponent(ColorUtils.HSLToColor(floatArrayOf(h, s, l)), (a * 255).roundToInt())

/** Aleatório com semente (mulberry32): os efeitos ficam iguais a cada redesenho da mesma música. */
private class Rng(seed: Int) {
    private var a = seed
    fun next(): Float {
        a += 0x6d2b79f5
        var x = (a xor (a ushr 15)) * (1 or a)
        x = (x + ((x xor (x ushr 7)) * (61 or x))) xor x
        return (((x xor (x ushr 14)).toLong() and 0xffffffffL) / 4294967296.0).toFloat()
    }
}

private fun white(a: Float) = Color.argb((a.coerceIn(0f, 1f) * 255).roundToInt(), 255, 255, 255)
private fun withAlpha(c: Int, a: Float) = ColorUtils.setAlphaComponent(c, (a.coerceIn(0f, 1f) * 255).roundToInt())

private val grainTile: Bitmap by lazy {
    val r = Rng(7)
    val px = IntArray(160 * 160) { val v = (r.next() * 255).toInt(); Color.rgb(v, v, v) }
    Bitmap.createBitmap(px, 160, 160, Bitmap.Config.ARGB_8888)
}

/**
 * Fonte com serifa do próprio Android (Noto Serif). Lida direto do sistema porque alguns fabricantes
 * (ex.: Motorola) trocam a "serif" padrão pela fonte do tema, que não tem serifa.
 */
private fun systemSerif(file: String, style: Int): Typeface =
    runCatching { java.io.File("/system/fonts/$file").takeIf { it.exists() }?.let { Typeface.createFromFile(it) } }.getOrNull()
        ?: Typeface.create(Typeface.SERIF, style)

private val SERIF_REGULAR by lazy { systemSerif("NotoSerif-Regular.ttf", Typeface.NORMAL) }
private val SERIF_ITALIC by lazy { systemSerif("NotoSerif-Italic.ttf", Typeface.ITALIC) }
private val SERIF_BOLD_ITALIC by lazy { systemSerif("NotoSerif-BoldItalic.ttf", Typeface.BOLD_ITALIC) }

private fun typeface(font: String): Typeface = when (font) {
    "italic" -> SERIF_ITALIC
    "modern" -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    "light" -> Typeface.create("sans-serif-light", Typeface.NORMAL)
    else -> SERIF_REGULAR
}

private val SANS_BOLD = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
private val SANS_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)

private fun luminance(color: Int) = ColorUtils.calculateLuminance(color)

/** Desenha o cartão. [cover] = capa real da música (opcional). */
fun renderCard(t: Track, lines: List<String>, o: CardOpts, cover: Bitmap?): Bitmap {
    val f = FORMATS.firstOrNull { it.key == o.format } ?: FORMATS[1]
    val W = f.w.toFloat(); val H = f.h.toFloat()
    val bmp = Bitmap.createBitmap(f.w, f.h, Bitmap.Config.ARGB_8888)
    val cv = Canvas(bmp)
    val u = min(W, H) / 1080f
    val wide = W > H
    val fx = o.effects.toSet()
    val rand = Rng(t.id * 9973 + 17)
    val p = palette(t)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun reset() { paint.reset(); paint.isAntiAlias = true; paint.isFilterBitmap = true }

    /* --- Fundo --- */
    var ink = Color.WHITE
    var accent = c("#ffe2a6")
    var light = false
    fun linear(stops: List<Int>) {
        reset()
        paint.shader = LinearGradient(0f, 0f, W * 0.45f, H, stops.toIntArray(),
            FloatArray(stops.size) { it / (stops.size - 1f) }, Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, paint)
    }
    fun orb(x: Float, y: Float, r: Float, color: Int, mode: PorterDuff.Mode? = null) {
        reset()
        paint.shader = RadialGradient(x, y, max(r, 1f), color, withAlpha(color, 0f), Shader.TileMode.CLAMP)
        mode?.let { paint.xfermode = PorterDuffXfermode(it) }
        cv.drawRect(0f, 0f, W, H, paint)
    }
    val theme = THEMES.firstOrNull { it.key == o.bg }
    when {
        o.bg == "cover" && cover != null -> {
            val tiny = Bitmap.createScaledBitmap(cover, 18, 18, true)
            val side = max(W, H) * 1.15f
            reset()
            cv.drawBitmap(tiny, null, RectF((W - side) / 2, (H - side) / 2, (W + side) / 2, (H + side) / 2), paint)
            cv.drawColor(Color.argb(107, 0, 0, 0))
            accent = hsl(p.h1, 0.9f, 0.8f)
        }
        o.bg == "custom" -> {
            val a = runCatching { c(o.c1) }.getOrDefault(c("#3b1d6e")); val b = runCatching { c(o.c2) }.getOrDefault(c("#0b0912"))
            linear(listOf(a, b))
            light = (luminance(a) + luminance(b)) / 2 > 0.45
            ink = if (light) c("#14141a") else Color.WHITE
            accent = if (light) Color.argb(191, 20, 20, 26) else Color.argb(217, 255, 255, 255)
        }
        theme != null -> { linear(theme.bg); ink = theme.ink; accent = theme.accent; light = theme.light }
        else -> {
            linear(listOf(hsl(p.h1, 0.42f, 0.16f), hsl(p.h2, 0.48f, 0.08f)))
            orb(p.x1 / 100 * W, p.y1 / 100 * H, max(W, H) * 0.6f, hsl(p.h1, 0.78f, 0.58f, 0.8f))
            orb(p.x2 / 100 * W, p.y2 / 100 * H, max(W, H) * 0.55f, hsl(p.h2, 0.82f, 0.52f, 0.7f))
            cv.drawColor(Color.argb(71, 0, 0, 0))
        }
    }

    /* --- Efeitos de fundo --- */
    if ("rays" in fx) {
        val cx = W * (0.25f + rand.next() * 0.5f); val cy = -H * 0.08f
        val n = 9
        val len = hypot(W, H) * 1.2f
        for (i in 0 until n) {
            val a0 = (PI * (0.15 + (i.toDouble() / n) * 0.7)).toFloat() + (rand.next() - 0.5f) * 0.08f
            val spread = 0.025f + rand.next() * 0.05f
            reset()
            paint.shader = LinearGradient(cx, cy, cx + cos(a0) * len * 0.8f, cy + sin(a0) * len * 0.8f,
                white(if (light) 0.55f else 0.22f), white(0f), Shader.TileMode.CLAMP)
            if (!light) paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
            val path = Path().apply {
                moveTo(cx, cy)
                lineTo(cx + cos(a0 - spread) * len, cy + sin(a0 - spread) * len)
                lineTo(cx + cos(a0 + spread) * len, cy + sin(a0 + spread) * len)
                close()
            }
            cv.drawPath(path, paint)
        }
        orb(cx, cy + H * 0.05f, max(W, H) * 0.35f, white(if (light) 0.6f else 0.25f), if (light) null else PorterDuff.Mode.ADD)
    }
    if ("lights" in fx) {
        repeat(16) {
            val x = rand.next() * W; val y = rand.next() * H; val r = (30 + rand.next() * 120) * u
            val a = (if (light) 0.35f else 0.18f) + rand.next() * 0.2f
            reset()
            paint.shader = RadialGradient(x, y, r, intArrayOf(white(a), white(a * 0.5f), white(0f)), floatArrayOf(0f, 0.65f, 1f), Shader.TileMode.CLAMP)
            if (!light) paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            cv.drawCircle(x, y, r, paint)
        }
    }
    if ("stars" in fx) {
        reset()
        val starColor = if (light) Color.argb(89, 40, 40, 60) else Color.WHITE
        repeat(140) {
            val x = rand.next() * W; val y = rand.next() * H; val r = (0.8f + rand.next() * 2.6f) * u
            paint.color = withAlpha(starColor, Color.alpha(starColor) / 255f * (0.25f + rand.next() * 0.7f))
            cv.drawCircle(x, y, r, paint)
        }
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2 * u
        paint.color = withAlpha(if (light) Color.argb(102, 40, 40, 60) else Color.WHITE, 0.7f * (if (light) 0.4f else 1f))
        repeat(7) {
            val x = rand.next() * W; val y = rand.next() * H * 0.7f; val s = (10 + rand.next() * 18) * u
            cv.drawLine(x - s, y, x + s, y, paint); cv.drawLine(x, y - s, x, y + s, paint)
        }
    }
    if ("waves" in fx) {
        for (k in 0 until 3) {
            val base = H * (0.8f + k * 0.06f); val amp = (26 + k * 10) * u; val len = W / (1.2f + k * 0.4f)
            val ph = rand.next() * PI.toFloat() * 2
            val path = Path().apply {
                moveTo(0f, H)
                var x = 0f
                while (x <= W) { lineTo(x, base + sin(x / len * PI.toFloat() * 2 + ph) * amp); x += 8 }
                lineTo(W, H); close()
            }
            reset()
            paint.color = if (light) white(0.35f - k * 0.06f) else white(0.07f + k * 0.025f)
            cv.drawPath(path, paint)
        }
    }
    if ("vignette" in fx) {
        reset()
        val inner = min(W, H) * 0.35f; val outer = hypot(W, H) * 0.62f
        val dark = if (light) Color.argb(46, 0, 0, 0) else Color.argb(153, 0, 0, 0)
        paint.shader = RadialGradient(W / 2, H / 2, outer, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, dark),
            floatArrayOf(0f, inner / outer, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, W, H, paint)
    }
    if ("grain" in fx) {
        reset()
        paint.shader = BitmapShader(grainTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        paint.alpha = ((if (light) 0.07f else 0.09f) * 255).roundToInt()
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
        cv.drawRect(0f, 0f, W, H, paint)
    }
    val framed = "frame" in fx
    if (framed) {
        val m = 44 * u
        reset(); paint.style = Paint.Style.STROKE
        paint.color = withAlpha(accent, Color.alpha(accent) / 255f * 0.55f); paint.strokeWidth = 3 * u
        cv.drawRoundRect(RectF(m, m, W - m, H - m), 28 * u, 28 * u, paint)
        paint.color = withAlpha(accent, Color.alpha(accent) / 255f * 0.25f); paint.strokeWidth = 1.5f * u
        val m2 = m + 14 * u
        cv.drawRoundRect(RectF(m2, m2, W - m2, H - m2), 20 * u, 20 * u, paint)
    }

    /* --- Texto --- */
    val pad = (if (wide) 150 else 110) * u
    val center = o.align == "center"
    val x0 = if (center) W / 2 else pad
    val align = if (center) Paint.Align.CENTER else Paint.Align.LEFT
    val footerH = 260 * u
    val top = (if (o.quotes) 300 else 150) * u + (if (framed) 20 * u else 0f)
    val areaH = H - top - footerH - 60 * u

    if (o.quotes) {
        reset()
        paint.color = withAlpha(accent, Color.alpha(accent) / 255f * 0.9f)
        paint.typeface = SERIF_BOLD_ITALIC
        paint.textSize = 220 * u; paint.textAlign = align
        cv.drawText("“", if (center) W / 2 else pad - 20 * u, 300 * u + (if (framed) 20 * u else 0f), paint)
    }

    val maxW = W - pad * 2
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = typeface(o.font); textAlign = align; color = ink }
    var size = (84 * u * (if (H / W > 1.5f) 1.2f else 1f) * (o.scale / 100f)).roundToInt() + 4f
    val minSize = 30 * u
    val src = lines.ifEmpty { listOf("Selecione as linhas da letra") }
    fun wrap(fs: Float): List<String> {
        text.textSize = fs
        val out = mutableListOf<String>()
        for (line in src) {
            var cur = ""
            for (w in line.split(Regex("\\s+"))) {
                val test = if (cur.isEmpty()) w else "$cur $w"
                if (text.measureText(test) > maxW && cur.isNotEmpty()) { out += cur; cur = w } else cur = test
            }
            out += cur
        }
        return out
    }
    var wrapped: List<String>
    do { size -= 4; wrapped = wrap(size) } while (wrapped.size * size * 1.36f > areaH && size > minSize)
    text.textSize = size
    val lh = size * 1.36f
    var y = top + size + max(0f, (areaH - wrapped.size * lh) / 2)
    when {
        "glow" in fx -> text.setShadowLayer(26 * u, 0f, 0f, if (light) Color.argb(242, 255, 255, 255) else accent)
        !light -> text.setShadowLayer(12 * u, 0f, 3 * u, Color.argb(89, 0, 0, 0))
    }
    for (l in wrapped) { cv.drawText(l, x0, y, text); if ("glow" in fx) cv.drawText(l, x0, y, text); y += lh }

    /* --- Rodapé: capa, título, artista e assinatura --- */
    val fy = H - footerH + (if (framed) -10 * u else 0f)
    val thumb = if (o.cover && cover != null) (if (center) 96 else 120) * u else 0f
    var tx = x0
    val textMax = maxW - (if (thumb > 0) thumb + 30 * u else 0f)
    if (thumb > 0 && cover != null) {
        val bx = if (center) W / 2 - thumb / 2 else pad
        val by = if (center) fy - 40 * u else fy + 30 * u
        val rect = RectF(bx, by, bx + thumb, by + thumb)
        reset(); paint.color = Color.BLACK; paint.setShadowLayer(16 * u, 0f, 0f, Color.argb(89, 0, 0, 0))
        cv.drawRoundRect(rect, 18 * u, 18 * u, paint)
        cv.save()
        cv.clipPath(Path().apply { addRoundRect(rect, 18 * u, 18 * u, Path.Direction.CW) })
        reset(); cv.drawBitmap(cover, null, rect, paint)
        cv.restore()
        if (!center) tx = pad + thumb + 30 * u
    }
    reset(); paint.color = accent
    if (thumb == 0f) cv.drawRect(if (center) W / 2 - 45 * u else pad, fy, (if (center) W / 2 - 45 * u else pad) + 90 * u, fy + 6 * u, paint)
    val ty = when {
        thumb == 0f -> fy + 72 * u
        center -> fy - 40 * u + thumb + 58 * u
        else -> fy + 30 * u + thumb / 2 - 14 * u
    }
    val foot = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = align; color = ink }
    foot.typeface = SANS_BOLD; foot.textSize = 44 * u
    cv.drawText(ellipsize(foot, t.titulo, textMax), tx, ty, foot)
    foot.typeface = SANS_MEDIUM; foot.textSize = 36 * u; foot.color = withAlpha(ink, 0.78f)
    cv.drawText(ellipsize(foot, t.artista, textMax), tx, ty + 50 * u, foot)
    foot.typeface = SANS_BOLD; foot.textSize = 26 * u; foot.color = withAlpha(ink, 0.5f)
    if (center) cv.drawText("Louvor Player", W / 2, H - 50 * u - (if (framed) 20 * u else 0f), foot)
    else { foot.textAlign = Paint.Align.RIGHT; cv.drawText("Louvor Player", W - pad, H - 56 * u - (if (framed) 20 * u else 0f), foot) }
    return bmp
}

private fun ellipsize(p: Paint, text: String, max: Float): String {
    if (p.measureText(text) <= max) return text
    var s = text
    while (s.length > 1 && p.measureText("$s…") > max) s = s.dropLast(1)
    return "$s…"
}
