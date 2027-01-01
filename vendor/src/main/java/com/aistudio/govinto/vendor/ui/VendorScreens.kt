package com.aistudio.govinto.vendor.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.aistudio.govinto.vendor.R
import com.aistudio.govinto.vendor.data.OrderStatus
import com.aistudio.govinto.vendor.data.PriceFormat
import com.aistudio.govinto.vendor.data.Shop
import com.aistudio.govinto.vendor.data.ShopLocationHelper
import com.aistudio.govinto.vendor.data.ShopLogic
import com.aistudio.govinto.vendor.data.ShopProduct
import com.aistudio.govinto.vendor.data.VendorOrder
import com.aistudio.govinto.vendor.ui.theme.NewOrderRed
import com.aistudio.govinto.vendor.ui.theme.BrandBlue
import com.aistudio.govinto.vendor.ui.theme.BrandBlueLight
import com.aistudio.govinto.vendor.ui.theme.GoVintoBackground
import com.aistudio.govinto.vendor.ui.theme.GoVintoBg
import com.aistudio.govinto.vendor.ui.theme.DarkNavy
import com.aistudio.govinto.vendor.ui.theme.SuccessGreen
import java.io.File

@Composable
fun VendorApp(
    viewModel: VendorViewModel = viewModel(),
    notificationOrderId: String? = null,
    openOrders: Boolean = false,
    onNotificationHandled: () -> Unit = {}
) {
    val lang by viewModel.lang.collectAsState()
    val screen by viewModel.screen.collectAsState()
    val user by viewModel.user.collectAsState()
    val shop by viewModel.shop.collectAsState()
    val message by viewModel.message.collectAsState()
    val newArrived by viewModel.newOrderArrived.collectAsState()
    val orderPopup by viewModel.orderPopup.collectAsState()
    val newCount by viewModel.newOrderCount.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val syncError by viewModel.syncError.collectAsState()
    val s = { key: String -> VendorStrings.s(key, lang) }

    // Notification tap: open Orders (and the tapped order when loaded).
    LaunchedEffect(notificationOrderId, openOrders) {
        if (openOrders || notificationOrderId != null) {
            viewModel.handleNotificationTap(notificationOrderId)
            onNotificationHandled()
        }
    }

    // MJ-2: system back walks back one step (order detail -> orders,
    // product edit -> products) instead of exiting the app.
    BackHandler(enabled = screen == VendorScreen.ORDER_DETAIL || screen == VendorScreen.PRODUCT_EDIT) {
        if (screen == VendorScreen.ORDER_DETAIL) viewModel.goTo(VendorScreen.ORDERS)
        else viewModel.goTo(VendorScreen.PRODUCTS)
    }

    // Splash: logo + naam + tagline, Customer app jaisa. Notification se
    // khula ho to splash nahi dikhega — order turant khulna chahiye.
    var showSplash by remember { mutableStateOf(!openOrders && notificationOrderId == null) }
    LaunchedEffect(Unit) {
        if (showSplash) {
            delay(2500)
            showSplash = false
        }
    }
    if (showSplash) {
        VendorSplash(lang)
        return
    }

    // Popup overlay ke liye poori screen ka Box; popup sirf apne card
    // jitni jagah leta hai, neeche ka content/button block nahi hota.
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            VendorTopBar(
                title = when (screen) {
                    VendorScreen.LOGIN -> s("loginTitle")
                    VendorScreen.SHOP -> s("myShop")
                    VendorScreen.ORDERS -> s("orders")
                    VendorScreen.ORDER_DETAIL -> s("orderDetail")
                    VendorScreen.PRODUCTS -> s("products")
                    VendorScreen.PRODUCT_EDIT -> s("editProduct")
                },
                showBack = screen == VendorScreen.ORDER_DETAIL || screen == VendorScreen.PRODUCT_EDIT,
                onBack = {
                    if (screen == VendorScreen.ORDER_DETAIL) viewModel.goTo(VendorScreen.ORDERS)
                    else viewModel.goTo(VendorScreen.PRODUCTS)
                },
                lang = lang,
                onToggleLang = { viewModel.setLanguage(if (lang == "hi") "en" else "hi") },
                showSignOut = user != null && screen != VendorScreen.LOGIN,
                onSignOut = { viewModel.signOut() }
            )
        },
        bottomBar = {
            if (user != null && shop != null) {
                VendorBottomBar(
                    screen = screen,
                    newCount = newCount,
                    lang = lang,
                    onOrders = { viewModel.goTo(VendorScreen.ORDERS) },
                    onProducts = { viewModel.goTo(VendorScreen.PRODUCTS) },
                    onShop = { viewModel.goTo(VendorScreen.SHOP) }
                )
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).imePadding()) {
            // Listener failure: user-facing error + retry, never a crash
            // or a silently blank screen.
            syncError?.let { errorText ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = NewOrderRed),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(errorText, color = Color.White, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.retrySync() }) {
                            Text(s("retry"), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
            when (screen) {
                VendorScreen.LOGIN -> LoginScreen(viewModel, lang)
                VendorScreen.SHOP -> ShopScreen(viewModel, lang)
                VendorScreen.ORDERS -> OrdersScreen(viewModel, lang, newArrived)
                VendorScreen.ORDER_DETAIL -> OrderDetailScreen(viewModel, lang)
                VendorScreen.PRODUCTS -> ProductsScreen(viewModel, lang)
                VendorScreen.PRODUCT_EDIT -> ProductEditScreen(viewModel, lang)
            }
            if (busy) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(shape = RoundedCornerShape(20.dp)) {
                        Column(
                            Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = BrandBlue)
                            Text(s("loading"), fontWeight = FontWeight.Bold, color = DarkNavy)
                        }
                    }
                }
            }
            }
        }
    }

    // Naya order / cancel popup — upar se slide, sound ke saath.
    orderPopup?.let { event ->
        OrderPopupOverlay(
            event = event,
            lang = lang,
            modifier = Modifier.align(Alignment.TopCenter),
            onDismiss = { viewModel.dismissOrderPopup(event.seq) },
            onTap = { viewModel.openPopupOrder(event) }
        )
    }
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissMessage() },
            text = { Text(text) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissMessage() }) {
                    Text(s("ok"))
                }
            }
        )
    }
}

