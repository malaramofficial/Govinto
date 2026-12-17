package com.aistudio.govinto.admin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.govinto.admin.data.AdminLogic
import com.aistudio.govinto.admin.data.AdminOrder
import com.aistudio.govinto.admin.data.AdminRider
import com.aistudio.govinto.admin.data.AdminShop
import com.aistudio.govinto.admin.data.Hisaab
import com.aistudio.govinto.admin.data.HisaabPeriod
import com.aistudio.govinto.admin.data.OrderStatus
import com.aistudio.govinto.admin.data.PriceFormat
import com.aistudio.govinto.admin.data.ProfitModel
import com.aistudio.govinto.admin.ui.theme.BrandBlue
import com.aistudio.govinto.admin.ui.theme.DarkNavy
import com.aistudio.govinto.admin.ui.theme.NewOrderRed
import com.aistudio.govinto.admin.ui.theme.SuccessGreen

// ------------------------------------------------------------------ Shops

@Composable
fun ShopsListScreen(
    state: AdminUiState,
    onBack: () -> Unit,
    onOpenShop: (String) -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val shops = AdminLogic.shopsOpenFirst(state.shops.items)
    val todayCounts = AdminLogic.todayOrderCountByShop(state.orders.items, nowMs)
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = "दुकानें",
            subtitle = "${shops.count { it.isOpen }} खुली • ${shops.count { !it.isOpen }} बंद",
            onBack = onBack
        )
        state.shops.error?.let { ErrorLine("  दुकानें नहीं आ रहीं: $it") }
        if (shops.isEmpty() && state.shops.loaded) {
            EmptyLine("  अभी कोई दुकान नहीं है")
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(shops, key = { it.cloudId }) { shop ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenShop(shop.cloudId) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Dot(
                            if (shop.isOpen) SuccessGreen
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            11
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                shop.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkNavy
                            )
                            Text(
                                listOf(shop.ownerName, shop.area, categoryLabelHi(shop.category))
                                    .filter { it.isNotBlank() }.joinToString(" • "),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            SmallChip(
                                if (shop.isOpen) "खुली" else "बंद",
                                if (shop.isOpen) SuccessGreen else NewOrderRed
                            )
                            Text(
                                "आज ${todayCounts[shop.cloudId] ?: 0} ऑर्डर",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShopDetailScreen(
    state: AdminUiState,
    shopId: String,
    viewModel: AdminViewModel,
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit
) {
    val shop = state.shops.items.firstOrNull { it.cloudId == shopId }
    LaunchedEffect(shopId) { viewModel.loadProductCount(shopId) }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = shop?.displayName ?: "दुकान",
            subtitle = shop?.let { if (it.isOpen) "खुली है" else "बंद है" } ?: "",
            onBack = onBack
        )
        if (shop == null) {
            EmptyLine("  दुकान नहीं मिली — शायद हटा दी गई है")
            return@Column
        }
        val nowMs = System.currentTimeMillis()
        val shopOrders = state.orders.items.filter { it.shopId == shopId }
        val todayShopOrders = shopOrders.filter { it.createdAt >= Hisaab.startOfDayMs(nowMs) }
        val todayDelivered = shopOrders.filter {
            it.orderStatus == OrderStatus.DELIVERED &&
                it.updatedAt >= Hisaab.startOfDayMs(nowMs)
        }
        val busy = state.busyId == shop.cloudId

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Force open/close
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (shop.isOpen) "दुकान खुली है" else "दुकान बंद है",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (shop.isOpen) SuccessGreen else NewOrderRed
                        )
                        Text(
                            "Admin यहाँ से दुकान जबरन खोल/बंद कर सकता है",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Switch(
                            checked = shop.isOpen,
                            onCheckedChange = { viewModel.setShopOpen(shop, it) }
                        )
                    }
                }
            }

            DetailCard(title = "दुकान की जानकारी") {
                InfoRow("मालिक", shop.ownerName)
                InfoRow("मोबाइल", shop.phone)
                InfoRow("इलाका", shop.area)
                InfoRow("पता", shop.address)
                InfoRow("कैटेगरी", categoryLabelHi(shop.category))
                InfoRow("डिलीवरी दायरा", "${shop.deliveryRadiusKm} km")
                InfoRow(
                    "प्रोडक्ट",
                    state.productCounts[shopId]?.toString() ?: "—"
                )
            }

            DetailCard(title = "आज का हाल") {
                InfoRow("आज के ऑर्डर", todayShopOrders.size.toString())
                InfoRow("आज डिलीवर", todayDelivered.size.toString())
                InfoRow(
                    "आज की बिक्री",
                    PriceFormat.formatPaise(todayDelivered.sumOf { it.subtotalPaise })
                )
                InfoRow(
                    "कुल ऑर्डर (अब तक)",
                    shopOrders.size.toString()
                )
            }

            Text(
                "इस दुकान के हाल के ऑर्डर",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = DarkNavy
            )
            val recent = AdminLogic.ordersNewestFirst(shopOrders).take(10)
            if (recent.isEmpty()) EmptyLine("अभी कोई ऑर्डर नहीं")
            recent.forEach { order -> OrderRow(order) { onOpenOrder(order.cloudId) } }
        }
    }
}

