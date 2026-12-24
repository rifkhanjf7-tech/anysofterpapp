package com.anysoft.erppro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/**
 * Normalise a phone number for wa.me (Sri Lanka aware, mirrors the web ERP):
 * strips symbols and a leading 00, turns 07XXXXXXXX into 947XXXXXXXX and a
 * bare 9-digit mobile into 94XXXXXXXXX. Returns null when unusable.
 */
fun normalizeWhatsAppPhone(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    var digits = raw.filter { it.isDigit() }
    if (digits.startsWith("00")) digits = digits.drop(2)
    digits = when {
        digits.length == 10 && digits.startsWith("0") -> "94" + digits.drop(1)
        digits.length == 9 && digits.startsWith("7") -> "94$digits"
        else -> digits
    }
    return digits.takeIf { it.length in 10..15 }
}

/** First usable WhatsApp number from the given candidates. */
fun whatsAppPhoneOf(vararg candidates: String?): String? {
    for (c in candidates) {
        normalizeWhatsAppPhone(c)?.let { return it }
    }
    return null
}

fun openWhatsApp(context: Context, phone: String?, text: String) {
    val number = normalizeWhatsAppPhone(phone)
    if (number == null) {
        Toast.makeText(context, "No phone number for WhatsApp.", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = Uri.parse("https://wa.me/$number?text=" + Uri.encode(text))
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (e: Exception) {
        Toast.makeText(context, "WhatsApp is not available on this phone.", Toast.LENGTH_SHORT).show()
    }
}

/** Green WhatsApp button; disabled (grey) when there is no phone number. */
@Composable
fun WhatsAppButton(
    phone: String?,
    text: String,
    label: String = "WhatsApp",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val number = normalizeWhatsAppPhone(phone)
    Button(
        onClick = { openWhatsApp(context, number, text) },
        enabled = number != null,
        modifier = modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = WhatsAppGreen,
            contentColor = Color.White,
            disabledContainerColor = GreyLight,
            disabledContentColor = Grey
        )
    ) {
        Icon(Icons.Filled.Chat, contentDescription = null, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            if (number == null) "$label (no phone)" else label,
            fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, softWrap = false
        )
    }
}

private fun storeNameOf(o: JSONObject): String =
    o.s("store_name") ?: o.optJSONObject("store")?.s("store_name")
        ?: Prefs.user()?.s("store_name") ?: Prefs.user()?.s("company_name")
        ?: "Anysoft ERP"

/** Invoice message: shop, invoice no/date, items, total / paid / due. */
fun invoiceWhatsAppText(sale: JSONObject): String {
    val sb = StringBuilder()
    sb.append("*INVOICE RECEIPT - ${storeNameOf(sale)}*\n")
    sb.append("Bill No: ${sale.s("invoice_no") ?: "#${sale.i("id")}"}\n")
    sb.append("Date: ${prettyDateTime(sale.s("invoice_date") ?: sale.s("created_at"))}\n")
    val customer = sale.optJSONObject("customer")?.s("name") ?: sale.s("customer_name")
    if (!customer.isNullOrBlank()) sb.append("Customer: $customer\n")
    val items = sale.arr("items").filter { li ->
        li.s("line_type") !in listOf("custom", "extra_charge", "service", "repair")
    }
    val customItems = sale.arr("custom_items")
    val serviceItems = sale.arr("service_items")
    val repairItems = sale.arr("repair_items")
    if (items.isNotEmpty() || customItems.isNotEmpty() ||
        serviceItems.isNotEmpty() || repairItems.isNotEmpty()
    ) {
        sb.append("------------------------\n")
        items.forEach { li ->
            val q = li.d("quantity").takeIf { it > 0 } ?: li.d("qty")
            val total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
            sb.append("• ${li.s("product_name") ?: li.s("name") ?: "-"} x${qty(q)} @ ${rs(li.d("unit_price"))} = ${rs(total)}\n")
            (li.s("serial") ?: li.s("imei_serial"))?.let { sb.append("  S/N: $it\n") }
            batchTextOf(saleLineBatches(li), q)?.let { sb.append("  $it\n") }
        }
        customItems.forEach { li ->
            val q = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
            val unit = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
            val total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
                .takeIf { it > 0 } ?: (q * unit)
            sb.append("• ${li.s("description") ?: li.s("name") ?: "-"} x${qty(q)} @ ${rs(unit)} = ${rs(total)}\n")
        }
        serviceItems.forEach { li ->
            val q = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
            val unit = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
            val total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
                .takeIf { it > 0 } ?: (q * unit)
            sb.append("• ${li.s("name") ?: li.s("description") ?: "-"} (Service) x${qty(q)} @ ${rs(unit)} = ${rs(total)}\n")
        }
        repairItems.forEach { li ->
            val amount = li.d("amount").takeIf { it > 0 }
                ?: li.d("total_price").takeIf { it > 0 } ?: li.d("unit_price")
            sb.append("• ${repairLineName(li)} = ${rs(amount)}\n")
            repairDetailLines(li).forEach { sb.append("  $it\n") }
        }
        sb.append("------------------------\n")
    }
    if (sale.d("subtotal") > 0) sb.append("Subtotal: ${rs(sale.d("subtotal"))}\n")
    if (sale.d("discount") > 0) sb.append("Discount: -${rs(sale.d("discount"))}\n")
    if (sale.d("tax_amount") > 0) sb.append("Tax: +${rs(sale.d("tax_amount"))}\n")
    sale.arr("extra_charges").forEach { li ->
        val amount = li.d("amount")
        if (amount != 0.0) {
            val sign = if (amount >= 0) "+" else "-"
            sb.append("${li.s("description") ?: li.s("name") ?: "Extra charge"}: $sign${rs(kotlin.math.abs(amount))}\n")
        }
    }
    val total = sale.d("grand_total").takeIf { it > 0 } ?: sale.d("total")
    sb.append("*Net Total: ${rs(total)}*\n")
    val paid = sale.d("paid").takeIf { sale.has("paid") } ?: sale.d("paid_amount")
    sb.append("Paid Amount: ${rs(paid.coerceAtMost(total))}\n")
    val due = if (sale.has("balance_due")) sale.d("balance_due") else sale.d("due")
    if (due > 0) sb.append("*Balance Due: ${rs(due)}*\n")
    sb.append("\nThank you for shopping with us!")
    return sb.toString()
}

/** Due reminder for a customer (server-computed due; no statement link/PIN). */
fun dueReminderWhatsAppText(name: String?, due: Double, storeName: String?, storePhone: String?): String {
    val sb = StringBuilder()
    sb.append("Hello ${name ?: "Customer"},\n\n")
    sb.append("This is a friendly reminder from ${storeName ?: "Anysoft ERP"}.\n")
    sb.append("Your outstanding balance is *${rs(due)}*.\n")
    sb.append("Please settle it at your earliest convenience.")
    if (!storePhone.isNullOrBlank()) sb.append("\nFor any questions, call us: $storePhone")
    sb.append("\n\nThank you!")
    return sb.toString()
}

/** Quotation message: shop, quotation no, items, total, validity. */
fun quotationWhatsAppText(q: JSONObject): String {
    val sb = StringBuilder()
    sb.append("*QUOTATION - ${storeNameOf(q)}*\n")
    sb.append("Quotation No: ${q.s("quotation_no") ?: q.s("quote_no") ?: "#${q.i("id")}"}\n")
    sb.append("Date: ${prettyDateTime(q.s("created_at"))}\n")
    q.s("customer_name")?.let { sb.append("Customer: $it\n") }
    val items = q.arr("items")
    if (items.isNotEmpty()) {
        sb.append("------------------------\n")
        items.forEach { li ->
            val qtyVal = li.d("quantity").takeIf { it > 0 } ?: li.d("qty")
            val total = li.d("total_price").takeIf { it > 0 }
                ?: li.d("total").takeIf { it > 0 }
                ?: (qtyVal * li.d("unit_price"))
            sb.append("• ${li.s("product_name") ?: li.s("name") ?: "-"} x${qty(qtyVal)} @ ${rs(li.d("unit_price"))} = ${rs(total)}\n")
        }
        sb.append("------------------------\n")
    }
    if (q.d("discount") > 0) sb.append("Discount: -${rs(q.d("discount"))}\n")
    val total = q.d("grand_total").takeIf { it > 0 } ?: q.d("total")
    sb.append("*Total: ${rs(total)}*\n")
    (q.s("valid_until") ?: q.s("expiry_date"))?.let {
        sb.append("Valid until: ${prettyDate(it)}\n")
    }
    sb.append("\nThank you! Please let us know if you would like to proceed.")
    return sb.toString()
}
