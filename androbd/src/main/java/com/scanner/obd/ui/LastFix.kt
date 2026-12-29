package com.scanner.obd.ui

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock

/** The last position the app received, with its age. */
object LastFix {
    @Volatile var location: Location? = null

    private fun ageMs(fix: Location) = SystemClock.elapsedRealtime() - fix.elapsedRealtimeNanos / 1_000_000

    /** Good enough to say where the car was parked: recent, precise and almost stopped. */
    fun parkedAt(): Location? = location?.takeIf {
        ageMs(it) < 3 * 60_000L && it.hasAccuracy() && it.accuracy <= 50f && (!it.hasSpeed() || it.speed < 4f)
    }

    @SuppressLint("MissingPermission")
    fun freshOrKnown(context: Context): Location? = location ?: run {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        manager.getProviders(true).firstNotNullOfOrNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
    }
}
