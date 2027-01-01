@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Rect
import android.graphics.Shader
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
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Description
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** One line on a shareable invoice / quotation document. */
data class InvoiceDocLine(
    val name: String,
    val detail: String? = null,
    val qty: Double,
    val unitPrice: Double,
    val total: Double,
    // v4.7 item-column toggles (serial/batch/warranty/SKU shown per settings)
    val serial: String? = null,
    val batch: String? = null,
    val warranty: String? = null,
    val sku: String? = null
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
    val customerPhone: String? = null,
    val customerAddress: String? = null,
    val customerEmail: String? = null,
    val salesman: String? = null,
    val lines: List<InvoiceDocLine>,
    val subtotal: Double,
    val discount: Double,
    val tax: Double,
    val extraCharges: List<Pair<String, Double>>,
    val total: Double,
    val paid: Double? = null,
    val due: Double = 0.0,
    val validUntil: String? = null,
    val logoUrl: String? = null,
    val storeTagline: String? = null,
    val settings: InvoiceSettings = InvoiceSettings()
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
                detail = variant,
                qty = q, unitPrice = unit, total = total,
                serial = serial,
                batch = batchTextOf(saleLineBatches(li), q),
                warranty = li.s("warranty") ?: li.s("warranty_period"),
                sku = li.s("sku") ?: li.s("barcode")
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
        logoUrl = storeField(sale, "logo_url", "store_logo", "logo", "logo_path"),
        storeTagline = storeField(sale, "site_tagline", "tagline", "slogan"),
        settings = InvoiceSettings.fromPayload(sale),
        docNoLabel = "Invoice No",
        docNo = sale.s("invoice_no") ?: "#${sale.i("id")}",
        dateText = prettyDateTime(sale.s("invoice_date") ?: sale.s("created_at")),
        customerName = sale.optJSONObject("customer")?.s("name")
            ?: sale.s("customer_name") ?: sale.s("walking_name"),
        customerPhone = sale.optJSONObject("customer")?.s("phone")
            ?: sale.s("customer_phone") ?: sale.s("walking_phone") ?: sale.s("phone"),
        customerAddress = sale.optJSONObject("customer")?.s("address")
            ?: sale.s("customer_address") ?: sale.s("address"),
        customerEmail = sale.optJSONObject("customer")?.s("email")
            ?: sale.s("customer_email") ?: sale.s("walking_email") ?: sale.s("email"),
        salesman = sale.s("salesman") ?: sale.optJSONObject("salesman")?.s("name")
            ?: sale.s("salesman_name") ?: sale.s("created_by_name") ?: sale.s("user_name"),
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
        logoUrl = storeField(q, "logo_url", "store_logo", "logo", "logo_path"),
        storeTagline = storeField(q, "site_tagline", "tagline", "slogan"),
        settings = InvoiceSettings.fromPayload(q),
        docNoLabel = "Quotation No",
        docNo = q.s("quotation_no") ?: q.s("quote_no") ?: "#${q.i("id")}",
        dateText = prettyDateTime(q.s("created_at")),
        customerName = q.s("customer_name") ?: q.s("walking_name"),
        customerPhone = q.s("customer_phone") ?: q.s("phone"),
        customerAddress = q.s("customer_address") ?: q.s("address"),
        customerEmail = q.s("customer_email") ?: q.s("email"),
        salesman = q.s("salesman") ?: q.s("salesman_name") ?: q.s("created_by_name"),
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
    val rawWords = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (rawWords.isEmpty()) return listOf("")
    // Hard-break a single word that is wider than the available column so
    // wrapped text can never run underneath neighbouring header elements.
    val words = rawWords.flatMap { word ->
        if (paint.measureText(word) <= maxWidth) {
            listOf(word)
        } else {
            val parts = mutableListOf<String>()
            var rest = word
            while (rest.isNotEmpty()) {
                var end = rest.length
                while (end > 1 && paint.measureText(rest.substring(0, end)) > maxWidth) {
                    end--
                }
                parts.add(rest.substring(0, end))
                rest = rest.substring(end)
            }
            parts
        }
    }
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

fun qrBitmap(text: String, size: Int): Bitmap? = try {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        for (x in 0 until size) for (y in 0 until size) {
            setPixel(x, y, if (matrix[x, y]) android.graphics.Color.rgb(10, 25, 60)
            else android.graphics.Color.WHITE)
        }
    }
} catch (e: Exception) { null }

/**
 * Render the approved premium invoice design (1080px wide): navy gradient
 * header with logo tile + title badge, meta cards, navy item table, real
 * QR (doc no + total), totals, paid/due stamp, gold accents. The store
 * name wraps in the column between the logo and the badge, so a long
 * name can never run underneath the badge.
 */
