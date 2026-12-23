# Anysoft ERP — Native Android App

Original native Android app (Kotlin + Jetpack Compose, Material 3) for Anysoft ERP.
Not a WebView wrapper.

- Package: `com.anysoft.erppro`
- App name: **Anysoft ERP**
- Version: 1.0 (versionCode 1), minSdk 24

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

**Phase 2 (planned):** POS billing inside the app. Phase 1 is read-only.

## API

The app talks to the ERP's `app-api/` endpoints under the configured server:

```
Base: <server>app-api/      e.g. https://erp.anysoft.lk/demo/app-api/
Envelope: { "ok": true, "data": ... } / { "ok": false, "error": "..." }
Auth: Authorization: Bearer <token>
```

Endpoints used: `POST login`, `GET me`, `GET dashboard`, `GET categories`,
`GET products`, `GET products/{id}`, `GET sales`, `GET sales/{id}`,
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
