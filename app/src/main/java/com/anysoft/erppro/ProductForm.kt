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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class VariantDraft(
    val id: Int? = null,
    val name: String = "",
    val sku: String = "",
    val barcode: String = "",
    val price: String = "",
    val cost: String = "",
    val stock: String = "",
    val warrantyDays: String = "",
    /** Serial/IMEI units for this variant (one per unit of stock). */
    val serials: List<String> = emptyList(),
    /** Serials already SOLD/RETURNED on the server: shown locked. */
    val lockedSerials: Set<String> = emptySet()
)

private fun lookupOptions(rows: List<JSONObject>, vararg nameKeys: String): List<Pair<Int, String>> =
    rows.mapNotNull { row ->
        val id = row.i("id")
        if (id <= 0) return@mapNotNull null
        var label: String? = null
        for (key in nameKeys) {
            label = row.s(key)
            if (label != null) break
        }
        id to (label ?: "#$id")
    }

suspend fun loadLookup(route: String, vararg nameKeys: String): List<Pair<Int, String>> =
    try {
        lookupOptions(jsonListOf(Api.getRoute(route)), *nameKeys)
    } catch (e: Exception) {
        emptyList()
    }

@Composable
fun ProductFormScreen(productId: Int?, onSaved: () -> Unit) {
    var loading by remember { mutableStateOf(productId != null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var originalSku by remember { mutableStateOf("") }
    var skuWarning by remember { mutableStateOf<String?>(null) }
    var generatingSku by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var brandId by remember { mutableStateOf<Int?>(null) }
    var unitId by remember { mutableStateOf<Int?>(null) }
    var showOnWeb by remember { mutableStateOf(false) }
    var isDigital by remember { mutableStateOf(false) }
    var categories by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var brands by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var units by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    val variants = remember { mutableStateListOf(VariantDraft(name = "Default")) }
    val scope = rememberCoroutineScope()

    val scanBarcode = rememberBarcodeScanner(
        onResult = { sku = it },
        onError = { error = it }
    )

    suspend fun fetchGeneratedSku(): String? = try {
        objOf(Api.getRoute("products/generate-sku")).s("sku")
    } catch (e: Exception) {
        null
    }

    /** Duplicate-SKU warning from the server, or null if free / check failed. */
    suspend fun skuDuplicateWarning(value: String): String? {
        if (value.isBlank()) return null
        return try {
            val q = StringBuilder("products/check-sku&sku=").append(enc(value))
            if (productId != null) q.append("&exclude_product_id=").append(productId)
            val r = objOf(Api.getRoute(q.toString()))
            if (r.b("exists")) {
                "SKU \"$value\" is already used by ${r.s("product_name") ?: "another product"}. " +
                    "Change the SKU before saving."
            } else null
        } catch (e: Exception) {
            null // server still rejects duplicates with 422 on save
        }
    }

    fun regenerateSku() {
        scope.launch {
            generatingSku = true
            val generated = fetchGeneratedSku()
            if (generated != null) {
                // Keep the first variant in step if it mirrored the old SKU.
                if (variants.isNotEmpty() &&
                    (variants[0].sku.isBlank() || variants[0].sku == sku)
                ) {
                    variants[0] = variants[0].copy(sku = generated, barcode = generated)
                }
                sku = generated
                skuWarning = null
            } else {
                error = "Could not generate a SKU from the server. " +
                    "Type one manually, scan a barcode, or leave it blank to auto-generate on save."
            }
            generatingSku = false
        }
    }

    fun regenerateVariantSku(idx: Int) {
        scope.launch {
            val generated = fetchGeneratedSku() ?: return@launch
            if (idx >= variants.size) return@launch
            val taken = (listOf(sku) + variants.mapIndexedNotNull { i, v ->
                if (i == idx) null else v.sku
            }).map { it.trim() }
            // Leave blank for server auto-generation if the endpoint hands
            // back a value already used in this form (no reservation).
            if (generated !in taken) {
                variants[idx] = variants[idx].copy(sku = generated, barcode = generated)
            }
        }
    }

    LaunchedEffect(Unit) {
        categories = loadLookup("categories", "name")
        brands = loadLookup("brands", "name", "brand_name")
        units = loadLookup("units", "name", "unit_name", "short_name")
        if (productId == null) {
            // Auto-fill a fresh SKU (barcode mirrors it); blank is also fine,
            // the server auto-generates on save.
            generatingSku = true
            val generated = fetchGeneratedSku()
            if (generated != null && sku.isBlank()) {
                sku = generated
                if (variants.isNotEmpty() && variants[0].sku.isBlank()) {
                    variants[0] = variants[0].copy(sku = generated, barcode = generated)
                }
            }
            generatingSku = false
        }
        if (productId != null) {
            try {
                val p = objOf(Api.get("products/$productId"), "product")
                name = p.s("name") ?: p.s("product_name") ?: ""
                sku = p.s("sku") ?: p.s("barcode") ?: ""
                originalSku = sku
                description = p.s("description") ?: ""
                categoryId = p.i("category_id").takeIf { it > 0 }
                    ?: categories.firstOrNull { it.second == p.s("category_name") }?.first
                brandId = p.i("brand_id").takeIf { it > 0 }
                    ?: brands.firstOrNull { it.second == p.s("brand_name") }?.first
                unitId = p.i("unit_id").takeIf { it > 0 }
                    ?: units.firstOrNull { it.second == p.s("unit_name") }?.first
                showOnWeb = p.b("show_on_web")
                isDigital = p.b("is_digital")
                val rows = p.arr("variants")
                if (rows.isNotEmpty()) {
                    variants.clear()
                    rows.forEach { v ->
                        val serialRows = v.arr("serials")
                        variants.add(
                            VariantDraft(
                                id = v.i("id").takeIf { it > 0 },
                                name = v.s("variant_name") ?: v.s("name") ?: "",
                                sku = v.s("sku") ?: "",
                                barcode = v.s("barcode") ?: "",
                                price = fmtInput(v.d("price")),
                                cost = fmtInput(v.d("cost_price")),
                                stock = fmtInput(v.d("stock")),
                                warrantyDays = fmtInput(v.d("warranty_days")),
                                serials = serialRows.mapNotNull {
                                    it.s("imei_serial") ?: it.s("serial")
                                },
                                lockedSerials = serialRows.filter {
                                    val st = it.s("status")?.uppercase()
                                    st == "SOLD" || st == "RETURNED"
                                }.mapNotNull { it.s("imei_serial") ?: it.s("serial") }.toSet()
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: "Failed to load product."
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(sku) {
        if (sku.isBlank() || sku.trim() == originalSku.trim()) {
            skuWarning = null
            return@LaunchedEffect
        }
        delay(600)
        skuWarning = skuDuplicateWarning(sku.trim())
    }

    fun save() {
        if (name.isBlank()) {
            error = "Product name is required."
            return
        }
        val allSerials = variants.flatMap { it.serials }
        if (allSerials.size != allSerials.distinctBy { it.lowercase() }.size) {
            error = "The same serial / IMEI is entered more than once."
            return
        }
        variants.forEachIndexed { idx, v ->
            val stockQty = parseAmount(v.stock)
            if (v.serials.isNotEmpty() && stockQty > 0 && v.serials.size > stockQty) {
                error = "Variant ${idx + 1}: ${v.serials.size} serials but stock is " +
                    "${qty(stockQty)}. Remove serials or increase stock."
                return
            }
        }
        saving = true
        error = null
        scope.launch {
            try {
                // Pre-save duplicate check (server also enforces with 422).
                val warning = skuDuplicateWarning(sku.trim())
                if (warning != null) {
                    skuWarning = warning
                    error = warning
                    return@launch
                }
                val variantsJson = JSONArray()
                variants.forEach { v ->
                    // Serials entered with no stock typed: stock = unit count.
                    val stockQty = parseAmount(v.stock).takeIf { it > 0 }
                        ?: v.serials.size.toDouble()
                    val o = JSONObject()
                        .put("variant_name", v.name.trim().ifBlank { "Default" })
                        .put("name", v.name.trim().ifBlank { "Default" })
                        // Empty variant SKU = server auto-generates it.
                        .put("sku", v.sku.trim())
                        .put("barcode", v.sku.trim())
                        .put("price", parseAmount(v.price))
                        .put("selling_price", parseAmount(v.price))
                        .put("cost_price", parseAmount(v.cost))
                        .put("stock", stockQty)
                        .put("quantity", stockQty)
                        .put("warranty_days", parseAmount(v.warrantyDays).toInt())
                        .put("serials", JSONArray(v.serials))
                    if (v.id != null) o.put("id", v.id)
                    variantsJson.put(o)
                }
                val body = JSONObject()
                    .put("name", name.trim())
                    .put("product_name", name.trim())
                    // Empty SKU = server auto-generates; barcode mirrors SKU.
                    .put("sku", sku.trim())
                    .put("barcode", sku.trim())
                    .put("description", description.trim())
                    .put("show_on_web", showOnWeb)
                    .put("is_digital", isDigital)
                    .put("variants", variantsJson)
                if (categoryId != null) body.put("category_id", categoryId) else body.put("category_id", JSONObject.NULL)
                if (brandId != null) body.put("brand_id", brandId) else body.put("brand_id", JSONObject.NULL)
                if (unitId != null) body.put("unit_id", unitId) else body.put("unit_id", JSONObject.NULL)

                if (productId == null) Api.postRoute("products", body)
                else Api.putRoute("products/$productId", body)
                onSaved()
            } catch (e: ApiException) {
                error = if (e.code == 422) {
                    "Duplicate SKU/barcode: ${e.message} Change the SKU and save again."
                } else {
                    e.message ?: "Could not save product."
                }
            } catch (e: Exception) {
                error = e.message ?: "Could not save product."
            } finally {
                saving = false
            }
        }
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
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FormField("Product name *", name, { name = it })
                    FormField(
                        "SKU", sku, { sku = it },
                        placeholder = if (generatingSku) "Generating..." else "Auto-generated if left blank",
                        trailing = {
                            Row {
                                IconButton(onClick = { scanBarcode() }) {
                                    Icon(
                                        Icons.Filled.QrCodeScanner,
                                        contentDescription = "Scan barcode into SKU",
                                        tint = Blue
                                    )
                                }
                                IconButton(
                                    onClick = { regenerateSku() },
                                    enabled = !generatingSku
                                ) {
                                    Icon(
                                        Icons.Filled.Refresh,
                                        contentDescription = "Generate new SKU",
                                        tint = Blue
                                    )
                                }
                            }
                        }
                    )
                    if (skuWarning != null) {
                        Text(skuWarning!!, color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else if (sku.isBlank()) {
                        Text(
                            "Leave SKU blank to auto-generate it on save.",
                            color = Grey, fontSize = 12.sp
                        )
                    }
                    FormField(
                        "Barcode (same as SKU)", sku, {},
                        enabled = false,
                        placeholder = "Mirrors the SKU"
                    )
                    BarcodePreview(sku)
                    IdDropdown("Category", categories, categoryId, { categoryId = it })
                    IdDropdown("Brand", brands, brandId, { brandId = it })
                    IdDropdown("Unit", units, unitId, { unitId = it })
                    FormField(
                        "Description", description, { description = it },
                        singleLine = false
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Show on web store", fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("Visible on store.anysoft.lk", color = Grey, fontSize = 12.sp)
                        }
                        Switch(checked = showOnWeb, onCheckedChange = { showOnWeb = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Digital product", fontWeight = FontWeight.SemiBold, color = Ink)
                            Text("No stock tracking", color = Grey, fontSize = 12.sp)
                        }
                        Switch(checked = isDigital, onCheckedChange = { isDigital = it })
                    }
                }
            }
        }
        item { SectionTitle("Variants (${variants.size})") }
        items(variants.size) { idx ->
            val v = variants[idx]
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Variant ${idx + 1}",
                            fontWeight = FontWeight.Bold, color = Ink,
                            modifier = Modifier.weight(1f)
                        )
                        if (variants.size > 1) {
                            IconButton(onClick = { variants.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove variant", tint = Red)
                            }
                        }
                    }
                    FormField("Variant name", v.name, { variants[idx] = v.copy(name = it) })
                    FormField(
                        "SKU", v.sku,
                        { variants[idx] = v.copy(sku = it, barcode = it) },
                        placeholder = "Auto-generated if left blank",
                        trailing = {
                            IconButton(onClick = { regenerateVariantSku(idx) }) {
                                Icon(
                                    Icons.Filled.Refresh,
                                    contentDescription = "Generate variant SKU",
                                    tint = Blue
                                )
                            }
                        }
                    )
                    Text(
                        "Barcode: " + v.sku.ifBlank { "auto-generated on save (same as SKU)" },
                        color = Grey, fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Price (Rs.)", v.price, { variants[idx] = v.copy(price = it) })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Cost (Rs.)", v.cost, { variants[idx] = v.copy(cost = it) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Stock", v.stock, { variants[idx] = v.copy(stock = it) })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Warranty (days)", v.warrantyDays, { variants[idx] = v.copy(warrantyDays = it) })
                        }
                    }
                    SerialEntryList(
                        serials = v.serials,
                        expectedCount = parseAmount(v.stock).toInt()
                            .takeIf { it > 0 } ?: v.serials.size,
                        onChange = { updated ->
                            if (idx in variants.indices) {
                                variants[idx] = variants[idx].copy(serials = updated)
                            }
                        },
                        locked = v.lockedSerials
                    )
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    variants.add(VariantDraft())
                    regenerateVariantSku(variants.size - 1)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add variant", fontWeight = FontWeight.Bold)
            }
        }
        item {
            PrimaryButton(
                if (productId == null) "Add Product" else "Save Changes",
                onClick = { save() },
                loading = saving
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
