package com.scanner.obd.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CockpitCard(
    modifier: Modifier = Modifier,
    accentLeftColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val c = CockpitTokens.colors
    val shape = RoundedCornerShape(16.dp)
    // the electric look lays things straight on the background
    val chrome = if (LocalAppLook.current == AppLook.ELECTRIC) modifier else modifier
        .clip(shape)
        .background(c.surface)
        .border(BorderStroke(1.dp, c.border), shape)
    val baseModifier = chrome
        .let { m ->
            if (onClick != null) m.clickable(onClick = onClick) else m
        }

    Box(modifier = baseModifier) {
        if (accentLeftColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.5.dp)
                    .fillMaxHeight()
                    .background(accentLeftColor),
            )
        }
        content()
    }
}

@Composable
fun TopStatusBar(
    state: CockpitUiState,
    showBattery: Boolean = false,
    showClock: Boolean = true,
    trailing: @Composable RowScope.() -> Unit,
) {
    val c = CockpitTokens.colors
    val statusDotColor = when {
        state.sourceMode == DataSourceMode.GPS_MULTIMEDIA -> if (state.gpsReady) c.emerald else c.accent
        state.isConnected -> c.emerald
        else -> c.red
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(statusDotColor),
            )
            Text(
                text = state.connectionLabel,
                color = c.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            if (showBattery && state.batteryV > 5f) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.BatteryChargingFull,
                    contentDescription = "Tensão da bateria",
                    tint = c.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "${formatDecimal(state.batteryV)} V",
                    color = c.textSecondary,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }

        if (showClock) {
            Text(
                text = state.currentTime,
                color = c.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = trailing,
        )
    }
}

@Composable
fun TopIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = CockpitTokens.colors.textSecondary,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun TopPillButton(
    label: String,
    icon: ImageVector? = null,
    dotColor: Color? = null,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    val c = CockpitTokens.colors
    val bg = if (active) c.accentSoft else c.surface
    val border = if (active) c.accent else c.border
    val fg = if (active) c.accent else c.textPrimary
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun SideDock(
    state: CockpitUiState,
    selectedTab: CockpitTab,
    onSelect: (CockpitTab) -> Unit,
    onOpenQuickPanel: () -> Unit,
) {
    val c = CockpitTokens.colors
    val dockItems = listOf(
        CockpitTab.COCKPIT to Icons.Outlined.Home,
        CockpitTab.PANEL to Icons.Outlined.Dashboard,
        CockpitTab.SCANNER to Icons.Outlined.DirectionsCar,
        CockpitTab.MEDIA to Icons.Outlined.MusicNote,
        CockpitTab.PHONE to Icons.Outlined.Call,
        CockpitTab.TRIP to Icons.Outlined.Route,
    )
    Surface(
        color = c.navBar,
        modifier = Modifier
            .width(72.dp)
            .fillMaxHeight(),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top: Clock + OBD status dot
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenQuickPanel)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = state.currentTime,
                        color = c.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        state.sourceMode == DataSourceMode.GPS_MULTIMEDIA -> if (state.gpsReady) c.emerald else c.accent
                                        state.isConnected -> c.emerald
                                        else -> c.red
                                    },
                                ),
                        )
                        Text(
                            text = if (state.batteryV > 5f) "${formatDecimal(state.batteryV)}V" else state.sourceMode.badge,
                            color = c.textSecondary,
                            fontSize = 9.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }

                // Middle: Navigation icons (large touch targets for driving)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    dockItems.forEach { (tab, icon) ->
                        val isSelected = tab == selectedTab
                        val tint = if (isSelected) c.accent else c.textSecondary
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) c.accentSoft else Color.Transparent)
                                .clickable { onSelect(tab) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, tab.label, tint = tint, modifier = Modifier.size(22.dp))
                            if (tab == CockpitTab.SCANNER && state.dtcCodes.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 6.dp, end = 6.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(c.amber),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = state.dtcCodes.size.toString(),
                                        color = Color(0xFF1F1300),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom: App Drawer + Quick Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selectedTab == CockpitTab.APPS) c.accentSoft else Color.Transparent)
                            .clickable { onSelect(CockpitTab.APPS) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Apps,
                            "Apps",
                            tint = if (selectedTab == CockpitTab.APPS) c.accent else c.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenQuickPanel),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Settings,
                            "Painel Rápido",
                            tint = c.textSecondary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // Right hairline divider
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(c.border),
            )
        }
    }
}

