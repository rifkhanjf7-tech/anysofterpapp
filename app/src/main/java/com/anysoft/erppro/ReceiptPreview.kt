@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * On-screen invoice preview: renders the exact same 32-char lines that
 * [Printer.buildReceiptBytes] sends to the 58mm printer, in a monospace
 * receipt-style card (double-size store name shown larger + bold).
 */
@Composable
fun ReceiptPreviewCard(receipt: Receipt, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        for (line in Printer.receiptLines(receipt)) {
            Text(
                text = if (line.centered) line.text.trim() else line.text.trimEnd(),
                fontFamily = FontFamily.Monospace,
                fontSize = if (line.big) 21.sp else 13.sp,
                lineHeight = if (line.big) 25.sp else 17.sp,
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

/** Preview dialog with a Print button that prints the same [Receipt]. */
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
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                ReceiptPreviewCard(receipt)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Preview matches the 58mm printed receipt.",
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
