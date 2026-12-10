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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
fun RiderApp(viewModel: RiderViewModel = viewModel()) {
    val step by viewModel.authStep.collectAsState()
    val message by viewModel.message.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    Column(Modifier.fillMaxSize()) {
        BrandHeader()
        when (step) {
            AuthStep.PHONE, AuthStep.OTP_SENT -> LoginScreen(viewModel, step)
            AuthStep.REGISTER_NAME -> RegisterScreen(viewModel)
            AuthStep.SIGNED_IN -> HomeScreen(viewModel)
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
private fun LoginScreen(viewModel: RiderViewModel, step: AuthStep) {
    val context = LocalContext.current
    var phone by remember { mutableStateOf("") }
    var otp by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Rider Login", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Apna mobile number daalein — OTP se login hoga.")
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
            onClick = {
                val activity = context as? Activity ?: return@Button
                viewModel.sendOtp(activity, phone)
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) { Text(if (step == AuthStep.OTP_SENT) "OTP dobara bhejein" else "OTP bhejein") }
        if (step == AuthStep.OTP_SENT) {
            OutlinedTextField(
                value = otp,
                onValueChange = { otp = it.filter { ch -> ch.isDigit() }.take(6) },
                label = { Text("6 digit ka OTP") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { viewModel.verifyOtp(otp) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
            ) { Text("Login karein") }
        }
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
private fun HomeScreen(viewModel: RiderViewModel) {
    var tab by remember { mutableStateOf(HomeTab.AVAILABLE) }
    var detailOrder by remember { mutableStateOf<RiderOrder?>(null) }
    val profile by viewModel.profile.collectAsState()
    val available by viewModel.availableOrders.collectAsState()
    val mine by viewModel.myOrders.collectAsState()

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
                HomeTab.AVAILABLE -> OrderList(
                    orders = available,
                    emptyText = "Abhi koi naya order nahi hai.\nPACKED hote hi yahan dikhega.",
                    onOpen = { detailOrder = it }
                )
                HomeTab.MINE -> OrderList(
                    orders = mine,
                    emptyText = "Abhi aapne koi order nahi liya hai.",
                    onOpen = { detailOrder = it }
                )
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

    detailOrder?.let { order ->
        OrderDetailDialog(order = order, viewModel = viewModel, onClose = { detailOrder = null })
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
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
                    Text(PriceFormat.formatPaise(order.totalPaise), fontWeight = FontWeight.Bold)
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
    var deliveryOtp by remember { mutableStateOf("") }
    val isMine = order.riderId.isNotBlank() && order.riderId == profile?.uid
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(order.shopName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${order.customerName} • ${order.customerPhone}")
                if (order.deliveryAddress.isNotBlank()) Text("Pata: ${order.deliveryAddress}")
                Text("Status: ${statusHindi(order.orderStatus)}")
                for (item in order.items) {
                    Text("• ${item.nameHi.ifBlank { item.nameEn }} x ${item.quantity} — ${PriceFormat.formatPaise(item.totalPaise)}")
                }
                Text("Kul: ${PriceFormat.formatPaise(order.totalPaise)}", fontWeight = FontWeight.Bold)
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
                    Text("Customer se delivery OTP lekar yahan daalein:")
                    OutlinedTextField(
                        value = deliveryOtp,
                        onValueChange = { deliveryOtp = it.filter { ch -> ch.isDigit() }.take(4) },
                        label = { Text("4 digit delivery OTP") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (order.customerPhone.isNotBlank()) {
                    OutlinedButton(onClick = {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${order.customerPhone}"))
                        context.startActivity(intent)
                    }) { Text("Customer ko call karein") }
                }
            }
        },
        confirmButton = {
            when {
                !isMine && order.orderStatus == OrderStatus.PACKED -> {
                    Button(
                        onClick = { viewModel.acceptOrder(order); onClose() },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                    ) { Text("Accept karein") }
                }
                isMine && order.orderStatus == OrderStatus.PACKED -> {
                    OutlinedButton(onClick = { viewModel.releaseOrder(order); onClose() }) {
                        Text("Order chhodein")
                    }
                }
                isMine && order.orderStatus == OrderStatus.OUT_FOR_DELIVERY -> {
                    Button(
                        onClick = { viewModel.markDelivered(order, deliveryOtp); onClose() },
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
    val myOrders by viewModel.myOrders.collectAsState()
    val count = myOrders.count { it.orderStatus == OrderStatus.DELIVERED }
    val total = RiderOrderLogic.earningsPaise(count)
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Kamayi", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Delivered orders: $count", fontSize = 18.sp)
        Text("Kul kamayi: ${PriceFormat.formatPaise(total)}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Har delivered order par ₹25 base milta hai. Distance bonus (₹8/extra km) abhi nahi judta — order me distance ka data nahi hota.")
    }
}

@Composable
private fun ProfileScreen(viewModel: RiderViewModel) {
    val profile by viewModel.profile.collectAsState()
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Profile", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Naam: ${profile?.name ?: ""}")
        Text("Mobile: ${profile?.phone ?: ""}")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Online", modifier = Modifier.weight(1f))
            Switch(
                checked = profile?.isOnline == true,
                onCheckedChange = { viewModel.setOnline(it) }
            )
        }
        Text("Note: Online/Offline abhi sirf aapki profile me save hota hai — order dikhne par iska asar v1 me nahi padta.")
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
