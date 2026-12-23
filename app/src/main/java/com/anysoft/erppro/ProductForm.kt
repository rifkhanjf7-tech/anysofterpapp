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
    val stock: String = ""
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
    var barcode by remember { mutableStateOf("") }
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
        onResult = { barcode = it },
        onError = { error = it }
    )

    LaunchedEffect(Unit) {
        categories = loadLookup("categories", "name")
        brands = loadLookup("brands", "name", "brand_name")
        units = loadLookup("units", "name", "unit_name", "short_name")
        if (productId != null) {
            try {
                val p = objOf(Api.get("products/$productId"), "product")
                name = p.s("name") ?: p.s("product_name") ?: ""
                sku = p.s("sku") ?: ""
                barcode = p.s("barcode") ?: ""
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
                        variants.add(
                            VariantDraft(
                                id = v.i("id").takeIf { it > 0 },
                                name = v.s("variant_name") ?: v.s("name") ?: "",
                                sku = v.s("sku") ?: "",
                                barcode = v.s("barcode") ?: "",
                                price = fmtInput(v.d("price")),
                                cost = fmtInput(v.d("cost_price")),
                                stock = fmtInput(v.d("stock"))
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

    fun save() {
        if (name.isBlank()) {
            error = "Product name is required."
            return
        }
        val variantsJson = JSONArray()
        variants.forEach { v ->
            val o = JSONObject()
                .put("variant_name", v.name.trim().ifBlank { "Default" })
                .put("name", v.name.trim().ifBlank { "Default" })
                .put("sku", v.sku.trim())
                .put("barcode", v.barcode.trim())
                .put("price", parseAmount(v.price))
                .put("selling_price", parseAmount(v.price))
                .put("cost_price", parseAmount(v.cost))
                .put("stock", parseAmount(v.stock))
                .put("quantity", parseAmount(v.stock))
            if (v.id != null) o.put("id", v.id)
            variantsJson.put(o)
        }
        val body = JSONObject()
            .put("name", name.trim())
            .put("product_name", name.trim())
            .put("sku", sku.trim())
            .put("barcode", barcode.trim())
            .put("description", description.trim())
            .put("show_on_web", showOnWeb)
            .put("is_digital", isDigital)
            .put("variants", variantsJson)
        if (categoryId != null) body.put("category_id", categoryId) else body.put("category_id", JSONObject.NULL)
        if (brandId != null) body.put("brand_id", brandId) else body.put("brand_id", JSONObject.NULL)
        if (unitId != null) body.put("unit_id", unitId) else body.put("unit_id", JSONObject.NULL)

        saving = true
        error = null
        scope.launch {
            try {
                if (productId == null) Api.postRoute("products", body)
                else Api.putRoute("products/$productId", body)
                onSaved()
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
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { FormField("SKU", sku, { sku = it }) }
                        Box(Modifier.weight(1f)) {
                            FormField(
                                "Barcode", barcode, { barcode = it },
                                trailing = {
                                    IconButton(onClick = { scanBarcode() }) {
                                        Icon(
                                            Icons.Filled.QrCodeScanner,
                                            contentDescription = "Scan barcode",
                                            tint = Blue
                                        )
                                    }
                                }
                            )
                        }
                    }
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
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            FormField("SKU", v.sku, { variants[idx] = v.copy(sku = it) })
                        }
                        Box(Modifier.weight(1f)) {
                            FormField("Barcode", v.barcode, { variants[idx] = v.copy(barcode = it) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Price (Rs.)", v.price, { variants[idx] = v.copy(price = it) })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Cost (Rs.)", v.cost, { variants[idx] = v.copy(cost = it) })
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Stock", v.stock, { variants[idx] = v.copy(stock = it) })
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = { variants.add(VariantDraft()) },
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
