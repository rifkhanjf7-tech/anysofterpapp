@file:OptIn(ExperimentalMaterial3Api::class)

package com.anysoft.erppro

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Notification types generated server-side (API 3.2). */
val NOTIFICATION_TYPES = listOf(
    "web_order" to "Web orders",
    "low_stock" to "Low stock",
    "service_ready" to "Service ready",
    "service_delivery" to "Service delivery",
    "customer_due" to "Customer dues",
    "cheque_due" to "Cheque dues",
    "daily_summary" to "Daily summary"
)

/** Tap deep-link state (v3.9): a phone notification tap must open the
 *  app straight to that notification's detail view — closed, background
 *  or foreground. MainActivity fills this from the tap intent
 *  (onCreate + onNewIntent); MainShell switches to Notifications and
 *  NotificationsScreen opens + marks-read the detail. Prefs.pendingNotifId
 *  persists it across process death / login. */
object NotifTap {
    var pendingId by mutableStateOf(0)
    var openList by mutableStateOf(false)
    var fallbackTitle by mutableStateOf<String?>(null)
    var fallbackBody by mutableStateOf<String?>(null)
    var fallbackType by mutableStateOf<String?>(null)
}

fun notificationTypeLabel(type: String): String =
    NOTIFICATION_TYPES.firstOrNull { it.first == type }?.second
        ?: type.replace('_', ' ').replaceFirstChar { it.uppercase() }

/** Short beep when a new notification arrives while the app is open. */
fun playNotificationSound() {
    try {
        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 220)
    } catch (e: Exception) {
        // sound is best-effort
    }
}

/**
 * Background fallback check (WorkManager): instant alerts arrive by
 * Firebase push (Fcm.kt); this 15-minute poll (platform minimum) stays
 * as a backup for devices without Play services / push, posting a system
 * notification when the unread count grows. Sound follows the in-app
 * setting via two channels (sound / silent).
 */
class NotificationWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!Prefs.notifEnabled) return Result.success()
        if (Prefs.token.isNullOrBlank()) return Result.success()
        return try {
            val data = Api.getRoute("notifications&limit=20") as? JSONObject
                ?: return Result.retry()
            val unread = data.i("unread_count")
            val lastSeen = Prefs.notifLastUnread
            Prefs.notifLastUnread = unread
            if (unread > lastSeen) {
                val rows = data.arr("notifications")
                    .filter { !it.b("is_read") }
                    .filter { Prefs.notifTypeEnabled(it.s("type") ?: "system") }
                val first = rows.firstOrNull()
                if (first != null) {
                    showSystemNotification(
                        applicationContext,
                        first.s("title") ?: "Anysoft ERP",
                        first.s("message") ?: "$unread unread notification(s)",
                        unread,
                        systemId = 2000 + (first.i("id") % 100000),
                        notificationId = first.i("id")
                    )
                }
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

fun scheduleNotificationWork(context: Context) {
    val request = PeriodicWorkRequestBuilder<NotificationWorker>(15, TimeUnit.MINUTES)
        .setConstraints(
            Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        )
        .build()
    try {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "erp-notifications", ExistingPeriodicWorkPolicy.KEEP, request
        )
    } catch (e: Exception) {
        // WorkManager not initialised (tests / restricted device):
        // in-app polling still works.
    }
}

/** True when this app may post notifications (Android 13+ runtime perm). */
fun notificationPermissionGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

/**
 * Create both alert channels (v3.4). Called at app start and before
 * showing anything: the server payload names erp_alerts_sound, so the
 * channel must exist before a push lands on a killed app.
 */
fun ensureNotificationChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(NotificationManager::class.java)
        ?: return
    listOf(true, false).forEach { sound ->
        val channel = NotificationChannel(
            if (sound) "erp_alerts_sound" else "erp_alerts_silent",
            "ERP alerts", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description =
                "Web orders, low stock, service, dues and daily summary"
            enableVibration(true)
            if (sound) {
                setSound(
                    RingtoneManager.getDefaultUri(
                        RingtoneManager.TYPE_NOTIFICATION
                    ),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
                )
            } else {
                setSound(null, null)
            }
        }
        manager.createNotificationChannel(channel)
    }
}

