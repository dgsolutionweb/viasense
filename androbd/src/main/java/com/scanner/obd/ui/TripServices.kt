package com.scanner.obd.ui

import android.content.Context
import android.location.Geocoder
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot

data class Place(val name: String, val detail: String, val lat: Double, val lon: Double) {
    fun metresFrom(fromLat: Double, fromLon: Double) =
        hypot((lat - fromLat) * 111_195.0, (lon - fromLon) * 111_195.0 * cos(Math.toRadians(fromLat)))
}

class Route(
    val points: List<Pair<Double, Double>>,
    val metres: Double,
    val seconds: Double,
    /** the main streets, to tell alternatives apart */
    val via: String,
    val steps: List<RouteStep>,
)

/** Kinds of place offered as one-tap searches, with their OpenStreetMap tag. */
val PLACE_CATEGORIES = listOf(
    "Postos" to "amenity:fuel",
    "Estacionar" to "amenity:parking",
    "Comer" to "amenity:restaurant",
    "Farmácia" to "amenity:pharmacy",
    "Mercado" to "shop:supermarket",
    "Oficina" to "shop:car_repair",
    "Hospital" to "amenity:hospital",
)

private fun download(address: String): String {
    val connection = URL(address).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "ScannerOBD")
        check(connection.responseCode == 200) { "O serviço não respondeu. Tente de novo." }
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

/** Photon answers as the user types; it is built on OpenStreetMap. */
private fun photon(address: String): List<Place> {
    val features = JSONObject(download(address)).getJSONArray("features")
    return List(features.length()) { index ->
        val feature = features.getJSONObject(index)
        val tags = feature.getJSONObject("properties")
        val point = feature.getJSONObject("geometry").getJSONArray("coordinates")
        val street = listOf(tags.optString("street"), tags.optString("housenumber")).filter { it.isNotBlank() }.joinToString(", ")
        val name = tags.optString("name").ifBlank { street.ifBlank { tags.optString("city") } }
        val detail = listOf(street, tags.optString("district"), tags.optString("city"), tags.optString("state"))
            .filter { it.isNotBlank() && it != name }
            .distinct()
            .joinToString(" · ")
        Place(name, detail, point.getDouble(1), point.getDouble(0))
    }.filter { it.name.isNotBlank() }.distinctBy { it.name to it.detail }
}

/** Blocks: call off the main thread. */
@Suppress("DEPRECATION")
fun searchPlaces(context: Context, query: String, lat: Double, lon: Double): List<Place> {
    val found = photon(
        String.format(Locale.US, "https://photon.komoot.io/api/?q=%s&lat=%.4f&lon=%.4f&limit=10", URLEncoder.encode(query, "UTF-8"), lat, lon),
    )
    if (found.isNotEmpty()) return found
    // full addresses with a house number are often only known to the phone's geocoder
    return Geocoder(context, Locale.forLanguageTag("pt-BR")).getFromLocationName(query, 5).orEmpty()
        .map { Place(it.featureName ?: query, it.getAddressLine(0).orEmpty(), it.latitude, it.longitude) }
}

/** The closest places of one category. Blocks. */
fun nearbyPlaces(tag: String, lat: Double, lon: Double): List<Place> = photon(
    String.format(Locale.US, "https://photon.komoot.io/reverse?lat=%.4f&lon=%.4f&osm_tag=%s&radius=15&limit=20", lat, lon, tag),
).sortedBy { it.metresFrom(lat, lon) }

/** Routes through every point, best first. Blocks. */
fun fetchRoutes(points: List<Pair<Double, Double>>, heading: Float? = null): List<Route> {
    // no road may match the heading (a car park, a bad fix): then route without it
    val body = heading?.let { runCatching { download(routeUrl(points, it)) }.getOrNull() } ?: download(routeUrl(points))
    val routes = JSONObject(body).getJSONArray("routes")
    return List(routes.length()) { index ->
        val route = routes.getJSONObject(index)
        val coordinates = route.getJSONObject("geometry").getJSONArray("coordinates")
        val line = List(coordinates.length()) {
            val point = coordinates.getJSONArray(it)
            point.getDouble(1) to point.getDouble(0)
        }
        val legs = route.getJSONArray("legs")
        val steps = mutableListOf<RouteStep>()
        var done = 0.0
        for (l in 0 until legs.length()) {
            val list = legs.getJSONObject(l).getJSONArray("steps")
            for (s in 0 until list.length()) {
                val step = list.getJSONObject(s)
                val manoeuvre = step.getJSONObject("maneuver")
                val type = manoeuvre.getString("type")
                // each leg after the first starts again from its stop, which is not a manoeuvre
                if (!(type == "depart" && l > 0)) {
                    steps += RouteStep(type, manoeuvre.optString("modifier"), step.optString("name"), manoeuvre.optInt("exit"), done)
                }
                done += step.getDouble("distance")
            }
        }
        val via = (0 until legs.length()).map { legs.getJSONObject(it).optString("summary") }
            .filter { it.isNotBlank() }
            .joinToString(", ")
        val metres = route.getDouble("distance")
        // step distances and the drawn line differ a little: keep both on the line's scale
        val scale = RouteProgress(line).length.let { if (done > 0) it / done else 1.0 }
        Route(line, metres, route.getDouble("duration"), via, steps.map { it.copy(startAt = it.startAt * scale) })
    }
}

/** Favourites and recent destinations, kept on the phone. */
class PlaceStore(context: Context) {
    private val prefs = context.getSharedPreferences("trip", Context.MODE_PRIVATE)

    private fun Place.json() = JSONObject().put("name", name).put("detail", detail).put("lat", lat).put("lon", lon)
    private fun JSONObject.place() = Place(getString("name"), optString("detail"), getDouble("lat"), getDouble("lon"))

    fun favourite(key: String): Place? = runCatching { JSONObject(prefs.getString(key, null)!!).place() }.getOrNull()

    fun saveFavourite(key: String, place: Place) = prefs.edit().putString(key, place.json().toString()).apply()

    fun recents(): List<Place> = runCatching {
        val saved = JSONArray(prefs.getString("recents", "[]"))
        List(saved.length()) { saved.getJSONObject(it).place() }
    }.getOrDefault(emptyList())

    fun remember(place: Place) {
        val list = (listOf(place) + recents().filterNot { it.name == place.name && it.detail == place.detail }).take(8)
        prefs.edit().putString("recents", JSONArray(list.map { it.json() }).toString()).apply()
    }

    fun clearRecents() = prefs.edit().remove("recents").apply()
}
