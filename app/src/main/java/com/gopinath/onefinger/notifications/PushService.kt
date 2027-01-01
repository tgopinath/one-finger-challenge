package com.gopinath.onefinger.notifications

import com.baniantree.lang.tr
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gopinath.onefinger.MainActivity
import com.gopinath.onefinger.OneFingerApp
import com.gopinath.onefinger.R
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch

/** Notification types, each with its own channel so users can mute them in system settings too. */
enum class Channel(val id: String, val label: String, val topic: String?) {
    General("general", "General", null),
    Daily("daily", "Daily challenge", "daily"),
    Friends("challenges", "Friends & challenges", null),
    Weekly("competitions", "Weekly competition", "weekly"),
    Achievements("achievements", "Achievements", null),
}

object Notifications {
    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        Channel.entries.forEach { nm.createNotificationChannel(NotificationChannel(it.id, tr(it.label), NotificationManager.IMPORTANCE_DEFAULT)) }
    }

    /** Topic subscriptions mirror the in-app toggles; per-user messages are filtered server-side. */
    fun applyTopics(daily: Boolean, weekly: Boolean) {
        runCatching {
            val fm = FirebaseMessaging.getInstance()
            if (daily) fm.subscribeToTopic("daily") else fm.unsubscribeFromTopic("daily")
            if (weekly) fm.subscribeToTopic("weekly") else fm.unsubscribeFromTopic("weekly")
        }
    }

    fun show(context: Context, channel: Channel, title: String, body: String, link: String? = null) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            link?.let { data = android.net.Uri.parse(it) }
        }
        val pi = PendingIntent.getActivity(context, title.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF8B5CF6.toInt())
            .setContentTitle(tr(title))
            .setContentText(tr(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        NotificationManagerCompat.from(context).notify(title.hashCode(), n)
    }
}

class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val app = application as OneFingerApp
        app.container.scope.launch { app.container.account.registerPushToken(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val app = application as OneFingerApp
        val settings = app.container.store.current.settings
        val type = message.data["type"] ?: "general"
        val channel = when (type) {
            "daily" -> Channel.Daily.takeIf { settings.notifyDaily }
            "friend_challenge", "friend_beat" -> Channel.Friends.takeIf { settings.notifyFriends }
            "weekly_ending", "weekly_results" -> Channel.Weekly.takeIf { settings.notifyWeekly }
            "achievement" -> Channel.Achievements.takeIf { settings.notifyAchievements }
            else -> Channel.General
        } ?: return
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["message"].orEmpty()
        Notifications.show(this, channel, title, body, message.data["link"])
    }
}
