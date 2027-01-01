@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Invoice print/share settings (v3.1), stored server-side as store_settings
 * keys and shared with web Store Settings. Font sizes are invoice-image px;
 * web print scales them, thermal maps them to double-size thresholds.
 */
data class InvoiceSettings(
    val showLogo: Boolean = true,
    val logoSize: Int = 116,
    val storeNameFont: Int = 48,
    val sloganFont: Int = 30,
    val itemFont: Int = 34,
    val totalFont: Int = 44,
    val paperSize: String = "80mm", // 58mm | 80mm | A4
    val showPhone: Boolean = true,
    val showEmail: Boolean = true,
    val showAddress: Boolean = true,
    val showQr: Boolean = true,
    val showPaidStamp: Boolean = true,
    val footer: String = "",
    // v4.7 full invoice customization (all default ON = old behaviour)
    val showStoreName: Boolean = true,
    val showSlogan: Boolean = true,
    val showCustomer: Boolean = true,
    val showCustomerPhone: Boolean = true,
    val showCustomerAddress: Boolean = true,
    val showCustomerEmail: Boolean = true,
    val showSalesman: Boolean = true,
    val showDate: Boolean = true,
    val showSerial: Boolean = true,
    val showBatch: Boolean = true,
    val showWarranty: Boolean = true,
    val showSku: Boolean = true,
    val showQty: Boolean = true,
    val showUnitPrice: Boolean = true,
    val showSubtotal: Boolean = true,
    val showDiscount: Boolean = true,
    val showTax: Boolean = true,
    val showExtraCharges: Boolean = true,
    val showPayments: Boolean = true,
    val showBalance: Boolean = true,
    val showFooter: Boolean = true,
    val showThankYou: Boolean = true,
    val headerText: String = "",
    val thankYouText: String = "Thank you for shopping with us!",
    val bodyFont: Int = 30,
    val primaryColor: String = "#062A6E",
    val accentColor: String = "#F5A623"
) {
    /** Thermal chars per line for the chosen paper (A4 prints via PDF). */
    val thermalWidth: Int get() = if (paperSize == "58mm") 32 else 48

    fun toJson(): JSONObject = JSONObject()
        .put("show_logo", showLogo)
        .put("logo_size", logoSize)
        .put("store_name_font", storeNameFont)
        .put("slogan_font", sloganFont)
        .put("item_font", itemFont)
        .put("total_font", totalFont)
        .put("paper_size", paperSize)
        .put("show_phone", showPhone)
        .put("show_email", showEmail)
        .put("show_address", showAddress)
        .put("show_qr", showQr)
        .put("show_paid_stamp", showPaidStamp)
        .put("footer", footer)
        .put("show_store_name", showStoreName)
        .put("show_slogan", showSlogan)
        .put("show_customer", showCustomer)
        .put("show_customer_phone", showCustomerPhone)
        .put("show_customer_address", showCustomerAddress)
        .put("show_customer_email", showCustomerEmail)
        .put("show_salesman", showSalesman)
        .put("show_date", showDate)
        .put("show_serial", showSerial)
        .put("show_batch", showBatch)
        .put("show_warranty", showWarranty)
        .put("show_sku", showSku)
        .put("show_qty", showQty)
        .put("show_unit_price", showUnitPrice)
        .put("show_subtotal", showSubtotal)
        .put("show_discount", showDiscount)
        .put("show_tax", showTax)
        .put("show_extra_charges", showExtraCharges)
        .put("show_payments", showPayments)
        .put("show_balance", showBalance)
        .put("show_footer", showFooter)
        .put("show_thank_you", showThankYou)
        .put("header_text", headerText)
        .put("thank_you_text", thankYouText)
        .put("body_font", bodyFont)
        .put("primary_color", primaryColor)
        .put("accent_color", accentColor)

    companion object {
        fun fromJson(o: JSONObject?): InvoiceSettings {
            if (o == null) return InvoiceSettings()
            fun bool(key: String, default: Boolean) =
                if (o.has(key) && !o.isNull(key)) o.b(key) else default
            fun int(key: String, default: Int, min: Int, max: Int) =
                (if (o.has(key) && !o.isNull(key)) o.i(key) else default)
                    .coerceIn(min, max)
            val paper = o.s("paper_size")?.lowercase()
            return InvoiceSettings(
                showLogo = bool("show_logo", true),
                logoSize = int("logo_size", 116, 60, 200),
                storeNameFont = int("store_name_font", 48, 28, 72),
                sloganFont = int("slogan_font", 30, 18, 48),
                itemFont = int("item_font", 34, 24, 48),
                totalFont = int("total_font", 44, 28, 64),
                paperSize = when (paper) {
                    "58mm" -> "58mm"
                    "a4" -> "A4"
                    else -> "80mm"
                },
                showPhone = bool("show_phone", true),
                showEmail = bool("show_email", true),
                showAddress = bool("show_address", true),
                showQr = bool("show_qr", true),
                showPaidStamp = bool("show_paid_stamp", true),
                footer = o.s("footer") ?: "",
                showStoreName = bool("show_store_name", true),
                showSlogan = bool("show_slogan", true),
                showCustomer = bool("show_customer", true),
                showCustomerPhone = bool("show_customer_phone", true),
                showCustomerAddress = bool("show_customer_address", true),
                showCustomerEmail = bool("show_customer_email", true),
                showSalesman = bool("show_salesman", true),
                showDate = bool("show_date", true),
                showSerial = bool("show_serial", true),
                showBatch = bool("show_batch", true),
                showWarranty = bool("show_warranty", true),
                showSku = bool("show_sku", true),
                showQty = bool("show_qty", true),
                showUnitPrice = bool("show_unit_price", true),
                showSubtotal = bool("show_subtotal", true),
                showDiscount = bool("show_discount", true),
                showTax = bool("show_tax", true),
                showExtraCharges = bool("show_extra_charges", true),
                showPayments = bool("show_payments", true),
                showBalance = bool("show_balance", true),
                showFooter = bool("show_footer", true),
                showThankYou = bool("show_thank_you", true),
                headerText = o.s("header_text") ?: "",
                thankYouText = o.s("thank_you_text")?.takeIf { it.isNotBlank() }
                    ?: "Thank you for shopping with us!",
                bodyFont = int("body_font", 30, 24, 40),
                primaryColor = o.s("primary_color")?.takeIf {
                    it.matches(Regex("#[0-9A-Fa-f]{6}"))
                } ?: "#062A6E",
                accentColor = o.s("accent_color")?.takeIf {
                    it.matches(Regex("#[0-9A-Fa-f]{6}"))
                } ?: "#F5A623"
            )
        }

        /** From a sale/quotation/product payload: store.invoice_settings. */
        fun fromPayload(o: JSONObject): InvoiceSettings =
            fromJson(o.optJSONObject("store")?.optJSONObject("invoice_settings")
                ?: o.optJSONObject("invoice_settings"))
    }
}

