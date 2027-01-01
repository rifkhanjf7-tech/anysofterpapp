@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.ui.platform.testTag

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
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
fun OrdersScreen(isPurchase: Boolean, onOpen: (Int) -> Unit, onCreate: (() -> Unit)? = null) {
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

    Box(Modifier.fillMaxSize()) {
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
                                    run { val src=o.s("order_source")?.lowercase(); val ds=o.s("delivery_status"); if ((src==null||src=="pos") && ds?.lowercase()!="cancelled") StatusBadge("delivered") else ds?.let { StatusBadge(it) } }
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
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
    if (isPurchase && onCreate != null && hasPerm("add_purchase")) {
        FloatingActionButton(
            onClick = onCreate,
            containerColor = Blue,
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add purchase")
        }
    }
    }
}

@Composable
fun OrderDetailScreen(isPurchase: Boolean, orderId: Int, onDeleted: () -> Unit = {}) {
    val endpoint = if (isPurchase) "purchases" else "sales"
    val partyKey = if (isPurchase) "supplier_name" else "customer_name"
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showReturn by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var printing by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val printAction = rememberPrintAction(
        onStatus = { msg, isErr -> message = msg; messageIsError = isErr },
        onBusyChanged = { printing = it }
    )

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

    if (showReturn && data != null && !isPurchase) {
        SaleReturnScreen(
            sale = data!!,
            onDone = { msg ->
                showReturn = false
                message = msg
                messageIsError = false
                scope.launch { load() }
            },
            onBack = { showReturn = false }
        )
        return
    }
    if (showDelete) {
        ConfirmDialog(
            title = "Delete / cancel sale?",
            message = "Invoice ${data?.s("invoice_no") ?: orderId} will be deleted or cancelled and stock reversed by the server. Continue?",
            confirmLabel = "Delete Sale",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("sales/$orderId")
                        showDelete = false
                        onDeleted()
                    } catch (e: Exception) {
                        showDelete = false
                        message = e.message ?: "Could not delete sale."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { showDelete = false }
        )
    }
    if (showEdit && data != null) {
        var discountText by remember {
            mutableStateOf(fmtInput(data!!.d("discount").takeIf { it > 0 } ?: data!!.d("total_discount")))
        }
        var noteText by remember { mutableStateOf(data!!.s("note") ?: data!!.s("notes") ?: "") }
        var editError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!busy) showEdit = false },
            title = { Text("Edit sale", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmountField("Discount (Rs.)", discountText, { discountText = it })
                    FormField("Note", noteText, { noteText = it }, singleLine = false)
                    if (editError != null) MessageBanner(editError, isError = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        busy = true
                        editError = null
                        scope.launch {
                            try {
                                val body = JSONObject()
                                    .put("discount", parseAmount(discountText))
                                    .put("note", noteText.trim())
                                Api.putRoute("sales/$orderId", body)
                                showEdit = false
                                message = "Sale updated."
                                messageIsError = false
                                load()
                            } catch (e: Exception) {
                                editError = e.message ?: "Could not update sale."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEdit = false }, enabled = !busy) { Text("Cancel") }
            }
        )
    }

    if (showPreview && data != null && !isPurchase) {
        val receipt = receiptFromSale(data!!)
        ReceiptPreviewDialog(
            receipt = receipt,
            printing = printing,
            onPrint = { if (!printing) printAction(receipt) },
            onDismiss = { showPreview = false }
        )
    }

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
                    if (message != null) {
                        item { MessageBanner(message, messageIsError) }
                    }
                    if (!isPurchase && hasPerm("view_sales")) {
                        item {
                            ActionRow(
                                listOf(
                                    Triple("Preview", false) { showPreview = true },
                                    Triple(if (printing) "Printing..." else "Print", false) {
                                        if (!printing) printAction(receiptFromSale(o))
                                    },
                                    Triple("Return", false) { showReturn = true },
                                    Triple("Edit", false) { showEdit = true },
                                    Triple("Delete", true) { showDelete = true }
                                )
                            )
                        }
                    }
                    if (!isPurchase) {
                        item {
                            WhatsAppInvoiceButton(
                                phone = whatsAppPhoneOf(
                                    o.s("whatsapp_phone"),
                                    o.s("customer_phone"),
                                    o.s("phone"),
                                    o.optJSONObject("customer")?.s("phone")
                                ),
                                label = "Send invoice on WhatsApp",
                                doc = { invoiceDocFromSale(o) }
                            )
                        }
                        item {
                            SmsReceiptButton(
                                saleId = o.i("id"),
                                phone = whatsAppPhoneOf(
                                    o.s("whatsapp_phone"),
                                    o.s("customer_phone"),
                                    o.s("phone"),
                                    o.optJSONObject("customer")?.s("phone")
                                ),
                                smsEnabled = o.b("sms_enabled"),
                                smsText = smsReceiptText(invoiceDocFromSale(o))
                            )
                        }
                        item { PdfExportButton { invoiceDocFromSale(o) } }
                        item { SectionTitle("Invoice preview") }
                        item { ReceiptPreviewCard(receiptFromSale(o)) }
                    }
                    item {
                        GradientHeaderCard {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            if (isPurchase) "PURCHASE" else "INVOICE",
                                            color = Color(0xFFCFE2FC), fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            o.s("invoice_no") ?: o.s("purchase_no") ?: "#${o.i("id")}",
                                            fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Color.White, maxLines = 1, softWrap = false
                                        )
                                        Text(
                                            prettyDateTime(o.s("created_at") ?: o.s("purchase_date")),
                                            color = Color(0xFFCFE2FC), fontSize = 13.sp
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            rs(o.d("grand_total")),
                                            fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, maxLines = 1, softWrap = false, color = Color.White
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        StatusBadge(o.s("status"))
                                    }
                                }
                            }
                        }
                    }
                    item {
                        AppCard {
                            Column {
                                KeyValue(
                                    if (isPurchase) "Supplier" else "Customer",
                                    o.optJSONObject("customer")?.s("name") ?: o.s(partyKey) ?: "-"
                                )
                                (o.optJSONObject("customer")?.s("phone") ?: o.s("customer_phone")
                                    ?: o.s("phone"))?.let { KeyValue("Phone", it) }
                                (o.s("salesman") ?: o.s("salesman_name"))?.let {
                                    KeyValue("Salesman", it)
                                }
                                o.s("order_source")?.let { KeyValue("Source", it) }
                                run { val src=o.s("order_source")?.lowercase(); val ds=o.s("delivery_status"); KeyValue("Delivery", if ((src==null||src=="pos") && ds?.lowercase()!="cancelled") "delivered" else (ds ?: "-")) }
                            }
                        }
                    }
                    val lineItems = o.arr("items").filter { li ->
                        li.s("line_type") !in listOf("custom", "extra_charge", "service", "repair")
                    }
                    val customItems = if (isPurchase) emptyList() else o.arr("custom_items")
                    val serviceItems = if (isPurchase) emptyList() else o.arr("service_items")
                    val repairItems = if (isPurchase) emptyList() else o.arr("repair_items")
                    item {
                        SectionTitle(
                            "Items (${lineItems.size + customItems.size + serviceItems.size + repairItems.size})"
                        )
                    }
                    if (lineItems.isEmpty() && customItems.isEmpty() &&
                        serviceItems.isEmpty() && repairItems.isEmpty()
                    ) {
                        item { AppCard { EmptyBox("No rows") } }
                    } else {
                        items(lineItems.size) { idx ->
                            val li = lineItems[idx]
                            // Purchase items use unit_cost/total_cost names.
                            val lineQty = li.d("quantity")
                            val lineTotal = li.d("total_price").takeIf { it > 0 }
                                ?: li.d("total_cost")
                            val lineUnit = li.d("unit_price").takeIf { it > 0 }
                                ?: li.d("unit_cost").takeIf { it > 0 }
                                ?: if (lineQty > 0) lineTotal / lineQty else 0.0
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(li.s("product_name") ?: "-", fontWeight = FontWeight.SemiBold, color = Ink)
                                        val meta = listOfNotNull(li.s("variant_name"), li.s("sku")?.let { "SKU $it" })
                                            .joinToString("  •  ")
                                        if (meta.isNotBlank()) Text(meta, color = Grey, fontSize = 12.sp)
                                        Text(
                                            "${qty(lineQty)} x ${rs(lineUnit)}",
                                            color = Grey, fontSize = 13.sp
                                        )
                                        (li.s("serial") ?: li.s("imei_serial"))?.let {
                                            Text("S/N: $it", color = Grey, fontSize = 12.sp)
                                        }
                                        val lineSerials = li.arr("serials")
                                        if (lineSerials.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            lineSerials.forEach { serialRow ->
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        serialRow.s("imei_serial") ?: serialRow.s("serial") ?: "-",
                                                        color = Grey, fontSize = 12.sp,
                                                        modifier = Modifier.weight(1f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    SerialStatusBadge(serialRow.s("status"))
                                                }
                                            }
                                        }
                                        val lineBatches = saleLineBatches(li)
                                        if (lineBatches.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            SaleBatchRows(lineBatches)
                                        }
                                        li.s("warranty")?.let {
                                            Text("Warranty: $it", color = Grey, fontSize = 12.sp)
                                        }
                                    }
                                    Text(rs(lineTotal), fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    }
                    if (customItems.isNotEmpty()) {
                        items(customItems.size) { idx ->
                            val li = customItems[idx]
                            val lineQty = li.d("quantity").takeIf { it > 0 }
                                ?: li.d("qty").takeIf { it > 0 } ?: 1.0
                            val lineUnit = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
                            val lineTotal = li.d("total_price").takeIf { it > 0 }
                                ?: li.d("total").takeIf { it > 0 } ?: (lineQty * lineUnit)
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            li.s("description") ?: li.s("name") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        Text(
                                            "Quick sale item", color = Blue, fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1, softWrap = false
                                        )
                                        Text(
                                            "${qty(lineQty)} x ${rs(lineUnit)}",
                                            color = Grey, fontSize = 13.sp
                                        )
                                    }
                                    Text(rs(lineTotal), fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    }
                    if (serviceItems.isNotEmpty()) {
                        items(serviceItems.size) { idx ->
                            val li = serviceItems[idx]
                            val lineQty = li.d("quantity").takeIf { it > 0 }
                                ?: li.d("qty").takeIf { it > 0 } ?: 1.0
                            val lineUnit = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
                            val lineTotal = li.d("total_price").takeIf { it > 0 }
                                ?: li.d("total").takeIf { it > 0 } ?: (lineQty * lineUnit)
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            li.s("name") ?: li.s("description") ?: "-",
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        Text(
                                            "Service", color = Blue, fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1, softWrap = false
                                        )
                                        Text(
                                            "${qty(lineQty)} x ${rs(lineUnit)}",
                                            color = Grey, fontSize = 13.sp
                                        )
                                    }
                                    Text(rs(lineTotal), fontWeight = FontWeight.Bold, color = Ink)
                                }
                            }
                        }
                    }
                    if (repairItems.isNotEmpty()) {
                        items(repairItems.size) { idx ->
                            val li = repairItems[idx]
                            val amount = li.d("amount").takeIf { it > 0 }
                                ?: li.d("total_price").takeIf { it > 0 }
                                ?: li.d("unit_price")
                            AppCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            repairLineName(li),
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Badge(
                                                "Repair · " +
                                                    repairStatusLabel(li.s("status")),
                                                BlueLight, Blue
                                            )
                                        }
                                        repairDetailLines(li).forEach { line ->
                                            Text(line, color = Grey, fontSize = 12.sp)
                                        }
                                        if (repairTotal(li) > 0) {
                                            Text(
                                                "Job total ${rs(repairTotal(li))}",
                                                color = Grey, fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Text(
                                        rs(amount), fontWeight = FontWeight.Bold,
                                        color = Ink, maxLines = 1, softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    item {
                        AppCard {
                            Column {
                                Text("Summary", fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                                Spacer(Modifier.height(6.dp))
                                if (o.has("subtotal")) KeyValue("Subtotal", rs(o.d("subtotal")))
                                val disc = o.d("discount").takeIf { it > 0 }
                                    ?: o.d("total_discount")
                                if (disc > 0) KeyValue("Discount", "-${rs(disc)}", Red)
                                if (o.d("tax_amount") > 0) {
                                    KeyValue("Tax", "+${rs(o.d("tax_amount"))}")
                                }
                                if (!isPurchase) {
                                    o.arr("extra_charges").forEach { li ->
                                        val amount = li.d("amount")
                                        if (amount != 0.0) {
                                            KeyValue(
                                                li.s("description") ?: li.s("name")
                                                    ?: "Extra charge",
                                                (if (amount >= 0) "+" else "") + rs(amount)
                                            )
                                        }
                                    }
                                }
                                KeyValue("Grand total", rs(o.d("grand_total")), Ink, bold = true)
                                KeyValue("Paid", rs(o.d("paid_amount")), Green)
                                val dueAmt = if (o.has("balance_due")) o.d("balance_due")
                                    else o.d("due")
                                KeyValue(
                                    "Due", rs(dueAmt),
                                    if (dueAmt > 0) Red else Green, bold = true
                                )
                                val changeAmt = if (o.has("change_amount")) {
                                    o.d("change_amount")
                                } else o.d("change")
                                if (changeAmt > 0) {
                                    KeyValue("Change Return", rs(changeAmt), Green, bold = true)
                                }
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
                                            ReceiptPayment(
                                                method = pay.s("method"),
                                                methodName = pay.s("method_name"),
                                                amount = pay.d("amount"),
                                                bankName = pay.s("bank_name"),
                                                chequeNo = pay.s("cheque_no")
                                            ).label.removeSuffix(":"),
                                            fontWeight = FontWeight.SemiBold, color = Ink
                                        )
                                        if (pay.s("created_at") != null) {
                                            Text(
                                                prettyDateTime(pay.s("created_at")),
                                                color = Grey, fontSize = 12.sp
                                            )
                                        }
                                    }
                                    Text(rs(pay.d("amount")), fontWeight = FontWeight.Bold, color = Green)
                                }
                            }
                        }
                    }
                    if (!isPurchase) {
                        val returns = o.arr("returns")
                        if (returns.isNotEmpty()) {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SectionTitle("Returns / Refunds (${returns.size})")
                                    Spacer(Modifier.width(8.dp))
                                    o.s("return_status")?.let { Badge(it, BlueLight, Blue) }
                                }
                            }
                            items(returns.size) { rIdx ->
                                val r = returns[rIdx]
                                AppCard {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    r.s("return_no") ?: "Return",
                                                    fontWeight = FontWeight.SemiBold, color = Ink
                                                )
                                                Text(
                                                    listOfNotNull(
                                                        r.s("return_date")?.let { prettyDate(it) },
                                                        r.s("refund_method")
                                                    ).joinToString("  •  "),
                                                    color = Grey, fontSize = 12.sp
                                                )
                                                r.arr("items").forEach { ri ->
                                                    Text(
                                                        "${qty(ri.d("quantity"))} x ${rs(ri.d("unit_price"))}" +
                                                            (ri.s("imei_serial")?.let { "  •  S/N: $it" } ?: ""),
                                                        color = Grey, fontSize = 12.sp
                                                    )
                                                }
                                                r.s("note")?.takeIf { it.isNotBlank() }?.let {
                                                    Text(it, color = Grey, fontSize = 12.sp)
                                                }
                                            }
                                            Text(
                                                "-${rs(r.d("refund_amount"))}",
                                                fontWeight = FontWeight.Bold, color = Red
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                AppCard {
                                    KeyValue(
                                        "Total refunded", rs(o.d("returns_total")),
                                        Red, bold = true
                                    )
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

fun receiptFromSale(o: JSONObject): Receipt = receiptFromInvoiceJson(o)

@Composable
fun SaleReturnScreen(sale: JSONObject, onDone: (String) -> Unit, onBack: () -> Unit) {
    val saleId = sale.i("id")
    // Web sales_return.php parity (v3.9): Invoice Summary Details,
    // Select Items & Quantities (sold / prev returned / available,
    // choose sold serials), Refund Payment Settlement (return date,
    // channel, bank account, reason, total net refund).
    // Service/repair lines are not returnable stock lines; custom and
    // extra-charge lines stay (API refunds them without restocking).
    val lineItems = sale.arr("items").filter {
        it.s("line_type") !in listOf("service", "repair")
    }
    val returnQty = remember {
        androidx.compose.runtime.mutableStateListOf<Double>().apply {
            repeat(lineItems.size) { add(0.0) }
        }
    }
    // Selected sold-serial keys per line: "id:<id>" or "sn:<serial>".
    val selectedSerials = remember {
        androidx.compose.runtime.mutableStateListOf<Set<String>>().apply {
            repeat(lineItems.size) { add(emptySet()) }
        }
    }
    var refundMethod by remember { mutableStateOf("cash") }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var bankId by remember { mutableStateOf<Int?>(null) }
    var returnDate by remember {
        mutableStateOf(
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .format(java.util.Date())
        )
    }
    var note by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        banks = loadBanks()
        if (bankId == null) bankId = banks.firstOrNull()?.first
    }

    fun itemId(li: JSONObject): Int =
        li.i("id").takeIf { it > 0 } ?: li.i("invoice_item_id")

    fun soldQty(li: JSONObject): Double =
        li.d("quantity").takeIf { it > 0 } ?: li.d("qty")

    fun prevReturned(li: JSONObject): Double =
        if (li.has("prev_returned")) li.d("prev_returned") else 0.0

    fun available(li: JSONObject): Double =
        if (li.has("available_to_return")) li.d("available_to_return")
        else (soldQty(li) - prevReturned(li)).coerceAtLeast(0.0)

    fun serialOptions(li: JSONObject): List<JSONObject> {
        val fromApi = li.arr("sold_serials")
        if (fromApi.isNotEmpty()) return fromApi
        // Older API fallback: serial text on the line.
        val text = li.s("imei_serial") ?: li.s("serial") ?: return emptyList()
        return text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            .take(available(li).toInt().coerceAtLeast(0))
            .map { JSONObject().put("id", 0).put("imei_serial", it) }
    }

    fun serialKey(s: JSONObject): String {
        val id = s.i("id")
        return if (id > 0) "id:$id" else "sn:${s.s("imei_serial") ?: s.s("serial") ?: ""}"
    }

    val refundTotal = lineItems.indices.sumOf { idx ->
        returnQty.getOrElse(idx) { 0.0 } * lineItems[idx].d("unit_price")
    }
    val channelLabel = when (refundMethod) {
        "bank" -> "Bank / Card Refund"
        "credit" -> "Credit Account Adjustment"
        else -> "Cash Refund"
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
                        "Process Sales Return & Refund Settlement",
                        fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 17.sp
                    )
                    Text(
                        "Return items to inventory stock and settle refund for invoice: ${sale.s("invoice_no") ?: "#$saleId"}",
                        color = Color(0xFFCFE2FC), fontSize = 13.sp
                    )
                }
            }
        }
        item { SectionTitle("Invoice Summary Details") }
        item {
            AppCard {
                Column {
                    KeyValue("Invoice #", sale.s("invoice_no") ?: "#$saleId", Blue, bold = true)
                    KeyValue(
                        "Date",
                        prettyDate(sale.s("created_at") ?: sale.s("invoice_date"))
                    )
                    KeyValue(
                        "Customer",
                        sale.optJSONObject("customer")?.s("name")
                            ?: sale.s("customer_name") ?: "Walking Customer"
                    )
                    KeyValue("Invoice Total", rs(sale.d("grand_total")), Ink, bold = true)
                    if (sale.d("returns_total") > 0) {
                        KeyValue(
                            "Already refunded", rs(sale.d("returns_total")), Red, bold = true
                        )
                    }
                    sale.s("return_status")?.let {
                        Spacer(Modifier.height(4.dp))
                        Badge(it, BlueLight, Blue)
                    }
                }
            }
        }
        item { SectionTitle("Select Items & Quantities to Return") }
        if (lineItems.isEmpty()) {
            item { AppCard { EmptyBox("No items on this sale") } }
        } else {
            items(lineItems.size) { idx ->
                val li = lineItems[idx]
                val sold = soldQty(li)
                val prev = prevReturned(li)
                val avail = available(li)
                val serials = serialOptions(li)
                val chosen = selectedSerials.getOrElse(idx) { emptySet() }
                AppCard {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val variant = li.s("variant_name")
                                    ?.takeIf { it.isNotBlank() && it != "Default" }
                                Text(
                                    (li.s("product_name") ?: "-") +
                                        (variant?.let { " ($it)" } ?: ""),
                                    fontWeight = FontWeight.SemiBold, color = Ink
                                )
                                li.s("sku")?.let {
                                    Text("SKU $it", color = Grey, fontSize = 12.sp)
                                }
                                if (itemId(li) <= 0) {
                                    Text(
                                        "Item id missing from server - return may fail.",
                                        color = Red, fontSize = 12.sp
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    rs(returnQty.getOrElse(idx) { 0.0 } * li.d("unit_price")),
                                    fontWeight = FontWeight.Bold, color = Red
                                )
                                Text("Refund Total", color = Grey, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Badge("Sold Qty ${qty(sold)}", GreyLight, Grey)
                            Badge("Prev Returned ${qty(prev)}", AmberLight, Amber)
                            if (avail > 0) {
                                Badge("${qty(avail)} Available", GreenLight, Green)
                            } else {
                                Badge("Fully Returned", GreyLight, Grey)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        KeyValue("Unit Rate", rs(li.d("unit_price")))
                        if (serials.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Choose Sold Serial(s) Being Returned:",
                                    color = Green, fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Badge(
                                    "${chosen.size} / ${serials.size} selected",
                                    GreyLight, Grey
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            serials.chunked(2).forEach { rowSerials ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    rowSerials.forEach { s ->
                                        val key = serialKey(s)
                                        val isSel = key in chosen
                                        Box(
                                            Modifier
                                                .testTag("return-serial-$key")
                                                .weight(1f)
                                                .background(
                                                    if (isSel) Green else GreenLight,
                                                    androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
                                                )
                                                .clickable(enabled = avail > 0) {
                                                    val next = if (isSel) chosen - key else chosen + key
                                                    selectedSerials[idx] = next
                                                    // Web: checking serials sets return qty.
                                                    returnQty[idx] = next.size.toDouble()
                                                        .coerceAtMost(avail)
                                                }
                                                .padding(vertical = 8.dp, horizontal = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                (if (isSel) "✓ " else "") +
                                                    (s.s("imei_serial") ?: s.s("serial") ?: "-"),
                                                color = if (isSel) Color.White else Green,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (rowSerials.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Return Qty", color = Grey, fontSize = 13.sp)
                            Spacer(Modifier.width(12.dp))
                            if (avail > 0) {
                                QtyStepper(
                                    returnQty.getOrElse(idx) { 0.0 },
                                    { q ->
                                        val capped = q.coerceIn(0.0, avail)
                                        returnQty[idx] = capped
                                        // Web: qty input auto-checks first serials.
                                        if (serials.isNotEmpty()) {
                                            selectedSerials[idx] = serials
                                                .take(capped.toInt())
                                                .map { serialKey(it) }.toSet()
                                        }
                                    },
                                    min = 0.0, max = avail
                                )
                            } else {
                                Text(
                                    "0 (Fully Returned)", color = Grey,
                                    fontSize = 13.sp, fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Refund Payment Settlement") }
        item {
            AppCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DateField("Return Date", returnDate, { returnDate = it })
                    Text(
                        "Refund Settlement Channel",
                        fontWeight = FontWeight.Bold, color = Ink
                    )
                    listOf(
                        "cash" to "Cash Refund (From Counter Cash Box)",
                        "bank" to "Bank / Card Refund",
                        "credit" to "Credit Account Adjustment (Reduce Debt)"
                    ).forEach { (value, label) ->
                        val isSel = refundMethod == value
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSel) Blue else GreyLight,
                                    androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                                )
                                .clickable { refundMethod = value }
                                .padding(vertical = 12.dp, horizontal = 12.dp)
                        ) {
                            Text(
                                (if (isSel) "✓ " else "") + label,
                                color = if (isSel) Color.White else Ink,
                                fontWeight = FontWeight.SemiBold, fontSize = 14.sp
                            )
                        }
                    }
                    if (refundMethod == "bank") {
                        if (banks.isNotEmpty()) {
                            IdDropdown(
                                "Select Refund Bank Account", banks, bankId,
                                { bankId = it }, allowNone = false
                            )
                        } else {
                            Text(
                                "No bank accounts found - refund will use Bank Accounts ledger.",
                                color = Grey, fontSize = 12.sp
                            )
                        }
                    }
                    FormField(
                        "Reason / Audit Notes", note, { note = it },
                        placeholder = "e.g. Customer returned 1 unit due to size mismatch"
                    )
                    KeyValue("Total Net Refund", rs(refundTotal), Red, bold = true)
                }
            }
        }
        if (error != null) {
            item { MessageBanner(error, isError = true) }
        }
        item {
            PrimaryButton(
                "COMPLETE SALES RETURN  •  ${rs(refundTotal)}",
                onClick = {
                    val itemsJson = org.json.JSONArray()
                    var missingId = false
                    lineItems.indices.forEach { idx ->
                        val q = returnQty.getOrElse(idx) { 0.0 }
                        if (q > 0) {
                            val li = lineItems[idx]
                            val id = itemId(li)
                            if (id <= 0) missingId = true
                            val entry = JSONObject()
                                .put("invoice_item_id", id)
                                .put("qty", q)
                            val chosen = selectedSerials.getOrElse(idx) { emptySet() }
                            val serials = serialOptions(li)
                                .filter { serialKey(it) in chosen }
                            val ids = serials.map { it.i("id") }.filter { it > 0 }
                            val texts = serials.filter { it.i("id") <= 0 }
                                .mapNotNull { it.s("imei_serial") ?: it.s("serial") }
                            if (ids.isNotEmpty()) {
                                entry.put("serial_ids", org.json.JSONArray(ids))
                            }
                            if (texts.isNotEmpty()) {
                                entry.put("serials", org.json.JSONArray(texts))
                            }
                            itemsJson.put(entry)
                        }
                    }
                    if (itemsJson.length() == 0) {
                        error = "Please specify at least 1 return quantity greater than zero within allowed available returnable stock."
                        return@PrimaryButton
                    }
                    if (missingId) {
                        error = "Server did not send item ids for this sale, so the return cannot be processed from the app yet."
                        return@PrimaryButton
                    }
                    if (refundMethod == "bank" && banks.isNotEmpty() && bankId == null) {
                        error = "Select a refund bank account."
                        return@PrimaryButton
                    }
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            val body = JSONObject()
                                .put("items", itemsJson)
                                .put("refund_method", refundMethod)
                                .put("return_date", returnDate)
                            if (refundMethod == "bank" && bankId != null) {
                                body.put("bank_account_id", bankId)
                            }
                            if (note.isNotBlank()) body.put("note", note.trim())
                            val res = Api.postRoute("sales/$saleId/return", body)
                            val returnNo = (res as? JSONObject)?.s("return_no")
                            onDone(
                                "Sales Return ${returnNo ?: ""} processed successfully! " +
                                    "Refund of ${rs(refundTotal)} ($channelLabel) logged and inventory restocked."
                            )
                        } catch (e: Exception) {
                            error = e.message ?: "Return failed."
                        } finally {
                            saving = false
                        }
                    }
                },
                loading = saving
            )
        }
        item {
            androidx.compose.material3.OutlinedButton(
                onClick = onBack,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Back to Sales Ledger", fontWeight = FontWeight.Bold) }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
