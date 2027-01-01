package com.aistudio.govinto.rider.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aistudio.govinto.rider.BuildConfig
import com.aistudio.govinto.rider.R
import com.aistudio.govinto.rider.data.OrderStatus
import com.aistudio.govinto.rider.data.PriceFormat
import com.aistudio.govinto.rider.data.RiderOrder
import com.aistudio.govinto.rider.data.RiderOrderLogic
import com.aistudio.govinto.rider.data.RiderProfile
import com.aistudio.govinto.rider.ui.theme.AppBackground
import com.aistudio.govinto.rider.ui.theme.BrandBlue
import com.aistudio.govinto.rider.ui.theme.BrandBlueDark
import com.aistudio.govinto.rider.ui.theme.BrandBlueDeep
import com.aistudio.govinto.rider.ui.theme.BrandBlueLight
import com.aistudio.govinto.rider.ui.theme.BrandBluePale
import com.aistudio.govinto.rider.ui.theme.CardBorder
import com.aistudio.govinto.rider.ui.theme.CardSurface
import com.aistudio.govinto.rider.ui.theme.DisabledButtonContainer
import com.aistudio.govinto.rider.ui.theme.DisabledButtonContent
import com.aistudio.govinto.rider.ui.theme.FaintText
import com.aistudio.govinto.rider.ui.theme.InkText
import com.aistudio.govinto.rider.ui.theme.MutedText
import com.aistudio.govinto.rider.ui.theme.NewOrderRed
import com.aistudio.govinto.rider.ui.theme.NewOrderRedLight
import com.aistudio.govinto.rider.ui.theme.SuccessGreen
import com.aistudio.govinto.rider.ui.theme.SuccessGreenBorder
import com.aistudio.govinto.rider.ui.theme.SuccessGreenLight
import com.aistudio.govinto.rider.ui.theme.SwooshOrange
import com.aistudio.govinto.rider.ui.theme.SwooshOrangeDark
import com.aistudio.govinto.rider.ui.theme.SwooshOrangeLight
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay

private enum class HomeTab { AVAILABLE, MINE, EARNINGS, PROFILE }

/**
 * GoVinto Rider UI (redesigned 2026-12-11 after Rohit's phone screenshot):
 * always-light brand theme, status/navigation-bar insets honoured on
 * every screen, icon bottom-nav with badges, summary strip, polished
 * order cards, step-by-step active orders, full Kamai hisaab.
 * Presentation only — every action still goes through RiderViewModel
 * exactly as before (accept/release/deliver/OTP lock/approval gate).
 */
@Composable
fun RiderApp(
    viewModel: RiderViewModel = viewModel(),
    deepLinkOrderId: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val step by viewModel.authStep.collectAsState()
    val profile by viewModel.profile.collectAsState()
    val available by viewModel.availableOrders.collectAsState()
    val mine by viewModel.myOrders.collectAsState()
    val message by viewModel.message.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val popup by viewModel.popup.collectAsState()

    var tab by remember { mutableStateOf(HomeTab.AVAILABLE) }
    var detailOrderId by remember { mutableStateOf<String?>(null) }
    // Notification se khule to splash nahi — order turant khule.
    var showSplash by remember { mutableStateOf(deepLinkOrderId == null) }
    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(1800)
            showSplash = false
        }
    }
    if (showSplash) {
        Box(Modifier.fillMaxSize()) {
            RiderSplash()
            OrderPopupOverlay(popup = popup, onDismiss = { viewModel.dismissPopup(it) })
        }
        return
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.clearMessage()
    }

    // Notification tap: open that order's detail once it appears in a list.
    LaunchedEffect(deepLinkOrderId, available, mine) {
        val id = deepLinkOrderId ?: return@LaunchedEffect
        when {
            mine.any { it.cloudId == id } -> {
                tab = HomeTab.MINE
                detailOrderId = id
                onDeepLinkConsumed()
            }
            available.any { it.cloudId == id } &&
                RiderOrderLogic.canAcceptMore(mine) -> {
                tab = HomeTab.AVAILABLE
                detailOrderId = id
                onDeepLinkConsumed()
            }
        }
    }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            BrandHeader(
                signedIn = step == AuthStep.SIGNED_IN,
                profile = profile,
                onOnlineChange = { viewModel.setOnline(it) }
            )
        },
        bottomBar = {
            if (step == AuthStep.SIGNED_IN) {
                RiderBottomNav(
                    tab = tab,
                    availableCount = if (RiderOrderLogic.canAcceptMore(mine)) available.size else 0,
                    activeCount = RiderOrderLogic.activeOrders(mine).size,
                    onSelect = { tab = it }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = BrandBlue,
                    trackColor = BrandBlueLight
                )
            }
            Box(Modifier.weight(1f)) {
                when (step) {
                    AuthStep.LOGIN -> LoginScreen(viewModel)
                    AuthStep.REGISTER_NAME -> RegisterScreen(viewModel)
                    AuthStep.SIGNED_IN -> HomeContent(
                        viewModel = viewModel,
                        tab = tab,
                        onOpenOrder = { detailOrderId = it }
                    )
                }
            }
        }
    }

    // Live-bound detail: always the freshest copy from either list, so
    // status/OTP/buttons update while the detail is open.
    detailOrderId?.let { id ->
        val live = mine.firstOrNull { it.cloudId == id }
            ?: available.firstOrNull { it.cloudId == id }
        if (live != null) {
            OrderDetailScreen(order = live, viewModel = viewModel, onClose = { detailOrderId = null })
        }
    }

    // Sabse upar: naya order / accept / cancel popup (overlay — neeche
    // ka content aur button chalte rehte hain).
    OrderPopupOverlay(popup = popup, onDismiss = { viewModel.dismissPopup(it) })
}

