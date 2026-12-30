package com.genggamdana

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.genggamdana.data.admin.*
import com.genggamdana.data.auth.AccountRole
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.onboarding.WalletType
import com.genggamdana.data.transactions.LocalTransactionDraftStore
import com.genggamdana.data.transactions.ManualTransaction
import com.genggamdana.data.transactions.TransactionDraft
import com.genggamdana.data.transactions.TransactionMath
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.theme.GenggamDanaTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.UUID

class Release130FlowTest {
    @get:Rule val rule = createComposeRule()

    @Test fun actualLocalStoreRestoresFieldsByUidAndType() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val uid = "test-${UUID.randomUUID()}"
        val draft = TransactionDraft("12500", "cash", "food", Instant.parse("2025-06-01T02:30:00Z"), "Nota")
        val store = LocalTransactionDraftStore(context)
        try {
            store.write(uid, "expense", draft)
            val restored = LocalTransactionDraftStore(context)
            assertEquals(draft, restored.read(uid, "expense"))
            assertNull(restored.read(uid, "income")); assertNull(restored.read("$uid-other", "expense"))
        } finally { store.write(uid, "expense", null) }
        assertNull(LocalTransactionDraftStore(context).read(uid, "expense"))
    }

    @Test fun profileSettingsAndNotificationNavigationDoNotTriggerNetwork() {
        rule.setContent { GenggamDanaTheme { GenggamDanaApp(isAuthenticated = true, uid = "fixture") } }
        rule.onNodeWithTag("nav_Profile").performClick()
        rule.onNodeWithTag("Akun Saya").performScrollTo().performClick()
        rule.onNodeWithTag("screen_title").assertTextEquals("Akun Saya")
        rule.onNodeWithContentDescription("Kembali").performClick()
        rule.onNodeWithTag("Pengaturan").performScrollTo().performClick()
        rule.onNodeWithTag("Notifikasi").performClick()
        rule.onNodeWithTag("monthly_recap_switch").performScrollTo().assertIsOff()
        rule.onNodeWithText("Pengingat pengeluaran").assertExists()
        rule.onNodeWithTag("partner_push_switch").assertDoesNotExist()
        rule.onNodeWithContentDescription("Kembali").performClick()
        rule.onNodeWithTag("Pembaruan aplikasi").performClick()
        rule.onNodeWithTag("update_check_button").assertExists()
    }

    @Test fun revokedAccessRemovesPartnerReadOnlyHistory() {
        val tx = ManualTransaction("partner", "fixture", "income", "cash", 5, "salary",
            java.time.YearMonth.now(TransactionMath.jakarta).atDay(1).atStartOfDay(TransactionMath.jakarta).toEpochSecond())
        val snapshot = DashboardSnapshot("partner", "Pasangan", listOf(InitialWallet("cash", WalletType.Cash, 10)), listOf(tx))
        val flow = MutableStateFlow<AdminPartnerState>(AdminPartnerState.Ready(AdminPartnerSnapshot(snapshot, emptyMap())))
        val repo = AdminPartnerRepository { flow }
        rule.setContent { GenggamDanaTheme { GenggamDanaApp(isAuthenticated = true, role = AccountRole.Admin, adminPartnerRepository = repo) } }
        rule.onNodeWithTag("nav_Profile").performClick()
        rule.onNodeWithTag("admin_mode_button").performScrollTo().performClick()
        rule.onNodeWithTag("admin_nav_Transactions").performClick()
        rule.onNodeWithTag("admin_transaction_row").assertExists()
        rule.onNodeWithContentDescription("Tindakan lainnya").assertDoesNotExist()
        rule.onNodeWithTag("admin_nav_Add").assertDoesNotExist()
        rule.runOnIdle { flow.value = AdminPartnerState.Denied }
        rule.onNodeWithTag("admin_transaction_row").assertDoesNotExist()
        rule.onNodeWithTag("admin_sync_status").assertTextEquals("Akses pasangan ditolak atau dicabut.")
    }
}
