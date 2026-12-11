package com.aistudio.govinto.rider.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aistudio.govinto.rider.data.OrderStatus
import com.aistudio.govinto.rider.data.PriceFormat
import com.aistudio.govinto.rider.data.RiderOrder
import com.aistudio.govinto.rider.data.RiderOrderLogic
import com.aistudio.govinto.rider.ui.theme.BrandBlue
import com.aistudio.govinto.rider.ui.theme.BrandBlueLight
import com.aistudio.govinto.rider.ui.theme.NewOrderRed
import com.aistudio.govinto.rider.ui.theme.SuccessGreen
import com.aistudio.govinto.rider.ui.theme.SwooshOrange

@Composable
fun RiderApp(
    viewModel: RiderViewModel = viewModel(),
    deepLinkOrderId: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val step by viewModel.authStep.collectAsState()
    val message by viewModel.message.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    Column(Modifier.fillMaxSize()) {
        BrandHeader()
        when (step) {
            AuthStep.LOGIN -> LoginScreen(viewModel)
            AuthStep.REGISTER_NAME -> RegisterScreen(viewModel)
            AuthStep.SIGNED_IN -> HomeScreen(viewModel, deepLinkOrderId, onDeepLinkConsumed)
        }
        if (isLoading) {
            Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        message?.let { text ->
            Text(
                text = text,
                modifier = Modifier.fillMaxWidth().padding(12.dp).clickable { viewModel.clearMessage() },
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun BrandHeader() {
    Row(
        Modifier.fillMaxWidth().background(BrandBlue).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).background(Color.White, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) { Text("G", color = BrandBlue, fontSize = 26.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("GoVinto Rider", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("स्मार्ट खरीदारी, स्मार्ट जीवन", color = Color.White, fontSize = 12.sp)
        }
    }
}

@Composable
private fun LoginScreen(viewModel: RiderViewModel) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Rider Login", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Apne Google account se login karein — OTP ki zaroorat nahi.")
        Button(
            onClick = {
                val activity = context as? Activity ?: return@Button
                viewModel.signInWithGoogle(activity)
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) { Text("Google se login karein") }
        Text(
            "Aapka naam Google account se liya jayega. Mobile number login me nahi milta — " +
                "use Profile se baad me jod sakte hain. Pehle login ke baad GoVinto team ka " +
                "approval chahiye — approval ke baad hi orders dikhenge.",
            fontSize = 13.sp
        )
    }
}

@Composable
private fun RegisterScreen(viewModel: RiderViewModel) {
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Apna naam daalein", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Ye naam dukaan aur customer ko dikhega.")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Naam") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { viewModel.registerName(name) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) { Text("Shuru karein") }
    }
}

private enum class HomeTab { AVAILABLE, MINE, EARNINGS, PROFILE }

@Composable
private fun HomeScreen(
    viewModel: RiderViewModel,
    deepLinkOrderId: String?,
    onDeepLinkConsumed: () -> Unit
) {
    var tab by remember { mutableStateOf(HomeTab.AVAILABLE) }
    var detailOrderId by remember { mutableStateOf<String?>(null) }
    val profile by viewModel.profile.collectAsState()
    val available by viewModel.availableOrders.collectAsState()
    val mine by viewModel.myOrders.collectAsState()
    val poolError by viewModel.poolError.collectAsState()
    val myOrdersError by viewModel.myOrdersError.collectAsState()
    val profileError by viewModel.profileError.collectAsState()

    // Notification tap: open that order's detail once it appears in a list.
    LaunchedEffect(deepLinkOrderId, available, mine) {
        val id = deepLinkOrderId ?: return@LaunchedEffect
        when {
            mine.any { it.cloudId == id } -> {
                tab = HomeTab.MINE
                detailOrderId = id
                onDeepLinkConsumed()
            }
            available.any { it.cloudId == id } -> {
                tab = HomeTab.AVAILABLE
                detailOrderId = id
                onDeepLinkConsumed()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Namaste, ${profile?.name ?: ""}",
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Text(if (profile?.isOnline == true) "Online" else "Offline")
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = profile?.isOnline == true,
                onCheckedChange = { viewModel.setOnline(it) }
            )
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                HomeTab.AVAILABLE -> when {
                    profile == null -> LoadingOrError(
                        error = profileError,
                        loadingText = "Profile load ho rahi hai…",
                        onRetry = { viewModel.retryProfile() }
                    )
                    profile?.approved != true -> PendingApprovalScreen(viewModel)
                    else -> Column(Modifier.fillMaxSize()) {
                        if (profile?.isOnline != true) {
                            InfoBanner(
                                "Aap Offline hain — naye order ke notification nahi aayenge. " +
                                    "List yahan dekh sakte hain; order lene ke liye Online karna behtar hai."
                            )
                        }
                        poolError?.let { ErrorBanner(it) { viewModel.retryPool() } }
                        OrderList(
                            orders = available,
                            emptyText = "Abhi koi naya order nahi hai.\nPACKED hote hi yahan dikhega.",
                            onOpen = { detailOrderId = it.cloudId }
                        )
                    }
                }
                HomeTab.MINE -> Column(Modifier.fillMaxSize()) {
                    myOrdersError?.let { ErrorBanner(it) { viewModel.retryMyOrders() } }
                    OrderList(
                        orders = mine,
                        emptyText = "Abhi aapne koi order nahi liya hai.",
                        onOpen = { detailOrderId = it.cloudId }
                    )
                }
                HomeTab.EARNINGS -> EarningsScreen(viewModel)
                HomeTab.PROFILE -> ProfileScreen(viewModel)
            }
        }
        Row(
            Modifier.fillMaxWidth().background(BrandBlueLight).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            TabButton("Naye Orders", tab == HomeTab.AVAILABLE) { tab = HomeTab.AVAILABLE }
            TabButton("Mere Orders", tab == HomeTab.MINE) { tab = HomeTab.MINE }
            TabButton("Kamayi", tab == HomeTab.EARNINGS) { tab = HomeTab.EARNINGS }
            TabButton("Profile", tab == HomeTab.PROFILE) { tab = HomeTab.PROFILE }
        }
    }

    // Live-bound detail: always the freshest copy from either list, so
    // status/OTP/buttons update while the dialog is open.
    detailOrderId?.let { id ->
        val live = mine.firstOrNull { it.cloudId == id }
            ?: available.firstOrNull { it.cloudId == id }
        if (live != null) {
            OrderDetailDialog(order = live, viewModel = viewModel, onClose = { detailOrderId = null })
        }
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun InfoBanner(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().background(BrandBlueLight).padding(12.dp),
        fontSize = 13.sp
    )
}

@Composable
private fun ErrorBanner(text: String, onRetry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFFFFEBEE)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, modifier = Modifier.weight(1f), fontSize = 13.sp, color = NewOrderRed)
        TextButton(onClick = onRetry) { Text("Phir try karein") }
    }
}

