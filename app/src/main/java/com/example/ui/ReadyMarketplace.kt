package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.item
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.AppDatabase
import com.example.data.GoVintoRepository
import com.example.data.Listing
import com.example.data.PriceFormat
import com.example.ui.theme.Slate100
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate900
import com.example.ui.theme.TrustBlue100
import com.example.ui.theme.TrustBlue500
import com.example.ui.theme.TrustBlue700
import com.example.ui.theme.TrueWhite
import java.io.File

@Composable
fun ReadyAppContent(application: android.app.Application) {
    val db = remember { AppDatabase.getDatabase(application) }
    val repository = remember { GoVintoRepository(db.goVintoDao()) }
    val vm: ReadyMarketplaceViewModel = viewModel(factory = ReadyMarketplaceViewModelFactory(application, repository))
    val session by vm.userSession.collectAsState()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when {
            session.selectedLanguage.isBlank() -> ReadyLanguageScreen(vm)
            !session.isLoggedIn -> ReadyLoginScreen(vm)
            else -> ReadyMainScreen(vm, session)
        }
    }
}

@Composable
private fun ReadyLanguageScreen(vm: ReadyMarketplaceViewModel) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(TrustBlue700), contentAlignment = Alignment.Center) { Icon(Icons.Default.Storefront, null, tint = Color.White, modifier = Modifier.size(48.dp)) }
        Spacer(Modifier.height(18.dp)); Text("GoVinto", fontSize = 34.sp, fontWeight = FontWeight.Black, color = TrustBlue700); Text("खरीदें • बेचें • दोबारा इस्तेमाल करें", color = Slate600)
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
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("GoVinto", fontSize = 32.sp, fontWeight = FontWeight.Black, color = TrustBlue700)
        Text(if (hi) "मार्केट में शामिल हों" else "Join the marketplace", color = Slate600)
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
        if (authError.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(authError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        // Google sign-in is the only login: publishing a listing needs a Firebase
        // user, so a name/email login without verification was removed on purpose.
        Text(
            if (hi) "बेचने और चैट करने के लिए Google से लॉगिन ज़रूरी है — इससे आपकी पहचान सत्यापित होती है।"
            else "Google sign-in is required to sell and chat — it verifies who you are.",
            fontSize = 12.sp, color = Slate600
        )
    }
}

