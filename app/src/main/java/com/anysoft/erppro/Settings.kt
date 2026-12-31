@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onChangeServer: () -> Unit, onLogout: () -> Unit) {
    val context = LocalContext.current
    val user = Prefs.user()
    var devices by remember { mutableStateOf<List<PairedPrinter>>(emptyList()) }
    var selectedAddress by remember { mutableStateOf(Prefs.printerAddress) }
    var selectedName by remember { mutableStateOf(Prefs.printerName) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    var printing by remember { mutableStateOf(false) }
    var storeWebsite by remember { mutableStateOf(Prefs.storeWebsite) }
    val scope = rememberCoroutineScope()

    fun refreshDevices() {
        devices = Printer.pairedDevices(context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            refreshDevices()
        } else {
            message = "Bluetooth permission is needed to see paired printers. Allow it in phone Settings > Apps > Anysoft ERP > Permissions."
            messageIsError = true
        }
    }

    fun ensurePermissionAndRefresh() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !Printer.hasBluetoothPermission(context)
        ) {
            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            refreshDevices()
        }
    }

    LaunchedEffect(Unit) { ensurePermissionAndRefresh() }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        if (message != null) {
            item { MessageBanner(message, messageIsError) }
        }
        item { SectionTitle("Store / Website URL") }
        item {
            AppCard {
                Column {
                    Text(
                        "WhatsApp product share link base. Example: store.anysoft.lk or erp.anysoft.lk/mobileworld",
                        color = Grey, fontSize = 13.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = storeWebsite,
                        onValueChange = { storeWebsite = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Store / Website URL") },
                        placeholder = { Text("store.anysoft.lk") },
                        singleLine = true,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            Prefs.storeWebsite = storeWebsite
                            storeWebsite = Prefs.storeWebsite
                            message = "Store website saved: ${Prefs.storeWebsite}"
                            messageIsError = false
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue)
                    ) { Text("Save website URL", fontWeight = FontWeight.Bold) }
                }
            }
        }
        item { SectionTitle("Thermal printer (58mm)") }
        item {
            AppCard {
                Column {
                    if (selectedAddress != null) {
                        KeyValue("Selected printer", selectedName ?: selectedAddress!!, Blue, bold = true)
                        KeyValue("Address", selectedAddress!!)
                    } else {
                        Text(
                            "No printer selected yet. Pair your printer (e.g. PT-210) in phone Bluetooth settings first, then pick it below.",
                            color = Grey, fontSize = 13.sp
                        )
                    }
                    if (!Printer.isBluetoothOn(context)) {
                        Spacer(Modifier.height(8.dp))
                        MessageBanner("Bluetooth is off. Turn it on to print.", isError = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { ensurePermissionAndRefresh() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Refresh list", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                if (selectedAddress == null) {
                                    message = "Select a printer first."
                                    messageIsError = true
                                    return@Button
                                }
                                printing = true
                                message = null
                                scope.launch {
                                    try {
                                        Printer.printTest(context)
                                        message = "Test print sent."
                                        messageIsError = false
                                    } catch (e: Exception) {
                                        message = e.message ?: "Test print failed."
                                        messageIsError = true
                                    } finally {
                                        printing = false
                                    }
                                }
                            },
                            enabled = !printing,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Blue)
                        ) {
                            if (printing) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                                Text("Printing...")
                            } else {
                                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Test print", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Paired Bluetooth devices") }
        if (devices.isEmpty()) {
            item {
                AppCard {
                    EmptyBox("No paired devices found. Pair the printer in phone Bluetooth settings, then tap Refresh list.")
                }
            }
        } else {
            items(devices.size) { idx ->
                val device = devices[idx]
                val isSelected = device.address == selectedAddress
                AppCard(onClick = {
                    Prefs.printerAddress = device.address
                    Prefs.printerName = device.name
                    selectedAddress = device.address
                    selectedName = device.name
                    message = "Printer saved: ${device.name}"
                    messageIsError = false
                }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Print, contentDescription = null, tint = Blue)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(device.name, fontWeight = FontWeight.SemiBold, color = Ink)
                            Text(device.address, color = Grey, fontSize = 12.sp)
                        }
                        if (isSelected) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = Green)
                        }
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
                    user?.s("store_name")?.let { KeyValue("Store", it) }
                    KeyValue("App version", "3.8")
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                var showUpdateLog by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { showUpdateLog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Update Log  ·  v$ERP_VERSION", fontWeight = FontWeight.Bold) }
                if (showUpdateLog) UpdateLogDialog(onDismiss = { showUpdateLog = false })
                OutlinedButton(
                    onClick = onChangeServer,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Change server", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = onLogout,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Red)
                ) { Text("Logout", fontWeight = FontWeight.Bold) }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
