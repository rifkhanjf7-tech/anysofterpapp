@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun ProductsScreen(onOpenProduct: (Int) -> Unit, onAddProduct: () -> Unit = {}) {
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var categories by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Int?>(null) }
    var page by remember { mutableStateOf(1) }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load(reset: Boolean) {
        if (reset) {
            page = 1
            if (rows.isEmpty()) loading = true
        } else {
            loadingMore = true
        }
        error = null
        try {
            val q = StringBuilder("products?page=$page&per_page=30")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            categoryId?.let { q.append("&category_id=$it") }
            val data = Api.get(q.toString()) as JSONObject
            val newItems = data.arr("items")
            rows = if (reset) newItems else rows + newItems
            total = data.i("total")
        } catch (e: Exception) {
            error = e.message ?: "Failed to load products."
        } finally {
            loading = false
            loadingMore = false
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
    }
    LaunchedEffect(search, categoryId) {
        delay(350)
        load(reset = true)
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        SearchField(search, { search = it }, "Search products...")
        if (categories.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = categoryId == null,
                    onClick = { categoryId = null },
                    label = { Text("All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Blue,
                        selectedLabelColor = Color.White,
                        containerColor = Color.White
                    )
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = categoryId == cat.i("id"),
                        onClick = { categoryId = cat.i("id") },
                        label = { Text("${cat.s("name") ?: "-"} (${cat.i("product_count")})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Blue,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White
                        )
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Refreshable(onRefresh = { load(reset = true) }) {
            when {
                loading && rows.isEmpty() -> LoadingBox()
                error != null && rows.isEmpty() -> ErrorBox(error!!) { scope.launch { load(true) } }
                rows.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    item { EmptyBox("No products found") }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text("$total products", color = Grey, fontSize = 12.sp)
                    }
                    items(rows.size) { idx ->
                        val p = rows[idx]
                        AppCard(onClick = { onOpenProduct(p.i("id")) }) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NetworkImage(p.s("image_url"), 52.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            p.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = listOfNotNull(p.s("category_name"), p.s("brand_name"))
                                            .joinToString("  \u2022  ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        SkuBarcodeLines(p.s("sku"), p.s("barcode"))
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (p.b("is_digital")) Badge("Digital", BlueLight, Blue)
                                            if (p.i("variant_count") > 0) Badge("${p.i("variant_count")} variants", GreyLight, Grey)
                                            if (p.b("show_on_web")) Badge("Web", GreenLight, Green)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(rs(p.d("price")), fontWeight = FontWeight.Bold, color = Blue, maxLines = 1, softWrap = false)
                                        Spacer(Modifier.height(4.dp))
                                        StockBadge(p.d("stock"))
                                    }
                                }
                            }
                        }
                    }
                    if (rows.size < total) {
                        item {
                            Button(
                                onClick = {
                                    page += 1
                                    scope.launch { load(reset = false) }
                                },
                                enabled = !loadingMore,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (loadingMore) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.width(18.dp).height(18.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("Load more (${rows.size} of $total)")
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
    if (hasPerm("add_product")) {
        FloatingActionButton(
            onClick = onAddProduct,
            containerColor = Blue,
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add product")
        }
    }
    }
}

@Composable
fun ProductDetailScreen(
    productId: Int,
    onEdit: (Int) -> Unit = {},
    onDeleted: () -> Unit = {}
) {
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var showStockAdjust by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (data == null) loading = true
        error = null
        try {
            data = objOf(Api.get("products/$productId"), "product")
        } catch (e: Exception) {
            error = e.message ?: "Failed to load product."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(productId) { load() }

    if (showDelete) {
        ConfirmDialog(
            title = "Delete product?",
            message = "\"${data?.s("name") ?: "This product"}\" will be deleted. This cannot be undone.",
            confirmLabel = "Delete",
            busy = deleting,
            onConfirm = {
                deleting = true
                scope.launch {
                    try {
                        Api.deleteRoute("products/$productId")
                        showDelete = false
                        onDeleted()
                    } catch (e: Exception) {
                        showDelete = false
                        message = e.message ?: "Could not delete product."
                        messageIsError = true
                    } finally {
                        deleting = false
                    }
                }
            },
            onDismiss = { showDelete = false }
        )
    }
    if (showStockAdjust && data != null) {
        StockAdjustDialog(
            productId = productId,
            variants = data!!.arr("variants"),
            onDone = { msg ->
                showStockAdjust = false
                message = msg
                messageIsError = false
                scope.launch { load() }
            },
            onError = { msg ->
                message = msg
                messageIsError = true
            },
            onDismiss = { showStockAdjust = false }
        )
    }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> {
                val p = data!!
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(4.dp)) }
                    if (message != null) {
                        item { MessageBanner(message, messageIsError) }
                    }
                    if (hasPerm("add_product")) {
                        item {
                            ActionRow(
                                listOf(
                                    Triple("Edit", false) { onEdit(productId) },
                                    Triple("Stock Adjust", false) { showStockAdjust = true },
                                    Triple("Delete", true) { showDelete = true }
                                )
                            )
                        }
                    }
                    item { ProductGalleryCarousel(p) }
                    item { ProductWhatsAppShareButton(p) }
                    item {
                        AppCard {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.s("name") ?: "-", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink)
                                        val meta = listOfNotNull(p.s("category_name"), p.s("brand_name"))
                                            .joinToString("  •  ")
                                        if (meta.isNotBlank()) Text(meta, color = Grey, fontSize = 13.sp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(rs(p.d("price")), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Blue)
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StockBadge(p.d("stock"))
                                    if (p.b("is_digital")) Badge("Digital", BlueLight, Blue)
                                    if (p.b("show_on_web")) Badge("Shown on web", GreenLight, Green)
                                    val totalSerials = p.i("serial_count")
                                        .takeIf { it > 0 } ?: p.arr("serials").size
                                    if (totalSerials > 0) {
                                        Badge(
                                            "Serials: ${p.i("available_serial_count")}/$totalSerials available",
                                            BlueLight, Blue
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                SkuBarcodeRows(p.s("sku"), p.s("barcode"))
                                val barcodeValue = p.s("barcode") ?: p.s("sku")
                                if (!barcodeValue.isNullOrBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    BarcodePreview(barcodeValue)
                                }
                                if (p.d("web_discount_price") > 0) {
                                    Spacer(Modifier.height(8.dp))
                                    KeyValue("Web discount price", rs(p.d("web_discount_price")), Green, bold = true)
                                }
                                val dims = listOfNotNull(
                                    if (p.d("weight_kg") > 0) "Weight ${qty(p.d("weight_kg"))} kg" else null,
                                    if (p.d("height_cm") > 0) "H ${qty(p.d("height_cm"))} cm" else null,
                                    if (p.d("width_cm") > 0) "W ${qty(p.d("width_cm"))} cm" else null,
                                    if (p.d("length_cm") > 0) "L ${qty(p.d("length_cm"))} cm" else null
                                )
                                if (dims.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    KeyValue("Dimensions", dims.joinToString("  •  "))
                                }
                                p.s("description")?.let { desc ->
                                    Spacer(Modifier.height(12.dp))
                                    Text(desc, color = Grey, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                    item { ProductWhatsAppShare(p) }
                    val images = p.strArr("images")
                    if (images.size > 1) {
                        item {
                            SectionTitle("Images")
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                images.forEach { url -> NetworkImage(url, 110.dp, 14.dp) }
                            }
                        }
                    }
                    val variants = p.arr("variants")
                    item { SectionTitle("Variants (${variants.size})") }
                    if (variants.isEmpty()) {
                        item { AppCard { EmptyBox("No variants") } }
                    } else {
                        items(variants.size) { idx ->
                            val v = variants[idx]
                            AppCard {
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (v.s("image_url") != null) {
                                            NetworkImage(v.s("image_url"), 48.dp)
                                            Spacer(Modifier.width(10.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(v.s("variant_name") ?: "-", fontWeight = FontWeight.SemiBold, color = Ink)
                                            SkuBarcodeLines(v.s("sku"), v.s("barcode"))
                                        }
                                        StockBadge(v.d("stock"))
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    KeyValue("Price", rs(v.d("price")), Blue, bold = true)
                                    if (v.d("cost_price") > 0) KeyValue("Cost price", rs(v.d("cost_price")))
                                    if (v.i("warranty_days") > 0) KeyValue("Warranty", "${v.i("warranty_days")} days")
                                    v.s("mfg_date")?.let { KeyValue("Mfg date", prettyDate(it)) }
                                    v.s("expiry_date")?.let { KeyValue("Expiry date", prettyDate(it)) }
                                    val variantSerials = v.arr("serials")
                                    if (variantSerials.isNotEmpty() || v.i("serial_count") > 0) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "Serial / IMEI units",
                                                fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 13.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Badge(
                                                "${v.i("available_serial_count")} available / ${variantSerials.size}",
                                                GreenLight, Green
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        SerialListView(variantSerials)
                                    }
                                    val batches = v.arr("batches")
                                    if (batches.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text("Batches", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 13.sp)
                                        batches.forEach { batch ->
                                            KeyValue(
                                                "Batch ${batch.s("batch_no") ?: "-"}",
                                                "${qty(batch.d("remaining_qty"))} left" +
                                                    (batch.s("expiry_date")?.let { "  •  Exp ${prettyDate(it)}" } ?: "")
                                            )
                                        }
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

@Composable
fun StockAdjustDialog(
    productId: Int,
    variants: List<JSONObject>,
    onDone: (String) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var variantId by remember { mutableStateOf(variants.firstOrNull()?.i("id")?.takeIf { it > 0 }) }
    var qtyDelta by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val options = variants.mapNotNull { v ->
        val id = v.i("id")
        if (id > 0) id to "${v.s("variant_name") ?: v.s("name") ?: "Variant"} (stock ${qty(v.d("stock"))})"
        else null
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stock adjust", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (options.isEmpty()) {
                    Text("This product has no variants to adjust.", color = Grey)
                } else {
                    IdDropdown("Variant", options, variantId, { variantId = it }, allowNone = false)
                    AmountField("Quantity change (+ add / - remove)", qtyDelta, { qtyDelta = it })
                    FormField("Reason", reason, { reason = it })
                }
                if (localError != null) MessageBanner(localError, isError = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val delta = parseAmount(qtyDelta)
                    if (variantId == null) {
                        localError = "Select a variant."
                        return@Button
                    }
                    if (delta == 0.0) {
                        localError = "Enter a quantity change, e.g. 5 or -2."
                        return@Button
                    }
                    saving = true
                    localError = null
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("variant_id", variantId)
                                .put("qty_delta", delta)
                                .put("reason", reason.trim())
                            Api.postRoute("products/$productId/stock-adjust", body)
                            onDone("Stock adjusted by ${qty(delta)}.")
                        } catch (e: Exception) {
                            localError = e.message ?: "Stock adjust failed."
                            onError(localError!!)
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving && options.isNotEmpty()
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Adjust Stock")
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss, enabled = !saving) {
                Text("Cancel")
            }
        }
    )
}