@Composable
fun BottomNavBar(
    selectedTab: CockpitTab,
    dtcCount: Int,
    onSelect: (CockpitTab) -> Unit,
) {
    val c = CockpitTokens.colors
    Surface(
        color = c.navBar,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(c.border),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CockpitTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val color = if (isSelected) c.accent else c.textSecondary
                    val icon = when (tab) {
                        CockpitTab.COCKPIT -> Icons.Outlined.Speed
                        CockpitTab.PANEL -> Icons.Outlined.Dashboard
                        CockpitTab.SCANNER -> Icons.Outlined.DirectionsCar
                        CockpitTab.MEDIA -> Icons.Outlined.MusicNote
                        CockpitTab.PHONE -> Icons.Outlined.Call
                        CockpitTab.TRIP -> Icons.Outlined.Route
                        CockpitTab.APPS -> Icons.Outlined.Apps
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = { onSelect(tab) },
                            ),
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .width(96.dp)
                                    .height(2.5.dp)
                                    .background(c.accent),
                            )
                        }
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = tab.label,
                                    tint = color,
                                    modifier = Modifier.size(18.dp),
                                )
                                if (tab == CockpitTab.SCANNER && dtcCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(c.amber),
                                    )
                                }
                            }
                            Text(
                                text = tab.label,
                                color = color,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ArcSpeedGauge(
    value: Int,
    maxValue: Int,
    unit: String,
    modifier: Modifier = Modifier,
    valueFontSize: Int = 46,
    showMinMaxLabels: Boolean = false,
) {
    val c = CockpitTokens.colors
    val animated by animateFloatAsState(
        targetValue = (value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360),
        label = "speedArc",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokeWidth = size.minDimension * 0.068f
            val arcSize = Size(size.minDimension - strokeWidth, size.minDimension - strokeWidth)
            val topLeft = Offset(
                (size.width - arcSize.width) / 2f,
                (size.height - arcSize.height) / 2f,
            )
            val startAngle = 138f
            val totalSweep = 264f

            // Track
            drawArc(
                color = c.gaugeTrack,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Active progress
            drawArc(
                color = c.accent,
                startAngle = startAngle,
                sweepAngle = totalSweep * animated,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value.toString(),
                color = c.textPrimary,
                fontSize = valueFontSize.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = unit,
                color = c.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        if (showMinMaxLabels) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.68f)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("0", color = c.textSecondary, fontSize = 10.sp)
                Text(maxValue.toString(), color = c.textSecondary, fontSize = 10.sp)
            }
        }
    }
}

@Composable
fun ArcRpmGauge(
    rpm: Int,
    maxRpm: Int = 7000,
    segmented: Boolean = false,
    modifier: Modifier = Modifier,
    valueFontSize: Int = 34,
) {
    val c = CockpitTokens.colors
    val animated by animateFloatAsState(
        targetValue = (rpm.toFloat() / maxRpm.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360),
        label = "rpmArc",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val strokeWidth = size.minDimension * if (segmented) 0.065f else 0.042f
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = diameter / 2f
            val startAngle = 138f
            val totalSweep = 264f

            if (segmented) {
                val segments = 28
                val gap = 2.6f
                val segSweep = (totalSweep - gap * (segments - 1)) / segments
                val activeSegments = (animated * segments).roundToInt()
                for (i in 0 until segments) {
                    val fraction = i.toFloat() / (segments - 1)
                    val zoneColor = when {
                        fraction >= 0.85f -> c.red
                        fraction >= 0.72f -> c.amber
                        else -> c.accent
                    }
                    val color = when {
                        i < activeSegments -> zoneColor
                        fraction >= 0.85f -> c.red.copy(alpha = 0.7f)
                        fraction >= 0.72f -> c.amber.copy(alpha = 0.65f)
                        else -> c.gaugeTrack
                    }
                    drawArc(
                        color = color,
                        startAngle = startAngle + i * (segSweep + gap),
                        sweepAngle = segSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                    )
                }
            } else {
                drawArc(
                    color = c.gaugeTrack,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                // Redline amber/red zone arcs
                drawArc(
                    color = c.amber,
                    startAngle = startAngle + totalSweep * 0.72f,
                    sweepAngle = totalSweep * 0.13f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                drawArc(
                    color = c.red,
                    startAngle = startAngle + totalSweep * 0.85f,
                    sweepAngle = totalSweep * 0.15f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                // Active RPM sweep
                val activeColor = when {
                    animated >= 0.85f -> c.red
                    animated >= 0.72f -> c.amber
                    else -> c.accent
                }
                drawArc(
                    color = activeColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }

            // Major tick marks (0..7)
            val tickInner = radius - strokeWidth * 1.45f
            val tickOuter = radius - strokeWidth * 0.82f
            for (n in 0..7) {
                val angleDeg = startAngle + (totalSweep * n / 7f)
                val angleRad = angleDeg * (PI / 180.0)
                val p1 = Offset(
                    center.x + (tickInner * cos(angleRad)).toFloat(),
                    center.y + (tickInner * sin(angleRad)).toFloat(),
                )
                val p2 = Offset(
                    center.x + (tickOuter * cos(angleRad)).toFloat(),
                    center.y + (tickOuter * sin(angleRad)).toFloat(),
                )
                drawLine(
                    color = if (n >= 6) c.red.copy(alpha = 0.85f) else c.textSecondary.copy(alpha = 0.55f),
                    start = p1,
                    end = p2,
                    strokeWidth = 1.6.dp.toPx(),
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatIntPt(rpm),
                color = c.textPrimary,
                fontSize = valueFontSize.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = "RPM",
                color = c.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Text(
            text = "x1000",
            color = c.textSecondary,
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp),
        )
    }
}

@Composable
fun TelemetryPill(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    val c = CockpitTokens.colors
    CockpitCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = label,
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = value,
                color = c.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
        }
    }
}

@Composable
fun BarMetricCard(
    label: String,
    value: String,
    unit: String,
    progress: Float,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val c = CockpitTokens.colors
    CockpitCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                color = c.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = value,
                    color = c.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = unit,
                    color = c.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 3.dp),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(c.gaugeTrack),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor),
                )
            }
        }
    }
}

