@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private enum class PosStage { PRODUCTS, CART, PAYMENT, SUCCESS }

/** One split-payment row. method: 1 cash, 2 card, 3 bank, 4 cheque, 6 credit. */
data class PaymentRow(
    val id: Long,
    val method: Int = 1,
    val amount: String = "",
    val bankId: Int? = null,
    val chequeNo: String = "",
    val chequeDate: String = ""
)

val PAYMENT_METHODS = listOf(
    1 to "Cash",
    2 to "Card",
    3 to "Bank Transfer",
    4 to "Cheque",
    6 to "Credit"
)

fun paymentMethodLabel(method: Int): String =
    PAYMENT_METHODS.firstOrNull { it.first == method }?.second ?: "Method $method"

fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

@Composable
fun PosScreen() {
    var stage by remember { mutableStateOf(PosStage.PRODUCTS) }
    var products by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var categories by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var showOptions by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    val cart = remember { mutableStateListOf<CartItem>() }
    var customerId by remember { mutableStateOf<Int?>(null) }
    var customerName by remember { mutableStateOf("Walk-in Customer") }
    var customerPhone by remember { mutableStateOf<String?>(null) }
    var walkingName by remember { mutableStateOf("") }
    var walkingPhone by remember { mutableStateOf("") }
    var walkingEmail by remember { mutableStateOf("") }
    var showCustomerPicker by remember { mutableStateOf(false) }
    // POS config / salesman / sale date / tax (API 2.4)
    var posConfig by remember { mutableStateOf<JSONObject?>(null) }
    var applyTax by remember { mutableStateOf(false) }
    var salesmen by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var salesmanId by remember { mutableStateOf<Int?>(Prefs.user()?.i("id")?.takeIf { it > 0 }) }
    var saleDate by remember { mutableStateOf(todayIso()) }
    // Hold / draft bills
    var heldCount by remember { mutableStateOf(0) }
    var showHeld by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    var serialPickerIndex by remember { mutableStateOf<Int?>(null) }
    var orderDiscount by remember { mutableStateOf("") }
    var billDiscountType by remember { mutableStateOf("amount") }
    var note by remember { mutableStateOf("") }
    var pickerProduct by remember { mutableStateOf<JSONObject?>(null) }
    var pickerVariants by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var addingId by remember { mutableStateOf<Int?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    val payments = remember {
        mutableStateListOf(PaymentRow(id = 1L, method = 1, chequeDate = todayIso()))
    }
    var nextPaymentId by remember { mutableStateOf(2L) }
    var confirmDue by remember { mutableStateOf(false) }
    var checkoutLoading by remember { mutableStateOf(false) }
    var checkoutError by remember { mutableStateOf<String?>(null) }
    var idempotencyKey by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var success by remember { mutableStateOf<JSONObject?>(null) }
    var lastReceipt by remember { mutableStateOf<Receipt?>(null) }
    var printing by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val subtotal = cart.sumOf { it.grossTotal }
    val itemDiscounts = cart.sumOf { it.discountAmount }
    val afterItemDiscounts = (subtotal - itemDiscounts).coerceAtLeast(0.0)
    val orderDisc = discountAmountFor(afterItemDiscounts, billDiscountType, parseAmount(orderDiscount))
    // Tax per pos/config (web formula: % on subtotal - discounts, added on
    // top). The toggle defaults to the store tax setting; checkout sends
    // apply_tax so the server computes the same amount.
    val taxEnabledInConfig = posConfig?.b("tax_enabled") == true
    val taxPercent = posConfig?.d("tax_percentage") ?: 0.0
    val taxName = posConfig?.s("tax_name") ?: "Tax"
    val taxableBase = (afterItemDiscounts - orderDisc).coerceAtLeast(0.0)
    val taxAmount = if (applyTax && taxEnabledInConfig) taxableBase * taxPercent / 100.0 else 0.0
    val total = taxableBase + taxAmount
    val paidTotal = payments.filter { it.method != 6 }.sumOf { parseAmount(it.amount) }
    val creditTotal = payments.filter { it.method == 6 }.sumOf { parseAmount(it.amount) }
    val remaining = (total - paidTotal - creditTotal).coerceAtLeast(0.0)
    val changeDue = (paidTotal - (total - creditTotal)).coerceAtLeast(0.0)

    fun showMsg(msg: String, isError: Boolean) {
        message = msg
        messageIsError = isError
    }

    val printAction = rememberPrintAction(
        onStatus = { msg, isErr -> showMsg(msg, isErr) },
        onBusyChanged = { printing = it }
    )

    suspend fun loadProducts() {
        if (products.isEmpty()) loading = true
        error = null
        try {
            val q = StringBuilder("products?page=1&per_page=60")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            categoryId?.let { q.append("&category_id=$it") }
            val data = Api.get(q.toString())
            products = jsonListOf(data).ifEmpty { (data as? JSONObject)?.arr("items") ?: emptyList() }
        } catch (e: Exception) {
            error = e.message ?: "Failed to load products."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(search, categoryId) {
        delay(350)
        loadProducts()
    }
    suspend fun refreshHeldCount() {
        try {
            heldCount = jsonListOf(Api.getRoute("pos/drafts")).size
        } catch (e: Exception) {
            // older server without drafts: hide the count
        }
    }

    LaunchedEffect(Unit) {
        try {
            val cats = Api.get("categories")
            categories = when (cats) {
                is JSONArray -> cats.objects()
                is JSONObject -> cats.arr("items")
                else -> emptyList()
            }
        } catch (e: Exception) {
            // category chips are optional
        }
        banks = loadBanks()
        try {
            val cfg = objOf(Api.getRoute("pos/config"))
            posConfig = cfg
            applyTax = cfg.b("tax_enabled")
        } catch (e: Exception) {
            // older server: no tax toggle
        }
        try {
            salesmen = jsonListOf(Api.getRoute("pos/salesmen")).mapNotNull { u ->
                val id = u.i("id")
                if (id > 0) id to (u.s("username") ?: u.s("name") ?: "User $id") else null
            }
            if (salesmanId == null) salesmanId = salesmen.firstOrNull()?.first
        } catch (e: Exception) {
            // salesman picker stays hidden
        }
        refreshHeldCount()
    }

    fun addProduct(product: JSONObject) {
        val pid = product.i("id")
        if (pid <= 0 || addingId != null) return
        addingId = pid
        scope.launch {
            try {
                val detail = objOf(Api.get("products/$pid"), "product")
                val variants = detail.arr("variants")
                when {
                    variants.isEmpty() -> {
                        cart.addCartItem(cartItemFrom(detail, null))
                        showMsg("Added ${detail.s("name") ?: "product"}", false)
                    }
                    variants.size == 1 -> {
                        cart.addCartItem(cartItemFrom(detail, variants[0]))
                        showMsg("Added ${detail.s("name") ?: "product"}", false)
                    }
                    else -> {
                        pickerProduct = detail
                        pickerVariants = variants
                    }
                }
            } catch (e: Exception) {
                // Fall back to list data so POS still works if detail fails.
                cart.addCartItem(cartItemFrom(product, null))
                showMsg("Added ${product.s("name") ?: "product"} (variant not loaded)", true)
            } finally {
                addingId = null
            }
        }
    }

    val scanBarcode = rememberBarcodeScanner(
        onResult = { code ->
            scanning = true
            scope.launch {
                try {
                    val data = objOf(Api.getRoute("barcode/lookup&code=" + enc(code)))
                    val product = data.optJSONObject("product")
                    val variant = data.optJSONObject("variant")
                    if (product == null) {
                        showMsg("No product found for barcode $code", true)
                    } else {
                        // Scanned IMEI: sell exactly that unit; refuse units
                        // that are not AVAILABLE or already in the cart.
                        val matched = variant?.optJSONObject("matched_serial")
                        val matchedText = matched?.s("imei_serial") ?: matched?.s("serial")
                        val matchedStatus = matched?.s("status") ?: variant?.s("serial_status")
                        when {
                            matchedText != null && matchedStatus != null &&
                                !matchedStatus.equals("AVAILABLE", true) ->
                                showMsg(
                                    "Serial $matchedText is $matchedStatus and cannot be sold.",
                                    true
                                )
                            matchedText != null && cart.any { item ->
                                item.serials.any { it.equals(matchedText, true) }
                            } -> showMsg("Serial $matchedText is already in the cart.", true)
                            else -> {
                                cart.addCartItem(cartItemFrom(product, variant))
                                showMsg(
                                    if (matchedText != null) {
                                        "Added ${product.s("name") ?: code} (S/N $matchedText)"
                                    } else {
                                        "Added ${product.s("name") ?: code}"
                                    },
                                    false
                                )
                            }
                        }
                    }
                } catch (e: Exception) {
                    showMsg(e.message ?: "Barcode lookup failed for $code", true)
                } finally {
                    scanning = false
                }
            }
        },
        onError = { showMsg(it, true) }
    )

    fun newSale() {
        cart.clear()
        customerId = null
        customerName = "Walk-in Customer"
        customerPhone = null
        walkingName = ""
        walkingPhone = ""
        walkingEmail = ""
        saleDate = todayIso()
        applyTax = posConfig?.b("tax_enabled") == true
        orderDiscount = ""
        billDiscountType = "amount"
        note = ""
        payments.clear()
        payments.add(PaymentRow(id = nextPaymentId++, method = 1, chequeDate = todayIso()))
        confirmDue = false
        checkoutError = null
        success = null
        lastReceipt = null
        showPreview = false
        idempotencyKey = UUID.randomUUID().toString()
        stage = PosStage.PRODUCTS
    }

    fun checkout(confirmedDue: Boolean = false) {
        checkoutError = null
        if (cart.isEmpty()) {
            checkoutError = "Cart is empty."
            return
        }
        val activeRows = payments.filter { parseAmount(it.amount) > 0 }
        if (activeRows.isEmpty() && total > 0) {
            checkoutError = "Enter a payment amount."
            return
        }
        if (creditTotal > 0 && customerId == null) {
            checkoutError = "Credit is not allowed for walk-in customers. Go back and select a customer."
            return
        }
        val missingBank = activeRows.firstOrNull {
            it.method in listOf(2, 3, 4) && banks.isNotEmpty() && it.bankId == null
        }
        if (missingBank != null) {
            checkoutError = "Select the bank account for the ${paymentMethodLabel(missingBank.method)} payment."
            return
        }
        if (remaining > 0.005) {
            if (customerId == null) {
                checkoutError = "Remaining ${rs(remaining)} cannot be due for a walk-in customer. " +
                    "Collect the full amount or select a customer for credit."
                return
            }
            if (!confirmedDue) {
                // Warn before leaving a due balance (with or without a credit row).
                confirmDue = true
                return
            }
        }
        val itemsJson = JSONArray()
        cart.forEach { item ->
            val o = JSONObject()
                .put("product_id", item.productId)
                .put("qty", item.qty)
                .put("unit_price", item.unitPrice)
                .put("discount", item.discountAmount)
                .put("discount_type", item.discountType)
                .put("discount_value", item.discountValue)
            if (item.variantId != null) o.put("variant_id", item.variantId)
            else o.put("variant_id", JSONObject.NULL)
            if (item.serialIds.isNotEmpty()) {
                o.put("serial_ids", JSONArray(item.serialIds))
            }
            if (item.serials.isNotEmpty()) {
                o.put("serials", JSONArray(item.serials))
            }
            itemsJson.put(o)
        }
        val paymentsJson = JSONArray()
        activeRows.forEach { row ->
            val o = JSONObject()
                .put("method", row.method)
                .put("amount", parseAmount(row.amount))
            if (row.method in listOf(2, 3, 4)) {
                if (row.bankId != null) o.put("bank_account_id", row.bankId)
                else o.put("bank_account_id", JSONObject.NULL)
            }
            if (row.method == 4) {
                o.put("cheque_no", row.chequeNo.trim())
                o.put("cheque_date", row.chequeDate.ifBlank { todayIso() })
            }
            paymentsJson.put(o)
        }
        val body = JSONObject()
            .put("idempotency_key", idempotencyKey)
            .put("items", itemsJson)
            .put("discount", orderDisc)
            .put("discount_type", billDiscountType)
            .put("discount_value", parseAmount(orderDiscount))
            .put("payments", paymentsJson)
        if (customerId != null) body.put("customer_id", customerId)
        else {
            body.put("customer_id", JSONObject.NULL)
            if (walkingName.isNotBlank()) body.put("walking_name", walkingName.trim())
            if (walkingPhone.isNotBlank()) body.put("walking_phone", walkingPhone.trim())
            if (walkingEmail.isNotBlank()) body.put("walking_email", walkingEmail.trim())
        }
        if (applyTax && taxEnabledInConfig) body.put("apply_tax", true)
        else body.put("tax_amount", 0)
        if (salesmanId != null) body.put("salesman_id", salesmanId)
        if (saleDate.isNotBlank()) body.put("sale_date", saleDate)
        if (note.isNotBlank()) body.put("note", note.trim())

        val cartSnapshot = cart.toList()
        val totalSnapshot = total
        val customerSnapshot = customerName
        val subtotalSnapshot = subtotal
        val discountSnapshot = itemDiscounts + orderDisc
        val paidSnapshot = paidTotal
        val dueSnapshot = (remaining + creditTotal).coerceAtLeast(0.0)
        val changeSnapshot = changeDue
        val paymentsSnapshot = activeRows.map { row ->
            ReceiptPayment(
                method = row.method.toString(),
                methodName = paymentMethodLabel(row.method),
                amount = parseAmount(row.amount),
                bankName = banks.firstOrNull { it.first == row.bankId }?.second,
                chequeNo = row.chequeNo.trim().takeIf { it.isNotBlank() }
            )
        }
        checkoutLoading = true
        scope.launch {
            try {
                val raw = Api.postRoute("pos/checkout", body)
                val resp = objOf(raw, "invoice", "sale")
                // Contract fields may sit beside a nested invoice object.
                if (raw is JSONObject && raw !== resp) {
                    listOf(
                        "store", "customer", "salesman", "items", "payments",
                        "invoice_no", "created_at", "subtotal", "discount",
                        "tax_amount", "grand_total", "paid_amount",
                        "balance_due", "change_amount", "payment_method_name"
                    ).forEach { key ->
                        if (!resp.has(key) && raw.has(key)) resp.put(key, raw.opt(key))
                    }
                }
                success = resp
                val now = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(Date())
                lastReceipt = receiptFromInvoiceJson(
                    resp,
                    fallbackItems = cartSnapshot.map {
                        ReceiptItem(
                            name = it.productName,
                            qty = it.qty,
                            unitPrice = it.unitPrice,
                            total = it.lineTotal,
                            variantName = it.variantName,
                            sku = it.sku
                        )
                    },
                    fallbackCustomerName = customerSnapshot,
                    fallbackDateText = now,
                    fallbackPayments = paymentsSnapshot,
                    fallbackSubtotal = subtotalSnapshot,
                    fallbackDiscount = discountSnapshot,
                    fallbackTotal = totalSnapshot,
                    fallbackPaid = paidSnapshot,
                    fallbackDue = dueSnapshot,
                    fallbackChange = changeSnapshot
                )
                cart.clear()
                payments.clear()
                payments.add(PaymentRow(id = nextPaymentId++, method = 1, chequeDate = todayIso()))
                orderDiscount = ""
                billDiscountType = "amount"
                note = ""
                walkingName = ""
                walkingPhone = ""
                walkingEmail = ""
                saleDate = todayIso()
                idempotencyKey = UUID.randomUUID().toString()
                stage = PosStage.SUCCESS
            } catch (e: Exception) {
                // Keep the same idempotency key so a retry cannot double-charge.
                checkoutError = e.message ?: "Checkout failed. Please try again."
            } finally {
                checkoutLoading = false
            }
        }
    }

    fun holdBill() {
        if (cart.isEmpty() || holding) return
        holding = true
        scope.launch {
            try {
                val itemsJson = JSONArray()
                cart.forEach { item ->
                    val o = JSONObject()
                        .put("variant_id", item.variantId ?: JSONObject.NULL)
                        .put("qty", item.qty)
                        .put("unit_price", item.unitPrice)
                        .put("discount_type", item.discountType)
                        .put("discount_value", item.discountValue)
                    if (item.serialIds.isNotEmpty()) o.put("serial_ids", JSONArray(item.serialIds))
                    if (item.serials.isNotEmpty()) o.put("serials", JSONArray(item.serials))
                    itemsJson.put(o)
                }
                val body = JSONObject()
                    .put("items", itemsJson)
                    .put("discount_type", billDiscountType)
                    .put("discount_value", parseAmount(orderDiscount))
                    .put("apply_tax", applyTax && taxEnabledInConfig)
                if (customerId != null) body.put("customer_id", customerId)
                else {
                    body.put("customer_id", JSONObject.NULL)
                    if (walkingName.isNotBlank()) body.put("walking_name", walkingName.trim())
                    if (walkingPhone.isNotBlank()) body.put("walking_phone", walkingPhone.trim())
                    if (walkingEmail.isNotBlank()) body.put("walking_email", walkingEmail.trim())
                }
                if (salesmanId != null) body.put("salesman_id", salesmanId)
                if (saleDate.isNotBlank()) body.put("sale_date", saleDate)
                if (note.isNotBlank()) body.put("note", note.trim())
                val resp = objOf(Api.postRoute("pos/drafts", body), "draft")
                val ref = resp.s("hold_ref") ?: "held bill"
                cart.clear()
                customerId = null
                customerName = "Walk-in Customer"
                customerPhone = null
                walkingName = ""
                walkingPhone = ""
                walkingEmail = ""
                orderDiscount = ""
                billDiscountType = "amount"
                note = ""
                saleDate = todayIso()
                payments.clear()
                payments.add(PaymentRow(id = nextPaymentId++, method = 1, chequeDate = todayIso()))
                idempotencyKey = UUID.randomUUID().toString()
                refreshHeldCount()
                stage = PosStage.PRODUCTS
                showMsg("Bill held: $ref", false)
            } catch (e: Exception) {
                showMsg(e.message ?: "Could not hold this bill.", true)
            } finally {
                holding = false
            }
        }
    }

    fun resumeDraft(draft: JSONObject) {
        cart.clear()
        draft.arr("items").forEach { li ->
            cart.add(
                CartItem(
                    productId = li.i("product_id"),
                    variantId = li.i("variant_id").takeIf { it > 0 },
                    productName = li.s("product_name") ?: li.s("name") ?: "-",
                    variantName = li.s("variant_name"),
                    sku = li.s("sku"),
                    qty = li.d("qty").takeIf { it > 0 } ?: li.d("quantity").takeIf { it > 0 } ?: 1.0,
                    unitPrice = li.d("unit_price").takeIf { it > 0 } ?: li.d("price"),
                    discountType = li.s("discount_type") ?: "amount",
                    discountValue = li.d("discount_value"),
                    serialIds = li.intArr("serial_ids"),
                    serials = li.strArr("serials")
                )
            )
        }
        customerId = draft.i("customer_id").takeIf { it > 0 }
        customerName = draft.s("customer_name")
            ?: if (customerId != null) "Customer" else "Walk-in Customer"
        customerPhone = null
        walkingName = draft.s("walking_name") ?: ""
        walkingPhone = draft.s("walking_phone") ?: ""
        walkingEmail = draft.s("walking_email") ?: ""
        billDiscountType = draft.s("discount_type") ?: "amount"
        orderDiscount = fmtInput(draft.d("discount_value"))
        if (draft.has("apply_tax")) applyTax = draft.b("apply_tax") && taxEnabledInConfig
        draft.i("salesman_id").takeIf { it > 0 }?.let { salesmanId = it }
        saleDate = draft.s("sale_date")?.take(10)?.ifBlank { todayIso() } ?: todayIso()
        note = draft.s("note") ?: ""
        payments.clear()
        payments.add(PaymentRow(id = nextPaymentId++, method = 1, chequeDate = todayIso()))
        idempotencyKey = UUID.randomUUID().toString()
        checkoutError = null
        showHeld = false
        stage = PosStage.PRODUCTS
        showMsg("Resumed ${draft.s("hold_ref") ?: "held bill"}", false)
        scope.launch { refreshHeldCount() }
    }

    BackHandler(enabled = stage != PosStage.PRODUCTS) {
        stage = when (stage) {
            PosStage.CART -> PosStage.PRODUCTS
            PosStage.PAYMENT -> PosStage.PRODUCTS
            PosStage.SUCCESS -> PosStage.PRODUCTS
            PosStage.PRODUCTS, PosStage.CART -> Column(Modifier.fillMaxSize()) {
            // Header (design: POS / New Sale + customer chip + Hold)
            Column(
                Modifier.fillMaxWidth().background(Blue)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(42.dp).background(BlueLight, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = Blue, modifier = Modifier.size(23.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("POS", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, maxLines = 1, softWrap = false)
                        Text("New Sale", color = BlueLight, fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                    Spacer(Modifier.width(10.dp))
                    Row(
                        Modifier.weight(1f).height(46.dp)
                            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(23.dp))
                            .clickable { showCustomerPicker = true }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            customerName, color = Color.White, fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.ExpandMore, contentDescription = "Change customer", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { holdBill() },
                        enabled = cart.isNotEmpty() && !holding,
                        shape = RoundedCornerShape(23.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(46.dp)
                    ) {
                        if (holding) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Hold", fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SearchField(search, { search = it }, "Search product, SKU, barcode")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { scanBarcode() },
                        enabled = !scanning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BlueDark),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        modifier = Modifier.size(56.dp)
                    ) {
                        if (scanning) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan barcode", modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }
            if (categories.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = categoryId == null,
                        onClick = { categoryId = null },
                        label = { Text("All", maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Blue, selectedLabelColor = Color.White,
                            containerColor = Color.White
                        )
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = categoryId == cat.i("id"),
                            onClick = { categoryId = cat.i("id") },
                            label = { Text(cat.s("name") ?: "-", maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Blue, selectedLabelColor = Color.White,
                                containerColor = Color.White
                            )
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showHeld = true },
                        label = {
                            Text(
                                if (heldCount > 0) "Held bills ($heldCount)" else "Held bills",
                                maxLines = 1, softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(containerColor = Color.White)
                    )
                }
            } else {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    TextButton(onClick = { showHeld = true }) {
                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (heldCount > 0) "Held bills ($heldCount)" else "Held bills",
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false
                        )
                    }
                }
            }
            if (message != null) {
                Box(Modifier.padding(horizontal = 16.dp)) { MessageBanner(message, messageIsError) }
                Spacer(Modifier.height(6.dp))
            }
            // Product grid
            Box(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Refreshable(onRefresh = { loadProducts() }) {
                    when {
                        loading && products.isEmpty() -> LoadingBox()
                        error != null && products.isEmpty() ->
                            ErrorBox(error!!) { scope.launch { loadProducts() } }
                        products.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                            item { EmptyBox("No products found") }
                        }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 10.dp)
                        ) {
                            items(products.size) { idx ->
                                val p = products[idx]
                                val inCart = cart.filter { it.productId == p.i("id") }.sumOf { it.qty }
                                AppCard(onClick = { addProduct(p) }) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            NetworkImage(p.s("image_url"), 52.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                if (addingId == p.i("id")) {
                                                    CircularProgressIndicator(
                                                        color = Blue, modifier = Modifier.size(18.dp), strokeWidth = 2.dp
                                                    )
                                                } else {
                                                    Text(
                                                        "● In stock: ${qty(p.d("stock"))}",
                                                        color = if (p.d("stock") > 0) Green else Red,
                                                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1, softWrap = false
                                                    )
                                                }
                                                if (inCart > 0) {
                                                    Text(
                                                        "In cart: ${qty(inCart)}", color = Blue,
                                                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                                        maxLines = 1, softWrap = false
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(7.dp))
                                        Text(
                                            p.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                rs(p.d("price")), fontWeight = FontWeight.ExtraBold,
                                                color = Blue, fontSize = 15.sp, maxLines = 1, softWrap = false,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box(
                                                Modifier.size(27.dp).background(Blue, RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = "Add", tint = Color.White, modifier = Modifier.size(17.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Cart sheet — always visible (also after hold resume)
            Column(
                Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Cart", fontWeight = FontWeight.ExtraBold, color = Ink, fontSize = 18.sp, maxLines = 1, softWrap = false)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "(${qty(cart.sumOf { it.qty })} items)", color = Blue, fontSize = 14.sp,
                        maxLines = 1, softWrap = false, modifier = Modifier.weight(1f)
                    )
                    if (cart.isNotEmpty()) {
                        TextButton(onClick = { cart.clear() }) {
                            Text("Clear", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                    TextButton(onClick = { showOptions = !showOptions }) {
                        Text("Options", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        Icon(
                            if (showOptions) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null, modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (cart.isEmpty()) {
                    Text(
                        "Cart is empty — tap a product or scan a barcode.",
                        color = Grey, fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 168.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(cart.size) { idx ->
                            CartLine(
                                item = cart[idx],
                                compact = true,
                                onUpdate = { cart[idx] = it },
                                onRemove = { cart.removeAt(idx) },
                                onPickSerials = if (cart[idx].variantId != null) {
                                    { serialPickerIndex = idx }
                                } else null
                            )
                        }
                    }
                }
                if (showOptions) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Spacer(Modifier.height(4.dp))
                        if (customerId == null) {
                            Text("Walking customer (optional)", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.weight(1f)) { FormField("Name", walkingName, { walkingName = it }) }
                                Box(Modifier.weight(1f)) {
                                    FormField(
                                        "Phone", walkingPhone, { walkingPhone = it },
                                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (salesmen.isNotEmpty()) {
                                Box(Modifier.weight(1f)) {
                                    IdDropdown(
                                        "Salesman", salesmen, salesmanId,
                                        onSelect = { salesmanId = it }, allowNone = false
                                    )
                                }
                            }
                            Box(Modifier.weight(1f)) {
                                DateField("Sale date", saleDate, { saleDate = it })
                            }
                        }
                        if (taxEnabledInConfig) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("$taxName ${qty(taxPercent)}%", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
                                    Text("Add tax on top of the discounted total", color = Grey, fontSize = 12.sp)
                                }
                                Switch(checked = applyTax, onCheckedChange = { applyTax = it })
                            }
                        }
                        DiscountInput(
                            label = "Bill discount", type = billDiscountType, value = orderDiscount,
                            onTypeChange = { billDiscountType = it },
                            onValueChange = { orderDiscount = it }
                        )
                        FormField("Note", note, { note = it })
                        Spacer(Modifier.height(2.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                KeyValue("Subtotal", rs(subtotal))
                if (itemDiscounts > 0) KeyValue("Item discounts", "-${rs(itemDiscounts)}", Red)
                if (orderDisc > 0) KeyValue("Bill discount", "-${rs(orderDisc)}", Red)
                if (taxAmount > 0) KeyValue("$taxName ${qty(taxPercent)}%", "+${rs(taxAmount)}")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Grand Total", fontWeight = FontWeight.ExtraBold, color = Ink, fontSize = 17.sp, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
                    Text(rs(total), fontWeight = FontWeight.ExtraBold, color = Blue, fontSize = 18.sp, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (payments.all { parseAmount(it.amount) <= 0 }) {
                            payments.clear()
                            payments.add(
                                PaymentRow(
                                    id = nextPaymentId++, method = 1,
                                    amount = fmtInput(total), chequeDate = todayIso(),
                                    bankId = banks.firstOrNull()?.first
                                )
                            )
                        }
                        checkoutError = null
                        stage = PosStage.PAYMENT
                    },
                    enabled = cart.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Green)
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Payment  •  ${rs(total)}", fontWeight = FontWeight.Bold, fontSize = 16.sp,
                        maxLines = 1, softWrap = false
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        PosStage.PAYMENT -> PosStage.CART
            PosStage.SUCCESS -> PosStage.PRODUCTS
            PosStage.PRODUCTS -> PosStage.PRODUCTS
        }
    }

    if (confirmDue) {
        AlertDialog(
            onDismissRequest = { confirmDue = false },
            title = { Text("Leave balance due?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remaining ${rs(remaining)} will stay due for $customerName" +
                        if (creditTotal > 0) " (credit ${rs(creditTotal)} already added)." else
                        " — no credit payment row was added. Continue?"
                )
            },
            confirmButton = {
                Button(onClick = {
                    confirmDue = false
                    checkout(confirmedDue = true)
                }) { Text("Yes, keep due") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDue = false }) { Text("Go back") }
            }
        )
    }
    if (showCustomerPicker) {
        CustomerPickerDialog(
            onPick = { id, name, phone ->
                customerId = id
                customerName = name
                customerPhone = phone
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }
    pickerProduct?.let { product ->
        VariantPickerDialog(
            product = product,
            variants = pickerVariants,
            onPick = { variant ->
                cart.addCartItem(cartItemFrom(product, variant))
                showMsg("Added ${product.s("name") ?: "product"}", false)
                pickerProduct = null
            },
            onDismiss = { pickerProduct = null }
        )
    }

    if (showHeld) {
        HeldBillsDialog(
            onResume = { draft -> resumeDraft(draft) },
            onChanged = { scope.launch { refreshHeldCount() } },
            onDismiss = { showHeld = false }
        )
    }
    serialPickerIndex?.let { idx ->
        val item = cart.getOrNull(idx)
        if (item != null && item.variantId != null) {
            SerialPickerDialog(
                variantId = item.variantId,
                productName = item.displayName,
                maxPick = item.qty.toInt().coerceAtLeast(1),
                initialIds = item.serialIds,
                initialSerials = item.serials,
                onPick = { ids, texts ->
                    if (idx in cart.indices) {
                        cart[idx] = cart[idx].copy(serialIds = ids, serials = texts)
                    }
                    serialPickerIndex = null
                },
                onDismiss = { serialPickerIndex = null }
            )
        } else {
            serialPickerIndex = null
        }
    }

    when (stage) {
        PosStage.PRODUCTS -> Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SearchField(search, { search = it }, "Search product / SKU...")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { scanBarcode() },
                    enabled = !scanning,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue),
                    modifier = Modifier.height(56.dp)
                ) {
                    if (scanning) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan barcode")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showHeld = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp)
            ) {
                Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (heldCount > 0) "Held bills ($heldCount)" else "Held bills",
                    fontWeight = FontWeight.Bold
                )
            }
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                MessageBanner(message, messageIsError)
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f)) {
                Refreshable(onRefresh = { loadProducts() }) {
                    when {
                        loading && products.isEmpty() -> LoadingBox()
                        error != null && products.isEmpty() ->
                            ErrorBox(error!!) { scope.launch { loadProducts() } }
                        products.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                            item { EmptyBox("No products found") }
                        }
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(products.size) { idx ->
                                val p = products[idx]
                                AppCard(onClick = { addProduct(p) }) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            NetworkImage(p.s("image_url"), 44.dp)
                                            Spacer(Modifier.width(8.dp))
                                            if (addingId == p.i("id")) {
                                                CircularProgressIndicator(
                                                    color = Blue,
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            } else {
                                                StockBadge(p.d("stock"))
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            p.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                            fontSize = 14.sp
                                        )
                                        val meta = listOfNotNull(p.s("category_name"), p.s("brand_name"))
                                            .joinToString("  •  ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, color = Grey, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        p.s("sku")?.let {
                                            Text("SKU: $it", color = Grey, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(rs(p.d("price")), fontWeight = FontWeight.ExtraBold, color = Blue, fontSize = 15.sp)
                                            Spacer(Modifier.weight(1f))
                                            Box(
                                                Modifier.size(26.dp)
                                                    .background(Blue, RoundedCornerShape(8.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = "Add", tint = Color.White, modifier = Modifier.size(17.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (cart.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { stage = PosStage.CART },
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Green)
                ) {
                    Icon(Icons.Filled.ShoppingCart, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Cart (${cart.sumOf { it.qty }.let { qty(it) }} items)  •  ${rs(total)}",
                        fontWeight = FontWeight.Bold, fontSize = 16.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        PosStage.CART -> Column(Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            AppCard(onClick = { showCustomerPicker = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = Blue)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Customer", color = Grey, fontSize = 12.sp)
                        Text(customerName, fontWeight = FontWeight.Bold, color = Ink)
                    }
                    Text("Change", color = Blue, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(10.dp))
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (customerId == null) {
                        Text("Walking customer (optional)", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.weight(1f)) {
                                FormField("Name", walkingName, { walkingName = it })
                            }
                            Box(Modifier.weight(1f)) {
                                FormField(
                                    "Phone", walkingPhone, { walkingPhone = it },
                                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (salesmen.isNotEmpty()) {
                            Box(Modifier.weight(1f)) {
                                IdDropdown(
                                    "Salesman", salesmen, salesmanId,
                                    onSelect = { salesmanId = it },
                                    allowNone = false
                                )
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            DateField("Sale date", saleDate, { saleDate = it })
                        }
                    }
                    if (taxEnabledInConfig) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("$taxName ${qty(taxPercent)}%", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
                                Text("Add tax on top of the discounted total", color = Grey, fontSize = 12.sp)
                            }
                            Switch(checked = applyTax, onCheckedChange = { applyTax = it })
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (message != null) {
                MessageBanner(message, messageIsError)
                Spacer(Modifier.height(8.dp))
            }
            if (cart.isEmpty()) {
                EmptyBox("Cart is empty. Go back and tap products to add.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    cart.forEachIndexed { idx, item ->
                        CartLine(
                            item = item,
                            onUpdate = { cart[idx] = it },
                            onRemove = { cart.removeAt(idx) },
                            onPickSerials = if (item.variantId != null) {
                                { serialPickerIndex = idx }
                            } else null
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            AppCard {
                Column {
                    DiscountInput(
                        label = "Bill discount",
                        type = billDiscountType,
                        value = orderDiscount,
                        onTypeChange = { billDiscountType = it },
                        onValueChange = { orderDiscount = it }
                    )
                    Spacer(Modifier.height(10.dp))
                    FormField("Note", note, { note = it })
                    Spacer(Modifier.height(8.dp))
                    KeyValue("Subtotal", rs(subtotal))
                    if (itemDiscounts > 0) KeyValue("Item discounts", "-${rs(itemDiscounts)}", Red)
                    if (orderDisc > 0) KeyValue("Bill discount", "-${rs(orderDisc)}", Red)
                    if (taxAmount > 0) KeyValue("$taxName ${qty(taxPercent)}%", "+${rs(taxAmount)}")
                    KeyValue("Grand total", rs(total), Blue, bold = true)
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { holdBill() },
                enabled = cart.isNotEmpty() && !holding,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (holding) {
                    CircularProgressIndicator(color = Blue, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Holding...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Filled.PauseCircle, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Hold bill", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { stage = PosStage.PRODUCTS },
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Add more", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = {
                        if (payments.all { parseAmount(it.amount) <= 0 }) {
                            payments.clear()
                            payments.add(
                                PaymentRow(
                                    id = nextPaymentId++, method = 1,
                                    amount = fmtInput(total), chequeDate = todayIso(),
                                    bankId = banks.firstOrNull()?.first
                                )
                            )
                        }
                        checkoutError = null
                        stage = PosStage.PAYMENT
                    },
                    enabled = cart.isNotEmpty(),
                    modifier = Modifier.weight(1.4f).height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Green)
                ) { Text("Payment  •  ${rs(total)}", fontWeight = FontWeight.Bold, fontSize = 15.sp) }
            }
            Spacer(Modifier.height(96.dp))
        }

        PosStage.PAYMENT -> Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(12.dp))
            AppCard {
                Column {
                    KeyValue("Customer", customerName)
                    KeyValue("Items", qty(cart.sumOf { it.qty }))
                    KeyValue("Subtotal", rs(subtotal))
                    if (itemDiscounts > 0) KeyValue("Item discounts", "-${rs(itemDiscounts)}", Red)
                    if (orderDisc > 0) KeyValue("Bill discount", "-${rs(orderDisc)}", Red)
                    if (taxAmount > 0) KeyValue("$taxName ${qty(taxPercent)}%", "+${rs(taxAmount)}")
                    if (customerId == null && walkingName.isNotBlank()) {
                        KeyValue("Walking", walkingName + if (walkingPhone.isNotBlank()) " • $walkingPhone" else "")
                    }
                    KeyValue("Grand total", rs(total), Blue, bold = true)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Payment (split allowed)",
                    fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val used = payments.map { it.method }.toSet()
                        val nextMethod = listOf(2, 1, 3, 4).firstOrNull { it !in used } ?: 1
                        payments.add(
                            PaymentRow(
                                id = nextPaymentId++, method = nextMethod,
                                amount = if (remaining > 0.005) fmtInput(remaining) else "0",
                                bankId = banks.firstOrNull()?.first,
                                chequeDate = todayIso()
                            )
                        )
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add payment", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
            payments.forEachIndexed { idx, row ->
                AppCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.weight(1.2f)) {
                                IdDropdown(
                                    "Method", PAYMENT_METHODS, row.method,
                                    onSelect = { picked ->
                                        val method = picked ?: 1
                                        if (method == 6 && customerId == null) {
                                            checkoutError = "Credit is not allowed for walk-in customers. " +
                                                "Go back and select a customer first."
                                        } else {
                                            checkoutError = null
                                            payments[idx] = row.copy(
                                                method = method,
                                                bankId = row.bankId ?: banks.firstOrNull()?.first,
                                                chequeDate = row.chequeDate.ifBlank { todayIso() }
                                            )
                                        }
                                    },
                                    allowNone = false
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                AmountField("Amount (Rs.)", row.amount, {
                                    payments[idx] = row.copy(amount = it)
                                })
                            }
                            if (payments.size > 1) {
                                IconButton(onClick = { payments.removeAt(idx) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Remove payment", tint = Red)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val others = payments.filterIndexed { i, _ -> i != idx }
                                    .sumOf { parseAmount(it.amount) }
                                payments[idx] = row.copy(
                                    amount = fmtInput((total - others).coerceAtLeast(0.0))
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("Fill remaining", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                        if (row.method in listOf(2, 3, 4)) {
                            if (banks.isNotEmpty()) {
                                IdDropdown(
                                    "Bank account", banks, row.bankId,
                                    onSelect = { payments[idx] = row.copy(bankId = it) },
                                    allowNone = false
                                )
                            } else {
                                Text(
                                    "No bank accounts loaded from server.",
                                    color = Amber, fontSize = 12.sp
                                )
                            }
                        }
                        if (row.method == 4) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.weight(1f)) {
                                    FormField("Cheque no", row.chequeNo, {
                                        payments[idx] = row.copy(chequeNo = it)
                                    })
                                }
                                Box(Modifier.weight(1f)) {
                                    FormField("Cheque date (YYYY-MM-DD)", row.chequeDate, {
                                        payments[idx] = row.copy(chequeDate = it)
                                    })
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            AppCard {
                Column {
                    KeyValue("Grand total", rs(total), Blue, bold = true)
                    KeyValue("Paid", rs(paidTotal), Green, bold = true)
                    KeyValue("Credit", rs(creditTotal), Amber, bold = true)
                    if (remaining > 0.005) {
                        KeyValue("Remaining", rs(remaining), Red, bold = true)
                    } else {
                        KeyValue("Remaining", rs(0.0), Green, bold = true)
                    }
                    if (changeDue > 0.005) {
                        KeyValue("Change to give", rs(changeDue), Green, bold = true)
                    }
                }
            }
            if (checkoutError != null) {
                Spacer(Modifier.height(10.dp))
                MessageBanner(checkoutError, isError = true)
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                "Checkout  •  ${rs(total)}",
                onClick = { checkout() },
                loading = checkoutLoading
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { stage = PosStage.PRODUCTS },
                enabled = !checkoutLoading,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Back to POS", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(96.dp))
        }

        PosStage.SUCCESS -> Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(28.dp))
            Icon(
                Icons.Filled.CheckCircle, contentDescription = null,
                tint = Green, modifier = Modifier.size(72.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("Sale completed", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Ink)
            val resp = success
            Text(
                "Invoice ${resp?.s("invoice_no") ?: ""}",
                color = Grey, fontSize = 15.sp
            )
            Spacer(Modifier.height(18.dp))
            val receipt = lastReceipt
            if (receipt != null) {
                ReceiptPreviewCard(receipt)
            }
            if (message != null) {
                Spacer(Modifier.height(10.dp))
                MessageBanner(message, messageIsError)
            }
            Spacer(Modifier.height(18.dp))
            if (showPreview && lastReceipt != null) {
                val previewReceipt = lastReceipt!!
                ReceiptPreviewDialog(
                    receipt = previewReceipt,
                    printing = printing,
                    onPrint = { if (!printing) printAction(previewReceipt) },
                    onDismiss = { showPreview = false }
                )
            }
            if ((success?.i("earned_points") ?: 0) > 0) {
                Spacer(Modifier.height(8.dp))
                Badge("Loyalty points earned: ${success!!.i("earned_points")}", AmberLight, Amber)
            }
            Spacer(Modifier.height(10.dp))
            WhatsAppButton(
                phone = whatsAppPhoneOf(
                    success?.s("whatsapp_phone"),
                    success?.s("customer_phone"),
                    success?.s("phone"),
                    customerPhone,
                    walkingPhone
                ),
                text = success?.let { invoiceWhatsAppText(it) } ?: "",
                label = "Send invoice on WhatsApp"
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showPreview = true },
                enabled = lastReceipt != null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Preview invoice", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { lastReceipt?.let { printAction(it) } },
                enabled = !printing && lastReceipt != null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) {
                if (printing) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Printing...", fontWeight = FontWeight.Bold)
                } else {
                    Icon(Icons.Filled.Print, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Print receipt", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { newSale() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Green)
            ) {
                Text("New Sale", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun CartLine(
    item: CartItem,
    onUpdate: (CartItem) -> Unit,
    onRemove: () -> Unit,
    onPickSerials: (() -> Unit)? = null,
    compact: Boolean = false
) {
    var showEdit by remember { mutableStateOf(false) }
    if (showEdit) {
        var price by remember { mutableStateOf(fmtInput(item.unitPrice)) }
        var discType by remember { mutableStateOf(item.discountType) }
        var discValue by remember { mutableStateOf(fmtInput(item.discountValue)) }
        val previewGross = item.qty * parseAmount(price)
        val previewDisc = discountAmountFor(previewGross, discType, parseAmount(discValue))
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text(item.displayName, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    AmountField("Unit price (Rs.)", price, { price = it })
                    Spacer(Modifier.height(10.dp))
                    DiscountInput(
                        label = "Item discount",
                        type = discType,
                        value = discValue,
                        onTypeChange = { discType = it },
                        onValueChange = { discValue = it }
                    )
                    if (previewDisc > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Discount ${rs(previewDisc)}  •  Line total ${rs(previewGross - previewDisc)}",
                            color = Grey, fontSize = 13.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdate(
                        item.copy(
                            unitPrice = parseAmount(price),
                            discountType = discType,
                            discountValue = parseAmount(discValue)
                        )
                    )
                    showEdit = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEdit = false }) { Text("Cancel") }
            }
        )
    }

    if (compact) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.displayName, fontWeight = FontWeight.SemiBold, color = Ink,
                        fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${rs(item.unitPrice)} / pc" + when {
                            item.discountAmount <= 0 -> ""
                            item.discountType == "percent" ->
                                "  •  ${qty(item.discountValue)}% off (-${rs(item.discountAmount)})"
                            else -> "  •  discount ${rs(item.discountAmount)}"
                        },
                        color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (item.serials.isNotEmpty()) {
                        Text(
                            "S/N: " + item.serials.joinToString(", "),
                            color = Green, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                QtyStepper(item.qty, { q ->
                    if (q <= 0) onRemove() else onUpdate(
                        item.copy(
                            qty = q,
                            serials = item.serials.take(q.toInt().coerceAtLeast(0)),
                            serialIds = item.serialIds.take(q.toInt().coerceAtLeast(0))
                        )
                    )
                })
                Spacer(Modifier.width(6.dp))
                Text(
                    rs(item.lineTotal), fontWeight = FontWeight.Bold, color = Ink, fontSize = 14.sp,
                    maxLines = 1, softWrap = false
                )
                IconButton(onClick = { showEdit = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit price/discount", tint = Blue, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = Red, modifier = Modifier.size(18.dp))
                }
            }
            if (onPickSerials != null) {
                TextButton(onClick = onPickSerials, modifier = Modifier.height(34.dp)) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "Serial / IMEI (${item.serials.size}/${qty(item.qty)})",
                        fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false
                    )
                }
            }
        }
        return
    }
    AppCard {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.displayName, fontWeight = FontWeight.SemiBold, color = Ink,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${rs(item.unitPrice)} each" + when {
                            item.discountAmount <= 0 -> ""
                            item.discountType == "percent" ->
                                "  •  ${qty(item.discountValue)}% off (-${rs(item.discountAmount)})"
                            else -> "  •  discount ${rs(item.discountAmount)}"
                        },
                        color = Grey, fontSize = 12.sp
                    )
                }
                Text(rs(item.lineTotal), fontWeight = FontWeight.Bold, color = Blue)
            }
            if (item.serials.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item.serials.forEach { serial ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(GreenLight, RoundedCornerShape(9.dp))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "S/N: $serial", color = Green, fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    val idx = item.serials.indexOf(serial)
                                    onUpdate(
                                        item.copy(
                                            serials = item.serials.filterIndexed { i, _ -> i != idx },
                                            serialIds = item.serialIds.filterIndexed { i, _ -> i != idx }
                                        )
                                    )
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove serial", tint = Red, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
            if (onPickSerials != null) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onPickSerials,
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.fillMaxWidth().height(40.dp)
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Serial / IMEI (${item.serials.size}/${qty(item.qty)})",
                        fontWeight = FontWeight.Bold, fontSize = 13.sp
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                QtyStepper(item.qty, { q ->
                    if (q <= 0) onRemove() else onUpdate(
                        item.copy(
                            qty = q,
                            serials = item.serials.take(q.toInt().coerceAtLeast(0)),
                            serialIds = item.serialIds.take(q.toInt().coerceAtLeast(0))
                        )
                    )
                })
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showEdit = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit price/discount", tint = Blue)
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = Red)
                }
            }
        }
    }
}

/** Discount value with a % / Rs. toggle. type is "percent" or "amount". */
@Composable
fun DiscountInput(
    label: String,
    type: String,
    value: String,
    onTypeChange: (String) -> Unit,
    onValueChange: (String) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.weight(1.25f)) {
            AmountField(
                if (type == "percent") "$label (%)" else "$label (Rs.)",
                value, onValueChange
            )
        }
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("%" to "percent", "Rs" to "amount").forEach { (text, kind) ->
                val isSel = type == kind
                Box(
                    Modifier.weight(1f).height(52.dp)
                        .background(if (isSel) Blue else Color.White, RoundedCornerShape(12.dp))
                        .clickable { onTypeChange(kind) }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isSel) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            text, color = if (isSel) Color.White else Ink,
                            fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            maxLines = 1, softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/** Held (draft) bills: list, resume (server deletes on resume), delete. */
@Composable
fun HeldBillsDialog(
    onResume: (JSONObject) -> Unit,
    onChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<Int?>(null) }
    var confirmDelete by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        error = null
        try {
            rows = jsonListOf(Api.getRoute("pos/drafts"))
        } catch (e: Exception) {
            error = e.message ?: "Could not load held bills."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    confirmDelete?.let { draft ->
        ConfirmDialog(
            title = "Delete held bill?",
            message = "Held bill ${draft.s("hold_ref") ?: ""} will be deleted.",
            confirmLabel = "Delete",
            busy = busyId != null,
            onConfirm = {
                busyId = draft.i("id")
                scope.launch {
                    try {
                        Api.deleteRoute("pos/drafts/${draft.i("id")}")
                        confirmDelete = null
                        onChanged()
                        load()
                    } catch (e: Exception) {
                        error = e.message ?: "Could not delete held bill."
                        confirmDelete = null
                    } finally {
                        busyId = null
                    }
                }
            },
            onDismiss = { confirmDelete = null }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Held bills", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                when {
                    loading -> Row(
                        Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = Blue, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Loading held bills...", color = Grey)
                    }
                    error != null && rows.isEmpty() -> MessageBanner(error, isError = true)
                    rows.isEmpty() -> EmptyBox("No held bills. Use Hold bill in the cart to park a sale.")
                    else -> LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(rows.size) { idx ->
                            val draft = rows[idx]
                            AppCard {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                draft.s("hold_ref") ?: "Held bill #${draft.i("id")}",
                                                fontWeight = FontWeight.Bold, color = Ink
                                            )
                                            Text(
                                                draft.s("customer_name")
                                                    ?: draft.s("walking_name")
                                                    ?: "Walk-in Customer",
                                                color = Grey, fontSize = 13.sp,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                prettyDateTime(draft.s("created_at")) +
                                                    if (draft.i("item_count") > 0) "  •  ${draft.i("item_count")} items" else "",
                                                color = Grey, fontSize = 12.sp
                                            )
                                        }
                                        Text(
                                            rs(draft.d("grand_total").takeIf { it > 0 } ?: draft.d("total")),
                                            fontWeight = FontWeight.Bold, color = Blue
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                busyId = draft.i("id")
                                                scope.launch {
                                                    try {
                                                        val full = objOf(
                                                            Api.postRoute(
                                                                "pos/drafts/${draft.i("id")}/resume",
                                                                JSONObject()
                                                            ),
                                                            "draft"
                                                        )
                                                        onResume(full)
                                                    } catch (e: Exception) {
                                                        error = e.message ?: "Could not resume held bill."
                                                    } finally {
                                                        busyId = null
                                                    }
                                                }
                                            },
                                            enabled = busyId == null,
                                            modifier = Modifier.weight(1.4f).height(42.dp),
                                            shape = RoundedCornerShape(11.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Green)
                                        ) {
                                            if (busyId == draft.i("id")) {
                                                CircularProgressIndicator(
                                                    color = Color.White,
                                                    modifier = Modifier.size(16.dp), strokeWidth = 2.dp
                                                )
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            Text("Resume", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { confirmDelete = draft },
                                            enabled = busyId == null,
                                            modifier = Modifier.weight(1f).height(42.dp),
                                            shape = RoundedCornerShape(11.dp)
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = null, tint = Red, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Delete", color = Red, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (error != null && rows.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    MessageBanner(error, isError = true)
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
