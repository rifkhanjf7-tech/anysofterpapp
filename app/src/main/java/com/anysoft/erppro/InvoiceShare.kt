@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** One line on a shareable invoice / quotation document. */
data class InvoiceDocLine(
    val name: String,
    val detail: String? = null,
    val qty: Double,
    val unitPrice: Double,
    val total: Double
)

/** Everything needed to render a beautiful invoice image / PDF. */
data class InvoiceDoc(
    val title: String, // INVOICE / QUOTATION
    val storeName: String,
    val storeAddress: String?,
    val storePhone: String?,
    val storeEmail: String?,
    val footer: String?,
    val docNoLabel: String,
    val docNo: String,
    val dateText: String,
    val customerName: String?,
    val lines: List<InvoiceDocLine>,
    val subtotal: Double,
    val discount: Double,
    val tax: Double,
    val extraCharges: List<Pair<String, Double>>,
    val total: Double,
    val paid: Double? = null,
    val due: Double = 0.0,
    val validUntil: String? = null
)

private fun storeField(o: JSONObject, vararg keys: String): String? {
    val store = o.optJSONObject("store")
    for (k in keys) {
        o.s(k)?.let { return it }
        store?.s(k)?.let { return it }
    }
    return null
}

fun invoiceDocFromSale(sale: JSONObject): InvoiceDoc {
    val lines = mutableListOf<InvoiceDocLine>()
    sale.arr("items").filter { li ->
        li.s("line_type") !in listOf("custom", "extra_charge", "service", "repair")
    }.forEach { li ->
        val q = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
        val unit = li.d("unit_price")
        val total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
            .takeIf { it > 0 } ?: (q * unit)
        val variant = li.s("variant_name")?.takeIf {
            it.isNotBlank() && !it.equals("Default", true)
        }
        val serial = li.s("serial") ?: li.s("imei_serial")
        lines.add(
            InvoiceDocLine(
                name = li.s("product_name") ?: li.s("name") ?: "-",
                detail = listOfNotNull(
                    variant, serial?.let { "S/N: $it" },
                    batchTextOf(saleLineBatches(li), q)
                )
                    .joinToString("  •  ").ifBlank { null },
                qty = q, unitPrice = unit, total = total
            )
        )
    }
    sale.arr("custom_items").forEach { li ->
        val q = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
        val unit = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
        val total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
            .takeIf { it > 0 } ?: (q * unit)
        lines.add(
            InvoiceDocLine(
                name = li.s("description") ?: li.s("name") ?: "-",
                qty = q, unitPrice = unit, total = total
            )
        )
    }
    sale.arr("service_items").forEach { li ->
        val q = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
        val unit = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
        val lineTotal = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
            .takeIf { it > 0 } ?: (q * unit)
        lines.add(
            InvoiceDocLine(
                name = li.s("name") ?: li.s("description") ?: "-",
                detail = "Service",
                qty = q, unitPrice = unit, total = lineTotal
            )
        )
    }
    sale.arr("repair_items").forEach { li ->
        val amount = li.d("amount").takeIf { it > 0 }
            ?: li.d("total_price").takeIf { it > 0 } ?: li.d("unit_price")
        lines.add(
            InvoiceDocLine(
                name = repairLineName(li),
                detail = repairDetailLines(li).joinToString("  •  ")
                    .ifBlank { null },
                qty = 1.0, unitPrice = amount, total = amount
            )
        )
    }
    val total = sale.d("grand_total").takeIf { it > 0 } ?: sale.d("total")
    val paid = if (sale.has("paid")) sale.d("paid") else sale.d("paid_amount")
    val due = if (sale.has("balance_due")) sale.d("balance_due") else sale.d("due")
    return InvoiceDoc(
        title = "INVOICE",
        storeName = storeField(sale, "store_name") ?: Prefs.user()?.s("store_name")
            ?: Prefs.user()?.s("company_name") ?: "Anysoft ERP",
        storeAddress = storeField(sale, "store_address", "address"),
        storePhone = storeField(sale, "store_phone", "phone"),
        storeEmail = storeField(sale, "store_email", "email"),
        footer = storeField(sale, "invoice_footer_msg", "invoice_footer", "footer"),
        docNoLabel = "Invoice No",
        docNo = sale.s("invoice_no") ?: "#${sale.i("id")}",
        dateText = prettyDateTime(sale.s("invoice_date") ?: sale.s("created_at")),
        customerName = sale.optJSONObject("customer")?.s("name")
            ?: sale.s("customer_name") ?: sale.s("walking_name"),
        lines = lines,
        subtotal = sale.d("subtotal"),
        discount = sale.d("discount"),
        tax = sale.d("tax_amount"),
        extraCharges = sale.arr("extra_charges").mapNotNull { li ->
            val amount = li.d("amount")
            if (amount == 0.0) null
            else (li.s("description") ?: li.s("name") ?: "Extra charge") to amount
        },
        total = total,
        paid = paid.coerceAtMost(total),
        due = due
    )
}

