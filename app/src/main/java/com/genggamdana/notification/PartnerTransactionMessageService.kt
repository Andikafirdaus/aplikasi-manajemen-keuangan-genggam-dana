package com.genggamdana.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.genggamdana.MainActivity
import com.genggamdana.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class PartnerTransactionMessageService : FirebaseMessagingService() {
    private val main = Handler(Looper.getMainLooper())

    override fun onNewToken(token: String) {
        main.post { PartnerPushRegistration.get(applicationContext).tokenChanged() }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val target = PartnerPushContract.parse(message.data, message.notification != null) ?: return
        main.post {
            if (PartnerPushRegistration.get(applicationContext).accepts(target)) {
                PartnerPushNotifications.show(applicationContext, target)
            }
        }
    }
}

internal object PartnerPushNotifications {
    private const val CHANNEL = "partner_transactions"
    private const val NOTIFICATION = 6171

    fun permitted(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            context.getSystemService(NotificationManager::class.java).getNotificationChannel(CHANNEL)?.importance !=
            NotificationManager.IMPORTANCE_NONE

    fun createChannel(context: Context) {
        NotificationManagerCompat.from(context).createNotificationChannel(NotificationChannel(CHANNEL,
            context.getString(R.string.partner_push_title), NotificationManager.IMPORTANCE_DEFAULT))
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, target: PartnerPushTarget) {
        if (!permitted(context)) return
        createChannel(context)
        val manager = NotificationManagerCompat.from(context)
        val tap = PendingIntent.getActivity(context, NOTIFICATION, Intent(context, MainActivity::class.java).apply {
            action = PartnerPushContract.OPEN
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(PartnerPushContract.UID, target.uid)
            putExtra(PartnerPushContract.REGISTRATION, target.registrationId)
        }, PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_transactions)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.partner_push_generic))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        try { manager.notify(NOTIFICATION, notification) } catch (_: SecurityException) { /* Permission changed. */ }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIFICATION)
}
