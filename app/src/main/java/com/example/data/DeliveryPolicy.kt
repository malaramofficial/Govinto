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
 * Rate list Rohit 2026-12-18 (internet analysis ke baad, ghata na ho):
 *  - Service radius: 8 km from the shop's REGISTERED location (per shop, GPS
 *    distance). 8 km is the hard effective cap — a shop doc asking for more
 *    (e.g. radius 100) is clamped by [effectiveRadiusKm].
 *  - Customer delivery fee: 0-3 km Rs 30, 3-5 km Rs 40, 5-8 km Rs 60.
 *  - Small order (subtotal < Rs 99): Rs 10 extra small-order charge,
 *    checkout me alag line me dikhta hai.
 *  - Minimum order NAHI hai — Rs 20 ka bhi order hoga.
 *  - Order >= Rs 499: delivery aadhi (Rs 15 / 20 / 30).
 *  - Order >= Rs 699: 5 km ke andar delivery muft, 5-8 km Rs 30.
 *  - Vendor commission by category, POORI dar (launch aadha hata diya):
 *    Kirana 7%, Sabzi 8%, General Store 8%, Dawakhana 10%, Bakery 10%,
 *    Electronics 8%, Anya 8% — informational here; settled off-app.
 *  - Rider pay (admin hisaab me): Rs 25 pehle 3 km + Rs 8/km baad me.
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

    const val FEE_UPTO_3_KM_PAISE: Long = 3_000L // Rs 30
    const val FEE_UPTO_5_KM_PAISE: Long = 4_000L // Rs 40
    const val FEE_UPTO_8_KM_PAISE: Long = 6_000L // Rs 60

    /** Rs 99 se chhota order: extra charge, checkout me alag line. */
    const val SMALL_ORDER_BELOW_PAISE: Long = 9_900L // Rs 99
    const val SMALL_ORDER_FEE_PAISE: Long = 1_000L // Rs 10

    /** Rs 499+ par delivery aadhi. */
    const val HALF_DELIVERY_ABOVE_PAISE: Long = 49_900L // Rs 499
    /** Rs 699+ par 5 km ke andar muft, 5-8 km Rs 30. */
    const val FREE_DELIVERY_ABOVE_PAISE: Long = 69_900L // Rs 699
    const val FREE_DELIVERY_WITHIN_KM: Double = 5.0
    const val FEE_OVER_5_KM_FREE_ORDER_PAISE: Long = 3_000L // Rs 30 flat

    /** Launch aadha commission hata diya (Rohit 2026-12-18) — poori dar. */
    const val COMMISSION_LAUNCH_HALF: Boolean = false

    /** Category ke hisaab se commission percent (poori dar). */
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

    /** Base delivery fee slab (bina chhota-order charge ke). */
    fun baseDeliveryFeePaise(subtotalPaise: Long, distanceKm: Double?): Long {
        // Location na ho to beech wali slab (3-5 km) ka andaaz.
        val slab = when {
            distanceKm == null -> FEE_UPTO_5_KM_PAISE
            distanceKm <= 3.0 -> FEE_UPTO_3_KM_PAISE
            distanceKm <= 5.0 -> FEE_UPTO_5_KM_PAISE
            else -> FEE_UPTO_8_KM_PAISE
        }
        return when {
            subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE ->
                if (distanceKm == null || distanceKm <= FREE_DELIVERY_WITHIN_KM) 0L
                else FEE_OVER_5_KM_FREE_ORDER_PAISE
            subtotalPaise >= HALF_DELIVERY_ABOVE_PAISE -> slab / 2
            else -> slab
        }
    }

    /** Rs 99 se chhote order par Rs 10 extra; bade order par 0. */
    fun smallOrderFeePaise(subtotalPaise: Long): Long =
        if (subtotalPaise in 1 until SMALL_ORDER_BELOW_PAISE) SMALL_ORDER_FEE_PAISE else 0L

    /**
     * Kul delivery charge jo customer dega = base fee + chhota-order charge.
     * `distanceKm == null` matlab location abhi set nahi — beech wali slab
     * ka andaaz lagta hai, location milte hi asal slab lag jati hai.
     */
    fun deliveryFeePaise(subtotalPaise: Long, distanceKm: Double?): Long =
        baseDeliveryFeePaise(subtotalPaise, distanceKm) + smallOrderFeePaise(subtotalPaise)

    /** Minimum order hata diya (Rohit 2026-12-18) — Rs 20 ka bhi order hoga. */
    fun minimumOrderPaise(distanceKm: Double?): Long = 0L

    /** Paise still needed for free delivery (0 when already free or not applicable). */
    fun amountToFreeDeliveryPaise(subtotalPaise: Long, distanceKm: Double?): Long {
        if (distanceKm == null || distanceKm > FREE_DELIVERY_WITHIN_KM) return 0L
        return (FREE_DELIVERY_ABOVE_PAISE - subtotalPaise).coerceAtLeast(0L)
    }

    /**
     * Full quote for a cart. [radiusKm] is the shop's own delivery radius.
     * `withinRange` is false when the distance is unknown (shop/customer GPS
     * missing): ordering is blocked with a clear message.
     * are never bypassed (round-3).
     */
    fun quote(subtotalPaise: Long, distanceKm: Double?, radiusKm: Double = SERVICE_RADIUS_KM): DeliveryQuote {
        val effectiveRadius = effectiveRadiusKm(radiusKm)
        val fee = deliveryFeePaise(subtotalPaise, distanceKm)
        return DeliveryQuote(
            distanceKm = distanceKm,
            deliveryFeePaise = fee,
            baseDeliveryFeePaise = baseDeliveryFeePaise(subtotalPaise, distanceKm),
            smallOrderFeePaise = smallOrderFeePaise(subtotalPaise),
            isFreeDelivery = fee == 0L && subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE,
            minimumOrderPaise = 0L,
            amountToFreeDeliveryPaise = amountToFreeDeliveryPaise(subtotalPaise, distanceKm),
            // Unknown distance (shop/customer GPS missing) is NOT within
            // range for ordering: blocked with a clear message.
            withinRange = distanceKm != null && distanceKm <= effectiveRadius,
            radiusKm = effectiveRadius
        )
    }
}

/** One delivery quote: fee, free-delivery progress and whether the gate passes. */
data class DeliveryQuote(
    val distanceKm: Double?,
    /** Kul charge = baseDeliveryFeePaise + smallOrderFeePaise. */
    val deliveryFeePaise: Long,
    val baseDeliveryFeePaise: Long = deliveryFeePaise,
    val smallOrderFeePaise: Long = 0L,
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