fun renderInvoiceBitmap(doc: InvoiceDoc, logo: Bitmap? = null): Bitmap {
    val width = 1080
    val margin = 64f
    val contentW = width - margin * 2

    // v4.7 A4 colours from Invoice Settings (primary/accent hex).
    fun hexColor(hex: String, fallback: Int): Int = try {
        android.graphics.Color.parseColor(hex)
    } catch (e: Exception) {
        fallback
    }
    val cfgEarly = doc.settings
    val navy = hexColor(cfgEarly.primaryColor, android.graphics.Color.rgb(6, 42, 110))
    val navy2 = navy
    val blue = navy
    val ink = android.graphics.Color.rgb(16, 28, 52)
    val grey = android.graphics.Color.rgb(95, 107, 122)
    val lightBg = android.graphics.Color.rgb(238, 244, 252)
    val green = android.graphics.Color.rgb(22, 140, 74)
    val red = android.graphics.Color.rgb(217, 48, 37)
    val gold = hexColor(cfgEarly.accentColor, android.graphics.Color.rgb(245, 166, 35))
    val white = android.graphics.Color.WHITE

    fun paint(size: Float, color: Int, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            else Typeface.DEFAULT
        }
    fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    // ---- measure ----
    val cfg = doc.settings
    val namePaint = paint(cfg.itemFont.toFloat(), ink, bold = true)
    val detailPaint = paint((cfg.itemFont - 7).coerceAtLeast(20).toFloat(), grey)
    val itemTextW = contentW - 96f - 330f // icon circle + qty/amount columns
    val itemRows = doc.lines.map { line ->
        val detailText = listOfNotNull(
            line.detail?.takeIf { it.isNotBlank() },
            line.serial?.takeIf { cfg.showSerial && it.isNotBlank() }?.let { "S/N: $it" },
            line.batch?.takeIf { cfg.showBatch && it.isNotBlank() },
            line.warranty?.takeIf { cfg.showWarranty && it.isNotBlank() }
                ?.let { "Warranty: $it" },
            line.sku?.takeIf { cfg.showSku && it.isNotBlank() }?.let { "SKU: $it" }
        ).joinToString("  •  ").ifBlank { null }
        Triple(
            line,
            wrapText(line.name, namePaint, itemTextW),
            detailText?.let { wrapText(it, detailPaint, itemTextW) } ?: emptyList()
        )
    }
    val totalsRows = mutableListOf<Pair<String, String>>()
    if (cfg.showSubtotal && doc.subtotal > 0) totalsRows.add("Subtotal" to rs(doc.subtotal))
    if (cfg.showDiscount && doc.discount > 0) totalsRows.add("Discount" to "-${rs(doc.discount)}")
    if (cfg.showTax && doc.tax > 0) totalsRows.add("Tax" to "+${rs(doc.tax)}")
    if (cfg.showExtraCharges) {
        doc.extraCharges.forEach { (label, amount) ->
            totalsRows.add(label to (if (amount >= 0) "+" else "-") + rs(kotlin.math.abs(amount)))
        }
    }

    val logoSize = if (cfg.showLogo) cfg.logoSize.toFloat() else 0f
    val titlePaint = paint(32f, white, bold = true)
    val titleW = titlePaint.measureText(doc.title) + 64f
    val storeNamePaint = paint(cfg.storeNameFont.toFloat(), white, bold = true)
    val nameX = if (cfg.showLogo) margin + logoSize + 30f else margin
    val headerText = cfg.headerText.takeIf { it.isNotBlank() }
    val storeNameLines = if (cfg.showStoreName) {
        wrapText(
            doc.storeName.uppercase(), storeNamePaint,
            width - margin - titleW - 24f - nameX
        )
    } else emptyList()
    val contactPaint = paint(cfg.bodyFont.toFloat(), android.graphics.Color.rgb(207, 226, 252))
    val contact = listOfNotNull(
        doc.storeAddress.takeIf { cfg.showAddress },
        doc.storePhone.takeIf { cfg.showPhone },
        doc.storeEmail.takeIf { cfg.showEmail }
    )
        .joinToString("  •  ")
    val contactLines = if (contact.isBlank()) emptyList()
    else wrapText(contact, contactPaint, contentW).take(3)
    val badgeTop = 56f
    val headerBaseline = if (headerText != null) 92f else 56f
    val nameFirstBaseline = if (headerText != null) 104f + cfg.bodyFont + 14f else 104f
    val nameLineH = cfg.storeNameFont + 8f
    val nameLastBaseline = if (storeNameLines.isEmpty()) {
        headerBaseline + 12f
    } else {
        nameFirstBaseline + (storeNameLines.size - 1) * nameLineH
    }
    val tagline = doc.storeTagline?.takeIf { cfg.showSlogan && it.isNotBlank() }
    val taglineBaseline = if (tagline != null) nameLastBaseline + cfg.sloganFont + 12f else nameLastBaseline
    val contactFirstBaseline = maxOf(taglineBaseline + 54f, margin + logoSize + 52f)
    val headerHeight = if (contactLines.isEmpty()) {
        maxOf(nameLastBaseline, margin + logoSize) + 48f
    } else {
        contactFirstBaseline + (contactLines.size - 1) * 38f + 46f
    }

    val metaValuePaint = paint(30f, ink, bold = true)
    fun fit(text: String, p: Paint, maxW: Float): String {
        if (p.measureText(text) <= maxW) return text
        var t = text
        while (t.length > 1 && p.measureText("$t…") > maxW) t = t.dropLast(1)
        return "$t…"
    }

    // Meta cards honour toggles: invoice no always, rest per settings.
    val metaCards = mutableListOf(doc.docNoLabel.uppercase() to doc.docNo)
    if (cfg.showDate) metaCards.add("DATE" to doc.dateText)
    if (cfg.showCustomer) {
        metaCards.add(
            "CUSTOMER" to (doc.customerName?.takeIf { it.isNotBlank() }
                ?: "Walking Customer")
        )
    }
    if (cfg.showCustomerPhone && !doc.customerPhone.isNullOrBlank()) {
        metaCards.add("PHONE" to doc.customerPhone)
    }
    if (cfg.showCustomerAddress && !doc.customerAddress.isNullOrBlank()) {
        metaCards.add("ADDRESS" to doc.customerAddress)
    }
    if (cfg.showCustomerEmail && !doc.customerEmail.isNullOrBlank()) {
        metaCards.add("EMAIL" to doc.customerEmail)
    }
    if (cfg.showSalesman && !doc.salesman.isNullOrBlank()) {
        metaCards.add("SALESMAN" to doc.salesman)
    }
    val metaRows = (metaCards.size + 2) / 3
    var height = headerHeight + 8f
    height += 48f + metaRows * 118f + (metaRows - 1) * 18f + 54f
    height += 52f + 64f // Items heading + table head
    val itemLineH = cfg.itemFont + 8f
    val detailLineH = (cfg.itemFont - 7).coerceAtLeast(20) + 7f
    itemRows.forEach { (_, n, d) -> height += 26f + n.size * itemLineH + d.size * detailLineH + 46f }
    height += 44f
    val totalsH = totalsRows.size * 50f + 26f + maxOf(96f, cfg.totalFont + 52f) +
        (if (cfg.showPayments && doc.paid != null) 54f else 0f) +
        (if (cfg.showBalance) 54f else 0f) +
        (if (cfg.showPaidStamp) 76f else 24f)
    height += maxOf(totalsH, 250f)
    if (doc.validUntil != null) height += 52f
    height += 230f // footer

    val bitmap = Bitmap.createBitmap(width, height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(white)

    // ---- header ----
    canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, 0f, width.toFloat(), headerHeight, navy, navy2, Shader.TileMode.CLAMP)
    })
    val circlePaint = fill(android.graphics.Color.argb(46, 120, 180, 255))
    canvas.drawCircle(width - 60f, 10f, 210f, circlePaint)
    canvas.drawCircle(width - 190f, headerHeight - 6f, 130f, circlePaint)
    canvas.drawRect(0f, headerHeight, width.toFloat(), headerHeight + 8f, fill(gold))

    // Logo tile (store logo if supplied, else caller passes Anysoft asset)
    if (cfg.showLogo) {
    val logoRect = RectF(margin, 56f, margin + logoSize, 56f + logoSize)
    canvas.drawRoundRect(logoRect, 22f, 22f, fill(white))
    if (logo != null) {
        canvas.save()
        val path = android.graphics.Path().apply {
            addRoundRect(RectF(logoRect.left + 5f, logoRect.top + 5f, logoRect.right - 5f, logoRect.bottom - 5f), 18f, 18f, android.graphics.Path.Direction.CW)
        }
        canvas.clipPath(path)
        canvas.drawBitmap(logo, null, RectF(logoRect.left + 5f, logoRect.top + 5f, logoRect.right - 5f, logoRect.bottom - 5f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    } else {
        val letter = doc.storeName.trim().firstOrNull()?.uppercase() ?: "A"
        val lp = paint(56f, blue, bold = true)
        canvas.drawText(letter, logoRect.centerX() - lp.measureText(letter) / 2f, logoRect.centerY() + 20f, lp)
    }
    }

    if (headerText != null) {
        canvas.drawText(
            fit(headerText, paint(cfg.bodyFont.toFloat(), gold, bold = true),
                width - margin - titleW - 24f - nameX),
            nameX, headerBaseline,
            paint(cfg.bodyFont.toFloat(), gold, bold = true)
        )
    }
    var y = nameFirstBaseline
    storeNameLines.forEach { line -> canvas.drawText(line, nameX, y, storeNamePaint); y += nameLineH }
    // Slogan smaller below the big store name; empty = single line, no gap.
    if (tagline != null) {
        canvas.drawText(fit(tagline, paint(cfg.sloganFont.toFloat(), gold, bold = true), width - margin - nameX), nameX, taglineBaseline, paint(cfg.sloganFont.toFloat(), gold, bold = true))
    }
    y = contactFirstBaseline
    contactLines.forEach { line -> canvas.drawText(line, margin, y, contactPaint); y += 38f }

    val pill = RectF(width - margin - titleW, badgeTop, width - margin, badgeTop + 62f)
    canvas.drawRoundRect(pill, 31f, 31f, fill(android.graphics.Color.argb(70, 160, 200, 255)))
    canvas.drawRoundRect(pill, 31f, 31f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f
        color = android.graphics.Color.argb(160, 255, 255, 255)
    })
    canvas.drawText(doc.title, pill.left + 32f, badgeTop + 42f, titlePaint)

    // ---- meta cards (dynamic, per Invoice Settings toggles) ----
    y = headerHeight + 8f + 48f
    val cardGap = 22f
    val cardW = (contentW - cardGap * 2) / 3f
    metaCards.forEachIndexed { i, (label, value) ->
        val row = i / 3
        val col = i % 3
        val left = margin + col * (cardW + cardGap)
        val top = y + row * (118f + 18f)
        canvas.drawRoundRect(RectF(left, top, left + cardW, top + 118f), 18f, 18f, fill(lightBg))
        canvas.drawText(label, left + 24f, top + 44f, paint(24f, grey, bold = true))
        var vp = metaValuePaint
        var vs = 30f
        while (vs > 21f && vp.measureText(value) > cardW - 44f) { vs -= 2f; vp = paint(vs, ink, bold = true) }
        canvas.drawText(fit(value, vp, cardW - 44f), left + 24f, top + 90f, vp)
    }
    y += metaRows * 118f + (metaRows - 1) * 18f + 54f

    // ---- items ----
    canvas.drawText(
        if (doc.title == "QUOTATION") "Items" else "Items & Services",
        margin, y, paint(38f, ink, bold = true)
    )
    y += 26f
    canvas.drawRoundRect(RectF(margin, y, width - margin, y + 60f), 14f, 14f, fill(navy))
    val headPaint = paint(27f, white, bold = true)
    canvas.drawText("ITEM", margin + 24f, y + 40f, headPaint)
    if (cfg.showQty) {
        canvas.drawText("QTY", width - margin - 310f, y + 40f, headPaint)
    }
    val amtHead = "AMOUNT"
    canvas.drawText(amtHead, width - margin - 24f - headPaint.measureText(amtHead), y + 40f, headPaint)
    y += 64f

    val qtyPaint = paint(32f, ink)
    val amtPaint = paint(33f, ink, bold = true)
    val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(226, 233, 242); strokeWidth = 2f
    }
    itemRows.forEach { (line, nameLines, detailLines) ->
        y += 26f
        val rowTop = y
        val isService = line.detail?.contains("Service", true) == true ||
            line.detail?.contains("Repair", true) == true
        val iconLetter = if (isService) "S"
            else line.name.trim().firstOrNull()?.uppercase() ?: "•"
        canvas.drawCircle(margin + 40f, rowTop + 34f, 30f, fill(lightBg))
        val ip = paint(30f, blue, bold = true)
        canvas.drawText(iconLetter, margin + 40f - ip.measureText(iconLetter) / 2f, rowTop + 45f, ip)
        val textX = margin + 96f
        nameLines.forEach { text -> y += itemLineH; canvas.drawText(text, textX, y - 8f, namePaint) }
        detailLines.forEach { text -> y += detailLineH; canvas.drawText(text, textX, y - 6f, detailPaint) }
        y += 46f
        val qtyRate = listOfNotNull(
            if (cfg.showQty) qty(line.qty) else null,
            if (cfg.showUnitPrice) rs(line.unitPrice) else null
        ).joinToString(" x ")
        if (qtyRate.isNotBlank()) {
            canvas.drawText(qtyRate, textX, y - 10f, detailPaint)
        }
        if (cfg.showQty) {
            canvas.drawText(qty(line.qty), width - margin - 310f, rowTop + 42f, qtyPaint)
        }
        val amt = rs(line.total)
        canvas.drawText(amt, width - margin - 24f - amtPaint.measureText(amt), rowTop + 42f, amtPaint)
        canvas.drawLine(margin, y + 12f, width - margin, y + 12f, divider)
        y += 12f
    }

    // ---- QR + totals ----
    y += 44f
    val totalsTop = y
    val qr = if (cfg.showQr) qrBitmap("${doc.title} ${doc.docNo} | ${doc.storeName} | Total ${rs(doc.total)}", 196) else null
    if (qr != null) {
        canvas.drawBitmap(qr, margin, totalsTop, Paint(Paint.ANTI_ALIAS_FLAG))
        canvas.drawText("Scan to verify", margin + 6f, totalsTop + 232f, paint(26f, grey))
    }
    val labelX = width - margin - 500f
    val labelPaint = paint(32f, grey)
    val valuePaint = paint(32f, ink, bold = true)
    totalsRows.forEach { (label, value) ->
        y += 50f
        canvas.drawText(fit(label, labelPaint, 250f), labelX, y - 12f, labelPaint)
        canvas.drawText(value, width - margin - valuePaint.measureText(value), y - 12f, valuePaint)
    }
    y += 26f
    val totalBandH = maxOf(96f, cfg.totalFont + 52f)
    canvas.drawRoundRect(RectF(labelX - 24f, y, width - margin, y + totalBandH), 18f, 18f, fill(blue))
    canvas.drawText("TOTAL", labelX + 6f, y + totalBandH / 2f + 14f, paint(38f, white, bold = true))
    val totalText = rs(doc.total)
    var totalPaint = paint(cfg.totalFont.toFloat(), white, bold = true)
    var totalSize = cfg.totalFont.toFloat()
    while (totalSize > 26f && totalPaint.measureText(totalText) > 300f) { totalSize -= 2f; totalPaint = paint(totalSize, white, bold = true) }
    canvas.drawText(totalText, width - margin - 28f - totalPaint.measureText(totalText), y + totalBandH / 2f + totalSize / 3f, totalPaint)
    y += totalBandH
    if (cfg.showPayments && doc.paid != null) {
        y += 54f
        canvas.drawText("Paid Amount", labelX, y - 12f, labelPaint)
        val vp = paint(32f, green, bold = true)
        val v = rs(doc.paid)
        canvas.drawText(v, width - margin - vp.measureText(v), y - 12f, vp)
    }
    if (cfg.showBalance) {
        y += 54f
        canvas.drawText("Balance Due", labelX, y - 12f, labelPaint)
        val duePaint = paint(32f, if (doc.due > 0) red else ink, bold = true)
        val dueText = rs(doc.due)
        canvas.drawText(dueText, width - margin - duePaint.measureText(dueText), y - 12f, duePaint)
    }

    // Stamp
    if (cfg.showPaidStamp) {
    y += 24f
    val stampText = when {
        doc.title == "QUOTATION" -> "QUOTATION"
        doc.due > 0 -> "BALANCE DUE"
        else -> "PAID IN FULL"
    }
    val stampColor = if (doc.due > 0 && doc.title != "QUOTATION") red else green
    val stampPaint = paint(30f, stampColor, bold = true)
    val stampW = stampPaint.measureText(stampText) + 64f
    val stamp = RectF(width - margin - stampW, y, width - margin, y + 62f)
    canvas.drawRoundRect(stamp, 31f, 31f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 4f; color = stampColor
    })
    canvas.drawText(stampText, stamp.left + 32f, y + 42f, stampPaint)
    y += 76f
    } else {
        y += 24f
    }
    y = maxOf(y, totalsTop + 250f)

    if (doc.validUntil != null) {
        y += 52f
        canvas.drawText("Valid until: ${doc.validUntil}", margin, y - 12f, paint(31f, grey))
    }

    // ---- footer ----
    y += 64f
    canvas.drawLine(margin, y, width - margin, y, divider)
    y += 62f
    val thanks = when {
        !cfg.showThankYou -> ""
        doc.title == "QUOTATION" ->
            "Thank you! Please let us know if you would like to proceed."
        cfg.thankYouText.isNotBlank() -> cfg.thankYouText
        else -> "Thank you for shopping with us!"
    }
    if (thanks.isNotBlank()) {
        val thanksPaint = paint(36f, green, bold = true)
        canvas.drawText(thanks, (width - thanksPaint.measureText(thanks)) / 2f, y, thanksPaint)
    }
    val footerText = (doc.settings.footer.takeIf { it.isNotBlank() } ?: doc.footer?.takeIf { it.isNotBlank() })
        ?.takeIf { cfg.showFooter }
        ?.takeIf { !it.trim().equals(thanks, ignoreCase = true) }
    if (footerText != null) {
        val fp = paint(28f, grey)
        wrapText(footerText, fp, contentW).take(2).forEach { line ->
            y += 42f
            canvas.drawText(line, (width - fp.measureText(line)) / 2f, y, fp)
        }
    }
    canvas.drawRect(0f, height - 10f, width.toFloat(), height, fill(gold))
    return bitmap
}

