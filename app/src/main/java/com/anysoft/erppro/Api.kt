package com.anysoft.erppro

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

const val DEFAULT_SERVER = "https://erp.anysoft.lk/demo/"

/**
 * Saved login: server URL, bearer token and cached user JSON live in
 * EncryptedSharedPreferences (AES-256, key in Android Keystore), so the user
 * stays signed in across app restarts until they log out manually. The
 * Bluetooth printer choice (not sensitive) stays in plain preferences.
 * Values saved by older versions in plain preferences are migrated once and
 * then removed from the plain store.
 */
object Prefs {
    private lateinit var sp: SharedPreferences
    private lateinit var plain: SharedPreferences
    // FCM service can start before MainActivity, so init may be called
    // from either; it is idempotent (migration is a no-op after first run).
    @Synchronized
    fun init(context: Context) {
        plain = context.getSharedPreferences("anysoft_erp", Context.MODE_PRIVATE)
        sp = try {
            EncryptedSharedPreferences.create(
                "anysoft_erp_secure",
                MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            // Keystore unavailable on this device: keep the app usable.
            plain
        }
        if (sp !== plain) {
            // Migration from the plain store. Plain values win: they are
            // only there when a previous open fell back to plain storage
            // (Keystore hiccup), so they are newer than the secure copy.
            // The old code kept the stale secure token and deleted the
            // fresh plain one — a saved login could silently revert.
            val editor = sp.edit()
            var migrated = false
            listOf("server", "token", "user", "username").forEach { key ->
                plain.getString(key, null)?.let {
                    editor.putString(key, it)
                    migrated = true
                }
            }
            if (plain.contains("remember")) {
                editor.putBoolean("remember", plain.getBoolean("remember", true))
                migrated = true
            }
            if (migrated) editor.commit()
            plain.edit().remove("server").remove("token").remove("user")
                .remove("username").remove("remember").commit()
        }
    }

    // commit() (not apply()) for session values: apply() is async and a
    // token could be lost if the app is killed/updated right after login.
    var server: String
        get() = sp.getString("server", DEFAULT_SERVER) ?: DEFAULT_SERVER
        set(value) {
            sp.edit().putString("server", normalizeServer(value)).commit()
        }

    /** "Remember login" choice, default on. Off = token kept in memory
     *  only for this app session, nothing persisted. */
    var rememberLogin: Boolean
        get() = sp.getBoolean("remember", true)
        set(value) {
            sp.edit().putBoolean("remember", value).commit()
        }

    /** Invoice preview paper choice (58mm/80mm/A4); null = use the
     *  Invoice Settings default. */
    var invoicePaper: String?
        get() = try { plain.getString("invoice_paper", null) } catch (e: Exception) { null }
        set(value) {
            try {
                plain.edit().apply {
                    if (value == null) remove("invoice_paper")
                    else putString("invoice_paper", value)
                }.commit()
            } catch (e: Exception) { }
        }

    var savedUsername: String?
        get() = sp.getString("username", null)
        set(value) {
            sp.edit().apply {
                if (value == null) remove("username") else putString("username", value)
            }.commit()
        }

    // In-memory session token for remember-off logins.
    private var sessionToken: String? = null
    private var sessionUserJson: String? = null

    var token: String?
        get() = sessionToken ?: if (rememberLogin) sp.getString("token", null) else null
        set(value) {
            sessionToken = value
            sp.edit().apply {
                if (value == null || !rememberLogin) remove("token")
                else putString("token", value)
            }.commit()
        }

    var userJson: String?
        get() = sessionUserJson ?: if (rememberLogin) sp.getString("user", null) else null
        set(value) {
            sessionUserJson = value
            sp.edit().apply {
                if (value == null || !rememberLogin) remove("user")
                else putString("user", value)
            }.commit()
        }

    fun user(): JSONObject? = try {
        userJson?.let { JSONObject(it) }
    } catch (e: Exception) {
        null
    }

    /** Manual logout / server change / server-rejected token only.
     *  Keeps server, saved username and the remember choice. */
    fun clearSession() {
        sessionToken = null
        sessionUserJson = null
        sp.edit().remove("token").remove("user").commit()
    }

    /** Saved Bluetooth thermal printer (58mm). */
    var printerAddress: String?
        get() = plain.getString("printer_address", null)
        set(value) = plain.edit().apply {
            if (value == null) remove("printer_address") else putString("printer_address", value)
        }.apply()

    /** Store/website base for WhatsApp product share links, saved per
     *  server + login. Default store.anysoft.lk. */
    private fun storeWebsiteKey(): String =
        "store_website|" + server + "|" + (savedUsername ?: user()?.s("username") ?: "")

    var storeWebsite: String
        get() = plain.getString(storeWebsiteKey(), null)?.takeIf { it.isNotBlank() }
            ?: "store.anysoft.lk"
        set(value) = plain.edit().apply {
            if (value.isBlank()) remove(storeWebsiteKey())
            else putString(storeWebsiteKey(), value.trim())
        }.commit().let { }

    // Notification settings (v3.2, local): enable, sound, per-type, last unread.
    var notifEnabled: Boolean
        get() = plain.getBoolean("notif_enabled", true)
        set(value) = plain.edit().putBoolean("notif_enabled", value).apply()

    var notifSound: Boolean
        get() = plain.getBoolean("notif_sound", true)
        set(value) = plain.edit().putBoolean("notif_sound", value).apply()

    fun notifTypeEnabled(type: String): Boolean =
        plain.getBoolean("notif_type_$type", true)

    fun setNotifTypeEnabled(type: String, enabled: Boolean) =
        plain.edit().putBoolean("notif_type_$type", enabled).apply()

    /** This device's FCM registration token (v3.3 instant push). */
    var fcmToken: String?
        get() = plain.getString("fcm_token", null)
        set(value) = plain.edit().apply {
            if (value == null) remove("fcm_token") else putString("fcm_token", value)
        }.apply()

    var pendingNotifId: Int
        get() = plain.getInt("pending_notif_id", 0)
        set(value) = plain.edit().putInt("pending_notif_id", value).apply()
    var notifLastUnread: Int
        get() = plain.getInt("notif_last_unread", 0)
        set(value) = plain.edit().putInt("notif_last_unread", value).apply()

    /** Last date (yyyy-MM-dd, device local) the New Year 2027 wish popup
     *  was shown (v4.0); plain prefs, not sensitive. */
    var newYearWishLastShownDate: String?
        get() = try { plain.getString("new_year_wish_last_shown", null) } catch (e: Exception) { null }
        set(value) {
            try {
                plain.edit().apply {
                    if (value == null) remove("new_year_wish_last_shown")
                    else putString("new_year_wish_last_shown", value)
                }.commit()
            } catch (e: Exception) { }
        }

    /** Last date the app-update popup was shown/dismissed (v4.1). */
    var appUpdateLastShownDate: String?
        get() = try { plain.getString("app_update_last_shown", null) } catch (e: Exception) { null }
        set(value) {
            try {
                plain.edit().apply {
                    if (value == null) remove("app_update_last_shown")
                    else putString("app_update_last_shown", value)
                }.apply()
            } catch (e: Exception) { }
        }

    var printerName: String?
        get() = plain.getString("printer_name", null)
        set(value) = plain.edit().apply {
            if (value == null) remove("printer_name") else putString("printer_name", value)
        }.apply()
}

/**
 * Permission check from the login/me user object:
 * hasPerm(name) = is_admin || permissions.contains(name).
 * Legacy servers that do not send a "permissions" field at all are treated as
 * allow-all so the app keeps working until the Phase 2 API is deployed; once
 * the field is present (even empty) it is enforced.
 */
fun hasPerm(name: String): Boolean {
    val user = Prefs.user() ?: return false
    if (user.b("is_admin")) return true
    if (!user.has("permissions") || user.isNull("permissions")) return true
    return user.strArr("permissions").contains(name)
}

fun isAdmin(): Boolean = Prefs.user()?.b("is_admin") == true

/** True when the user holds any of [names] (admin / legacy server = all). */
fun hasAnyPerm(vararg names: String): Boolean = names.any { hasPerm(it) }

fun normalizeServer(raw: String): String {
    var s = raw.trim()
    if (s.isEmpty()) return DEFAULT_SERVER
    if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "https://$s"
    if (!s.endsWith("/")) s += "/"
    return s
}

class ApiException(message: String, val code: Int = 0) : Exception(message)

object Api {
    /**
     * Test-only fake transport for screenshot tests: when set, requests are
     * answered by this handler (method, path) instead of the network.
     * Always null in the shipped app.
     */
    var fakeHandler: ((String, String) -> Any?)? = null

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun base(): String = normalizeServer(Prefs.server) + "app-api/"

