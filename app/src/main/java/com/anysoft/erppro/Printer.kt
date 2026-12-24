package com.anysoft.erppro

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ReceiptItem(
    val name: String,
    val qty: Double,
    val unitPrice: Double,
    val total: Double,
    val variantName: String? = null,
    val sku: String? = null,
    val serial: String? = null,
    val warranty: String? = null,
    /** "Batch B-101" / "Batch B-101 x2, Batch B-102 x1" when present. */
    val batchText: String? = null,
    /** Extra printed detail lines (repair job customer/problem/...). */
    val detailLines: List<String> = emptyList()
) {
    /** Product name with variant appended (variant "Default" is hidden). */
    val displayName: String
        get() {
            val v = variantName?.trim()
            return if (v.isNullOrBlank() || v.equals("Default", true) ||
                name.contains(v, ignoreCase = true)
            ) name else "$name - $v"
        }
}

/** Extra charge on an invoice (delivery, service, ...). */
data class ReceiptExtraCharge(
    val description: String,
    val amount: Double
)

data class ReceiptPayment(
    /** Raw method from the API: "1".."6" or "cash"/"card"/"bank"/"cheque"/"credit". */
    val method: String? = null,
    val methodName: String? = null,
    val amount: Double = 0.0,
    val bankName: String? = null,
    val chequeNo: String? = null
) {
    val isCredit: Boolean
        get() = method?.trim() == "6" ||
            (methodName ?: method ?: "").contains("credit", ignoreCase = true)

    /** e.g. "CASH:", "CARD (HNB):", "CHEQUE #123456:" */
    val label: String
        get() {
            val base = (methodName?.takeIf { it.isNotBlank() }
                ?: methodLabelFor(method)).trim().uppercase(Locale.US)
            val bank = bankName?.trim()?.takeIf { it.isNotBlank() }
            val cheque = chequeNo?.trim()?.takeIf { it.isNotBlank() }
            return when {
                base.contains("CHEQUE") || base.contains("CHECK") ->
                    if (cheque != null) "CHEQUE #$cheque:" else "CHEQUE:"
                bank != null && (base.contains("CARD") || base.contains("BANK")) ->
                    "$base ($bank):"
                else -> "$base:"
            }
        }
}

fun methodLabelFor(method: String?): String = when (method?.trim()?.lowercase(Locale.US)) {
    "1", "cash" -> "Cash"
    "2", "card" -> "Card"
    "3", "bank", "bank_transfer", "bank transfer" -> "Bank Transfer"
    "4", "cheque", "check" -> "Cheque"
    "6", "credit" -> "Credit"
    null, "" -> "Cash"
    else -> method.trim()
}

data class Receipt(
    val invoiceNo: String,
    val dateText: String,
    val customerName: String? = null,
    val items: List<ReceiptItem> = emptyList(),
    val subtotal: Double? = null,
    val discount: Double = 0.0,
    val total: Double = 0.0,
    val paid: Double = 0.0,
    val due: Double = 0.0,
    val change: Double = 0.0,
    // Store header / footer (API contract `store{...}`; defaults for old API).
    val storeName: String = DEFAULT_STORE_NAME,
    val storeAddress: String? = "Mawanella",
    val storePhone: String? = null,
    val storeEmail: String? = null,
    val footerMsg: String = DEFAULT_FOOTER_MSG,
    val currency: String = "Rs.",
    // Customer / salesman (API contract `customer{...}`, `salesman`).
    val customerPhone: String? = null,
    val customerAddress: String? = null,
    val customerEmail: String? = null,
    val salesman: String? = null,
    // Totals / payments (API contract).
    val tax: Double = 0.0,
    val payments: List<ReceiptPayment> = emptyList(),
    val paymentMethodName: String? = null,
    val extraCharges: List<ReceiptExtraCharge> = emptyList()
) {
    companion object {
        const val DEFAULT_STORE_NAME = "Anysoft Technologies"
        const val DEFAULT_FOOTER_MSG = "Thank you!\nPlease come again"
    }
}

data class PairedPrinter(val name: String, val address: String)

