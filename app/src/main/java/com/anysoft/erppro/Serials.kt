@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Status chip for a serial/IMEI unit (AVAILABLE / SOLD / RETURNED / ...). */
@Composable
fun SerialStatusBadge(status: String?) {
    if (status.isNullOrBlank()) return
    val (bg, fg) = when (status.uppercase()) {
        "AVAILABLE" -> GreenLight to Green
        "SOLD" -> BlueLight to Blue
        "RETURNED" -> AmberLight to Amber
        "DEFECTIVE", "IN_REPAIR" -> RedLight to Red
        else -> GreyLight to Grey
    }
    Badge(status.uppercase(), bg, fg)
}

/** Read-only serial list with status (product / purchase detail). */
@Composable
fun SerialListView(serials: List<JSONObject>, emptyText: String = "No serial / IMEI units") {
    if (serials.isEmpty()) {
        Text(emptyText, color = Grey, fontSize = 13.sp)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        serials.forEach { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Bg)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    s.s("imei_serial") ?: s.s("serial") ?: "-",
                    color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                SerialStatusBadge(s.s("status"))
            }
        }
    }
}

/**
 * Serial/IMEI entry list: scan (popup) or type each unit, count shown against
 * the stock/qty it should cover. [locked] serials (already SOLD/RETURNED on
 * the server) are shown with a lock and cannot be removed here.
 */
@Composable
fun SerialEntryList(
    serials: List<String>,
    expectedCount: Int,
    onChange: (List<String>) -> Unit,
    locked: Set<String> = emptySet(),
    label: String = "Serial / IMEI per unit"
) {
    var manual by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun addSerial(raw: String) {
        val clean = raw.trim()
        if (clean.isEmpty()) return
        // Accept a pasted comma / newline separated list too.
        val parts = clean.split(",", "\n", ";").map { it.trim() }.filter { it.isNotEmpty() }
        val current = serials.toMutableList()
        var added = 0
        var duplicate: String? = null
        parts.forEach { part ->
            if (current.any { it.equals(part, true) }) duplicate = part
            else {
                current.add(part)
                added++
            }
        }
        error = when {
            duplicate != null && added == 0 -> "Serial $duplicate is already in the list."
            duplicate != null -> "Serial $duplicate was already in the list (skipped)."
            else -> null
        }
        if (added > 0) onChange(current)
        manual = ""
    }

    val scanSerial = rememberBarcodeScanner(
        onResult = { addSerial(it) },
        onError = { error = it }
    )

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp, modifier = Modifier.weight(1f))
            val countColor = when {
                expectedCount <= 0 -> Grey
                serials.size == expectedCount -> Green
                serials.size > expectedCount -> Red
                else -> Amber
            }
            Badge("${serials.size} / $expectedCount units", GreyLight, countColor)
        }
        if (expectedCount > 0 && serials.size in 1 until expectedCount) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Add ${expectedCount - serials.size} more serial(s) to cover every unit (optional).",
                color = Amber, fontSize = 12.sp
            )
        }
        if (expectedCount > 0 && serials.size > expectedCount) {
            Spacer(Modifier.height(4.dp))
            Text(
                "More serials than quantity — remove ${serials.size - expectedCount} or increase the quantity.",
                color = Red, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
            )
        }
        if (serials.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                serials.forEachIndexed { idx, serial ->
                    val isLocked = locked.any { it.equals(serial, true) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isLocked) AmberLight else BlueLight)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${idx + 1}.  $serial",
                            color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (isLocked) {
                            Icon(Icons.Filled.Lock, contentDescription = "Locked serial", tint = Amber, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("sold/returned", color = Amber, fontSize = 11.sp)
                        } else {
                            IconButton(
                                onClick = { onChange(serials.filterIndexed { i, _ -> i != idx }) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove serial", tint = Red, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                FormField("Add serial / IMEI", manual, { manual = it }, placeholder = "Type or scan each unit")
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { scanSerial() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan serial", modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { addSerial(manual) },
                enabled = manual.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Add", fontWeight = FontWeight.Bold)
            }
        }
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error!!, color = Red, fontSize = 12.sp)
        }
    }
}

