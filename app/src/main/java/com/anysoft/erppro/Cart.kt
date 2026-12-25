@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

data class CartItem(
    val productId: Int,
    val variantId: Int?,
    val productName: String,
    val variantName: String?,
    val sku: String?,
    val qty: Double = 1.0,
    val unitPrice: Double = 0.0,
    /** "percent" or "amount" (Rs.) — matches the API discount_type. */
    val discountType: String = "amount",
    val discountValue: Double = 0.0,
    /** Picked serial/IMEI units for this line (POS serial picker / scan). */
    val serialIds: List<Int> = emptyList(),
    val serials: List<String> = emptyList(),
    /** Quick Sale line: no product behind it (productId 0), description is
     *  [productName]; sent to checkout as custom_items[], never merged. */
    val isCustom: Boolean = false,
    val customId: Long = 0L,
    /** Legacy POS service line (API 2.8 catalogue, removed in v2.5 —
     *  Services is repair jobs now). Kept so old held bills with
     *  service_items[] still resume and check out. */
    val isService: Boolean = false,
    val serviceId: Int? = null,
    val serviceDescription: String? = null,
    val incomeAccountId: Int? = null,
    /** Available stock cap for this variant (serial count when
     *  serial-tracked). Null = no cap (quick sale / digital / unknown). */
    val stockCap: Double? = null,
    /** POS batch selection (v2.5): "fifo" / "specific" / "split", null =
     *  no batch chosen (non-batch product or batch list unavailable). */
    val batchMode: String? = null,
    /** Explicit batch allocations; qty always equals their sum. */
    val batchAllocations: List<BatchAllocation> = emptyList(),
    /** Batch snapshot from pos/batches, for FIFO reallocation + caps. */
    val batchOptions: List<BatchOption> = emptyList(),
    /** POS repair job line (API 2.10): qty 1, unitPrice = amount to
     *  collect (job balance by default, editable up to the balance);
     *  sent to checkout/hold as repair_items[]. One line per job. */
    val isRepair: Boolean = false,
    val repairTicketId: Int? = null,
    val repairJobNo: String? = null,
    val repairCustomerName: String? = null,
    val repairCustomerPhone: String? = null,
    val repairDevice: String? = null,
    val repairProblem: String? = null,
    val repairStatus: String? = null,
    val repairTotal: Double = 0.0,
    val repairAdvancePaid: Double = 0.0,
    val repairBalance: Double = 0.0
) {
    val key: String
        get() = when {
            isRepair -> "repair/${repairTicketId ?: 0}"
            isService -> "service/${serviceId ?: 0}/$customId"
            isCustom -> "custom/$customId"
            // Separate cart line per variant+batch; the FIFO line is its
            // own line, distinct from any chosen-batch line.
            batchMode == "fifo" -> "$productId/${variantId ?: 0}/fifo"
            batchMode == "specific" ->
                "$productId/${variantId ?: 0}/batch/${batchAllocations.firstOrNull()?.batchId ?: 0}"
            batchMode == "split" ->
                "$productId/${variantId ?: 0}/split/" +
                    batchAllocations.joinToString("-") { "${it.batchId}x${it.qty}" }
            else -> "$productId/${variantId ?: 0}"
        }
    /** Cart badge text, e.g. "Auto FIFO · B-101" / "Batch B-102". */
    val batchLabel: String?
        get() = when {
            batchMode == null || batchAllocations.isEmpty() -> null
            batchMode == "fifo" ->
                "Auto FIFO · " + batchAllocations.joinToString(", ") {
                    "${it.batchNo} x${qty(it.qty)}"
                }
            else -> batchTextOf(batchAllocations, qty)
        }
    /** Cap message naming the batch when a batch line hits its cap. */
    fun capMessage(cap: Double): String = when {
        batchMode == "fifo" -> "Only ${qty(cap)} available across batches"
        batchMode == "specific" && batchAllocations.isNotEmpty() ->
            "Only ${qty(cap)} left in Batch ${batchAllocations[0].batchNo}"
        batchMode == "split" -> "Only ${qty(cap)} available in the chosen batches"
        else -> "Only ${qty(cap)} in stock"
    }
    val grossTotal: Double get() = qty * unitPrice
    val discountAmount: Double get() = discountAmountFor(grossTotal, discountType, discountValue)
    /** Computed Rs. discount (kept for quotation payloads). */
    val discount: Double get() = discountAmount
    val lineTotal: Double get() = (grossTotal - discountAmount).coerceAtLeast(0.0)
    val displayName: String
        get() = if (isCustom || isService || isRepair || variantName.isNullOrBlank() ||
            variantName.equals("Default", true)
        ) productName
        else "$productName - $variantName"
}

