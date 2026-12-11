package com.aistudio.govinto.rider.data

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Order status flow — ONE canonical contract, shared with the customer and
 * vendor apps, UPPERCASE (CR-1 fix):
 * PLACED -> ACCEPTED -> PACKED -> OUT_FOR_DELIVERY -> DELIVERED.
 * The rider NEVER invents a status: pickup is PACKED -> OUT_FOR_DELIVERY
 * (driven by the vendor's handover in the vendor app, which verifies the
 * pickup OTP the rider states); delivery is OUT_FOR_DELIVERY -> DELIVERED
 * (driven here, by verifying the delivery OTP the customer states).
 * A PACKED order can never be cancelled (Rohit, 2026-12-11).
 */
enum class OrderStatus {
    PLACED, ACCEPTED, PACKED, OUT_FOR_DELIVERY, DELIVERED, CANCELLED
}

/** Transitions the rider app is allowed to drive (server rules enforce the same). */
object RiderOrderLogic {
    /** PACKED -> OUT_FOR_DELIVERY is done by the VENDOR's handover, not here. */
    fun canRiderTransition(from: OrderStatus, to: OrderStatus): Boolean =
        from == OrderStatus.OUT_FOR_DELIVERY && to == OrderStatus.DELIVERED

    /** Rider pay decided for launch: Rs 25 base per delivered order, plus
     *  Rs 8 per extra km beyond the first km when the order carries
     *  deliveryDistanceKm. This is an ESTIMATE shown to the rider — the
     *  rules only allow status+updatedAt on the deliver write, so no fee
     *  snapshot can be stored on the order yet. */
    const val BASE_FEE_PAISE: Long = 2500L
    const val PER_EXTRA_KM_PAISE: Long = 800L
    const val BASE_COVERS_KM: Double = 1.0

    /** Max orders a rider may hold at once (PACKED-mine + OUT_FOR_DELIVERY). */
    const val MAX_ACTIVE_ORDERS: Int = 3

    /** Wrong delivery-OTP tries allowed per order before the UI locks. */
    const val MAX_OTP_ATTEMPTS: Int = 5

    fun earningsPaise(deliveredCount: Int): Long = deliveredCount * BASE_FEE_PAISE

    /** Distance bonus estimate in paise; 0 when distance is unknown. */
    fun distanceBonusPaise(distanceKm: Double?): Long {
        if (distanceKm == null || distanceKm.isNaN() || distanceKm <= BASE_COVERS_KM) return 0L
        return ((distanceKm - BASE_COVERS_KM) * PER_EXTRA_KM_PAISE).roundToLong()
    }

    /** Total fee estimate for one delivered order (base + distance bonus). */
    fun feeEstimatePaise(distanceKm: Double?): Long =
        BASE_FEE_PAISE + distanceBonusPaise(distanceKm)

    fun feeEstimatePaise(order: RiderOrder): Long = feeEstimatePaise(order.deliveryDistanceKm)

    /** Orders currently held by the rider (accepted, not yet delivered). */
    fun activeOrders(orders: List<RiderOrder>): List<RiderOrder> = orders.filter {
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

    /** Local midnight (start of day) for the day containing [nowMs]. */
    fun startOfDayMs(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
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
 * The rider NEVER reads deliveryOtp into this model — it is only ever
 * verified inside RiderService.markDelivered. pickupOtp IS shown to the
 * accepted rider so they can state it to the shopkeeper at pickup.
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
    val totalPaise: Long = 0,
    /** e.g. "COD"; empty on legacy orders. */
    val paymentMethod: String = "",
    /** Shop->customer distance when the customer app computed it; else null. */
    val deliveryDistanceKm: Double? = null,
    /** One of OrderStatus.name. */
    val status: String = OrderStatus.PLACED.name,
    /** 4-digit code generated by the vendor on Accept; the rider states it at pickup. */
    val pickupOtp: String = "",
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
 * Created once after Google Sign-In — the name comes from the Google
 * account when it has one, otherwise the rider is asked for a name.
 * "phone" is empty for Google logins (Google gives no phone number) and
 * can be added later from Profile.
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
