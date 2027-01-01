package com.example.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.PriceFormat
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate900
import com.example.ui.theme.TrueWhite

/**
 * Flipkart-style UI (Mala, 2027-01-01): neela header, bada search,
 * gol category, 2-column product grid, badi photo, daam bold +
 * kata MRP + hara % off, rating hari goli, +ADD button, peela
 * order button. Premium micro-interactions (hold-to-order, liquid
 * heart, number roll, tab pill glide) hata diye gaye hain.
 *
 * MRP/rating sirf tab dikhta hai jab asal data ho (mrpPaise > price,
 * rating > 0) — jhootha discount/rating kabhi nahi.
 */
val FkBlue = Color(0xFF2874F0)
val FkYellow = Color(0xFFFFD814)
val FkGreen = Color(0xFF388E3C)
val FkGreyBg = Color(0xFFF1F3F6)

// ---- Neeche wala sada bottom nav (Flipkart jaisa: safed, neela selected) ----

@Composable
fun FlipkartTabBar(screen: String, hi: Boolean, onSelect: (String) -> Unit) {
    val tabs = listOf(
        Triple("home", Icons.Default.Home, if (hi) "दुकानें" else "Shops"),
        Triple("orders", Icons.Default.ShoppingBag, if (hi) "ऑर्डर" else "Orders"),
        Triple("profile", Icons.Default.Person, if (hi) "प्रोफ़ाइल" else "Profile")
    )
    Row(Modifier.fillMaxWidth().background(TrueWhite)) {
        tabs.forEach { (key, icon, label) ->
            val selected = key == screen
            Column(
                Modifier.weight(1f).clickable { onSelect(key) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, contentDescription = label, tint = if (selected) FkBlue else Slate600, modifier = Modifier.size(24.dp))
                Text(
                    label, fontSize = 12.sp,
                    color = if (selected) FkBlue else Slate600,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}

// ---- Loading ke sada grey dhache (koi shimmer nahi) ----

@Composable
fun SkeletonShopCards(count: Int = 4) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat((count + 1) / 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(2) {
                    Card(
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(containerColor = TrueWhite),
                        border = BorderStroke(1.dp, Slate100)
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Box(Modifier.fillMaxWidth().height(90.dp).clip(RoundedCornerShape(6.dp)).background(Slate100))
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(Slate100))
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth(0.45f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(Slate100))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SkeletonProductGrid(count: Int = 6) = SkeletonShopCards(count)

// ---- Pasandida dukaan: sada dil, phone par hi yaad ----

@Composable
fun FavoriteHeartButton(favorite: Boolean, hi: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(TrueWhite.copy(alpha = 0.92f))
            .clickable { onToggle() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (hi) "पसंदीदा दुकान" else "Favourite shop",
            tint = if (favorite) Color(0xFFD32F2F) else Slate600,
            modifier = Modifier.size(20.dp)
        )
    }
}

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

// ---- Daam: bold daam + kata MRP + hara % off, ek line me ----

@Composable
fun FlipkartPriceRow(pricePaise: Long, mrpPaise: Long, hi: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(PriceFormat.formatPaise(pricePaise), color = Slate900, fontSize = 17.sp, fontWeight = FontWeight.Black)
        if (mrpPaise > pricePaise && pricePaise > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                PriceFormat.formatPaise(mrpPaise), color = Slate600, fontSize = 13.sp,
                textDecoration = TextDecoration.LineThrough
            )
            Spacer(Modifier.width(6.dp))
            val off = ((mrpPaise - pricePaise) * 100 / mrpPaise).toInt()
            if (off > 0) Text(
                if (hi) "$off% छूट" else "$off% off",
                color = FkGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

// ---- Rating hari goli (sirf asal rating ho tab) ----

@Composable
fun RatingPill(rating: Float, ratingCount: Int) {
    if (rating <= 0f) return
    Surface(shape = RoundedCornerShape(4.dp), color = FkGreen) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("%.1f".format(rating), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Icon(Icons.Default.Star, null, Modifier.size(12.dp), tint = Color.White)
            if (ratingCount > 0) Text(" ($ratingCount)", color = Color.White, fontSize = 11.sp)
        }
    }
}

// ---- +ADD button / qty stepper (card ke neeche poori chaudi) ----

@Composable
fun AddStepper(
    qty: Int, hi: Boolean, enabled: Boolean, atCap: Boolean,
    onAdd: () -> Unit, onMore: () -> Unit, onLess: () -> Unit
) {
    if (qty == 0) {
        OutlinedButton(
            onClick = onAdd, enabled = enabled,
            modifier = Modifier.fillMaxWidth().height(40.dp),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, if (enabled) FkBlue else Slate100)
        ) {
            Icon(Icons.Default.Add, null, Modifier.size(16.dp), tint = if (enabled) FkBlue else Slate600)
            Text(if (hi) "जोड़ें" else "ADD", color = if (enabled) FkBlue else Slate600, fontWeight = FontWeight.Black, fontSize = 14.sp)
        }
    } else {
        Surface(shape = RoundedCornerShape(6.dp), color = FkBlue, modifier = Modifier.fillMaxWidth().height(40.dp)) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton(onClick = onLess, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Remove, contentDescription = if (hi) "कम करें" else "Decrease", tint = Color.White)
                }
                Text("$qty", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                IconButton(onClick = onMore, enabled = enabled && !atCap, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Default.Add, contentDescription = if (hi) "बढ़ाएँ" else "Increase",
                        tint = if (enabled && !atCap) Color.White else Color.White.copy(alpha = 0.4f)
                    )
                }
            }
        }
    }
}

// ---- Photo dabane par badi photo (sada dialog, koi tilt nahi) ----

@Composable
fun ProductPhotoDialog(imageUrl: String, title: String, priceText: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = TrueWhite), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AsyncImage(
                    model = imageUrl, contentDescription = title,
                    modifier = Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.height(10.dp))
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
                Text(priceText, color = Slate900, fontWeight = FontWeight.Black, fontSize = 16.sp)
            }
        }
    }
}

// ---- Peela order button: ek tap, bas ----

@Composable
fun YellowOrderButton(
    enabled: Boolean, placing: Boolean, hi: Boolean, label: String,
    modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Button(
        onClick = onClick, enabled = enabled && !placing,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = FkYellow, contentColor = Color.Black,
            disabledContainerColor = Slate100, disabledContentColor = Slate600
        )
    ) {
        if (placing) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp, color = Color.Black)
            Spacer(Modifier.width(8.dp))
            Text(if (hi) "ऑर्डर हो रहा है…" else "Placing order…", fontWeight = FontWeight.Bold)
        } else {
            Text(label, fontWeight = FontWeight.Black, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
    }
}