fun invoiceDocFromQuotation(q: JSONObject): InvoiceDoc {
    val lines = q.arr("items").map { li ->
        val qtyVal = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
        val unit = li.d("unit_price")
        val total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
            .takeIf { it > 0 } ?: (qtyVal * unit)
        InvoiceDocLine(
            name = li.s("product_name") ?: li.s("name") ?: "-",
            detail = li.s("variant_name")?.takeIf {
                it.isNotBlank() && !it.equals("Default", true)
            },
            qty = qtyVal, unitPrice = unit, total = total
        )
    }
    val total = q.d("grand_total").takeIf { it > 0 } ?: q.d("total")
    return InvoiceDoc(
        title = "QUOTATION",
        storeName = storeField(q, "store_name") ?: Prefs.user()?.s("store_name")
            ?: Prefs.user()?.s("company_name") ?: "Anysoft ERP",
        storeAddress = storeField(q, "store_address", "address"),
        storePhone = storeField(q, "store_phone", "phone"),
        storeEmail = storeField(q, "store_email", "email"),
        footer = storeField(q, "invoice_footer_msg", "invoice_footer", "footer"),
        docNoLabel = "Quotation No",
        docNo = q.s("quotation_no") ?: q.s("quote_no") ?: "#${q.i("id")}",
        dateText = prettyDateTime(q.s("created_at")),
        customerName = q.s("customer_name") ?: q.s("walking_name"),
        lines = lines,
        subtotal = q.d("subtotal"),
        discount = q.d("discount"),
        tax = q.d("tax_amount"),
        extraCharges = emptyList(),
        total = total,
        validUntil = (q.s("valid_until") ?: q.s("expiry_date"))?.let { prettyDate(it) }
    )
}

// ------------------------------------------------------------------ render

private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return listOf("")
    val lines = mutableListOf<String>()
    var current = ""
    for (word in words) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
            current = candidate
        } else {
            lines.add(current)
            current = word
        }
    }
    if (current.isNotEmpty()) lines.add(current)
    return lines
}

