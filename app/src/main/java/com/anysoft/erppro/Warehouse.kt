@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil

/**
 * Warehouse + BOM / Production (v3.8, API 3.8). Web ERP pages added;
 * default warehouse auto-moves on POS sale / purchase / returns.
 * Warehouse stock is a location split only — total stock stays the
 * product/variant stock. Transfers move location only (no delivery
 * cost). Production deducts BOM components and adds finished stock.
 */

fun whCanView(): Boolean =
    hasAnyPerm("view_products", "view_warehouses", "view_production")

fun whCanManage(): Boolean =
    hasAnyPerm("add_product", "edit_product", "manage_warehouses", "manage_production")

fun whCanDelete(): Boolean =
    hasAnyPerm("delete_product", "edit_product", "manage_warehouses", "manage_production")

private data class VariantPick(
    val variantId: Int,
    val productId: Int,
    val productName: String,
    val variantName: String?,
    val sku: String?,
    val stock: Int,
    val costPrice: Double
) {
    val label: String
        get() = if (variantName.isNullOrBlank() || variantName == "Standard") productName
        else "$productName ($variantName)"
}

@Composable
fun WarehouseProductionScreen() {
    var view by remember { mutableStateOf("home") }
    var warehouse by remember { mutableStateOf<JSONObject?>(null) }
    var reload by remember { mutableStateOf(0) }

    when (view) {
        "warehouses" -> WarehouseListScreen(
            reloadKey = reload,
            onBack = { view = "home" },
            onOpenStock = { warehouse = it; view = "stock" }
        )
        "stock" -> warehouse?.let { wh ->
            WarehouseStockScreen(wh, onBack = { view = "warehouses"; reload++ })
        }
        "transfers" -> TransferListScreen(onBack = { view = "home" })
        "boms" -> BomListScreen(onBack = { view = "home" })
        "production" -> ProductionListScreen(onBack = { view = "home" })
        else -> WarehouseHomeScreen(onOpen = { view = it })
    }
}

@Composable
private fun BackRow(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onBack() }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("‹", color = Blue, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(6.dp))
        Text(title, color = Blue, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

@Composable
private fun WarehouseHomeScreen(onOpen: (String) -> Unit) {
    var summary by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            summary = objOf(Api.getRoute("reports/warehouse-stock"))
        } catch (e: Exception) {
            error = e.message
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            GradientHeaderCard {
                Column {
                    Text(
                        "Warehouse & Production", color = Color.White,
                        fontWeight = FontWeight.ExtraBold, fontSize = 19.sp
                    )
                    Text(
                        "Stock locations, transfers, BOM recipes and production",
                        color = Color(0xFFCFE2FC), fontSize = 13.sp
                    )
                    summary?.let { s ->
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Badge("Total stock ${s.i("total_stock_qty")}", Color.White, BlueDark)
                            Badge("Assigned ${s.i("assigned_qty")}", BlueLight, BlueDark)
                        }
                        if (s.i("unassigned_qty") > 0) {
                            Spacer(Modifier.height(6.dp))
                            Badge("Unassigned ${s.i("unassigned_qty")}", AmberLight, Amber)
                        }
                    }
                }
            }
        }
        if (error != null) item { MessageBanner(error, isError = true) }
        item {
            AppCard {
                Column {
                    WhMenuRow(Icons.Filled.Warehouse, "Warehouses", "Locations and warehouse stock") { onOpen("warehouses") }
                    WhMenuRow(Icons.Filled.SwapHoriz, "Stock Transfers", "Move stock between warehouses") { onOpen("transfers") }
                    WhMenuRow(Icons.Filled.Category, "BOM Recipes", "Finished product and components") { onOpen("boms") }
                    WhMenuRow(Icons.Filled.Factory, "Production Orders", "Produce from BOM, deduct components") { onOpen("production") }
                }
            }
        }
        item {
            AppCard {
                Column {
                    Text("Default warehouse auto-move", fontWeight = FontWeight.SemiBold)
                    Text(
                        "POS sale deducts from the default warehouse first. " +
                            "Purchase and sales return add to default. " +
                            "No default warehouse = stock stays unassigned.",
                        color = Grey, fontSize = 13.sp
                    )
                }
            }
        }
        summary?.arr("warehouses")?.takeIf { it.isNotEmpty() }?.let { rows ->
            item { SectionTitle("Stock by warehouse") }
            items(rows) { w ->
                AppCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                w.s("name") ?: "-", fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f), maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (w.b("is_default")) Badge("Default", BlueLight, Blue)
                            if (!w.b("is_active")) Badge("Inactive", GreyLight, Grey)
                        }
                        Text(
                            "${w.i("stock_qty")} units · ${w.i("item_count")} items · ${rs(w.d("stock_value"))}",
                            color = Grey, fontSize = 13.sp
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun WhMenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).background(BlueLight, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = Blue, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = Ink)
            Text(subtitle, color = Grey, fontSize = 12.sp)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Grey)
    }
}

/* ------------------------------------------------------------- warehouses */

