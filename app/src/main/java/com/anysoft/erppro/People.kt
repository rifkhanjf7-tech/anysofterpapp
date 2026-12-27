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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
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
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var showForm by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf<JSONObject?>(null) }
    var deleting by remember { mutableStateOf<JSONObject?>(null) }
    var detailId by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val singular = if (isSupplier) "Supplier" else "Customer"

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

    if (showForm) {
        PersonFormDialog(
            isSupplier = isSupplier,
            existing = editing,
            onSaved = { msg ->
                showForm = false
                editing = null
                message = msg
                messageIsError = false
                scope.launch { load(true) }
            },
            onDismiss = { showForm = false; editing = null }
        )
    }
    paying?.let { person ->
        PersonPaymentDialog(
            isSupplier = isSupplier,
            person = person,
            onDone = { msg ->
                paying = null
                message = msg
                messageIsError = false
                scope.launch { load(true) }
            },
            onDismiss = { paying = null }
        )
    }
    deleting?.let { person ->
        ConfirmDialog(
            title = "Delete $singular?",
            message = "\"${person.s("name") ?: singular}\" will be deleted. This cannot be undone.",
            confirmLabel = "Delete",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("$endpoint/${person.i("id")}")
                        deleting = null
                        message = "$singular deleted."
                        messageIsError = false
                        load(true)
                    } catch (e: Exception) {
                        deleting = null
                        message = e.message ?: "Could not delete."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { deleting = null }
        )
    }

    detailId?.let { id ->
        androidx.activity.compose.BackHandler { detailId = null }
        PersonDetailScreen(isSupplier = isSupplier, personId = id, onBack = {
            detailId = null
            scope.launch { load(true) }
        })
        return
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        SearchField(
            search, { search = it },
            if (isSupplier) "Search suppliers..." else "Search customers..."
        )
        if (message != null) {
            Spacer(Modifier.height(8.dp))
            MessageBanner(message, messageIsError)
        }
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
                        AppCard(onClick = { detailId = person.i("id") }) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    AvatarCircle(person.s("name"))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            person.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis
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
                                Spacer(Modifier.height(10.dp))
                                ActionRow(
                                    listOf(
                                        Triple("Ledger", false) { detailId = person.i("id") },
                                        Triple("Payment", false) { paying = person },
                                        Triple("Edit", false) { editing = person; showForm = true },
                                        Triple("Delete", true) { deleting = person }
                                    )
                                )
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
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
    FloatingActionButton(
        onClick = { editing = null; showForm = true },
        containerColor = Blue,
        contentColor = Color.White,
        modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
    ) {
        Icon(Icons.Filled.Add, contentDescription = "Add $singular")
    }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .background(Bg, RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Text(label, color = Grey, fontSize = 11.sp)
        Text(
            value, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 11.sp,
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
    var notifUnread by remember { mutableStateOf(Prefs.notifLastUnread) }
    LaunchedEffect(Unit) {
        while (true) {
            try {
                val data = Api.getRoute("notifications&limit=1") as? JSONObject
                if (data != null) {
                    val count = data.i("unread_count")
                    if (count > notifUnread && Prefs.notifEnabled && Prefs.notifSound) {
                        playNotificationSound()
                    }
                    notifUnread = count
                    Prefs.notifLastUnread = count
                }
            } catch (e: Exception) {
                // badge polling is best-effort
            }
            delay(60_000)
        }
    }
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
                        if (isAdmin()) Badge("Admin", GreenLight, Green)
                    }
                }
            }
        }
        // Grouped like the web ERP sidebar (parity audit sections).
        // Phase 3/4 modules show disabled with a "Coming soon" label.
        item { SectionTitle("Sales") }
        item {
            AppCard {
                Column {
                    if (hasPerm("view_sales")) {
                        MoreRow(Icons.Filled.Description, "Quotations", "Create, convert and manage quotations") { onOpenTab("quotations") }
                    }
                    if (hasAnyPerm("view_sales", "view_reports")) {
                        MoreRow(Icons.Filled.Assessment, "Staff Commissions", "Commission pending and payout", comingSoon = true) {}
                        MoreRow(Icons.Filled.People, "Sales Rep Portal", "Rep orders and commission", comingSoon = true) {}
                    }
                }
            }
        }
        item { SectionTitle("Inventory & Products") }
        item {
            AppCard {
                Column {
                    if (hasPerm("add_product")) {
                        MoreRow(Icons.Filled.Category, "Brands", "Manage product brands") { onOpenTab("brands") }
                        MoreRow(Icons.Filled.Category, "Categories", "Manage product categories") { onOpenTab("categories") }
                        MoreRow(Icons.Filled.Category, "Units", "Manage product units") { onOpenTab("units") }
                    }
                    if (hasPerm("view_products")) {
                        MoreRow(Icons.Filled.Assessment, "Stock Movement & Reorder", "Movement ledger and reorder list", comingSoon = true) {}
                        MoreRow(Icons.Filled.Store, "Web Products Catalog", "Web store products and featured items", comingSoon = true) {}
                        MoreRow(Icons.Filled.Description, "Barcode Labels", "Print barcode labels", comingSoon = true) {}
                    }
                }
            }
        }
        if (hasPerm("view_purchases")) {
            item { SectionTitle("Purchasing") }
            item {
                AppCard {
                    Column {
                        MoreRow(Icons.Filled.ShoppingCart, "Purchases", "Add, edit, return and pay purchases") { onOpenTab("purchases") }
                    }
                }
            }
        }
        item { SectionTitle("Customers & Suppliers") }
        item {
            AppCard {
                Column {
                    if (hasPerm("view_customers")) {
                        MoreRow(Icons.Filled.People, "Customers", "Customers, dues and payments") { onOpenTab("customers") }
                    }
                    if (hasPerm("view_suppliers")) {
                        MoreRow(Icons.Filled.Store, "Suppliers", "Suppliers, dues and payments") { onOpenTab("suppliers") }
                    }
                }
            }
        }
        if (hasAnyPerm("view_sales", "view_reports", "view_purchases", "view_expenses")) {
            item { SectionTitle("Repairs & Expenses") }
            item {
                AppCard {
                    Column {
                        MoreRow(Icons.Filled.Settings, "Services & Repairs", "Repair jobs, estimates and tickets", comingSoon = true) {}
                        if (hasPerm("view_expenses")) {
                            MoreRow(Icons.Filled.Description, "Expenses", "Expense entries and categories") { onOpenTab("expenses") }
                        }
                    }
                }
            }
        }
        if (hasAnyPerm("view_banks", "view_reports")) {
            item { SectionTitle("Banking & Accounting") }
            item {
                AppCard {
                    Column {
                        MoreRow(Icons.Filled.Store, "Bank Accounts", "Balances, deposits and withdrawals", comingSoon = true) {}
                        MoreRow(Icons.Filled.Description, "Cheque Management", "Received and issued cheques", comingSoon = true) {}
                        MoreRow(Icons.Filled.Assessment, "Accounting", "Chart of accounts, journal, trial balance", comingSoon = true) {}
                    }
                }
            }
        }
        if (hasAnyPerm("view_sales", "view_products")) {
            item { SectionTitle("E-Commerce") }
            item {
                AppCard {
                    Column {
                        MoreRow(Icons.Filled.ShoppingCart, "Web Orders", "Approve web orders and delivery", comingSoon = true) {}
                        MoreRow(Icons.Filled.Category, "Coupons & Banners", "Promo coupons and hero banners", comingSoon = true) {}
                        MoreRow(Icons.Filled.People, "Product Reviews", "Customer reviews", comingSoon = true) {}
                    }
                }
            }
        }
        if (hasPerm("view_reports")) {
            item { SectionTitle("HR & Payroll") }
            item {
                AppCard {
                    Column {
                        MoreRow(Icons.Filled.People, "Employees & Payroll", "Employees, attendance and payslips", comingSoon = true) {}
                    }
                }
            }
            item { SectionTitle("Reports & Analytics") }
            item {
                AppCard {
                    Column {
                        MoreRow(Icons.Filled.Assessment, "Reports", "Sales, purchase, stock and profit") { onOpenTab("reports") }
                        MoreRow(Icons.Filled.Description, "Daily Daybook", "Day cash flow from all sources", comingSoon = true) {}
                        MoreRow(Icons.Filled.Description, "Activity Logs", "Audit trail", comingSoon = true) {}
                    }
                }
            }

        }
        if (whCanView()) {
            item { SectionTitle("Warehouse & Production") }
            item {
                AppCard {
                    Column {
                        MoreRow(Icons.Filled.Category, "Warehouse & Production", "Warehouses, transfers, BOM and production") { onOpenTab("warehouse") }
                    }
                }
            }
        }
        item { SectionTitle("Settings") }
        item {
            AppCard {
                Column {
                    MoreRow(Icons.Filled.Settings, "Settings & Printer", "Bluetooth thermal printer setup") { onOpenTab("settings") }
                    MoreRow(Icons.Filled.Description, "Invoice Settings", "Logo, fonts, paper, QR and stamp") { onOpenTab("invoice-settings") }
                    MoreRow(
                        Icons.Filled.Notifications, "Notifications",
                        "Web orders, low stock, service, dues and summary",
                        badgeCount = notifUnread
                    ) { onOpenTab("notifications") }
                    if (isAdmin()) {
                        MoreRow(Icons.Filled.People, "Users & Roles", "User accounts and access matrix", comingSoon = true) {}
                        MoreRow(Icons.Filled.Settings, "Store & Tax Settings", "Store profile and tax rules", comingSoon = true) {}
                    }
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
                    KeyValue("App version", "3.7")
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
    comingSoon: Boolean = false,
    badgeCount: Int = 0,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (comingSoon) Modifier else Modifier.clickable { onClick() })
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
            Text(
                title, fontWeight = FontWeight.SemiBold,
                color = if (comingSoon) Grey else if (tint == Red) Red else Ink
            )
            Text(subtitle, color = Grey, fontSize = 12.sp)
        }
        if (badgeCount > 0) {
            Badge(badgeCount.toString(), RedLight, Red)
            Spacer(Modifier.width(6.dp))
        }
        if (comingSoon) {
            Badge("Coming soon", GreyLight, Grey)
        } else {
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Grey)
        }
    }
}