    /** GET and return the envelope's `data` (JSONObject or JSONArray). */
    suspend fun get(path: String): Any = request("GET", path, null)

    suspend fun post(path: String, body: JSONObject): Any = request("POST", path, body)

    suspend fun put(path: String, body: JSONObject): Any = request("PUT", path, body)

    suspend fun delete(path: String): Any = request("DELETE", path, null)

    // Phase 2 routes are addressed as app-api/?route=<route> (extra query
    // params can be appended to [route] with '&', e.g. "barcode/lookup&code=123").
    suspend fun getRoute(route: String): Any = get("?route=$route")

    suspend fun postRoute(route: String, body: JSONObject): Any = post("?route=$route", body)

    suspend fun putRoute(route: String, body: JSONObject): Any = put("?route=$route", body)

    suspend fun deleteRoute(route: String): Any = delete("?route=$route")

    private suspend fun request(method: String, path: String, body: JSONObject?): Any {
        fakeHandler?.let { handler ->
            return handler(method, path)
                ?: throw ApiException("No fake response for $method $path")
        }
        return withContext(Dispatchers.IO) {
            val builder = Request.Builder().url(base() + path)
                .header("Accept", "application/json")
            Prefs.token?.let { builder.header("Authorization", "Bearer $it") }
            val jsonBody = (body?.toString() ?: "{}")
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            when (method) {
                "POST" -> builder.post(jsonBody)
                "PUT" -> builder.put(jsonBody)
                "DELETE" -> builder.delete()
            }
            val response = try {
                client.newCall(builder.build()).execute()
            } catch (e: Exception) {
                throw ApiException("Cannot reach server. Check the server address and your internet connection.")
            }
            response.use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful && text.trimStart().startsWith("[")) {
                    return@use try {
                        JSONArray(text)
                    } catch (e: Exception) {
                        JSONArray()
                    }
                }
                val json = try {
                    JSONObject(text)
                } catch (e: Exception) {
                    throw ApiException(
                        if (resp.code == 401) "Session expired. Please log in again."
                        else "Unexpected server response (HTTP ${resp.code}).",
                        resp.code
                    )
                }
                // Tolerant envelope: {ok:true,data:...} (Phase 1 style), or a
                // bare payload at top level. Errors: {ok:false,error|message}.
                val okField = if (json.has("ok")) json.optBoolean("ok", false) else null
                if (resp.isSuccessful && okField != false) {
                    val data = json.opt("data")
                    if (data == null || data == JSONObject.NULL) json else data
                } else {
                    val msg = json.optString("error").ifBlank { json.optString("message") }.ifBlank {
                        if (resp.code == 401) "Session expired. Please log in again."
                        else "Request failed (HTTP ${resp.code})."
                    }
                    throw ApiException(msg, resp.code)
                }
            }
        }
    }

    /**
     * Multipart image upload (API 2.5): POST products/{id}/image with the
     * file in the "image" field. Returns the envelope data (product detail).
     */
    suspend fun uploadImageRoute(
        route: String, bytes: ByteArray, filename: String, mime: String,
        formFields: Map<String, String> = emptyMap()
    ): Any =
        withContext(Dispatchers.IO) {
            val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart(
                    "image", filename,
                    bytes.toRequestBody(mime.toMediaType())
                )
            formFields.forEach { (key, value) -> multipart.addFormDataPart(key, value) }
            val body = multipart.build()
            val builder = Request.Builder().url(base() + "?route=$route")
                .header("Accept", "application/json")
                .post(body)
            Prefs.token?.let { builder.header("Authorization", "Bearer $it") }
            val response = try {
                // Image upload over mobile data can be slower than JSON calls.
                client.newBuilder().writeTimeout(60, TimeUnit.SECONDS)
                    .readTimeout(60, TimeUnit.SECONDS).build()
                    .newCall(builder.build()).execute()
            } catch (e: Exception) {
                throw ApiException("Cannot reach server. Check the server address and your internet connection.")
            }
            response.use { resp ->
                val text = resp.body?.string().orEmpty()
                val json = try {
                    JSONObject(text)
                } catch (e: Exception) {
                    throw ApiException(
                        if (resp.code == 401) "Session expired. Please log in again."
                        else "Unexpected server response (HTTP ${resp.code}).",
                        resp.code
                    )
                }
                val okField = if (json.has("ok")) json.optBoolean("ok", false) else null
                if (resp.isSuccessful && okField != false) {
                    val data = json.opt("data")
                    if (data == null || data == JSONObject.NULL) json else data
                } else {
                    val msg = json.optString("error").ifBlank { json.optString("message") }.ifBlank {
                        "Image upload failed (HTTP ${resp.code})."
                    }
                    throw ApiException(msg, resp.code)
                }
            }
        }

    suspend fun login(
        username: String, password: String, remember: Boolean = true
    ): JSONObject {
        val data = post(
            "login",
            JSONObject().put("username", username).put("password", password)
        ) as JSONObject
        // Set the remember choice first so token/user persistence follows it.
        Prefs.rememberLogin = remember
        Prefs.savedUsername = if (remember) username else null
        Prefs.token = data.optString("token").ifBlank { null }
        data.optJSONObject("user")?.let { Prefs.userJson = it.toString() }
        return data
    }

    suspend fun me(): JSONObject {
        val data = get("me") as JSONObject
        Prefs.userJson = data.toString()
        return data
    }

    /**
     * Sliding session (API 2.4): exchange the saved token for a fresh 30-day
     * token on app open, so an active user is never logged out by expiry.
     * Throws ApiException(401) when the saved token is expired/invalid, and
     * 404 on older servers without the endpoint (caller falls back to me()).
     */
    suspend fun refresh(): JSONObject {
        val data = postRoute("auth/refresh", JSONObject()) as JSONObject
        data.optString("token").takeIf { it.isNotBlank() }?.let { Prefs.token = it }
        data.optJSONObject("user")?.let { Prefs.userJson = it.toString() }
        return data
    }
}