@Composable
private fun WarehouseListScreen(
    reloadKey: Int,
    onBack: () -> Unit,
    onOpenStock: (JSONObject) -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        try {
            rows = jsonListOf(Api.getRoute("warehouses"))
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load warehouses"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(reloadKey) { loading = true; load() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { BackRow("Warehouse & Production", onBack) }
            item { SectionTitle("Warehouses") }
            if (message != null) item { MessageBanner(message) }
            when {
                loading -> item { LoadingBox() }
                error != null -> item { ErrorBox(error!!) { scope.launch { loading = true; load() } } }
                rows.isEmpty() -> item {
                    EmptyBox("No warehouse yet. Tap + to add your first warehouse.")
                }
                else -> items(rows) { w ->
                    AppCard(onClick = { onOpenStock(w) }) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        w.s("name") ?: "-", fontWeight = FontWeight.Bold,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        w.s("code")?.takeIf { it.isNotBlank() },
                                        w.s("address")?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, color = Grey, fontSize = 12.sp, maxLines = 1,
                                            overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (w.b("is_default")) Badge("Default", BlueLight, Blue)
                                if (!w.b("is_active")) Badge("Inactive", GreyLight, Grey)
                                if (whCanManage()) {
                                    IconButton(onClick = { editing = w; showForm = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit warehouse", tint = Blue)
                                    }
                                }
                                if (whCanDelete()) {
                                    IconButton(onClick = { deleting = w }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete warehouse", tint = Red)
                                    }
                                }
                            }
                            Text(
                                "${w.i("stock_qty")} units · ${w.i("item_count")} items · ${rs(w.d("stock_value"))}",
                                color = Grey, fontSize = 13.sp
                            )
                            Text("Tap to view stock ›", color = Blue, fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(76.dp)) }
        }
        if (whCanManage()) {
            FloatingActionButton(
                onClick = { editing = null; showForm = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = Blue, contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add warehouse")
            }
        }
    }

    if (showForm) {
        WarehouseFormDialog(
            existing = editing,
            onDismiss = { showForm = false },
            onSaved = { msg -> showForm = false; message = msg; scope.launch { load() } }
        )
    }
    deleting?.let { w ->
        ConfirmDialog(
            title = "Delete warehouse?",
            message = "Delete \"${w.s("name")}\"? Warehouses with stock or history cannot be deleted; deactivate instead.",
            busy = busy,
            onDismiss = { deleting = null },
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("warehouses/${w.i("id")}")
                        message = "Warehouse deleted"
                        deleting = null
                        load()
                    } catch (e: Exception) {
                        error = e.message
                        deleting = null
                    } finally {
                        busy = false
                    }
                }
            }
        )
    }
}

@Composable
private fun WarehouseFormDialog(
    existing: JSONObject?,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.s("name") ?: "") }
    var code by remember { mutableStateOf(existing?.s("code") ?: "") }
    var address by remember { mutableStateOf(existing?.s("address") ?: "") }
    var phone by remember { mutableStateOf(existing?.s("phone") ?: "") }
    var isDefault by remember { mutableStateOf(existing?.b("is_default") ?: false) }
    var isActive by remember { mutableStateOf(existing?.b("is_active") ?: true) }
    var assignAll by remember { mutableStateOf(existing == null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (existing == null) "Add Warehouse" else "Edit Warehouse", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (error != null) MessageBanner(error, isError = true)
                FormField("Warehouse name *", name, { name = it })
                FormField("Code", code, { code = it })
                FormField("Address", address, { address = it })
                FormField("Phone", phone, { phone = it }, keyboardType = KeyboardType.Phone)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Default warehouse (POS/purchase auto-move)", Modifier.weight(1f))
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Active", Modifier.weight(1f))
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                if (existing == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = assignAll, onCheckedChange = { assignAll = it })
                        Text("Assign all current stock to this warehouse", fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && name.isNotBlank(),
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("name", name.trim()).put("code", code.trim())
                                .put("address", address.trim()).put("phone", phone.trim())
                                .put("is_default", isDefault).put("is_active", isActive)
                                .put("assign_all_stock", assignAll)
                            if (existing == null) Api.postRoute("warehouses", body)
                            else Api.putRoute("warehouses/${existing.i("id")}", body)
                            onSaved("Warehouse saved")
                        } catch (e: Exception) {
                            error = e.message ?: "Could not save warehouse"
                            saving = false
                        }
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } }
    )
}