/** One laid-out 58mm line. [text] is already padded to 32 chars (16 if [big]). */
data class ReceiptLine(
    val text: String,
    val bold: Boolean = false,
    val big: Boolean = false,
    val centered: Boolean = false
)

/**
 * Build a [Receipt] from a sales-detail / POS-checkout JSON object following
 * the API contract (store/customer/salesman/items/payments/totals), degrading
 * gracefully when fields are missing (old API): store name and footer fall
 * back to the defaults, and caller-supplied fallbacks fill the rest.
 */
fun receiptFromInvoiceJson(
    o: JSONObject,
    fallbackItems: List<ReceiptItem> = emptyList(),
    fallbackCustomerName: String? = null,
    fallbackDateText: String? = null,
    fallbackPayments: List<ReceiptPayment> = emptyList(),
    fallbackSubtotal: Double? = null,
    fallbackDiscount: Double? = null,
    fallbackTotal: Double? = null,
    fallbackPaid: Double? = null,
    fallbackDue: Double? = null,
    fallbackChange: Double? = null,
    fallbackExtraCharges: List<ReceiptExtraCharge> = emptyList()
): Receipt {
    val store = o.optJSONObject("store")
    val customer = o.optJSONObject("customer")

    val items = o.arr("items").filter { li ->
        // items[] is every printed line; custom/extra/service lines are
        // appended from their own arrays below (no duplicates).
        li.s("line_type") !in listOf("custom", "extra_charge", "service", "repair")
    }.map { li ->
        val qty = li.d("quantity").takeIf { it > 0 } ?: li.d("qty")
        val unitPrice = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
        ReceiptItem(
            name = li.s("product_name") ?: li.s("name") ?: "-",
            qty = qty,
            unitPrice = unitPrice,
            total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
                .takeIf { it > 0 } ?: (qty * unitPrice),
            variantName = li.s("variant_name"),
            sku = li.s("sku"),
            serial = li.s("serial") ?: li.s("serial_number") ?: li.s("serial_no"),
            warranty = li.s("warranty") ?: li.s("warranty_period"),
            batchText = batchTextOf(saleLineBatches(li), qty)
        )
    }
    // Quick Sale lines come back as custom_items[] {description, qty,
    // unit_price}; they print as normal item rows after the products.
    val customItems = o.arr("custom_items").map { li ->
        val qty = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
        val unitPrice = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
        ReceiptItem(
            name = li.s("description") ?: li.s("name") ?: "-",
            qty = qty,
            unitPrice = unitPrice,
            total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
                .takeIf { it > 0 } ?: (qty * unitPrice)
        )
    }
    // Service lines print as normal item rows after custom items.
    val serviceItems = o.arr("service_items").map { li ->
        val qty = li.d("quantity").takeIf { it > 0 } ?: li.d("qty").takeIf { it > 0 } ?: 1.0
        val unitPrice = li.d("unit_price").takeIf { it > 0 } ?: li.d("price")
        ReceiptItem(
            name = li.s("name") ?: li.s("description") ?: "-",
            qty = qty,
            unitPrice = unitPrice,
            total = li.d("total_price").takeIf { it > 0 } ?: li.d("total")
                .takeIf { it > 0 } ?: (qty * unitPrice)
        )
    }
    // Repair job lines print with job/customer/problem details.
    val repairItems = o.arr("repair_items").map { li ->
        val amount = li.d("amount").takeIf { it > 0 }
            ?: li.d("total_price").takeIf { it > 0 } ?: li.d("unit_price")
        ReceiptItem(
            name = repairLineName(li),
            qty = 1.0,
            unitPrice = amount,
            total = amount,
            detailLines = repairDetailLines(li)
        )
    }
    val allItems = (items + customItems + serviceItems + repairItems)
        .ifEmpty { fallbackItems }
    val extraCharges = o.arr("extra_charges").map { li ->
        ReceiptExtraCharge(
            description = li.s("description") ?: li.s("name") ?: "Extra charge",
            amount = li.d("amount")
        )
    }.filter { it.amount != 0.0 }.ifEmpty { fallbackExtraCharges }

    val payments = o.arr("payments").map { pay ->
        ReceiptPayment(
            method = pay.s("method") ?: pay.s("payment_method"),
            methodName = pay.s("method_name") ?: pay.s("payment_method_name"),
            amount = pay.d("amount"),
            bankName = pay.s("bank_name") ?: pay.s("bank"),
            chequeNo = pay.s("cheque_no") ?: pay.s("cheque_number")
        )
    }.filter { it.amount > 0 }.ifEmpty { fallbackPayments }

    val discount = when {
        o.has("discount") -> o.d("discount")
        o.has("total_discount") -> o.d("total_discount")
        else -> fallbackDiscount ?: 0.0
    }
    val tax = when {
        o.has("tax_amount") -> o.d("tax_amount")
        o.has("tax") -> o.d("tax")
        else -> 0.0
    }
    val total = when {
        o.has("grand_total") -> o.d("grand_total")
        o.has("total") -> o.d("total")
        else -> fallbackTotal ?: 0.0
    }
    val paid = when {
        o.has("paid_amount") -> o.d("paid_amount")
        o.has("paid") -> o.d("paid")
        payments.isNotEmpty() -> payments.filter { !it.isCredit }.sumOf { it.amount }
        else -> fallbackPaid ?: 0.0
    }
    val due = when {
        o.has("balance_due") -> o.d("balance_due")
        o.has("due") -> o.d("due")
        else -> fallbackDue ?: (total - paid).coerceAtLeast(0.0)
    }
    val change = when {
        o.has("change_amount") -> o.d("change_amount")
        o.has("change") -> o.d("change")
        else -> fallbackChange ?: 0.0
    }
    val subtotal = when {
        o.has("subtotal") -> o.d("subtotal")
        fallbackSubtotal != null -> fallbackSubtotal
        else -> (total + discount - tax).coerceAtLeast(0.0)
    }

    return Receipt(
        invoiceNo = o.s("invoice_no") ?: o.s("invoice_number")
            ?: "#${o.i("id").takeIf { it > 0 } ?: o.i("invoice_id")}",
        dateText = o.s("created_at")?.let { prettyDateTime(it) }
            ?: fallbackDateText
            ?: prettyDateTime(null),
        customerName = customer?.s("name") ?: o.s("customer_name")
            ?: fallbackCustomerName,
        items = allItems,
        subtotal = subtotal,
        discount = discount,
        total = total,
        paid = paid,
        due = due,
        change = change,
        storeName = store?.s("store_name") ?: store?.s("name")
            ?: o.s("store_name") ?: Receipt.DEFAULT_STORE_NAME,
        // Respect a blank address from a present store object; only the
        // old-API (no store object) case keeps the previous "Mawanella".
        storeAddress = if (store != null) store.s("address")
            else o.s("store_address") ?: "Mawanella",
        storePhone = store?.s("phone") ?: o.s("store_phone"),
        storeEmail = store?.s("email") ?: o.s("store_email"),
        footerMsg = store?.s("invoice_footer_msg") ?: store?.s("footer_msg")
            ?: store?.s("footer") ?: o.s("invoice_footer_msg")
            ?: Receipt.DEFAULT_FOOTER_MSG,
        currency = store?.s("currency") ?: o.s("currency") ?: "Rs.",
        customerPhone = customer?.s("phone") ?: o.s("customer_phone") ?: o.s("phone"),
        customerAddress = customer?.s("address") ?: o.s("customer_address"),
        customerEmail = customer?.s("email") ?: o.s("customer_email"),
        salesman = o.s("salesman") ?: o.optJSONObject("salesman")?.s("name")
            ?: o.s("salesman_name") ?: o.s("created_by_name") ?: o.s("user_name"),
        tax = tax,
        payments = payments,
        paymentMethodName = o.s("payment_method_name")
            ?: o.s("payment_method")?.let { methodLabelFor(it) },
        extraCharges = extraCharges
    )
}

