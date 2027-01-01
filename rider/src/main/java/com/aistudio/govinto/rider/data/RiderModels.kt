package com.aistudio.govinto.rider.data

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Order status flow — ONE canonical contract, shared with the customer and
 * vendor apps, UPPERCASE (CR-1 fix):
 * PLACED -> ACCEPTED -> PACKED -> OUT_FOR_DELIVERY -> DELIVERED.
 * The rider NEVER invents a status: pickup is PACKED -> OUT_FOR_DELIVERY
 * (driven here — the shopkeeper states the pickup OTP, the rider enters
 * it; OTP sahi hote hi pickedUpAt lagta hai aur customer ka 30-minute
 * countdown shuru hota hai); delivery is OUT_FOR_DELIVERY -> DELIVERED
 * (driven here, by verifying the delivery OTP the customer states).
 * A PACKED order can never be cancelled (Rohit, 2026-12-11).
 */
enum class OrderStatus {
    PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED
}

/** One day's delivered work, for the Kamai screen's per-day list. */
data class DayEarnings(
    val dayStartMs: Long,
    val deliveredCount: Int,
    val earningsPaise: Long,
    /** COD cash taken from customers that day (before settlement). */
    val codCollectedPaise: Long
)

/** Transitions the rider app is allowed to drive (server rules enforce the same). */
object RiderOrderLogic {
    /** Dono kadam rider chalata hai: pickup OTP (dukaan-daar batata hai)
     *  par PACKED -> OUT_FOR_DELIVERY, delivery OTP par DELIVERED. */
    fun canRiderTransition(from: OrderStatus, to: OrderStatus): Boolean =
        (from == OrderStatus.PACKED && to == OrderStatus.OUT_FOR_DELIVERY) ||
            (from == OrderStatus.OUT_FOR_DELIVERY && to == OrderStatus.DELIVERED)

    /** Rider pay decided 2026-12-10 ("profit, no loss"), SAME constants
     *  as the admin app's ProfitModel so rider kamayi and company fayda
     *  always reconcile: Rs 25 base covering the first 3 km, plus Rs 8
     *  per extra km beyond 3 km when the order's distance is known.
     *  This is an ESTIMATE shown to the rider — the rules only allow
     *  status+updatedAt on the deliver write, so no fee snapshot can be
     *  stored on the order yet. */
    const val BASE_FEE_PAISE: Long = 2500L
    const val PER_EXTRA_KM_PAISE: Long = 800L
    const val BASE_COVERS_KM: Double = 3.0

    /** Batch delivery (Mala 2027-01-01): ek rider kai order accept
     *  karke shaam ko ek saath deliver kar sakta hai. Upar ki seema
     *  sirf galti se bahut zyada lene se rokne ke liye hai. */
    const val MAX_ACTIVE_ORDERS: Int = 20

    /** Wrong delivery-OTP tries allowed per order before the UI locks. */
    const val MAX_OTP_ATTEMPTS: Int = 5

    fun earningsPaise(deliveredCount: Int): Long = deliveredCount * BASE_FEE_PAISE

    /** Distance bonus estimate in paise; 0 when distance is unknown. */
    fun distanceBonusPaise(distanceKm: Double?): Long {
        if (distanceKm == null || !distanceKm.isFinite() || distanceKm <= BASE_COVERS_KM) return 0L
        return ((distanceKm - BASE_COVERS_KM) * PER_EXTRA_KM_PAISE).roundToLong()
    }

    /** Total fee estimate for one delivered order (base + distance bonus). */
    fun feeEstimatePaise(distanceKm: Double?): Long =
        BASE_FEE_PAISE + distanceBonusPaise(distanceKm)

    fun feeEstimatePaise(order: RiderOrder): Long =
        feeEstimatePaise(effectiveDistanceKm(order))