@Composable
private fun WarehouseStockScreen(warehouse: JSONObject, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val wid = warehouse.i("id")
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var adjusting by remember { mutableStateOf<JSONObject?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<VariantPick?>(null) }

    suspend fun load() {
        try {
            val q = StringBuilder("warehouses/$wid/stock&page=1&per_page=100")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            rows = objOf(Api.getRoute(q.toString())).arr("items")
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load warehouse stock"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(search) { delay(300); load() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { BackRow("Warehouses", onBack) }
            item {
                Column {
                    Text(warehouse.s("name") ?: "Warehouse", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(
                        "Warehouse qty is part of total stock, not extra stock.",
                        color = Grey, fontSize = 12.sp
                    )
                }
            }
            item { SearchField(search, { search = it }, "Search stock in this warehouse...") }
            if (message != null) item { MessageBanner(message) }
            when {
                loading -> item { LoadingBox() }
                error != null -> item { ErrorBox(error!!) { scope.launch { loading = true; load() } } }
                rows.isEmpty() -> item {
                    EmptyBox("No stock assigned here yet. Tap + to assign a product.")
                }
                else -> items(rows) { r ->
                    AppCard(onClick = { if (whCanManage()) adjusting = r }) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.s("product_name") ?: "-", fontWeight = FontWeight.SemiBold,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val sub = listOfNotNull(
                                        r.s("variant_name")?.takeIf { it.isNotBlank() && it != "Standard" },
                                        r.s("sku")?.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) Text(sub, color = Grey, fontSize = 12.sp)
                                }
                                Badge("${r.i("qty")} here", BlueLight, Blue)
                            }
                            Text(
                                "Total stock ${r.i("total_stock")} · Unassigned ${r.i("unassigned")} · ${rs(r.d("value"))}",
                                color = Grey, fontSize = 12.sp
                            )
                            if (whCanManage()) {
                                Text("Tap to adjust qty ›", color = Blue, fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(76.dp)) }
        }
        if (whCanManage()) {
            FloatingActionButton(
                onClick = { showPicker = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = Blue, contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Assign product stock")
            }
        }
    }

    if (showPicker) {
        VariantPickerDialog(
            title = "Assign product to warehouse",
            onDismiss = { showPicker = false },
            onPick = { showPicker = false; picked = it }
        )
    }
    picked?.let { pick ->
        AdjustStockDialog(
            warehouseId = wid,
            variantId = pick.variantId,
            title = pick.label,
            currentQty = rows.firstOrNull { it.i("variant_id") == pick.variantId }?.i("qty") ?: 0,
            totalStock = pick.stock,
            onDismiss = { picked = null },
            onSaved = { picked = null; message = "Warehouse stock updated"; scope.launch { load() } }
        )
    }
    adjusting?.let { r ->
        AdjustStockDialog(
            warehouseId = wid,
            variantId = r.i("variant_id"),
            title = r.s("product_name") ?: "Product",
            currentQty = r.i("qty"),
            totalStock = r.i("total_stock"),
            onDismiss = { adjusting = null },
            onSaved = { adjusting = null; message = "Warehouse stock updated"; scope.launch { load() } }
        )
    }
}

@Composable
private fun AdjustStockDialog(
    warehouseId: Int,
    variantId: Int,
    title: String,
    currentQty: Int,
    totalStock: Int,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var qtyText by remember { mutableStateOf(currentQty.toString()) }
    var reason by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Warehouse qty", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text("Total stock: $totalStock · Now in this warehouse: $currentQty",
                    color = Grey, fontSize = 13.sp)
                if (error != null) MessageBanner(error, isError = true)
                FormField("Qty in this warehouse", qtyText,
                    { qtyText = it.filter { c -> c.isDigit() } },
                    keyboardType = KeyboardType.Number)
                FormField("Reason", reason, { reason = it },
                    placeholder = "e.g. Stock count / assign")
            }
        },
        confirmButton = {
            Button(
                enabled = !saving && qtyText.isNotBlank(),
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            Api.postRoute(
                                "warehouses/$warehouseId/adjust",
                                JSONObject().put("variant_id", variantId)
                                    .put("qty", qtyText.toIntOrNull() ?: 0)
                                    .put("reason", reason.trim())
                            )
                            onSaved()
                        } catch (e: Exception) {
                            error = e.message ?: "Could not adjust stock"
                            saving = false
                        }
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } }
    )
}

/* ---------------------------------------------------------- variant picker */