/** Render the document as a tall, shareable bitmap (1080px wide). */
fun renderInvoiceBitmap(doc: InvoiceDoc): Bitmap {
    val width = 1080
    val margin = 64f
    val contentW = width - margin * 2

    val blue = android.graphics.Color.rgb(11, 87, 208)
    val blueDark = android.graphics.Color.rgb(8, 58, 143)
    val ink = android.graphics.Color.rgb(20, 33, 58)
    val grey = android.graphics.Color.rgb(95, 107, 122)
    val lightBg = android.graphics.Color.rgb(238, 244, 252)
    val green = android.graphics.Color.rgb(27, 140, 74)
    val red = android.graphics.Color.rgb(217, 48, 37)
    val white = android.graphics.Color.WHITE

    fun paint(size: Float, color: Int, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            else Typeface.DEFAULT
        }

    // First pass: measure wrapped item names.
    val namePaint = paint(34f, ink, bold = true)
    val detailPaint = paint(27f, grey)
    val itemRows = doc.lines.map { line ->
        val nameLines = wrapText(line.name, namePaint, contentW - 330f)
        val detailLines = line.detail?.let { wrapText(it, detailPaint, contentW - 330f) }
            ?: emptyList()
        Triple(line, nameLines, detailLines)
    }
    val totalsRows = mutableListOf<Pair<String, String>>()
    if (doc.subtotal > 0) totalsRows.add("Subtotal" to rs(doc.subtotal))
    if (doc.discount > 0) totalsRows.add("Discount" to "-${rs(doc.discount)}")
    if (doc.tax > 0) totalsRows.add("Tax" to "+${rs(doc.tax)}")
    doc.extraCharges.forEach { (label, amount) ->
        totalsRows.add(label to (if (amount >= 0) "+" else "-") + rs(kotlin.math.abs(amount)))
    }

    var height = 0f
    height += 300f // header
    height += 150f // doc no / date / customer
    height += 64f // table head
    itemRows.forEach { (_, nameLines, detailLines) ->
        height += 30f + nameLines.size * 42f + detailLines.size * 34f + 44f
    }
    height += 30f + totalsRows.size * 48f
    height += 110f // grand total band
    if (doc.paid != null) height += 52f
    if (doc.due > 0) height += 52f
    if (doc.validUntil != null) height += 52f
    height += 300f // footer (header contact lines push content down)

    val bitmap = Bitmap.createBitmap(width, height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(white)

    // Header band
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blue }
    canvas.drawRect(0f, 0f, width.toFloat(), 300f, headerPaint)
    val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blueDark }
    canvas.drawRect(0f, 292f, width.toFloat(), 300f, accentPaint)

    var y = 108f
    wrapText(doc.storeName.uppercase(), paint(52f, white, bold = true), contentW)
        .take(2).forEach { line ->
            canvas.drawText(line, margin, y, paint(52f, white, bold = true))
            y += 60f
        }
    val contact = listOfNotNull(doc.storeAddress, doc.storePhone, doc.storeEmail)
        .joinToString("  •  ")
    if (contact.isNotBlank()) {
        wrapText(contact, paint(29f, android.graphics.Color.rgb(207, 226, 252)), contentW)
            .take(2).forEach { line ->
                canvas.drawText(
                    line, margin, y + 6f,
                    paint(29f, android.graphics.Color.rgb(207, 226, 252))
                )
                y += 38f
            }
    }
    // Title pill on the header, right side
    val titlePaint = paint(34f, white, bold = true)
    val titleW = titlePaint.measureText(doc.title) + 56f
    val pill = RectF(width - margin - titleW, 52f, width - margin, 116f)
    canvas.drawRoundRect(
        pill, 32f, 32f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(60, 255, 255, 255)
        }
    )
    canvas.drawText(doc.title, pill.left + 28f, 96f, titlePaint)

    // Doc meta
    y = 380f
    canvas.drawText(
        "${doc.docNoLabel}: ${doc.docNo}", margin, y, paint(36f, ink, bold = true)
    )
    canvas.drawText("Date: ${doc.dateText}", margin, y + 50f, paint(31f, grey))
    if (!doc.customerName.isNullOrBlank()) {
        canvas.drawText("Customer: ${doc.customerName}", margin, y + 100f, paint(31f, grey))
    }
    y += 150f

    // Table head
    canvas.drawRoundRect(
        RectF(margin, y, width - margin, y + 56f), 14f, 14f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lightBg }
    )
    val headPaint = paint(28f, grey, bold = true)
    canvas.drawText("ITEM", margin + 20f, y + 38f, headPaint)
    val qtyHead = "QTY"
    canvas.drawText(qtyHead, width - margin - 300f, y + 38f, headPaint)
    val amtHead = "AMOUNT"
    canvas.drawText(
        amtHead, width - margin - 20f - headPaint.measureText(amtHead), y + 38f, headPaint
    )
    y += 64f

    val qtyPaint = paint(32f, ink)
    val amtPaint = paint(33f, ink, bold = true)
    val unitPaint = paint(27f, grey)
    val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(226, 233, 242)
        strokeWidth = 2f
    }
    itemRows.forEach { (line, nameLines, detailLines) ->
        y += 30f
        val rowTop = y
        nameLines.forEach { text ->
            y += 42f
            canvas.drawText(text, margin + 20f, y - 8f, namePaint)
        }
        detailLines.forEach { text ->
            y += 34f
            canvas.drawText(text, margin + 20f, y - 6f, detailPaint)
        }
        y += 44f
        canvas.drawText(
            "${qty(line.qty)} x ${rs(line.unitPrice)}", margin + 20f, y - 8f, unitPaint
        )
        canvas.drawText(qty(line.qty), width - margin - 300f, rowTop + 34f, qtyPaint)
        val amt = rs(line.total)
        canvas.drawText(
            amt, width - margin - 20f - amtPaint.measureText(amt), rowTop + 34f, amtPaint
        )
        canvas.drawLine(margin, y + 14f, width - margin, y + 14f, divider)
        y += 14f
    }

    // Totals
    y += 30f
    val labelPaint = paint(32f, grey)
    val valuePaint = paint(32f, ink, bold = true)
    totalsRows.forEach { (label, value) ->
        y += 48f
        canvas.drawText(label, width - margin - 470f, y - 10f, labelPaint)
        canvas.drawText(
            value, width - margin - 20f - valuePaint.measureText(value), y - 10f, valuePaint
        )
    }

    // Grand total band
    y += 26f
    canvas.drawRoundRect(
        RectF(margin, y, width - margin, y + 92f), 18f, 18f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blue }
    )
    canvas.drawText("TOTAL", margin + 28f, y + 60f, paint(38f, white, bold = true))
    val totalText = rs(doc.total)
    val totalPaint = paint(44f, white, bold = true)
    canvas.drawText(
        totalText, width - margin - 28f - totalPaint.measureText(totalText),
        y + 62f, totalPaint
    )
    y += 110f

    if (doc.paid != null) {
        y += 52f
        canvas.drawText("Paid Amount", width - margin - 470f, y - 12f, labelPaint)
        val v = rs(doc.paid)
        canvas.drawText(v, width - margin - 20f - valuePaint.measureText(v), y - 12f, valuePaint)
    }
    if (doc.due > 0) {
        y += 52f
        val dueLabel = paint(32f, red, bold = true)
        val dueValue = paint(32f, red, bold = true)
        canvas.drawText("Balance Due", width - margin - 470f, y - 12f, dueLabel)
        val v = rs(doc.due)
        canvas.drawText(v, width - margin - 20f - dueValue.measureText(v), y - 12f, dueValue)
    }
    if (doc.validUntil != null) {
        y += 52f
        canvas.drawText(
            "Valid until: ${doc.validUntil}", margin, y - 12f, paint(31f, grey)
        )
    }

    // Footer
    y += 76f
    val thanks = if (doc.title == "QUOTATION") {
        "Thank you! Please let us know if you would like to proceed."
    } else {
        "Thank you for shopping with us!"
    }
    val thanksPaint = paint(33f, green, bold = true)
    canvas.drawText(
        thanks, (width - thanksPaint.measureText(thanks)) / 2f, y, thanksPaint
    )
    val footerText = doc.footer?.takeIf { it.isNotBlank() }
    if (footerText != null) {
        val fp = paint(27f, grey)
        wrapText(footerText, fp, contentW).take(2).forEach { line ->
            y += 40f
            canvas.drawText(line, (width - fp.measureText(line)) / 2f, y, fp)
        }
    }
    return bitmap
}