/** One extra charge row in cart Options (delivery, service, ...).
 *  Amount kept as typed text so the field can be edited freely. */
data class ExtraCharge(
    val id: Long,
    val description: String = "",
    val amount: String = ""
) {
    val amountValue: Double get() = parseAmount(amount)
    /** Rows that count toward the total. The API only accepts amount > 0,
     *  so zero/negative rows never count (the editor flags them inline
     *  and checkout/hold block until fixed or removed). */
    val isActive: Boolean get() = description.isNotBlank() && amountValue > 0
}

/** Rs. amount of a percent/amount discount on [base], capped at [base]. */
fun discountAmountFor(base: Double, type: String, value: Double): Double {
    if (base <= 0 || value <= 0) return 0.0
    val amt = if (type == "percent") base * value.coerceAtMost(100.0) / 100.0 else value
    return amt.coerceIn(0.0, base)
}

/**
 * Add to cart, merging with an existing line for the same variant.
 * Qty is capped at available stock; returns "Only X in stock" when the
 * cap stopped the add (fully or partly), else null. Quick sale / custom
 * lines are exempt.
 */
fun MutableList<CartItem>.addCartItem(item: CartItem): String? {
    if (item.isCustom) {
        add(item)
        return null
    }
    if (item.isRepair) {
        // One line per repair job; never duplicate the same job.
        if (any { it.isRepair && it.repairTicketId == item.repairTicketId }) {
            return "Repair job ${item.repairJobNo ?: ""} is already in the cart"
        }
        add(item)
        return null
    }
    if (item.isService) {
        // Legacy service line (old held bills): same service at the
        // same price merges; a cart-edited
        // price keeps its own line so the edit is never overwritten.
        val idx = indexOfFirst {
            it.isService && it.serviceId != null &&
                it.serviceId == item.serviceId && it.unitPrice == item.unitPrice
        }
        if (idx >= 0) {
            this[idx] = this[idx].copy(qty = this[idx].qty + item.qty)
        } else {
            add(item)
        }
        return null
    }
    val idx = indexOfFirst { !it.isCustom && !it.isService && !it.isRepair && it.key == item.key }
    // Cap = batch remaining (FIFO: all batches minus specific lines;
    // chosen batch: that batch) and the variant stock/serial cap shared
    // across every line of this variant. See effectiveCartCap.
    val probe = if (idx >= 0) {
        val old = this[idx]
        old.copy(
            qty = old.qty + item.qty,
            stockCap = item.stockCap ?: old.stockCap,
            batchOptions = item.batchOptions.ifEmpty { old.batchOptions },
            batchAllocations = item.batchAllocations.ifEmpty { old.batchAllocations },
            batchMode = item.batchMode ?: old.batchMode
        )
    } else item
    val capIndex = if (idx >= 0) idx else size
    val cartForCap = if (idx >= 0) {
        toMutableList().also { it[idx] = probe }
    } else {
        toMutableList().also { it.add(probe) }
    }
    val cap = effectiveCartCap(cartForCap, capIndex)
    val reservedOther = reservedByBatchFor(
        this, probe.variantId, probe.batchOptions, excludeIndex = idx
    )
    if (idx >= 0) {
        val old = this[idx]
        val wanted = old.qty + item.qty
        // Never shrink the existing line because another line took stock.
        val newQty = if (cap != null) wanted.coerceAtMost(maxOf(cap, old.qty)) else wanted
        val merged = reallocateBatchItem(
            probe.copy(
                serialIds = (old.serialIds + item.serialIds).distinct(),
                serials = (old.serials + item.serials).distinct()
            ),
            newQty, reservedOther
        )
        this[idx] = merged
        return if (cap != null && wanted > cap) item.capMessage(cap) else null
    }
    if (cap != null && cap <= 0) return item.capMessage(0.0)
    val cappedQty = if (cap != null) item.qty.coerceAtMost(cap) else item.qty
    add(reallocateBatchItem(item, cappedQty, reservedOther))
    return if (cap != null && item.qty > cap) item.capMessage(cap) else null
}

