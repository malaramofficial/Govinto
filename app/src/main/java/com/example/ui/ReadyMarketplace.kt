package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Egg
import androidx.compose.material.icons.filled.ElectricalServices
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.Grass
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.RiceBowl
import androidx.compose.material.icons.filled.Soap
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppDatabase
import com.example.data.CustomerOrder
import com.example.data.DeliveryPolicy
import com.example.data.GoVintoRepository
import com.example.data.Listing
import com.example.data.LocationHelper
import com.example.data.MAX_QTY_PER_PRODUCT
import com.example.data.OrderStatus
import com.example.data.PhoneValidation
import com.example.data.PriceFormat
import com.example.data.Shop
import com.example.data.ShopProduct
import com.example.data.canonicalCategory
import com.example.data.nearestShopAreaName
import com.example.ui.theme.GoVintoBackground
import com.example.ui.theme.GoVintoBg
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate900
import com.example.ui.theme.TrueWhite
import com.example.ui.theme.TrustBlue100
import com.example.ui.theme.TrustBlue500
import com.example.ui.theme.TrustBlue700
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReadyAppContent(application: android.app.Application, openOrdersSignal: Int = 0) {
    val db = remember { AppDatabase.getDatabase(application) }
    val repository = remember { GoVintoRepository(db.goVintoDao(), db, context = application) }
    val vm: ReadyMarketplaceViewModel = viewModel(factory = ReadyMarketplaceViewModelFactory(application, repository))
    val session by vm.userSession.collectAsState()
    val loginRequested by vm.loginRequested.collectAsState()
    // Notification tap (FCM) opens the Orders tab.
    LaunchedEffect(openOrdersSignal, session.isLoggedIn) {
        if (openOrdersSignal > 0 && session.isLoggedIn) vm.setScreen("orders")
    }
    // Professional splash: asal logo poora (kata nahi), naam aur tagline
    // ke saath, thodi der ke liye — phir seedha app. System splash
    // (themes.xml) usi rang/logo se judta hai, jhatka nahi lagta.
    var splashDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Naam/tagline pakka padha ja sake, isliye splash thodi der
        // rukta hai — system splash (sirf logo) ke baad ye screen hi
        // asal pehchan hai, jhalak bhar me gayab nahi honi chahiye.
        delay(3_500)
        splashDone = true
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when {
            !splashDone -> GoVintoSplash(session.selectedLanguage != "en")
            session.selectedLanguage.isBlank() -> ReadyLanguageScreen(vm)
            // Guest browsing: no login wall. Login appears only when asked
            // for (checkout / orders / profile) and can be dismissed.
            loginRequested && !session.isLoggedIn -> ReadyLoginScreen(vm)
            else -> ReadyMainScreen(vm, session)
        }
    }
}

@Composable
private fun GoVintoSplash(hi: Boolean) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFFEFF6FF))
            .statusBarsPadding().navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = TrueWhite,
                border = BorderStroke(2.dp, TrustBlue100),
                shadowElevation = 6.dp
            ) {
                Box(Modifier.size(148.dp), contentAlignment = Alignment.Center) {
                    Image(
                        painterResource(R.drawable.govinto_logo),
                        contentDescription = "GoVinto",
                        modifier = Modifier.size(104.dp).clip(RoundedCornerShape(24.dp))
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            // Naam ek hi pakki line me, beech me — wordmark ke do
            // hisse kabhi alag/alag ya kate hue nahi dikhenge.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                GoVintoWordmark(52.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (hi) "स्मार्ट खरीदारी, स्मार्ट जीवन" else "Smart shopping, smart life",
                color = Slate900, fontSize = 18.sp, lineHeight = 24.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (hi) "अपने मोहल्ले की दुकान से, घर तक डिलीवरी"
                else "From your neighbourhood shop, delivered home",
                color = Slate600, fontSize = 14.sp, lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(34.dp))
            CircularProgressIndicator(color = TrustBlue700, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
        }
    }
}

@Composable
private fun ReadyLanguageScreen(vm: ReadyMarketplaceViewModel) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(R.drawable.govinto_logo), contentDescription = "GoVinto", modifier = Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)))
        Spacer(Modifier.height(18.dp)); GoVintoWordmark(34.sp); Text("स्मार्ट खरीदारी, स्मार्ट जीवन", color = Slate600)
        Spacer(Modifier.height(40.dp)); Text("भाषा चुनें / Choose language", fontSize = 19.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(16.dp))
        Button(onClick = { vm.chooseLanguage("hi") }, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("हिंदी") }
        Spacer(Modifier.height(12.dp)); OutlinedButton(onClick = { vm.chooseLanguage("en") }, modifier = Modifier.fillMaxWidth().height(54.dp)) { Text("English") }
    }
}

@Composable
private fun ReadyLoginScreen(vm: ReadyMarketplaceViewModel) {
    val session by vm.userSession.collectAsState()
    val hi = session.selectedLanguage == "hi"
    val context = LocalContext.current
    val authError by vm.authError.collectAsState()
    val authLoading by vm.authLoading.collectAsState()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Image(painterResource(R.drawable.govinto_logo), contentDescription = "GoVinto", modifier = Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)))
        Spacer(Modifier.height(16.dp))
        GoVintoWordmark(32.sp)
        Text(if (hi) "स्मार्ट खरीदारी, स्मार्ट जीवन" else "Smart shopping, smart life", color = Slate600)
        Spacer(Modifier.height(28.dp))
        OutlinedButton(
            onClick = { vm.signInWithGoogle(context) },
            enabled = !authLoading,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (authLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (hi) "Google से जारी रखें" else "Continue with Google", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(20.dp))
        // Email/password login: store reviewer ka permanent test account
        // isi se login karta hai (account Firebase console se banta hai,
        // app me registration nahi hai). Asli customers Google use karein.
        Text(
            if (hi) "या email से लॉगिन करें" else "Or sign in with email",
            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Slate600
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = email, onValueChange = { email = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Email") },
            leadingIcon = { Icon(Icons.Default.Email, null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true, enabled = !authLoading,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (hi) "Password" else "Password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true, enabled = !authLoading,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { vm.signInWithEmail(email, password) },
            enabled = !authLoading && email.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (authLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
            else Text(if (hi) "Email से लॉगिन करें" else "Sign in with email", fontWeight = FontWeight.Bold)
        }
        if (authError.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(authError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        // Order ke liye login chahiye (Google ya email/password test
        // account); dukaanen dekhne ke liye login nahi chahiye.
        Text(
            if (hi) "ऑर्डर करने के लिए लॉगिन ज़रूरी है — Google से, या email/password वाले test account से। दुकानें देखने के लिए लॉगिन नहीं चाहिए।"
            else "Sign-in is required to place an order — with Google, or with an email/password test account. Browsing shops needs no login.",
            fontSize = 12.sp, color = Slate600
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = { vm.dismissLogin() }) {
            Text(if (hi) "बिना लॉगिन दुकानें देखें" else "Browse shops without login", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ReadyMainScreen(vm: ReadyMarketplaceViewModel, session: com.example.data.UserSession) {
    val screen by vm.screen.collectAsState()
    val selectedShop by vm.selectedShop.collectAsState()
    val checkoutOpen by vm.checkoutOpen.collectAsState()
    val chatId by vm.chatId.collectAsState()
    val pendingProduct by vm.pendingCartProduct.collectAsState()
    val hi = session.selectedLanguage == "hi"
    // App khulte hi (guest ho ya login): pehle location permission popup,
    // phir notification permission popup — ek ke baad ek, sirf ek baar.
    // Offer popup ka 3-second timer permission popups khatm hone ke baad
    // hi shuru hota hai, warna pehle din teeno popup takra jayenge aur
    // offer bina dikhe hi "aaj dikha diya" mark ho jayega.
    var permissionsSettled by remember { mutableStateOf(false) }
    StartupPermissionPrompts(vm, hi) { permissionsSettled = true }
    // ₹699 free-delivery offer: smart popup 3 second baad, din me ek baar.
    FreeDeliveryOfferPopup(hi, permissionsSettled)
    // MJ-2/R3-13: system back walks back one step (chat -> list, checkout ->
    // shop, shop -> home, other tabs -> home) instead of exiting the app.
    BackHandler(enabled = chatId != null || checkoutOpen || selectedShop != null || screen != "home") {
        when {
            chatId != null -> vm.closeChat()
            checkoutOpen -> vm.closeCheckout()
            selectedShop != null -> vm.closeShop()
            screen != "home" -> vm.setScreen("home")
        }
    }
    // MJ-4: adding from a second shop asks before wiping the first cart.
    if (pendingProduct != null) {
        AlertDialog(
            onDismissRequest = { vm.dismissCartSwitch() },
            title = { Text(if (hi) "दूसरी दुकान का सामान" else "Items from another shop") },
            text = {
                Text(
                    if (hi) "आपके कार्ट में दूसरी दुकान का सामान है। यह सामान जोड़ने पर पुराना कार्ट खाली हो जाएगा।"
                    else "Your cart has items from another shop. Adding this will clear that cart."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmCartSwitch() }) {
                    Text(if (hi) "कार्ट खाली करके जोड़ें" else "Clear cart and add")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissCartSwitch() }) {
                    Text(if (hi) "रद्द करें" else "Cancel")
                }
            }
        )
    }
    // Scaffold padding hi asal suraksha hai: contentWindowInsets
    // zero rakha hai taaki pad.bottom bilkul bottomBar ki unchai ke
    // barabar ho (system insets do baar na judein, na ghatein).
    // Neeche wala Box apardarshi (opaque) hai — floating nav ke
    // aas-paas ki khaali jagah se content peeche jhaankta nahi dikhega,
    // aur navigationBarsPadding se pill system nav ke upar rehta hai.
    // Bahari Box sirf isliye hai ki green order popup har tab ke upar
    // overlay ki tarah slide ho sake.
    // Stack recede: cart-switch sheet khule to peeche ki screen 0.92
    // scale par sikudti hai aur halki dim hoti hai (premium point 8).
    val recedeScale by animateFloatAsState(
        targetValue = if (pendingProduct != null) 0.92f else 1f,
        animationSpec = tween(280), label = "stackRecede"
    )
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().graphicsLayer { scaleX = recedeScale; scaleY = recedeScale }) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { Box(Modifier.fillMaxWidth().background(Color(0xFFF7F9FE)).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            // Tab pill glide: ek pill spring se tab ke beech fisalta hai.
            PremiumTabBar(screen = screen, hi = hi) { vm.setScreen(it) }
        } }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            if (screen == "home" && selectedShop != null) {
                if (checkoutOpen) ReadyCheckout(vm, selectedShop!!, hi) else ReadyShopDetail(vm, selectedShop!!, hi)
            } else {
                when (screen) { "home" -> ReadyHome(vm, hi); "orders" -> ReadyOrders(vm, hi, session.isLoggedIn); "profile" -> ReadyProfile(vm, session, hi) }
            }
        }
    }
    if (pendingProduct != null) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f)))
    }
    }
    // Order place / status badlav ka green popup — sabse upar overlay.
    OrderStatusPopupOverlay(vm)
    }
}

// ---- Shops (Home) ----

private fun shopCategoryLabel(c: String, hi: Boolean) = when (canonicalCategory(c)) {
    "All" -> if (hi) "सभी" else "All"
    "Grocery" -> if (hi) "किराना" else "Grocery"
    "Vegetables" -> if (hi) "सब्ज़ी" else "Vegetables"
    "General Store" -> if (hi) "जनरल स्टोर" else "General Store"
    "Pharmacy" -> if (hi) "दवाखाना" else "Pharmacy"
    "Bakery" -> if (hi) "बेकरी" else "Bakery"
    "Electronics" -> if (hi) "इलेक्ट्रॉनिक्स" else "Electronics"
    "Other" -> if (hi) "अन्य" else "Other"
    else -> c
}

/** Category icon (professional vector, emoji nahi). */
private fun shopCategoryIcon(c: String) = when (canonicalCategory(c)) {
    "All" -> Icons.Default.Apps
    "Grocery" -> Icons.Default.LocalGroceryStore
    "Vegetables" -> Icons.Default.Grass
    "General Store" -> Icons.Default.Storefront
    "Pharmacy" -> Icons.Default.LocalPharmacy
    "Bakery" -> Icons.Default.BakeryDining
    "Electronics" -> Icons.Default.ElectricalServices
    else -> Icons.Default.Category
}

/** Category ke hisaab se gehra rang — tile/illustration icon ke liye. */
private fun shopCategoryInk(c: String): Color = when (canonicalCategory(c)) {
    "Grocery" -> Color(0xFFB45309)
    "Vegetables" -> Color(0xFF15803D)
    "General Store" -> TrustBlue700
    "Pharmacy" -> Color(0xFF0F766E)
    "Bakery" -> Color(0xFFC2410C)
    "Electronics" -> Color(0xFF6D28D9)
    "Other" -> Slate600
    else -> TrustBlue700
}

/**
 * Saaman ke naam se icon — photo na ho to har product ek jaisa bag
 * nahi dikhega. Sirf pehchan ke liye, koi vaada/daam nahi badalta.
 */
private fun productIcon(product: ShopProduct) =
    productIconForName(product.nameEn + " " + product.nameHi)

private fun productIconForName(rawName: String) = run {
    val n = rawName.lowercase()
    when {
        listOf("cable", "charger", "चार्जर", "केबल", "usb", "adapter").any { n.contains(it) } -> Icons.Default.Cable
        listOf("headphone", "earbud", "earphone", "हेडफोन").any { n.contains(it) } -> Icons.Default.Headphones
        listOf("fridge", "refrigerator", "फ्रिज").any { n.contains(it) } -> Icons.Default.Kitchen
        listOf("bulb", "light", "fan", "बिजली", "पंखा").any { n.contains(it) } -> Icons.Default.ElectricalServices
        listOf("doodh", "milk", "दूध", "dahi", "दही", "paneer", "पनीर").any { n.contains(it) } -> Icons.Default.LocalDrink
        listOf("anda", "egg", "अंडा", "अण्डा").any { n.contains(it) } -> Icons.Default.Egg
        listOf("chai", "tea", "चाय", "coffee", "कॉफ़ी", "कॉफी").any { n.contains(it) } -> Icons.Default.LocalCafe
        listOf("aata", "atta", "आटा", "chawal", "rice", "चावल", "dal", "दाल", "cheeni", "sugar", "चीनी", "namak", "salt", "नमक").any { n.contains(it) } -> Icons.Default.RiceBowl
        listOf("tel", "oil", "तेल", "ghee", "घी").any { n.contains(it) } -> Icons.Default.WaterDrop
        listOf("sabun", "soap", "साबुन", "shampoo", "शैंपू").any { n.contains(it) } -> Icons.Default.Soap
        listOf("detergent", "डिटर्जेंट", "surf", "cleaner").any { n.contains(it) } -> Icons.Default.CleaningServices
        listOf("biscuit", "बिस्कुट", "cookie").any { n.contains(it) } -> Icons.Default.Cookie
        listOf("bread", "ब्रेड", "cake", "केक", "bun").any { n.contains(it) } -> Icons.Default.BakeryDining
        listOf("aloo", "आलू", "pyaaz", "प्याज़", "प्याज", "tamatar", "टमाटर", "sabzi", "सब्ज़ी", "सब्जी", "mirch", "मिर्च", "haldi", "हल्दी").any { n.contains(it) } -> Icons.Default.Grass
        listOf("dawai", "medicine", "दवाई", "tablet", "गोली").any { n.contains(it) } -> Icons.Default.MedicalServices
        listOf("namkeen", "नमकीन", "snack", "chips").any { n.contains(it) } -> Icons.Default.Fastfood
        listOf("cream", "lotion", "क्रीम").any { n.contains(it) } -> Icons.Default.Spa
        else -> Icons.Default.ShoppingBag
    }
}

