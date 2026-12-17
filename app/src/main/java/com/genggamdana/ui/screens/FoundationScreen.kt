package com.genggamdana.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.genggamdana.R
import com.genggamdana.ui.components.DanaCard
import com.genggamdana.ui.components.DanaPrimaryButton
import com.genggamdana.ui.navigation.MainDestination
import com.genggamdana.ui.theme.DanaSpacing
import com.genggamdana.updates.UpdateCheckNotice
import com.genggamdana.updates.UpdateUiState

@Composable
fun FoundationScreen(
    destination: MainDestination,
    modifier: Modifier = Modifier,
    onSignOut: () -> Unit = {},
    onManageCategories: () -> Unit = {},
    onManageWallets: () -> Unit = {},
    uid: String = "",
    isAdmin: Boolean = false,
    onAdminMode: () -> Unit = {},
    updateState: UpdateUiState = UpdateUiState(),
    onCheckUpdate: () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = DanaSpacing.ScreenHorizontal,
                vertical = DanaSpacing.Large
            ),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Large)
    ) {
        Text(
            text = stringResource(destination.labelRes),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.testTag("screen_title")
        )
        if (destination == MainDestination.Profile) {
            Text("Mode Pribadi")
            if (isAdmin) {
                DanaPrimaryButton(text = "Masuk Mode Admin", onClick = onAdminMode,
                    modifier = Modifier.fillMaxWidth().testTag("admin_mode_button"))
            }
            if (uid.isNotBlank()) {
                com.genggamdana.ui.admin.ShareExpenseSection(uid)
                com.genggamdana.ui.reminders.ExpenseReminderSection(uid)
            }
            DanaPrimaryButton(text = "Kelola Sumber Dana", onClick = onManageWallets,
                modifier = Modifier.fillMaxWidth())
            DanaPrimaryButton(text = stringResource(R.string.categories_manage), onClick = onManageCategories,
                modifier = Modifier.fillMaxWidth())
            DanaPrimaryButton(
                text = if (updateState.manualChecking) stringResource(R.string.update_checking)
                    else stringResource(R.string.update_check_button),
                onClick = onCheckUpdate,
                enabled = !updateState.busy && !updateState.manualChecking,
                loading = updateState.manualChecking,
                modifier = Modifier.fillMaxWidth().testTag("update_check_button")
            )
            val notice = when (updateState.notice) {
                UpdateCheckNotice.UpToDate -> stringResource(R.string.update_up_to_date)
                UpdateCheckNotice.Failed -> stringResource(R.string.update_check_failed)
                else -> null
            }
            notice?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("update_check_message")
                )
            }
            DanaPrimaryButton(
                text = stringResource(R.string.auth_logout),
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().testTag("logout_button")
            )
        }
        DanaCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(R.string.foundation_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = DanaSpacing.Small)
            )
        }
    }
}
