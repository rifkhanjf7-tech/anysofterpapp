@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PointOfSale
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        // Create the alert channels up front (v3.4): the server payload
        // names erp_alerts_sound, and that channel must already exist
        // when a push arrives while the app is killed.
        ensureNotificationChannels(this)
        if (Prefs.notifEnabled) scheduleNotificationWork(this)
        handleNotificationIntent(intent)
        // Refresh FCM registration on every open (token may have rotated
        // while the app was closed; stale token = no closed-app push).
        fetchAndRegisterFcmToken()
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

    // App already running (background/foreground) + notification tap:
    // singleTop delivers here instead of onCreate (v3.9 fix — before,
    // the tap intent was silently dropped and nothing opened).
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val pushId = intent.getStringExtra("notification_id")?.toIntOrNull()
            ?: intent.getIntExtra("notification_id", 0)
        val openList = intent.getBooleanExtra("open_notifications", false) ||
            intent.getStringExtra("open_notifications") == "1" || pushId > 0
        if (pushId > 0) {
            Prefs.pendingNotifId = pushId
            NotifTap.pendingId = pushId
            NotifTap.fallbackTitle = intent.getStringExtra("title")
            NotifTap.fallbackBody = intent.getStringExtra("body")
            NotifTap.fallbackType = intent.getStringExtra("type")
        }
        if (openList) NotifTap.openList = true
    }
}

private enum class Phase { CHECKING, SERVER, LOGIN, MAIN }