/** A4 PDF with the rendered invoice image (sliced across pages if tall). */
fun renderInvoicePdf(doc: InvoiceDoc, outFile: File) {
    val bitmap = renderInvoiceBitmap(doc)
    val pageW = 595
    val pageH = 842
    val scale = pageW.toFloat() / bitmap.width
    val scaledH = bitmap.height * scale
    val pdf = PdfDocument()
    var offsetY = 0f
    var pageNo = 1
    while (offsetY < scaledH) {
        val page = pdf.startPage(
            PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create()
        )
        val canvas = page.canvas
        canvas.drawColor(android.graphics.Color.WHITE)
        canvas.save()
        canvas.translate(0f, -offsetY)
        canvas.scale(scale, scale)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        canvas.restore()
        pdf.finishPage(page)
        offsetY += pageH
        pageNo++
    }
    FileOutputStream(outFile).use { pdf.writeTo(it) }
    pdf.close()
}

private fun shareInvoiceFile(
    context: Context,
    doc: InvoiceDoc,
    phone: String,
    asPdf: Boolean
) {
    try {
        val dir = File(context.cacheDir, "images").apply { mkdirs() }
        val safeNo = doc.docNo.replace(Regex("[^A-Za-z0-9-]"), "_")
        val file: File
        val mime: String
        if (asPdf) {
            file = File(dir, "${doc.title.lowercase()}-$safeNo.pdf")
            renderInvoicePdf(doc, file)
            mime = "application/pdf"
        } else {
            file = File(dir, "${doc.title.lowercase()}-$safeNo.png")
            FileOutputStream(file).use { out ->
                renderInvoiceBitmap(doc).compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            mime = "image/png"
        }
        val uri: Uri = FileProvider.getUriForFile(
            context, context.packageName + ".fileprovider", file
        )
        val caption = "${doc.title} ${doc.docNo} - ${doc.storeName}\n" +
            "Total: ${rs(doc.total)}" +
            if (doc.due > 0) "\nBalance Due: ${rs(doc.due)}" else ""
        fun buildIntent(packageName: String?): Intent =
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = ClipData.newRawUri(doc.title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (packageName != null) {
                    setPackage(packageName)
                    // Direct chat target for WhatsApp.
                    putExtra("jid", "$phone@s.whatsapp.net")
                }
            }
        try {
            context.startActivity(buildIntent("com.whatsapp"))
        } catch (e: Exception) {
            // WhatsApp not installed / jid rejected: system chooser.
            context.startActivity(
                Intent.createChooser(buildIntent(null), "Send ${doc.title.lowercase()}")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        }
    } catch (e: Exception) {
        Toast.makeText(
            context,
            "Could not create the ${doc.title.lowercase()} file. Please try again.",
            Toast.LENGTH_LONG
        ).show()
    }
}

/**
 * WhatsApp button for invoices/quotations: opens a dialog with the phone
 * number prefilled (editable — type one for walk-in / no-number customers)
 * and Image / PDF choice, then shares the rendered document.
 */
@Composable
fun WhatsAppInvoiceButton(
    phone: String?,
    label: String = "Send invoice on WhatsApp",
    modifier: Modifier = Modifier,
    doc: () -> InvoiceDoc
) {
    val context = LocalContext.current
    var showDialog by remember { mutableStateOf(false) }
    Button(
        onClick = { showDialog = true },
        modifier = modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = WhatsAppGreen, contentColor = Color.White
        )
    ) {
        Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false)
    }
    if (showDialog) {
        WhatsAppInvoiceDialog(
            initialPhone = normalizeWhatsAppPhone(phone)?.let { "+$it" } ?: "",
            title = label,
            onDismiss = { showDialog = false },
            onSend = { number, asPdf ->
                showDialog = false
                shareInvoiceFile(context, doc(), number, asPdf)
            }
        )
    }
}