// ---- Defensive JSON helpers (numbers may arrive as strings, nulls possible) ----

fun JSONObject.d(key: String): Double {
    val v = opt(key) ?: return 0.0
    if (v == JSONObject.NULL) return 0.0
    return when (v) {
        is Number -> v.toDouble()
        is String -> v.replace(",", "").toDoubleOrNull() ?: 0.0
        is Boolean -> if (v) 1.0 else 0.0
        else -> 0.0
    }
}

fun JSONObject.i(key: String): Int = d(key).toInt()

fun JSONObject.s(key: String): String? {
    val v = opt(key) ?: return null
    if (v == JSONObject.NULL) return null
    val str = v.toString().trim()
    return if (str.isEmpty() || str.equals("null", true)) null else str
}

fun JSONObject.b(key: String): Boolean {
    val v = opt(key) ?: return false
    return when (v) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> v.equals("true", true) || v == "1"
        else -> false
    }
}

fun JSONObject.arr(key: String): List<JSONObject> {
    val a = optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
}

fun JSONObject.strArr(key: String): List<String> {
    val a = optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).mapNotNull {
        val v = a.opt(it)
        if (v == null || v == JSONObject.NULL) null else v.toString()
    }
}

fun JSONObject.intArr(key: String): List<Int> {
    val a = optJSONArray(key) ?: return emptyList()
    return (0 until a.length()).mapNotNull {
        val v = a.opt(it)
        when (v) {
            is Number -> v.toInt().takeIf { n -> n > 0 }
            is String -> v.toIntOrNull()?.takeIf { n -> n > 0 }
            else -> null
        }
    }
}

