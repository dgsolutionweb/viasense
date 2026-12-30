package com.scanner.obd.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A button as tall as a finger. [filled] is for the main action of the card it sits in. */
@Composable
internal fun BigButton(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false,
    tint: Color = CockpitTokens.colors.textPrimary,
    onClick: () -> Unit,
) {
    val c = CockpitTokens.colors
    val color = if (filled) c.onAccent else tint
    Row(
        modifier
            .height(50.dp)
            .pressable(onClick = onClick)
            .clip(RoundedCornerShape(10.dp))
            .background(if (filled) c.accent else c.surfaceElevated)
            .padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(23.dp))
        Text(label, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun BigIconButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 26.dp, onClick: () -> Unit) {
    Box(modifier.size(50.dp).pressable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = CockpitTokens.colors.textPrimary, modifier = Modifier.size(size))
    }
}
