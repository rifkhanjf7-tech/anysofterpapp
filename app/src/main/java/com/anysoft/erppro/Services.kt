@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * POS Services = repair jobs (API 2.10, v2.5). NOT a services catalogue:
 * the tab lists open repair jobs (received / in progress / ready), tap
 * adds the job balance as a cart line (amount editable in cart), and
 * Quick Create makes a new job and adds it to the bill. Checkout/hold
 * send repair_items[] {repair_ticket_id, amount}.
 */

fun repairJobId(job: JSONObject): Int =
    job.i("id").takeIf { it > 0 } ?: job.i("repair_ticket_id")

fun repairJobNo(job: JSONObject): String =
    job.s("job_no") ?: job.s("ticket_no") ?: "JOB-${repairJobId(job)}"

fun repairDevice(job: JSONObject): String =
    listOfNotNull(job.s("device_brand"), job.s("device_model"))
        .joinToString(" ").ifBlank { job.s("device") ?: "Device" }

fun repairTotal(job: JSONObject): Double =
    job.d("total").takeIf { it > 0 }
        ?: job.d("final_cost").takeIf { it > 0 }
        ?: job.d("estimated_cost").takeIf { it > 0 }
        ?: job.d("cost")

fun repairBalance(job: JSONObject): Double =
    if (job.has("balance")) job.d("balance")
    else (repairTotal(job) - job.d("advance_paid")).coerceAtLeast(0.0)

