package com.genggamdana.data.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.genggamdana.MainActivity
import com.genggamdana.R
import com.genggamdana.data.transactions.TransactionMath
import com.google.firebase.auth.FirebaseAuth
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.util.concurrent.TimeUnit

internal object MonthlyRecapReminder {
    const val ACTION = "com.genggamdana.OPEN_MONTHLY_RECAP"
    const val UID = "recap_uid"
    const val MONTH = "recap_month"
    private const val CHANNEL = "monthly_recap"
    private const val ID = 6171
    private fun prefs(context: Context) = context.getSharedPreferences("monthly_recap", Context.MODE_PRIVATE)
    private fun work(uid: String) = "monthly_recap_$uid"
    fun enabled(context: Context, uid: String) = prefs(context).getBoolean("enabled_$uid", false)
    fun setEnabled(context: Context, uid: String, enabled: Boolean): Boolean {
        val saved = prefs(context).edit().putBoolean("enabled_$uid", enabled).commit()
        if (saved) if (enabled) schedule(context, uid) else cancel(context, uid)
        return saved
    }

    fun schedule(context: Context, uid: String) {
        if (!enabled(context, uid) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        val now = Instant.now()
        val today = now.atZone(TransactionMath.jakarta)
        val first = if (today.dayOfMonth == 1) today.toLocalDate() else YearMonth.from(today).plusMonths(1).atDay(1)
        val target = first.atTime(9, 0).atZone(TransactionMath.jakarta).toInstant()
        val request = PeriodicWorkRequestBuilder<MonthlyRecapWorker>(6, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(now, target).toMillis().coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(UID to uid)).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(work(uid), ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context, uid: String) {
        WorkManager.getInstance(context).cancelUniqueWork(work(uid))
        NotificationManagerCompat.from(context).cancel(uid, ID)
    }

    fun monthDue(now: Instant, last: String?): YearMonth? {
        val today = now.atZone(TransactionMath.jakarta)
        if (today.dayOfMonth != 1 || today.hour < 9) return null
        return YearMonth.from(today).minusMonths(1).takeIf { last == null || it.toString() > last }
    }

    @Synchronized
    fun deliver(context: Context, uid: String) {
        if (FirebaseAuth.getInstance().currentUser?.uid != uid || !enabled(context, uid)) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val channel = NotificationChannel(CHANNEL, "Rekap bulanan", NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannel(channel)
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val settings = prefs(context)
        val key = "last_$uid"
        val month = monthDue(Instant.now(), settings.getString(key, null)) ?: return
        val intent = Intent(context, MainActivity::class.java).setAction(ACTION)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(UID, uid).putExtra(MONTH, month.toString())
        val pending = PendingIntent.getActivity(context, ID, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (!settings.edit().putString(key, month.toString()).commit()) return
        try {
            manager.notify(uid, ID, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_statistics).setContentTitle("Rekap Bulanan Genggam Dana")
                .setContentText("Lihat rekap keuangan bulan sebelumnya.")
                .setAutoCancel(true).setContentIntent(pending).build())
        } catch (_: SecurityException) {
            // Permission may be revoked between check and delivery.
        }
    }
}

class MonthlyRecapWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val uid = inputData.getString(MonthlyRecapReminder.UID) ?: return Result.success()
        MonthlyRecapReminder.deliver(applicationContext, uid)
        return Result.success()
    }
}
