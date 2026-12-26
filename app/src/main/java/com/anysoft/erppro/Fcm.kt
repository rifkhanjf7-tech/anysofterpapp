package com.anysoft.erppro

import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Firebase Cloud Messaging (v3.3, fixed v3.4): instant push, replacing
 * the wait for the 15-minute WorkManager poll (which stays as fallback).
 *
 * The server sends notification+data messages (HIGH priority, channel
 * erp_alerts_sound, default sound). Background/killed: Android shows
 * the notification payload in the system tray itself — a data-only
 * message may never wake a killed app on Honor/MagicOS, which is why
 * the v3.3 test push never arrived. Foreground: onMessageReceived
 * runs instead and we show it here, respecting the in-app settings
 * (enabled / sound / per-type) — except type=test and unknown types,
 * which always show so a test push can never be silently filtered.
 */
class ErpMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        Prefs.init(applicationContext)
        Prefs.fcmToken = token
        registerFcmToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        Prefs.init(applicationContext)
        ensureNotificationChannels(applicationContext)
        if (Prefs.token.isNullOrBlank()) return
        val type = message.data["type"] ?: "system"
        // Test + unknown types always show (v3.4): filtering them made
        // the v3.3 test push invisible with no way to tell why.
        val alwaysShow = type == "test" ||
            NOTIFICATION_TYPES.none { it.first == type }
        if (!alwaysShow) {
            if (!Prefs.notifEnabled) return
            if (!Prefs.notifTypeEnabled(type)) return
        }
        val title = message.data["title"] ?: message.notification?.title ?: "Anysoft ERP"
        val body = message.data["body"] ?: message.notification?.body ?: ""
        val notifId = message.data["notification_id"]?.toIntOrNull()
        // Distinct system-notification id per ERP notification so pushes
        // stack instead of replacing each other; sound channel follows
        // Prefs.notifSound inside showSystemNotification.
        showSystemNotification(
            applicationContext, title, body,
            unread = 0,
            systemId = if (notifId != null && notifId > 0) 2000 + (notifId % 100000) else 1001,
            notificationId = notifId ?: 0
        )
    }
}

/** Register this device's FCM token with the ERP API (needs login). */
fun registerFcmToken(token: String) {
    if (token.isBlank() || Prefs.token.isNullOrBlank()) return
    CoroutineScope(Dispatchers.IO).launch {
        try {
            Api.postRoute(
                "notifications/register-device",
                JSONObject().put("token", token).put("platform", "android")
            )
        } catch (e: Exception) {
            // Older API without the endpoint / offline: WorkManager
            // fallback still covers alerts; next login/open retries.
        }
    }
}

/**
 * Fetch the current FCM token (after login and on app open with a saved
 * session) and register it. Safe to call repeatedly: the server upserts
 * by token and moves the device to the current tenant/store/user.
 */
fun fetchAndRegisterFcmToken() {
    if (Prefs.token.isNullOrBlank()) return
    try {
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                if (!token.isNullOrBlank()) {
                    Prefs.fcmToken = token
                    registerFcmToken(token)
                }
            }
        }
    } catch (e: Exception) {
        // Firebase unavailable on this device (no Play services):
        // WorkManager polling remains the fallback.
    }
}

/**
 * Unregister this device before logout clears the session, so the next
 * user of the phone does not receive the previous shop's pushes.
 * Best-effort with a short timeout; logout never blocks on it for long.
 */
suspend fun unregisterFcmToken() {
    val token = Prefs.fcmToken
    if (token.isNullOrBlank() || Prefs.token.isNullOrBlank()) return
    withTimeoutOrNull(5_000) {
        try {
            Api.postRoute(
                "notifications/unregister-device",
                JSONObject().put("token", token)
            )
        } catch (e: Exception) {
            // Server unreachable / old API: token row is moved on the
            // next register-device from this phone anyway.
        }
    }
}
