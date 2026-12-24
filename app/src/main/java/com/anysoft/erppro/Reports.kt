@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun ReportsScreen() {
    var preset by remember { mutableStateOf("today") }
    var tab by remember { mutableStateOf(0) }
    // Custom range: draft pickers + applied range (Apply commits).
    var customFrom by remember { mutableStateOf(presetRange("month").first) }
    var customTo by remember { mutableStateOf(presetRange("month").second) }
    var appliedFrom by remember { mutableStateOf(customFrom) }
    var appliedTo by remember { mutableStateOf(customTo) }
    var rangeError by remember { mutableStateOf<String?>(null) }
    val tabs = listOf("Sales", "Purchase", "Stock", "Profit")

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("today" to "Today", "week" to "This Week", "month" to "This Month", "custom" to "Custom").forEach { (key, label) ->
                FilterChip(
                    selected = preset == key,
                    onClick = { preset = key },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Blue,
                        selectedLabelColor = Color.White,
                        containerColor = Color.White
                    )
                )
            }
        }
        if (preset == "custom") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                        DateField("From", customFrom, { customFrom = it; rangeError = null })
                    }
                    androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                        DateField("To", customTo, { customTo = it; rangeError = null })
                    }
                }
                if (rangeError != null) {
                    Text(rangeError!!, color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        if (customFrom.isBlank() || customTo.isBlank()) {
                            rangeError = "Pick both From and To dates."
                        } else if (customFrom > customTo) {
                            rangeError = "From date must be before To date."
                        } else {
                            rangeError = null
                            appliedFrom = customFrom
                            appliedTo = customTo
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Apply", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(2.dp))
            }
        }
        TabRow(
            selectedTabIndex = tab,
            containerColor = Color.White,
            contentColor = Blue
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    text = {
                        Text(
                            label,
                            color = if (tab == idx) Blue else Grey,
                            fontWeight = if (tab == idx) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.sp, maxLines = 1, softWrap = false
                        )
                    }
                )
            }
        }
        val (from, to) = if (preset == "custom") appliedFrom to appliedTo else presetRange(preset)
        when (tab) {
            0 -> SalesReport(from, to)
            1 -> PurchaseReport(from, to)
            2 -> StockReport()
            else -> ProfitReport(from, to)
        }
    }
}

