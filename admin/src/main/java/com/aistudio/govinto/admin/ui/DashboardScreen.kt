package com.aistudio.govinto.admin.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.govinto.admin.R
import com.aistudio.govinto.admin.data.AdminLogic
import com.aistudio.govinto.admin.data.Hisaab
import com.aistudio.govinto.admin.data.HisaabPeriod
import com.aistudio.govinto.admin.data.OrderStatus
import com.aistudio.govinto.admin.data.PriceFormat
import com.aistudio.govinto.admin.ui.theme.BrandBlue
import com.aistudio.govinto.admin.ui.theme.DarkNavy
import com.aistudio.govinto.admin.ui.theme.SuccessGreen
import com.aistudio.govinto.admin.ui.theme.SwooshOrange
import com.aistudio.govinto.admin.ui.theme.SwooshOrangeLight

/**
 * The admin dashboard — EVERYTHING on ONE screen, NO scrolling.
 * Fixed header/KPI/hisaab/chips bands on top; shops, riders and live
 * orders share the remaining height by weight, each showing as many
 * mini rows as fit plus a "+X और" line. Tapping anything opens its
 * detail screen. All data is real-time (Firestore listeners).
 */
@Composable
fun DashboardScreen(
    state: AdminUiState,
    adminName: String,
    onOpenShops: () -> Unit,
    onOpenShop: (String) -> Unit,
    onOpenRiders: () -> Unit,
    onOpenRider: (String) -> Unit,
    onOpenApprovals: () -> Unit,
    onOpenOrders: () -> Unit,
    onOpenOrder: (String) -> Unit,
    onOpenHisaab: () -> Unit,
    onSignOut: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val shops = state.shops.items
    val riders = state.riders.items
    val orders = state.orders.items
    val shopsById = remember(shops) { shops.associateBy { it.cloudId } }

    val todayOrders = AdminLogic.ordersCreatedToday(orders, nowMs)
    val salesToday = AdminLogic.salesTodayPaise(orders, nowMs)
    val openShops = AdminLogic.openShops(shops)
    val onlineRiders = AdminLogic.onlineRiderCount(riders)
    val onRideRiders = AdminLogic.onRideRiderCount(riders, orders)
    val pending = AdminLogic.pendingRiders(riders)
    val statusCounts = AdminLogic.statusCountsToday(orders, nowMs)
    val hisaabToday = Hisaab.summary(orders, shopsById, HisaabPeriod.TODAY, nowMs)
    val hisaabAll = Hisaab.summary(orders, shopsById, HisaabPeriod.ALL, nowMs)
    val shopTodayCounts = AdminLogic.todayOrderCountByShop(orders, nowMs)
    val sortedShops = AdminLogic.shopsOpenFirst(shops)
    val sortedRiders = AdminLogic.ridersByLiveState(riders, orders)
    val liveOrders = AdminLogic.activeOrders(orders)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ---- Header ---------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(BrandBlue)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.govinto_logo),
                contentDescription = null,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.White)
                    .padding(2.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "GoVinto Admin",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${formatToday(nowMs)} • स्मार्ट खरीदारी, स्मार्ट जीवन",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 10.5.sp,
                    maxLines = 1
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(SuccessGreen, 8)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "LIVE",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (adminName.isNotBlank()) {
                    Text(
                        text = adminName,
                        color = Color.White.copy(alpha = 0.88f),
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                }
            }
            IconButton(onClick = onSignOut, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = "Logout",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // ---- KPI row --------------------------------------------------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KpiCard(
                icon = Icons.Filled.ReceiptLong,
                label = "आज के ऑर्डर",
                value = todayOrders.size.toString(),
                sub = "${liveOrders.size} चल रहे हैं",
                modifier = Modifier.weight(1f),
                onClick = onOpenOrders
            )
            KpiCard(
                icon = Icons.Filled.AccountBalanceWallet,
                label = "आज की बिक्री",
                value = PriceFormat.formatPaise(salesToday),
                sub = "${hisaabToday.deliveredOrders} डिलीवर",
                modifier = Modifier.weight(1f),
                onClick = onOpenHisaab
            )
            KpiCard(
                icon = Icons.Filled.Storefront,
                label = "खुली दुकानें",
                value = "${openShops.size}/${shops.size}",
                sub = if (shops.isEmpty()) "कोई दुकान नहीं" else "${shops.size - openShops.size} बंद",
                modifier = Modifier.weight(1f),
                onClick = onOpenShops
            )
            KpiCard(
                icon = Icons.Filled.DeliveryDining,
                label = "राइडर",
                value = "$onlineRiders ऑनलाइन",
                sub = "$onRideRiders राइड पर",
                modifier = Modifier.weight(1f),
                onClick = onOpenRiders
            )
        }

        // ---- हिसाब strip ----------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(DarkNavy)
                .clickable { onOpenHisaab() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBadge(Icons.Filled.AccountBalanceWallet, tint = SwooshOrange, background = Color.White.copy(alpha = 0.14f))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "हिसाब-किताब",
                    color = SwooshOrange,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "आज का फायदा ${PriceFormat.formatPaise(hisaabToday.profitPaise)}",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "कुल फायदा ${PriceFormat.formatPaise(hisaabAll.profitPaise)}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (state.customerCount >= 0) {
                        "ग्राहक: ${state.customerCount}"
                    } else {
                        "ग्राहक: —"
                    },
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 10.5.sp
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        // ---- Pending approvals strip ----------------------------------
        if (pending.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SwooshOrangeLight)
                    .clickable { onOpenApprovals() }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Dot(SwooshOrange, 10)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${pending.size} राइडर approval बाकी है — छूकर approve करें",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkNavy,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = DarkNavy,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // ---- Status chips (today) -------------------------------------
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            OrderStatus.entries.forEach { status ->
                val count = statusCounts[status] ?: 0
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { onOpenOrders() }
                        .padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Dot(statusColor(status), 7)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${status.labelHi} $count",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = DarkNavy,
                        maxLines = 1
                    )
                }
            }
        }

        // ---- Shops ----------------------------------------------------
        SectionCard(
            title = "दुकानें",
            countText = "${openShops.size} खुली • ${shops.size - openShops.size} बंद",
            onHeaderClick = onOpenShops,
            modifier = Modifier.weight(1f)
        ) {
            when {
                state.shops.error != null ->
                    ErrorLine("दुकानें नहीं आ रहीं: ${state.shops.error}")
                sortedShops.isEmpty() -> EmptyLine("अभी कोई दुकान नहीं है")
                else -> FitRows(items = sortedShops, rowHeightDp = 44, onOverflowClick = onOpenShops) { shop ->
                    MiniRow(
                        title = shop.displayName,
                        subtitle = listOf(shop.area, categoryLabelHi(shop.category))
                            .filter { it.isNotBlank() }.joinToString(" • "),
                        trailing = "आज ${shopTodayCounts[shop.cloudId] ?: 0} ऑर्डर",
                        dotColor = if (shop.isOpen) SuccessGreen
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                        onClick = { onOpenShop(shop.cloudId) }
                    )
                }
            }
        }

        // ---- Riders ---------------------------------------------------
        SectionCard(
            title = "राइडर",
            countText = "$onRideRiders राइड पर • $onlineRiders ऑनलाइन • ${pending.size} pending",
            onHeaderClick = onOpenRiders,
            modifier = Modifier.weight(1f)
        ) {
            when {
                state.riders.error != null ->
                    ErrorLine("राइडर नहीं आ रहे (rules redeploy बाकी?): ${state.riders.error}")
                sortedRiders.isEmpty() -> EmptyLine("अभी कोई राइडर नहीं है")
                else -> FitRows(items = sortedRiders, rowHeightDp = 44, onOverflowClick = onOpenRiders) { rider ->
                    val liveState = AdminLogic.riderLiveState(rider, orders)
                    val active = AdminLogic.riderActiveOrders(orders, rider.uid)
                    MiniRow(
                        title = rider.displayName,
                        subtitle = when {
                            active.isNotEmpty() ->
                                "${active.first().shopName} • ${PriceFormat.formatPaise(active.first().totalPaise)}"
                            rider.phone.isNotBlank() -> rider.phone
                            else -> ""
                        },
                        trailing = liveState.labelHi,
                        dotColor = riderStateColor(liveState),
                        onClick = { onOpenRider(rider.uid) }
                    )
                }
            }
        }

        // ---- Live orders ----------------------------------------------
        SectionCard(
            title = "चल रहे ऑर्डर",
            countText = "${liveOrders.size} active",
            onHeaderClick = onOpenOrders,
            modifier = Modifier.weight(1.15f)
        ) {
            when {
                state.orders.error != null ->
                    ErrorLine("ऑर्डर नहीं आ रहे (rules redeploy बाकी?): ${state.orders.error}")
                liveOrders.isEmpty() -> EmptyLine("अभी कोई चल रहा ऑर्डर नहीं है")
                else -> FitRows(items = liveOrders, rowHeightDp = 44, onOverflowClick = onOpenOrders) { order ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenOrder(order.cloudId) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${order.shopName} • ${order.customerName.ifBlank { "ग्राहक" }}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = buildString {
                                    append(formatTime(order.createdAt))
                                    append(" • ${order.itemCount} आइटम")
                                    if (order.hasRider) append(" • ${order.riderName.ifBlank { "राइडर" }}")
                                },
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = PriceFormat.formatPaise(order.totalPaise),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkNavy
                        )
                        Spacer(Modifier.width(7.dp))
                        StatusChip(order.orderStatus)
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    AdminCard(modifier = modifier, onClick = onClick) {
        Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)) {
            IconBadge(icon)
            Spacer(Modifier.height(7.dp))
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = BrandBlue,
                maxLines = 1
            )
            Text(
                text = value,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = DarkNavy,
                maxLines = 1
            )
            Text(
                text = sub,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                maxLines = 1
            )
        }
    }
}

/**
 * Shows as many rows as fit in the available height (no scrolling),
 * plus a "+X और" line when the rest is hidden.
 */
@Composable
private fun <T> FitRows(
    items: List<T>,
    rowHeightDp: Int,
    onOverflowClick: () -> Unit,
    row: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val fit = (maxHeight.value / rowHeightDp).toInt().coerceAtLeast(1)
        val visible = if (items.size <= fit) items else items.take((fit - 1).coerceAtLeast(0))
        Column {
            visible.forEach { row(it) }
            if (items.size > visible.size) {
                Spacer(Modifier.height(1.dp))
                OverflowRow(hiddenCount = items.size - visible.size, onClick = onOverflowClick)
            }
        }
    }
}
