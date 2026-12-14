package com.genggamdana.data.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.genggamdana.MainActivity
import com.genggamdana.R
import com.genggamdana.data.dashboard.DashboardDatabase
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionMath
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

data class ReminderSettings(val enabled: Boolean = false, val hour: Int = 20, val minute: Int = 0)

object ExpenseReminderLogic {
    fun hasExpenseToday(transactions: List<ManualTransaction>, now: Instant = Instant.now()): Boolean {
        val today = now.atZone(TransactionMath.jakarta).toLocalDate()
        return transactions.any {
            it.type == "expense" && it.instant.atZone(TransactionMath.jakarta).toLocalDate() == today
        }
    }

    fun nextDelayMillis(hour: Int, minute: Int, now: Instant = Instant.now()): Long {
        val current = now.atZone(TransactionMath.jakarta)
        var target = current.withHour(hour.coerceIn(0, 23)).withMinute(minute.coerceIn(0, 59))
            .withSecond(0).withNano(0)
        if (!target.isAfter(current)) target = target.plusDays(1)
        return Duration.between(current, target).toMillis().coerceAtLeast(1_000L)
    }
}

class ReminderPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("expense_reminders", Context.MODE_PRIVATE)

    fun load(uid: String): ReminderSettings = ReminderSettings(
        enabled = prefs.getBoolean("enabled_$uid", false),
        hour = prefs.getInt("hour_$uid", 20).coerceIn(0, 23),
        minute = prefs.getInt("minute_$uid", 0).coerceIn(0, 59)
    )

    fun save(uid: String, settings: ReminderSettings) {
        prefs.edit()
            .putBoolean("enabled_$uid", settings.enabled)
            .putInt("hour_$uid", settings.hour.coerceIn(0, 23))
            .putInt("minute_$uid", settings.minute.coerceIn(0, 59))
            .apply()
    }
}

object ReminderScheduler {
    const val EXTRA_OPEN_EXPENSE = "com.genggamdana.EXTRA_OPEN_EXPENSE"
    internal const val KEY_UID = "uid"
    private const val CHANNEL_ID = "expense_reminders"
    private const val NOTIFICATION_ID = 6170

    private fun workName(uid: String) = "expense_reminder_$uid"

    fun schedule(context: Context, uid: String, hour: Int, minute: Int) {
        val delay = ExpenseReminderLogic.nextDelayMillis(hour, minute)
        val request = PeriodicWorkRequestBuilder<ExpenseReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_UID to uid))
            .build()
        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(workName(uid), ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context, uid: String) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(workName(uid))
    }

    internal fun showNotification(context: Context) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pengingat pengeluaran",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Pengingat harian untuk mencatat pengeluaran"
            }
            manager.createNotificationChannel(channel)
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_EXPENSE, true)
        }
        val pending = PendingIntent.getActivity(
            context, NOTIFICATION_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nav_add)
            .setContentTitle("Catat pengeluaran hari ini")
            .setContentText("Belum ada pengeluaran tercatat hari ini. Ketuk untuk mencatat sekarang.")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}

class ExpenseReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val uid = inputData.getString(ReminderScheduler.KEY_UID)?.takeIf { it.isNotBlank() }
            ?: return Result.success()
        if (FirebaseAuth.getInstance().currentUser?.uid != uid) return Result.success()
        val settings = ReminderPreferences(applicationContext).load(uid)
        if (!settings.enabled) return Result.success()

        val snapshot = DashboardDatabase.getInstance(applicationContext).dashboardDao()
            .observeSnapshot(uid).first()
        if (snapshot == null || !ExpenseReminderLogic.hasExpenseToday(snapshot.transactions)) {
            ReminderScheduler.showNotification(applicationContext)
        }
        return Result.success()
    }
}
