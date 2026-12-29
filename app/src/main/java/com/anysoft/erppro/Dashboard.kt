@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val Navy = Color(0xFF101A4D)
private val Violet = Color(0xFF7C3AED)
private val Pink = Color(0xFFFF4D7E)
private val Orange = Color(0xFFFF8A2A)
private val Teal = Color(0xFF00BFA6)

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
    var chartRange by remember { mutableStateOf("Week") }
    var showUserMenu by remember { mutableStateOf(false) }
    var showChangePassword by remember { mutableStateOf(false) }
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
        try {
            val n = Api.get("notifications") as JSONObject
            unread = n.i("unread_count")
            Prefs.notifLastUnread = unread
        } catch (_: Exception) {
        }
    }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> {
                val d = data!!
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFFF7F7FF), Color(0xFFF2F6FF), Color(0xFFEFFAF7))
                            )
                        )
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item { Spacer(Modifier.height(6.dp)) }

                    // Header: logo + Anysoft ERP, bell with counter, avatar
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painterResource(R.drawable.anysoft_erp_logo), "Anysoft ERP",
                                Modifier.size(46.dp).clip(CircleShape).background(Color.White),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Row {
                                    Text("Anysoft ", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Navy)
                                    Text("ERP", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Violet)
                                }
                                Text(
                                    user?.s("company_name") ?: user?.s("store_name") ?: "Business Suite",
                                    color = Grey, fontSize = 11.sp, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            // Outer padding box: badge sits inside bounds,
                            // never clipped at the circle edge.
                            Box(
                                Modifier.size(56.dp).clickable { onOpenNotifications() },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    Modifier.size(46.dp)
                                        .shadow(6.dp, CircleShape)
                                        .background(Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Notifications, "Notifications",
                                        tint = Navy, modifier = Modifier.size(24.dp)
                                    )
                                }
                                if (unread > 0) {
                                    Box(
                                        Modifier.align(Alignment.TopEnd)
                                            .offset(x = (-2).dp, y = 2.dp)
                                            .background(Color(0xFFFF2D55), RoundedCornerShape(10.dp))
                                            .border(2.dp, Color.White, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            if (unread > 99) "99+" else "$unread",
                                            color = Color.White, fontSize = 11.sp,
                                            lineHeight = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1, softWrap = false
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                            Box(
                                Modifier.size(46.dp).clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Blue, Violet)))
                                    .clickable { showUserMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    (user?.s("username")?.firstOrNull()?.uppercase() ?: "A"),
                                    color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp
                                )
                                Box(
                                    Modifier.align(Alignment.BottomEnd).size(11.dp)
                                        .background(Color(0xFF22C55E), CircleShape)
                                        .border(2.dp, Color.White, CircleShape)
                                )
                            }
                        }
                    }

                    // Greeting + date pill
                    item {
                        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                        val greeting = when {
                            hour < 12 -> "Good Morning"
                            hour < 17 -> "Good Afternoon"
                            else -> "Good Evening"
                        }
                        val name = user?.s("username")?.replaceFirstChar { it.uppercase() } ?: ""
                        Column {
                            Text(greeting, color = Grey, fontSize = 13.sp)
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    if (name.isNotBlank()) "Welcome back, $name!" else "Welcome back!",
                                    fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Navy,
                                    modifier = Modifier.weight(1f), maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    Modifier.shadow(3.dp, RoundedCornerShape(12.dp))
                                        .background(Color.White, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.CalendarMonth, null,
                                        tint = Violet, modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        SimpleDateFormat("d MMM", Locale.US)
                                            .format(Calendar.getInstance().time),
                                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Navy
                                    )
                                }
                            }
                            Text("Here's what's happening today.", color = Grey, fontSize = 13.sp)
                        }
                    }

                    // Gradient hero cards: revenue + orders
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GradientStat(
                                Modifier.weight(1.25f),
                                listOf(Color(0xFF1D7CFF), Color(0xFF5B3DF5), Violet),
                                Icons.Filled.AttachMoney, "Today's Revenue",
                                rsShort(d.d("today_sales")),
                                "Expenses ${rsShort(d.d("today_expenses"))}"
                            )
                            GradientStat(
                                Modifier.weight(1f),
                                listOf(Pink, Color(0xFFFF6B4A), Orange),
                                Icons.Filled.ShoppingCart, "Total Orders",
                                d.i("today_sales_orders").toString(),
                                "orders today"
                            )
                        }
                    }

                    // White cards: customers + expenses (design receivable/payable slots)
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MiniStat(
                                Modifier.weight(1f), listOf(Teal, Color(0xFF00A8E8)),
                                Icons.Filled.People, "Customers",
                                d.i("total_customers").toString(),
                                "${d.i("total_suppliers")} suppliers"
                            )
                            MiniStat(
                                Modifier.weight(1f), listOf(Orange, Color(0xFFFFB02E)),
                                Icons.Filled.AccountBalanceWallet, "Expenses",
                                rsShort(d.d("month_expenses")),
                                "Today ${rsShort(d.d("today_expenses"))}"
                            )
                        }
                    }

                    // Sales overview line chart
                    item {
                        val all = d.arr("sales_7days").map { dayLabel(it.s("date")) to it.d("total") }
                        val chart = if (chartRange == "Day") all.takeLast(1) else all
                        Column(
                            Modifier.fillMaxWidth()
                                .shadow(5.dp, RoundedCornerShape(22.dp))
                                .background(Color.White, RoundedCornerShape(22.dp))
                                .padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "Sales Overview", fontWeight = FontWeight.ExtraBold,
                                        fontSize = 17.sp, color = Navy
                                    )
                                    Text("Revenue performance", color = Grey, fontSize = 11.sp)
                                }
                                Row(
                                    Modifier.background(Color(0xFFF0F1F8), RoundedCornerShape(50))
                                        .padding(3.dp)
                                ) {
                                    listOf("Day", "Week").forEach { r ->
                                        val selected = chartRange == r
                                        Box(
                                            Modifier.clip(RoundedCornerShape(50))
                                                .background(
                                                    if (selected) Brush.horizontalGradient(listOf(Blue, Violet))
                                                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                                )
                                                .clickable { chartRange = r }
                                                .padding(horizontal = 13.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                r, fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) Color.White else Grey
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    rsShort(chart.sumOf { it.second }),
                                    fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = Navy
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (chartRange == "Day") "today" else "last 7 days",
                                    color = Grey, fontSize = 12.sp
                                )
                                Spacer(Modifier.weight(1f))
                                Box(Modifier.size(8.dp).background(Blue, CircleShape))
                                Spacer(Modifier.width(4.dp))
                                Text("Sales", fontSize = 11.sp, color = Grey)
                            }
                            Spacer(Modifier.height(8.dp))
                            if (chart.isEmpty()) {
                                EmptyBox("No sales data yet")
                            } else {
                                SalesLineChart(chart)
                            }
                        }
                    }

                    // Quick actions: exactly 2 rows x 4
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Quick Actions", fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp, color = Navy, modifier = Modifier.weight(1f)
                            )
                            Text(
                                "See All ›", color = Blue, fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { onOpenTab("more") }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        data class QA(
                            val icon: ImageVector, val label: String, val key: String,
                            val colors: List<Color>, val perm: String?
                        )
                        val candidates = listOf(
                            QA(Icons.Filled.PointOfSale, "POS", "pos", listOf(Color(0xFF00C2FF), Blue), "view_pos"),
                            QA(Icons.Filled.Inventory2, "Products", "products", listOf(Violet, Color(0xFF9D4EDD)), "view_products"),
                            QA(Icons.Filled.People, "Customers", "customers", listOf(Pink, Color(0xFFFF5DA2)), "view_customers"),
                            QA(Icons.Filled.Assessment, "Reports", "reports", listOf(Orange, Color(0xFFFFB02E)), "view_reports"),
                            QA(Icons.Filled.ShoppingBag, "Purchases", "purchases", listOf(Teal, Color(0xFF00A878)), "view_purchases"),
                            QA(Icons.Filled.AccountBalanceWallet, "Expenses", "expenses", listOf(Color(0xFFFF3B5C), Pink), "view_expenses"),
                            QA(Icons.Filled.Build, "Services", "pos", listOf(Color(0xFF3D5AFE), Violet), "view_pos"),
                            QA(Icons.Filled.MoreHoriz, "More", "more", listOf(Color(0xFF8A94A6), Color(0xFFB8C0CC)), null),
                            QA(Icons.Filled.ReceiptLong, "Sales", "sales", listOf(Color(0xFF00B4DB), Color(0xFF0083B0)), "view_sales"),
                            QA(Icons.Filled.Store, "Suppliers", "suppliers", listOf(Color(0xFF11998E), Color(0xFF38EF7D)), "view_suppliers")
                        )
                        val actions = candidates.filter { it.perm == null || hasPerm(it.perm) }.take(8)
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            actions.chunked(4).forEach { rowActions ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rowActions.forEach { qa ->
                                        QuickAction(qa.icon, qa.label, qa.colors, Modifier.weight(1f)) {
                                            onOpenTab(qa.key)
                                        }
                                    }
                                    repeat(4 - rowActions.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }

                    val low = d.arr("low_stock")
                    if (low.isNotEmpty()) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Warning, contentDescription = null,
                                    tint = Amber, modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Low stock alert (${d.i("low_stock_count")})",
                                    fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Navy,
                                    modifier = Modifier.padding(vertical = 4.dp)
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
                                        Text(
                                            p.s("name") ?: "-", fontWeight = FontWeight.SemiBold,
                                            color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        Text(rs(p.d("price")), color = Grey, fontSize = 13.sp)
                                    }
                                    StockBadge(p.d("stock"))
                                }
                            }
                        }
                    }

                    val recent = d.arr("recent_sales")
                    item {
                        Text(
                            "Recent Sales", fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp, color = Navy
                        )
                    }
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
                                            (sale.s("customer_name") ?: "Walk-in") + "  •  " +
                                                prettyDateTime(sale.s("created_at")),
                                            color = Grey, fontSize = 12.sp, maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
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
                    item { Spacer(Modifier.height(18.dp)) }
                }
            }
        }
    }

    if (showUserMenu) {
        UserMenuDialog(
            username = user?.s("username") ?: "",
            role = user?.s("role_name") ?: user?.s("role") ?: "",
            store = user?.s("store_name") ?: user?.s("company_name") ?: "",
            onDismiss = { showUserMenu = false },
            onChangePassword = {
                showUserMenu = false
                showChangePassword = true
            }
        )
    }
    if (showChangePassword) {
        ChangePasswordDialog(onDismiss = { showChangePassword = false })
    }
}

