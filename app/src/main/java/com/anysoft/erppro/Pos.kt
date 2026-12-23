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
import androidx.compose.material.icons.filled.CheckCircle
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
    var note by remember { mutableStateOf("") }
    var pickerProduct by remember { mutableStateOf<JSONObject?>(null) }
    var pickerVariants by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var addingId by remember { mutableStateOf<Int?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var bankId by remember { mutableStateOf<Int?>(null) }
    var cashAmt by remember { mutableStateOf("") }
    var cardAmt by remember { mutableStateOf("") }
    var bankAmt by remember { mutableStateOf("") }
    var creditAmt by remember { mutableStateOf("") }
    var checkoutLoading by remember { mutableStateOf(false) }
    var checkoutError by remember { mutableStateOf<String?>(null) }
    var idempotencyKey by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var success by remember { mutableStateOf<JSONObject?>(null) }
    var lastReceipt by remember { mutableStateOf<Receipt?>(null) }
    var printing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val subtotal = cart.sumOf { it.qty * it.unitPrice }
    val itemDiscounts = cart.sumOf { it.discount }
    val orderDisc = parseAmount(orderDiscount)
    val total = (subtotal - itemDiscounts - orderDisc).coerceAtLeast(0.0)
    val entered = parseAmount(cashAmt) + parseAmount(cardAmt) +
        parseAmount(bankAmt) + parseAmount(creditAmt)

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
        if (bankId == null) bankId = banks.firstOrNull()?.first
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
        note = ""
        cashAmt = ""; cardAmt = ""; bankAmt = ""; creditAmt = ""
        checkoutError = null
        success = null
        lastReceipt = null
        idempotencyKey = UUID.randomUUID().toString()
        stage = PosStage.PRODUCTS
    }

    fun checkout() {
        checkoutError = null
        if (cart.isEmpty()) {
            checkoutError = "Cart is empty."
            return
        }
        val cash = parseAmount(cashAmt)
        val card = parseAmount(cardAmt)
        val bank = parseAmount(bankAmt)
        val credit = parseAmount(creditAmt)
        if (entered <= 0 && total > 0) {
            checkoutError = "Enter a payment amount."
            return
        }
        if (credit > 0 && customerId == null) {
            checkoutError = "Credit payment needs a customer. Go back and select a customer."
            return
        }
        if (entered + 0.005 < total && customerId == null) {
            checkoutError = "Payment is less than the total. Select a customer for the due amount, or collect the full amount."
            return
        }
        if (bank > 0 && banks.isNotEmpty() && bankId == null) {
            checkoutError = "Select the bank account for the bank payment."
            return
        }
        val itemsJson = JSONArray()
        cart.forEach { item ->
            val o = JSONObject()
                .put("product_id", item.productId)
                .put("qty", item.qty)
                .put("unit_price", item.unitPrice)
                .put("discount", item.discount)
            if (item.variantId != null) o.put("variant_id", item.variantId)
            else o.put("variant_id", JSONObject.NULL)
            itemsJson.put(o)
        }
        val paymentsJson = JSONArray()
        fun addPayment(method: String, amount: Double) {
            if (amount <= 0) return
            val o = JSONObject().put("method", method).put("amount", amount)
            if (method == "bank" && bankId != null) o.put("bank_account_id", bankId)
            paymentsJson.put(o)
        }
        addPayment("cash", cash)
        addPayment("card", card)
        addPayment("bank", bank)
        addPayment("credit", credit)
        val body = JSONObject()
            .put("idempotency_key", idempotencyKey)
            .put("items", itemsJson)
            .put("discount", orderDisc)
            .put("payments", paymentsJson)
        if (customerId != null) body.put("customer_id", customerId)
        else body.put("customer_id", JSONObject.NULL)
        if (note.isNotBlank()) body.put("note", note.trim())

        val cartSnapshot = cart.toList()
        val totalSnapshot = total
        val customerSnapshot = customerName
        checkoutLoading = true
        scope.launch {
            try {
                val resp = objOf(Api.postRoute("pos/checkout", body), "invoice", "sale")
                success = resp
                val now = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(Date())
                lastReceipt = Receipt(
                    invoiceNo = resp.s("invoice_no") ?: "#${resp.i("invoice_id")}",
                    dateText = now,
                    customerName = customerSnapshot,
                    items = cartSnapshot.map {
                        ReceiptItem(it.displayName, it.qty, it.unitPrice, it.lineTotal)
                    },
                    subtotal = subtotal - itemDiscounts,
                    discount = orderDisc,
                    total = if (resp.has("total")) resp.d("total") else totalSnapshot,
                    paid = resp.d("paid"),
                    due = resp.d("due"),
                    change = resp.d("change")
                )
                cart.clear()
                cashAmt = ""; cardAmt = ""; bankAmt = ""; creditAmt = ""
                orderDiscount = ""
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
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Order discount (Rs.)", orderDiscount, { orderDiscount = it })
                        }
                        Box(Modifier.weight(1f)) {
                            FormField("Note", note, { note = it })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValue("Subtotal", rs(subtotal))
                    if (itemDiscounts > 0) KeyValue("Item discounts", "-${rs(itemDiscounts)}")
                    if (orderDisc > 0) KeyValue("Order discount", "-${rs(orderDisc)}")
                    KeyValue("Total", rs(total), Blue, bold = true)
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
                        if (cashAmt.isBlank() && cardAmt.isBlank() && bankAmt.isBlank() && creditAmt.isBlank()) {
                            cashAmt = fmtInput(total)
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
                    KeyValue("Total to pay", rs(total), Blue, bold = true)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Payment (split allowed)", fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            AmountField("Cash received (Rs.)", cashAmt, { cashAmt = it })
            Spacer(Modifier.height(10.dp))
            AmountField("Card (Rs.)", cardAmt, { cardAmt = it })
            Spacer(Modifier.height(10.dp))
            AmountField("Bank transfer (Rs.)", bankAmt, { bankAmt = it })
            if (parseAmount(bankAmt) > 0 && banks.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                IdDropdown("Bank account", banks, bankId, { bankId = it }, allowNone = false)
            }
            Spacer(Modifier.height(10.dp))
            AmountField("Credit / due (Rs.)", creditAmt, { creditAmt = it })
            Spacer(Modifier.height(12.dp))
            AppCard {
                Column {
                    KeyValue("Entered", rs(entered), bold = true)
                    if (entered > total + 0.005) {
                        KeyValue("Change to give", rs(entered - total), Green, bold = true)
                    }
                    if (entered + 0.005 < total) {
                        KeyValue("Due after sale", rs(total - entered), Red, bold = true)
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
            AppCard {
                Column {
                    KeyValue("Total", rs(resp?.d("total") ?: 0.0), Ink, bold = true)
                    KeyValue("Paid", rs(resp?.d("paid") ?: 0.0), Green)
                    if ((resp?.d("due") ?: 0.0) > 0) {
                        KeyValue("Due", rs(resp?.d("due") ?: 0.0), Red, bold = true)
                    }
                    if ((resp?.d("change") ?: 0.0) > 0) {
                        KeyValue("Change", rs(resp?.d("change") ?: 0.0), Green, bold = true)
                    }
                }
            }
            if (message != null) {
                Spacer(Modifier.height(10.dp))
                MessageBanner(message, messageIsError)
            }
            Spacer(Modifier.height(18.dp))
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
        var discount by remember { mutableStateOf(fmtInput(item.discount)) }
        AlertDialog(
            onDismissRequest = { showEdit = false },
            title = { Text(item.displayName, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    AmountField("Unit price (Rs.)", price, { price = it })
                    Spacer(Modifier.height(10.dp))
                    AmountField("Item discount (Rs.)", discount, { discount = it })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdate(
                        item.copy(
                            unitPrice = parseAmount(price),
                            discount = parseAmount(discount)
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
                        "${rs(item.unitPrice)} each" +
                            (if (item.discount > 0) "  •  discount ${rs(item.discount)}" else ""),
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
