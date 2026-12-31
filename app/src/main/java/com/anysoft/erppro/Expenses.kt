@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Expenses (v3.0, API 3.0): web parity — category is a COA Expense account,
 * cash/bank/cheque payment, journal + bank balance posted by the API.
 * List/search/date filter/totals, add/edit/delete, categories CRUD,
 * receipt photo (compressed in app, again on server).
 */
@Composable
fun ExpensesScreen() {
    var view by remember { mutableStateOf("list") } // list | form | categories
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    when (view) {
        "form" -> ExpenseFormScreen(
            expense = editing,
            onDone = { view = "list"; editing = null; reloadKey++ },
            onCancel = { view = "list"; editing = null }
        )
        "categories" -> ExpenseCategoriesScreen(onBack = { view = "list"; reloadKey++ })
        else -> ExpenseListScreen(
            reloadKey = reloadKey,
            onAdd = { editing = null; view = "form" },
            onOpen = { detail = it },
            onCategories = { view = "categories" }
        )
    }

    detail?.let { exp ->
        ExpenseDetailDialog(
            exp = exp,
            onDismiss = { detail = null },
            onEdit = { detail = null; editing = exp; view = "form" },
            onDeleted = { detail = null; reloadKey++ }
        )
    }
}

@Composable
private fun ExpenseListScreen(
    reloadKey: Int,
    onAdd: () -> Unit,
    onOpen: (JSONObject) -> Unit,
    onCategories: () -> Unit
) {
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var total by remember { mutableStateOf(0.0) }
    var cashTotal by remember { mutableStateOf(0.0) }
    var bankTotal by remember { mutableStateOf(0.0) }
    var search by remember { mutableStateOf("") }
    var preset by remember { mutableStateOf("Month") }
    var from by remember { mutableStateOf(presetRange("month").first) }
    var to by remember { mutableStateOf(presetRange("month").second) }

    suspend fun load() {
        try {
            val q = StringBuilder("expenses&page=1&per_page=100")
            if (search.isNotBlank()) q.append("&search=").append(enc(search.trim()))
            if (preset != "All" && from.isNotBlank() && to.isNotBlank()) {
                q.append("&from=").append(from).append("&to=").append(to)
            }
            val data = objOf(Api.getRoute(q.toString()))
            items = jsonListOf(data)
            total = data.d("total_amount")
            cashTotal = data.d("cash_total")
            bankTotal = data.d("bank_total")
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load expenses"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(reloadKey, preset, from, to) { loading = true; load() }
    LaunchedEffect(search) {
        if (search.isEmpty()) return@LaunchedEffect
        delay(350)
        load()
    }

    Box(Modifier.fillMaxSize()) {
        Refreshable(onRefresh = { load() }) {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatCard("Total Expenses", rs(total), Modifier.fillMaxWidth(), Red)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StatCard("Cash", rs(cashTotal), Modifier.weight(1f))
                            StatCard("Bank / Cheque", rs(bankTotal), Modifier.weight(1f))
                        }
                    }
                }
                item { SearchField(search, { search = it }, "Search voucher, category, payee...") }
                item {
                    ChoiceChips(listOf("Today", "Month", "All", "Custom"), preset) { p ->
                        preset = p
                        when (p) {
                            "Today" -> { from = todayIso(); to = todayIso() }
                            "Month" -> presetRange("month").let { from = it.first; to = it.second }
                        }
                    }
                }
                if (preset == "Custom") {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.weight(1f)) { DateField("From", from, { from = it }) }
                            Box(Modifier.weight(1f)) { DateField("To", to, { to = it }) }
                        }
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${items.size} expenses",
                            color = Grey, fontSize = 13.sp, modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = onCategories) {
                            Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Categories", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                when {
                    loading -> item { LoadingBox() }
                    error != null -> item {
                        ErrorBox(error!!) { loading = true }
                    }
                    items.isEmpty() -> item { EmptyBox("No expenses for this period") }
                    else -> items(items, key = { it.i("id") }) { exp ->
                        AppCard(onClick = { onOpen(exp) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (exp.s("receipt_url") != null) {
                                    NetworkImage(exp.s("receipt_url"), 46.dp, 10.dp)
                                    Spacer(Modifier.width(10.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        exp.s("category_name") ?: "Expense",
                                        fontWeight = FontWeight.Bold, color = Ink,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        listOfNotNull(
                                            exp.s("voucher_no"), prettyDate(exp.s("expense_date")),
                                            exp.s("payee_name")
                                        ).joinToString(" • "),
                                        color = Grey, fontSize = 12.sp,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(rs(exp.d("amount")), fontWeight = FontWeight.Bold, color = Red)
                                    val method = exp.s("payment_method") ?: "cash"
                                    Badge(
                                        method.replaceFirstChar { it.uppercase() },
                                        if (method == "cash") GreenLight else BlueLight,
                                        if (method == "cash") Green else Blue
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(84.dp)) }
            }
        }
        if (hasPerm("add_expense")) {
            FloatingActionButton(
                onClick = onAdd,
                containerColor = Blue,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add expense")
            }
        }
    }
}

@Composable
private fun ExpenseDetailDialog(
    exp: JSONObject,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    DialogShell(exp.s("voucher_no") ?: "Expense", onDismiss) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            exp.s("receipt_url")?.let {
                NetworkImageFill(it, Modifier.fillMaxWidth().height(180.dp), crop = false)
                Spacer(Modifier.height(8.dp))
            }
            KeyValue("Category", exp.s("category_name") ?: "-")
            KeyValue("Date", prettyDate(exp.s("expense_date")))
            KeyValue("Amount", rs(exp.d("amount")), Red, bold = true)
            KeyValue(
                "Payment",
                (exp.s("payment_method") ?: "cash").replaceFirstChar { it.uppercase() } +
                    (exp.s("bank_name")?.let { " • $it" } ?: "")
            )
            exp.s("cheque_no")?.let { KeyValue("Cheque No", it) }
            exp.s("reference_no")?.let { KeyValue("Reference", it) }
            exp.s("payee_name")?.let { KeyValue("Payee", it) }
            exp.s("note")?.let { KeyValue("Note", it) }
            exp.s("created_by_name")?.let { KeyValue("Created by", it) }
            MessageBanner(error, isError = true)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasPerm("edit_expense")) {
                    Button(onClick = onEdit, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit", fontWeight = FontWeight.Bold)
                    }
                }
                if (hasPerm("delete_expense")) {
                    OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = Red, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete", color = Red, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Close") }
            }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete expense?",
            message = "${exp.s("voucher_no")} ${rs(exp.d("amount"))} will be deleted and its journal reversed.",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("expenses/${exp.i("id")}")
                        confirmDelete = false
                        onDeleted()
                    } catch (e: Exception) {
                        error = e.message ?: "Delete failed"
                        confirmDelete = false
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun ExpenseFormScreen(
    expense: JSONObject?,
    onDone: () -> Unit,
    onCancel: () -> Unit
) {
    val isEdit = expense != null
    var categories by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var banks by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var categoryId by remember { mutableStateOf(expense?.i("category_id")?.takeIf { it > 0 }) }
    var amount by remember { mutableStateOf(expense?.let { fmtInput(it.d("amount")) } ?: "") }
    var date by remember { mutableStateOf(expense?.s("expense_date") ?: todayIso()) }
    var method by remember {
        mutableStateOf(
            (expense?.s("payment_method") ?: "cash").replaceFirstChar { it.uppercase() }
        )
    }
    var bankId by remember { mutableStateOf(expense?.i("bank_account_id")?.takeIf { it > 0 }) }
    var chequeNo by remember { mutableStateOf(expense?.s("cheque_no") ?: "") }
    var referenceNo by remember { mutableStateOf(expense?.s("reference_no") ?: "") }
    var payee by remember { mutableStateOf(expense?.s("payee_name") ?: "") }
    var note by remember { mutableStateOf(expense?.s("note") ?: "") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAddCategory by remember { mutableStateOf(false) }

    // Receipt photo
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var removeReceipt by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun onPicked(uri: Uri?) {
        if (uri == null) return
        val bmp = try {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }
        if (bmp == null) error = "Could not read that image. Pick another photo."
        else {
            pickedBitmap = bmp
            removeReceipt = false
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> onPicked(uri) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(GrantedTakePicture()) { ok ->
        if (ok) onPicked(cameraUri)
    }

    suspend fun loadLookups() {
        categories = try {
            expenseCatTree(jsonListOf(Api.getRoute("expenses/categories"))).map { (cat, level) ->
                cat.i("id") to expenseCatLabel(cat, level)
            }
        } catch (e: Exception) {
            emptyList()
        }
        banks = loadLookup("banks", "name", "bank_name")
    }
    LaunchedEffect(Unit) { loadLookups() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (isEdit) "Edit Expense ${expense?.s("voucher_no") ?: ""}" else "Add Expense",
            fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink
        )
        MessageBanner(error, isError = true)
        IdDropdown("Category", categories, categoryId, { categoryId = it }, allowNone = false)
        if (hasAnyPerm("manage_expense_categories", "add_expense")) {
            OutlinedButton(onClick = { showAddCategory = true }) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Category", fontWeight = FontWeight.Bold)
            }
        }
        AmountField("Amount (Rs.)", amount, { amount = it })
        DateField("Expense Date", date, { date = it })
        Text("Payment Method", color = Grey, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        ChoiceChips(listOf("Cash", "Bank", "Cheque"), method) { method = it }
        if (method != "Cash") {
            IdDropdown("Bank Account", banks, bankId, { bankId = it }, noneLabel = "Bank Accounts (default)")
        }
        if (method == "Cheque") {
            FormField("Cheque No", chequeNo, { chequeNo = it })
        }
        FormField("Payee Name", payee, { payee = it }, placeholder = "Who was paid?")
        FormField("Reference No", referenceNo, { referenceNo = it })
        FormField("Note", note, { note = it }, singleLine = false)
        Text("Receipt Photo", color = Grey, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        ImagePickerRow(
            pickedBitmap = pickedBitmap,
            existingImageUrl = expense?.s("receipt_url"),
            removed = removeReceipt,
            onGallery = {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onCamera = {
                try {
                    val dir = File(context.cacheDir, "images").apply { mkdirs() }
                    val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
                    file.createNewFile()
                    val uri = FileProvider.getUriForFile(
                        context, context.packageName + ".fileprovider", file
                    )
                    cameraUri = uri
                    cameraLauncher.launch(uri)
                } catch (e: Exception) {
                    error = "Camera app could not open on this device. Use Gallery instead."
                }
            },
            onRemove = {
                pickedBitmap = null
                removeReceipt = true
            }
        )
        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            if (isEdit) "Save Changes" else "Save Expense",
            loading = saving,
            onClick = {
                val amt = parseAmount(amount)
                when {
                    categoryId == null -> error = "Please select an expense category"
                    amt <= 0 -> error = "Amount must be greater than 0"
                    else -> {
                        saving = true
                        error = null
                        scope.launch {
                            try {
                                val body = JSONObject()
                                    .put("category_id", categoryId)
                                    .put("amount", amt)
                                    .put("expense_date", date)
                                    .put("payment_method", method.lowercase())
                                    .put("bank_account_id", if (method == "Cash") JSONObject.NULL else (bankId ?: JSONObject.NULL))
                                    .put("cheque_no", chequeNo.trim())
                                    .put("reference_no", referenceNo.trim())
                                    .put("payee_name", payee.trim())
                                    .put("note", note.trim())
                                val saved = if (isEdit) {
                                    objOf(Api.putRoute("expenses/${expense!!.i("id")}", body))
                                } else {
                                    objOf(Api.postRoute("expenses", body))
                                }
                                val savedId = saved.i("id").takeIf { it > 0 } ?: expense?.i("id") ?: 0
                                if (savedId > 0 && pickedBitmap != null) {
                                    Api.uploadImageRoute(
                                        "expenses/$savedId/receipt",
                                        bitmapJpegBytes(pickedBitmap!!),
                                        "receipt.jpg", "image/jpeg"
                                    )
                                } else if (savedId > 0 && removeReceipt && expense?.s("receipt_url") != null) {
                                    Api.deleteRoute("expenses/$savedId/receipt")
                                }
                                onDone()
                            } catch (e: Exception) {
                                error = e.message ?: "Could not save expense"
                            } finally {
                                saving = false
                            }
                        }
                    }
                }
            }
        )
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
            Text("Cancel", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showAddCategory) {
        ExpenseCategoryDialog(
            category = null,
            onDismiss = { showAddCategory = false },
            onSaved = { newId ->
                showAddCategory = false
                scope.launch {
                    loadLookups()
                    if (newId > 0) categoryId = newId
                }
            }
        )
    }
}


/** v4.3 tree order: Main categories first, sub-categories under parent. */
private fun expenseCatTree(cats: List<JSONObject>): List<Pair<JSONObject, Int>> {
    val ids = cats.map { it.i("id") }.toSet()
    val children = cats.groupBy { c ->
        val pid = if (c.isNull("parent_id")) 0 else c.i("parent_id")
        if (pid > 0 && pid in ids && pid != c.i("id")) pid else 0
    }
    val out = mutableListOf<Pair<JSONObject, Int>>()
    val seen = mutableSetOf<Int>()
    fun walk(parent: Int, level: Int) {
        (children[parent] ?: emptyList())
            .sortedBy { it.s("account_code") ?: "" }
            .forEach { c ->
                if (seen.add(c.i("id"))) {
                    out.add(c to level)
                    walk(c.i("id"), level + 1)
                }
            }
    }
    walk(0, 0)
    cats.forEach { if (seen.add(it.i("id"))) out.add(it to 0) }
    return out
}

private fun expenseCatLabel(cat: JSONObject, level: Int): String =
    "    ".repeat(level) + (if (level > 0) "↳ " else "") +
        ((cat.s("account_code")?.let { "$it - " } ?: "") + (cat.s("name") ?: ""))

@Composable
private fun ExpenseCategoriesScreen(onBack: () -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var cats by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        try {
            cats = jsonListOf(Api.getRoute("expenses/categories"))
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Could not load categories"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Expense Categories", fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        color = Ink, modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onBack) { Text("Back to Expenses") }
                }
            }
            item { MessageBanner(error, isError = true) }
            when {
                loading -> item { LoadingBox() }
                cats.isEmpty() -> item { EmptyBox("No expense categories yet") }
                else -> items(expenseCatTree(cats), key = { it.first.i("id") }) { (cat, level) ->
                    AppCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = (level * 22).dp)
                        ) {
                            Box(
                                Modifier.size(42.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.ReceiptLong, contentDescription = null, tint = Blue)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    cat.s("name") ?: "-",
                                    fontWeight = FontWeight.Bold, color = Ink,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${cat.s("account_code") ?: ""} • ${cat.i("expense_count")} expenses • ${rs(cat.d("total_amount"))}",
                                    color = Grey, fontSize = 12.sp
                                )
                                Text(
                                    if (level == 0) "Main Category" +
                                        (cat.i("child_count").takeIf { it > 0 }?.let { " • $it sub" } ?: "")
                                    else "Sub-category" + (cat.s("parent_name")?.let { " of $it" } ?: ""),
                                    color = Blue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (hasAnyPerm("manage_expense_categories", "add_expense")) {
                                IconButton(onClick = { editing = cat }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = Blue)
                                }
                            }
                            if (hasPerm("manage_expense_categories")) {
                                IconButton(onClick = { deleting = cat }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Red)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(84.dp)) }
        }
        if (hasAnyPerm("manage_expense_categories", "add_expense")) {
            FloatingActionButton(
                onClick = { showAdd = true },
                containerColor = Blue,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add category")
            }
        }
    }

    if (showAdd || editing != null) {
        ExpenseCategoryDialog(
            category = editing,
            onDismiss = { showAdd = false; editing = null },
            onSaved = {
                showAdd = false
                editing = null
                scope.launch { load() }
            }
        )
    }
    deleting?.let { cat ->
        ConfirmDialog(
            title = "Delete category?",
            message = "\"${cat.s("name")}\" will be deleted. Categories used by expenses cannot be deleted.",
            busy = busy,
            onConfirm = {
                busy = true
                scope.launch {
                    try {
                        Api.deleteRoute("expenses/categories/${cat.i("id")}")
                        deleting = null
                        load()
                    } catch (e: Exception) {
                        error = e.message ?: "Delete failed"
                        deleting = null
                    } finally {
                        busy = false
                    }
                }
            },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun ExpenseCategoryDialog(
    category: JSONObject?,
    onDismiss: () -> Unit,
    onSaved: (Int) -> Unit
) {
    var name by remember { mutableStateOf(category?.s("name") ?: "") }
    var parentId by remember {
        mutableStateOf(
            if (category == null || category.isNull("parent_id")) null
            else category.i("parent_id").takeIf { it > 0 }
        )
    }
    var parentOptions by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    LaunchedEffect(Unit) {
        parentOptions = try {
            expenseCatTree(jsonListOf(Api.getRoute("expenses/categories")))
                .filter { (cat, _) -> cat.i("id") != (category?.i("id") ?: -1) }
                .map { (cat, level) -> cat.i("id") to expenseCatLabel(cat, level) }
        } catch (e: Exception) { emptyList() }
    }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    DialogShell(
        if (category == null) "New Expense Category" else "Edit Category",
        onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MessageBanner(error, isError = true)
            FormField("Category Name", name, { name = it }, placeholder = "e.g. Shop Rent")
            IdDropdown(
                "Parent Category", parentOptions, parentId, { parentId = it },
                noneLabel = "None — Main Category"
            )
            Text(
                if (parentId == null) "This will be a Main Category"
                else "This will be a Sub-Category under the selected parent",
                color = Grey, fontSize = 12.sp
            )
            PrimaryButton(
                if (category == null) "Add Category" else "Save Changes",
                loading = saving,
                onClick = {
                    if (name.isBlank()) {
                        error = "Category name is required"
                    } else {
                        saving = true
                        scope.launch {
                            try {
                                val body = JSONObject().put("name", name.trim())
                                    .put("parent_id", parentId ?: JSONObject.NULL)
                                val saved = if (category == null) {
                                    objOf(Api.postRoute("expenses/categories", body))
                                } else {
                                    objOf(Api.putRoute("expenses/categories/${category.i("id")}", body))
                                }
                                onSaved(saved.i("id"))
                            } catch (e: Exception) {
                                error = e.message ?: "Could not save category"
                            } finally {
                                saving = false
                            }
                        }
                    }
                }
            )
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel", fontWeight = FontWeight.Bold)
            }
        }
    }
}