/** Returns true when the notification was actually posted. */
fun showSystemNotification(
    context: Context, title: String, body: String, unread: Int,
    systemId: Int = 1001, notificationId: Int = 0
): Boolean {
    if (!notificationPermissionGranted(context)) return false
    ensureNotificationChannels(context)
    val sound = Prefs.notifSound
    val channelId = if (sound) "erp_alerts_sound" else "erp_alerts_silent"
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra("open_notifications", true)
        putExtra("notification_id", notificationId)
    }
    val pending = PendingIntent.getActivity(
        context, systemId, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(context, channelId)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setNumber(unread)
        .setAutoCancel(true)
        .setContentIntent(pending)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .apply {
            if (sound) setDefaults(NotificationCompat.DEFAULT_SOUND)
        }
        .build()
    return try {
        NotificationManagerCompat.from(context).notify(systemId, notification)
        true
    } catch (e: SecurityException) {
        false // permission revoked between check and post
    }
}

@Composable
private fun NotifSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.SemiBold)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Notifications page: list (read/unread), mark read / mark all, type
 * filter, and settings (enable, sound, per-type). Polls every 60s while
 * open and beeps on new unread when sound is on.
 */
@Composable
fun NotificationsScreen(onOpenRelated: (String) -> Unit = {}) {
    val context = LocalContext.current
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var unread by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        scheduleNotificationWork(context)
        fetchAndRegisterFcmToken()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            try {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } catch (e: Exception) {
                // permission prompt unavailable; list still works
            }
        }
    }

    suspend fun load(first: Boolean = false) {
        try {
            val data = Api.getRoute("notifications&limit=100") as? JSONObject
            if (data != null) {
                val newUnread = data.i("unread_count")
                if (!first && newUnread > unread && Prefs.notifEnabled && Prefs.notifSound) {
                    playNotificationSound()
                }
                rows = data.arr("notifications")
                val pendingId = when {
                    NotifTap.pendingId > 0 -> NotifTap.pendingId
                    Prefs.pendingNotifId > 0 -> Prefs.pendingNotifId
                    else -> 0
                }
                if (pendingId > 0) {
                    val found = rows.firstOrNull { it.i("id") == pendingId }
                    detail = found ?: JSONObject()
                        .put("id", pendingId)
                        .put("title", NotifTap.fallbackTitle ?: "Notification")
                        .put("message", NotifTap.fallbackBody ?: "")
                        .put("type", NotifTap.fallbackType ?: "system")
                        .put("is_read", false)
                    Prefs.pendingNotifId = 0
                    NotifTap.pendingId = 0
                    NotifTap.openList = false
                    if (found != null && !found.b("is_read")) {
                        try {
                            Api.postRoute(
                                "notifications/read",
                                JSONObject().put("id", pendingId)
                            )
                            val refreshed = Api.getRoute("notifications&limit=100")
                                as? JSONObject
                            if (refreshed != null) {
                                rows = refreshed.arr("notifications")
                                detail = rows.firstOrNull { it.i("id") == pendingId }
                                    ?: detail
                            }
                        } catch (e: Exception) {
                            // Detail still shows; read state retries on tap.
                        }
                    }
                }
                unread = newUnread
                Prefs.notifLastUnread = newUnread
                error = null
            }
        } catch (e: Exception) {
            error = e.message ?: "Could not load notifications."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        load(first = true)
        while (true) {
            delay(60_000)
            load()
        }
    }
    // Tap arrives while app/screen already open (onNewIntent path).
    LaunchedEffect(NotifTap.pendingId) {
        if (NotifTap.pendingId > 0) load()
    }

    val visible = rows.filter { row ->
        when (filter) {
            null -> true
            "unread" -> !row.b("is_read")
            else -> row.s("type") == filter
        }
    }


    detail?.let { row ->
        val type = row.s("type") ?: "system"
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(row.s("title") ?: "Notification", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(row.s("message") ?: "", color = Ink)
                    Spacer(Modifier.height(12.dp))
                    Text(notificationTypeLabel(type), color = Blue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(prettyDateTime(row.s("created_at")), color = Grey, fontSize = 13.sp)
                    row.s("link")?.let { Text(it, color = Grey, fontSize = 12.sp) }
                    if (row.i("ref_id") > 0) Text("Ref: ${row.s("ref_type") ?: ""} #${row.i("ref_id")}", color = Grey, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(onClick = { detail = null; onOpenRelated(type) }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) {
                    Text("Open related")
                }
            },
            dismissButton = { OutlinedButton(onClick = { detail = null }) { Text("Close") } }
        )
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        if (error != null) {
            item { MessageBanner(error, isError = true) }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "$unread unread",
                        color = if (unread > 0) Red else Green,
                        fontWeight = FontWeight.Bold, fontSize = 17.sp
                    )
                    Text(
                        "Web orders, low stock, service, dues, cheques, daily summary",
                        color = Grey, fontSize = 13.sp
                    )
                }
                if (loading) {
                    CircularProgressIndicator(color = Blue, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { scope.launch { load() } },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) { Text("Refresh", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                Api.postRoute("notifications/read-all", JSONObject())
                                load()
                            } catch (e: Exception) {
                                error = e.message ?: "Could not mark all read."
                            }
                        }
                    },
                    enabled = unread > 0,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)
                ) { Text("Mark all read", fontWeight = FontWeight.Bold) }
            }
        }
        item {
            val chips = listOf<Pair<String?, String>>(
                null to "All", "unread" to "Unread"
            ) + NOTIFICATION_TYPES.map { it.first as String? to it.second }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chips) { (value, label) ->
                            FilterChip(
                                selected = filter == value,
                                onClick = { filter = value },
                                label = { Text(label, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Blue,
                                    selectedLabelColor = Color.White,
                                    containerColor = Color.White
                                )
                            )
                }
            }
        }
        if (visible.isEmpty() && !loading) {
            item {
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = Green)
                        Spacer(Modifier.width(10.dp))
                        Text("No notifications here.", color = Grey)
                    }
                }
            }
        }
        items(visible.size) { idx ->
            val row = visible[idx]
            val isRead = row.b("is_read")
            AppCard(onClick = {
                detail = row
                if (!isRead) {
                    scope.launch {
                        try {
                            Api.postRoute(
                                "notifications/read",
                                JSONObject().put("id", row.i("id"))
                            )
                            load()
                        } catch (e: Exception) {
                            error = e.message ?: "Could not mark read."
                        }
                    }
                }
            }) {
                Row {
                    Column(
                        Modifier.size(42.dp).clip(CircleShape)
                            .background(if (isRead) GreyLight else AmberLight),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Filled.Notifications, contentDescription = null,
                            tint = if (isRead) Grey else Amber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            row.s("title") ?: "Notification",
                            color = Ink,
                            fontWeight = if (isRead) FontWeight.Normal else FontWeight.Bold
                        )
                        Text(
                            row.s("message") ?: "",
                            color = Grey, fontSize = 13.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${notificationTypeLabel(row.s("type") ?: "system")} • " +
                                prettyDateTime(row.s("created_at")) +
                                if (isRead) " • Read" else " • Unread",
                            color = if (isRead) Grey else Red, fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        item { SectionTitle("Push diagnostics") }
        item { NotificationDiagnosticsCard() }
        item { SectionTitle("Notification settings") }
        item { NotificationSettingsCard() }
        item { Spacer(Modifier.height(16.dp)) }
    }
}



@Composable
private fun DiagRow(label: String, value: String, ok: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), color = Grey, fontSize = 13.sp)
        Text(
            value, color = if (ok) Green else Red,
            fontWeight = FontWeight.Bold, fontSize = 13.sp
        )
    }
}