/** Sample doc used by the settings preview (real store identity if known). */
fun sampleInvoiceDoc(settings: InvoiceSettings, store: JSONObject? = null): InvoiceDoc =
    InvoiceDoc(
        title = "INVOICE",
        storeName = store?.s("store_name") ?: "Anysoft",
        storeAddress = store?.s("address") ?: "Blue Water Complex, Mawanella",
        storePhone = store?.s("phone") ?: "+94 75 456 7774",
        storeEmail = store?.s("email") ?: "anysoftgsm@gmail.com",
        footer = settings.footer.ifBlank { store?.s("invoice_footer_msg") } ?: "",
        docNoLabel = "Invoice No",
        docNo = "INV-20261226-1001",
        dateText = "26 Dec 2026, 3:50 PM",
        customerName = "Walking Customer",
        customerPhone = "075 456 7774",
        customerAddress = "Mawanella",
        customerEmail = "customer@example.com",
        salesman = "Admin",
        lines = listOf(
            InvoiceDocLine(
                "Sample Item", qty = 1.0, unitPrice = 1500.0, total = 1500.0,
                serial = "SN123456", batch = "Batch B-101",
                warranty = "365 days", sku = "890123456789"
            ),
            InvoiceDocLine("Service Charge Item", detail = "Service", qty = 2.0, unitPrice = 500.0, total = 1000.0)
        ),
        subtotal = 2600.0,
        discount = 100.0,
        tax = 0.0,
        extraCharges = emptyList(),
        total = 2500.0,
        paid = 2500.0,
        due = 0.0,
        logoUrl = store?.s("logo_url"),
        storeTagline = store?.s("site_tagline") ?: "Technologies",
        settings = settings
    )

