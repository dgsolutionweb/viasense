package com.scanner.obd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** What the settings can do, whatever they look like. */
class SettingsActions(
    val dismiss: () -> Unit,
    val selectSource: (DataSourceMode) -> Unit,
    val connectBluetooth: () -> Unit,
    val connectBle: () -> Unit,
    val reconnectLast: () -> Unit,
    val disconnect: () -> Unit,
    val testAdapter: () -> Unit,
    val selectTheme: (ThemePreference) -> Unit,
    val selectLook: (AppLook) -> Unit,
    val selectPaint: (CarPaint) -> Unit,
    val selectMarker: (MapIcon, MapIconColor) -> Unit,
    val toggleAutoLaunch: (Boolean) -> Unit,
    val updateProfile: (VehicleProfile) -> Unit,
    val openClassicAndrObd: () -> Unit,
    val openObdPreferences: () -> Unit,
    val openAlerts: () -> Unit,
    val toggleReadMessages: (Boolean) -> Unit,
    val openNotificationAccess: () -> Unit,
)

enum class SettingsSection(val label: String, val icon: ImageVector) {
    CAR("Meu carro", Icons.Rounded.DirectionsCar),
    CONNECTION("Conexão", Icons.Rounded.Bluetooth),
    MAP("Mapa", Icons.Rounded.Map),
    MESSAGES("Mensagens", Icons.AutoMirrored.Rounded.Chat),
    LOOK("Visual", Icons.Rounded.Contrast),
    ADVANCED("Avançado", Icons.Rounded.Build),
}

@Composable
fun ElectricSettingsDialog(state: CockpitUiState, actions: SettingsActions) {
    Dialog(onDismissRequest = actions.dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        ElectricSettings(state, actions)
    }
}