@Composable
fun PersonFormDialog(
    isSupplier: Boolean,
    existing: JSONObject?,
    onSaved: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val endpoint = if (isSupplier) "suppliers" else "customers"
    val singular = if (isSupplier) "Supplier" else "Customer"
    var name by remember { mutableStateOf(existing?.s("name") ?: "") }
    var phone by remember { mutableStateOf(existing?.s("phone") ?: "") }
    var email by remember { mutableStateOf(existing?.s("email") ?: "") }
    var address by remember { mutableStateOf(existing?.s("address") ?: "") }
    var company by remember { mutableStateOf(existing?.s("company_name") ?: "") }
    var opening by remember { mutableStateOf(fmtInput(existing?.d("opening_balance") ?: 0.0)) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                if (existing == null) "Add $singular" else "Edit $singular",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FormField("$singular name *", name, { name = it })
                if (isSupplier) FormField("Company name", company, { company = it })
                FormField("Phone", phone, { phone = it }, keyboardType = KeyboardType.Phone)
                FormField("Email", email, { email = it }, keyboardType = KeyboardType.Email)
                FormField("Address", address, { address = it }, singleLine = false)
                if (existing == null) {
                    AmountField("Opening balance / due (Rs.)", opening, { opening = it })
                }
                if (error != null) MessageBanner(error, isError = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        error = "Enter the $singular name."
                        return@Button
                    }
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("name", name.trim())
                                .put("phone", phone.trim())
                                .put("email", email.trim())
                                .put("address", address.trim())
                            if (isSupplier) {
                                body.put("supplier_name", name.trim())
                                body.put("company_name", company.trim())
                            } else {
                                body.put("customer_name", name.trim())
                            }
                            if (existing == null) {
                                body.put("opening_balance", parseAmount(opening))
                                Api.postRoute(endpoint, body)
                            } else {
                                Api.putRoute("$endpoint/${existing.i("id")}", body)
                            }
                            onSaved("$singular saved.")
                        } catch (e: Exception) {
                            error = e.message ?: "Could not save $singular."
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        }
    )
}

