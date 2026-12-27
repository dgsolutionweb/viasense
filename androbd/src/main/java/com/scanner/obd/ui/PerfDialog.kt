package com.scanner.obd.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fr3ts0n.ecu.prot.obd.ObdProt
import kotlinx.coroutines.delay
import java.util.Locale

private fun seconds(ms: Long) = String.format(Locale.forLanguageTag("pt-BR"), "%.1f s", ms / 1000.0)

/** Stopwatch for acceleration, braking and distance runs. */
@Composable
fun PerfDialog(speed: () -> Double?, usesScanner: Boolean, onDismiss: () -> Unit) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("perf", Context.MODE_PRIVATE) }
    var run by remember { mutableStateOf(PerfRun(PerfGoal.ZERO_TO_100)) }
    var shownMs by remember { mutableLongStateOf(0L) }
    var best by remember { mutableLongStateOf(0L) }

    // ask the car only for the speed, so that it answers as often as it can
    DisposableEffect(usesScanner) {
        if (usesScanner) ObdProt.setFixedPid(intArrayOf(0x0D))
        onDispose { if (usesScanner) ObdProt.resetFixedPid() }
    }
    LaunchedEffect(run) {
        best = prefs.getLong(run.goal.name, 0L)
        while (run.resultMs == null) {
            val now = SystemClock.elapsedRealtime()
            speed()?.let { run.sample(now, it) }
            shownMs = run.elapsedMs(now)
            delay(100)
        }
        val result = run.resultMs ?: return@LaunchedEffect
        shownMs = result
        if (best == 0L || result < best) {
            best = result
            prefs.edit().putLong(run.goal.name, result).apply()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PerfGoal.entries.forEach { goal ->
                        TopPillButton(label = goal.label, active = goal == run.goal) {
                            shownMs = 0L
                            run = PerfRun(goal)
                        }
                    }
                }
                Text(
                    seconds(shownMs),
                    color = c.textPrimary,
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    when {
                        run.resultMs != null -> "Tempo aproximado" + if (best > 0) " · melhor ${seconds(best)}" else ""
                        run.running -> "Cronometrando..."
                        run.goal == PerfGoal.FROM_80_TO_120 -> "Começa sozinho ao passar de 80 km/h"
                        run.goal == PerfGoal.BRAKE_100_TO_0 -> "Passe de 100 km/h e freie até parar"
                        else -> "Pare o carro. Começa sozinho ao arrancar"
                    },
                    color = c.textSecondary,
                    fontSize = 13.sp,
                )
                Text("Use só em local fechado e seguro.", color = c.amber, fontSize = 11.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                shownMs = 0L
                run = PerfRun(run.goal)
            }) { Text("Zerar", color = c.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fechar", color = c.textPrimary) } },
    )
}
