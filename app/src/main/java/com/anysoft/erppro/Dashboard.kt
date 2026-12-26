@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Store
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

@Composable
fun DashboardScreen(
    onOpenTab: (String) -> Unit,
    onOpenProduct: (Int) -> Unit,
    onOpenSale: (Int) -> Unit,
    onOpenNotifications: () -> Unit = {}
) {
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var unread by remember { mutableStateOf(Prefs.notifLastUnread) }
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

    LaunchedEffect(Unit) {
        load()
        try { val n = Api.get("notifications") as JSONObject; unread = n.i("unread_count"); Prefs.notifLastUnread = unread } catch (_: Exception) {}
    }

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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (name.isNotBlank()) "Hello, $name" else "Hello",
                                    fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Ink
                                )
                                Text(company, color = Grey, fontSize = 13.sp)
                            }
                            Box(
                                Modifier.size(48.dp).background(BlueLight, RoundedCornerShape(16.dp))
                                    .clickable { onOpenNotifications() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Notifications, "Notifications", tint = Blue, modifier = Modifier.size(26.dp))
                                if (unread > 0) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd).padding(4.dp)
                                            .background(Color(0xFFD32F2F), RoundedCornerShape(10.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    ) {
                                        Text(if (unread > 99) "99+" else "$unread", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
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
                                    "${d.i("today_sales_orders")} orders today" +
                                        if (d.has("today_expenses")) {
                                            "  •  Expenses ${rsShort(d.d("today_expenses"))}"
                                        } else "",
                                    color = Color(0xFFCFE2FC), fontSize = 13.sp
                                )
                                if (d.has("total_customers") || d.has("active_repairs") ||
                                    d.d("pending_commission") > 0
                                ) {
                                    Spacer(Modifier.height(12.dp))
                                    val heroStats = buildList {
                                        if (d.has("total_customers")) add("Customers" to d.i("total_customers").toString())
                                        if (d.has("total_suppliers")) add("Suppliers" to d.i("total_suppliers").toString())
                                        if (d.has("active_repairs")) add("Active repairs" to d.i("active_repairs").toString())
                                        if (d.d("pending_commission") > 0) add("Commission due" to rsShort(d.d("pending_commission")))
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        heroStats.chunked(2).forEach { rowStats ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                rowStats.forEach { (label, value) ->
                                                    HeroStat(label, value, Modifier.weight(1f))
                                                }
                                                if (rowStats.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatCard(
                                "Purchases", rs(d.d("today_purchase")),
                                Modifier.weight(1f),
                                sub = "Today",
                                icon = Icons.Filled.ShoppingBag
                            )
                            StatCard(
                                "Total Products", d.i("total_products").toString(),
                                Modifier.weight(1f),
                                sub = "${d.i("low_stock_count")} low stock",
                                icon = Icons.Filled.Inventory2
                            )
                        }
                    }
                    if (d.has("month_expenses")) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                StatCard(
                                    "Month Expenses", rs(d.d("month_expenses")),
                                    Modifier.weight(1f),
                                    icon = Icons.Filled.Assessment
                                )
                                StatCard(
                                    "Today Expenses", rs(d.d("today_expenses")),
                                    Modifier.weight(1f),
                                    icon = Icons.Filled.ReceiptLong
                                )
                            }
                        }
                    }
                    item {
                        SectionTitle("Quick actions")
                        val actions = buildList<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, String>> {
                            if (hasPerm("view_pos")) add(Triple(Icons.Filled.ShoppingCart, "POS", "pos"))
                            if (hasPerm("view_products")) add(Triple(Icons.Filled.Inventory2, "Products", "products"))
                            if (hasPerm("view_sales")) add(Triple(Icons.Filled.ReceiptLong, "Sales", "sales"))
                            if (hasPerm("view_purchases")) add(Triple(Icons.Filled.ShoppingBag, "Purchases", "purchases"))
                            if (hasPerm("view_customers")) add(Triple(Icons.Filled.People, "Customers", "customers"))
                            if (hasPerm("view_suppliers")) add(Triple(Icons.Filled.Store, "Suppliers", "suppliers"))
                            if (hasPerm("view_reports")) add(Triple(Icons.Filled.Assessment, "Reports", "reports"))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            actions.chunked(4).forEach { rowActions ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rowActions.forEach { (icon, label, key) ->
                                        QuickAction(icon, label, Modifier.weight(1f)) { onOpenTab(key) }
                                    }
                                    repeat(4 - rowActions.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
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


@Composable
private fun HeroStat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(10.dp)
    ) {
        Text(label, color = Color(0xFFCFE2FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(
            value, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SplashScreen() {
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BlueDark, Blue))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painterResource(R.drawable.splash_logo), "Anysoft ERP",
                Modifier.size(220.dp).clip(CircleShape).background(Color.White)
            )
            Spacer(Modifier.height(18.dp))
            Text("Anysoft ERP", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
            Text("Business, beautifully managed", color = Color(0xFFCFE2FC), fontSize = 14.sp)
        }
    }
}
