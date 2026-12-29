package com.scanner.obd.ui

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import java.io.IOException
import kotlin.math.cos

internal const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
internal const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"

const val OFFLINE_RADIUS_KM = 20

private val VERSIONED = Regex("""tiles\.openfreemap\.org/planet/([^/{]+)/\{z\}""")

/** Version of the map in the description of its tiles, e.g. "20261227_080001_pt". */
fun mapVersion(description: String): String? = VERSIONED.find(description)?.groupValues?.get(1)

/** The same description pointing at an address that does not change with the version. */
fun withStableTiles(description: String): String =
    mapVersion(description)?.let { description.replace("/planet/$it/", "/planet/$STABLE_VERSION/") } ?: description

const val STABLE_VERSION = "viasense"

/**
 * The address of every tile carries the version of the map, which changes every week, and tiles are
 * stored by address: saved areas would be lost with each new version. So the map only ever sees a
 * fixed address, and the present version is filled in on the way out.
 */
private class StableTiles(context: Context) : Interceptor {
    private val prefs = context.getSharedPreferences("map", Context.MODE_PRIVATE)
    private var version = prefs.getString("version", null)
    private var checkAt = 0L

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        return when {
            request.url.host != "tiles.openfreemap.org" -> chain.proceed(request)
            path == "/planet" -> {
                val response = chain.proceed(request)
                val body = response.body
                if (response.code != 200 || body == null) return response
                val type = body.contentType()
                val text = body.string()
                mapVersion(text)?.let { remember(it) }
                response.newBuilder().body(withStableTiles(text).toResponseBody(type)).build()
            }
            path.startsWith("/planet/$STABLE_VERSION/") -> {
                val real = request.url.toString().replace("/planet/$STABLE_VERSION/", "/planet/${current(chain)}/")
                // the server says "for ever", which is right for one version but not for ours
                chain.proceed(request.newBuilder().url(real).build()).newBuilder()
                    .removeHeader("Expires").header("Cache-Control", "public, max-age=2592000").build()
            }
            else -> chain.proceed(request)
        }
    }

    @Synchronized
    private fun remember(found: String) {
        version = found
        checkAt = SystemClock.elapsedRealtime() + 6 * 3_600_000L
        prefs.edit().putString("version", found).apply()
    }

    @Synchronized
    private fun current(chain: Interceptor.Chain): String {
        val known = version
        if (known != null && SystemClock.elapsedRealtime() < checkAt) return known
        try {
            val found = chain.proceed(Request.Builder().url("https://tiles.openfreemap.org/planet").header("User-Agent", "Viasense").build())
                .use { if (it.code == 200) mapVersion(it.body?.string().orEmpty()) else null }
            if (found != null) remember(found)
        } catch (e: IOException) {
            if (known == null) throw e
        }
        // no answer: the last one known will do, and not every tile should ask again
        if (version == known) checkAt = SystemClock.elapsedRealtime() + 60_000L
        return version ?: throw IOException("unknown map version")
    }
}

data class OfflineMapState(
    val areas: Int = 0,
    val megabytes: Int = 0,
    /** null while nothing is being downloaded */
    val percent: Int? = null,
    val message: String? = null,
)

/**
 * Areas of the map kept on the phone. OpenFreeMap allows it when the user starts each download, up to
 * 3,000 tiles and 50 MB, using the library's own downloader. Must be used from the main thread.
 */
object OfflineMaps {
    private const val MAX_BYTES = 50L * 1024 * 1024
    private const val AREA = "viasense-area"

    private val _state = MutableStateFlow(OfflineMapState())
    val state: StateFlow<OfflineMapState> = _state.asStateFlow()

    private var ready = false
    /** a region that is not referenced stops telling how it goes */
    private var active: OfflineRegion? = null

    /** Before the first map. [onReady] may come later: tiles stored under the old addresses go first. */
    fun prepare(context: Context, onReady: () -> Unit) {
        val app = context.applicationContext
        MapLibre.getInstance(app)
        if (!ready) {
            ready = true
            HttpRequestUtil.setOkHttpClient(
                OkHttpClient.Builder().dispatcher(Dispatcher().apply { maxRequestsPerHost = 20 }).addInterceptor(StableTiles(app)).build(),
            )
        }
        val prefs = app.getSharedPreferences("map", Context.MODE_PRIVATE)
        if (prefs.getBoolean("stable_tiles", false)) return onReady()
        OfflineManager.getInstance(app).clearAmbientCache(object : OfflineManager.FileSourceCallback {
            override fun onSuccess() {
                prefs.edit().putBoolean("stable_tiles", true).apply()
                onReady()
            }

            override fun onError(message: String) = onReady()
        })
    }

