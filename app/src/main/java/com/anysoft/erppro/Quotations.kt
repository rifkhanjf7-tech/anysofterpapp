@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private fun quoteNo(q: JSONObject): String =
    q.s("quotation_no") ?: q.s("quote_no") ?: q.s("invoice_no") ?: "#${q.i("id")}"

private fun quoteTotal(q: JSONObject): Double =
    q.d("grand_total").takeIf { it > 0 } ?: q.d("total")

@Composable
fun QuotationsScreen(onOpen: (Int) -> Unit, onCreate: () -> Unit) {
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (rows.isEmpty()) loading = true
        error = null
        try {
            var route = "quotations&page=1&per_page=50"
            if (search.isNotBlank()) route += "&search=" + enc(search.trim())
            rows = jsonListOf(Api.getRoute(route))
        } catch (e: Exception) {
            error = e.message ?: "Failed to load quotations."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(search) {
        delay(350)
        load()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Spacer(Modifier.height(12.dp))
            SearchField(search, { search = it }, "Search quotations, customer...")
            Spacer(Modifier.height(10.dp))
            Refreshable(onRefresh = { load() }) {
                when {
                    loading && rows.isEmpty() -> LoadingBox()
                    error != null && rows.isEmpty() -> ErrorBox(error!!) { scope.launch { load() } }
                    rows.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                        item { EmptyBox("No quotations yet. Tap + to create one.") }
                    }
                    else -> LazyColumn(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item { Text("${rows.size} quotations", color = Grey, fontSize = 12.sp) }
                        items(rows.size) { idx ->
                            val q = rows[idx]
                            AppCard(onClick = { onOpen(q.i("id")) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            quoteNo(q),
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        Text(
                                            q.s("customer_name") ?: "-",
                                            color = Grey, fontSize = 13.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            prettyDateTime(q.s("created_at")) +
                                                (q.s("valid_until")?.let { "  •  Valid to ${prettyDate(it)}" } ?: ""),
                                            color = Grey, fontSize = 12.sp
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(rs(quoteTotal(q)), fontWeight = FontWeight.Bold, color = Ink)
                                        Spacer(Modifier.height(4.dp))
                                        StatusBadge(q.s("status") ?: "draft")
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(80.dp)) }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = onCreate,
            containerColor = Blue,
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Create quotation")
        }
    }
}

@Composable
fun QuotationDetailScreen(
    quotationId: Int,
    onEdit: (Int) -> Unit,
    onDeleted: () -> Unit,
    onConverted: (Int?) -> Unit = {}
) {
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showConvert by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (data == null) loading = true
        error = null
        try {
            data = objOf(Api.getRoute("quotations/$quotationId"), "quotation")
        } catch (e: Exception) {
            error = e.message ?: "Failed to load quotation."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(quotationId) { load() }

    if (showDelete) {
        ConfirmDialog(
            title = "Delete quotation?",
            message = "Quotation ${data?.let { quoteNo(it) } ?: quotationId} will be deleted.",
            confirmLabel = "Delete",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("quotations/$quotationId")
                        showDelete = false
                        onDeleted()
                    } catch (e: Exception) {
                        showDelete = false
                        message = e.message ?: "Could not delete quotation."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { showDelete = false }
        )
    }
    if (showConvert) {
        ConfirmDialog(
            title = "Convert to sale?",
            message = "This quotation will become a sale invoice and stock will be deducted by the server.",
            confirmLabel = "Convert",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        val resp = objOf(
                            Api.postRoute("quotations/$quotationId/convert", JSONObject()),
                            "invoice", "sale"
                        )
                        showConvert = false
                        val invoiceId = resp.i("invoice_id").takeIf { it > 0 }
                            ?: resp.i("id").takeIf { it > 0 }
                        val invoiceNo = resp.s("invoice_no")
                        message = if (invoiceNo != null) {
                            "Converted to sale $invoiceNo."
                        } else {
                            "Converted to sale."
                        }
                        messageIsError = false
                        load()
                        onConverted(invoiceId)
                    } catch (e: Exception) {
                        showConvert = false
                        message = e.message ?: "Convert failed."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { showConvert = false }
        )
    }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> {
                val q = data!!
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(4.dp)) }
                    if (message != null) {
                        item { MessageBanner(message, messageIsError) }
                    }
                    item {
                        ActionRow(
                            listOf(
                                Triple("Convert to Sale", false) { showConvert = true },
                                Triple("Edit", false) { onEdit(quotationId) },
                                Triple("Delete", true) { showDelete = true }
                            )
                        )
                    }
                    item {
                        WhatsAppInvoiceButton(
                            phone = whatsAppPhoneOf(
                                q.s("whatsapp_phone"),
                                q.s("customer_phone"),
                                q.s("phone"),
                                q.s("walking_phone")
                            ),
                            label = "Send quotation on WhatsApp",
                            doc = { invoiceDocFromQuotation(q) }
                        )
                    }
                    item {
                        GradientHeaderCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "QUOTATION", color = Color(0xFFCFE2FC),
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        quoteNo(q),
                                        fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Color.White
                                    )
                                    Text(
                                        prettyDateTime(q.s("created_at")),
                                        color = Color(0xFFCFE2FC), fontSize = 13.sp
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        rs(quoteTotal(q)),
                                        fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Color.White
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StatusBadge(q.s("status") ?: "draft")
                                }
                            }
                        }
                    }
                    item {
                        AppCard {
                            Column {
                                KeyValue("Customer", q.s("customer_name") ?: "-")
                                (q.s("customer_phone") ?: q.s("phone") ?: q.s("walking_phone"))
                                    ?.let { KeyValue("Phone", it) }
                                (q.s("valid_until") ?: q.s("expiry_date"))
                                    ?.let { KeyValue("Valid until", prettyDate(it)) }
                                (q.s("note") ?: q.s("notes"))?.let { KeyValue("Note", it) }
                            }
                        }
                    }
                    val lineItems = q.arr("items")
                    item { SectionTitle("Items (${lineItems.size})") }
                    if (lineItems.isEmpty()) {
                        item { AppCard { EmptyBox("No items") } }
                    } else {
                        items(lineItems.size) { idx ->
                            val li = lineItems[idx]
                            val qtyVal = li.d("quantity").takeIf { it > 0 } ?: li.d("qty")
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            li.s("product_name") ?: li.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        li.s("variant_name")?.let {
                                            Text(it, color = Grey, fontSize = 12.sp)
                                        }
                                        Text(
                                            "${qty(qtyVal)} x ${rs(li.d("unit_price"))}",
                                            color = Grey, fontSize = 13.sp
                                        )
                                    }
                                    Text(
                                        rs(
                                            li.d("total_price").takeIf { it > 0 }
                                                ?: (qtyVal * li.d("unit_price"))
                                        ),
                                        fontWeight = FontWeight.Bold, color = Ink
                                    )
                                }
                            }
                        }
                    }
                    item {
                        AppCard {
                            Column {
                                val discount = q.d("discount")
                                if (discount > 0) {
                                    KeyValue("Subtotal", rs(quoteTotal(q) + discount))
                                    KeyValue("Discount", "-${rs(discount)}")
                                }
                                KeyValue("Total", rs(quoteTotal(q)), Blue, bold = true)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
fun QuotationFormScreen(quotationId: Int?, onSaved: () -> Unit) {
    var loading by remember { mutableStateOf(quotationId != null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var customerId by remember { mutableStateOf<Int?>(null) }
    var customerName by remember { mutableStateOf("Walk-in Customer") }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var discount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var validUntil by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var products by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var pickerProduct by remember { mutableStateOf<JSONObject?>(null) }
    var pickerVariants by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    val cart = remember { mutableStateListOf<CartItem>() }
    val scope = rememberCoroutineScope()

    val total = (cart.sumOf { it.lineTotal } - parseAmount(discount)).coerceAtLeast(0.0)

    LaunchedEffect(search) {
        if (search.isBlank()) {
            products = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        searching = true
        try {
            val data = Api.get("products?page=1&per_page=30&search=" + enc(search.trim()))
            products = jsonListOf(data).ifEmpty { (data as? JSONObject)?.arr("items") ?: emptyList() }
        } catch (e: Exception) {
            error = e.message ?: "Product search failed."
        } finally {
            searching = false
        }
    }

    LaunchedEffect(Unit) {
        if (quotationId != null) {
            try {
                val q = objOf(Api.getRoute("quotations/$quotationId"), "quotation")
                customerId = q.i("customer_id").takeIf { it > 0 }
                customerName = q.s("customer_name") ?: "Walk-in Customer"
                discount = fmtInput(q.d("discount"))
                note = q.s("note") ?: ""
                validUntil = (q.s("valid_until") ?: "").take(10)
                q.arr("items").forEach { li ->
                    cart.add(
                        CartItem(
                            productId = li.i("product_id"),
                            variantId = li.i("variant_id").takeIf { it > 0 },
                            productName = li.s("product_name") ?: li.s("name") ?: "-",
                            variantName = li.s("variant_name"),
                            sku = li.s("sku"),
                            qty = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0,
                            unitPrice = li.d("unit_price"),
                            discountValue = li.d("discount")
                        )
                    )
                }
                if (cart.any { it.productId <= 0 }) {
                    error = "Server did not send product ids for existing items. Remove and re-add those items before saving."
                }
            } catch (e: Exception) {
                error = e.message ?: "Failed to load quotation."
            } finally {
                loading = false
            }
        }
    }

    fun addProduct(product: JSONObject) {
        scope.launch {
            try {
                val detail = objOf(Api.get("products/${product.i("id")}"), "product")
                val variants = detail.arr("variants")
                when {
                    variants.isEmpty() -> cart.addCartItem(cartItemFrom(detail, null))
                    variants.size == 1 -> cart.addCartItem(cartItemFrom(detail, variants[0]))
                    else -> {
                        pickerProduct = detail
                        pickerVariants = variants
                    }
                }
                search = ""
                products = emptyList()
            } catch (e: Exception) {
                cart.addCartItem(cartItemFrom(product, null))
                search = ""
                products = emptyList()
            }
        }
    }

    fun save() {
        if (cart.isEmpty()) {
            error = "Add at least one item."
            return
        }
        if (cart.any { it.productId <= 0 }) {
            error = "Some items have no product id. Remove and re-add them."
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
        val body = JSONObject()
            .put("items", itemsJson)
            .put("discount", parseAmount(discount))
        if (customerId != null) body.put("customer_id", customerId)
        else body.put("customer_id", JSONObject.NULL)
        if (note.isNotBlank()) body.put("note", note.trim())
        if (validUntil.isNotBlank()) body.put("valid_until", validUntil.trim())
        saving = true
        error = null
        scope.launch {
            try {
                if (quotationId == null) Api.postRoute("quotations", body)
                else Api.putRoute("quotations/$quotationId", body)
                onSaved()
            } catch (e: Exception) {
                error = e.message ?: "Could not save quotation."
            } finally {
                saving = false
            }
        }
    }

    if (showCustomerPicker) {
        CustomerPickerDialog(
            onPick = { id, name, _ ->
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
                pickerProduct = null
            },
            onDismiss = { pickerProduct = null }
        )
    }

    if (loading) {
        LoadingBox()
        return
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        if (error != null) {
            item { MessageBanner(error, isError = true) }
        }
        item {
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
        }
        item {
            Column {
                SearchField(search, { search = it }, "Search product to add...")
                if (searching) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = Blue, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Searching...", color = Grey, fontSize = 13.sp)
                    }
                }
                if (products.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(products.size) { idx ->
                            val p = products[idx]
                            AppCard(onClick = { addProduct(p) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NetworkImage(p.s("image_url"), 44.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            p.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis
                                        )
                                        StockBadge(p.d("stock"))
                                    }
                                    Text(rs(p.d("price")), fontWeight = FontWeight.Bold, color = Blue)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Items (${cart.size})") }
        if (cart.isEmpty()) {
            item { AppCard { EmptyBox("No items yet. Search above and tap a product to add.") } }
        } else {
            items(cart.size) { idx ->
                val item = cart[idx]
                CartLine(
                    item = item,
                    onUpdate = { cart[idx] = it },
                    onRemove = { cart.removeAt(idx) }
                )
            }
        }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Discount (Rs.)", discount, { discount = it })
                        }
                        Box(Modifier.weight(1f)) {
                            FormField("Valid until (yyyy-mm-dd)", validUntil, { validUntil = it })
                        }
                    }
                    FormField("Note", note, { note = it })
                    KeyValue("Total", rs(total), Blue, bold = true)
                }
            }
        }
        item {
            PrimaryButton(
                if (quotationId == null) "Create Quotation  •  ${rs(total)}"
                else "Save Quotation  •  ${rs(total)}",
                onClick = { save() },
                loading = saving
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
