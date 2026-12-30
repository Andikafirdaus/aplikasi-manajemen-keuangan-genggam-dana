package com.genggamdana.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.genggamdana.R
import com.genggamdana.data.reminders.MonthlyRecapReminder
import com.genggamdana.ui.components.DanaCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

internal enum class ProfilePage { Profile, Account, Settings, Notifications, Updates, About, ManageData }
internal data class AccountInfo(val name: String?, val email: String?, val photo: String?)
internal val LocalAccountInfo = compositionLocalOf<AccountInfo?> { null }

@Composable
internal fun AccountAvatar(name: String, modifier: Modifier = Modifier) {
    val url = LocalAccountInfo.current?.photo
    val image by key(url) { produceState<android.graphics.Bitmap?>(null) {
        if (url != null) value = withContext(Dispatchers.IO) {
            runCatching {
                val uri = URL(url)
                require(uri.protocol == "https" && (uri.host == "googleusercontent.com" || uri.host.endsWith(".googleusercontent.com")))
                val connection = uri.openConnection() as javax.net.ssl.HttpsURLConnection
                connection.connectTimeout = 3500; connection.readTimeout = 3500; connection.instanceFollowRedirects = false
                try { connection.inputStream.use { BitmapFactory.decodeStream(it) } } finally { connection.disconnect() }
            }.getOrNull()
        }
    } }
    Box(modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        val bitmap = image
        if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifEmpty { "GD" },
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
internal fun ProfileMenu(label: String, icon: Int, action: () -> Unit, tag: String = label, danger: Boolean = false, enabled: Boolean = true) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    TextButton(onClick = action, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag(tag),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color)
        Text(label, Modifier.weight(1f).padding(horizontal = 12.dp), color = color, style = MaterialTheme.typography.titleSmall)
        Text("›", style = MaterialTheme.typography.titleLarge, color = color)
    }
}

@Composable
internal fun MonthlyReminderSection(uid: String) {
    val context = LocalContext.current
    var enabled by remember(uid) { mutableStateOf(MonthlyRecapReminder.enabled(context, uid)) }
    var error by remember(uid) { mutableStateOf(false) }
    fun save(next: Boolean) {
        error = !MonthlyRecapReminder.setEnabled(context, uid, next)
        if (!error) enabled = next
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && NotificationManagerCompat.from(context).areNotificationsEnabled()) save(true) else error = true
    }
    DanaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Pengingat rekap bulanan", style = MaterialTheme.typography.titleMedium)
                Text("Tanggal 1, mulai pukul 09.00 WIB", style = MaterialTheme.typography.bodySmall)
            }
            Switch(enabled, onCheckedChange = { next ->
                when {
                    !next -> save(false)
                    android.os.Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> save(true)
                }
            }, modifier = Modifier.testTag("monthly_recap_switch"))
        }
        if (error || (enabled && !NotificationManagerCompat.from(context).areNotificationsEnabled()))
            Text("Pengingat belum aktif di perangkat. Periksa izin notifikasi dan coba lagi.", color = MaterialTheme.colorScheme.error)
    }
}