    /** Orders currently held by the rider (accepted, not yet delivered). */
    fun activeOrders(orders: List<RiderOrder>): List<RiderOrder> = orders.filter {
        it.orderStatus == OrderStatus.PLACED || it.orderStatus == OrderStatus.ACCEPTED ||
            it.orderStatus == OrderStatus.PACKED || it.orderStatus == OrderStatus.OUT_FOR_DELIVERY
    }

    fun canAcceptMore(myOrders: List<RiderOrder>): Boolean =
        activeOrders(myOrders).size < MAX_ACTIVE_ORDERS

    /**
     * Earnings estimate over delivered orders in [fromMs, toMs).
     * Delivery time = the order's updatedAt: the deliver write sets
     * status+updatedAt and nothing writes the order after DELIVERED, so
     * updatedAt IS the delivery time (rules forbid a deliveredAt field).
     */
    fun earningsEstimatePaise(
        orders: List<RiderOrder>,
        fromMs: Long = Long.MIN_VALUE,
        toMs: Long = Long.MAX_VALUE
    ): Long = orders
        .filter { it.orderStatus == OrderStatus.DELIVERED && it.updatedAt >= fromMs && it.updatedAt < toMs }
        .sumOf { feeEstimatePaise(it) }

    fun deliveredCountIn(
        orders: List<RiderOrder>,
        fromMs: Long = Long.MIN_VALUE,
        toMs: Long = Long.MAX_VALUE
    ): Int = orders.count {
        it.orderStatus == OrderStatus.DELIVERED && it.updatedAt >= fromMs && it.updatedAt < toMs
    }

    /** COD cash taken from customers on delivered orders in [fromMs, toMs). */
    fun codCollectedPaise(
        orders: List<RiderOrder>,
        fromMs: Long = Long.MIN_VALUE,
        toMs: Long = Long.MAX_VALUE
    ): Long = orders
        .filter {
            it.orderStatus == OrderStatus.DELIVERED && it.isCod &&
                it.updatedAt >= fromMs && it.updatedAt < toMs
        }
        .sumOf { it.totalPaise }

    /**
     * Per-day delivered summary, newest day first, only days with at
     * least one delivery, at most [maxDays] rows (Kamai screen list).
     */
    fun deliveredByDay(
        orders: List<RiderOrder>,
        maxDays: Int = 14,
        timeZone: TimeZone = INDIA_TIME_ZONE
    ): List<DayEarnings> = orders
        .filter { it.orderStatus == OrderStatus.DELIVERED }
        .groupBy { startOfDayMs(it.updatedAt, timeZone) }
        .entries
        .sortedByDescending { it.key }
        .take(maxDays)
        .map { (dayStart, dayOrders) ->
            DayEarnings(
                dayStartMs = dayStart,
                deliveredCount = dayOrders.size,
                earningsPaise = dayOrders.sumOf { feeEstimatePaise(it) },
                codCollectedPaise = dayOrders.filter { it.isCod }.sumOf { it.totalPaise }
            )
        }

    /** Local midnight (start of day) for the day containing [nowMs]. */
    val INDIA_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    fun startOfDayMs(nowMs: Long, timeZone: TimeZone = INDIA_TIME_ZONE): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    // ---- Distance (display only; never a fake "0.0 km") ----

