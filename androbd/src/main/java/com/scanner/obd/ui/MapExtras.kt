package com.scanner.obd.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The road sign, the same by day and by night so that it is recognized without reading. */
@Composable
fun SpeedSign(limit: Int, modifier: Modifier = Modifier, size: Dp = 58.dp) {
    Box(
        modifier.size(size).clip(CircleShape).background(Color.White).border(size * 0.11f, Color(0xFFD3232B), CircleShape)
            .clearAndSetSemantics { contentDescription = "Limite da via: $limit quilômetros por hora" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "$limit", color = Color(0xFF111213), fontSize = (size.value * if (limit > 99) 0.32f else 0.4f).sp, fontWeight = FontWeight.Bold,
            maxLines = 1, softWrap = false, style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

/** Red once the car is faster than the sign. */
@Composable
fun speedColor(state: CockpitUiState): Color {
    val c = CockpitTokens.colors
    val limit = state.roadLimitKmh ?: return c.textPrimary
    return if ((state.shownSpeed() ?: 0) > limit) c.red else c.textPrimary
}

/** Main action in the colours of whichever look is on. */
@Composable
fun AccentButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Box(
        modifier.height(50.dp).pressable(onClick = onClick).clip(RoundedCornerShape(10.dp)).background(c.accent).padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = c.onAccent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Saving the map around the car, for the settings of both looks. */
@Composable
fun OfflineMapSetting(modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val offline by OfflineMaps.state.collectAsState()
    var noPosition by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { OfflineMaps.refresh(context) }
    Column(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Mapa sem internet", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        noPosition -> "Aguardando o GPS."
                        offline.message != null -> offline.message.orEmpty()
                        offline.percent != null -> "Baixando $OFFLINE_RADIUS_KM km em volta de você"
                        offline.areas > 0 -> "${offline.areas} ${if (offline.areas == 1) "região salva" else "regiões salvas"}, ${offline.megabytes} MB"
                        else -> "Salva $OFFLINE_RADIUS_KM km em volta de onde você está, até 50 MB"
                    },
                    color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp,
                )
            }
            if (offline.percent != null) {
                Text("${offline.percent}%", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
                EvButton("Cancelar") { OfflineMaps.cancel(context) }
            } else {
                if (offline.areas > 0) EvButton("Apagar", tint = c.red) { OfflineMaps.deleteAll(context) }
                AccentButton("Salvar") {
                    val here = LastFix.freshOrKnown(context)
                    noPosition = here == null
                    if (here != null) OfflineMaps.download(context, here.latitude, here.longitude)
                }
            }
        }
        Text("Sem internet, o mapa e a sua posição aparecem. A busca e novas rotas ainda precisam de conexão.", color = c.textSecondary, fontSize = 12.sp, lineHeight = 16.sp)
    }
}