@Composable
internal fun WhatsAppInvoiceDialogContent(
    initialPhone: String,
    onSend: (phone: String, asPdf: Boolean) -> Unit
) {
    var phoneText by remember { mutableStateOf(initialPhone) }
    var asPdf by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    Column {
        Text(
            "Send as an image or PDF document, not plain text.",
            color = Grey, fontSize = 13.sp
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = phoneText,
            onValueChange = { phoneText = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("WhatsApp number") },
            placeholder = { Text("07X XXX XXXX") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = RoundedCornerShape(12.dp)
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(14.dp))
        Text("Send as", fontWeight = FontWeight.SemiBold, color = Ink)
        Spacer(Modifier.height(8.dp))
        Row {
            FilterChip(
                selected = !asPdf,
                onClick = { asPdf = false },
                label = { Text("Image") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Blue,
                    selectedLabelColor = Color.White,
                    containerColor = Color.White
                )
            )
            Spacer(Modifier.width(10.dp))
            FilterChip(
                selected = asPdf,
                onClick = { asPdf = true },
                label = { Text("PDF") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Blue,
                    selectedLabelColor = Color.White,
                    containerColor = Color.White
                )
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val number = normalizeWhatsAppPhone(phoneText)
                if (number == null) {
                    error = "Enter a valid WhatsApp number (for example 077 123 4567)."
                } else {
                    onSend(number, asPdf)
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = WhatsAppGreen, contentColor = Color.White
            )
        ) { Text("Send on WhatsApp", fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun WhatsAppInvoiceDialog(
    initialPhone: String,
    title: String,
    onDismiss: () -> Unit,
    onSend: (phone: String, asPdf: Boolean) -> Unit
) {
    var phoneText by remember { mutableStateOf(initialPhone) }
    var asPdf by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "Send as an image or PDF document, not plain text.",
                    color = Grey, fontSize = 13.sp
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = phoneText,
                    onValueChange = { phoneText = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("WhatsApp number") },
                    placeholder = { Text("07X XXX XXXX") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(12.dp)
                )
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, color = Red, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(14.dp))
                Text("Send as", fontWeight = FontWeight.SemiBold, color = Ink)
                Spacer(Modifier.height(8.dp))
                Row {
                    FilterChip(
                        selected = !asPdf,
                        onClick = { asPdf = false },
                        label = { Text("Image") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Blue,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White
                        )
                    )
                    Spacer(Modifier.width(10.dp))
                    FilterChip(
                        selected = asPdf,
                        onClick = { asPdf = true },
                        label = { Text("PDF") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Blue,
                            selectedLabelColor = Color.White,
                            containerColor = Color.White
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val number = normalizeWhatsAppPhone(phoneText)
                if (number == null) {
                    error = "Enter a valid WhatsApp number (for example 077 123 4567)."
                } else {
                    onSend(number, asPdf)
                }
            }) { Text("Send on WhatsApp") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
