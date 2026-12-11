package com.aistudio.govinto.admin.data

/**
 * Pure dashboard aggregation — everything the one-screen dashboard shows,
 * derived from the three live lists (shops, riders, orders). Kept free of
 * Android/Firestore types so it is unit-testable on the JVM.
 */
object AdminLogic {

    /** Orders created today (any status) — "आज के ऑर्डर" KPI. */
    fun ordersCreatedToday(orders: List<AdminOrder>, nowMs: Long): List<AdminOrder> {
        val from = Hisaab.startOfDayMs(nowMs)
        return orders.filter { it.createdAt >= from }
    }

    /** आज की बिक्री — totalPaise sum of today's DELIVERED orders. */
    fun salesTodayPaise(orders: List<AdminOrder>, nowMs: Long): Long =
        Hisaab.deliveredInPeriod(orders, HisaabPeriod.TODAY, nowMs)
            .sumOf { it.totalPaise }

    /** Count per status among today's orders (status chips row). */
    fun statusCountsToday(
        orders: List<AdminOrder>,
        nowMs: Long
    ): Map<OrderStatus, Int> =
        ordersCreatedToday(orders, nowMs)
            .groupingBy { it.orderStatus }
            .eachCount()

    /** Active orders, newest first (live orders section). */
    fun activeOrders(orders: List<AdminOrder>): List<AdminOrder> =
        orders.filter { it.orderStatus.isActive }
            .sortedByDescending { it.createdAt }

    /** All orders, newest first (orders list). */
    fun ordersNewestFirst(orders: List<AdminOrder>): List<AdminOrder> =
        orders.sortedByDescending { it.createdAt }

    fun openShops(shops: List<AdminShop>): List<AdminShop> =
        shops.filter { it.isOpen }

    /** Shops sorted open-first, then by name (dashboard + list). */
    fun shopsOpenFirst(shops: List<AdminShop>): List<AdminShop> =
        shops.sortedWith(
            compareByDescending<AdminShop> { it.isOpen }
                .thenBy { it.displayName.lowercase() }
        )

    /** Today's order count per shopId (dashboard shop rows). */
    fun todayOrderCountByShop(
        orders: List<AdminOrder>,
        nowMs: Long
    ): Map<String, Int> =
        ordersCreatedToday(orders, nowMs).groupingBy { it.shopId }.eachCount()

    /** Riders waiting for approval (approved != true). */
    fun pendingRiders(riders: List<AdminRider>): List<AdminRider> =
        riders.filter { !it.approved }
            .sortedByDescending { it.createdAt }

    /** Orders a rider currently holds (accepted PACKED + OUT_FOR_DELIVERY). */
    fun riderActiveOrders(orders: List<AdminOrder>, riderId: String): List<AdminOrder> =
        orders.filter {
            it.riderId == riderId &&
                (it.orderStatus == OrderStatus.PACKED ||
                    it.orderStatus == OrderStatus.OUT_FOR_DELIVERY)
        }.sortedByDescending { it.createdAt }

    /**
     * Live state of one rider: approval pending wins, then on-ride
     * (holds an accepted PACKED or OUT_FOR_DELIVERY order), then the
     * rider's own online switch.
     */
    fun riderLiveState(rider: AdminRider, orders: List<AdminOrder>): RiderLiveState = when {
        !rider.approved -> RiderLiveState.PENDING
        riderActiveOrders(orders, rider.uid).isNotEmpty() -> RiderLiveState.ON_RIDE
        rider.isOnline -> RiderLiveState.ONLINE
        else -> RiderLiveState.OFFLINE
    }

    /** Riders sorted: on-ride, online, offline, pending last. */
    fun ridersByLiveState(
        riders: List<AdminRider>,
        orders: List<AdminOrder>
    ): List<AdminRider> {
        fun rank(state: RiderLiveState): Int = when (state) {
            RiderLiveState.ON_RIDE -> 0
            RiderLiveState.ONLINE -> 1
            RiderLiveState.OFFLINE -> 2
            RiderLiveState.PENDING -> 3
        }
        return riders.sortedWith(
            compareBy<AdminRider> { rank(riderLiveState(it, orders)) }
                .thenBy { it.displayName.lowercase() }
        )
    }

    fun onlineRiderCount(riders: List<AdminRider>): Int =
        riders.count { it.approved && it.isOnline }

    fun onRideRiderCount(riders: List<AdminRider>, orders: List<AdminOrder>): Int =
        riders.count { riderLiveState(it, orders) == RiderLiveState.ON_RIDE }

    /** Delivered count + earnings estimate for one rider (detail screen). */
    fun riderDeliveredCount(orders: List<AdminOrder>, riderId: String): Int =
        orders.count { it.riderId == riderId && it.orderStatus == OrderStatus.DELIVERED }

    fun riderEarningsPaise(
        orders: List<AdminOrder>,
        shopsById: Map<String, AdminShop>,
        riderId: String
    ): Long = orders
        .filter { it.riderId == riderId && it.orderStatus == OrderStatus.DELIVERED }
        .sumOf { ProfitModel.riderPayPaise(it, shopsById[it.shopId]) }

    /** Admin may cancel ONLY PLACED/ACCEPTED — PACKED never (Rohit). */
    fun canAdminCancel(order: AdminOrder): Boolean =
        order.orderStatus == OrderStatus.PLACED ||
            order.orderStatus == OrderStatus.ACCEPTED

    /** Restock quantities per productId for a cancelled order. */
    fun restockQuantities(items: List<OrderItem>): Map<String, Int> =
        items.filter { it.productId.isNotBlank() && it.quantity > 0 }
            .groupingBy { it.productId }
            .fold(0) { acc, item -> acc + item.quantity }
}