@Composable
private fun VariantPickerDialog(
    title: String,
    onDismiss: () -> Unit,
    onPick: (VariantPick) -> Unit
) {
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var products by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var variantChoices by remember { mutableStateOf<Pair<JSONObject, List<JSONObject>>?>(null) }

    LaunchedEffect(search) {
        delay(300)
        loading = true
        try {
            val q = StringBuilder("products?page=1&per_page=30")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            products = objOf(Api.get(q.toString())).arr("items")
                .filter { !it.b("is_digital") && !it.b("is_system") }
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load products"
        } finally {
            loading = false
        }
    }

    fun pickProduct(product: JSONObject) {
        scope.launch {
            loading = true
            try {
                val detail = objOf(Api.get("products/${product.i("id")}"), "product")
                val variants = detail.arr("variants")
                when {
                    variants.isEmpty() -> error = "This product has no variant."
                    variants.size == 1 -> onPick(variantPickOf(detail, variants[0]))
                    else -> variantChoices = detail to variants
                }
            } catch (e: Exception) {
                error = e.message ?: "Could not load variants"
            } finally {
                loading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (error != null) MessageBanner(error, isError = true)
                val choices = variantChoices
                if (choices != null) {
                    Text(choices.first.s("name") ?: "Product", fontWeight = FontWeight.SemiBold)
                    Text("Choose variant", color = Grey, fontSize = 12.sp)
                    LazyColumn(Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(choices.second) { v ->
                            AppCard(onClick = { onPick(variantPickOf(choices.first, v)) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(v.s("variant_name") ?: v.s("name") ?: "Standard",
                                            fontWeight = FontWeight.SemiBold)
                                        Text(v.s("sku") ?: "", color = Grey, fontSize = 12.sp)
                                    }
                                    StockBadge(v.d("stock"))
                                }
                            }
                        }
                    }
                } else {
                    SearchField(search, { search = it }, "Search product...")
                    if (loading) LoadingBox()
                    LazyColumn(Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(products) { p ->
                            AppCard(onClick = { pickProduct(p) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(p.s("name") ?: p.s("product_name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, maxLines = 2,
                                            overflow = TextOverflow.Ellipsis)
                                        Text(p.s("sku") ?: "", color = Grey, fontSize = 12.sp)
                                    }
                                    StockBadge(p.d("stock"))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun variantPickOf(product: JSONObject, variant: JSONObject) = VariantPick(
    variantId = variant.i("id"),
    productId = product.i("id"),
    productName = product.s("name") ?: product.s("product_name") ?: "-",
    variantName = variant.s("variant_name") ?: variant.s("name"),
    sku = variant.s("sku") ?: product.s("sku"),
    stock = variant.i("stock"),
    costPrice = variant.d("cost_price")
)

private suspend fun loadWarehouses(): List<JSONObject> = jsonListOf(Api.getRoute("warehouses"))

private fun warehouseOptions(rows: List<JSONObject>, activeOnly: Boolean = true) =
    rows.filter { !activeOnly || it.b("is_active") }
        .map { it.i("id") to (it.s("name") ?: "-") }

/* -------------------------------------------------------------- transfers */

private data class TransferLine(val pick: VariantPick, var qtyText: String)

@Composable
private fun TransferListScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf("list") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    var cancelling by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        try {
            rows = objOf(Api.getRoute("stock-transfers&page=1&per_page=50")).arr("items")
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load transfers"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(view) { if (view == "list") { loading = true; load() } }

    if (view == "create") {
        TransferCreateScreen(
            onBack = { view = "list" },
            onSaved = { message = "Stock transferred"; view = "list" }
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { BackRow("Warehouse & Production", onBack) }
            item { SectionTitle("Stock Transfers") }
            if (message != null) item { MessageBanner(message) }
            when {
                loading -> item { LoadingBox() }
                error != null -> item { ErrorBox(error!!) { scope.launch { loading = true; load() } } }
                rows.isEmpty() -> item { EmptyBox("No stock transfer yet. Tap + to move stock.") }
                else -> items(rows) { t ->
                    AppCard(onClick = { detail = t }) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.s("transfer_no") ?: "-", fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                StatusBadge(t.s("status"))
                            }
                            Text(
                                "${t.s("from_warehouse_name")} → ${t.s("to_warehouse_name")}",
                                color = Ink, fontSize = 13.sp, maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${prettyDate(t.s("transfer_date"))} · ${t.i("total_qty")} units · ${t.arr("items").size} items",
                                color = Grey, fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(76.dp)) }
        }
        if (whCanManage()) {
            FloatingActionButton(
                onClick = { view = "create" },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = Blue, contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New stock transfer")
            }
        }
    }

    detail?.let { t ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(t.s("transfer_no") ?: "Transfer", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KeyValue("From", t.s("from_warehouse_name") ?: "-")
                    KeyValue("To", t.s("to_warehouse_name") ?: "-")
                    KeyValue("Date", prettyDate(t.s("transfer_date")))
                    KeyValue("Status", t.s("status") ?: "-")
                    t.s("note")?.takeIf { it.isNotBlank() }?.let { KeyValue("Note", it) }
                    Spacer(Modifier.height(4.dp))
                    t.arr("items").forEach { it2 ->
                        Row {
                            Text(it2.s("product_name") ?: "-", Modifier.weight(1f),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("x ${it2.i("qty")}", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                if (whCanManage() && t.s("status") == "completed") {
                    Button(
                        onClick = { cancelling = t; detail = null },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Red)
                    ) { Text("Cancel transfer") }
                }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("Close") } }
        )
    }
    cancelling?.let { t ->
        ConfirmDialog(
            title = "Cancel transfer?",
            message = "Stock will move back to ${t.s("from_warehouse_name")}.",
            confirmLabel = "Cancel transfer",
            busy = busy,
            onDismiss = { cancelling = null },
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.postRoute("stock-transfers/${t.i("id")}/cancel", JSONObject())
                        message = "Transfer cancelled, stock returned"
                        cancelling = null
                        load()
                    } catch (e: Exception) {
                        error = e.message
                        cancelling = null
                    } finally {
                        busy = false
                    }
                }
            }
        )
    }
}

@Composable
private fun TransferCreateScreen(onBack: () -> Unit, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var warehouses by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var fromId by remember { mutableStateOf<Int?>(null) }
    var toId by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<TransferLine>>(emptyList()) }
    var showPicker by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            warehouses = loadWarehouses()
            val active = warehouses.filter { it.b("is_active") }
            fromId = active.firstOrNull { it.b("is_default") }?.i("id") ?: active.firstOrNull()?.i("id")
            toId = active.firstOrNull { it.i("id") != fromId }?.i("id")
        } catch (e: Exception) {
            error = e.message ?: "Could not load warehouses"
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { BackRow("Stock Transfers", onBack) }
        item { SectionTitle("New Stock Transfer") }
        if (error != null) item { MessageBanner(error, isError = true) }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    IdDropdown("From warehouse", warehouseOptions(warehouses), fromId,
                        { fromId = it }, allowNone = false)
                    IdDropdown("To warehouse", warehouseOptions(warehouses), toId,
                        { toId = it }, allowNone = false)
                    FormField("Note", note, { note = it }, placeholder = "Optional")
                }
            }
        }
        item { SectionTitle("Items") }
        if (lines.isEmpty()) {
            item { EmptyBox("No item yet. Add a product to transfer.") }
        }
        items(lines) { line ->
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(line.pick.label, fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Total stock ${line.pick.stock}", color = Grey, fontSize = 12.sp)
                        }
                        IconButton(onClick = { lines = lines - line }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove item", tint = Red)
                        }
                    }
                    FormField("Transfer qty", line.qtyText, { v ->
                        val clean = v.filter { it.isDigit() }
                        lines = lines.map { if (it === line) it.copy(qtyText = clean) else it }
                    }, keyboardType = KeyboardType.Number)
                }
            }
        }
        item {
            OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add product")
            }
        }
        item {
            PrimaryButton(
                text = "Transfer stock",
                loading = saving,
                enabled = fromId != null && toId != null && fromId != toId && lines.isNotEmpty() &&
                    lines.all { (it.qtyText.toIntOrNull() ?: 0) > 0 },
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val itemsArr = JSONArray()
                            lines.forEach { line ->
                                itemsArr.put(JSONObject()
                                    .put("variant_id", line.pick.variantId)
                                    .put("qty", line.qtyText.toIntOrNull() ?: 0))
                            }
                            Api.postRoute("stock-transfers", JSONObject()
                                .put("from_warehouse_id", fromId)
                                .put("to_warehouse_id", toId)
                                .put("note", note.trim())
                                .put("items", itemsArr))
                            onSaved()
                        } catch (e: Exception) {
                            error = e.message ?: "Transfer failed"
                            saving = false
                        }
                    }
                }
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showPicker) {
        VariantPickerDialog(
            title = "Add transfer item",
            onDismiss = { showPicker = false },
            onPick = { pick ->
                showPicker = false
                if (lines.none { it.pick.variantId == pick.variantId }) {
                    lines = lines + TransferLine(pick, "1")
                }
            }
        )
    }
}

