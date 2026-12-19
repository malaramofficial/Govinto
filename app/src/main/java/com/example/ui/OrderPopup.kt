package com.example.ui

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CustomerOrder
import com.example.data.OrderStatus
import kotlinx.coroutines.delay

/**
 * Upar se slide hone wala green order popup (Rohit ki maang):
 * order place hone par aur har status badlav (accept / packed /
 * out-for-delivery / delivered / cancel) par chhota sandesh +
 * halki professional dhun. Koi bahari sound file nahi — dhun
 * [ToneGenerator] se banti hai, aur fail ho jaye to chup-chaap
 * aage badh jati hai, app kabhi rukta nahi.
 */
data class OrderPopupEvent(
    /** Har naye popup ka alag number — timer aur dedupe isi se chalta hai. */
    val id: Long,
    val status: OrderStatus,
    val title: String,
    val message: String
)

/**
 * Status-badlav pakadne wala dedupe niyam (shudh logic, unit-test
 * yogya):
 * - Pehli baar dikhne wala order (app khulte hi purani list) kabhi
 *   popup nahi deta — sirf uska status yaad ho jata hai.
 * - Wahi status dobara aaye to popup nahi (ek status, ek popup).
 * - Asli badlav par sirf sabse aakhri badla order lautta hai, taaki
 *   ek saath kai badlav par popup ki baadh na aaye.
 * - PLACED ki taraf "badlav" kabhi popup nahi deta; order place ka
 *   popup placeOrder khud dikhata hai.
 */
class OrderStatusChangeDetector {
    private val knownStatuses = mutableMapOf<String, OrderStatus>()

    /** Order place hote hi uska status yaad kar lo, taaki uske baad ka
     *  pehla asli badlav (accept) pakda jaye. */
    fun seed(orderId: String, status: OrderStatus) {
        knownStatuses[orderId] = status
    }

    /** Nayi order list dekho; popup yogya badlav ho to woh order, warna null. */
    fun onOrders(orders: List<CustomerOrder>): CustomerOrder? {
        var latestChanged: CustomerOrder? = null
        for (order in orders) {
            val status = order.statusEnum
            val previous = knownStatuses[order.orderId]
            knownStatuses[order.orderId] = status
            if (previous != null && previous != status && status != OrderStatus.PLACED) {
                latestChanged = order
            }
        }
        return latestChanged
    }
}

/**
 * Halki professional dhun: notification stream par chhoti si do-sur
 * wali "ack" tone, kam awaaz me. Phone silent ho to notification
 * volume ke hisaab se khud chup rehti hai. Har kadam try/catch me
 * hai — dhun fail ho to popup phir bhi dikhega, crash kabhi nahi.
 */
private fun playOrderPopupSound() {
    try {
        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 45)
        try {
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 220)
        } catch (_: Exception) {
            // Dhun na baje to bhi popup ka kaam pura hai.
        }
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                tone.release()
            } catch (_: Exception) {
                // Release fail hona koi samasya nahi hai.
            }
        }, 450)
    } catch (_: Exception) {
        // Kuch phone par ToneGenerator banta hi nahi — chup-chaap aage badho.
    }
}

private fun orderPopupIcon(status: OrderStatus) = when (status) {
    OrderStatus.PLACED -> Icons.Default.CheckCircle
    OrderStatus.ACCEPTED -> Icons.Default.Storefront
    OrderStatus.PACKED -> Icons.Default.ShoppingBag
    OrderStatus.OUT_FOR_DELIVERY -> Icons.Default.DeliveryDining
    OrderStatus.DELIVERED -> Icons.Default.CheckCircle
    OrderStatus.CANCELLED -> Icons.Default.Close
}

/**
 * Screen ke upar tairta hua popup overlay. Main screen ke upar
 * rehta hai (har tab par dikhta hai), 3.8 second me khud band ho
 * jata hai, card par tap ya band (×) button se turant band hota hai.
 */
@Composable
fun OrderStatusPopupOverlay(vm: ReadyMarketplaceViewModel) {
    val event by vm.orderPopup.collectAsState()
    // Band hote samay slide-out animation ke liye aakhri popup yaad rakho.
    var lastEvent by remember { mutableStateOf<OrderPopupEvent?>(null) }
    LaunchedEffect(event?.id) {
        val current = event ?: return@LaunchedEffect
        lastEvent = current
        playOrderPopupSound()
        delay(3_800)
        vm.dismissOrderPopup(current.id)
    }
    AnimatedVisibility(
        visible = event != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
    ) {
        val shown = lastEvent ?: return@AnimatedVisibility
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(10.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF15803D), Color(0xFF16A34A))
                        )
                    )
                    .clickable { vm.dismissOrderPopup(shown.id) }
            ) {
                Row(
                    Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            orderPopupIcon(shown.status),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = Color.White
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            shown.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            shown.message,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = { vm.dismissOrderPopup(shown.id) }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}
