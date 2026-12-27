# Anysoft ERP — Native Android App

Original native Android app (Kotlin + Jetpack Compose, Material 3) for Anysoft ERP.
Not a WebView wrapper.

- Package: `com.anysoft.erppro`
- App name: **Anysoft ERP**
- Version: 3.8 (versionCode 29) — warehouse/BOM web parity + default-warehouse auto move on POS/purchase/returns, minSdk 24 — FCM instant push (google-services.json in app/), WorkManager 15-min fallback

## Phase 1 (read-only)

- Server setup (default `https://erp.anysoft.lk/demo/`, changeable in-app)
- Login with bearer-token auth, auto-login on launch (`GET me`), logout
- **Dashboard** — today's sales hero card, today's purchases, total products,
  low-stock alerts, 7-day sales bar chart, recent sales, quick actions
- **Products** — search, category filter chips, stock badges, pagination,
  product detail with variants and batches
- **Sales** — search, pagination, source/status badges, invoice detail with
  items, payments and due amount
- **Purchases** — list + detail (supplier, items, payments, due)
- **Reports** — Today / This Week / This Month presets with Sales, Purchase,
  Stock and Profit tabs (cards, bar charts, top products/suppliers)
- **Customers / Suppliers** — search, invoiced/paid/returns totals, due highlight
- **More** — company/store/user info, shortcuts, change server, logout
- Pull-to-refresh, loading / empty / error-with-retry states throughout

## Phase 2 (v1.1)

- **POS** — product search/grid, camera barcode scan (ZXing), variant picker,
  cart with qty/price/discount editing, customer picker + quick-add, order
  discount, split cash/card/bank/credit payment, idempotent checkout
- **Thermal print** — Bluetooth ESC/POS 58mm (32 chars), paired-printer picker
  saved in Settings, SPP with RFCOMM channel-1 fallback (PT-210), print from
  POS success and sale detail
- **Products** — add/edit/delete, variants editor, barcode scan-to-fill,
  category/brand/unit dropdowns, show-on-web, stock adjust
- **Brands / Categories / Units** — manage screens (add/edit/delete)
- **Customers / Suppliers** — add/edit/delete, record payment, due shown
- **Sales** — print, return (item qty + refund method), edit discount/note,
  delete/cancel
- **Quotations** — list, create/edit, detail, convert to sale, delete
- **Permissions** — login/me `permissions` + `is_admin` gate tabs and menus
  (`hasPerm`); legacy servers without the field stay allow-all

## API

The app talks to the ERP's `app-api/` endpoints under the configured server:

```
Base: <server>app-api/      e.g. https://erp.anysoft.lk/demo/app-api/
Envelope: { "ok": true, "data": ... } / { "ok": false, "error": "..." }
Auth: Authorization: Bearer <token>
```

Phase 1 endpoints (path style): `POST login`, `GET me`, `GET dashboard`,
`GET categories`, `GET products`, `GET products/{id}`, `GET sales`, `GET sales/{id}`,
`GET purchases`, `GET purchases/{id}`, `GET customers`, `GET suppliers`,
`GET reports/sales`, `GET reports/purchase`, `GET reports/stock`,
`GET reports/profit`.

Numeric fields are parsed defensively (JSON numbers or numeric strings).

## Storage note

Server URL, bearer token and the cached user profile are stored in
`SharedPreferences` (`anysoft_erp`). Logout clears the token; changing the
server clears token + user. No secrets are committed to this repo.

## Build

Requires JDK 17 and the Android SDK (compileSdk 34).

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

CI: GitHub Actions (`.github/workflows/android.yml`) builds a debug APK on
every push to `main` and uploads it as the `anysoft-erp-native-debug-apk`
artifact.

## Tech

- Kotlin 1.9.24, Android Gradle Plugin 8.5.2, Gradle 8.7
- Jetpack Compose (BOM 2024.06.00), Material 3, Material icons
- OkHttp 4.12 + `org.json` for networking (no Retrofit/Moshi)
- Product images loaded with a small built-in OkHttp bitmap loader + cache

## v1.2

- **POS split payment** — add/remove payment rows like web POS: Cash / Card /
  Bank Transfer / Cheque / Credit, fill-remaining, bank picker for
  card/bank/cheque, cheque no + date, Paid/Credit/Remaining/Change totals,
  credit blocked for walk-in customers, due confirmation
- **Discounts** — per-item and bill discount with % / Rs. toggle, totals
  panel (subtotal, item discounts, bill discount, grand total)