/**
 * POS serial picker: lists AVAILABLE units for a variant (checkboxes, max =
 * cart qty) and can scan a unit's IMEI to tick it. Returns picked ids + texts.
 */
@Composable
fun SerialPickerDialog(
    variantId: Int,
    productName: String,
    maxPick: Int,
    initialIds: List<Int>,
    initialSerials: List<String>,
    onPick: (List<Int>, List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedIds by remember { mutableStateOf(initialIds.toSet()) }
    var selectedTexts by remember { mutableStateOf(initialSerials.toSet()) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        error = null
        try {
            val data = objOf(Api.getRoute("variants/$variantId/serials&status=AVAILABLE"))
            rows = data.arr("serials")
            // Keep previously picked units visible/selected even if the
            // server list changed; texts ride along as extra rows.
            val known = rows.mapNotNull { it.s("imei_serial") ?: it.s("serial") }.toSet()
            val extras = initialSerials.filter { it !in known }
            if (extras.isNotEmpty()) {
                rows = rows + extras.map { text ->
                    JSONObject()
                        .put("id", initialIds.getOrNull(initialSerials.indexOf(text)) ?: 0)
                        .put("imei_serial", text)
                        .put("status", "AVAILABLE")
                }
            }
        } catch (e: Exception) {
            error = e.message ?: "Could not load serials for this item."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(variantId) { load() }

    fun toggle(row: JSONObject) {
        val id = row.i("id")
        val text = row.s("imei_serial") ?: row.s("serial") ?: return
        val isSelected = text in selectedTexts || (id > 0 && id in selectedIds)
        if (isSelected) {
            selectedTexts = selectedTexts - text
            if (id > 0) selectedIds = selectedIds - id
        } else {
            if (selectedTexts.size >= maxPick) {
                error = "Only $maxPick unit(s) in the cart — increase quantity to pick more serials."
                return
            }
            error = null
            selectedTexts = selectedTexts + text
            if (id > 0) selectedIds = selectedIds + id
        }
    }

    val scanSerial = rememberBarcodeScanner(
        onResult = { code ->
            val row = rows.firstOrNull {
                (it.s("imei_serial") ?: it.s("serial"))?.equals(code.trim(), true) == true
            }
            if (row == null) {
                error = "Serial $code is not an available unit of this item."
            } else {
                toggle(row)
            }
        },
        onError = { error = it }
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Select serial / IMEI", fontWeight = FontWeight.Bold)
                Text(
                    "$productName  •  ${selectedTexts.size} of $maxPick picked",
                    color = Grey, fontSize = 13.sp
                )
            }
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { scanSerial() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan unit IMEI", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                when {
                    loading -> Row(
                        Modifier.fillMaxWidth().padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = Blue, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Loading available units...", color = Grey)
                    }
                    rows.isEmpty() -> EmptyBox(
                        "No serial / IMEI units are registered for this item. " +
                            "The sale can still continue without picking one."
                    )
                    else -> LazyColumn(
                        Modifier.fillMaxWidth().heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(rows.size) { idx ->
                            val row = rows[idx]
                            val text = row.s("imei_serial") ?: row.s("serial") ?: "-"
                            val id = row.i("id")
                            val isSelected = text in selectedTexts || (id > 0 && id in selectedIds)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) GreenLight else Bg)
                                    .clickable { toggle(row) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { toggle(row) },
                                    colors = CheckboxDefaults.colors(checkedColor = Green)
                                )
                                Text(
                                    text, color = Ink, fontWeight = FontWeight.Medium, fontSize = 14.sp,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                                if (isSelected) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Green, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    MessageBanner(error, isError = true)
                }
                if (selectedTexts.isNotEmpty() && selectedTexts.size < maxPick) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Remaining units will be taken from available stock automatically.",
                        color = Grey, fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                // Return ids/texts in the order of the server list.
                val orderedTexts = rows.mapNotNull { it.s("imei_serial") ?: it.s("serial") }
                    .filter { it in selectedTexts }
                val orderedIds = rows.filter {
                    (it.s("imei_serial") ?: it.s("serial")) in selectedTexts && it.i("id") > 0
                }.map { it.i("id") }
                onPick(orderedIds, orderedTexts.ifEmpty { selectedTexts.toList() })
            }) { Text("Use selected (${selectedTexts.size})") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
