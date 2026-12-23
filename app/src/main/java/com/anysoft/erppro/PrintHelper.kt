package com.anysoft.erppro

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/**
 * Returns a print lambda for a [Receipt]. Requests BLUETOOTH_CONNECT on
 * Android 12+ when needed, then prints. onStatus(message, isError) reports
 * the outcome; onBusyChanged toggles a printing indicator.
 */
@Composable
fun rememberPrintAction(
    onStatus: (String, Boolean) -> Unit,
    onBusyChanged: (Boolean) -> Unit = {}
): (Receipt) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Receipt?>(null) }

    fun doPrint(receipt: Receipt) {
        onBusyChanged(true)
        scope.launch {
            try {
                Printer.printReceipt(context, receipt)
                onStatus("Receipt sent to printer.", false)
            } catch (e: Exception) {
                onStatus(e.message ?: "Printing failed.", true)
            } finally {
                onBusyChanged(false)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val receipt = pending
        pending = null
        if (granted && receipt != null) {
            doPrint(receipt)
        } else if (!granted) {
            onStatus(
                "Bluetooth permission is needed to print. Allow it in phone Settings > Apps > Anysoft ERP > Permissions.",
                true
            )
        }
    }

    return remember {
        { receipt: Receipt ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !Printer.hasBluetoothPermission(context)
            ) {
                pending = receipt
                permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                doPrint(receipt)
            }
        }
    }
}
