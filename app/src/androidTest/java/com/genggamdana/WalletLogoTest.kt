package com.genggamdana

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.genggamdana.data.dashboard.DashboardSnapshot
import com.genggamdana.data.onboarding.InitialWallet
import com.genggamdana.data.onboarding.WalletCatalog
import com.genggamdana.ui.GenggamDanaApp
import com.genggamdana.ui.components.*
import com.genggamdana.ui.dashboard.DashboardUiState
import com.genggamdana.ui.theme.GenggamDanaTheme
import com.genggamdana.ui.transactions.FormDropdown
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WalletLogoTest {
    @get:Rule val rule = createComposeRule()

    @Test fun packagedResourcesMatchCatalogAndPreserveTransparentCanvas() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val brands = setOf("bri", "bca", "bni", "mandiri", "seabank", "bank_jago", "dana", "ovo")
        assertEquals(brands, WalletCatalog.providers.map { it.id }.filter { walletBrandLogo(it) != null }.toSet())
        brands.forEach { id ->
            val resource = requireNotNull(walletBrandLogo(id))
            assertEquals("logo_$id", resources.getResourceEntryName(resource))
            val image = BitmapFactory.decodeResource(resources, resource, BitmapFactory.Options().apply { inScaled = false })
            assertEquals(256, image.width)
            assertEquals(256, image.height)
            val pixels = IntArray(256 * 256)
            image.getPixels(pixels, 0, 256, 0, 0, 256, 256)
            assertTrue(pixels.any { it ushr 24 == 255 })
            assertTrue((0 until 256).all { i -> listOf(i, 255 * 256 + i, i * 256, i * 256 + 255).all { pixels[it] ushr 24 == 0 } })
        }
        assertEquals(R.drawable.ic_finance_cash, walletFallbackIcon("cash"))
        for (id in listOf("gopay", "shopeepay", "linkaja", "unknown")) {
            assertNull(walletBrandLogo(id))
            assertEquals(R.drawable.ic_logo_wallet, walletFallbackIcon(id))
        }
    }

    @Test fun walletDropdownStillSelectsWithLogoInDarkTheme() {
        rule.setContent { GenggamDanaTheme(darkTheme = true) {
            var selected by remember { mutableStateOf("bri") }
            Column {
                FormDropdown(providerName(selected), listOf("bri" to "BRI", "dana" to "DANA"), true,
                    selectedId = selected, leading = { WalletLogo(it) }, onSelect = { selected = it })
                WalletLogo("unknown", Modifier.testTag("unknown_logo"))
                WalletLogo("cash", Modifier.testTag("cash_logo"))
            }
        } }
        rule.onNodeWithTag("unknown_logo").assertWidthIsEqualTo(36.dp).assertHeightIsEqualTo(36.dp)
        rule.onNodeWithTag("cash_logo").assertIsDisplayed()
        rule.onNodeWithText("BRI").performClick()
        rule.onNodeWithText("DANA").performClick()
        rule.onNodeWithText("DANA").assertExists()
        rule.onNodeWithText("BRI").assertDoesNotExist()
    }

    @Test fun captureHomeAndWalletManagementWithFixture() {
        val screenshots = InstrumentationRegistry.getArguments().getString("walletLogoScreenshots") == "true"
        val uid = "wallet-logo-fixture"
        val active = setOf("cash", "bri", "bca", "bni", "dana", "ovo", "gopay")
        val snapshot = DashboardSnapshot(uid, "Rani", WalletCatalog.providers.map {
            InitialWallet(it.id, it.type, 30000, active = it.id in active)
        })
        rule.setContent { GenggamDanaTheme(darkTheme = false) {
            GenggamDanaApp(isAuthenticated = true, uid = uid,
                dashboardState = DashboardUiState(uid, snapshot, synced = true))
        } }
        rule.onNodeWithTag("dashboard_wallet_bri").performScrollTo().assertIsDisplayed()
        if (screenshots) {
            rule.onNodeWithTag("dashboard_wallet_ovo").performScrollTo().assertIsDisplayed()
            capture("beranda")
        }
        rule.onNodeWithTag("nav_Profile").performClick()
        rule.onNodeWithTag("Sumber Dana").performScrollTo().performClick()
        rule.onNodeWithText("Aktif").assertIsDisplayed()
        if (screenshots) capture("sumber-dana")
        rule.onNodeWithText("Arsip").performClick()
        rule.onNodeWithText("Mandiri").performScrollTo().assertIsDisplayed()
        if (screenshots) capture("sumber-dana-arsip")
    }

    private fun capture(label: String) {
        rule.waitForIdle()
        val fd = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("screencap -p /sdcard/Download/genggam-logo-$label.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
    }
}
