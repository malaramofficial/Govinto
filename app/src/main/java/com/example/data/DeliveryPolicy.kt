package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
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
 *    distance). A vendor may later extend to max 10 km — that option is NOT
 *    built yet; [MAX_SERVICE_RADIUS_KM] is the cap for when it is.
 *  - Customer fee: 0-3 km Rs 20, 3-5 km Rs 30, 5-8 km Rs 45.
 *  - Free delivery: order >= Rs 499 AND distance <= 5 km -> Rs 0;
 *    order >= Rs 499 AND 5-8 km -> flat Rs 20.
 *  - Minimum order by distance: 0-3 km Rs 99, 3-5 km Rs 149, 5-8 km Rs 199.
 *    These minimums keep every slab at breakeven or better.
 *  - Vendor commission: 10% (5% launch month) — informational here; the
 *    commission itself is settled off-app for now.
 *
 * Distance is the straight-line (Haversine) distance between the shop's
 * registered GPS point and the customer's delivery point. Road distance is
 * always a little more, so the gate is deliberately a touch generous.
 */
object DeliveryPolicy {
    const val SERVICE_RADIUS_KM: Double = 8.0
    const val MAX_SERVICE_RADIUS_KM: Double = 10.0

    const val FEE_UPTO_3_KM_PAISE: Long = 2_000L // Rs 20
    const val FEE_UPTO_5_KM_PAISE: Long = 3_000L // Rs 30
    const val FEE_UPTO_8_KM_PAISE: Long = 4_500L // Rs 45
    const val FEE_OVER_5_KM_FREE_ORDER_PAISE: Long = 2_000L // Rs 20 flat

    const val FREE_DELIVERY_ABOVE_PAISE: Long = 49_900L // Rs 499
    const val FREE_DELIVERY_WITHIN_KM: Double = 5.0

    const val MIN_ORDER_UPTO_3_KM_PAISE: Long = 9_900L // Rs 99
    const val MIN_ORDER_UPTO_5_KM_PAISE: Long = 14_900L // Rs 149
    const val MIN_ORDER_UPTO_8_KM_PAISE: Long = 19_900L // Rs 199

    const val VENDOR_COMMISSION_PERCENT: Int = 10
    const val VENDOR_COMMISSION_LAUNCH_PERCENT: Int = 5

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
     * `withinRange` is true when the distance is unknown (legacy path — the
     * shop or the customer has not shared a location yet, so the gate cannot
     * judge; the server-side check in placeOrder behaves the same way).
     */
    fun quote(subtotalPaise: Long, distanceKm: Double?, radiusKm: Double = SERVICE_RADIUS_KM): DeliveryQuote {
        val fee = deliveryFeePaise(subtotalPaise, distanceKm)
        val minimum = minimumOrderPaise(distanceKm)
        return DeliveryQuote(
            distanceKm = distanceKm,
            deliveryFeePaise = fee,
            isFreeDelivery = fee == 0L && subtotalPaise >= FREE_DELIVERY_ABOVE_PAISE,
            minimumOrderPaise = minimum,
            amountToFreeDeliveryPaise = amountToFreeDeliveryPaise(subtotalPaise, distanceKm),
            withinRange = distanceKm == null || distanceKm <= radiusKm,
            radiusKm = radiusKm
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
data class DeliveryLocation(val lat: Double, val lng: Double)

/**
 * Last-known GPS location via the framework LocationManager — no
 * play-services-location dependency. Returns null when the permission is
 * missing, location is off, or no fix is cached yet. The result can be a
 * few minutes stale; good enough to judge an 8 km radius, not for live
 * tracking (that is a separate feature).
 */
object LocationHelper {
    fun lastKnownLocation(context: Context): DeliveryLocation? {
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
            loc?.let { DeliveryLocation(it.latitude, it.longitude) }
        }.getOrNull()
    }
}
