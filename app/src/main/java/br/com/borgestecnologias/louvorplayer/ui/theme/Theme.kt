package br.com.borgestecnologias.louvorplayer.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

val Gold = Color(0xFFE9C77B)
val Purple = Color(0xFF7C4DFF)
val Bg = Color(0xFF100C18)
val Surface1 = Color(0xFF1A1426)
val Surface2 = Color(0xFF241C33)

/** Temas de cor do site (Opções → Tema). Hue null = automático (cor da capa da música). */
val APP_THEMES = listOf(
    Triple("default", "Ametista", 262f),
    Triple("blue", "Safira", 220f),
    Triple("green", "Esmeralda", 152f),
    Triple("red", "Rubi", 2f),
    Triple("gold", "Ouro", 40f),
    Triple("rose", "Rosa", 335f),
    Triple("auto", "Automático (cor da capa)", null),
)

/** Cor de destaque do tema (Ametista mantém o roxo original). */
fun accentFor(hue: Float): Color =
    if (hue == 262f) Purple else Color.hsl(hue, 0.72f, 0.6f)

@Composable
fun LouvorTheme(accent: Color = Purple, content: @Composable () -> Unit) {
    val primary by animateColorAsState(accent, tween(600), label = "accent")
    val scheme = darkColorScheme(
        primary = primary,
        onPrimary = Color.White,
        secondary = Gold,
        onSecondary = Color(0xFF2A1A00),
        tertiary = Gold,
        background = Bg,
        onBackground = Color(0xFFEDE7F6),
        surface = Bg,
        onSurface = Color(0xFFEDE7F6),
        surfaceVariant = Surface2,
        onSurfaceVariant = Color(0xFFB9AECB),
        surfaceContainer = Surface1,
        surfaceContainerHigh = Surface2,
        surfaceContainerLow = Surface1,
        secondaryContainer = primary.copy(alpha = 0.35f),
        onSecondaryContainer = Color.White,
        error = Color(0xFFFF6B6B),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}