@Composable
fun ElectricSettings(state: CockpitUiState, actions: SettingsActions, start: SettingsSection = SettingsSection.CAR) {
    val c = CockpitTokens.colors
    var section by rememberSaveable { mutableStateOf(start) }
    Row(Modifier.fillMaxSize().background(c.background)) {
        Column(Modifier.width(236.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(12.dp)) {
            Row(Modifier.padding(start = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ajustes", color = c.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                EvIconButton(Icons.Rounded.Close, "Fechar os ajustes", onClick = actions.dismiss)
            }
            SettingsSection.entries.forEach { item -> NavLine(item.icon, item.label, item == section) { section = item } }
            NavLine(Icons.Rounded.Notifications, "Alertas", false, actions.openAlerts)
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(start = 12.dp, end = 24.dp)) {
            when (section) {
                SettingsSection.CAR -> Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(Modifier.weight(1.25f).fillMaxHeight().padding(vertical = 14.dp)) {
                        CarPicture(state.carPaint.side, Modifier.weight(1f).fillMaxWidth())
                        Heading("Cor do carro")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            CarPaint.entries.forEach { Swatch(it.label, Color(it.argb), it == state.carPaint) { actions.selectPaint(it) } }
                        }
                        Text("Carro 3D: Car Concept, de Eric Chadwick (DGG), CC BY 4.0", color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                    Scrolling(Modifier.weight(1f)) {
                        DisplacementSetting(state.vehicleProfile, actions.updateProfile)
                        Heading("Combustível, para o cálculo de consumo")
                        FuelType.entries.forEach { fuel ->
                            ChoiceLine(fuel.label, null, fuel == state.vehicleProfile.fuelType) { actions.updateProfile(state.vehicleProfile.copy(fuelType = fuel)) }
                        }
                    }
                }
                SettingsSection.CONNECTION -> Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Scrolling(Modifier.weight(1f)) {
                        Heading("De onde vêm os dados")
                        DataSourceMode.entries.forEach { mode ->
                            ChoiceLine(mode.title, mode.description, mode == state.sourceMode) { actions.selectSource(mode) }
                        }
                        SwitchLine("Abrir ao conectar o Bluetooth", "O app abre sozinho quando você liga o carro", state.autoLaunchBtEnabled, actions.toggleAutoLaunch)
                    }
                    Scrolling(Modifier.weight(0.8f), gap = 8) {
                        Heading("Adaptador ELM327")
                        if (state.savedAdapterName.isNotBlank()) EvButton("Reconectar", Modifier.fillMaxWidth(), filled = true, onClick = actions.reconnectLast)
                        EvButton("Bluetooth clássico", Modifier.fillMaxWidth(), filled = state.savedAdapterName.isBlank(), onClick = actions.connectBluetooth)
                        EvButton("Bluetooth LE", Modifier.fillMaxWidth(), onClick = actions.connectBle)
                        EvButton("Testar adaptador", Modifier.fillMaxWidth(), onClick = actions.testAdapter)
                        if (state.sourceMode == DataSourceMode.LIVE_OBD && (state.isConnected || state.isConnecting)) {
                            EvButton("Desconectar", Modifier.fillMaxWidth(), tint = c.red, onClick = actions.disconnect)
                        }
                    }
                }
                SettingsSection.MAP -> Scrolling(Modifier.fillMaxWidth()) {
                    OfflineMapSetting()
                    Heading("Seu ícone no mapa")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MapIcon.entries.forEach { icon ->
                            val picked = icon == state.mapIcon
                            val preview = remember(icon, state.mapIconColor) { markerBitmap(icon, state.mapIconColor.argb, 192).asImageBitmap() }
                            Column(
                                Modifier.weight(1f)
                                    .pressable { actions.selectMarker(icon, state.mapIconColor) }
                                    .border(2.dp, if (picked) LineBlue else Color.Transparent, RoundedCornerShape(10.dp))
                                    .padding(vertical = 14.dp)
                                    .semantics { selected = picked },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Image(preview, null, Modifier.size(68.dp))
                                Text(icon.label, color = c.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Heading("Cor do ícone")
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        MapIconColor.entries.forEach { color -> Swatch(color.label, Color(color.argb), color == state.mapIconColor) { actions.selectMarker(state.mapIcon, color) } }
                    }
                }
                SettingsSection.MESSAGES -> Scrolling(Modifier.fillMaxWidth()) {
                    if (state.hasMediaAccess) {
                        SwitchLine("Ler mensagens ao chegar", "Lê em voz alta e pergunta se você quer responder", state.readMessages, actions.toggleReadMessages)
                        Text(
                            "Sua resposta é falada e segue como texto, depois de você confirmar. Funciona com WhatsApp, Telegram, SMS, Messenger e Signal, enquanto as notificações deles estiverem ligadas.",
                            color = c.textSecondary, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp),
                        )
                    } else {
                        Text(
                            "Para mostrar suas mensagens aqui, o app precisa ler as notificações do celular.",
                            color = c.textPrimary, fontSize = 16.sp, lineHeight = 22.sp, modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
                        )
                        EvButton("Autorizar", filled = true, onClick = actions.openNotificationAccess)
                    }
                }
                SettingsSection.LOOK -> Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Scrolling(Modifier.weight(1f)) {
                        Heading("Visual do app")
                        AppLook.entries.forEach { look -> ChoiceLine(look.label, null, look == state.look) { actions.selectLook(look) } }
                    }
                    Scrolling(Modifier.weight(1f)) {
                        Heading("Claro ou escuro")
                        ThemePreference.entries.forEach { theme -> ChoiceLine(theme.label, null, theme == state.themePreference) { actions.selectTheme(theme) } }
                    }
                }
                SettingsSection.ADVANCED -> Scrolling(Modifier.fillMaxWidth(), gap = 8) {
                    UpdateSetting()
                    SwitchLine("Adaptador clone (ELM327 v2.1)", "Evita comandos que travam os adaptadores mais baratos", state.vehicleProfile.cloneCompatMode) {
                        actions.updateProfile(state.vehicleProfile.copy(cloneCompatMode = it))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EvButton("Configurar ELM327", Modifier.weight(1f), onClick = actions.openObdPreferences)
                        EvButton("Abrir o AndrOBD original", Modifier.weight(1f), onClick = actions.openClassicAndrObd)
                    }
                }
            }
        }
    }
}

@Composable
private fun Scrolling(modifier: Modifier, gap: Int = 0, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(gap.dp), content = content)

@Composable
private fun Heading(text: String) =
    Text(text, color = CockpitTokens.colors.textSecondary, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))

