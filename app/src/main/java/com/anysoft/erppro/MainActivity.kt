@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Blue,
                    onPrimary = Color.White,
                    background = Bg,
                    surface = Color.White,
                    onBackground = Ink,
                    onSurface = Ink
                )
            ) {
                AppRoot()
            }
        }
    }
}

private enum class Phase { CHECKING, SERVER, LOGIN, MAIN }

@Composable
private fun AppRoot() {
    var phase by remember { mutableStateOf(Phase.CHECKING) }

    LaunchedEffect(Unit) {
        phase = if (Prefs.token.isNullOrBlank()) {
            Phase.LOGIN
        } else {
            try {
                Api.me()
                Phase.MAIN
            } catch (e: ApiException) {
                if (e.code == 401 || e.code == 403) {
                    Prefs.clearSession()
                    Phase.LOGIN
                } else {
                    // Offline / server unreachable: keep token, let user retry from login screen
                    Phase.LOGIN
                }
            } catch (e: Exception) {
                Phase.LOGIN
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        when (phase) {
            Phase.CHECKING -> LoadingBox()
            Phase.SERVER -> ServerScreen(
                onSaved = { phase = Phase.LOGIN },
                onBack = { phase = Phase.LOGIN }
            )
            Phase.LOGIN -> LoginScreen(
                onLoggedIn = { phase = Phase.MAIN },
                onChangeServer = { phase = Phase.SERVER }
            )
            Phase.MAIN -> MainShell(
                onLogout = {
                    Prefs.clearSession()
                    phase = Phase.LOGIN
                },
                onChangeServer = {
                    Prefs.clearSession()
                    phase = Phase.SERVER
                }
            )
        }
    }
}

private data class TabDef(val key: String, val label: String, val icon: ImageVector)

@Composable
private fun MainShell(onLogout: () -> Unit, onChangeServer: () -> Unit) {
    var tab by remember { mutableStateOf("dashboard") }
    // Detail overlays (null = none)
    var productId by remember { mutableStateOf<Int?>(null) }
    var saleId by remember { mutableStateOf<Int?>(null) }
    var purchaseId by remember { mutableStateOf<Int?>(null) }
    // Secondary screens opened from dashboard/more shortcuts
    var secondary by remember { mutableStateOf<String?>(null) } // customers/suppliers/purchases

    val tabs = listOf(
        TabDef("dashboard", "Dashboard", Icons.Filled.Dashboard),
        TabDef("products", "Products", Icons.Filled.Inventory2),
        TabDef("sales", "Sales", Icons.Filled.ReceiptLong),
        TabDef("reports", "Reports", Icons.Filled.Assessment),
        TabDef("more", "More", Icons.Filled.MoreHoriz)
    )

    fun openTab(key: String) {
        productId = null
        saleId = null
        purchaseId = null
        when (key) {
            "customers", "suppliers", "purchases" -> secondary = key
            else -> {
                secondary = null
                tab = key
            }
        }
    }

    val title = when {
        productId != null -> "Product Details"
        saleId != null -> "Sale Details"
        purchaseId != null -> "Purchase Details"
        secondary == "customers" -> "Customers"
        secondary == "suppliers" -> "Suppliers"
        secondary == "purchases" -> "Purchases"
        else -> tabs.firstOrNull { it.key == tab }?.label ?: "Anysoft ERP"
    }
    val showBack = productId != null || saleId != null || purchaseId != null || secondary != null

    fun goBack() {
        when {
            productId != null -> productId = null
            saleId != null -> saleId = null
            purchaseId != null -> purchaseId = null
            secondary != null -> secondary = null
        }
    }
    BackHandler(enabled = showBack) { goBack() }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold, color = Color.White) },
                navigationIcon = {
                    if (showBack) {
                        IconButton(onClick = { goBack() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Blue)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t.key && secondary == null,
                        onClick = { openTab(t.key) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Blue,
                            selectedTextColor = Blue,
                            indicatorColor = BlueLight,
                            unselectedIconColor = Grey,
                            unselectedTextColor = Grey
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                productId != null -> ProductDetailScreen(productId!!)
                saleId != null -> OrderDetailScreen(isPurchase = false, orderId = saleId!!)
                purchaseId != null -> OrderDetailScreen(isPurchase = true, orderId = purchaseId!!)
                secondary == "customers" -> PeopleScreen(isSupplier = false)
                secondary == "suppliers" -> PeopleScreen(isSupplier = true)
                secondary == "purchases" -> OrdersScreen(isPurchase = true) { purchaseId = it }
                tab == "dashboard" -> DashboardScreen(
                    onOpenTab = { openTab(it) },
                    onOpenProduct = { productId = it },
                    onOpenSale = { saleId = it }
                )
                tab == "products" -> ProductsScreen { productId = it }
                tab == "sales" -> OrdersScreen(isPurchase = false) { saleId = it }
                tab == "reports" -> ReportsScreen()
                else -> MoreScreen(
                    onOpenTab = { openTab(it) },
                    onChangeServer = onChangeServer,
                    onLogout = onLogout
                )
            }
        }
    }
}