fun cartItemFrom(product: JSONObject, variant: JSONObject?): CartItem {
    val price = variant?.d("price")?.takeIf { it > 0 } ?: product.d("price")
    // Barcode lookup by IMEI returns variant.matched_serial — carry that unit
    // into the cart so checkout sells exactly the scanned serial.
    val matched = variant?.optJSONObject("matched_serial")
    val matchedText = matched?.s("imei_serial") ?: matched?.s("serial")
        ?: variant?.s("imei_serial")?.takeIf { variant.i("serial_id") > 0 }
    val matchedId = matched?.i("id")?.takeIf { it > 0 }
        ?: variant?.i("serial_id")?.takeIf { it > 0 }
    val matchedStatus = matched?.s("status") ?: variant?.s("serial_status")
    val usable = matchedText != null &&
        (matchedStatus == null || matchedStatus.equals("AVAILABLE", true))
    // Stock cap: variant stock, or available serial count when the
    // variant is serial-tracked. Digital products are exempt.
    val stockCap: Double? = when {
        product.b("is_digital") -> null
        variant != null && variant.i("serial_count") > 0 ->
            minOf(variant.d("stock"), variant.i("available_serial_count").toDouble())
        variant != null -> variant.d("stock")
        product.has("stock") -> product.d("stock")
        else -> null
    }
    return CartItem(
        productId = product.i("id"),
        variantId = variant?.i("id")?.takeIf { it > 0 },
        productName = product.s("name") ?: product.s("product_name") ?: "-",
        variantName = variant?.s("variant_name") ?: variant?.s("name"),
        sku = variant?.s("sku") ?: product.s("sku"),
        qty = 1.0,
        unitPrice = price,
        serialIds = if (usable && matchedId != null) listOf(matchedId) else emptyList(),
        serials = if (usable && matchedText != null) listOf(matchedText) else emptyList(),
        stockCap = stockCap
    )
}

suspend fun loadBanks(): List<Pair<Int, String>> {
    return try {
        jsonListOf(Api.getRoute("banks")).mapNotNull { b ->
            val id = b.i("id")
            if (id > 0) id to (b.s("name") ?: b.s("bank_name") ?: b.s("account_name") ?: "Bank $id")
            else null
        }
    } catch (e: Exception) {
        emptyList()
    }
}