@Composable
private fun RiderSplash() {
    Column(
        Modifier
            .fillMaxSize()
            .background(AppBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier
                .size(124.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.govinto_logo),
                contentDescription = "GoVinto logo",
                modifier = Modifier.size(110.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Go", color = BrandBlue, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold)
            Text("Vinto", color = InkText, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(10.dp))
            Surface(shape = RoundedCornerShape(50), color = BrandBlue) {
                Text(
                    "RIDER",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "स्मार्ट खरीदारी, स्मार्ट जीवन",
            color = MutedText,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Smart shopping, smart life",
            color = FaintText,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

// ---------------------------------------------------------------- header

@Composable
private fun BrandHeader(
    signedIn: Boolean,
    profile: RiderProfile?,
    onOnlineChange: (Boolean) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(listOf(BrandBlueDeep, BrandBlue, BrandBlueDark))
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.govinto_logo),
                    contentDescription = "GoVinto logo",
                    modifier = Modifier.size(37.dp),
                    contentScale = ContentScale.Fit
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Go",
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "Vinto",
                        color = SwooshOrange,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            "RIDER",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    "स्मार्ट खरीदारी, स्मार्ट जीवन",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.5.sp
                )
            }
            Icon(
                Icons.Filled.TwoWheeler,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(34.dp)
            )
        }
        if (signedIn) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Namaste, ${profile?.name?.ifBlank { "Rider" } ?: "Rider"}",
                        color = Color.White,
                        fontSize = 15.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (profile?.isOnline == true) "Aap Online hain — naye order aayenge"
                        else "Aap Offline hain — notification nahi aayenge",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Row(
                        Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    if (profile?.isOnline == true) Color(0xFF4ADE80)
                                    else Color.White.copy(alpha = 0.5f)
                                )
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (profile?.isOnline == true) "Online" else "Offline",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Switch(
                            checked = profile?.isOnline == true,
                            onCheckedChange = onOnlineChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SuccessGreen,
                                checkedBorderColor = Color.Transparent,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color.White.copy(alpha = 0.35f),
                                uncheckedBorderColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RiderBottomNav(
    tab: HomeTab,
    availableCount: Int,
    activeCount: Int,
    onSelect: (HomeTab) -> Unit
) {
    Column {
        HorizontalDivider(color = CardBorder)
        NavigationBar(
        containerColor = CardSurface,
        contentColor = InkText,
        tonalElevation = 0.dp
    ) {
        val colors = NavigationBarItemDefaults.colors(
            selectedIconColor = BrandBlue,
            selectedTextColor = BrandBlue,
            indicatorColor = BrandBlueLight,
            unselectedIconColor = MutedText,
            unselectedTextColor = MutedText
        )
        NavigationBarItem(
            selected = tab == HomeTab.AVAILABLE,
            onClick = { onSelect(HomeTab.AVAILABLE) },
            colors = colors,
            icon = {
                BadgedBox(badge = {
                    if (availableCount > 0) Badge { Text("$availableCount") }
                }) {
                    Icon(Icons.Filled.DeliveryDining, contentDescription = "Naye Orders")
                }
            },
            label = { Text("Naye Orders", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        )
        NavigationBarItem(
            selected = tab == HomeTab.MINE,
            onClick = { onSelect(HomeTab.MINE) },
            colors = colors,
            icon = {
                BadgedBox(badge = {
                    if (activeCount > 0) Badge { Text("$activeCount") }
                }) {
                    Icon(Icons.AutoMirrored.Filled.Assignment, contentDescription = "Mere Orders")
                }
            },
            label = { Text("Mere Orders", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        )
        NavigationBarItem(
            selected = tab == HomeTab.EARNINGS,
            onClick = { onSelect(HomeTab.EARNINGS) },
            colors = colors,
            icon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = "Kamayi") },
            label = { Text("Kamayi", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        )
        NavigationBarItem(
            selected = tab == HomeTab.PROFILE,
            onClick = { onSelect(HomeTab.PROFILE) },
            colors = colors,
            icon = { Icon(Icons.Filled.Person, contentDescription = "Profile") },
            label = { Text("Profile", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        )
        }
    }
}

// ------------------------------------------------------------- shared bits

@Composable
private fun StatusChip(status: OrderStatus) {
    val (bg, fg) = when (status) {
        OrderStatus.PACKED -> NewOrderRedLight to NewOrderRed
        OrderStatus.OUT_FOR_DELIVERY -> SwooshOrangeLight to SwooshOrangeDark
        OrderStatus.DELIVERED -> SuccessGreenLight to SuccessGreen
        OrderStatus.CANCELLED -> Color(0xFFECEFF3) to MutedText
        else -> BrandBlueLight to BrandBlueDeep
    }
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Text(
            statusHindi(status),
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun InfoBanner(text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(BrandBluePale)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontSize = 13.sp, color = InkText, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ErrorBanner(text: String, horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp, onRetry: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(NewOrderRedLight)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = NewOrderRed, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, modifier = Modifier.weight(1f), fontSize = 13.sp, color = InkText)
        TextButton(onClick = onRetry) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Phir try karein", fontSize = 13.sp)
        }
    }
}

@Composable
private fun LoadingOrError(error: String?, loadingText: String, onRetry: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
    ) {
        if (error == null) {
            CircularProgressIndicator(color = BrandBlue)
            Text(loadingText, textAlign = TextAlign.Center, color = MutedText)
        } else {
            Icon(
                Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = NewOrderRed,
                modifier = Modifier.size(44.dp)
            )
            Text(error, textAlign = TextAlign.Center, color = InkText)
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Phir try karein")
            }
        }
    }
}

@Composable
private fun EmptyState(icon: ImageVector, title: String, subtitle: String, showLive: Boolean = false) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(BrandBluePale),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(42.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText,
            textAlign = TextAlign.Center
        )
        if (showLive) Surface(shape = RoundedCornerShape(50), color = SuccessGreenLight) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(SuccessGreen)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Live — naya order aate hi yahan dikhega",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SuccessGreen
                )
            }
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    label,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 26.dp)
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                value,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = InkText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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

private fun callNumber(context: Context, number: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }
}

/**
 * Opens Google Maps directions to a GPS point (range-validated by
 * [RiderOrderLogic.directionsUrl]); without a valid point it falls
 * back to a name/address search, then to a geo: search. Never throws.
 */
private fun openDirections(context: Context, lat: Double?, lng: Double?, query: String) {
    val mapsUrl = RiderOrderLogic.directionsUrl(lat, lng)
        ?: if (query.isNotBlank()) {
            "https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(query)
        } else {
            return
        }
    val opened = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)))
    }.isSuccess
    if (!opened && query.isNotBlank()) {
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query)))
            )
        }
    }
}

/**
 * One tap: Google Maps directions to the customer's GPS location
 * (deliveryLat/deliveryLng, else the customerLat/customerLng alias).
 * No valid location on the order -> does nothing; the button is
 * disabled with a hint in that case, so this is only a safety net.
 */
private fun openCustomerDirections(context: Context, order: RiderOrder) {
    val point = RiderOrderLogic.customerLatLng(order)
    if (point == null) {
        // Exact GPS nahi hai (customer ne location nahi di / purana
        // order) — address se Google Maps search kholo, button band
        // mat karo.
        val query = listOf(order.deliveryAddress, order.customerName)
            .filter { it.isNotBlank() }.joinToString(", ")
        openDirections(context, null, null, query)
        return
    }
    val mapsUrl = RiderOrderLogic.directionsUrl(point.first, point.second) ?: return
    val opened = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mapsUrl)))
    }.isSuccess
    if (!opened) {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("geo:${point.first},${point.second}?q=${point.first},${point.second}")
                )
            )
        }
    }
}

// ---------------------------------------------------------- login / register