@Composable
private fun ReportShell(
    path: String,
    content: @Composable (JSONObject) -> Unit
) {
    var data by remember(path) { mutableStateOf<JSONObject?>(null) }
    var loading by remember(path) { mutableStateOf(true) }
    var error by remember(path) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (data == null) loading = true
        error = null
        try {
            data = Api.get(path) as JSONObject
        } catch (e: Exception) {
            error = e.message ?: "Failed to load report."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(path) { load() }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                item { content(data!!) }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun SalesReport(from: String, to: String) {
    ReportShell("reports/sales?from=$from&to=$to") { d ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Total Sales", rs(d.d("total")), Modifier.weight(1f), Blue)
                StatCard("Orders", d.i("orders").toString(), Modifier.weight(1f))
            }
            StatCard("Average Order", rs(d.d("avg_order")), Modifier.fillMaxWidth())
            SectionTitle("Sales by day")
            AppCard {
                BarChart(d.arr("by_day").map { dayLabel(it.s("date")) to it.d("total") })
            }
            val bySource = d.arr("by_source")
            if (bySource.isNotEmpty()) {
                SectionTitle("By source")
                AppCard {
                    Column {
                        bySource.forEach { s ->
                            KeyValue(
                                (s.s("source") ?: "-").replaceFirstChar { it.uppercase() } +
                                    " (${s.i("orders")} orders)",
                                rs(s.d("total")), Ink, bold = true
                            )
                        }
                    }
                }
            }
            val top = d.arr("top_products")
            SectionTitle("Top products")
            if (top.isEmpty()) {
                AppCard { EmptyBox("No product sales in this period") }
            } else {
                top.forEachIndexed { idx, p ->
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${idx + 1}", fontWeight = FontWeight.ExtraBold, color = Blue, fontSize = 16.sp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.s("name") ?: "-", fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${qty(p.d("qty"))} sold", color = Grey, fontSize = 12.sp)
                            }
                            Text(rs(p.d("total")), fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PurchaseReport(from: String, to: String) {
    ReportShell("reports/purchase?from=$from&to=$to") { d ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Total Purchases", rs(d.d("total")), Modifier.weight(1f), Blue)
                StatCard("Orders", d.i("orders").toString(), Modifier.weight(1f))
            }
            StatCard("Average Order", rs(d.d("avg_order")), Modifier.fillMaxWidth())
            SectionTitle("Purchases by day")
            AppCard {
                BarChart(
                    d.arr("by_day").map { dayLabel(it.s("date")) to it.d("total") },
                    barColor = Color(0xFF7C4DFF)
                )
            }
            val top = d.arr("top_suppliers")
            SectionTitle("Top suppliers")
            if (top.isEmpty()) {
                AppCard { EmptyBox("No purchases in this period") }
            } else {
                top.forEachIndexed { idx, s ->
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${idx + 1}", fontWeight = FontWeight.ExtraBold, color = Blue, fontSize = 16.sp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.s("name") ?: "-", fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${s.i("orders")} orders", color = Grey, fontSize = 12.sp)
                            }
                            Text(rs(s.d("total")), fontWeight = FontWeight.Bold, color = Ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockReport() {
    ReportShell("reports/stock") { d ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Products", d.i("total_products").toString(), Modifier.weight(1f))
                StatCard("Variants", d.i("total_variants").toString(), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Stock Units", qty(d.d("stock_units")), Modifier.weight(1f))
                StatCard("Stock Value", rs(d.d("stock_value")), Modifier.weight(1f), Blue)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Low Stock", d.i("low_stock_count").toString(), Modifier.weight(1f), Amber)
                StatCard("Out of Stock", d.i("out_of_stock_count").toString(), Modifier.weight(1f), Red)
            }
            val out = d.arr("out_of_stock")
            if (out.isNotEmpty()) {
                SectionTitle("Out of stock")
                out.forEach { p -> StockRow(p) }
            }
            val low = d.arr("low_stock")
            if (low.isNotEmpty()) {
                SectionTitle("Low stock")
                low.forEach { p -> StockRow(p) }
            }
            if (out.isEmpty() && low.isEmpty()) {
                AppCard { EmptyBox("Stock levels look healthy") }
            }
        }
    }
}

@Composable
private fun StockRow(p: JSONObject) {
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NetworkImage(p.s("image_url"), 46.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.s("name") ?: "-", fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(rs(p.d("price")), color = Grey, fontSize = 12.sp)
            }
            StockBadge(p.d("stock"))
        }
    }
}

@Composable
private fun ProfitReport(from: String, to: String) {
    ReportShell("reports/profit?from=$from&to=$to") { d ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val net = d.d("net_profit")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Revenue", rs(d.d("revenue")), Modifier.weight(1f), Blue)
                StatCard("Orders", d.i("orders").toString(), Modifier.weight(1f))
            }
            AppCard {
                Column {
                    Text("Profit summary", fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    KeyValue("Revenue", rs(d.d("revenue")))
                    KeyValue("Cost of goods (COGS)", rs(d.d("cogs")))
                    KeyValue("Gross profit", rs(d.d("gross_profit")), Blue, bold = true)
                    KeyValue("Expenses", rs(d.d("expenses")))
                    KeyValue(
                        "Net profit", rs(net),
                        if (net >= 0) Green else Red, bold = true
                    )
                }
            }
            StatCard(
                "Net Profit",
                rs(net),
                Modifier.fillMaxWidth(),
                if (net >= 0) Green else Red,
                sub = if (net >= 0) "Profitable period" else "Loss in this period"
            )
        }
    }
}