@Composable
private fun ReadyMainScreen(vm: ReadyMarketplaceViewModel, session: com.example.data.UserSession) {
    val screen by vm.screen.collectAsState(); val detailId by vm.detailId.collectAsState(); val detail by vm.detail.collectAsState(); val hi = session.selectedLanguage == "hi"
    Scaffold(bottomBar = { NavigationBar(containerColor = TrueWhite) {
        NavigationBarItem(selected = screen == "home", onClick = { vm.setScreen("home") }, icon = { Icon(Icons.Default.Home, null) }, label = { Text(if (hi) "होम" else "Home", fontSize = 11.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = TrustBlue700, selectedTextColor = TrustBlue700, indicatorColor = TrustBlue100))
        NavigationBarItem(selected = screen == "sell", onClick = { vm.setScreen("sell") }, icon = { Icon(Icons.Default.AddCircle, null) }, label = { Text(if (hi) "बेचें" else "Sell", fontSize = 11.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = TrustBlue700, selectedTextColor = TrustBlue700, indicatorColor = TrustBlue100))
        NavigationBarItem(selected = screen == "messages", onClick = { vm.setScreen("messages") }, icon = { Icon(Icons.Default.Chat, null) }, label = { Text(if (hi) "चैट" else "Chats", fontSize = 11.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = TrustBlue700, selectedTextColor = TrustBlue700, indicatorColor = TrustBlue100))
        NavigationBarItem(selected = screen == "profile", onClick = { vm.setScreen("profile") }, icon = { Icon(Icons.Default.Person, null) }, label = { Text(if (hi) "प्रोफाइल" else "Profile", fontSize = 11.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = TrustBlue700, selectedTextColor = TrustBlue700, indicatorColor = TrustBlue100))
    } }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when (screen) { "home" -> ReadyHome(vm, hi); "sell" -> ReadySell(vm, hi); "messages" -> ReadyMessages(vm, hi); "profile" -> ReadyProfile(vm, session, hi) }
            if (detailId != null && detail != null) ReadyDetail(vm, detail!!, hi)
        }
    }
}

@Composable
private fun ReadyHome(vm: ReadyMarketplaceViewModel, hi: Boolean) {
    val search by vm.search.collectAsState(); val category by vm.category.collectAsState(); val items by vm.filteredListings.collectAsState(); val syncError by vm.syncError.collectAsState(); val hasMore by vm.hasMoreListings.collectAsState(); val cats = listOf("All", "Clothes", "Electronics", "Furniture", "Books")
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { Column { Text("GoVinto", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TrustBlue700); Text(if (hi) "आपके आसपास की चीज़ें" else "Things worth a second life", fontSize = 12.sp, color = Slate600) }; Text(if (hi) "EN" else "हिन्दी", Modifier.clip(RoundedCornerShape(14.dp)).background(TrustBlue100).clickable { vm.chooseLanguage(if (hi) "en" else "hi") }.padding(horizontal = 12.dp, vertical = 8.dp), fontWeight = FontWeight.Bold, color = TrustBlue700) }
        OutlinedTextField(value = search, onValueChange = { vm.search.value = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), placeholder = { Text(if (hi) "क्या ढूंढ रहे हैं?" else "Search items...") }, leadingIcon = { Icon(Icons.Default.Search, null) }, trailingIcon = { if (search.isNotEmpty()) IconButton(onClick = { vm.search.value = "" }) { Icon(Icons.Default.Clear, null) } }, singleLine = true, shape = RoundedCornerShape(18.dp))
        if (syncError.isNotBlank()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(syncError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { vm.retrySync() }) { Text(if (hi) "फिर कोशिश करें" else "Retry", fontSize = 12.sp) }
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(cats) { cat -> FilterChip(selected = category == cat, onClick = { vm.category.value = cat }, label = { Text(categoryLabel(cat, hi)) }) } }
        if (items.isEmpty()) EmptyState(hi) else LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items) { item -> ReadyListingCard(item, hi, { vm.openDetail(item.id) }, { vm.openChat(item) }) }
            if (hasMore) item {
                OutlinedButton(onClick = { vm.loadMoreListings() }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(if (hi) "और लिस्टिंग देखें" else "Load more listings") }
            }
        }
    }
}

private fun categoryLabel(c: String, hi: Boolean) = when (c) { "All" -> if (hi) "सभी" else "All"; "Clothes" -> if (hi) "कपड़े" else "Clothes"; "Electronics" -> if (hi) "इलेक्ट्रॉनिक्स" else "Electronics"; "Furniture" -> if (hi) "फर्नीचर" else "Furniture"; "Books" -> if (hi) "किताबें" else "Books"; else -> c }

/** Hindi title only when the seller actually wrote one; otherwise fall back to English. */
private fun displayTitle(item: Listing, hi: Boolean) = if (hi && item.titleHi.isNotBlank()) item.titleHi else item.titleEn
private fun displayDesc(item: Listing, hi: Boolean) = if (hi && item.descHi.isNotBlank()) item.descHi else item.descEn

/** 0 rating means "no rating yet" — never show a fake 5.0 for a new seller. */
private fun sellerRatingText(item: Listing, hi: Boolean) =
    if (item.sellerRating > 0f) "★ ${"%.1f".format(item.sellerRating)}" else if (hi) "नया विक्रेता" else "New seller"

@Composable private fun EmptyState(hi: Boolean) { Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(Icons.Default.SearchOff, null, Modifier.size(54.dp), tint = Slate600); Spacer(Modifier.height(10.dp)); Text(if (hi) "कोई सामान नहीं मिला" else "No items found", fontWeight = FontWeight.Bold); Text(if (hi) "दूसरा शब्द या श्रेणी आज़माएँ" else "Try another search or category", color = Slate600, fontSize = 13.sp) } }