@Composable
private fun VendorSplash(lang: String) {
    Column(
        modifier = Modifier.fillMaxSize().background(Color.White).statusBarsPadding()
            .navigationBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painterResource(R.drawable.govinto_logo),
            contentDescription = "GoVinto",
            modifier = Modifier.size(104.dp).clip(RoundedCornerShape(28.dp))
        )
        Spacer(Modifier.height(18.dp))
        Row {
            Text("Go", fontWeight = FontWeight.Black, fontSize = 44.sp, color = BrandBlue)
            Text("Vinto", fontWeight = FontWeight.Black, fontSize = 44.sp, color = DarkNavy)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (lang == "hi") "दुकानदार ऐप" else "Shopkeeper App",
            fontWeight = FontWeight.Bold, fontSize = 17.sp, color = BrandBlue
        )
        Spacer(Modifier.height(4.dp))
        Text(
            if (lang == "hi") "स्मार्ट खरीदारी, स्मार्ट जीवन" else "Smart shopping, smart life",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Khaali haalat bhi card me — khula text kahin nahi. */
@Composable
private fun EmptyCard(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = BrandBlueLight, contentColor = DarkNavy)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(44.dp))
            Text(
                text, color = DarkNavy, fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VendorTopBar(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    lang: String,
    onToggleLang: () -> Unit,
    showSignOut: Boolean,
    onSignOut: () -> Unit
) {
    // Brand header (reference design): logo + GoVinto + tagline on top,
    // screen title below.
    Column(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painterResource(R.drawable.govinto_logo),
                contentDescription = "GoVinto",
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row {
                    Text("Go", fontWeight = FontWeight.Black, fontSize = 19.sp, color = BrandBlue)
                    Text("Vinto", fontWeight = FontWeight.Black, fontSize = 19.sp, color = DarkNavy)
                }
                Text(
                    if (lang == "hi") "स्मार्ट खरीदारी, स्मार्ट जीवन" else "Smart shopping, smart life",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onToggleLang) {
                Text(if (lang == "hi") "EN" else "हिंदी")
            }
            if (showSignOut) {
                var confirmSignOut by remember { mutableStateOf(false) }
                if (confirmSignOut) {
                    AlertDialog(
                        onDismissRequest = { confirmSignOut = false },
                        title = { Text(VendorStrings.s("signOut", lang), fontWeight = FontWeight.Bold) },
                        text = { Text(VendorStrings.s("signOutConfirm", lang)) },
                        confirmButton = {
                            TextButton(onClick = { confirmSignOut = false; onSignOut() }) {
                                Text(VendorStrings.s("signOut", lang), color = NewOrderRed, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmSignOut = false }) {
                                Text(VendorStrings.s("cancel", lang))
                            }
                        }
                    )
                }
                IconButton(onClick = { confirmSignOut = true }) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Sign out")
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = DarkNavy, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    Modifier.width(48.dp).height(4.dp)
                        .clip(RoundedCornerShape(2.dp)).background(BrandBlue)
                )
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun VendorBottomBar(
    screen: VendorScreen,
    newCount: Int,
    lang: String,
    onOrders: () -> Unit,
    onProducts: () -> Unit,
    onShop: () -> Unit
) {
    val s = { key: String -> VendorStrings.s(key, lang) }
    Column(Modifier.background(Color.White).navigationBarsPadding()) {
    HorizontalDivider(color = BrandBlueLight)
    NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
        NavigationBarItem(
            selected = screen == VendorScreen.ORDERS || screen == VendorScreen.ORDER_DETAIL,
            onClick = onOrders,
            icon = {
                BadgedBox(
                    badge = { if (newCount > 0) Badge { Text(newCount.toString()) } }
                ) { Icon(Icons.Default.ShoppingCart, contentDescription = s("orders")) }
            },
            label = { Text(s("orders"), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(selectedIconColor = BrandBlue, selectedTextColor = BrandBlue, indicatorColor = BrandBlueLight)
        )
        NavigationBarItem(
            selected = screen == VendorScreen.PRODUCTS || screen == VendorScreen.PRODUCT_EDIT,
            onClick = onProducts,
            icon = { Icon(Icons.Default.Inventory, contentDescription = s("products")) },
            label = { Text(s("products"), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(selectedIconColor = BrandBlue, selectedTextColor = BrandBlue, indicatorColor = BrandBlueLight)
        )
        NavigationBarItem(
            selected = screen == VendorScreen.SHOP,
            onClick = onShop,
            icon = { Icon(Icons.Default.Store, contentDescription = s("myShop")) },
            label = { Text(s("myShop"), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(selectedIconColor = BrandBlue, selectedTextColor = BrandBlue, indicatorColor = BrandBlueLight)
        )
    }
    }
}

@Composable
private fun LoginScreen(viewModel: VendorViewModel, lang: String) {
    val s = { key: String -> VendorStrings.s(key, lang) }
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            painterResource(R.drawable.govinto_logo),
            contentDescription = "GoVinto",
            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp))
        )
        Spacer(Modifier.height(16.dp))
        Text(s("loginTitle"), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(s("loginSubtitle"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        val busy by viewModel.busy.collectAsState()
        Button(
            onClick = { viewModel.signIn() },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White
                )
                Spacer(Modifier.width(10.dp))
                Text(s("loading"), fontWeight = FontWeight.Bold)
            } else {
                Text(s("signInGoogle"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

fun statusLabel(status: OrderStatus, lang: String): String = when (status) {
    OrderStatus.PLACED -> VendorStrings.s("statusNew", lang)
    OrderStatus.ACCEPTED -> VendorStrings.s("statusAccepted", lang)
    OrderStatus.PACKED -> VendorStrings.s("statusPacked", lang)
    OrderStatus.OUT_FOR_DELIVERY -> VendorStrings.s("statusOut", lang)
    OrderStatus.DELIVERED -> VendorStrings.s("statusDelivered", lang)
    OrderStatus.CANCELLED -> VendorStrings.s("statusCancelled", lang)
    OrderStatus.UNKNOWN -> VendorStrings.s("statusUnknown", lang)
}

fun statusColor(status: OrderStatus): Color = when (status) {
    OrderStatus.PLACED -> NewOrderRed
    OrderStatus.ACCEPTED -> Color(0xFF8A6D00)
    OrderStatus.PACKED -> Color(0xFF1565C0)
    OrderStatus.OUT_FOR_DELIVERY -> Color(0xFF6A1B9A)
    OrderStatus.DELIVERED -> SuccessGreen
    OrderStatus.CANCELLED -> Color.Gray
    OrderStatus.UNKNOWN -> Color.Gray
}

fun formatTime(millis: Long): String {
    // Samay hamesha IST me — phone ka timezone kuch bhi ho.
    val format = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.ENGLISH)
    format.timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
    return format.format(java.util.Date(millis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShopScreen(viewModel: VendorViewModel, lang: String) {
    val shop by viewModel.shop.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val shopToggleBusy by viewModel.shopToggleBusy.collectAsState()
    val s = { key: String -> VendorStrings.s(key, lang) }
    val context = LocalContext.current
    // Profile-first: once a shop exists, its details are shown read-only.
    // The form opens only on Edit, and saving returns to the profile view —
    // so an accidental tap can never change shop details.
    var editing by remember(shop?.cloudId) { mutableStateOf(shop == null) }
    // Keyed on the shop id AND editing, so entering edit mode refills the
    // form from the saved shop and cancelling discards unsaved edits.
    var nameEn by remember(shop?.cloudId, editing) { mutableStateOf(shop?.nameEn.orEmpty()) }
    var nameHi by remember(shop?.cloudId, editing) { mutableStateOf(shop?.nameHi.orEmpty()) }
    var ownerName by remember(shop?.cloudId, editing) { mutableStateOf(shop?.ownerName.orEmpty()) }
    var phone by remember(shop?.cloudId, editing) { mutableStateOf(shop?.phone.orEmpty()) }
    // Category is always one of the customer app's canonical chips.
    var category by remember(shop?.cloudId, editing) {
        mutableStateOf(ShopLogic.canonicalCategory(shop?.category.orEmpty()))
    }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var isOpen by remember(shop?.cloudId, editing) { mutableStateOf(shop?.isOpen ?: true) }
    // Service-area gate: the shop's registered GPS point (8 km radius).
    var shopLat by remember(shop?.cloudId, editing) { mutableStateOf(shop?.shopLat) }
    var shopLng by remember(shop?.cloudId, editing) { mutableStateOf(shop?.shopLng) }
    var locationStatus by remember { mutableStateOf("") }
    var pickedShopPhotoUri by remember(shop?.cloudId, editing) { mutableStateOf<Uri?>(null) }
    val pickShopPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pickedShopPhotoUri = uri
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) {
            locationStatus = s("locationPermissionNeeded")
            return@rememberLauncherForActivityResult
        }
        val found = ShopLocationHelper.lastKnownLocation(context)
        if (found == null) {
            locationStatus = s("locationFailed")
        } else {
            shopLat = found.lat
            shopLng = found.lng
            locationStatus = s("locationSet")
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (shop == null) {
            EmptyCard(Icons.Default.Store, s("shopNotSetup"))
        }
        if (shop != null && !editing) {
            ShopProfileView(
                shop = shop!!, s = s, lang = lang,
                toggleBusy = shopToggleBusy,
                onToggleOpen = { viewModel.setShopOpen(it) },
                onEdit = { editing = true }
            )
        } else {
            // Dukaan ki photo — customer app ke card par yahi dikhegi.
            val shopPhotoPreview = pickedShopPhotoUri?.toString() ?: shop?.photoUrl.orEmpty()
            if (shopPhotoPreview.isNotBlank()) {
                AsyncImage(model = shopPhotoPreview, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)))
            }
            OutlinedButton(onClick = { pickShopPhoto.launch("image/*") }, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (lang == "hi") "दुकान की फोटो चुनें" else "Choose shop photo")
            }
            OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text(s("shopNameEn")) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            OutlinedTextField(value = nameHi, onValueChange = { nameHi = it }, label = { Text(s("shopNameHi")) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
            OutlinedTextField(
                value = ownerName, onValueChange = { ownerName = it },
                label = { Text(s("ownerName")) },
                isError = ownerName.isBlank(),
                supportingText = { if (ownerName.isBlank()) Text(s("ownerRequired")) },
                modifier = Modifier.fillMaxWidth()
            )
            val phoneValid = ShopLogic.normalizeIndianMobile(phone) != null
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13) },
                label = { Text(s("phone")) },
                isError = phone.isNotBlank() && !phoneValid,
                // Always explain an invalid/empty phone: Save stays
                // disabled until it is a valid 10-digit number, and a
                // silently dead Save button reads as "toggle broken".
                supportingText = { if (!phoneValid) Text(s("invalidPhone")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )
            // Area/pata haath se nahi likha jata (Rohit, 2026-12-17):
            // naam dukaan ke GPS location se apne aap padta hai.
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BrandBlueLight, contentColor = DarkNavy)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = BrandBlue)
                    Spacer(Modifier.width(10.dp))
                    Text(s("areaFromGpsNote"), style = MaterialTheme.typography.bodySmall, color = DarkNavy)
                }
            }
            // Dropdown of canonical customer-chip categories — free text
            // (or Hindi) here would make the shop unfilterable.
            ExposedDropdownMenuBox(
                expanded = categoryMenuOpen,
                onExpandedChange = { categoryMenuOpen = it }
            ) {
                OutlinedTextField(
                    value = categoryLabel(category, lang),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(s("category")) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuOpen) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                )
                ExposedDropdownMenu(
                    expanded = categoryMenuOpen,
                    onDismissRequest = { categoryMenuOpen = false }
                ) {
                    ShopLogic.CATEGORIES.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(categoryLabel(option, lang)) },
                            onClick = {
                                category = option
                                categoryMenuOpen = false
                            }
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s("openShop"), modifier = Modifier.weight(1f))
                Switch(checked = isOpen, onCheckedChange = { isOpen = it })
            }
            if (!isOpen) {
                Text(s("closedNote"), style = MaterialTheme.typography.bodySmall, color = NewOrderRed)
            }
            // Service-area gate: register the shop's GPS point once — orders are
            // only taken within 8 km of it. Old shops without a location show a
            // warning until the shopkeeper sets one.
            if (shop != null && shop?.shopLat == null) {
                Text(s("locationMissingWarning"), style = MaterialTheme.typography.bodySmall, color = NewOrderRed)
            }
            Text(s("deliveryRadiusNote"), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (shopLat != null && shopLng != null) "${s("locationSet")} (${"%.4f".format(shopLat)}, ${"%.4f".format(shopLng)})"
                    else s("locationNotSet"),
                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(onClick = { locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION) }) {
                    Text(s("useMyLocation"))
                }
            }
            if (locationStatus.isNotBlank()) {
                Text(locationStatus, style = MaterialTheme.typography.bodySmall)
            }
            if (shop != null) {
                OutlinedButton(
                    onClick = { editing = false },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(s("cancel"))
                }
            }
            val phoneValidForSave = ShopLogic.normalizeIndianMobile(phone) != null
            Button(
                onClick = {
                    val existing = shop
                    // Leave edit mode ONLY on success: a failed save keeps
                    // this form (and the typed edits) on screen.
                    viewModel.saveShop(
                        Shop(
                            id = existing?.id ?: 0,
                            cloudId = existing?.cloudId.orEmpty(),
                            ownerUid = existing?.ownerUid.orEmpty(),
                            nameEn = nameEn.trim(),
                            nameHi = nameHi.trim(),
                            ownerName = ownerName.trim(),
                            phone = ShopLogic.normalizeIndianMobile(phone) ?: phone.trim(),
                            // Save par ViewModel GPS se area bharta hai.
                            area = "",
                            address = "",
                            category = category,
                            isOpen = isOpen,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                            shopLat = shopLat,
                            shopLng = shopLng,
                            deliveryRadiusKm = existing?.deliveryRadiusKm ?: 8.0,
                            photoUrl = existing?.photoUrl.orEmpty()
                        ),
                        pickedShopPhotoUri?.toString().orEmpty()
                    ) { success -> if (success) editing = false }
                },
                enabled = !busy &&
                    (nameEn.isNotBlank() || nameHi.isNotBlank()) &&
                    ownerName.isNotBlank() && phoneValidForSave &&
                    // GPS location zaroori hai — usi se area naam padta hai.
                    shopLat != null && shopLng != null,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(10.dp))
                }
                Text(s("saveShop"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

/** Read-only profile card for a registered shop. The open/closed
 *  toggle is the one live control here: it persists immediately
 *  (partial Firestore update), unlike the edit form below it. */
@Composable
private fun ShopProfileView(
    shop: Shop,
    s: (String) -> String,
    lang: String,
    toggleBusy: Boolean,
    onToggleOpen: (Boolean) -> Unit,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (shop.photoUrl.isNotBlank()) {
                AsyncImage(model = shop.photoUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)))
            }
            Text(shop.nameEn.ifBlank { shop.nameHi }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = DarkNavy, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (shop.nameHi.isNotBlank() && shop.nameEn.isNotBlank()) {
                Text(shop.nameHi, style = MaterialTheme.typography.bodyMedium)
            }
            HorizontalDivider()
            ProfileRow(label = s("ownerName"), value = shop.ownerName)
            ProfileRow(label = s("phone"), value = shop.phone)
            if (shop.area.isNotBlank()) ProfileRow(label = s("area"), value = shop.area)
            ProfileRow(label = s("category"), value = categoryLabel(ShopLogic.canonicalCategory(shop.category), lang))
            // Commission card — dukaan-daar ko apni category ki dar saaf dikhe.
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = BrandBlueLight, contentColor = DarkNavy)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            s("commissionRate"),
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandBlue,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        ShopLogic.commissionPercentLabel(shop.category),
                        fontWeight = FontWeight.Black,
                        color = DarkNavy,
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        if (ShopLogic.COMMISSION_LAUNCH_HALF)
                            s("commissionLaunchNote").replace("{base}", ShopLogic.commissionBasePercentLabel(shop.category))
                        else
                            s("commissionNote"),
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkNavy
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (shop.isOpen) s("openShop") else s("closedNote"),
                    color = if (shop.isOpen) SuccessGreen else NewOrderRed,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = shop.isOpen,
                    onCheckedChange = onToggleOpen,
                    enabled = !toggleBusy
                )
            }
            Text(s("deliveryRadiusNote"), style = MaterialTheme.typography.bodySmall)
            Text(
                if (shop.shopLat != null && shop.shopLng != null) "${s("locationSet")} (${"%.4f".format(shop.shopLat)}, ${"%.4f".format(shop.shopLng)})"
                else s("locationNotSet"),
                style = MaterialTheme.typography.bodySmall
            )
            if (shop.shopLat == null) {
                Text(s("locationMissingWarning"), style = MaterialTheme.typography.bodySmall, color = NewOrderRed)
            }
        }
    }
    OutlinedButton(
        onClick = onEdit,
        modifier = Modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Icon(Icons.Filled.Edit, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(s("editShop"))
    }
}

@Composable
private fun ProfileRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Display label for a canonical category value (stored value stays English). */
private fun categoryLabel(category: String, lang: String): String {
    if (lang != "hi") return category
    return when (category) {
        "Grocery" -> "किराना (Grocery)"
        "Vegetables" -> "सब्ज़ी (Vegetables)"
        "General Store" -> "जनरल स्टोर (General Store)"
        "Pharmacy" -> "दवाखाना (Pharmacy)"
        "Bakery" -> "बेकरी (Bakery)"
        "Electronics" -> "इलेक्ट्रॉनिक्स (Electronics)"
        else -> "अन्य (Other)"
    }
}

@Composable
private fun OrdersScreen(viewModel: VendorViewModel, lang: String, newArrived: Boolean) {
    val orders by viewModel.orders.collectAsState()
    val shop by viewModel.shop.collectAsState()
    val s = { key: String -> VendorStrings.s(key, lang) }

    if (shop == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyCard(Icons.Default.Store, s("shopNotSetup"))
        }
        return
    }

    GoVintoBackground(GoVintoBg.Orders) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = BrandBlueLight, contentColor = DarkNavy),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = BrandBlue)
                Spacer(Modifier.width(8.dp))
                Text(s("liveNote"), style = MaterialTheme.typography.bodySmall, color = DarkNavy, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
        if (newArrived) {
            Card(
                colors = CardDefaults.cardColors(containerColor = NewOrderRed),
                modifier = Modifier.fillMaxWidth().clickable { viewModel.dismissNewOrderBanner() }
            ) {
                Text(
                    s("newOrder"),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        if (orders.isEmpty()) {
            EmptyCard(Icons.Default.ShoppingCart, s("noOrders"))
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
            ) {
                items(orders, key = { it.cloudId }) { order ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { viewModel.openOrderDetail(order) },
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(48.dp).clip(CircleShape).background(BrandBlueLight),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = BrandBlue)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    order.customerName.ifBlank { s("customer") },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    PriceFormat.formatPaise(order.totalPaise),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = BrandBlue,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.AccessTime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(formatTime(order.createdAt), style = MaterialTheme.typography.bodySmall)
                                }
                                if (order.orderStatus == OrderStatus.PLACED) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        s("newOrder"),
                                        color = NewOrderRed,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            StatusChip(order.orderStatus, lang)
                        }
                    }
                }
            }
        }
    }
    }
}