/** A4 PDF with the rendered invoice image (sliced across pages if tall). */
fun renderInvoicePdf(doc: InvoiceDoc, outFile: File, logo: Bitmap? = null) {
    val bitmap = renderInvoiceBitmap(doc, logo)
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

private fun loadInvoiceLogo(context: Context, doc: InvoiceDoc): Bitmap? {
    val url = doc.logoUrl?.takeIf { it.isNotBlank() }?.let { raw ->
        when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("/") -> Prefs.server.trimEnd('/') + raw
            else -> Prefs.server.trimEnd('/') + "/" + raw.trimStart('/')
        }
    }
    if (url != null) {
        try {
            Api.client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                val bytes = resp.body?.bytes()
                if (resp.isSuccessful && bytes != null) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { return it }
                }
            }
        } catch (e: Exception) { /* fall through to bundled logo */ }
    }
    return try {
        BitmapFactory.decodeResource(context.resources, R.drawable.anysoft_logo)
    } catch (e: Exception) { null }
}

private fun shareInvoiceFile(
    context: Context,
    doc: InvoiceDoc,
    phone: String,
    asPdf: Boolean
) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            val logo = if (doc.settings.showLogo) loadInvoiceLogo(context, doc) else null
            val dir = File(context.cacheDir, "images").apply { mkdirs() }
            val safeNo = doc.docNo.replace(Regex("[^A-Za-z0-9-]"), "_")
            val file: File
            val mime: String
            if (asPdf) {
                file = File(dir, "${doc.title.lowercase()}-$safeNo.pdf")
                renderInvoicePdf(doc, file, logo)
                mime = "application/pdf"
            } else {
                file = File(dir, "${doc.title.lowercase()}-$safeNo.png")
                FileOutputStream(file).use { out ->
                    renderInvoiceBitmap(doc, logo).compress(Bitmap.CompressFormat.PNG, 100, out)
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
                        putExtra("jid", "$phone@s.whatsapp.net")
                    }
                }
            withContext(Dispatchers.Main) {
                try {
                    context.startActivity(buildIntent("com.whatsapp"))
                } catch (e: Exception) {
                    context.startActivity(
                        Intent.createChooser(buildIntent(null), "Send ${doc.title.lowercase()}")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    )
                }
            }
        } catch (e: Exception) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "Could not create the ${doc.title.lowercase()} file. Please try again.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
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