@Composable
private fun AppRoot() {
    var phase by remember { mutableStateOf(Phase.CHECKING) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        // Saved login: a stored token signs the user straight in. On open we
        // slide the session forward (auth/refresh, API 2.4); older servers
        // without refresh fall back to me(). Only a real 401/403 from the
        // server ends the session — logout is otherwise manual only, and a
        // network failure keeps the saved session for the next open.
        phase = if (Prefs.token.isNullOrBlank()) {
            Phase.LOGIN
        } else {
            try {
                Api.refresh()
                Phase.MAIN
            } catch (e: ApiException) {
                when {
                    e.code == 401 || e.code == 403 -> {
                        Prefs.clearSession()
                        Phase.LOGIN
                    }
                    else -> try {
                        Api.me()
                        Phase.MAIN
                    } catch (e2: ApiException) {
                        if (e2.code == 401 || e2.code == 403) {
                            Prefs.clearSession()
                            Phase.LOGIN
                        } else if (Prefs.user() != null) {
                            Phase.MAIN
                        } else {
                            Phase.LOGIN
                        }
                    } catch (e2: Exception) {
                        if (Prefs.user() != null) Phase.MAIN else Phase.LOGIN
                    }
                }
            } catch (e: Exception) {
                if (Prefs.user() != null) Phase.MAIN else Phase.LOGIN
            }
        }
    }

    // v3.3: register this device for instant FCM push once signed in
    // (saved-session restore and fresh login both land on MAIN).
    // v3.4: also ask for POST_NOTIFICATIONS right here — before, it was
    // only requested on the Notifications screen, so a user who never
    // opened that screen silently received nothing.
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(phase) {
        if (phase == Phase.MAIN) {
            fetchAndRegisterFcmToken()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                try {
                    notifPermissionLauncher.launch(
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                } catch (e: Exception) {
                    // Prompt unavailable; diagnostics card can retry.
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        when (phase) {
            Phase.CHECKING -> SplashScreen()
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
                    // Unregister FCM first (needs the live session), then clear.
                    scope.launch {
                        unregisterFcmToken()
                        Prefs.clearSession()
                        phase = Phase.LOGIN
                    }
                },
                onChangeServer = {
                    scope.launch {
                        unregisterFcmToken()
                        Prefs.clearSession()
                        phase = Phase.SERVER
                    }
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
    var productFormId by remember { mutableStateOf<Int?>(null) } // -1 = new product
    var saleId by remember { mutableStateOf<Int?>(null) }
    var purchaseId by remember { mutableStateOf<Int?>(null) }
    var purchaseFormId by remember { mutableStateOf<Int?>(null) } // -1 = new purchase
    var quotationId by remember { mutableStateOf<Int?>(null) }
    var quotationFormId by remember { mutableStateOf<Int?>(null) } // -1 = new quotation
    // Secondary screens opened from dashboard/more shortcuts
    var secondary by remember { mutableStateOf<String?>(null) }

    val tabs = buildList {
        add(TabDef("dashboard", "Dashboard", Icons.Filled.Dashboard))
        if (hasPerm("view_pos")) add(TabDef("pos", "POS", Icons.Filled.PointOfSale))
        if (hasPerm("view_products")) add(TabDef("products", "Products", Icons.Filled.Inventory2))
        if (hasPerm("view_sales")) add(TabDef("sales", "Sales", Icons.Filled.ReceiptLong))
        add(TabDef("more", "More", Icons.Filled.MoreHoriz))
    }

    fun clearOverlays() {
        productId = null
        productFormId = null
        saleId = null
        purchaseId = null
        purchaseFormId = null
        quotationId = null
        quotationFormId = null
    }

    // Notification tap (closed/background/foreground): go straight to
    // Notifications; the screen opens the detail + marks it read.
    LaunchedEffect(NotifTap.pendingId, NotifTap.openList) {
        if (NotifTap.pendingId > 0 || NotifTap.openList || Prefs.pendingNotifId > 0) {
            clearOverlays()
            secondary = "notifications"
        }
    }

    fun openTab(key: String) {
        clearOverlays()
        when (key) {
            "customers", "suppliers", "purchases", "quotations",
            "brands", "categories", "units", "reports", "settings", "expenses",
            "invoice-settings", "notifications", "warehouse" -> secondary = key
            else -> {
                secondary = null
                tab = key
            }
        }
    }

    val title = when {
        purchaseFormId != null -> if (purchaseFormId == -1) "Add Purchase" else "Edit Purchase"
        productFormId != null -> if (productFormId == -1) "Add Product" else "Edit Product"
        quotationFormId != null -> if (quotationFormId == -1) "New Quotation" else "Edit Quotation"
        quotationId != null -> "Quotation Details"
        productId != null -> "Product Details"
        saleId != null -> "Sale Details"
        purchaseId != null -> "Purchase Details"
        secondary == "customers" -> "Customers"
        secondary == "suppliers" -> "Suppliers"
        secondary == "purchases" -> "Purchases"
        secondary == "quotations" -> "Quotations"
        secondary == "brands" -> "Brands"
        secondary == "categories" -> "Categories"
        secondary == "units" -> "Units"
        secondary == "reports" -> "Reports"
        secondary == "settings" -> "Settings & Printer"
        secondary == "invoice-settings" -> "Invoice Settings"
        secondary == "notifications" -> "Notifications"
        secondary == "expenses" -> "Expenses"
        secondary == "warehouse" -> "Warehouse & Production"
        else -> tabs.firstOrNull { it.key == tab }?.label ?: "Anysoft ERP"
    }
    val showBack = productId != null || productFormId != null || saleId != null ||
        purchaseId != null || purchaseFormId != null || quotationId != null ||
        quotationFormId != null || secondary != null

    fun goBack() {
        when {
            purchaseFormId != null -> purchaseFormId = null
            productFormId != null -> productFormId = null
            quotationFormId != null -> quotationFormId = null
            quotationId != null -> quotationId = null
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
            // POS has its own design header (POS/New Sale + customer + Hold)
            if (!((tab == "pos" || tab == "dashboard") && !showBack)) TopAppBar(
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
                        selected = tab == t.key && secondary == null &&
                            productId == null && saleId == null && quotationId == null,
                        onClick = { openTab(t.key) },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label, fontSize = 11.sp, maxLines = 1, softWrap = false) },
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
                purchaseFormId != null -> PurchaseFormScreen(
                    purchaseId = purchaseFormId!!.takeIf { it > 0 },
                    onSaved = { savedId ->
                        val wasEdit = purchaseFormId!! > 0
                        purchaseFormId = null
                        if (savedId != null) purchaseId = savedId
                        else if (!wasEdit) secondary = "purchases"
                    }
                )
                productFormId != null -> ProductFormScreen(
                    productId = productFormId!!.takeIf { it > 0 },
                    onSaved = {
                        val wasEdit = productFormId!! > 0
                        productFormId = null
                        if (!wasEdit) {
                            secondary = null
                            tab = "products"
                        }
                    }
                )
                quotationFormId != null -> QuotationFormScreen(
                    quotationId = quotationFormId!!.takeIf { it > 0 },
                    onSaved = { quotationFormId = null }
                )
                quotationId != null -> QuotationDetailScreen(
                    quotationId = quotationId!!,
                    onEdit = { quotationFormId = it },
                    onDeleted = { quotationId = null },
                    onConverted = { invoiceId ->
                        if (invoiceId != null) {
                            quotationId = null
                            secondary = null
                            tab = "sales"
                            saleId = invoiceId
                        }
                    }
                )
                productId != null -> ProductDetailScreen(
                    productId = productId!!,
                    onEdit = { productFormId = it },
                    onDeleted = { productId = null }
                )
                saleId != null -> OrderDetailScreen(
                    isPurchase = false,
                    orderId = saleId!!,
                    onDeleted = { saleId = null }
                )
                purchaseId != null -> PurchaseDetailScreen(
                    purchaseId = purchaseId!!,
                    onEdit = { purchaseFormId = it },
                    onDeleted = { purchaseId = null }
                )
                secondary == "customers" -> PeopleScreen(isSupplier = false)
                secondary == "suppliers" -> PeopleScreen(isSupplier = true)
                secondary == "purchases" -> OrdersScreen(
                    isPurchase = true,
                    onOpen = { purchaseId = it },
                    onCreate = { purchaseFormId = -1 }
                )
                secondary == "quotations" -> QuotationsScreen(
                    onOpen = { quotationId = it },
                    onCreate = { quotationFormId = -1 }
                )
                secondary == "brands" -> ManageScreen("brands")
                secondary == "categories" -> ManageScreen("categories")
                secondary == "units" -> ManageScreen("units")
                secondary == "reports" -> ReportsScreen()
                secondary == "expenses" -> ExpensesScreen()
                secondary == "warehouse" -> WarehouseProductionScreen()
                secondary == "invoice-settings" -> InvoiceSettingsScreen()
                secondary == "notifications" -> NotificationsScreen(onOpenRelated = { type ->
                    secondary = when (type) {
                        "customer_due" -> "customers"
                        "daily_summary" -> "reports"
                        else -> null
                    }
                    tab = when (type) {
                        "web_order" -> "sales"
                        "low_stock" -> "products"
                        "customer_due", "daily_summary" -> tab
                        else -> "dashboard"
                    }
                })
                secondary == "settings" -> SettingsScreen(
                    onChangeServer = onChangeServer,
                    onLogout = onLogout
                )
                tab == "dashboard" -> DashboardScreen(
                    onOpenTab = { openTab(it) },
                    onOpenProduct = { productId = it },
                    onOpenSale = { saleId = it },
                    onOpenNotifications = { secondary = "notifications" }
                )
                tab == "pos" -> PosScreen()
                tab == "products" -> ProductsScreen(
                    onOpenProduct = { productId = it },
                    onAddProduct = { productFormId = -1 }
                )
                tab == "sales" -> OrdersScreen(isPurchase = false, onOpen = { saleId = it })
                else -> MoreScreen(
                    onOpenTab = { openTab(it) },
                    onChangeServer = onChangeServer,
                    onLogout = onLogout
                )
            }
        }
    }

    // v4.0: Happy New Year 2027 wish, once per day after login during
    // 2027-01-01..2027-01-31 only (gate handles date + last-shown).
    NewYearWishGate()
    // v4.1: check for a newer app version after login (once/day popup).
    AppUpdateGate()
}
