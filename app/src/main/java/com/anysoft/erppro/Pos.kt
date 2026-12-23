@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    val cart = remember { mutableStateListOf<CartItem>() }
    var customerId by remember { mutableStateOf<Int?>(null) }
    var customerName by remember { mutableStateOf("Walk-in Customer") }
    var showCustomerPicker by remember { mutableStateOf(false) }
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
    // No tax is applied in the app today; the server returns tax_amount and
    // it is shown on the success screen when present.
    val total = (afterItemDiscounts - orderDisc).coerceAtLeast(0.0)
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
            val data = Api.get(q.toString())
            products = jsonListOf(data).ifEmpty { (data as? JSONObject)?.arr("items") ?: emptyList() }
        } catch (e: Exception) {
            error = e.message ?: "Failed to load products."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(search) {
        delay(350)
        loadProducts()
    }
    LaunchedEffect(Unit) {
        banks = loadBanks()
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
                        cart.addCartItem(cartItemFrom(product, variant))
                        showMsg("Added ${product.s("name") ?: code}", false)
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
        else body.put("customer_id", JSONObject.NULL)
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

    BackHandler(enabled = stage != PosStage.PRODUCTS) {
        stage = when (stage) {
            PosStage.CART -> PosStage.PRODUCTS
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
            onPick = { id, name ->
                customerId = id
                customerName = name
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
                                        Spacer(Modifier.height(4.dp))
                                        Text(rs(p.d("price")), fontWeight = FontWeight.Bold, color = Blue)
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

        PosStage.CART -> Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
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
            if (message != null) {
                MessageBanner(message, messageIsError)
                Spacer(Modifier.height(8.dp))
            }
            Box(Modifier.weight(1f)) {
                if (cart.isEmpty()) {
                    EmptyBox("Cart is empty. Go back and tap products to add.")
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(cart.size) { idx ->
                            val item = cart[idx]
                            CartLine(
                                item = item,
                                onUpdate = { cart[idx] = it },
                                onRemove = { cart.removeAt(idx) }
                            )
                        }
                        item { Spacer(Modifier.height(4.dp)) }
                    }
                }
            }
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
                    KeyValue("Grand total", rs(total), Blue, bold = true)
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
            Spacer(Modifier.height(12.dp))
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
                        payments.add(
                            PaymentRow(
                                id = nextPaymentId++, method = 1,
                                amount = if (remaining > 0.005) fmtInput(remaining) else "",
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
                onClick = { stage = PosStage.CART },
                enabled = !checkoutLoading,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Back to cart", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(16.dp))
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
fun CartLine(item: CartItem, onUpdate: (CartItem) -> Unit, onRemove: () -> Unit) {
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
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                QtyStepper(item.qty, { q ->
                    if (q <= 0) onRemove() else onUpdate(item.copy(qty = q))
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
        Box(Modifier.weight(1.4f)) {
            AmountField(
                if (type == "percent") "$label (%)" else "$label (Rs.)",
                value, onValueChange
            )
        }
        Box(Modifier.weight(1f)) {
            ChoiceChips(
                options = listOf("%", "Rs."),
                selected = if (type == "percent") "%" else "Rs.",
                onSelect = { onTypeChange(if (it == "%") "percent" else "amount") }
            )
        }
    }
}
