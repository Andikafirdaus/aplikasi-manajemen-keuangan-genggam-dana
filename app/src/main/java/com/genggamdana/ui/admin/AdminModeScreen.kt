package com.genggamdana.ui.admin

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.genggamdana.data.admin.AdminPartnerRepository
import com.genggamdana.data.admin.AdminPartnerState
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.components.FloatingPillNavigationBar
import com.genggamdana.ui.navigation.MainDestination
import java.time.YearMonth

private val adminDestinations = listOf(MainDestination.Home, MainDestination.Transactions, MainDestination.Statistics)

@Composable
fun AdminModeScreen(repository: AdminPartnerRepository, onPersonal: () -> Unit) {
    AdminContent(repository, onPersonal)
}

@Composable
private fun AdminContent(repository: AdminPartnerRepository, onPersonal: () -> Unit) {
    var attempt by remember(repository) { mutableIntStateOf(0) }
    val state by key(repository, attempt) {
        produceState<AdminPartnerState>(AdminPartnerState.Connecting) {
            repository.observe().collect { value = it }
        }
    }
    var tab by rememberSaveable { mutableStateOf(MainDestination.Home) }
    var period by rememberSaveable { mutableStateOf(YearMonth.now(TransactionMath.jakarta).toString()) }
    var type by rememberSaveable { mutableStateOf("") }
    var wallet by rememberSaveable { mutableStateOf("") }
    val month = YearMonth.parse(period)
    val selectMonth: (YearMonth) -> Unit = { period = it.toString() }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Column(Modifier.statusBarsPadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Mode Admin", style = MaterialTheme.typography.headlineMedium)
                    TextButton(onClick = onPersonal, modifier = Modifier.testTag("admin_exit_button")) { Text("Mode Pribadi") }
                }
                val status = when (state) {
                    AdminPartnerState.Connecting -> "Menghubungkan sinkronisasi…"
                    AdminPartnerState.Offline -> "Menunggu konfirmasi server…"
                    AdminPartnerState.NotLinked -> "Pasangan belum dihubungkan."
                    AdminPartnerState.Denied -> "Akses pasangan ditolak atau dicabut."
                    AdminPartnerState.Failed -> "Gagal menyinkronkan data pasangan."
                    is AdminPartnerState.Ready -> "● Tersinkron real-time"
                }
                Text(status, style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("admin_sync_status"),
                    color = if (state is AdminPartnerState.Ready) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        bottomBar = {
            FloatingPillNavigationBar(tab, { tab = it }, Modifier.navigationBarsPadding(),
                destinations = adminDestinations, tagPrefix = "admin_nav_", homeLabel = "Dashboard")
        }
    ) { padding ->
        val modifier = Modifier.fillMaxSize().padding(padding)
        val ready = state as? AdminPartnerState.Ready
        if (ready == null) {
            Box(modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                when (state) {
                    AdminPartnerState.Connecting -> com.genggamdana.ui.components.FinanceSkeleton(
                        when (tab) {
                            MainDestination.Statistics -> com.genggamdana.ui.components.SkeletonLayout.Statistics
                            MainDestination.Transactions -> com.genggamdana.ui.components.SkeletonLayout.History
                            else -> com.genggamdana.ui.components.SkeletonLayout.Dashboard
                        })
                    AdminPartnerState.Offline -> com.genggamdana.ui.components.DataNotice("Data pasangan hanya tersedia setelah server mengonfirmasi akses.", retry = { attempt++ })
                    else -> OutlinedButton(onClick = { attempt++ }) { Text("Coba lagi") }
                }
            }
        } else when (tab) {
            MainDestination.Home -> AdminDashboard(ready.data, month, selectMonth, modifier) {
                type = ""; wallet = ""; tab = MainDestination.Transactions
            }
            MainDestination.Transactions -> AdminHistory(ready.data, month, selectMonth, type, { type = it }, wallet, { wallet = it }, modifier)
            MainDestination.Statistics -> AdminStatistics(ready.data, month, selectMonth, modifier)
            else -> Unit
        }
    }
}
