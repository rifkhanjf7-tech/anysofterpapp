@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import org.json.JSONObject

/** Shared list for sales (isPurchase=false) and purchases (isPurchase=true). */
@Composable
fun OrdersScreen(isPurchase: Boolean, onOpen: (Int) -> Unit) {
    val endpoint = if (isPurchase) "purchases" else "sales"
    val partyKey = if (isPurchase) "supplier_name" else "customer_name"
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var search by remember { mutableStateOf("") }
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
            val q = StringBuilder("$endpoint?page=$page&per_page=30")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            val data = Api.get(q.toString()) as JSONObject
            val newItems = data.arr("items")
            rows = if (reset) newItems else rows + newItems
            total = data.i("total")
        } catch (e: Exception) {
            error = e.message ?: "Failed to load."
        } finally {
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(search) {
        delay(350)
        load(reset = true)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        SearchField(
            search, { search = it },
            if (isPurchase) "Search purchases, supplier, invoice..." else "Search sales, customer, invoice..."
        )
        Spacer(Modifier.height(10.dp))
        Refreshable(onRefresh = { load(reset = true) }) {
            when {
                loading && rows.isEmpty() -> LoadingBox()
                error != null && rows.isEmpty() -> ErrorBox(error!!) { scope.launch { load(true) } }
                rows.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    item { EmptyBox(if (isPurchase) "No purchases found" else "No sales found") }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { Text("$total ${if (isPurchase) "purchases" else "sales"}", color = Grey, fontSize = 12.sp) }
                    items(rows.size) { idx ->
                        val o = rows[idx]
                        AppCard(onClick = { onOpen(o.i("id")) }) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            o.s("invoice_no") ?: "#${o.i("id")}",
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        Text(
                                            o.s(partyKey) ?: if (isPurchase) "-" else "Walk-in",
                                            color = Grey, fontSize = 13.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            prettyDateTime(o.s("created_at")) +
                                                (if (o.i("item_count") > 0) "  •  ${o.i("item_count")} rows" else ""),
                                            color = Grey, fontSize = 12.sp
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(rs(o.d("grand_total")), fontWeight = FontWeight.Bold, color = Ink)
                                        if (o.d("due") > 0) {
                                            Text("Due ${rs(o.d("due"))}", color = Red, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        } else {
                                            Text("Paid", color = Green, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    o.s("order_source")?.let { Badge(it, BlueLight, Blue) }
                                    StatusBadge(o.s("status"))
                                    o.s("delivery_status")?.let { StatusBadge(it) }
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
}

@Composable
fun OrderDetailScreen(isPurchase: Boolean, orderId: Int) {
    val endpoint = if (isPurchase) "purchases" else "sales"
    val partyKey = if (isPurchase) "supplier_name" else "customer_name"
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (data == null) loading = true
        error = null
        try {
            data = Api.get("$endpoint/$orderId") as JSONObject
        } catch (e: Exception) {
            error = e.message ?: "Failed to load details."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(orderId) { load() }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> {
                val o = data!!
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(4.dp)) }
                    item {
                        AppCard {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            o.s("invoice_no") ?: "#${o.i("id")}",
                                            fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink
                                        )
                                        Text(prettyDateTime(o.s("created_at")), color = Grey, fontSize = 13.sp)
                                    }
                                    StatusBadge(o.s("status"))
                                }
                                Spacer(Modifier.height(10.dp))
                                KeyValue(if (isPurchase) "Supplier" else "Customer", o.s(partyKey) ?: "-")
                                o.s("phone")?.let { KeyValue("Phone", it) }
                                o.s("order_source")?.let { KeyValue("Source", it) }
                                o.s("delivery_status")?.let { KeyValue("Delivery", it) }
                            }
                        }
                    }
                    val lineItems = o.arr("items")
                    item { SectionTitle("Items (${lineItems.size})") }
                    if (lineItems.isEmpty()) {
                        item { AppCard { EmptyBox("No rows") } }
                    } else {
                        items(lineItems.size) { idx ->
                            val li = lineItems[idx]
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(li.s("product_name") ?: "-", fontWeight = FontWeight.SemiBold, color = Ink)
                                        val meta = listOfNotNull(li.s("variant_name"), li.s("sku")?.let { "SKU $it" })
                                            .joinToString("  •  ")
                                        if (meta.isNotBlank()) Text(meta, color = Grey, fontSize = 12.sp)
                                        Text(
                                            "${qty(li.d("quantity"))} x ${rs(li.d("unit_price"))}",
                                            color = Grey, fontSize = 13.sp
                                        )
                                    }
                                    Text(rs(li.d("total_price")), fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    }
                    item {
                        AppCard {
                            Column {
                                Text("Summary", fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                                Spacer(Modifier.height(6.dp))
                                KeyValue("Grand total", rs(o.d("grand_total")), Ink, bold = true)
                                KeyValue("Paid", rs(o.d("paid_amount")), Green)
                                KeyValue(
                                    "Due", rs(o.d("due")),
                                    if (o.d("due") > 0) Red else Green, bold = true
                                )
                            }
                        }
                    }
                    val payments = o.arr("payments")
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
                                            (pay.s("method") ?: "Payment").replaceFirstChar { it.uppercase() },
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        Text(prettyDateTime(pay.s("created_at")), color = Grey, fontSize = 12.sp)
                                    }
                                    Text(rs(pay.d("amount")), fontWeight = FontWeight.Bold, color = Green)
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
