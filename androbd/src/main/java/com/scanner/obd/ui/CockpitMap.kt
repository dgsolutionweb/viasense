package com.scanner.obd.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import android.location.Location
import android.location.LocationManager
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.location.OnCameraTrackingChangedListener
import org.maplibre.android.location.engine.LocationEngineDefault
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

private val MAIN_ROADS = listOf("motorway", "trunk", "primary", "major")
private const val ROUTE_LINE = "scanner-route"
private const val ROUTE_OTHERS = "scanner-route-others"
private const val ROUTE_END = "scanner-route-end"

/**
 * One map for the whole activity: it is kept while the user moves between tabs, so tiles and camera
 * do not reload every time the home screen comes back.
 */
class MapController(context: Context, lifecycle: Lifecycle) {
    private val appContext = context.applicationContext
    val view: MapView
    private var map: MapLibreMap? = null
    private var cacheReady = false
    private var styleUrl = ""
    private var wantedStyle = STYLE_DARK
    private var wantedLook = AppLook.CLASSIC

    /** false once the user drags the map away from the current position */
    var following by mutableStateOf(true)
        private set

    private var trip: List<Route> = emptyList()
    private var chosen = 0
    private var marks: List<Place> = emptyList()
    private var navigating = false
    private var markerIcon = MapIcon.ARROW
    private var markerColor = MapIconColor.BLUE
    private var street: RouteProgress? = null
    private val locationEngine by lazy {
        FilteredLocationEngine(LocationEngineDefault.getDefaultLocationEngine(appContext)) {
            if (navigating) street?.headingAt(it.latitude, it.longitude) else null
        }
    }

    /** called when the user holds a finger on a spot of the map */
    var onLongPress: ((Double, Double) -> Unit)? = null

    /** space, in pixels, covered by a panel on the left side of the map */
    var coveredLeft = 0