    /** Counts what is stored and drops downloads that were cut short. */
    fun refresh(context: Context) {
        if (_state.value.percent != null) return
        prepare(context) {
            regions(context) { all ->
                val sizes = HashMap<String, Long>()
                var waiting = all.size
                if (waiting == 0) _state.update { it.copy(areas = 0, megabytes = 0) }
                all.forEach { region ->
                    region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                        override fun onStatus(status: OfflineRegionStatus?) {
                            val name = String(region.metadata)
                            when {
                                status == null || _state.value.percent != null -> Unit
                                name.startsWith("$AREA-done") -> sizes[name] = maxOf(sizes[name] ?: 0L, status.completedResourceSize)
                                else -> region.delete(ignoreDelete)
                            }
                            done()
                        }

                        override fun onError(error: String?) = done()

                        private fun done() {
                            if (--waiting == 0) _state.update { it.copy(areas = sizes.size, megabytes = (sizes.values.sum() / 1_048_576).toInt()) }
                        }
                    })
                }
            }
        }
    }

    fun download(context: Context, lat: Double, lon: Double) {
        if (_state.value.percent != null) return
        _state.update { it.copy(percent = 0, message = null) }
        val north = OFFLINE_RADIUS_KM / 111.195
        val east = north / cos(Math.toRadians(lat))
        val bounds = LatLngBounds.Builder().include(LatLng(lat + north, lon + east)).include(LatLng(lat - north, lon - east)).build()
        val id = System.currentTimeMillis()
        prepare(context) {
            // both looks share the tiles: the second one only adds its colours and letters
            save(context, STYLE_DARK, bounds, id, 0, 95) { full ->
                save(context, STYLE_LIGHT, bounds, id, 95, 100) {
                    active = null
                    _state.update {
                        it.copy(percent = null, message = if (full) "Região com muitas ruas: salvei os primeiros 50 MB, e as bordas podem ter menos detalhes." else "Mapa salvo.")
                    }
                    refresh(context)
                }
            }
        }
    }

    private fun save(context: Context, style: String, bounds: LatLngBounds, id: Long, from: Int, to: Int, onDone: (full: Boolean) -> Unit) {
        val density = context.resources.displayMetrics.density
        val definition = OfflineTilePyramidRegionDefinition(style, bounds, 5.0, 14.0, density)
        OfflineManager.getInstance(context.applicationContext).createOfflineRegion(
            definition, "$AREA-$id".toByteArray(),
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onError(error: String) = fail("Não foi possível salvar o mapa.")

                override fun onCreate(offlineRegion: OfflineRegion) {
                    active = offlineRegion
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        private var finished = false

                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            if (finished) return
                            val full = status.completedResourceSize >= MAX_BYTES
                            if (status.isComplete || full) {
                                finished = true
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                offlineRegion.setObserver(null)
                                offlineRegion.updateMetadata("$AREA-done-$id".toByteArray(), object : OfflineRegion.OfflineRegionUpdateMetadataCallback {
                                    override fun onUpdate(metadata: ByteArray) = onDone(full)
                                    override fun onError(error: String) = fail("Não foi possível salvar o mapa.")
                                })
                                return
                            }
                            val needed = status.requiredResourceCount.coerceAtLeast(1)
                            val percent = from + ((to - from) * status.completedResourceCount / needed).toInt()
                            _state.update { it.copy(percent = percent.coerceIn(it.percent ?: 0, 99), message = null) }
                        }

                        // the library keeps trying by itself
                        override fun onError(error: OfflineRegionError) = _state.update { it.copy(message = "Esperando a internet voltar...") }

                        override fun mapboxTileCountLimitExceeded(limit: Long) = Unit
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }
            },
        )
    }

    private fun fail(message: String) {
        active = null
        _state.update { it.copy(percent = null, message = message) }
    }

    fun cancel(context: Context) {
        active?.setObserver(null)
        active?.setDownloadState(OfflineRegion.STATE_INACTIVE)
        fail("Download cancelado.")
        refresh(context)
    }

    fun deleteAll(context: Context) = regions(context) { all ->
        var waiting = all.size
        all.forEach { region ->
            region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                override fun onDelete() = done()
                override fun onError(error: String) = done()
                private fun done() {
                    if (--waiting == 0) {
                        _state.update { it.copy(message = null) }
                        refresh(context)
                    }
                }
            })
        }
    }

    private val ignoreDelete = object : OfflineRegion.OfflineRegionDeleteCallback {
        override fun onDelete() = Unit
        override fun onError(error: String) = Unit
    }

    private fun regions(context: Context, onList: (List<OfflineRegion>) -> Unit) =
        OfflineManager.getInstance(context.applicationContext).listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) =
                onList(offlineRegions.orEmpty().filter { String(it.metadata).startsWith(AREA) })

            override fun onError(error: String) = Unit
        })
}