/** Category ke hisaab se halka rang — tile aur shop illustration dono me. */
private fun shopCategoryColor(c: String): Color = when (canonicalCategory(c)) {
    "Grocery" -> Color(0xFFFFF3E0)
    "Vegetables" -> Color(0xFFE8F5E9)
    "General Store" -> Color(0xFFE3F2FD)
    "Pharmacy" -> Color(0xFFE0F2F1)
    "Bakery" -> Color(0xFFFFF8E1)
    "Electronics" -> Color(0xFFEDE7F6)
    "Other" -> Color(0xFFF1F5F9)
    else -> TrustBlue100
}

/** Chaukor category tile (design photo jaisa): icon upar, naam neeche. */
@Composable
private fun CategoryTile(cat: String, hi: Boolean, selected: Boolean, modifier: Modifier = Modifier.size(width = 92.dp, height = 72.dp), onClick: () -> Unit) {
    // "General Store" / "जनरल स्टोर" do line ka naam hai: tile ki
    // unchai aur akshar ka size aisa rakha hai ki dono line poori
    // dikhen, dusri line kate ya ellipsis me na jaye. Lambe ek-shabd
    // naam (Electronics / इलेक्ट्रॉनिक्स) ke liye akshar thode chhote.
    val label = shopCategoryLabel(cat, hi)
    val labelSize = if (label.length > 10) 10.sp else 11.sp
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) TrustBlue700 else TrueWhite,
        border = BorderStroke(1.dp, if (selected) TrustBlue700 else Slate100),
        shadowElevation = if (selected) 4.dp else 1.dp,
        modifier = modifier.clickable { onClick() }
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                Modifier.size(26.dp).clip(CircleShape)
                    .background(if (selected) Color.White.copy(alpha = 0.18f) else shopCategoryColor(cat)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    shopCategoryIcon(cat), null, Modifier.size(15.dp),
                    tint = if (selected) Color.White else shopCategoryInk(cat)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                label,
                fontSize = labelSize, lineHeight = 12.sp, fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else Slate900,
                maxLines = 2, softWrap = true, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Saves the customer's GPS point in the ViewModel once location permission
 * is granted (startup popup or the checkout button). The point is only used
 * to measure the distance to a shop (8 km gate) and to price the delivery
 * fee — it is sent to the server only with an order.
 */
private fun captureCurrentLocation(
    context: Context,
    vm: ReadyMarketplaceViewModel,
    hi: Boolean,
    onStatus: (String) -> Unit,
    onFetching: (Boolean) -> Unit
) {
    // Approximate (coarse-only) permission is enough for the 8 km gate.
    val last = LocationHelper.lastKnownLocation(context)
    if (last != null && last.isFresh()) {
        vm.setDeliveryLocation(last)
        onStatus(
            if (last.isApproximate) {
                if (hi) "अंदाज़न location set है — सही fee के लिए precise location भी दे सकते हैं।"
                else "Approximate location set — precise location gives the exact fee."
            } else ""
        )
        return
    }
    // Stale/missing fix: request one fresh update with a timeout.
    onFetching(true)
    onStatus(if (hi) "Location ढूँढ रहे हैं…" else "Finding your location…")
    LocationHelper.requestFreshLocation(context) { fresh ->
        onFetching(false)
        when {
            fresh != null -> {
                vm.setDeliveryLocation(fresh)
                onStatus("")
            }
            last != null && last.ageMs() <= LocationHelper.FALLBACK_FIX_AGE_MS -> {
                vm.setDeliveryLocation(last)
                onStatus(
                    if (hi) "Location पुरानी है — checkout पर refresh करें, वरना fee/दूरी ग़लत हो सकती है।"
                    else "Location is old — refresh it at checkout, or the fee/distance may be wrong."
                )
            }
            else -> {
                onStatus(
                    if (hi) "Location नहीं मिली — GPS on करके फिर कोशिश करें।"
                    else "Location not found — turn on GPS and try again."
                )
            }
        }
    }
}

/**
 * App khulte hi permission popups (guest ho ya login): pehle location, phir
 * notification (Android 13+), ek ke baad ek. Permission mil chuki ho to
 * popup nahi aata; ek baar mana kar diya ho to dobara tang nahi karte
 * (SharedPreferences me yaad rakha jata hai) — checkout par location ki
 * zaroorat padne par wahan ka button flow phir bhi kaam karta hai.
 * Permission milte hi location apne aap set ho jati hai.
 */
@Composable
private fun StartupPermissionPrompts(
    vm: ReadyMarketplaceViewModel,
    hi: Boolean,
    onSettled: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("govinto_permissions", Context.MODE_PRIVATE)
    }
    // True when the user has already denied this permission once before
    // (system would show rationale) — don't nag again at startup.
    fun deniedBefore(permission: String): Boolean =
        (context as? Activity)?.shouldShowRequestPermissionRationale(permission) == true

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onSettled() }
    fun askNotificationIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return onSettled()
        if (ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) return onSettled()
        if (prefs.getBoolean("asked_notifications", false)) return onSettled()
        if (deniedBefore(Manifest.permission.POST_NOTIFICATIONS)) return onSettled()
        prefs.edit().putBoolean("asked_notifications", true).apply()
        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            LocationHelper.hasAnyPermission(context)
        if (granted) {
            captureCurrentLocation(context, vm, hi, onStatus = {}, onFetching = {})
        }
        // Location ke baad hi notification popup — dono ek saath nahi.
        askNotificationIfNeeded()
    }

    LaunchedEffect(Unit) {
        when {
            LocationHelper.hasAnyPermission(context) -> {
                // Permission pehle se hai: location chup-chaap set karo,
                // sirf notification popup bacha ho to wahi dikhao.
                captureCurrentLocation(context, vm, hi, onStatus = {}, onFetching = {})
                askNotificationIfNeeded()
            }
            prefs.getBoolean("asked_location", false) ||
                deniedBefore(Manifest.permission.ACCESS_FINE_LOCATION) ||
                deniedBefore(Manifest.permission.ACCESS_COARSE_LOCATION) ->
                askNotificationIfNeeded()
            else -> {
                prefs.edit().putBoolean("asked_location", true).apply()
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }
    }
}

/**
 * ₹699 free-delivery offer popup: permission popups khatm hone ke
 * 3 second baad aata hai (aam dinon me permission pehle se mili hoti
 * hai, isliye app khulne ke 3 second baad hi), din me sirf ek baar
 * (tareekh SharedPreferences me yaad rehti hai) taaki har baar tang
 * na kare. "Aaj dikha diya" tabhi mark hota hai jab customer popup
 * band kare — bina dekhe app band ho jaye to offer agle khulne par
 * phir aayega. Popup ke bahar kahin bhi touch karne par apne aap
 * band ho jata hai; band karne ka button bhi hai. Sirf asal niyam —
 * koi nakli offer nahi.
 */
@Composable
private fun FreeDeliveryOfferPopup(hi: Boolean, permissionsSettled: Boolean) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val prefs = remember {
        context.getSharedPreferences("govinto_offer_popup", Context.MODE_PRIVATE)
    }
    fun dismiss() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        prefs.edit().putString("last_shown_date", today).apply()
        show = false
    }
    LaunchedEffect(permissionsSettled) {
        if (!permissionsSettled) return@LaunchedEffect
        delay(3_000)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (prefs.getString("last_shown_date", "") != today) {
            show = true
        }
    }
    if (!show) return
    Dialog(
        onDismissRequest = { dismiss() },
        properties = DialogProperties(dismissOnClickOutside = true, dismissOnBackPress = true)
    ) {
        Surface(shape = RoundedCornerShape(24.dp), color = TrueWhite, modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painterResource(R.drawable.govinto_logo),
                    contentDescription = "GoVinto",
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    if (hi) "₹699+ के ऑर्डर पर 5 km के अंदर डिलीवरी मुफ़्त"
                    else "Free delivery on orders of ₹699+ within 5 km",
                    fontSize = 19.sp, fontWeight = FontWeight.Black, color = TrustBlue700,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (hi) "₹499+ पर डिलीवरी आधी • ₹699 से कम पर delivery charge लगेगा • 24 घंटे में डिलीवरी • नकद (COD)"
                    else "Half delivery fee on ₹499+ • Delivery charge applies below ₹699 • Within 24 hours • Cash on Delivery",
                    fontSize = 13.sp, color = Slate600, fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { dismiss() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (hi) "ठीक है" else "OK", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Service-area gate button, used in shop detail and checkout (Home par ab
 * location wali patti nahi hai — app khulte hi permission popup aata hai).
 * Asks for location permission if needed and saves the GPS point.
 */
@Composable
private fun LocationCaptureButton(vm: ReadyMarketplaceViewModel, hi: Boolean) {
    val context = LocalContext.current
    val location by vm.deliveryLocation.collectAsState()
    var status by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var fetching by remember { mutableStateOf(false) }
    var showAreas by remember { mutableStateOf(false) }

    fun acceptFound() = captureCurrentLocation(
        context, vm, hi,
        onStatus = { status = it },
        onFetching = { fetching = it }
    )

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            LocationHelper.hasAnyPermission(context)
        if (!granted) {
            status = if (hi) "Location की permission नहीं मिली — ऑर्डर के लिए location ज़रूरी है। Settings से location on करके फिर कोशिश करें।"
            else "Location permission denied — location is required to order. Turn it on in Settings and retry."
        } else {
            acceptFound()
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            if (location != null) if (hi) "Location set है" else "Location set"
            else if (hi) "अपनी location set करें — ऑर्डर और सही delivery fee के लिए ज़रूरी है" else "Set your location — required to order and for the right delivery fee",
            color = Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)
        )
        OutlinedButton(
            onClick = {
                if (LocationHelper.hasAnyPermission(context)) acceptFound()
                else launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            enabled = !fetching
        ) {
            Text(
                when {
                    fetching -> if (hi) "ढूँढ रहे हैं…" else "Finding…"
                    location != null -> if (hi) "बदलें / Refresh" else "Change / Refresh"
                    else -> if (hi) "मेरी location" else "My location"
                },
                fontSize = 12.sp
            )
        }
    }
    if (status.isNotBlank()) {
        Text(status, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
    }
    // Manual area picker: GPS na mile / permission na ho to apna area
    // chun kar location set karo — order phir bhi ho sakega.
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { showAreas = !showAreas }) {
            Icon(Icons.Default.LocationOn, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                if (hi) "Area चुनें (GPS न हो तो)" else "Choose area (if GPS is off)",
                fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
    }
    if (showAreas) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
            MANUAL_SERVICE_AREAS.forEach { area ->
                OutlinedButton(
                    onClick = {
                        vm.setManualLocation(area)
                        showAreas = false
                        status = ""
                        info = if (hi) "✓ Area set हो गया: ${area.nameHi} (${area.pincode}) — अब ऑर्डर कर सकते हैं।"
                        else "✓ Area set: ${area.nameEn} (${area.pincode}) — you can order now."
                    },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (hi) "${area.nameHi} — ${area.pincode}" else "${area.nameEn} — ${area.pincode}",
                        fontWeight = FontWeight.Bold, fontSize = 13.sp
                    )
                }
            }
        }
    }
    if (info.isNotBlank()) {
        Text(info, color = TrustBlue700, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp))
    }
}

/** Reference wordmark: "Go" in brand blue, "Vinto" in dark navy. */
@Composable
private fun GoVintoWordmark(fontSize: TextUnit) {
    Row {
        Text("Go", fontSize = fontSize, fontWeight = FontWeight.Black, color = TrustBlue700)
        Text("Vinto", fontSize = fontSize, fontWeight = FontWeight.Black, color = Slate900)
    }
}

