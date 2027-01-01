package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate600
import com.example.ui.theme.TrueWhite
import com.example.ui.theme.TrustBlue100
import com.example.ui.theme.TrustBlue700
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Premium micro-interactions (reel wale 10 points, Govinto flow ke hisaab se):
 * skeleton handoff, tab pill glide, liquid heart, photo morph-zoom,
 * velocity tilt (photo sheet par), haptic detents, number roll,
 * stack recede (cart-switch sheet par, ReadyMarketplace me),
 * hold-to-confirm order (COD hai, pay nahi — galti se order rokne ke liye),
 * button-to-progress + checkmark.
 */

// ---- 1. Skeleton handoff: asal card ke exact shape me, halki shimmer ----

@Composable
private fun shimmerAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    return alpha
}

@Composable
fun PremiumSkeletonShopCards(count: Int = 4) {
    val alpha = shimmerAlpha()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(count) {
            Card(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = TrueWhite),
                border = BorderStroke(1.dp, Slate100)
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Slate100.copy(alpha = alpha)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.55f).height(15.dp).clip(RoundedCornerShape(7.dp)).background(Slate100.copy(alpha = alpha)))
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.fillMaxWidth(0.38f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Slate100.copy(alpha = alpha)))
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.fillMaxWidth(0.3f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Slate100.copy(alpha = alpha)))
                    }
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Slate100.copy(alpha = alpha)))
                }
            }
        }
    }
}

@Composable
fun PremiumSkeletonProductRows(count: Int = 5) {
    val alpha = shimmerAlpha()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(count) {
            Card(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = TrueWhite),
                border = BorderStroke(1.dp, Slate100)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Slate100.copy(alpha = alpha)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.65f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Slate100.copy(alpha = alpha)))
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(0.4f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Slate100.copy(alpha = alpha)))
                    }
                    Box(Modifier.size(width = 96.dp, height = 44.dp).clip(RoundedCornerShape(12.dp)).background(Slate100.copy(alpha = alpha)))
                }
            }
        }
    }
}

// ---- 2 + 6. Tab pill glide (spring ~300ms) + haptic detent ----

@Composable
fun PremiumTabBar(screen: String, hi: Boolean, onSelect: (String) -> Unit) {
    val tabs = listOf(
        Triple("home", Icons.Default.Home, if (hi) "दुकानें" else "Shops"),
        Triple("orders", Icons.Default.ShoppingBag, if (hi) "ऑर्डर" else "Orders"),
        Triple("profile", Icons.Default.Person, if (hi) "प्रोफ़ाइल" else "Profile")
    )
    val selectedIndex = tabs.indexOfFirst { it.first == screen }.coerceAtLeast(0)
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(TrueWhite)
            .shadow(6.dp, RoundedCornerShape(28.dp)).padding(6.dp)
    ) {
        val tabWidth = maxWidth / tabs.size
        val pillOffset by androidx.compose.animation.core.animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "tabPill"
        )
        Box(
            Modifier.offset(x = pillOffset).width(tabWidth).height(52.dp)
                .clip(RoundedCornerShape(22.dp)).background(TrustBlue100)
        )
        Row(Modifier.fillMaxWidth()) {
            tabs.forEach { (key, icon, label) ->
                val selected = key == screen
                Column(
                    Modifier.width(tabWidth).height(52.dp).clip(RoundedCornerShape(22.dp))
                        .clickable {
                            if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(key)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(icon, contentDescription = label, tint = if (selected) TrustBlue700 else Slate600, modifier = Modifier.size(22.dp))
                    Text(label, fontSize = 11.sp, color = if (selected) TrustBlue700 else Slate600,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
    }
}

// ---- 3. Liquid heart: neeche se bharta hai, phir soft bounce ----

@Composable
fun LiquidHeartButton(favorite: Boolean, hi: Boolean, onToggle: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val fill by animateFloatAsState(
        targetValue = if (favorite) 1f else 0f,
        animationSpec = tween(380), label = "heartFill"
    )
    val scale by animateFloatAsState(
        targetValue = if (favorite) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMedium),
        label = "heartBounce"
    )
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(if (favorite) Color(0xFFFCE8EC) else Slate100)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(20.dp).graphicsLayer { scaleX = scale; scaleY = scale }) {
            Icon(Icons.Default.FavoriteBorder, contentDescription = if (hi) "पसंदीदा दुकान" else "Favourite shop",
                tint = if (favorite) Color(0xFFD32F2F) else Slate600, modifier = Modifier.fillMaxSize())
            if (fill > 0f) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp))) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .fillMaxHeight(fill).clip(RoundedCornerShape(2.dp))
                    ) {
                        Icon(Icons.Default.Favorite, contentDescription = null, tint = Color(0xFFD32F2F),
                            modifier = Modifier.size(20.dp).align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }
}

/** Pasandida dukaanen phone par hi yaad (koi server/account change nahi). */
@Composable
fun rememberFavoriteShops(): Pair<Set<String>, (String) -> Unit> {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("govinto_favorites", android.content.Context.MODE_PRIVATE) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("shop_ids", emptySet())?.toSet() ?: emptySet()) }
    val toggle: (String) -> Unit = { shopId ->
        favorites = if (shopId in favorites) favorites - shopId else favorites + shopId
        prefs.edit().putStringSet("shop_ids", favorites).apply()
    }
    return favorites to toggle
}