/** Plain-text receipt for SMS (SIM or web gateway — same wording). */
fun smsReceiptText(doc: InvoiceDoc): String {
    val lines = mutableListOf(doc.storeName, "Invoice: ${doc.docNo}",
        "Total: ${rs(doc.total)}")
    doc.paid?.let { lines.add("Paid: ${rs(it)}") }
    if (doc.due > 0) lines.add("Balance: ${rs(doc.due)}")
    lines.add("Thank you!")
    return lines.joinToString("\n")
}

fun smsReceiptText(receipt: Receipt): String {
    val lines = mutableListOf(receipt.storeName, "Invoice: ${receipt.invoiceNo}",
        "Total: ${rs(receipt.total)}", "Paid: ${rs(receipt.paid)}")
    if (receipt.due > 0) lines.add("Balance: ${rs(receipt.due)}")
    lines.add("Thank you!")
    return lines.joinToString("\n")
}

/** InvoiceDoc from a thermal Receipt (A4 colourful preview / PDF). */
fun invoiceDocFromReceipt(r: Receipt): InvoiceDoc = InvoiceDoc(
    title = "INVOICE",
    storeName = r.storeName, storeAddress = r.storeAddress,
    storePhone = r.storePhone, storeEmail = r.storeEmail,
    footer = r.footerMsg, docNoLabel = "Invoice No", docNo = r.invoiceNo,
    dateText = r.dateText, customerName = r.customerName,
    customerPhone = r.customerPhone, customerAddress = r.customerAddress,
    customerEmail = r.customerEmail, salesman = r.salesman,
    lines = r.items.map { item ->
        InvoiceDocLine(
            name = item.displayName,
            detail = item.detailLines.joinToString("  •  ").ifBlank { null },
            qty = item.qty, unitPrice = item.unitPrice, total = item.total,
            serial = item.serial, batch = item.batchText,
            warranty = item.warranty, sku = item.sku
        )
    },
    subtotal = r.subtotal ?: 0.0, discount = r.discount, tax = r.tax,
    extraCharges = r.extraCharges.map { it.description to it.amount },
    total = r.total, paid = r.paid.coerceAtMost(r.total), due = r.due,
    logoUrl = r.logoUrl, storeTagline = r.storeTagline, settings = r.settings
)