/* -------------------------------------------------------------------- BOM */

private data class BomLine(
    val pick: VariantPick,
    var qtyText: String,
    var unit: String,
    var wastageText: String
)

@Composable
private fun BomListScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf("list") }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var deleting by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        try {
            rows = objOf(Api.getRoute("boms&page=1&per_page=50")).arr("items")
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load BOMs"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(view) { if (view == "list") { loading = true; load() } }

    if (view == "form") {
        BomFormScreen(
            existing = editing,
            onBack = { view = "list" },
            onSaved = { message = "BOM saved"; view = "list" }
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { BackRow("Warehouse & Production", onBack) }
            item { SectionTitle("BOM Recipes") }
            if (message != null) item { MessageBanner(message) }
            when {
                loading -> item { LoadingBox() }
                error != null -> item { ErrorBox(error!!) { scope.launch { loading = true; load() } } }
                rows.isEmpty() -> item { EmptyBox("No BOM yet. Tap + to create a recipe.") }
                else -> items(rows) { b ->
                    AppCard(onClick = { if (whCanManage()) { editing = b; view = "form" } }) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(b.s("name") ?: "-", fontWeight = FontWeight.Bold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "Makes ${qty(b.d("output_qty"))} x ${b.s("finished_product_name")}",
                                        color = Grey, fontSize = 12.sp, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!b.b("is_active")) Badge("Inactive", GreyLight, Grey)
                                if (whCanDelete()) {
                                    IconButton(onClick = { deleting = b }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete BOM", tint = Red)
                                    }
                                }
                            }
                            Text(
                                "${b.i("component_count")} components · Est. cost ${rs(b.d("estimated_cost"))} · Unit ${rs(b.d("estimated_unit_cost"))}",
                                color = Grey, fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(76.dp)) }
        }
        if (whCanManage()) {
            FloatingActionButton(
                onClick = { editing = null; view = "form" },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = Blue, contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add BOM")
            }
        }
    }

    deleting?.let { b ->
        ConfirmDialog(
            title = "Delete BOM?",
            message = "Delete \"${b.s("name")}\"? BOMs with production history cannot be deleted; deactivate instead.",
            busy = busy,
            onDismiss = { deleting = null },
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("boms/${b.i("id")}")
                        message = "BOM deleted"
                        deleting = null
                        load()
                    } catch (e: Exception) {
                        error = e.message
                        deleting = null
                    } finally {
                        busy = false
                    }
                }
            }
        )
    }
}