fun repairStatusLabel(status: String?): String = when (
    status?.trim()?.lowercase()?.replace('-', '_')?.replace(' ', '_')
) {
    "received" -> "Received"
    "in_progress" -> "In Progress"
    "ready" -> "Ready"
    "delivered" -> "Delivered"
    "completed" -> "Completed"
    null, "" -> "Received"
    else -> status.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

/**
 * Jobs shown in POS Services: received / in progress / ready, plus
 * delivered-but-not-billed (web marks delivered at handover, often
 * before POS billing — hiding those made the list look empty while
 * jobs existed in repair_tickets). Server excludes already-billed.
 */
fun isOpenRepairJob(job: JSONObject): Boolean {
    val status = job.s("status")?.trim()?.lowercase()
        ?.replace('-', '_')?.replace(' ', '_')
    return status == null || status in listOf(
        "", "received", "in_progress", "ready", "delivered", "completed"
    )
}

/** Cart line for a repair job: qty 1, unit price = balance to collect. */
fun cartItemFromRepairJob(job: JSONObject): CartItem {
    val balance = repairBalance(job)
    return CartItem(
        productId = 0,
        variantId = null,
        productName = "Repair ${repairJobNo(job)} · ${repairDevice(job)}",
        variantName = null,
        sku = null,
        qty = 1.0,
        unitPrice = balance,
        isRepair = true,
        repairTicketId = repairJobId(job).takeIf { it > 0 },
        repairJobNo = repairJobNo(job),
        repairCustomerName = job.s("customer_name"),
        repairCustomerPhone = job.s("customer_phone"),
        repairDevice = repairDevice(job),
        repairProblem = job.s("problem_description") ?: job.s("problem"),
        repairStatus = job.s("status"),
        repairTotal = repairTotal(job),
        repairAdvancePaid = job.d("advance_paid"),
        repairBalance = balance
    )
}

/** Detail lines for invoice preview/print + WhatsApp. */
fun repairDetailLines(item: CartItem): List<String> = listOfNotNull(
    item.repairCustomerName?.let {
        "Customer: $it" + (item.repairCustomerPhone?.let { p -> " · $p" } ?: "")
    },
    item.repairProblem?.takeIf { it.isNotBlank() }?.let { "Problem: $it" },
    item.repairStatus?.let { "Status: ${repairStatusLabel(it)}" },
    if (item.repairAdvancePaid > 0) {
        "Advance paid: ${rs(item.repairAdvancePaid)}"
    } else null
)

/** Same, from a sale-detail / held-bill repair_items row. */
fun repairDetailLines(row: JSONObject): List<String> = listOfNotNull(
    row.s("customer_name")?.let {
        "Customer: $it" + (row.s("customer_phone")?.let { p -> " · $p" } ?: "")
    },
    (row.s("problem_description") ?: row.s("problem"))
        ?.takeIf { it.isNotBlank() }?.let { "Problem: $it" },
    row.s("status")?.let { "Status: ${repairStatusLabel(it)}" },
    if (row.d("advance_paid") > 0) "Advance paid: ${rs(row.d("advance_paid"))}" else null
)

fun repairLineName(row: JSONObject): String =
    "Repair ${repairJobNo(row)} · ${repairDevice(row)}"

/** Checkout/hold repair_items payload (API 2.10 contract). */
fun repairItemsJson(cart: List<CartItem>): JSONArray {
    val arr = JSONArray()
    cart.filter { it.isRepair && it.repairTicketId != null }.forEach { item ->
        arr.put(
            JSONObject()
                .put("repair_ticket_id", item.repairTicketId)
                .put("amount", item.unitPrice)
        )
    }
    return arr
}

/** Enriched repair rows kept locally so the success invoice shows job
 *  details even if the checkout response omits repair_items. */
fun repairItemsDetailJson(cart: List<CartItem>): JSONArray {
    val arr = JSONArray()
    cart.filter { it.isRepair }.forEach { item ->
        arr.put(
            JSONObject()
                .put("repair_ticket_id", item.repairTicketId ?: 0)
                .put("job_no", item.repairJobNo ?: "")
                .put("customer_name", item.repairCustomerName ?: "")
                .put("customer_phone", item.repairCustomerPhone ?: "")
                .put("device_brand", item.repairDevice ?: "")
                .put("problem_description", item.repairProblem ?: "")
                .put("status", item.repairStatus ?: "")
                .put("total", item.repairTotal)
                .put("advance_paid", item.repairAdvancePaid)
                .put("balance", item.repairBalance)
                .put("amount", item.unitPrice)
        )
    }
    return arr
}

/** One repair job card in POS Services. Tap = add balance to cart. */
@Composable
fun RepairJobCard(
    job: JSONObject,
    inCart: Boolean,
    onAdd: () -> Unit
) {
    val balance = repairBalance(job)
    AppCard(onClick = onAdd) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(32.dp).background(BlueLight, RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Build, contentDescription = null,
                        tint = Blue, modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    repairJobNo(job), fontWeight = FontWeight.ExtraBold,
                    color = Ink, fontSize = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val status = repairStatusLabel(job.s("status"))
                val (bg, fg) = when (status) {
                    "Ready" -> GreenLight to Green
                    "Delivered" -> AmberLight to Amber
                    "In Progress" -> AmberLight to Amber
                    else -> BlueLight to Blue
                }
                Badge(status, bg, fg)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                listOfNotNull(job.s("customer_name"), job.s("customer_phone"))
                    .joinToString("  •  ").ifBlank { "Customer" },
                color = Grey, fontSize = 12.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                repairDevice(job), fontWeight = FontWeight.SemiBold,
                color = Ink, fontSize = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            (job.s("problem_description") ?: job.s("problem"))
                ?.takeIf { it.isNotBlank() }?.let { problem ->
                    Text(
                        problem, color = Grey, fontSize = 12.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        lineHeight = 15.sp
                    )
                }
            job.s("warranty")?.takeIf { it.isNotBlank() }?.let {
                Text("Warranty: $it", color = Grey, fontSize = 11.sp, maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Total ${rs(repairTotal(job))}" +
                    if (job.d("advance_paid") > 0) {
                        "  •  Advance ${rs(job.d("advance_paid"))}"
                    } else "",
                color = Grey, fontSize = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Balance ${rs(balance)}",
                        fontWeight = FontWeight.ExtraBold,
                        color = if (balance > 0) Blue else Green,
                        fontSize = 15.sp, maxLines = 1, softWrap = false
                    )
                }
                when {
                    inCart -> Badge("In cart", GreenLight, Green)
                    balance <= 0 -> Badge("Paid", GreenLight, Green)
                    else -> Button(
                        onClick = onAdd,
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue),
                        contentPadding = androidx.compose.foundation.layout
                            .PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Icon(
                            Icons.Filled.Add, contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "Add", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            maxLines = 1, softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QuickCreateRepairDialog(
    onCreated: (JSONObject) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Create Service", fontWeight = FontWeight.Bold) },
        text = { QuickCreateRepairContent(onCreated, onDismiss) },
        confirmButton = {},
        dismissButton = {}
    )
}

/**
 * Quick-create repair job form (dialog content, also rendered directly
 * in screenshot tests). Creates the job, then the caller adds its
 * balance to the bill.
 */
@Composable
fun QuickCreateRepairContent(
    onCreated: (JSONObject) -> Unit,
    onDismiss: () -> Unit
) {
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var customerAddress by remember { mutableStateOf("") }
    var customerEmail by remember { mutableStateOf("") }
    var saveAsCustomer by remember { mutableStateOf(true) }
    var existingCustomerId by remember { mutableStateOf<Int?>(null) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var brand by remember { mutableStateOf("") }
    var identifier by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var advance by remember { mutableStateOf("") }
    var expectedDate by remember { mutableStateOf("") }
    var staff by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("ready") }
    var notes by remember { mutableStateOf("") }
    var warranty by remember { mutableStateOf("") }
    var itemRows by remember { mutableStateOf(listOf("" to "")) }
    var photoBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val svcContext = androidx.compose.ui.platform.LocalContext.current
    val photoLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            photoBitmap = try {
                svcContext.contentResolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it)
                }
            } catch (e: Exception) { null }
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val itemsTotal = itemRows.sumOf { parseAmount(it.second) }
    val effectiveCost = if (parseAmount(cost) > 0) parseAmount(cost) else itemsTotal
    val balance = (effectiveCost - parseAmount(advance)).coerceAtLeast(0.0)

    fun save() {
        when {
            customerName.isBlank() -> error = "Enter the customer name."
            customerPhone.isBlank() -> error = "Enter the customer phone number."
            problem.isBlank() -> error = "Enter the problem description."
            effectiveCost <= 0 -> error = "Enter service items with price, or the total cost."
            parseAmount(advance) < 0 -> error = "Advance cannot be below Rs. 0."
            parseAmount(advance) > effectiveCost ->
                error = "Advance cannot be more than the cost."
            else -> {
                saving = true
                error = null
                scope.launch {
                    try {
                        if (saveAsCustomer && existingCustomerId == null) {
                            try {
                                Api.postRoute("pos/quick-customer", JSONObject()
                                    .put("name", customerName.trim())
                                    .put("customer_name", customerName.trim())
                                    .put("phone", customerPhone.trim())
                                    .put("address", customerAddress.trim())
                                    .put("email", customerEmail.trim()))
                            } catch (e: Exception) { /* job still creates */ }
                        }
                        val body = JSONObject()
                            .put("customer_name", customerName.trim())
                            .put("customer_phone", customerPhone.trim())
                            .put("customer_address", customerAddress.trim())
                            .put("customer_email", customerEmail.trim())
                            .put("device_brand", brand.trim())
                            .put("device_model", model.trim())
                            .put("imei_serial", identifier.trim())
                            .put("imei", identifier.trim())
                            .put("problem_description", problem.trim())
                            .put("cost", effectiveCost)
                            .put("advance_paid", parseAmount(advance))
                            .put("expected_delivery_date", expectedDate.trim())
                            .put("staff", staff.trim())
                            .put("status", status)
                            .put("notes", notes.trim())
                            .put("warranty", warranty.trim())
                            .put("customer_id", existingCustomerId ?: JSONObject.NULL)
                            .put("device_vehicle", brand.trim())
                            .put("service_items", org.json.JSONArray().apply {
                                itemRows.filter { it.first.isNotBlank() || parseAmount(it.second) > 0 }
                                    .forEach { (n, pr) ->
                                        put(JSONObject().put("name", n.trim())
                                            .put("price", parseAmount(pr)))
                                    }
                            })
                        val resp = Api.postRoute("pos/repair-jobs", body)
                        val job = objOf(resp, "job", "repair_job", "ticket")
                        if (repairJobId(job) > 0 && photoBitmap != null) {
                            try {
                                Api.uploadImageRoute(
                                    "pos/repair-jobs/${repairJobId(job)}/photo",
                                    bitmapJpegBytes(photoBitmap!!), "service.jpg", "image/jpeg"
                                )
                            } catch (e: Exception) { /* job created; photo optional */ }
                        }
                        if (repairJobId(job) <= 0) {
                            error = "Job created, but the server did not return " +
                                "its ID. Find it in the Services list."
                        } else {
                            onCreated(job)
                        }
                    } catch (e: Exception) {
                        error = e.message ?: "Could not create the repair job."
                    } finally {
                        saving = false
                    }
                }
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Generic service (device / vehicle / any item). Creates the service job and adds its balance to this bill.",
            color = Grey, fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1.2f)) {
                FormField(
                    "Customer name *", customerName, { customerName = it },
                    modifier = Modifier.testTag("repair-customer")
                )
            }
            Box(Modifier.weight(1f)) {
                FormField(
                    "Phone *", customerPhone, { customerPhone = it },
                    keyboardType = KeyboardType.Phone,
                    modifier = Modifier.testTag("repair-phone")
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { showCustomerPicker = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (existingCustomerId != null) "Existing customer selected" else "Pick existing customer", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { FormField("Address (optional)", customerAddress, { customerAddress = it }) }
            Box(Modifier.weight(1f)) { FormField("Email (optional)", customerEmail, { customerEmail = it }, keyboardType = KeyboardType.Email) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = saveAsCustomer, onCheckedChange = { saveAsCustomer = it })
            Text("Save as customer", color = Ink, fontWeight = FontWeight.SemiBold)
        }
        if (showCustomerPicker) {
            CustomerPickerDialog(
                onPick = { id, name, phone, address, email ->
                    existingCustomerId = id
                    customerName = name
                    customerPhone = phone ?: ""
                    customerAddress = address ?: ""
                    customerEmail = email ?: ""
                    showCustomerPicker = false
                },
                onDismiss = { showCustomerPicker = false }
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                FormField(
                    "Item / Vehicle / Device", brand, { brand = it },
                    modifier = Modifier.testTag("repair-brand")
                )
            }
            Box(Modifier.weight(1f)) {
                FormField(
                    "Model / Details", model, { model = it },
                    modifier = Modifier.testTag("repair-model")
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        FormField(
            "IMEI / Serial / Vehicle Number", identifier, { identifier = it },
            modifier = Modifier.testTag("repair-identifier")
        )
        Spacer(Modifier.height(10.dp))
        FormField(
            "Service / Problem *", problem, { problem = it },
            modifier = Modifier.testTag("repair-problem")
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                AmountField(
                    "Cost (Rs.) *", cost, { cost = it },
                    modifier = Modifier.testTag("repair-cost")
                )
            }
            Box(Modifier.weight(1f)) {
                AmountField(
                    "Advance paid (Rs.)", advance, { advance = it },
                    modifier = Modifier.testTag("repair-advance")
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                FormField(
                    "Expected delivery (YYYY-MM-DD)", expectedDate,
                    { expectedDate = it },
                    modifier = Modifier.testTag("repair-expected-date")
                )
            }
            Box(Modifier.weight(1f)) {
                FormField(
                    "Staff / technician", staff, { staff = it },
                    modifier = Modifier.testTag("repair-staff")
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Status", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "received" to "Received",
                "in_progress" to "In Progress",
                "ready" to "Ready"
            ).forEach { (value, label) ->
                androidx.compose.material3.FilterChip(
                    selected = status == value,
                    onClick = { status = value },
                    label = { Text(label, maxLines = 1, softWrap = false) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Service Items + Price", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
        itemRows.forEachIndexed { idx, (n, pr) ->
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1.4f)) {
                    FormField("Item / Service", n, { v ->
                        itemRows = itemRows.toMutableList().also { it[idx] = v to pr }
                    })
                }
                Box(Modifier.weight(1f)) {
                    AmountField("Price (Rs.)", pr, { v ->
                        itemRows = itemRows.toMutableList().also { it[idx] = n to v }
                    })
                }
            }
        }
        OutlinedButton(
            onClick = { itemRows = itemRows + ("" to "") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("+ Add Item", fontWeight = FontWeight.Bold) }
        if (itemsTotal > 0) Text(
            "Items total: ${rs(itemsTotal)}", color = Blue,
            fontSize = 13.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        FormField("Warranty (e.g. 3 months)", warranty, { warranty = it })
        Spacer(Modifier.height(10.dp))
        Text("Photo", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp)
        ImagePickerRow(
            pickedBitmap = photoBitmap,
            existingImageUrl = null,
            removed = false,
            onGallery = {
                photoLauncher.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            },
            onCamera = {
                photoLauncher.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                    )
                )
            },
            onRemove = { photoBitmap = null }
        )
        Spacer(Modifier.height(10.dp))
        FormField(
            "Notes (optional)", notes, { notes = it },
            modifier = Modifier.testTag("repair-notes")
        )
        if (effectiveCost > 0) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Check, contentDescription = null,
                    tint = Green, modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    "Balance to bill: ${rs(balance)}",
                    color = Green, fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            MessageBanner(error, isError = true)
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            "Create job & add to bill",
            onClick = { save() },
            loading = saving
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text("Cancel")
            }
        }
    }
}