/**
 * Export PDF button (v4.6): saves the colourful A4 invoice PDF to a
 * place the user picks on the phone (Downloads / Drive / ...).
 */
@Composable
fun PdfExportButton(
    modifier: Modifier = Modifier,
    doc: () -> InvoiceDoc
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    var pendingDoc by remember { mutableStateOf<InvoiceDoc?>(null) }
    val createDoc = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument(
            "application/pdf"
        )
    ) { uri ->
        val d = pendingDoc
        pendingDoc = null
        if (uri == null || d == null) return@rememberLauncherForActivityResult
        exporting = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val logo = if (d.settings.showLogo) loadInvoiceLogo(context, d) else null
                    val tmp = File(context.cacheDir, "export-invoice.pdf")
                    renderInvoicePdf(d, tmp, logo)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        tmp.inputStream().use { it.copyTo(out) }
                    } ?: throw IllegalStateException("Could not open the chosen file")
                }
                Toast.makeText(context, "Invoice PDF exported", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context, "PDF export failed. Please try again.", Toast.LENGTH_LONG
                ).show()
            } finally {
                exporting = false
            }
        }
    }
    Button(
        onClick = {
            val d = doc()
            pendingDoc = d
            val safeNo = d.docNo.replace(Regex("[^A-Za-z0-9-]"), "_")
            createDoc.launch("invoice-$safeNo.pdf")
        },
        enabled = !exporting,
        modifier = modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFFD93025), contentColor = Color.White
        )
    ) {
        Icon(
            androidx.compose.material.icons.Icons.Filled.Description,
            contentDescription = null, modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            if (exporting) "Exporting PDF..." else "Export PDF",
            fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false
        )
    }
}