@Composable private fun ReadyListingCard(item: Listing, hi: Boolean, onOpen: () -> Unit, onChat: () -> Unit) { Card(onClick = onOpen, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = TrueWhite), border = BorderStroke(1.dp, Slate100)) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { ListingImage(item, Modifier.size(104.dp)); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(categoryLabel(item.category, hi), color = TrustBlue500, fontSize = 11.sp, fontWeight = FontWeight.Bold); Text(displayTitle(item, hi), fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(PriceFormat.formatPaise(item.pricePaise), color = TrustBlue700, fontSize = 18.sp, fontWeight = FontWeight.Black); Text("${sellerRatingText(item, hi)} • ${item.sellerNameEn}", color = Slate600, fontSize = 11.sp); if (!item.isUploadedByUser) { Spacer(Modifier.height(6.dp)); OutlinedButton(onClick = onChat, modifier = Modifier.fillMaxWidth().height(34.dp), contentPadding = PaddingValues(0.dp)) { Icon(Icons.Default.Chat, null, Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text(if (hi) "संदेश" else "Chat", fontSize = 11.sp) } } } } } }

@Composable private fun ListingImage(item: Listing, modifier: Modifier) { if (item.customImageUri.isNotBlank()) AsyncImage(model = item.customImageUri, contentDescription = item.titleEn, modifier = modifier.clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop) else Box(modifier.clip(RoundedCornerShape(16.dp)).background(categoryBg(item.category)), contentAlignment = Alignment.Center) { Text(categoryEmoji(item.category), fontSize = 40.sp) } }
private fun categoryEmoji(c: String) = when (c) { "Clothes" -> "👕"; "Electronics" -> "💻"; "Furniture" -> "🪑"; "Books" -> "📚"; else -> "🎁" }
private fun categoryBg(c: String) = when (c) { "Clothes" -> Color(0xFFEAF2FF); "Electronics" -> Color(0xFFEFFAF5); "Furniture" -> Color(0xFFFFF4E5); "Books" -> Color(0xFFF5F0FF); else -> Slate100 }

@Composable private fun ReadyDetail(vm: ReadyMarketplaceViewModel, item: Listing, hi: Boolean) { Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).clickable { vm.closeDetail() }, contentAlignment = Alignment.BottomCenter) { Surface(Modifier.fillMaxWidth().fillMaxHeight(.88f), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = TrueWhite) { Column(Modifier.fillMaxSize().padding(20.dp)) { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text(categoryLabel(item.category, hi), color = TrustBlue700, fontWeight = FontWeight.Bold); IconButton(onClick = { vm.closeDetail() }) { Icon(Icons.Default.Close, null) } }; ListingImage(item, Modifier.fillMaxWidth().height(210.dp)); Spacer(Modifier.height(14.dp)); Text(displayTitle(item, hi), fontSize = 25.sp, fontWeight = FontWeight.Black); Text(PriceFormat.formatPaise(item.pricePaise), fontSize = 27.sp, fontWeight = FontWeight.Black, color = TrustBlue700); Spacer(Modifier.height(12.dp)); Text(displayDesc(item, hi), color = Slate600, lineHeight = 21.sp); Spacer(Modifier.height(12.dp)); Text("${if (hi) "विक्रेता" else "Seller"}: ${item.sellerNameEn}  •  ${sellerRatingText(item, hi)}", fontWeight = FontWeight.SemiBold); Spacer(Modifier.weight(1f)); if (item.isUploadedByUser) { Text(if (hi) "यह आपकी लिस्टिंग है" else "This is your listing", color = Slate600, fontWeight = FontWeight.Bold) } else { Button(onClick = { vm.openChat(item) }, modifier = Modifier.fillMaxWidth().height(54.dp)) { Icon(Icons.Default.Chat, null); Spacer(Modifier.width(8.dp)); Text(if (hi) "विक्रेता को संदेश भेजें" else "Message seller") } } } } } }