@Composable
private fun BomFormScreen(
    existing: JSONObject?,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.s("name") ?: "") }
    var outputText by remember { mutableStateOf(fmtInput(existing?.d("output_qty") ?: 1.0)) }
    var note by remember { mutableStateOf(existing?.s("note") ?: "") }
    var isActive by remember { mutableStateOf(existing?.b("is_active") ?: true) }
    var finished by remember {
        mutableStateOf(existing?.let {
            VariantPick(
                it.i("finished_variant_id"), it.i("finished_product_id"),
                it.s("finished_product_name") ?: "-", it.s("finished_variant_name"),
                it.s("finished_sku"), 0, 0.0
            )
        })
    }
    var lines by remember {
        mutableStateOf(existing?.arr("items")?.map { it2 ->
            BomLine(
                VariantPick(it2.i("variant_id"), it2.i("product_id"),
                    it2.s("product_name") ?: "-", it2.s("variant_name"),
                    it2.s("sku"), 0, it2.d("cost_price")),
                fmtInput(it2.d("qty")), it2.s("unit") ?: "", fmtInput(it2.d("wastage_pct"))
            )
        } ?: emptyList())
    }
    var pickerFor by remember { mutableStateOf<String?>(null) } // finished | component
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val estCost = lines.sumOf { line ->
        (line.qtyText.toDoubleOrNull() ?: 0.0) *
            (1 + (line.wastageText.toDoubleOrNull() ?: 0.0) / 100) * line.pick.costPrice
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { BackRow("BOM Recipes", onBack) }
        item { SectionTitle(if (existing == null) "New BOM" else "Edit BOM") }
        if (error != null) item { MessageBanner(error, isError = true) }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FormField("BOM name", name, { name = it },
                        placeholder = "e.g. Lamp production recipe")
                    Text("Finished product", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    OutlinedButton(
                        onClick = { pickerFor = "finished" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            finished?.label ?: "Choose finished product",
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    AmountField("Output qty (finished units per recipe)", outputText, { outputText = it })
                    FormField("Note", note, { note = it }, placeholder = "Optional")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Active", Modifier.weight(1f))
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            }
        }
        item { SectionTitle("Components") }
        if (lines.isEmpty()) {
            item { EmptyBox("No component yet. Add the raw materials.") }
        }
        items(lines) { line ->
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(line.pick.label, fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("Cost ${rs(line.pick.costPrice)}", color = Grey, fontSize = 12.sp)
                        }
                        IconButton(onClick = { lines = lines - line }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove component", tint = Red)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            AmountField("Qty", line.qtyText, { v ->
                                lines = lines.map { if (it === line) it.copy(qtyText = v) else it }
                            })
                        }
                        Box(Modifier.weight(1f)) {
                            FormField("Unit", line.unit, { v ->
                                lines = lines.map { if (it === line) it.copy(unit = v) else it }
                            }, placeholder = "pcs / kg / m")
                        }
                        Box(Modifier.weight(1f)) {
                            AmountField("Wastage %", line.wastageText, { v ->
                                lines = lines.map { if (it === line) it.copy(wastageText = v) else it }
                            })
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { pickerFor = "component" }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add component")
            }
        }
        item {
            AppCard {
                Column {
                    KeyValue("Estimated recipe cost", rs(estCost), bold = true)
                    val out = outputText.toDoubleOrNull() ?: 1.0
                    if (out > 0) KeyValue("Estimated unit cost", rs(estCost / out))
                }
            }
        }
        item {
            PrimaryButton(
                text = "Save BOM",
                loading = saving,
                enabled = finished != null && lines.isNotEmpty() &&
                    lines.all { (it.qtyText.toDoubleOrNull() ?: 0.0) > 0 } &&
                    (outputText.toDoubleOrNull() ?: 0.0) > 0,
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val itemsArr = JSONArray()
                            lines.forEach { line ->
                                itemsArr.put(JSONObject()
                                    .put("variant_id", line.pick.variantId)
                                    .put("qty", line.qtyText.toDoubleOrNull() ?: 0.0)
                                    .put("unit", line.unit.trim())
                                    .put("wastage_pct", line.wastageText.toDoubleOrNull() ?: 0.0))
                            }
                            val body = JSONObject()
                                .put("name", name.trim())
                                .put("finished_variant_id", finished!!.variantId)
                                .put("output_qty", outputText.toDoubleOrNull() ?: 1.0)
                                .put("note", note.trim())
                                .put("is_active", isActive)
                                .put("items", itemsArr)
                            if (existing == null) Api.postRoute("boms", body)
                            else Api.putRoute("boms/${existing.i("id")}", body)
                            onSaved()
                        } catch (e: Exception) {
                            error = e.message ?: "Could not save BOM"
                            saving = false
                        }
                    }
                }
            )
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    pickerFor?.let { which ->
        VariantPickerDialog(
            title = if (which == "finished") "Choose finished product" else "Add component",
            onDismiss = { pickerFor = null },
            onPick = { pick ->
                pickerFor = null
                if (which == "finished") {
                    finished = pick
                    if (name.isBlank()) name = "${pick.productName} BOM"
                } else if (lines.none { it.pick.variantId == pick.variantId }) {
                    lines = lines + BomLine(pick, "1", "pcs", "0")
                }
            }
        )
    }
}

