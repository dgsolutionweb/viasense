package com.scanner.obd.ui

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Build
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// -----------------------------------------------------------------------------
// Screen 1: Home Coolwalk v2 (Telemetry Hero + Media Art + Weather/TTS + Quick Tiles)
// -----------------------------------------------------------------------------
@Composable
fun CockpitHomeScreen(
    state: CockpitUiState,
    onToggleTheme: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit,
    onEnterPip: () -> Unit,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    onMediaPrevious: () -> Unit,
    onSpeakMessage: () -> Unit,
    onDismissMessage: () -> Unit,
    onOpenVoice: () -> Unit,
    onLaunchWaze: () -> Unit,
    onLaunchMaps: () -> Unit,
    onNavigate: (CockpitTab) -> Unit,
) {
    val c = CockpitTokens.colors
    Column(modifier = Modifier.fillMaxSize()) {
        TopStatusBar(state = state, showBattery = true) {
            TopIconButton(
                icon = Icons.Outlined.Mic,
                contentDescription = "Assistente de voz",
                tint = c.accent,
                onClick = onOpenVoice,
            )
            TopIconButton(
                icon = Icons.Outlined.PictureInPictureAlt,
                contentDescription = "Mini janela (PiP)",
                onClick = onEnterPip,
            )
            QuickThemeAndSettingsIcons(
                isDarkTheme = state.isDarkTheme,
                hasAlert = state.activeAlert != null,
                onToggleTheme = onToggleTheme,
                onOpenAlerts = onOpenAlerts,
                onOpenSettings = onOpenSettings,
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Left / Hero OBD telemetry column (~58%)
            Column(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CockpitCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    accentLeftColor = state.activeAlert?.let { if (it.isCritical) c.red else c.amber },
                    onClick = { onNavigate(CockpitTab.PANEL) },
                ) {
                    if (state.sourceMode == DataSourceMode.GPS_MULTIMEDIA) {
                        Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                            StatusBadge(
                                text = if (state.gpsReady) "GPS ATIVO" else "GPS AGUARDANDO",
                                color = if (state.gpsReady) c.emerald else c.accent,
                                background = if (state.gpsReady) c.emeraldSoft else c.accentSoft,
                                modifier = Modifier.align(Alignment.TopStart),
                            )
                            ArcSpeedGauge(
                                value = state.speedKmh,
                                maxValue = 200,
                                unit = "km/h · GPS",
                                valueFontSize = 54,
                                showMinMaxLabels = true,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .fillMaxHeight(0.95f)
                                    .fillMaxWidth(0.75f),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            ArcSpeedGauge(
                                value = state.speedKmh,
                                maxValue = 220,
                                unit = "km/h",
                                valueFontSize = 46,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(2.dp),
                            )
                            ArcRpmGauge(
                                rpm = state.rpm,
                                maxRpm = state.maxRpm,
                                segmented = false,
                                valueFontSize = 32,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(2.dp),
                            )
                        }
                    }
                }

                // Bottom telemetry pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (state.sourceMode == DataSourceMode.GPS_MULTIMEDIA) {
                        TelemetryPill(
                            label = "Vel. Máxima",
                            value = "${state.maxSpeedKmh} km/h",
                            dotColor = c.accent,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryPill(
                            label = "Distância",
                            value = "${formatDecimal(state.tripDistanceKm.toFloat())} km",
                            dotColor = c.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryPill(
                            label = "Clima",
                            value = "${state.weather.tempC} °C",
                            dotColor = c.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        val tempDot = if (state.coolantC >= state.thresholds.maxCoolantC) c.red else c.textSecondary
                        val batDot = if (state.batteryV < state.thresholds.minBatteryV) c.amber else c.textSecondary
                        TelemetryPill(
                            label = "Motor",
                            value = "${state.coolantC} °C",
                            dotColor = tempDot,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryPill(
                            label = "Bateria",
                            value = "${formatDecimal(state.batteryV)} V",
                            dotColor = batDot,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryPill(
                            label = "Consumo",
                            value = instantConsumptionText(state),
                            dotColor = c.accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Right Coolwalk column: Media (album art) + Dynamic (TTS message or Weather/Trip) + 4 quick buttons (~42%)
            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Media card with real album art (tap title/art to expand player)
                CockpitCard(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.clickable { onNavigate(CockpitTab.MEDIA) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.accentSoft)
                                    .border(1.dp, c.border, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                val art = state.media.albumArt
                                if (art != null) {
                                    Image(
                                        bitmap = art.asImageBitmap(),
                                        contentDescription = "Capa",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.GraphicEq,
                                        contentDescription = null,
                                        tint = c.accent,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.media.title,
                                    color = c.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = state.media.source,
                                    color = c.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(c.gaugeTrack),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(state.media.progress.coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(c.accent),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onMediaPrevious),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.SkipPrevious, "Anterior", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(c.accent)
                                    .clickable(onClick = onMediaPlayPause),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (state.media.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (state.media.isPlaying) "Pausar" else "Tocar",
                                    tint = c.onAccent,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onMediaNext),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.SkipNext, "Próxima", tint = c.textPrimary, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }

                // Dynamic Coolwalk card: Incoming message (TTS) OR Weather + Trip summary
                val msg = state.latestMessage
                CockpitCard(
                    modifier = Modifier
                        .weight(0.28f)
                        .fillMaxWidth(),
                    accentLeftColor = if (msg != null) c.accent else null,
                    onClick = if (msg != null) onSpeakMessage else { { onNavigate(CockpitTab.TRIP) } },
                ) {
                    if (msg != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${msg.appName} · ${msg.title}",
                                    color = c.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                Text(
                                    text = msg.text,
                                    color = c.textPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TopPillButton(label = "Ouvir", icon = Icons.Outlined.VolumeUp, active = true, onClick = onSpeakMessage)
                                TopPillButton(label = "OK", onClick = onDismissMessage)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.WbSunny, null, tint = c.accent, modifier = Modifier.size(26.dp))
                                Column {
                                    Text(
                                        text = "${state.weather.tempC} °C",
                                        color = c.textPrimary,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                    Text(state.weather.condition, color = c.textSecondary, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${formatDecimal(state.tripDistanceKm.toFloat())} km · ${state.tripDurationSec / 60} min",
                                    color = c.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                                Text(
                                    text = "Média ${formatDecimal(state.avgConsumptionKmL.toFloat())} km/L",
                                    color = c.accent,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }

                // quick-action strip
                Row(
                    modifier = Modifier
                        .weight(0.28f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShortcutTile(
                        label = "Waze",
                        icon = Icons.Outlined.Navigation,
                        iconTint = c.accent,
                        onClick = onLaunchWaze,
                        modifier = Modifier.weight(1f),
                    )
                    ShortcutTile(
                        label = "Maps",
                        icon = Icons.Outlined.LocationOn,
                        iconTint = c.accent,
                        onClick = onLaunchMaps,
                        modifier = Modifier.weight(1f),
                    )
                    ShortcutTile(
                        label = "Telefone",
                        icon = Icons.Outlined.Call,
                        iconTint = c.textPrimary,
                        onClick = { onNavigate(CockpitTab.PHONE) },
                        modifier = Modifier.weight(1f),
                    )
                    ShortcutTile(
                        label = if (state.dtcCodes.isNotEmpty()) "Falha" else "Apps",
                        icon = if (state.dtcCodes.isNotEmpty()) Icons.Outlined.Build else Icons.Outlined.Apps,
                        iconTint = if (state.dtcCodes.isNotEmpty()) c.amber else c.accent,
                        badgeCount = state.dtcCodes.size,
                        onClick = { onNavigate(if (state.dtcCodes.isNotEmpty()) CockpitTab.SCANNER else CockpitTab.APPS) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ShortcutTile(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = CockpitTokens.colors
    CockpitCard(
        modifier = modifier.fillMaxHeight(),
        onClick = onClick,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(c.amber),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeCount.toString(),
                        color = Color(0xFF1F1300),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = label,
                    color = c.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Screen 2: Painel ao Vivo (Live Gauges & HUD)
// -----------------------------------------------------------------------------
@Composable
fun LivePanelScreen(
    state: CockpitUiState,
    onToggleHud: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenPerformance: () -> Unit,
) {
    val c = CockpitTokens.colors
    Column(modifier = Modifier.fillMaxSize()) {
        TopStatusBar(state = state) {
            TopPillButton(label = "Desempenho", onClick = onOpenPerformance)
            TopPillButton(
                label = if (state.isHudMirrored) "HUD Ativo" else "Modo HUD",
                icon = Icons.Outlined.Flip,
                active = state.isHudMirrored,
                onClick = onToggleHud,
            )
            TopPillButton(
                label = "Alertas",
                icon = Icons.Outlined.Notifications,
                dotColor = when {
                    state.activeAlert != null -> c.red
                    hasEngineReading(state) -> c.emerald
                    else -> c.textSecondary
                },
                onClick = onOpenAlerts,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .graphicsLayer {
                    scaleX = if (state.isHudMirrored) -1f else 1f
                },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TwoPanes(
                firstShare = 2f / 2.95f,
                stackedFirstShare = 0.45f,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                spacing = 10.dp,
                first = { pane ->
                    Row(pane, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CockpitCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 10.dp, bottom = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("Velocidade", color = c.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                ArcSpeedGauge(
                                    value = state.speedKmh,
                                    maxValue = 220,
                                    unit = "km/h",
                                    valueFontSize = 44,
                                    showMinMaxLabels = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp),
                                )
                            }
                        }

                        CockpitCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 10.dp, bottom = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("Rotação", color = c.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                ArcRpmGauge(
                                    rpm = state.rpm,
                                    maxRpm = state.maxRpm,
                                    segmented = true,
                                    valueFontSize = 36,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp),
                                )
                            }
                        }
                    }
                },
                // four boxes the driver can choose
                second = { pane -> PanelSlots(state, pane) },
            )

            // Inline alert banner: emerald when OK, amber/red when an alert is active
            val alert = state.activeAlert
            val unread = alert == null && !hasEngineReading(state)
            val bannerAccent = when {
                unread -> c.textSecondary
                alert == null -> c.emerald
                alert.isCritical -> c.red
                else -> c.amber
            }
            val bannerBg = when {
                unread -> c.surface
                alert == null -> c.emeraldSoft
                alert.isCritical -> c.redSoft
                else -> c.amberSoft
            }
            val bannerText = alert?.message
                ?: if (unread) "Sem leitura do carro" else "Tudo normal · Nenhum superaquecimento (limite ${state.thresholds.maxCoolantC} °C)"

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bannerBg)
                    .border(1.dp, bannerAccent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenAlerts)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = when {
                            unread -> Icons.Outlined.Info
                            alert == null -> Icons.Outlined.CheckCircle
                            else -> Icons.Outlined.WarningAmber
                        },
                        contentDescription = null,
                        tint = bannerAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = bannerText,
                        color = bannerAccent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(c.surface)
                        .border(1.dp, c.border, RoundedCornerShape(7.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("Editar alertas", color = c.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Screen 3: Scanner & Diagnóstico (DTCs & Readiness)
// -----------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScannerScreen(
    state: CockpitUiState,
    onScanCodes: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onRequestClearCodes: () -> Unit,
    onOpenFreezeFrame: (DtcEntry) -> Unit,
    onSearchCode: (String) -> Unit,
    onChooseMake: () -> Unit,
) {
    val c = CockpitTokens.colors
    val hasCodes = state.dtcCodes.isNotEmpty()
    Column(modifier = Modifier.fillMaxSize()) {
        TopStatusBar(state = state) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.surface)
                    .border(1.dp, c.border, RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = state.protocolLabel,
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }

        TwoPanes(
            firstShare = 0.61f,
            stackedFirstShare = 0.55f,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            spacing = 12.dp,
            first = { pane ->
                Column(
                    modifier = pane,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CockpitCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = when {
                                    hasCodes -> Icons.Outlined.WarningAmber
                                    confirmedNoFaults(state) -> Icons.Outlined.CheckCircle
                                    else -> Icons.Outlined.Info
                                },
                                contentDescription = null,
                                tint = when {
                                    hasCodes -> c.amber
                                    confirmedNoFaults(state) -> c.emerald
                                    else -> c.textSecondary
                                },
                                modifier = Modifier.size(26.dp),
                            )
                            Column {
                                Text(
                                    text = scannerTitle(state),
                                    color = c.textPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = scannerSubtitle(state),
                                    color = c.textSecondary,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    }

                    // Action row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onScanCodes,
                            enabled = !state.isScanningDtcs,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.accent,
                                contentColor = c.onAccent,
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1.1f).height(38.dp),
                        ) {
                            Icon(Icons.Outlined.Search, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (state.isScanningDtcs) "Lendo..." else "Ler Códigos",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }

                        OutlinedButton(
                            onClick = onExportCsv,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, c.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = c.surface,
                                contentColor = c.textPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(0.75f).height(38.dp),
                        ) {
                            Icon(Icons.Outlined.Description, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onExportPdf,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, c.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = c.surface,
                                contentColor = c.textPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(0.75f).height(38.dp),
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = onRequestClearCodes,
                            enabled = hasCodes && !state.isScanningDtcs,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (hasCodes) c.red else c.border),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (hasCodes) c.redSoft else c.surface,
                                contentColor = if (hasCodes) c.red else c.textSecondary,
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1.0f).height(38.dp),
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Limpar", fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        }
                    }

                    // DTC list
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        items(state.dtcCodes, key = { it.code }) { dtc ->
                            val accent = when (dtc.severity) {
                                DtcSeverity.CRITICAL -> c.red
                                DtcSeverity.WARNING -> c.amber
                                DtcSeverity.INFO -> c.accent
                            }
                            val soft = when (dtc.severity) {
                                DtcSeverity.CRITICAL -> c.redSoft
                                DtcSeverity.WARNING -> c.amberSoft
                                DtcSeverity.INFO -> c.accentSoft
                            }
                            CockpitCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentLeftColor = accent,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = dtc.code,
                                            color = c.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                        )
                                        StatusBadge(
                                            text = dtc.severity.label,
                                            color = accent,
                                            background = soft,
                                        )
                                    }
                                    Text(
                                        text = dtc.title,
                                        color = c.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = dtc.explanation,
                                        color = c.textSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp,
                                    )
                                    FlowRow(
                                        modifier = Modifier.padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val make = state.vehicleProfile.make
                                        if (make == null && isMakerCode(dtc.code)) {
                                            TextAction("Informar a marca", filled = true, onClick = onChooseMake)
                                        } else {
                                            TextAction("Pesquisar código", icon = Icons.Outlined.Search) { onSearchCode(faultSearch(dtc.code, make)) }
                                        }
                                        if (dtc.freezeFrame.isNotEmpty()) {
                                            TextAction("Dados do momento") { onOpenFreezeFrame(dtc) }
                                        }
                                    }
                                }
                            }
                        }

                        if (hasCodes || confirmedNoFaults(state)) item {
                            CockpitCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = c.emerald,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = if (hasCodes) "Nenhum outro código confirmado" else "Nenhuma falha ativa ou pendente",
                                        color = c.textSecondary,
                                        fontSize = 11.5.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            second = { pane ->
                Column(
                    modifier = pane,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CockpitCard(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Monitores de Prontidão",
                                color = c.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            state.readinessMonitors.forEach { monitor ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(monitor.name, color = c.textPrimary, fontSize = 12.sp)
                                    StatusBadge(
                                        text = if (monitor.ok) "✓ OK" else monitor.statusLabel,
                                        color = when {
                                            monitor.ok -> c.emerald
                                            monitor.statusLabel == MONITOR_UNSUPPORTED -> c.textSecondary
                                            else -> c.amber
                                        },
                                        background = when {
                                            monitor.ok -> c.emeraldSoft
                                            monitor.statusLabel == MONITOR_UNSUPPORTED -> c.surface
                                            else -> c.amberSoft
                                        },
                                    )
                                }
                            }
                        }
                    }

                    CockpitCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Saúde Rápida", color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MiniStatTile(
                                    label = "Bateria partida",
                                    value = if (state.startupBatteryV > 0f) "${formatDecimal(state.startupBatteryV)} V" else "--",
                                    modifier = Modifier.weight(1f),
                                )
                                MiniStatTile(
                                    label = "Temp. admissão",
                                    value = "${state.intakeAirC} °C",
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val c = CockpitTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceElevated)
            .border(1.dp, c.border, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = c.textSecondary, fontSize = 10.5.sp, maxLines = 1)
        Text(
            text = value,
            color = c.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

// -----------------------------------------------------------------------------
// Screen 4: Viagem & Telemetria
// -----------------------------------------------------------------------------
@Composable
fun TripScreen(
    state: CockpitUiState,
    onToggleRecord: () -> Unit,
    onNewTrip: () -> Unit,
    onExportCsv: () -> Unit,
    onOpenAlerts: () -> Unit,
) {
    val c = CockpitTokens.colors
    Column(modifier = Modifier.fillMaxSize()) {
        TopStatusBar(state = state) {
            TopPillButton(
                label = if (state.isRecordingSession) "Gravando…" else "Gravar Sessão",
                dotColor = c.red,
                active = state.isRecordingSession,
                onClick = onToggleRecord,
            )
            TopPillButton(
                label = "Nova Viagem",
                onClick = onNewTrip,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top 4 KPI cards, two by two when standing up
            val distanceAndTime: @Composable (Modifier) -> Unit = { share ->
                TripKpiCard(
                    label = "Distância",
                    value = formatDecimal(state.tripDistanceKm.toFloat()),
                    unit = "km",
                    modifier = share,
                )
                TripKpiCard(
                    label = "Tempo",
                    value = (state.tripDurationSec / 60).toString(),
                    unit = "min",
                    modifier = share,
                )
            }
            val consumptionAndSpeed: @Composable (Modifier) -> Unit = { share ->
                TripKpiCard(
                    label = "Consumo Médio",
                    value = formatDecimal(state.avgConsumptionKmL.toFloat()),
                    unit = "km/L",
                    badgeText = if (state.avgConsumptionKmL >= 11.5) "Bom" else "Médio",
                    badgeColor = if (state.avgConsumptionKmL >= 11.5) c.textSecondary else c.amber,
                    badgeBg = if (state.avgConsumptionKmL >= 11.5) c.accentSoft else c.amberSoft,
                    modifier = share,
                )
                TripKpiCard(
                    label = "Vel. Média / Máx",
                    value = "${state.avgSpeedKmh} / ${state.maxSpeedKmh}",
                    unit = "km/h",
                    modifier = share,
                )
            }
            val cardRow = Modifier.fillMaxWidth()
            val cardGap = Arrangement.spacedBy(10.dp)
            if (LocalScreenFit.current.stacked) {
                Row(cardRow, cardGap) { distanceAndTime(Modifier.weight(1f)) }
                Row(cardRow, cardGap) { consumptionAndSpeed(Modifier.weight(1f)) }
            } else {
                Row(cardRow, cardGap) {
                    distanceAndTime(Modifier.weight(1f))
                    consumptionAndSpeed(Modifier.weight(1f))
                }
            }

            // Bottom split row: Live dual chart + Alerts & History
            TwoPanes(
                firstShare = 0.55f,
                stackedFirstShare = 0.62f,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                spacing = 10.dp,
                first = { pane ->
                    CockpitCard(modifier = pane) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Gráfico em Tempo Real",
                                    color = c.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LegendChip("RPM", c.accent)
                                    LegendChip("Temp. (°C)", c.textSecondary)
                                }
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                DualTelemetryChart(
                                    points = state.chartPoints,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .fillMaxHeight()
                                        .padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("4k", color = c.textSecondary, fontSize = 9.5.sp)
                                    Text("3k", color = c.textSecondary, fontSize = 9.5.sp)
                                    Text("2k", color = c.textSecondary, fontSize = 9.5.sp)
                                    Text("1k", color = c.textSecondary, fontSize = 9.5.sp)
                                }
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .fillMaxHeight()
                                        .padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.End,
                                ) {
                                    Text("110°", color = c.textSecondary, fontSize = 9.5.sp)
                                    Text("90°", color = c.textSecondary, fontSize = 9.5.sp)
                                    Text("70°", color = c.textSecondary, fontSize = 9.5.sp)
                                    Text("50°", color = c.textSecondary, fontSize = 9.5.sp)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 26.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                listOf("-10m", "-6m", "-2m", "Agora").forEach {
                                    Text(it, color = c.textSecondary, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                },
                second = { pane ->
                    CockpitCard(modifier = pane) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Alertas & Histórico",
                                color = c.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                val coolantOk = state.maxCoolantSeenC < state.thresholds.maxCoolantC
                                HistoryStatusRow(
                                    text = "Temperatura máx.: ${state.maxCoolantSeenC} °C (${if (coolantOk) "OK" else "Alerta"})",
                                    ok = coolantOk,
                                )
                                val batOk = state.minBatterySeenV >= state.thresholds.minBatteryV
                                HistoryStatusRow(
                                    text = "Tensão mínima: ${formatDecimal(state.minBatterySeenV)} V (${if (batOk) "OK" else "Baixa"})",
                                    ok = batOk,
                                )
                            }

                            val latest = state.recentSessions.firstOrNull()
                            if (latest != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onExportCsv)
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${latest.label} · ${formatDecimal(latest.distanceKm.toFloat())} km · ${formatDecimal(latest.avgConsumptionKmL.toFloat())} km/L",
                                        color = c.textSecondary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = "Exportar CSV",
                                        tint = c.accent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = onOpenAlerts,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, c.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = c.surfaceElevated,
                                    contentColor = c.textPrimary,
                                ),
                                modifier = Modifier.fillMaxWidth().height(38.dp),
                            ) {
                                Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Configurar Alertas", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun TripKpiCard(
    label: String,
    value: String,
    unit: String,
    badgeText: String? = null,
    badgeColor: Color = Color.Transparent,
    badgeBg: Color = Color.Transparent,
    modifier: Modifier = Modifier,
) {
    val c = CockpitTokens.colors
    CockpitCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(label, color = c.textSecondary, fontSize = 11.5.sp, maxLines = 1)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = value,
                        color = c.textPrimary,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        text = unit,
                        color = c.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                if (badgeText != null) {
                    StatusBadge(
                        text = badgeText,
                        color = badgeColor,
                        background = badgeBg,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    val c = CockpitTokens.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(c.surfaceElevated)
            .border(1.dp, c.border, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(label, color = c.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun HistoryStatusRow(text: String, ok: Boolean) {
    val c = CockpitTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(c.surfaceElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = if (ok) c.emerald else c.amber,
            modifier = Modifier.size(16.dp),
        )
        Text(text, color = c.textPrimary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
