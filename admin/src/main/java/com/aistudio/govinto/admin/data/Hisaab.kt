package com.aistudio.govinto.admin.data

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * GoVinto profit model — rate list Rohit 2026-12-18 (ghata na ho).
 * ALL money constants live here so Rohit can adjust them in ONE place;
 * the हिसाब-किताब screen shows this basis to the owner.
 *
 * Per DELIVERED order:
 *   company profit = vendor commission + customer delivery fee − rider pay
 *   vendor commission by category, POORI dar (launch aadha hata diya):
 *   Kirana 7%, Sabzi 8%, General Store 8%, Dawakhana 10%, Bakery 10%,
 *   Electronics 8%, Anya 8% of subtotalPaise
 *   customer delivery fee (customer app DeliveryPolicy): 0-3 km ₹30,
 *   3-5 km ₹40, 5-8 km ₹60; ₹99 se chhota order +₹10; ₹499+ aadhi;
 *   ₹699+ 5 km ke andar muft, 5-8 km ₹30. Minimum order nahi hai.
 *   rider pay = ₹25 base (covers first 3 km) + ₹8 per km beyond 3 km
 * Sanity (₹300 kirana, 2 km): commission ₹21 + fee ₹30 − rider ₹25 = +₹26.
 */
object ProfitModel {
    /** Launch aadha commission hata diya (Rohit 2026-12-18) — poori dar. */
    const val COMMISSION_LAUNCH_HALF: Boolean = false

    /** Category ke hisaab se commission percent (poori dar). */
    fun commissionPercent(category: String?): Double {
        val base = when (category?.trim()?.lowercase()) {
            "grocery", "kirana" -> 7.0
            "vegetables", "vegetable", "sabzi" -> 8.0
            "general store" -> 8.0
            "pharmacy", "dawai", "dawakhana" -> 10.0
            "bakery" -> 10.0
            "electronics", "electronic", "eloctronic" -> 8.0
            else -> 8.0
        }
        return if (COMMISSION_LAUNCH_HALF) base / 2 else base
    }

    /** Dar dikhane ke liye saaf text, jaise "7%" ya "10%". */
    fun commissionPercentLabel(category: String?): String {
        val pct = commissionPercent(category)
        return if (pct % 1.0 == 0.0) "${pct.toLong()}%" else "$pct%"
    }

    /** Rider base pay per delivery, in paise (₹25). */
    const val RIDER_BASE_PAISE: Long = 2500L

    /** Kilometres covered by the rider base pay. */
    const val RIDER_BASE_COVERS_KM: Double = 3.0

    /** Rider pay per extra km beyond the base, in paise (₹8). */
    const val RIDER_PER_EXTRA_KM_PAISE: Long = 800L

    fun commissionPaise(subtotalPaise: Long, category: String? = null): Long =
        (subtotalPaise * commissionPercent(category) / 100.0).roundToLong()

    /** Rider pay for one delivery; unknown distance -> flat base. */
    fun riderPayPaise(distanceKm: Double?): Long {
        if (distanceKm == null || distanceKm.isNaN() || distanceKm <= RIDER_BASE_COVERS_KM) {
            return RIDER_BASE_PAISE
        }
        return RIDER_BASE_PAISE +
            ((distanceKm - RIDER_BASE_COVERS_KM) * RIDER_PER_EXTRA_KM_PAISE).roundToLong()
    }

    /** Straight-line distance in km (same formula as the customer app). */
    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val earthKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return earthKm * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    /**
     * Delivery distance for rider pay: the customer app's computed
     * deliveryDistanceKm first (only when a real positive number —
     * legacy orders can carry 0.0, which is NOT a distance; same rule
     * as the rider app), else Haversine shop -> delivery point, else
     * null (flat base pay).
     */
    fun distanceKm(order: AdminOrder, shop: AdminShop?): Double? {
        order.deliveryDistanceKm?.takeIf { !it.isNaN() && it > 0 }?.let { return it }
        val sLat = shop?.shopLat
        val sLng = shop?.shopLng
        val dLat = order.deliveryLat
        val dLng = order.deliveryLng
        if (validCoord(sLat, sLng) && validCoord(dLat, dLng)) {
            val km = haversineKm(sLat!!, sLng!!, dLat!!, dLng!!)
            if (km > 0) return km
        }
        return null
    }

    private fun validCoord(lat: Double?, lng: Double?): Boolean =
        lat != null && lng != null && !lat.isNaN() && !lng.isNaN() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)

    fun riderPayPaise(order: AdminOrder, shop: AdminShop?): Long =
        riderPayPaise(distanceKm(order, shop))

    /** Company profit for one order (meaningful for DELIVERED orders). */
    fun profitPaise(order: AdminOrder, shop: AdminShop?): Long =
        commissionPaise(order.subtotalPaise, shop?.category) + order.deliveryFeePaise -
            riderPayPaise(order, shop)
}

/** हिसाब period filter. Delivery time = updatedAt (nothing writes an
 *  order after DELIVERED, so updatedAt IS the delivery time). */
enum class HisaabPeriod(val labelHi: String) {
    TODAY("आज"),
    THIS_MONTH("इस महीने"),
    ALL("कुल")
}