/** Send an SMS from the phone SIM. Returns null on success, else error. */
fun sendSmsFromSim(context: Context, phone: String, message: String): String? {
    return try {
        val smsManager = if (android.os.Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(android.telephony.SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION") android.telephony.SmsManager.getDefault()
        } ?: return "No SIM / SMS service on this phone"
        val parts = smsManager.divideMessage(message)
        smsManager.sendMultipartTextMessage(phone, null, parts, null, null)
        null
    } catch (e: SecurityException) {
        "SMS permission denied — allow SMS permission and try again"
    } catch (e: Exception) {
        "Could not send SMS from SIM: ${e.message ?: "unknown error"}"
    }
}

/**
 * v4.8 fallback: open the phone's own SMS app with number + receipt
 * prefilled (ACTION_SENDTO smsto:). Needs NO SEND_SMS permission, so it
 * works even when Android "restricted settings" blocks the permission
 * for this sideloaded APK. User just taps Send in the SMS app.
 * Returns null on success, else error.
 */
fun openSmsAppPrefilled(context: Context, phone: String, message: String): String? {
    return try {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:" + Uri.encode(phone))
            putExtra("sms_body", message)
            putExtra("address", phone)
        }
        context.startActivity(intent)
        null
    } catch (e: Exception) {
        "No SMS app found on this phone. Use Web SMS API, or allow SMS " +
            "permission in App settings."
    }
}