fun JSONArray.objects(): List<JSONObject> =
    (0 until length()).mapNotNull { optJSONObject(it) }

/** Tolerant list extraction: bare array, or {items|data|results:[...]}. */
fun jsonListOf(any: Any?): List<JSONObject> = when (any) {
    is JSONArray -> any.objects()
    is JSONObject -> {
        val nested = any.optJSONArray("items") ?: any.optJSONArray("data")
            ?: any.optJSONArray("results") ?: any.optJSONArray("rows")
        nested?.objects() ?: emptyList()
    }
    else -> emptyList()
}

/** Tolerant object extraction: the object itself, or a nested named object. */
fun objOf(any: Any?, vararg nestedKeys: String): JSONObject {
    val obj = any as? JSONObject ?: return JSONObject()
    for (key in nestedKeys) {
        obj.optJSONObject(key)?.let { return it }
    }
    return obj
}

/** Extract an id from a create/update response, tolerant of nesting. */
fun idOf(any: Any?, vararg nestedKeys: String): Int {
    val obj = objOf(any, *nestedKeys)
    val direct = obj.i("id")
    if (direct > 0) return direct
    for (key in nestedKeys) {
        val nested = obj.optJSONObject(key)?.i("id") ?: 0
        if (nested > 0) return nested
    }
    return 0
}

