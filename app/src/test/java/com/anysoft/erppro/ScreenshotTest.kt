package com.anysoft.erppro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Screenshot tests: render the real screens at 360x800dp with fake API data
 * (Api.fakeHandler) and capture PNGs to build/outputs/roborazzi for visual
 * inspection of truncation / overlap / cut buttons. Run in CI via
 * recordRoborazziDebug; images are uploaded as a workflow artifact.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class ScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        Prefs.init(RuntimeEnvironment.getApplication())
        Prefs.token = "fake-token"
        Prefs.userJson = JSONObject()
            .put("id", 1)
            .put("username", "admin")
            .put("role", "Admin")
            .put("is_admin", true)
            .put("company_name", "Anysoft Technologies")
            .put("store_name", "Anysoft Technologies, Mawanella")
            .put("permissions", JSONArray())
            .toString()
        Api.fakeHandler = { method, path -> fakeResponse(path, method) }
        File("build/outputs/roborazzi").mkdirs()
    }

    // ---------------------------------------------------------------- shell

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Shell(title: String?, selected: String, back: Boolean = false, content: @Composable () -> Unit) {
        MaterialTheme(
            colorScheme = lightColorScheme(
                primary = Blue, onPrimary = Color.White, background = Bg,
                surface = Color.White, onBackground = Ink, onSurface = Ink
            )
        ) {
            Box(Modifier.size(360.dp, 800.dp).background(Bg)) {
                Scaffold(
                    containerColor = Bg,
                    topBar = {
                        if (title != null) TopAppBar(
                            title = { Text(title, fontWeight = FontWeight.Bold, color = Color.White) },
                            navigationIcon = {
                                if (back) IconButton(onClick = {}) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back", tint = Color.White
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Blue)
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = Color.White) {
                            val tabs = listOf(
                                "dashboard" to ("Dashboard" to Icons.Filled.Dashboard),
                                "pos" to ("POS" to Icons.Filled.PointOfSale),
                                "products" to ("Products" to Icons.Filled.Inventory2),
                                "sales" to ("Sales" to Icons.Filled.ReceiptLong),
                                "more" to ("More" to Icons.Filled.MoreHoriz)
                            )
                            tabs.forEach { (key, labelIcon) ->
                                NavigationBarItem(
                                    selected = key == selected,
                                    onClick = {},
                                    icon = { Icon(labelIcon.second, contentDescription = labelIcon.first) },
                                    label = {
                                        Text(labelIcon.first, fontSize = 11.sp, maxLines = 1, softWrap = false)
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Blue, selectedTextColor = Blue,
                                        indicatorColor = BlueLight,
                                        unselectedIconColor = Grey, unselectedTextColor = Grey
                                    )
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) { content() }
                }
            }
        }
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun capture(name: String, dialog: Boolean = false) {
        composeRule.waitForIdle()
        if (dialog) {
            composeRule.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/$name.png")
        } else {
            composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
        }
    }

    private fun waitText(text: String) {
        composeRule.waitUntil(timeoutMillis = 25_000) {
            composeRule.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
    }

    // ---------------------------------------------------------------- tests

    @Test
    fun loginRemember() {
        composeRule.setContent {
            Shell(null, "more") {
                LoginScreen(onLoggedIn = {}, onChangeServer = {})
            }
        }
        waitText("Remember login")
        capture("21-login-remember")
    }

    @Test
    fun splash() {
        composeRule.setContent { SplashScreen() }
        waitText("Smart Business Management")
        capture("00-splash")
    }

    @Test
    fun newYearWishPopup() {
        // Date gate: January 2027 only, once per day.
        check(shouldShowNewYearWish("2027-01-01", null))
        check(shouldShowNewYearWish("2027-01-31", "2027-01-30"))
        check(!shouldShowNewYearWish("2027-01-15", "2027-01-15"))
        check(!shouldShowNewYearWish("2026-12-31", null))
        check(!shouldShowNewYearWish("2027-02-01", null))
        // Force-show the dedicated dialog composable (no date gating).
        // Fireworks animate forever, so freeze the clock like the
        // change-password test and advance to a mid-burst frame.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Shell(null, "dashboard") {
                NewYearWishDialog(onDismiss = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(900)
        waitText("Happy New Year 2027")
        waitText("Anysoft ERP Suite")
        waitText("Continue")
        capture("71-new-year-wish", dialog = true)
    }

    @Test
    fun appUpdatePopup() {
        check(shouldShowAppUpdate("2027-01-01", null))
        check(shouldShowAppUpdate("2027-01-01", "2027-01-01")) // compulsory: every launch
        composeRule.setContent {
            Shell(null, "dashboard") {
                AppUpdateDialog(
                    info = AppUpdateInfo("4.5", 36, CENTRAL_APK_URL, "Compulsory update.")
                )
            }
        }
        waitText("Update required")
        waitText("Download & Install")
        capture("72-app-update", dialog = true)
    }

    @Test
    fun updateLogPopup() {
        check(ERP_CHANGELOG.first().version == ERP_VERSION)
        composeRule.setContent {
            Shell(null, "dashboard") { UpdateLogDialog(onDismiss = {}) }
        }
        waitText("Update Log")
        waitText("Anysoft ERP Suite v4.1")
        capture("73-update-log", dialog = true)
    }

    @Test
    fun dashboard() {
        composeRule.setContent {
            Shell(null, "dashboard") {
                DashboardScreen(onOpenTab = {}, onOpenProduct = {}, onOpenSale = {})
            }
        }
        waitText("Welcome back")
        capture("01-dashboard")
        composeRule.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        capture("01b-dashboard-quick-actions")
    }

    @Test
    fun posExpandedCollapsedAndPayment() {
        composeRule.setContent {
            Shell(null, "pos") { PosScreen() }
        }
        waitText("Anker 737 Power Bank")
        // Add a product -> cart expanded with the item row visible
        composeRule.onAllNodesWithText("Anker 737 Power Bank", substring = true)[0]
            .performClick()
        // Multi-variant product: pick variant, then batch picker
        waitText("Stainless Steel")
        composeRule.onNodeWithText("Stainless Steel").performClick()
        waitText("Select batch")
        composeRule.onNodeWithText("Add to cart").performClick()
        waitText("Serial / IMEI")
        capture("02-pos-cart-expanded")
        // Options -> add a Delivery extra charge; totals include it
        composeRule.onNodeWithText("Options").performClick()
        waitText("Extra charges")
        composeRule.onNodeWithText("Delivery").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("extra-amount-0").performTextInput("500")
        waitText("47,000")
        capture("14-pos-extra-charges")
        composeRule.onNodeWithText("Options").performClick()
        composeRule.waitForIdle()
        // Collapse the cart sheet -> bar with count + total + Payment
        composeRule.onNodeWithText("Cart").performClick()
        composeRule.waitForIdle()
        capture("03-pos-cart-collapsed")
        // Expand again and go to split payment
        composeRule.onNodeWithText("Cart").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Payment", substring = true).performClick()
        waitText("Payment (split)")
        composeRule.onNodeWithText("Add payment", substring = true).performClick()
        composeRule.waitForIdle()
        capture("04-pos-payment-split")
    }

    // Text fields inside an AlertDialog window never report idle under
    // Robolectric, so this renders QuickAddContent (the exact dialog body)
    // in a card at dialog width and captures that.
    @Test
    fun posQuickAddDialogs() {
        val added = mutableListOf<CartItem>()
        composeRule.setContent {
            Shell(null, "pos") {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    Text(
                        "Quick Add", fontWeight = FontWeight.Bold,
                        fontSize = 20.sp, color = Ink
                    )
                    Spacer(Modifier.size(12.dp))
                    AppCard {
                        QuickAddContent(
                            categories = listOf(
                                1 to "Audio & Sound", 2 to "Computer Components",
                                3 to "Phones & Tablets", 4 to "Accessories"
                            ),
                            onAddToCart = { item, _ -> added.add(item) },
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        waitText("Quick Add Product")
        waitText("SKU:")
        capture("12-pos-quick-add-dialog")
        // Save a quick product -> callback receives the created product line
        composeRule.onNodeWithTag("quick-name").performTextInput("USB-C Cable 1m Braided")
        composeRule.onNodeWithTag("quick-price").performTextInput("850")
        composeRule.onNodeWithTag("quick-cost").performTextInput("500")
        composeRule.onNodeWithText("Save product & add to cart").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 25_000) { added.isNotEmpty() }
        check(
            added[0].productId == 99 && added[0].variantId == 990 &&
                !added[0].isCustom
        ) {
            "quick product not added: $added"
        }
        // Quick Sale tab: custom line, no product created
        composeRule.onNodeWithText("Quick Sale").performClick()
        waitText("Quick Sale Item")
        composeRule.onNodeWithTag("quick-desc")
            .performTextInput("Screen protector fitting service")
        composeRule.onNodeWithTag("quick-amount").performTextInput("1500")
        composeRule.waitForIdle()
        capture("13-pos-quick-sale-dialog")
        composeRule.onNodeWithText("Add to cart").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 25_000) { added.size == 2 }
        check(
            added[1].isCustom &&
                added[1].productName == "Screen protector fitting service" &&
                added[1].unitPrice == 1500.0
        ) { "quick sale item not added: $added" }
    }

    @Test
    fun extraChargeInvalidAmount() {
        composeRule.setContent {
            Shell(null, "pos") {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    AppCard {
                        ExtraChargesEditor(
                            charges = listOf(
                                ExtraCharge(
                                    id = 1, description = "Delivery",
                                    amount = "-500"
                                )
                            ),
                            onAdd = {}, onUpdate = { _, _ -> },
                            onRemove = {}
                        )
                    }
                }
            }
        }
        waitText("must be above Rs. 0")
        capture("15-pos-extra-charge-invalid")
    }

    @Test
    fun productsList() {
        composeRule.setContent {
            Shell("Products", "products") {
                ProductsScreen(onOpenProduct = {}, onAddProduct = {})
            }
        }
        waitText("Anker 737 Power Bank")
        capture("05-products-list")
    }

    @Test
    fun productForm() {
        composeRule.setContent {
            Shell("Add Product", "products", back = true) {
                ProductFormScreen(productId = null, onSaved = {})
            }
        }
        waitText("Product name")
        capture("06-product-form")
    }

    @Test
    fun variantImagePicker() {
        composeRule.setContent {
            Shell("Add Product", "products", back = true) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    AppCard {
                        androidx.compose.foundation.layout.Column(
                            verticalArrangement =
                                androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Variant 1", fontWeight = FontWeight.Bold, color = Ink)
                            Text("Variant image", fontWeight = FontWeight.SemiBold, color = Ink)
                            ImagePickerRow(
                                pickedBitmap = null,
                                existingImageUrl = null,
                                removed = false,
                                onGallery = {}, onCamera = {}, onRemove = {},
                                previewSize = 64.dp
                            )
                            Text(
                                "Add a photo for this variant from gallery or camera.",
                                color = Grey, fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
        waitText("Variant image")
        capture("16-product-variant-image")
    }

    @Test
    fun reportsCustomRange() {
        composeRule.setContent {
            Shell("Reports", "more", back = true) { ReportsScreen() }
        }
        waitText("Total Sales")
        waitText("1,177,925")
        capture("17-reports-total-sales")
        composeRule.onNodeWithText("Custom").performClick()
        waitText("Apply")
        capture("18-reports-custom-range")
    }

    @Test
    fun posStockCap() {
        composeRule.setContent {
            Shell(null, "pos") {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    AppCard {
                        CartLine(
                            item = CartItem(
                                productId = 1, variantId = 10,
                                productName = "Anker 737 Power Bank",
                                variantName = "Standard", sku = "ANK-737",
                                qty = 1.0, unitPrice = 46500.0, stockCap = 1.0
                            ),
                            onUpdate = {}, onRemove = {}, compact = true
                        )
                    }
                }
            }
        }
        waitText("Anker 737")
        composeRule.onNodeWithContentDescription("Increase").performClick()
        waitText("Only 1 in stock")
        capture("19-pos-stock-cap")
    }

    @Test
    fun salesListNoStuckLoading() {
        composeRule.setContent {
            Shell("Sales", "sales") {
                OrdersScreen(isPurchase = false, onOpen = {})
            }
        }
        waitText("INV-20261209-1584")
        capture("20-sales-list")
    }

    @Test
    fun supplierLedger() {
        composeRule.setContent {
            Shell("Supplier Details", "more", back = true) {
                PersonDetailScreen(isSupplier = true, personId = 1, onBack = {})
            }
        }
        waitText("PO-20261220-000123")
        capture("22-supplier-ledger")
    }

    @Test
    fun whatsAppInvoiceDialogAndImage() {
        composeRule.setContent {
            Shell("Send invoice on WhatsApp", "sales", back = true) {
                // Dialog text fields never idle under Robolectric; render
                // the exact dialog content in a card instead.
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    AppCard {
                        WhatsAppInvoiceDialogContent(
                            initialPhone = "+94771234567",
                            onSend = { _, _ -> }
                        )
                    }
                }
            }
        }
        waitText("WhatsApp number")
        capture("23-whatsapp-invoice-dialog")
    }

    @Test
    fun invoiceShareImage() {
        val doc = invoiceDocFromSale(saleDetail())
        composeRule.setContent {
            Shell("Invoice", "sales", back = true) {
                androidx.compose.foundation.Image(
                    bitmap = renderInvoiceBitmap(doc).asImageBitmap(),
                    contentDescription = "Invoice image",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            }
        }
        composeRule.waitForIdle()
        capture("24-invoice-share-image")
    }


    @Test
    fun productDetailsCarouselShare() {
        composeRule.setContent {
            Shell("Product Details", "products", back = true) {
                ProductDetailScreen(productId = 1)
            }
        }
        waitText("Anker 737 Power Bank")
        capture("37-product-details")
        composeRule.onNodeWithText("Anker 737 Power Bank", substring = true)
            .performScrollTo()
        composeRule.waitForIdle()
    }


    @Test
    fun settingsStoreWebsite() {
        composeRule.setContent {
            Shell("Settings", "more", back = true) {
                SettingsScreen(onChangeServer = {}, onLogout = {})
            }
        }
        waitText("Store / Website URL")
        capture("39-settings-store-website")
    }

    @Test
    fun productShareCard() {
        val doc = productDetail(1).put(
            "store", JSONObject()
                .put("store_name", "Anysoft")
                .put("site_tagline", "Technologies")
                .put("website_url", "store.anysoft.lk")
        )
        composeRule.setContent {
            Shell("Share Card", "products", back = true) {
                androidx.compose.foundation.Image(
                    bitmap = renderProductShareCard(doc, null, listOf(null, null, null), null).asImageBitmap(),
                    contentDescription = "Product share card",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            }
        }
        composeRule.waitForIdle()
        capture("38-product-share-card")
    }


    @Test
    fun productShareCardOneVariant() {
        val base = productDetail(1)
        val one = JSONObject(base.toString())
            .put("name", "Anker 65W GaNPrime 3-Port Fast Wall Charger")
            .put("price", 22000.0)
            .put("variants", JSONArray().put(
                JSONObject().put("id", 11).put("variant_name", "Standard")
                    .put("price", 22000.0).put("selling_price", 22000.0).put("stock", 41)
            ))
            .put("store", JSONObject()
                .put("store_name", "Anysoft")
                .put("site_tagline", "Sri Lanka's Premier Technology Destination - 100% Genuine")
                .put("website_url", "store.anysoft.lk"))
        composeRule.setContent {
            Shell("Share Card", "products", back = true) {
                androidx.compose.foundation.Image(
                    bitmap = renderProductShareCard(one, null, listOf(null), null).asImageBitmap(),
                    contentDescription = "Product share card one variant",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            }
        }
        composeRule.waitForIdle()
        capture("40-product-share-card-1-variant")
    }

    @Test
    fun productShareCardManyVariants() {
        val doc = productDetail(1).put(
            "store", JSONObject()
                .put("store_name", "Anysoft")
                .put("site_tagline", "Technologies")
                .put("website_url", "store.anysoft.lk")
        )
        composeRule.setContent {
            Shell("Share Card", "products", back = true) {
                androidx.compose.foundation.Image(
                    bitmap = renderProductShareCard(doc, null, listOf(null, null, null), null).asImageBitmap(),
                    contentDescription = "Product share card many variants",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            }
        }
        composeRule.waitForIdle()
        capture("41-product-share-card-many-variants")
    }

    private fun shareDoc(): JSONObject = productDetail(1).put(
        "store", JSONObject()
            .put("store_name", "Anysoft")
            .put("site_tagline", "Technologies")
            .put("website_url", "store.anysoft.lk")
    )

    @Test
    fun shareTemplatePicker() {
        composeRule.setContent {
            Shell("Share Template", "products", back = true) {
                ShareTemplatePicker(shareDoc(), null, listOf(null, null, null), null, onShare = { _, _, _ -> }, onDismiss = {})
            }
        }
        waitText("Choose share template")
        capture("42-share-template-picker")
    }

    @Test
    fun shareTemplateCleanWhite() { shareTemplateShot(ShareTemplate.CleanWhite, "43-share-template-clean-white") }

    @Test
    fun shareTemplateDarkLuxury() { shareTemplateShot(ShareTemplate.DarkLuxury, "44-share-template-dark-luxury") }

    @Test
    fun shareTemplateGreenOffer() { shareTemplateShot(ShareTemplate.GreenOffer, "45-share-template-green-offer") }

    private fun shareTemplateShot(template: ShareTemplate, name: String) {
        composeRule.setContent {
            Shell("Share Card", "products", back = true) {
                androidx.compose.foundation.Image(
                    bitmap = renderProductShareCard(shareDoc(), null, listOf(null, null, null), null, template).asImageBitmap(),
                    contentDescription = template.label,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            }
        }
        composeRule.waitForIdle()
        capture(name)
    }

    @Test
    fun purchaseProductSuggestions() {
        composeRule.setContent {
            Shell("Add Purchase", "more", back = true) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    SearchField("Anker", {}, "Search product / SKU / IMEI...")
                    ProductSuggestions(
                        products = products(),
                        searching = false,
                        query = "Anker",
                        showCost = true,
                        onPick = {}
                    )
                }
            }
        }
        waitText("Tap to add")
        capture("25-purchase-suggestions")
    }

    @Test
    fun saleDetailsAndInvoicePreview() {
        composeRule.setContent {
            Shell("Sale Details", "sales", back = true) {
                OrderDetailScreen(isPurchase = false, orderId = 1584, onDeleted = {})
            }
        }
        waitText("Invoice preview")
        capture("07-sale-details")
        composeRule.onAllNodesWithText("Preview")[0].performClick()
        composeRule.waitForIdle()
        capture("08-invoice-preview", dialog = true)
    }

    @Test
    fun purchaseDetails() {
        composeRule.setContent {
            Shell("Purchase Details", "more", back = true) {
                PurchaseDetailScreen(purchaseId = 1, onEdit = {}, onDeleted = {})
            }
        }
        waitText("PO-20261204-0001")
        capture("09-purchase-details")
    }

    @Test
    fun customers() {
        composeRule.setContent {
            Shell("Customers", "more", back = true) { PeopleScreen(isSupplier = false) }
        }
        waitText("Mohamed Rifkhan")
        capture("10-customers")
    }

    @Test
    fun more() {
        composeRule.setContent {
            Shell("More", "more") {
                MoreScreen(onOpenTab = {}, onChangeServer = {}, onLogout = {})
            }
        }
        waitText("Quotations")
        capture("11-more")
    }

    @Test
    fun posRepairServicesListAndRepairOnlyCart() {
        composeRule.setContent {
            Shell(null, "pos") { PosScreen() }
        }
        waitText("Anker 737 Power Bank")
        composeRule.onNodeWithText("Services").performClick()
        waitText("JOB-2026-0142")
        waitText("Quick Create Service")
        waitText("Balance Rs. 6,500.00")
        capture("26-pos-repair-services")
        // Repair-only bill: tap job adds its balance, Payment enables.
        composeRule.onNodeWithText("JOB-2026-0142").performClick()
        waitText("Repair JOB-2026-0142")
        waitText("to collect")
        capture("27-pos-repair-cart")
        // Tapping again must not duplicate the job.
        composeRule.onNodeWithText("JOB-2026-0142").performClick()
        waitText("already in the cart")
        composeRule.onNodeWithText("Payment", substring = true).performClick()
        waitText("Payment (split)")
        waitText("Repair JOB-2026-0142")
    }

    @Test
    fun posQuickCreateRepairDialog() {
        val created = mutableListOf<JSONObject>()
        composeRule.setContent {
            Shell(null, "pos") {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    Text(
                        "Quick Create Service", fontWeight = FontWeight.Bold,
                        fontSize = 20.sp, color = Ink
                    )
                    Spacer(Modifier.size(12.dp))
                    AppCard {
                        QuickCreateRepairContent(
                            onCreated = { created.add(it) },
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        waitText("Generic service")
        composeRule.onNodeWithTag("repair-customer")
            .performTextInput("Mohamed Rifkhan")
        composeRule.onNodeWithTag("repair-phone")
            .performTextInput("077 545 3144")
        composeRule.onNodeWithTag("repair-brand").performTextInput("Samsung")
        composeRule.onNodeWithTag("repair-model").performTextInput("Galaxy A15")
        composeRule.onNodeWithTag("repair-problem")
            .performTextInput("Display broken, touch not working")
        composeRule.onNodeWithTag("repair-cost").performTextInput("18500")
        composeRule.onNodeWithTag("repair-advance").performTextInput("5000")
        waitText("Balance to bill: Rs. 13,500.00")
        capture("28-pos-quick-create-repair")
        composeRule.onNodeWithText("Create job & add to bill")
            .performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 25_000) { created.isNotEmpty() }
        check(
            created[0].i("id") == 501 &&
                repairBalance(created[0]) == 13500.0
        ) { "quick repair job not created: $created" }
    }

    @Test
    fun posExtraChargeOnlyBill() {
        composeRule.setContent {
            Shell(null, "pos") { PosScreen() }
        }
        waitText("Anker 737 Power Bank")
        // No product/service/custom line: an extra charge alone bills.
        composeRule.onNodeWithText("Options").performClick()
        waitText("Extra charges")
        composeRule.onNodeWithText("Delivery").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("extra-amount-0").performTextInput("750")
        waitText("750")
        capture("29-pos-extra-charge-only")
        composeRule.onNodeWithText("Payment", substring = true).performClick()
        waitText("Payment (split)")
    }


    @Test
    fun posBatchPickerCartBadgeAndChangeBatch() {
        composeRule.setContent {
            Shell(null, "pos") { PosScreen() }
        }
        waitText("Anker 737 Power Bank")
        composeRule.onAllNodesWithText("Anker 737 Power Bank", substring = true)[0]
            .performClick()
        waitText("Stainless Steel")
        composeRule.onNodeWithText("Stainless Steel").performClick()
        waitText("Select batch")
        waitText("Auto FIFO")
        waitText("B-2026-001")
        capture("30-pos-batch-picker", dialog = true)
        // Auto FIFO preselected -> cart line with batch badge
        composeRule.onNodeWithText("Add to cart").performClick()
        waitText("Auto FIFO")
        waitText("Change batch")
        capture("31-pos-cart-batch-badge")
        // Change batch -> choose the newer batch explicitly
        composeRule.onNodeWithText("Change batch").performClick()
        waitText("Save batch")
        composeRule.onNodeWithText("Choose batch").performClick()
        waitText("B-2026-002")
        capture("32-pos-change-batch", dialog = true)
        composeRule.onNodeWithText("Batch B-2026-002").performClick()
        composeRule.onNodeWithText("Save batch").performClick()
        waitText("Batch B-2026-002")
        waitText("47,500")
        capture("33-pos-cart-batch-changed")
    }

    @Test
    fun posBatchSplitPicker() {
        val batches = listOf(
            BatchOption(
                id = 101, batchNo = "B-2026-001", mfgDate = "2025-11-02",
                expiryDate = "2027-11-30", remainingQty = 2.0,
                costPrice = 37200.0, sellingPrice = 46500.0
            ),
            BatchOption(
                id = 102, batchNo = "B-2026-002", mfgDate = "2026-01-15",
                expiryDate = "2028-01-31", remainingQty = 25.0,
                costPrice = 38100.0, sellingPrice = 47500.0
            )
        )
        val confirmed = mutableListOf<CartItem>()
        composeRule.setContent {
            Shell(null, "pos") {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    AppCard {
                        BatchPickerContent(
                            baseItem = CartItem(
                                productId = 1, variantId = 10,
                                productName = "Anker 737 Power Bank (PowerCore 24K) 140W 24000mAh",
                                variantName = "Standard", sku = "ANK-737-140W",
                                qty = 1.0, unitPrice = 46500.0, stockCap = 27.0
                            ),
                            batches = batches, reserved = emptyMap(),
                            maxQty = 27.0, initialQty = 3.0, fixedQty = false,
                            initialMode = "split",
                            onConfirm = { confirmed.addAll(it) },
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        waitText("Allocated 3 of 3")
        capture("34-pos-batch-split")
        composeRule.onNodeWithText("Add to cart").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 25_000) { confirmed.isNotEmpty() }
        // Split 3 = 2 from B-2026-001 + 1 from B-2026-002, separate
        // lines with each batch price.
        check(
            confirmed.size == 2 &&
                confirmed[0].batchAllocations[0].batchId == 101 &&
                confirmed[0].qty == 2.0 && confirmed[0].unitPrice == 46500.0 &&
                confirmed[1].batchAllocations[0].batchId == 102 &&
                confirmed[1].qty == 1.0 && confirmed[1].unitPrice == 47500.0
        ) { "split lines wrong: $confirmed" }
    }

    @Test
    fun saleDetailBatchRows() {
        composeRule.setContent {
            Shell("Sale Details", "sales", back = true) {
                OrderDetailScreen(isPurchase = false, orderId = 1584, onDeleted = {})
            }
        }
        waitText("Invoice preview")
        // Items title is below the invoice preview in the LazyColumn;
        // scroll by index (the node is not composed until scrolled to).
        composeRule.onAllNodes(hasScrollAction())[0].performScrollToIndex(8)
        composeRule.waitForIdle()
        waitText("B-2025-118")
        capture("35-sale-detail-batch")
        composeRule.onAllNodes(hasScrollAction())[0].performScrollToIndex(11)
        composeRule.waitForIdle()
        waitText("JOB-2026-0142")
        capture("36-sale-detail-repair")
    }

    // ------------------------------------------------------------ fake data

    private fun product(id: Int, name: String, price: Double, stock: Int, sku: String) = JSONObject()
        .put("id", id).put("name", name).put("price", price).put("stock", stock)
        .put("sku", sku).put("barcode", sku).put("cost_price", price * 0.8)
        .put("category_name", "Audio & Sound").put("brand_name", "Anker")
        .put("show_on_web", true).put("is_digital", false)

    private fun products() = listOf(
        product(1, "Anker 737 Power Bank (PowerCore 24K) 140W 24000mAh", 46500.0, 27, "ANK-737-140W"),
        product(2, "JBL Flip 6 Portable Waterproof Bluetooth Speaker", 39500.0, 12, "JBL-FLIP6"),
        product(3, "Razer DeathAdder V3 Pro Wireless Gaming Mouse", 51000.0, 8, "RZR-DAV3-PRO"),
        product(4, "Samsung Galaxy A15 5G 256GB Smartphone", 84500.0, 15, "SAM-A15-256"),
        product(5, "Apple AirPods Pro (2nd Generation) with MagSafe Case", 68500.0, 20, "APP-APP2"),
        product(6, "USB-C Fast Charger 25W with Braided Cable 1.5m", 4500.0, 120, "CHG-25W")
    )

    private fun productDetail(id: Int): JSONObject {
        val p = products().firstOrNull { it.optInt("id") == id } ?: products()[0]
        return JSONObject(p.toString())
            .put("description", "Original product with shop warranty.")
            .put("category_id", 1).put("brand_id", 1).put("unit_id", 1)
            .put("weight_kg", 0.64).put("height_cm", 15.5).put("width_cm", 5.5).put("length_cm", 5.5)
            .put(
                "variants", JSONArray()
                    .put(JSONObject().put("id", id * 10).put("variant_name", "Stainless Steel")
                        .put("sku", p.optString("sku")).put("barcode", p.optString("sku"))
                        .put("price", p.optDouble("price")).put("selling_price", p.optDouble("price"))
                        .put("cost_price", p.optDouble("price") * 0.8)
                        .put("stock", p.optInt("stock")).put("warranty_days", 365))
                    .put(JSONObject().put("id", id * 10 + 1).put("variant_name", "Midnight Black")
                        .put("sku", p.optString("sku") + "-B").put("barcode", p.optString("sku") + "-B")
                        .put("price", p.optDouble("price")).put("selling_price", p.optDouble("price"))
                        .put("stock", 9).put("warranty_days", 365))
                    .put(JSONObject().put("id", id * 10 + 2).put("variant_name", "Silver / Beige")
                        .put("sku", p.optString("sku") + "-S").put("barcode", p.optString("sku") + "-S")
                        .put("price", p.optDouble("price") + 1500).put("selling_price", p.optDouble("price") + 1500)
                        .put("stock", 6).put("warranty_days", 365))
            )
            .put("serials", JSONArray()).put("batches", JSONArray())
            .put("image_items", JSONArray())
    }

    private fun saleDetail() = JSONObject()
        .put("id", 1584).put("invoice_no", "INV-20261209-1584")
        .put("created_at", "2026-12-09 07:12:00")
        .put("customer_name", "Walking Customer").put("customer_phone", "077 123 4567")
        .put("salesman", "admin").put("order_source", "pos")
        .put("delivery_status", "pending").put("status", "paid")
        .put("subtotal", 56000.0).put("discount", 1000.0).put("tax_amount", 0.0)
        .put("grand_total", 55500.0).put("paid_amount", 55500.0).put("balance_due", 0.0)
        .put(
            "custom_items", JSONArray().put(
                JSONObject()
                    .put("description", "Screen protector fitting service")
                    .put("qty", 1).put("unit_price", 1500.0)
            )
        )
        .put(
            "extra_charges", JSONArray().put(
                JSONObject().put("description", "Delivery").put("amount", 500.0)
            )
        )
        .put(
            "repair_items", JSONArray().put(
                JSONObject()
                    .put("repair_ticket_id", 142).put("job_no", "JOB-2026-0142")
                    .put("customer_name", "Mohamed Rifkhan")
                    .put("customer_phone", "077 545 3144")
                    .put("device_brand", "Samsung").put("device_model", "Galaxy A15")
                    .put("problem_description", "Display broken, touch not working")
                    .put("status", "ready")
                    .put("total", 18500.0).put("advance_paid", 12000.0)
                    .put("balance", 6500.0).put("amount", 6500.0)
            )
        )
        .put(
            "service_items", JSONArray().put(
                JSONObject()
                    .put("id", 5).put("service_id", 3)
                    .put("name", "Phone Repair Labour")
                    .put("qty", 1).put("quantity", 1)
                    .put("unit_price", 3500.0).put("total", 3500.0)
                    .put("line_type", "service")
            )
        )
        .put(
            "store", JSONObject()
                // Long demo store name: regression check that the INVOICE
                // badge never overlaps the wrapped store name (v2.6).
                .put("store_name", "Anysoft Tech Hub - Flagship Technology Store")
                .put("address", "No. 450, Galle Road, Colombo 03, Sri Lanka")
                .put("phone", "+94 77 123 4567 / +94 11 258 9012")
                .put("email", "sales@anysoft.lk")
                .put("invoice_footer_msg", "Thank you for shopping with us! Please come again.")
        )
        .put(
            "customer", JSONObject()
                .put("name", "Walking Customer").put("phone", "077 123 4567")
        )
        .put(
            "items", JSONArray().put(
                JSONObject()
                    .put("id", 1).put("product_name", "Razer DeathAdder V3 Pro Wireless Gaming Mouse")
                    .put("variant_name", "Standard").put("sku", "RZR-DAV3-PRO")
                    .put("quantity", 1).put("unit_price", 51000.0).put("total_price", 51000.0)
                    .put("warranty_days", 365).put("line_type", "product")
                    .put(
                        "batches", JSONArray().put(
                            JSONObject()
                                .put("batch_id", 118).put("batch_no", "B-2025-118")
                                .put("qty", 1).put("expiry_date", "2027-06-30")
                                .put("selling_price", 51000.0)
                        )
                    )
            ).put(
                // items[] repeats the service line (line_type flagged);
                // renderers must not duplicate it.
                JSONObject()
                    .put("id", 5).put("product_name", "Phone Repair Labour")
                    .put("name", "Phone Repair Labour")
                    .put("quantity", 1).put("unit_price", 3500.0)
                    .put("total_price", 3500.0).put("line_type", "service")
            )
        )
        .put(
            "payments", JSONArray()
                .put(JSONObject().put("method", 1).put("method_name", "Cash").put("amount", 30000.0))
                .put(
                    JSONObject().put("method", 2).put("method_name", "Card")
                        .put("amount", 25500.0).put("bank_name", "HNB")
                )
        )

    private fun purchaseDetail() = JSONObject()
        .put("id", 1).put("purchase_no", "PO-20261204-0001")
        .put("purchase_date", "2026-12-04 01:43:00").put("created_at", "2026-12-04 01:43:00")
        .put("supplier_name", "Global Tech Hub Imports").put("supplier_phone", "011 234 5678")
        .put("status", "unpaid").put("payment_status", 0)
        .put("grand_total", 1200.0).put("paid_amount", 0.0).put("due", 1200.0)
        .put(
            "items", JSONArray().put(
                JSONObject()
                    .put("id", 1)
                    .put("product_name", "Anker 737 Power Bank (PowerCore 24K) 140W 24000mAh")
                    .put("variant_name", "Standard").put("sku", "ANK-737-140W")
                    .put("quantity", 10).put("unit_cost", 120.0).put("total_cost", 1200.0)
                    .put("unit_price", 120.0).put("total_price", 1200.0)
            )
        )
        .put("payments", JSONArray()).put("returns", JSONArray())


    @Test
    fun expensesListFormCategories() {
        composeRule.setContent {
            Shell("Expenses", "more", back = true) { ExpensesScreen() }
        }
        waitText("Shop Rent & Lease Expense")
        capture("46-expenses-list")
        composeRule.onNodeWithContentDescription("Add expense").performClick()
        waitText("Add Expense")
        capture("47-expense-form")
        composeRule.onNodeWithText("Cancel").performScrollTo().performClick()
        waitText("Categories")
        composeRule.onNodeWithText("Categories").performClick()
        waitText("Expense Categories")
        capture("48-expense-categories")
    }


    @Test
    fun invoiceSettingsScreen() {
        composeRule.setContent {
            Shell("Invoice Settings", "more", back = true) {
                InvoiceSettingsScreen()
            }
        }
        waitText("Invoice preview")
        capture("49-invoice-settings")
        // Preview card is tall; swipe the lazy list to the controls.
        repeat(3) {
            composeRule.onNode(hasScrollAction()).performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        waitText("Logo & fonts")
        capture("50-invoice-settings-controls")
    }

    @Test
    fun invoiceSettingsOffImage() {
        val doc = sampleInvoiceDoc(
            InvoiceSettings(
                showLogo = false, showQr = false, showPaidStamp = false,
                showEmail = false, storeNameFont = 40, paperSize = "58mm",
                footer = "Thank you! Please come again."
            )
        )
        composeRule.setContent {
            Shell("Invoice", "sales", back = true) {
                androidx.compose.foundation.Image(
                    bitmap = renderInvoiceBitmap(doc).asImageBitmap(),
                    contentDescription = "Invoice image settings off",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            }
        }
        composeRule.waitForIdle()
        capture("51-invoice-settings-off")
    }

    @Test
    fun notificationsListSettings() {
        composeRule.setContent {
            Shell("Notifications", "more", back = true) { NotificationsScreen() }
        }
        waitText("New web order WEB-INV-2026120001")
        capture("52-notifications-list")
    }

    @Test
    fun notificationSettingsCard() {
        composeRule.setContent {
            Shell("Notifications", "more", back = true) {
                Box(Modifier.padding(16.dp)) { NotificationSettingsCard() }
            }
        }
        waitText("Notifications enabled")
        capture("53-notification-settings")
    }

    @Test
    fun notificationDiagnosticsCard() {
        Prefs.fcmToken = "fake-token-abc123"
        composeRule.setContent {
            Shell("Notifications", "more", back = true) {
                Box(Modifier.padding(16.dp)) {
                    NotificationDiagnosticsCard()
                }
            }
        }
        waitText("Push diagnostics")
        waitText("Local test")
        capture("54-notification-diagnostics")
    }


    @Test
    fun warehouseHomeAndList() {
        composeRule.setContent {
            Shell("Warehouse & Production", "more", back = true) { WarehouseProductionScreen() }
        }
        waitText("Stock by warehouse")
        capture("55-warehouse-home")
        composeRule.onNodeWithText("Warehouses").performClick()
        waitText("Main Warehouse Mawanella")
        capture("56-warehouses-list")
        composeRule.onNodeWithText("Main Warehouse Mawanella").performClick()
        waitText("Copper Wire Roll 100m")
        capture("57-warehouse-stock")
    }

    @Test
    fun transferAndBomAndProduction() {
        composeRule.setContent {
            Shell("Warehouse & Production", "more", back = true) { WarehouseProductionScreen() }
        }
        waitText("Stock Transfers")
        composeRule.onNodeWithText("Stock Transfers").performClick()
        waitText("TRF-20261227-0001")
        capture("58-stock-transfers")
    }

    @Test
    fun bomList() {
        composeRule.setContent {
            Shell("Warehouse & Production", "more", back = true) { WarehouseProductionScreen() }
        }
        waitText("BOM Recipes")
        composeRule.onNodeWithText("BOM Recipes").performClick()
        waitText("LED Lamp Production Recipe")
        capture("59-bom-list")
    }

    @Test
    fun productionListAndCreate() {
        composeRule.setContent {
            Shell("Warehouse & Production", "more", back = true) { WarehouseProductionScreen() }
        }
        waitText("Production Orders")
        composeRule.onNodeWithText("Production Orders").performClick()
        waitText("PRD-20261227-0001")
        capture("60-production-list")
        composeRule.onNodeWithContentDescription("New production order").performClick()
        waitText("Components needed")
        capture("61-production-create")
    }


    @Test
    fun saleReturnWebParity() {
        val sale = JSONObject()
            .put("id", 7574).put("invoice_no", "INV-20261230-7574")
            .put("created_at", "2026-12-30 04:24:00")
            .put("customer_name", "Walking Customer")
            .put("grand_total", 1500.0).put("returns_total", 500.0)
            .put("return_status", "PARTIAL RETURN")
            .put(
                "customer", JSONObject()
                    .put("name", "Walking Customer").put("phone", "N/A")
            )
            .put(
                "items", JSONArray()
                    .put(
                        JSONObject()
                            .put("id", 11).put("product_name", "Ant")
                            .put("variant_name", "Default").put("sku", "890000000063")
                            .put("quantity", 1).put("unit_price", 500.0)
                            .put("total_price", 500.0).put("line_type", "product")
                            .put("prev_returned", 0).put("available_to_return", 1)
                            .put(
                                "sold_serials", JSONArray().put(
                                    JSONObject().put("id", 91)
                                        .put("imei_serial", "6963289566893")
                                        .put("status", "SOLD")
                                )
                            )
                    )
                    .put(
                        JSONObject()
                            .put("id", 12).put("product_name", "USB Cable")
                            .put("variant_name", "Default").put("sku", "USB-C-1M")
                            .put("quantity", 2).put("unit_price", 500.0)
                            .put("total_price", 1000.0).put("line_type", "product")
                            .put("prev_returned", 2).put("available_to_return", 0)
                            .put("sold_serials", JSONArray())
                    )
            )
        composeRule.setContent {
            Shell("Sales Return", "sales", back = true) {
                SaleReturnScreen(sale = sale, onDone = {}, onBack = {})
            }
        }
        waitText("Process Sales Return & Refund Settlement")
        waitText("Invoice Summary Details")
        waitText("Choose Sold Serial(s) Being Returned:")
        waitText("6963289566893")
        capture("62-sale-return-web")
        // Choosing the serial sets return qty 1 (web behaviour).
        // Retry: scroll animation can swallow the first tap in CI.
        var selected = false
        repeat(4) {
            if (!selected) {
                composeRule.onNodeWithTag("return-serial-id:91")
                    .performScrollTo().performClick()
                composeRule.waitForIdle()
                selected = composeRule
                    .onAllNodesWithText("1 / 1 selected", substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        waitText("1 / 1 selected")
        composeRule.onNodeWithText("Refund Payment Settlement").performScrollTo()
        waitText("COMPLETE SALES RETURN")
        capture("63-sale-return-settlement")
    }


    @Test
    fun notificationTapDetail() {
        // Simulate phone-notification tap: pending id set before screen.
        Prefs.pendingNotifId = 5
        NotifTap.pendingId = 5
        NotifTap.openList = true
        composeRule.setContent {
            Shell("Notifications", "more", back = true) { NotificationsScreen() }
        }
        waitText("Open related")
        waitText("Walking Customer ordered")
        capture("64-notification-detail", dialog = true)
        Prefs.pendingNotifId = 0
        NotifTap.pendingId = 0
        NotifTap.openList = false
    }

    @Test
    fun userMenuChangePassword() {
        composeRule.setContent {
            Shell("Dashboard", "home") {
                UserMenuDialog(
                    username = "admin", role = "Admin", store = "Anysoft Technologies",
                    onDismiss = {}, onChangePassword = {}
                )
            }
        }
        waitText("Change Password")
        capture("65-user-menu", dialog = true)
    }

    @Test
    fun changePasswordForm() {
        // Password cursor blink never idles in CI; freeze the clock.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Shell("Dashboard", "home") { ChangePasswordDialog(onDismiss = {}) }
        }
        waitText("Current password")
        capture("66-change-password", dialog = true)
    }

    @Test
    fun smsReceiptButtonNotConfigured() {
        composeRule.setContent {
            Shell("Sale Details", "sales", back = true) {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.padding(16.dp)
                ) {
                    SmsReceiptButton(
                        saleId = 7574, phone = "0771234567", smsEnabled = false
                    )
                }
            }
        }
        waitText("Send receipt by SMS")
        waitText("Phone SIM works now. Web SMS API not configured (Web Store Settings).")
        capture("67-sms-two-methods")
    }

    @Test
    fun smsPermissionHelpDialog() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Shell("Sale Details", "sales", back = true) {
                SmsPermissionHelpDialog(
                    onOpenSmsApp = {}, onOpenSettings = {}, onDismiss = {}
                )
            }
        }
        waitText("SMS permission blocked")
        waitText("Open SMS app")
        capture("69-sms-permission-help", dialog = true)
    }

    @Test
    fun quotationDetailHeaderNoWrap() {
        composeRule.setContent {
            Shell("Quotation", "sales", back = true) {
                QuotationDetailScreen(
                    quotationId = 1, onEdit = {}, onDeleted = {}
                )
            }
        }
        waitText("QT-202612-0001")
        waitText("118,500")
        waitText("Convert to Sale")
        capture("68-quotation-detail")
    }


    @Test
    fun shareTemplatesContactSheet() {
        val doc = shareDoc()
        val templates = ShareTemplate.values()
        val cols = 4
        val thumbW = 360
        val rows = (templates.size + cols - 1) / cols
        val cellH = 620
        val sheet = android.graphics.Bitmap.createBitmap(
            cols * thumbW, rows * cellH, android.graphics.Bitmap.Config.ARGB_8888
        )
        val canvas = android.graphics.Canvas(sheet)
        canvas.drawColor(android.graphics.Color.rgb(238, 242, 248))
        val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 30f; isFakeBoldText = true
            color = android.graphics.Color.rgb(16, 28, 52)
        }
        templates.forEachIndexed { i, template ->
            val card = renderProductShareCard(
                doc, null, listOf(null, null, null), null, template, scale = 0.32f
            )
            val x = (i % cols) * thumbW + 8f
            val y = (i / cols) * cellH + 8f
            canvas.drawBitmap(card, x, y, null)
            canvas.drawText(
                "${i + 1}. ${template.label}", x + 4f,
                y + card.height + 38f, labelPaint
            )
        }
        composeRule.setContent {
            Shell("Share Templates", "products", back = true) {
                androidx.compose.foundation.Image(
                    bitmap = sheet.asImageBitmap(),
                    contentDescription = "All share templates",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )
            }
        }
        composeRule.waitForIdle()
        capture("69-share-templates-contact-sheet")
    }

    @Test
    fun shareTemplateColourAndEdit() {
        composeRule.setContent {
            Shell("Share Template", "products", back = true) {
                ShareTemplatePicker(
                    shareDoc(), null, listOf(null, null, null), null,
                    onShare = { _, _, _ -> }, onDismiss = {}
                )
            }
        }
        waitText("Choose share template")
        composeRule.onNodeWithText("Edit card details").performScrollTo().performClick()
        waitText("Reset to product data")
        capture("70-share-template-colour-edit")
    }

    @Test
    fun shareTemplateSplitShowcase() {
        shareTemplateShot(ShareTemplate.SplitShowcase, "71-share-template-split")
    }

    @Test
    fun shareTemplateCircleSpotlight() {
        shareTemplateShot(ShareTemplate.CircleSpotlight, "72-share-template-circle")
    }

    @Test
    fun shareTemplateBoldPoster() {
        shareTemplateShot(ShareTemplate.BoldPoster, "73-share-template-bold")
    }

    @Test
    fun shareTemplateMagazineCover() {
        shareTemplateShot(ShareTemplate.MagazineCover, "74-share-template-magazine")
    }

    private fun fakeReceipt() = Receipt(
        invoiceNo = "INV-20261230-7574",
        dateText = "30 Dec 2026, 04:30 AM",
        customerName = "Walking Customer",
        items = listOf(
            ReceiptItem(
                name = "Ant", qty = 1.0, unitPrice = 500.0, total = 500.0,
                serial = "6963289566893", batchText = "Batch INIT-63-20261229"
            )
        ),
        subtotal = 500.0, total = 500.0, paid = 500.0, due = 0.0,
        storeName = "Anysoft Technologies",
        storeAddress = "Blue Water Complex, Mawanella",
        storePhone = "+94 75 456 7774",
        payments = listOf(ReceiptPayment(method = "1", amount = 500.0))
    )

    private fun invoicePreviewShot(paper: String, withLogo: Boolean, name: String) {
        val logo = if (withLogo) {
            android.graphics.Bitmap.createBitmap(
                360, 120, android.graphics.Bitmap.Config.ARGB_8888
            ).apply {
                val c = android.graphics.Canvas(this)
                c.drawColor(android.graphics.Color.rgb(11, 87, 208))
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 52f; isFakeBoldText = true
                    color = android.graphics.Color.WHITE
                }
                c.drawText("ANYSOFT", 52f, 78f, paint)
            }
        } else null
        composeRule.setContent {
            Shell("Invoice Preview", "sales", back = true) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    ReceiptPreviewCard(
                        fakeReceipt(), logoOverride = logo, paperOverride = paper
                    )
                }
            }
        }
        waitText("58mm")
        if (paper != "A4") waitText("PAID IN FULL")
        composeRule.waitForIdle()
        capture(name)
    }

    @Test
    fun invoicePreview58NoLogo() {
        invoicePreviewShot("58mm", false, "75-invoice-preview-58mm-no-logo")
    }

    @Test
    fun invoicePreview80NoLogo() {
        invoicePreviewShot("80mm", false, "76-invoice-preview-80mm-no-logo")
    }

    @Test
    fun invoicePreviewA4NoLogo() {
        invoicePreviewShot("A4", false, "77-invoice-preview-a4-no-logo")
    }

    @Test
    fun invoicePreview80WithLogo() {
        invoicePreviewShot("80mm", true, "78-invoice-preview-80mm-logo")
    }

    @Test
    fun invoicePreview58CustomOff() {
        // v4.7: QR/stamp/serial/batch off + header/thank-you text.
        val receipt = fakeReceipt().copy(
            settings = InvoiceSettings(
                paperSize = "58mm", showQr = false, showPaidStamp = false,
                showSerial = false, showBatch = false,
                headerText = "TAX INVOICE",
                thankYouText = "Thank you! Visit again."
            )
        )
        composeRule.setContent {
            Shell("Invoice Preview", "sales", back = true) {
                androidx.compose.foundation.layout.Column(
                    Modifier.padding(16.dp)
                ) {
                    ReceiptPreviewCard(receipt, paperOverride = "58mm")
                }
            }
        }
        waitText("TAX INVOICE")
        composeRule.waitForIdle()
        capture("79-invoice-preview-58mm-custom")
    }

    private fun fakeResponse(path: String, method: String = "GET"): Any? {
        val route = path.substringAfter("route=", path).substringBefore("&")
        return when {
            route == "notifications" -> JSONObject()
                .put("unread_count", 3)
                .put(
                    "notifications", JSONArray()
                        .put(
                            JSONObject().put("id", 5).put("type", "web_order")
                                .put("title", "New web order WEB-INV-2026120001")
                                .put("message", "Walking Customer ordered Rs. 9,250.00 online. Approve it in Web Orders.")
                                .put("is_read", false).put("created_at", "2026-12-26 15:30:00")
                        )
                        .put(
                            JSONObject().put("id", 4).put("type", "low_stock")
                                .put("title", "Low stock: Anker 737 Power Bank")
                                .put("message", "Only 1 left (alert at 5). SKU ANK-737-140W")
                                .put("is_read", false).put("created_at", "2026-12-26 09:00:00")
                        )
                        .put(
                            JSONObject().put("id", 3).put("type", "service_ready")
                                .put("title", "Service ready JOB-0012")
                                .put("message", "Customer phone screen repair is ready. Balance due Rs. 1,500.00.")
                                .put("is_read", false).put("created_at", "2026-12-26 08:15:00")
                        )
                        .put(
                            JSONObject().put("id", 2).put("type", "daily_summary")
                                .put("title", "Daily summary 2026-12-25")
                                .put("message", "Sales 6 / Rs. 125,500.00, expenses Rs. 3,500.00, web orders waiting 1.")
                                .put("is_read", true).put("created_at", "2026-12-25 21:00:00")
                        )
                )
            route == "settings/invoice" -> JSONObject()
                .put("can_edit", true)
                .put(
                    "invoice_settings", JSONObject()
                        .put("show_logo", true).put("logo_size", 140)
                        .put("store_name_font", 54).put("slogan_font", 32)
                        .put("item_font", 36).put("total_font", 50)
                        .put("paper_size", "80mm")
                        .put("show_phone", true).put("show_email", true)
                        .put("show_address", true).put("show_qr", true)
                        .put("show_paid_stamp", true)
                        .put("footer", "Thank you for shopping with us!")
                )
                .put(
                    "store", JSONObject()
                        .put("store_name", "Anysoft")
                        .put("site_tagline", "Technologies")
                        .put("address", "Blue Water Complex, Mawanella")
                        .put("phone", "+94 75 456 7774")
                        .put("email", "anysoftgsm@gmail.com")
                )
            path == "dashboard" -> JSONObject()
                .put("today_sales", 125500.0).put("today_sales_orders", 6)
                .put("today_purchase", 48200.0).put("today_expenses", 3500.0)
                .put("month_expenses", 45200.0).put("total_products", 248)
                .put("total_customers", 132).put("total_suppliers", 18)
                .put("low_stock_count", 7).put("active_repairs", 3)
                .put("pending_commission", 8750.0)
                .put("sales_7days", JSONArray()
                    .put(JSONObject().put("date", "2026-12-21").put("total", 62000.0))
                    .put(JSONObject().put("date", "2026-12-22").put("total", 48000.0))
                    .put(JSONObject().put("date", "2026-12-23").put("total", 71000.0))
                    .put(JSONObject().put("date", "2026-12-24").put("total", 84000.0))
                    .put(JSONObject().put("date", "2026-12-25").put("total", 125500.0))
                    .put(JSONObject().put("date", "2026-12-26").put("total", 98000.0))
                    .put(JSONObject().put("date", "2026-12-27").put("total", 110000.0)))
                .put(
                    "recent_sales", JSONArray()
                        .put(
                            JSONObject().put("id", 1584).put("invoice_no", "INV-20261209-1584")
                                .put("customer_name", "Walking Customer")
                                .put("grand_total", 50000.0).put("status", "paid")
                                .put("created_at", "2026-12-09 07:12:00")
                        )
                        .put(
                            JSONObject().put("id", 1583).put("invoice_no", "INV-20261209-1583")
                                .put("customer_name", "Mohamed Rifkhan")
                                .put("grand_total", 39500.0).put("status", "paid")
                                .put("created_at", "2026-12-09 06:40:00")
                        )
                )
                .put(
                    "low_stock", JSONArray().put(
                        JSONObject().put("id", 3).put("name", "Razer DeathAdder V3 Pro")
                            .put("stock", 2).put("price", 51000.0)
                    )
                )
            path == "categories" || route == "categories" -> JSONArray()
                .put(JSONObject().put("id", 1).put("name", "Audio & Sound"))
                .put(JSONObject().put("id", 2).put("name", "Computer Components"))
                .put(JSONObject().put("id", 3).put("name", "Phones & Tablets"))
                .put(JSONObject().put("id", 4).put("name", "Accessories"))
            route == "brands" -> JSONArray()
                .put(JSONObject().put("id", 1).put("name", "Anker"))
                .put(JSONObject().put("id", 2).put("name", "JBL"))
            route == "units" -> JSONArray()
                .put(JSONObject().put("id", 1).put("name", "Piece"))
            route == "products/generate-sku" -> JSONObject().put("sku", "890123456789")
            route == "products/check-sku" -> JSONObject().put("exists", false)
            route == "products/quick" && method == "POST" -> JSONObject()
                .put("id", 99).put("name", "USB-C Cable 1m Braided")
                .put("sku", "890123456789").put("price", 850.0).put("stock", 1)
                .put("show_on_web", false).put("variant_id", 990)
                .put(
                    "variants", JSONArray().put(
                        JSONObject()
                            .put("id", 990).put("variant_name", "Default")
                            .put("sku", "890123456789").put("price", 850.0)
                            .put("stock", 1)
                    )
                )
            route.startsWith("quotations/") -> JSONObject()
                .put("id", 1).put("quotation_no", "QT-202612-0001")
                .put("customer_name", "Walk-in Customer")
                .put("status", "draft")
                .put("created_at", "2026-12-30 04:00:00")
                .put("subtotal", 118500.0).put("discount", 0.0)
                .put("tax_amount", 0.0).put("grand_total", 118500.0)
                .put("total", 118500.0)
                .put(
                    "items", JSONArray().put(
                        JSONObject().put("id", 1).put("variant_id", 1)
                            .put("product_name", "Sample Phone")
                            .put("variant_name", "Default").put("sku", "SAMPLE")
                            .put("quantity", 1).put("qty", 1)
                            .put("unit_price", 118500.0).put("discount", 0.0)
                            .put("total_price", 118500.0)
                    )
                )
            route == "pos/repair-jobs" && method == "GET" -> JSONObject().put(
                "jobs", JSONArray()
                    .put(
                        JSONObject()
                            .put("id", 142).put("job_no", "JOB-2026-0142")
                            .put("customer_name", "Mohamed Rifkhan")
                            .put("customer_phone", "077 545 3144")
                            .put("device_brand", "Samsung")
                            .put("device_model", "Galaxy A15")
                            .put(
                                "problem_description",
                                "Display broken, touch not working"
                            )
                            .put("status", "ready")
                            .put("estimated_cost", 18500.0)
                            .put("final_cost", 18500.0)
                            .put("advance_paid", 12000.0)
                            .put("total", 18500.0).put("balance", 6500.0)
                    )
                    .put(
                        JSONObject()
                            .put("id", 143).put("job_no", "JOB-2026-0143")
                            .put("customer_name", "Nimal Perera")
                            .put("customer_phone", "071 234 5678")
                            .put("device_brand", "Apple")
                            .put("device_model", "iPhone 12")
                            .put(
                                "problem_description",
                                "Battery draining fast, replace battery"
                            )
                            .put("status", "in_progress")
                            .put("estimated_cost", 14500.0)
                            .put("advance_paid", 5000.0)
                            .put("total", 14500.0).put("balance", 9500.0)
                    )
                    .put(
                        JSONObject()
                            .put("id", 144).put("job_no", "JOB-2026-0144")
                            .put("customer_name", "Saman Kumara")
                            .put("customer_phone", "076 987 6543")
                            .put("device_brand", "Xiaomi")
                            .put("device_model", "Redmi Note 13")
                            .put(
                                "problem_description",
                                "Charging port loose, not charging"
                            )
                            .put("status", "delivered")
                            .put("estimated_cost", 4500.0)
                            .put("advance_paid", 0.0)
                            .put("total", 4500.0).put("balance", 4500.0)
                    )
            )
            route == "pos/repair-jobs" && method == "POST" -> JSONObject().put(
                "job", JSONObject()
                    .put("id", 501).put("job_no", "JOB-2026-0501")
                    .put("customer_name", "Mohamed Rifkhan")
                    .put("customer_phone", "077 545 3144")
                    .put("device_brand", "Samsung")
                    .put("device_model", "Galaxy A15")
                    .put(
                        "problem_description",
                        "Display broken, touch not working"
                    )
                    .put("status", "received")
                    .put("estimated_cost", 18500.0)
                    .put("advance_paid", 5000.0)
                    .put("total", 18500.0).put("balance", 13500.0)
            )
            route == "pos/config" -> JSONObject()
                .put("tax_enabled", false).put("tax_name", "VAT").put("tax_percent", 0)
            route == "pos/salesmen" -> JSONArray()
                .put(JSONObject().put("id", 1).put("username", "admin"))
            route == "pos/batches" -> {
                val variantId = path.substringAfter("variant_id=", "")
                    .substringBefore("&").toIntOrNull() ?: 0
                if (variantId == 10) JSONObject().put(
                    "batches", JSONArray()
                        .put(
                            JSONObject()
                                .put("id", 101).put("batch_no", "B-2026-001")
                                .put("mfg_date", "2025-11-02")
                                .put("expiry_date", "2027-11-30")
                                .put("purchase_date", "2026-12-01")
                                .put("remaining_qty", 2)
                                .put("cost_price", 37200.0)
                                .put("selling_price", 46500.0)
                        )
                        .put(
                            JSONObject()
                                .put("id", 102).put("batch_no", "B-2026-002")
                                .put("mfg_date", "2026-01-15")
                                .put("expiry_date", "2028-01-31")
                                .put("purchase_date", "2026-12-10")
                                .put("remaining_qty", 25)
                                .put("cost_price", 38100.0)
                                .put("selling_price", 47500.0)
                        )
                ) else JSONObject().put("batches", JSONArray())
            }
            route == "pos/drafts" -> JSONArray()
                .put(JSONObject().put("id", 1).put("hold_ref", "HOLD-001").put("grand_total", 1500.0))
                .put(JSONObject().put("id", 2).put("hold_ref", "HOLD-002").put("grand_total", 2500.0))
            route == "expenses/categories" -> JSONArray()
                .put(JSONObject().put("id", 10).put("account_code", "5000")
                    .put("name", "Expenses").put("parent_id", JSONObject.NULL)
                    .put("child_count", 2).put("expense_count", 0).put("total_amount", 0.0))
                .put(JSONObject().put("id", 11).put("account_code", "5100")
                    .put("name", "Cost of Goods Sold (COGS)").put("parent_id", 10)
                    .put("parent_name", "Expenses").put("child_count", 1)
                    .put("expense_count", 3).put("total_amount", 255000.0))
                .put(JSONObject().put("id", 14).put("account_code", "5110")
                    .put("name", "Cost of Goods Sold (Core Inventory)").put("parent_id", 11)
                    .put("parent_name", "Cost of Goods Sold (COGS)")
                    .put("expense_count", 2).put("total_amount", 120000.0))
                .put(JSONObject().put("id", 12).put("account_code", "5200")
                    .put("name", "Operating Expenses (OPEX)").put("parent_id", 10)
                    .put("parent_name", "Expenses").put("child_count", 1)
                    .put("expense_count", 5).put("total_amount", 96250.0))
                .put(JSONObject().put("id", 13).put("account_code", "5210")
                    .put("name", "Electricity & Utility Bills").put("parent_id", 12)
                    .put("parent_name", "Operating Expenses (OPEX)")
                    .put("expense_count", 8).put("total_amount", 41200.0))
            route == "expenses" -> JSONObject()
                .put("items", JSONArray()
                    .put(JSONObject().put("id", 3).put("voucher_no", "EXP-20261224-1024")
                        .put("expense_date", "2026-12-24").put("category_id", 11)
                        .put("category_name", "Shop Rent & Lease Expense")
                        .put("amount", 85000.0).put("payment_method", "bank")
                        .put("bank_name", "HNB").put("payee_name", "Blue Water Complex"))
                    .put(JSONObject().put("id", 2).put("voucher_no", "EXP-20261223-1018")
                        .put("expense_date", "2026-12-23").put("category_id", 12)
                        .put("category_name", "Electricity & Utility Bills")
                        .put("amount", 38500.0).put("payment_method", "cash")
                        .put("payee_name", "Ceylon Electricity Board"))
                    .put(JSONObject().put("id", 1).put("voucher_no", "EXP-20261222-1009")
                        .put("expense_date", "2026-12-22").put("category_id", 13)
                        .put("category_name", "Freight & Transport Logistics")
                        .put("amount", 7400.0).put("payment_method", "cheque")
                        .put("bank_name", "Commercial Bank").put("cheque_no", "884120")
                        .put("payee_name", "City Delivery Service")))
                .put("total", 3).put("total_amount", 130900.0)
                .put("cash_total", 38500.0).put("bank_total", 92400.0)
            route == "reports/warehouse-stock" -> JSONObject()
                .put("warehouses", JSONArray()
                    .put(JSONObject().put("id", 1).put("name", "Main Warehouse Mawanella")
                        .put("is_default", true).put("is_active", true)
                        .put("stock_qty", 1240).put("item_count", 86).put("stock_value", 2450000.0))
                    .put(JSONObject().put("id", 2).put("name", "Branch Store Kegalle")
                        .put("is_default", false).put("is_active", true)
                        .put("stock_qty", 320).put("item_count", 24).put("stock_value", 640000.0)))
                .put("unassigned_qty", 45).put("unassigned_value", 90000.0)
                .put("total_stock_qty", 1605).put("assigned_qty", 1560)
            route == "warehouses" -> JSONArray()
                .put(JSONObject().put("id", 1).put("name", "Main Warehouse Mawanella")
                    .put("code", "MAIN").put("address", "Blue Water Complex, Mawanella")
                    .put("is_default", true).put("is_active", true)
                    .put("stock_qty", 1240).put("item_count", 86).put("stock_value", 2450000.0))
                .put(JSONObject().put("id", 2).put("name", "Branch Store Kegalle")
                    .put("code", "BR-KGL").put("address", "Kandy Road, Kegalle")
                    .put("is_default", false).put("is_active", true)
                    .put("stock_qty", 320).put("item_count", 24).put("stock_value", 640000.0))
            route.startsWith("warehouses/") && route.endsWith("/stock") -> JSONObject()
                .put("items", JSONArray()
                    .put(JSONObject().put("variant_id", 10).put("product_id", 1)
                        .put("product_name", "Copper Wire Roll 100m").put("variant_name", "Standard")
                        .put("sku", "WIRE-100M").put("qty", 40).put("total_stock", 50)
                        .put("assigned_total", 50).put("unassigned", 0)
                        .put("cost_price", 100.0).put("value", 4000.0))
                    .put(JSONObject().put("variant_id", 30).put("product_id", 3)
                        .put("product_name", "LED Table Lamp with USB Charging Port")
                        .put("variant_name", "Warm White").put("sku", "LAMP-LED-WW")
                        .put("qty", 15).put("total_stock", 15)
                        .put("assigned_total", 15).put("unassigned", 0)
                        .put("cost_price", 298.0).put("value", 4470.0)))
                .put("total", 2)
            route == "stock-transfers" -> JSONObject()
                .put("items", JSONArray()
                    .put(JSONObject().put("id", 1).put("transfer_no", "TRF-20261227-0001")
                        .put("from_warehouse_name", "Main Warehouse Mawanella")
                        .put("to_warehouse_name", "Branch Store Kegalle")
                        .put("transfer_date", "2026-12-27").put("status", "completed")
                        .put("total_qty", 10)
                        .put("items", JSONArray().put(JSONObject()
                            .put("product_name", "Copper Wire Roll 100m").put("qty", 10)))))
                .put("total", 1)
            route == "boms" -> JSONObject()
                .put("items", JSONArray()
                    .put(JSONObject().put("id", 1).put("name", "LED Lamp Production Recipe")
                        .put("finished_variant_id", 30).put("finished_product_id", 3)
                        .put("finished_product_name", "LED Table Lamp with USB Charging Port")
                        .put("finished_variant_name", "Warm White").put("finished_sku", "LAMP-LED-WW")
                        .put("output_qty", 1.0).put("is_active", true)
                        .put("component_count", 3).put("estimated_cost", 320.0)
                        .put("estimated_unit_cost", 320.0)
                        .put("items", JSONArray()
                            .put(JSONObject().put("variant_id", 10).put("product_id", 1)
                                .put("product_name", "Copper Wire Roll 100m")
                                .put("variant_name", "Standard").put("sku", "WIRE-100M")
                                .put("qty", 2.0).put("unit", "m").put("wastage_pct", 10.0)
                                .put("cost_price", 100.0))
                            .put(JSONObject().put("variant_id", 20).put("product_id", 2)
                                .put("product_name", "Plastic Lamp Case")
                                .put("variant_name", "Standard").put("sku", "CASE-1")
                                .put("qty", 1.0).put("unit", "pcs").put("wastage_pct", 0.0)
                                .put("cost_price", 60.0))
                            .put(JSONObject().put("variant_id", 40).put("product_id", 4)
                                .put("product_name", "Screw Pack M3")
                                .put("variant_name", "Standard").put("sku", "SCR-M3")
                                .put("qty", 4.0).put("unit", "pcs").put("wastage_pct", 0.0)
                                .put("cost_price", 10.0)))))
                .put("total", 1)
            route == "production-orders" -> JSONObject()
                .put("items", JSONArray()
                    .put(JSONObject().put("id", 1).put("order_no", "PRD-20261227-0001")
                        .put("bom_name", "LED Lamp Production Recipe")
                        .put("warehouse_name", "Main Warehouse Mawanella")
                        .put("finished_product_name", "LED Table Lamp with USB Charging Port")
                        .put("qty", 10).put("production_date", "2026-12-27")
                        .put("status", "completed").put("total_cost", 2980.0)
                        .put("unit_cost", 298.0)
                        .put("items", JSONArray()))
                    .put(JSONObject().put("id", 2).put("order_no", "PRD-20261227-0002")
                        .put("bom_name", "LED Lamp Production Recipe")
                        .put("warehouse_name", "Main Warehouse Mawanella")
                        .put("finished_product_name", "LED Table Lamp with USB Charging Port")
                        .put("qty", 25).put("production_date", "2026-12-27")
                        .put("status", "draft").put("total_cost", 0.0).put("unit_cost", 0.0)
                        .put("items", JSONArray())))
                .put("total", 2)
            route == "banks" -> JSONArray()
                .put(JSONObject().put("id", 1).put("name", "HNB"))
                .put(JSONObject().put("id", 2).put("name", "Commercial Bank"))
            path.startsWith("products?") -> JSONObject()
                .put("items", JSONArray(products())).put("total", products().size)
            path.startsWith("products/") ->
                productDetail(path.removePrefix("products/").toIntOrNull() ?: 1)
            route == "suppliers/1" -> JSONObject()
                .put("id", 1).put("name", "Anker Distribution Lanka")
                .put("phone", "077 123 4567").put("opening_balance", 0.0)
                .put("due", 1177925.0)
                .put("ledger", JSONArray()
                    .put(JSONObject().put("date", "2026-12-20 10:00:00")
                        .put("type", "purchase").put("ref", "PO-20261220-000123")
                        .put("purchase_id", 1).put("debit", 0.0)
                        .put("credit", 1177925.0).put("balance", 1177925.0)))
            path.startsWith("reports/sales") -> JSONObject()
                .put("total", 1177925.0).put("orders", 42).put("avg_order", 28045.83)
                .put("by_day", JSONArray()
                    .put(JSONObject().put("date", "2026-12-22").put("total", 320000.0))
                    .put(JSONObject().put("date", "2026-12-23").put("total", 457925.0))
                    .put(JSONObject().put("date", "2026-12-24").put("total", 400000.0)))
                .put("by_source", JSONArray()
                    .put(JSONObject().put("source", "pos").put("orders", 40).put("total", 1100000.0))
                    .put(JSONObject().put("source", "web").put("orders", 2).put("total", 77925.0)))
                .put("top_products", JSONArray()
                    .put(JSONObject().put("name", "Anker 737 Power Bank").put("qty", 10).put("total", 465000.0)))
            path.startsWith("sales?") || path == "sales" -> JSONObject()
                .put("items", JSONArray()
                    .put(JSONObject().put("id", 1584).put("invoice_no", "INV-20261209-1584")
                        .put("customer_name", "Walking Customer")
                        .put("created_at", "2026-12-09 07:12:00").put("item_count", 2)
                        .put("grand_total", 52000.0).put("due", 0.0).put("status", "paid"))
                    .put(JSONObject().put("id", 1583).put("invoice_no", "INV-20261209-1583")
                        .put("customer_name", "Mohamed Rifkhan")
                        .put("created_at", "2026-12-09 06:40:00").put("item_count", 1)
                        .put("grand_total", 39500.0).put("due", 12500.0).put("status", "partial")))
                .put("total", 2)
            path.startsWith("sales/") -> saleDetail()
            path.startsWith("purchases/") -> purchaseDetail()
            path.startsWith("customers") -> JSONObject()
                .put(
                    "items", JSONArray()
                        .put(
                            JSONObject().put("id", 1).put("name", "Mohamed Rifkhan")
                                .put("phone", "077 545 3144").put("address", "Mawanella")
                                .put("due", 12500.0).put("total_invoiced", 98500.0)
                                .put("total_paid", 86000.0)
                        )
                        .put(
                            JSONObject().put("id", 2).put("name", "Nimal Perera")
                                .put("phone", "071 234 5678").put("address", "Kegalle")
                                .put("due", 0.0).put("total_invoiced", 45000.0)
                                .put("total_paid", 45000.0)
                        )
                        .put(
                            JSONObject().put("id", 3).put("name", "Saman Kumara")
                                .put("phone", "076 987 6543").put("address", "Mawanella")
                                .put("due", 3200.0).put("total_invoiced", 3200.0)
                                .put("total_paid", 0.0)
                        )
                )
                .put("total", 3)
            else -> JSONObject()
        }
    }
}
