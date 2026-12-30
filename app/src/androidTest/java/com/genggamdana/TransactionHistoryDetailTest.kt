package com.genggamdana

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.genggamdana.data.dashboard.*
import com.genggamdana.data.onboarding.*
import com.genggamdana.data.transactions.*
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.theme.GenggamDanaTheme
import com.genggamdana.ui.transactions.TransactionViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth

class TransactionHistoryDetailTest {
    @get:Rule val rule = createComposeRule()
    private val uid = "ledger-fixture"
    private val day = YearMonth.of(2026, 12).atDay(25).atTime(19, 30).atZone(TransactionMath.jakarta).toEpochSecond()
    private val note = "Makan siang dengan catatan panjang untuk memastikan seluruh kalimat tampil tanpa terpotong di detail."
    private fun tx(id: String, type: String, amount: Long, category: String, seconds: Long,
        note: String = "", wallet: String = "cash", target: String? = null) =
        ManualTransaction(uid, id, type, wallet, amount, category, seconds, 0, note, target)

    private val items = (1..12).map { tx("old_$it", "expense", 1000L * it, "bills", day - it * 86400L) } + listOf(
        tx("exp", "expense", 10000, "food", day, note), tx("inc", "income", 15000, "bonus", day - 7200),
        tx("trf", "transfer", 20000, "", day - 172800, wallet = "bri", target = "cash"))
    private val snapshot = DashboardSnapshot(uid, "Rani", listOf(
        InitialWallet("bri", WalletType.Bank, 50000), InitialWallet("cash", WalletType.Cash, 300000)), items)
    private val snapshots = MutableStateFlow(snapshot)
    private val repo = object : DashboardRepository {
        override fun observe(uid: String) = snapshots
        override suspend fun refresh(uid: String) = Unit
        override suspend fun mutate(original: ManualTransaction, replacement: ManualTransaction?) {
            snapshots.value = snapshots.value.copy(transactions = snapshots.value.transactions
                .filterNot { it.transactionId == original.transactionId } + listOfNotNull(replacement))
        }
    }

    @Test fun historyAndDetailsSupportAllTypesEditDeleteAndScroll() {
        val screenshots = InstrumentationRegistry.getArguments().getString("ledgerScreenshots") == "true"
        rule.setContent {
            val current by snapshots.collectAsState()
            val vm = remember { TransactionViewModel(uid, repo) }
            GenggamDanaTheme(darkTheme = false) {
                Box(Modifier.widthIn(max = 390.dp)) {
                    GenggamDanaApp(isAuthenticated = true, uid = uid, dashboardState = DashboardUiState(uid, current, synced = true),
                        transactionViewModel = vm)
                }
            }
        }
        rule.onNodeWithTag("nav_Transactions").performClick()
        rule.onNodeWithText(note).assertDoesNotExist()
        rule.onNodeWithContentDescription("Tindakan lainnya").assertDoesNotExist()
        if (screenshots) capture("riwayat")
        open("trf")
        rule.onNodeWithTag("detail_amount").assertTextEquals("Rp 20.000")
        rule.onNodeWithText("Dari sumber dana").assertExists()
        rule.onNodeWithText("Kategori").assertDoesNotExist()
        if (screenshots) capture("detail-pindah-saldo")
        back()
        rule.onNodeWithTag("history_tx_trf").assertIsDisplayed()
        open("inc")
        rule.onNodeWithTag("detail_amount").assertTextEquals("+Rp 15.000")
        back()
        open("exp")
        rule.onNodeWithTag("detail_amount").assertTextEquals("−Rp 10.000")
        rule.onNodeWithText(note).performScrollTo().assertIsDisplayed()
        if (screenshots) capture("detail-pengeluaran")
        rule.onNodeWithContentDescription("Tindakan lainnya").performClick()
        rule.onNodeWithText("Edit transaksi").performClick()
        rule.onNodeWithText(note).performScrollTo().performTextReplacement("Catatan diubah")
        rule.onNodeWithText("Simpan pengeluaran").performScrollTo().performClick()
        rule.onNodeWithText("Catatan diubah").assertExists()
        rule.onNodeWithTag("detail_amount").assertTextEquals("−Rp 10.000")
        rule.onNodeWithContentDescription("Tindakan lainnya").performClick()
        rule.onNodeWithText("Hapus").performClick()
        rule.onNodeWithText("Hapus transaksi?").assertExists()
        rule.onNodeWithText("Hapus").performClick()
        rule.onNodeWithTag("personal_history").assertIsDisplayed()
        rule.onNodeWithTag("history_tx_exp").assertDoesNotExist()
        assertEquals(14, snapshots.value.transactions.size)
    }

    @Test fun darkThemeAt360DpWithLargeTextAndRevokedAccess() {
        var denied by mutableStateOf(false)
        rule.setContent {
            GenggamDanaTheme(darkTheme = true) {
                val density = androidx.compose.ui.platform.LocalDensity.current.density
                CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density, 1.5f)) {
                    Box(Modifier.widthIn(max = 360.dp)) {
                        GenggamDanaApp(isAuthenticated = true, uid = uid,
                            dashboardState = DashboardUiState(uid, snapshot, synced = true, accessDenied = denied))
                    }
                }
            }
        }
        rule.onNodeWithTag("nav_Transactions").performClick()
        open("exp")
        rule.onNodeWithText(note).performScrollTo().assertIsDisplayed()
        rule.runOnIdle { denied = true }
        rule.onNodeWithTag("detail_amount").assertDoesNotExist()
        rule.onNodeWithText("Akses transaksi tidak tersedia.").assertIsDisplayed()
        back()
        rule.onNodeWithTag("history_tx_exp").assertDoesNotExist()
    }

    private fun open(id: String) {
        rule.onNodeWithTag("personal_history").performScrollToKey("day_" + items.single { it.transactionId == id }.instant.atZone(TransactionMath.jakarta).toLocalDate())
        rule.onNodeWithTag("history_tx_$id").performClick()
    }

    private fun back() = rule.onNodeWithContentDescription("Kembali").performClick()

    private fun capture(part: String) {
        rule.waitForIdle()
        val fd = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/genggam-ledger-$part.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
    }
}