@Composable
private fun ReadyHome(vm: ReadyMarketplaceViewModel, hi: Boolean) {
    val search by vm.shopSearch.collectAsState()
    val category by vm.shopCategory.collectAsState()
    val items by vm.filteredShops.collectAsState()
    val shopsLoading by vm.shopsLoading.collectAsState()
    val syncError by vm.syncError.collectAsState()
    val searchResults by vm.searchResults.collectAsState()
    val suggestions by vm.searchSuggestionsFlow.collectAsState()
    val searchLoading by vm.searchLoading.collectAsState()
    val recentSearches by vm.recentSearches.collectAsState()
    val cart by vm.cart.collectAsState()
    val cartMessage by vm.cartMessage.collectAsState()
    val selectedShop by vm.selectedShop.collectAsState()
    val deliveryLocation by vm.deliveryLocation.collectAsState()
    val isReviewer by vm.isReviewer.collectAsState()
    val searching = search.isNotBlank()
    val (favoriteShops, toggleFavoriteShop) = rememberFavoriteShops()
    // Home par location wali patti nahi hai (jagah dukaanon ke liye).
    // Sirf location na mile to chhota sa status — woh bhi thodi der baad,
    // taaki startup popup/fetch ke dauran jhalak na mare.
    var showLocationHint by remember { mutableStateOf(false) }
    LaunchedEffect(deliveryLocation) {
        if (deliveryLocation == null) {
            delay(2_000)
            showLocationHint = true
        } else {
            showLocationHint = false
        }
    }
    // Upar wali patli patti ke liye area ka naam: 8 km ke andar sabse
    // paas wali registered dukaan ka area (jaise बूढ़ानाडा) — Geocoder
    // 12 km door ka नोखरा dikha raha tha, isliye woh hata diya. Koi
    // dukaan range me na ho to sirf "मेरी location", galat naam kabhi nahi.
    val allShops by vm.shops.collectAsState()
    val areaName = remember(allShops, deliveryLocation) {
        nearestShopAreaName(allShops, deliveryLocation)
    }
    GoVintoBackground(GoVintoBg.Home) {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // Patli patti (mockup jaisi): bayein location/area, dayein
        // Hindi/EN toggle aur cart badge ke saath. Jagah kam khati hai.
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.govinto_logo), contentDescription = "GoVinto", modifier = Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                GoVintoWordmark(18.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, null, Modifier.size(14.dp), tint = TrustBlue700)
                    Spacer(Modifier.width(3.dp))
                    Text(
                        when {
                            // Area ka naam dukaan ke data me Hindi me hota hai;
                            // English mode me Hindi naam ki jagah saaf label.
                            areaName.isNotBlank() -> areaName
                            deliveryLocation != null -> if (hi) "मेरी location" else "My location"
                            else -> if (hi) "Location set नहीं है" else "Location not set"
                        },
                        fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Slate600,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                if (hi) "हिं / EN" else "हिं / EN",
                Modifier.clip(RoundedCornerShape(12.dp)).background(TrustBlue100)
                    .clickable { vm.chooseLanguage(if (hi) "en" else "hi") }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrustBlue700
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(TrustBlue100)
                    .clickable {
                        if (cart.isEmpty) {
                            vm.cartMessage.value = if (hi) "कार्ट खाली है — पहले सामान जोड़ें।" else "Cart is empty — add items first."
                        } else vm.openCheckout()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.ShoppingCart,
                    contentDescription = if (hi) "कार्ट" else "Cart",
                    tint = TrustBlue700, modifier = Modifier.size(20.dp)
                )
                if (!cart.isEmpty) {
                    Box(
                        Modifier.align(Alignment.TopEnd).size(17.dp).clip(CircleShape).background(Color(0xFFD32F2F)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${cart.totalQty}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
        // Item search: "charger" / "चार्जर" finds the item in every open
        // shop, with suggestions while typing (Hindi, Roman, wrong spelling).
        // Mic: bolkar khojna — system speech recognizer, koi alag permission
        // nahi chahiye; bola hua shabd seedha search me bhar jata hai.
        var voiceMessage by remember { mutableStateOf("") }
        val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.trim().orEmpty()
            if (result.resultCode == Activity.RESULT_OK && spoken.isNotEmpty()) {
                vm.shopSearch.value = spoken
                vm.rememberSearch(spoken)
                voiceMessage = ""
            } else if (result.resultCode == Activity.RESULT_OK) {
                voiceMessage = if (hi) "आवाज़ समझ नहीं आई — फिर बोलकर देखें या लिखकर खोजें।"
                    else "Could not hear that — try speaking again or type to search."
            }
            // User ne khud band kiya (RESULT_CANCELED) to koi sandesh nahi.
        }
        OutlinedTextField(
            value = search, onValueChange = { vm.shopSearch.value = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 46.dp),
            placeholder = { Text(if (hi) "सामान खोजें — चार्जर, चावल" else "Search items — charger, rice", maxLines = 1) },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (search.isNotEmpty()) IconButton(onClick = { vm.shopSearch.value = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = if (hi) "खोज साफ़ करें" else "Clear search")
                    }
                    IconButton(onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (hi) "hi-IN" else "en-IN")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, if (hi) "सामान का नाम बोलिए" else "Say the item name")
                        }
                        runCatching { voiceLauncher.launch(intent) }
                            .onFailure {
                                voiceMessage = if (hi) "इस phone पर बोलकर खोजना उपलब्ध नहीं है — लिखकर खोजें।"
                                    else "Voice search is not available on this phone — type to search."
                            }
                    }) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = if (hi) "बोलकर खोजें" else "Search by voice",
                            tint = TrustBlue700
                        )
                    }
                }
            },
            singleLine = true, shape = RoundedCornerShape(18.dp)
        )
        if (voiceMessage.isNotBlank()) {
            Text(
                voiceMessage, color = Slate600, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp)
            )
        }
        if (searching && suggestions.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(suggestions) { suggestion ->
                    Surface(shape = RoundedCornerShape(16.dp), color = TrustBlue100, modifier = Modifier.clickable { vm.shopSearch.value = suggestion; vm.rememberSearch(suggestion) }) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Search, null, Modifier.size(14.dp), tint = TrustBlue700)
                            Spacer(Modifier.width(6.dp))
                            Text(suggestion, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrustBlue700)
                        }
                    }
                }
            }
        }
        if (!searching && recentSearches.isNotEmpty()) {
            // Ek hi patli patti: label, chips aur clear saath-saath —
            // pehla dukaan card pehli nazar me pura dikhe isliye jagah bachaai.
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Text(if (hi) "हाल की खोज" else "Recent", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Slate600)
                }
                items(recentSearches) { recent ->
                    Surface(shape = RoundedCornerShape(16.dp), color = Slate100, modifier = Modifier.clickable { vm.shopSearch.value = recent }) {
                        Text(recent, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Slate900)
                    }
                }
                item {
                    Text(if (hi) "साफ़ करें" else "Clear", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrustBlue700, modifier = Modifier.clickable { vm.clearRecentSearches() }.padding(4.dp))
                }
            }
        }
        // Bina location doori wala badge chhupa rehta hai; yahan sirf
        // chhota status, koi patti/button nahi (checkout par flow hai).
        if (showLocationHint && deliveryLocation == null && !isReviewer) {
            Text(
                if (hi) "Location नहीं मिली — ऑर्डर के लिए checkout पर location ज़रूरी होगी।"
                else "Location not found — it will be needed at checkout to order.",
                color = Slate600, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp)
            )
        }
        if (syncError.isNotBlank()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(syncError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { vm.retrySync() }) { Text(if (hi) "फिर कोशिश करें" else "Retry", fontSize = 12.sp) }
            }
        }
        if (cartMessage.isNotBlank()) {
            Text(cartMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
        }
        if (searching) {
            // ---- Item results across all open shops ----
            if (searchLoading && searchResults.isEmpty()) {
                // Skeleton handoff: asal product row ke shape me, phir
                // 200ms crossfade se asal results (premium point 1).
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(if (hi) "सभी दुकानों में सामान खोज रहे हैं…" else "Searching items in all shops…", color = Slate600, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    PremiumSkeletonProductRows(4)
                }
            } else if (searchResults.isEmpty() && items.isEmpty()) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.SearchOff, null, Modifier.size(54.dp), tint = Slate600)
                    Spacer(Modifier.height(10.dp))
                    Text(if (hi) "\"$search\" नहीं मिला" else "No results for \"$search\"", fontWeight = FontWeight.Bold)
                    Text(if (hi) "दूसरी spelling आज़माएँ — हिंदी या English, दोनों चलेगा।" else "Try another spelling — Hindi or English both work.", color = Slate600, fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(onClick = { vm.shopSearch.value = "" }) { Text(if (hi) "सभी दुकानें देखें" else "See all shops", fontWeight = FontWeight.Bold) }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                    if (searchResults.isNotEmpty()) {
                        item { Text(if (hi) "सामान (${searchResults.size})" else "Items (${searchResults.size})", fontWeight = FontWeight.Black, fontSize = 16.sp, color = TrustBlue700) }
                        items(searchResults) { hit ->
                            val qty = cart.items.find { it.product.productId == hit.product.productId }?.qty ?: 0
                            ReadySearchResultCard(
                                hit = hit, hi = hi, qty = qty,
                                distanceKm = vm.distanceToShop(hit.shop),
                                blockReason = vm.searchBlockReason(hit),
                                onAdd = { vm.addFromSearch(hit) },
                                onMore = { vm.setCartQty(hit.product.productId, qty + 1) },
                                onLess = { vm.setCartQty(hit.product.productId, qty - 1) },
                                onOpenShop = { vm.openShop(hit.shop) }
                            )
                        }
                    }
                    if (items.isNotEmpty()) {
                        item { Text(if (hi) "दुकानें" else "Shops", fontWeight = FontWeight.Black, fontSize = 16.sp, color = TrustBlue700) }
                        items(items) { shop -> ReadyShopCard(shop, hi, vm.distanceToShop(shop), isReviewer, favorite = shop.shopId in favoriteShops, onToggleFavorite = { toggleFavoriteShop(shop.shopId) }) { vm.openShop(shop) } }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }
            }
        } else {
            // Ek hi scroll list: category + heading + dukaanen saath
            // scroll hote hain — pehla card bottom nav ke peeche aadha
            // chhupa nahi rehta, poora card hamesha pahunch me hai.
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, top = 0.dp, end = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                item {
                    // Saari 8 categories 4x2 grid me ek saath — koi
                    // tile screen se bahar scroll me chhupa nahi.
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        vm.shopCategories.chunked(4).forEach { rowCats ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowCats.forEach { cat ->
                                    CategoryTile(
                                        cat = cat, hi = hi, selected = category == cat,
                                        modifier = Modifier.weight(1f).height(64.dp)
                                    ) { vm.shopCategory.value = cat }
                                }
                                repeat(4 - rowCats.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                item {
                    Text(
                        if (hi) "आस-पास की दुकानें" else "Shops near you",
                        fontSize = 15.sp, fontWeight = FontWeight.Black, color = Slate900
                    )
                }
                if (items.isEmpty() && shopsLoading) {
                    item {
                        Column(Modifier.fillMaxWidth()) {
                            Text(if (hi) "दुकानें लोड हो रही हैं…" else "Loading shops…", color = Slate600, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(Modifier.height(10.dp))
                            PremiumSkeletonShopCards(4)
                        }
                    }
                } else if (items.isEmpty()) {
                    item { EmptyShops(hi) }
                } else {
                    items(items) { shop -> ReadyShopCard(shop, hi, vm.distanceToShop(shop), isReviewer, favorite = shop.shopId in favoriteShops, onToggleFavorite = { toggleFavoriteShop(shop.shopId) }) { vm.openShop(shop) } }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
        // Cart bar on Home too: items added from search must be checkout-able
        // without first opening the shop.
        val cartShop = allShops.find { it.shopId == cart.shopId }
        if (!cart.isEmpty && cartShop != null) {
            val distanceKm = vm.orderDistanceKm(cartShop)
            Surface(color = TrustBlue700, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("${cartShop.name} • ${itemCountLabel(cart.totalQty, hi)}", color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CartBarTotal(cart.totalPaise(distanceKm), cart.deliveryFeePaise(distanceKm), hi)
                    }
                    Button(onClick = { vm.openCheckout() }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TrustBlue700)) {
                        Icon(Icons.Default.ShoppingCart, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hi) "कार्ट देखें" else "View cart", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    }
}

/** One item-search result: item, its shop, distance, price, add/stepper. */
@Composable
private fun ReadySearchResultCard(
    hit: com.example.data.ProductSearchHit, hi: Boolean, qty: Int, distanceKm: Double?,
    blockReason: String?, onAdd: () -> Unit, onMore: () -> Unit, onLess: () -> Unit, onOpenShop: () -> Unit
) {
    val product = hit.product
    val shop = hit.shop
    val outOfStock = !product.available || product.stock <= 0
    val cap = minOf(product.stock, MAX_QTY_PER_PRODUCT)
    val atCap = qty >= cap && cap > 0
    var photoOpen by remember(product.productId) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    if (photoOpen && product.imageUrl.isNotBlank()) {
        PremiumPhotoSheet(product.imageUrl, displayProductName(product, hi), PriceFormat.formatPaise(product.pricePaise)) { photoOpen = false }
    }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = TrueWhite), border = BorderStroke(1.dp, Slate100)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (product.imageUrl.isNotBlank()) AsyncImage(model = product.imageUrl, contentDescription = product.nameEn, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).clickable { photoOpen = true }, contentScale = ContentScale.Crop)
            else Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(shopCategoryColor(shop.category)), contentAlignment = Alignment.Center) { Icon(productIcon(product), null, Modifier.size(30.dp), tint = shopCategoryInk(shop.category)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(displayProductName(product, hi), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (product.unit.isNotBlank()) Text(product.unit, color = Slate600, fontSize = 12.sp)
                Text(PriceFormat.formatPaise(product.pricePaise), color = TrustBlue700, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text(
                    buildString {
                        append(shop.name)
                        if (shop.isDemoShop) append(if (hi) " • डेमो दुकान" else " • Demo shop")
                        else if (distanceKm != null) append(" • ${"%.1f".format(distanceKm)} km")
                        val areaLabel = displayArea(shop.area, hi)
                        if (areaLabel.isNotBlank()) append(" • $areaLabel")
                    },
                    color = Slate600, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onOpenShop() }.padding(vertical = 2.dp)
                )
                if (blockReason != null && qty == 0) {
                    Text(blockReason, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                } else if (!outOfStock && product.stock <= 5) {
                    Text(if (hi) "सिर्फ़ ${product.stock} बचे हैं" else "Only ${product.stock} left", color = Slate600, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            // Pakki chaudi jagah: Add button stepper bane to bhi
            // row ki chaudi/unchai nahi badlegi, list nahi hilegi.
            Box(Modifier.width(118.dp).height(44.dp), contentAlignment = Alignment.CenterEnd) {
            if (outOfStock || product.pricePaise <= 0) {
                Text(if (hi) "उपलब्ध नहीं" else "Unavailable", color = Slate600, fontSize = 11.sp, textAlign = TextAlign.End, maxLines = 2, modifier = Modifier.fillMaxWidth())
            } else if (qty == 0) {
                OutlinedButton(onClick = onAdd, enabled = blockReason == null, modifier = Modifier.width(96.dp).height(44.dp)) { Text(if (hi) "जोड़ें" else "Add", fontWeight = FontWeight.Bold) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onLess() }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Remove, contentDescription = if (hi) "कम करें" else "Decrease", tint = TrustBlue700) }
                    Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { RollingNumberText("$qty", color = Slate900, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onMore() }, enabled = blockReason == null && !atCap, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Add, contentDescription = if (hi) "बढ़ाएँ" else "Increase", tint = if (blockReason == null && !atCap) TrustBlue700 else Slate600)
                    }
                }
            }
            }
        }
    }
}

@Composable private fun EmptyShops(hi: Boolean) { Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(Icons.Default.SearchOff, null, Modifier.size(54.dp), tint = Slate600); Spacer(Modifier.height(10.dp)); Text(if (hi) "अभी कोई दुकान नहीं मिली" else "No shops found yet", fontWeight = FontWeight.Bold); Text(if (hi) "दूसरा शब्द या श्रेणी आज़माएँ" else "Try another search or category", color = Slate600, fontSize = 13.sp) } }

@Composable private fun ReadyShopCard(shop: Shop, hi: Boolean, distanceKm: Double? = null, isReviewer: Boolean = false, favorite: Boolean = false, onToggleFavorite: () -> Unit = {}, onOpen: () -> Unit) {
    // Service-area gate: an out-of-range shop stays visible (never silently
    // hidden) but is badged so the customer knows delivery is not available.
    // Reviewer account ko ye badge nahi — uske liye har khuli dukaan orderable hai.
    val outOfRange = !shop.isDemoShop && !isReviewer && distanceKm != null && distanceKm > DeliveryPolicy.effectiveRadiusKm(shop.deliveryRadiusKm)
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = TrueWhite), border = BorderStroke(1.dp, Slate100), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Saaf category illustration: halke rang par professional
            // vector icon gol ghare me (emoji nahi).
            Box(
                Modifier.size(width = 64.dp, height = 64.dp).clip(RoundedCornerShape(14.dp))
                    .background(shopCategoryColor(shop.category)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(TrueWhite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(shopCategoryIcon(shop.category), null, Modifier.size(24.dp), tint = shopCategoryInk(shop.category))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(shop.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (shop.isDemoShop) {
                        Spacer(Modifier.width(6.dp))
                        Surface(shape = RoundedCornerShape(50.dp), color = TrustBlue100) {
                            Text(
                                if (hi) "डेमो दुकान" else "Demo shop",
                                color = TrustBlue700, fontSize = 10.sp, fontWeight = FontWeight.Black,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    listOf(shopCategoryLabel(shop.category, hi), displayArea(shop.area, hi))
                        .filter { it.isNotBlank() }.joinToString(" • "),
                    color = Slate600, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                // Address me dukaan ka naam ghusa ho (jaise "GoVinto
                // Demo Store, Demo") to naam do baar nahi dikhega —
                // sirf barabar hona nahi, andar hona bhi pakda jata hai.
                val normName = shop.name.lowercase().filter { it.isLetterOrDigit() }
                val normAddress = shop.address.lowercase().filter { it.isLetterOrDigit() }
                if (shop.address.isNotBlank() && normName.isNotBlank() &&
                    !normAddress.contains(normName) && !normName.contains(normAddress))
                    Text(shop.address, color = Slate600, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    if (shop.isOpen) if (hi) "● खुली है" else "● Open now" else if (hi) "● अभी बंद है" else "● Closed now",
                    color = if (shop.isOpen) Color(0xFF2E7D32) else Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
                if (shop.isDemoShop) {
                    Text(
                        if (hi) "कहीं से भी ऑर्डर करके टेस्ट करें" else "Order from anywhere to try the app",
                        color = Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                } else if (isReviewer) {
                    Text(
                        if (hi) "Reviewer account — कहीं से भी ऑर्डर टेस्ट करें" else "Reviewer account — test ordering from anywhere",
                        color = Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                } else if (distanceKm != null) {
                    Text(
                        if (outOfRange) if (hi) "${"%.1f".format(distanceKm)} km दूर — यहाँ delivery नहीं" else "${"%.1f".format(distanceKm)} km away — no delivery here"
                        else if (hi) "${"%.1f".format(distanceKm)} km दूर" else "${"%.1f".format(distanceKm)} km away",
                        color = if (outOfRange) MaterialTheme.colorScheme.error else Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LiquidHeartButton(favorite = favorite, hi = hi, onToggle = onToggleFavorite)
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Slate100),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = Slate600)
                }
            }
        }
    }
}

// ---- Shop catalogue + cart ----

/**
 * Area ka naam English mode me tabhi dikhao jab woh Roman me ho —
 * Hindi aksharon wala naam English screen par nahi aana chahiye.
 */
private fun displayArea(area: String, hi: Boolean): String =
    if (hi || area.none { it in '\u0900'..'\u097F' }) area else ""

/** Hindi name only when the shop actually wrote one; otherwise fall back to English. */
private fun displayProductName(item: ShopProduct, hi: Boolean) = if (hi && item.nameHi.isNotBlank()) item.nameHi else item.nameEn

/** "1 item" / "2 items" — grammar sahi, Hindi me "1 सामान". */
private fun itemCountLabel(qty: Int, hi: Boolean): String =
    if (hi) "$qty सामान" else if (qty == 1) "1 item" else "$qty items"

/**
 * Cart bar ka total: kul rakam ke saath saaf ishara ki delivery charge
 * juda hai (ya muft hai) — checkout par achanak badha hua total nahi
 * lagna chahiye. Asal niyam hi: ₹699+ 5 km ke andar muft.
 */
@Composable
private fun CartBarTotal(totalPaise: Long, feePaise: Long, hi: Boolean) {
    Column {
        RollingNumberText(PriceFormat.formatPaise(totalPaise), color = Color.White, fontSize = 20.sp)
        Text(
            if (feePaise == 0L) if (hi) "डिलीवरी मुफ़्त" else "Free delivery"
            else if (hi) "डिलीवरी शुल्क सहित" else "Including delivery fee",
            color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ReadyShopDetail(vm: ReadyMarketplaceViewModel, shop: Shop, hi: Boolean) {
    val products by vm.shopProducts.collectAsState()
    val productsLoading by vm.shopProductsLoading.collectAsState()
    val productsLoadedFor by vm.shopProductsLoadedFor.collectAsState()
    val cart by vm.cart.collectAsState()
    val cartMessage by vm.cartMessage.collectAsState()
    val reorderMessage by vm.reorderMessage.collectAsState()
    val syncError by vm.syncError.collectAsState()
    val deliveryLocation by vm.deliveryLocation.collectAsState()
    // Reviewer flag padha jaye to blockReason/distance dobara banein.
    val isReviewer by vm.isReviewer.collectAsState()
    val cartQtyByProduct = cart.items.associate { it.product.productId to it.qty }
    // List state yahan upar: loading/empty branch aane-jaane par bhi
    // scroll jagah yaad rahe — Add dabane par list jump nahi karegi.
    val shopListState = rememberLazyListState()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.closeShop() }) { Icon(Icons.Default.ArrowBack, null) }
            Column(Modifier.weight(1f)) {
                Text(shop.name, fontSize = 22.sp, fontWeight = FontWeight.Black, color = TrustBlue700, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(shopCategoryLabel(shop.category, hi), displayArea(shop.area, hi))
                        .filter { it.isNotBlank() }.joinToString(" • "),
                    color = Slate600, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                if (shop.isOpen) if (hi) "खुली है" else "Open" else if (hi) "बंद है" else "Closed",
                color = if (shop.isOpen) TrustBlue700 else Slate600, fontWeight = FontWeight.Bold, fontSize = 12.sp
            )
        }
        // One clear reason when ordering is impossible (closed / no shop GPS /
        // no customer location / out of range) — browsing always works.
        val distanceKm = vm.orderDistanceKm(shop)
        val blockReason = vm.shopOrderBlockReason(shop)
        if (shop.isDemoShop) {
            Surface(
                color = TrustBlue100, shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Text(
                    if (hi) "यह डेमो दुकान है — ऑर्डर का पूरा तरीका टेस्ट करने के लिए। असली दुकानें आपके area में खुलने पर यहाँ दिखेंगी।"
                    else "This is a demo shop to try the full ordering flow. Real shops near you will appear here as they open.",
                    color = TrustBlue700, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
        if (blockReason != null) {
            Text(
                blockReason,
                color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }
        if (deliveryLocation == null && !shop.isDemoShop && !isReviewer) LocationCaptureButton(vm, hi)
        if (syncError.isNotBlank()) {
            Text(syncError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
        }
        if (cartMessage.isNotBlank()) {
            Text(cartMessage, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp))
        }
        if (reorderMessage.isNotBlank()) {
            Surface(
                color = TrustBlue100,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Text(
                    reorderMessage,
                    color = TrustBlue700,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }
        var shopQuery by remember(shop.shopId) { mutableStateOf("") }
        val visibleProducts = if (shopQuery.isBlank()) products else products.filter {
            com.example.data.searchMatchScore(shopQuery, it.nameEn, it.nameHi) >= 0
        }
        if (products.size > 6) {
            OutlinedTextField(
                value = shopQuery, onValueChange = { shopQuery = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                placeholder = { Text(if (hi) "इस दुकान में सामान खोजें" else "Search items in this shop") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = { if (shopQuery.isNotEmpty()) IconButton(onClick = { shopQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = if (hi) "खोज साफ़ करें" else "Clear search") } },
                singleLine = true, shape = RoundedCornerShape(18.dp)
            )
        }
        // Cart bar list ke upar overlay hai: Add dabane par list ka
        // size nahi badalta, isliye list khud scroll nahi hoti aur
        // neeche ki row bar/nav ke peeche nahi chhupati (bottom
        // padding bar ki unchai se zyada rakha hai).
        Box(Modifier.weight(1f).fillMaxWidth()) {
        // Skeleton handoff: loading -> asal list 200ms crossfade se.
        Crossfade(
            targetState = when {
                products.isEmpty() && (productsLoading || productsLoadedFor != shop.shopId) -> "loading"
                products.isEmpty() -> "empty"
                visibleProducts.isEmpty() -> "nomatch"
                else -> "list"
            },
            animationSpec = tween(200), label = "skeletonHandoff"
        ) { state ->
        if (state == "loading") {
            // Saaman load ho raha hai — asal product row ke shape ke
            // skeleton, "saaman nahi hai" galat sandesh kabhi nahi.
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(if (hi) "दुकान का सामान लोड हो रहा है…" else "Loading this shop's items…", color = Slate600, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                PremiumSkeletonProductRows(5)
            }
        } else if (state == "empty") {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Storefront, null, Modifier.size(54.dp), tint = Slate600)
                Spacer(Modifier.height(10.dp))
                Text(if (hi) "इस दुकान में अभी सामान नहीं है" else "No products in this shop yet", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        } else if (state == "nomatch") {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.SearchOff, null, Modifier.size(54.dp), tint = Slate600)
                Spacer(Modifier.height(10.dp))
                Text(if (hi) "इस दुकान में \"$shopQuery\" नहीं मिला" else "No \"$shopQuery\" in this shop", fontWeight = FontWeight.Bold)
                Text(if (hi) "दूसरी spelling आज़माएँ या खोज साफ़ करें।" else "Try another spelling or clear the search.", color = Slate600, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                state = shopListState,
                contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleProducts, key = { it.productId }) { product ->
                    val qty = cartQtyByProduct[product.productId] ?: 0
                    ReadyProductRow(product, qty, hi, blockReason = vm.productBlockReason(product), displayReason = vm.productBlockReason(product, includeShopReason = false),
                        onAdd = { vm.addToCart(product) },
                        onMore = { vm.setCartQty(product.productId, qty + 1) },
                        onLess = { vm.setCartQty(product.productId, qty - 1) })
                }
            }
        }
        }
        if (!cart.isEmpty) {
            // Cart dusri dukaan ka ho to saaf batao — checkout cart wali
            // dukaan ke naam se hi khulega (galat naam kabhi nahi).
            val cartOfThisShop = cart.shopId == shop.shopId
            val cartShopName = vm.cartShop()?.name.orEmpty()
            Surface(color = TrustBlue700, shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (cartOfThisShop) itemCountLabel(cart.totalQty, hi)
                            else if (hi) "कार्ट में $cartShopName का सामान है"
                            else "Cart has items from $cartShopName",
                            color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        val cartDistanceKm = if (cartOfThisShop) distanceKm else vm.cartShop()?.let { vm.orderDistanceKm(it) }
                        CartBarTotal(cart.totalPaise(cartDistanceKm), cart.deliveryFeePaise(cartDistanceKm), hi)
                    }
                    Button(onClick = { vm.openCheckout() }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = TrustBlue700)) {
                        Icon(Icons.Default.ShoppingCart, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (hi) "कार्ट देखें" else "View cart", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        }
    }
}

@Composable private fun ReadyProductRow(product: ShopProduct, qty: Int, hi: Boolean, blockReason: String?, displayReason: String?, onAdd: () -> Unit, onMore: () -> Unit, onLess: () -> Unit) {
    val outOfStock = !product.available || product.stock <= 0
    val cap = minOf(product.stock, MAX_QTY_PER_PRODUCT)
    val atCap = qty >= cap && cap > 0
    var photoOpen by remember(product.productId) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    if (photoOpen && product.imageUrl.isNotBlank()) {
        PremiumPhotoSheet(product.imageUrl, displayProductName(product, hi), PriceFormat.formatPaise(product.pricePaise)) { photoOpen = false }
    }
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = TrueWhite), border = BorderStroke(1.dp, Slate100)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (product.imageUrl.isNotBlank()) AsyncImage(model = product.imageUrl, contentDescription = product.nameEn, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).clickable { photoOpen = true }, contentScale = ContentScale.Crop)
            else Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(TrustBlue100), contentAlignment = Alignment.Center) { Icon(productIcon(product), null, Modifier.size(30.dp), tint = TrustBlue700) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(displayProductName(product, hi), fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (product.unit.isNotBlank()) Text(product.unit, color = Slate600, fontSize = 12.sp)
                Text(PriceFormat.formatPaise(product.pricePaise), color = TrustBlue700, fontSize = 16.sp, fontWeight = FontWeight.Black)
                if (displayReason != null) {
                    Text(displayReason, color = MaterialTheme.colorScheme.error, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                } else if (!outOfStock && product.stock <= 5) {
                    Text(if (hi) "सिर्फ़ ${product.stock} बचे हैं" else "Only ${product.stock} left", color = Slate600, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            // Pakki chaudi jagah (search card jaisi hi): Add button
            // stepper bane ya qty 9 se 10 ho, row ki chaudi/unchai
            // nahi badlegi — Add dabane par list jump nahi karegi.
            Box(Modifier.width(118.dp).height(44.dp), contentAlignment = Alignment.CenterEnd) {
                if (outOfStock || product.pricePaise <= 0) {
                    Text(
                        if (hi) "उपलब्ध नहीं" else "Unavailable",
                        color = Slate600, fontSize = 11.sp, textAlign = TextAlign.End,
                        maxLines = 2, modifier = Modifier.fillMaxWidth()
                    )
                } else if (qty == 0) {
                    OutlinedButton(onClick = onAdd, enabled = blockReason == null, modifier = Modifier.width(96.dp).height(44.dp)) { Text(if (hi) "जोड़ें" else "Add", fontWeight = FontWeight.Bold) }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onLess() }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Remove, contentDescription = if (hi) "कम करें" else "Decrease", tint = TrustBlue700) }
                        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { RollingNumberText("$qty", color = Slate900, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onMore() }, enabled = blockReason == null && !atCap, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Add, contentDescription = if (hi) "बढ़ाएँ" else "Increase", tint = if (blockReason == null && !atCap) TrustBlue700 else Slate600)
                        }
                    }
                }
            }
        }
    }
}

// ---- Checkout ----

@Composable
private fun ReadyCheckout(vm: ReadyMarketplaceViewModel, shop: Shop, hi: Boolean) {
    val cart by vm.cart.collectAsState()
    val name by vm.checkoutName.collectAsState()
    val phone by vm.checkoutPhone.collectAsState()
    val address by vm.checkoutAddress.collectAsState()
    val error by vm.orderError.collectAsState()
    val placing by vm.placingOrder.collectAsState()
    // Service-area gate: distance-based fee for this shop + cart.
    // Demo shop counts as 0 km and is never out of range (store review).
    val isReviewer by vm.isReviewer.collectAsState()
    val distanceKm = vm.orderDistanceKm(shop)
    val quote = vm.deliveryQuote()
    val effectiveRadius = vm.effectiveRadiusKm(shop)
    val outOfRange = !shop.isDemoShop && !isReviewer && distanceKm != null && distanceKm > effectiveRadius
    val blockReason = vm.shopOrderBlockReason(shop)
    val serviceUnavailable by vm.serviceUnavailable.collectAsState()
    val deliveryLocation by vm.deliveryLocation.collectAsState()
    val profile by vm.customerProfile.collectAsState()
    // Rohit ka niyam: sahi mobile number bina order bilkul nahi. Button
    // band rahega jab tak number sahi na ho. Sirf reviewer/demo par
    // 6-9 wala niyam hata hai — 10 ank phir bhi lazmi hain.
    val relaxedPhone = isReviewer || shop.isDemoShop
    val phoneValid = if (relaxedPhone) PhoneValidation.isValidRelaxed(phone) else PhoneValidation.isValid(phone)
    // Location gate: scroll content aur sticky footer dono ko chahiye,
    // isliye yahan upar rakha hai (andar rakha to footer me unresolved).
    val locationMissing = !shop.isDemoShop && !isReviewer && deliveryLocation == null
    val locationStale = !shop.isDemoShop && !isReviewer && deliveryLocation != null && !deliveryLocation!!.isFresh()
    val checkoutScroll = rememberScrollState()
    val checkoutScope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().imePadding()) {
    Column(Modifier.weight(1f).verticalScroll(checkoutScroll).padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.closeCheckout() }) { Icon(Icons.Default.ArrowBack, null) }
            Text(if (hi) "ऑर्डर करें" else "Checkout", fontSize = 26.sp, fontWeight = FontWeight.Black, color = TrustBlue700)
        }
        Text(shop.name, color = Slate600, fontWeight = FontWeight.Bold)
        if (shop.isDemoShop) Text(if (hi) "डेमो दुकान — यह टेस्ट ऑर्डर है" else "Demo shop — this is a test order", color = TrustBlue700, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = TrueWhite), border = BorderStroke(1.dp, Slate100)) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(TrustBlue100), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Home, null, Modifier.size(20.dp), tint = TrustBlue700)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (hi) "डिलीवरी का पता" else "Delivery address", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Slate900)
                    if (name.isNotBlank() || phone.isNotBlank()) {
                        Text(listOf(name.trim(), phone.trim()).filter { it.isNotBlank() }.joinToString(" • "), color = Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        address.ifBlank { if (hi) "पता अभी नहीं लिखा है — नीचे पूरा पता लिखें, तभी ऑर्डर होगा।" else "No address yet — write your full address below to order." },
                        color = if (address.isBlank()) MaterialTheme.colorScheme.error else Slate900,
                        fontSize = 13.sp, fontWeight = if (address.isBlank()) FontWeight.Bold else FontWeight.SemiBold
                    )
                    if (profile.address.isNotBlank() && address.trim() == profile.address.trim()) {
                        Text(if (hi) "सहेजा गया पता लग रहा है" else "Using your saved address", color = TrustBlue700, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = { checkoutScope.launch { checkoutScroll.animateScrollTo(checkoutScroll.maxValue) } }) {
                    Text(if (address.isBlank()) if (hi) "लिखें" else "Add" else if (hi) "बदलें" else "Change", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (!shop.isDemoShop && !isReviewer) {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = if (deliveryLocation != null) TrustBlue100 else MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        if (deliveryLocation != null) if (hi) "आपकी current location मिल गई है" else "Your current location is set"
                        else if (hi) "ऑर्डर के लिए current location ज़रूरी है" else "Current location is required to order",
                        fontWeight = FontWeight.Black, fontSize = 15.sp
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (hi) "Location के बिना ऑर्डर नहीं होगा। आपकी location ऑर्डर के साथ rider को मिलती है, ताकि वह Google Maps पर सीधे आपके घर तक पहुँच सके और delivery fee सही लगे।"
                        else "Orders cannot be placed without location. Your location goes to the rider with the order so they can reach your home directly on Google Maps, and so the delivery fee is correct.",
                        fontSize = 12.sp, color = Slate600
                    )
                }
            }
            LocationCaptureButton(vm, hi)
        }
        if (isReviewer && !shop.isDemoShop) {
            Text(if (hi) "Reviewer account — location की छूट है, कहीं से भी ऑर्डर टेस्ट करें" else "Reviewer account — location exempt, test ordering from anywhere", color = TrustBlue700, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        } else if (distanceKm != null && !shop.isDemoShop) {
            Text(if (hi) "दुकान से ${"%.1f".format(distanceKm)} km दूर • Delivery ${effectiveRadius.toInt()} km तक" else "${"%.1f".format(distanceKm)} km from this shop • Delivery within ${effectiveRadius.toInt()} km", color = Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        } else if (!shop.isDemoShop && !isReviewer && (shop.shopLat == null || shop.shopLng == null)) {
            Text(if (hi) "इस दुकान की location अभी set नहीं है, इसलिए अभी ऑर्डर नहीं हो सकता।" else "This shop has not set its location yet, so ordering is not possible right now.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = TrueWhite), border = BorderStroke(1.dp, Slate100)) {
            Column(Modifier.padding(14.dp)) {
                cart.items.forEach { item ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayProductName(item.product, hi), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                            Text("${PriceFormat.formatPaise(item.product.pricePaise)}${if (item.product.unit.isNotBlank()) " • ${item.product.unit}" else ""}", color = Slate600, fontSize = 11.sp)
                        }
                        IconButton(onClick = { vm.setCartQty(item.product.productId, item.qty - 1) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Remove, contentDescription = if (hi) "कम करें" else "Decrease", tint = TrustBlue700)
                        }
                        Text("${item.qty}", fontWeight = FontWeight.Bold)
                        IconButton(onClick = { vm.setCartQty(item.product.productId, item.qty + 1) }, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.Default.Add, contentDescription = if (hi) "बढ़ाएँ" else "Increase", tint = TrustBlue700)
                        }
                        Text(PriceFormat.formatPaise(item.lineTotalPaise), fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { vm.clearCart(); vm.closeCheckout() }) {
                        Text(if (hi) "कार्ट खाली करें" else "Clear cart", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                // Bill card — har charge saaf alag line me, professional.
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = TrustBlue100), border = BorderStroke(1.dp, Slate100)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(if (hi) "सामान" else "Subtotal", color = Slate600); Text(PriceFormat.formatPaise(cart.subtotalPaise()), fontWeight = FontWeight.SemiBold) }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (hi) "डिलीवरी शुल्क" else "Delivery fee", color = Slate600)
                            Text(
                                if (quote != null && quote.baseDeliveryFeePaise == 0L) if (hi) "मुफ़्त" else "Free"
                                else PriceFormat.formatPaise(quote?.baseDeliveryFeePaise ?: cart.deliveryFeePaise(distanceKm)),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (quote != null && quote.smallOrderFeePaise > 0L) {
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (hi) "छोटा ऑर्डर शुल्क (₹99 से कम)" else "Small order fee (below ₹99)", color = Slate600, fontSize = 13.sp)
                                Text(PriceFormat.formatPaise(quote.smallOrderFeePaise), fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = Slate100)
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(if (hi) "कुल (नकद देना है)" else "Total (pay in cash)", fontWeight = FontWeight.Black, fontSize = 17.sp); RollingNumberText(PriceFormat.formatPaise(cart.totalPaise(distanceKm)), color = TrustBlue700, fontSize = 17.sp) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                // Naye niyam ki saaf jaankari (Rohit 2026-12-18).
                if (quote?.isFreeDelivery == true) {
                    Text(if (hi) "डिलीवरी मुफ़्त है (₹699+ ऑर्डर, 5 km के अंदर)" else "Delivery is free (₹699+ order, within 5 km)", color = TrustBlue700, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                } else if (quote != null && quote.amountToFreeDeliveryPaise > 0L && cart.subtotalPaise() >= 49_900L) {
                    Text(if (hi) "₹499+ पर डिलीवरी आधी लग रही है • ${PriceFormat.formatPaise(quote.amountToFreeDeliveryPaise)} और जोड़ें तो डिलीवरी मुफ़्त (5 km के अंदर)" else "Half delivery fee on ₹499+ • Add ${PriceFormat.formatPaise(quote.amountToFreeDeliveryPaise)} more for free delivery (within 5 km)", color = TrustBlue700, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                } else if (distanceKm != null && distanceKm > 5.0) {
                    Text(if (hi) "₹499+ पर डिलीवरी आधी • ₹699+ पर भी 5–8 km में ₹30 delivery लगेगा" else "Half delivery fee on ₹499+ • Even above ₹699, 5–8 km delivery costs ₹30", color = Slate600, fontSize = 11.sp)
                } else {
                    Text(if (hi) "₹499+ पर डिलीवरी आधी • ₹699+ पर 5 km के अंदर मुफ़्त" else "Half delivery fee on ₹499+ • Free above ₹699 within 5 km", color = Slate600, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = name, onValueChange = { vm.checkoutName.value = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (hi) "आपका नाम" else "Your name") }, singleLine = true, enabled = !placing)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = phone, onValueChange = { vm.checkoutPhone.value = it.filter { ch -> ch.isDigit() }.take(12) }, modifier = Modifier.fillMaxWidth(), label = { Text(if (hi) "मोबाइल नंबर (10 अंक) *" else "Mobile number (10 digits) *") }, supportingText = { Text(if (phoneValid) if (hi) "✓ मोबाइल नंबर सही है" else "✓ Mobile number looks correct" else if (relaxedPhone) if (hi) "ऑर्डर के लिए 10 अंकों का नंबर लिखें" else "Enter any 10-digit number to order" else if (hi) "ऑर्डर के लिए सही मोबाइल नंबर ज़रूरी है (6-9 से शुरू, 10 अंक; +91 भी चलेगा)" else "A correct mobile number is required to order (10 digits starting 6-9; +91 is fine)") }, isError = !phoneValid, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, enabled = !placing)
        if (!profile.isComplete) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (hi) "Profile अधूरी है — एक बार भर दें, फिर हर ऑर्डर पर अपने आप आएगा।" else "Your profile is incomplete — fill it once and it will come pre-filled on every order.", color = Slate600, fontSize = 12.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.setScreen("profile") }) { Text(if (hi) "Profile भरें" else "Fill profile", fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = address, onValueChange = { vm.checkoutAddress.value = it }, modifier = Modifier.fillMaxWidth().height(72.dp), label = { Text(if (hi) "डिलीवरी का पूरा पता" else "Full delivery address") }, maxLines = 4, enabled = !placing)
        Spacer(Modifier.height(10.dp))
        Text(if (hi) "भुगतान" else "Payment", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        // MJ-1: COD only. The UPI chip was removed — it collected no payment
        // and stored the order as "paid by UPI" with no money moved.
        // Static label, not a button: COD is the only payment method.
        Surface(color = TrustBlue100, shape = RoundedCornerShape(10.dp)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Check, null, Modifier.size(16.dp), tint = TrustBlue700)
                Spacer(Modifier.width(6.dp))
                Text(if (hi) "नकद (COD)" else "Cash (COD)", fontWeight = FontWeight.Bold, color = TrustBlue700)
            }
        }
        Text(if (hi) "डिलीवरी पर नकद भुगतान करें • डिलीवरी 24 घंटे के अंदर" else "Pay in cash on delivery • Delivery within 24 hours", color = Slate600, fontSize = 12.sp)
        if (error.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        // Service-area gate: out-of-range orders are blocked, never taken.
        if (outOfRange || serviceUnavailable) {
            Spacer(Modifier.height(10.dp))
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(14.dp)) {
                    Text(if (hi) "Govinto अभी आपके area में नहीं है" else "Govinto does not serve your area yet", fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(if (hi) "यह दुकान आपके यहाँ ${effectiveRadius.toInt()} km के अंदर delivery नहीं करती, इसलिए यह ऑर्डर नहीं हो सकता। अपने पास की दुकान चुनें।" else "This shop does not deliver within ${effectiveRadius.toInt()} km of you, so this order cannot be placed. Please pick a shop near you.", fontSize = 12.sp, color = Slate600)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { vm.closeCheckout(); vm.closeShop(); vm.setScreen("home") }) { Text(if (hi) "दुकानें देखें" else "Browse shops", fontWeight = FontWeight.Bold) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (blockReason != null) {
            Text(blockReason, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }
        if (locationMissing || locationStale) {
            Text(
                if (locationMissing) if (hi) "पहले ऊपर से अपनी current location share करें, तभी ऑर्डर होगा।" else "Share your current location above first — only then can you order."
                else if (hi) "Location पुरानी है — ऊपर 'बदलें / Refresh' दबाकर current location share करें।" else "Location is old — tap 'Change / Refresh' above to share your current location.",
                color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
        }
        if (!phoneValid) {
            Text(if (hi) "ऑर्डर के लिए सही मोबाइल नंबर ज़रूरी है — ऊपर अपना 10 अंकों का नंबर लिखें, तभी ऑर्डर होगा।" else "A correct mobile number is required to order — enter your 10-digit number above to place the order.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }
        // Scroll wala hissa footer ke upar hi khatm hota hai (footer
        // layout me alag hai, overlay nahi) — ye sirf saans ki jagah
        // hai, aakhri field footer ke peeche kabhi nahi dhakega.
        Spacer(Modifier.height(28.dp))
    }
    // Sticky footer: bill ka kul + order button hamesha dikhta hai,
    // bottom nav se takrata nahi (Scaffold padding ke andar hai).
    Surface(color = TrueWhite, shadowElevation = 8.dp) {
        // Compact footer: kul rakam bayein, button dayein — bill/form
        // ko dhakta nahi, khaali jagah bhi kam.
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(if (hi) "कुल (नकद)" else "Total (cash)", color = Slate600, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                RollingNumberText(PriceFormat.formatPaise(cart.totalPaise(distanceKm)), color = TrustBlue700, fontSize = 20.sp)
            }
            Spacer(Modifier.width(16.dp))
            // Hold-to-confirm (COD): 1 second dabaye rakho, beech me
            // chhoda to order nahi hoga. Button khud progress bharta
            // hai, pakka hone par checkmark, phir order chalta hai.
            HoldToConfirmOrderButton(
                enabled = !placing && phoneValid && !outOfRange && blockReason == null && !locationMissing && !locationStale,
                placing = placing,
                hi = hi,
                label = if (hi) "ऑर्डर के लिए दबाकर रखें • ${PriceFormat.formatPaise(cart.totalPaise(distanceKm))}"
                        else "Hold to order • ${PriceFormat.formatPaise(cart.totalPaise(distanceKm))}",
                modifier = Modifier.weight(1f),
                onConfirm = { vm.placeOrder() }
            )
        }
    }
    }
}

// ---- My orders ----

private enum class OrderFilter { ALL, ACTIVE, COMPLETED }

private fun orderStatusLabel(status: OrderStatus, hi: Boolean) = when (status) {
    OrderStatus.PLACED -> if (hi) "ऑर्डर मिला" else "Placed"
    OrderStatus.ACCEPTED -> if (hi) "स्वीकार हुआ" else "Accepted"
    OrderStatus.PACKED -> if (hi) "पैक हो गया" else "Packed"
    OrderStatus.OUT_FOR_DELIVERY -> if (hi) "रास्ते में है" else "Out for delivery"
    OrderStatus.DELIVERED -> if (hi) "डिलीवर हो गया" else "Delivered"
    OrderStatus.CANCELLED -> if (hi) "रद्द हुआ" else "Cancelled"
}

private fun orderStepLabel(status: OrderStatus, hi: Boolean) = when (status) {
    OrderStatus.PLACED -> if (hi) "ऑर्डर मिला" else "Placed"
    OrderStatus.ACCEPTED -> if (hi) "स्वीकार हुआ" else "Accepted"
    OrderStatus.PACKED -> if (hi) "पैक हो गया" else "Packed"
    OrderStatus.OUT_FOR_DELIVERY -> if (hi) "रास्ते में" else "On the way"
    OrderStatus.DELIVERED -> if (hi) "पहुँचेगा" else "Delivered"
    OrderStatus.CANCELLED -> if (hi) "रद्द हुआ" else "Cancelled"
}

private val ORDER_STEPS = listOf(
    OrderStatus.PLACED,
    OrderStatus.ACCEPTED,
    OrderStatus.PACKED,
    OrderStatus.OUT_FOR_DELIVERY,
    OrderStatus.DELIVERED
)

private fun formatOrderTime(createdAt: Long): String =
    // Hamesha IST — phone/emulator ka timezone kuch bhi ho, samay sahi.
    SimpleDateFormat("dd MMM, hh:mm a", Locale("en", "IN")).apply {
        timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
    }.format(Date(createdAt))

@Composable
private fun OrderFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(50.dp),
        color = if (selected) TrustBlue700 else TrueWhite,
        border = BorderStroke(1.dp, if (selected) TrustBlue700 else ProfileBorder),
        shadowElevation = if (selected) 3.dp else 0.dp
    ) {
        Text(
            label,
            color = if (selected) Color.White else Slate900,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun OrderMessageBanner(text: String, isError: Boolean) {
    Surface(
        color = if (isError) ProfileRedBg else ProfileBlueBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isError) Color(0xFFFECACA) else TrustBlue100),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (isError) Icons.Default.Info else Icons.Default.CheckCircle,
                null,
                Modifier.size(18.dp),
                tint = if (isError) ProfileRed else TrustBlue700
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                color = if (isError) ProfileRed else TrustBlue700,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ReadyOrders(vm: ReadyMarketplaceViewModel, hi: Boolean, isLoggedIn: Boolean = true) {
    val orders by vm.myOrders.collectAsState()
    val cart by vm.cart.collectAsState()
    val allProducts by vm.allProducts.collectAsState()
    val reorderLoadingOrderId by vm.reorderLoadingOrderId.collectAsState()
    val syncError by vm.syncError.collectAsState()
    val orderError by vm.orderError.collectAsState()
    val orderSuccess by vm.orderSuccess.collectAsState()
    var filter by remember { mutableStateOf(OrderFilter.ALL) }
    var pendingReorder by remember { mutableStateOf<CustomerOrder?>(null) }

    // Naya order hamesha sabse upar — DAO sorting ke upar UI me bhi
    // pakki sorting, taaki purana data kisi bhi kram me aaye to
    // naya order neeche na dab jaye.
    val sortedOrders = remember(orders) {
        orders.sortedWith(
            compareByDescending<CustomerOrder> { it.createdAt }
                .thenByDescending { it.orderId }
        )
    }
    LaunchedEffect(Unit) { vm.refreshMyOrders() }
    val ordersListState = rememberLazyListState()
    val newestOrderId = sortedOrders.firstOrNull()?.orderId
    LaunchedEffect(newestOrderId, filter) {
        if (newestOrderId != null) ordersListState.scrollToItem(0)
    }
    val activeOrders = sortedOrders.filter { !it.statusEnum.isTerminal }
    val completedOrders = sortedOrders.filter { it.statusEnum.isTerminal }
    val visibleOrders = when (filter) {
        OrderFilter.ALL -> sortedOrders
        OrderFilter.ACTIVE -> activeOrders
        OrderFilter.COMPLETED -> completedOrders
    }
    val productImages = remember(allProducts) {
        allProducts
            .filter { it.imageUrl.isNotBlank() }
            .associate { "${it.shopId}/${it.productId}" to it.imageUrl }
    }

    if (pendingReorder != null) {
        val order = pendingReorder!!
        AlertDialog(
            onDismissRequest = { pendingReorder = null },
            title = { Text(if (hi) "कार्ट बदलें?" else "Replace cart?") },
            text = {
                Text(
                    if (hi) "कार्ट में दूसरी दुकान का सामान है। दोबारा मँगाने पर वह हट जाएगा और ${order.shopName} का सामान आ जाएगा।"
                    else "Your cart has items from another shop. Reordering will replace them with items from ${order.shopName}."
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingReorder = null
                    vm.reorder(order, replaceCart = true)
                }) { Text(if (hi) "हाँ, बदलें" else "Yes, replace") }
            },
            dismissButton = {
                TextButton(onClick = { pendingReorder = null }) {
                    Text(if (hi) "रद्द करें" else "Cancel")
                }
            }
        )
    }

    Column(Modifier.fillMaxSize().background(ProfileBg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (hi) "मेरे ऑर्डर" else "My orders",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    color = Slate900
                )
                if (isLoggedIn && orders.isNotEmpty()) {
                    Text(
                        if (hi) "${activeOrders.size} चल रहे • ${completedOrders.size} पूरे हुए"
                        else "${activeOrders.size} active • ${completedOrders.size} completed",
                        color = ProfileMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = TrueWhite,
                border = BorderStroke(1.dp, ProfileBorder),
                shadowElevation = 1.dp
            ) {
                IconButton(onClick = { vm.refreshMyOrders(force = true) }) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = if (hi) "ऑर्डर refresh करें" else "Refresh orders",
                        tint = TrustBlue700
                    )
                }
            }
        }

        if (orderSuccess.isNotBlank()) OrderMessageBanner(orderSuccess, isError = false)
        if (orderError.isNotBlank()) OrderMessageBanner(orderError, isError = true)
        if (syncError.isNotBlank()) OrderMessageBanner(syncError, isError = true)

        if (!isLoggedIn) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = TrueWhite),
                    border = BorderStroke(1.dp, ProfileBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(72.dp).clip(CircleShape).background(ProfileBlueBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ShoppingBag, null, Modifier.size(36.dp), tint = TrustBlue700)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            if (hi) "ऑर्डर देखने के लिए लॉगिन करें" else "Log in to see your orders",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Slate900,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (hi) "दुकानें बिना लॉगिन देख सकते हैं — लॉगिन सिर्फ़ ऑर्डर के लिए चाहिए।"
                            else "You can browse shops without logging in — login is only needed to order.",
                            color = ProfileMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { vm.requestLogin() },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                if (hi) "Google से लॉगिन करें" else "Log in with Google",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        } else if (orders.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = TrueWhite),
                    border = BorderStroke(1.dp, ProfileBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier.size(72.dp).clip(CircleShape).background(ProfileBlueBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ShoppingBag, null, Modifier.size(36.dp), tint = TrustBlue700)
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            if (hi) "अभी कोई ऑर्डर नहीं" else "No orders yet",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Slate900
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (hi) "दुकान से सामान चुनकर पहला ऑर्डर करें"
                            else "Pick items from a shop to place your first order",
                            color = ProfileMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = { vm.setScreen("home") },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Icon(Icons.Default.Storefront, null, Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (hi) "दुकानें देखें" else "Browse shops", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OrderFilterChip(
                        label = if (hi) "सभी (${orders.size})" else "All (${orders.size})",
                        selected = filter == OrderFilter.ALL,
                        onClick = { filter = OrderFilter.ALL }
                    )
                }
                item {
                    OrderFilterChip(
                        label = if (hi) "चल रहे (${activeOrders.size})" else "Active (${activeOrders.size})",
                        selected = filter == OrderFilter.ACTIVE,
                        onClick = { filter = OrderFilter.ACTIVE }
                    )
                }
                item {
                    OrderFilterChip(
                        label = if (hi) "पूरे हुए (${completedOrders.size})" else "Completed (${completedOrders.size})",
                        selected = filter == OrderFilter.COMPLETED,
                        onClick = { filter = OrderFilter.COMPLETED }
                    )
                }
            }

            if (visibleOrders.isEmpty()) {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = TrueWhite),
                        border = BorderStroke(1.dp, ProfileBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.ShoppingBag, null, Modifier.size(38.dp), tint = ProfileMuted)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                when (filter) {
                                    OrderFilter.ACTIVE -> if (hi) "अभी कोई चल रहा ऑर्डर नहीं" else "No active orders"
                                    OrderFilter.COMPLETED -> if (hi) "अभी कोई पूरा हुआ ऑर्डर नहीं" else "No completed orders"
                                    OrderFilter.ALL -> if (hi) "अभी कोई ऑर्डर नहीं" else "No orders yet"
                                },
                                fontWeight = FontWeight.Bold,
                                color = Slate900
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = ordersListState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleOrders, key = { it.orderId }) { order ->
                        ReadyOrderCard(
                            order = order,
                            hi = hi,
                            productImages = productImages,
                            reorderLoading = reorderLoadingOrderId == order.orderId,
                            onCancel = { vm.cancelOrder(order) },
                            onReorder = {
                                if (!cart.isEmpty && cart.shopId.isNotBlank() && cart.shopId != order.shopId) {
                                    pendingReorder = order
                                } else {
                                    vm.reorder(order)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Live 30-minute countdown from the real pickup moment. Ticks every second
 * while on screen; at zero it says the rider should be arriving — it never
 * invents a new time.
 */
@Composable
private fun PickupCountdown(pickedUpAt: Long, hi: Boolean) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(pickedUpAt) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000L)
        }
    }
    val remainingMs = pickedUpAt + 30L * 60L * 1000L - now
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(TrueWhite),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.DeliveryDining, null, Modifier.size(24.dp), tint = TrustBlue700)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (remainingMs > 0L) {
                val totalSeconds = (remainingMs / 1000L).toInt()
                val mm = totalSeconds / 60
                val ss = totalSeconds % 60
                Text(
                    if (hi) "राइडर रास्ते में है" else "Rider is on the way",
                    color = Slate900,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (hi) "Pickup के बाद 30 मिनट का समय चल रहा है"
                    else "The 30-minute time after pickup is running",
                    color = ProfileMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "%02d:%02d".format(mm, ss),
                    color = TrustBlue700,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                Text(
                    if (hi) "राइडर पहुँचने ही वाला है" else "The rider should be arriving",
                    color = Slate900,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (hi) "डिलीवरी OTP और नकद तैयार रखें।"
                    else "Keep the delivery OTP and cash ready.",
                    color = ProfileMuted,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun OrderStatusChip(status: OrderStatus, hi: Boolean) {
    val (bg, fg) = when (status) {
        OrderStatus.DELIVERED -> ProfileGreenBg to ProfileGreen
        OrderStatus.CANCELLED -> ProfileRedBg to ProfileRed
        OrderStatus.OUT_FOR_DELIVERY -> ProfileAmberBg to ProfileAmber
        OrderStatus.PACKED -> Color(0xFFFFEDD5) to Color(0xFFC2410C)
        OrderStatus.PLACED, OrderStatus.ACCEPTED -> ProfileBlueBg to TrustBlue700
    }
    Surface(shape = RoundedCornerShape(50.dp), color = bg, border = BorderStroke(1.5.dp, fg.copy(alpha = 0.7f)), shadowElevation = 2.dp) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                when (status) {
                    OrderStatus.DELIVERED -> Icons.Default.CheckCircle
                    OrderStatus.CANCELLED -> Icons.Default.Close
                    OrderStatus.OUT_FOR_DELIVERY -> Icons.Default.DeliveryDining
                    OrderStatus.PACKED -> Icons.Default.ShoppingBag
                    OrderStatus.PLACED, OrderStatus.ACCEPTED -> Icons.Default.Schedule
                },
                null,
                Modifier.size(19.dp),
                tint = fg
            )
            Spacer(Modifier.width(6.dp))
            Text(
                orderStatusLabel(status, hi),
                color = fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OrderProgress(status: OrderStatus, hi: Boolean) {
    val currentIndex = ORDER_STEPS.indexOf(status).coerceAtLeast(0)
    Row(Modifier.fillMaxWidth()) {
        ORDER_STEPS.forEachIndexed { index, step ->
            val done = status == OrderStatus.DELIVERED || index < currentIndex
            val current = status != OrderStatus.DELIVERED && index == currentIndex
            val circleColor = when {
                done -> ProfileGreen
                current -> TrustBlue700
                else -> TrueWhite
            }
            val lineColor = if (index <= currentIndex || status == OrderStatus.DELIVERED) {
                ProfileGreen
            } else {
                ProfileBorder
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    Modifier.fillMaxWidth().height(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.weight(1f).height(3.dp)
                            .background(if (index == 0) Color.Transparent else lineColor)
                    )
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(circleColor)
                            .then(
                                if (!done && !current) {
                                    Modifier.background(TrueWhite)
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            done -> Icon(
                                Icons.Default.Check,
                                null,
                                Modifier.size(17.dp),
                                tint = Color.White
                            )
                            current && step == OrderStatus.OUT_FOR_DELIVERY -> Icon(
                                Icons.Default.DeliveryDining,
                                null,
                                Modifier.size(17.dp),
                                tint = Color.White
                            )
                            current -> Box(
                                Modifier.size(10.dp).clip(CircleShape).background(Color.White)
                            )
                            else -> Box(
                                Modifier.size(9.dp).clip(CircleShape).background(ProfileBorder)
                            )
                        }
                    }
                    Box(
                        Modifier.weight(1f).height(3.dp)
                            .background(
                                if (index == ORDER_STEPS.lastIndex) Color.Transparent
                                else if (index < currentIndex || status == OrderStatus.DELIVERED) ProfileGreen
                                else ProfileBorder
                            )
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    orderStepLabel(step, hi),
                    color = when {
                        current -> TrustBlue700
                        done -> ProfileGreen
                        else -> ProfileMuted
                    },
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = if (current || done) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun OrderBillRow(label: String, value: String, bold: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (bold) Slate900 else ProfileMuted,
            fontSize = 13.sp,
            fontWeight = if (bold) FontWeight.Black else FontWeight.Normal,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            color = if (bold) TrustBlue700 else Slate900,
            fontSize = if (bold) 16.sp else 13.sp,
            fontWeight = if (bold) FontWeight.Black else FontWeight.Bold
        )
    }
}

@Composable
private fun ReadyOrderCard(
    order: CustomerOrder,
    hi: Boolean,
    productImages: Map<String, String>,
    reorderLoading: Boolean,
    onCancel: () -> Unit,
    onReorder: () -> Unit
) {
    val status = order.statusEnum
    val context = LocalContext.current
    var showBill by remember(order.orderId) { mutableStateOf(false) }
    var showHelpFallback by remember(order.orderId) { mutableStateOf(false) }
    val riderDigits = order.riderPhone.filter { it.isDigit() }
    val canCallRider = !status.isTerminal && riderDigits.length >= 10

    if (showBill) {
        AlertDialog(
            onDismissRequest = { showBill = false },
            title = {
                Text(
                    if (hi) "बिल / विवरण" else "Bill / details",
                    fontWeight = FontWeight.Black,
                    color = Slate900
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(order.shopName, fontWeight = FontWeight.Bold, color = Slate900)
                    Text(
                        "#${order.orderId.take(8)} • ${formatOrderTime(order.createdAt)}",
                        color = ProfileMuted,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    order.items.forEach { item ->
                        val itemName = if (hi && item.nameHi.isNotBlank()) item.nameHi else item.name
                        OrderBillRow(
                            label = "$itemName × ${item.qty}" +
                                if (item.unit.isNotBlank()) " (${item.unit})" else "",
                            value = PriceFormat.formatPaise(item.lineTotalPaise)
                        )
                    }
                    HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(vertical = 8.dp))
                    OrderBillRow(
                        label = if (hi) "सामान का कुल" else "Items total",
                        value = PriceFormat.formatPaise(order.subtotalPaise)
                    )
                    // Checkout jaisa breakup: delivery aur chhota-order
                    // charge alag line. Kul fee me se chhota-order hissa
                    // asal niyam (₹99 se kam par ₹10) se nikala jata hai.
                    val smallFee = (order.smallOrderFeePaise.takeIf { it > 0L }
                        ?: DeliveryPolicy.smallOrderFeePaise(
                            order.subtotalPaise.takeIf { it > 0L }
                                ?: order.items.sumOf { it.lineTotalPaise }
                        )).coerceAtMost(order.deliveryFeePaise)
                    val baseFee = order.deliveryFeePaise - smallFee
                    OrderBillRow(
                        label = if (hi) "डिलीवरी शुल्क" else "Delivery fee",
                        value = if (baseFee == 0L) {
                            if (hi) "मुफ़्त" else "Free"
                        } else {
                            PriceFormat.formatPaise(baseFee)
                        }
                    )
                    if (smallFee > 0L) {
                        OrderBillRow(
                            label = if (hi) "छोटा ऑर्डर शुल्क (₹99 से कम)" else "Small order fee (below ₹99)",
                            value = PriceFormat.formatPaise(smallFee)
                        )
                    }
                    HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(vertical = 8.dp))
                    OrderBillRow(
                        label = if (hi) "कुल (नकद COD)" else "Total (Cash COD)",
                        value = PriceFormat.formatPaise(order.totalPaise),
                        bold = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OrderStatusChip(status, hi)
                }
            },
            confirmButton = {
                Button(onClick = { showBill = false }) {
                    Text(if (hi) "ठीक है" else "OK")
                }
            }
        )
    }

    if (showHelpFallback) {
        AlertDialog(
            onDismissRequest = { showHelpFallback = false },
            title = { Text(if (hi) "मदद / सहायता" else "Help / support") },
            text = {
                Text(
                    if (hi) "ऑर्डर #${order.orderId.take(8)} के लिए GoVinto team से संपर्क करें:\n\nmalaramofficial@gmail.com"
                    else "For order #${order.orderId.take(8)}, contact the GoVinto team:\n\nmalaramofficial@gmail.com"
                )
            },
            confirmButton = {
                Button(onClick = { showHelpFallback = false }) {
                    Text(if (hi) "ठीक है" else "OK")
                }
            }
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = TrueWhite),
        border = BorderStroke(1.dp, ProfileBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(
                        order.shopName.ifBlank { if (hi) "दुकान" else "Shop" },
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = Slate900,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "#${order.orderId.take(8)} • ${formatOrderTime(order.createdAt)}",
                        color = ProfileMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (hi) "नकद (COD)" else "Cash (COD)",
                        color = ProfileMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        PriceFormat.formatPaise(order.totalPaise),
                        fontWeight = FontWeight.Black,
                        color = if (status == OrderStatus.DELIVERED) ProfileGreen else TrustBlue700,
                        fontSize = 18.sp
                    )
                    Spacer(Modifier.height(5.dp))
                    OrderStatusChip(status, hi)
                }
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                color = ProfileBg,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ProfileBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    order.items.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = ProfileBorder,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        val itemName = if (hi && item.nameHi.isNotBlank()) item.nameHi else item.name
                        val imageUrl = productImages["${order.shopId}/${item.productId}"].orEmpty()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(42.dp).clip(RoundedCornerShape(11.dp))
                                    .background(TrueWhite),
                                contentAlignment = Alignment.Center
                            ) {
                                if (imageUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = imageUrl,
                                        contentDescription = itemName,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.ShoppingBag,
                                        null,
                                        Modifier.size(21.dp),
                                        tint = TrustBlue700
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "$itemName × ${item.qty}",
                                    color = Slate900,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.unit.isNotBlank()) {
                                    Text(item.unit, color = ProfileMuted, fontSize = 11.sp)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                PriceFormat.formatPaise(item.lineTotalPaise),
                                color = Slate900,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    HorizontalDivider(
                        color = ProfileBorder,
                        modifier = Modifier.padding(vertical = 9.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.DeliveryDining,
                            null,
                            Modifier.size(18.dp),
                            tint = ProfileMuted
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            if (hi) "डिलीवरी शुल्क" else "Delivery fee",
                            color = ProfileMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        val cardSmallFee = (order.smallOrderFeePaise.takeIf { it > 0L }
                            ?: DeliveryPolicy.smallOrderFeePaise(
                                order.subtotalPaise.takeIf { it > 0L }
                                    ?: order.items.sumOf { it.lineTotalPaise }
                            )).coerceAtMost(order.deliveryFeePaise)
                        val cardBaseFee = order.deliveryFeePaise - cardSmallFee
                        Text(
                            if (cardBaseFee == 0L) {
                                if (hi) "मुफ़्त" else "Free"
                            } else {
                                PriceFormat.formatPaise(cardBaseFee)
                            },
                            color = if (cardBaseFee == 0L) ProfileGreen else Slate900,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val cardSmallFee2 = (order.smallOrderFeePaise.takeIf { it > 0L }
                        ?: DeliveryPolicy.smallOrderFeePaise(
                            order.subtotalPaise.takeIf { it > 0L }
                                ?: order.items.sumOf { it.lineTotalPaise }
                        )).coerceAtMost(order.deliveryFeePaise)
                    if (cardSmallFee2 > 0L) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.ReceiptLong,
                                null,
                                Modifier.size(18.dp),
                                tint = ProfileMuted
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (hi) "छोटा ऑर्डर शुल्क (₹99 से कम)" else "Small order fee (below ₹99)",
                                color = ProfileMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                PriceFormat.formatPaise(cardSmallFee2),
                                color = Slate900,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (!status.isTerminal && (order.riderName.isNotBlank() || canCallRider)) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(TrustBlue100),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            order.riderName.trim().take(1).uppercase().ifBlank { "G" },
                            color = TrustBlue700,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            order.riderName.ifBlank { "GoVinto Rider" },
                            color = Slate900,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            if (hi) "आपका rider" else "Your rider",
                            color = ProfileMuted,
                            fontSize = 11.sp
                        )
                    }
                    if (canCallRider) {
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:$riderDigits"))
                                    )
                                }
                            },
                            modifier = Modifier.height(42.dp),
                            shape = RoundedCornerShape(13.dp),
                            border = BorderStroke(1.dp, TrustBlue700),
                            contentPadding = PaddingValues(horizontal = 13.dp)
                        ) {
                            Icon(Icons.Default.Phone, null, Modifier.size(17.dp), tint = TrustBlue700)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (hi) "कॉल करें" else "Call",
                                color = TrustBlue700,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            if (status == OrderStatus.CANCELLED) {
                Surface(
                    color = ProfileRedBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFFFECACA)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Close, null, Modifier.size(19.dp), tint = ProfileRed)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (hi) "यह ऑर्डर रद्द हो गया है।" else "This order was cancelled.",
                            color = ProfileRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                OrderProgress(status, hi)
            }

            if (!status.isTerminal) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = ProfileBlueBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, TrustBlue100),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(Modifier.padding(13.dp)) {
                        when {
                            status == OrderStatus.OUT_FOR_DELIVERY && order.pickedUpAt > 0L ->
                                PickupCountdown(order.pickedUpAt, hi)
                            status == OrderStatus.OUT_FOR_DELIVERY -> Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(42.dp).clip(CircleShape).background(TrueWhite),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.DeliveryDining,
                                        null,
                                        Modifier.size(24.dp),
                                        tint = TrustBlue700
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (hi) "राइडर दुकान से निकल गया है" else "Rider has left the shop",
                                        color = Slate900,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (hi) "डिलीवरी OTP और नकद तैयार रखें।"
                                        else "Keep the delivery OTP and cash ready.",
                                        color = ProfileMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(42.dp).clip(CircleShape).background(TrueWhite),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Schedule,
                                        null,
                                        Modifier.size(23.dp),
                                        tint = TrustBlue700
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (hi) "डिलीवरी 24 घंटे के अंदर होगी"
                                        else "Delivery within 24 hours",
                                        color = Slate900,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        if (hi) "राइडर के दुकान से निकलते ही यहाँ समय दिखेगा।"
                                        else "Timing will appear here once the rider leaves the shop.",
                                        color = ProfileMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                // Customer sees ONLY the delivery OTP. The pickup OTP belongs
                // to the shop/rider side and is never shown here.
                Surface(
                    color = ProfileGreenBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFBBF7D0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(13.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            if (hi) "डिलीवरी OTP — राइडर को यही बताएँ"
                            else "Delivery OTP — tell this to the rider",
                            color = ProfileGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            order.deliveryOtp.ifBlank { "----" }.take(4).padEnd(4, '-').forEach { digit ->
                                Surface(
                                    color = TrueWhite,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFF86EFAC)),
                                    shadowElevation = 1.dp
                                ) {
                                    Box(
                                        Modifier.size(width = 46.dp, height = 54.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            digit.toString(),
                                            color = Slate900,
                                            fontSize = 27.sp,
                                            fontWeight = FontWeight.Black,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(
                            if (hi) "${PriceFormat.formatPaise(order.totalPaise)} नकद तैयार रखें"
                            else "Keep ${PriceFormat.formatPaise(order.totalPaise)} cash ready",
                            color = Slate900,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            if (status.isTerminal) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { showBill = true },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ProfileBorder)
                    ) {
                        Icon(Icons.Default.ReceiptLong, null, Modifier.size(18.dp), tint = Slate900)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            if (hi) "बिल / विवरण" else "Bill / details",
                            color = Slate900,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    Button(
                        onClick = onReorder,
                        enabled = !reorderLoading,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TrustBlue700)
                    ) {
                        if (reorderLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(19.dp),
                                strokeWidth = 2.2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (hi) "जोड़ रहे हैं…" else "Adding…",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        } else {
                            Icon(Icons.Default.Replay, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (hi) "दोबारा मँगाएँ" else "Reorder",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val subject = Uri.encode("GoVinto order ${order.orderId.take(8)} help")
                            val opened = runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_SENDTO,
                                        Uri.parse("mailto:malaramofficial@gmail.com?subject=$subject")
                                    )
                                )
                            }.isSuccess
                            if (!opened) showHelpFallback = true
                        },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ProfileBorder)
                    ) {
                        Icon(Icons.Default.SupportAgent, null, Modifier.size(18.dp), tint = Slate900)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            if (hi) "मदद / सहायता" else "Help / support",
                            color = Slate900,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    if (status == OrderStatus.PLACED || status == OrderStatus.ACCEPTED) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFFFECACA))
                        ) {
                            Icon(Icons.Default.Close, null, Modifier.size(18.dp), tint = ProfileRed)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (hi) "ऑर्डर रद्द करें" else "Cancel order",
                                color = ProfileRed,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { showBill = true },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, ProfileBorder)
                        ) {
                            Icon(Icons.Default.ReceiptLong, null, Modifier.size(18.dp), tint = Slate900)
                            Spacer(Modifier.width(7.dp))
                            Text(
                                if (hi) "बिल / विवरण" else "Bill / details",
                                color = Slate900,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- Messages (existing chats; old listings data is untouched) ----

/** Hindi title only when the seller actually wrote one; otherwise fall back to English. */
private fun displayTitle(item: Listing, hi: Boolean) = if (hi && item.titleHi.isNotBlank()) item.titleHi else item.titleEn

@Composable private fun ReadyMessages(vm: ReadyMarketplaceViewModel, hi: Boolean) {
    val id by vm.chatId.collectAsState(); val item by vm.chatListing.collectAsState(); val msgs by vm.messages.collectAsState(); val chatError by vm.chatError.collectAsState(); var text by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    if (id == null || item == null) {
        val conversations by vm.conversations.collectAsState()
        Column(Modifier.fillMaxSize().padding(20.dp).statusBarsPadding()) {
            Text(if (hi) "संदेश" else "Messages", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TrustBlue700); Spacer(Modifier.height(12.dp))
            Text(if (hi) "पुरानी चैट यहाँ दिखती है। दुकान से बातचीत के लिए ऑर्डर करें।" else "Old chats appear here.", color = Slate600)
            if (chatError.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(chatError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { vm.loadConversations() }) { Icon(Icons.Default.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(if (hi) "रिफ्रेश करें" else "Refresh", fontSize = 12.sp) }
            Spacer(Modifier.height(12.dp))
            if (conversations.isEmpty()) EmptyChat(hi) else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(conversations) { conv ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (hi && conv.titleHi.isNotBlank()) conv.titleHi else conv.titleEn, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(if (hi) "चैट खोलने के लिए दबाएँ" else "Tap to open chat", color = Slate600, fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { vm.openConversation(conv) }) { Icon(Icons.Default.Chat, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(if (hi) "खोलें" else "Open", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    } else Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = { vm.closeChat() }) { Icon(Icons.Default.ArrowBack, null) }; Text(displayTitle(item!!, hi), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (chatError.isNotBlank()) { Text(chatError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp)) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { items(msgs) { m -> Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.sender == "user") Arrangement.End else Arrangement.Start) { Surface(shape = RoundedCornerShape(16.dp), color = if (m.sender == "user") TrustBlue100 else Slate100) { Text(m.messageText, Modifier.padding(12.dp), color = Slate900) } } } }
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) { OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.weight(1f), placeholder = { Text(if (hi) "संदेश लिखें" else "Message seller") }, singleLine = true, shape = RoundedCornerShape(20.dp)); IconButton(onClick = { vm.sendMessage(text); text = "" }, enabled = text.isNotBlank()) { Icon(Icons.Default.Send, null, tint = TrustBlue700) } }
    }
}
@Composable private fun EmptyChat(hi: Boolean) { Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(Icons.Default.ChatBubbleOutline, null, Modifier.size(56.dp), tint = Slate600); Text(if (hi) "अभी कोई चैट नहीं" else "No chats yet", fontWeight = FontWeight.Bold) } }

// ---- Profile page ke rang: halka background, safed card, brand neela,
// hara = poori profile, laal = logout. Khula text kahin nahi — har
// jaankari card me, har kaam button/row ke saath.
private val ProfileBg = Color(0xFFF6F8FC)
private val ProfileBorder = Color(0xFFE2E8F0)
private val ProfileMuted = Color(0xFF64748B)
private val ProfileGreen = Color(0xFF15803D)
private val ProfileGreenBg = Color(0xFFDCFCE7)
private val ProfileAmber = Color(0xFFB45309)
private val ProfileAmberBg = Color(0xFFFEF3C7)
private val ProfileRed = Color(0xFFDC2626)
private val ProfileRedBg = Color(0xFFFEF2F2)
private val ProfileBlueBg = Color(0xFFEFF6FF)

@Composable private fun ReadyProfile(vm: ReadyMarketplaceViewModel, session: com.example.data.UserSession, hi: Boolean) {
    val orders by vm.myOrders.collectAsState()
    val syncError by vm.syncError.collectAsState()
    val profile by vm.customerProfile.collectAsState()
    var editing by remember(session.uid) { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val appVersion = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    if (!session.isLoggedIn) {
        Column(Modifier.fillMaxSize().background(ProfileBg).padding(20.dp).statusBarsPadding(), verticalArrangement = Arrangement.Center) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = TrueWhite),
                border = BorderStroke(1.dp, ProfileBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(72.dp).clip(CircleShape).background(ProfileBlueBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Person, null, Modifier.size(38.dp), tint = TrustBlue700)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(if (hi) "आप लॉगिन नहीं हैं" else "You are not logged in", fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Slate900)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (hi) "दुकानें और सामान बिना लॉगिन देख सकते हैं। ऑर्डर करने के लिए Google से लॉगिन करें।"
                        else "Browse shops and items without logging in. Log in with Google to place an order.",
                        color = ProfileMuted, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = { vm.requestLogin() },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text(if (hi) "Google से लॉगिन करें" else "Log in with Google", fontWeight = FontWeight.Bold) }
                }
            }
        }
        return
    }
    // Insets scroll ke bahar: viewport status bar / keyboard / bottom
    // nav (Scaffold pad) ke beech hi rehta hai, content kisi ke
    // peeche nahi jata. Horizontal padding scroll ke andar hai.
    Column(
        Modifier.fillMaxSize().background(ProfileBg)
            .statusBarsPadding().imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Text(if (hi) "मेरा अकाउंट" else "My account", fontSize = 23.sp, fontWeight = FontWeight.Black, color = Slate900)
        Spacer(Modifier.height(14.dp))

        // Upar wala bada card: photo, naam, mobile, email, edit button.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = TrueWhite),
            border = BorderStroke(1.dp, ProfileBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Avatar hamesha theme ke neele rang me naam ke
                    // pehle akshar ke saath — Google photo ka hara
                    // rang theme se alag lagta tha. Profile poori hai
                    // ya nahi, woh neeche wale chip me saaf likha hai,
                    // isliye avatar par alag tick nahi.
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(TrustBlue700),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            (profile.name.ifBlank { session.displayName }).take(1).uppercase().ifBlank { "G" },
                            fontSize = 26.sp, fontWeight = FontWeight.Black, color = TrueWhite
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            profile.name.ifBlank { session.displayName },
                            fontSize = 19.sp, fontWeight = FontWeight.Black, color = Slate900,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        if (profile.phone.isNotBlank()) {
                            Spacer(Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Phone, null, Modifier.size(14.dp), tint = ProfileMuted)
                                Spacer(Modifier.width(5.dp))
                                Text(profile.phone, color = ProfileMuted, fontSize = 13.sp)
                            }
                        }
                    }
                    // Edit sirf icon — naam/email ko poori jagah mile,
                    // text kate nahi.
                    Surface(
                        shape = CircleShape, color = ProfileBlueBg,
                        modifier = Modifier.size(42.dp).clickable { vm.clearProfileMessage(); editing = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Edit, contentDescription = if (hi) "एडिट" else "Edit", Modifier.size(19.dp), tint = TrustBlue700)
                        }
                    }
                }
                if (session.email.isNotBlank()) {
                    // Email poori chaudai me ek line me — ".com" alag
                    // line par kabhi nahi girega.
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Email, null, Modifier.size(15.dp), tint = ProfileMuted)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            session.email, color = ProfileMuted, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (profile.isComplete) ProfileGreenBg else ProfileAmberBg
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (profile.isComplete) Icons.Default.CheckCircle else Icons.Default.Info,
                            null, Modifier.size(15.dp),
                            tint = if (profile.isComplete) ProfileGreen else ProfileAmber
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (profile.isComplete)
                                if (hi) "प्रोफ़ाइल पूरी है" else "Profile complete"
                            else
                                if (hi) "प्रोफ़ाइल अधूरी है — मोबाइल नंबर ज़रूरी है" else "Profile incomplete — mobile number required",
                            color = if (profile.isComplete) ProfileGreen else ProfileAmber,
                            fontSize = 12.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Teen chhote card: kul order, sahja pata, madad.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ProfileMiniCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.ShoppingBag,
                value = "${orders.size}",
                label = if (hi) "कुल ऑर्डर" else "Total orders",
                link = if (hi) "सभी देखें" else "View all",
                onClick = { vm.setScreen("orders") }
            )
            ProfileMiniCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.LocationOn,
                value = if (profile.address.isNotBlank()) (if (hi) "घर" else "Home") else (if (hi) "पता" else "Address"),
                label = profile.address.ifBlank { if (hi) "पता सहेजें" else "Save address" },
                link = if (profile.address.isNotBlank()) (if (hi) "1 पता" else "1 address") else (if (hi) "जोड़ें" else "Add"),
                onClick = { vm.clearProfileMessage(); editing = true }
            )
            ProfileMiniCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Default.HelpOutline,
                value = if (hi) "मदद" else "Help",
                label = if (hi) "टीम से संपर्क" else "Contact team",
                link = if (hi) "मदद" else "Help",
                onClick = { dialog = "help" }
            )
        }

        if (syncError.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = ProfileRedBg),
                border = BorderStroke(1.dp, ProfileBorder)
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, null, Modifier.size(18.dp), tint = ProfileRed)
                    Spacer(Modifier.width(8.dp))
                    Text(syncError, color = ProfileRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        // Saved profile: save ke baad form minimize — sirf saaf summary
        // card aur "Badlen" button. Badalne par hi form khulta hai, taaki
        // page bikhra hua na lage, ek ke baad ek feed jaisa saaf kram rahe.
        SavedProfileSection(vm, session, hi, editing) { editing = it }
        Spacer(Modifier.height(22.dp))

        ProfileSectionTitle(if (hi) "ऑर्डर और जानकारी" else "Orders and details")
        ProfileMenuCard {
            ProfileMenuRow(
                icon = Icons.Default.ShoppingBag,
                title = if (hi) "मेरे ऑर्डर" else "My orders",
                subtitle = if (orders.isEmpty())
                    if (hi) "अभी कोई ऑर्डर नहीं है" else "No orders yet"
                else
                    if (hi) "${orders.size} ऑर्डर की हिस्ट्री और ट्रैकिंग" else "${orders.size} orders — history and tracking",
                onClick = { vm.setScreen("orders") }
            )
            HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(start = 56.dp))
            ProfileMenuRow(
                icon = Icons.Default.Person,
                title = if (hi) "प्रोफ़ाइल विवरण" else "Profile details",
                subtitle = if (hi) "नाम, नंबर, ईमेल बदलें" else "Change name, number, email",
                onClick = { vm.clearProfileMessage(); editing = true }
            )
        }
        Spacer(Modifier.height(20.dp))

        ProfileSectionTitle(if (hi) "पते और सेटिंग्स" else "Address and settings")
        ProfileMenuCard {
            ProfileMenuRow(
                icon = Icons.Default.LocationOn,
                title = if (hi) "सहेजा गया पता" else "Saved address",
                subtitle = profile.address.ifBlank { if (hi) "पता जोड़ें — हर ऑर्डर पर भरा मिलेगा" else "Add address — pre-filled on every order" },
                onClick = { vm.clearProfileMessage(); editing = true }
            )
            HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(start = 56.dp))
            ProfileMenuRow(
                icon = Icons.Default.Language,
                title = if (hi) "ऐप की भाषा (Language)" else "App language",
                subtitle = if (hi) "हिंदी (Hindi) • English — बदलने के लिए दबाएँ" else "English • हिंदी (Hindi) — tap to change",
                onClick = { vm.chooseLanguage(if (hi) "en" else "hi") }
            )
        }
        Spacer(Modifier.height(20.dp))

        ProfileSectionTitle(if (hi) "मदद और कानूनी" else "Help and legal")
        ProfileMenuCard {
            ProfileMenuRow(
                icon = Icons.Default.HelpOutline,
                title = if (hi) "सहायता केंद्र / हेल्प" else "Help centre",
                subtitle = if (hi) "ऑर्डर या डिलीवरी की समस्या" else "Order or delivery problem",
                onClick = { dialog = "help" }
            )
            HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(start = 56.dp))
            ProfileMenuRow(
                icon = Icons.Default.Description,
                title = if (hi) "नियम और गोपनीयता" else "Rules and privacy",
                subtitle = if (hi) "नियम, शर्तें और प्राइवेसी पॉलिसी" else "Rules, terms and privacy policy",
                onClick = { dialog = "rules" }
            )
            HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(start = 56.dp))
            ProfileMenuRow(
                icon = Icons.Default.Info,
                title = if (hi) "ऐप के बारे में" else "About the app",
                subtitle = if (appVersion.isNotBlank())
                    if (hi) "वर्ज़न $appVersion" else "Version $appVersion"
                else
                    "GoVinto — Local Shopping",
                onClick = { dialog = "about" }
            )
        }
        Spacer(Modifier.height(20.dp))

        // Logout: laal button card me.
        Card(
            modifier = Modifier.fillMaxWidth().clickable { vm.signOut() },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = TrueWhite),
            border = BorderStroke(1.dp, ProfileBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Logout, null, Modifier.size(20.dp), tint = ProfileRed)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (hi) "लॉग आउट करें" else "Sign out",
                    color = ProfileRed, fontWeight = FontWeight.Bold, fontSize = 16.sp
                )
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    when (dialog) {
        "help" -> ProfileInfoDialog(
            title = if (hi) "सहायता केंद्र" else "Help centre",
            body = if (hi)
                "ऑर्डर की जानकारी और स्थिति \"ऑर्डर\" tab में मिलेगी।\n\nसामान पहुँचने पर डिलीवरी OTP rider को बताएँ, तभी ऑर्डर पूरा होगा।\n\nकोई समस्या हो तो GoVinto team से संपर्क करें:\nmalaramofficial@gmail.com"
            else
                "Your order details and status are in the Orders tab.\n\nWhen your items arrive, tell the delivery OTP to the rider to complete the order.\n\nFor any problem, contact the GoVinto team:\nmalaramofficial@gmail.com",
            hi = hi
        ) { dialog = null }
        "rules" -> ProfileInfoDialog(
            title = if (hi) "नियम और गोपनीयता" else "Rules and privacy",
            body = if (hi)
                "• भुगतान सिर्फ़ Cash on Delivery (नकद) है।\n" +
                "• डिलीवरी शुल्क: 0–3 km ₹30, 3–5 km ₹40, 5–8 km ₹60।\n" +
                "• ₹99 से छोटे ऑर्डर पर ₹10 छोटा-ऑर्डर शुल्क अलग से लगेगा। Minimum ऑर्डर नहीं है।\n" +
                "• ₹499+ के ऑर्डर पर डिलीवरी आधी, ₹699+ पर 5 km के अंदर मुफ़्त।\n" +
                "• ऑर्डर दुकान से 8 km के दायरे में ही होगा।\n" +
                "• डिलीवरी 24 घंटे / अगले दिन तक होती है। Rider के सामान उठाने के बाद 30 मिनट का समय दिखता है।\n" +
                "• ऑर्डर के लिए आपकी current location और सही मोबाइल नंबर ज़रूरी है।\n\n" +
                "गोपनीयता: आपका नाम, मोबाइल, पता और location सिर्फ़ ऑर्डर और डिलीवरी के लिए इस्तेमाल होता है। डिलीवरी के लिए यही जानकारी rider को मिलती है।"
            else
                "• Payment is Cash on Delivery only.\n" +
                "• Delivery fee: 0–3 km ₹30, 3–5 km ₹40, 5–8 km ₹60.\n" +
                "• Orders below ₹99 carry a ₹10 small-order fee. There is no minimum order.\n" +
                "• Delivery is half on orders of ₹499+, free within 5 km on ₹699+.\n" +
                "• Orders are accepted within 8 km of the shop.\n" +
                "• Delivery takes up to 24 hours / next day. A 30-minute timer shows after the rider picks up your order.\n" +
                "• Your current location and a correct mobile number are required to order.\n\n" +
                "Privacy: your name, mobile, address and location are used only for your order and delivery. The rider receives these details for delivery.",
            hi = hi
        ) { dialog = null }
        "about" -> ProfileInfoDialog(
            title = if (hi) "ऐप के बारे में" else "About the app",
            body = "GoVinto — Local Shopping" +
                (if (appVersion.isNotBlank()) "\n" + (if (hi) "वर्ज़न $appVersion" else "Version $appVersion") else "") +
                "\n\n" + (if (hi)
                    "अपनी गली-मोहल्ले की दुकान से ऑर्डर करें, घर पर डिलीवरी, Cash on Delivery।"
                else
                    "Order from your neighbourhood shop, home delivery, Cash on Delivery."),
            hi = hi
        ) { dialog = null }
    }
}

@Composable
private fun ProfileMiniCard(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    link: String,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = TrueWhite),
        border = BorderStroke(1.dp, ProfileBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = Slate900)
            Spacer(Modifier.height(8.dp))
            Text(value, fontSize = 19.sp, fontWeight = FontWeight.Black, color = Slate900, maxLines = 1)
            Text(label, color = ProfileMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(link, color = TrustBlue700, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Icon(Icons.Default.KeyboardArrowRight, null, Modifier.size(15.dp), tint = TrustBlue700)
            }
        }
    }
}

@Composable
private fun ProfileSectionTitle(text: String) {
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.Black, color = Slate900)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun ProfileMenuCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = TrueWhite),
        border = BorderStroke(1.dp, ProfileBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column { content() }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = Slate900)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Slate900)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = ProfileMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Default.KeyboardArrowRight, null, Modifier.size(22.dp), tint = ProfileMuted)
    }
}

