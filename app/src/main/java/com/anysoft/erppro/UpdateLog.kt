package com.anysoft.erppro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Update Log (v4.2): web and app share ONE version number.
 * Changelog from the original ERP script to today — keep in sync with
 * web includes/update_log.php ($ERP_CHANGELOG).
 */
val ERP_VERSION: String get() = BuildConfig.VERSION_NAME

data class ChangelogEntry(val version: String, val date: String, val items: List<String>)

val ERP_CHANGELOG = listOf(
    ChangelogEntry("4.8", "2027-01-01", listOf(
        "SMS permission blocked fix: Android restricted settings (sideloaded APK) blocks direct SIM SMS — now guide shows Allow restricted settings steps (App settings > ⋮ > Allow restricted settings > Permissions > SMS > Allow)",
        "SMS fallback: Open SMS app with number + receipt prefilled, just tap Send — no SMS permission needed"
    )),
    ChangelogEntry("4.7", "2027-01-01", listOf(
        "58mm / 80mm thermal invoice compact black & white like web ERP, paper-saving; preview = print exactly",
        "Full invoice customization web + app: header/footer/thank-you text, logo/QR, store/customer/salesman/date fields, item S/N-batch-warranty-SKU-qty-rate columns, subtotal/discount/tax/extra/paid/balance toggles",
        "Invoice font sizes (store/slogan/item/total/body), paper default, A4 primary/accent colours — applies preview, print, PDF, WhatsApp"
    )),
    ChangelogEntry("4.6", "2027-01-01", listOf(
        "SMS receipt 2 methods: Phone SIM (app sends from your SIM) or Web SMS API (gateway in Web Store Settings)",
        "58mm / 80mm invoice preview beautified; A4 invoice colourful like web",
        "Export PDF button: save invoice PDF to phone (app + web)"
    )),
    ChangelogEntry("4.5", "2027-01-01", listOf(
        "App version display fixed: More/Settings show actual installed version (was hardcoded 3.7)",
        "Change server removed from More and Settings"
    )),
    ChangelogEntry("4.4", "2027-01-01", listOf(
        "Compulsory app update: no Later, cannot dismiss — only Download & Install"
    )),
    ChangelogEntry("4.3", "2027-01-01", listOf(
        "Expense Categories tree view: Main category with sub-categories under it (app + web)",
        "Add/Edit expense category: Parent Category selector (Main or sub-category)",
        "Generic Services: Quick Create Service records job with customer/phone, item-vehicle-device, IMEI/Serial/Vehicle, service items+price, advance/balance, status, notes, photo, warranty — POS pick + bill (app + web)"
    )),
    ChangelogEntry("4.2", "2027-01-01", listOf(
        "No forced first-time password change — login direct, Change Password optional only (avatar menu)",
        "App update: in-app download with progress, then install prompt (no browser)",
        "Login redesign: Store Name on top (erp.anysoft.lk/<storename>/), no Change Server, Anysoft logo without outer round"
    )),
    ChangelogEntry("4.1", "2027-01-01", listOf(
        "App update system: web dashboard Download Android App button",
        "App checks for new version after login, Download & Install popup",
        "Same signing key every build — updates install over old version",
        "Update Log page (web + app), same version number web and app"
    )),
    ChangelogEntry("4.0", "2026-12-30 / 2027-01-01", listOf(
        "Sales Return like web (serials, bank, refund type)",
        "Notification tap opens detail; closed-app push fix",
        "Web notification Test button + browser notifications",
        "SMS receipt button web + app (API details later)",
        "Bell badge fix; avatar Change Password (admin too)",
        "Quotation Convert fix; POS Services pick/create job and bill",
        "22 share templates, 10 colours each, editable details",
        "Invoice: empty logo space, auto QR, 58mm/80mm/A4 buttons",
        "BOM tenant_id fix; Mobile App button removed",
        "Audit logs detailed, every action, last 30 days only",
        "Storefront full template v3.7: 49 themes, slider, gallery zoom, variant hide, header logo settings",
        "New Year 2027 wish after login (blue logo, Anysoft ERP Suite)",
        "All-stores update zip with app-api auto-config (no 404)"
    )),
    ChangelogEntry("3.9", "2026-12-30", listOf(
        "IMEI/serial checkout error fix (server-side, no reinstall)"
    )),
    ChangelogEntry("3.5 - 3.8", "2026-12-27", listOf(
        "POS orders Delivered; delivery status web orders only",
        "Dashboard bell with counter; notification tap detail; splash",
        "Modern colourful dashboard, Quick Actions 2 rows",
        "Warehouse + BOM production (web + app), default warehouse auto-move"
    )),
    ChangelogEntry("3.3 - 3.4", "2026-12-27", listOf(
        "Instant push notifications (Firebase), closed-app fix, diagnostics"
    )),
    ChangelogEntry("3.0 - 3.2", "2026-12-26", listOf(
        "Expenses module web + app",
        "Invoice Settings web + app; notification types + web bell"
    )),
    ChangelogEntry("2.6 - 2.9", "2026-12-25 / 26", listOf(
        "Premium invoice + QR; product gallery; WhatsApp share templates",
        "Store name/slogan/logo settings to app; Held Bills; brand image",
        "Anysoft ERP logo app icon; share card neatness fixes"
    )),
    ChangelogEntry("2.1 - 2.5", "2026-12-24 / 25", listOf(
        "Quick Add, Quick Sale, Extra Charges (web + app)",
        "POS Services: repair jobs pick/create and bill",
        "Multiple batch picker; screenshot tests"
    )),
    ChangelogEntry("1.1 - 2.0", "2026-12-24", listOf(
        "POS like web: split payment, discount %/Rs, SKU + Barcode",
        "Purchases, serial/IMEI, quotations, thermal print, saved login",
        "Web-mobile POS design; product images and variants"
    )),
    ChangelogEntry("1.0", "2026-12-23", listOf(
        "Native Android ERP app (original app, not WebView) + app API",
        "Web orders/customers filter fix; critical report fixes",
        "Store reads ERP database directly; orders into ERP invoices"
    )),
    ChangelogEntry("Original", "Before 2026-12-23", listOf(
        "Original ERP script as handed over (web ERP + storefront)"
    ))
)

@Composable
fun UpdateLogContent() {
    Column {
        Text("Anysoft ERP Suite v$ERP_VERSION", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("Web and app use the same version number.", fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.heightIn(max = 460.dp)) {
            items(ERP_CHANGELOG) { entry ->
                Card(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("v${entry.version}  ·  ${entry.date}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Spacer(Modifier.height(4.dp))
                        entry.items.forEach { Text("•  $it", fontSize = 13.sp) }
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateLogDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Log", fontWeight = FontWeight.Bold) },
        text = { UpdateLogContent() },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