@Composable
fun DualTelemetryChart(
    points: List<TelemetryPoint>,
    modifier: Modifier = Modifier,
) {
    val c = CockpitTokens.colors
    val safePoints = if (points.size >= 2) points else listOf(TelemetryPoint(1200f, 75f), TelemetryPoint(2000f, 88f))
    val maxRpm = 4500f
    val minTemp = 50f
    val maxTemp = 110f

    Canvas(modifier = modifier) {
        val leftPad = 28.dp.toPx()
        val rightPad = 34.dp.toPx()
        val topPad = 6.dp.toPx()
        val bottomPad = 12.dp.toPx()
        val chartW = (size.width - leftPad - rightPad).coerceAtLeast(10f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

        // Horizontal gridlines
        for (i in 0..3) {
            val y = topPad + (chartH * i / 3f)
            drawLine(
                color = c.border.copy(alpha = 0.65f),
                start = Offset(leftPad, y),
                end = Offset(leftPad + chartW, y),
                strokeWidth = 1.dp.toPx(),
            )
        }

        val stepX = chartW / (safePoints.size - 1).coerceAtLeast(1)

        // RPM path + gradient fill
        val rpmPath = Path()
        val rpmFill = Path()
        safePoints.forEachIndexed { idx, pt ->
            val x = leftPad + idx * stepX
            val y = topPad + chartH * (1f - (pt.rpm / maxRpm).coerceIn(0f, 1f))
            if (idx == 0) {
                rpmPath.moveTo(x, y)
                rpmFill.moveTo(x, topPad + chartH)
                rpmFill.lineTo(x, y)
            } else {
                val prevX = leftPad + (idx - 1) * stepX
                val prevY = topPad + chartH * (1f - (safePoints[idx - 1].rpm / maxRpm).coerceIn(0f, 1f))
                val midX = (prevX + x) / 2f
                rpmPath.cubicTo(midX, prevY, midX, y, x, y)
                rpmFill.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        rpmFill.lineTo(leftPad + chartW, topPad + chartH)
        rpmFill.close()

        drawPath(
            path = rpmFill,
            brush = Brush.verticalGradient(
                colors = listOf(c.accent.copy(alpha = 0.22f), Color.Transparent),
                startY = topPad,
                endY = topPad + chartH,
            ),
        )
        drawPath(
            path = rpmPath,
            color = c.accent,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
        )

        // Coolant path (emerald -> amber gradient)
        val tempPath = Path()
        safePoints.forEachIndexed { idx, pt ->
            val x = leftPad + idx * stepX
            val norm = ((pt.coolantC - minTemp) / (maxTemp - minTemp)).coerceIn(0f, 1f)
            val y = topPad + chartH * (1f - norm)
            if (idx == 0) {
                tempPath.moveTo(x, y)
            } else {
                val prevNorm = ((safePoints[idx - 1].coolantC - minTemp) / (maxTemp - minTemp)).coerceIn(0f, 1f)
                val prevX = leftPad + (idx - 1) * stepX
                val prevY = topPad + chartH * (1f - prevNorm)
                val midX = (prevX + x) / 2f
                tempPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }
        drawPath(
            path = tempPath,
            brush = Brush.horizontalGradient(
                colors = listOf(c.textSecondary, c.textSecondary, c.amber),
                startX = leftPad,
                endX = leftPad + chartW,
            ),
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
fun StatusBadge(
    text: String,
    color: Color,
    background: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun QuickThemeAndSettingsIcons(
    isDarkTheme: Boolean,
    hasAlert: Boolean,
    onToggleTheme: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = CockpitTokens.colors
    TopIconButton(
        icon = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
        contentDescription = "Alternar tema dia/noite",
        onClick = onToggleTheme,
    )
    TopIconButton(
        icon = Icons.Outlined.Notifications,
        contentDescription = "Configurar alertas",
        tint = if (hasAlert) c.amber else c.textSecondary,
        onClick = onOpenAlerts,
    )
    TopIconButton(
        icon = Icons.Outlined.Settings,
        contentDescription = "Configurações",
        onClick = onOpenSettings,
    )
}