@Composable
private fun ProfileInfoDialog(title: String, body: String, hi: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = TrueWhite,
        title = { Text(title, fontWeight = FontWeight.Black, color = Slate900) },
        text = {
            Text(
                body, color = Slate900, fontSize = 14.sp,
                modifier = Modifier.verticalScroll(rememberScrollState())
            )
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = RoundedCornerShape(12.dp)) {
                Text(if (hi) "ठीक है" else "OK", fontWeight = FontWeight.Bold)
            }
        }
    )
}

/**
 * Saved customer profile (naam/mobile/pata) — smart, saaf kram:
 * profile poori save ho to form minimize rehta hai, sirf summary card
 * aur "Badlen" button dikhta hai. Badalne par hi form khulta hai; save
 * karte hi form phir band, summary wapas. Mobile bina profile adhuri
 * hai — adhuri profile par form khula rehta hai aur saaf sandesh dikhta
 * hai ki mobile number zaroori hai.
 */
@Composable
private fun SavedProfileSection(
    vm: ReadyMarketplaceViewModel,
    session: com.example.data.UserSession,
    hi: Boolean,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit
) {
    val profile by vm.customerProfile.collectAsState()
    val message by vm.profileMessage.collectAsState()
    val deliveryLocation by vm.deliveryLocation.collectAsState()
    // Form tabhi khula jab profile adhuri ho ya customer "Badlen" dabaye.
    val showForm = editing || !profile.isComplete
    var name by remember(profile.name, session.uid) {
        mutableStateOf(profile.name.ifBlank { session.displayName })
    }
    var phone by remember(profile.phone, session.uid) { mutableStateOf(profile.phone) }
    var address by remember(profile.address, session.uid) { mutableStateOf(profile.address) }

    ProfileSectionTitle(if (hi) "मेरी जानकारी" else "My details")

    if (!showForm) {
        // Summary card: save ke baad sirf ye dikhta hai.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = TrueWhite),
            border = BorderStroke(1.dp, ProfileBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(ProfileGreenBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Check, null, Modifier.size(19.dp), tint = ProfileGreen)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            if (hi) "Profile save है" else "Profile saved",
                            fontWeight = FontWeight.Black, color = Slate900, fontSize = 16.sp
                        )
                        Text(
                            if (hi) "हर ऑर्डर पर यही जानकारी भरी मिलेगी" else "This comes pre-filled on every order",
                            color = ProfileMuted, fontSize = 12.sp
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                ProfileSummaryRow(Icons.Default.Person, profile.name)
                HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(start = 38.dp, top = 10.dp, bottom = 10.dp))
                ProfileSummaryRow(Icons.Default.Phone, profile.phone)
                HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(start = 38.dp, top = 10.dp, bottom = 10.dp))
                ProfileSummaryRow(Icons.Default.Home, profile.address)
                HorizontalDivider(color = ProfileBorder, modifier = Modifier.padding(start = 38.dp, top = 10.dp, bottom = 10.dp))
                ProfileSummaryRow(
                    Icons.Default.LocationOn,
                    if (deliveryLocation != null)
                        if (hi) "Location set है — ऑर्डर पर यही जाएगी" else "Location set — it goes with your order"
                    else
                        if (hi) "Location अभी set नहीं है" else "Location not set yet"
                )
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { vm.clearProfileMessage(); onEditingChange(true) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, TrustBlue700)
                ) {
                    Icon(Icons.Default.Edit, null, Modifier.size(17.dp), tint = TrustBlue700)
                    Spacer(Modifier.width(7.dp))
                    Text(if (hi) "बदलें" else "Edit", fontWeight = FontWeight.Bold, color = TrustBlue700)
                }
            }
        }
    } else {
        // Form: adhuri profile par khula, ya "Badlen" dabane par.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = TrueWhite),
            border = BorderStroke(1.dp, ProfileBorder),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    if (hi) "एक बार save कर लें — फिर हर ऑर्डर पर नाम, मोबाइल और पता भरा हुआ मिलेगा, बार-बार नहीं माँगा जाएगा।"
                    else "Save once — name, mobile and address will be filled in on every order, never asked again.",
                    color = ProfileMuted, fontSize = 12.sp
                )
                Spacer(Modifier.height(14.dp))
                if (!profile.isComplete) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = ProfileAmberBg),
                        border = BorderStroke(1.dp, ProfileBorder)
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Info, null, Modifier.size(19.dp), tint = ProfileAmber)
                            Spacer(Modifier.width(9.dp))
                            Text(
                                if (hi) "Profile अधूरी है — मोबाइल नंबर ज़रूरी है। बिना मोबाइल नंबर profile पूरी नहीं होगी।"
                                else "Profile incomplete — mobile number is required. Without it the profile cannot be completed.",
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Slate900
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (hi) "आपका नाम" else "Your name") },
                    leadingIcon = { Icon(Icons.Default.Person, null, tint = ProfileMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() }.take(12) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (hi) "मोबाइल नंबर (10 अंक) *" else "Mobile number (10 digits) *") },
                    leadingIcon = { Icon(Icons.Default.Phone, null, tint = ProfileMuted) },
                    supportingText = {
                        Text(
                            if (hi) "ज़रूरी है — rider इसी नंबर पर संपर्क करेगा"
                            else "Required — the rider will contact you on this number"
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = address, onValueChange = { address = it },
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    label = { Text(if (hi) "पूरा पता" else "Full delivery address") },
                    leadingIcon = { Icon(Icons.Default.Home, null, tint = ProfileMuted) },
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(8.dp))
                // Location ek baar set ho to yaad rehti hai; yahan se badal bhi sakte hain.
                LocationCaptureButton(vm, hi)
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = {
                        // Save safal ho to form minimize — summary card wapas.
                        if (vm.saveProfile(name, phone, address)) onEditingChange(false)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(if (hi) "Profile save करें" else "Save profile", fontWeight = FontWeight.Bold)
                }
                if (profile.isComplete) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            // Bina save kiye wapas summary par; likha hua purana hi rahe.
                            name = profile.name; phone = profile.phone; address = profile.address
                            vm.clearProfileMessage(); onEditingChange(false)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (hi) "रद्द करें" else "Cancel", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    if (message.isNotBlank()) {
        val ok = profile.isComplete && !showForm
        Spacer(Modifier.height(12.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = if (ok) ProfileGreenBg else ProfileRedBg),
            border = BorderStroke(1.dp, ProfileBorder)
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (ok) Icons.Default.CheckCircle else Icons.Default.Info,
                    null, Modifier.size(18.dp),
                    tint = if (ok) ProfileGreen else ProfileRed
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    message,
                    color = if (ok) ProfileGreen else ProfileRed,
                    fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ProfileSummaryRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(ProfileBlueBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, Modifier.size(16.dp), tint = TrustBlue700)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Slate900, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}
