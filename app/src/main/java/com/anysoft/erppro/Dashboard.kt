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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

@Composable
fun DashboardScreen(
    onOpenTab: (String) -> Unit,
    onOpenProduct: (Int) -> Unit,
    onOpenSale: (Int) -> Unit
) {
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val user = Prefs.user()
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (data == null) loading = true
        error = null
        try {
            data = Api.get("dashboard") as JSONObject
        } catch (e: Exception) {
            error = e.message ?: "Failed to load dashboard."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> {
                val d = data!!
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(4.dp)) }
                    item {
                        val name = user?.s("username") ?: ""
                        val company = user?.s("company_name") ?: user?.s("store_name") ?: "Anysoft ERP"
                        Column {
                            Text(
                                if (name.isNotBlank()) "Hello, $name" else "Hello",
                                fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Ink
                            )
                            Text(company, color = Grey, fontSize = 13.sp)
                        }
                    }
                    item {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(listOf(BlueDark, Blue)),
                                    RoundedCornerShape(20.dp)
                                )
                                .padding(20.dp)
                        ) {
                            Column {
                                Text("TODAY'S SALES", color = Color(0xFFCFE2FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    rs(d.d("today_sales")),
                                    color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "${d.i("today_sales_orders")} orders today",
                                    color = Color(0xFFCFE2FC), fontSize = 13.sp
                                )
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard(
                                "Today's Purchases", rs(d.d("today_purchase")),
                                Modifier.weight(1f)
                            )
                            StatCard(
                                "Total Products", d.i("total_products").toString(),
                                Modifier.weight(1f),
                                sub = "${d.i("low_stock_count")} low stock"
                            )
                        }
                    }
                    item {
                        SectionTitle("Quick actions")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (hasPerm("view_pos")) {
                                QuickAction(Icons.Filled.ShoppingCart, "POS", Modifier.weight(1f)) { onOpenTab("pos") }
                            }
                            if (hasPerm("view_products")) {
                                QuickAction(Icons.Filled.Inventory2, "Products", Modifier.weight(1f)) { onOpenTab("products") }
                            }
                            if (hasPerm("view_sales")) {
                                QuickAction(Icons.Filled.ReceiptLong, "Sales", Modifier.weight(1f)) { onOpenTab("sales") }
                            }
                            if (hasPerm("view_customers")) {
                                QuickAction(Icons.Filled.People, "Customers", Modifier.weight(1f)) { onOpenTab("customers") }
                            }
                            if (hasPerm("view_reports")) {
                                QuickAction(Icons.Filled.Assessment, "Reports", Modifier.weight(1f)) { onOpenTab("reports") }
                            }
                        }
                    }
                    item {
                        SectionTitle("Sales - last 7 days")
                        AppCard {
                            val chart = d.arr("sales_7days").map { dayLabel(it.s("date")) to it.d("total") }
                            BarChart(chart)
                        }
                    }
                    val low = d.arr("low_stock")
                    if (low.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Warning, contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Low stock alert (${d.i("low_stock_count")})",
                                    fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                        items(low.size) { idx ->
                            val p = low[idx]
                            AppCard(onClick = { onOpenProduct(p.i("id")) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    NetworkImage(p.s("image_url"), 48.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.s("name") ?: "-", fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(rs(p.d("price")), color = Grey, fontSize = 13.sp)
                                    }
                                    StockBadge(p.d("stock"))
                                }
                            }
                        }
                    }
                    val recent = d.arr("recent_sales")
                    item { SectionTitle("Recent sales") }
                    if (recent.isEmpty()) {
                        item { AppCard { EmptyBox("No recent sales") } }
                    } else {
                        items(recent.size) { idx ->
                            val sale = recent[idx]
                            AppCard(onClick = { onOpenSale(sale.i("id")) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            sale.s("invoice_no") ?: "#${sale.i("id")}",
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        Text(
                                            (sale.s("customer_name") ?: "Walk-in") + "  •  " + prettyDateTime(sale.s("created_at")),
                                            color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(rs(sale.d("grand_total")), fontWeight = FontWeight.Bold, color = Ink)
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            sale.s("order_source")?.let { Badge(it, BlueLight, Blue) }
                                            StatusBadge(sale.s("status"))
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
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .background(Color.White, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(42.dp).background(BlueLight, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Blue, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, color = Ink, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}