/** Open this app's system settings page (restricted-settings guide). */
fun openAppSettings(context: Context) {
    try {
        context.startActivity(
            Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + context.packageName)
            )
        )
    } catch (e: Exception) {
        // Settings app missing (rare) — guide text still shows the steps.
    }
}

/**
 * SMS receipt button (v4.6) — 2 methods, user picks in the dialog:
 *  1. Phone SIM: app sends directly from the Android phone SIM
 *     (SEND_SMS permission asked at send time; uses SIM balance).
 *  2. Web SMS API: server sends via the gateway configured in Web
 *     Store Settings; not configured -> clear message, nothing sent.
 */
@Composable
fun SmsReceiptButton(
    saleId: Int,
    phone: String?,
    smsEnabled: Boolean,
    modifier: Modifier = Modifier,
    smsText: String? = null
) {
    val context = LocalContext.current
    var showDialog by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var resultError by remember { mutableStateOf(false) }
    var pendingSim by remember { mutableStateOf<Pair<String, String>?>(null) }
    // v4.8: when Android blocks SMS permission (restricted settings on
    // sideloaded APK), show guide + SMS-app fallback for this send.
    var smsHelp by remember { mutableStateOf<Pair<String, String>?>(null) }
    val scope = rememberCoroutineScope()

    fun doSendSim(number: String, text: String) {
        val error = sendSmsFromSim(context, number, text)
        if (error == null) {
            result = "SMS sent from your phone SIM to $number"
            resultError = false
        } else {
            result = error
            resultError = true
            if (error.contains("permission", ignoreCase = true)) {
                smsHelp = number to text
            }
        }
    }
    val smsPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingSim
        pendingSim = null
        if (pending != null) {
            if (granted) doSendSim(pending.first, pending.second)
            else {
                // v4.8: Android denied (often restricted settings).
                // Do not dead-end: guide + prefilled SMS app fallback.
                result = "Android blocked SMS permission for this app. " +
                    "Use the SMS app option, or allow restricted settings."
                resultError = true
                smsHelp = pending
            }
        }
    }

    Column(modifier) {
        Button(
            onClick = { showDialog = true },
            enabled = !sending,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF7C3AED), contentColor = Color.White
            )
        ) {
            Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (sending) "Sending SMS..." else "Send receipt by SMS",
                fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            if (smsEnabled) "Phone SIM or Web SMS API — choose when sending."
            else "Phone SIM works now. Web SMS API not configured (Web Store Settings).",
            color = Grey, fontSize = 12.sp
        )
        if (result != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                result!!,
                color = if (resultError) Red else Green,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold
            )
        }
    }
    if (showDialog) {
        var phoneText by remember {
            mutableStateOf(normalizeWhatsAppPhone(phone)?.let { "+$it" } ?: (phone ?: ""))
        }
        var method by remember { mutableStateOf("sim") } // sim | web
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Send receipt by SMS") },
            text = {
                Column {
                    Text("Send method", fontWeight = FontWeight.SemiBold, color = Ink)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        FilterChip(
                            selected = method == "sim",
                            onClick = { method = "sim" },
                            label = { Text("Phone SIM") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF7C3AED),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White
                            )
                        )
                        Spacer(Modifier.width(10.dp))
                        FilterChip(
                            selected = method == "web",
                            onClick = { method = "web" },
                            label = { Text("Web SMS API") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF7C3AED),
                                selectedLabelColor = Color.White,
                                containerColor = Color.White
                            )
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (method == "sim") {
                            "Sends from this phone's SIM (uses SIM balance). " +
                                "If Android blocks SMS permission, the SMS app " +
                                "opens with the receipt ready — just tap Send."
                        } else if (smsEnabled) {
                            "Sends via the SMS gateway configured in Web Store Settings."
                        } else {
                            "SMS API not configured. Add SMS API details in Web " +
                                "Store Settings, or use Phone SIM."
                        },
                        color = if (method == "web" && !smsEnabled) Red else Grey,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = phoneText,
                        onValueChange = { phoneText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("SMS number") },
                        placeholder = { Text("07X XXX XXXX") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val number = phoneText.trim()
                        if (number.filter { it.isDigit() }.length < 9) {
                            result = "Enter a valid phone number for SMS"
                            resultError = true
                            showDialog = false
                            return@Button
                        }
                        showDialog = false
                        if (method == "sim") {
                            val text = smsText?.takeIf { it.isNotBlank() }
                                ?: "Thank you for shopping with us!"
                            val granted = androidx.core.content.ContextCompat
                                .checkSelfPermission(
                                    context, android.Manifest.permission.SEND_SMS
                                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                doSendSim(number, text)
                            } else {
                                pendingSim = number to text
                                smsPermission.launch(android.Manifest.permission.SEND_SMS)
                            }
                        } else {
                            if (!smsEnabled) {
                                result = "SMS API not configured — nothing sent. " +
                                    "Use Phone SIM, or add API details in Web Store Settings."
                                resultError = true
                                return@Button
                            }
                            sending = true; result = null
                            scope.launch {
                                try {
                                    val body = JSONObject()
                                    if (number.isNotBlank()) body.put("phone", number)
                                    val resp = Api.postRoute(
                                        "sales/$saleId/sms-receipt", body
                                    ) as JSONObject
                                    result = resp.s("message") ?: "SMS receipt sent"
                                    resultError = false
                                } catch (e: Exception) {
                                    result = e.message ?: "SMS could not be sent"
                                    resultError = true
                                } finally {
                                    sending = false
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF7C3AED), contentColor = Color.White
                    )
                ) { Text("Send SMS", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("Cancel") }
            }
        )
    }
    // v4.8 restricted-settings guide + fallback dialog.
    smsHelp?.let { (helpNumber, helpText) ->
        SmsPermissionHelpDialog(
            onOpenSmsApp = {
                val err = openSmsAppPrefilled(context, helpNumber, helpText)
                smsHelp = null
                if (err == null) {
                    result = "SMS app open aayidhu — receipt ready, " +
                        "Send tap pannunga ($helpNumber)"
                    resultError = false
                } else {
                    result = err
                    resultError = true
                }
            },
            onOpenSettings = { openAppSettings(context) },
            onDismiss = { smsHelp = null }
        )
    }

}

/**
 * v4.8 guide shown when Android denies SEND_SMS (restricted settings
 * on sideloaded APK): Option 1 prefilled SMS app (no permission),
 * Option 2 allow restricted settings for direct SIM sending.
 */
@Composable
fun SmsPermissionHelpDialog(
    onOpenSmsApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("SMS permission blocked") },
        text = {
            Column {
                Text(
                    "Android blocks SMS permission for apps installed " +
                        "outside Play Store (restricted settings). " +
                        "Receipt innum send aagala.",
                    color = Ink, fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Option 1 — ippove send pannunga (permission thewalla):\n" +
                        "Tap \"Open SMS app\" — number + receipt ready-a " +
                        "varum, SMS app-la Send tap pannunga.",
                    color = Grey, fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Option 2 — direct SIM SMS allow pannunga (one time):\n" +
                        "1. Tap \"App settings\"\n" +
                        "2. Top-right ⋮ menu → Allow restricted settings\n" +
                        "3. Permissions → SMS → Allow\n" +
                        "Apram app-la marupadiyum Send receipt by SMS.",
                    color = Grey, fontSize = 13.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenSmsApp,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF7C3AED), contentColor = Color.White
                )
            ) { Text("Open SMS app", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenSettings) { Text("App settings") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