@Composable
private fun LoadingOrError(error: String?, loadingText: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        if (error == null) {
            CircularProgressIndicator()
            Text(loadingText, textAlign = TextAlign.Center)
        } else {
            Text(error, textAlign = TextAlign.Center, color = NewOrderRed)
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
            ) { Text("Phir try karein") }
        }
    }
}

/**
 * Shown until Rohit sets approved=true on riders/{uid} in the Firebase
 * console. The pool stays hidden; Profile/logout remain reachable.
 */
@Composable
private fun PendingApprovalScreen(viewModel: RiderViewModel) {
    val profile by viewModel.profile.collectAsState()
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Text("Approval pending hai", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "Namaste ${profile?.name ?: ""}! Aapki profile ban gayi hai. " +
                "GoVinto team ke approval ke baad hi naye orders dikhenge aur aap order le payenge.",
            textAlign = TextAlign.Center
        )
        Text(
            "Approval milte hi ye screen apne aap hat jayegi — app band karke kholne ki " +
                "zaroorat nahi. Tab tak Profile me apna mobile number jod dein, taaki team " +
                "aapko pehchan sake.",
            textAlign = TextAlign.Center, fontSize = 13.sp
        )
        OutlinedButton(onClick = { viewModel.retryProfile() }) { Text("Approval check karein") }
    }
}

