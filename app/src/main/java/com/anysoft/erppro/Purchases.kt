@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Purchase payment methods (web codes): cash / bank / cheque / credit. */
val PURCHASE_METHODS = listOf(1 to "Cash", 3 to "Bank", 4 to "Cheque", 6 to "Credit")

fun purchaseMethodName(code: Int): String = when (code) {
    1 -> "cash"
    3 -> "bank"
    4 -> "cheque"
    6 -> "credit"
    else -> "cash"
}

fun purchaseMethodCode(raw: String?): Int = when (raw?.lowercase()) {
    "bank", "3", "bank transfer" -> 3
    "cheque", "check", "4" -> 4
    "credit", "6" -> 6
    else -> 1
}

data class PurchaseLine(
    val key: Long,
    val productId: Int = 0,
    val variantId: Int,
    val productName: String,
    val variantName: String? = null,
    val sku: String? = null,
    val qty: String = "1",
    val cost: String = "",
    val sellingPrice: String = "",
    val warrantyDays: String = "",
    val expiryDate: String = "",
    val serials: List<String> = emptyList()
) {
    val qtyValue: Double get() = parseAmount(qty)
    val lineTotal: Double get() = qtyValue * parseAmount(cost)
    val displayName: String
        get() = if (variantName.isNullOrBlank() || variantName.equals("Default", true)) productName
        else "$productName - $variantName"
}

