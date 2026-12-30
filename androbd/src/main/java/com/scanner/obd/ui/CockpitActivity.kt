package com.scanner.obd.ui

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import com.fr3ts0n.ecu.gui.androbd.BleDeviceListActivity
import com.fr3ts0n.ecu.gui.androbd.BtDeviceListActivity
import com.fr3ts0n.ecu.gui.androbd.MainActivity
import com.fr3ts0n.ecu.gui.androbd.SettingsActivity
import com.scanner.obd.service.MediaSessionBridge
import com.scanner.obd.service.ObdConnectionService
import com.scanner.obd.update.AppUpdater
import com.scanner.obd.update.UpdateState
import kotlinx.coroutines.delay

class CockpitActivity : ComponentActivity() {
    private lateinit var store: CockpitStore
    private lateinit var multimedia: Multimedia
    private var pendingBlePicker = false
    private var inPipMode by mutableStateOf(false)

    private val locationPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        if (results.values.any { it }) {
            store.startGpsTrackingIfPermitted()
            showToast("GPS ativado para velocímetro e clima.")
        } else {
            showToast("Sem permissão de GPS: usando apenas multimídia.")
        }
    }

    private val btPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            openAdapterPicker(isBle = pendingBlePicker)
        } else {
            showToast("Permissão Bluetooth necessária para conectar ao ELM327.")
        }
    }

    private val adapterPickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val address = result.data?.getStringExtra(BtDeviceListActivity.EXTRA_DEVICE_ADDRESS).orEmpty()
            if (address.isNotBlank()) {
                val label = if (pendingBlePicker) "ELM327 BLE" else "ELM327 BT"
                store.setSourceMode(DataSourceMode.LIVE_OBD)
                ObdConnectionService.connect(
                    context = this,
                    address = address,
                    name = label,
                    isBle = pendingBlePicker,
                    secure = false,
                )
                showToast("Conectando a $address (${if (pendingBlePicker) "BLE" else "BT Clássico"})...")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()

        store = CockpitStore(applicationContext)
        multimedia = Multimedia(this, store)
        // the map needs the location with or without a scanner
        requestLocationIfNeeded()

        setContent {
            val state by store.state.collectAsState()
            var selectedTab by rememberSaveable { mutableStateOf(CockpitTab.COCKPIT) }
            var showAlertsDialog by remember { mutableStateOf(false) }
            var showSettingsDialog by remember { mutableStateOf(false) }
            var showQuickPanel by remember { mutableStateOf(false) }
            var showClearConfirm by remember { mutableStateOf(false) }
            var showProbeDialog by remember { mutableStateOf<AdapterProbeResult?>(null) }
            var freezeFrameDtc by remember { mutableStateOf<DtcEntry?>(null) }

            multimedia.onShowTab = { selectedTab = it }
            LaunchedEffect(multimedia.hub.playback.isPlaying) {
                if (multimedia.hub.playback.isPlaying) multimedia.web.pauseAll()
            }

            CockpitTheme(darkTheme = state.isDarkTheme, look = state.look) {
                val c = CockpitTokens.colors

                when {
                    // Mini PiP overlay view when Waze/Maps is in foreground
                    inPipMode -> {
                        PipMiniOverlay(state = state)
                    }

                    // High-contrast windshield HUD mode (#000000 pure black, mirrored)
                    state.isHudMirrored -> {
                        FullScreenHudOverlay(
                            state = state,
                            onExitHud = { store.toggleHudMirror() },
                        )
                    }

                    else -> {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(c.background)
                                .displayCutoutPadding(),
                        ) {
                            val isPipSized = maxWidth < 360.dp || maxHeight < 220.dp
                            val isSplitCompact = maxWidth < 560.dp
                            if (isPipSized) {
                                PipMiniOverlay(state = state)
                            } else if (isSplitCompact) {
                                SplitCompanionScreen(
                                    state = state,
                                    onMediaPlayPause = { store.mediaPlayPause() },
                                    onMediaNext = { store.mediaNext() },
                                    onOpenSettings = { showSettingsDialog = true },
                                    onEnterPip = { tryEnterPip() },
                                )
                            } else {
                                // Landscape layout with a persistent side dock on the left
                                var showPerformance by rememberSaveable { mutableStateOf(false) }
                                if (showPerformance) {
                                    PerfDialog(
                                        speed = store::speedSample,
                                        usesScanner = state.sourceMode == DataSourceMode.LIVE_OBD && state.isConnected,
                                        onDismiss = { showPerformance = false },
                                    )
                                }
                                var mapExpanded by rememberSaveable { mutableStateOf(false) }
                                val mapFullScreen = mapExpanded && selectedTab == CockpitTab.COCKPIT && state.look == AppLook.CLASSIC
                                BackHandler(enabled = mapExpanded && selectedTab == CockpitTab.COCKPIT) { mapExpanded = false }
                                SideEffect {
                                    multimedia.onShowMap = {
                                        selectedTab = CockpitTab.COCKPIT
                                        mapExpanded = true
                                    }
                                }
                                val actions = MultimediaActions(
                                    openVoice = multimedia::listen,
                                    enterPip = { tryEnterPip() },
                                    toggleTheme = { store.cycleThemeQuick() },
                                    openAlerts = { showAlertsDialog = true },
                                    openSettings = { showSettingsDialog = true },
                                    // with a destination on our map, these take it along
                                    launchWaze = { if (multimedia.trip.stops.isEmpty()) openNavWithAutoPip("waze", "Waze") else multimedia.handOff(NavTarget.WAZE) },
                                    launchMaps = { if (multimedia.trip.stops.isEmpty()) openNavWithAutoPip("maps", "Google Maps") else multimedia.handOff(NavTarget.MAPS) },
                                    navigate = { selectedTab = it },
                                    openYouTube = { multimedia.showSource(MediaSource.YOUTUBE) },
                                    speakMessage = { state.latestMessage?.let { multimedia.talk.read(it) } },
                                    dismissMessage = { state.latestMessage?.let { MediaSessionBridge.inbox.handled(it) } },
                                    externalPlayPause = { store.mediaPlayPause() },
                                    externalNext = { store.mediaNext() },
                                    externalPrevious = { store.mediaPrevious() },
                                    authorizeMedia = multimedia::openNotificationAccess,
                                    searchPlace = { multimedia.navigate(it, NavTarget.ANY) },
                                )
                                val scanCodes = { store.scanFaultCodesAsync { showToast(it) } }
                                val toggleRecord = {
                                    val wasRecording = state.isRecordingSession
                                    store.toggleRecording()
                                    showToast(if (wasRecording) "Sessão salva em CSV." else "Gravando sessão em tempo real.")
                                }
                                val newTrip = {
                                    store.startNewTrip()
                                    showToast("Nova viagem salva e reiniciada.")
                                }
                                val electric = state.look == AppLook.ELECTRIC
                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (!mapExpanded) UpdateNotice()
                                    Row(
                                        modifier = Modifier.weight(1f).fillMaxWidth()
                                            // the keyboard already covers the dock: do not count its height twice
                                            .then(if (electric) Modifier.consumeWindowInsets(PaddingValues(bottom = ELECTRIC_DOCK_HEIGHT)) else Modifier),
                                    ) {
                                        if (!mapFullScreen && !electric) SideDock(
                                            state = state,
                                            selectedTab = selectedTab,
                                            onSelect = { selectedTab = it },
                                            onOpenQuickPanel = { showQuickPanel = true },
                                        )

                                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                            when (selectedTab) {
                                                CockpitTab.COCKPIT -> if (electric) ElectricHomeScreen(
                                                    state = state,
                                                    map = multimedia.map,
                                                    trip = multimedia.trip,
                                                    actions = actions,
                                                    onOpenQuickPanel = { showQuickPanel = true },
                                                    expanded = mapExpanded,
                                                    onToggleMap = { mapExpanded = !mapExpanded },
                                                ) else MultimediaHomeScreen(
                                                    state = state,
                                                    map = multimedia.map,
                                                    hub = multimedia.hub,
                                                    web = multimedia.web,
                                                    trip = multimedia.trip,
                                                    mapExpanded = mapExpanded,
                                                    onToggleMap = { mapExpanded = !mapExpanded },
                                                    actions = actions,
                                                )

                                                CockpitTab.PANEL -> if (electric) ElectricCarScreen(
                                                    state = state,
                                                    onSelect = { selectedTab = it },
                                                    onOpenPerformance = { showPerformance = true },
                                                    onToggleHud = { store.toggleHudMirror() },
                                                    onOpenAlerts = { showAlertsDialog = true },
                                                ) else LivePanelScreen(
                                                    state = state,
                                                    onOpenPerformance = { showPerformance = true },
                                                    onToggleHud = { store.toggleHudMirror() },
                                                    onOpenAlerts = { showAlertsDialog = true },
                                                )

                                                CockpitTab.SCANNER -> if (electric) ElectricFaultsScreen(
                                                    state = state,
                                                    onSelect = { selectedTab = it },
                                                    onScanCodes = scanCodes,
                                                    onExportCsv = { shareIntent(store.exportCsvIntent("Diagnóstico")) },
                                                    onExportPdf = { shareIntent(store.exportPdfIntent("Diagnóstico")) },
                                                    onRequestClearCodes = { showClearConfirm = true },
                                                    onOpenFreezeFrame = { freezeFrameDtc = it },
                                                ) else ScannerScreen(
                                                    state = state,
                                                    onScanCodes = scanCodes,
                                                    onExportCsv = { shareIntent(store.exportCsvIntent("Diagnóstico")) },
                                                    onExportPdf = { shareIntent(store.exportPdfIntent("Diagnóstico")) },
                                                    onRequestClearCodes = { showClearConfirm = true },
                                                    onOpenFreezeFrame = { freezeFrameDtc = it },
                                                )

                                                CockpitTab.MEDIA -> MediaHubScreen(
                                                    state = state,
                                                    hub = multimedia.hub,
                                                    web = multimedia.web,
                                                    source = multimedia.mediaSource,
                                                    onSelectSource = { multimedia.mediaSource = it },
                                                    onPlayPause = { store.mediaPlayPause() },
                                                    onNext = { store.mediaNext() },
                                                    onPrevious = { store.mediaPrevious() },
                                                    onOpenMusicApp = { pkg, label ->
                                                        if (!store.openAppByPackage(pkg)) {
                                                            showToast("$label não está instalado neste aparelho.")
                                                        }
                                                    },
                                                    onAuthorizeMedia = multimedia::openNotificationAccess,
                                                )

                                                CockpitTab.PHONE -> PhoneScreen(onDial = multimedia::dial)

                                                CockpitTab.TRIP -> if (electric) ElectricTripScreen(
                                                    state = state,
                                                    onSelect = { selectedTab = it },
                                                    onToggleRecord = toggleRecord,
                                                    onNewTrip = newTrip,
                                                    onExportCsv = { shareIntent(store.exportCsvIntent("Viagem")) },
                                                ) else TripScreen(
                                                    state = state,
                                                    onToggleRecord = toggleRecord,
                                                    onNewTrip = newTrip,
                                                    onExportCsv = { shareIntent(store.exportCsvIntent("Viagem")) },
                                                    onOpenAlerts = { showAlertsDialog = true },
                                                )

                                                CockpitTab.APPS -> AppsScreen(
                                                    onOpenApp = { pkg, label ->
                                                        if (!store.openAppByPackage(pkg)) showToast("Não foi possível abrir $label.")
                                                    },
                                                    onOpenSettings = { showSettingsDialog = true },
                                                )
                                            }
                                        }
                                    }
                                    if (electric) ElectricDock(
                                        state = state,
                                        playing = nowPlaying(state, multimedia.hub, multimedia.web, actions),
                                        selected = selectedTab,
                                        onSelect = { selectedTab = it },
                                        onAuthorizeMedia = actions.authorizeMedia,
                                    )
                                }
                            }
                        }
                    }
                }

                val update by AppUpdater.state.collectAsState()
                LaunchedEffect(update is UpdateState.Ready) {
                    if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) AppUpdater.installIfWanted(this@CockpitActivity)
                }

                val chats by MediaSessionBridge.inbox.chats.collectAsState()
                LaunchedEffect(chats, multimedia.talk.phase) { multimedia.talk.update(chats) }
                LaunchedEffect(chats, multimedia.talk.phase, state.readMessages) {
                    if (state.readMessages) while (!multimedia.talk.readArrivals(chats, multimedia.quiet)) delay(700)
                }
                if (!inPipMode && !state.isHudMirrored) MessageOverlay(multimedia.talk, chats.size - 1, multimedia::answer)

                VoiceDialog(multimedia.voice)
                FullscreenWebVideo(
                    web = multimedia.web,
                    moving = (state.shownSpeed() ?: 0) > VIDEO_MAX_SPEED_KMH,
                )

                if (showQuickPanel) {
                    QuickControlPanelDialog(
                        state = state,
                        initialVolume = store.getMediaVolumeFraction(),
                        initialBrightness = getCurrentWindowBrightness(),
                        onDismiss = { showQuickPanel = false },
                        onVolumeChange = { store.setMediaVolumeFraction(it) },
                        onBrightnessChange = { setWindowBrightness(it) },
                        onToggleTheme = { store.cycleThemeQuick() },
                        onEnterPip = {
                            showQuickPanel = false
                            tryEnterPip()
                        },
                        onToggleHud = {
                            showQuickPanel = false
                            store.toggleHudMirror()
                        },
                        onOpenVoice = {
                            showQuickPanel = false
                            if (!store.openVoiceAssistant()) {
                                showToast("Assistente de voz não disponível neste dispositivo.")
                            }
                        },
                        onOpenAlerts = {
                            showQuickPanel = false
                            showAlertsDialog = true
                        },
                        onOpenSettings = {
                            showQuickPanel = false
                            showSettingsDialog = true
                        },
                    )
                }

                if (showAlertsDialog) {
                    AlertsConfigDialog(
                        thresholds = state.thresholds,
                        onDismiss = { showAlertsDialog = false },
                        onSave = {
                            store.updateThresholds(it)
                            showAlertsDialog = false
                            showToast("Alertas atualizados.")
                        },
                    )
                }

                if (showSettingsDialog) {
                    CockpitSettingsDialog(
                        state = state,
                        onDismiss = { showSettingsDialog = false },
                        onSelectSource = { mode ->
                            store.setSourceMode(mode)
                            if (mode == DataSourceMode.GPS_MULTIMEDIA) {
                                requestLocationIfNeeded()
                            }
                            showToast(mode.title)
                        },
                        onConnectBluetooth = {
                            showSettingsDialog = false
                            requestPermissionsAndPick(isBle = false)
                        },
                        onConnectBle = {
                            showSettingsDialog = false
                            requestPermissionsAndPick(isBle = true)
                        },
                        onReconnectLast = {
                            val saved = ObdConnectionService.getLastSavedAdapter(this@CockpitActivity)
                            if (saved != null) {
                                showSettingsDialog = false
                                store.setSourceMode(DataSourceMode.LIVE_OBD)
                                ObdConnectionService.connect(this@CockpitActivity, saved.first, saved.second, saved.third)
                                showToast("Reconectando a ${saved.second}...")
                            } else {
                                showToast("Nenhum adaptador salvo ainda.")
                            }
                        },
                        onDisconnect = {
                            ObdConnectionService.disconnect(this@CockpitActivity)
                            showToast("Adaptador desconectado.")
                        },
                        onTestAdapter = {
                            store.runAdapterDiagnosticAsync { res ->
                                showProbeDialog = res
                            }
                        },
                        onSelectTheme = { store.setThemePreference(it) },
                        onSelectLook = { store.setLook(it) },
                        onToggleReadMessages = multimedia::setReadMessages,
                        onOpenAlerts = {
                            showSettingsDialog = false
                            showAlertsDialog = true
                        },
                        onSelectPaint = { store.setCarPaint(it) },
                        onSelectMarker = { icon, color -> store.setMapMarker(icon, color) },
                        onToggleAutoLaunch = { store.setAutoLaunchBt(it) },
                        onUpdateProfile = { store.updateVehicleProfile(it) },
                        onOpenMediaAccess = {
                            try {
                                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } catch (_: Exception) {
                                showToast("Não foi possível abrir configurações de notificações.")
                            }
                        },
                        onOpenClassicAndrObd = {
                            showSettingsDialog = false
                            startActivity(Intent(this@CockpitActivity, MainActivity::class.java))
                        },
                        onOpenObdPreferences = {
                            showSettingsDialog = false
                            startActivity(Intent(this@CockpitActivity, SettingsActivity::class.java))
                        },
                    )
                }

                showProbeDialog?.let { res ->
                    AlertDialog(
                        onDismissRequest = { showProbeDialog = null },
                        containerColor = c.surface,
                        title = {
                            Text("Diagnóstico ELM327", color = c.textPrimary, fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProbeRow("Adaptador (ATI)", res.adapterInfo)
                                ProbeRow("Protocolo (ATDP)", res.protocol)
                                ProbeRow("Bateria (ATRV)", if (res.batteryV > 5f) "${formatDecimal(res.batteryV)} V" else "N/D")
                                ProbeRow("Suporta ATST / ATAT", "${if (res.supportsAtst) "Sim" else "Não"} / ${if (res.supportsAtat) "Sim" else "Não"}")
                                Spacer(Modifier.height(2.dp))
                                Text(res.recommendation, color = c.accent, fontSize = 12.sp)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showProbeDialog = null }) {
                                Text("Entendi", color = c.accent)
                            }
                        },
                    )
                }

                if (showClearConfirm) {
                    AlertDialog(
                        onDismissRequest = { showClearConfirm = false },
                        containerColor = c.surface,
                        title = {
                            Text("Limpar códigos de falha?", color = c.textPrimary, fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Text(
                                "Antes de limpar, salve ou exporte o relatório (CSV/PDF). Limpar os DTCs apaga a luz da injeção e também zera os monitores de prontidão da ECU.",
                                color = c.textSecondary,
                                fontSize = 13.sp,
                            )
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showClearConfirm = false
                                    store.clearFaultCodesAsync { showToast(it) }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.red, contentColor = Color.White),
                            ) {
                                Text("Limpar agora")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearConfirm = false }) {
                                Text("Cancelar", color = c.textPrimary)
                            }
                        },
                    )
                }

                freezeFrameDtc?.let { dtc ->
                    AlertDialog(
                        onDismissRequest = { freezeFrameDtc = null },
                        containerColor = c.surface,
                        title = {
                            Text("Dados do momento · ${dtc.code}", color = c.textPrimary, fontWeight = FontWeight.Bold)
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(dtc.title, color = c.textSecondary, fontSize = 12.5.sp)
                                Spacer(Modifier.height(2.dp))
                                dtc.freezeFrame.forEach { (k, v) ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.surfaceElevated)
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(k, color = c.textSecondary, fontSize = 12.sp)
                                        Text(
                                            text = v,
                                            color = c.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { freezeFrameDtc = null }) {
                                Text("Fechar", color = c.accent)
                            }
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        store.start()
        multimedia.hub.connect()
        AppUpdater.checkQuietly(this)
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        AppUpdater.onResume(this)
    }

    override fun onStop() {
        if (!isInPictureInPictureMode) {
            store.stop()
            // the microphone is not ours in the background
            multimedia.talk.close()
        }
        super.onStop()
    }

    override fun onDestroy() {
        multimedia.release()
        store.destroy()
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            store.start()
        } else {
            hideSystemBars()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val s = store.state.value
        val shouldPip = !inPipMode && (
            (s.sourceMode == DataSourceMode.LIVE_OBD && s.isConnected) ||
                (s.sourceMode == DataSourceMode.GPS_MULTIMEDIA && s.speedKmh > 5)
            )
        if (shouldPip) {
            tryEnterPip()
        }
    }

    private fun requestLocationIfNeeded() {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            locationPermissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        } else {
            store.startGpsTrackingIfPermitted()
        }
    }

    private fun getCurrentWindowBrightness(): Float {
        val current = window.attributes.screenBrightness
        return if (current in 0.05f..1f) current else 0.75f
    }

    private fun setWindowBrightness(value: Float) {
        val lp = window.attributes
        lp.screenBrightness = value.coerceIn(0.08f, 1.0f)
        window.attributes = lp
    }

    private fun openNavWithAutoPip(target: String, label: String) {
        val opened = store.launchNavigationApp(target)
        if (!opened) {
            showToast("$label não está instalado neste aparelho.")
            return
        }
        // Automatically shrink Viasense into floating PiP over Waze / Maps
        tryEnterPip()
    }

    private fun tryEnterPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                // Switch immediately to compact overlay so the very first PiP frame is crisp
                inPipMode = true
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                val entered = enterPictureInPictureMode(params)
                if (!entered) {
                    inPipMode = false
                }
            } catch (_: Exception) {
                inPipMode = false
                showToast("Modo PiP não disponível neste aparelho.")
            }
        } else {
            showToast("Modo PiP requer Android 8.0+.")
        }
    }

    private fun requestPermissionsAndPick(isBle: Boolean) {
        pendingBlePicker = isBle
        val required = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_SCAN)
            } else if (isBle) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val missing = required.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            btPermissionsLauncher.launch(missing.toTypedArray())
        } else {
            openAdapterPicker(isBle)
        }
    }

    private fun openAdapterPicker(isBle: Boolean) {
        val target = if (isBle) BleDeviceListActivity::class.java else BtDeviceListActivity::class.java
        adapterPickerLauncher.launch(Intent(this, target))
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun shareIntent(intent: Intent?) {
        if (intent == null) {
            showToast("Não foi possível gerar o relatório.")
            return
        }
        startActivity(Intent.createChooser(intent, "Exportar relatório Viasense"))
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun QuickControlPanelDialog(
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
) {
    if (state.look == AppLook.ELECTRIC) {
        ElectricQuickPanel(
            state, initialVolume, initialBrightness, onDismiss, onVolumeChange, onBrightnessChange,
            onToggleTheme, onEnterPip, onToggleHud, onOpenVoice, onOpenAlerts, onOpenSettings,
        )
        return
    }
    val c = CockpitTokens.colors
    var volume by remember { mutableFloatStateOf(initialVolume) }
    var brightness by remember { mutableFloatStateOf(initialBrightness) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .clip(RoundedCornerShape(20.dp))
                .background(c.surface)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Painel Rápido", color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onDismiss) { Text("Fechar", color = c.accent) }
            }

            ThresholdSlider(
                label = "Brilho da tela",
                valueText = "${(brightness * 100).toInt()} %",
                value = brightness,
                range = 0.08f..1.0f,
                onChange = {
                    brightness = it
                    onBrightnessChange(it)
                },
            )
            ThresholdSlider(
                label = "Volume de mídia",
                valueText = "${(volume * 100).toInt()} %",
                value = volume,
                range = 0f..1.0f,
                onChange = {
                    volume = it
                    onVolumeChange(it)
                },
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onToggleTheme, border = BorderStroke(1.dp, c.border), modifier = Modifier.weight(1f)) {
                    Text(if (state.isDarkTheme) "Modo Claro" else "Modo Escuro", color = c.textPrimary, fontSize = 11.5.sp, maxLines = 1)
                }
                OutlinedButton(onClick = onEnterPip, border = BorderStroke(1.dp, c.accent), modifier = Modifier.weight(1f)) {
                    Text("PiP", color = c.accent, fontSize = 11.5.sp, maxLines = 1)
                }
                OutlinedButton(onClick = onToggleHud, border = BorderStroke(1.dp, c.accent), modifier = Modifier.weight(1f)) {
                    Text("HUD", color = c.accent, fontSize = 11.5.sp, maxLines = 1)
                }
                OutlinedButton(onClick = onOpenVoice, border = BorderStroke(1.dp, c.accent), modifier = Modifier.weight(1f)) {
                    Text("Voz", color = c.accent, fontSize = 11.5.sp, maxLines = 1)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenAlerts, border = BorderStroke(1.dp, c.border), modifier = Modifier.weight(1f)) {
                    Text("Alertas Motor", color = c.textPrimary, fontSize = 12.sp)
                }
                Button(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Configurações OBD2", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun FullScreenHudOverlay(
    state: CockpitUiState,
    onExitHud: () -> Unit,
) {
    val c = CockpitTokens.colors
    val rpmRatio = (state.rpm.toFloat() / state.maxRpm.toFloat()).coerceIn(0f, 1f)
    val shiftColor = when {
        rpmRatio >= 0.85f -> c.red
        rpmRatio >= 0.72f -> c.amber
        else -> c.accent
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(onClick = onExitHud)
            .graphicsLayer { scaleY = -1f }
            .padding(horizontal = 36.dp, vertical = 22.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Minimal RPM shift bar at top
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1A1A1A)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(rpmRatio)
                        .fillMaxHeight()
                        .background(shiftColor),
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = state.speedKmh.toString(),
                    color = if (state.activeAlert?.isCritical == true) c.red else Color.White,
                    fontSize = 112.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "km/h · ${formatIntPt(state.rpm)} RPM · ${state.coolantC} °C",
                    color = shiftColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }

            if (state.activeAlert != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = c.red, modifier = Modifier.size(26.dp))
                    Text(state.activeAlert.message, color = c.red, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Text(
                    text = "Toque na tela para sair do Modo HUD",
                    color = Color(0xFF555555),
                    fontSize = 13.sp,
                )
            }
        }
    }
}

@Composable
private fun PipMiniOverlay(state: CockpitUiState) {
    val c = CockpitTokens.colors
    val alert = state.activeAlert
    val borderColor = when {
        alert?.isCritical == true -> c.red
        alert != null -> c.amber
        else -> c.border
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0F10))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Subtle status dot + RPM
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        when {
                            state.sourceMode == DataSourceMode.GPS_MULTIMEDIA -> if (state.gpsReady) c.emerald else c.accent
                            state.isConnected -> c.emerald
                            else -> c.red
                        },
                    ),
            )
            Text(
                text = if (state.sourceMode == DataSourceMode.GPS_MULTIMEDIA) "GPS" else "${formatIntPt(state.rpm)} RPM",
                color = c.textSecondary,
                fontSize = 10.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }

        // Big legible speed
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = state.speedKmh.toString(),
                color = if (alert?.isCritical == true) c.red else Color.White,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = "km/h",
                color = c.accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 5.dp),
            )
        }

        // Coolant & Battery footer (or active alert)
        if (state.sourceMode == DataSourceMode.GPS_MULTIMEDIA) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Text(
                    text = "${state.weather.tempC} °C",
                    color = c.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "${formatDecimal(state.tripDistanceKm.toFloat())} km",
                    color = c.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        } else if (alert != null) {
            Text(
                text = alert.message,
                color = borderColor,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Text(
                    text = "${state.coolantC} °C",
                    color = c.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "${formatDecimal(state.batteryV)} V",
                    color = c.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
    }
}

@Composable
private fun SplitCompanionScreen(
    state: CockpitUiState,
    onMediaPlayPause: () -> Unit,
    onMediaNext: () -> Unit,
    onOpenSettings: () -> Unit,
    onEnterPip: () -> Unit,
) {
    val c = CockpitTokens.colors
    val rpmRatio = (state.rpm.toFloat() / state.maxRpm.toFloat()).coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (state.isConnected) c.emerald else c.red),
                )
                Text(state.sourceMode.badge, color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onEnterPip) { Text("PiP", color = c.accent, fontSize = 12.sp) }
                TextButton(onClick = onOpenSettings) { Text("Config", color = c.textPrimary, fontSize = 12.sp) }
            }
        }

        CockpitCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = state.speedKmh.toString(),
                    color = c.textPrimary,
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text("km/h · ${formatIntPt(state.rpm)} RPM", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(c.gaugeTrack),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(rpmRatio)
                            .fillMaxHeight()
                            .background(if (rpmRatio > 0.8f) c.red else c.accent),
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TelemetryPill("Motor", "${state.coolantC} °C", if (state.coolantC >= state.thresholds.maxCoolantC) c.red else c.textSecondary, Modifier.weight(1f))
            TelemetryPill("Bateria", "${formatDecimal(state.batteryV)} V", c.textSecondary, Modifier.weight(1f))
        }

        CockpitCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(state.media.title, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(state.media.source, color = c.textSecondary, fontSize = 11.sp, maxLines = 1)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = onMediaPlayPause) {
                        Text(if (state.media.isPlaying) "Pausar" else "Tocar", color = c.accent, fontSize = 12.sp)
                    }
                    TextButton(onClick = onMediaNext) {
                        Text("Próxima", color = c.textPrimary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProbeRow(label: String, value: String) {
    val c = CockpitTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(c.surfaceElevated)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = c.textSecondary, fontSize = 11.5.sp)
        Text(
            value,
            color = c.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun AlertsConfigDialog(
    thresholds: AlertThresholds,
    onDismiss: () -> Unit,
    onSave: (AlertThresholds) -> Unit,
) {
    val c = CockpitTokens.colors
    var maxCoolant by remember { mutableIntStateOf(thresholds.maxCoolantC) }
    var minBattery by remember { mutableFloatStateOf(thresholds.minBatteryV) }
    var maxSpeed by remember { mutableIntStateOf(thresholds.maxSpeedKmh) }
    var sound by remember { mutableStateOf(thresholds.soundEnabled) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Text("Configurar Alertas", color = c.textPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThresholdSlider(
                    label = "Temperatura máxima do motor",
                    valueText = "$maxCoolant °C",
                    value = maxCoolant.toFloat(),
                    range = 92f..115f,
                    onChange = { maxCoolant = it.toInt() },
                )
                ThresholdSlider(
                    label = "Tensão mínima da bateria",
                    valueText = "${formatDecimal(minBattery)} V",
                    value = minBattery,
                    range = 11.2f..13.2f,
                    onChange = { minBattery = it },
                )
                ThresholdSlider(
                    label = "Alerta de velocidade",
                    valueText = "$maxSpeed km/h",
                    value = maxSpeed.toFloat(),
                    range = 60f..180f,
                    onChange = { maxSpeed = it.toInt() },
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Aviso sonoro em alertas críticos", color = c.textPrimary, fontSize = 12.5.sp)
                    Switch(
                        checked = sound,
                        onCheckedChange = { sound = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(AlertThresholds(maxCoolant, minBattery, maxSpeed, sound)) },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = c.textPrimary)
            }
        },
    )
}

@Composable
private fun ThresholdSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val c = CockpitTokens.colors
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = c.textSecondary, fontSize = 12.sp)
            Text(
                text = valueText,
                color = c.accent,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = c.accent,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.gaugeTrack,
            ),
        )
    }
}

