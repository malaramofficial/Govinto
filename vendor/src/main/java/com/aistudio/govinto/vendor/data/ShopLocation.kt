package com.aistudio.govinto.vendor.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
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

    /**
     * Area naam dukaan ke exact GPS point se — haath se likha pata nahi
     * (Rohit, 2026-12-17). Hindi naam ki koshish pehle; sabse chhota
     * ilaaka (subLocality, jaise gaon) pehle, bada kasba baad me.
     * Geocoder fail ho to khaali — galat naam kabhi nahi likhte.
     */
    suspend fun areaNameFromGps(context: Context, lat: Double, lng: Double): String {
        for (locale in listOf(Locale("hi", "IN"), Locale("en", "IN"))) {
            val name = runCatching { geocode(context, lat, lng, locale) }.getOrNull().orEmpty()
            if (name.isNotBlank()) return name
        }
        return ""
    }

    private suspend fun geocode(context: Context, lat: Double, lng: Double, locale: Locale): String {
        if (!Geocoder.isPresent()) return ""
        val geocoder = Geocoder(context, locale)
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Jad (2026-12-20): sirf onGeocode wala lambda tha — Geocoder
            // backend na ho (emulator) ya error aaye to onError chalta hai,
            // resume kabhi nahi hota tha, aur Save shop hamesha Loading par
            // atka rehta tha. Ab onError bhi resume karta hai + 5s timeout.
            withTimeoutOrNull(5_000) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(list: MutableList<android.location.Address>) {
                            if (cont.isActive) cont.resume(list)
                        }
                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    })
                }
            }.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            withTimeoutOrNull(5_000) {
                withContext(Dispatchers.IO) { geocoder.getFromLocation(lat, lng, 1) }
            }.orEmpty()
        }
        val a = addresses?.firstOrNull() ?: return ""
        val candidates = listOf(a.subLocality, a.featureName, a.locality, a.subAdminArea)
        return candidates.firstOrNull { !it.isNullOrBlank() && it.any { ch -> ch.isLetter() } }
            ?.trim().orEmpty()
    }
}