    /** Straight-line distance in km between two GPS points (Haversine). */
    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return 2 * earthKm * asin(sqrt(a))
    }

    private fun validCoord(lat: Double?, lng: Double?): Boolean =
        lat != null && lng != null && !lat.isNaN() && !lng.isNaN() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)

    /**
     * Best shop->customer distance for display, or null when unknown:
     * the stored deliveryDistanceKm when it is a real positive number
     * (legacy orders can carry 0.0 — that is NOT a distance), else the
     * Haversine between the shop GPS ([shopLat]/[shopLng] from the shop
     * doc, or copied on the order) and the delivery GPS on the order.
     */
    fun effectiveDistanceKm(
        order: RiderOrder,
        shopLat: Double? = null,
        shopLng: Double? = null
    ): Double? {
        val stored = order.deliveryDistanceKm
        if (stored != null && !stored.isNaN() && stored > 0.0) return stored
        val fromLat = if (validCoord(shopLat, shopLng)) shopLat else order.shopLat
        val fromLng = if (validCoord(shopLat, shopLng)) shopLng else order.shopLng
        if (validCoord(fromLat, fromLng) && validCoord(order.deliveryLat, order.deliveryLng)) {
            val km = haversineKm(fromLat!!, fromLng!!, order.deliveryLat!!, order.deliveryLng!!)
            if (km > 0.0) return km
        }
        return null
    }

    /**
     * "2.3 km" / "400 m" for a real distance; null when unknown, zero or
     * NaN — the UI then hides the distance instead of showing "0.0 km".
     */
    fun formatDistanceKm(km: Double?): String? {
        if (km == null || km.isNaN() || km <= 0.0) return null
        return if (km < 0.1) "${(km * 1000).roundToInt()} m"
        else String.format(Locale.US, "%.1f km", km)
    }

    // ---- Google Maps directions (one tap to the customer) ----

    /**
     * Google Maps directions URL for a GPS point, or null when the
     * point is missing/invalid (null, NaN, out of range, or 0,0) —
     * the UI then disables the button instead of opening a wrong map.
     * Pure — unit-tested.
     */
    fun directionsUrl(lat: Double?, lng: Double?): String? {
        if (!validCoord(lat, lng)) return null
        return "https://www.google.com/maps/dir/?api=1&destination=$lat,$lng"
    }

    /**
     * Customer GPS point: canonical deliveryLat/deliveryLng first,
     * customerLat/customerLng alias as fallback (the customer app
     * writes both; older orders may carry only one pair, demo/legacy
     * orders neither -> null).
     */
    fun customerLatLng(order: RiderOrder): Pair<Double, Double>? = when {
        validCoord(order.deliveryLat, order.deliveryLng) ->
            order.deliveryLat!! to order.deliveryLng!!
        validCoord(order.customerLat, order.customerLng) ->
            order.customerLat!! to order.customerLng!!
        else -> null
    }

    /** Directions URL to the customer, or null when no valid GPS. */
    fun customerDirectionsUrl(order: RiderOrder): String? =
        customerLatLng(order)?.let { (lat, lng) -> directionsUrl(lat, lng) }
}

/**
 * Per-order wrong-OTP counter (in-memory; resets on app restart/logout).
 * After [RiderOrderLogic.MAX_OTP_ATTEMPTS] wrong tries the delivery
 * button locks for that order in this session — the rider must call the
 * shop/customer instead of guessing.
 */
class OtpAttemptLimiter(private val maxAttempts: Int = RiderOrderLogic.MAX_OTP_ATTEMPTS) {
    private val wrongByOrder = mutableMapOf<String, Int>()

    fun wrongAttempts(orderId: String): Int = wrongByOrder[orderId] ?: 0
    fun attemptsLeft(orderId: String): Int = max(0, maxAttempts - wrongAttempts(orderId))
    fun isLocked(orderId: String): Boolean = wrongAttempts(orderId) >= maxAttempts

    /** Records one wrong try; returns attempts left after it. */
    fun recordWrong(orderId: String): Int {
        wrongByOrder[orderId] = wrongAttempts(orderId) + 1
        return attemptsLeft(orderId)
    }

    fun reset(orderId: String) { wrongByOrder.remove(orderId) }
    fun resetAll() { wrongByOrder.clear() }
}

/**
 * What saveProfile may write. Create writes approved=false (only Rohit
 * can set approved=true in the Firebase console; the round-3 rules make
 * self-approval impossible). Re-save writes ONLY uid/name/updatedAt —
 * never approved, phone, createdAt, isOnline or fcmToken, so a re-login
 * can never wipe them or un-approve the rider.
 */
object RiderProfileLogic {
    fun createFields(uid: String, name: String, nowMs: Long): Map<String, Any> = mapOf(
        "uid" to uid,
        "name" to name.trim(),
        "phone" to "",
        "approved" to false,
        "isOnline" to true,
        "createdAt" to nowMs,
        "updatedAt" to nowMs
    )

