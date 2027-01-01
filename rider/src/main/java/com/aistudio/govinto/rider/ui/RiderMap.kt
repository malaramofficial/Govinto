package com.aistudio.govinto.rider.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aistudio.govinto.rider.data.OrderStatus
import com.aistudio.govinto.rider.data.RiderOrder
import com.aistudio.govinto.rider.data.RiderOrderLogic
import com.aistudio.govinto.rider.ui.theme.AppBackground
import com.aistudio.govinto.rider.ui.theme.BrandBlue
import com.aistudio.govinto.rider.ui.theme.CardSurface
import com.aistudio.govinto.rider.ui.theme.MutedText
import com.aistudio.govinto.rider.ui.theme.NewOrderRed
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/** Ek exact GPS bindu. Address se guess karke bindu kabhi nahi banta. */
data class MapPoint(
    val order: RiderOrder,
    val isShop: Boolean,
    val lat: Double,
    val lng: Double,
    val title: String
)

private fun pinDrawable(context: android.content.Context, color: Int, letter: String): BitmapDrawable {
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = Color.WHITE
    canvas.drawCircle(size / 2f, size / 2f, size / 2f - 2f, paint)
    paint.color = color
    canvas.drawCircle(size / 2f, size / 2f, size / 2f - 8f, paint)
    paint.color = Color.WHITE
    paint.textSize = 44f
    paint.textAlign = Paint.Align.CENTER
    paint.isFakeBoldText = true
    canvas.drawText(letter, size / 2f, size / 2f + 16f, paint)
    return BitmapDrawable(context.resources, bitmap)
}

/**
 * Full-screen map (free OpenStreetMap / osmdroid, Google Maps paid
 * nahi). Sirf accept kiye hue chal rahe order ke bindu:
 * - Neela bindu (D) = dukaan, exact shop GPS
 * - Narangi bindu (C) = customer, exact delivery GPS
 * Jahan exact GPS nahi, wahan bindu nahi lagta — neeche saaf likha
 * aata hai ki location nahi mili. Delivery OTP ke baad order active
 * list se hat jata hai, isliye bindu apne aap gayab.
 * Zoom/pan: pinch, double-tap aur +/- button, smooth.
 * Bindu dabane par neeche card aata hai, "रास्ता दिखाओ" se navigation.
 */
@Composable
fun RiderMapScreen(
    orders: List<RiderOrder>,
    shopLocations: Map<String, Pair<Double, Double>>,
    onClose: () -> Unit,
    onDirections: (MapPoint) -> Unit
) {
    val context = LocalContext.current
    val active = RiderOrderLogic.activeOrders(orders)
    val points = remember(active, shopLocations) {
        buildList {
            active.forEach { order ->
                val shopPoint = shopLocations[order.shopId]
                    ?: if (order.shopLat != null && order.shopLng != null &&
                        RiderOrderLogic.directionsUrl(order.shopLat, order.shopLng) != null
                    ) order.shopLat to order.shopLng else null
                if (shopPoint != null && order.orderStatus == OrderStatus.PACKED) {
                    add(
                        MapPoint(
                            order, true, shopPoint.first, shopPoint.second,
                            "Dukaan: ${order.shopName.ifBlank { "Dukaan" }}"
                        )
                    )
                }
                RiderOrderLogic.customerLatLng(order)?.let { (lat, lng) ->
                    add(
                        MapPoint(
                            order, false, lat, lng,
                            "Customer: ${order.customerName.ifBlank { "Customer" }}"
                        )
                    )
                }
            }
        }
    }
    val missingCustomer = active.filter {
        RiderOrderLogic.customerLatLng(it) == null
    }
    var selected by remember { mutableStateOf<MapPoint?>(null) }
    var mapView by remember { mutableStateOf<MapView?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(AppBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Wapas")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Map — chal rahe order (${active.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Neela D = dukaan • Narangi C = customer • Bindu dabao, rasta milega",
                    fontSize = 12.sp, color = MutedText
                )
            }
            Button(
                onClick = {
                    val map = mapView ?: return@Button
                    if (points.isNotEmpty()) {
                        val box = BoundingBox.fromGeoPoints(
                            points.map { GeoPoint(it.lat, it.lng) }
                        )
                        map.zoomToBoundingBox(box, true, 90)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Sab bindu", fontSize = 12.sp)
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    Configuration.getInstance().load(
                        ctx,
                        ctx.getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE)
                    )
                    Configuration.getInstance().userAgentValue = ctx.packageName
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        isTilesScaledToDpi = true
                        minZoomLevel = 4.0
                        maxZoomLevel = 19.0
                        controller.setZoom(13.0)
                        // Default center sirf tab jab koi bindu nahi;
                        // bindu hote hi exact points par fit hota hai.
                        controller.setCenter(GeoPoint(25.75, 71.39))
                        mapView = this
                    }
                },
                update = { map ->
                    map.overlays.clear()
                    points.forEach { point ->
                        val marker = Marker(map).apply {
                            position = GeoPoint(point.lat, point.lng)
                            title = point.title
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            icon = pinDrawable(
                                context,
                                if (point.isShop) Color.rgb(21, 101, 192)
                                else Color.rgb(230, 81, 0),
                                if (point.isShop) "D" else "C"
                            )
                            setOnMarkerClickListener { _, _ ->
                                selected = point
                                true
                            }
                        }
                        map.overlays.add(marker)
                    }
                    if (points.size == 1) {
                        map.controller.setCenter(
                            GeoPoint(points[0].lat, points[0].lng)
                        )
                        map.controller.setZoom(15.0)
                    } else if (points.size > 1) {
                        val box = BoundingBox.fromGeoPoints(
                            points.map { GeoPoint(it.lat, it.lng) }
                        )
                        map.post { map.zoomToBoundingBox(box, false, 90) }
                    }
                    map.invalidate()
                }
            )
            Text(
                "© OpenStreetMap contributors",
                fontSize = 10.sp,
                color = MutedText,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            if (points.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Text(
                        "Abhi koi exact location wala bindu nahi hai.\n" +
                            "Order accept karne par dukaan/customer ke " +
                            "exact GPS bindu yahan dikhenge.",
                        modifier = Modifier.padding(16.dp),
                        fontSize = 14.sp
                    )
                }
            }
        }

        if (missingCustomer.isNotEmpty()) {
            Text(
                "In order me customer ki exact location nahi mili, " +
                    "isliye bindu nahi lagaya: " +
                    missingCustomer.joinToString(", ") {
                        it.customerName.ifBlank { "Customer" }
                    } + " — address dekhkar ya call karke jayein.",
                fontSize = 12.5.sp,
                color = NewOrderRed,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        selected?.let { point ->
            Surface(
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                color = CardSurface,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(point.title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            if (point.isShop) "Yahan se samaan uthana hai"
                            else point.order.deliveryAddress.ifBlank { "Yahan delivery deni hai" },
                            fontSize = 12.5.sp, color = MutedText
                        )
                    }
                    Button(
                        onClick = { onDirections(point) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            Icons.Filled.Directions,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("रास्ता दिखाओ")
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { mapView?.onDetach() }
    }
}