/** Supplier search + quick-add (purchases/quick-supplier). */
@Composable
fun SupplierPickerDialog(
    onPick: (Int, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showQuickAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newPhone by remember { mutableStateOf("") }
    var newCompany by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        error = null
        try {
            val q = StringBuilder("suppliers?page=1&per_page=30")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            val data = Api.get(q.toString())
            rows = jsonListOf(data).ifEmpty { (data as? JSONObject)?.arr("items") ?: emptyList() }
        } catch (e: Exception) {
            error = e.message ?: "Failed to load suppliers."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(search) {
        delay(300)
        load()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select supplier", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                if (showQuickAdd) {
                    FormField("Supplier name *", newName, { newName = it })
                    Spacer(Modifier.height(10.dp))
                    FormField("Phone *", newPhone, { newPhone = it }, keyboardType = KeyboardType.Phone)
                    Spacer(Modifier.height(10.dp))
                    FormField("Company name", newCompany, { newCompany = it })
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        MessageBanner(error, isError = true)
                    }
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton(
                        "Add & Select",
                        onClick = {
                            if (newName.isBlank() || newPhone.isBlank()) {
                                error = "Enter supplier name and phone."
                                return@PrimaryButton
                            }
                            saving = true
                            error = null
                            scope.launch {
                                try {
                                    val body = JSONObject()
                                        .put("name", newName.trim())
                                        .put("supplier_name", newName.trim())
                                        .put("phone", newPhone.trim())
                                        .put("company_name", newCompany.trim())
                                    val resp = try {
                                        Api.postRoute("purchases/quick-supplier", body)
                                    } catch (e: ApiException) {
                                        if (e.code == 404) Api.postRoute("suppliers", body) else throw e
                                    }
                                    val obj = objOf(resp, "supplier")
                                    val id = idOf(resp, "supplier")
                                    if (id > 0) {
                                        onPick(id, obj.s("name") ?: newName.trim(), obj.s("phone") ?: newPhone.trim())
                                    } else {
                                        error = "Supplier was saved but no id came back. Search and select it."
                                        showQuickAdd = false
                                        load()
                                    }
                                } catch (e: Exception) {
                                    error = e.message ?: "Could not add supplier."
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
                    SearchField(search, { search = it }, "Search supplier / phone...")
                    Spacer(Modifier.height(10.dp))
                    when {
                        loading -> Row(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.Center
                        ) { CircularProgressIndicator(color = Blue) }
                        error != null -> MessageBanner(error, isError = true)
                        rows.isEmpty() -> EmptyBox("No suppliers found")
                        else -> LazyColumn(
                            Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(rows.size) { idx ->
                                val supplier = rows[idx]
                                AppCard(onClick = {
                                    onPick(
                                        supplier.i("id"),
                                        supplier.s("name") ?: "-",
                                        supplier.s("phone")
                                    )
                                }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AvatarCircle(supplier.s("name"), 40.dp)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                supplier.s("name") ?: "-",
                                                fontWeight = FontWeight.SemiBold, color = Ink,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = listOfNotNull(
                                                supplier.s("company_name"), supplier.s("phone")
                                            ).joinToString("  •  ")
                                            if (meta.isNotBlank()) {
                                                Text(meta, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (supplier.d("due") > 0) {
                                            Badge("Due ${rs(supplier.d("due"))}", RedLight, Red)
                                        }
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
                        Text("Quick add supplier", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Split payment rows editor shared by purchase form + return refunds. */
@Composable
fun PurchasePaymentRows(
    payments: MutableList<PaymentRow>,
    banks: List<Pair<Int, String>>,
    total: Double,
    allowCredit: Boolean,
    nextId: () -> Long
) {
    val methods = if (allowCredit) PURCHASE_METHODS else PURCHASE_METHODS.filter { it.first != 6 }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        payments.forEachIndexed { idx, row ->
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.weight(1.2f)) {
                            IdDropdown(
                                "Method", methods, row.method,
                                onSelect = { picked ->
                                    payments[idx] = row.copy(
                                        method = picked ?: 1,
                                        bankId = row.bankId ?: banks.firstOrNull()?.first,
                                        chequeDate = row.chequeDate.ifBlank { todayIso() }
                                    )
                                },
                                allowNone = false
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Amount", row.amount, {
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
                    if (row.method in listOf(3, 4)) {
                        if (banks.isNotEmpty()) {
                            IdDropdown(
                                "Bank account", banks, row.bankId,
                                onSelect = { payments[idx] = row.copy(bankId = it) },
                                allowNone = false
                            )
                        } else {
                            Text("No bank accounts loaded from server.", color = Amber, fontSize = 12.sp)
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
                                DateField("Cheque date", row.chequeDate, {
                                    payments[idx] = row.copy(chequeDate = it)
                                })
                            }
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = {
                val paidSoFar = payments.sumOf { parseAmount(it.amount) }
                val remainingNow = (total - paidSoFar).coerceAtLeast(0.0)
                val used = payments.map { it.method }.toSet()
                val nextMethod = methods.map { it.first }
                    .firstOrNull { it != 6 && it !in used } ?: 1
                payments.add(
                    PaymentRow(
                        id = nextId(), method = nextMethod,
                        amount = if (remainingNow > 0.005) fmtInput(remainingNow) else "0",
                        bankId = banks.firstOrNull()?.first,
                        chequeDate = todayIso()
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add payment", fontWeight = FontWeight.Bold)
        }
    }
}

fun paymentRowsJson(rows: List<PaymentRow>): JSONArray {
    val arr = JSONArray()
    rows.filter { parseAmount(it.amount) > 0 }.forEach { row ->
        val o = JSONObject()
            .put("method", purchaseMethodName(row.method))
            .put("amount", parseAmount(row.amount))
        if (row.method in listOf(3, 4) && row.bankId != null) {
            o.put("bank_account_id", row.bankId)
        }
        if (row.method == 4) {
            o.put("cheque_no", row.chequeNo.trim())
            o.put("cheque_date", row.chequeDate.ifBlank { todayIso() })
        }
        arr.put(o)
    }
    return arr
}

/**
 * Add / edit purchase: supplier picker + quick-add, item rows (variant
 * search/scan/quick product, qty/cost/selling/warranty/expiry, serial/IMEI
 * per unit), split payments cash/bank/cheque/credit and totals.
 * Permission-gated by the caller (add_purchase / edit_purchase).
 */
@Composable
fun PurchaseFormScreen(purchaseId: Int?, onSaved: (Int?) -> Unit) {
    var loading by remember { mutableStateOf(purchaseId != null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var supplierId by remember { mutableStateOf<Int?>(null) }
    var supplierName by remember { mutableStateOf("Select supplier") }
    var supplierPhone by remember { mutableStateOf<String?>(null) }
    var showSupplierPicker by remember { mutableStateOf(false) }
    var purchaseNo by remember { mutableStateOf("") }
    var purchaseDate by remember { mutableStateOf(todayIso()) }
    var hasReturns by remember { mutableStateOf(false) }
    val lines = remember { mutableStateListOf<PurchaseLine>() }
    var nextLineKey by remember { mutableStateOf(1L) }
    var search by remember { mutableStateOf("") }
    var products by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var pickerProduct by remember { mutableStateOf<JSONObject?>(null) }
    var pickerVariants by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var showQuickProduct by remember { mutableStateOf(false) }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    val payments = remember {
        mutableStateListOf(PaymentRow(id = 1L, method = 1, chequeDate = todayIso()))
    }
    var nextPaymentId by remember { mutableStateOf(2L) }
    val scope = rememberCoroutineScope()

    val grandTotal = lines.sumOf { it.lineTotal }
    val paidTotal = payments.filter { it.method != 6 }.sumOf { parseAmount(it.amount) }
    val creditTotal = payments.filter { it.method == 6 }.sumOf { parseAmount(it.amount) }
    val dueAfter = (grandTotal - paidTotal).coerceAtLeast(0.0)

    fun addLine(line: PurchaseLine) {
        val idx = lines.indexOfFirst { it.variantId == line.variantId }
        if (idx >= 0) {
            val old = lines[idx]
            lines[idx] = old.copy(
                qty = fmtInput(old.qtyValue + line.qtyValue).ifBlank { "1" },
                serials = (old.serials + line.serials).distinct()
            )
        } else {
            lines.add(line.copy(key = nextLineKey++))
        }
    }

    fun addVariant(product: JSONObject, variant: JSONObject?, serial: String? = null) {
        val variantId = variant?.i("id")?.takeIf { it > 0 } ?: return
        addLine(
            PurchaseLine(
                key = 0,
                productId = product.i("id"),
                variantId = variantId,
                productName = product.s("name") ?: product.s("product_name") ?: "-",
                variantName = variant.s("variant_name") ?: variant.s("name"),
                sku = variant.s("sku") ?: product.s("sku"),
                qty = "1",
                cost = fmtInput(variant.d("cost_price")),
                sellingPrice = fmtInput(
                    variant.d("price").takeIf { it > 0 } ?: variant.d("selling_price")
                ),
                warrantyDays = fmtInput(variant.d("warranty_days")),
                serials = listOfNotNull(serial)
            )
        )
        message = "Added ${product.s("name") ?: "item"}"
        error = null
    }

    fun addProduct(product: JSONObject) {
        scope.launch {
            try {
                val detail = objOf(Api.get("products/${product.i("id")}"), "product")
                val variants = detail.arr("variants")
                when {
                    variants.isEmpty() -> error = "This product has no variant to purchase."
                    variants.size == 1 -> addVariant(detail, variants[0])
                    else -> {
                        pickerProduct = detail
                        pickerVariants = variants
                    }
                }
                search = ""
                products = emptyList()
            } catch (e: Exception) {
                error = e.message ?: "Could not load product variants."
            }
        }
    }

    val scanItem = rememberBarcodeScanner(
        onResult = { code ->
            scope.launch {
                try {
                    val data = objOf(Api.getRoute("barcode/lookup&code=" + enc(code)))
                    val product = data.optJSONObject("product")
                    val variant = data.optJSONObject("variant")
                    if (product == null || variant == null) {
                        error = "No product found for barcode $code"
                    } else {
                        val matched = variant.optJSONObject("matched_serial")
                        val matchedText = matched?.s("imei_serial") ?: matched?.s("serial")
                        val matchedStatus = matched?.s("status") ?: variant.s("serial_status")
                        if (matchedText != null && matchedStatus != null &&
                            !matchedStatus.equals("AVAILABLE", true)
                        ) {
                            error = "Serial $matchedText is $matchedStatus."
                        } else if (matchedText != null &&
                            lines.any { line -> line.serials.any { it.equals(matchedText, true) } }
                        ) {
                            error = "Serial $matchedText is already on this purchase."
                        } else {
                            addVariant(product, variant, matchedText)
                        }
                    }
                } catch (e: Exception) {
                    error = e.message ?: "Barcode lookup failed for $code"
                }
            }
        },
        onError = { error = it }
    )

    LaunchedEffect(Unit) {
        banks = loadBanks()
        if (payments.isNotEmpty() && payments[0].bankId == null) {
            payments[0] = payments[0].copy(bankId = banks.firstOrNull()?.first)
        }
        if (purchaseId != null) {
            try {
                val detail = objOf(Api.get("purchases/$purchaseId"), "purchase")
                supplierId = detail.i("supplier_id").takeIf { it > 0 }
                supplierName = detail.s("supplier_name") ?: "Select supplier"
                supplierPhone = detail.s("supplier_phone") ?: detail.s("phone")
                purchaseNo = detail.s("purchase_no") ?: detail.s("invoice_no") ?: ""
                purchaseDate = (detail.s("purchase_date") ?: detail.s("created_at") ?: todayIso()).take(10)
                hasReturns = detail.arr("returns").isNotEmpty()
                detail.arr("items").forEach { li ->
                    lines.add(
                        PurchaseLine(
                            key = nextLineKey++,
                            productId = li.i("product_id"),
                            variantId = li.i("variant_id"),
                            productName = li.s("product_name") ?: "-",
                            variantName = li.s("variant_name"),
                            sku = li.s("sku"),
                            qty = fmtInput(li.d("qty").takeIf { it > 0 } ?: li.d("quantity")).ifBlank { "1" },
                            cost = fmtInput(
                                li.d("unit_cost").takeIf { it > 0 }
                                    ?: li.d("purchase_cost").takeIf { it > 0 }
                                    ?: li.d("cost_price")
                            ),
                            sellingPrice = fmtInput(li.d("selling_price")),
                            warrantyDays = fmtInput(li.d("warranty_days")),
                            expiryDate = (li.s("expiry_date") ?: "").take(10),
                            serials = li.arr("serials").mapNotNull {
                                it.s("imei_serial") ?: it.s("serial")
                            }.ifEmpty {
                                li.s("imei_serial")?.split(",")?.map { it.trim() }
                                    ?.filter { it.isNotEmpty() } ?: emptyList()
                            }
                        )
                    )
                }
                val existingPayments = detail.arr("payments").filter {
                    val type = it.s("type") ?: it.s("payment_type")
                    type == null || type == "purchase"
                }
                if (existingPayments.isNotEmpty()) {
                    payments.clear()
                    existingPayments.forEach { pay ->
                        payments.add(
                            PaymentRow(
                                id = nextPaymentId++,
                                method = purchaseMethodCode(pay.s("method") ?: pay.s("payment_method")),
                                amount = fmtInput(pay.d("amount")),
                                bankId = pay.i("bank_account_id").takeIf { it > 0 }
                                    ?: banks.firstOrNull()?.first,
                                chequeNo = pay.s("cheque_no") ?: "",
                                chequeDate = (pay.s("cheque_date") ?: todayIso()).take(10)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Failed to load purchase."
            } finally {
                loading = false
            }
        }
    }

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

    fun save() {
        if (supplierId == null) {
            error = "Select a supplier."
            return
        }
        if (lines.isEmpty()) {
            error = "Add at least one item."
            return
        }
        lines.forEach { line ->
            if (line.qtyValue <= 0) {
                error = "Quantity must be more than zero for ${line.displayName}."
                return
            }
            if (line.serials.size > line.qtyValue) {
                error = "More serials than quantity for ${line.displayName}."
                return
            }
        }
        val allSerials = lines.flatMap { it.serials }
        if (allSerials.size != allSerials.distinctBy { it.lowercase() }.size) {
            error = "The same serial / IMEI is entered more than once."
            return
        }
        if (paidTotal > grandTotal + 0.005) {
            error = "Paid amount is more than the purchase total ${rs(grandTotal)}."
            return
        }
        if (paidTotal + creditTotal > grandTotal + 0.005) {
            error = "Paid + credit is more than the purchase total ${rs(grandTotal)}."
            return
        }
        val missingBank = payments.firstOrNull {
            parseAmount(it.amount) > 0 && it.method in listOf(3, 4) &&
                banks.isNotEmpty() && it.bankId == null
        }
        if (missingBank != null) {
            error = "Select the bank account for the ${paymentMethodLabel(missingBank.method)} payment."
            return
        }
        saving = true
        error = null
        scope.launch {
            try {
                val body = JSONObject()
                    .put("supplier_id", supplierId)
                    .put("purchase_date", purchaseDate.ifBlank { todayIso() })
                    .put("payments", paymentRowsJson(payments))
                if (purchaseNo.isNotBlank()) body.put("purchase_no", purchaseNo.trim())
                if (!(purchaseId != null && hasReturns)) {
                    val itemsJson = JSONArray()
                    lines.forEach { line ->
                        val o = JSONObject()
                            .put("variant_id", line.variantId)
                            .put("qty", line.qtyValue.toInt())
                            .put("cost", parseAmount(line.cost))
                            .put("selling_price", parseAmount(line.sellingPrice))
                            .put("warranty_days", parseAmount(line.warrantyDays).toInt())
                            .put("serials", JSONArray(line.serials))
                        if (line.expiryDate.isNotBlank()) o.put("expiry_date", line.expiryDate)
                        itemsJson.put(o)
                    }
                    body.put("items", itemsJson)
                }
                val resp = if (purchaseId == null) {
                    Api.postRoute("purchases", body)
                } else {
                    Api.putRoute("purchases/$purchaseId", body)
                }
                onSaved(idOf(resp, "purchase").takeIf { it > 0 } ?: purchaseId)
            } catch (e: Exception) {
                error = e.message ?: "Could not save purchase."
            } finally {
                saving = false
            }
        }
    }

    if (showSupplierPicker) {
        SupplierPickerDialog(
            onPick = { id, name, phone ->
                supplierId = id
                supplierName = name
                supplierPhone = phone
                showSupplierPicker = false
            },
            onDismiss = { showSupplierPicker = false }
        )
    }
    pickerProduct?.let { product ->
        VariantPickerDialog(
            product = product,
            variants = pickerVariants,
            onPick = { variant ->
                addVariant(product, variant)
                pickerProduct = null
            },
            onDismiss = { pickerProduct = null }
        )
    }
    if (showQuickProduct) {
        QuickPurchaseProductDialog(
            onCreated = { line ->
                addLine(line)
                showQuickProduct = false
                message = "Added ${line.displayName}"
            },
            onDismiss = { showQuickProduct = false }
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
        if (error != null) item { MessageBanner(error, isError = true) }
        if (message != null && error == null) item { MessageBanner(message, isError = false) }
        if (hasReturns) {
            item {
                MessageBanner(
                    "This purchase has returns, so items cannot be edited. " +
                        "Supplier, date and payments can still be changed.",
                    isError = false
                )
            }
        }
        item {
            AppCard(onClick = { showSupplierPicker = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(BlueLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Store, contentDescription = null, tint = Blue, modifier = Modifier.size(23.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Supplier *", color = Grey, fontSize = 12.sp)
                        Text(supplierName, fontWeight = FontWeight.Bold, color = Ink)
                        supplierPhone?.let { Text(it, color = Grey, fontSize = 12.sp) }
                    }
                    Text("Change", color = Blue, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            FormField(
                                "Purchase no (optional)", purchaseNo, { purchaseNo = it },
                                placeholder = "Auto if blank"
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            DateField("Purchase date", purchaseDate, { purchaseDate = it })
                        }
                    }
                }
            }
        }
        item { SectionTitle("Items (${lines.size})") }
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        SearchField(search, { search = it }, "Search product / SKU / IMEI...")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { scanItem() },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue),
                        modifier = Modifier.height(56.dp)
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan item")
                    }
                }
                if (searching) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
                            val product = products[idx]
                            AppCard(onClick = { addProduct(product) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NetworkImage(product.s("image_url"), 44.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            product.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis
                                        )
                                        product.s("sku")?.let {
                                            Text("SKU: $it", color = Grey, fontSize = 12.sp)
                                        }
                                        StockBadge(product.d("stock"))
                                    }
                                    Text(rs(product.d("price")), fontWeight = FontWeight.Bold, color = Blue)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showQuickProduct = true },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Quick add product", fontWeight = FontWeight.Bold)
                }
            }
        }
        if (lines.isEmpty()) {
            item { AppCard { EmptyBox("No items yet. Search, scan or quick-add a product.") } }
        } else {
            items(lines.size) { idx ->
                val line = lines[idx]
                AppCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    line.displayName, fontWeight = FontWeight.SemiBold, color = Ink,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                line.sku?.let { Text("SKU: $it", color = Grey, fontSize = 12.sp) }
                            }
                            Text(rs(line.lineTotal), fontWeight = FontWeight.Bold, color = Blue)
                            IconButton(onClick = { lines.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove item", tint = Red)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.weight(1f)) {
                                AmountField("Qty", line.qty, {
                                    if (idx in lines.indices) lines[idx] = lines[idx].copy(qty = it)
                                })
                            }
                            Box(Modifier.weight(1f)) {
                                AmountField("Cost (Rs.)", line.cost, {
                                    if (idx in lines.indices) lines[idx] = lines[idx].copy(cost = it)
                                })
                            }
                            Box(Modifier.weight(1f)) {
                                AmountField("Selling (Rs.)", line.sellingPrice, {
                                    if (idx in lines.indices) lines[idx] = lines[idx].copy(sellingPrice = it)
                                })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.weight(1f)) {
                                AmountField("Warranty (days)", line.warrantyDays, {
                                    if (idx in lines.indices) lines[idx] = lines[idx].copy(warrantyDays = it)
                                })
                            }
                            Box(Modifier.weight(1f)) {
                                DateField(
                                    "Expiry date", line.expiryDate,
                                    { date ->
                                        if (idx in lines.indices) {
                                            lines[idx] = lines[idx].copy(expiryDate = date)
                                        }
                                    },
                                    allowClear = true
                                )
                            }
                        }
                        SerialEntryList(
                            serials = line.serials,
                            expectedCount = line.qtyValue.toInt(),
                            onChange = { updated ->
                                if (idx in lines.indices) {
                                    lines[idx] = lines[idx].copy(serials = updated)
                                }
                            }
                        )
                    }
                }
            }
        }
        item { SectionTitle("Payment (split)") }
        item {
            PurchasePaymentRows(
                payments = payments,
                banks = banks,
                total = grandTotal,
                allowCredit = true,
                nextId = { nextPaymentId++ }
            )
        }
        item {
            AppCard {
                Column {
                    Text("Totals", fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                    Spacer(Modifier.height(6.dp))
                    KeyValue("Grand total", rs(grandTotal), Blue, bold = true)
                    KeyValue("Paid now", rs(paidTotal), Green, bold = true)
                    if (creditTotal > 0) KeyValue("Credit", rs(creditTotal), Amber, bold = true)
                    KeyValue(
                        "Due after purchase", rs(dueAfter),
                        if (dueAfter > 0) Red else Green, bold = true
                    )
                }
            }
        }
        item {
            PrimaryButton(
                if (purchaseId == null) "Save Purchase  •  ${rs(grandTotal)}"
                else "Save Changes  •  ${rs(grandTotal)}",
                onClick = { save() },
                loading = saving
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickPurchaseProductDialog(
    onCreated: (PurchaseLine) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var selling by remember { mutableStateOf("") }
    var warranty by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Quick add product", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FormField("Product name *", name, { name = it })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        AmountField("Cost (Rs.)", cost, { cost = it })
                    }
                    Box(Modifier.weight(1f)) {
                        AmountField("Selling (Rs.)", selling, { selling = it })
                    }
                }
                AmountField("Warranty (days)", warranty, { warranty = it })
                Text(
                    "Stock is added by this purchase, so the new product starts at zero.",
                    color = Grey, fontSize = 12.sp
                )
                if (error != null) MessageBanner(error, isError = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Enter the product name."
                        return@Button
                    }
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("name", name.trim())
                                .put("product_name", name.trim())
                                .put("cost_price", parseAmount(cost))
                                .put("selling_price", parseAmount(selling))
                                .put("stock", 0)
                                .put("warranty_days", parseAmount(warranty).toInt())
                            val resp = Api.postRoute("purchases/quick-product", body)
                            val obj = objOf(resp, "product")
                            val variantId = obj.i("variant_id").takeIf { it > 0 }
                                ?: obj.arr("variants").firstOrNull()?.i("id") ?: 0
                            if (variantId <= 0) {
                                error = "Product was created but no variant came back. Search and add it."
                            } else {
                                onCreated(
                                    PurchaseLine(
                                        key = 0,
                                        productId = obj.i("id"),
                                        variantId = variantId,
                                        productName = obj.s("name") ?: name.trim(),
                                        sku = obj.s("sku"),
                                        qty = "1",
                                        cost = cost,
                                        sellingPrice = selling,
                                        warrantyDays = warranty
                                    )
                                )
                            }
                        } catch (e: Exception) {
                            error = e.message ?: "Could not create product."
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Add Product")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        }
    )
}

/** Purchase detail with edit / return / payment / cancel / delete actions. */
@Composable
fun PurchaseDetailScreen(
    purchaseId: Int,
    onEdit: (Int) -> Unit,
    onDeleted: () -> Unit
) {
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var showReturn by remember { mutableStateOf(false) }
    var showPayment by remember { mutableStateOf(false) }
    var showCancel by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (data == null) loading = true
        error = null
        try {
            data = objOf(Api.get("purchases/$purchaseId"), "purchase")
        } catch (e: Exception) {
            error = e.message ?: "Failed to load purchase."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(purchaseId) { load() }

    if (showReturn && data != null) {
        PurchaseReturnScreen(
            purchase = data!!,
            onDone = { msg ->
                showReturn = false
                message = msg
                messageIsError = false
                scope.launch { load() }
            },
            onBack = { showReturn = false }
        )
        return
    }
    if (showPayment && data != null) {
        PurchasePaymentDialog(
            purchase = data!!,
            onDone = { msg ->
                showPayment = false
                message = msg
                messageIsError = false
                scope.launch { load() }
            },
            onDismiss = { showPayment = false }
        )
    }
    if (showCancel) {
        ConfirmDialog(
            title = "Cancel purchase?",
            message = "Purchase ${data?.s("purchase_no") ?: data?.s("invoice_no") ?: purchaseId} " +
                "will be cancelled and stock, serials and payments reversed by the server.",
            confirmLabel = "Cancel Purchase",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("purchases/$purchaseId")
                        showCancel = false
                        message = "Purchase cancelled."
                        messageIsError = false
                        load()
                    } catch (e: Exception) {
                        showCancel = false
                        message = e.message ?: "Could not cancel purchase."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { showCancel = false }
        )
    }
    if (showDelete) {
        ConfirmDialog(
            title = "Delete purchase?",
            message = "Purchase ${data?.s("purchase_no") ?: data?.s("invoice_no") ?: purchaseId} " +
                "will be permanently deleted. This cannot be undone.",
            confirmLabel = "Delete",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("purchases/$purchaseId&action=delete")
                        showDelete = false
                        onDeleted()
                    } catch (e: Exception) {
                        showDelete = false
                        message = e.message ?: "Could not delete purchase."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { showDelete = false }
        )
    }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> {
                val purchase = data!!
                val due = purchase.d("due")
                val isVoid = purchase.s("status")?.lowercase() == "void" ||
                    purchase.i("payment_status") == 3
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(4.dp)) }
                    if (message != null) item { MessageBanner(message, messageIsError) }
                    item {
                        val actions = mutableListOf<Triple<String, Boolean, () -> Unit>>()
                        if (!isVoid && hasPerm("edit_purchase")) {
                            actions.add(Triple("Edit", false) { onEdit(purchaseId) })
                        }
                        if (!isVoid && hasAnyPerm("view_purchases", "add_purchase")) {
                            actions.add(Triple("Return", false) { showReturn = true })
                        }
                        if (!isVoid && due > 0 &&
                            hasAnyPerm("pay_supplier", "add_purchase", "view_purchases")
                        ) {
                            actions.add(Triple("Pay Supplier", false) { showPayment = true })
                        }
                        if (!isVoid && hasPerm("cancel_purchase")) {
                            actions.add(Triple("Cancel", true) { showCancel = true })
                        }
                        if (hasPerm("delete_purchase")) {
                            actions.add(Triple("Delete", true) { showDelete = true })
                        }
                        if (actions.isNotEmpty()) ActionRow(actions)
                    }
                    item {
                        GradientHeaderCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "PURCHASE", color = Color(0xFFCFE2FC),
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        purchase.s("purchase_no") ?: purchase.s("invoice_no")
                                            ?: "#${purchase.i("id")}",
                                        fontWeight = FontWeight.ExtraBold, fontSize = 17.sp,
                                        color = Color.White, maxLines = 1, softWrap = false
                                    )
                                    Text(
                                        prettyDate(purchase.s("purchase_date") ?: purchase.s("created_at")),
                                        color = Color(0xFFCFE2FC), fontSize = 13.sp
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        rs(purchase.d("grand_total")),
                                        fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, maxLines = 1, softWrap = false,
                                        color = Color.White
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StatusBadge(purchase.s("status"))
                                }
                            }
                        }
                    }
                    item {
                        AppCard {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AvatarCircle(purchase.s("supplier_name"))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            purchase.s("supplier_name") ?: "-",
                                            fontWeight = FontWeight.Bold, color = Ink, fontSize = 16.sp
                                        )
                                        purchase.s("company_name")?.let {
                                            Text(it, color = Grey, fontSize = 13.sp)
                                        }
                                        (purchase.s("supplier_phone") ?: purchase.s("phone"))?.let {
                                            Text(it, color = Grey, fontSize = 13.sp)
                                        }
                                    }
                                    if (due > 0) Badge("Due ${rs(due)}", RedLight, Red)
                                    else Badge("Paid", GreenLight, Green)
                                }
                            }
                        }
                    }
                    val lineItems = purchase.arr("items")
                    item { SectionTitle("Items (${lineItems.size})") }
                    if (lineItems.isEmpty()) {
                        item { AppCard { EmptyBox("No items") } }
                    } else {
                        items(lineItems.size) { idx ->
                            val li = lineItems[idx]
                            val lineQty = li.d("qty").takeIf { it > 0 } ?: li.d("quantity")
                            val lineTotal = li.d("total_cost").takeIf { it > 0 }
                                ?: li.d("total_price")
                            val lineUnit = li.d("unit_cost").takeIf { it > 0 }
                                ?: li.d("purchase_cost").takeIf { it > 0 }
                                ?: if (lineQty > 0) lineTotal / lineQty else 0.0
                            AppCard {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                li.s("product_name") ?: "-",
                                                fontWeight = FontWeight.SemiBold, color = Ink
                                            )
                                            val meta = listOfNotNull(
                                                li.s("variant_name")?.takeIf {
                                                    !it.equals("Default", true)
                                                },
                                                li.s("sku")?.let { "SKU $it" }
                                            ).joinToString("  •  ")
                                            if (meta.isNotBlank()) {
                                                Text(meta, color = Grey, fontSize = 12.sp)
                                            }
                                            Text(
                                                "${qty(lineQty)} x ${rs(lineUnit)}",
                                                color = Grey, fontSize = 13.sp
                                            )
                                            if (li.d("selling_price") > 0) {
                                                Text(
                                                    "Selling ${rs(li.d("selling_price"))}" +
                                                        if (li.i("warranty_days") > 0) {
                                                            "  •  Warranty ${li.i("warranty_days")} days"
                                                        } else "",
                                                    color = Grey, fontSize = 12.sp
                                                )
                                            }
                                            li.optJSONObject("batch")?.let { batch ->
                                                Text(
                                                    "Batch ${batch.s("batch_no") ?: "-"}: " +
                                                        "${qty(batch.d("remaining_qty"))} left",
                                                    color = Grey, fontSize = 12.sp
                                                )
                                            }
                                        }
                                        Text(rs(lineTotal), fontWeight = FontWeight.Bold, color = Ink)
                                    }
                                    val serials = li.arr("serials")
                                    if (serials.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        SerialListView(serials)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        AppCard {
                            Column {
                                Text("Summary", fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                                Spacer(Modifier.height(6.dp))
                                KeyValue("Grand total", rs(purchase.d("grand_total")), Ink, bold = true)
                                KeyValue("Paid", rs(purchase.d("paid_amount")), Green)
                                if (purchase.d("refund_received") > 0) {
                                    KeyValue("Refunded", rs(purchase.d("refund_received")), Amber)
                                }
                                KeyValue(
                                    "Due", rs(due),
                                    if (due > 0) Red else Green, bold = true
                                )
                            }
                        }
                    }
                    val payments = purchase.arr("payments")
                    item { SectionTitle("Payments (${payments.size})") }
                    if (payments.isEmpty()) {
                        item { AppCard { EmptyBox("No payments recorded") } }
                    } else {
                        items(payments.size) { idx ->
                            val pay = payments[idx]
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            (pay.s("method") ?: pay.s("payment_method") ?: "payment")
                                                .replaceFirstChar { it.uppercase() } +
                                                (pay.s("type")?.let { "  •  $it" } ?: ""),
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        val meta = listOfNotNull(
                                            pay.s("bank_name"),
                                            pay.s("cheque_no")?.let { "Cheque $it" },
                                            pay.s("created_at")?.let { prettyDateTime(it) }
                                        ).joinToString("  •  ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, color = Grey, fontSize = 12.sp)
                                        }
                                    }
                                    Text(rs(pay.d("amount")), fontWeight = FontWeight.Bold, color = Green)
                                }
                            }
                        }
                    }
                    val returns = purchase.arr("returns")
                    if (returns.isNotEmpty()) {
                        item { SectionTitle("Returns (${returns.size})") }
                        items(returns.size) { idx ->
                            val ret = returns[idx]
                            AppCard {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                ret.s("return_no") ?: "Return #${ret.i("id")}",
                                                fontWeight = FontWeight.SemiBold, color = Ink
                                            )
                                            Text(
                                                prettyDate(ret.s("return_date")),
                                                color = Grey, fontSize = 12.sp
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(rs(ret.d("grand_total")), fontWeight = FontWeight.Bold, color = Amber)
                                            Text(
                                                "Refund ${rs(ret.d("refund_amount"))}",
                                                color = Grey, fontSize = 12.sp
                                            )
                                        }
                                    }
                                    ret.arr("items").forEach { ri ->
                                        Text(
                                            "• ${ri.s("product_name") ?: "-"} x${qty(ri.d("quantity"))}" +
                                                (ri.s("imei_serial")?.let { "  •  $it" } ?: ""),
                                            color = Grey, fontSize = 12.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

/** Pay against one purchase invoice (capped at its due by the server). */
@Composable
fun PurchasePaymentDialog(
    purchase: JSONObject,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val purchaseId = purchase.i("id")
    val due = purchase.d("due")
    var amount by remember { mutableStateOf(fmtInput(due.coerceAtLeast(0.0))) }
    var method by remember { mutableStateOf("cash") }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var bankId by remember { mutableStateOf<Int?>(null) }
    var chequeNo by remember { mutableStateOf("") }
    var chequeDate by remember { mutableStateOf(todayIso()) }
    var note by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        banks = loadBanks()
        bankId = banks.firstOrNull()?.first
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Pay supplier", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KeyValue(
                    purchase.s("purchase_no") ?: purchase.s("invoice_no") ?: "Purchase",
                    "Due ${rs(due)}", if (due > 0) Red else Green, bold = true
                )
                AmountField("Amount (Rs.) *", amount, { amount = it })
                ChoiceChips(listOf("cash", "bank", "cheque"), method) { method = it }
                if (method in listOf("bank", "cheque") && banks.isNotEmpty()) {
                    IdDropdown("Bank account", banks, bankId, { bankId = it }, allowNone = false)
                }
                if (method == "cheque") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            FormField("Cheque no", chequeNo, { chequeNo = it })
                        }
                        Box(Modifier.weight(1f)) {
                            DateField("Cheque date", chequeDate, { chequeDate = it })
                        }
                    }
                }
                FormField("Note", note, { note = it })
                if (error != null) MessageBanner(error, isError = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = parseAmount(amount)
                    if (amt <= 0) {
                        error = "Enter an amount greater than zero."
                        return@Button
                    }
                    if (due > 0 && amt > due + 0.005) {
                        error = "Amount is more than the due ${rs(due)}."
                        return@Button
                    }
                    if (method in listOf("bank", "cheque") && banks.isNotEmpty() && bankId == null) {
                        error = "Select the bank account."
                        return@Button
                    }
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("amount", amt)
                                .put("method", method)
                            if (method in listOf("bank", "cheque") && bankId != null) {
                                body.put("bank_account_id", bankId)
                            }
                            if (method == "cheque") {
                                body.put("cheque_no", chequeNo.trim())
                                body.put("cheque_date", chequeDate.ifBlank { todayIso() })
                            }
                            if (note.isNotBlank()) body.put("note", note.trim())
                            Api.postRoute("purchases/$purchaseId/payment", body)
                            onDone("Payment of ${rs(amt)} recorded.")
                        } catch (e: Exception) {
                            error = e.message ?: "Payment failed."
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Record Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        }
    )
}

/**
 * Purchase return: return qty per item, serial checkboxes for serialised
 * units, refund split cash/bank/cheque with the remainder as debt adjustment.
 */
@Composable
fun PurchaseReturnScreen(
    purchase: JSONObject,
    onDone: (String) -> Unit,
    onBack: () -> Unit
) {
    val purchaseId = purchase.i("id")
    val lineItems = purchase.arr("items")
    val returnQty = remember {
        mutableStateListOf<Double>().apply { repeat(lineItems.size) { add(0.0) } }
    }
    val returnCost = remember {
        mutableStateListOf<String>().apply {
            lineItems.forEach { li ->
                add(
                    fmtInput(
                        li.d("unit_cost").takeIf { it > 0 }
                            ?: li.d("purchase_cost").takeIf { it > 0 }
                            ?: li.d("cost_price")
                    )
                )
            }
        }
    }
    val selectedSerials = remember {
        mutableStateListOf<Set<String>>().apply { repeat(lineItems.size) { add(emptySet()) } }
    }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    val refunds = remember {
        mutableStateListOf(PaymentRow(id = 1L, method = 1, chequeDate = todayIso()))
    }
    var nextRefundId by remember { mutableStateOf(2L) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        banks = loadBanks()
        if (refunds.isNotEmpty() && refunds[0].bankId == null) {
            refunds[0] = refunds[0].copy(bankId = banks.firstOrNull()?.first)
        }
    }

    val returnTotal = lineItems.indices.sumOf { idx ->
        returnQty.getOrElse(idx) { 0.0 } * parseAmount(returnCost.getOrElse(idx) { "" })
    }
    val refundTotal = refunds.sumOf { parseAmount(it.amount) }
    val debtAdjustment = (returnTotal - refundTotal).coerceAtLeast(0.0)

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            GradientHeaderCard {
                Column {
                    Text(
                        "PURCHASE RETURN", color = Color(0xFFCFE2FC),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        purchase.s("purchase_no") ?: purchase.s("invoice_no") ?: "#$purchaseId",
                        color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp
                    )
                    Text(
                        "Pick how many of each item go back to the supplier.",
                        color = Color(0xFFCFE2FC), fontSize = 13.sp
                    )
                }
            }
        }
        if (lineItems.isEmpty()) {
            item { AppCard { EmptyBox("No items on this purchase") } }
        } else {
            items(lineItems.size) { idx ->
                val li = lineItems[idx]
                val boughtQty = li.d("qty").takeIf { it > 0 } ?: li.d("quantity")
                val availableSerials = li.arr("serials").filter {
                    it.s("status")?.uppercase() == "AVAILABLE"
                }
                AppCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    li.s("product_name") ?: "-",
                                    fontWeight = FontWeight.SemiBold, color = Ink
                                )
                                val meta = listOfNotNull(
                                    li.s("variant_name")?.takeIf { !it.equals("Default", true) },
                                    li.s("sku")?.let { "SKU $it" }
                                ).joinToString("  •  ")
                                if (meta.isNotBlank()) Text(meta, color = Grey, fontSize = 12.sp)
                                Text("Bought ${qty(boughtQty)}", color = Grey, fontSize = 13.sp)
                            }
                            Text(
                                rs(returnQty.getOrElse(idx) { 0.0 } *
                                    parseAmount(returnCost.getOrElse(idx) { "" })),
                                fontWeight = FontWeight.Bold, color = Blue
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column {
                                Text("Return qty", color = Grey, fontSize = 12.sp)
                                QtyStepper(
                                    returnQty.getOrElse(idx) { 0.0 },
                                    { q ->
                                        returnQty[idx] = q.coerceIn(0.0, boughtQty)
                                        if (selectedSerials[idx].size > q.toInt()) {
                                            selectedSerials[idx] =
                                                selectedSerials[idx].take(q.toInt()).toSet()
                                        }
                                    },
                                    min = 0.0, max = boughtQty
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                AmountField(
                                    "Return cost (Rs.)",
                                    returnCost.getOrElse(idx) { "" },
                                    { returnCost[idx] = it }
                                )
                            }
                        }
                        if (availableSerials.isNotEmpty()) {
                            Text(
                                "Serial / IMEI units to return " +
                                    "(${selectedSerials[idx].size}/${qty(returnQty.getOrElse(idx) { 0.0 })})",
                                fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 13.sp
                            )
                            availableSerials.forEach { serialRow ->
                                val text = serialRow.s("imei_serial") ?: serialRow.s("serial") ?: "-"
                                val isSelected = text in selectedSerials[idx]
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isSelected) AmberLight else Bg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedSerials[idx] = if (checked) {
                                                if (selectedSerials[idx].size >=
                                                    returnQty.getOrElse(idx) { 0.0 }.toInt()
                                                ) {
                                                    error = "Increase return qty to return more serials."
                                                    selectedSerials[idx]
                                                } else {
                                                    selectedSerials[idx] + text
                                                }
                                            } else {
                                                selectedSerials[idx] - text
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = Amber)
                                    )
                                    Text(
                                        text, color = Ink, fontSize = 13.sp,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                    SerialStatusBadge(serialRow.s("status"))
                                }
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Refund (split allowed)") }
        item {
            PurchasePaymentRows(
                payments = refunds,
                banks = banks,
                total = returnTotal,
                allowCredit = false,
                nextId = { nextRefundId++ }
            )
        }
        item {
            AppCard {
                Column {
                    KeyValue("Return total", rs(returnTotal), Blue, bold = true)
                    KeyValue("Refund now", rs(refundTotal), Green, bold = true)
                    KeyValue(
                        "Debt adjustment (reduce due)", rs(debtAdjustment),
                        Amber, bold = true
                    )
                }
            }
        }
        if (error != null) item { MessageBanner(error, isError = true) }
        item {
            PrimaryButton(
                "Process Return  •  ${rs(returnTotal)}",
                onClick = {
                    val itemsJson = JSONArray()
                    lineItems.indices.forEach { idx ->
                        val q = returnQty.getOrElse(idx) { 0.0 }
                        if (q > 0) {
                            val li = lineItems[idx]
                            val o = JSONObject()
                                .put("purchase_item_id", li.i("id"))
                                .put("variant_id", li.i("variant_id"))
                                .put("qty", q.toInt())
                                .put("cost", parseAmount(returnCost.getOrElse(idx) { "" }))
                            if (selectedSerials[idx].isNotEmpty()) {
                                o.put("serials", JSONArray(selectedSerials[idx].toList()))
                            }
                            itemsJson.put(o)
                        }
                    }
                    if (itemsJson.length() == 0) {
                        error = "Select at least one item to return."
                        return@PrimaryButton
                    }
                    if (refundTotal > returnTotal + 0.005) {
                        error = "Refund is more than the return total ${rs(returnTotal)}."
                        return@PrimaryButton
                    }
                    val missingBank = refunds.firstOrNull {
                        parseAmount(it.amount) > 0 && it.method in listOf(3, 4) &&
                            banks.isNotEmpty() && it.bankId == null
                    }
                    if (missingBank != null) {
                        error = "Select the bank account for the refund."
                        return@PrimaryButton
                    }
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("items", itemsJson)
                                .put("refunds", paymentRowsJson(refunds))
                            Api.postRoute("purchases/$purchaseId/return", body)
                            onDone(
                                "Purchase return processed. Refund ${rs(refundTotal)}" +
                                    if (debtAdjustment > 0) {
                                        ", debt adjustment ${rs(debtAdjustment)}."
                                    } else "."
                            )
                        } catch (e: Exception) {
                            error = e.message ?: "Purchase return failed."
                        } finally {
                            saving = false
                        }
                    }
                },
                loading = saving
            )
        }
        item {
            OutlinedButton(
                onClick = onBack,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Back to purchase", fontWeight = FontWeight.Bold) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