// ----------------------------------------------------------------- Riders

@Composable
fun RidersListScreen(
    state: AdminUiState,
    onBack: () -> Unit,
    onOpenRider: (String) -> Unit
) {
    val riders = AdminLogic.ridersByLiveState(state.riders.items, state.orders.items)
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = "राइडर",
            subtitle = "${AdminLogic.onRideRiderCount(riders, state.orders.items)} राइड पर • " +
                "${AdminLogic.onlineRiderCount(riders)} ऑनलाइन • " +
                "${AdminLogic.pendingRiders(riders).size} pending",
            onBack = onBack
        )
        state.riders.error?.let { ErrorLine("  राइडर नहीं आ रहे: $it") }
        if (riders.isEmpty() && state.riders.loaded) {
            EmptyLine("  अभी कोई राइडर नहीं है")
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(riders, key = { it.uid }) { rider ->
                RiderCard(rider, state) { onOpenRider(rider.uid) }
            }
        }
    }
}

@Composable
private fun RiderCard(rider: AdminRider, state: AdminUiState, onClick: () -> Unit) {
    val liveState = AdminLogic.riderLiveState(rider, state.orders.items)
    val active = AdminLogic.riderActiveOrders(state.orders.items, rider.uid)
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Dot(riderStateColor(liveState), 11)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    rider.displayName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkNavy
                )
                Text(
                    when {
                        active.isNotEmpty() ->
                            "${active.size} ऑर्डर हाथ में • ${active.first().shopName}"
                        rider.phone.isNotBlank() -> rider.phone
                        else -> "मोबाइल नहीं जोड़ा"
                    },
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
            SmallChip(liveState.labelHi, riderStateColor(liveState))
        }
    }
}