/**
 * Bluetooth ESC/POS thermal printing for 58mm printers (32 chars/line),
 * e.g. GOOJPRT PT-210. Connects via the standard SPP UUID first and falls
 * back to a reflective RFCOMM channel-1 socket (the PT-210 refuses the
 * standard SPP service record on some firmware).
 *
 * The layout mirrors the web ERP 58mm invoice. The same [receiptLines]
 * drive both the printed bytes and the on-screen preview, so they match.
 */
object Printer {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    const val WIDTH = 32
    private const val BIG_WIDTH = 16 // double-width chars per line

    fun hasBluetoothPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun adapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun pairedDevices(context: Context): List<PairedPrinter> {
        if (!hasBluetoothPermission(context)) return emptyList()
        val adapter = adapter(context) ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty().map {
                PairedPrinter(it.name ?: "Bluetooth device", it.address)
            }.sortedBy { it.name.lowercase() }
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    fun isBluetoothOn(context: Context): Boolean = adapter(context)?.isEnabled == true

    @SuppressLint("MissingPermission")
    private fun connect(context: Context, address: String): BluetoothSocket {
        val adapter = adapter(context)
            ?: throw Exception("Bluetooth is not available on this phone.")
        if (!adapter.isEnabled) throw Exception("Bluetooth is off. Turn it on and try again.")
        val device: BluetoothDevice = adapter.getRemoteDevice(address)
        try {
            adapter.cancelDiscovery()
        } catch (e: Exception) {
            // discovery cancel is best effort
        }
        // 1) Standard SPP service UUID.
        try {
            val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.connect()
            return socket
        } catch (e: Exception) {
            // fall through to channel-1 fallback (PT-210 pattern)
        }
        // 2) Reflective RFCOMM channel 1.
        try {
            val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            val socket = method.invoke(device, 1) as BluetoothSocket
            socket.connect()
            return socket
        } catch (e: Exception) {
            throw Exception(
                "Could not connect to the printer. Check it is switched on, " +
                    "paired in phone Bluetooth settings, and nearby."
            )
        }
    }

    suspend fun printReceipt(context: Context, receipt: Receipt) {
        val address = Prefs.printerAddress
            ?: throw Exception("No printer selected. Go to More > Settings & Printer and pick your printer.")
        if (!hasBluetoothPermission(context)) {
            throw Exception("Bluetooth permission is needed to print. Allow it when asked, or in phone Settings > Apps > Anysoft ERP.")
        }
        val bytes = buildReceiptBytes(receipt)
        withContext(Dispatchers.IO) {
            val socket = connect(context, address)
            try {
                val out: OutputStream = socket.outputStream
                out.write(bytes)
                out.flush()
                // Give the printer time to receive before closing.
                delay(600)
            } finally {
                try {
                    socket.close()
                } catch (e: Exception) {
                    // already closed
                }
            }
        }
    }

    suspend fun printTest(context: Context) {
        val now = SimpleDateFormat("dd MMM yyyy, h:mm a", Locale.US).format(Date())
        printReceipt(
            context,
            Receipt(
                invoiceNo = "TEST PRINT",
                dateText = now,
                items = listOf(ReceiptItem("Printer test OK", 1.0, 0.0, 0.0)),
                total = 0.0, paid = 0.0, due = 0.0
            )
        )
    }

    // ---- 58mm layout (32 chars), shared by print + on-screen preview ----

    private fun money(v: Double): String = String.format(Locale.US, "%,.2f", v)

    private fun clean(text: String): String = text
        .replace('\u2019', '\'').replace('\u2018', '\'')
        .replace('\u201C', '"').replace('\u201D', '"')
        .replace("\u2013", "-").replace("\u2014", "-")
        .replace(Regex("[\\t ]+"), " ")
        .trim()

    /** Word-boundary wrap. A single word longer than [width] is hard-split
     *  only as a last resort (nothing else fits it on the paper). */
    private fun wrap(text: String, width: Int = WIDTH): List<String> {
        val words = clean(text).split(" ").filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val lines = mutableListOf<String>()
        var current = ""
        for (word in words) {
            var w = word
            while (w.length > width) {
                if (current.isNotEmpty()) {
                    lines.add(current); current = ""
                }
                lines.add(w.substring(0, width))
                w = w.substring(width)
            }
            current = when {
                current.isEmpty() -> w
                current.length + 1 + w.length <= width -> "$current $w"
                else -> {
                    lines.add(current); w
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private fun centerPad(text: String, width: Int = WIDTH): String {
        val t = text.take(width)
        val pad = ((width - t.length) / 2).coerceAtLeast(0)
        return " ".repeat(pad) + t
    }

    /** Left label + right amount on one 32-char line; a long label wraps
     *  at word boundaries and the amount goes right-aligned below it. */
    private fun amountLines(
        label: String,
        amount: String,
        bold: Boolean = false
    ): List<ReceiptLine> {
        val l = " ".repeat(label.length - label.trimStart().length) + clean(label)
        return if (l.length + 1 + amount.length <= WIDTH) {
            val spaces = WIDTH - l.length - amount.length
            listOf(ReceiptLine(l + " ".repeat(spaces) + amount, bold = bold))
        } else {
            wrap(l).map { ReceiptLine(it, bold = bold) } +
                ReceiptLine(amount.padStart(WIDTH), bold = bold)
        }
    }

    fun receiptLines(r: Receipt): List<ReceiptLine> {
        val lines = mutableListOf<ReceiptLine>()
        fun add(text: String, bold: Boolean = false, big: Boolean = false, centered: Boolean = false) {
            lines.add(ReceiptLine(text, bold, big, centered))
        }
        fun separator() = add("-".repeat(WIDTH))
        fun centeredWrapped(text: String?, bold: Boolean = false) {
            text?.takeIf { it.isNotBlank() }?.let { t ->
                t.split("\n").forEach { part ->
                    wrap(part).forEach { add(centerPad(it), bold = bold, centered = true) }
                }
            }
        }
        fun leftWrapped(text: String?, bold: Boolean = false) {
            text?.takeIf { it.isNotBlank() }?.let { t ->
                wrap(t).forEach { add(it, bold = bold) }
            }
        }

        // Store name: uppercase, bold, centered, never split mid-word.
        // Double-size when it fits 16 chars; otherwise pack whole words
        // into double-size lines (ANYSOFT / TECHNOLOGIES); only a single
        // word longer than 16 chars falls back to normal-size bold.
        val storeName = clean(r.storeName).uppercase(Locale.US)
            .ifBlank { Receipt.DEFAULT_STORE_NAME.uppercase(Locale.US) }
        val nameWords = storeName.split(" ").filter { it.isNotEmpty() }
        when {
            storeName.length <= BIG_WIDTH ->
                add(centerPad(storeName, BIG_WIDTH), bold = true, big = true, centered = true)
            nameWords.all { it.length <= BIG_WIDTH } -> {
                var current = ""
                for (word in nameWords) {
                    current = when {
                        current.isEmpty() -> word
                        current.length + 1 + word.length <= BIG_WIDTH -> "$current $word"
                        else -> {
                            add(centerPad(current, BIG_WIDTH), bold = true, big = true, centered = true)
                            word
                        }
                    }
                }
                if (current.isNotEmpty()) {
                    add(centerPad(current, BIG_WIDTH), bold = true, big = true, centered = true)
                }
            }
            else -> wrap(storeName).forEach {
                add(centerPad(it), bold = true, centered = true)
            }
        }
        centeredWrapped(r.storeAddress)
        r.storePhone?.takeIf { it.isNotBlank() }?.let { centeredWrapped("Tel: ${clean(it)}") }
        r.storeEmail?.takeIf { it.isNotBlank() }?.let { centeredWrapped(clean(it)) }

        separator()
        wrap("INV: ${clean(r.invoiceNo)}").forEach {
            add(centerPad(it), bold = true, centered = true)
        }
        separator()
        leftWrapped("Date: ${r.dateText}")
        leftWrapped("Cust: ${r.customerName?.takeIf { it.isNotBlank() } ?: "Walk-in Customer"}")
        r.customerPhone?.takeIf { it.isNotBlank() }?.let { leftWrapped("Phone: ${clean(it)}") }
        r.salesman?.takeIf { it.isNotBlank() }?.let { leftWrapped("Salesman: ${clean(it)}") }

        separator()
        lines.addAll(amountLines("Item", "Amt", bold = true))
        for (item in r.items) {
            leftWrapped(item.displayName, bold = true)
            lines.addAll(
                amountLines(" ${qty(item.qty)} x ${money(item.unitPrice)}", money(item.total))
            )
            item.serial?.takeIf { it.isNotBlank() }?.let { leftWrapped("S/N: ${clean(it)}") }
            item.batchText?.takeIf { it.isNotBlank() }?.let { leftWrapped(clean(it)) }
            item.detailLines.forEach { leftWrapped(clean(it)) }
            item.warranty?.takeIf { it.isNotBlank() }?.let { leftWrapped("Warranty: ${clean(it)}") }
        }

        separator()
        val subtotal = r.subtotal
            ?: (r.total + r.discount - r.tax).coerceAtLeast(0.0)
        lines.addAll(amountLines("Subtotal", money(subtotal)))
        if (r.discount > 0) lines.addAll(amountLines("Discount", "-" + money(r.discount)))
        if (r.tax > 0) lines.addAll(amountLines("Tax", "+" + money(r.tax)))
        r.extraCharges.forEach { charge ->
            val sign = if (charge.amount >= 0) "+" else "-"
            lines.addAll(
                amountLines(
                    clean(charge.description).ifBlank { "Extra charge" },
                    sign + money(kotlin.math.abs(charge.amount))
                )
            )
        }
        val currency = clean(r.currency).ifBlank { "Rs." }
        lines.addAll(amountLines("TOTAL", "$currency ${money(r.total)}", bold = true))

        val paidRows = r.payments.filter { !it.isCredit && it.amount > 0 }
        if (paidRows.isNotEmpty()) {
            paidRows.forEach { lines.addAll(amountLines(it.label, money(it.amount))) }
        } else if (r.paid > 0) {
            val method = (r.paymentMethodName?.takeIf { it.isNotBlank() } ?: "Cash")
                .uppercase(Locale.US)
            lines.addAll(amountLines("Paid ($method):", money(r.paid)))
        }
        if (r.due > 0.005) {
            lines.addAll(amountLines("CREDIT DUE:", money(r.due), bold = true))
        }
        if (r.change > 0.005) {
            lines.addAll(amountLines("Change Return:", money(r.change)))
        }

        separator()
        centeredWrapped(r.footerMsg.ifBlank { Receipt.DEFAULT_FOOTER_MSG })
        return lines
    }

    /** Plain-text rendering of the receipt (big lines shown at 16 chars). */
    fun receiptPlainText(r: Receipt): String =
        receiptLines(r).joinToString("\n") { it.text.trimEnd() }

    fun buildReceiptBytes(r: Receipt): ByteArray {
        val esc = "\u001B"
        val gs = "\u001D"
        val sb = StringBuilder()
        sb.append(esc).append("@") // initialize
        sb.append(esc).append("a").append(0.toChar()) // left (padding is baked in)
        var bold = false
        var big = false
        for (line in receiptLines(r)) {
            if (line.bold != bold) {
                sb.append(esc).append("E").append(if (line.bold) 1.toChar() else 0.toChar())
                bold = line.bold
            }
            if (line.big != big) {
                // GS ! 0x11 = double width + double height, 0x00 = normal.
                sb.append(gs).append("!").append(if (line.big) 0x11.toChar() else 0.toChar())
                big = line.big
            }
            sb.append(line.text.trimEnd()).append("\n")
        }
        if (bold) sb.append(esc).append("E").append(0.toChar())
        if (big) sb.append(gs).append("!").append(0.toChar())
        sb.append("\n\n\n")
        sb.append(gs).append("V").append(66.toChar()).append(0.toChar()) // feed + partial cut
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
}