@Composable
private fun SettingSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold)
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun SettingSlider(
    label: String, value: Int, min: Int, max: Int, enabled: Boolean,
    onChange: (Int) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold)
            Text("$value", color = Blue, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(),
            enabled = enabled
        )
    }
}

private val InvoiceColourPresets = listOf(
    "#062A6E", "#0B63E5", "#0F766E", "#15803D", "#7C3AED",
    "#B91C1C", "#111827", "#F5A623", "#E11D48", "#0891B2"
)

@Composable
private fun ColourRow(
    label: String, value: String, enabled: Boolean, onChange: (String) -> Unit
) {
    Text(label, color = Ink, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(6.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InvoiceColourPresets.forEach { hex ->
            val selected = value.equals(hex, ignoreCase = true)
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        try {
                            Color(android.graphics.Color.parseColor(hex))
                        } catch (e: Exception) {
                            Color.Gray
                        }
                    )
                    .border(
                        if (selected) 3.dp else 1.dp,
                        if (selected) Blue else Color(0xFFCBD5E1),
                        CircleShape
                    )
                    .clickable(enabled = enabled) { onChange(hex) }
            )
        }
    }
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            val v = raw.trim().uppercase()
            if (v.matches(Regex("#[0-9A-F]{0,6}"))) onChange(v)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("$label hex (e.g. #062A6E)") },
        singleLine = true,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp)
    )
}

/**
 * Invoice Settings page: loads settings/invoice, edits with a live invoice
 * preview, saves back (manage_store_settings; read-only without it).
 * Same settings are editable in web Store Settings.
 */