@Composable
private fun OrderList(orders: List<RiderOrder>, emptyText: String, onOpen: (RiderOrder) -> Unit) {
    if (orders.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(emptyText, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        items(orders, key = { it.cloudId }) { order ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { onOpen(order) },
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(order.shopName, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(statusHindi(order.orderStatus), color = statusColor(order.orderStatus))
                    }
                    Text("${order.customerName} • ${order.itemCount} item")
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            PriceFormat.formatPaise(order.totalPaise),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        order.deliveryDistanceKm?.let { km ->
                            Text("${"%.1f".format(km)} km", fontSize = 13.sp)
                        }
                    }
                    if (order.isCod) {
                        Text(
                            "COD — customer se ${PriceFormat.formatPaise(order.totalPaise)} cash lena hai",
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SuccessGreen
                        )
                    }
                    if (order.deliveryAddress.isNotBlank()) {
                        Text(order.deliveryAddress, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderDetailDialog(order: RiderOrder, viewModel: RiderViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val profile by viewModel.profile.collectAsState()
    val actionInFlight by viewModel.actionInFlight.collectAsState()
    val otpVersion by viewModel.otpAttemptsVersion.collectAsState()
    var deliveryOtp by remember(order.cloudId) { mutableStateOf("") }
    var shopPhone by remember(order.cloudId) { mutableStateOf(order.shopPhone) }
    LaunchedEffect(order.cloudId) {
        if (shopPhone.isBlank()) shopPhone = viewModel.shopPhone(order)
    }
    val isMine = order.riderId.isNotBlank() && order.riderId == profile?.uid
    val otpLocked = remember(order.cloudId, otpVersion) { viewModel.otpLocked(order.cloudId) }
    val otpLeft = remember(order.cloudId, otpVersion) { viewModel.otpAttemptsLeft(order.cloudId) }

    fun call(number: String) {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(order.shopName) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("${order.customerName} • ${order.customerPhone}")
                if (order.deliveryAddress.isNotBlank()) Text("Pata: ${order.deliveryAddress}")
                Text("Status: ${statusHindi(order.orderStatus)}")
                for (item in order.items) {
                    Text("• ${item.nameHi.ifBlank { item.nameEn }} x ${item.quantity} — ${PriceFormat.formatPaise(item.totalPaise)}")
                }
                if (order.subtotalPaise > 0 || order.deliveryFeePaise > 0) {
                    Text("Samaan: ${PriceFormat.formatPaise(order.subtotalPaise)}")
                    Text("Delivery charge: ${PriceFormat.formatPaise(order.deliveryFeePaise)}")
                }
                Text("Kul: ${PriceFormat.formatPaise(order.totalPaise)}", fontWeight = FontWeight.Bold)
                when {
                    order.isCod -> Text(
                        "COD hai — customer se ${PriceFormat.formatPaise(order.totalPaise)} cash lena hai.",
                        fontWeight = FontWeight.Bold, color = SuccessGreen
                    )
                    order.paymentMethod.isNotBlank() ->
                        Text("Payment: ${order.paymentMethod} — kul ${PriceFormat.formatPaise(order.totalPaise)}")
                    else -> Text(
                        "Payment ki jaankari order me nahi hai — kul " +
                            "${PriceFormat.formatPaise(order.totalPaise)} customer se confirm karein."
                    )
                }
                order.deliveryDistanceKm?.let { km ->
                    Text("Doori (andaaz): ${"%.1f".format(km)} km")
                }
                val bonus = RiderOrderLogic.distanceBonusPaise(order.deliveryDistanceKm)
                Text(
                    if (bonus > 0) {
                        "Aapki kamayi (andaaz): ₹25 base + ${PriceFormat.formatPaise(bonus)} " +
                            "distance bonus = ${PriceFormat.formatPaise(RiderOrderLogic.feeEstimatePaise(order))}"
                    } else {
                        "Aapki kamayi (andaaz): ₹25 base" +
                            if (order.deliveryDistanceKm == null) " (doori ka data nahi hai, bonus nahi juda)"
                            else ""
                    },
                    fontSize = 13.sp
                )
                if (order.riderName.isNotBlank()) Text("Rider: ${order.riderName}")
                // Pickup OTP: shown ONLY to the rider who accepted this order,
                // so they can state it to the shopkeeper at pickup.
                if (isMine && order.orderStatus == OrderStatus.PACKED && order.pickupOtp.isNotBlank()) {
                    Text(
                        "Pickup OTP: ${order.pickupOtp} — dukaan par ye OTP batayen.",
                        fontWeight = FontWeight.Bold, color = NewOrderRed
                    )
                }
                if (isMine && order.orderStatus == OrderStatus.OUT_FOR_DELIVERY) {
                    if (otpLocked) {
                        Text(
                            "Bahut baar galat OTP dala gaya — ye order ab app se deliver nahi hoga. " +
                                "Customer ko call karein, na mile to dukaan ko call karke madad lein.",
                            color = NewOrderRed, fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text("Customer se delivery OTP lekar yahan daalein:")
                        OutlinedTextField(
                            value = deliveryOtp,
                            onValueChange = { deliveryOtp = it.filter { ch -> ch.isDigit() }.take(4) },
                            label = { Text("4 digit delivery OTP") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (otpLeft < RiderOrderLogic.MAX_OTP_ATTEMPTS) {
                            Text("Galat OTP ke $otpLeft try aur bache hain.", fontSize = 13.sp, color = NewOrderRed)
                        }
                    }
                    Text(
                        "Madad: customer na mile ya OTP na de to pehle customer ko call karein, " +
                            "phir dukaan ko. Samaan bina OTP ke na dein.",
                        fontSize = 13.sp
                    )
                }
                if (order.orderStatus == OrderStatus.DELIVERED && isMine) {
                    Text("Ye order deliver ho gaya hai. Dhanyavaad!", color = SuccessGreen, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (order.customerPhone.isNotBlank()) {
                        OutlinedButton(onClick = { call(order.customerPhone) }) {
                            Text("Customer ko call")
                        }
                    }
                    if (shopPhone.isNotBlank()) {
                        OutlinedButton(onClick = { call(shopPhone) }) {
                            Text("Dukaan ko call")
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                !isMine && order.orderStatus == OrderStatus.PACKED -> {
                    // Stay open after accept: the live order flips to mine
                    // and the pickup OTP appears right here.
                    Button(
                        onClick = { viewModel.acceptOrder(order) },
                        enabled = !actionInFlight,
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                    ) { Text("Accept karein") }
                }
                isMine && order.orderStatus == OrderStatus.PACKED -> {
                    OutlinedButton(
                        onClick = { viewModel.releaseOrder(order); onClose() },
                        enabled = !actionInFlight
                    ) { Text("Order chhodein") }
                }
                isMine && order.orderStatus == OrderStatus.OUT_FOR_DELIVERY -> {
                    // Stay open on a wrong OTP so the rider can retype.
                    Button(
                        onClick = { viewModel.markDelivered(order, deliveryOtp) },
                        enabled = !actionInFlight && !otpLocked && deliveryOtp.length == 4,
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                    ) { Text("Delivered karein") }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("Band karein") }
        }
    )
}

@Composable
private fun EarningsScreen(viewModel: RiderViewModel) {
    // Recompute whenever my orders change.
    val myOrders by viewModel.myOrders.collectAsState()
    val myOrdersError by viewModel.myOrdersError.collectAsState()
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kamayi", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        myOrdersError?.let { ErrorBanner(it) { viewModel.retryMyOrders() } }
        Text("Aaj delivered: ${viewModel.todayDeliveredCount} order", fontSize = 16.sp)
        Text(
            "Aaj ki kamayi (andaaz): ${PriceFormat.formatPaise(viewModel.todayEarningsPaise)}",
            fontSize = 18.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text("Kul delivered: ${viewModel.totalDeliveredCount} order", fontSize = 16.sp)
        Text(
            "Kul kamayi (andaaz): ${PriceFormat.formatPaise(viewModel.totalEarningsPaise)}",
            fontSize = 20.sp, fontWeight = FontWeight.Bold
        )
        Text(
            "Har delivered order par ₹25 base milta hai. Order me doori (deliveryDistanceKm) " +
                "ho to pehle 1 km ke baad har km par ₹8 bonus andaaz se judta hai. Ye andaaz hai — " +
                "asal bhugtan GoVinto team ke hisaab se hoga. (${myOrders.size} order load hue hain.)",
            fontSize = 13.sp
        )
    }
}

@Composable
private fun ProfileScreen(viewModel: RiderViewModel) {
    val profile by viewModel.profile.collectAsState()
    val profileError by viewModel.profileError.collectAsState()
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone ?: "") }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Profile", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        profileError?.let { ErrorBanner(it) { viewModel.retryProfile() } }
        Text("Naam: ${profile?.name ?: ""}")
        Text(
            if (profile?.approved == true) "Approval: mil gaya hai — aap orders le sakte hain."
            else "Approval: pending hai — GoVinto team ke approval ke baad orders dikhenge.",
            fontWeight = FontWeight.Bold,
            color = if (profile?.approved == true) SuccessGreen else SwooshOrange
        )
        // Google Sign-In carries no phone number, so a new rider's phone
        // is empty until they add it here. Nothing blocks on it.
        if (profile?.phone.isNullOrBlank()) {
            Text("Mobile: abhi nahi joda gaya — neeche se jod sakte hain.")
        } else {
            Text("Mobile: ${profile?.phone}")
        }
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
            label = { Text("Mobile number") },
            prefix = { Text("+91 ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { viewModel.updatePhone(phone) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) { Text(if (profile?.phone.isNullOrBlank()) "Mobile jodein" else "Mobile badlein") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Online", modifier = Modifier.weight(1f))
            Switch(
                checked = profile?.isOnline == true,
                onCheckedChange = { viewModel.setOnline(it) }
            )
        }
        Text(
            "Offline hone par naye order ke notification nahi aayenge. " +
                "App kholne par order list phir bhi dekh sakte hain."
        )
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = { viewModel.signOut() },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Logout") }
    }
}

private fun statusHindi(status: OrderStatus): String = when (status) {
    OrderStatus.PLACED -> "Naya"
    OrderStatus.ACCEPTED -> "Accept hua"
    OrderStatus.PACKED -> "Pack ho gaya"
    OrderStatus.OUT_FOR_DELIVERY -> "Raste me"
    OrderStatus.DELIVERED -> "Deliver ho gaya"
    OrderStatus.CANCELLED -> "Radd"
}

private fun statusColor(status: OrderStatus): Color = when (status) {
    OrderStatus.PACKED -> NewOrderRed
    OrderStatus.OUT_FOR_DELIVERY -> SwooshOrange
    OrderStatus.DELIVERED -> SuccessGreen
    OrderStatus.CANCELLED -> Color.Gray
    else -> BrandBlue
}
