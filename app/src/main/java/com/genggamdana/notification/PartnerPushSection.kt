package com.genggamdana.notification

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.genggamdana.R
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.theme.DanaSpacing

internal val LocalPartnerPush = staticCompositionLocalOf<PartnerPushRegistration?> { null }
internal data class PartnerPushOpenRequest(val target: PartnerPushTarget, val consume: () -> Unit)
internal val LocalPartnerPushOpen = compositionLocalOf<PartnerPushOpenRequest?> { null }

@Composable
internal fun PartnerPushSection(uid: String) {
    val registration = LocalPartnerPush.current ?: return
    val context = LocalContext.current
    val settings by registration.settings.collectAsStateWithLifecycle()
    var permissionDenied by remember(uid) { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted || !PartnerPushNotifications.permitted(context)
        if (!permissionDenied) registration.setEnabled(uid, true)
    }
    DanaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = DanaSpacing.Small)) {
                Text(stringResource(R.string.partner_push_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.partner_push_description), style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = settings.enabled, modifier = Modifier.testTag("partner_push_switch"), onCheckedChange = { enabled ->
                permissionDenied = false
                when {
                    !enabled -> registration.setEnabled(uid, false)
                    Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                        Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    PartnerPushNotifications.permitted(context) -> registration.setEnabled(uid, true)
                    else -> permissionDenied = true
                }
            })
        }
        when {
            permissionDenied -> Text(stringResource(R.string.partner_push_permission), style = MaterialTheme.typography.bodySmall)
            settings.syncing -> Text(stringResource(R.string.partner_push_syncing), style = MaterialTheme.typography.bodySmall)
            settings.failed -> {
                Text(stringResource(R.string.partner_push_error), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = registration::resume) { Text(stringResource(R.string.partner_push_retry)) }
            }
        }
    }
}