@Composable
fun PersonPaymentDialog(
    isSupplier: Boolean,
    person: JSONObject,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val endpoint = if (isSupplier) "suppliers" else "customers"
    var amount by remember { mutableStateOf(fmtInput(person.d("due").coerceAtLeast(0.0))) }
    var method by remember { mutableStateOf("cash") }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var bankId by remember { mutableStateOf<Int?>(null) }
    var chequeNo by remember { mutableStateOf("") }
    var chequeDate by remember { mutableStateOf(todayIso()) }
    var note by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        banks = loadBanks()
        bankId = banks.firstOrNull()?.first
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                if (isSupplier) "Pay supplier" else "Receive payment",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KeyValue(person.s("name") ?: "-", "Due ${rs(person.d("due"))}",
                    if (person.d("due") > 0) Red else Green, bold = true)
                AmountField("Amount (Rs.) *", amount, { amount = it })
                ChoiceChips(listOf("cash", "card", "bank", "cheque"), method) { method = it }
                if (method in listOf("card", "bank", "cheque") && banks.isNotEmpty()) {
                    IdDropdown("Bank account", banks, bankId, { bankId = it }, allowNone = false)
                }
                if (method == "cheque") {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) {
                            FormField("Cheque no", chequeNo, { chequeNo = it })
                        }
                        Box(Modifier.weight(1f)) {
                            DateField("Cheque date", chequeDate, { chequeDate = it })
                        }
                    }
                }
                FormField("Note", note, { note = it })
                if (error != null) MessageBanner(error, isError = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = parseAmount(amount)
                    if (amt <= 0) {
                        error = "Enter an amount greater than zero."
                        return@Button
                    }
                    if (method in listOf("card", "bank", "cheque") && banks.isNotEmpty() && bankId == null) {
                        error = "Select the bank account."
                        return@Button
                    }
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("amount", amt)
                                .put("method", method)
                            if (method in listOf("card", "bank", "cheque") && bankId != null) {
                                body.put("bank_account_id", bankId)
                            }
                            if (method == "cheque") {
                                body.put("cheque_no", chequeNo.trim())
                                body.put("cheque_date", chequeDate.ifBlank { todayIso() })
                            }
                            if (note.isNotBlank()) body.put("note", note.trim())
                            Api.postRoute("$endpoint/${person.i("id")}/payment", body)
                            onDone("Payment of ${rs(amt)} recorded.")
                        } catch (e: Exception) {
                            error = e.message ?: "Payment failed."
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = !saving
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Record Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        }
    )
}
