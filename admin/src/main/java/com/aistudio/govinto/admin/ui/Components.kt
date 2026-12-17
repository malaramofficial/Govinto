package com.aistudio.govinto.admin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.govinto.admin.data.OrderStatus
import com.aistudio.govinto.admin.data.RiderLiveState
import com.aistudio.govinto.admin.ui.theme.BrandBlue
import com.aistudio.govinto.admin.ui.theme.BrandBlueLight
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
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(color, 6)
            Spacer(Modifier.width(5.dp))
            Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
            )
        }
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


/** Shared professional card: white, rounded, soft border + shadow. */
@Composable
fun AdminCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    val cardModifier = if (onClick != null) modifier.fillMaxWidth().clickable { onClick() }
        else modifier.fillMaxWidth()
    Card(
        modifier = cardModifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, DarkNavy.copy(alpha = 0.06f))
    ) { content() }
}

/** Icon in a soft rounded square — used in headings and list rows. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color = BrandBlue, background: Color = BrandBlueLight) {
    Box(
        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(background),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
    }
}

/** Section heading with icon badge, title and optional count chip. */
@Composable
fun SectionHeading(icon: ImageVector, title: String, countText: String = "") {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon)
        Spacer(Modifier.width(10.dp))
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = DarkNavy,
            modifier = Modifier.weight(1f))
        if (countText.isNotBlank()) SmallChip(countText, BrandBlue)
    }
}

/** Big professional action button with icon. */
@Composable
fun PrimaryActionButton(
    text: String,
    icon: ImageVector? = null,
    color: Color = BrandBlue,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** Round avatar with the first letter of a name. */
@Composable
fun AvatarCircle(name: String, color: Color = BrandBlue) {
    Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.13f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.trim().firstOrNull()?.uppercase() ?: "?",
            color = color, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold
        )
    }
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
    AdminCard(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onHeaderClick() }
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DarkNavy
                )
                Spacer(Modifier.width(8.dp))
                if (countText.isNotBlank()) SmallChip(countText, BrandBlue)
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(50))
                        .background(BrandBlueLight)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "सब देखें",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = BrandBlue
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }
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
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (dotColor != null) {
            Box(
                modifier = Modifier.size(30.dp).clip(CircleShape)
                    .background(dotColor.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center
            ) { Dot(dotColor, 10) }
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = DarkNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing.isNotBlank()) {
            Text(
                text = trailing,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = DarkNavy
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            modifier = Modifier.size(18.dp)
        )
    }
}

/** "+X और" overflow line at the bottom of a dashboard section. */
@Composable
fun OverflowRow(hiddenCount: Int, onClick: () -> Unit) {
    if (hiddenCount <= 0) return
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(BrandBlueLight).clickable { onClick() }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "+$hiddenCount और देखें",
            fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = BrandBlue
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null, tint = BrandBlue, modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
fun EmptyLine(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
fun ErrorLine(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(NewOrderRed.copy(alpha = 0.09f))
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Text(
            text = text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = NewOrderRed
        )
    }
}

/** Top bar for list/detail screens (brand blue, back arrow, title). */
@Composable
fun DetailTopBar(title: String, subtitle: String = "", onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BrandBlue)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(40.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "वापस",
                tint = Color.White
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.5.sp,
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
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = value.ifBlank { "—" }, fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold, color = DarkNavy
            )
        }
        HorizontalDivider(color = DarkNavy.copy(alpha = 0.07f))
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
