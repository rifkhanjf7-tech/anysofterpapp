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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Customers (isSupplier=false) and Suppliers (isSupplier=true). */
@Composable
fun PeopleScreen(isSupplier: Boolean) {
    val endpoint = if (isSupplier) "suppliers" else "customers"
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
            if (isSupplier) "Search suppliers..." else "Search customers..."
        )
        Spacer(Modifier.height(10.dp))
        Refreshable(onRefresh = { load(reset = true) }) {
            when {
                loading && rows.isEmpty() -> LoadingBox()
                error != null && rows.isEmpty() -> ErrorBox(error!!) { scope.launch { load(true) } }
                rows.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    item { EmptyBox(if (isSupplier) "No suppliers found" else "No customers found") }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            "$total ${if (isSupplier) "suppliers" else "customers"}",
                            color = Grey, fontSize = 12.sp
                        )
                    }
                    items(rows.size) { idx ->
                        val person = rows[idx]
                        val due = person.d("due")
                        AppCard {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AvatarCircle(person.s("name"))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            person.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        val contact = listOfNotNull(person.s("phone"), person.s("email"))
                                            .joinToString("  •  ")
                                        if (contact.isNotBlank()) {
                                            Text(contact, color = Grey, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        person.s("last_invoice_at")?.let {
                                            Text("Last invoice: ${prettyDate(it)}", color = Grey, fontSize = 12.sp)
                                        }
                                    }
                                    if (due > 0) {
                                        Badge("Due ${rs(due)}", RedLight, Red)
                                    } else {
                                        Badge("No due", GreenLight, Green)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    MiniStat("Invoiced", rs(person.d("total_invoiced")), Modifier.weight(1f))
                                    MiniStat("Paid", rs(person.d("total_paid")), Modifier.weight(1f))
                                    MiniStat("Returns", rs(person.d("total_returns")), Modifier.weight(1f))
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
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .background(Bg, RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Text(label, color = Grey, fontSize = 11.sp)
        Text(
            value, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MoreScreen(
    onOpenTab: (String) -> Unit,
    onChangeServer: () -> Unit,
    onLogout: () -> Unit
) {
    val user = Prefs.user()
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(BlueDark, Blue)), RoundedCornerShape(20.dp))
                    .padding(20.dp)
            ) {
                Column {
                    Text(
                        user?.s("company_name") ?: "Anysoft ERP",
                        color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp
                    )
                    user?.s("store_name")?.let {
                        Text(it, color = Color(0xFFCFE2FC), fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        user?.s("username")?.let { Badge(it, Color.White, BlueDark) }
                        user?.s("role")?.let { Badge(it.replaceFirstChar { c -> c.uppercase() }, BlueLight, BlueDark) }
                    }
                }
            }
        }
        item { SectionTitle("Manage") }
        item {
            AppCard {
                Column {
                    MoreRow(Icons.Filled.People, "Customers", "View customers and dues") { onOpenTab("customers") }
                    MoreRow(Icons.Filled.Store, "Suppliers", "View suppliers and dues") { onOpenTab("suppliers") }
                    MoreRow(Icons.Filled.ShoppingCart, "Purchases", "Purchase orders and payments") { onOpenTab("purchases") }
                }
            }
        }
        item { SectionTitle("Account") }
        item {
            AppCard {
                Column {
                    KeyValue("Server", Prefs.server)
                    user?.s("username")?.let { KeyValue("Username", it) }
                    user?.s("role")?.let { KeyValue("Role", it) }
                    KeyValue("App version", "1.0")
                }
            }
        }
        item {
            AppCard {
                Column {
                    MoreRow(Icons.Filled.Dns, "Change server", "Connect to a different ERP server") { onChangeServer() }
                    MoreRow(Icons.Filled.Logout, "Logout", "Sign out of this account", tint = Red) { onLogout() }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun MoreRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color = Blue,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).background(if (tint == Red) RedLight else BlueLight, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = if (tint == Red) Red else Ink)
            Text(subtitle, color = Grey, fontSize = 12.sp)
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Grey)
    }
}