@Composable
fun InvoiceSettingsScreen() {
    var settings by remember { mutableStateOf(InvoiceSettings()) }
    var store by remember { mutableStateOf<JSONObject?>(null) }
    var canEdit by remember { mutableStateOf(hasPerm("manage_store_settings")) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            val data = Api.getRoute("settings/invoice") as? JSONObject
            if (data != null) {
                settings = InvoiceSettings.fromJson(data.optJSONObject("invoice_settings"))
                store = data.optJSONObject("store")
                if (data.has("can_edit")) canEdit = data.b("can_edit")
            }
        } catch (e: Exception) {
            message = e.message ?: "Could not load invoice settings."
            messageIsError = true
        } finally {
            loading = false
        }
    }

    val previewBitmap = remember(settings, store) {
        try {
            renderInvoiceBitmap(sampleInvoiceDoc(settings, store))
        } catch (e: Exception) {
            null
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        if (message != null) {
            item { MessageBanner(message, messageIsError) }
        }
        if (loading) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator(color = Blue)
                }
            }
        }
        if (!canEdit) {
            item {
                MessageBanner(
                    "You can view these settings, but saving needs the Manage Store Settings permission.",
                    isError = false
                )
            }
        }
        item { SectionTitle("Invoice preview") }
        item {
            AppCard {
                Column {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Invoice preview",
                            modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Paper: ${settings.paperSize}. Preview updates as you change settings below. " +
                            "Thermal print uses ${settings.thermalWidth} characters per line.",
                        color = Grey, fontSize = 13.sp
                    )
                }
            }
        }
        item { SectionTitle("Logo & fonts") }
        item {
            AppCard {
                Column {
                    SettingSwitch("Show logo", settings.showLogo, canEdit) {
                        settings = settings.copy(showLogo = it)
                    }
                    SettingSlider("Logo size", settings.logoSize, 60, 200, canEdit && settings.showLogo) {
                        settings = settings.copy(logoSize = it)
                    }
                    SettingSlider("Store name font", settings.storeNameFont, 28, 72, canEdit) {
                        settings = settings.copy(storeNameFont = it)
                    }
                    SettingSlider("Slogan font", settings.sloganFont, 18, 48, canEdit) {
                        settings = settings.copy(sloganFont = it)
                    }
                    SettingSlider("Item font", settings.itemFont, 24, 48, canEdit) {
                        settings = settings.copy(itemFont = it)
                    }
                    SettingSlider("Total font", settings.totalFont, 28, 64, canEdit) {
                        settings = settings.copy(totalFont = it)
                    }
                    SettingSlider("Body / meta font", settings.bodyFont, 24, 40, canEdit) {
                        settings = settings.copy(bodyFont = it)
                    }
                }
            }
        }
        item { SectionTitle("Paper size") }
        item {
            AppCard {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("58mm", "80mm", "A4").forEach { paper ->
                        FilterChip(
                            selected = settings.paperSize == paper,
                            onClick = { if (canEdit) settings = settings.copy(paperSize = paper) },
                            label = { Text(paper) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Blue,
                                selectedLabelColor = Color.White,
                                containerColor = Color.White
                            )
                        )
                    }
                }
            }
        }
        item { SectionTitle("Show on invoice — header & store") }
        item {
            AppCard {
                Column {
                    SettingSwitch("Store name", settings.showStoreName, canEdit) {
                        settings = settings.copy(showStoreName = it)
                    }
                    SettingSwitch("Slogan / tagline", settings.showSlogan, canEdit) {
                        settings = settings.copy(showSlogan = it)
                    }
                    SettingSwitch("Address", settings.showAddress, canEdit) {
                        settings = settings.copy(showAddress = it)
                    }
                    SettingSwitch("Phone", settings.showPhone, canEdit) {
                        settings = settings.copy(showPhone = it)
                    }
                    SettingSwitch("Email", settings.showEmail, canEdit) {
                        settings = settings.copy(showEmail = it)
                    }
                    SettingSwitch("Logo", settings.showLogo, canEdit) {
                        settings = settings.copy(showLogo = it)
                    }
                    SettingSwitch("QR code", settings.showQr, canEdit) {
                        settings = settings.copy(showQr = it)
                    }
                }
            }
        }
        item { SectionTitle("Show on invoice — customer & meta") }
        item {
            AppCard {
                Column {
                    SettingSwitch("Date", settings.showDate, canEdit) {
                        settings = settings.copy(showDate = it)
                    }
                    SettingSwitch("Customer", settings.showCustomer, canEdit) {
                        settings = settings.copy(showCustomer = it)
                    }
                    SettingSwitch("Customer phone", settings.showCustomerPhone, canEdit) {
                        settings = settings.copy(showCustomerPhone = it)
                    }
                    SettingSwitch("Customer address", settings.showCustomerAddress, canEdit) {
                        settings = settings.copy(showCustomerAddress = it)
                    }
                    SettingSwitch("Customer email", settings.showCustomerEmail, canEdit) {
                        settings = settings.copy(showCustomerEmail = it)
                    }
                    SettingSwitch("Salesman / cashier", settings.showSalesman, canEdit) {
                        settings = settings.copy(showSalesman = it)
                    }
                }
            }
        }
        item { SectionTitle("Show on invoice — item columns") }
        item {
            AppCard {
                Column {
                    SettingSwitch("Serial / IMEI (S/N)", settings.showSerial, canEdit) {
                        settings = settings.copy(showSerial = it)
                    }
                    SettingSwitch("Batch", settings.showBatch, canEdit) {
                        settings = settings.copy(showBatch = it)
                    }
                    SettingSwitch("Warranty", settings.showWarranty, canEdit) {
                        settings = settings.copy(showWarranty = it)
                    }
                    SettingSwitch("SKU / barcode", settings.showSku, canEdit) {
                        settings = settings.copy(showSku = it)
                    }
                    SettingSwitch("Qty column", settings.showQty, canEdit) {
                        settings = settings.copy(showQty = it)
                    }
                    SettingSwitch("Unit price / rate", settings.showUnitPrice, canEdit) {
                        settings = settings.copy(showUnitPrice = it)
                    }
                }
            }
        }
        item { SectionTitle("Show on invoice — totals & footer") }
        item {
            AppCard {
                Column {
                    SettingSwitch("Subtotal", settings.showSubtotal, canEdit) {
                        settings = settings.copy(showSubtotal = it)
                    }
                    SettingSwitch("Discount", settings.showDiscount, canEdit) {
                        settings = settings.copy(showDiscount = it)
                    }
                    SettingSwitch("Tax", settings.showTax, canEdit) {
                        settings = settings.copy(showTax = it)
                    }
                    SettingSwitch("Extra charges", settings.showExtraCharges, canEdit) {
                        settings = settings.copy(showExtraCharges = it)
                    }
                    SettingSwitch("Paid / payment rows", settings.showPayments, canEdit) {
                        settings = settings.copy(showPayments = it)
                    }
                    SettingSwitch("Balance due / change", settings.showBalance, canEdit) {
                        settings = settings.copy(showBalance = it)
                    }
                    SettingSwitch("PAID stamp", settings.showPaidStamp, canEdit) {
                        settings = settings.copy(showPaidStamp = it)
                    }
                    SettingSwitch("Thank-you line", settings.showThankYou, canEdit) {
                        settings = settings.copy(showThankYou = it)
                    }
                    SettingSwitch("Footer text", settings.showFooter, canEdit) {
                        settings = settings.copy(showFooter = it)
                    }
                }
            }
        }
        item { SectionTitle("Header & footer text") }
        item {
            AppCard {
                Column {
                    OutlinedTextField(
                        value = settings.headerText,
                        onValueChange = { settings = settings.copy(headerText = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Header text (above store name)") },
                        placeholder = { Text("e.g. TAX INVOICE / Welcome") },
                        enabled = canEdit,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = settings.thankYouText,
                        onValueChange = { settings = settings.copy(thankYouText = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Thank-you text") },
                        placeholder = { Text("Thank you for shopping with us!") },
                        enabled = canEdit && settings.showThankYou,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = settings.footer,
                        onValueChange = { settings = settings.copy(footer = it) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Invoice footer") },
                        placeholder = { Text("Goods once sold are not returnable.") },
                        enabled = canEdit && settings.showFooter,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Applies to preview, thermal print, A4, PDF and WhatsApp. " +
                            "Thermal 58/80mm always prints black & white, compact (paper saving).",
                        color = Grey, fontSize = 13.sp
                    )
                }
            }
        }
        item { SectionTitle("A4 colours") }
        item {
            AppCard {
                Column {
                    ColourRow("Primary colour", settings.primaryColor, canEdit) {
                        settings = settings.copy(primaryColor = it)
                    }
                    Spacer(Modifier.height(12.dp))
                    ColourRow("Accent colour", settings.accentColor, canEdit) {
                        settings = settings.copy(accentColor = it)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "A4 / PDF / WhatsApp invoice colours. Thermal stays black & white.",
                        color = Grey, fontSize = 13.sp
                    )
                }
            }
        }
        item {
            Button(
                onClick = {
                    saving = true
                    message = null
                    scope.launch {
                        try {
                            val data = withContext(Dispatchers.IO) {
                                Api.postRoute("settings/invoice", settings.toJson())
                            } as? JSONObject
                            if (data != null) {
                                settings = InvoiceSettings.fromJson(
                                    data.optJSONObject("invoice_settings")
                                )
                                store = data.optJSONObject("store") ?: store
                            }
                            message = "Invoice settings saved. Web print and app invoice will use them."
                            messageIsError = false
                        } catch (e: Exception) {
                            message = e.message ?: "Could not save invoice settings."
                            messageIsError = true
                        } finally {
                            saving = false
                        }
                    }
                },
                enabled = canEdit && !saving && !loading,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) {
                if (saving) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.height(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Text("Save invoice settings", fontWeight = FontWeight.Bold)
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
