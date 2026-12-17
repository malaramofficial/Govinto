package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Govinto service-area gate + delivery charges — ONE place for every number.
 *
 * Decided 2026-12-10 (no-loss model: petrol Rs 113/L, bike 60 kmpl, running
 * cost Rs 2.50/km ridden, rider pay Rs 25 base + Rs 8/extra km):
 *  - Service radius: 8 km from the shop's REGISTERED location (per shop, GPS
 *    distance). Round-3: 8 km is the hard effective cap — a shop doc asking
 *    for more (e.g. radius 100) is clamped by [effectiveRadiusKm].
 *  - Customer fee: 0-3 km Rs 20, 3-5 km Rs 30, 5-8 km Rs 45.
 *  - Free delivery: order >= Rs 499 AND distance <= 5 km -> Rs 0;
 *    order >= Rs 499 AND 5-8 km -> flat Rs 20.
 *  - Minimum order by distance: 0-3 km Rs 99, 3-5 km Rs 149, 5-8 km Rs 199.
 *    These minimums keep every slab at breakeven or better.
 *  - Vendor commission by category (Rohit 2026-12-17, launch me aadha):
 *    Kirana 7%, Sabzi 8%, General Store 8%, Dawakhana 10%, Bakery 10%,
 *    Electronics 8%, Anya 8% — informational here; settled off-app.
 *
 * Distance is the straight-line (Haversine) distance between the shop's
 * registered GPS point and the customer's delivery point. Road distance is
 * always a little more, so the gate is deliberately a touch generous.
 */
object DeliveryPolicy {
    const val SERVICE_RADIUS_KM: Double = 8.0
    const val MAX_SERVICE_RADIUS_KM: Double = 8.0

    /** Effective radius: missing/non-positive -> 8 km default; anything above 8 km is clamped to 8. */
    fun effectiveRadiusKm(rawRadiusKm: Double?): Double =
        rawRadiusKm?.takeIf { it > 0.0 }?.coerceAtMost(MAX_SERVICE_RADIUS_KM) ?: SERVICE_RADIUS_KM

    const val FEE_UPTO_3_KM_PAISE: Long = 2_000L // Rs 20
    const val FEE_UPTO_5_KM_PAISE: Long = 3_000L // Rs 30
    const val FEE_UPTO_8_KM_PAISE: Long = 4_500L // Rs 45
    const val FEE_OVER_5_KM_FREE_ORDER_PAISE: Long = 2_000L // Rs 20 flat

    const val FREE_DELIVERY_ABOVE_PAISE: Long = 49_900L // Rs 499
    const val FREE_DELIVERY_WITHIN_KM: Double = 5.0

    const val MIN_ORDER_UPTO_3_KM_PAISE: Long = 9_900L // Rs 99
    const val MIN_ORDER_UPTO_5_KM_PAISE: Long = 14_900L // Rs 149
    const val MIN_ORDER_UPTO_8_KM_PAISE: Long = 19_900L // Rs 199

    /** Launch offer: commission aadha. Launch ke baad false karen. */
    const val COMMISSION_LAUNCH_HALF: Boolean = true

    /** Category ke hisaab se commission percent (launch me aadha). */
    fun vendorCommissionPercent(category: String): Double {
        val base = when (canonicalCategory(category)) {
            "Grocery" -> 7.0
            "Vegetables" -> 8.0
            "General Store" -> 8.0
            "Pharmacy" -> 10.0
            "Bakery" -> 10.0
            "Electronics" -> 8.0
            else -> 8.0
        }
        return if (COMMISSION_LAUNCH_HALF) base / 2 else base
    }

    /** Straight-line distance in km between two GPS points. */
    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0 // Earth radius in km
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * Delivery fee for a subtotal at a distance. `distanceKm == null` means
     * the distance is not known yet (no location shared) — the old flat
     * Rs 30 / free >= Rs 499 estimate is used until the location is set.
     */
    fun deliveryFeePaise(subtotalPaise: Long, distanceKm: Double?): Long {
        if (distanceKm == null) {
            return if (subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE) 0L else FEE_UPTO_5_KM_PAISE
        }
        if (subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE) {
            if (distanceKm <= FREE_DELIVERY_WITHIN_KM) return 0L
            return FEE_OVER_5_KM_FREE_ORDER_PAISE
        }
        return when {
            distanceKm <= 3.0 -> FEE_UPTO_3_KM_PAISE
            distanceKm <= 5.0 -> FEE_UPTO_5_KM_PAISE
            else -> FEE_UPTO_8_KM_PAISE
        }
    }

    /** Minimum order value for a distance (Rs 99 before the location is known). */
    fun minimumOrderPaise(distanceKm: Double?): Long = when {
        distanceKm == null -> MIN_ORDER_UPTO_3_KM_PAISE
        distanceKm <= 3.0 -> MIN_ORDER_UPTO_3_KM_PAISE
        distanceKm <= 5.0 -> MIN_ORDER_UPTO_5_KM_PAISE
        else -> MIN_ORDER_UPTO_8_KM_PAISE
    }

    /** Paise still needed for free delivery (0 when already free or not applicable). */
    fun amountToFreeDeliveryPaise(subtotalPaise: Long, distanceKm: Double?): Long {
        if (distanceKm == null || distanceKm > FREE_DELIVERY_WITHIN_KM) return 0L
        return (FREE_DELIVERY_ABOVE_PAISE - subtotalPaise).coerceAtLeast(0L)
    }

