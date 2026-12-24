@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * POS Quick Add dialog with two tabs:
 *  - "Quick Add Product": creates a real product via POST products/quick
 *    (add_product OR view_pos; show_on_web=false, so a till item never
 *    appears on the public store) and drops it straight into the cart.
 *  - "Quick Sale Item": a custom cart line (description / qty / unit
 *    price) with no product created; checkout sends it as custom_items[].
 */
@Composable
fun QuickAddDialog(
    categories: List<Pair<Int, String>>,
    onAddToCart: (CartItem, String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Add", fontWeight = FontWeight.Bold) },
        text = { QuickAddContent(categories, onAddToCart, onDismiss) },
        confirmButton = {},
        dismissButton = {}
    )
}

/** Dialog body, split out so screenshot tests can render it without the
 *  AlertDialog window (text fields in a dialog never idle in Robolectric). */
@Composable
fun QuickAddContent(
    categories: List<Pair<Int, String>>,
    onAddToCart: (CartItem, String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableStateOf(0) } // 0 product, 1 quick sale
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // Quick Add Product fields
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("1") }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var sku by remember { mutableStateOf<String?>(null) }
    var skuLoading by remember { mutableStateOf(true) }

    // Quick Sale Item fields
    var description by remember { mutableStateOf("") }
    var qtyText by remember { mutableStateOf("1") }
    var unitPrice by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        sku = try {
            objOf(Api.getRoute("products/generate-sku")).s("sku")
        } catch (e: Exception) {
            null // blank SKU = server auto-generates on save
        }
        skuLoading = false
    }

    fun saveProduct() {
        if (name.isBlank()) {
            error = "Enter the product name."
            return
        }
        if (price.isBlank()) {
            error = "Enter the selling price."
            return
        }
        if (parseAmount(price) < 0) {
            error = "Selling price cannot be below Rs. 0."
            return
        }
        if (parseAmount(cost) < 0) {
            error = "Cost price cannot be below Rs. 0."
            return
        }
        val stockQty = parseAmount(stock)
        if (stockQty < 0 || stockQty != kotlin.math.floor(stockQty)) {
            error = "Stock qty must be a whole number, 0 or above."
            return
        }
        saving = true
        error = null
        scope.launch {
            try {
                // products/quick (API 2.6): add_product OR view_pos,
                // show_on_web defaults false server-side; send it
                // explicitly so a quick-added till item can never appear
                // on the public store. Category omitted = default.
                val body = JSONObject()
                    .put("name", name.trim())
                    .put("price", parseAmount(price))
                    .put("cost_price", parseAmount(cost))
                    .put("stock", stockQty.toInt())
                    .put("show_on_web", false)
                    .put("is_digital", false)
                if (!sku.isNullOrBlank()) {
                    body.put("sku", sku)
                    body.put("barcode", sku)
                }
                if (categoryId != null) body.put("category_id", categoryId)

                val saved = Api.postRoute("products/quick", body)
                val product = objOf(saved, "product")
                val productId = idOf(saved, "product")
                if (productId <= 0) {
                    error = "Product saved, but the server did not return its ID. " +
                        "Search for it in the product list to add it to the cart."
                    return@launch
                }
                val savedVariant = product.arr("variants").firstOrNull()
                val item = CartItem(
                    productId = productId,
                    variantId = product.i("variant_id").takeIf { it > 0 }
                        ?: savedVariant?.i("id")?.takeIf { it > 0 },
                    productName = product.s("name") ?: product.s("product_name") ?: name.trim(),
                    variantName = savedVariant?.s("variant_name") ?: savedVariant?.s("name"),
                    sku = savedVariant?.s("sku") ?: product.s("sku") ?: sku,
                    qty = 1.0,
                    unitPrice = savedVariant?.d("price")?.takeIf { it > 0 }
                        ?: parseAmount(price),
                    stockCap = savedVariant?.d("stock")?.takeIf { it > 0 }
                        ?: stockQty.toDouble()
                )
                onAddToCart(item, "Added ${item.productName} (new product)")
            } catch (e: Exception) {
                error = e.message ?: "Could not save the product."
            } finally {
                saving = false
            }
        }
    }

    fun addQuickSale() {
        if (description.isBlank()) {
            error = "Enter a description for the quick sale item."
            return
        }
        val q = parseAmount(qtyText)
        if (q <= 0 || q != kotlin.math.floor(q)) {
            error = "Enter a whole quantity above 0 (for example 1 or 2)."
            return
        }
        if (unitPrice.isBlank()) {
            error = "Enter the unit price."
            return
        }
        if (parseAmount(unitPrice) < 0) {
            error = "Unit price cannot be below Rs. 0."
            return
        }
        val item = CartItem(
            productId = 0,
            variantId = null,
            productName = description.trim(),
            variantName = null,
            sku = null,
            qty = q,
            unitPrice = parseAmount(unitPrice),
            isCustom = true,
            customId = System.nanoTime()
        )
        onAddToCart(item, "Added ${item.productName}")
    }

    Column(
                Modifier.fillMaxWidth().heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Add Product" to 0, "Quick Sale" to 1).forEach { (label, idx) ->
                        val selected = tab == idx
                        Box(
                            Modifier.weight(1f).height(46.dp)
                                .background(
                                    if (selected) Blue else BlueLight,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { tab = idx; error = null }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check, contentDescription = null,
                                        tint = Color.White, modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                }
                                Text(
                                    label,
                                    color = if (selected) Color.White else Blue,
                                    fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                    maxLines = 1, softWrap = false
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                if (tab == 0) {
                    Text(
                        "Quick Add Product", fontWeight = FontWeight.Bold,
                        color = Ink, fontSize = 15.sp
                    )
                    Text(
                        "Creates the product and adds it to this cart.",
                        color = Grey, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    FormField(
                        "Product name *", name, { name = it },
                        modifier = Modifier.testTag("quick-name")
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField(
                                "Selling price *", price, { price = it },
                                modifier = Modifier.testTag("quick-price")
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField(
                                "Cost price", cost, { cost = it },
                                modifier = Modifier.testTag("quick-cost")
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    AmountField(
                        "Stock qty", stock, { stock = it },
                        modifier = Modifier.testTag("quick-stock")
                    )
                    if (categories.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Category (optional)", color = Grey, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        (listOf<Pair<Int?, String>>(null to "No category") +
                            categories.map { it.first as Int? to it.second }
                            ).chunked(2).forEach { rowOptions ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowOptions.forEach { (id, label) ->
                                    val selected = categoryId == id
                                    Box(
                                        Modifier.weight(1f).height(34.dp)
                                            .background(
                                                if (selected) Blue else BlueLight,
                                                RoundedCornerShape(19.dp)
                                            )
                                            .clickable { categoryId = id }
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            label,
                                            color = if (selected) Color.White else Blue,
                                            fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (rowOptions.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            skuLoading -> "SKU: generating..."
                            sku != null -> "SKU: $sku (auto)"
                            else -> "SKU: auto-generated on save"
                        },
                        color = Grey, fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        "Quick Sale Item", fontWeight = FontWeight.Bold,
                        color = Ink, fontSize = 15.sp
                    )
                    Text(
                        "One-off item for this bill only. No product is created.",
                        color = Grey, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    FormField(
                        "Description *", description, { description = it },
                        modifier = Modifier.testTag("quick-desc")
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            FormField(
                                "Qty", qtyText,
                                { v -> qtyText = v.filter { it.isDigit() || it == '.' } },
                                modifier = Modifier.testTag("quick-qty"),
                                keyboardType = KeyboardType.Decimal
                            )
                        }
                        Box(Modifier.weight(1.4f)) {
                            AmountField(
                                "Unit price (Rs.) *", unitPrice, { unitPrice = it },
                                modifier = Modifier.testTag("quick-amount")
                            )
                        }
                    }
                    val lineTotal = parseAmount(qtyText) * parseAmount(unitPrice)
                    if (lineTotal > 0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Line total ${rs(lineTotal)}",
                            color = Blue, fontWeight = FontWeight.Bold, fontSize = 13.sp
                        )
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    MessageBanner(error, isError = true)
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    if (tab == 0) "Save product & add to cart" else "Add to cart",
                    onClick = { if (tab == 0) saveProduct() else addQuickSale() },
                    loading = saving
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss, enabled = !saving) {
                        Text("Cancel")
                    }
                }
    }
}

/**
 * Extra charges editor for cart Options: preset chips (Delivery / Service)
 * plus free rows of description + amount, each removable.
 */
@Composable
fun ExtraChargesEditor(
    charges: List<ExtraCharge>,
    onAdd: (String) -> Unit,
    onUpdate: (Int, ExtraCharge) -> Unit,
    onRemove: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Extra charges", fontWeight = FontWeight.SemiBold,
                color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f)
            )
            Text(
                "added to grand total", color = Grey, fontSize = 11.sp,
                maxLines = 1, softWrap = false
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Delivery", "Service").forEach { preset ->
                Box(
                    Modifier.height(38.dp)
                        .background(BlueLight, RoundedCornerShape(19.dp))
                        .clickable { onAdd(preset) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Add, contentDescription = null,
                            tint = Blue, modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            preset, color = Blue, fontWeight = FontWeight.Bold,
                            fontSize = 13.sp, maxLines = 1, softWrap = false
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = { onAdd("") },
                shape = RoundedCornerShape(19.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    "Custom", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    maxLines = 1, softWrap = false
                )
            }
        }
        charges.forEachIndexed { idx, charge ->
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.weight(1.25f)) {
                    FormField(
                        "Description", charge.description,
                        { onUpdate(idx, charge.copy(description = it)) },
                        modifier = Modifier.testTag("extra-desc-$idx")
                    )
                }
                Box(Modifier.weight(1f)) {
                    AmountField(
                        "Amount (Rs.)", charge.amount,
                        { onUpdate(idx, charge.copy(amount = it)) },
                        modifier = Modifier.testTag("extra-amount-$idx")
                    )
                }
                IconButton(onClick = { onRemove(idx) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Close, contentDescription = "Remove charge",
                        tint = Red, modifier = Modifier.size(19.dp)
                    )
                }
            }
            if (charge.amount.isNotBlank() && charge.amountValue <= 0) {
                Text(
                    "Extra charge amount must be above Rs. 0 — " +
                        "enter a positive amount or remove this row.",
                    color = Red, fontSize = 12.sp,
                    modifier = Modifier.testTag("extra-amount-error-$idx")
                )
            }
          }
        }
    }
}