/** Aggregated हिसाब for one period. All amounts in paise. */
data class HisaabSummary(
    val deliveredOrders: Int = 0,
    /** बिक्री — delivered subtotal sum. */
    val salesPaise: Long = 0,
    val commissionPaise: Long = 0,
    val deliveryFeePaise: Long = 0,
    /** राइडर को देना — rider pay sum. */
    val riderPayPaise: Long = 0,
    /** शुद्ध फायदा = commission + delivery fee − rider pay. */
    val profitPaise: Long = 0
)

data class ShopHisaab(
    val shopId: String,
    val shopName: String,
    val deliveredOrders: Int,
    val salesPaise: Long,
    val commissionPaise: Long
) {
    /** दुकान को देना है = subtotal − commission. */
    val payableToShopPaise: Long get() = salesPaise - commissionPaise
}

data class RiderHisaab(
    val riderId: String,
    val riderName: String,
    val deliveries: Int,
    /** कमाई — rider pay sum. */
    val earningsPaise: Long,
    /** Cash the rider collected from customers (totalPaise sum, COD). */
    val cashCollectedPaise: Long
) {
    /** कैश जमा करना है = collected − his pay (he keeps his pay). */
    val cashToDepositPaise: Long get() = cashCollectedPaise - earningsPaise
}

object Hisaab {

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

    /** Local midnight on the 1st of the month containing [nowMs]. */
    fun startOfMonthMs(nowMs: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = nowMs
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun periodStartMs(period: HisaabPeriod, nowMs: Long): Long = when (period) {
        HisaabPeriod.TODAY -> startOfDayMs(nowMs)
        HisaabPeriod.THIS_MONTH -> startOfMonthMs(nowMs)
        HisaabPeriod.ALL -> Long.MIN_VALUE
    }

    /** DELIVERED orders in [period] — only these count toward profit. */
    fun deliveredInPeriod(
        orders: List<AdminOrder>,
        period: HisaabPeriod,
        nowMs: Long
    ): List<AdminOrder> {
        val from = periodStartMs(period, nowMs)
        return orders.filter {
            it.orderStatus == OrderStatus.DELIVERED && it.updatedAt >= from
        }
    }

    fun summary(
        orders: List<AdminOrder>,
        shopsById: Map<String, AdminShop>,
        period: HisaabPeriod,
        nowMs: Long
    ): HisaabSummary {
        val delivered = deliveredInPeriod(orders, period, nowMs)
        var sales = 0L
        var commission = 0L
        var fees = 0L
        var riderPay = 0L
        for (order in delivered) {
            sales += order.subtotalPaise
            commission += ProfitModel.commissionPaise(order.subtotalPaise, shopsById[order.shopId]?.category)
            fees += order.deliveryFeePaise
            riderPay += ProfitModel.riderPayPaise(order, shopsById[order.shopId])
        }
        return HisaabSummary(
            deliveredOrders = delivered.size,
            salesPaise = sales,
            commissionPaise = commission,
            deliveryFeePaise = fees,
            riderPayPaise = riderPay,
            profitPaise = commission + fees - riderPay
        )
    }

    /** दुकानवार हिसाब for [period], biggest sales first. */
    fun perShop(
        orders: List<AdminOrder>,
        period: HisaabPeriod,
        nowMs: Long,
        shopsById: Map<String, AdminShop> = emptyMap()
    ): List<ShopHisaab> =
        deliveredInPeriod(orders, period, nowMs)
            .groupBy { it.shopId }
            .map { (shopId, shopOrders) ->
                ShopHisaab(
                    shopId = shopId,
                    shopName = shopOrders.first().shopName,
                    deliveredOrders = shopOrders.size,
                    salesPaise = shopOrders.sumOf { it.subtotalPaise },
                    commissionPaise = shopOrders.sumOf {
                        ProfitModel.commissionPaise(it.subtotalPaise, shopsById[shopId]?.category)
                    }
                )
            }
            .sortedByDescending { it.salesPaise }

    /** राइडरवार हिसाब for [period], most deliveries first. */
    fun perRider(
        orders: List<AdminOrder>,
        shopsById: Map<String, AdminShop>,
        period: HisaabPeriod,
        nowMs: Long
    ): List<RiderHisaab> =
        deliveredInPeriod(orders, period, nowMs)
            .filter { it.hasRider }
            .groupBy { it.riderId }
            .map { (riderId, riderOrders) ->
                RiderHisaab(
                    riderId = riderId,
                    riderName = riderOrders.first().riderName.ifBlank { "राइडर" },
                    deliveries = riderOrders.size,
                    earningsPaise = riderOrders.sumOf {
                        ProfitModel.riderPayPaise(it, shopsById[it.shopId])
                    },
                    cashCollectedPaise = riderOrders.sumOf { it.totalPaise }
                )
            }
            .sortedByDescending { it.deliveries }

    /** संभावित फायदा — profit if every currently-active order delivers. */
    fun potentialProfitPaise(
        orders: List<AdminOrder>,
        shopsById: Map<String, AdminShop>
    ): Long = orders
        .filter { it.orderStatus.isActive }
        .sumOf { ProfitModel.profitPaise(it, shopsById[it.shopId]) }

    /** Never-negative display helper for counts derived from money. */
    fun atLeastZero(value: Long): Long = max(0L, value)
}