@Composable
fun RiderDetailScreen(
    state: AdminUiState,
    riderId: String,
    viewModel: AdminViewModel,
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit
) {
    val rider = state.riders.items.firstOrNull { it.uid == riderId }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = rider?.displayName ?: "राइडर",
            subtitle = rider?.let {
                AdminLogic.riderLiveState(it, state.orders.items).labelHi
            } ?: "",
            onBack = onBack
        )
        if (rider == null) {
            EmptyLine("  राइडर नहीं मिला")
            return@Column
        }
        val shopsById = state.shops.items.associateBy { it.cloudId }
        val active = AdminLogic.riderActiveOrders(state.orders.items, riderId)
        val busy = state.busyId == rider.uid

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Approval toggle
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (rider.approved) "Approved राइडर" else "Approval बाकी है",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (rider.approved) SuccessGreen else NewOrderRed
                        )
                        Text(
                            if (rider.approved) {
                                "ये राइडर ऑर्डर देख और accept कर सकता है"
                            } else {
                                "Approve किए बिना इसे कोई ऑर्डर नहीं दिखेगा"
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        )
                    }
                    if (busy) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Switch(
                            checked = rider.approved,
                            onCheckedChange = { viewModel.setRiderApproved(rider, it) }
                        )
                    }
                }
            }

            DetailCard(title = "राइडर की जानकारी") {
                InfoRow("नाम", rider.name)
                InfoRow("मोबाइल", rider.phone)
                InfoRow("ईमेल", rider.email)
                InfoRow("ऑनलाइन", if (rider.isOnline) "हाँ" else "नहीं")
                InfoRow("जुड़ा", formatDateTime(rider.createdAt))
            }

            DetailCard(title = "कमाई (अब तक)") {
                InfoRow(
                    "डिलीवर किए ऑर्डर",
                    AdminLogic.riderDeliveredCount(state.orders.items, riderId).toString()
                )
                InfoRow(
                    "कमाई (अनुमान)",
                    PriceFormat.formatPaise(
                        AdminLogic.riderEarningsPaise(state.orders.items, shopsById, riderId)
                    )
                )
            }

            Text(
                "हाथ में ऑर्डर (${active.size})",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = DarkNavy
            )
            if (active.isEmpty()) EmptyLine("अभी कोई ऑर्डर हाथ में नहीं है")
            active.forEach { order -> OrderRow(order) { onOpenOrder(order.cloudId) } }
        }
    }
}

@Composable
fun ApprovalsScreen(
    state: AdminUiState,
    viewModel: AdminViewModel,
    onBack: () -> Unit,
    onOpenRider: (String) -> Unit
) {
    val pending = AdminLogic.pendingRiders(state.riders.items)
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = "Rider Approval",
            subtitle = "${pending.size} राइडर approval के इंतज़ार में",
            onBack = onBack
        )
        if (pending.isEmpty()) {
            EmptyLine("  कोई approval बाकी नहीं है — सब approve हैं ✓")
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(pending, key = { it.uid }) { rider ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenRider(rider.uid) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    rider.displayName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkNavy
                                )
                                Text(
                                    listOf(rider.phone, rider.email)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                        .ifBlank { "मोबाइल/ईमेल नहीं है" },
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                        .copy(alpha = 0.55f)
                                )
                                Text(
                                    "जुड़ा: ${formatDateTime(rider.createdAt)}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                        .copy(alpha = 0.55f)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (state.busyId == rider.uid) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.setRiderApproved(rider, true) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SuccessGreen
                                    )
                                ) { Text("Approve करें") }
                                OutlinedButton(
                                    onClick = { viewModel.setRiderApproved(rider, false) },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Reject") }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------- Orders

@Composable
fun OrdersListScreen(
    state: AdminUiState,
    onBack: () -> Unit,
    onOpenOrder: (String) -> Unit
) {
    var filter by remember { mutableStateOf<OrderStatus?>(null) }
    val all = AdminLogic.ordersNewestFirst(state.orders.items)
    val shown = if (filter == null) all else all.filter { it.orderStatus == filter }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = "ऑर्डर",
            subtitle = "कुल ${all.size} • चल रहे ${all.count { it.orderStatus.isActive }}",
            onBack = onBack
        )
        // Filter chips: सब + हर status
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FilterChip("सब", filter == null) { filter = null }
            OrderStatus.entries.forEach { status ->
                FilterChip(status.labelHi, filter == status) { filter = status }
            }
        }
        state.orders.error?.let { ErrorLine("  ऑर्डर नहीं आ रहे: $it") }
        if (shown.isEmpty() && state.orders.loaded) {
            EmptyLine("  इस हालत में कोई ऑर्डर नहीं है")
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(shown, key = { it.cloudId }) { order ->
                OrderRow(order) { onOpenOrder(order.cloudId) }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) BrandBlue else MaterialTheme.colorScheme.surface)
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else DarkNavy,
            maxLines = 1
        )
    }
}

