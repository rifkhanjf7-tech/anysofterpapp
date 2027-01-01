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
import androidx.compose.ui.graphics.Brush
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

private val Navy = Color(0xFF062A6E)
private val Gold = Color(0xFFF5A623)
private val LightBlue = Color(0xFFEEF4FC)

/**
 * On-screen invoice preview (v4.6 beautified):
 *  - 58mm / 80mm: neat structured receipt — navy/gold header band,
 *    invoice pill, item rows, totals card, navy grand-total band,
 *    real QR, PAID/BALANCE stamp. (Thermal print itself stays B/W.)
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

@Composable
private fun ThermalPreview(receipt: Receipt, paper: String, logo: Bitmap?) {
    val narrow = paper == "58mm"
    val pad = if (narrow) 14.dp else 18.dp
    val nameSize = if (narrow) 17.sp else 20.sp
    val bodySize = if (narrow) 12.sp else 13.sp
    val smallSize = if (narrow) 11.sp else 12.sp
    val cfg = receipt.settings

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White)
            .border(1.dp, Color(0xFFE3E8F0), RoundedCornerShape(10.dp))
    ) {
        // Header band
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(Navy, Blue)))
                .padding(horizontal = pad, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (cfg.showLogo) {
                    logo?.let { bmp ->
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Store logo",
                                modifier = Modifier
                                    .height(if (narrow) 40.dp else 48.dp)
                                    .width(if (narrow) 140.dp else 170.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Text(
                    receipt.storeName.uppercase(),
                    color = Color.White, fontWeight = FontWeight.ExtraBold,
                    fontSize = nameSize, textAlign = TextAlign.Center
                )
                receipt.storeTagline?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Gold, fontWeight = FontWeight.Bold,
                        fontSize = smallSize, textAlign = TextAlign.Center)
                }
                val contact = listOfNotNull(
                    receipt.storeAddress?.takeIf { cfg.showAddress && it.isNotBlank() },
                    receipt.storePhone?.takeIf { cfg.showPhone && it.isNotBlank() },
                    receipt.storeEmail?.takeIf { cfg.showEmail && it.isNotBlank() }
                ).joinToString("  •  ")
                if (contact.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(contact, color = Color(0xFFCFE2FC), fontSize = smallSize,
                        textAlign = TextAlign.Center)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(Gold))

        Column(Modifier.padding(horizontal = pad, vertical = 12.dp)) {
            // Invoice pill
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "INVOICE  ${receipt.invoiceNo}",
                    color = Navy, fontWeight = FontWeight.ExtraBold, fontSize = bodySize,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(BlueLight)
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            MetaRow("Date", receipt.dateText, bodySize)
            receipt.customerName?.takeIf { it.isNotBlank() }?.let {
                MetaRow("Customer", it, bodySize)
            }
            receipt.customerPhone?.takeIf { it.isNotBlank() }?.let {
                MetaRow("Phone", it, bodySize)
            }
            receipt.salesman?.takeIf { it.isNotBlank() }?.let {
                MetaRow("Salesman", it, bodySize)
            }

            Spacer(Modifier.height(8.dp))
            DashedDivider()
            Spacer(Modifier.height(8.dp))

            // Items
            receipt.items.forEach { item ->
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(item.displayName, fontWeight = FontWeight.Bold,
                            fontSize = bodySize, color = Ink)
                        val detail = listOfNotNull(
                            item.serial?.let { "S/N: $it" }, item.batchText,
                            item.warranty?.let { "Warranty: $it" }
                        ).joinToString("  •  ")
                        if (detail.isNotBlank()) {
                            Text(detail, color = Grey, fontSize = smallSize)
                        }
                        item.detailLines.forEach {
                            Text(it, color = Grey, fontSize = smallSize)
                        }
                        Text(
                            "${qtyText(item.qty)} x ${rs(item.unitPrice)}",
                            color = Grey, fontSize = smallSize
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(rs(item.total), fontWeight = FontWeight.Bold,
                        fontSize = bodySize, color = Ink)
                }
                Spacer(Modifier.height(8.dp))
            }

            DashedDivider()
            Spacer(Modifier.height(10.dp))

            // Totals card
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(LightBlue)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                receipt.subtotal?.takeIf { it > 0 }?.let {
                    TotalRow("Subtotal", rs(it), bodySize, Ink)
                }
                if (receipt.discount > 0) {
                    TotalRow("Discount", "-${rs(receipt.discount)}", bodySize, Red)
                }
                if (receipt.tax > 0) {
                    TotalRow("Tax", "+${rs(receipt.tax)}", bodySize, Ink)
                }
                receipt.extraCharges.forEach { ec ->
                    TotalRow(ec.description, "+${rs(ec.amount)}", bodySize, Ink)
                }
            }
            Spacer(Modifier.height(10.dp))

            // Grand total band
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.horizontalGradient(listOf(Navy, Blue)))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("GRAND TOTAL", color = Color(0xFFCFE2FC),
                    fontWeight = FontWeight.Bold, fontSize = bodySize)
                Text(rs(receipt.total), color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (narrow) 18.sp else 20.sp)
            }
            Spacer(Modifier.height(8.dp))
            if (receipt.payments.isNotEmpty()) {
                receipt.payments.forEach { pay ->
                    TotalRow(pay.label.trimEnd(':'), rs(pay.amount), bodySize, Green)
                }
            } else {
                TotalRow("Paid", rs(receipt.paid), bodySize, Green)
            }
            if (receipt.due > 0) {
                TotalRow("Balance Due", rs(receipt.due), bodySize, Red, bold = true)
            }
            if (receipt.change > 0) {
                TotalRow("Change", rs(receipt.change), bodySize, Ink)
            }

            if (cfg.showQr) {
                val qrText = "${receipt.invoiceNo} | ${receipt.storeName} | ${rs(receipt.total)}"
                val qr = remember(qrText) { qrBitmap(qrText, 320) }
                qr?.let { bmp ->
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Invoice QR code",
                            modifier = Modifier.size(if (narrow) 110.dp else 130.dp)
                        )
                    }
                }
            }
            if (cfg.showPaidStamp) {
                val paid = receipt.due <= 0
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        if (paid) "PAID IN FULL" else "BALANCE DUE",
                        color = if (paid) Green else Red,
                        fontWeight = FontWeight.ExtraBold, fontSize = 15.sp,
                        letterSpacing = 2.sp,
                        modifier = Modifier
                            .border(2.dp, if (paid) Green else Red, RoundedCornerShape(8.dp))
                            .padding(horizontal = 18.dp, vertical = 7.dp)
                    )
                }
            }
            val footer = cfg.footer.takeIf { it.isNotBlank() } ?: receipt.footerMsg
            if (footer.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(footer, color = Grey, fontSize = smallSize,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(Gold))
    }
}

@Composable
private fun MetaRow(label: String, value: String, size: androidx.compose.ui.unit.TextUnit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, color = Grey, fontSize = size, modifier = Modifier.width(86.dp))
        Text(value, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = size)
    }
}

@Composable
private fun TotalRow(
    label: String, value: String, size: androidx.compose.ui.unit.TextUnit,
    color: Color, bold: Boolean = false
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = if (bold) color else Grey, fontSize = size,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, color = color, fontSize = size,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold)
    }
}

@Composable
private fun DashedDivider() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(28) {
            Box(Modifier.size(width = 6.dp, height = 1.5.dp).background(Color(0xFFC7D3E6)))
        }
    }
}

private fun qtyText(qty: Double): String =
    if (qty == qty.toLong().toDouble()) qty.toLong().toString() else qty.toString()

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
                    "Choose 58mm, 80mm or A4 above. A4 is the colourful " +
                        "invoice like web. Your choice is remembered.",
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