/** Keeps only digits and at most one dot with two decimals, e.g. "99.50". */
private fun filterPriceInput(input: String): String {
    val cleaned = input.filter { it.isDigit() || it == '.' }
    val dot = cleaned.indexOf('.')
    if (dot < 0) return cleaned
    val before = cleaned.substring(0, dot + 1)
    val after = cleaned.substring(dot + 1).filter { it.isDigit() }.take(2)
    return before + after
}

@Composable private fun ReadySell(vm: ReadyMarketplaceViewModel, hi: Boolean) {
    val context = LocalContext.current
    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) vm.sellImageUri.value = uri.toString() }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success -> if (success) cameraUri?.let { vm.sellImageUri.value = it.toString() } }
    val uri by vm.sellImageUri.collectAsState(); val title by vm.sellTitle.collectAsState(); val titleHi by vm.sellTitleHi.collectAsState(); val price by vm.sellPrice.collectAsState(); val desc by vm.sellDescription.collectAsState(); val descHi by vm.sellDescriptionHi.collectAsState(); val cat by vm.sellCategory.collectAsState(); val error by vm.sellError.collectAsState(); val success by vm.sellSuccess.collectAsState(); val loading by vm.sellLoading.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).statusBarsPadding()) {
        Text(if (hi) "अपना सामान बेचें" else "Sell your item", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TrustBlue700); Text(if (hi) "साफ फोटो और सही जानकारी से जल्दी खरीदार मिलेगा।" else "Clear photos and honest details help you sell faster.", color = Slate600); Spacer(Modifier.height(18.dp))
        Card(modifier = Modifier.fillMaxWidth().height(180.dp), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = TrustBlue100)) { if (uri.isNotBlank()) AsyncImage(model = uri, contentDescription = "Selected item", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(Icons.Default.AddAPhoto, null, Modifier.size(42.dp), tint = TrustBlue700); Text(if (hi) "फोटो चुनें" else "Choose photo", color = TrustBlue700, fontWeight = FontWeight.Bold) } }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { galleryPicker.launch("image/*") }, enabled = !loading, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PhotoLibrary, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (hi) "गैलरी" else "Gallery", fontSize = 13.sp) }
            OutlinedButton(onClick = {
                val file = File(context.cacheDir, "camera/${System.currentTimeMillis()}.jpg").apply { parentFile?.mkdirs() }
                val newUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                cameraUri = newUri
                cameraLauncher.launch(newUri)
            }, enabled = !loading, modifier = Modifier.weight(1f)) { Icon(Icons.Default.PhotoCamera, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if (hi) "कैमरा" else "Camera", fontSize = 13.sp) }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(value = title, onValueChange = { vm.sellTitle.value = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (hi) "सामान का नाम" else "Item title") }, singleLine = true, enabled = !loading); Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = titleHi, onValueChange = { vm.sellTitleHi.value = it }, modifier = Modifier.fillMaxWidth(), label = { Text(if (hi) "सामान का नाम (हिंदी में, वैकल्पिक)" else "Item title in Hindi (optional)") }, singleLine = true, enabled = !loading); Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(listOf("Clothes", "Electronics", "Furniture", "Books")) { c -> FilterChip(selected = cat == c, onClick = { if (!loading) vm.sellCategory.value = c }, label = { Text(categoryLabel(c, hi)) }) } }; Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = price, onValueChange = { vm.sellPrice.value = filterPriceInput(it) }, modifier = Modifier.fillMaxWidth(), label = { Text(if (hi) "कीमत (₹) — जैसे 750 या 99.50" else "Price (₹) — e.g. 750 or 99.50") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, enabled = !loading); Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = desc, onValueChange = { vm.sellDescription.value = it }, modifier = Modifier.fillMaxWidth().height(130.dp), label = { Text(if (hi) "विवरण" else "Description") }, maxLines = 5, enabled = !loading); Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = descHi, onValueChange = { vm.sellDescriptionHi.value = it }, modifier = Modifier.fillMaxWidth().height(130.dp), label = { Text(if (hi) "विवरण (हिंदी में, वैकल्पिक)" else "Description in Hindi (optional)") }, maxLines = 5, enabled = !loading)
        if (error.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        if (success.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(success, color = TrustBlue700, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(14.dp))
        Button(onClick = { vm.postListing() }, enabled = !loading, modifier = Modifier.fillMaxWidth().height(54.dp)) { if (loading) { CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Color.White); Spacer(Modifier.width(10.dp)); Text(if (hi) "प्रकाशित हो रहा है…" else "Publishing…", fontWeight = FontWeight.Bold) } else { Icon(Icons.Default.Publish, null); Spacer(Modifier.width(8.dp)); Text(if (hi) "लिस्टिंग प्रकाशित करें" else "Publish listing") } }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable private fun ReadyMessages(vm: ReadyMarketplaceViewModel, hi: Boolean) {
    val id by vm.chatId.collectAsState(); val item by vm.chatListing.collectAsState(); val msgs by vm.messages.collectAsState(); val chatError by vm.chatError.collectAsState(); var text by remember { mutableStateOf("") }
    if (id == null || item == null) {
        val conversations by vm.conversations.collectAsState()
        Column(Modifier.fillMaxSize().padding(20.dp).statusBarsPadding()) {
            Text(if (hi) "संदेश" else "Messages", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TrustBlue700); Spacer(Modifier.height(12.dp))
            Text(if (hi) "किसी सामान पर Chat दबाकर बातचीत शुरू करें।" else "Open a listing and tap Chat to start a conversation.", color = Slate600)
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

@Composable private fun ReadyProfile(vm: ReadyMarketplaceViewModel, session: com.example.data.UserSession, hi: Boolean) { val all by vm.listings.collectAsState(); val syncError by vm.syncError.collectAsState(); val mine = all.filter { it.isUploadedByUser && it.sellerNameEn == session.displayName }; Column(Modifier.fillMaxSize().padding(20.dp).statusBarsPadding()) { Row(verticalAlignment = Alignment.CenterVertically) { if (session.photoUrl.isNotBlank()) AsyncImage(model = session.photoUrl, contentDescription = "Profile photo", modifier = Modifier.size(64.dp).clip(CircleShape), contentScale = ContentScale.Crop) else Box(Modifier.size(64.dp).clip(CircleShape).background(TrustBlue100), contentAlignment = Alignment.Center) { Text(session.displayName.take(1).uppercase(), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TrustBlue700) }; Spacer(Modifier.width(14.dp)); Column { Text(session.displayName, fontSize = 21.sp, fontWeight = FontWeight.Bold); if (session.email.isNotBlank()) Text(session.email, color = Slate600, fontSize = 12.sp) } }; Spacer(Modifier.height(24.dp)); Text(if (hi) "मेरी लिस्टिंग" else "My listings", fontSize = 18.sp, fontWeight = FontWeight.Bold); Spacer(Modifier.height(8.dp)); if (mine.isEmpty()) Text(if (hi) "आपने अभी कुछ नहीं बेचा है।" else "You have no listings yet.", color = Slate600) else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) { items(mine) { item -> Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) { ListingImage(item, Modifier.size(70.dp)); Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f)) { Text(displayTitle(item, hi), fontWeight = FontWeight.Bold); Text("${PriceFormat.formatPaise(item.pricePaise)} • ${if (item.isSold) if (hi) "बिक गया" else "Sold" else if (hi) "उपलब्ध" else "Available"}", color = Slate600, fontSize = 12.sp) }; IconButton(onClick = { vm.toggleSold(item) }) { Icon(if (item.isSold) Icons.Default.Refresh else Icons.Default.Check, null) }; IconButton(onClick = { vm.deleteListing(item) }) { Icon(Icons.Default.Delete, null) } } } } }; if (syncError.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(syncError, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, fontWeight = FontWeight.Bold) }; Spacer(Modifier.height(18.dp)); OutlinedButton(onClick = { vm.signOut() }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Logout, null); Spacer(Modifier.width(6.dp)); Text(if (hi) "लॉग आउट" else "Sign out") } } }
