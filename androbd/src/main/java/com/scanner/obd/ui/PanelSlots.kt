package com.scanner.obd.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun Stepper(label: String, onStep: (Int) -> Unit) {
    val c = CockpitTokens.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = { onStep(-1) }) { Text("−", color = c.accent, fontSize = 20.sp) }
        TextButton(onClick = { onStep(1) }) { Text("+", color = c.accent, fontSize = 20.sp) }
    }
}

/** The four boxes beside the gauges. Tapping one chooses what it shows. */
@Composable
fun PanelSlots(state: CockpitUiState, modifier: Modifier = Modifier, asList: Boolean = false) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("panel", Context.MODE_PRIVATE) }
    var slots by remember {
        mutableStateOf(DEFAULT_PANEL_SLOTS.mapIndexed { index, fallback -> prefs.getString("slot$index", null) ?: fallback })
    }
    var tankLiters by remember { mutableIntStateOf(prefs.getInt("tank_liters", 50)) }
    var priceCents by remember { mutableIntStateOf(prefs.getInt("price_cents", 600)) }
    var editing by remember { mutableStateOf<Int?>(null) }

    if (asList) Column(modifier) {
        slots.forEachIndexed { index, id ->
            val metric = panelMetric(id, state, tankLiters, priceCents / 100.0)
            val color = when {
                metric.id == "coolant" && state.coolantC >= state.thresholds.maxCoolantC -> c.red
                metric.id == "battery" && state.batteryV > 0 && state.batteryV < state.thresholds.minBatteryV -> c.amber
                else -> c.textPrimary
            }
            ReadingRow(metric, color, Modifier.weight(1f)) { editing = index }
        }
    } else Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in 0..1) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (column in 0..1) {
                    val index = row * 2 + column
                    val metric = panelMetric(slots[index], state, tankLiters, priceCents / 100.0)
                    val color = when {
                        metric.id == "coolant" && state.coolantC >= state.thresholds.maxCoolantC -> c.red
                        metric.id == "battery" && state.batteryV > 0 && state.batteryV < state.thresholds.minBatteryV -> c.amber
                        metric.id == "coolant" || metric.id == "battery" -> c.textSecondary
                        else -> c.accent
                    }
                    BarMetricCard(
                        label = metric.label,
                        value = metric.value,
                        unit = metric.unit,
                        progress = metric.progress,
                        barColor = color,
                        modifier = Modifier.weight(1f).pressable { editing = index },
                    )
                }
            }
        }
    }

    val index = editing ?: return
    AlertDialog(
        onDismissRequest = { editing = null },
        containerColor = c.surface,
        title = { Text("O que mostrar aqui?", color = c.textPrimary, fontSize = 16.sp) },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 210.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item {
                        Stepper("Tanque: $tankLiters L") { step ->
                            tankLiters = (tankLiters + step).coerceIn(20, 150)
                            prefs.edit().putInt("tank_liters", tankLiters).apply()
                        }
                    }
                    item {
                        Stepper(String.format(java.util.Locale.forLanguageTag("pt-BR"), "Combustível: R$ %.2f/L", priceCents / 100.0)) { step ->
                            priceCents = (priceCents + step * 10).coerceIn(100, 1500)
                            prefs.edit().putInt("price_cents", priceCents).apply()
                        }
                    }
                    items(panelOptions(state, tankLiters, priceCents / 100.0), key = { it.id }) { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressable {
                                    slots = slots.toMutableList().also { it[index] = option.id }
                                    prefs.edit().putString("slot$index", option.id).apply()
                                    editing = null
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (option.id == slots[index]) c.accentSoft else Color.Transparent)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(option.label, color = c.textPrimary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${option.value} ${option.unit}", color = c.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (state.sensors.isEmpty()) {
                    Box { Text("Os sensores do carro aparecem aqui com o scanner conectado.", color = c.textSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { editing = null }) { Text("Fechar", color = c.textPrimary) } },
    )
}
