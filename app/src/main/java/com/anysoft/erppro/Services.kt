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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * POS services (API 2.8): catalogue services picked from the POS
 * Services grid, quick-added on the same page, and billed as
 * service_items[] (no stock). Each service credits an income account;
 * the default is "Service Income" (created server-side when the user
 * may manage the chart of accounts).
 */

/** One service card in the POS Services grid. Tap = add to cart. */
@Composable
fun ServiceGridCard(
    service: JSONObject,
    inCartQty: Double,
    onAdd: () -> Unit,
    onEdit: () -> Unit
) {
    AppCard(modifier = Modifier.height(132.dp), onClick = onAdd) {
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
                    "Service" + if (inCartQty > 0) " · Cart ${qty(inCartQty)}" else "",
                    color = Blue, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Filled.Edit, contentDescription = "Edit service",
                        tint = Grey, modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                service.s("name") ?: "-",
                fontWeight = FontWeight.SemiBold, color = Ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                fontSize = 13.sp, lineHeight = 16.sp,
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp)
            )
            service.s("description")?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    desc, color = Grey, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    rs(service.d("price")), fontWeight = FontWeight.ExtraBold,
                    color = Blue, fontSize = 15.sp, maxLines = 1, softWrap = false,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    Modifier.size(26.dp).background(Blue, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Add, contentDescription = "Add service",
                        tint = Color.White, modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun QuickAddServiceDialog(
    existing: JSONObject?,
    onSaved: (JSONObject, Boolean) -> Unit,
    onDeleted: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (existing == null) "Quick Add Service" else "Edit Service",
                fontWeight = FontWeight.Bold
            )
        },
        text = { QuickAddServiceContent(existing, onSaved, onDeleted, onDismiss) },
        confirmButton = {},
        dismissButton = {}
    )
}

/**
 * Quick-add / edit service form, split out so screenshot tests can
 * render it without the AlertDialog window.
 * onSaved(service, addToCart): create mode adds the new service to the
 * cart; edit mode just refreshes the grid.
 */
