package br.com.borgestecnologias.louvorplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.com.borgestecnologias.louvorplayer.ui.AppViewModel
import br.com.borgestecnologias.louvorplayer.ui.theme.Gold

/** Texto amigável: 90 → "1 h 30 min". */
fun minutesLabel(m: Int): String = when {
    m < 60 -> "$m min"
    m % 60 == 0 -> "${m / 60} h"
    else -> "${m / 60} h ${m % 60} min"
}

/** Tempo de oração: escolhe quanto tempo a música toca antes de pausar (com o volume descendo no fim). */
@Composable
fun PrayerDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val sleep by vm.prayer.remaining.collectAsState()
    var hours by remember { mutableStateOf("") }
    var mins by remember { mutableStateOf("") }
    val custom = (hours.toIntOrNull() ?: 0) * 60 + (mins.toIntOrNull() ?: 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tempo de oração") },
        text = {
            Column {
                Text("Por quanto tempo a música deve tocar? No fim, o volume desce aos poucos e a música pausa.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                listOf(15, 30, 45, 60, 90, 120, 180).forEach { m ->
                    Text(minutesLabel(m), Modifier.fillMaxWidth().clickable { vm.setSleep(m); onDismiss() }.padding(vertical = 10.dp))
                }
                Spacer(Modifier.height(8.dp))
                Text("Outro tempo", fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(hours, { hours = it.filter(Char::isDigit).take(2) }, Modifier.weight(1f), label = { Text("Horas") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(mins, { mins = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Minutos") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                if (sleep != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("Encerrar o tempo de oração", Modifier.fillMaxWidth().clickable { vm.setSleep(0); onDismiss() }.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton({ vm.setSleep(custom); onDismiss() }, enabled = custom in 1..(24 * 60)) {
                Text(if (custom > 0) "Iniciar ${minutesLabel(custom)}" else "Iniciar", color = if (custom in 1..1440) Gold else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancelar") } },
    )
}
