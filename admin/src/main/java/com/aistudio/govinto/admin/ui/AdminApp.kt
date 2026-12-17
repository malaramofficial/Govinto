package com.aistudio.govinto.admin.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aistudio.govinto.admin.R
import com.aistudio.govinto.admin.ui.theme.BrandBlue
import com.aistudio.govinto.admin.ui.theme.DarkNavy
import com.aistudio.govinto.admin.ui.theme.NewOrderRed

/** Screens of the admin app. Dashboard is the root; everything else
 *  stacks on top and Back pops. */
sealed interface Screen {
    data object Dashboard : Screen
    data object Shops : Screen
    data class ShopDetail(val shopId: String) : Screen
    data object Riders : Screen
    data class RiderDetail(val riderId: String) : Screen
    data object Approvals : Screen
    data object Orders : Screen
    data class OrderDetail(val orderId: String) : Screen
    data object Hisaab : Screen
}

@Composable
fun AdminApp(viewModel: AdminViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val auth = state.auth) {
                AuthState.Checking -> CheckingScreen()
                AuthState.SignedOut -> LoginScreen(
                    signingIn = state.signingIn,
                    onSignIn = { activity -> viewModel.signIn(activity) }
                )
                is AuthState.Denied -> DeniedScreen(
                    denied = auth,
                    onRetry = { viewModel.retryGate() },
                    onSignOut = { viewModel.signOut() }
                )
                is AuthState.Admin -> AdminHome(
                    state = state,
                    adminName = auth.name,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun AdminHome(
    state: AdminUiState,
    adminName: String,
    viewModel: AdminViewModel
) {
    var stack by remember { mutableStateOf<List<Screen>>(listOf(Screen.Dashboard)) }
    fun push(screen: Screen) { stack = stack + screen }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }

    BackHandler(enabled = stack.size > 1) { pop() }

    when (val screen = stack.last()) {
        Screen.Dashboard -> DashboardScreen(
            state = state,
            adminName = adminName,
            onOpenShops = { push(Screen.Shops) },
            onOpenShop = { push(Screen.ShopDetail(it)) },
            onOpenRiders = { push(Screen.Riders) },
            onOpenRider = { push(Screen.RiderDetail(it)) },
            onOpenApprovals = { push(Screen.Approvals) },
            onOpenOrders = { push(Screen.Orders) },
            onOpenOrder = { push(Screen.OrderDetail(it)) },
            onOpenHisaab = { push(Screen.Hisaab) },
            onSignOut = { viewModel.signOut() }
        )
        Screen.Shops -> ShopsListScreen(
            state = state,
            onBack = { pop() },
            onOpenShop = { push(Screen.ShopDetail(it)) }
        )
        is Screen.ShopDetail -> ShopDetailScreen(
            state = state,
            shopId = screen.shopId,
            viewModel = viewModel,
            onBack = { pop() },
            onOpenOrder = { push(Screen.OrderDetail(it)) }
        )
        Screen.Riders -> RidersListScreen(
            state = state,
            onBack = { pop() },
            onOpenRider = { push(Screen.RiderDetail(it)) }
        )
        is Screen.RiderDetail -> RiderDetailScreen(
            state = state,
            riderId = screen.riderId,
            viewModel = viewModel,
            onBack = { pop() },
            onOpenOrder = { push(Screen.OrderDetail(it)) }
        )
        Screen.Approvals -> ApprovalsScreen(
            state = state,
            viewModel = viewModel,
            onBack = { pop() },
            onOpenRider = { push(Screen.RiderDetail(it)) }
        )
        Screen.Orders -> OrdersListScreen(
            state = state,
            onBack = { pop() },
            onOpenOrder = { push(Screen.OrderDetail(it)) }
        )
        is Screen.OrderDetail -> OrderDetailScreen(
            state = state,
            orderId = screen.orderId,
            viewModel = viewModel,
            onBack = { pop() }
        )
        Screen.Hisaab -> HisaabScreen(
            state = state,
            onBack = { pop() }
        )
    }
}

@Composable
private fun CheckingScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        AdminCard(modifier = Modifier.padding(24.dp)) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = BrandBlue)
                Spacer(Modifier.height(14.dp))
                Text("जाँच हो रही है…", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DarkNavy)
            }
        }
    }
}

@Composable
private fun LoginScreen(signingIn: Boolean, onSignIn: (Activity) -> Unit) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BrandBlue)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.govinto_logo),
            contentDescription = null,
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color.White)
                .padding(6.dp)
        )
        Spacer(Modifier.height(18.dp))
        Text(
            "GoVinto Admin",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            "स्मार्ट खरीदारी, स्मार्ट जीवन",
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 14.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "कंपनी का पूरा हिसाब और मैनेजमेंट — एक ही जगह",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.5.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(36.dp))
        Button(
            onClick = { (context as? Activity)?.let(onSignIn) },
            enabled = !signingIn,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = BrandBlue
            )
        ) {
            if (signingIn) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = BrandBlue
                )
            } else {
                Text(
                    "Google से login करें",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "सिर्फ कंपनी मालिक (admin) के लिए",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 11.5.sp
        )
    }
}

@Composable
private fun DeniedScreen(
    denied: AuthState.Denied,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.govinto_logo),
            contentDescription = null,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White)
                .padding(5.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Admin access नहीं है",
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = DarkNavy
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "ये app सिर्फ कंपनी मालिक के लिए है। अगर आप ही मालिक हैं, तो " +
                "Firebase console में नीचे वाली UID से admins collection में " +
                "एक document बनाएँ, फिर \"फिर जाँचें\" दबाएँ।",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                InfoRow("ईमेल", denied.email)
                InfoRow("UID", denied.uid)
                if (denied.error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "जाँच में error: ${denied.error}\n" +
                            "(नए admin rules deploy होने के बाद ये ठीक होगा)",
                        fontSize = 11.5.sp,
                        color = NewOrderRed
                    )
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandBlue)
        ) {
            Text("फिर जाँचें", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Logout करें")
        }
    }
}