@Composable
fun OrderRow(order: AdminOrder, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${order.shopName} • ${order.customerName.ifBlank { "ग्राहक" }}",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkNavy,
                    maxLines = 1
                )
                Text(
                    buildString {
                        append(formatDateTime(order.createdAt))
                        append(" • ${order.itemCount} आइटम")
                        if (order.hasRider) append(" • ${order.riderName.ifBlank { "राइडर" }}")
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    PriceFormat.formatPaise(order.totalPaise),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DarkNavy
                )
                StatusChip(order.orderStatus)
            }
        }
    }
}

@Composable
fun OrderDetailScreen(
    state: AdminUiState,
    orderId: String,
    viewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val order = state.orders.items.firstOrNull { it.cloudId == orderId }
    var confirmCancel by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = "ऑर्डर विवरण",
            subtitle = order?.let { "${it.shopName} • ${formatDateTime(it.createdAt)}" } ?: "",
            onBack = onBack
        )
        if (order == null) {
            EmptyLine("  ऑर्डर नहीं मिला")
            return@Column
        }
        val shop = state.shops.items.firstOrNull { it.cloudId == order.shopId }
        val busy = state.busyId == order.cloudId

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(order.orderStatus)
                Spacer(Modifier.width(8.dp))
                Text(
                    PriceFormat.formatPaise(order.totalPaise),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DarkNavy
                )
                Spacer(Modifier.weight(1f))
                if (order.isCod) SmallChip("COD — कैश", BrandBlue)
            }

            // Status timeline
            DetailCard(title = "ऑर्डर की यात्रा") {
                val steps = listOf(
                    OrderStatus.PLACED, OrderStatus.ACCEPTED, OrderStatus.PACKED,
                    OrderStatus.OUT_FOR_DELIVERY, OrderStatus.DELIVERED
                )
                if (order.orderStatus == OrderStatus.CANCELLED) {
                    Text(
                        "ये ऑर्डर कैंसल हो गया था" +
                            if (order.stockRestoredAt > 0) " • stock वापस बढ़ गया ✓" else "",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NewOrderRed
                    )
                } else {
                    val reached = steps.indexOf(order.orderStatus)
                    steps.forEachIndexed { index, step ->
                        Row(
                            modifier = Modifier.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Dot(
                                if (index <= reached) SuccessGreen
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                9
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                step.labelHi,
                                fontSize = 12.5.sp,
                                fontWeight = if (index == reached) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Normal
                                },
                                color = if (index <= reached) DarkNavy
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
                InfoRow("ऑर्डर समय", formatDateTime(order.createdAt))
                InfoRow("आखिरी बदलाव", formatDateTime(order.updatedAt))
            }

            DetailCard(title = "आइटम (${order.itemCount})") {
                order.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "${item.displayName} × ${item.quantity}" +
                                if (item.unit.isNotBlank()) " ${item.unit}" else "",
                            fontSize = 12.5.sp,
                            color = DarkNavy,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            PriceFormat.formatPaise(item.totalPaise),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkNavy
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                InfoRow("सबटोटल", PriceFormat.formatPaise(order.subtotalPaise))
                InfoRow("डिलीवरी फीस", PriceFormat.formatPaise(order.deliveryFeePaise))
                InfoRow("कुल", PriceFormat.formatPaise(order.totalPaise))
                // Full breakup so the fayda visibly reconciles with the
                // rider app's kamayi for the same order:
                // fayda = commission + delivery fee − rider pay.
                InfoRow(
                    "कमीशन (${ProfitModel.COMMISSION_PERCENT}%)",
                    PriceFormat.formatPaise(ProfitModel.commissionPaise(order.subtotalPaise))
                )
                InfoRow(
                    "राइडर को देना",
                    PriceFormat.formatPaise(ProfitModel.riderPayPaise(order, shop))
                )
                InfoRow(
                    "कंपनी फायदा (डिलीवर होने पर)",
                    PriceFormat.formatPaise(ProfitModel.profitPaise(order, shop))
                )
            }

            DetailCard(title = "ग्राहक और दुकान") {
                InfoRow("ग्राहक", order.customerName)
                InfoRow("ग्राहक मोबाइल", order.customerPhone)
                InfoRow("पता", order.deliveryAddress)
                InfoRow("दुकान", order.shopName)
                InfoRow("दुकान मोबाइल", shop?.phone ?: "")
                InfoRow(
                    "राइडर",
                    if (order.hasRider) order.riderName.ifBlank { "राइडर" } else "अभी कोई नहीं"
                )
                ProfitModel.distanceKm(order, shop)?.let {
                    InfoRow("दूरी", String.format("%.1f km", it))
                }
            }

            DetailCard(title = "OTP (सिर्फ Admin)") {
                InfoRow("Pickup OTP", order.pickupOtp)
                InfoRow("Delivery OTP", order.deliveryOtp)
            }

            // Nakli/mazaak order: ek tap me customer block/unblock.
            // ID + mobile dono band hote hain, nayi ID se bhi order nahi.
            val customerBlocked = order.customerPhone.filter { it.isDigit() }
                .takeLast(10) in state.blockedPhones.items
            DetailCard(title = "ग्राहक block") {
                if (customerBlocked) {
                    Text(
                        "🚫 ये ग्राहक block है — order नहीं कर सकता",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = NewOrderRed
                    )
                } else {
                    Text(
                        "मज़ाक/नकली ऑर्डर हो तो ग्राहक को block करें — ID और मोबाइल दोनों बंद होंगे",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                } else if (customerBlocked) {
                    Button(
                        onClick = { viewModel.setCustomerBlocked(order, false) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                    ) {
                        Text("ग्राहक को unblock करें")
                    }
                } else {
                    Button(
                        onClick = { confirmBlock = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NewOrderRed)
                    ) {
                        Text("🚫 ग्राहक को block करें")
                    }
                }
            }

            if (AdminLogic.canAdminCancel(order)) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                } else {
                    Button(
                        onClick = { confirmCancel = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NewOrderRed)
                    ) {
                        Text("ऑर्डर कैंसल करें (stock वापस बढ़ेगा)")
                    }
                }
            } else if (order.orderStatus == OrderStatus.PACKED) {
                Text(
                    "Packed ऑर्डर कैंसल नहीं हो सकता",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
            }
        }
    }

    if (confirmBlock && order != null) {
        AlertDialog(
            onDismissRequest = { confirmBlock = false },
            title = { Text("ग्राहक को block करें?") },
            text = {
                Text(
                    "${order.customerName} (${order.customerPhone}) की ID और मोबाइल " +
                        "दोनों बंद हो जाएंगे। नई ID बनाकर भी इस मोबाइल से ऑर्डर नहीं होगा। " +
                        "बाद में unblock भी कर सकते हैं।"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmBlock = false
                    viewModel.setCustomerBlocked(order, true)
                }) { Text("हाँ, block करें", color = NewOrderRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmBlock = false }) { Text("नहीं") }
            }
        )
    }

    if (confirmCancel && order != null) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("ऑर्डर कैंसल करें?") },
            text = {
                Text(
                    "${order.shopName} का ${PriceFormat.formatPaise(order.totalPaise)} " +
                        "वाला ऑर्डर कैंसल हो जाएगा और stock वापस बढ़ जाएगा।"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    viewModel.cancelOrder(order)
                }) { Text("हाँ, कैंसल करें", color = NewOrderRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) { Text("नहीं") }
            }
        )
    }
}

@Composable
fun DetailCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = BrandBlue
            )
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}
