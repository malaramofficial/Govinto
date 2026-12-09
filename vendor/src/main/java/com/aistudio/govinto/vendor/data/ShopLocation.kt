package com.aistudio.govinto.vendor.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat

/** A GPS point — the shop's registered location. */
data class ShopLocation(val lat: Double, val lng: Double)

/**
 * Last-known GPS location via the framework LocationManager — no
 * play-services-location dependency. Returns null when the permission is
 * missing, location is off, or no fix is cached yet. Used once at shop
 * registration to fix the 8 km service radius; good enough for that, not
 * for live tracking.
 */
object ShopLocationHelper {
    fun lastKnownLocation(context: Context): ShopLocation? {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            loc?.let { ShopLocation(it.latitude, it.longitude) }
        }.getOrNull()
    }
}