/** Plain number text for form fields: 1500.0 -> "1500", 99.50 -> "99.5". */
fun fmtInput(v: Double): String =
    if (v == 0.0) "" else if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

fun parseAmount(text: String): Double =
    text.replace(",", "").trim().toDoubleOrNull() ?: 0.0

// ---- Formatting ----

private val moneyFormat: NumberFormat = NumberFormat.getNumberInstance(Locale.US).apply {
    minimumFractionDigits = 2
    maximumFractionDigits = 2
}

fun rs(amount: Double): String = "Rs. " + moneyFormat.format(amount)

fun rsShort(amount: Double): String = when {
    amount >= 1_000_000 -> "Rs. " + trimNum(amount / 1_000_000) + "M"
    amount >= 1_000 -> "Rs. " + trimNum(amount / 1_000) + "k"
    else -> rs(amount)
}

private fun trimNum(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(Locale.US, "%.1f", v)

fun qty(v: Double): String =
    if (v == v.toLong().toDouble()) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

/** "2026-12-23 14:30:00" -> "23 Dec 2026, 2:30 PM" (best effort). */
fun prettyDateTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "-"
    val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd")
    for (p in patterns) {
        try {
            val parsed = SimpleDateFormat(p, Locale.US).parse(raw.take(p.length)) ?: continue
            val out = if (p == "yyyy-MM-dd") "dd MMM yyyy" else "dd MMM yyyy, h:mm a"
            return SimpleDateFormat(out, Locale.US).format(parsed)
        } catch (e: Exception) {
            // try next pattern
        }
    }
    return raw
}

fun prettyDate(raw: String?): String {
    if (raw.isNullOrBlank()) return "-"
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(raw.take(10))
        if (parsed == null) raw else SimpleDateFormat("dd MMM yyyy", Locale.US).format(parsed)
    } catch (e: Exception) {
        raw
    }
}

fun dayLabel(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return try {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(raw.take(10))
        if (parsed == null) raw.take(10) else SimpleDateFormat("EEE", Locale.US).format(parsed)
    } catch (e: Exception) {
        raw.take(10)
    }
}

private fun isoDate(cal: Calendar): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)

/** Returns (from, to) ISO dates for a preset: today / week / month. */
fun presetRange(preset: String): Pair<String, String> {
    val now = Calendar.getInstance()
    val to = isoDate(now)
    val from = Calendar.getInstance()
    when (preset) {
        "week" -> {
            // Monday as week start
            val dow = from.get(Calendar.DAY_OF_WEEK) // Sun=1 .. Sat=7
            val back = if (dow == Calendar.SUNDAY) 6 else dow - Calendar.MONDAY
            from.add(Calendar.DAY_OF_YEAR, -back)
        }
        "month" -> from.set(Calendar.DAY_OF_MONTH, 1)
        else -> { /* today */ }
    }
    return isoDate(from) to to
}