/** Status pill (reference design): tinted background, strong text. */
@Composable
private fun StatusChip(status: OrderStatus, lang: String) {
    val bg: Color = when (status) {
        OrderStatus.DELIVERED -> SuccessGreen.copy(alpha = 0.15f)
        OrderStatus.CANCELLED -> Color.Gray.copy(alpha = 0.15f)
        OrderStatus.PLACED -> NewOrderRed.copy(alpha = 0.12f)
        else -> BrandBlueLight
    }
    val fg: Color = when (status) {
        OrderStatus.DELIVERED -> SuccessGreen
        OrderStatus.CANCELLED -> Color.Gray
        OrderStatus.PLACED -> NewOrderRed
        else -> BrandBlue
    }
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(statusLabel(status, lang), color = fg, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun OrderDetailScreen(viewModel: VendorViewModel, lang: String) {
    val order by viewModel.selectedOrder.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val s = { key: String -> VendorStrings.s(key, lang) }
    val context = LocalContext.current

    val current = order ?: run {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text(s("noOrders"))
        }
        return
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s("customer"), fontWeight = FontWeight.Bold, color = DarkNavy, modifier = Modifier.weight(1f))
                    StatusChip(current.orderStatus, lang)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(current.customerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (current.customerPhone.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Phone, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(current.customerPhone)
                    }
                }
                if (current.deliveryAddress.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(current.deliveryAddress)
                    }
                }
                Text(formatTime(current.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(s("orderItems"), fontWeight = FontWeight.Bold, color = DarkNavy, fontSize = 16.sp)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (item in current.items) {
                    val name = if (lang == "hi") item.nameHi.takeIf { it.isNotBlank() } ?: item.nameEn
                        else item.nameEn.takeIf { it.isNotBlank() } ?: item.nameHi
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("$name x ${item.quantity}", modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.width(12.dp))
                        Text(PriceFormat.formatPaise(item.totalPaise), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = BrandBlueLight, contentColor = DarkNavy)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Fee split: items subtotal + delivery fee = total, so the item
                // sum always reconciles with what the customer pays.
                val itemsSubtotal = if (current.subtotalPaise > 0) current.subtotalPaise
                    else current.items.sumOf { it.totalPaise }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(s("itemsSubtotal"), modifier = Modifier.weight(1f))
                    Text(PriceFormat.formatPaise(itemsSubtotal))
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(s("deliveryFee"), modifier = Modifier.weight(1f))
                    Text(
                        if (current.deliveryFeePaise > 0) PriceFormat.formatPaise(current.deliveryFeePaise)
                        else s("freeDelivery")
                    )
                }
                current.deliveryDistanceKm?.let { km ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(s("distanceKm"), modifier = Modifier.weight(1f))
                        Text("%.1f km".format(km))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(s("total"), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(PriceFormat.formatPaise(current.totalPaise), fontWeight = FontWeight.Bold)
                }
                if (current.paymentMethod.isNotBlank()) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(s("paymentMethod"), modifier = Modifier.weight(1f))
                        Text(current.paymentMethod)
                    }
                }
                if (current.paymentMethod.equals("COD", ignoreCase = true) ||
                    current.paymentMethod.isBlank()
                ) {
                    Text(
                        "${s("codCollect")}: ${PriceFormat.formatPaise(current.totalPaise)}",
                        fontWeight = FontWeight.Bold, color = BrandBlue
                    )
                }
            }
        }
        // Pickup OTP — sirf dukaan-daar ke paas. Rider aaye to ye OTP
        // use batayen, wo apne app me dalega. OTP sahi hote hi order
        // OUT_FOR_DELIVERY hoga aur customer ka 30-min timer chalega.
        // Naya (PLACED) order khulte hi OTP dikhe — dukaan-daar ko
        // pehle se pata rahe, rider aane par batana hai. OTP sirf
        // vendor ke paas hai, customer app me kabhi nahi dikhta.
        if (current.pickupOtp.isNotBlank() &&
            (current.orderStatus == OrderStatus.PLACED ||
                current.orderStatus == OrderStatus.ACCEPTED ||
                current.orderStatus == OrderStatus.PACKED)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = BrandBlue),
                shape = RoundedCornerShape(20.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        s("tellRiderOtp"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        s("pickupOtp"),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = BrandBlueLight
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        current.pickupOtp.padEnd(4, '–').take(4).forEach { digit ->
                            Box(
                                Modifier.size(width = 56.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(androidx.compose.ui.graphics.Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    digit.toString(),
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DarkNavy
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        s("pickupOtpHint"),
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandBlueLight,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
        // The delivery OTP is never shown to the vendor — the customer
        // states it to the rider at delivery.
        if (current.riderId.isNotBlank()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SuccessGreen.copy(alpha = 0.12f))
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SuccessGreen)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "${s("riderAssigned")}: ${current.riderName.ifBlank { s("riderName") }}",
                        fontWeight = FontWeight.Bold, color = SuccessGreen,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else if (current.orderStatus == OrderStatus.PACKED) {
            Text(s("riderNotAssigned"), color = NewOrderRed, fontWeight = FontWeight.SemiBold)
        }

        when (current.orderStatus) {
            OrderStatus.PLACED -> {
                Button(
                    onClick = { viewModel.acceptOrder(current) },
                    enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)
                ) {
                    Text(s("accept"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                OutlinedButton(
                    onClick = { viewModel.cancelOrder(current) },
                    enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)
                ) {
                    Text(s("cancelOrder"), color = NewOrderRed, fontWeight = FontWeight.Bold)
                }
            }
            OrderStatus.ACCEPTED -> {
                Button(
                    onClick = { viewModel.packOrder(current) },
                    enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)
                ) {
                    Text(s("pack"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                OutlinedButton(
                    onClick = { viewModel.cancelOrder(current) },
                    enabled = !busy, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp)
                ) {
                    Text(s("cancelOrder"), color = NewOrderRed, fontWeight = FontWeight.Bold)
                }
            }
            OrderStatus.PACKED -> {
                // Packed order cancel NAHI hoga. Handover rider karega:
                // dukaan-daar OTP batayega, rider apne app me dalega.
                Card(
                    colors = CardDefaults.cardColors(containerColor = BrandBlueLight, contentColor = DarkNavy),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Store, contentDescription = null, tint = BrandBlue, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                s("handover"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = DarkNavy
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                s("waitingRiderPickup"),
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkNavy
                            )
                        }
                    }
                }
                Text(s("packedNoCancel"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OrderStatus.OUT_FOR_DELIVERY -> {
                // The rider delivers and marks DELIVERED — no vendor path.
                EmptyCard(Icons.Default.CheckCircle, s("outForDeliveryNote"))
            }
            OrderStatus.UNKNOWN -> {
                Text(s("unknownStatusNote"), color = NewOrderRed)
            }
            OrderStatus.DELIVERED, OrderStatus.CANCELLED -> { /* terminal: no actions */ }
        }

        OutlinedButton(
            onClick = {
                viewModel.whatsAppLinkFor(current)?.let { link ->
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                }
            },
            enabled = current.customerPhone.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Share, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(s("shareWhatsApp"))
        }
        Spacer(Modifier.height(24.dp))
    }

}

@Composable
private fun ProductsScreen(viewModel: VendorViewModel, lang: String) {
    val products by viewModel.products.collectAsState()
    val shop by viewModel.shop.collectAsState()
    val s = { key: String -> VendorStrings.s(key, lang) }
    var productToDelete by remember { mutableStateOf<ShopProduct?>(null) }

    if (shop == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            EmptyCard(Icons.Default.Store, s("shopNotSetup"))
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Button(
            onClick = { viewModel.openProductEdit(null) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(s("addProduct"))
        }
        Spacer(Modifier.height(12.dp))
        if (products.isEmpty()) {
            EmptyCard(Icons.Default.Inventory, s("noProducts"))
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)
            ) {
                items(products, key = { it.cloudId }) { product ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (product.imageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = product.imageUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                            } else {
                                Box(
                                    Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                        .background(BrandBlueLight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Inventory, contentDescription = null, tint = BrandBlue)
                                }
                                Spacer(Modifier.width(12.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                val name = if (lang == "hi") product.nameHi.takeIf { it.isNotBlank() } ?: product.nameEn
                                    else product.nameEn.takeIf { it.isNotBlank() } ?: product.nameHi
                                Text(name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (product.isPerKg) "${PriceFormat.formatPaise(product.pricePaise)} / kg"
                                    else "${PriceFormat.formatPaise(product.pricePaise)} / ${product.unit}",
                                    color = BrandBlue, fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${s("stock")}: ${if (product.isPerKg) (product.stockQty / 4.0).toString().removeSuffix(".0") + " kg" else product.stockQty.toString()}" +
                                        if (!product.isAvailable) " \u2022 ${s("unavailable")}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (product.stockQty <= 0 || !product.isAvailable)
                                        NewOrderRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Switch(
                                checked = product.isAvailable,
                                onCheckedChange = { viewModel.setProductAvailable(product, it) }
                            )
                            IconButton(onClick = { viewModel.openProductEdit(product) }) {
                                Icon(Icons.Default.Edit, contentDescription = s("editProduct"))
                            }
                            IconButton(onClick = { productToDelete = product }) {
                                Icon(Icons.Default.Delete, contentDescription = s("deleteProduct"), tint = NewOrderRed)
                            }
                        }
                    }
                }
            }
        }
    }

    productToDelete?.let { product ->
        AlertDialog(
            onDismissRequest = { productToDelete = null },
            text = {
                val name = if (lang == "hi") product.nameHi.ifBlank { product.nameEn }
                    else product.nameEn.ifBlank { product.nameHi }
                Text("${s("confirmDelete")}\n$name")
            },
            confirmButton = {
                TextButton(onClick = {
                    productToDelete = null
                    viewModel.deleteProduct(product)
                }) { Text(s("confirm")) }
            },
            dismissButton = {
                TextButton(onClick = { productToDelete = null }) { Text(s("cancel")) }
            }
        )
    }
}

@Composable
private fun ProductEditScreen(viewModel: VendorViewModel, lang: String) {
    val product by viewModel.editingProduct.collectAsState()
    val shop by viewModel.shop.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val s = { key: String -> VendorStrings.s(key, lang) }

    var nameEn by remember(product?.cloudId) { mutableStateOf(product?.nameEn.orEmpty()) }
    var nameHi by remember(product?.cloudId) { mutableStateOf(product?.nameHi.orEmpty()) }
    var priceText by remember(product?.cloudId) {
        mutableStateOf(
            product?.let {
                val rupees = it.pricePaise / 100
                val remainder = (it.pricePaise % 100).toInt()
                if (remainder == 0) rupees.toString()
                else "$rupees.${remainder.toString().padStart(2, '0')}"
            }.orEmpty()
        )
    }
    var unit by remember(product?.cloudId) { mutableStateOf(product?.unit.orEmpty()) }
    var perKg by remember(product?.cloudId) { mutableStateOf(product?.isPerKg ?: false) }
    var stockText by remember(product?.cloudId) {
        mutableStateOf(
            product?.let {
                if (it.isPerKg) {
                    val kg = it.stockQty / 4.0
                    if (kg % 1.0 == 0.0) kg.toInt().toString() else kg.toString()
                } else it.stockQty.toString()
            }.orEmpty()
        )
    }
    var isAvailable by remember(product?.cloudId) { mutableStateOf(product?.isAvailable ?: true) }
    var pickedImageUri by remember(product?.cloudId) { mutableStateOf<Uri?>(null) }
    var cameraUri by remember(product?.cloudId) { mutableStateOf<Uri?>(null) }

    val context = LocalContext.current
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        pickedImageUri = uri
    }
    // Camera: same TakePicture + FileProvider flow as the customer app's
    // sell screen — the photo lands in the app cache and is uploaded to
    // Cloudinary exactly like a gallery photo when the product is saved.
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) cameraUri?.let { pickedImageUri = it }
    }

    val pricePaise = PriceFormat.parseRupeesToPaise(priceText)
    // Kilo-bhaav par stock kilo me likha jata hai, andar 250g ki
    // ikai (1kg=4) bankar jata hai.
    val stockQty = if (perKg) stockText.toDoubleOrNull()?.let { kotlin.math.round(it * 4).toInt() }
        else stockText.toIntOrNull()
    // Blank stock is an error, never silently 0-while-available.
    val valid = (nameEn.isNotBlank() || nameHi.isNotBlank()) &&
        pricePaise != null && stockQty != null && stockQty >= 0

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text(s("productNameEn")) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
        OutlinedTextField(value = nameHi, onValueChange = { nameHi = it }, label = { Text(s("productNameHi")) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!perKg) {
                Button(onClick = { perKg = false }, modifier = Modifier.weight(1f)) { Text(if (lang == "hi") "पैकेट" else "Packet") }
                OutlinedButton(onClick = { perKg = true }, modifier = Modifier.weight(1f)) { Text(if (lang == "hi") "किलो-भाव" else "Per kg") }
            } else {
                OutlinedButton(onClick = { perKg = false }, modifier = Modifier.weight(1f)) { Text(if (lang == "hi") "पैकेट" else "Packet") }
                Button(onClick = { perKg = true }, modifier = Modifier.weight(1f)) { Text(if (lang == "hi") "किलो-भाव" else "Per kg") }
            }
        }
        OutlinedTextField(
            value = priceText,
            onValueChange = { priceText = it },
            label = { Text(if (perKg) s("priceRupees") + " / kg" else s("priceRupees")) },
            isError = priceText.isNotBlank() && pricePaise == null,
            supportingText = { if (priceText.isNotBlank() && pricePaise == null) Text(s("invalidPrice")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
        if (!perKg) {
            OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text(s("unit")) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
        }
        OutlinedTextField(
            value = stockText,
            onValueChange = { stockText = it.filter { ch -> ch.isDigit() || (perKg && ch == '.') }.take(9) },
            label = { Text(if (perKg) s("stock") + " (kg)" else s("stock")) },
            isError = stockText.isBlank(),
            supportingText = { if (stockText.isBlank()) Text(s("stockRequired")) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s("available"), modifier = Modifier.weight(1f))
            Switch(checked = isAvailable, onCheckedChange = { isAvailable = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickImage.launch("image/*") }, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s("gallery"))
            }
            OutlinedButton(
                onClick = {
                    val file = File(context.cacheDir, "camera/${System.currentTimeMillis()}.jpg")
                        .apply { parentFile?.mkdirs() }
                    val newUri = FileProvider.getUriForFile(
                        context, "${context.packageName}.fileprovider", file
                    )
                    cameraUri = newUri
                    takePhoto.launch(newUri)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s("takePhoto"))
            }
        }
        val previewUrl = pickedImageUri?.toString() ?: product?.imageUrl.orEmpty()
        if (previewUrl.isNotBlank()) {
            AsyncImage(
                model = previewUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp))
            )
        }
        Button(
            onClick = {
                viewModel.saveProduct(
                    ShopProduct(
                        id = product?.id ?: 0,
                        cloudId = product?.cloudId.orEmpty(),
                        shopId = shop?.cloudId.orEmpty(),
                        nameEn = nameEn.trim(),
                        nameHi = nameHi.trim(),
                        pricePaise = pricePaise ?: 0L,
                        unit = if (perKg) "1kg" else unit.trim(),
                        stockQty = stockQty ?: 0,
                        priceType = if (perKg) "per_kg" else "packet",
                        imageUrl = product?.imageUrl.orEmpty(),
                        isAvailable = isAvailable,
                        createdAt = product?.createdAt ?: System.currentTimeMillis()
                    ),
                    pickedImageUri?.toString().orEmpty(),
                    // Stock is written only when the shopkeeper actually
                    // changed it here (or for a new product) — an edit
                    // that leaves the field untouched keeps the live
                    // stock instead of resurrecting the stale form value.
                    stockExplicitlySet = product == null ||
                        stockQty != product?.stockQty
                )
            },
            enabled = valid && !busy,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.width(10.dp))
            }
            Text(s("saveProduct"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}