@Composable
private fun CockpitSettingsDialog(
    state: CockpitUiState,
    onDismiss: () -> Unit,
    onSelectSource: (DataSourceMode) -> Unit,
    onConnectBluetooth: () -> Unit,
    onConnectBle: () -> Unit,
    onReconnectLast: () -> Unit,
    onDisconnect: () -> Unit,
    onTestAdapter: () -> Unit,
    onSelectTheme: (ThemePreference) -> Unit,
    onSelectLook: (AppLook) -> Unit,
    onSelectPaint: (CarPaint) -> Unit,
    onSelectMarker: (MapIcon, MapIconColor) -> Unit,
    onToggleAutoLaunch: (Boolean) -> Unit,
    onUpdateProfile: (VehicleProfile) -> Unit,
    onOpenMediaAccess: () -> Unit,
    onOpenClassicAndrObd: () -> Unit,
    onOpenObdPreferences: () -> Unit,
    onOpenAlerts: () -> Unit,
    onToggleReadMessages: (Boolean) -> Unit,
) {
    if (state.look == AppLook.ELECTRIC) {
        ElectricSettingsDialog(
            state,
            SettingsActions(
                dismiss = onDismiss,
                selectSource = onSelectSource,
                connectBluetooth = onConnectBluetooth,
                connectBle = onConnectBle,
                reconnectLast = onReconnectLast,
                disconnect = onDisconnect,
                testAdapter = onTestAdapter,
                selectTheme = onSelectTheme,
                selectLook = onSelectLook,
                selectPaint = onSelectPaint,
                selectMarker = onSelectMarker,
                toggleAutoLaunch = onToggleAutoLaunch,
                updateProfile = onUpdateProfile,
                openClassicAndrObd = onOpenClassicAndrObd,
                openObdPreferences = onOpenObdPreferences,
                openAlerts = onOpenAlerts,
                toggleReadMessages = onToggleReadMessages,
                openNotificationAccess = onOpenMediaAccess,
            ),
        )
        return
    }
    val c = CockpitTokens.colors
    val scroll = rememberScrollState()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .clip(RoundedCornerShape(20.dp))
                .background(c.surface)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Configurações · Viasense", color = c.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onDismiss) {
                    Text("Fechar", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Left column: Connection & data source
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Conexão direta ELM327", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onConnectBluetooth,
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("BT Clássico", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onConnectBle,
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("BT LE (iOS)", color = c.accent, fontSize = 11.5.sp, maxLines = 1)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.savedAdapterName.isNotBlank()) {
                            OutlinedButton(
                                onClick = onReconnectLast,
                                border = BorderStroke(1.dp, c.accent),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Reconectar", color = c.accent, fontSize = 11.5.sp, maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = onTestAdapter,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Testar ELM327", color = c.textPrimary, fontSize = 11.5.sp, maxLines = 1)
                        }
                        if (state.sourceMode == DataSourceMode.LIVE_OBD && (state.isConnected || state.isConnecting)) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                border = BorderStroke(1.dp, c.red),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Desligar", color = c.red, fontSize = 11.5.sp, maxLines = 1)
                            }
                        }
                    }

                    Text("Fonte de dados", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    DataSourceMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceElevated)
                                .clickable { onSelectSource(mode) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = state.sourceMode == mode, onClick = { onSelectSource(mode) })
                            Spacer(Modifier.width(4.dp))
                            Column {
                                Text(mode.title, color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(mode.description, color = c.textSecondary, fontSize = 10.sp, maxLines = 2)
                            }
                        }
                    }
                }

                // Right column: Clone compat, fuel, theme, media & classic fallback
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Modo Clone ELM327 v2.1", color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Evita ATST/ATAT/ATSP0 repetidos", color = c.textSecondary, fontSize = 10.sp)
                        }
                        Switch(
                            checked = state.vehicleProfile.cloneCompatMode,
                            onCheckedChange = {
                                onUpdateProfile(state.vehicleProfile.copy(cloneCompatMode = it))
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent),
                        )
                    }

                    Text("Combustível (cálculo de consumo)", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FuelType.entries.forEach { fuel ->
                            val selected = state.vehicleProfile.fuelType == fuel
                            OutlinedButton(
                                onClick = { onUpdateProfile(state.vehicleProfile.copy(fuelType = fuel)) },
                                border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(fuel.label, color = if (selected) c.accent else c.textPrimary, fontSize = 10.5.sp, maxLines = 1)
                            }
                        }
                    }

                    DisplacementSetting(state.vehicleProfile, onUpdateProfile)

                    Text("Visual do app", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLook.entries.forEach { look ->
                            val selected = state.look == look
                            OutlinedButton(
                                onClick = { onSelectLook(look) },
                                border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.border),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(look.label, color = if (selected) c.accent else c.textPrimary, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }

                    Text("Tema", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ThemePreference.entries.forEach { pref ->
                            val selected = state.themePreference == pref
                            OutlinedButton(
                                onClick = { onSelectTheme(pref) },
                                border = BorderStroke(1.dp, if (selected) c.accent else c.border),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(pref.label, color = if (selected) c.accent else c.textPrimary, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }

                    MarkerPicker(state.mapIcon, state.mapIconColor, onSelectMarker)

                    // Media notification listener removed to avoid Play Protect sideload block

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Abrir ao conectar Bluetooth", color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Inicia o Cockpit ao ligar o carro", color = c.textSecondary, fontSize = 10.sp)
                        }
                        Switch(
                            checked = state.autoLaunchBtEnabled,
                            onCheckedChange = onToggleAutoLaunch,
                            colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceElevated)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ler mensagens ao chegar", color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("Em voz alta, e pergunta se quer responder", color = c.textSecondary, fontSize = 10.sp)
                        }
                        Switch(
                            checked = state.readMessages,
                            onCheckedChange = onToggleReadMessages,
                            colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenClassicAndrObd,
                            border = BorderStroke(1.dp, c.accent),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Tela clássica", color = c.accent, fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenObdPreferences,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Config. ELM327", color = c.textPrimary, fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    OfflineMapSetting()
                    UpdateSetting()
                }
            }
        }
    }
}

@Composable
private fun MarkerPicker(icon: MapIcon, color: MapIconColor, onSelect: (MapIcon, MapIconColor) -> Unit) {
    val c = CockpitTokens.colors
    val shape = RoundedCornerShape(10.dp)
    Text("Ícone no mapa", color = c.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MapIcon.entries.forEach { option ->
            val selected = option == icon
            val preview = remember(option, color) { markerBitmap(option, color.argb, 128).asImageBitmap() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .pressable { onSelect(option, color) }
                    .clip(shape)
                    .background(c.surfaceElevated)
                    .border(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.border, shape)
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(preview, contentDescription = null, modifier = Modifier.size(36.dp))
                Text(option.label, color = if (selected) c.accent else c.textPrimary, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        MapIconColor.entries.forEach { option ->
            val selected = option == color
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .pressable { onSelect(icon, option) }
                    .clip(CircleShape)
                    .border(2.dp, if (selected) c.accent else Color.Transparent, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color(option.argb))
                    .border(1.dp, c.border, CircleShape)
                    .semantics {
                        contentDescription = option.label
                        this.selected = selected
                    },
            )
        }
    }
}
