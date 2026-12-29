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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Paper choices for the invoice preview/print. */
val invoicePaperSizes = listOf("58mm", "80mm", "A4")

/** Chars per line per paper: 58mm thermal 32, 80mm thermal 48, A4 page 64. */
fun paperChars(paper: String): Int = when (paper) {
    "58mm" -> 32
    "A4" -> 64
    else -> 48
}

/**
 * On-screen invoice preview (v3.9): paper-size buttons 58mm / 80mm / A4
 * switch the layout; the choice is remembered and otherwise follows the
 * Invoice Settings default. No placeholder text anywhere: with no logo
 * the logo space stays empty, with a logo the real logo shows; the QR is
 * a real auto-generated QR; PAID/BALANCE is a proper stamp badge.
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
    val shown = remember(receipt, paper) {
        receipt.copy(settings = receipt.settings.copy(paperSize = paper))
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
        val chars = paperChars(paper)
        val isA4 = paper == "A4"
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (isA4) 4.dp else 8.dp))
                .background(Color.White)
                .border(1.dp, Color(0xFFE3E8F0), RoundedCornerShape(if (isA4) 4.dp else 8.dp))
                .padding(
                    horizontal = if (isA4) 22.dp else 14.dp,
                    vertical = if (isA4) 26.dp else 16.dp
                )
        ) {
            val baseSize = when (paper) {
                "58mm" -> 13.sp
                "A4" -> 7.5.sp
                else -> 10.sp
            }
            for (line in Printer.receiptLines(shown, widthOverride = chars)) {
                when {
                    line.isLogo -> {
                        // No logo -> the space stays empty, no placeholder.
                        logo?.let { bmp ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Store logo",
                                    modifier = Modifier
                                        .height(if (isA4) 72.dp else 56.dp)
                                        .width(if (isA4) 220.dp else 180.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                    line.qrText != null -> {
                        // Real auto-generated QR (invoice no + store + total).
                        val qr = remember(line.qrText) { qrBitmap(line.qrText, 320) }
                        qr?.let { bmp ->
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Invoice QR code",
                                    modifier = Modifier.size(if (isA4) 150.dp else 132.dp)
                                )
                            }
                        }
                    }
                    line.text.contains("[ PAID") || line.text.contains("[ BALANCE") -> {
                        val paid = line.text.contains("PAID")
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                if (paid) "PAID IN FULL" else "BALANCE DUE",
                                color = if (paid) Color(0xFF168C4A) else Color(0xFFD93025),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp,
                                letterSpacing = 2.sp,
                                modifier = Modifier
                                    .border(
                                        2.dp,
                                        if (paid) Color(0xFF168C4A) else Color(0xFFD93025),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(horizontal = 18.dp, vertical = 7.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    else -> Text(
                        text = if (line.centered) line.text.trim() else line.text.trimEnd(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = if (line.big) baseSize * 1.6f else baseSize,
                        lineHeight = if (line.big) baseSize * 1.9f else baseSize * 1.3f,
                        fontWeight = if (line.bold) FontWeight.Bold else FontWeight.Normal,
                        color = Color(0xFF111111),
                        textAlign = if (line.centered) TextAlign.Center else TextAlign.Start,
                        softWrap = false,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth()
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

/** Preview dialog with paper buttons + Print (same [Receipt]). */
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
                Spacer(Modifier.height(6.dp))
                Text(
                    "Choose 58mm, 80mm or A4 above. Your choice is remembered; " +
                        "the Invoice Settings paper size is the default.",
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