    fun updateFields(uid: String, name: String, nowMs: Long): Map<String, Any> = mapOf(
        "uid" to uid,
        "name" to name.trim(),
        "updatedAt" to nowMs
    )
}

data class OrderItem(
    val nameEn: String = "",
    val nameHi: String = "",
    val pricePaise: Long = 0,
    val quantity: Int = 1,
    val unit: String = ""
) {
    val totalPaise: Long get() = pricePaise * quantity
}

/**
 * An order as the rider sees it. Firestore collection "orders", shared with
 * the customer and vendor apps. Rider fields are additive — the other apps
 * ignore them:
 * - riderId: Firebase uid of the rider who accepted (empty = unassigned).
 * - riderName: display name of the accepting rider.
 * - riderAcceptedAt: epoch-ms when the rider accepted.
 * The rider NEVER reads either OTP into this model — pickupOtp is only
 * verified inside RiderService.pickupOrder (dukaan-daar batata hai, rider
 * dalta hai), deliveryOtp inside markDelivered. OTP rider ko kahin
 * dikhta nahi.
 */
data class RiderOrder(
    val cloudId: String = "",
    val shopId: String = "",
    val shopNameEn: String = "",
    val shopNameHi: String = "",
    /** Shop phone if the order carries one; usually fetched from shops/{shopId}. */
    val shopPhone: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val items: List<OrderItem> = emptyList(),
    val subtotalPaise: Long = 0,
    val deliveryFeePaise: Long = 0,
    /** Chhote order ka shulk; deliveryFeePaise me ghusa hota hai,
     *  bill me alag line dikhane ke liye. */
    val smallOrderFeePaise: Long = 0,
    val totalPaise: Long = 0,
    /** e.g. "COD"; empty on legacy orders. */
    val paymentMethod: String = "",
    /** Shop->customer distance when the customer app computed it; else null.
     *  Legacy orders may carry 0.0 — treat that as unknown, never display. */
    val deliveryDistanceKm: Double? = null,
    /** Delivery GPS written by the customer app (round-3); null on old orders. */
    val deliveryLat: Double? = null,
    val deliveryLng: Double? = null,
    /** Alias pair the customer app also writes; fallback when the
     *  canonical deliveryLat/deliveryLng are absent. */
    val customerLat: Double? = null,
    val customerLng: Double? = null,
    /** Shop GPS if copied onto the order; usually read from shops/{shopId}. */
    val shopLat: Double? = null,
    val shopLng: Double? = null,
    /** One of OrderStatus.name. */
    val status: String = OrderStatus.PLACED.name,
    val riderId: String = "",
    val riderName: String = "",
    val riderAcceptedAt: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val orderStatus: OrderStatus
        get() = runCatching { OrderStatus.valueOf(if (status == "NEW") "PLACED" else status) }
            .getOrDefault(OrderStatus.PLACED)
    val shopName: String get() = shopNameHi.takeIf { it.isNotBlank() } ?: shopNameEn
    val itemCount: Int get() = items.sumOf { it.quantity }
    val isCod: Boolean get() = paymentMethod.equals("COD", ignoreCase = true)
}

/**
 * Rider profile. Firestore collection "riders", document id == Firebase uid.
 * Created once after first email login — the name comes from the
 * account/email, otherwise the rider is asked for a name.
 * "phone" starts empty and can be added later from Profile.
 *
 * "approved" is the launch gate: the app creates the profile with
 * approved=false and can never change it (round-3 rules). Rohit sets
 * approved=true in the Firebase console; only then do the rules let the
 * rider read/accept the PACKED pool, and only then does the app show it.
 */
data class RiderProfile(
    val uid: String = "",
    val name: String = "",
    val phone: String = "",
    val approved: Boolean = false,
    val isOnline: Boolean = true,
    val fcmToken: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