/** User menu from avatar tap — every user incl. admin. */
@Composable
fun UserMenuDialog(
    username: String,
    role: String,
    store: String,
    onDismiss: () -> Unit,
    onChangePassword: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Blue, Violet))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        username.firstOrNull()?.uppercase() ?: "A",
                        color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(username.ifBlank { "User" }, fontWeight = FontWeight.ExtraBold, color = Navy)
                    if (role.isNotBlank()) Text(role, color = Grey, fontSize = 13.sp)
                    if (store.isNotBlank()) Text(store, color = Grey, fontSize = 12.sp)
                }
            }
        },
        text = {
            Column {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF2F6FF))
                        .clickable { onChangePassword() }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Lock, null, tint = Violet, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Change Password", fontWeight = FontWeight.Bold, color = Navy)
                        Text("Current password + new password", color = Grey, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Person, null, tint = Grey, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Profile: $username" + if (role.isNotBlank()) " ($role)" else "",
                        color = Grey, fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

/** Change own password: current + new + confirm. Stays logged in. */
@Composable
fun ChangePasswordDialog(onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change Password", fontWeight = FontWeight.ExtraBold, color = Navy) },
        text = {
            Column {
                OutlinedTextField(
                    value = current,
                    onValueChange = { current = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Current password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("New password (min 6 characters)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Confirm new password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                if (error != null) {
                    Text(error!!, color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                if (done != null) {
                    Text(done!!, color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !saving,
                onClick = {
                    when {
                        current.isEmpty() -> error = "Enter current password"
                        newPw.length < 6 -> error = "New password must be at least 6 characters"
                        newPw != confirm -> error = "New password and confirm do not match"
                        newPw == current -> error = "New password must be different"
                        else -> {
                            saving = true; error = null
                            scope.launch {
                                try {
                                    val body = JSONObject()
                                        .put("current_password", current)
                                        .put("new_password", newPw)
                                    val resp = Api.postRoute(
                                        "auth/change-password", body
                                    ) as JSONObject
                                    done = resp.s("message")
                                        ?: "Password changed. You stay logged in."
                                    current = ""; newPw = ""; confirm = ""
                                } catch (e: Exception) {
                                    error = e.message ?: "Could not change password"
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Violet, contentColor = Color.White
                )
            ) { Text(if (saving) "Saving..." else "Change Password", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun GradientStat(
    modifier: Modifier, colors: List<Color>, icon: ImageVector,
    label: String, value: String, sub: String
) {
    Box(
        modifier.height(128.dp)
            .shadow(8.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(colors))
            .padding(14.dp)
    ) {
        // decorative glow circles, like the approved design
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = 26.dp, y = 34.dp).size(92.dp)
                .background(Color.White.copy(alpha = 0.14f), CircleShape)
        )
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = 18.dp, y = (-30).dp).size(64.dp)
                .background(Color.White.copy(alpha = 0.12f), CircleShape)
        )
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    label, color = Color.White, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                value, color = Color.White, fontWeight = FontWeight.ExtraBold,
                fontSize = 25.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(5.dp))
            Text(sub, color = Color.White.copy(alpha = 0.88f), fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MiniStat(
    modifier: Modifier, colors: List<Color>, icon: ImageVector,
    label: String, value: String, sub: String
) {
    Row(
        modifier.shadow(5.dp, RoundedCornerShape(20.dp))
            .background(Color.White, RoundedCornerShape(20.dp))
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(15.dp))
                .background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, color = Grey, fontSize = 11.sp, maxLines = 1)
            Text(
                value, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                color = Navy, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(sub, color = Grey, fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun SalesLineChart(data: List<Pair<String, Double>>) {
    val max = data.maxOf { it.second }.takeIf { it > 0 } ?: 1.0
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(108.dp)) {
            val padX = 10f
            val top = 16f
            val bottom = size.height - 8f
            val w = size.width - padX * 2
            val points = data.mapIndexed { idx, (_, v) ->
                val x = if (data.size == 1) size.width / 2f
                else padX + w * idx / (data.size - 1)
                val y = bottom - ((v / max).toFloat() * (bottom - top))
                Offset(x, y)
            }
            // grid lines
            repeat(3) { i ->
                val y = top + (bottom - top) * i / 2f
                drawLine(Color(0xFFE7EAF3), Offset(0f, y), Offset(size.width, y), 1.5f)
            }
            if (points.size > 1) {
                val fill = Path().apply {
                    moveTo(points.first().x, bottom)
                    points.forEach { lineTo(it.x, it.y) }
                    lineTo(points.last().x, bottom)
                    close()
                }
                drawPath(
                    fill,
                    Brush.verticalGradient(
                        listOf(Blue.copy(alpha = 0.42f), Violet.copy(alpha = 0.05f))
                    )
                )
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(line, Brush.horizontalGradient(listOf(Blue, Violet)), style = Stroke(4f))
            }
            points.forEach { p ->
                drawCircle(Color.White, 7f, p)
                drawCircle(Violet, 4.5f, p)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            data.forEach { (label, _) ->
                Text(
                    label, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontSize = 10.sp, color = Grey, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector, label: String, colors: List<Color>,
    modifier: Modifier, onClick: () -> Unit
) {
    Column(
        modifier.clickable { onClick() }.padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(58.dp)
                .shadow(7.dp, RoundedCornerShape(19.dp))
                .clip(RoundedCornerShape(19.dp))
                .background(Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label, fontSize = 11.sp, color = Navy, fontWeight = FontWeight.Medium,
            maxLines = 1, softWrap = false
        )
    }
}

@Composable
fun SplashScreen() {
    val transition = rememberInfiniteTransition(label = "splash-dots")
    val pulse by transition.animateFloat(
        initialValue = 0f, targetValue = 3f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Restart),
        label = "dot-pulse"
    )
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                listOf(Color(0xFF050B38), Color(0xFF101A7A), Color(0xFF3B0F8F), Color(0xFF070A2E))
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        // Glow rings / bubbles like the approved splash design
        Box(
            Modifier.align(Alignment.TopStart).offset(x = (-95).dp, y = (-95).dp).size(250.dp)
                .border(2.dp, Color(0xFF2E7CFF).copy(alpha = 0.55f), CircleShape)
                .background(Color(0xFF1D4ED8).copy(alpha = 0.18f), CircleShape)
        )
        Box(
            Modifier.align(Alignment.TopEnd).offset(x = 80.dp, y = (-70).dp).size(220.dp)
                .border(2.dp, Color(0xFFC026D3).copy(alpha = 0.5f), CircleShape)
                .background(Violet.copy(alpha = 0.22f), CircleShape)
        )
        Box(
            Modifier.align(Alignment.BottomStart).offset(x = (-85).dp, y = 85.dp).size(230.dp)
                .border(2.dp, Color(0xFF2E7CFF).copy(alpha = 0.45f), CircleShape)
                .background(Color(0xFF1D4ED8).copy(alpha = 0.16f), CircleShape)
        )
        Box(
            Modifier.align(Alignment.BottomEnd).offset(x = 90.dp, y = 70.dp).size(240.dp)
                .border(2.dp, Violet.copy(alpha = 0.5f), CircleShape)
                .background(Violet.copy(alpha = 0.2f), CircleShape)
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 28.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(268.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF38BDF8).copy(alpha = 0.5f), Color.Transparent)
                            ),
                            CircleShape
                        )
                )
                Image(
                    painterResource(R.drawable.splash_logo), "Anysoft ERP",
                    Modifier.size(238.dp).clip(CircleShape).background(Color.White)
                        .border(3.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            Spacer(Modifier.height(34.dp))
            Box(
                Modifier.width(170.dp).height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color(0xFF38BDF8), Color.Transparent)
                        )
                    )
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "Smart Business Management", color = Color.White,
                fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1
            )
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.width(170.dp).height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color(0xFF38BDF8), Color.Transparent)
                        )
                    )
            )
            Spacer(Modifier.height(58.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) { i ->
                    val active = pulse.toInt() % 3 == i
                    Box(
                        Modifier.size(if (active) 11.dp else 9.dp)
                            .background(
                                if (active) Color.White else Color(0xFF5B8CFF).copy(alpha = 0.65f),
                                CircleShape
                            )
                    )
                }
            }
        }
    }
}
