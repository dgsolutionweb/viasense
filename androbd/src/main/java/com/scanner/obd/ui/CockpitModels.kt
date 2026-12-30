package com.scanner.obd.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import com.scanner.obd.service.IncomingMessage

enum class CockpitTab(val label: String) {
    COCKPIT("Home"),
    PANEL("Painel"),
    SCANNER("Scanner"),
    MEDIA("Mídia"),
    PHONE("Telefone"),
    TRIP("Viagem"),
    APPS("Apps"),
}

enum class DataSourceMode(val badge: String, val title: String, val description: String) {
    GPS_MULTIMEDIA(
        badge = "GPS",
        title = "Multimídia (Sem OBD / GPS)",
        description = "Velocímetro, viagem e clima reais pelo GPS do celular. Ideal sem adaptador OBD2.",
    ),
    LIVE_OBD(
        badge = "OBD",
        title = "Adaptador OBD2 (Real)",
        description = "Conecta no ELM327 via Bluetooth Clássico ou BLE e lê os dados reais do carro.",
    ),
    REALISTIC_DEMO(
        badge = "DEMO",
        title = "Modo Demo (Simulação)",
        description = "Dados simulados para testar gauges, alertas e gráficos fora do carro.",
    ),
}

enum class ThemePreference(val label: String) {
    DARK("Escuro (OLED)"),
    LIGHT("Claro"),
    AUTO("Automático"),
}

/** How the screens are drawn. Independent from [ThemePreference], which is only day or night. */
enum class AppLook(val label: String) {
    CLASSIC("Clássico"),
    ELECTRIC("Elétrico"),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: CLASSIC
    }
}

enum class FuelType(val label: String, val afr: Double, val densityGPerL: Double) {
    GASOLINE("Gasolina", afr = 14.7, densityGPerL = 740.0),
    ETHANOL("Etanol", afr = 9.0, densityGPerL = 790.0),
    FLEX("Flex (Misto)", afr = 12.2, densityGPerL = 762.0),
}

enum class DtcSeverity(val label: String) {
    INFO("Pendente"),
    WARNING("Atenção"),
    CRITICAL("Crítico"),
}

@Immutable
data class VehicleProfile(
    val name: String = "Meu Carro",
    /** null until the owner says it: a guess would make the consumption wrong */
    val displacementLiters: Float? = null,
    val fuelType: FuelType = FuelType.FLEX,
    val cloneCompatMode: Boolean = true,
)

@Immutable
data class AdapterProbeResult(
    val adapterInfo: String = "",
    val protocol: String = "",
    val batteryV: Float = 0f,
    val supportsAtst: Boolean = true,
    val supportsAtat: Boolean = true,
    val recommendation: String = "",
)

@Immutable
data class DtcEntry(
    val code: String,
    val title: String,
    val explanation: String,
    val severity: DtcSeverity,
    val freezeFrame: Map<String, String> = emptyMap(),
)

@Immutable
data class ReadinessMonitor(
    val name: String,
    val ok: Boolean,
    val statusLabel: String = if (ok) "OK" else "Pendente",
)

@Immutable
data class TelemetryPoint(
    val rpm: Float,
    val coolantC: Float,
)

@Immutable
data class TripSession(
    val id: Long,
    val label: String,
    val distanceKm: Double,
    val durationMin: Int,
    val avgConsumptionKmL: Double,
    val maxCoolantC: Int,
    val minBatteryV: Double,
    val maxSpeedKmh: Int,
)

@Immutable
data class AlertThresholds(
    val maxCoolantC: Int = 102,
    val minBatteryV: Float = 12.0f,
    val maxSpeedKmh: Int = 120,
    val soundEnabled: Boolean = true,
)

@Immutable
data class WeatherState(
    val tempC: Int = 24,
    val condition: String = "Noite limpa",
    val isDay: Boolean = false,
    val isLive: Boolean = false,
    val feelsC: Int? = null,
    val maxC: Int? = null,
    val minC: Int? = null,
    val humidityPct: Int? = null,
    val windKmh: Int? = null,
    val rainChancePct: Int? = null,
)

