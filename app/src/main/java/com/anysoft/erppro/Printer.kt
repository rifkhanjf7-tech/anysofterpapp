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
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ReceiptItem(
    val name: String,
    val qty: Double,
    val unitPrice: Double,
    val total: Double
)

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
    val change: Double = 0.0
)

data class PairedPrinter(val name: String, val address: String)

/**
 * Bluetooth ESC/POS thermal printing for 58mm printers (32 chars/line),
 * e.g. GOOJPRT PT-210. Connects via the standard SPP UUID first and falls
 * back to a reflective RFCOMM channel-1 socket (the PT-210 refuses the
 * standard SPP service record on some firmware).
 */
object Printer {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val WIDTH = 32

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

    // ---- ESC/POS layout (58mm, 32 chars) ----

    private fun center(text: String): String {
        val t = text.take(WIDTH)
        val pad = (WIDTH - t.length) / 2
        return " ".repeat(pad.coerceAtLeast(0)) + t
    }

    private fun row(left: String, right: String): String {
        val r = right.take(WIDTH)
        val l = left.take((WIDTH - r.length - 1).coerceAtLeast(0))
        val spaces = (WIDTH - l.length - r.length).coerceAtLeast(1)
        return l + " ".repeat(spaces) + r
    }

    private fun money(v: Double): String = String.format(Locale.US, "%,.2f", v)

    private fun wrapName(name: String): List<String> {
        val clean = name.replace(Regex("\\s+"), " ").trim()
        if (clean.length <= WIDTH) return listOf(clean)
        val lines = mutableListOf<String>()
        var rest = clean
        while (rest.length > WIDTH) {
            var cut = rest.lastIndexOf(' ', WIDTH)
            if (cut <= 0) cut = WIDTH
            lines.add(rest.substring(0, cut).trim())
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) lines.add(rest)
        return lines
    }

    fun buildReceiptBytes(r: Receipt): ByteArray {
        val sb = StringBuilder()
        fun line(text: String = "") {
            sb.append(text).append("\n")
        }
        val esc = "\u001B"
        val gs = "\u001D"
        sb.append(esc).append("@") // initialize
        sb.append(esc).append("a").append(1.toChar()) // center
        sb.append(esc).append("E").append(1.toChar()) // bold on
        sb.append(gs).append("!").append(0x11.toChar()) // double width+height
        line("Anysoft Technologies")
        sb.append(gs).append("!").append(0.toChar()) // normal size
        sb.append(esc).append("E").append(0.toChar()) // bold off
        line("Mawanella")
        sb.append(esc).append("a").append(0.toChar()) // left
        line("-".repeat(WIDTH))
        line(row("Invoice:", r.invoiceNo))
        line(row("Date:", r.dateText))
        r.customerName?.takeIf { it.isNotBlank() }?.let { line(row("Customer:", it)) }
        line("-".repeat(WIDTH))
        for (item in r.items) {
            wrapName(item.name).forEach { line(it) }
            line(row("  ${qty(item.qty)} x ${money(item.unitPrice)}", money(item.total)))
        }
        line("-".repeat(WIDTH))
        r.subtotal?.let { if (r.discount > 0) line(row("Subtotal", money(it))) }
        if (r.discount > 0) line(row("Discount", "-" + money(r.discount)))
        sb.append(esc).append("E").append(1.toChar())
        line(row("TOTAL", money(r.total)))
        sb.append(esc).append("E").append(0.toChar())
        line(row("Paid", money(r.paid)))
        if (r.due > 0) line(row("Due", money(r.due)))
        if (r.change > 0) line(row("Change", money(r.change)))
        line("-".repeat(WIDTH))
        sb.append(esc).append("a").append(1.toChar()) // center
        line("Thank you!")
        line("Please come again")
        sb.append(esc).append("a").append(0.toChar())
        line()
        line()
        line()
        sb.append(gs).append("V").append(66.toChar()).append(0.toChar()) // feed + partial cut
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
}
