@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Paper choices for the invoice preview/print. */
val invoicePaperSizes = listOf("58mm", "80mm", "A4")

/** Chars per line per paper: 58mm thermal 32, 80mm thermal 48, A4 page 60. */
fun paperChars(paper: String): Int = when (paper) {
    "58mm" -> 32
    "A4" -> 60
    else -> 48
}


/**
 * On-screen invoice preview (v4.7):
 *  - 58mm / 80mm: compact black & white thermal receipt exactly as
 *    printed (Printer.receiptLines), paper-saving, like web ERP.
 *  - A4: colourful invoice like web — the same premium design as the
 *    WhatsApp/PDF invoice (navy gradient header, item table, QR).
 * No placeholder text: no logo -> logo space stays empty.
 */
@Composable
fun ReceiptPreviewCard(
    receipt: Receipt,
    modifier: Modifier = Modifier,
    showPaperButtons: Boolean = true,
    logoOverride: Bitmap? = null,
    paperOverride: String? = null
) {
    var paper by remember(receipt.invoiceNo, paperOverride) {
        mutableStateOf(
            paperOverride ?: Prefs.invoicePaper?.takeIf { it in invoicePaperSizes }
                ?: receipt.settings.paperSize.takeIf { it in invoicePaperSizes }
                ?: "80mm"
        )
    }
    var logo by remember(receipt.logoUrl) { mutableStateOf(logoOverride) }
    LaunchedEffect(receipt.logoUrl) {
        if (logoOverride == null) {
            logo = withContext(Dispatchers.IO) { loadPreviewLogo(receipt.logoUrl) }
        }
    }

    Column(modifier.fillMaxWidth()) {
        if (showPaperButtons) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                invoicePaperSizes.forEach { size ->
                    FilterChip(
                        selected = paper == size,
                        onClick = {
                            paper = size
                            Prefs.invoicePaper = size
                        },
                        label = { Text(size, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (paper == "A4") {
            // Colourful A4 like web: premium invoice design bitmap.
            val a4 = remember(receipt, logo) {
                renderInvoiceBitmap(invoiceDocFromReceipt(receipt), logo)
            }
            Image(
                bitmap = a4.asImageBitmap(),
                contentDescription = "A4 invoice",
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, Color(0xFFE3E8F0), RoundedCornerShape(6.dp)),
                contentScale = ContentScale.FillWidth
            )
        } else {
            ThermalPreview(receipt, paper, logo)
        }
    }
}

/**
 * v4.7 thermal preview = print: renders the exact [Printer.receiptLines]
 * (compact black & white, paper-saving) in monospace, with the small
 * logo / QR in place. No colour bands — thermal paper is B/W.
 */
@Composable
private fun ThermalPreview(receipt: Receipt, paper: String, logo: Bitmap?) {
    val narrow = paper == "58mm"
    val lines = remember(receipt, paper) {
        Printer.receiptLines(
            receipt.copy(settings = receipt.settings.copy(paperSize = paper))
        )
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFD6DCE6), RoundedCornerShape(4.dp))
            .padding(horizontal = if (narrow) 10.dp else 8.dp, vertical = 8.dp)
    ) {
        // Auto-fit monospace so 32/48 chars never clip on narrow phones.
        val chars = if (narrow) 32 else 48
        val monoSize = (maxWidth.value / chars / 0.64f).coerceIn(8f, 13f)
        Column {
        lines.forEach { line ->
            when {
                line.isLogo -> {
                    if (logo != null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = logo.asImageBitmap(),
                                contentDescription = "Store logo",
                                modifier = Modifier
                                    .height(if (narrow) 34.dp else 40.dp)
                                    .width(if (narrow) 120.dp else 150.dp),
                                contentScale = ContentScale.Fit,
                                colorFilter = androidx.compose.ui.graphics.ColorFilter
                                    .colorMatrix(
                                        androidx.compose.ui.graphics.ColorMatrix()
                                            .apply { setToSaturation(0f) }
                                    )
                            )
                        }
                    }
                }
                line.qrText != null -> {
                    val qr = remember(line.qrText) { qrBitmap(line.qrText, 240) }
                    if (qr != null) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Image(
                                bitmap = qr.asImageBitmap(),
                                contentDescription = "Invoice QR code",
                                modifier = Modifier.size(if (narrow) 84.dp else 96.dp)
                            )
                        }
                    }
                }
                else -> Text(
                    line.text.ifBlank { " " },
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontWeight = if (line.bold) FontWeight.Bold else FontWeight.Normal,
                    fontSize = monoSize.sp,
                    lineHeight = (monoSize * 1.18f).sp,
                    color = Color.Black,
                    softWrap = false,
                    maxLines = 1
                )
            }
        }
        }
    }
}

private fun loadPreviewLogo(raw: String?): Bitmap? {
    val value = raw?.takeIf { it.isNotBlank() } ?: return null
    val url = when {
        value.startsWith("http://") || value.startsWith("https://") -> value
        value.startsWith("/") -> Prefs.server.trimEnd('/') + value
        else -> Prefs.server.trimEnd('/') + "/" + value.trimStart('/')
    }
    return try {
        Api.client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
            val bytes = resp.body?.bytes()
            if (resp.isSuccessful && bytes != null) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else null
        }
    } catch (e: Exception) {
        null
    }
}

/** Preview dialog with paper buttons + Print + Export PDF (same [Receipt]). */
@Composable
fun ReceiptPreviewDialog(
    receipt: Receipt,
    printing: Boolean,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invoice preview", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                ReceiptPreviewCard(receipt)
                Spacer(Modifier.height(10.dp))
                PdfExportButton { invoiceDocFromReceipt(receipt) }
                Spacer(Modifier.height(6.dp))
                Text(
                    "58mm / 80mm preview is exactly what thermal prints " +
                        "(compact black & white, paper saving). A4 is the " +
                        "colourful invoice like web. Your choice is remembered.",
                    color = Grey, fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            Button(onClick = onPrint, enabled = !printing) {
                if (printing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (printing) "Printing..." else "Print")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