/* ------------------------------------------------------------- production */

@Composable
private fun ProductionListScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf("list") }
    var filter by remember { mutableStateOf("All") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }

    suspend fun load() {
        try {
            val q = StringBuilder("production-orders&page=1&per_page=50")
            if (filter != "All") q.append("&status=").append(filter.lowercase())
            rows = objOf(Api.getRoute(q.toString())).arr("items")
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load production orders"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(view, filter) { if (view == "list") { loading = true; load() } }

    if (view == "create") {
        ProductionCreateScreen(
            onBack = { view = "list" },
            onSaved = { msg -> message = msg; view = "list" }
        )
        return
    }
    detail?.let { order ->
        ProductionDetailScreen(
            order = order,
            onBack = { detail = null; scope.launch { load() } },
            onChanged = { msg -> message = msg; detail = null; scope.launch { load() } }
        )
        return
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { BackRow("Warehouse & Production", onBack) }
            item { SectionTitle("Production Orders") }
            item {
                ChoiceChips(listOf("All", "Draft", "Completed", "Cancelled"), filter) { filter = it }
            }
            if (message != null) item { MessageBanner(message) }
            when {
                loading -> item { LoadingBox() }
                error != null -> item { ErrorBox(error!!) { scope.launch { loading = true; load() } } }
                rows.isEmpty() -> item { EmptyBox("No production order yet. Tap + to produce.") }
                else -> items(rows) { o ->
                    AppCard(onClick = { detail = o }) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(o.s("order_no") ?: "-", fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis)
                                StatusBadge(o.s("status"))
                            }
                            Text(
                                "${o.s("finished_product_name")} x ${o.i("qty")} → ${o.s("warehouse_name")}",
                                color = Ink, fontSize = 13.sp, maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (o.s("status") == "completed")
                                    "${prettyDate(o.s("production_date"))} · Cost ${rs(o.d("total_cost"))} · Unit ${rs(o.d("unit_cost"))}"
                                else prettyDate(o.s("production_date")),
                                color = Grey, fontSize = 12.sp
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(76.dp)) }
        }
        if (whCanManage()) {
            FloatingActionButton(
                onClick = { view = "create" },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                containerColor = Blue, contentColor = Color.White
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New production order")
            }
        }
    }
}

