@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView

/**
 * Barcode scanner as a small popup dialog (modal card with a compact camera
 * preview, close + torch buttons and a manual-entry fallback) instead of a
 * full-screen page. Returns a launch lambda; handles the CAMERA runtime
 * permission before opening. onResult receives the scanned code text.
 */
@Composable
fun rememberBarcodeScanner(
    onResult: (String) -> Unit,
    onError: (String) -> Unit = {}
): () -> Unit {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) show = true
        else onError("Camera permission is needed to scan barcodes. Allow it in phone Settings > Apps > Anysoft ERP.")
    }
    if (show) {
        BarcodeScannerDialog(
            onResult = { code ->
                show = false
                onResult(code)
            },
            onDismiss = { show = false }
        )
    }
    return remember {
        {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) show = true
            else permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }
}

@Composable
private fun BarcodeScannerDialog(onResult: (String) -> Unit, onDismiss: () -> Unit) {
    var torchOn by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf("") }
    var scannerView by remember { mutableStateOf<DecoratedBarcodeView?>(null) }
    var delivered by remember { mutableStateOf(false) }

    fun deliver(code: String) {
        val clean = code.trim()
        if (clean.isEmpty() || delivered) return
        delivered = true
        try {
            scannerView?.pause()
        } catch (e: Exception) {
            // view already gone
        }
        onResult(clean)
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                scannerView?.pause()
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(BlueLight),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = Blue, modifier = Modifier.size(21.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Scan barcode", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Ink)
                        Text("Point the camera at the code", color = Grey, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close scanner", tint = Grey)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(248.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            DecoratedBarcodeView(ctx).apply {
                                setStatusText("")
                                decodeContinuous(object : BarcodeCallback {
                                    override fun barcodeResult(result: BarcodeResult?) {
                                        result?.text?.let { deliver(it) }
                                    }

                                })
                                scannerView = this
                            }
                        },
                        update = { view ->
                            scannerView = view
                            try {
                                view.resume()
                            } catch (e: Exception) {
                                // camera busy; manual entry still works
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(248.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            torchOn = !torchOn
                            try {
                                if (torchOn) scannerView?.setTorchOn() else scannerView?.setTorchOff()
                            } catch (e: Exception) {
                                // device has no torch control
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(
                            if (torchOn) Icons.Filled.FlashlightOff else Icons.Filled.FlashlightOn,
                            contentDescription = null, modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (torchOn) "Torch off" else "Torch on", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Or type the code", color = Grey, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        FormField("Barcode / SKU / IMEI", manual, { manual = it })
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { deliver(manual) },
                        enabled = manual.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Blue),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text("Use", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
