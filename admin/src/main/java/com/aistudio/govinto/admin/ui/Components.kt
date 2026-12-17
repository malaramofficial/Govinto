package com.aistudio.govinto.admin.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.govinto.admin.data.OrderStatus
import com.aistudio.govinto.admin.data.RiderLiveState
import com.aistudio.govinto.admin.ui.theme.BrandBlue
import com.aistudio.govinto.admin.ui.theme.DarkNavy
import com.aistudio.govinto.admin.ui.theme.NewOrderRed
import com.aistudio.govinto.admin.ui.theme.SuccessGreen
import com.aistudio.govinto.admin.ui.theme.SwooshOrange
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Status chip colours — one glance tells the order state. */
fun statusColor(status: OrderStatus): Color = when (status) {
    OrderStatus.PLACED -> NewOrderRed
    OrderStatus.ACCEPTED -> Color(0xFFB45309)
    OrderStatus.PACKED -> Color(0xFF7C3AED)
    OrderStatus.OUT_FOR_DELIVERY -> BrandBlue
    OrderStatus.DELIVERED -> SuccessGreen
    OrderStatus.CANCELLED -> Color(0xFF6B7280)
}

fun riderStateColor(state: RiderLiveState): Color = when (state) {
    RiderLiveState.ON_RIDE -> BrandBlue
    RiderLiveState.ONLINE -> SuccessGreen
    RiderLiveState.OFFLINE -> Color(0xFF6B7280)
    RiderLiveState.PENDING -> SwooshOrange
}

@Composable
fun SmallChip(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun StatusChip(status: OrderStatus) = SmallChip(status.labelHi, statusColor(status))

@Composable
fun Dot(color: Color, size: Int = 8) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/** White section card with a tappable header (title + count + chevron). */
@Composable
fun SectionCard(
    title: String,
    countText: String,
    onHeaderClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onHeaderClick() }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = DarkNavy
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = countText,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "सब देखें",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = BrandBlue
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(16.dp)
                )
            }
            content()
        }
    }
}

/** One dense dashboard row: leading dot, title, subtitle, trailing text. */
@Composable
fun MiniRow(
    title: String,
    subtitle: String,
    trailing: String,
    dotColor: Color? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != null) {
            Dot(dotColor)
            Spacer(Modifier.width(7.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing.isNotBlank()) {
            Text(
                text = trailing,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = DarkNavy
            )
        }
    }
}

/** "+X और" overflow line at the bottom of a dashboard section. */
@Composable
fun OverflowRow(hiddenCount: Int, onClick: () -> Unit) {
    if (hiddenCount <= 0) return
    Text(
        text = "+$hiddenCount और — सब देखने के लिए छुएँ",
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = BrandBlue,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 3.dp)
    )
}

@Composable
fun EmptyLine(text: String) {
    Text(
        text = text,
        fontSize = 11.5.sp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
        modifier = Modifier.padding(vertical = 6.dp)
    )
}

@Composable
fun ErrorLine(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = NewOrderRed,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

/** Top bar for list/detail screens (brand blue, back arrow, title). */
@Composable
fun DetailTopBar(title: String, subtitle: String = "", onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandBlue)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "वापस",
                tint = Color.White
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Label/value row for detail screens. */
@Composable
fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value.ifBlank { "—" },
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = DarkNavy
        )
    }
}

private val timeFormat = SimpleDateFormat("hh:mm a", Locale.ENGLISH)
private val dateTimeFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH)
private val dateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("hi", "IN"))

fun formatTime(epochMs: Long): String =
    if (epochMs <= 0) "—" else timeFormat.format(Date(epochMs))

fun formatDateTime(epochMs: Long): String =
    if (epochMs <= 0) "—" else dateTimeFormat.format(Date(epochMs))

fun formatToday(epochMs: Long): String = dateFormat.format(Date(epochMs))

/**
 * Dukaan category ka Hindi label — customer/vendor app jaisa hi naam,
 * emoji ke saath taaki list me ek nazar me pehchan ho.
 * Stored value English hi rehta hai, ye sirf dikhane ke liye hai.
 */
fun categoryLabelHi(category: String): String = when (category.trim().lowercase()) {
    "all" -> "🏠 सभी"
    "grocery", "kirana" -> "🛒 किराना"
    "vegetables", "sabzi", "sabji" -> "🥦 सब्ज़ी"
    "general store" -> "🏪 जनरल स्टोर"
    "pharmacy", "medical", "dawai", "dawakhana" -> "💊 दवाखाना"
    "bakery" -> "🍞 बेकरी"
    "electronics" -> "🔌 इलेक्ट्रॉनिक्स"
    "other", "anya" -> "🏬 अन्य"
    else -> category
}