@Composable
private fun ProductionCreateScreen(onBack: () -> Unit, onSaved: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var boms by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var warehouses by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var bomId by remember { mutableStateOf<Int?>(null) }
    var warehouseId by remember { mutableStateOf<Int?>(null) }
    var qtyText by remember { mutableStateOf("1") }
    var note by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            boms = objOf(Api.getRoute("boms&page=1&per_page=100")).arr("items")
                .filter { it.b("is_active") }
            warehouses = loadWarehouses()
            bomId = boms.firstOrNull()?.i("id")
            val active = warehouses.filter { it.b("is_active") }
            warehouseId = active.firstOrNull { it.b("is_default") }?.i("id")
                ?: active.firstOrNull()?.i("id")
        } catch (e: Exception) {
            error = e.message ?: "Could not load BOMs / warehouses"
        }
    }

    val bom = boms.firstOrNull { it.i("id") == bomId }
    val produceQty = qtyText.toIntOrNull() ?: 0

    fun save(complete: Boolean) {
        saving = true
        error = null
        scope.launch {
            try {
                Api.postRoute("production-orders", JSONObject()
                    .put("bom_id", bomId)
                    .put("warehouse_id", warehouseId)
                    .put("qty", produceQty)
                    .put("note", note.trim())
                    .put("complete", complete))
                onSaved(if (complete) "Production completed, stock updated" else "Production draft saved")
            } catch (e: Exception) {
                error = e.message ?: "Production failed"
                saving = false
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { BackRow("Production Orders", onBack) }
        item { SectionTitle("New Production") }
        if (error != null) item { MessageBanner(error, isError = true) }
        if (boms.isEmpty() && error == null) {
            item { EmptyBox("No active BOM yet. Create a BOM recipe first.") }
        }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    IdDropdown(
                        "BOM recipe",
                        boms.map { it.i("id") to "${it.s("name")} (${it.s("finished_product_name")})" },
                        bomId, { bomId = it }, allowNone = false
                    )
                    IdDropdown("Finished stock warehouse", warehouseOptions(warehouses),
                        warehouseId, { warehouseId = it }, allowNone = false)
                    FormField("Produce qty", qtyText,
                        { qtyText = it.filter { c -> c.isDigit() } },
                        keyboardType = KeyboardType.Number)
                    FormField("Note", note, { note = it }, placeholder = "Optional")
                }
            }
        }
        bom?.let { b ->
            item { SectionTitle("Components needed") }
            items(b.arr("items")) { it2 ->
                val need = if (produceQty > 0 && b.d("output_qty") > 0)
                    ceil(it2.d("qty") / b.d("output_qty") * produceQty *
                        (1 + it2.d("wastage_pct") / 100) - 1e-9).toInt() else 0
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it2.s("product_name") ?: "-", fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${qty(it2.d("qty"))} ${it2.s("unit") ?: ""} per recipe" +
                                    if (it2.d("wastage_pct") > 0) " + ${qty(it2.d("wastage_pct"))}% wastage" else "",
                                color = Grey, fontSize = 12.sp
                            )
                        }
                        Badge("Need $need", AmberLight, Amber)
                    }
                }
            }
            item {
                AppCard {
                    Column {
                        KeyValue("Finished product", "${b.s("finished_product_name")} x $produceQty")
                        KeyValue("Estimated cost",
                            rs(b.d("estimated_unit_cost") * produceQty), bold = true)
                        Text(
                            "Actual cost uses FIFO batch cost when completed.",
                            color = Grey, fontSize = 12.sp
                        )
                    }
                }
            }
        }
        item {
            PrimaryButton(
                text = "Complete production",
                loading = saving,
                enabled = bomId != null && warehouseId != null && produceQty > 0,
                onClick = { save(complete = true) }
            )
        }
        item {
            OutlinedButton(
                onClick = { save(complete = false) },
                enabled = !saving && bomId != null && warehouseId != null && produceQty > 0,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save as draft") }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun ProductionDetailScreen(
    order: JSONObject,
    onBack: () -> Unit,
    onChanged: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf(order) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmAction by remember { mutableStateOf<String?>(null) } // complete | cancel

    fun act(action: String) {
        busy = true
        error = null
        scope.launch {
            try {
                val result = objOf(Api.postRoute(
                    "production-orders/${current.i("id")}/$action", JSONObject()))
                current = result
                onChanged(
                    if (action == "complete") "Production completed, stock updated"
                    else "Production cancelled"
                )
            } catch (e: Exception) {
                error = e.message ?: "Action failed"
                busy = false
                confirmAction = null
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { BackRow("Production Orders", onBack) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(current.s("order_no") ?: "Production", fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp, modifier = Modifier.weight(1f), maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                StatusBadge(current.s("status"))
            }
        }
        if (error != null) item { MessageBanner(error, isError = true) }
        item {
            AppCard {
                Column {
                    KeyValue("Finished product",
                        "${current.s("finished_product_name")} x ${current.i("qty")}", bold = true)
                    KeyValue("BOM", current.s("bom_name") ?: "-")
                    KeyValue("Warehouse", current.s("warehouse_name") ?: "-")
                    KeyValue("Date", prettyDate(current.s("production_date")))
                    if (current.s("status") == "completed") {
                        KeyValue("Total cost", rs(current.d("total_cost")), bold = true)
                        KeyValue("Unit cost", rs(current.d("unit_cost")))
                    }
                    current.s("note")?.takeIf { it.isNotBlank() }?.let { KeyValue("Note", it) }
                }
            }
        }
        item { SectionTitle("Components") }
        items(current.arr("items")) { it2 ->
            AppCard {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(it2.s("product_name") ?: "-", fontWeight = FontWeight.SemiBold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${qty(it2.d("bom_qty"))} ${it2.s("unit") ?: ""}" +
                                    if (it2.d("wastage_pct") > 0) " + ${qty(it2.d("wastage_pct"))}% wastage" else "",
                                color = Grey, fontSize = 12.sp
                            )
                        }
                        Badge("x ${it2.i("required_qty")}", BlueLight, Blue)
                    }
                    if (current.s("status") == "completed") {
                        Text(
                            "Cost ${rs(it2.d("total_cost"))} (${rs(it2.d("unit_cost"))} each)",
                            color = Grey, fontSize = 12.sp
                        )
                    }
                }
            }
        }
        if (whCanManage() && current.s("status") == "draft") {
            item {
                PrimaryButton("Complete production", onClick = { confirmAction = "complete" },
                    loading = busy)
            }
        }
        if (whCanManage() && current.s("status") != "cancelled") {
            item {
                OutlinedButton(
                    onClick = { confirmAction = "cancel" },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Cancel production", color = Red) }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    confirmAction?.let { action ->
        ConfirmDialog(
            title = if (action == "complete") "Complete production?" else "Cancel production?",
            message = if (action == "complete")
                "Components will be deducted from stock and ${current.i("qty")} finished units added to ${current.s("warehouse_name")}."
            else if (current.s("status") == "completed")
                "Finished stock will be removed and components returned to stock."
            else "This draft will be cancelled. No stock will change.",
            confirmLabel = if (action == "complete") "Complete" else "Cancel production",
            busy = busy,
            onDismiss = { confirmAction = null },
            onConfirm = { act(action) }
        )
    }
}
