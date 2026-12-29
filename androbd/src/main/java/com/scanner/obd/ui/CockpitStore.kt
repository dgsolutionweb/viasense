package com.scanner.obd.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.fr3ts0n.ecu.EcuCodeItem
import com.fr3ts0n.ecu.EcuDataPv
import com.fr3ts0n.ecu.gui.androbd.CommService
import com.fr3ts0n.ecu.prot.obd.ElmProt
import com.fr3ts0n.ecu.prot.obd.ObdProt
import com.scanner.obd.service.CarBluetoothReceiver
import com.scanner.obd.service.MediaSessionBridge
import com.scanner.obd.service.ObdConnectionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

class CockpitStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickerJob: Job? = null
    private var simTick = 0
    private var lastAlertBeepMs = 0L
    private var toneGenerator: ToneGenerator? = null
    private var lastWeatherRefreshTick = -1000
    private var lastGpsLocation: Location? = null
    private var gpsSpeedKmh: Int = 0
    private var gpsAccuracyM: Float = 0f
    private var gpsHasFix: Boolean = false
    private var gpsLat: Double = -23.5505
    private var gpsLon: Double = -46.6333
    private var gpsListening = false
    private val speedLimits = SpeedLimits(appContext, scope)
    private var bluetoothOn = true

    private val gpsListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            gpsHasFix = true
            gpsAccuracyM = if (location.hasAccuracy()) location.accuracy else 0f
            gpsLat = location.latitude
            gpsLon = location.longitude
            LastFix.location = location
            val limit = if (_state.value.sourceMode == DataSourceMode.REALISTIC_DEMO) null else speedLimits.next(location)
            if (limit != _state.value.roadLimitKmh) _state.update { it.copy(roadLimitKmh = limit) }
            val spd = if (location.hasSpeed()) (location.speed * 3.6f).roundToInt().coerceIn(0, 260) else 0
            gpsSpeedKmh = if (spd < 3) 0 else spd

            val prev = lastGpsLocation
            if (prev != null && _state.value.sourceMode == DataSourceMode.GPS_MULTIMEDIA) {
                val distM = prev.distanceTo(location)
                if (distM in 3.0f..250.0f && location.accuracy <= 40f) {
                    _state.update {
                        it.copy(tripDistanceKm = it.tripDistanceKm + (distM / 1000.0))
                    }
                }
            }
            lastGpsLocation = location
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {
            gpsHasFix = false
            gpsSpeedKmh = 0
        }
    }
    private val samplesLock = Any()
    private var recordedSamples = mutableListOf<String>()
    private var scanTimestampMs = System.currentTimeMillis() - 60_000L
    private var liveAvgSampleSum = 0.0
    private var liveAvgSampleCount = 0
    private var liveStartupCaptured = false

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
    private val fileStampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    private val defaultDemoDtcs = listOf(
        DtcEntry(
            code = "P0171",
            title = "Mistura pobre no sistema (Banco 1)",
            explanation = "Excesso de ar ou pouco combustível. Verifique vazamento de vácuo, filtro de ar ou sensor MAF.",
            severity = DtcSeverity.WARNING,
            freezeFrame = linkedMapOf(
                "Velocidade" to "62 km/h",
                "Rotação (RPM)" to "2.180 RPM",
                "Temp. Motor" to "88 °C",
                "Carga do Motor" to "41 %",
                "Ajuste Curto (STFT)" to "+18,4 %",
                "Ajuste Longo (LTFT)" to "+14,2 %",
            ),
        ),
    )

    private val defaultMonitors = listOf(
        ReadinessMonitor("Catalisador", ok = true),
        ReadinessMonitor("Sensor O2", ok = true),
        ReadinessMonitor("Ignição", ok = true),
        ReadinessMonitor("Evaporativo", ok = false),
    )

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<CockpitUiState> = _state.asStateFlow()

    private val demoTracks = listOf(
        "Noite na Estrada" to "Spotify · Demo",
        "Horizonte Aberto" to "YouTube Music · Demo",
        "Pulso Urbano" to "Spotify · Demo",
    )
    private var trackIndex = 0
    private var trackElapsedSec = 102
    private val trackDurationSec = 235

    private fun initialState(): CockpitUiState {
        val thresholds = AlertThresholds(
            maxCoolantC = prefs.getInt(KEY_MAX_COOLANT, 102),
            minBatteryV = prefs.getFloat(KEY_MIN_BATTERY, 12.0f),
            maxSpeedKmh = prefs.getInt(KEY_MAX_SPEED, 120),
            soundEnabled = prefs.getBoolean(KEY_ALERT_SOUND, true),
        )
        val themePrefName = prefs.getString(KEY_THEME_PREF, ThemePreference.DARK.name)
        val themePref = runCatching { ThemePreference.valueOf(themePrefName ?: "DARK") }
            .getOrDefault(ThemePreference.DARK)
        val isDark = resolveIsDark(themePref)

        val fuelName = prefs.getString(KEY_FUEL_TYPE, FuelType.FLEX.name)
        val fuel = runCatching { FuelType.valueOf(fuelName ?: "FLEX") }.getOrDefault(FuelType.FLEX)
        val profile = VehicleProfile(
            name = prefs.getString(KEY_VEHICLE_NAME, "Meu Carro") ?: "Meu Carro",
            displacementLiters = prefs.getFloat(KEY_DISPLACEMENT, 1.6f),
            fuelType = fuel,
            cloneCompatMode = prefs.getBoolean(KEY_CLONE_COMPAT, true),
        )
        ElmProt.cloneCompatMode = profile.cloneCompatMode

        val savedAdapter = ObdConnectionService.getLastSavedAdapter(appContext)
        val savedSourceName = prefs.getString(KEY_SOURCE_MODE, DataSourceMode.GPS_MULTIMEDIA.name)
        val sourceMode = runCatching { DataSourceMode.valueOf(savedSourceName ?: "GPS_MULTIMEDIA") }
            .getOrDefault(DataSourceMode.GPS_MULTIMEDIA)
        val isDemo = sourceMode == DataSourceMode.REALISTIC_DEMO
        val isGps = sourceMode == DataSourceMode.GPS_MULTIMEDIA
        val initialPoints = listOf(
            TelemetryPoint(1250f, 74f),
            TelemetryPoint(2050f, 70f),
            TelemetryPoint(1750f, 68f),
            TelemetryPoint(2150f, 73f),
            TelemetryPoint(1200f, 79f),
            TelemetryPoint(1450f, 76f),
            TelemetryPoint(3250f, 79f),
            TelemetryPoint(2300f, 84f),
            TelemetryPoint(1400f, 81f),
            TelemetryPoint(2200f, 82f),
            TelemetryPoint(2050f, 92f),
        )

        return CockpitUiState(
            sourceMode = sourceMode,
            isConnected = isDemo,
            connectionLabel = when {
                isDemo -> "OBD Conectado · DEMO"
                isGps -> "Multimídia · GPS"
                else -> "OBD Desconectado"
            },
            protocolLabel = when {
                isDemo -> "CAN 11-bit · 500 kbps"
                isGps -> "Sem adaptador OBD2"
                else -> "Aguardando adaptador"
            },
            themePreference = themePref,
            isDarkTheme = isDark,
            look = AppLook.fromName(prefs.getString("app_look", null)),
            readMessages = prefs.getBoolean("read_messages", false),
            carPaint = CarPaint.fromName(prefs.getString("car_paint", null)),
            mapIcon = MapIcon.fromName(prefs.getString("map_icon", null)),
            mapIconColor = MapIconColor.fromName(prefs.getString("map_icon_color", null)),
            vehicleProfile = profile,
            savedAdapterName = savedAdapter?.second.orEmpty(),
            savedAdapterIsBle = savedAdapter?.third ?: false,
            currentTime = timeFormat.format(Date()),
            thresholds = thresholds,
            speedKmh = if (isDemo) 84 else 0,
            rpm = if (isDemo) 2450 else 0,
            coolantC = if (isDemo) 89 else 0,
            batteryV = if (isDemo) 14.2f else 0f,
            consumptionKmL = if (isDemo) 12.4f else 0f,
            engineLoadPct = if (isDemo) 38 else 0,
            throttlePct = if (isDemo) 24 else 0,
            intakeAirC = if (isDemo) 34 else 0,
            startupBatteryV = if (isDemo) 12.5f else 0f,
            dtcCodes = if (isDemo) defaultDemoDtcs else emptyList(),
            dtcsRead = isDemo,
            readinessMonitors = if (isDemo) defaultMonitors else listOf(
                ReadinessMonitor("Catalisador", ok = false, statusLabel = "OBD off"),
                ReadinessMonitor("Sensor O2", ok = false, statusLabel = "OBD off"),
                ReadinessMonitor("Ignição", ok = false, statusLabel = "OBD off"),
                ReadinessMonitor("Evaporativo", ok = false, statusLabel = "OBD off"),
            ),
            lastScanLabel = when {
                isDemo -> "Verificado há 1 min"
                isGps -> "Conecte um ELM327 para diagnosticar"
                else -> "Conecte o adaptador"
            },
            tripDistanceKm = if (isDemo) 18.4 else 0.0,
            tripDurationSec = if (isDemo) 26 * 60 else 0,
            avgConsumptionKmL = if (isDemo) 12.8 else 0.0,
            avgSpeedKmh = if (isDemo) 42 else 0,
            maxSpeedKmh = if (isDemo) 96 else 0,
            maxCoolantSeenC = if (isDemo) 92 else 0,
            minBatterySeenV = if (isDemo) 12.1f else 0f,
            chartPoints = if (isDemo) initialPoints else emptyList(),
            recentSessions = loadSessions(),
            autoLaunchBtEnabled = prefs.getBoolean(CarBluetoothReceiver.KEY_AUTO_LAUNCH, false),
            hasMediaAccess = MediaSessionBridge.hasNotificationAccess(appContext),
        )
    }

    fun start() {
        if (tickerJob?.isActive == true) return
        startGpsTrackingIfPermitted()
        if (_state.value.sourceMode == DataSourceMode.LIVE_OBD) ObdConnectionService.autoConnect(appContext)
        tickerJob = scope.launch {
            while (isActive) {
                delay(500L)
                tick()
            }
        }
    }

    fun stop() {
        ObdConnectionService.keepTrying = false
        stopGpsTracking()
        tickerJob?.cancel()
        tickerJob = null
    }

    @SuppressLint("MissingPermission")
    fun startGpsTrackingIfPermitted() {
        if (gpsListening) return
        val hasFine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return
        try {
            val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            val provider = when {
                hasFine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                else -> null
            } ?: return
            lm.getLastKnownLocation(provider)?.let { loc ->
                gpsLat = loc.latitude
                gpsLon = loc.longitude
                lastGpsLocation = loc
            }
            lm.requestLocationUpdates(provider, 1_000L, 2f, gpsListener, Looper.getMainLooper())
            gpsListening = true
        } catch (_: Exception) {
            gpsListening = false
        }
    }

    private fun stopGpsTracking() {
        if (!gpsListening) return
        try {
            val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm?.removeUpdates(gpsListener)
        } catch (_: Exception) {
        }
        gpsListening = false
    }

    fun destroy() {
        stop()
        scope.cancel()
        try {
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }

    fun setAutoLaunchBt(enabled: Boolean) {
        val lastAddr = ObdConnectionService.getLastSavedAdapter(appContext)?.first
        prefs.edit()
            .putBoolean(CarBluetoothReceiver.KEY_AUTO_LAUNCH, enabled)
            .apply {
                if (lastAddr != null) putString(CarBluetoothReceiver.KEY_TRIGGER_ADDRESS, lastAddr)
            }
            .apply()
        _state.update { it.copy(autoLaunchBtEnabled = enabled) }
    }

    /** Read each message aloud as it arrives and offer to answer it. */
    fun setReadMessages(enabled: Boolean) {
        prefs.edit().putBoolean("read_messages", enabled).apply()
        _state.update { it.copy(readMessages = enabled) }
    }

    fun openAppByPackage(pkg: String, fallbackUri: String? = null): Boolean {
        return try {
            val launch = appContext.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(launch)
                true
            } else if (fallbackUri != null) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUri)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
                true
            } else {
                // Generic MAIN/LAUNCHER resolution fallback
                val probe = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setPackage(pkg)
                }
                val resolved = appContext.packageManager.queryIntentActivities(probe, 0).firstOrNull()
                if (resolved != null) {
                    val explicit = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        setClassName(resolved.activityInfo.packageName, resolved.activityInfo.name)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    appContext.startActivity(explicit)
                    true
                } else {
                    false
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    fun dialNumber(number: String): Boolean {
        val cleaned = number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (cleaned.isBlank()) return false
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleaned")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openVoiceAssistant(): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getMediaVolumeFraction(): Float {
        val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0.5f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return cur.toFloat() / max.toFloat()
    }

    fun setMediaVolumeFraction(fraction: Float) {
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = (fraction.coerceIn(0f, 1f) * max).roundToInt()
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (_: Exception) {
        }
    }

    fun cycleThemeQuick() {
        val next = when (_state.value.themePreference) {
            ThemePreference.DARK -> ThemePreference.LIGHT
            ThemePreference.LIGHT -> ThemePreference.DARK
            ThemePreference.AUTO -> ThemePreference.DARK
        }
        setThemePreference(next)
    }

    fun setThemePreference(pref: ThemePreference) {
        prefs.edit().putString(KEY_THEME_PREF, pref.name).apply()
        _state.update {
            it.copy(
                themePreference = pref,
                isDarkTheme = resolveIsDark(pref),
            )
        }
    }

    fun setMapMarker(icon: MapIcon, color: MapIconColor) {
        prefs.edit().putString("map_icon", icon.name).putString("map_icon_color", color.name).apply()
        _state.update { it.copy(mapIcon = icon, mapIconColor = color) }
    }

    fun setLook(look: AppLook) {
        prefs.edit().putString("app_look", look.name).apply()
        _state.update { it.copy(look = look) }
    }

    fun setCarPaint(paint: CarPaint) {
        prefs.edit().putString("car_paint", paint.name).apply()
        _state.update { it.copy(carPaint = paint) }
    }

    fun toggleHudMirror() {
        _state.update { it.copy(isHudMirrored = !it.isHudMirrored) }
    }

    fun updateVehicleProfile(profile: VehicleProfile) {
        prefs.edit()
            .putString(KEY_VEHICLE_NAME, profile.name)
            .putFloat(KEY_DISPLACEMENT, profile.displacementLiters)
            .putString(KEY_FUEL_TYPE, profile.fuelType.name)
            .putBoolean(KEY_CLONE_COMPAT, profile.cloneCompatMode)
            .apply()
        ElmProt.cloneCompatMode = profile.cloneCompatMode
        _state.update { it.copy(vehicleProfile = profile) }
    }

    fun setSourceMode(mode: DataSourceMode) {
        prefs.edit().putString(KEY_SOURCE_MODE, mode.name).apply()
        val conn = ObdConnectionService.snapshot.value
        val saved = ObdConnectionService.getLastSavedAdapter(appContext)
        when (mode) {
            DataSourceMode.GPS_MULTIMEDIA -> {
                startGpsTrackingIfPermitted()
                lastGpsLocation = null
                _state.update {
                    it.copy(
                        sourceMode = mode,
                        isConnected = false,
                        isConnecting = false,
                        gpsReady = gpsHasFix,
                        connectionLabel = if (gpsHasFix) "Multimídia · GPS Ativo" else "Multimídia · GPS",
                        protocolLabel = "Sem adaptador OBD2",
                        speedKmh = gpsSpeedKmh,
                        rpm = 0,
                        coolantC = 0,
                        batteryV = 0f,
                        consumptionKmL = 0f,
                        engineLoadPct = 0,
                        throttlePct = 0,
                        intakeAirC = 0,
                        startupBatteryV = 0f,
                        dtcCodes = emptyList(),
                        readinessMonitors = listOf(
                            ReadinessMonitor("Catalisador", ok = false, statusLabel = "OBD off"),
                            ReadinessMonitor("Sensor O2", ok = false, statusLabel = "OBD off"),
                            ReadinessMonitor("Ignição", ok = false, statusLabel = "OBD off"),
                            ReadinessMonitor("Evaporativo", ok = false, statusLabel = "OBD off"),
                        ),
                        tripDistanceKm = 0.0,
                        tripDurationSec = 0,
                        avgConsumptionKmL = 0.0,
                        avgSpeedKmh = 0,
                        maxSpeedKmh = gpsSpeedKmh,
                        maxCoolantSeenC = 0,
                        minBatterySeenV = 0f,
                        chartPoints = emptyList(),
                        lastScanLabel = "Conecte um ELM327 para diagnosticar",
                        dtcsRead = false,
                    )
                }
            }

            DataSourceMode.LIVE_OBD -> {
            liveAvgSampleSum = 0.0
            liveAvgSampleCount = 0
            liveStartupCaptured = false
            _state.update {
                it.copy(
                    sourceMode = mode,
                    isConnected = conn.isConnected,
                    isConnecting = conn.isConnecting,
                    savedAdapterName = saved?.second.orEmpty(),
                    savedAdapterIsBle = saved?.third ?: false,
                    connectionLabel = buildLiveConnectionLabel(conn.isConnected, conn.isConnecting, conn.deviceName),
                    protocolLabel = ElmProt.lastProtocolDescription.ifBlank { "Aguardando protocolo" },
                    // Clear simulated values so demo data never leaks into live OBD mode
                    speedKmh = 0,
                    rpm = 0,
                    coolantC = 0,
                    batteryV = ElmProt.lastBatteryVoltage,
                    consumptionKmL = 0f,
                    engineLoadPct = 0,
                    throttlePct = 0,
                    intakeAirC = 0,
                    startupBatteryV = ElmProt.lastBatteryVoltage,
                    dtcCodes = emptyList(),
                    readinessMonitors = listOf(
                        ReadinessMonitor("Catalisador", ok = false, statusLabel = "Aguardando"),
                        ReadinessMonitor("Sensor O2", ok = false, statusLabel = "Aguardando"),
                        ReadinessMonitor("Ignição", ok = false, statusLabel = "Aguardando"),
                        ReadinessMonitor("Evaporativo", ok = false, statusLabel = "Aguardando"),
                    ),
                    tripDistanceKm = 0.0,
                    tripDurationSec = 0,
                    avgConsumptionKmL = 0.0,
                    avgSpeedKmh = 0,
                    maxSpeedKmh = 0,
                    maxCoolantSeenC = 0,
                    minBatterySeenV = ElmProt.lastBatteryVoltage,
                    chartPoints = emptyList(),
                    lastScanLabel = "Aguardando leitura",
                    dtcsRead = false,
                )
            }
            if (conn.isConnected) {
                // the connection service starts live data once the adapter is ready
                CommService.elm.requestVoltage()
            }
            }

            DataSourceMode.REALISTIC_DEMO -> {
                _state.update {
                    it.copy(
                        sourceMode = mode,
                        isConnected = true,
                        isConnecting = false,
                        connectionLabel = "OBD Conectado · DEMO",
                        protocolLabel = "CAN 11-bit · 500 kbps",
                        dtcCodes = defaultDemoDtcs,
                        dtcsRead = true,
                        readinessMonitors = defaultMonitors,
                        startupBatteryV = 12.5f,
                        lastScanLabel = "Verificado há 1 min",
                    )
                }
            }
        }
    }

    fun updateThresholds(newThresholds: AlertThresholds) {
        prefs.edit()
            .putInt(KEY_MAX_COOLANT, newThresholds.maxCoolantC)
            .putFloat(KEY_MIN_BATTERY, newThresholds.minBatteryV)
            .putInt(KEY_MAX_SPEED, newThresholds.maxSpeedKmh)
            .putBoolean(KEY_ALERT_SOUND, newThresholds.soundEnabled)
            .apply()
        _state.update { it.copy(thresholds = newThresholds) }
    }

    fun scanFaultCodesAsync(onDone: (String) -> Unit) {
        val current = _state.value
        if (current.sourceMode == DataSourceMode.REALISTIC_DEMO) {
            scanTimestampMs = System.currentTimeMillis()
            _state.update {
                val refreshed = it.dtcCodes.ifEmpty { defaultDemoDtcs }
                it.copy(dtcCodes = refreshed, lastScanLabel = "Verificado agora")
            }
            val count = _state.value.dtcCodes.size
            onDone(if (count == 0) "Nenhum código de falha encontrado." else "$count código de falha encontrado.")
            return
        }

        if (!ObdConnectionService.snapshot.value.isConnected) {
            onDone("Conecte o adaptador OBD2 antes de ler falhas.")
            return
        }

        _state.update { it.copy(isScanningDtcs = true, lastScanLabel = "Lendo códigos da ECU...") }
        scope.launch {
            CommService.elm.setService(ObdProt.OBD_SVC_READ_CODES)
            val answered = waitForStoredCodes(maxWaitMs = 6_000L)
            val codes = readLiveDtcs()
            // Always restore live telemetry polling after scanning codes
            CommService.elm.setService(ObdProt.OBD_SVC_DATA)
            scanTimestampMs = System.currentTimeMillis()
            _state.update {
                it.copy(
                    isScanningDtcs = false,
                    dtcCodes = codes,
                    dtcsRead = answered,
                    lastScanLabel = if (answered) "Verificado agora" else "A ECU não respondeu",
                )
            }
            val msg = if (!answered) {
                "A ECU não respondeu. Ligue a ignição e tente de novo."
            } else if (codes.isEmpty()) {
                "Nenhum DTC confirmado na ECU."
            } else {
                "${codes.size} código(s) lido(s) da ECU."
            }
            withContext(Dispatchers.Main) { onDone(msg) }
        }
    }

    fun clearFaultCodesAsync(onDone: (String) -> Unit) {
        val current = _state.value
        if (current.sourceMode == DataSourceMode.REALISTIC_DEMO) {
            scanTimestampMs = System.currentTimeMillis()
            _state.update {
                it.copy(
                    dtcCodes = emptyList(),
                    lastScanLabel = "Limpo agora · monitores resetados",
                    readinessMonitors = it.readinessMonitors.map { monitor ->
                        monitor.copy(ok = false, statusLabel = "Pendente")
                    },
                )
            }
            onDone("Códigos limpos (DEMO). Monitores voltaram para Pendente.")
            return
        }

        if (!ObdConnectionService.snapshot.value.isConnected) {
            onDone("Conecte o adaptador OBD2 antes de limpar falhas.")
            return
        }

        _state.update { it.copy(isScanningDtcs = true, lastScanLabel = "Limpando falhas na ECU...") }
        scope.launch {
            CommService.elm.setService(ObdProt.OBD_SVC_CLEAR_CODES)
            delay(600L)
            CommService.elm.setService(ObdProt.OBD_SVC_READ_CODES)
            val answered = waitForStoredCodes(maxWaitMs = 6_000L)
            val remaining = readLiveDtcs()
            CommService.elm.setService(ObdProt.OBD_SVC_DATA)
            scanTimestampMs = System.currentTimeMillis()
            _state.update {
                it.copy(
                    isScanningDtcs = false,
                    dtcCodes = remaining,
                    dtcsRead = answered,
                    lastScanLabel = if (answered) "Limpo agora · monitores resetados" else "Limpeza não confirmada",
                    readinessMonitors = it.readinessMonitors.map { monitor ->
                        monitor.copy(ok = false, statusLabel = "Pendente")
                    },
                )
            }
            val msg = if (!answered) {
                "Limpeza enviada, mas a ECU não confirmou. Leia os códigos de novo."
            } else if (remaining.isEmpty()) {
                "Falhas limpas! Monitores de prontidão reiniciados."
            } else {
                "Limpeza enviada. Ainda restam ${remaining.size} código(s)."
            }
            withContext(Dispatchers.Main) { onDone(msg) }
        }
    }

    fun runAdapterDiagnosticAsync(onDone: (AdapterProbeResult) -> Unit) {
        val current = _state.value
        if (current.sourceMode == DataSourceMode.REALISTIC_DEMO) {
            val demoResult = AdapterProbeResult(
                adapterInfo = "ELM327 v1.5 (Simulado · DEMO)",
                protocol = "ISO 15765-4 CAN 11-bit 500k",
                batteryV = current.batteryV,
                supportsAtst = true,
                supportsAtat = true,
                recommendation = "Modo Demo ativo. Ao conectar o adaptador real, este teste identifica se é BT Clássico/BLE e v1.5/v2.1.",
            )
            _state.update { it.copy(lastProbeResult = demoResult) }
            onDone(demoResult)
            return
        }

        if (!ObdConnectionService.snapshot.value.isConnected) {
            val disconnected = AdapterProbeResult(
                adapterInfo = "Desconectado",
                protocol = "-",
                batteryV = 0f,
                supportsAtst = ElmProt.supportsAtst,
                supportsAtat = ElmProt.supportsAtat,
                recommendation = "Conecte o adaptador Bluetooth ou BLE primeiro.",
            )
            _state.update { it.copy(lastProbeResult = disconnected) }
            onDone(disconnected)
            return
        }

        scope.launch {
            CommService.elm.runAdapterProbe()
            waitForElmIdle(maxWaitMs = 3_500L)
            val info = ElmProt.lastAdapterInfo.ifBlank { "Adaptador não identificado" }
            val proto = ElmProt.lastProtocolDescription.ifBlank { CommService.elm.status.name }
            val voltage = ElmProt.lastBatteryVoltage
            val atst = ElmProt.supportsAtst
            val atat = ElmProt.supportsAtat
            val isCloneV21 = info.contains("2.1") || !atst || !atat
            val recommendation = when {
                isCloneV21 -> "Detectado clone ELM327 v2.1 (ou suporte limitado a ATST/ATAT). Recomendamos manter o Modo Compatibilidade ativado."
                else -> "Adaptador respondeu normalmente aos comandos testados. Pronto para leitura contínua!"
            }
            if (isCloneV21) {
                ElmProt.cloneCompatMode = true
                _state.update { it.copy(vehicleProfile = it.vehicleProfile.copy(cloneCompatMode = true)) }
            }
            val result = AdapterProbeResult(
                adapterInfo = info,
                protocol = proto,
                batteryV = voltage,
                supportsAtst = atst,
                supportsAtat = atat,
                recommendation = recommendation,
            )
            _state.update { it.copy(lastProbeResult = result) }
            withContext(Dispatchers.Main) { onDone(result) }
        }
    }

    fun toggleRecording() {
        val startRecording = !_state.value.isRecordingSession
        if (startRecording) {
            synchronized(samplesLock) {
                recordedSamples = mutableListOf(
                    "hora,velocidade_kmh,rpm,arrefecimento_c,bateria_v,carga_pct,consumo_kml",
                )
            }
        } else {
            val snapshotLines = synchronized(samplesLock) {
                if (recordedSamples.size > 1) recordedSamples.toList() else emptyList()
            }
            if (snapshotLines.isNotEmpty()) {
                saveFile("sessao_obd", "csv", snapshotLines.joinToString("\n"))
            }
        }
        _state.update { it.copy(isRecordingSession = startRecording) }
    }

    fun startNewTrip() {
        _state.update { current ->
            val saved = if (current.tripDistanceKm >= 0.2) {
                listOf(
                    TripSession(
                        id = System.currentTimeMillis(),
                        label = dayAndTime(System.currentTimeMillis()),
                        distanceKm = current.tripDistanceKm,
                        durationMin = max(1, current.tripDurationSec / 60),
                        avgConsumptionKmL = current.avgConsumptionKmL,
                        maxCoolantC = current.maxCoolantSeenC,
                        minBatteryV = current.minBatterySeenV.toDouble(),
                        maxSpeedKmh = current.maxSpeedKmh,
                    ),
                ) + current.recentSessions.take(9)
            } else {
                current.recentSessions
            }
            saveSessions(saved)
            liveAvgSampleSum = 0.0
            liveAvgSampleCount = 0
            current.copy(
                tripDistanceKm = 0.0,
                tripDurationSec = 0,
                avgSpeedKmh = current.speedKmh,
                maxSpeedKmh = current.speedKmh,
                maxCoolantSeenC = current.coolantC,
                minBatterySeenV = current.batteryV,
                recentSessions = saved,
            )
        }
    }

    fun exportCsvIntent(kind: String): Intent? {
        return try {
            val s = _state.value
            val recordedCopy = synchronized(samplesLock) { recordedSamples.toList() }
            val lines = buildList {
                add("VIASENSE - RELATORIO ($kind)")
                add("Data,${SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("pt-BR")).format(Date())}")
                add("Veiculo,${s.vehicleProfile.name} (${formatDecimal(s.vehicleProfile.displacementLiters)} L · ${s.vehicleProfile.fuelType.label})")
                add("Fonte,${s.connectionLabel}")
                add("Protocolo,${s.protocolLabel}")
                add("")
                add("TELEMETRIA ATUAL")
                add("Velocidade,${s.speedKmh} km/h")
                add("RPM,${s.rpm}")
                add("Arrefecimento,${s.coolantC} C")
                add("Bateria,${formatDecimal(s.batteryV)} V")
                add("Consumo instantaneo,${formatDecimal(s.consumptionKmL)} km/L")
                add("Carga motor,${s.engineLoadPct} %")
                add("Acelerador,${s.throttlePct} %")
                add("")
                add("VIAGEM ATUAL")
                add("Distancia,${formatDecimal(s.tripDistanceKm.toFloat())} km")
                add("Tempo,${s.tripDurationSec / 60} min")
                add("Consumo medio,${formatDecimal(s.avgConsumptionKmL.toFloat())} km/L")
                add("Velocidade media / max,${s.avgSpeedKmh} / ${s.maxSpeedKmh} km/h")
                add("")
                add("CODIGOS DE FALHA (${s.dtcCodes.size})")
                if (s.dtcCodes.isEmpty()) {
                    add(if (s.dtcsRead) "Nenhum codigo confirmado" else "Codigos nao lidos")
                } else {
                    s.dtcCodes.forEach { dtc ->
                        add("${dtc.code},${dtc.severity.label},\"${dtc.title} - ${dtc.explanation}\"")
                    }
                }
                if (recordedCopy.size > 1) {
                    add("")
                    add("AMOSTRAS GRAVADAS")
                    addAll(recordedCopy)
                }
            }
            val file = saveFile("relatorio_viasense", "csv", lines.joinToString("\n")) ?: return null
            buildShareIntent(file, "text/csv", "Relatório Viasense (CSV)")
        } catch (_: Exception) {
            null
        }
    }

    fun exportPdfIntent(kind: String): Intent? {
        return try {
            val s = _state.value
            val doc = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas

            val titlePaint = Paint().apply {
                color = AndroidColor.rgb(11, 15, 20)
                textSize = 20f
                isFakeBoldText = true
            }
            val sectionPaint = Paint().apply {
                color = AndroidColor.rgb(8, 145, 178)
                textSize = 14f
                isFakeBoldText = true
            }
            val bodyPaint = Paint().apply {
                color = AndroidColor.rgb(30, 41, 59)
                textSize = 12f
            }

            var y = 48f
            canvas.drawText("Viasense — Relatório ($kind)", 36f, y, titlePaint)
            y += 22f
            canvas.drawText(
                "Data: ${SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.forLanguageTag("pt-BR")).format(Date())}",
                36f,
                y,
                bodyPaint,
            )
            y += 18f
            canvas.drawText(
                "Veículo: ${s.vehicleProfile.name} · ${formatDecimal(s.vehicleProfile.displacementLiters)} L · ${s.vehicleProfile.fuelType.label}",
                36f,
                y,
                bodyPaint,
            )
            y += 18f
            canvas.drawText("Conexão: ${s.connectionLabel} (${s.protocolLabel})", 36f, y, bodyPaint)

            y += 30f
            canvas.drawText("Telemetria", 36f, y, sectionPaint)
            y += 20f
            listOf(
                "Velocidade: ${s.speedKmh} km/h | Rotação: ${formatIntPt(s.rpm)} RPM",
                "Arrefecimento: ${s.coolantC} °C | Bateria: ${formatDecimal(s.batteryV)} V",
                "Carga Motor: ${s.engineLoadPct} % | Acelerador: ${s.throttlePct} %",
                "Consumo: ${formatDecimal(s.consumptionKmL)} km/L (médio ${formatDecimal(s.avgConsumptionKmL.toFloat())} km/L)",
                "Viagem: ${formatDecimal(s.tripDistanceKm.toFloat())} km em ${s.tripDurationSec / 60} min (máx ${s.maxSpeedKmh} km/h)",
            ).forEach { line ->
                canvas.drawText(line, 36f, y, bodyPaint)
                y += 18f
            }

            y += 22f
            canvas.drawText("Códigos de Falha (${s.dtcCodes.size})", 36f, y, sectionPaint)
            y += 20f
            if (s.dtcCodes.isEmpty()) {
                val empty = if (s.dtcsRead) "Nenhum código de falha confirmado na ECU." else "Códigos não lidos."
                canvas.drawText(empty, 36f, y, bodyPaint)
                y += 18f
            } else {
                s.dtcCodes.forEach { dtc ->
                    canvas.drawText("${dtc.code} [${dtc.severity.label}] — ${dtc.title}", 36f, y, bodyPaint)
                    y += 16f
                    canvas.drawText(dtc.explanation.take(86), 44f, y, bodyPaint)
                    y += 22f
                }
            }

            y += 18f
            canvas.drawText("Monitores de Prontidão", 36f, y, sectionPaint)
            y += 20f
            s.readinessMonitors.forEach { m ->
                canvas.drawText("• ${m.name}: ${m.statusLabel}", 36f, y, bodyPaint)
                y += 16f
            }

            doc.finishPage(page)
            val dir = appContext.getExternalFilesDir(null) ?: appContext.filesDir
            val file = File(dir, "relatorio_viasense_${fileStampFormat.format(Date())}.pdf")
            FileOutputStream(file).use { doc.writeTo(it) }
            doc.close()

            buildShareIntent(file, "application/pdf", "Relatório Viasense (PDF)")
        } catch (_: Exception) {
            null
        }
    }

    fun mediaPlayPause() {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        _state.update { it.copy(media = it.media.copy(isPlaying = !it.media.isPlaying)) }
    }

    fun mediaNext() {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
        if (!_state.value.media.isRealSession && _state.value.sourceMode == DataSourceMode.REALISTIC_DEMO) {
            trackIndex = (trackIndex + 1) % demoTracks.size
            trackElapsedSec = 0
            val (title, source) = demoTracks[trackIndex]
            _state.update {
                it.copy(
                    media = MediaState(
                        title = title,
                        source = source,
                        isPlaying = true,
                        progress = 0f,
                        elapsedLabel = "0:00",
                        durationLabel = formatSeconds(trackDurationSec),
                        isRealSession = false,
                    ),
                )
            }
        }
    }

    fun mediaPrevious() {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        if (!_state.value.media.isRealSession && _state.value.sourceMode == DataSourceMode.REALISTIC_DEMO) {
            trackIndex = (trackIndex - 1 + demoTracks.size) % demoTracks.size
            trackElapsedSec = 0
            val (title, source) = demoTracks[trackIndex]
            _state.update {
                it.copy(
                    media = MediaState(
                        title = title,
                        source = source,
                        isPlaying = true,
                        progress = 0f,
                        elapsedLabel = "0:00",
                        durationLabel = formatSeconds(trackDurationSec),
                        isRealSession = false,
                    ),
                )
            }
        }
    }

    fun launchNavigationApp(target: String): Boolean {
        val (uri, pkg) = when (target) {
            "waze" -> Uri.parse("https://waze.com/ul") to "com.waze"
            else -> Uri.parse("geo:0,0?q=") to "com.google.android.apps.maps"
        }
        if (openAppByPackage(pkg)) return true
        return try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val generic = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(generic)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    /** The adapter loses power with the car: that is the moment, and the place, it was parked. */
    private fun rememberParking() = scope.launch {
        var wasConnected = false
        ObdConnectionService.snapshot.collect { link ->
            if (wasConnected && !link.isConnected) LastFix.parkedAt()?.let { Parking.save(appContext, it.latitude, it.longitude) }
            wasConnected = link.isConnected
        }
    }

    init {
        rememberParking()
    }

    private fun watchConnection() {
        val live = _state.value.sourceMode == DataSourceMode.LIVE_OBD
        ObdConnectionService.keepTrying = live
        if (simTick % 10 != 0) return
        val on = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter?.isEnabled == true
        if (live && on && !bluetoothOn) ObdConnectionService.autoConnect(appContext)
        bluetoothOn = on
    }

    private fun tick() {
        simTick++
        watchConnection()
        // a tunnel, or no signal: the limit may have changed since
        val fix = LastFix.location
        if (_state.value.roadLimitKmh != null && fix != null && SystemClock.elapsedRealtime() - fix.elapsedRealtimeNanos / 1_000_000 > 15_000 && gpsSpeedKmh > 5) {
            speedLimits.clear()
            _state.update { it.copy(roadLimitKmh = null) }
        }
        val nowTime = timeFormat.format(Date())
        val elapsedMin = max(0, ((System.currentTimeMillis() - scanTimestampMs) / 60_000L).toInt())
        val scanLabel = when {
            elapsedMin == 0 -> "Verificado agora"
            elapsedMin == 1 -> "Verificado há 1 min"
            else -> "Verificado há $elapsedMin min"
        }

        // Refresh real media session if permission granted
        val hasMediaPerm = MediaSessionBridge.hasNotificationAccess(appContext)
        if (hasMediaPerm && simTick % 4 == 0) {
            MediaSessionBridge.refreshFromSessions(appContext)
        }
        val realMedia = MediaSessionBridge.media.value
        val latestMsg = MediaSessionBridge.inbox.chats.value.lastOrNull()
        val savedAdapter = ObdConnectionService.getLastSavedAdapter(appContext)
        val savedSourceName = prefs.getString(KEY_SOURCE_MODE, DataSourceMode.GPS_MULTIMEDIA.name)
        val sourceMode = runCatching { DataSourceMode.valueOf(savedSourceName ?: "GPS_MULTIMEDIA") }
            .getOrDefault(DataSourceMode.GPS_MULTIMEDIA)
        val isDemo = sourceMode == DataSourceMode.REALISTIC_DEMO
        val isGps = sourceMode == DataSourceMode.GPS_MULTIMEDIA

        // Refresh weather every ~30 minutes (Open-Meteo keyless API using real GPS coordinates)
        if (simTick - lastWeatherRefreshTick >= 3600 || lastWeatherRefreshTick < 0) {
            lastWeatherRefreshTick = simTick
            val lat = gpsLat
            val lon = gpsLon
            scope.launch {
                val fetched = CockpitWeatherClient.fetchCurrent(lat = lat, lon = lon)
                if (fetched != null) {
                    _state.update { it.copy(weather = fetched) }
                }
            }
        }

        _state.update { current ->
            val updatedBase = when (current.sourceMode) {
                DataSourceMode.GPS_MULTIMEDIA -> stepGpsMultimedia(current, nowTime)
                DataSourceMode.REALISTIC_DEMO -> stepRealisticDemo(current, nowTime, scanLabel)
                DataSourceMode.LIVE_OBD -> stepLiveObd(current, nowTime, scanLabel)
            }

            val autoDark = resolveIsDark(updatedBase.themePreference)
            val alert = evaluateAlert(updatedBase)
            if (alert?.isCritical == true && updatedBase.thresholds.soundEnabled) {
                maybeBeep()
            }

            if (updatedBase.isRecordingSession && simTick % 2 == 0) {
                synchronized(samplesLock) {
                    recordedSamples.add(
                        "$nowTime,${updatedBase.speedKmh},${updatedBase.rpm},${updatedBase.coolantC}," +
                            "${formatDecimal(updatedBase.batteryV)},${updatedBase.engineLoadPct}," +
                            formatDecimal(updatedBase.consumptionKmL),
                    )
                }
            }

            val nextMedia = when {
                hasMediaPerm && realMedia.hasActiveSession -> {
                    val prog = if (realMedia.durationMs > 0L) {
                        (realMedia.positionMs.toFloat() / realMedia.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    MediaState(
                        title = realMedia.title,
                        source = realMedia.artist.ifBlank { "Mídia do celular" },
                        isPlaying = realMedia.isPlaying,
                        progress = prog,
                        elapsedLabel = formatSeconds((realMedia.positionMs / 1000L).toInt()),
                        durationLabel = formatSeconds((realMedia.durationMs / 1000L).toInt()),
                        isRealSession = true,
                        appPackage = realMedia.packageName,
                        albumArt = realMedia.albumArt,
                    )
                }
                updatedBase.sourceMode == DataSourceMode.REALISTIC_DEMO -> {
                    if (updatedBase.media.isPlaying && simTick % 2 == 0) {
                        trackElapsedSec = (trackElapsedSec + 1) % trackDurationSec
                        updatedBase.media.copy(
                            progress = trackElapsedSec.toFloat() / trackDurationSec.toFloat(),
                            elapsedLabel = formatSeconds(trackElapsedSec),
                            isRealSession = false,
                        )
                    } else {
                        updatedBase.media
                    }
                }
                else -> MediaState(
                    title = "Controle de Mídia",
                    source = if (hasMediaPerm) "Nenhuma música tocando" else "Spotify / YouTube Music",
                    // without access to the session, the app cannot tell whether something is playing
                    isPlaying = (appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.isMusicActive == true,
                    progress = 0f,
                    elapsedLabel = "--:--",
                    durationLabel = "--:--",
                    isRealSession = false,
                )
            }

            updatedBase.copy(
                isDarkTheme = autoDark,
                activeAlert = alert,
                media = nextMedia,
                latestMessage = latestMsg,
                hasMediaAccess = hasMediaPerm,
                savedAdapterName = savedAdapter?.second.orEmpty(),
                savedAdapterIsBle = savedAdapter?.third ?: false,
            )
        }
    }

    private fun stepGpsMultimedia(
        current: CockpitUiState,
        nowTime: String,
    ): CockpitUiState {
        val nextDuration = if (gpsSpeedKmh > 3 && simTick % 2 == 0) {
            current.tripDurationSec + 1
        } else {
            current.tripDurationSec
        }
        val nextAvgSpeed = if (nextDuration > 5 && current.tripDistanceKm > 0.05) {
            (current.tripDistanceKm / (nextDuration / 3600.0)).roundToInt().coerceIn(0, 220)
        } else {
            current.avgSpeedKmh
        }
        return current.copy(
            isConnected = false,
            isConnecting = false,
            gpsReady = gpsHasFix,
            gpsAccuracyM = gpsAccuracyM,
            connectionLabel = if (gpsHasFix) "Multimídia · GPS Ativo" else "Multimídia · Buscando GPS",
            protocolLabel = "Sem adaptador OBD2",
            currentTime = nowTime,
            speedKmh = gpsSpeedKmh,
            rpm = 0,
            coolantC = 0,
            batteryV = 0f,
            consumptionKmL = 0f,
            engineLoadPct = 0,
            throttlePct = 0,
            dtcCodes = emptyList(),
            tripDurationSec = nextDuration,
            avgSpeedKmh = nextAvgSpeed,
            maxSpeedKmh = max(current.maxSpeedKmh, gpsSpeedKmh),
        )
    }

    private fun stepRealisticDemo(
        current: CockpitUiState,
        nowTime: String,
        scanLabel: String,
    ): CockpitUiState {
        val t = simTick * 0.11
        val wave = (sin(t) * 0.6 + sin(t * 0.37) * 0.4)
        val speed = (78 + wave * 28).roundToInt().coerceIn(32, 118)
        val gearRatio = when {
            speed < 48 -> 52.0
            speed < 68 -> 41.0
            speed < 92 -> 32.0
            else -> 27.0
        }
        val rpm = (speed * gearRatio + sin(t * 1.9) * 140).roundToInt().coerceIn(950, 5600)
        val coolant = (89 + sin(t * 0.22) * 3.0).roundToInt().coerceIn(85, 95)
        val battery = (14.2f + (sin(t * 0.4) * 0.12f).toFloat()).coerceIn(13.8f, 14.5f)
        val throttle = (18 + abs(sin(t * 0.8)) * 34).roundToInt().coerceIn(8, 72)
        val load = (26 + throttle * 0.72f).roundToInt().coerceIn(18, 86)
        val fuelFactor = when (current.vehicleProfile.fuelType) {
            FuelType.ETHANOL -> 0.72f
            FuelType.FLEX -> 0.88f
            FuelType.GASOLINE -> 1.0f
        }
        val instantKmL = ((16.5f - (load * 0.095f) + (sin(t * 0.5) * 0.6f).toFloat()) * fuelFactor)
            .coerceIn(4.5f, 18.5f)

        val deltaKm = (speed / 3600.0) * 0.5
        val nextDist = current.tripDistanceKm + deltaKm
        val nextDurationSec = if (simTick % 2 == 0) current.tripDurationSec + 1 else current.tripDurationSec
        val nextAvgSpeed = if (nextDurationSec > 0) {
            ((nextDist / (nextDurationSec / 3600.0))).roundToInt().coerceIn(1, 220)
        } else {
            current.avgSpeedKmh
        }

        val nextChart = if (simTick % 6 == 0) {
            (current.chartPoints + TelemetryPoint(rpm.toFloat(), coolant.toFloat())).takeLast(14)
        } else {
            current.chartPoints
        }

        return current.copy(
            isConnected = true,
            isConnecting = false,
            connectionLabel = "OBD Conectado · DEMO",
            protocolLabel = "CAN 11-bit · 500 kbps",
            currentTime = nowTime,
            lastScanLabel = if (current.dtcCodes.isEmpty() && current.lastScanLabel.startsWith("Limpo")) {
                current.lastScanLabel
            } else {
                scanLabel
            },
            speedKmh = speed,
            rpm = rpm,
            coolantC = coolant,
            batteryV = battery,
            consumptionKmL = instantKmL,
            engineLoadPct = load,
            throttlePct = throttle,
            intakeAirC = (34 + sin(t * 0.15) * 2).roundToInt(),
            tripDistanceKm = nextDist,
            tripDurationSec = nextDurationSec,
            avgConsumptionKmL = ((current.avgConsumptionKmL * 0.992) + (instantKmL * 0.008)),
            avgSpeedKmh = nextAvgSpeed,
            maxSpeedKmh = max(current.maxSpeedKmh, speed),
            maxCoolantSeenC = max(current.maxCoolantSeenC, coolant),
            minBatterySeenV = if (current.minBatterySeenV <= 0f) battery else min(current.minBatterySeenV, battery),
            chartPoints = nextChart,
        )
    }

    private fun stepLiveObd(
        current: CockpitUiState,
        nowTime: String,
        scanLabel: String,
    ): CockpitUiState {
        val conn = ObdConnectionService.snapshot.value
        val elmStatus = CommService.elm.status
        val connected = conn.isConnected ||
            elmStatus == ElmProt.STAT.CONNECTED ||
            elmStatus == ElmProt.STAT.ECU_DETECTED

        // Request ATRV periodically if PID 0x42 is not returning battery voltage
        if (connected && simTick % 16 == 0 && readNumericPid(0x42) == null) {
            CommService.elm.requestVoltage()
        }

        val speed = readNumericPid(0x0D)?.roundToInt() ?: current.speedKmh
        val rpm = readNumericPid(0x0C)?.roundToInt() ?: current.rpm
        val coolant = readNumericPid(0x05)?.roundToInt() ?: current.coolantC
        val load = readNumericPid(0x04)?.roundToInt() ?: current.engineLoadPct
        val throttle = readNumericPid(0x11)?.roundToInt() ?: current.throttlePct
        val intake = readNumericPid(0x0F)?.roundToInt() ?: current.intakeAirC
        val battery = readNumericPid(0x42)?.toFloat()
            ?: ElmProt.lastBatteryVoltage.takeIf { it > 5f }
            ?: current.batteryV

        // Startup voltage snapshot while engine is off (ignition ON, RPM == 0)
        val startupV = if (!liveStartupCaptured && connected && battery > 5f && rpm == 0) {
            liveStartupCaptured = true
            battery
        } else {
            current.startupBatteryV
        }

        // Real consumption: prefer MAF (0x10), fallback to Speed-Density (MAP 0x0B + IAT 0x0F + RPM 0x0C)
        val fuel = current.vehicleProfile.fuelType
        val maf = readNumericPid(0x10)
        val mapKpa = readNumericPid(0x0B)
        val instantKmL = when {
            maf != null && maf > 0.2 && speed > 1 -> {
                val lph = (maf * 3600.0) / (fuel.afr * fuel.densityGPerL)
                (speed / lph).toFloat().coerceIn(1.0f, 35.0f)
            }
            mapKpa != null && mapKpa > 10.0 && rpm > 400 && speed > 1 -> {
                val imap = (rpm * mapKpa) / (intake + 273.15)
                val ve = 0.80
                val disp = current.vehicleProfile.displacementLiters.toDouble()
                val estMaf = (imap / 120.0) * ve * disp * (28.97 / 8.314)
                val lph = (estMaf * 3600.0) / (fuel.afr * fuel.densityGPerL)
                if (lph > 0.1) (speed / lph).toFloat().coerceIn(1.0f, 35.0f) else current.consumptionKmL
            }
            else -> current.consumptionKmL
        }

        if (connected && speed > 2 && instantKmL > 1f) {
            liveAvgSampleSum += instantKmL
            liveAvgSampleCount++
        }
        val avgKmL = if (liveAvgSampleCount > 0) liveAvgSampleSum / liveAvgSampleCount else current.avgConsumptionKmL

        val deltaKm = if (connected && speed > 0) (speed / 3600.0) * 0.5 else 0.0
        val nextDist = current.tripDistanceKm + deltaKm
        val nextDuration = if (connected && simTick % 2 == 0) current.tripDurationSec + 1 else current.tripDurationSec
        val nextAvgSpeed = if (nextDuration > 5) {
            ((nextDist / (nextDuration / 3600.0))).roundToInt().coerceIn(0, 220)
        } else {
            current.avgSpeedKmh
        }

        val liveDtcs = if (connected && !current.isScanningDtcs) readLiveDtcs() else current.dtcCodes
        val monitors = if (connected) readReadinessMonitors(current.readinessMonitors) else current.readinessMonitors
        val nextChart = if (connected && simTick % 6 == 0) {
            (current.chartPoints + TelemetryPoint(rpm.toFloat(), coolant.toFloat())).takeLast(14)
        } else {
            current.chartPoints
        }

        return current.copy(
            isConnected = connected,
            isConnecting = conn.isConnecting,
            gpsReady = gpsHasFix,
            connectionLabel = buildLiveConnectionLabel(connected, conn.isConnecting, conn.deviceName),
            protocolLabel = ElmProt.lastProtocolDescription.ifBlank { elmStatus.name },
            currentTime = nowTime,
            lastScanLabel = if (current.isScanningDtcs) current.lastScanLabel else scanLabel,
            speedKmh = speed,
            rpm = rpm,
            coolantC = coolant,
            batteryV = battery,
            startupBatteryV = startupV,
            consumptionKmL = instantKmL,
            avgConsumptionKmL = avgKmL,
            engineLoadPct = load.coerceIn(0, 100),
            throttlePct = throttle.coerceIn(0, 100),
            intakeAirC = intake,
            sensors = if (connected) readSensors() else emptyList(),
            isAverageMeasured = liveAvgSampleCount > 0,
            dtcCodes = liveDtcs,
            // a reset (new connection) empties the protocol's code list
            dtcsRead = current.dtcsRead && connected &&
                (current.isScanningDtcs || ObdProt.tCodes.isNotEmpty()),
            readinessMonitors = monitors,
            tripDistanceKm = nextDist,
            tripDurationSec = nextDuration,
            avgSpeedKmh = nextAvgSpeed,
            maxSpeedKmh = max(current.maxSpeedKmh, speed),
            maxCoolantSeenC = if (coolant > 0) max(current.maxCoolantSeenC, coolant) else current.maxCoolantSeenC,
            minBatterySeenV = if (battery > 5f) {
                if (current.minBatterySeenV <= 0f) battery else min(current.minBatterySeenV, battery)
            } else {
                current.minBatterySeenV
            },
            chartPoints = nextChart,
        )
    }

    private fun readSensors(): List<SensorReading> = try {
        val snapshot = synchronized(ObdProt.PidPvs) { ObdProt.PidPvs.values.toList() }
        snapshot.filterIsInstance<EcuDataPv>().mapNotNull { pv ->
            val label = pv.get(EcuDataPv.FID_DESCRIPT)?.toString().orEmpty()
            val raw = pv.get(EcuDataPv.FID_VALUE) ?: return@mapNotNull null
            if (label.isBlank()) return@mapNotNull null
            val format = pv.get(EcuDataPv.FID_FORMAT)?.toString().orEmpty()
            val text = (raw as? Number)?.let { number ->
                runCatching { String.format(Locale.forLanguageTag("pt-BR"), format, number.toDouble()) }.getOrNull()
            } ?: raw.toString()
            SensorReading(
                pid = pv.getAsInt(EcuDataPv.FID_PID),
                offset = pv.getAsInt(EcuDataPv.FID_OFS),
                label = label,
                value = text,
                unit = pv.get(EcuDataPv.FID_UNITS)?.toString().orEmpty(),
                number = (raw as? Number)?.toDouble(),
            )
        }.distinctBy { it.id }.sortedBy { it.label }
    } catch (_: Exception) {
        emptyList()
    }

    /** The speed as it is this instant, for the stopwatch; null while there is no reading. */
    fun speedSample(): Double? = when (_state.value.sourceMode) {
        DataSourceMode.LIVE_OBD -> readNumericPid(0x0D)
        DataSourceMode.GPS_MULTIMEDIA -> _state.value.takeIf { it.gpsReady }?.speedKmh?.toDouble()
        DataSourceMode.REALISTIC_DEMO -> _state.value.speedKmh.toDouble()
    }

    private fun readNumericPid(pid: Int): Double? {
        return try {
            val snapshot = synchronized(ObdProt.PidPvs) {
                ObdProt.PidPvs.values.toList()
            }
            for (value in snapshot) {
                val pv = value as? EcuDataPv ?: continue
                if (pv.getAsInt(EcuDataPv.FID_PID) == pid) {
                    val raw = pv.get(EcuDataPv.FID_VALUE)
                    if (raw is Number) return raw.toDouble()
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun readReadinessMonitors(fallback: List<ReadinessMonitor>): List<ReadinessMonitor> {
        return try {
            val snapshot = synchronized(ObdProt.PidPvs) {
                ObdProt.PidPvs.values.toList()
            }
            val values = snapshot.filterIsInstance<EcuDataPv>().associate {
                it.get(EcuDataPv.FID_MNEMONIC)?.toString().orEmpty() to it.get(EcuDataPv.FID_VALUE)
            }
            readinessFrom(values, fallback)
        } catch (_: Exception) {
            fallback
        }
    }

    private fun readLiveDtcs(): List<DtcEntry> {
        return try {
            val entries = synchronized(ObdProt.tCodes) {
                ObdProt.tCodes.entries.toList()
            }
            entries.mapNotNull { raw ->
                val entry = raw as? Map.Entry<*, *> ?: return@mapNotNull null
                val key = entry.key
                val item = entry.value
                // Filter AndrOBD placeholder "0 -> P0000 No trouble codes set"
                if (key == 0 || key?.toString() == "0") return@mapNotNull null
                val codeItem = item as? EcuCodeItem ?: return@mapNotNull null
                val code = codeItem.get(EcuCodeItem.FID_CODE)?.toString()?.trim().orEmpty()
                if (code.isBlank() || code.equals("P0000", ignoreCase = true)) return@mapNotNull null
                val descr = codeItem.get(EcuCodeItem.FID_DESCRIPT)?.toString()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Código lido da ECU. Consulte o manual ou histórico."
                val status = (codeItem.get(EcuCodeItem.FID_STATUS) as? Int)
                val severity = when (status) {
                    ObdProt.OBD_SVC_PENDINGCODES -> DtcSeverity.INFO
                    ObdProt.OBD_SVC_PERMACODES -> DtcSeverity.CRITICAL
                    else -> DtcSeverity.WARNING
                }
                DtcEntry(
                    code = code,
                    title = descr,
                    explanation = "Código reportado diretamente pela ECU do veículo.",
                    severity = severity,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun waitForElmIdle(maxWaitMs: Long) {
        val start = SystemClock.elapsedRealtime()
        delay(350L)
        while (SystemClock.elapsedRealtime() - start < maxWaitMs) {
            if (CommService.elm.isIdle) break
            delay(150L)
        }
    }

    /** Wait for the ECU's answer itself: the command queue empties as soon as the request is sent. */
    private suspend fun waitForStoredCodes(maxWaitMs: Long): Boolean {
        val start = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - start < maxWaitMs) {
            delay(150L)
            if (CommService.elm.isStoredCodesAnswered) {
                delay(300L) // let the adapter's prompt arrive before the next request
                return true
            }
        }
        return false
    }

    private fun buildLiveConnectionLabel(connected: Boolean, connecting: Boolean, name: String): String {
        val short = name.ifBlank { "ELM327" }
        return when {
            connected -> "OBD Conectado · $short"
            connecting -> "Conectando · $short..."
            else -> "OBD Desconectado"
        }
    }

    private fun evaluateAlert(s: CockpitUiState): ActiveAlert? {
        if (s.sourceMode == DataSourceMode.GPS_MULTIMEDIA) {
            return if (s.speedKmh > s.thresholds.maxSpeedKmh) {
                ActiveAlert(
                    message = "Velocidade acima do limite: ${s.speedKmh} km/h (limite ${s.thresholds.maxSpeedKmh} km/h)",
                    isCritical = false,
                )
            } else {
                null
            }
        }
        val t = s.thresholds
        return when {
            s.coolantC >= t.maxCoolantC -> ActiveAlert(
                message = "Superaquecimento! Arrefecimento em ${s.coolantC} °C (limite ${t.maxCoolantC} °C)",
                isCritical = true,
            )
            s.batteryV > 5f && s.batteryV < t.minBatteryV -> ActiveAlert(
                message = "Bateria baixa: ${formatDecimal(s.batteryV)} V (limite ${formatDecimal(t.minBatteryV)} V)",
                isCritical = true,
            )
            s.speedKmh > t.maxSpeedKmh -> ActiveAlert(
                message = "Velocidade acima do limite: ${s.speedKmh} km/h (limite ${t.maxSpeedKmh} km/h)",
                isCritical = false,
            )
            else -> null
        }
    }

    private fun maybeBeep() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastAlertBeepMs < 6_000L) return
        lastAlertBeepMs = now
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 220)
        } catch (_: Exception) {
            // Safe ignore on emulators without audio output
        }
    }

    private fun dispatchMediaKey(keyCode: Int) {
        // our own media session would otherwise swallow the key
        if (MediaSessionBridge.control(appContext, keyCode)) return
        try {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return
            val eventTime = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        } catch (_: Exception) {
        }
    }

    private fun saveFile(prefix: String, ext: String, content: String): File? {
        return try {
            val dir = appContext.getExternalFilesDir(null) ?: appContext.filesDir
            val file = File(dir, "${prefix}_${fileStampFormat.format(Date())}.$ext")
            file.writeText(content, Charsets.UTF_8)
            file
        } catch (_: Exception) {
            null
        }
    }

    private fun buildShareIntent(file: File, mimeType: String, subject: String): Intent {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.provider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun resolveIsDark(pref: ThemePreference): Boolean {
        return when (pref) {
            ThemePreference.DARK -> true
            ThemePreference.LIGHT -> false
            ThemePreference.AUTO -> {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                hour >= 18 || hour < 6
            }
        }
    }

    private fun saveSessions(sessions: List<TripSession>) {
        try {
            val arr = JSONArray()
            sessions.take(10).forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("id", s.id)
                        put("label", s.label)
                        put("distanceKm", s.distanceKm)
                        put("durationMin", s.durationMin)
                        put("avgConsumptionKmL", s.avgConsumptionKmL)
                        put("maxCoolantC", s.maxCoolantC)
                        put("minBatteryV", s.minBatteryV)
                        put("maxSpeedKmh", s.maxSpeedKmh)
                    },
                )
            }
            prefs.edit().putString(KEY_SESSIONS_JSON, arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    private fun loadSessions(): List<TripSession> {
        return try {
            val raw = prefs.getString(KEY_SESSIONS_JSON, null) ?: return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optLong("id", i.toLong())
                    // older versions stored a made-up trip with this number
                    if (id == 1L) continue
                    add(
                        TripSession(
                            id = id,
                            // the number is the time it was saved; the text would say "Hoje" for ever
                            label = if (id > 1_000_000_000_000L) dayAndTime(id) else o.optString("label", "Viagem"),
                            distanceKm = o.optDouble("distanceKm", 0.0),
                            durationMin = o.optInt("durationMin", 1),
                            avgConsumptionKmL = o.optDouble("avgConsumptionKmL", 0.0),
                            maxCoolantC = o.optInt("maxCoolantC", 0),
                            minBatteryV = o.optDouble("minBatteryV", 0.0),
                            maxSpeedKmh = o.optInt("maxSpeedKmh", 0),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val PREFS_NAME = "scanner_obd_cockpit"
        private const val KEY_MAX_COOLANT = "max_coolant_c"
        private const val KEY_MIN_BATTERY = "min_battery_v"
        private const val KEY_MAX_SPEED = "max_speed_kmh"
        private const val KEY_ALERT_SOUND = "alert_sound"
        private const val KEY_THEME_PREF = "theme_pref"
        private const val KEY_VEHICLE_NAME = "vehicle_name"
        private const val KEY_DISPLACEMENT = "vehicle_displacement_l"
        private const val KEY_FUEL_TYPE = "vehicle_fuel_type"
        private const val KEY_CLONE_COMPAT = "elm_clone_compat"
        private const val KEY_SESSIONS_JSON = "trip_sessions_json"
        private const val KEY_SOURCE_MODE = "data_source_mode"
    }
}

fun formatDecimal(value: Float): String = String.format(Locale.forLanguageTag("pt-BR"), "%.1f", value)

fun formatIntPt(value: Int): String = String.format(Locale.forLanguageTag("pt-BR"), "%,d", value)

fun formatSeconds(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return "$m:${s.toString().padStart(2, '0')}"
}