@Composable
fun QuickAddServiceContent(
    existing: JSONObject?,
    onSaved: (JSONObject, Boolean) -> Unit,
    onDeleted: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(existing?.s("name") ?: "") }
    var price by remember {
        mutableStateOf(existing?.let { fmtInput(it.d("price")) } ?: "")
    }
    var description by remember { mutableStateOf(existing?.s("description") ?: "") }
    var isActive by remember { mutableStateOf(existing?.b("is_active") ?: true) }
    var accounts by remember { mutableStateOf<List<Pair<Int, String>>>(emptyList()) }
    var accountId by remember {
        mutableStateOf(existing?.i("income_account_id")?.takeIf { it > 0 })
    }
    var showNewAccount by remember { mutableStateOf(false) }
    var newAccountName by remember { mutableStateOf("") }
    var newAccountCode by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Creating an income account needs manage_coa (admin passes hasPerm).
    val canCreateAccount = hasPerm("manage_coa")

    LaunchedEffect(Unit) {
        accounts = try {
            jsonListOf(Api.getRoute("pos/income-accounts")).mapNotNull { a ->
                val id = a.i("id")
                if (id <= 0) null
                else id to listOfNotNull(
                    a.s("account_code"),
                    a.s("account_name") ?: a.s("name")
                ).joinToString(" · ")
            }
        } catch (e: Exception) {
            emptyList() // older server: default account only
        }
    }

    fun save() {
        if (name.isBlank()) {
            error = "Enter the service name."
            return
        }
        if (price.isBlank()) {
            error = "Enter the service price."
            return
        }
        if (parseAmount(price) < 0) {
            error = "Service price cannot be below Rs. 0."
            return
        }
        if (showNewAccount && newAccountName.isBlank()) {
            error = "Enter the new income account name, or turn that option off."
            return
        }
        saving = true
        error = null
        scope.launch {
            try {
                val body = JSONObject()
                    .put("name", name.trim())
                    .put("price", parseAmount(price))
                    .put("description", description.trim())
                    .put("is_active", isActive)
                if (showNewAccount && newAccountName.isNotBlank()) {
                    body.put(
                        "new_income_account", JSONObject()
                            .put("name", newAccountName.trim())
                            .put("code", newAccountCode.trim())
                    )
                } else if (accountId != null) {
                    body.put("income_account_id", accountId)
                } else if (existing != null) {
                    body.put("income_account_id", JSONObject.NULL)
                }
                val saved = if (existing == null) {
                    Api.postRoute("pos/services/quick", body)
                } else {
                    Api.putRoute("pos/services/${existing.i("id")}", body)
                }
                val service = objOf(saved, "service")
                if (service.i("id") <= 0) {
                    error = "Service saved, but the server did not return its ID. " +
                        "Pick it from the Services grid."
                    return@launch
                }
                onSaved(service, existing == null)
            } catch (e: Exception) {
                error = e.message ?: "Could not save the service."
            } finally {
                saving = false
            }
        }
    }

    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = "Delete service?",
            message = "Delete \"${existing.s("name") ?: "this service"}\"? " +
                "A service that was already sold is deactivated instead, " +
                "so old invoices keep their history.",
            confirmLabel = "Delete",
            busy = saving,
            onConfirm = {
                saving = true
                scope.launch {
                    try {
                        val resp = objOf(
                            Api.deleteRoute("pos/services/${existing.i("id")}")
                        )
                        onDeleted(
                            if (resp.b("deactivated")) {
                                "Service deactivated (already sold before)"
                            } else {
                                "Service deleted"
                            }
                        )
                    } catch (e: Exception) {
                        error = e.message ?: "Could not delete the service."
                        confirmDelete = false
                    } finally {
                        saving = false
                    }
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }

    Column(
        Modifier.fillMaxWidth().heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            if (existing == null) {
                "Creates the service and adds it to this cart."
            } else {
                "Changes apply to the Services grid. Cart lines already " +
                    "added keep their price."
            },
            color = Grey, fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        FormField(
            "Service name *", name, { name = it },
            modifier = Modifier.testTag("service-name")
        )
        Spacer(Modifier.height(10.dp))
        AmountField(
            "Price (Rs.) *", price, { price = it },
            modifier = Modifier.testTag("service-price")
        )
        Spacer(Modifier.height(10.dp))
        FormField(
            "Description (optional)", description, { description = it },
            modifier = Modifier.testTag("service-description")
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Income account", color = Grey, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        if (accounts.isNotEmpty() && !showNewAccount) {
            IdDropdown(
                "Income account", accounts, accountId,
                onSelect = { accountId = it },
                allowNone = true, noneLabel = "Service Income (default)"
            )
        } else if (!showNewAccount) {
            Text(
                "Service Income (default)", color = Ink, fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (canCreateAccount) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Create new income account",
                        fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 14.sp
                    )
                    Text(
                        "For example: Repair Income",
                        color = Grey, fontSize = 12.sp
                    )
                }
                Switch(checked = showNewAccount, onCheckedChange = { showNewAccount = it })
            }
            if (showNewAccount) {
                Spacer(Modifier.height(8.dp))
                FormField(
                    "New account name *", newAccountName, { newAccountName = it },
                    modifier = Modifier.testTag("service-new-account-name")
                )
                Spacer(Modifier.height(10.dp))
                FormField(
                    "Account code (optional)", newAccountCode,
                    { newAccountCode = it },
                    modifier = Modifier.testTag("service-new-account-code")
                )
            }
        }
        if (existing != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Active", fontWeight = FontWeight.SemiBold,
                        color = Ink, fontSize = 14.sp
                    )
                    Text(
                        "Inactive services hide from the POS grid",
                        color = Grey, fontSize = 12.sp
                    )
                }
                Switch(checked = isActive, onCheckedChange = { isActive = it })
            }
        }
        if (error != null) {
            Spacer(Modifier.height(10.dp))
            MessageBanner(error, isError = true)
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton(
            if (existing == null) "Save service & add to cart" else "Save service",
            onClick = { save() },
            loading = saving
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (existing != null) {
                TextButton(onClick = { confirmDelete = true }, enabled = !saving) {
                    Icon(
                        Icons.Filled.Delete, contentDescription = null,
                        tint = Red, modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Delete", color = Red, fontWeight = FontWeight.Bold)
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text("Cancel")
            }
        }
    }
}