@Composable
private fun NavLine(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Row(
        Modifier.fillMaxWidth().height(50.dp)
            .pressable(onClick = onClick)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) c.surface else Color.Transparent)
            .semantics { selected = active }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val color = if (active) c.textPrimary else c.textSecondary
        Icon(icon, null, tint = color, modifier = Modifier.size(23.dp))
        Text(label, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ChoiceLine(title: String, detail: String?, picked: Boolean, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).pressable(onClick = onClick).hairline().padding(vertical = 8.dp).semantics { selected = picked },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            if (detail != null) Text(detail, color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Icon(Icons.Rounded.Check, null, tint = if (picked) c.accent else Color.Transparent, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun SwitchLine(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = CockpitTokens.colors
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Switch(on, onChange, colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = ActionBlue,
            uncheckedThumbColor = c.textSecondary,
            uncheckedTrackColor = c.surfaceElevated,
            uncheckedBorderColor = c.textSecondary,
        ))
    }
}

@Composable
private fun Swatch(label: String, color: Color, picked: Boolean, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Box(
        Modifier.size(48.dp)
            .pressable(onClick = onClick)
            .border(2.dp, if (picked) LineBlue else Color.Transparent, CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, c.textSecondary.copy(alpha = 0.4f), CircleShape)
            .semantics {
                contentDescription = label
                selected = picked
            },
    )
}

/** Brightness, volume and shortcuts, over the corner they were called from. */
@Composable
fun ElectricQuickPanel(
    state: CockpitUiState,
    initialVolume: Float,
    initialBrightness: Float,
    onDismiss: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onToggleTheme: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleHud: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit,
) = Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    val c = CockpitTokens.colors
    var volume by remember { mutableFloatStateOf(initialVolume) }
    var brightness by remember { mutableFloatStateOf(initialBrightness) }
    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Fechar", onClick = onDismiss)) {
        Column(
            Modifier.padding(12.dp).width(440.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                // touches between the controls must not close it
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BigNumber(state.currentTime, 26.sp, weight = FontWeight.SemiBold)
                Text(if (state.weather.isLive) "${state.weather.tempC}°, ${state.weather.condition.lowercase()}" else "", color = c.textSecondary, fontSize = 16.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp))
                EvIconButton(Icons.Rounded.Close, "Fechar", onClick = onDismiss)
            }
            FillSlider(Icons.Rounded.LightMode, "Brilho", brightness, 0.08f) {
                brightness = it
                onBrightnessChange(it)
            }
            FillSlider(Icons.AutoMirrored.Rounded.VolumeUp, "Volume", volume, 0f) {
                volume = it
                onVolumeChange(it)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickTile(if (state.isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, if (state.isDarkTheme) "Claro" else "Escuro", onToggleTheme)
                QuickTile(Icons.Rounded.PictureInPictureAlt, "Mini janela", onEnterPip)
                QuickTile(Icons.Rounded.Flip, "HUD", onToggleHud)
                QuickTile(Icons.Rounded.Mic, "Voz", onOpenVoice)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EvButton("Alertas", Modifier.weight(1f), Icons.Rounded.Notifications, onClick = onOpenAlerts)
                EvButton("Ajustes", Modifier.weight(1f), Icons.Rounded.Settings, onClick = onOpenSettings)
            }
        }
    }
}

@Composable
private fun RowScope.QuickTile(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = CockpitTokens.colors
    Column(
        Modifier.weight(1f).height(72.dp).pressable(onClick = onClick).clip(RoundedCornerShape(10.dp)).background(c.surfaceElevated),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = c.textPrimary, modifier = Modifier.size(25.dp))
        Text(label, color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A bar as tall as a finger that fills up: easier to hit in a moving car than a thin track. */
@Composable
private fun FillSlider(icon: ImageVector, label: String, value: Float, min: Float, onChange: (Float) -> Unit) {
    val c = CockpitTokens.colors
    val change by rememberUpdatedState(onChange)
    val fill = if (c.isDark) Color(0xFF56606C) else Color(0xFFB9C3CE)
    Row(
        Modifier.fillMaxWidth().height(58.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.surfaceElevated)
            .drawBehind { drawRect(fill, size = Size(size.width * value, size.height)) }
            .pointerInput(min) {
                fun at(x: Float) = change((x / size.width).coerceIn(min, 1f))
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    at(down.position.x)
                    horizontalDrag(down.id) {
                        it.consume()
                        at(it.position.x)
                    }
                }
            }
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value, min..1f)
                setProgress {
                    change(it.coerceIn(min, 1f))
                    true
                }
            }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = c.textPrimary, modifier = Modifier.size(25.dp))
        Text(label, color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}
