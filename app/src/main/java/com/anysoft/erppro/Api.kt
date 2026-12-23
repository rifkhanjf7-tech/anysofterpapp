package com.anysoft.erppro

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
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

/** Local storage: server URL, bearer token and cached user JSON in SharedPreferences. */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.getSharedPreferences("anysoft_erp", Context.MODE_PRIVATE)
    }

    var server: String
        get() = sp.getString("server", DEFAULT_SERVER) ?: DEFAULT_SERVER
        set(value) = sp.edit().putString("server", normalizeServer(value)).apply()

    var token: String?
        get() = sp.getString("token", null)
        set(value) = sp.edit().apply {
            if (value == null) remove("token") else putString("token", value)
        }.apply()

    var userJson: String?
        get() = sp.getString("user", null)
        set(value) = sp.edit().apply {
            if (value == null) remove("user") else putString("user", value)
        }.apply()

    fun user(): JSONObject? = try {
        userJson?.let { JSONObject(it) }
    } catch (e: Exception) {
        null
    }

    fun clearSession() {
        token = null
        userJson = null
    }

    /** Saved Bluetooth thermal printer (58mm). */
    var printerAddress: String?
        get() = sp.getString("printer_address", null)
        set(value) = sp.edit().apply {
            if (value == null) remove("printer_address") else putString("printer_address", value)
        }.apply()

    var printerName: String?
        get() = sp.getString("printer_name", null)
        set(value) = sp.edit().apply {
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

fun normalizeServer(raw: String): String {
    var s = raw.trim()
    if (s.isEmpty()) return DEFAULT_SERVER
    if (!s.startsWith("http://", true) && !s.startsWith("https://", true)) s = "https://$s"
    if (!s.endsWith("/")) s += "/"
    return s
}

class ApiException(message: String, val code: Int = 0) : Exception(message)

object Api {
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

    private suspend fun request(method: String, path: String, body: JSONObject?): Any =
        withContext(Dispatchers.IO) {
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

    suspend fun login(username: String, password: String): JSONObject {
        val data = post(
            "login",
            JSONObject().put("username", username).put("password", password)
        ) as JSONObject
        Prefs.token = data.optString("token").ifBlank { null }
        data.optJSONObject("user")?.let { Prefs.userJson = it.toString() }
        return data
    }

    suspend fun me(): JSONObject {
        val data = get("me") as JSONObject
        Prefs.userJson = data.toString()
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
