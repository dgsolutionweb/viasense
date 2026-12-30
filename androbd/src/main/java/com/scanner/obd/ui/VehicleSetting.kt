package com.scanner.obd.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.roundToInt

/** The next engine size, in litres; null is "not informed", below the smallest one. */
fun stepDisplacement(now: Float?, step: Int): Float? {
    if (now == null) return if (step > 0) 1.0f else null
    val tenths = (now * 10).roundToInt() + step
    return if (tenths < 6) null else tenths.coerceAtMost(80) / 10f
}

/** Engine size, for the settings of both looks. */
@Composable
fun DisplacementSetting(profile: VehicleProfile, onChange: (VehicleProfile) -> Unit, modifier: Modifier = Modifier) {
    val c = CockpitTokens.colors
    val litres = profile.displacementLiters
    // the detail goes under the buttons: the column of the Electric look is narrow
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Cilindrada", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
            EvIconButton(Icons.Rounded.Remove, "Diminuir a cilindrada") { onChange(profile.copy(displacementLiters = stepDisplacement(litres, -1))) }
            Text(
                litres?.let { String.format(Locale.forLanguageTag("pt-BR"), "%.1f L", it) } ?: "--",
                color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1,
                style = TextStyle(fontFeatureSettings = "tnum"), modifier = Modifier.widthIn(min = 52.dp),
            )
            EvIconButton(Icons.Rounded.Add, "Aumentar a cilindrada") { onChange(profile.copy(displacementLiters = stepDisplacement(litres, 1))) }
        }
        Text(
            if (litres == null) "Toque em + para informar. Sem ela, alguns carros não mostram o consumo." else "Usada no cálculo do consumo e no relatório.",
            color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp,
        )
    }
}
