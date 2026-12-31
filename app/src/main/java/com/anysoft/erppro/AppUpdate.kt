package com.anysoft.erppro

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/** Current build; keep in sync with versionCode/versionName in build.gradle.kts. */
const val APP_VERSION_CODE = 32
const val APP_VERSION_NAME = "4.1"
const val CENTRAL_VERSION_URL = "https://erp.anysoft.lk/app-version.json"
const val CENTRAL_APK_URL = "https://erp.anysoft.lk/ERP-app.apk"

data class AppUpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val notes: String
)

fun parseAppUpdate(json: JSONObject): AppUpdateInfo? {
    val code = json.optInt("version_code", 0)
    if (code <= APP_VERSION_CODE) return null
    return AppUpdateInfo(
        versionName = json.optString("version_name").ifBlank { code.toString() },
        versionCode = code,
        // One common APK link for every store, whatever the server sends.
        apkUrl = CENTRAL_APK_URL,
        notes = json.optString("notes")
    )
}

/** Once-per-day gate for the Later choice (same date format as NewYearWish). */
fun shouldShowAppUpdate(today: String, lastShownDate: String?): Boolean =
    lastShownDate != today

private suspend fun fetchCentral(): JSONObject? = withContext(Dispatchers.IO) {
    try {
        Api.client.newCall(Request.Builder().url(CENTRAL_VERSION_URL).build())
            .execute().use { resp ->
                if (!resp.isSuccessful) null
                else JSONObject(resp.body?.string().orEmpty())
            }
    } catch (e: Exception) { null }
}

suspend fun checkAppUpdate(): AppUpdateInfo? {
    // 1) ONE common central version file for every store:
    //    https://erp.anysoft.lk/app-version.json
    fetchCentral()?.let { parseAppUpdate(it)?.let { info -> return info } }
    // 2) Fallback: the store's own server (app-api route app/version).
    try {
        val data = Api.getRoute("app/version")
        if (data is JSONObject) parseAppUpdate(data)?.let { return it }
    } catch (e: Exception) { /* older server / offline */ }
    return null
}

@Composable
fun AppUpdateGate() {
    var info by remember { mutableStateOf<AppUpdateInfo?>(null) }
    LaunchedEffect(Unit) {
        if (shouldShowAppUpdate(newYearWishToday(), Prefs.appUpdateLastShownDate)) {
            info = try { checkAppUpdate() } catch (e: Exception) { null }
        }
    }
    info?.let { update ->
        AppUpdateDialog(
            info = update,
            onLater = {
                Prefs.appUpdateLastShownDate = newYearWishToday()
                info = null
            }
        )
    }
}

@Composable
fun AppUpdateDialog(info: AppUpdateInfo, onLater: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onLater,
        shape = RoundedCornerShape(20.dp),
        title = { Text("Update available", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "Anysoft ERP Suite v${info.versionName} is ready. " +
                        "You are on v$APP_VERSION_NAME.",
                    fontSize = 15.sp
                )
                if (info.notes.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(info.notes, fontSize = 14.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tap Download & Install, then open the downloaded file to install. " +
                        "Your data and login stay as they are.",
                    fontSize = 13.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    try {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(info.apkUrl))
                        )
                    } catch (e: Exception) { }
                    onLater()
                },
                modifier = Modifier.padding(end = 4.dp)
            ) { Text("Download & Install") }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("Later") }
        }
    )
}