- **SKU = Barcode** — SKU auto-filled from `products/generate-sku` for new
  products (regenerate + scan-to-fill), barcode mirrors SKU with a Code128
  preview, duplicate check via `products/check-sku`, SKU + Barcode shown in
  product list and detail

## v2.1

- **POS Quick Add** — "Quick Add" chip by the category row opens a dialog
  with two tabs: *Quick Add Product* (name, selling price, cost, stock,
  optional category; SKU auto via `products/generate-sku`; saved through
  `products` POST and added to the cart immediately) and *Quick Sale Item*
  (description, qty, unit price; a custom cart line, no product created).
- **Extra charges** — cart Options has an extra-charges editor (Delivery /
  Service presets plus free description + amount rows); charges show in the
  cart and payment totals and are added to the grand total after discount
  and tax.
- Checkout and hold/resume send `custom_items[] {description, qty,
  unit_price}` and `extra_charges[] {description, amount}`; sale detail,
  invoice preview/print and the WhatsApp invoice show both.

## v2.4

- **POS services** — Products / Services toggle over one cart. Services
  grid with search, tap to add, cart lines with qty/price edit and
  remove, and **Quick Add Service** on the same page (name, price,
  description, income-account select, optional new income account when
  the user has `manage_coa`; edit/deactivate/delete from the card).
- **Bill rules** — a bill needs at least one product, custom item,
  service or extra charge: service-only, extra-charge-only and
  custom-only bills can be paid and held. Checkout/hold send
  `service_items[] {service_id, name, qty, unit_price}`; hold/resume
  preserves services.
- Sale detail, invoice preview/print and the WhatsApp invoice show
  service rows (deduplicated by `line_type`).

## v2.2

- **Quick Add fix** — Quick Add Product now uses `POST products/quick`
  (add_product OR view_pos, `show_on_web=false`) instead of the full
  `products` POST, so a POS-only cashier can use it and a quick-added till
  item never appears on the public store.
- **Extra charge validation** — zero/negative extra-charge amounts are
  flagged inline in cart Options and blocked at checkout/hold (the API
  only accepts amount > 0); they no longer count toward totals. Quick
  Sale qty must be a whole number above 0 and unit price cannot be
  negative, matching the API.

## v2.5

- **POS batch selection** — adding a variant with more than one batch in
  stock opens a batch picker (like web POS): **Auto FIFO** preselected
  (oldest first), **Choose batch** (batch no, mfg/expiry, available qty,
  selling price, cost), or **Split qty** with allocation steppers per
  batch. A separate cart line per variant+batch (FIFO line separate),
  batch selling price, qty capped at batch remaining (FIFO cap = all
  batches minus specific allocations). Cart lines show a batch badge and
  a **Change batch** button (merges into an existing same-batch line);
  serial/IMEI picking still works. Checkout/hold send
  `batch_allocations[] {batch_id, qty}` (plus legacy `batch_id` for a
  single batch), hold/resume preserves allocations, sale detail shows
  batch rows, and invoice preview/print/WhatsApp show the batch no.
  Needs API 2.9 (`GET pos/batches?variant_id=`); on older servers the
  item is added without a batch and the app says so.
- **POS Services = repair jobs** (API 2.10, replaces the v2.4 services
  catalogue) — Services tab lists/searches open repair jobs
  (received / in progress / ready) with job no, customer, device,
  problem, status and balance; tap adds the balance as a distinct cart
  line (amount editable up to the balance, never duplicated).
  **Quick Create Service** makes a job (customer, phone, brand/model,
  problem, cost, advance) and adds it to the bill. Repair lines mix
  with products/custom/extra charges, repair-only bills work,
  checkout/hold send `repair_items[] {repair_ticket_id, amount}`,
  hold/resume preserves them, and sale detail + invoice
  preview/print/WhatsApp show the job details.

## v3.4 — FCM push fix

The v3.3 test push (1 registered token, no server error) never showed
on the Honor phone: data-only messages may not wake a killed app on
MagicOS, and POST_NOTIFICATIONS was only requested on the Notifications
screen. v3.4 (with API/web 3.4): server sends notification+data
(channel `erp_alerts_sound`, HIGH, default sound) so the system tray
shows it even when killed; every attempt is logged to `fcm_push_log`
+ error_log (status/error code, never the token); the app requests
notification permission on entering the main screen (login/restore),
creates the alert channels at start, always shows test/unknown types
in the foreground, and adds a Push diagnostics card (permission,
token suffix, channel, battery, local test + server test push).