/**
 * Push diagnostics (v3.4): why a push did/did not arrive, on one card —
 * permission, FCM token (suffix only), alert channel, battery
 * optimisation (Honor/MagicOS kills background apps), plus a local
 * test notification and a server test push to tell the two apart.
 */
@Composable
fun NotificationDiagnosticsCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    var result by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh++ }

    // Read live system state on every refresh.
    val permissionOk = remember(refresh) {
        notificationPermissionGranted(context)
    }
    val systemEnabled = remember(refresh) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
    val token = remember(refresh) { Prefs.fcmToken }
    val channel = remember(refresh) {
        ensureNotificationChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel("erp_alerts_sound")
        } else null
    }
    val batteryOk = remember(refresh) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = context.getSystemService(PowerManager::class.java)
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } else true
    }
    val backgroundRestricted = remember(refresh) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val am = context.getSystemService(android.app.ActivityManager::class.java)
            am?.isBackgroundRestricted == true
        } else false
    }
    val importanceName = when (channel?.importance) {
        NotificationManager.IMPORTANCE_HIGH -> "High"
        NotificationManager.IMPORTANCE_DEFAULT -> "Default"
        NotificationManager.IMPORTANCE_LOW -> "Low"
        NotificationManager.IMPORTANCE_MIN -> "Min"
        NotificationManager.IMPORTANCE_NONE -> "Off"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            "Missing" else "n/a"
    }

    AppCard {
        Column {
            Text(
                "Push diagnostics", color = Ink,
                fontWeight = FontWeight.Bold, fontSize = 16.sp
            )
            Spacer(Modifier.height(6.dp))
            DiagRow(
                "Notification permission",
                if (permissionOk) "Granted" else "NOT granted", permissionOk
            )
            DiagRow(
                "Notifications enabled (system)",
                if (systemEnabled) "Yes" else "No", systemEnabled
            )
            DiagRow(
                "FCM token",
                if (token.isNullOrBlank()) "Missing"
                else "Registered (…${token.takeLast(6)})",
                !token.isNullOrBlank()
            )
            DiagRow(
                "Channel erp_alerts_sound",
                "$importanceName" +
                    if (channel?.sound != null) " + sound" else "",
                channel != null &&
                    channel.importance >= NotificationManager.IMPORTANCE_DEFAULT
            )
            DiagRow(
                "Battery optimisation",
                if (batteryOk) "Unrestricted" else "Restricted",
                batteryOk
            )
            DiagRow(
                "Background restricted",
                if (backgroundRestricted) "YES - push may stop" else "No",
                !backgroundRestricted
            )
            if (result != null) {
                Spacer(Modifier.height(6.dp))
                Text(result!!, color = Ink, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        val shown = showSystemNotification(
                            context, "Anysoft ERP local test",
                            "Local test notification — display works.",
                            0, systemId = 9001
                        )
                        result = if (shown)
                            "Local test posted. Check the notification shade."
                        else
                            "Local test BLOCKED: notification permission " +
                                "is not granted."
                        refresh++
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)
                ) { Text("Local test", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                OutlinedButton(
                    onClick = {
                        sending = true
                        result = "Sending server test push…"
                        scope.launch {
                            result = try {
                                fetchAndRegisterFcmToken()
                                val data = Api.postRoute(
                                    "notifications/test-push", JSONObject()
                                ) as? JSONObject
                                if (data == null) "Server test: no response."
                                else "Server test: sent ${data.i("sent")}, " +
                                    "failed ${data.i("failed")}, " +
                                    "devices ${data.i("tokens")}" +
                                    if (data.b("fcm_configured")) "."
                                    else " — FCM not configured on server!"
                            } catch (e: Exception) {
                                "Server test failed: " +
                                    (e.message ?: "unknown error") +
                                    " (API 3.4 needed)"
                            }
                            sending = false
                            refresh++
                        }
                    },
                    enabled = !sending,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) { Text("Server test", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!permissionOk &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    OutlinedButton(
                        onClick = {
                            try {
                                permissionLauncher.launch(
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                            } catch (e: Exception) {
                                result = "Permission prompt unavailable — " +
                                    "allow notifications in phone Settings."
                            }
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Allow", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                }
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                            result = "Open phone Settings > Battery > " +
                                "Anysoft ERP > Unrestricted."
                        }
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) { Text("Battery", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                OutlinedButton(
                    onClick = { refresh++ },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) { Text("Refresh", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "App closed-la notification varanum-na Honor phone-la: " +
                    "Settings > Apps > Anysoft ERP > Battery = Unrestricted " +
                    "(Manage manually: Auto-launch ON, Secondary launch ON, " +
                    "Run in background ON); Notifications = Allow; app-a " +
                    "Force stop pannaadhinga, recent-apps-la swipe-close " +
                    "pannaalum sila MagicOS-la push nikkum. Server test " +
                    "app close panni paarunga.",
                color = Grey, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                            result = "Open phone Settings > Apps > Anysoft ERP > Notifications."
                        }
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) { Text("Notif settings", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(android.net.Uri.parse("package:" + context.packageName))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (e: Exception) {
                            result = "Open phone Settings > Apps > Anysoft ERP."
                        }
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) { Text("App info", fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
            }
        }
    }
}

/** Settings card (also screenshot-tested on its own). */
@Composable
fun NotificationSettingsCard() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(Prefs.notifEnabled) }
    var sound by remember { mutableStateOf(Prefs.notifSound) }
    var typeStates by remember {
        mutableStateOf(NOTIFICATION_TYPES.associate { it.first to Prefs.notifTypeEnabled(it.first) })
    }
    AppCard {
        Column {
            NotifSwitch("Notifications enabled", enabled) {
                enabled = it
                Prefs.notifEnabled = it
                if (it) scheduleNotificationWork(context)
            }
            NotifSwitch("Sound", sound) {
                sound = it
                Prefs.notifSound = it
                if (it) playNotificationSound()
            }
            Text(
                "Instant push (Firebase) the moment a new alert is " +
                    "created, even when the app is closed. A background " +
                    "check every 15 minutes stays on as a backup.",
                color = Grey, fontSize = 13.sp
            )
            Spacer(Modifier.height(6.dp))
            NOTIFICATION_TYPES.forEach { (type, label) ->
                NotifSwitch(label, typeStates[type] != false) { checked ->
                    typeStates = typeStates + (type to checked)
                    Prefs.setNotifTypeEnabled(type, checked)
                }
            }
        }
    }
}
