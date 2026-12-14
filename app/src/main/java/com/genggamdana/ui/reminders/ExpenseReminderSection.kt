package com.genggamdana.ui.reminders

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.genggamdana.data.reminders.ReminderPreferences
import com.genggamdana.data.reminders.ReminderScheduler
import com.genggamdana.data.reminders.ReminderSettings
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.theme.DanaSpacing

@Composable
fun ExpenseReminderSection(uid: String) {
    val context = LocalContext.current
    val prefs = remember(context) { ReminderPreferences(context) }
    var settings by remember(uid) { mutableStateOf(prefs.load(uid)) }
    var permissionDenied by remember(uid) { mutableStateOf(false) }

    fun applySettings(next: ReminderSettings) {
        settings = next
        prefs.save(uid, next)
        if (next.enabled) ReminderScheduler.schedule(context, uid, next.hour, next.minute)
        else ReminderScheduler.cancel(context, uid)
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            permissionDenied = false
            applySettings(settings.copy(enabled = true))
        } else {
            permissionDenied = true
            applySettings(settings.copy(enabled = false))
        }
    }

    DanaCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f).padding(end = DanaSpacing.Small)) {
                Text("Pengingat pengeluaran", style = MaterialTheme.typography.titleMedium)
                Text("Notifikasi harian bila belum ada pengeluaran hari ini.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = settings.enabled, onCheckedChange = { enable ->
                if (!enable) {
                    permissionDenied = false
                    applySettings(settings.copy(enabled = false))
                } else if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    permissionDenied = false
                    applySettings(settings.copy(enabled = true))
                }
            })
        }
        Spacer(Modifier.height(DanaSpacing.Small))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Jam pengingat: %02d:%02d WIB".format(settings.hour, settings.minute),
                style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = {
                TimePickerDialog(context, { _, hour, minute ->
                    applySettings(settings.copy(hour = hour, minute = minute))
                }, settings.hour, settings.minute, true).show()
            }) { Text("Ubah jam") }
        }
        if (permissionDenied) {
            Spacer(Modifier.height(DanaSpacing.ExtraSmall))
            Text("Izin notifikasi ditolak. Aktifkan izin notifikasi di pengaturan perangkat untuk menyalakan pengingat.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}
