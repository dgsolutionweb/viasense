package com.scanner.obd.ui

import android.content.Context
import android.location.Location
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

private const val KEEP_DAYS = 30L
private const val KEEP_FILES = 300
private const val AHEAD_METRES = 1_000.0

/**
 * Speed limit of the current street, from OpenStreetMap. Streets come in squares of about 2 km that
 * stay on the phone for a month, so a daily route is only fetched once and then works offline.
 */
class SpeedLimits(context: Context, private val scope: CoroutineScope) {
    private val folder = File(context.applicationContext.cacheDir, "roads")
    private val loaded = ConcurrentHashMap<RoadCell, List<Road>>()
    private val filter = LimitFilter()
    private var loading: Job? = null
    @Volatile private var retryAt = 0L
    @Volatile private var pause = 60_000L

    /** Call with every GPS fix. Returns the limit to show, or null when it is not known for sure. */
    fun next(fix: Location): Int? {
        // standing still the heading means nothing: the street is still the same
        if (!fix.hasBearing() || !fix.hasSpeed() || fix.speed < 3f) return filter.shown
        if (fix.hasAccuracy() && fix.accuracy > 30f) return filter.next(LimitMatch.Unclear)
        val bearing = fix.bearing.toDouble()
        val here = RoadCell.at(fix.latitude, fix.longitude)
        val turn = Math.toRadians(bearing)
        val ahead = RoadCell.at(
            fix.latitude + AHEAD_METRES * cos(turn) / 111_195.0,
            fix.longitude + AHEAD_METRES * sin(turn) / (111_195.0 * cos(Math.toRadians(fix.latitude))),
        )
        load(here, ahead)
        val roads = loaded[here] ?: return filter.next(LimitMatch.Unclear)
        return filter.next(limitAt(roads, fix.latitude, fix.longitude, bearing))
    }

    fun clear() = filter.clear()

    private fun load(here: RoadCell, ahead: RoadCell) {
        if (loading?.isActive == true) return
        val cell = listOf(here, ahead).firstOrNull { !loaded.containsKey(it) } ?: return
        val mayFetch = SystemClock.elapsedRealtime() >= retryAt
        loading = scope.launch(Dispatchers.IO) {
            val roads = runCatching { saved(cell) }.getOrNull() ?: if (!mayFetch) return@launch else try {
                fetchRoads(cell).also {
                    pause = 60_000L
                    runCatching { save(cell, it) }
                }
            } catch (_: Exception) {
                // the server is shared and free: insist less and less
                retryAt = SystemClock.elapsedRealtime() + pause
                pause = (pause * 2).coerceAtMost(15 * 60_000L)
                return@launch
            }
            loaded.keys.filter { it != here && it != ahead }.forEach { loaded.remove(it) }
            loaded[cell] = roads
        }
    }

    private fun file(cell: RoadCell) = File(folder, "${cell.row}_${cell.column}.txt")

    private fun saved(cell: RoadCell): List<Road>? {
        val file = file(cell)
        if (!file.exists()) return null
        val old = System.currentTimeMillis() - file.lastModified() > KEEP_DAYS * 86_400_000L
        // an old square is still better than none while the server cannot be asked
        if (old && SystemClock.elapsedRealtime() >= retryAt) return runCatching { fetchRoads(cell).also { save(cell, it) } }.getOrNull() ?: decodeRoads(file.readText())
        return decodeRoads(file.readText())
    }

    private fun save(cell: RoadCell, roads: List<Road>) {
        folder.mkdirs()
        file(cell).writeText(encodeRoads(roads))
        folder.listFiles()?.sortedByDescending { it.lastModified() }?.drop(KEEP_FILES)?.forEach { it.delete() }
    }
}

/** Blocks. Streets without a limit come too: they tell that the limit next door is not ours. */
internal fun fetchRoads(cell: RoadCell): List<Road> {
    val edge = 0.0005
    val box = String.format(
        Locale.US, "%.4f,%.4f,%.4f,%.4f",
        cell.south - edge, cell.west - edge, cell.south + ROAD_CELL_DEGREES + edge, cell.west + ROAD_CELL_DEGREES + edge,
    )
    val query = "[out:json][timeout:20];way[highway~\"^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street)(_link)?$\"]($box);out tags geom;"
    val connection = URL("https://overpass-api.de/api/interpreter").openConnection() as HttpURLConnection
    val body = try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", "Viasense")
        connection.doOutput = true
        connection.outputStream.use { it.write("data=${URLEncoder.encode(query, "UTF-8")}".toByteArray()) }
        if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
    val json = JSONObject(body)
    // a server out of time answers 200 with half of the streets and a remark
    if (json.has("remark")) throw IOException(json.getString("remark"))
    val ways = json.getJSONArray("elements")
    return List(ways.length()) { index ->
        val way = ways.getJSONObject(index)
        val tags = way.getJSONObject("tags")
        val shape = way.getJSONArray("geometry")
        val both = parseMaxSpeed(tags.optString("maxspeed"))
        val oneWay = tags.optString("oneway")
        val points = List(shape.length()) { shape.getJSONObject(it).let { p -> p.getDouble("lat") to p.getDouble("lon") } }
        val forward = parseMaxSpeed(tags.optString("maxspeed:forward")) ?: both
        val backward = parseMaxSpeed(tags.optString("maxspeed:backward")) ?: both
        if (oneWay == "-1") {
            Road(points.reversed(), backward, forward, true)
        } else {
            Road(points, forward, backward, oneWay == "yes" || tags.optString("junction") == "roundabout" || tags.optString("highway") == "motorway")
        }
    }.filter { it.points.size > 1 }
}