@Composable
fun VariantPickerDialog(
    product: JSONObject,
    variants: List<JSONObject>,
    onPick: (JSONObject) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(product.s("name") ?: "Choose variant", fontWeight = FontWeight.Bold)
        },
        text = {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(variants.size) { idx ->
                    val v = variants[idx]
                    AppCard(onClick = { onPick(v) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    v.s("variant_name") ?: v.s("name") ?: "-",
                                    fontWeight = FontWeight.SemiBold, color = Ink
                                )
                                v.s("sku")?.let { Text("SKU: $it", color = Grey, fontSize = 12.sp) }
                                Spacer(Modifier.height(4.dp))
                                StockBadge(v.d("stock"))
                            }
                            Text(rs(v.d("price")), fontWeight = FontWeight.Bold, color = Blue)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Customer picker rule: pick an existing ERP customer, OR walk-in/new
 * with name + phone required, address + email optional, and a
 * "Save as customer" option. onPick(id, name, phone, address, email);
 * id null = walk-in (not saved).
 */
@Composable
fun CustomerPickerDialog(
    onPick: (Int?, String, String?, String?, String?) -> Unit,
    onDismiss: () -> Unit,
    previewRows: List<JSONObject>? = null
) {
    var search by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf(previewRows ?: emptyList()) }
    var loading by remember { mutableStateOf(previewRows == null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var newAddress by remember { mutableStateOf("") }
    var newEmail by remember { mutableStateOf("") }
    var saveAsCustomer by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        error = null
        try {
            val q = StringBuilder("customers?page=1&per_page=30")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            val data = Api.get(q.toString())
            rows = jsonListOf(data).ifEmpty { (data as? JSONObject)?.arr("items") ?: emptyList() }
        } catch (e: Exception) {
            error = e.message ?: "Failed to load customers."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(search) {
        if (previewRows != null) return@LaunchedEffect
        delay(300)
        load()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select customer", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (showQuickAdd) {
                    FormField("Customer name *", newName, { newName = it })
                    Spacer(Modifier.height(10.dp))
                    FormField("Phone *", newPhone, { newPhone = it }, keyboardType = KeyboardType.Phone)
                    Spacer(Modifier.height(10.dp))
                    FormField("Address (optional)", newAddress, { newAddress = it })
                    Spacer(Modifier.height(10.dp))
                    FormField("Email (optional)", newEmail, { newEmail = it }, keyboardType = KeyboardType.Email)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = saveAsCustomer, onCheckedChange = { saveAsCustomer = it })
                        Text("Save as customer", color = Ink, fontWeight = FontWeight.SemiBold)
                    }
                    if (!saveAsCustomer) {
                        Text("Walk-in only: name and phone go on this bill, no customer record is created.", color = Grey, fontSize = 12.sp)
                    }
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        MessageBanner(error, isError = true)
                    }
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(
                        if (saveAsCustomer) "Save & Select" else "Use walk-in customer",
                        onClick = {
                            if (newName.isBlank()) {
                                error = "Enter the customer name."
                                return@PrimaryButton
                            }
                            if (newPhone.isBlank()) {
                                error = "Enter the customer phone number."
                                return@PrimaryButton
                            }
                            if (!saveAsCustomer) {
                                onPick(null, newName.trim(), newPhone.trim(),
                                    newAddress.trim().ifBlank { null },
                                    newEmail.trim().ifBlank { null })
                                return@PrimaryButton
                            }
                            saving = true
                            error = null
                            scope.launch {
                                try {
                                    val body = JSONObject()
                                        .put("name", newName.trim())
                                        .put("customer_name", newName.trim())
                                        .put("phone", newPhone.trim())
                                        .put("address", newAddress.trim())
                                        .put("email", newEmail.trim())
                                    // pos/quick-customer: duplicate phone selects
                                    // the existing customer. Fall back to the
                                    // plain create on older servers.
                                    val resp = try {
                                        Api.postRoute("pos/quick-customer", body)
                                    } catch (e: ApiException) {
                                        if (e.code == 404) Api.postRoute("customers", body) else throw e
                                    }
                                    val obj = objOf(resp, "customer")
                                    val id = idOf(resp, "customer")
                                    onPick(
                                        if (id > 0) id else null,
                                        obj.s("name") ?: obj.s("customer_name") ?: newName.trim(),
                                        obj.s("phone") ?: newPhone.trim(),
                                        obj.s("address") ?: newAddress.trim().ifBlank { null },
                                        obj.s("email") ?: newEmail.trim().ifBlank { null }
                                    )
                                } catch (e: Exception) {
                                    error = e.message ?: "Could not add customer."
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        loading = saving
                    )
                    TextButton(onClick = { showQuickAdd = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("Back to list")
                    }
                } else {
                    SearchField(search, { search = it }, "Search customer / phone...")
                    Spacer(Modifier.height(10.dp))
                    AppCard(onClick = { showQuickAdd = true; saveAsCustomer = false; error = null }) {
                        Column {
                            Text("Walk-in / New customer", fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("Name + phone required, address + email optional", color = Grey, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    when {
                        loading -> Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = Blue)
                        }
                        error != null -> MessageBanner(error, isError = true)
                        rows.isEmpty() -> EmptyBox("No customers found")
                        else -> LazyColumn(
                            Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(rows.size) { idx ->
                                val c = rows[idx]
                                AppCard(onClick = { onPick(c.i("id"), c.s("name") ?: "-", c.s("phone"), c.s("address"), c.s("email")) }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                c.s("name") ?: "-",
                                                fontWeight = FontWeight.SemiBold, color = Ink,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                            c.s("phone")?.let { Text(it, color = Grey, fontSize = 12.sp) }
                                        }
                                        if (c.d("due") > 0) Badge("Due ${rs(c.d("due"))}", RedLight, Red)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showQuickAdd = true; error = null },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Walk-in / New customer", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/**
 * Live product suggestion dropdown for purchase / quotation add-item
 * search. Plain Column with its own scroll — a nested LazyColumn inside
 * the page LazyColumn measured to zero height, so suggestions never showed.
 */
@Composable
fun ProductSuggestions(
    products: List<JSONObject>,
    searching: Boolean,
    query: String,
    showCost: Boolean = false,
    onPick: (JSONObject) -> Unit
) {
    if (query.isBlank()) return
    Spacer(Modifier.height(8.dp))
    when {
        searching -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(color = Blue, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Searching...", color = Grey, fontSize = 13.sp)
        }
        products.isEmpty() -> AppCard {
            Text(
                "No products found for \"${query.trim()}\". Check the name, SKU or barcode.",
                color = Grey, fontSize = 13.sp
            )
        }
        else -> Column(
            Modifier.fillMaxWidth().heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            products.forEach { product ->
                AppCard(onClick = { onPick(product) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NetworkImage(product.s("image_url"), 48.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                product.s("name") ?: product.s("product_name") ?: "-",
                                fontWeight = FontWeight.SemiBold, color = Ink,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                            val sku = product.s("sku") ?: product.s("barcode")
                            if (!sku.isNullOrBlank()) {
                                Text(
                                    "SKU / Barcode: $sku", color = Grey, fontSize = 12.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            StockBadge(product.d("stock"))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                rs(product.d("price")), fontWeight = FontWeight.Bold,
                                color = Blue, maxLines = 1, softWrap = false
                            )
                            if (showCost && product.d("cost_price") > 0) {
                                Text(
                                    "Cost ${rs(product.d("cost_price"))}",
                                    color = Grey, fontSize = 11.sp,
                                    maxLines = 1, softWrap = false
                                )
                            }
                            Text("Tap to add", color = Grey, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}