// ---- 7. Number roll: sirf badle hue ank ghumte hain ----

@Composable
fun RollingNumberText(
    text: String, color: Color, fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Black, modifier: Modifier = Modifier
) {
    Row(modifier) {
        text.forEachIndexed { index, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    if (ch.isDigit()) {
                        (slideInVertically(tween(220)) { it } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(tween(220)) { -it } + fadeOut(tween(160)))
                    } else {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                    }
                },
                label = "digit$index"
            ) { c ->
                Text(c.toString(), color = color, fontSize = fontSize, fontWeight = fontWeight)
            }
        }
    }
}

// ---- 4 + 5. Photo morph-zoom sheet + velocity tilt ----
// Product detail screen app me hai hi nahi, isliye asal shared-element ki
// jagah photo tap par badi photo spring se khulti hai; ungli ghumane par
// photo velocity ke hisaab se tilt hoti hai, chhodne par spring se wapas.

@Composable
fun PremiumPhotoSheet(imageUrl: String, title: String, priceText: String, onDismiss: () -> Unit) {
    var tiltX by remember { mutableFloatStateOf(0f) }
    var tiltY by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val animTiltX by animateFloatAsState(if (dragging) tiltX else 0f, spring(dampingRatio = 0.55f), label = "tiltX")
    val animTiltY by animateFloatAsState(if (dragging) tiltY else 0f, spring(dampingRatio = 0.55f), label = "tiltY")
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enterScale by animateFloatAsState(
        if (shown) 1f else 0.72f,
        spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow), label = "photoMorph"
    )
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = TrueWhite),
            modifier = Modifier.fillMaxWidth().graphicsLayer {
                scaleX = enterScale; scaleY = enterScale
                rotationY = animTiltY; rotationX = animTiltX
                cameraDistance = 14f * density
            }
        ) {
            Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = imageUrl, contentDescription = title,
                    modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(18.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { dragging = true },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false }
                            ) { change, drag ->
                                change.consume()
                                // Velocity tilt: tez ghumao, zyada jhukav (max ~14 degree).
                                tiltY = (tiltY + drag.x * 0.06f).coerceIn(-14f, 14f)
                                tiltX = (tiltX - drag.y * 0.06f).coerceIn(-10f, 10f)
                            }
                        },
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.height(12.dp))
                Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center)
                Text(priceText, color = TrustBlue700, fontWeight = FontWeight.Black, fontSize = 16.sp)
            }
        }
    }
}

// ---- 9 + 10. Hold-to-confirm order button -> progress -> checkmark ----
// COD hai: pay hold nahi, order confirm hold hai taaki galti se tap par
// order na chala jaye. 1 second dabaye rakho; beech me chhoda to cancel.
// Hold ke har chaauthai par halka haptic detent.

@Composable
fun HoldToConfirmOrderButton(
    enabled: Boolean,
    placing: Boolean,
    hi: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    onConfirm: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var progress by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf(false) }
    val fill by animateFloatAsState(progress, tween(90, easing = LinearEasing), label = "holdFill")

    Box(
        modifier.height(54.dp).clip(RoundedCornerShape(14.dp))
            .background(if (enabled || placing) TrustBlue700.copy(alpha = 0.35f) else Slate100)
            .pointerInput(enabled, placing) {
                if (!enabled || placing) return@pointerInput
                detectTapGestures(
                    onPress = {
                        done = false
                        var ticks = 0
                        val start = System.currentTimeMillis()
                        var released = false
                        // Press ke dauran progress; release jaldi ho to cancel.
                        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                            while (true) {
                                val elapsed = System.currentTimeMillis() - start
                                progress = (elapsed / 1000f).coerceIn(0f, 1f)
                                val tick = (progress * 4).toInt()
                                if (tick > ticks && tick in 1..3) {
                                    ticks = tick
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                if (progress >= 1f) break
                                delay(16)
                            }
                        }
                        released = tryAwaitRelease()
                        job.cancel()
                        if (progress >= 1f && released) {
                            done = true
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            delay(220)
                            onConfirm()
                        }
                        progress = 0f
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Button khud loader: bharta hua hissa hi progress hai.
        Box(
            Modifier.align(Alignment.CenterStart).fillMaxHeight()
                .fillMaxWidth(if (placing) 1f else fill)
                .background(TrustBlue700)
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
            when {
                placing -> {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color.White)
                    Spacer(Modifier.width(10.dp))
                    Text(if (hi) "ऑर्डर हो रहा है…" else "Placing order…", color = Color.White, fontWeight = FontWeight.Bold)
                }
                done -> {
                    Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (hi) "पक्का!" else "Confirmed!", color = Color.White, fontWeight = FontWeight.Bold)
                }
                else -> Text(
                    if (enabled) label else label,
                    color = if (enabled) Color.White else Slate600,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
            }
        }
    }
}
