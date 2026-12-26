@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
    val footer: String = ""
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
                footer = o.s("footer") ?: ""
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
        storeName = store?.s("store_name") ?: Prefs.user()?.s("store_name")
            ?: "Anysoft",
        storeAddress = store?.s("address") ?: "Blue Water Complex, Mawanella",
        storePhone = store?.s("phone") ?: "+94 75 456 7774",
        storeEmail = store?.s("email") ?: "anysoftgsm@gmail.com",
        footer = settings.footer.ifBlank { store?.s("invoice_footer_msg") }
            ?: "Thank you for shopping with us!",
        docNoLabel = "Invoice No",
        docNo = "INV-20261226-1001",
        dateText = "26 Dec 2026, 3:50 PM",
        customerName = "Walking Customer",
        lines = listOf(
            InvoiceDocLine("Sample Item", qty = 1.0, unitPrice = 1500.0, total = 1500.0),
            InvoiceDocLine("Service Charge Item", detail = "Service", qty = 2.0, unitPrice = 500.0, total = 1000.0)
        ),
        subtotal = 2500.0,
        discount = 0.0,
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
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.FillWidth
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
        item { SectionTitle("Show on invoice") }
        item {
            AppCard {
                Column {
                    SettingSwitch("Phone", settings.showPhone, canEdit) {
                        settings = settings.copy(showPhone = it)
                    }
                    SettingSwitch("Email", settings.showEmail, canEdit) {
                        settings = settings.copy(showEmail = it)
                    }
                    SettingSwitch("Address", settings.showAddress, canEdit) {
                        settings = settings.copy(showAddress = it)
                    }
                    SettingSwitch("QR code", settings.showQr, canEdit) {
                        settings = settings.copy(showQr = it)
                    }
                    SettingSwitch("PAID stamp", settings.showPaidStamp, canEdit) {
                        settings = settings.copy(showPaidStamp = it)
                    }
                }
            }
        }
        item { SectionTitle("Footer") }
        item {
            AppCard {
                OutlinedTextField(
                    value = settings.footer,
                    onValueChange = { settings = settings.copy(footer = it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Invoice footer") },
                    placeholder = { Text("Thank you for shopping with us!") },
                    enabled = canEdit,
                    shape = RoundedCornerShape(12.dp)
                )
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
