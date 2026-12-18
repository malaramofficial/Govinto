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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.runtime.Composable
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
import com.aistudio.govinto.admin.data.Hisaab
import com.aistudio.govinto.admin.data.HisaabPeriod
import com.aistudio.govinto.admin.data.PriceFormat
import com.aistudio.govinto.admin.data.ProfitModel
import com.aistudio.govinto.admin.ui.theme.BrandBlue
import com.aistudio.govinto.admin.ui.theme.DarkNavy
import com.aistudio.govinto.admin.ui.theme.NewOrderRed
import com.aistudio.govinto.admin.ui.theme.SuccessGreen
import com.aistudio.govinto.admin.ui.theme.SwooshOrange

/**
 * हिसाब-किताब — live company accounts. Only DELIVERED orders count.
 * Profit basis (ProfitModel): category-wise vendor commission (poori dar) + customer delivery
 * fee (30/40/60, chhota order +10, 499+ aadhi, 699+ muft) − rider pay (₹25 + ₹8/km).
 */
@Composable
fun HisaabScreen(
    state: AdminUiState,
    onBack: () -> Unit
) {
    var period by remember { mutableStateOf(HisaabPeriod.TODAY) }
    val nowMs = System.currentTimeMillis()
    val orders = state.orders.items
    val shopsById = remember(state.shops.items) {
        state.shops.items.associateBy { it.cloudId }
    }
    val summary = Hisaab.summary(orders, shopsById, period, nowMs)
    val perShop = Hisaab.perShop(orders, period, nowMs, shopsById)
    val perRider = Hisaab.perRider(orders, shopsById, period, nowMs)
    val potential = Hisaab.potentialProfitPaise(orders, shopsById)

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        DetailTopBar(
            title = "हिसाब-किताब",
            subtitle = "सिर्फ डिलीवर हुए ऑर्डर गिने जाते हैं",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Period toggle: आज / इस महीने / कुल
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HisaabPeriod.entries.forEach { p ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (period == p) BrandBlue else Color.Transparent)
                            .clickable { period = p }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = p.labelHi,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (period == p) Color.White else DarkNavy
                        )
                    }
                }
            }

            state.orders.error?.let { ErrorLine("ऑर्डर नहीं आ रहे: $it") }

            // शुद्ध फायदा — the headline number
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = DarkNavy),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${period.labelHi} का शुद्ध फायदा",
                        color = SwooshOrange,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = PriceFormat.formatPaise(summary.profitPaise),
                        color = if (summary.profitPaise >= 0) Color.White else NewOrderRed,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${summary.deliveredOrders} ऑर्डर डिलीवर हुए",
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp
                    )
                    if (potential != 0L) {
                        Text(
                            text = "चल रहे ऑर्डरों से संभावित फायदा: " +
                                PriceFormat.formatPaise(potential),
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            // Breakdown
            DetailCard(title = "${period.labelHi} का हिसाब", icon = Icons.Filled.Wallet) {
                InfoRow("बिक्री (डिलीवर सबटोटल)", PriceFormat.formatPaise(summary.salesPaise))
                InfoRow(
                    "कमीशन (category के हिसाब से)",
                    "+ " + PriceFormat.formatPaise(summary.commissionPaise)
                )
                InfoRow(
                    "डिलीवरी फीस (ग्राहक से)",
                    "+ " + PriceFormat.formatPaise(summary.deliveryFeePaise)
                )
                InfoRow(
                    "राइडर को देना",
                    "− " + PriceFormat.formatPaise(summary.riderPayPaise)
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "शुद्ध फायदा",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = DarkNavy
                    )
                    Text(
                        PriceFormat.formatPaise(summary.profitPaise),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (summary.profitPaise >= 0) SuccessGreen else NewOrderRed
                    )
                }
            }

            // दुकानवार
            SectionHeading(Icons.Filled.Storefront, "दुकानवार हिसाब")
            if (perShop.isEmpty()) {
                EmptyLine("इस समय में कोई डिलीवर ऑर्डर नहीं")
            }
            perShop.forEach { shop ->
                AdminCard() {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(shop.shopName)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                shop.shopName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkNavy,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${shop.deliveredOrders} ऑर्डर",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                        InfoRow("बिक्री", PriceFormat.formatPaise(shop.salesPaise))
                        InfoRow("कमीशन", PriceFormat.formatPaise(shop.commissionPaise))
                        InfoRow(
                            "दुकान को देना है",
                            PriceFormat.formatPaise(shop.payableToShopPaise)
                        )
                    }
                }
            }

            // राइडरवार
            SectionHeading(Icons.Filled.DeliveryDining, "राइडरवार हिसाब")
            if (perRider.isEmpty()) {
                EmptyLine("इस समय में कोई डिलीवर ऑर्डर नहीं")
            }
            perRider.forEach { rider ->
                AdminCard() {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(rider.riderName, SuccessGreen)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                rider.riderName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkNavy,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${rider.deliveries} डिलीवरी",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            )
                        }
                        InfoRow("कमाई", PriceFormat.formatPaise(rider.earningsPaise))
                        InfoRow(
                            "ग्राहकों से कैश लिया",
                            PriceFormat.formatPaise(rider.cashCollectedPaise)
                        )
                        InfoRow(
                            "कैश जमा करना है",
                            PriceFormat.formatPaise(rider.cashToDepositPaise)
                        )
                    }
                }
            }

            // Basis note
            DetailCard(title = "हिसाब का आधार", icon = Icons.Filled.Info) {
            Text(
                "हिसाब का आधार: कमीशन category के हिसाब से पूरी दर (किराना 7%, सब्ज़ी/जनरल/इलेक्ट्रॉनिक्स/अन्य 8%, दवाखाना/बेकरी 10%)। " +
                    "Delivery charge customer से: 0–3 km ₹30, 3–5 km ₹40, 5–8 km ₹60, ₹99 से छोटा order +₹10, ₹499+ पर आधी, ₹699+ पर 5 km के अंदर मुफ़्त। " +
                    "राइडर को ₹25 (${ProfitModel.RIDER_BASE_COVERS_KM.toInt()} km तक) + " +
                    "₹8/अतिरिक्त km। फायदा = कमीशन + डिलीवरी फीस − राइडर की कमाई। " +
                    "कैंसल ऑर्डर नहीं गिने जाते।",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                modifier = Modifier.padding(vertical = 4.dp)
            )
            }
        }
    }
}