@Composable
private fun LoginScreen(viewModel: RiderViewModel) {
    val isLoading by viewModel.isLoading.collectAsState()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(104.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(R.drawable.govinto_logo),
                contentDescription = "GoVinto logo",
                modifier = Modifier.size(92.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(Modifier.height(16.dp))
        Text("Rider Login", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "GoVinto team ke diye hue email aur password se login " +
                "karein — OTP ki zaroorat nahi.",
            color = MutedText,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            placeholder = { Text("naam@example.com") },
            singleLine = true,
            enabled = !isLoading,
            isError = email.isNotEmpty() && !email.trim().contains("@"),
            supportingText = {
                if (email.isNotEmpty() && !email.trim().contains("@")) {
                    Text("Sahi email daalein")
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            enabled = !isLoading,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { viewModel.signInWithEmail(email, password) },
            enabled = !isLoading && email.trim().contains("@") && password.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                if (isLoading) "Login ho raha hai…" else "Email se login karein",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Naya account app se nahi banta — email account GoVinto team " +
                "dwara diya jata hai.",
            color = MutedText,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(24.dp))
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardSurface),
            border = BorderStroke(1.dp, CardBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LoginPoint(
                    Icons.Filled.Person,
                    "Naam email se liya jayega; mobile number Profile se baad me jod sakte hain."
                )
                LoginPoint(
                    Icons.Filled.HourglassTop,
                    "Pehle login ke baad GoVinto team ka approval chahiye — approval ke baad hi orders dikhenge."
                )
                LoginPoint(
                    Icons.Filled.AccountBalanceWallet,
                    "Har delivered order par pehle 3 km ke ₹25, uske baad har km par ₹8 kamayi."
                )
            }
        }
    }
}

@Composable
private fun LoginPoint(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(BrandBluePale),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun RegisterScreen(viewModel: RiderViewModel) {
    var name by remember { mutableStateOf("") }
    val isLoading by viewModel.isLoading.collectAsState()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp)
    ) {
        Text("Apna naam daalein", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Ye naam dukaan aur customer ko dikhega.", color = MutedText)
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Naam") },
            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
            singleLine = true,
            isError = name.isNotEmpty() && name.trim().length < 2,
            supportingText = {
                if (name.isNotEmpty() && name.trim().length < 2) {
                    Text("Kam se kam 2 akshar ka naam daalein")
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { viewModel.registerName(name) },
            enabled = !isLoading && name.trim().length >= 2,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) { Text(if (isLoading) "Profile ban rahi hai…" else "Shuru karein", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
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
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(SwooshOrangeLight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.HourglassTop,
                contentDescription = null,
                tint = SwooshOrangeDark,
                modifier = Modifier.size(44.dp)
            )
        }
        Text("Approval pending hai", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Namaste ${profile?.name ?: ""}! Aapki profile ban gayi hai. " +
                "GoVinto team ke approval ke baad hi naye orders dikhenge aur aap order le payenge.",
            textAlign = TextAlign.Center,
            color = InkText
        )
        Text(
            "Approval milte hi ye screen apne aap hat jayegi — app band karke kholne ki " +
                "zaroorat nahi. Tab tak Profile me apna mobile number jod dein, taaki team " +
                "aapko pehchan sake.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedText
        )
        Button(
            onClick = { viewModel.retryProfile() },
            modifier = Modifier.height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Approval check karein", fontWeight = FontWeight.SemiBold)
        }
    }
}

// ------------------------------------------------------------------- home

@Composable
private fun HomeContent(viewModel: RiderViewModel, tab: HomeTab, onOpenOrder: (String) -> Unit) {
    val profile by viewModel.profile.collectAsState()
    val available by viewModel.availableOrders.collectAsState()
    val mine by viewModel.myOrders.collectAsState()
    val poolError by viewModel.poolError.collectAsState()
    val myOrdersError by viewModel.myOrdersError.collectAsState()
    val profileError by viewModel.profileError.collectAsState()

    when (tab) {
        HomeTab.AVAILABLE -> when {
            profile == null -> LoadingOrError(
                error = profileError,
                loadingText = "Profile load ho rahi hai…",
                onRetry = { viewModel.retryProfile() }
            )
            profile?.approved != true -> PendingApprovalScreen(viewModel)
            else -> AvailableOrdersTab(viewModel, available, mine, poolError, onOpenOrder)
        }
        HomeTab.MINE -> MyOrdersTab(viewModel, mine, myOrdersError, onOpenOrder)
        HomeTab.EARNINGS -> EarningsScreen(viewModel)
        HomeTab.PROFILE -> ProfileScreen(viewModel)
    }
}

@Composable
private fun AvailableOrdersTab(
    viewModel: RiderViewModel,
    available: List<RiderOrder>,
    mine: List<RiderOrder>,
    poolError: String?,
    onOpenOrder: (String) -> Unit
) {
    val profile by viewModel.profile.collectAsState()
    val actionInFlight by viewModel.actionInFlight.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    var showMap by remember { mutableStateOf(false) }
    var shopLocations by remember {
        mutableStateOf<Map<String, Pair<Double, Double>>>(emptyMap())
    }
    val mapOrders = (available + mine).distinctBy { it.cloudId }
    LaunchedEffect(mapOrders.map { it.shopId }) {
        val found = mutableMapOf<String, Pair<Double, Double>>()
        mapOrders.forEach { order ->
            viewModel.shopLocation(order)?.let { found[order.shopId] = it }
        }
        shopLocations = found
    }
    if (showMap) {
        RiderMapScreen(
            orders = mapOrders,
            shopLocations = shopLocations,
            onClose = { showMap = false },
            onDirections = { point ->
                openDirections(
                    context, point.lat, point.lng,
                    if (point.isShop) point.order.shopName
                    else point.order.deliveryAddress
                )
            }
        )
        return
    }
    Column(Modifier.fillMaxSize()) {
        // Aaj ka summary strip
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatCard(
                label = "Aaj delivery",
                value = "${viewModel.todayDeliveredCount}",
                icon = Icons.Filled.CheckCircle,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Aaj kamayi",
                value = PriceFormat.formatPaise(viewModel.todayEarningsPaise),
                icon = Icons.Filled.AccountBalanceWallet,
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Chal rahe order",
                value = "${RiderOrderLogic.activeOrders(mine).size}/${RiderOrderLogic.MAX_ACTIVE_ORDERS}",
                icon = Icons.Filled.TwoWheeler,
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedButton(
            onClick = { showMap = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.padding(start = 16.dp, top = 8.dp)
        ) {
            Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Map dekhen — order kahan kahan hain", fontSize = 12.5.sp)
        }
        if (profile?.isOnline != true) {
            InfoBanner(
                "Aap Offline hain — naye order ke notification nahi aayenge. " +
                    "List yahan dekh sakte hain; order lene ke liye Online karna behtar hai."
            )
        }
        if (!RiderOrderLogic.canAcceptMore(mine)) {
            InfoBanner(
                "Pehle ye order pura karo — chal raha order deliver kiye bina " +
                    "dusra order accept nahi hoga."
            )
        }
        poolError?.let { ErrorBanner(it) { viewModel.retryPool() } }
        if (!RiderOrderLogic.canAcceptMore(mine)) {
            // Busy rider ko naye order dikhte hi nahi.
            EmptyState(
                icon = Icons.Filled.TwoWheeler,
                title = "Pehle ye order pura karo",
                subtitle = "Chal raha order deliver karte hi naye order yahan dikhne lagenge."
            )
        } else if (available.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.DeliveryDining,
                title = "Abhi koi naya order nahi hai",
                subtitle = "Dukaan order pack karte hi yahan dikhega. Online rahein, notification aayega.",
                showLive = profile?.isOnline == true
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(available, key = { it.cloudId }) { order ->
                    AvailableOrderCard(
                        order = order,
                        viewModel = viewModel,
                        acceptEnabled = !actionInFlight && RiderOrderLogic.canAcceptMore(mine),
                        onOpen = { onOpenOrder(order.cloudId) },
                        onAccept = { viewModel.acceptOrder(order) }
                    )
                }
            }
        }
    }
}

/** Shop GPS for an order, fetched once per shop (distance/directions). */
@Composable
private fun rememberShopLocation(
    viewModel: RiderViewModel,
    order: RiderOrder
): Pair<Double, Double>? {
    var location by remember(order.shopId) { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(order.shopId) {
        location = viewModel.shopLocation(order)
    }
    return location
}

@Composable
private fun AvailableOrderCard(
    order: RiderOrder,
    viewModel: RiderViewModel,
    acceptEnabled: Boolean,
    onOpen: () -> Unit,
    onAccept: () -> Unit
) {
    val shopLocation = rememberShopLocation(viewModel, order)
    val distanceText = RiderOrderLogic.formatDistanceKm(
        RiderOrderLogic.effectiveDistanceKm(order, shopLocation?.first, shopLocation?.second)
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BrandBluePale),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Storefront,
                        contentDescription = null,
                        tint = BrandBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        order.shopName.ifBlank { "Dukaan" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${order.customerName.ifBlank { "Customer" }} • ${order.itemCount} item" +
                            if (order.deliveryAddress.isBlank() && distanceText != null) " • $distanceText" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusChip(order.orderStatus)
            }
            if (order.deliveryAddress.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = SwooshOrangeDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        order.deliveryAddress,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (distanceText != null) {
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(50), color = BrandBluePale) {
                            Text(
                                distanceText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = BrandBlueDeep,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = CardBorder)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        PriceFormat.formatPaise(order.totalPaise),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = InkText
                    )
                    Text(
                        "Aapki kamayi ~${PriceFormat.formatPaise(RiderOrderLogic.feeEstimatePaise(order))}",
                        fontSize = 12.5.sp,
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (order.isCod) {
                    Surface(shape = RoundedCornerShape(10.dp), color = SuccessGreenLight) {
                        Text(
                            "COD ${PriceFormat.formatPaise(order.totalPaise)}",
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            fontWeight = FontWeight.Bold,
                            color = SuccessGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onAccept,
                enabled = acceptEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
            ) {
                Icon(Icons.Filled.TwoWheeler, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (acceptEnabled) "Accept karein" else "Pehle ye order pura karo",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MyOrdersTab(
    viewModel: RiderViewModel,
    mine: List<RiderOrder>,
    myOrdersError: String?,
    onOpenOrder: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showMap by remember { mutableStateOf(false) }
    var shopLocations by remember {
        mutableStateOf<Map<String, Pair<Double, Double>>>(emptyMap())
    }
    val active = RiderOrderLogic.activeOrders(mine)
        .sortedByDescending { it.riderAcceptedAt.takeIf { accepted -> accepted > 0 } ?: it.createdAt }
    LaunchedEffect(active.map { it.shopId }) {
        val found = mutableMapOf<String, Pair<Double, Double>>()
        active.forEach { order ->
            viewModel.shopLocation(order)?.let { found[order.shopId] = it }
        }
        shopLocations = found
    }
    if (showMap) {
        RiderMapScreen(
            orders = mine,
            shopLocations = shopLocations,
            onClose = { showMap = false },
            onDirections = { point ->
                openDirections(
                    context, point.lat, point.lng,
                    if (point.isShop) point.order.shopName
                    else point.order.deliveryAddress
                )
            }
        )
        return
    }
    val delivered = mine.filter { it.orderStatus == OrderStatus.DELIVERED }
        .sortedByDescending { it.updatedAt }
    val cancelled = mine.filter { it.orderStatus == OrderStatus.CANCELLED }
        .sortedByDescending { it.updatedAt }
    Column(Modifier.fillMaxSize()) {
        OutlinedButton(
            onClick = { showMap = true },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.padding(start = 16.dp, top = 12.dp)
        ) {
            Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Map dekhen", fontSize = 12.5.sp)
        }
        myOrdersError?.let { ErrorBanner(it) { viewModel.retryMyOrders() } }
        if (mine.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Filled.Assignment,
                title = "Abhi aapne koi order nahi liya hai",
                subtitle = "Naye Orders se order accept karein — wo yahan step-by-step dikhega."
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (active.isNotEmpty()) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Chal rahe order (${active.size})",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = { showMap = true },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(
                                    horizontal = 12.dp, vertical = 6.dp
                                )
                            ) {
                                Icon(
                                    Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Map dekhen", fontSize = 12.5.sp)
                            }
                        }
                    }
                    items(active, key = { it.cloudId }) { order ->
                        ActiveOrderCard(order, viewModel) { onOpenOrder(order.cloudId) }
                    }
                }
                if (cancelled.isNotEmpty()) {
                    item {
                        Text(
                            "Radd ho gaye (${cancelled.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(cancelled, key = { it.cloudId }) { order ->
                        DeliveredOrderRow(order) { onOpenOrder(order.cloudId) }
                    }
                }
                if (delivered.isNotEmpty()) {
                    item {
                        Text(
                            "Deliver ho gaye (${delivered.size})",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(delivered, key = { it.cloudId }) { order ->
                        DeliveredOrderRow(order) { onOpenOrder(order.cloudId) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveOrderCard(order: RiderOrder, viewModel: RiderViewModel, onOpen: () -> Unit) {
    val context = LocalContext.current
    val shopLocation = rememberShopLocation(viewModel, order)
    var shopPhone by remember(order.cloudId) { mutableStateOf(order.shopPhone) }
    LaunchedEffect(order.cloudId) {
        if (shopPhone.isBlank()) shopPhone = viewModel.shopPhone(order)
    }
    val packed = order.orderStatus == OrderStatus.PACKED
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        order.shopName.ifBlank { "Dukaan" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${order.customerName.ifBlank { "Customer" }} • ${order.itemCount} item • " +
                            PriceFormat.formatPaise(order.totalPaise),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusChip(order.orderStatus)
            }
            Spacer(Modifier.height(12.dp))
            OrderProgress(order.orderStatus)
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (packed) SwooshOrangeLight else BrandBluePale,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (packed) {
"Agla step: dukaan jaakar dukaan-daar se pickup OTP lekar daalein"
                    } else {
                        "Agla step: customer ko deliver karein" +
                            if (order.isCod) " aur ${PriceFormat.formatPaise(order.totalPaise)} cash lein"
                            else ""
                    },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkText,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val callTarget = if (packed) shopPhone else order.customerPhone
                OutlinedButton(
                    onClick = { callNumber(context, callTarget) },
                    enabled = callTarget.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (packed) "Dukaan ko call" else "Customer ko call", fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = {
                        if (packed) {
                            openDirections(
                                context,
                                shopLocation?.first, shopLocation?.second,
                                order.shopName
                            )
                        } else {
                            openCustomerDirections(context, order)
                        }
                    },
                    // GPS ho to exact location, na ho to address se
                    // Maps search — button hamesha chalu.
                    enabled = packed ||
                        RiderOrderLogic.customerDirectionsUrl(order) != null ||
                        order.deliveryAddress.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (packed) "Dukaan ka rasta" else "रास्ता दिखाओ", fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!packed && RiderOrderLogic.customerDirectionsUrl(order) == null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Customer ki exact location is order me nahi hai — button address se map kholega, ya customer ko call karein.",
                    fontSize = 12.5.sp,
                    color = MutedText
                )
            }
        }
    }
}

/** Pack -> Pickup -> Raste me -> Deliver progress steps. */
@Composable
private fun OrderProgress(status: OrderStatus) {
    val labels = listOf("Pack", "Pickup", "Raste me", "Deliver")
    // doneCount = fully completed steps; the next step is "current".
    val doneCount = when (status) {
        OrderStatus.PACKED -> 1
        OrderStatus.OUT_FOR_DELIVERY -> 2
        OrderStatus.DELIVERED -> 4
        else -> 0
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        labels.forEachIndexed { index, label ->
            val done = index < doneCount
            val current = index == doneCount && status != OrderStatus.DELIVERED
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(56.dp)
            ) {
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                done -> SuccessGreen
                                current -> BrandBlue
                                else -> CardBorder
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (done) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            "${index + 1}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (current) Color.White else MutedText
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = if (done || current) FontWeight.Bold else FontWeight.Normal,
                    color = if (done || current) InkText else FaintText,
                    textAlign = TextAlign.Center
                )
            }
            if (index < labels.lastIndex) {
                Box(
                    Modifier
                        .weight(1f)
                        .padding(top = 12.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (index < doneCount) SuccessGreen else CardBorder)
                )
            }
        }
    }
}

@Composable
private fun DeliveredOrderRow(order: RiderOrder, onOpen: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(SuccessGreenLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = SuccessGreen,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    order.shopName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${order.customerName} • ${formatDateTime(order.updatedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    PriceFormat.formatPaise(order.totalPaise),
                    fontWeight = FontWeight.Bold,
                    color = InkText
                )
                Text(
                    "Kamayi ~${PriceFormat.formatPaise(RiderOrderLogic.feeEstimatePaise(order))}",
                    fontSize = 12.sp,
                    color = SuccessGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = FaintText,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

private fun formatDateTime(ms: Long): String =
    SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH).apply {
        timeZone = TimeZone.getTimeZone("Asia/Kolkata")
    }.format(Date(ms))

private fun formatDayLabel(dayStartMs: Long): String {
    val todayStart = RiderOrderLogic.startOfDayMs(System.currentTimeMillis())
    val dayMs = 24L * 60 * 60 * 1000
    return when (dayStartMs) {
        todayStart -> "Aaj"
        todayStart - dayMs -> "Kal"
        else -> SimpleDateFormat("EEE, d MMM", Locale.ENGLISH).apply {
            timeZone = TimeZone.getTimeZone("Asia/Kolkata")
        }.format(Date(dayStartMs))
    }
}

/**
 * Pickup/delivery OTP dalne ka ek jaisa professional card (Rohit,
 * 2026-12-17: box professional looking rakho, colour combination ka
 * dhyan rakho). Halka background, gehra heading text, 4 alag bade
 * OTP box (har ank ek box me, gol kone, halki parchaai, focus par
 * rangin border), aur band button halka grey + gehra text taaki band
 * haalat me bhi saaf padha jaye.
 */
@Composable
private fun OtpEntryCard(
    title: String,
    subtitle: String,
    fieldLabel: String,
    value: String,
    onValueChange: (String) -> Unit,
    buttonText: String,
    buttonEnabled: Boolean,
    onButtonClick: () -> Unit,
    containerColor: Color,
    borderColor: Color,
    headingColor: Color,
    accentColor: Color,
    warningText: String? = null
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                title,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = headingColor,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MutedText,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            Text(
                fieldLabel,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = InkText,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            // Ek hi hidden text field, dikhne me 4 alag bade box —
            // typing, backspace aur paste sab aam tareeke se chalta hai.
            BasicTextField(
                value = value,
                onValueChange = { onValueChange(it.filter { ch -> ch.isDigit() }.take(4)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                cursorBrush = SolidColor(Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        repeat(4) { index ->
                            val digit = value.getOrNull(index)
                            val isActive = focused && index == value.length.coerceAtMost(3)
                            val boxBorderColor = when {
                                isActive -> accentColor
                                digit != null -> borderColor
                                else -> CardBorder
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = CardSurface,
                                border = BorderStroke(
                                    if (isActive) 2.dp else 1.5.dp,
                                    boxBorderColor
                                ),
                                shadowElevation = if (isActive) 5.dp else 1.5.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(68.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (digit != null) {
                                        Text(
                                            digit.toString(),
                                            fontSize = 28.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = InkText,
                                            textAlign = TextAlign.Center
                                        )
                                    } else {
                                        Text(
                                            "•",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = FaintText,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            )
            if (warningText != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    warningText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NewOrderRed,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onButtonClick,
                enabled = buttonEnabled,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 3.dp,
                    pressedElevation = 5.dp,
                    disabledElevation = 0.dp
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SuccessGreen,
                    contentColor = Color.White,
                    disabledContainerColor = DisabledButtonContainer,
                    disabledContentColor = DisabledButtonContent
                )
            ) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(buttonText, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ------------------------------------------------------------ order detail

/**
 * Full-screen, live-bound order detail. Same actions and guards as the
 * old dialog: accept (pool), release with confirm (mine+PACKED),
 * delivery-OTP entry with the 5-try lock (mine+OUT_FOR_DELIVERY).
 * Neither OTP is ever displayed: pickup OTP dukaan-daar batata hai,
 * rider yahan dalta hai; delivery OTP customer batata hai.
 */
@Composable
private fun OrderDetailScreen(order: RiderOrder, viewModel: RiderViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val profile by viewModel.profile.collectAsState()
    val actionInFlight by viewModel.actionInFlight.collectAsState()
    val otpVersion by viewModel.otpAttemptsVersion.collectAsState()
    var deliveryOtp by remember(order.cloudId) { mutableStateOf("") }
    var pickupOtpInput by remember(order.cloudId) { mutableStateOf("") }
    var shopPhone by remember(order.cloudId) { mutableStateOf(order.shopPhone) }
    var confirmRelease by remember(order.cloudId) { mutableStateOf(false) }
    val shopLocation = rememberShopLocation(viewModel, order)
    LaunchedEffect(order.cloudId) {
        if (shopPhone.isBlank()) shopPhone = viewModel.shopPhone(order)
    }
    val isMine = order.riderId.isNotBlank() && order.riderId == profile?.uid
    val myOrders by viewModel.myOrders.collectAsState()
    val canAccept = RiderOrderLogic.canAcceptMore(myOrders)
    val otpLocked = remember(order.cloudId, otpVersion) { viewModel.otpLocked(order.cloudId) }
    val otpLeft = remember(order.cloudId, otpVersion) { viewModel.otpAttemptsLeft(order.cloudId) }
    val distanceText = RiderOrderLogic.formatDistanceKm(
        RiderOrderLogic.effectiveDistanceKm(order, shopLocation?.first, shopLocation?.second)
    )

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(color = AppBackground, modifier = Modifier.fillMaxSize()) {
          Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                // Detail header (below status bar)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(CardSurface)
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Wapas",
                            tint = InkText
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            order.shopName.ifBlank { "Dukaan" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Order • ${formatDateTime(order.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedText
                        )
                    }
                    StatusChip(order.orderStatus)
                    Spacer(Modifier.width(8.dp))
                }
                HorizontalDivider(color = CardBorder)

                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .imePadding()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Progress
                    DetailCard {
                        OrderProgress(order.orderStatus)
                    }

                    // Pickup section
                    DetailCard {
                        SectionTitle(Icons.Filled.Storefront, "Pickup — dukaan se lena hai")
                        Spacer(Modifier.height(8.dp))
                        Text(order.shopName.ifBlank { "Dukaan" }, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (distanceText != null) {
                            Text(
                                "Dukaan se customer tak doori: $distanceText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText
                            )
                        }
                        if (isMine && order.orderStatus == OrderStatus.PACKED) {
                            Spacer(Modifier.height(12.dp))
                            OtpEntryCard(
                                title = "🛵  Dukaan-daar se pickup OTP lekar daalein",
                                subtitle = "OTP sahi hote hi samaan aapke paas mana jayega aur customer ka 30 minute ka samay shuru ho jayega.",
                                fieldLabel = "4 digit pickup OTP",
                                value = pickupOtpInput,
                                onValueChange = { pickupOtpInput = it },
                                buttonText = "Samaan mil gaya — pickup karein",
                                buttonEnabled = !actionInFlight && pickupOtpInput.length == 4,
                                onButtonClick = { viewModel.pickupOrder(order, pickupOtpInput) },
                                containerColor = BrandBluePale,
                                borderColor = BrandBlueLight,
                                headingColor = BrandBlueDeep,
                                accentColor = BrandBlue
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { callNumber(context, shopPhone) },
                                enabled = shopPhone.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Dukaan ko call", fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    openDirections(
                                        context,
                                        shopLocation?.first, shopLocation?.second,
                                        order.shopName
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Dukaan ka rasta", fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    // Delivery section
                    DetailCard {
                        SectionTitle(Icons.Filled.LocationOn, "Delivery — customer ko dena hai")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            order.customerName.ifBlank { "Customer" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (order.customerPhone.isNotBlank()) {
                            Text(
                                order.customerPhone,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText
                            )
                        }
                        if (order.deliveryAddress.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(order.deliveryAddress, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { callNumber(context, order.customerPhone) },
                                enabled = order.customerPhone.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Customer ko call", fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { openCustomerDirections(context, order) },
                                // GPS ho to exact, na ho to address se
                                // Maps search — button hamesha chalu.
                                enabled = RiderOrderLogic.customerDirectionsUrl(order) != null ||
                                    order.deliveryAddress.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Customer location — रास्ता दिखाओ", fontSize = 12.5.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (RiderOrderLogic.customerDirectionsUrl(order) == null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Customer ki exact location is order me nahi hai — button address se map kholega, ya customer ko call karein.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText
                            )
                        }
                    }

                    // Items + bill
                    DetailCard {
                        SectionTitle(Icons.Filled.ShoppingBag, "Samaan (${order.itemCount} item)")
                        Spacer(Modifier.height(8.dp))
                        if (order.items.isEmpty()) {
                            Text(
                                "Samaan ki jaankari order me nahi hai — dukaan se confirm karein.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        for (item in order.items) {
                            Row(Modifier.fillMaxWidth()) {
                                Text(
                                    "${item.nameHi.ifBlank { item.nameEn }} x ${item.quantity}" +
                                        if (item.unit.isNotBlank()) " ${item.unit}" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    PriceFormat.formatPaise(item.totalPaise),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        HorizontalDivider(color = CardBorder)
                        Spacer(Modifier.height(8.dp))
                        if (order.subtotalPaise > 0 || order.deliveryFeePaise > 0) {
                            val smallFee = order.smallOrderFeePaise
                                .coerceIn(0L, order.deliveryFeePaise)
                            BillRow("Samaan", PriceFormat.formatPaise(order.subtotalPaise))
                            BillRow(
                                "Delivery charge",
                                PriceFormat.formatPaise(order.deliveryFeePaise - smallFee)
                            )
                            if (smallFee > 0) {
                                BillRow(
                                    "Chhota order shulk (₹99 se kam)",
                                    PriceFormat.formatPaise(smallFee)
                                )
                            }
                        }
                        BillRow(
                            "Kul",
                            PriceFormat.formatPaise(order.totalPaise),
                            bold = true
                        )
                        Spacer(Modifier.height(10.dp))
                        when {
                            order.isCod -> Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SuccessGreenLight,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "COD hai — customer se ${PriceFormat.formatPaise(order.totalPaise)} cash lena hai.",
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                            order.paymentMethod.isNotBlank() -> Text(
                                "Payment: ${order.paymentMethod} — kul " +
                                    PriceFormat.formatPaise(order.totalPaise),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            else -> Text(
                                "Payment ki jaankari order me nahi hai — kul " +
                                    "${PriceFormat.formatPaise(order.totalPaise)} customer se confirm karein.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    // Kamayi estimate
                    DetailCard {
                        SectionTitle(Icons.Filled.AccountBalanceWallet, "Aapki kamayi (andaaz)")
                        Spacer(Modifier.height(6.dp))
                        val kamayiDistanceKm = RiderOrderLogic.effectiveDistanceKm(
                            order, shopLocation?.first, shopLocation?.second
                        )
                        val bonus = RiderOrderLogic.distanceBonusPaise(kamayiDistanceKm)
                        Text(
                            if (bonus > 0) {
                                "Pehle 3 km ke ₹25 + uske baad ki doori ke " +
                                    "${PriceFormat.formatPaise(bonus)} = " +
                                    PriceFormat.formatPaise(RiderOrderLogic.feeEstimatePaise(kamayiDistanceKm))
                            } else {
                                "Pehle 3 km ke ₹25" +
                                    if (kamayiDistanceKm == null)
                                        " (doori ka data nahi hai, ₹8/km wala hissa nahi juda)"
                                    else ""
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (order.riderName.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Rider: ${order.riderName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedText
                            )
                        }
                    }

                    if (order.orderStatus == OrderStatus.CANCELLED) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = NewOrderRedLight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.WarningAmber,
                                    contentDescription = null,
                                    tint = NewOrderRed
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Ye order radd ho gaya hai — samaan na lein, na dein.",
                                    fontWeight = FontWeight.Bold,
                                    color = NewOrderRed,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    if (order.orderStatus == OrderStatus.DELIVERED && isMine) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SuccessGreenLight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = SuccessGreen
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "Ye order deliver ho gaya hai. Dhanyavaad!",
                                    fontWeight = FontWeight.Bold,
                                    color = SuccessGreen
                                )
                            }
                        }
                    }
                }

                // Sticky action bar
                val showActions = (!isMine && order.orderStatus == OrderStatus.PACKED) ||
                    (isMine && order.orderStatus == OrderStatus.PACKED) ||
                    (isMine && order.orderStatus == OrderStatus.OUT_FOR_DELIVERY)
                if (showActions) {
                    HorizontalDivider(color = CardBorder)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(CardSurface)
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when {
                            !isMine && order.orderStatus == OrderStatus.PACKED -> {
                                // Stay open after accept: the live order flips
                                // to mine and the pickup OTP box appears here.
                                if (!canAccept) {
                                    Text(
                                        "Pehle ye order pura karo — chal raha order " +
                                            "deliver kiye bina dusra order accept nahi hoga.",
                                        fontWeight = FontWeight.Bold,
                                        color = NewOrderRed
                                    )
                                }
                                Button(
                                    onClick = { viewModel.acceptOrder(order) },
                                    enabled = !actionInFlight && canAccept,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
                                ) {
                                    Icon(
                                        Icons.Filled.TwoWheeler,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "Accept karein",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            isMine && order.orderStatus == OrderStatus.PACKED -> {
                                OutlinedButton(
                                    onClick = { confirmRelease = true },
                                    enabled = !actionInFlight,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = NewOrderRed
                                    ),
                                    border = BorderStroke(1.dp, NewOrderRed)
                                ) {
                                    Text("Order chhodein", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            isMine && order.orderStatus == OrderStatus.OUT_FOR_DELIVERY -> {
                                if (otpLocked) {
                                    Text(
                                        "Bahut baar galat OTP dala gaya — ye order ab app se " +
                                            "deliver nahi hoga. Customer ko call karein, na mile " +
                                            "to dukaan ko call karke madad lein.",
                                        color = NewOrderRed,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                } else {
                                    // Stay open on a wrong OTP so the rider can retype.
                                    OtpEntryCard(
                                        title = "📦  Customer se delivery OTP lekar daalein",
                                        subtitle = "OTP sahi hote hi order delivered mana jayega.",
                                        fieldLabel = "4 digit delivery OTP",
                                        value = deliveryOtp,
                                        onValueChange = { deliveryOtp = it },
                                        buttonText = "Delivered karein",
                                        buttonEnabled = !actionInFlight && deliveryOtp.length == 4,
                                        onButtonClick = { viewModel.markDelivered(order, deliveryOtp) },
                                        containerColor = SuccessGreenLight,
                                        borderColor = SuccessGreenBorder,
                                        headingColor = SuccessGreen,
                                        accentColor = SuccessGreen,
                                        warningText = if (otpLeft < RiderOrderLogic.MAX_OTP_ATTEMPTS)
                                            "Galat OTP ke $otpLeft try aur bache hain." else null
                                    )
                                }
                                Text(
                                    "Madad: customer na mile ya OTP na de to pehle customer ko " +
                                        "call karein, phir dukaan ko. Samaan bina OTP ke na dein.",
                                    fontSize = 12.5.sp,
                                    color = MutedText
                                )
                            }
                        }
                    }
                }
            }
            // Accept/cancel popup detail dialog ke upar bhi dikhe.
            val detailPopup by viewModel.popup.collectAsState()
            OrderPopupOverlay(popup = detailPopup, onDismiss = { viewModel.dismissPopup(it) })
          }
        }
    }

    if (confirmRelease) {
        AlertDialog(
            onDismissRequest = { confirmRelease = false },
            title = { Text("Order chhod dein?") },
            text = {
                Text(
                    "Ye order wapas naye orders me chala jayega aur koi aur rider le sakega. " +
                        "Pakka chhodna hai?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRelease = false
                        viewModel.releaseOrder(order)
                        onClose()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NewOrderRed)
                ) { Text("Haan, chhod dein") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRelease = false }) { Text("Nahi") }
            }
        )
    }
}

@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun BillRow(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) InkText else MutedText,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = InkText
        )
    }
    Spacer(Modifier.height(4.dp))
}

// ------------------------------------------------------------------ kamayi

@Composable
private fun EarningsScreen(viewModel: RiderViewModel) {
    val myOrders by viewModel.myOrders.collectAsState()
    val myOrdersError by viewModel.myOrdersError.collectAsState()

    val now = System.currentTimeMillis()
    val startToday = RiderOrderLogic.startOfDayMs(now)
    val startWeek = startToday - 6L * 24 * 60 * 60 * 1000
    val weekCount = RiderOrderLogic.deliveredCountIn(myOrders, startWeek)
    val weekEarnings = RiderOrderLogic.earningsEstimatePaise(myOrders, startWeek)
    val todayCod = RiderOrderLogic.codCollectedPaise(myOrders, startToday)
    val totalCod = RiderOrderLogic.codCollectedPaise(myOrders)
    val todayToSubmit = (todayCod - viewModel.todayEarningsPaise).coerceAtLeast(0)
    val days = RiderOrderLogic.deliveredByDay(myOrders)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Kamayi", style = MaterialTheme.typography.headlineSmall)
        }
        myOrdersError?.let { error ->
            item { ErrorBanner(error, horizontalPadding = 0.dp) { viewModel.retryMyOrders() } }
        }
        item {
            // Aaj ka hero card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(BrandBlueDeep, BrandBlue, BrandBlueDark)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.AccountBalanceWallet,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Aaj ki kamayi (andaaz)",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        PriceFormat.formatPaise(viewModel.todayEarningsPaise),
                        color = Color.White,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        "Aaj ${viewModel.todayDeliveredCount} order deliver hue",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 14.sp
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = "Is hafte kamayi",
                    value = PriceFormat.formatPaise(weekEarnings),
                    icon = Icons.Filled.Schedule,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Is hafte delivery",
                    value = "$weekCount",
                    icon = Icons.Filled.CheckCircle,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(
                    label = "Kul kamayi",
                    value = PriceFormat.formatPaise(viewModel.totalEarningsPaise),
                    icon = Icons.Filled.AccountBalanceWallet,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    label = "Kul delivery",
                    value = "${viewModel.totalDeliveredCount}",
                    icon = Icons.Filled.Inventory2,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            DetailCard {
                SectionTitle(Icons.Filled.ShoppingBag, "COD cash hisaab")
                Spacer(Modifier.height(10.dp))
                BillRow("Aaj customer se cash liya", PriceFormat.formatPaise(todayCod))
                BillRow("Aaj jama karna hai (andaaz)", PriceFormat.formatPaise(todayToSubmit), bold = true)
                BillRow("Kul cash liya (ab tak)", PriceFormat.formatPaise(totalCod))
                Text(
                    "Jama karna hai = cash liya − aapki kamayi. Asal hisaab GoVinto team se hoga.",
                    fontSize = 12.5.sp,
                    color = MutedText
                )
            }
        }
        if (days.isEmpty()) {
            item {
                DetailCard {
                    SectionTitle(Icons.Filled.Schedule, "Roz ka hisaab")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Abhi koi delivery nahi hui hai. Pehla order deliver karte hi " +
                            "roz ki kamayi yahan dikhegi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText
                    )
                }
            }
        }
        if (days.isNotEmpty()) {
            item {
                Text(
                    "Roz ka hisaab",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(days, key = { it.dayStartMs }) { day ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, CardBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                formatDayLabel(day.dayStartMs),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "${day.deliveredCount} delivery" +
                                    if (day.codCollectedPaise > 0)
                                        " • cash ${PriceFormat.formatPaise(day.codCollectedPaise)}"
                                    else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText
                            )
                        }
                        Text(
                            PriceFormat.formatPaise(day.earningsPaise),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SuccessGreen
                        )
                    }
                }
            }
        }
        item {
            Text(
                "Har delivered order par pehle 3 km ke ₹25 milte hain, uske baad " +
                    "har km par ₹8 andaaz se judta hai. Ye andaaz hai — asal bhugtan " +
                    "GoVinto team ke hisaab se hoga.",
                fontSize = 12.5.sp,
                color = MutedText,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
        }
    }
}

// ----------------------------------------------------------------- profile

@Composable
private fun ProfileScreen(viewModel: RiderViewModel) {
    val profile by viewModel.profile.collectAsState()
    val profileError by viewModel.profileError.collectAsState()
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone ?: "") }
    val actionInFlight by viewModel.actionInFlight.collectAsState()
    var confirmLogout by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Profile", style = MaterialTheme.typography.headlineSmall)
        profileError?.let { ErrorBanner(it, horizontalPadding = 0.dp) { viewModel.retryProfile() } }

        DetailCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(BrandBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        (profile?.name?.trim()?.firstOrNull()?.uppercase() ?: "R"),
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        profile?.name?.ifBlank { "Rider" } ?: "Rider",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (profile?.phone.isNullOrBlank()) "Mobile: abhi nahi joda gaya"
                        else "Mobile: +91 ${profile?.phone}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (profile?.approved == true) SuccessGreenLight
                        else SwooshOrangeLight
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (profile?.approved == true) Icons.Filled.CheckCircle
                                else Icons.Filled.HourglassTop,
                                contentDescription = null,
                                tint = if (profile?.approved == true) SuccessGreen
                                else SwooshOrangeDark,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (profile?.approved == true) "Approved rider"
                                else "Approval pending",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (profile?.approved == true) SuccessGreen
                                else SwooshOrangeDark
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (profile?.approved == true)
                    "Approval mil gaya hai — aap orders le sakte hain."
                else
                    "GoVinto team ke approval ke baad orders dikhenge.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedText
            )
        }

        DetailCard {
            SectionTitle(Icons.Filled.Phone, "Mobile number")
            Spacer(Modifier.height(6.dp))
            Text(
                "Mobile number yahan se jodein, taaki dukaan/customer " +
                    "aapko call kar sakein.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedText
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(10) },
                label = { Text("Mobile number") },
                prefix = { Text("+91 ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                isError = phone.isNotEmpty() && phone.length != 10,
                supportingText = {
                    Text(
                        if (phone.isNotEmpty() && phone.length != 10)
                            "10 digit ka mobile number daalein (${phone.length}/10)"
                        else "10 digit ka number, bina +91 ke"
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { viewModel.updatePhone(phone) },
                enabled = !actionInFlight && phone.length == 10 &&
                    phone != (profile?.phone ?: ""),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
            ) {
                Text(
                    if (actionInFlight) "Save ho raha hai…"
                    else if (profile?.phone.isNullOrBlank()) "Mobile jodein" else "Mobile badlein",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        DetailCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Online / Offline", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (profile?.isOnline == true)
                            "Online hain — naye order ke notification aayenge."
                        else
                            "Offline hain — notification nahi aayenge. App kholne par " +
                                "order list phir bhi dekh sakte hain.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedText
                    )
                }
                Switch(
                    checked = profile?.isOnline == true,
                    enabled = !actionInFlight,
                    onCheckedChange = { viewModel.setOnline(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = SuccessGreen
                    )
                )
            }
        }

        DetailCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = null,
                    tint = BrandBlue,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "App version",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    BuildConfig.VERSION_NAME,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MutedText
                )
            }
        }

        OutlinedButton(
            onClick = { confirmLogout = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = NewOrderRed),
            border = BorderStroke(1.dp, NewOrderRed)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Logout", fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Logout karein?") },
            text = {
                Text(
                    "Logout karne par aap Offline ho jayenge aur naye order ke " +
                        "notification nahi aayenge."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLogout = false
                        viewModel.signOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NewOrderRed)
                ) { Text("Haan, logout karein") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Nahi") }
            }
        )
    }
}