    init {
        OfflineMaps.prepare(appContext) {
            cacheReady = true
            applyStyle()
        }
        // texture mode lets the map be clipped by the rounded card it sits in
        view = MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true))
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_CREATE -> view.onCreate(null)
                    Lifecycle.Event.ON_START -> view.onStart()
                    Lifecycle.Event.ON_RESUME -> view.onResume()
                    Lifecycle.Event.ON_PAUSE -> view.onPause()
                    Lifecycle.Event.ON_STOP -> view.onStop()
                    Lifecycle.Event.ON_DESTROY -> view.onDestroy()
                    else -> Unit
                }
            },
        )
        view.getMapAsync { ready ->
            map = ready
            ready.uiSettings.isCompassEnabled = false
            ready.uiSettings.isLogoEnabled = false
            ready.uiSettings.setAttributionTintColor(android.graphics.Color.parseColor("#7C7F85"))
            ready.addOnMapLongClickListener {
                onLongPress?.invoke(it.latitude, it.longitude)
                true
            }
            applyStyle()
        }
    }

    fun setDark(dark: Boolean, look: AppLook = AppLook.CLASSIC) {
        wantedStyle = if (dark) STYLE_DARK else STYLE_LIGHT
        // same tiles, other colours: the style has to be loaded again
        if (look != wantedLook) styleUrl = ""
        wantedLook = look
        applyStyle()
    }

    fun setMarker(icon: MapIcon, color: MapIconColor) {
        markerIcon = icon
        markerColor = color
        val target = map ?: return
        if (target.locationComponent.isLocationComponentActivated) target.style?.let { paintMarker(it) }
    }

    /**
     * Replaces the library's own images with the chosen icon (grey while the signal is lost).
     * The specialized location layer ignores custom image names, so the fixed ones are overwritten.
     */
    private fun paintMarker(style: Style) {
        val size = (52 * appContext.resources.displayMetrics.density).toInt()
        style.addImage("mapbox-location-icon", markerBitmap(markerIcon, markerColor.argb, size))
        style.addImage("mapbox-location-stale-icon", markerBitmap(markerIcon, 0xFF9A9CA1.toInt(), size))
    }

    private fun applyStyle() {
        val target = map ?: return
        if (!cacheReady || styleUrl == wantedStyle) return
        styleUrl = wantedStyle
        val dark = wantedStyle == STYLE_DARK
        target.setStyle(wantedStyle) {
            if (wantedLook == AppLook.ELECTRIC) paintElectric(it, dark) else if (dark) liftStreets(it)
            showLocation(it)
            drawTrip()
        }
    }

    @SuppressLint("MissingPermission")
    fun currentPosition(): Location? {
        val fromMap = map?.locationComponent?.takeIf { it.isLocationComponentActivated }?.lastKnownLocation
        if (fromMap != null) return fromMap
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return manager.getProviders(true).firstNotNullOfOrNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
    }

    /** Draws the routes (the chosen one on top) and the stops, optionally framing them. */
    fun showTrip(routes: List<Route>, selected: Int, stops: List<Place>, frame: Boolean) {
        trip = routes
        chosen = selected
        street = routes.getOrNull(selected)?.let { RouteProgress(it.points) }
        marks = stops
        drawTrip()
        if (frame) frameTrip()
    }

    /** Follow the car closely while navigating. */
    fun follow(navigate: Boolean) {
        navigating = navigate
        view.keepScreenOn = navigate
        recenter()
    }

    private fun drawTrip() {
        val style = map?.style ?: return
        listOf(ROUTE_OTHERS, ROUTE_LINE, ROUTE_END).forEach {
            style.removeLayer(it)
            style.removeSource(it)
        }
        fun line(route: Route) = Feature.fromGeometry(LineString.fromLngLats(route.points.map { Point.fromLngLat(it.second, it.first) }))
        fun draw(id: String, routes: List<Route>, color: String, width: Float) {
            if (routes.isEmpty()) return
            style.addSource(GeoJsonSource(id, FeatureCollection.fromFeatures(routes.map { line(it) })))
            style.addLayer(
                LineLayer(id, id).withProperties(
                    PropertyFactory.lineColor(color),
                    PropertyFactory.lineWidth(width),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                ),
            )
        }
        draw(ROUTE_OTHERS, trip.filterIndexed { index, _ -> index != chosen }, "#7C7F85", 5f)
        draw(ROUTE_LINE, listOfNotNull(trip.getOrNull(chosen)), "#2F6FED", 7f)
        if (marks.isNotEmpty()) {
            style.addSource(GeoJsonSource(ROUTE_END, FeatureCollection.fromFeatures(marks.map { Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)) })))
            style.addLayer(
                CircleLayer(ROUTE_END, ROUTE_END).withProperties(
                    PropertyFactory.circleColor("#EF4444"),
                    PropertyFactory.circleRadius(9f),
                    PropertyFactory.circleStrokeColor("#FFFFFF"),
                    PropertyFactory.circleStrokeWidth(3f),
                ),
            )
        }
    }

    private fun frameTrip() {
        val target = map ?: return
        val points = trip.flatMap { it.points } + marks.map { it.lat to it.lon }
        if (points.size < 2) return
        if (target.locationComponent.isLocationComponentActivated) {
            target.locationComponent.cameraMode = CameraMode.NONE
        }
        following = false
        val bounds = LatLngBounds.Builder().also { builder -> points.forEach { builder.include(LatLng(it.first, it.second)) } }.build()
        val side = (view.width / 12).coerceAtLeast(40)
        val edge = (view.height / 8).coerceAtLeast(40)
        target.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 0.0, 0.0, side + coveredLeft, edge, side, edge), 600)
    }

    fun refreshLocation() {
        map?.style?.let { showLocation(it) }
    }

    /** The dark tiles are nearly black on black: streets need to stand out in a car. */
    private fun liftStreets(style: Style) {
        style.layers.forEach { layer ->
            when {
                layer is BackgroundLayer -> layer.setProperties(PropertyFactory.backgroundColor("#141517"))
                layer is LineLayer && layer.sourceLayer == "transportation" && !layer.id.contains("casing") ->
                    layer.setProperties(PropertyFactory.lineColor(if (MAIN_ROADS.any { layer.id.contains(it) }) "#55585E" else "#393B40"))
            }
        }
    }

    /** Greys for the city and one colour for the route, by night and by day. */
    private fun paintElectric(style: Style, dark: Boolean) {
        val ground = if (dark) "#14171C" else "#ECEEF0"
        val main = if (dark) "#5A6676" else "#FFFFFF"
        val minor = if (dark) "#363E49" else "#FFFFFF"
        val casing = if (dark) "#0F1216" else "#D3D7DC"
        val water = if (dark) "#12263A" else "#BCD3E4"
        val green = if (dark) "#17231F" else "#D9E5D8"
        val building = if (dark) "#1E2229" else "#E1E4E7"
        style.layers.forEach { layer ->
            when (layer) {
                is BackgroundLayer -> layer.setProperties(PropertyFactory.backgroundColor(ground))
                is LineLayer -> if (layer.sourceLayer == "transportation") {
                    val color = when {
                        layer.id.contains("casing") -> casing
                        MAIN_ROADS.any { layer.id.contains(it) } -> main
                        else -> minor
                    }
                    layer.setProperties(PropertyFactory.lineColor(color))
                }
                is FillLayer -> when (layer.sourceLayer) {
                    "water" -> layer.setProperties(PropertyFactory.fillColor(water))
                    "park", "landcover" -> layer.setProperties(PropertyFactory.fillColor(green))
                    "landuse" -> layer.setProperties(PropertyFactory.fillColor(ground))
                    "building" -> layer.setProperties(PropertyFactory.fillColor(building))
                }
                is FillExtrusionLayer -> layer.setProperties(PropertyFactory.fillExtrusionColor(building))
                // the dark style writes the names in dark grey, unreadable from the driver's seat
                is SymbolLayer -> {
                    if (dark) layer.setProperties(PropertyFactory.textColor("#B4BECA"), PropertyFactory.textHaloColor(ground), PropertyFactory.textHaloWidth(1.6f))
                    if (layer.sourceLayer == "transportation_name") layer.setProperties(PropertyFactory.textSize(14f))
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showLocation(style: Style) {
        val target = map ?: return
        val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED }
        if (!granted) return
        val location = target.locationComponent
        location.activateLocationComponent(
            LocationComponentActivationOptions.builder(appContext, style)
                .useDefaultLocationEngine(false)
                .locationEngine(locationEngine)
                // the specialized layer stays on top of the tilted 3D buildings
                .useSpecializedLocationLayer(true)
                .build(),
        )
        location.isLocationComponentEnabled = true
        location.renderMode = RenderMode.GPS
        // after the render mode: it is what makes the library write its images
        paintMarker(style)
        location.addOnCameraTrackingChangedListener(
            object : OnCameraTrackingChangedListener {
                override fun onCameraTrackingDismissed() {
                    following = false
                }

                override fun onCameraTrackingChanged(currentMode: Int) = Unit
            },
        )
        // a route overview on screen is not pulled away just because the position arrived
        if (trip.isEmpty() || navigating) recenter()
    }

    fun recenter() {
        val location = map?.locationComponent ?: return
        if (!location.isLocationComponentActivated) return
        location.setCameraMode(CameraMode.TRACKING_GPS, 600L, if (navigating) 17.0 else 16.0, null, if (navigating) 55.0 else 45.0, null)
        following = true
    }
}

@Composable
fun MapPanel(
    controller: MapController,
    state: CockpitUiState,
    onLaunchWaze: () -> Unit,
    onLaunchMaps: () -> Unit,
    modifier: Modifier = Modifier,
    showSpeed: Boolean = true,
    showButtons: Boolean = true,
    expanded: Boolean = false,
    /** given to the small map, which only summarises the journey */
    trip: TripController? = null,
    onToggleExpanded: () -> Unit,
) {
    val c = CockpitTokens.colors
    LaunchedEffect(state.isDarkTheme) { controller.setDark(state.isDarkTheme) }
    LaunchedEffect(state.mapIcon, state.mapIconColor) { controller.setMarker(state.mapIcon, state.mapIconColor) }
    LaunchedEffect(state.gpsReady) { if (state.gpsReady) controller.refreshLocation() }

    Box(modifier = modifier.clip(RoundedCornerShape(16.dp)).background(c.surface)) {
        AndroidView(
            factory = {
                controller.view.also { (it.parent as? ViewGroup)?.removeView(it) }
            },
            modifier = Modifier.matchParentSize(),
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .pressable(onClick = onToggleExpanded)
                .clip(RoundedCornerShape(14.dp))
                .background(c.surface.copy(alpha = 0.94f))
                .padding(12.dp),
        ) {
            Icon(
                if (expanded) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                if (expanded) "Reduzir o mapa" else "Ampliar o mapa",
                tint = c.textPrimary,
                modifier = Modifier.size(24.dp),
            )
        }

        if (trip != null) TripChip(trip, onToggleExpanded, Modifier.align(Alignment.TopStart).padding(12.dp))

        // speed over the map, like a navigation screen
        Column(
            Modifier.align(Alignment.BottomStart).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.roadLimitKmh?.let { SpeedSign(it) }
            if (showSpeed) Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface.copy(alpha = 0.94f))
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = state.shownSpeed()?.toString() ?: "--",
                    color = speedColor(state),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                )
                Text("km/h", color = c.textSecondary, fontSize = 11.sp)
            }
        }

        if (showButtons) Row(
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!controller.following) {
                MapButton(Icons.Outlined.MyLocation, "Centralizar", c.surface, c.textPrimary) { controller.recenter() }
            }
            MapButton(Icons.Outlined.Navigation, "Waze", c.surface, c.accent, onLaunchWaze)
            MapButton(Icons.Outlined.LocationOn, "Maps", c.surface, c.textPrimary, onLaunchMaps)
        }
    }
}

@Composable
private fun MapButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    background: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    val c = CockpitTokens.colors
    Row(
        modifier = Modifier
            .pressable(onClick = onClick)
            .clip(RoundedCornerShape(14.dp))
            .background(background.copy(alpha = 0.94f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, color = c.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