@Immutable
data class MediaState(
    val title: String = "Noite na Estrada",
    val source: String = "Spotify · Controle rápido",
    val isPlaying: Boolean = true,
    val progress: Float = 0.43f,
    val elapsedLabel: String = "1:42",
    val durationLabel: String = "3:55",
    val isRealSession: Boolean = false,
    val appPackage: String = "com.spotify.music",
    val albumArt: Bitmap? = null,
)

@Immutable
data class ActiveAlert(
    val message: String,
    val isCritical: Boolean,
)

@Immutable
data class CockpitUiState(
    val sourceMode: DataSourceMode = DataSourceMode.GPS_MULTIMEDIA,
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val gpsReady: Boolean = false,
    val gpsAccuracyM: Float = 0f,
    val connectionLabel: String = "Multimídia · GPS",
    val protocolLabel: String = "CAN 11-bit · 500 kbps",
    val savedAdapterName: String = "",
    val savedAdapterIsBle: Boolean = false,
    val autoLaunchBtEnabled: Boolean = false,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val isDarkTheme: Boolean = true,
    val look: AppLook = AppLook.CLASSIC,
    val carPaint: CarPaint = CarPaint.SILVER,
    val mapIcon: MapIcon = MapIcon.ARROW,
    val mapIconColor: MapIconColor = MapIconColor.BLUE,
    val isHudMirrored: Boolean = false,
    val currentTime: String = "21:34",

    // Vehicle profile & ELM327 diagnostics
    val vehicleProfile: VehicleProfile = VehicleProfile(),
    val lastProbeResult: AdapterProbeResult? = null,
    val isScanningDtcs: Boolean = false,

    // Core live telemetry
    val speedKmh: Int = 84,
    val rpm: Int = 2450,
    val maxRpm: Int = 7000,
    val coolantC: Int = 89,
    val batteryV: Float = 14.2f,
    val consumptionKmL: Float = 12.4f,
    val engineLoadPct: Int = 38,
    val throttlePct: Int = 24,
    val intakeAirC: Int = 34,
    val startupBatteryV: Float = 12.5f,
    /** every value the connected car reports */
    val sensors: List<SensorReading> = emptyList(),
    /** the average consumption comes from this trip, not from a default */
    val isAverageMeasured: Boolean = false,

    // Alerts
    val thresholds: AlertThresholds = AlertThresholds(),
    val activeAlert: ActiveAlert? = null,

    // Scanner / Diagnostics
    val dtcCodes: List<DtcEntry> = emptyList(),
    /** the ECU answered a trouble code request for the current connection */
    val dtcsRead: Boolean = false,
    val lastScanLabel: String = "Verificado há 1 min",
    val readinessMonitors: List<ReadinessMonitor> = emptyList(),

    // Trip & Telemetry chart
    val isRecordingSession: Boolean = false,
    val tripDistanceKm: Double = 18.4,
    val tripDurationSec: Int = 26 * 60,
    val avgConsumptionKmL: Double = 12.8,
    val avgSpeedKmh: Int = 42,
    val maxSpeedKmh: Int = 96,
    /** limit of the street the car is on, when OpenStreetMap knows it */
    val roadLimitKmh: Int? = null,
    val maxCoolantSeenC: Int = 92,
    val minBatterySeenV: Float = 12.1f,
    val chartPoints: List<TelemetryPoint> = emptyList(),
    val recentSessions: List<TripSession> = emptyList(),

    // Multimedia, weather & notifications
    val media: MediaState = MediaState(),
    val weather: WeatherState = WeatherState(),
    val latestMessage: IncomingMessage? = null,
    /** messages are read aloud as they arrive */
    val readMessages: Boolean = false,
    val hasMediaAccess: Boolean = false,
)
