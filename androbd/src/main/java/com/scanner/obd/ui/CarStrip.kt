package com.scanner.obd.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One slim line with the car's readings: RPM and whatever the four panel boxes show. */
@Composable
fun CarStrip(state: CockpitUiState, onClick: () -> Unit, modifier: Modifier = Modifier, stacked: Boolean = false) {
    val c = CockpitTokens.colors
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("panel", Context.MODE_PRIVATE) }
    val tankLiters = prefs.getInt("tank_liters", 50)
    val price = prefs.getInt("price_cents", 600) / 100.0
    val alert = state.activeAlert
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (alert != null) {
            Text(
                alert.message,
                color = if (alert.isCritical) c.red else c.amber,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            return@Row
        }
        Reading("Rotação", if (state.isConnected) formatIntPt(state.rpm) else "--", "rpm", stacked, Modifier.weight(1f))
        DEFAULT_PANEL_SLOTS.forEachIndexed { index, fallback ->
            val metric = panelMetric(prefs.getString("slot$index", null) ?: fallback, state, tankLiters, price)
            Reading(metric.label, metric.value, metric.unit, stacked, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Reading(label: String, value: String, unit: String, stacked: Boolean, modifier: Modifier) {
    val c = CockpitTokens.colors
    val name = @Composable { nameModifier: Modifier ->
        Text(label, color = c.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = nameModifier)
    }
    val reading = @Composable {
        Text(
            "$value $unit",
            color = c.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
    if (stacked) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            name(Modifier)
            reading()
        }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            name(Modifier.weight(1f, fill = false))
            reading()
        }
    }
}
