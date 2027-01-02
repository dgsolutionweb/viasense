package com.scanner.obd.ui

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.location.Location
import android.os.Looper
import org.maplibre.android.location.engine.LocationEngine
import org.maplibre.android.location.engine.LocationEngineCallback
import org.maplibre.android.location.engine.LocationEngineRequest
import org.maplibre.android.location.engine.LocationEngineResult

/**
 * The map's own location engine, with the bearing of every fix replaced by a steady one.
 * The map only turns it on after checking the location permission.
 */
@SuppressLint("MissingPermission")
class FilteredLocationEngine(
    private val source: LocationEngine,
    private val streetHeading: (Location) -> Float?,
) : LocationEngine {
    private val filter = HeadingFilter()
    private val wrapped = HashMap<LocationEngineCallback<LocationEngineResult>, LocationEngineCallback<LocationEngineResult>>()

    private fun steady(raw: Location) = Location(raw).also {
        val heading = filter.next(
            speed = raw.speed.takeIf { raw.hasSpeed() },
            bearing = raw.bearing.takeIf { raw.hasBearing() },
            street = streetHeading(raw),
        )
        // without a heading yet the map stays as it is (north up)
        if (heading != null) it.bearing = heading
    }

    private fun wrap(callback: LocationEngineCallback<LocationEngineResult>) = wrapped.getOrPut(callback) {
        object : LocationEngineCallback<LocationEngineResult> {
            override fun onSuccess(result: LocationEngineResult) {
                val raw = result.lastLocation ?: return
                callback.onSuccess(LocationEngineResult.create(steady(raw)))
            }

            override fun onFailure(exception: Exception) = callback.onFailure(exception)
        }
    }

    override fun getLastLocation(callback: LocationEngineCallback<LocationEngineResult>) =
        source.getLastLocation(wrap(callback))

    override fun requestLocationUpdates(
        request: LocationEngineRequest,
        callback: LocationEngineCallback<LocationEngineResult>,
        looper: Looper?,
    ) = source.requestLocationUpdates(request, wrap(callback), looper)

    override fun requestLocationUpdates(request: LocationEngineRequest, pendingIntent: PendingIntent) =
        source.requestLocationUpdates(request, pendingIntent)

    override fun removeLocationUpdates(callback: LocationEngineCallback<LocationEngineResult>) {
        wrapped.remove(callback)?.let { source.removeLocationUpdates(it) }
    }

    override fun removeLocationUpdates(pendingIntent: PendingIntent) = source.removeLocationUpdates(pendingIntent)
}
