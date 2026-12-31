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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.core.content.FileProvider
import java.io.File
import okhttp3.Request
import org.json.JSONObject

/** Current build; keep in sync with versionCode/versionName in build.gradle.kts. */
const val APP_VERSION_CODE = 33
const val APP_VERSION_NAME = "4.2"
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
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }

    fun install(file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            context.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Exception) { status = "Install open failed: ${e.message}" }
    }

    fun download() {
        downloading = true; progress = 0f; status = "Downloading update..."
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    val out = File(dir, "ERP-app.apk")
                    Api.client.newCall(Request.Builder().url(info.apkUrl).build()).execute().use { resp ->
                        if (!resp.isSuccessful) throw Exception("Download failed (HTTP ${resp.code})")
                        val body = resp.body ?: throw Exception("Empty download")
                        val total = body.contentLength()
                        var done = 0L
                        body.byteStream().use { input ->
                            out.outputStream().use { output ->
                                val buf = ByteArray(64 * 1024)
                                while (true) {
                                    val n = input.read(buf); if (n < 0) break
                                    output.write(buf, 0, n); done += n
                                    if (total > 0) progress = done.toFloat() / total
                                }
                            }
                        }
                    }
                    out
                }
                downloaded = file; downloading = false; progress = 1f
                status = "Download complete. Tap Install."
                install(file)  // install prompt straight away, no browser/manual file
            } catch (e: Exception) {
                downloading = false; status = "Download failed. Check internet and try again."
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!downloading) onLater() },
        shape = RoundedCornerShape(20.dp),
        title = { Text("Update available", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Anysoft ERP Suite v${info.versionName} is ready. You are on v$APP_VERSION_NAME.", fontSize = 15.sp)
                if (info.notes.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(info.notes, fontSize = 14.sp) }
                Spacer(Modifier.height(8.dp))
                Text("Download happens inside the app. Then tap Install — your data and login stay.", fontSize = 13.sp)
                if (downloading || progress > 0f) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    Text("${(progress * 100).toInt()}%", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                status?.let { Spacer(Modifier.height(8.dp)); Text(it, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = { downloaded?.let { install(it) } ?: download() },
                enabled = !downloading,
                modifier = Modifier.padding(end = 4.dp)
            ) { Text(if (downloaded != null) "Install" else if (downloading) "Downloading..." else "Download & Install") }
        },
        dismissButton = { TextButton(onClick = onLater, enabled = !downloading) { Text("Later") } }
    )
}