    /**
     * Full quote for a cart. [radiusKm] is the shop's own delivery radius.
     * `withinRange` is false when the distance is unknown (shop/customer GPS
     * missing): ordering is blocked with a clear message, fee/minimum slabs
     * are never bypassed (round-3).
     */
    fun quote(subtotalPaise: Long, distanceKm: Double?, radiusKm: Double = SERVICE_RADIUS_KM): DeliveryQuote {
        val effectiveRadius = effectiveRadiusKm(radiusKm)
        val fee = deliveryFeePaise(subtotalPaise, distanceKm)
        val minimum = minimumOrderPaise(distanceKm)
        return DeliveryQuote(
            distanceKm = distanceKm,
            deliveryFeePaise = fee,
            isFreeDelivery = fee == 0L && subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE,
            minimumOrderPaise = minimum,
            amountToFreeDeliveryPaise = amountToFreeDeliveryPaise(subtotalPaise, distanceKm),
            // Unknown distance (shop/customer GPS missing) is NOT within
            // range for ordering any more (round-3): such orders are blocked
            // with a clear message instead of bypassing fee/minimum slabs.
            withinRange = distanceKm != null && distanceKm <= effectiveRadius,
            radiusKm = effectiveRadius
        )
    }
}

/** One delivery quote: fee, free-delivery progress and whether the gate passes. */
data class DeliveryQuote(
    val distanceKm: Double?,
    val deliveryFeePaise: Long,
    val isFreeDelivery: Boolean,
    val minimumOrderPaise: Long,
    val amountToFreeDeliveryPaise: Long,
    val withinRange: Boolean,
    val radiusKm: Double
) {
    val outOfRange: Boolean get() = !withinRange
}

/** A GPS point (shop registration or customer delivery location). */
data class DeliveryLocation(
    val lat: Double,
    val lng: Double,
    /** Fix accuracy in metres when known (coarse/approximate fixes are larger). */
    val accuracyMeters: Float? = null,
    /** Epoch-ms when the fix was taken; 0 = unknown. */
    val fixTimeMs: Long = 0L,
    /** True when only approximate (coarse) permission was granted. */
    val isApproximate: Boolean = false
) {
    fun ageMs(nowMs: Long = System.currentTimeMillis()): Long =
        if (fixTimeMs > 0L) (nowMs - fixTimeMs).coerceAtLeast(0L) else Long.MAX_VALUE

    /** Fresh enough to price/judge an 8 km gate: <=10 min old, accuracy <=2 km when reported. */
    fun isFresh(nowMs: Long = System.currentTimeMillis()): Boolean =
        ageMs(nowMs) <= LocationHelper.MAX_FIX_AGE_MS &&
            (accuracyMeters == null || accuracyMeters <= LocationHelper.MAX_ACCURACY_METERS)
}

/**
 * GPS location via the framework LocationManager — no play-services-location
 * dependency. Round-3 (R3-07): approximate (coarse-only) permission is
 * accepted, last-known fixes are checked for age/accuracy, and a stale fix
 * triggers one fresh single update with a timeout instead of being trusted.
 */
object LocationHelper {
    const val MAX_FIX_AGE_MS: Long = 10 * 60 * 1000L
    /** A fix up to 30 min old may be used (with a refresh prompt) if a fresh fix times out. */
    const val FALLBACK_FIX_AGE_MS: Long = 30 * 60 * 1000L
    const val MAX_ACCURACY_METERS: Float = 2_000f
    const val FRESH_FIX_TIMEOUT_MS: Long = 10_000L

    fun hasFinePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasCoarsePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun hasAnyPermission(context: Context): Boolean = hasFinePermission(context) || hasCoarsePermission(context)

    private fun Location.toDeliveryLocation(approximate: Boolean): DeliveryLocation = DeliveryLocation(
        lat = latitude,
        lng = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else null,
        fixTimeMs = time,
        isApproximate = approximate
    )

    /** Newest last-known fix across providers, or null. May be stale — check [DeliveryLocation.isFresh]. */
    fun lastKnownLocation(context: Context): DeliveryLocation? {
        if (!hasAnyPermission(context)) return null
        val approximate = !hasFinePermission(context)
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }.maxByOrNull { it.time }?.toDeliveryLocation(approximate)
        }.getOrNull()
    }

    /**
     * One fresh fix with a timeout. Calls [onResult] exactly once on the main
     * thread: the fresh fix, or null on timeout/no provider/no permission.
     */
    fun requestFreshLocation(
        context: Context,
        timeoutMs: Long = FRESH_FIX_TIMEOUT_MS,
        onResult: (DeliveryLocation?) -> Unit
    ) {
        if (!hasAnyPermission(context)) {
            onResult(null)
            return
        }
        val approximate = !hasFinePermission(context)
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (lm == null) {
            onResult(null)
            return
        }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) {
            onResult(null)
            return
        }
        val handler = Handler(Looper.getMainLooper())
        var done = false
        lateinit var listener: LocationListener
        fun finish(location: DeliveryLocation?) {
            if (done) return
            done = true
            handler.removeCallbacksAndMessages(null)
            runCatching { lm.removeUpdates(listener) }
            onResult(location)
        }
        listener = object : LocationListener {
            override fun onLocationChanged(location: Location) = finish(location.toDeliveryLocation(approximate))
            @Deprecated("Deprecated in API 29; kept for older devices")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }
        handler.postDelayed({ finish(null) }, timeoutMs)
        var requested = false
        for (provider in providers) {
            requested = runCatching {
                @Suppress("MissingPermission")
                lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                true
            }.getOrDefault(false) || requested
        }
        if (!requested) finish(null)
    }
}
