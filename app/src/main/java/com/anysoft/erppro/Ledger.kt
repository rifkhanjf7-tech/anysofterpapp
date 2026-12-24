@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ReceiptLong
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Customer / supplier detail + ledger (GET customers/{id} | suppliers/{id},
 * API 2.4): profile header, due, WhatsApp reminder, payment/edit actions and
 * the running-balance ledger.
 */
@Composable
fun PersonDetailScreen(
    isSupplier: Boolean,
    personId: Int,
    onBack: () -> Unit
) {
    val endpoint = if (isSupplier) "suppliers" else "customers"
    val singular = if (isSupplier) "Supplier" else "Customer"
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var showPayment by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var openSaleId by remember { mutableStateOf<Int?>(null) }
    var openPurchaseId by remember { mutableStateOf<Int?>(null) }
    var editPurchaseId by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        if (data == null) loading = true
        error = null
        try {
            data = objOf(Api.getRoute("$endpoint/$personId"), singular.lowercase())
        } catch (e: Exception) {
            error = e.message ?: "Failed to load $singular details."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(personId) { load() }

    // Ledger entry tap -> invoice detail (sale for customers,
    // purchase for suppliers), back returns to the ledger.
    editPurchaseId?.let { id ->
        androidx.activity.compose.BackHandler { editPurchaseId = null }
        PurchaseFormScreen(purchaseId = id, onSaved = { savedId ->
            editPurchaseId = null
            if (savedId != null) openPurchaseId = savedId
            scope.launch { load() }
        })
        return
    }
    openPurchaseId?.let { id ->
        androidx.activity.compose.BackHandler { openPurchaseId = null }
        PurchaseDetailScreen(
            purchaseId = id,
            onEdit = { editPurchaseId = it },
            onDeleted = {
                openPurchaseId = null
                scope.launch { load() }
            }
        )
        return
    }
    openSaleId?.let { id ->
        androidx.activity.compose.BackHandler { openSaleId = null }
        OrderDetailScreen(isPurchase = false, orderId = id, onDeleted = {
            openSaleId = null
            scope.launch { load() }
        })
        return
    }

    if (showPayment && data != null) {
        PersonPaymentDialog(
            isSupplier = isSupplier,
            person = data!!,
            onDone = { msg ->
                showPayment = false
                message = msg
                messageIsError = false
                scope.launch { load() }
            },
            onDismiss = { showPayment = false }
        )
    }
    if (showEdit && data != null) {
        PersonFormDialog(
            isSupplier = isSupplier,
            existing = data!!,
            onSaved = { msg ->
                showEdit = false
                message = msg
                messageIsError = false
                scope.launch { load() }
            },
            onDismiss = { showEdit = false }
        )
    }
    if (showDelete && data != null) {
        ConfirmDialog(
            title = "Delete $singular?",
            message = "\"${data!!.s("name") ?: singular}\" will be deleted. This cannot be undone.",
            confirmLabel = "Delete",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("$endpoint/$personId")
                        showDelete = false
                        onBack()
                    } catch (e: Exception) {
                        showDelete = false
                        message = e.message ?: "Could not delete $singular."
                        messageIsError = true
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { showDelete = false }
        )
    }

    Refreshable(onRefresh = { load() }) {
        when {
            loading && data == null -> LoadingBox()
            error != null && data == null -> ErrorBox(error!!) { scope.launch { load() } }
            data != null -> {
                val person = data!!
                val due = person.d("due")
                val ledger = person.arr("ledger")
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(4.dp)) }
                    if (message != null) {
                        item { MessageBanner(message, messageIsError) }
                    }
                    item {
                        GradientHeaderCard {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier.size(54.dp).clip(CircleShape)
                                            .background(Color.White),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            person.s("name")?.trim()?.firstOrNull()?.uppercase() ?: "?",
                                            color = Blue, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp
                                        )
                                    }
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            person.s("name") ?: "-",
                                            color = Color.White, fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp, maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        person.s("company_name")?.let {
                                            Text(it, color = Color(0xFFCFE2FC), fontSize = 13.sp)
                                        }
                                        person.s("phone")?.let {
                                            Text(it, color = Color(0xFFCFE2FC), fontSize = 13.sp)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    HeaderStat(
                                        label = if (isSupplier) "We owe (due)" else "Balance due",
                                        value = rs(due),
                                        modifier = Modifier.weight(1f)
                                    )
                                    HeaderStat(
                                        label = "Opening balance",
                                        value = rs(person.d("opening_balance")),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!isSupplier && person.i("loyalty_points") > 0) {
                                        HeaderStat(
                                            label = "Loyalty points",
                                            value = person.i("loyalty_points").toString(),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        WhatsAppButton(
                            phone = whatsAppPhoneOf(person.s("whatsapp_phone"), person.s("phone")),
                            text = if (isSupplier) {
                                "Hello ${person.s("name") ?: ""},\n\n" +
                                    "This is ${person.s("store_name") ?: "Anysoft ERP"}. " +
                                    "Our outstanding payable balance with you is *${rs(due)}*. " +
                                    "Please confirm this balance. Thank you!"
                            } else {
                                dueReminderWhatsAppText(
                                    person.s("name"), due,
                                    person.s("store_name"), person.s("store_phone")
                                )
                            },
                            label = if (due > 0) "WhatsApp due reminder" else "WhatsApp"
                        )
                    }
                    item {
                        ActionRow(
                            listOf(
                                Triple(if (isSupplier) "Pay Supplier" else "Receive Payment", false) {
                                    showPayment = true
                                },
                                Triple("Edit", false) { showEdit = true },
                                Triple("Delete", true) { showDelete = true }
                            )
                        )
                    }
                    item {
                        AppCard {
                            Column {
                                Text("Contact", fontWeight = FontWeight.Bold, color = Ink, fontSize = 15.sp)
                                Spacer(Modifier.height(6.dp))
                                KeyValue("Phone", person.s("phone") ?: "-")
                                person.s("email")?.let { KeyValue("Email", it) }
                                person.s("address")?.let { KeyValue("Address", it) }
                                if (!isSupplier) {
                                    KeyValue("Loyalty points", person.i("loyalty_points").toString())
                                }
                                KeyValue(
                                    "Balance due", rs(due),
                                    if (due > 0) Red else Green, bold = true
                                )
                            }
                        }
                    }
                    item { SectionTitle("Ledger (${ledger.size})") }
                    if (ledger.isEmpty()) {
                        item { AppCard { EmptyBox("No ledger entries yet") } }
                    } else {
                        // Latest first for the phone; balance is server running total.
                        val reversed = ledger.reversed()
                        items(reversed.size) { idx ->
                            val entry = reversed[idx]
                            LedgerRow(entry, isSupplier) { saleId, purchaseId ->
                                if (isSupplier) {
                                    if (purchaseId != null) openPurchaseId = purchaseId
                                } else if (saleId != null) {
                                    openSaleId = saleId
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
private fun HeaderStat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(10.dp)
    ) {
        Text(label, color = Color(0xFFCFE2FC), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(
            value, color = Color.White, fontWeight = FontWeight.ExtraBold,
            fontSize = when {
                value.length >= 15 -> 12.sp
                value.length >= 13 -> 13.sp
                else -> 16.sp
            },
            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LedgerRow(
    entry: JSONObject,
    isSupplier: Boolean,
    onOpenInvoice: (saleId: Int?, purchaseId: Int?) -> Unit = { _, _ -> }
) {
    val type = entry.s("type") ?: ""
    val debit = entry.d("debit")
    val credit = entry.d("credit")
    val balance = entry.d("balance")
    val isMoneyIn = if (isSupplier) debit > 0 else credit > 0
    val amount = if (debit > 0) debit else credit
    val title = when (type) {
        "opening" -> "Opening balance"
        "invoice" -> "Invoice ${entry.s("ref") ?: ""}"
        "purchase" -> "Purchase ${entry.s("ref") ?: ""}"
        "payment" -> "Payment" + (entry.s("method")?.let { " ($it)" } ?: "")
        "return" -> "Return ${entry.s("ref") ?: ""}"
        else -> entry.s("ref") ?: type.replaceFirstChar { it.uppercase() }
    }
    val saleId = entry.i("invoice_id").takeIf { it > 0 }
    val purchaseId = entry.i("purchase_id").takeIf { it > 0 }
    val tappable = if (isSupplier) purchaseId != null else saleId != null
    AppCard(onClick = if (tappable) {
        { onOpenInvoice(saleId, purchaseId) }
    } else null) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (isMoneyIn) GreenLight else BlueLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (type == "payment") Icons.Filled.AccountBalanceWallet
                        else Icons.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = if (isMoneyIn) Green else Blue,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                // Full invoice / PO number: wraps to 2 lines, never truncated.
                Text(
                    title, fontWeight = FontWeight.SemiBold, color = Ink,
                    fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2,
                    modifier = Modifier.weight(1f)
                )
                if (tappable) {
                    Text(
                        "›", color = Grey, fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.s("date")?.let { prettyDateTime(it) } ?: "-",
                        color = Grey, fontSize = 12.sp, maxLines = 1, softWrap = false
                    )
                    entry.s("status")?.let { StatusBadge(it) }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        (if (isMoneyIn) "-" else "+") + rs(amount),
                        fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        color = if (isMoneyIn) Green else Ink,
                        maxLines = 1, softWrap = false
                    )
                    Text(
                        "Balance ${rs(balance)}",
                        color = if (balance > 0) Red else Grey, fontSize = 12.sp,
                        maxLines = 1, softWrap = false
                    )
                }
            }
        }
    }
}
