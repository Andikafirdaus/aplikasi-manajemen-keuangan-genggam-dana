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
internal fun FoundationScreen(
    destination: MainDestination,
    modifier: Modifier = Modifier,
    onSignOut: () -> Unit = {},
    onManageCategories: () -> Unit = {},
    onManageWallets: () -> Unit = {},
    uid: String = "",
    isAdmin: Boolean = false,
    onAdminMode: () -> Unit = {},
    updateState: UpdateUiState = UpdateUiState(),
    onCheckUpdate: () -> Unit = {}, page: ProfilePage = ProfilePage.Profile, onPage: (ProfilePage) -> Unit = {}
) {
    val info = LocalAccountInfo.current
    val name = info?.name?.takeIf { it.isNotBlank() } ?: info?.email?.substringBefore('@') ?: "Akun Google"
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = androidx.compose.runtime.remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DanaSpacing.ScreenHorizontal),
        verticalArrangement = Arrangement.spacedBy(DanaSpacing.Medium)) {
        val title = when (page) {
            ProfilePage.Profile -> stringResource(destination.labelRes)
            ProfilePage.Account -> "Akun Saya"
            ProfilePage.Settings -> "Pengaturan"
            ProfilePage.Notifications -> "Notifikasi"
            ProfilePage.Updates -> "Pembaruan aplikasi"
            ProfilePage.About -> "Tentang Genggam Dana"
            ProfilePage.ManageData -> "Kelola data"
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.testTag("screen_title"))
        when (page) {
            ProfilePage.Profile, ProfilePage.Account -> {
                DanaCard(Modifier.fillMaxWidth()) {
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        AccountAvatar(name)
                        Column(Modifier.padding(start = DanaSpacing.Medium)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            info?.email?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            Text(if (isAdmin) "Admin" else "Pengguna", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                if (page == ProfilePage.Account) DanaCard(Modifier.fillMaxWidth()) {
                    Text("Metode masuk: Google")
                    Text(if (info != null) "Status: Akun terhubung" else "Status: Informasi akun tidak tersedia")
                } else {
                    DanaCard(Modifier.fillMaxWidth()) {
                        ProfileMenu("Akun Saya", R.drawable.ic_nav_profile, { onPage(ProfilePage.Account) })
                        ProfileMenu("Sumber Dana", R.drawable.ic_logo_wallet, onManageWallets)
                        ProfileMenu(stringResource(R.string.categories_manage), R.drawable.ic_nav_transactions, onManageCategories)
                        ProfileMenu("Pengaturan", R.drawable.ic_nav_add, { onPage(ProfilePage.Settings) })
                        if (isAdmin) ProfileMenu("Masuk Mode Admin", R.drawable.ic_nav_home, onAdminMode, "admin_mode_button")
                        ProfileMenu("Keluar dari akun", R.drawable.ic_arrow_back, onSignOut, "logout_button", danger = true)
                    }
                    Text("Genggam Dana · $version", style = MaterialTheme.typography.labelMedium)
                }
            }
            ProfilePage.Settings -> DanaCard(Modifier.fillMaxWidth()) {
                ProfileMenu("Notifikasi", R.drawable.ic_nav_profile, { onPage(ProfilePage.Notifications) })
                ManageDataMenu { onPage(ProfilePage.ManageData) }
                ProfileMenu("Pembaruan aplikasi", R.drawable.ic_nav_add, { onPage(ProfilePage.Updates) })
                ProfileMenu("Tentang Genggam Dana", R.drawable.ic_nav_home, { onPage(ProfilePage.About) })
            }
            ProfilePage.Notifications -> if (uid.isNotBlank()) {
                if (isAdmin) com.genggamdana.notification.PartnerPushSection(uid)
                com.genggamdana.ui.reminders.ExpenseReminderSection(uid)
                MonthlyReminderSection(uid)
            }
            ProfilePage.Updates -> {
                ProfileMenu(if (updateState.manualChecking) stringResource(R.string.update_checking) else stringResource(R.string.update_check_button),
                    R.drawable.ic_nav_add, onCheckUpdate, "update_check_button", enabled = !updateState.busy && !updateState.manualChecking)
                when (updateState.notice) {
                    UpdateCheckNotice.UpToDate -> Text(stringResource(R.string.update_up_to_date), Modifier.testTag("update_check_message"))
                    UpdateCheckNotice.Failed -> Text(stringResource(R.string.update_check_failed), Modifier.testTag("update_check_message"))
                    else -> Unit
                }
            }
            ProfilePage.ManageData -> Unit // Rendered separately by the personal navigation shell.
            ProfilePage.About -> DanaCard(Modifier.fillMaxWidth()) {
                Text("Genggam Dana", style = MaterialTheme.typography.titleLarge)
                Text("Versi $version")
                Text("Catat transaksi, kelola sumber dana, dan pantau arus kas dalam Rupiah.")
            }
        }
    }
}